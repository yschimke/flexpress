/*
 * Copyright 2026 The Android Open Source Project
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package ee.schimke.flexpress.compose

import androidx.compose.runtime.Composable
import androidx.compose.runtime.FloatState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawTransform
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.isSpecified
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.constrainHeight
import androidx.compose.ui.unit.constrainWidth
import ee.schimke.flexpress.Symbol
import ee.schimke.flexpress.SymbolAngle
import ee.schimke.flexpress.SymbolAttribute
import ee.schimke.flexpress.SymbolAxis
import ee.schimke.flexpress.SymbolCut
import ee.schimke.flexpress.SymbolFont
import ee.schimke.flexpress.SymbolHeading
import ee.schimke.flexpress.SymbolLayer
import ee.schimke.flexpress.SymbolLevel
import ee.schimke.flexpress.SymbolMotion
import ee.schimke.flexpress.SymbolMove
import ee.schimke.flexpress.SymbolOutline
import ee.schimke.flexpress.SymbolRole
import ee.schimke.flexpress.SymbolTime
import ee.schimke.flexpress.TRACK_ALPHA
import ee.schimke.flexpress.VariableTextOutlineEvaluator
import ee.schimke.flexpress.timesOfDay
import ee.schimke.flexpress.withValue
import java.time.LocalTime
import kotlinx.coroutines.delay

/**
 * Draws [symbol], an icon or one composed of several, with any of its attributes animated: any
 * [SymbolAxis], and what it shows or turns by. As in [VariableFontText], the animated values are
 * read only while drawing, so changing them neither recomposes nor lays out.
 *
 * A symbol that shows something real takes it as [value], and a clock given none follows the time
 * of day:
 * ```
 * VariableSymbol(MaterialSymbols.Schedule.showingTime(), font, 48.dp, "Clock")
 * VariableSymbol(battery.showingLevel(0f..100f), font, 48.dp, "Battery", value = { charge })
 * ```
 *
 * @param size The width and height of the symbol's box.
 * @param contentDescription What accessibility services read for it, or null when it is decorative.
 * @param value What the symbol shows, where that is one thing: a [SymbolLevel] in the units of its
 *   range, a [SymbolHeading] or [SymbolAngle] in degrees, or a [SymbolTime] in hours. A symbol that
 *   shows several takes each in [axes] instead.
 * @param axes The animated attributes, such as [SymbolAxis.Fill], each with a function giving its
 *   current value, called while drawing.
 * @param color The color of every layer [colors] does not color; [Color.Unspecified] draws black.
 * @param location Values for the attributes not in [axes], held fixed; missing axes take their
 *   defaults, missing angles 0 and missing times the time of day.
 * @param colors The color of each layer, such as by its [SymbolLayer.role] or [SymbolLayer.part],
 *   called while drawing.
 */
@Composable
public fun VariableSymbol(
  symbol: Symbol,
  font: SymbolFont,
  size: Dp,
  contentDescription: String?,
  modifier: Modifier = Modifier,
  value: (() -> Float)? = null,
  axes: Map<out SymbolAttribute, () -> Float> = emptyMap(),
  color: Color = Color.Unspecified,
  location: Map<out SymbolAttribute, Float> = emptyMap(),
  colors: (SymbolLayer) -> Color = { color.forLayer(it) },
) {
  val values = symbol.withValue(axes, location, value)
  val tags = values.keys.toList()
  val pixelSize = with(LocalDensity.current) { size.toPx() }
  val rightToLeft = LocalLayoutDirection.current == LayoutDirection.Rtl
  val outline =
    remember(symbol, font, tags, location, pixelSize, rightToLeft) {
      font.outline(symbol, tags, location, pixelSize, rightToLeft)
    }
  VariableSymbol(outline, size, contentDescription, modifier, values, color, location, colors)
}

/**
 * Draws [outline], made by [SymbolFont.outline], as the other overload does.
 *
 * @param axes A value for each of [SymbolOutline.axes] and [SymbolOutline.angles].
 * @param location Values for what the symbol shows or turns by that is not in [axes]; what else it
 *   has is already in [outline].
 */
@Composable
public fun VariableSymbol(
  outline: SymbolOutline,
  size: Dp,
  contentDescription: String?,
  modifier: Modifier = Modifier,
  axes: Map<out SymbolAttribute, () -> Float> = emptyMap(),
  color: Color = Color.Unspecified,
  location: Map<out SymbolAttribute, Float> = emptyMap(),
  colors: (SymbolLayer) -> Color = { color.forLayer(it) },
) {
  val variables = (outline.axes + outline.angles).toSet()
  require(axes.keys == variables) { "axes ${axes.keys} must be $variables" }
  val layers = remember(outline) { outline.layers.map(::LayerRenderer) }
  val sources = outline.axes.map { checkNotNull(axes[it]) }
  val values = remember(outline) { FloatArray(outline.axes.size) }
  val clocks =
    remember(outline, variables, location) { outline.timesOfDay(variables, location.keys) }
  val now = if (clocks.isEmpty()) null else rememberTimeOfDay()
  val value = { by: SymbolAttribute ->
    axes[by]?.invoke() ?: location[by] ?: if (by in clocks) now!!.floatValue else 0f
  }
  val described =
    if (contentDescription == null) Modifier
    else
      Modifier.semantics {
        this.contentDescription = contentDescription
        role = Role.Image
      }
  Layout(
    modifier =
      modifier.then(described).drawBehind {
        val em = outline.layers.first().outline.unitsPerEm.toFloat()
        val scale = size.toPx() / em
        for (i in values.indices) values[i] = sources[i]()
        for (renderer in layers) {
          val layer = renderer.layer
          renderer.path.update(values, scale)
          renderer.cuts.forEach { it.update(values, scale) }
          val fill = colors(layer)
          withTransform({
            layer.cuts.forEachIndexed { i, cut: SymbolCut ->
              // The clip stays where it was made when the canvas is moved back.
              move(cut.moves, value, em, scale, back = false)
              clipPath(
                renderer.cuts[i].path,
                if (cut.keeps) ClipOp.Intersect else ClipOp.Difference,
              )
              move(cut.moves, value, em, scale, back = true)
            }
            move(layer.moves, value, em, scale, back = false)
          }) {
            drawPath(renderer.path.path, if (fill.isSpecified) fill else Color.Black)
          }
        }
      },
  ) { _, constraints ->
    val side = size.roundToPx()
    layout(constraints.constrainWidth(side), constraints.constrainHeight(side)) {}
  }
}

private class LayerRenderer(val layer: SymbolLayer) {
  val path = VariableFontTextRenderer(VariableTextOutlineEvaluator(layer.outline))
  val cuts = layer.cuts.map { VariableFontTextRenderer(VariableTextOutlineEvaluator(it.outline)) }
}

internal fun Color.forLayer(layer: SymbolLayer): Color =
  if (layer.role != SymbolRole.Track) this
  else (if (isSpecified) this else Color.Black).let { it.copy(alpha = it.alpha * TRACK_ALPHA) }

/** The time of day in hours, changing each minute. */
@Composable
private fun rememberTimeOfDay(): FloatState {
  val time = remember { mutableFloatStateOf(timeOfDay()) }
  LaunchedEffect(time) {
    while (true) {
      time.floatValue = timeOfDay()
      delay(MINUTE_MILLIS - System.currentTimeMillis() % MINUTE_MILLIS)
    }
  }
  return time
}

private fun timeOfDay(): Float = LocalTime.now().let { it.hour + it.minute / 60f }

private const val MINUTE_MILLIS = 60_000L

private fun DrawTransform.move(
  moves: List<SymbolMove>,
  value: (SymbolAttribute) -> Float,
  em: Float,
  scale: Float,
  back: Boolean,
) {
  for (move in if (back) moves.asReversed() else moves) {
    val amount = move.amount(value(move.by))
    val at = Offset(move.x * scale, (em - move.y) * scale)
    when (move.motion) {
      SymbolMotion.Turn -> rotate(if (back) -amount else amount, at)
      SymbolMotion.Slide -> {
        val far = (if (back) -amount else amount) * scale
        translate(move.x * far, -move.y * far)
      }
      SymbolMotion.Grow -> (if (back) 1 / amount else amount).let { scale(it, it, at) }
    }
  }
}
