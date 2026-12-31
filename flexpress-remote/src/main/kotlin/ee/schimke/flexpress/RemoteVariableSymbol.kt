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

package ee.schimke.flexpress

import android.annotation.SuppressLint
import androidx.compose.remote.creation.compose.layout.RemoteCanvas
import androidx.compose.remote.creation.compose.layout.RemoteComposable
import androidx.compose.remote.creation.compose.layout.RemoteDrawScope
import androidx.compose.remote.creation.compose.layout.RemoteTime
import androidx.compose.remote.creation.compose.modifier.RemoteModifier
import androidx.compose.remote.creation.compose.modifier.height
import androidx.compose.remote.creation.compose.modifier.width
import androidx.compose.remote.creation.compose.state.RemoteColor
import androidx.compose.remote.creation.compose.state.RemoteDp
import androidx.compose.remote.creation.compose.state.RemoteFloat
import androidx.compose.remote.creation.compose.state.RemotePaint
import androidx.compose.remote.creation.compose.state.max
import androidx.compose.remote.creation.compose.state.min
import androidx.compose.remote.creation.compose.state.rc
import androidx.compose.remote.creation.compose.state.rf
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

/**
 * Draws [symbol], an icon or one composed of several, with any of its attributes driven by
 * [RemoteFloat]s, without the player ever loading a font.
 *
 * A symbol that shows something real takes it as [value], and a clock given none follows the
 * player's own:
 * ```
 * RemoteVariableSymbol(MaterialSymbols.Schedule.showingTime(), font, 48.rdp)
 * RemoteVariableSymbol(battery.showingLevel(0f..100f), font, 48.rdp, value = charge)
 * ```
 *
 * Each attribute, a [SymbolAxis] or something the symbol shows or turns by, can be a value the
 * player evaluates, in [axes], or fixed as the document is made, in [location]. What is fixed costs
 * the document nothing. One axis that moves is a tween between whole outlines; several are an
 * expression per coordinate, which is larger; an angle, time, level or heading is one move of the
 * canvas.
 *
 * @param size The width and height of the symbol's box.
 * @param value What the symbol shows, where that is one thing: a [SymbolLevel] in the units of its
 *   range, a [SymbolHeading] or [SymbolAngle] in degrees, or a [SymbolTime] in hours. A symbol that
 *   shows several takes each in [axes] instead.
 * @param axes The attributes that move, such as [SymbolAxis.Fill], each with its value.
 * @param color The color of every layer [colors] does not color.
 * @param location Values for the attributes not in [axes], held fixed; missing axes take their
 *   defaults, missing angles 0 and missing times the time of day.
 * @param rightToLeft Whether the start corners are on the right.
 * @param colors The color of each layer, such as by its [SymbolLayer.role] or [SymbolLayer.part].
 */
@Composable
@RemoteComposable
public fun RemoteVariableSymbol(
  symbol: Symbol,
  font: SymbolFont,
  size: RemoteDp,
  modifier: RemoteModifier = RemoteModifier,
  value: RemoteFloat? = null,
  axes: Map<out SymbolAttribute, RemoteFloat> = emptyMap(),
  color: RemoteColor = Color.Black.rc,
  location: Map<out SymbolAttribute, Float> = emptyMap(),
  rightToLeft: Boolean = false,
  colors: (SymbolLayer) -> RemoteColor = { color.forLayer(it) },
) {
  val values = symbol.withValue(axes, location, value)
  val outline =
    font.outline(symbol, values.keys.toList(), location, constantPixelSize(size), rightToLeft)
  RemoteVariableSymbol(outline, size, modifier, values, color, location, colors)
}

/**
 * Draws [outline], made by [SymbolFont.outline] now or ahead of time, as the other overload does.
 *
 * @param axes A value for each of [SymbolOutline.axes] and [SymbolOutline.angles].
 * @param location Values for what the symbol shows or turns by that is not in [axes]; what else it
 *   has is already in [outline].
 */
@SuppressLint("RestrictedApi")
@Composable
@RemoteComposable
public fun RemoteVariableSymbol(
  outline: SymbolOutline,
  size: RemoteDp,
  modifier: RemoteModifier = RemoteModifier,
  axes: Map<out SymbolAttribute, RemoteFloat> = emptyMap(),
  color: RemoteColor = Color.Black.rc,
  location: Map<out SymbolAttribute, Float> = emptyMap(),
  colors: (SymbolLayer) -> RemoteColor = { color.forLayer(it) },
) {
  val variables = (outline.axes + outline.angles).toSet()
  require(axes.keys == variables) { "axes ${axes.keys} must be $variables" }
  val values = axes + outline.timesOfDay(axes.keys, location.keys).associateWith { timeOfDay() }
  val pixelSize = constantPixelSize(size)
  RemoteCanvas(modifier = modifier.width(size).height(size)) {
    val em = outline.layers.first().outline.unitsPerEm
    val scale = fontScale(size, pixelSize, em)
    val writer =
      RemoteOutlineWriter(
        this,
        outline.axes.associate { it.tag to checkNotNull(axes[it]) },
      )
    remoteCanvas.save()
    remoteCanvas.translate(0f.rf, scale * em.toFloat())
    remoteCanvas.scale(scale, -scale)
    for (layer in outline.layers) {
      remoteCanvas.save()
      for (cut in layer.cuts) {
        // The clip stays where it was made when the canvas is moved back.
        move(cut.moves, values, location, back = false)
        writer.clip(cut)
        move(cut.moves, values, location, back = true)
      }
      move(layer.moves, values, location, back = false)
      writer.draw(layer.outline, RemotePaint { this.color = colors(layer) })
      remoteCanvas.restore()
    }
    remoteCanvas.restore()
  }
}

/**
 * The player's time of day, in hours. Its minutes count from midnight, whatever [RemoteTime] says.
 */
@SuppressLint("RestrictedApi") private fun timeOfDay(): RemoteFloat = RemoteTime().Minutes() / 60f

@SuppressLint("RestrictedApi")
internal fun RemoteColor.forLayer(layer: SymbolLayer): RemoteColor =
  if (layer.role == SymbolRole.Track) copy(alpha = alpha * TRACK_ALPHA) else this

@SuppressLint("RestrictedApi")
private fun RemoteDrawScope.move(
  moves: List<SymbolMove>,
  axes: Map<out SymbolAttribute, RemoteFloat>,
  location: Map<out SymbolAttribute, Float>,
  back: Boolean,
) {
  for (move in if (back) moves.asReversed() else moves) {
    val amount = axes[move.by]?.let(move::amount) ?: move.amount(location[move.by] ?: 0f).rf
    val x = move.x
    val y = move.y
    when (move.motion) {
      // The canvas has y up here, so clockwise is negative.
      SymbolMotion.Turn -> remoteCanvas.rotate(if (back) amount else -amount, x.rf, y.rf)
      SymbolMotion.Slide -> {
        val sign = if (back) -1f else 1f
        remoteCanvas.translate(amount * (x * sign), amount * (y * sign))
      }
      SymbolMotion.Grow -> {
        val scale = if (back) 1f.rf / amount else amount
        remoteCanvas.scale(scale, scale, x.rf, y.rf)
      }
    }
  }
}

/** [SymbolMove.amount] where the player evaluates it. */
@SuppressLint("RestrictedApi")
private fun SymbolMove.amount(value: RemoteFloat): RemoteFloat {
  var amount = if (scale == 1f) value else value * scale
  if (offset != 0f) amount += offset
  if (least != Float.NEGATIVE_INFINITY) amount = max(amount, least.rf)
  if (most != Float.POSITIVE_INFINITY) amount = min(amount, most.rf)
  return amount
}
