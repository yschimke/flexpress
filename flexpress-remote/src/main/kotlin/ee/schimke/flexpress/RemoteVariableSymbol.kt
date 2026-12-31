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
import androidx.compose.remote.creation.compose.modifier.RemoteModifier
import androidx.compose.remote.creation.compose.modifier.height
import androidx.compose.remote.creation.compose.modifier.width
import androidx.compose.remote.creation.compose.state.RemoteColor
import androidx.compose.remote.creation.compose.state.RemoteDp
import androidx.compose.remote.creation.compose.state.RemoteFloat
import androidx.compose.remote.creation.compose.state.RemotePaint
import androidx.compose.remote.creation.compose.state.rc
import androidx.compose.remote.creation.compose.state.rf
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

/**
 * Draws [symbol], an icon or one composed of several, with any of its attributes driven by
 * [RemoteFloat]s, without the player ever loading a font.
 *
 * Each attribute, a [SymbolAxis], a [SymbolAngle] or a [SymbolTime], can be a value the player
 * evaluates, in [axes], or fixed as the document is made, in [location]. What is fixed costs the
 * document nothing. One axis that moves is a tween between whole outlines; several are an
 * expression per coordinate, which is larger; an angle is one rotation.
 *
 * @param axes The attributes that move, such as [SymbolAxis.Fill], each with its value.
 * @param size The width and height of the symbol's box.
 * @param color The color of every layer [colors] does not color.
 * @param location Values for the attributes not in [axes], held fixed; missing axes take their
 *   defaults and missing angles and times 0.
 * @param rightToLeft Whether the start corners are on the right.
 * @param colors The color of each layer, such as by its [SymbolLayer.role] or [SymbolLayer.part].
 */
@Composable
@RemoteComposable
public fun RemoteVariableSymbol(
  symbol: Symbol,
  font: SymbolFont,
  axes: Map<out SymbolAttribute, RemoteFloat>,
  size: RemoteDp,
  modifier: RemoteModifier = RemoteModifier,
  color: RemoteColor = Color.Black.rc,
  location: Map<out SymbolAttribute, Float> = emptyMap(),
  rightToLeft: Boolean = false,
  colors: (SymbolLayer) -> RemoteColor = { color },
) {
  val outline =
    font.outline(symbol, axes.keys.toList(), location, constantPixelSize(size), rightToLeft)
  RemoteVariableSymbol(outline, axes, size, modifier, color, location, colors)
}

/**
 * Draws [outline], made by [SymbolFont.outline] now or ahead of time, as the other overload does.
 *
 * @param axes A value for each of [SymbolOutline.axes] and [SymbolOutline.angles].
 * @param location Values for the angles not in [axes]; what else it has is already in [outline].
 */
@SuppressLint("RestrictedApi")
@Composable
@RemoteComposable
public fun RemoteVariableSymbol(
  outline: SymbolOutline,
  axes: Map<out SymbolAttribute, RemoteFloat>,
  size: RemoteDp,
  modifier: RemoteModifier = RemoteModifier,
  color: RemoteColor = Color.Black.rc,
  location: Map<out SymbolAttribute, Float> = emptyMap(),
  colors: (SymbolLayer) -> RemoteColor = { color },
) {
  val variables = (outline.axes + outline.angles).toSet()
  require(axes.keys == variables) { "axes ${axes.keys} must be $variables" }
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
        // The clip stays where it was made when the canvas is turned back.
        turn(cut.turns, axes, location, back = false)
        writer.clipOutside(cut)
        turn(cut.turns, axes, location, back = true)
      }
      turn(layer.turns, axes, location, back = false)
      writer.draw(layer.outline, RemotePaint { this.color = colors(layer) })
      remoteCanvas.restore()
    }
    remoteCanvas.restore()
  }
}

@SuppressLint("RestrictedApi")
private fun RemoteDrawScope.turn(
  turns: List<SymbolTurn>,
  axes: Map<out SymbolAttribute, RemoteFloat>,
  location: Map<out SymbolAttribute, Float>,
  back: Boolean,
) {
  for (turn in if (back) turns.asReversed() else turns) {
    // The canvas has y up here, so clockwise is negative.
    val direction = if (back) 1f else -1f
    val fixed = turn.degrees(location[turn.by] ?: 0f)
    val degrees =
      axes[turn.by]?.let {
        val scaled = it * (turn.scale * direction)
        if (turn.offset == 0f) scaled else scaled + turn.offset * direction
      } ?: if (fixed == 0f) continue else (fixed * direction).rf
    remoteCanvas.rotate(degrees, turn.pivotX.rf, turn.pivotY.rf)
  }
}
