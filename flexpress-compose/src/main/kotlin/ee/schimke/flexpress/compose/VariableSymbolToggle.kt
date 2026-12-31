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

import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.selection.toggleable
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import ee.schimke.flexpress.Symbol
import ee.schimke.flexpress.SymbolAttribute
import ee.schimke.flexpress.SymbolAxis
import ee.schimke.flexpress.SymbolFont
import ee.schimke.flexpress.SymbolLayer
import ee.schimke.flexpress.offValues

/**
 * Draws [symbol] as a toggle, such as a bookmark that fills when it is on, animating each change of
 * [checked]. The animation only redraws: it neither recomposes nor lays out.
 *
 * For more than one animation, or different ones for each attribute, animate your own values in the
 * `axes` of [VariableSymbol].
 *
 * @param checked Whether it is on. The first value is shown without an animation.
 * @param onCheckedChange Called with the new value when it is tapped, or null where something
 *   around it, such as an `IconToggleButton`, takes the tap.
 * @param size The width and height of the symbol's box, which is also what can be tapped.
 * @param contentDescription What accessibility services read for it, or null when it is decorative.
 * @param enabled Whether it can be tapped.
 * @param on The attributes that change, each with its value when on. Off, each is at its value in
 *   [location], or else its default.
 * @param animationSpec How it changes. An axis stops at its ends, so a spring only shows past them
 *   in an angle, or in an axis with room left.
 * @param color The color of every layer [colors] does not color; [Color.Unspecified] draws black.
 * @param location Values for the attributes when off, and for those that stay the same.
 * @param colors The color of each layer, such as by its [SymbolLayer.role] or [SymbolLayer.part],
 *   called while drawing.
 */
@Composable
public fun VariableSymbolToggle(
  symbol: Symbol,
  font: SymbolFont,
  checked: Boolean,
  onCheckedChange: ((Boolean) -> Unit)?,
  size: Dp,
  contentDescription: String?,
  modifier: Modifier = Modifier,
  enabled: Boolean = true,
  on: Map<out SymbolAttribute, Float> = mapOf(SymbolAxis.Fill to 1f),
  animationSpec: AnimationSpec<Float> = spring(stiffness = Spring.StiffnessMediumLow),
  color: Color = Color.Unspecified,
  location: Map<out SymbolAttribute, Float> = emptyMap(),
  colors: (SymbolLayer) -> Color = { color.forLayer(it) },
) {
  val off = font.offValues(on, location)
  val progress = animateFloatAsState(if (checked) 1f else 0f, animationSpec, label = "toggle")
  val axes = on.mapValues { (attribute, end) ->
    val start = off.getValue(attribute);
    { start + (end - start) * progress.value }
  }
  val tapped =
    if (onCheckedChange == null) modifier
    else
      modifier
        .toggleable(
          checked,
          enabled = enabled,
          role = Role.Checkbox,
          onValueChange = onCheckedChange,
        )
        .then(
          if (contentDescription == null) Modifier
          else Modifier.semantics { this.contentDescription = contentDescription },
        )
  VariableSymbol(
    symbol,
    font,
    size,
    contentDescription.takeIf { onCheckedChange == null },
    tapped,
    axes = axes,
    color = color,
    location = location - on.keys,
    colors = colors,
  )
}
