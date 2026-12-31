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
  )

private val font
  get() = testFonts[1].font // Roboto Flex

/** Named, so that the player keeps the axes as expressions of something that can change. */
private fun axes(vararg values: Pair<String, Float>): Map<String, RemoteFloat> =
  values.associate { (tag, value) ->
    tag to RemoteFloat.createNamedRemoteFloat("axis.$tag", value)
  }

private fun live() = RemoteString.createNamedRemoteString("text", "12:34")

private const val CHARACTERS = "0123456789:"
