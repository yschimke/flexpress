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
import androidx.compose.remote.creation.compose.action.RemoteAction
import androidx.compose.remote.creation.compose.action.combinedAction
import androidx.compose.remote.creation.compose.action.valueChangeAction
import androidx.compose.remote.creation.compose.layout.RemoteComposable
import androidx.compose.remote.creation.compose.modifier.RemoteModifier
import androidx.compose.remote.creation.compose.modifier.RemoteRole
import androidx.compose.remote.creation.compose.modifier.clickable
import androidx.compose.remote.creation.compose.state.MutableRemoteBoolean
import androidx.compose.remote.creation.compose.state.RemoteAnimationSpec
import androidx.compose.remote.creation.compose.state.RemoteBoolean
import androidx.compose.remote.creation.compose.state.RemoteColor
import androidx.compose.remote.creation.compose.state.RemoteDp
import androidx.compose.remote.creation.compose.state.animateRemoteFloatAsState
import androidx.compose.remote.creation.compose.state.rc
import androidx.compose.remote.creation.compose.state.remoteTween
import androidx.compose.remote.creation.compose.state.rf
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

/**
 * Draws [symbol] as a toggle, such as a bookmark that fills when it is on. The player animates each
 * change, whether it comes from a tap or from the app.
 *
 * Where [checked] is a [MutableRemoteBoolean], a tap flips it in the document, with no need of the
 * app; [onToggle] can tell the app as well. Where it is a value that the app sets, a tap only runs
 * [onToggle], and the app answers by setting it.
 *
 * For more than one animation, or different ones for each attribute, animate your own values in the
 * `axes` of [RemoteVariableSymbol].
 *
 * @param checked Whether it is on. The first value is shown without an animation.
 * @param size The width and height of the symbol's box, which is also what can be tapped.
 * @param modifier Give it a content description here, with `semantics`.
 * @param onToggle What else a tap does, after flipping [checked].
 * @param on The attributes that change, each with its value when on. Off, each is at its value in
 *   [location], or else its default.
 * @param animationSpec How it changes: a `remoteTween`, with an easing, or a `remoteSpring`. An
 *   axis stops at its ends, so a spring only shows past them in an angle, or in an axis with room
 *   left. AndroidX's embedded Compose player draws the custom, bounce, elastic, anticipate and
 *   overshoot easings as linear.
 * @param color The color of every layer [colors] does not color.
 * @param location Values for the attributes when off, and for those that stay the same.
 * @param rightToLeft Whether the start corners are on the right.
 * @param colors The color of each layer, such as by its [SymbolLayer.role] or [SymbolLayer.part].
 */
@SuppressLint("RestrictedApi")
@Composable
@RemoteComposable
public fun RemoteVariableSymbolToggle(
  symbol: Symbol,
  font: SymbolFont,
  checked: RemoteBoolean,
  size: RemoteDp,
  modifier: RemoteModifier = RemoteModifier,
  onToggle: RemoteAction? = null,
  on: Map<out SymbolAttribute, Float> = mapOf(SymbolAxis.Fill to 1f),
  animationSpec: RemoteAnimationSpec = remoteTween(),
  color: RemoteColor = Color.Black.rc,
  location: Map<out SymbolAttribute, Float> = emptyMap(),
  rightToLeft: Boolean = false,
  colors: (SymbolLayer) -> RemoteColor = { color.forLayer(it) },
) {
  val off = font.offValues(on, location)
  val progress =
    animateRemoteFloatAsState(checked.select(1f.rf, 0f.rf), animationSpec).createReference()
  val axes = on.mapValues { (attribute, end) ->
    val start = off.getValue(attribute)
    val rising = if (end - start == 1f) progress else progress * (end - start)
    if (start == 0f) rising else rising + start
  }
  val flip = (checked as? MutableRemoteBoolean)?.let { valueChangeAction(it, it.not()) }
  val actions = listOfNotNull(flip, onToggle)
  val tapped =
    when (actions.size) {
      0 -> modifier
      1 -> modifier.clickable(actions.single(), role = RemoteRole.Checkbox)
      else ->
        modifier.clickable(combinedAction(*actions.toTypedArray()), role = RemoteRole.Checkbox)
    }
  RemoteVariableSymbol(
    symbol,
    font,
    size,
    tapped,
    axes = axes,
    color = color,
    location = location - on.keys,
    rightToLeft = rightToLeft,
    colors = colors,
  )
}
