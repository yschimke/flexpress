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
import android.content.Context
import androidx.compose.foundation.layout.size
import androidx.compose.remote.creation.compose.capture.rememberRemoteDocument
import androidx.compose.remote.creation.compose.layout.RemoteArrangement
import androidx.compose.remote.creation.compose.layout.RemoteBox
import androidx.compose.remote.creation.compose.layout.RemoteColumn
import androidx.compose.remote.creation.compose.layout.RemoteComposable
import androidx.compose.remote.creation.compose.layout.RemoteRow
import androidx.compose.remote.creation.compose.layout.RemoteTime
import androidx.compose.remote.creation.compose.modifier.RemoteModifier
import androidx.compose.remote.creation.compose.modifier.background
import androidx.compose.remote.creation.compose.modifier.fillMaxSize
import androidx.compose.remote.creation.compose.modifier.padding
import androidx.compose.remote.creation.compose.state.RemoteAnimationSpec
import androidx.compose.remote.creation.compose.state.RemoteBoolean
import androidx.compose.remote.creation.compose.state.RemoteEasing
import androidx.compose.remote.creation.compose.state.RemoteFloat
import androidx.compose.remote.creation.compose.state.rc
import androidx.compose.remote.creation.compose.state.rdp
import androidx.compose.remote.creation.compose.state.remoteSpring
import androidx.compose.remote.creation.compose.state.remoteTween
import androidx.compose.remote.creation.compose.state.rf
import androidx.compose.remote.player.compose.RemoteDocumentPlayer
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import ee.schimke.composeai.preview.AnimatedPreview
import ee.schimke.flexpress.materialsymbols.MaterialSymbols
import ee.schimke.flexpress.remote.R

/** The three dozen test icons of Material Symbols, sharp and rounded. */
internal fun Context.materialSymbols(): SymbolFont =
  SymbolFont(
    variableFont(R.raw.material_symbols_sharp),
    variableFont(R.raw.material_symbols_rounded),
  )

private val ink = Color(0xFFE3E2E6)
private val accent = Color(0xFFFFB1D0)
private val second = Color(0xFFA9C7FF)

private val gear = SymbolAngle("gear")

/** Every way to compose a symbol, each attribute following the document's own clock. */
@SuppressLint("RestrictedApi")
@Composable
@RemoteComposable
internal fun SymbolScene(font: SymbolFont) {
  val weight = mapOf(SymbolAxis.Weight to wave(100f, 700f, 4f))
  val roundness = mapOf(SymbolAxis.Roundness to wave(0f, 100f, 4f))
  val fill = mapOf(SymbolAxis.Fill to wave(0f, 1f, 4f))
  RemoteBox(RemoteModifier.fillMaxSize().background(Color(0xFF1B1B1F).rc)) {
    RemoteColumn(
      RemoteModifier.padding(8.rdp),
      verticalArrangement = RemoteArrangement.spacedBy(8.rdp),
    ) {
      // A badge in each corner; weight, roundness, both and fill moving.
      Row {
        val bell = MaterialSymbols.Notifications
        Icon(bell.badge(MaterialSymbols.AddCircle, BadgeCorner.TopStart), font, weight)
        Icon(bell.badge(MaterialSymbols.CheckCircle, BadgeCorner.TopEnd), font, roundness)
        Icon(bell.badge(MaterialSymbols.Star, BadgeCorner.BottomStart), font, weight + roundness)
        Icon(bell.badge(MaterialSymbols.Cancel, BadgeCorner.BottomEnd, BadgeSize.Large), font, fill)
      }
      Row {
        Icon(MaterialSymbols.Notifications.slash(), font, weight)
        Icon(MaterialSymbols.Folder.containing(MaterialSymbols.Star), font, fill)
        Icon(
          MaterialSymbols.Shield.containing(MaterialSymbols.Favorite).badge(MaterialSymbols.Check),
          font,
          roundness,
        )
        Icon(
          MaterialSymbols.Favorite.on(MaterialSymbols.PhotoCamera, 0.6f, 0.25f, 0.25f),
          font,
          weight,
        )
      }
      // Parts in colors of their own, and parts a clock telling the time, and a gear.
      Row {
        Icon(
          MaterialSymbols.Wifi.inParts(),
          font,
          weight,
        )
        // From nine to twelve in six seconds.
        val time = mapOf(SymbolTime() to seconds(6f) * 3f + 9f)
        Icon(MaterialSymbols.Schedule.inParts().showingTime(), font, time)
        Icon(
          MaterialSymbols.Settings.turning(gear).badge(MaterialSymbols.Bolt),
          font,
          mapOf(gear to seconds(6f) * 360f),
        )
        Icon(
          MaterialSymbols.Schedule.showingTime().badge(MaterialSymbols.Notifications),
          font,
          time,
          location = mapOf(SymbolAxis.Fill to 1f),
        )
      }
    }
  }
}

@SuppressLint("RestrictedApi")
private fun seconds(period: Float): RemoteFloat =
  (RemoteTime().ContinuousSec() % period) * (1f / period)

@Composable
@RemoteComposable
private fun Row(content: @Composable () -> Unit) =
  RemoteRow(horizontalArrangement = RemoteArrangement.spacedBy(8.rdp)) { content() }

@Composable
@RemoteComposable
private fun Icon(
  symbol: Symbol,
  font: SymbolFont,
  axes: Map<out SymbolAttribute, RemoteFloat>,
  location: Map<out SymbolAttribute, Float> = emptyMap(),
) =
  RemoteVariableSymbol(
    symbol,
    font,
    56.rdp,
    axes = axes,
    location = location,
    colors = { layer ->
      when (layer.role) {
        SymbolRole.Badge,
        SymbolRole.Inset -> accent
        SymbolRole.Level -> second
        SymbolRole.Track -> ink.copy(alpha = 0.3f)
        else ->
          if (layer.part == null || layer.part == 0) ink
          else if (layer.part == 1) second else accent
      }.rc
    },
  )

@SuppressLint("RestrictedApi")
@Preview(widthDp = 264, heightDp = 200)
@AnimatedPreview(durationMs = 6000, frameIntervalMs = 100, showCurves = false)
@Composable
fun RemoteSymbolsPreview() {
  val context = LocalContext.current
  val font = remember { context.materialSymbols() }
  val doc = rememberRemoteDocument(clock = rememberPreviewClock()) { SymbolScene(font) }
  doc.value?.let { RemoteDocumentPlayer(it, 264, 200, Modifier.size(264.dp, 200.dp)) }
}

/** Icons that show a reading, each going from empty to full and back, and clocks given no time. */
@SuppressLint("RestrictedApi")
@Composable
@RemoteComposable
internal fun ReadingScene(font: SymbolFont) {
  val percent = wave(0f, 100f, 6f)
  RemoteBox(RemoteModifier.fillMaxSize().background(Color(0xFF1B1B1F).rc)) {
    RemoteColumn(
      RemoteModifier.padding(8.rdp),
      verticalArrangement = RemoteArrangement.spacedBy(8.rdp),
    ) {
      for (icons in readings.chunked(4)) {
        Row {
          for (icon in icons) Reading(icon.showingLevel(0f..100f), font, percent)
        }
      }
      Row {
        val heading = seconds(6f) * 360f
        Reading(MaterialSymbols.AssistantNavigation.showingHeading(), font, heading)
        Reading(MaterialSymbols.NearMe.showingHeading(), font, heading)
        Reading(MaterialSymbols.Schedule.showingTime(), font)
        // The badge's level is what the value is for: the clock can do without.
        Reading(
          MaterialSymbols.Schedule.showingTime()
            .badge(MaterialSymbols.HumidityLow.showingLevel(0f..100f), size = BadgeSize.Large),
          font,
          percent,
        )
      }
    }
  }
}

private val readings =
  listOf(
    MaterialSymbols.BatteryAndroid0,
    MaterialSymbols.HumidityLow,
    MaterialSymbols.Thermometer,
    MaterialSymbols.Star,
    MaterialSymbols.Wifi,
    MaterialSymbols.SignalWifi0Bar,
    MaterialSymbols.SignalCellularAlt,
    MaterialSymbols.VolumeUp,
    MaterialSymbols.Speed,
    MaterialSymbols.Favorite,
    MaterialSymbols.Cloud,
    MaterialSymbols.Shield,
  )

@Composable
@RemoteComposable
private fun Reading(symbol: Symbol, font: SymbolFont, value: RemoteFloat? = null) =
  RemoteVariableSymbol(
    symbol,
    font,
    56.rdp,
    value = value,
    location = mapOf(SymbolAxis.Roundness to 100f),
    colors = { layer ->
      when (layer.role) {
        SymbolRole.Level -> second
        SymbolRole.Track -> ink.copy(alpha = 0.3f)
        else -> ink
      }.rc
    },
  )

@SuppressLint("RestrictedApi")
@Preview(widthDp = 264, heightDp = 264)
@AnimatedPreview(durationMs = 6000, frameIntervalMs = 100, showCurves = false)
@Composable
fun RemoteSymbolReadingsPreview() {
  val context = LocalContext.current
  val font = remember { context.materialSymbols() }
  val doc = rememberRemoteDocument(clock = rememberPreviewClock()) { ReadingScene(font) }
  doc.value?.let { RemoteDocumentPlayer(it, 264, 264, Modifier.size(264.dp, 264.dp)) }
}

/**
 * Toggles going on and off every second and a half: a tween, an easing that bounces, and springs.
 */
@SuppressLint("RestrictedApi")
@Composable
@RemoteComposable
internal fun ToggleScene(font: SymbolFont) {
  val on = (RemoteTime().ContinuousSec() % 3f).isGreaterThan(1.5f.rf)
  val tilt = SymbolAngle("tilt")
  val fill = mapOf(SymbolAxis.Fill to 1f)
  val bouncy = remoteSpring(dampingRatio = 0.3f, stiffness = 200f)
  RemoteBox(RemoteModifier.fillMaxSize().background(Color(0xFF1B1B1F).rc)) {
    RemoteRow(
      RemoteModifier.padding(8.rdp),
      horizontalArrangement = RemoteArrangement.spacedBy(8.rdp),
    ) {
      Toggle(MaterialSymbols.Bookmark, font, on, fill, remoteTween())
      Toggle(MaterialSymbols.Favorite, font, on, fill, remoteTween(800, RemoteEasing.Bounce))
      Toggle(MaterialSymbols.Star.turning(tilt), font, on, fill + (tilt to 72f), bouncy)
      Toggle(
        MaterialSymbols.Notifications.turning(tilt),
        font,
        on,
        fill + (tilt to 15f) + (SymbolAxis.Weight to 600f),
        bouncy,
      )
    }
  }
}

@Composable
@RemoteComposable
private fun Toggle(
  symbol: Symbol,
  font: SymbolFont,
  checked: RemoteBoolean,
  on: Map<out SymbolAttribute, Float>,
  spec: RemoteAnimationSpec,
) =
  RemoteVariableSymbolToggle(
    symbol,
    font,
    checked,
    56.rdp,
    on = on,
    animationSpec = spec,
    color = accent.rc,
    location = mapOf(SymbolAxis.Roundness to 100f),
  )

@SuppressLint("RestrictedApi")
@Preview(widthDp = 264, heightDp = 72)
@AnimatedPreview(durationMs = 3000, frameIntervalMs = 50, showCurves = false)
@Composable
fun RemoteSymbolTogglesPreview() {
  val context = LocalContext.current
  val font = remember { context.materialSymbols() }
  val doc = rememberRemoteDocument(clock = rememberPreviewClock()) { ToggleScene(font) }
  doc.value?.let { RemoteDocumentPlayer(it, 264, 72, Modifier.size(264.dp, 72.dp)) }
}
