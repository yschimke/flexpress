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
import ee.schimke.flexpress.ROUNDNESS_AXIS
import ee.schimke.flexpress.Symbol
import ee.schimke.flexpress.SymbolCut
import ee.schimke.flexpress.SymbolFont
import ee.schimke.flexpress.SymbolLayer
import ee.schimke.flexpress.SymbolOutline
import ee.schimke.flexpress.SymbolTurn
import ee.schimke.flexpress.VariableTextOutlineEvaluator

/**
 * Draws [symbol], an icon or one composed of several, with any of its attributes animated: the axes
 * of [font], [ROUNDNESS_AXIS] and the angles it is [turning][Symbol.turning] by. As in
 * [VariableFontText], the animated values are read only while drawing, so changing them neither
 * recomposes nor lays out.
 *
 * @param axes The animated attributes, by tag, each with a function giving its current value in
 *   user units (`FILL` 0 to 1, `wght` 100 to 700, [ROUNDNESS_AXIS] 0 to 100, angles in degrees
 *   clockwise), called while drawing.
 * @param size The width and height of the symbol's box.
 * @param contentDescription What accessibility services read for it, or null when it is decorative.
 * @param color The color of every layer [colors] does not color; [Color.Unspecified] draws black.
 * @param location Values for the attributes not in [axes], held fixed; missing axes take their
 *   defaults and missing angles 0.
 * @param colors The color of each layer, such as by its [SymbolLayer.role] or [SymbolLayer.part],
 *   called while drawing.
 */
@Composable
public fun VariableSymbol(
  symbol: Symbol,
  font: SymbolFont,
  axes: Map<String, () -> Float>,
  size: Dp,
  contentDescription: String?,
  modifier: Modifier = Modifier,
  color: Color = Color.Unspecified,
  location: Map<String, Float> = emptyMap(),
  colors: (SymbolLayer) -> Color = { color },
) {
  val tags = axes.keys.toList()
  val pixelSize = with(LocalDensity.current) { size.toPx() }
  val rightToLeft = LocalLayoutDirection.current == LayoutDirection.Rtl
  val outline =
    remember(symbol, font, tags, location, pixelSize, rightToLeft) {
      font.outline(symbol, tags, location, pixelSize, rightToLeft)
    }
  VariableSymbol(outline, axes, size, contentDescription, modifier, color, location, colors)
}

/**
 * Draws [outline], made by [SymbolFont.outline], as the other overload does.
 *
 * @param axes A value for each of [SymbolOutline.axes] and [SymbolOutline.angles].
 * @param location Values for the angles not in [axes]; what else it has is already in [outline].
 */
@Composable
public fun VariableSymbol(
  outline: SymbolOutline,
  axes: Map<String, () -> Float>,
  size: Dp,
  contentDescription: String?,
  modifier: Modifier = Modifier,
  color: Color = Color.Unspecified,
  location: Map<String, Float> = emptyMap(),
  colors: (SymbolLayer) -> Color = { color },
) {
  val variables = (outline.axes + outline.angles).toSet()
  require(axes.keys == variables) { "axes ${axes.keys} must be $variables" }
  val layers = remember(outline) { outline.layers.map(::LayerRenderer) }
  val sources = outline.axes.map { axes.getValue(it) }
  val values = remember(outline) { FloatArray(outline.axes.size) }
  val degrees = { tag: String -> axes[tag]?.invoke() ?: location[tag] ?: 0f }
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
              // The clip stays where it was made when the canvas is turned back.
              turn(cut.turns, degrees, em, scale, back = false)
              clipPath(renderer.cuts[i].path, ClipOp.Difference)
              turn(cut.turns, degrees, em, scale, back = true)
            }
            turn(layer.turns, degrees, em, scale, back = false)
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

private fun DrawTransform.turn(
  turns: List<SymbolTurn>,
  degrees: (String) -> Float,
  em: Float,
  scale: Float,
  back: Boolean,
) {
  for (turn in if (back) turns.asReversed() else turns) {
    val angle = degrees(turn.angle)
    val pivot = Offset(turn.pivotX * scale, (em - turn.pivotY) * scale)
    rotate(if (back) -angle else angle, pivot)
  }
}
