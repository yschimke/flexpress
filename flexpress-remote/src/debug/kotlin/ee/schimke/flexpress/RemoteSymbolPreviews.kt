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
import androidx.compose.remote.creation.compose.state.RemoteFloat
import androidx.compose.remote.creation.compose.state.rc
import androidx.compose.remote.creation.compose.state.rdp
import androidx.compose.remote.player.compose.RemoteDocumentPlayer
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import ee.schimke.composeai.preview.AnimatedPreview
import ee.schimke.flexpress.remote.R

/** The two dozen test icons of Material Symbols, sharp and rounded. */
internal fun Context.materialSymbols(): SymbolFont =
  SymbolFont(
    variableFont(R.raw.material_symbols_sharp),
    variableFont(R.raw.material_symbols_rounded),
  )

private val ink = Color(0xFFE3E2E6)
private val accent = Color(0xFFFFB1D0)
private val second = Color(0xFFA9C7FF)

/** Every way to compose a symbol, each attribute following the document's own clock. */
@Composable
@RemoteComposable
internal fun SymbolScene(font: SymbolFont) {
  val weight = mapOf("wght" to wave(100f, 700f, 4f))
  val roundness = mapOf(ROUNDNESS_AXIS to wave(0f, 100f, 4f))
  val fill = mapOf("FILL" to wave(0f, 1f, 4f))
  RemoteBox(RemoteModifier.fillMaxSize().background(Color(0xFF1B1B1F).rc)) {
    RemoteColumn(
      RemoteModifier.padding(8.rdp),
      verticalArrangement = RemoteArrangement.spacedBy(8.rdp),
    ) {
      // A badge in each corner; weight, roundness, both and fill moving.
      Row {
        val bell = Symbol("notifications")
        Icon(bell.badge("add_circle", BadgeCorner.TopStart), font, weight)
        Icon(bell.badge("check_circle", BadgeCorner.TopEnd), font, roundness)
        Icon(bell.badge("star", BadgeCorner.BottomStart), font, weight + roundness)
        Icon(bell.badge("cancel", BadgeCorner.BottomEnd, BadgeSize.Large), font, fill)
      }
      Row {
        Icon(Symbol("notifications").slash(), font, weight)
        Icon(Symbol("folder").containing("star"), font, fill)
        Icon(Symbol("shield").containing("favorite").badge("check"), font, roundness)
        Icon(Symbol("favorite").on(Symbol("photo_camera"), 0.6f, 0.25f, 0.25f), font, weight)
      }
      // Parts in colors of their own, and parts that turn.
      Row {
        Icon(
          Symbol("wifi").inParts(),
          font,
          weight,
        )
        Icon(Symbol("schedule").inParts().turning("hands", part = 1), font, turn("hands", 6f))
        Icon(Symbol("settings").turning("gear").badge("bolt"), font, turn("gear", 6f))
        Icon(
          Symbol("schedule").turning("hands", part = 1),
          font,
          turn("hands", 6f),
          location = mapOf("FILL" to 1f),
        )
      }
    }
  }
}

@SuppressLint("RestrictedApi")
private fun turn(tag: String, seconds: Float): Map<String, RemoteFloat> =
  mapOf(tag to (RemoteTime().ContinuousSec() % seconds) * (360f / seconds))

@Composable
@RemoteComposable
private fun Row(content: @Composable () -> Unit) =
  RemoteRow(horizontalArrangement = RemoteArrangement.spacedBy(8.rdp)) { content() }

@Composable
@RemoteComposable
private fun Icon(
  symbol: Symbol,
  font: SymbolFont,
  axes: Map<String, RemoteFloat>,
  location: Map<String, Float> = emptyMap(),
) =
  RemoteVariableSymbol(
    symbol,
    font,
    axes,
    56.rdp,
    location = location,
    colors = { layer ->
      when (layer.role) {
        SymbolRole.Badge,
        SymbolRole.Inset -> accent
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
