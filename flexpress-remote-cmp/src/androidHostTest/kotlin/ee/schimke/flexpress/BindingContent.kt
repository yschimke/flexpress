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

import androidx.compose.remote.creation.compose.layout.RemoteColumn
import androidx.compose.remote.creation.compose.state.RemoteFloat
import androidx.compose.remote.creation.compose.state.RemoteString
import androidx.compose.remote.creation.compose.state.rc
import androidx.compose.remote.creation.compose.state.rdp
import androidx.compose.remote.creation.compose.state.rememberNamedRemoteBoolean
import androidx.compose.remote.creation.compose.state.rf
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import ee.schimke.flexpress.materialsymbols.MaterialSymbols

/**
 * What the parity test draws with both bindings: written here against AndroidX's library, and
 * generated from this file against rc-players'.
 */
internal val bindingContent: List<Pair<String, @Composable () -> Unit>> =
  listOf(
    "one axis" to
      {
        RemoteVariableFontText("Hamburg", font, axes("wght" to 650f), 32.rdp, color = Color.Red.rc)
      },
    "two axes" to
      {
        RemoteVariableFontText("Wave", font, axes("wght" to 650f, "slnt" to -6f), 32.rdp)
      },
    "changing text" to
      {
        RemoteVariableFontText(live(), CHARACTERS, 5, font, axes("wght" to 650f), 32.rdp)
      },
    "changing text of constant width" to
      {
        RemoteVariableFontText(live(), CHARACTERS, 5, font, axes("GRAD" to 100f), 32.rdp)
      },
    "two texts sharing glyphs" to
      {
        val glyphs = rememberVariableFontGlyphs(font, CHARACTERS, axes("wght" to 650f))
        RemoteColumn {
          RemoteVariableFontText(live(), 5, glyphs, 32.rdp)
          RemoteVariableFontText(live(), 5, glyphs, 20.rdp)
        }
      },
    "symbol" to
      {
        RemoteVariableSymbol(
          MaterialSymbols.Schedule.badge(MaterialSymbols.Bolt),
          materialSymbols,
          64.rdp,
          axes = mapOf(SymbolAxis.Fill to 0.5f.rf * 1f),
        )
      },
    "symbol toggle" to
      {
        RemoteVariableSymbolToggle(
          MaterialSymbols.Favorite,
          materialSymbols,
          rememberNamedRemoteBoolean("on", true),
          64.rdp,
        )
      },
    "baseline wave" to
      {
        RemoteVariableFontBaselineWaveText(live(), 5, glyphs(), 24.rdp, phase = 1f.rf)
      },
    "range wave" to
      {
        RemoteVariableFontRangeWaveText(
          live(),
          CHARACTERS,
          5,
          font,
          mapOf("wght" to 200f),
          mapOf("wght" to 900f),
          center = 0.5f.rf,
          fontSize = 24.rdp,
        )
      },
    "kinetic cascade" to
      {
        RemoteVariableFontKineticCascadeText(
          live(),
          CHARACTERS,
          5,
          font,
          progress = 0.3f.rf,
          fontSize = 24.rdp,
        )
      },
    "wiggly" to
      {
        RemoteVariableFontWigglyText(
          live(),
          CHARACTERS,
          5,
          font,
          mapOf("wght" to 300f),
          mapOf("wght" to 800f),
          timeSeconds = 0.5f.rf,
          fontSize = 24.rdp,
        )
      },
    "trim path" to
      {
        RemoteVariableFontTrimPathText(live(), 5, glyphs(), 24.rdp, endFraction = 0.7f.rf)
      },
    "echo" to
      {
        RemoteVariableFontEchoText(live(), 5, listOf(glyphs(), glyphs(500f)), 24.rdp)
      },
    "glitch" to
      {
        RemoteVariableFontGlitchText(live(), 5, glyphs(), 24.rdp, time = 0.4f.rf)
      },
    "shimmer" to
      {
        RemoteVariableFontShimmerText(live(), 5, glyphs(), 24.rdp, sweepProgress = 0.5f.rf)
      },
    "neon" to { RemoteVariableFontNeonText(live(), 5, glyphs(), 24.rdp) },
    "emboss" to
      {
        RemoteVariableFontEmbossText(
          live(),
          5,
          glyphs(),
          24.rdp,
          lightAngleDegrees = (-135f).rf,
        )
      },
    "curved" to
      {
        RemoteVariableFontCurvedText(live(), 5, glyphs(), 20.rdp, 36.rdp)
      },
    "wave warp" to
      {
        RemoteVariableFontWaveWarpText(live(), 5, glyphs(), 24.rdp, phase = 1f.rf)
      },
    "path warp" to
      {
        val path =
          Path().apply {
            moveTo(0f, 20f)
            quadraticTo(60f, -10f, 120f, 20f)
          }
        RemoteVariableFontPathWarpText(live(), 5, glyphs(), 20.rdp, path)
      },
  )

private val font
  get() = testFonts[1].font // Roboto Flex

/** Named, so that the player keeps the axes as expressions of something that can change. */
private fun axes(vararg values: Pair<String, Float>): Map<String, RemoteFloat> =
  values.associate { (tag, value) ->
    tag to RemoteFloat.createNamedRemoteFloat("axis.$tag", value)
  }

private fun live() = RemoteString.createNamedRemoteString("text", "12:34")

@Composable
private fun glyphs(weight: Float = 700f) =
  rememberVariableFontGlyphs(font, CHARACTERS, mapOf("wght" to weight.rf * 1f))

private const val CHARACTERS = "0123456789:"
