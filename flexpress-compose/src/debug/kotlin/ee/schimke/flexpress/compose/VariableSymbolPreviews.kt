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

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import ee.schimke.composeai.preview.AnimatedPreview
import ee.schimke.flexpress.BadgeCorner
import ee.schimke.flexpress.BadgeSize
import ee.schimke.flexpress.LevelDirection
import ee.schimke.flexpress.Symbol
import ee.schimke.flexpress.SymbolAngle
import ee.schimke.flexpress.SymbolAttribute
import ee.schimke.flexpress.SymbolAxis
import ee.schimke.flexpress.SymbolFont
import ee.schimke.flexpress.SymbolHeading
import ee.schimke.flexpress.SymbolLayer
import ee.schimke.flexpress.SymbolLevel
import ee.schimke.flexpress.SymbolRole
import ee.schimke.flexpress.SymbolTime
import ee.schimke.flexpress.materialsymbols.MaterialSymbols

@Composable
private fun rememberMaterialSymbols(): SymbolFont {
  val sharp = rememberVariableFont(R.raw.material_symbols_sharp)
  val rounded = rememberVariableFont(R.raw.material_symbols_rounded)
  return remember(sharp, rounded) { SymbolFont(sharp, rounded) }
}

private val ink = Color(0xFF1B1B1F)
private val accent = Color(0xFFB3261E)
private val parts = listOf(ink, Color(0xFF2E5AAC), Color(0xFF3B7D3B), Color(0xFFB06000))

private fun colorOf(layer: SymbolLayer): Color =
  when (layer.role) {
    SymbolRole.Badge,
    SymbolRole.Inset -> accent
    else -> parts[(layer.part ?: 0) % parts.size]
  }

@Composable
private fun Icon(
  symbol: Symbol,
  font: SymbolFont,
  location: Map<out SymbolAttribute, Float>,
  axes: Map<out SymbolAttribute, () -> Float> = emptyMap(),
) =
  VariableSymbol(
    symbol,
    font,
    48.dp,
    contentDescription = null,
    axes = axes,
    location = location,
    colors = ::colorOf,
  )

/** Every corner at both sizes, outlined then filled, at a sharp, a half round and a round style. */
@Preview(backgroundColor = 0xffffffff, showBackground = true)
@Composable
fun SymbolBadgeCornersPreview() {
  val font = rememberMaterialSymbols()
  Column(Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
    for (size in BadgeSize.entries) {
      for (fill in listOf(0f, 1f)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          BadgeCorner.entries.forEachIndexed { i, corner ->
            Icon(
              listOf(
                  MaterialSymbols.Mail,
                  MaterialSymbols.Home,
                  MaterialSymbols.Notifications,
                  MaterialSymbols.PhotoCamera,
                )[i]
                .badge(MaterialSymbols.AddCircle, corner, size),
              font,
              mapOf(SymbolAxis.Fill to fill, SymbolAxis.Roundness to 100f * i / 3),
            )
          }
        }
      }
    }
  }
}

/**
 * Slash, container, stack, parts and a clock at ten past ten, at the lightest, default and heaviest
 * weights.
 */
@Preview(backgroundColor = 0xffffffff, showBackground = true)
@Composable
fun SymbolCompositionsPreview() {
  val font = rememberMaterialSymbols()
  val symbols =
    listOf(
      MaterialSymbols.Notifications.slash(),
      MaterialSymbols.Folder.containing(MaterialSymbols.Star),
      MaterialSymbols.Shield.containing(MaterialSymbols.Favorite).badge(MaterialSymbols.Check),
      MaterialSymbols.Favorite.on(MaterialSymbols.PhotoCamera, scale = 0.6f, x = 0.25f, y = 0.25f),
      MaterialSymbols.Wifi.inParts(),
      MaterialSymbols.Schedule.inParts().showingTime(),
    )
  Column(Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
    for (weight in listOf(100f, 400f, 700f)) {
      for (fill in listOf(0f, 1f)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          for (symbol in symbols) {
            val time = if (symbol == symbols.last()) mapOf(SymbolTime() to 10.15f) else emptyMap()
            Icon(
              symbol,
              font,
              mapOf(
                SymbolAxis.Weight to weight,
                SymbolAxis.Fill to fill,
                SymbolAxis.Roundness to 100f,
              ) + time,
            )
          }
        }
      }
    }
  }
}

/** A row for each icon that shows a level or heading, from empty to full. */
@Preview(backgroundColor = 0xffffffff, showBackground = true)
@Composable
fun SymbolReadingsPreview() {
  val font = rememberMaterialSymbols()
  val level = SymbolLevel(0f..100f)
  val levels =
    listOf(
        MaterialSymbols.BatteryAndroid0,
        MaterialSymbols.HumidityLow,
        MaterialSymbols.Thermometer,
        MaterialSymbols.Star,
        MaterialSymbols.SignalWifi0Bar,
        MaterialSymbols.Wifi,
        MaterialSymbols.SignalCellularAlt,
        MaterialSymbols.VolumeUp,
        MaterialSymbols.Speed,
      )
      .map { it.showingLevel(level) } +
      MaterialSymbols.Circle.showingLevel(level, LevelDirection.Around)
  val pointers = listOf(MaterialSymbols.AssistantNavigation, MaterialSymbols.NearMe)
  Column(Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
    for (symbol in levels + pointers.map { it.showingHeading() }) {
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        for (percent in listOf(0f, 20f, 40f, 60f, 80f, 100f)) {
          VariableSymbol(
            symbol,
            font,
            40.dp,
            contentDescription = null,
            location =
              mapOf(
                SymbolAxis.Roundness to 100f,
                if (symbol in levels) level to percent else SymbolHeading() to percent * 3,
              ),
            colors = {
              when (it.role) {
                SymbolRole.Level -> parts[2]
                SymbolRole.Track -> ink.copy(alpha = 0.2f)
                else -> ink
              }
            },
          )
        }
      }
    }
  }
}

/** Weight, roundness and fill moving, and a gear turning under an upright badge. */
@Preview(widthDp = 232, heightDp = 64, backgroundColor = 0xffffffff, showBackground = true)
@AnimatedPreview(durationMs = 3000, frameIntervalMs = 100, showCurves = false)
@Composable
fun SymbolAnimatedPreview() {
  val font = rememberMaterialSymbols()
  val transition = rememberInfiniteTransition(label = "symbol")
  val t by
    transition.animateFloat(
      0f,
      1f,
      infiniteRepeatable(tween(1500, easing = LinearEasing), RepeatMode.Reverse),
      label = "t",
    )
  val bell = MaterialSymbols.Notifications.badge(MaterialSymbols.AddCircle, BadgeCorner.TopEnd)
  Row(Modifier.padding(8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
    Icon(bell, font, emptyMap(), mapOf(SymbolAxis.Weight to { 100 + 600 * t }))
    Icon(bell, font, emptyMap(), mapOf(SymbolAxis.Roundness to { 100 * t }))
    Icon(bell, font, emptyMap(), mapOf(SymbolAxis.Fill to { t }))
    Icon(
      MaterialSymbols.Settings.turning(SymbolAngle("gear")).badge(MaterialSymbols.Bolt),
      font,
      emptyMap(),
      mapOf(SymbolAngle("gear") to { 60 * t }),
    )
  }
}
