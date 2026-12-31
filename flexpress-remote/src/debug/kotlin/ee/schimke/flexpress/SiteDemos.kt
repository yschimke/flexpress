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
import androidx.compose.remote.creation.compose.action.valueChangeAction
import androidx.compose.remote.creation.compose.layout.RemoteAlignment
import androidx.compose.remote.creation.compose.layout.RemoteArrangement
import androidx.compose.remote.creation.compose.layout.RemoteBox
import androidx.compose.remote.creation.compose.layout.RemoteComposable
import androidx.compose.remote.creation.compose.layout.RemoteRow
import androidx.compose.remote.creation.compose.modifier.RemoteModifier
import androidx.compose.remote.creation.compose.modifier.clickable
import androidx.compose.remote.creation.compose.modifier.fillMaxSize
import androidx.compose.remote.creation.compose.modifier.padding
import androidx.compose.remote.creation.compose.state.MutableRemoteBoolean
import androidx.compose.remote.creation.compose.state.MutableRemoteFloat
import androidx.compose.remote.creation.compose.state.animateRemoteFloatAsState
import androidx.compose.remote.creation.compose.state.clamp
import androidx.compose.remote.creation.compose.state.rc
import androidx.compose.remote.creation.compose.state.rdp
import androidx.compose.remote.creation.compose.state.rememberNamedRemoteFloat
import androidx.compose.remote.creation.compose.state.rememberNamedRemoteString
import androidx.compose.remote.creation.compose.state.remoteTween
import androidx.compose.remote.creation.compose.state.rf
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.tooling.preview.PreviewParameter
import androidx.compose.ui.tooling.preview.PreviewParameterProvider
import androidx.compose.ui.unit.dp
import ee.schimke.flexpress.materialsymbols.MaterialSymbols
import ee.schimke.flexpress.remote.R

/**
 * The documents that the web site plays live (`site/`). `SiteDemosTest` writes each to
 * `build/site-demos`, with its controls, and the site shows the source between a demo's `region`
 * comments beside it, so neither can fall behind the code.
 */
internal val siteDemos: List<SiteDemo> =
  listOf(
    SiteDemo(
      "hero",
      "The word Flexpress, its weight and width following the sliders",
      640,
      150,
      axis("wght", "Weight", 100f, 1000f, 820f),
      axis("wdth", "Width", 25f, 151f, 100f),
    ) {
      HeroDemo(it.robotoFlex)
    },
    SiteDemo(
      "axes",
      "The word Variable, with sliders for weight, width and slant",
      560,
      130,
      axis("wght", "Weight", 100f, 1000f, 400f),
      axis("wdth", "Width", 25f, 151f, 100f),
      axis("slnt", "Slant", -10f, 0f, 0f),
    ) {
      AxesDemo(it.robotoFlex)
    },
    SiteDemo(
      "roundness",
      "The word Rounder, with sliders for roundness and weight",
      560,
      130,
      axis("ROND", "Roundness", 0f, 100f, 100f),
      axis("wght", "Weight", 100f, 1000f, 700f),
    ) {
      RoundnessDemo(it.googleSansFlex)
    },
    SiteDemo(
      "casual",
      "The word Recursive, with sliders for casual and weight",
      560,
      130,
      axis("CASL", "Casual", 0f, 1f, 1f, step = 0.01f),
      axis("wght", "Weight", 300f, 1000f, 600f),
    ) {
      CasualDemo(it.recursive)
    },
    SiteDemo(
      "arabic",
      "Arabic text with vowel marks, with a slider for weight",
      560,
      130,
      axis("wght", "Weight", 100f, 900f, 500f),
    ) {
      ArabicDemo(it.arabic)
    },
    SiteDemo(
      "typed",
      "The text you type, with a slider for its weight",
      560,
      110,
      SiteControl.Text("text", "Text", TYPED_CHARACTERS, TYPED_LENGTH, "TYPE HERE"),
      axis("wght", "Weight", 100f, 1000f, 700f),
    ) {
      TypedDemo(it.robotoFlex)
    },
    SiteDemo(
      "badges",
      "A bell with a badge, a crossed-out bell and a folder holding a star",
      400,
      120,
      SiteControl.Range("fill", "Fill", 0f, 1f, 0f, 0.01f),
      axis("weight", "Weight", 100f, 700f, 400f),
      axis("roundness", "Roundness", 0f, 100f, 100f),
    ) {
      BadgesDemo(it.symbols)
    },
    SiteDemo(
      "levels",
      "A battery, a drop, Wi-Fi and a speedometer showing the slider's value",
      400,
      100,
      axis("level", "Level", 0f, 100f, 60f),
    ) {
      LevelsDemo(it.symbols)
    },
    SiteDemo(
      "clock",
      "A clock set by the slider, and one that shows the time now",
      260,
      120,
      SiteControl.Range("hours", "Hours", 0f, 12f, 10.15f, 0.05f),
    ) {
      ClockDemo(it.symbols)
    },
    SiteDemo(
      "toggles",
      "A bookmark, a heart and a star. Tap one to fill or empty it.",
      320,
      100,
      moves = false,
    ) {
      TogglesDemo(it.symbols)
    },
    SiteDemo(
      "stepper",
      "Minus and plus buttons on each side of a battery",
      320,
      110,
      moves = false,
    ) {
      StepperDemo(it.symbols)
    },
    SiteDemo("symbols", "Icons with badges, slashes and turning parts", 264, 200) {
      SymbolScene(it.symbols)
    },
    SiteDemo("readings", "Icons going from empty to full, and arrows turning", 264, 264) {
      ReadingScene(it.symbols)
    },
    SiteDemo("curved-clock", "A clock's digits bent around a circle", 224, 224) {
      Stage { CurvedClock(it.robotoFlex, fontSize = 44.rdp, radius = 62.rdp) }
    },
    effect("baseline-wave", "Digits riding a wave") { BaselineWaveEffect(it) },
    effect("wave-warp", "Digits rippling like water") { WaveWarpEffect(it) },
    effect("range-wave", "Weight sweeping through the digits") { RangeWaveEffect(it) },
    effect("kinetic-cascade", "Digits hopping one after another") { KineticCascadeEffect(it) },
    effect("wiggly", "Digits shaking like a hand-drawn cartoon") { WigglyEffect(it) },
    effect("trim-path", "Digits drawing their own outlines") { TrimPathEffect(it) },
    effect("echo", "Digits with trailing copies of themselves") { EchoEffect(it) },
    effect("glitch", "Digits splitting into red, green and blue") { GlitchEffect(it) },
    effect("shimmer", "A bright band sweeping across the digits") { ShimmerEffect(it) },
    effect("neon", "Digits glowing like a neon sign") { NeonEffect(it) },
    effect("emboss", "Raised digits with the light moving around them") { EmbossEffect(it) },
    effect("path-warp", "Digits running along a curve", 340, 150) { PathWarpEffect(it) },
  )

/** One document on the site: [width] by [height] dp, with the named values in [controls]. */
internal class SiteDemo(
  val name: String,
  /** What it shows, for someone who cannot see it. */
  val description: String,
  val width: Int,
  val height: Int,
  vararg val controls: SiteControl,
  /** Whether it animates by itself, so the page offers to pause it. */
  val moves: Boolean = controls.isEmpty(),
  val content: @Composable @RemoteComposable (SiteFonts) -> Unit,
) {
  override fun toString(): String = name
}

/** A named value of a document that the page changes. */
internal sealed interface SiteControl {
  val name: String
  val label: String

  class Range(
    override val name: String,
    override val label: String,
    val min: Float,
    val max: Float,
    val value: Float,
    val step: Float,
  ) : SiteControl

  class Text(
    override val name: String,
    override val label: String,
    val characters: String,
    val maxLength: Int,
    val value: String,
  ) : SiteControl
}

private fun axis(
  name: String,
  label: String,
  min: Float,
  max: Float,
  value: Float,
  step: Float = 1f,
) = SiteControl.Range(name, label, min, max, value, step)

private fun effect(
  name: String,
  description: String,
  width: Int = 200,
  height: Int = 80,
  content: @Composable @RemoteComposable (VariableFont) -> Unit,
) = SiteDemo(name, description, width, height) { Stage { content(it.robotoFlex) } }

/** The test fonts the demos use. */
internal class SiteFonts(context: Context) {
  val robotoFlex = context.variableFont(R.raw.roboto_flex)
  val googleSansFlex = context.variableFont(R.raw.google_sans_flex_wght_rond)
  val recursive = context.variableFont(R.raw.recursive)
  val arabic = context.variableFont(R.raw.noto_sans_arabic)
  val symbols = context.materialSymbols()
}

private val ink = Color(0xFFF4F1EA)
private val pink = Color(0xFFFFB1D0)
private val blue = Color(0xFFA9C7FF)

@Composable
@RemoteComposable
private fun Stage(
  alignment: RemoteAlignment = RemoteAlignment.Center,
  content: @Composable @RemoteComposable () -> Unit,
) = RemoteBox(RemoteModifier.fillMaxSize(), contentAlignment = alignment) { content() }

@Composable
@RemoteComposable
private fun Icons(content: @Composable @RemoteComposable () -> Unit) = Stage {
  RemoteRow(
    horizontalArrangement = RemoteArrangement.spacedBy(20.rdp),
    verticalAlignment = RemoteAlignment.CenterVertically,
  ) {
    content()
  }
}

// region hero
@Composable
@RemoteComposable
private fun HeroDemo(robotoFlex: VariableFont) =
  Stage(RemoteAlignment.CenterStart) {
    RemoteVariableFontText(
      "Flexpress",
      robotoFlex,
      mapOf(
        "wght" to rememberNamedRemoteFloat("wght", 820f.rf),
        "wdth" to rememberNamedRemoteFloat("wdth", 100f.rf),
      ),
      fontSize = 104.rdp,
      color = Color(0xFF14110B).rc,
    )
  }

// endregion

// region axes
@Composable
@RemoteComposable
private fun AxesDemo(robotoFlex: VariableFont) = Stage {
  RemoteVariableFontText(
    "Variable",
    robotoFlex,
    mapOf(
      "wght" to rememberNamedRemoteFloat("wght", 400f.rf),
      "wdth" to rememberNamedRemoteFloat("wdth", 100f.rf),
      "slnt" to rememberNamedRemoteFloat("slnt", 0f.rf),
    ),
    fontSize = 88.rdp,
    color = ink.rc,
  )
}

// endregion

// region roundness
@Composable
@RemoteComposable
private fun RoundnessDemo(googleSansFlex: VariableFont) = Stage {
  RemoteVariableFontText(
    "Rounder",
    googleSansFlex,
    mapOf(
      "ROND" to rememberNamedRemoteFloat("ROND", 100f.rf),
      "wght" to rememberNamedRemoteFloat("wght", 700f.rf),
    ),
    fontSize = 88.rdp,
    color = pink.rc,
  )
}

// endregion

// region casual
@Composable
@RemoteComposable
private fun CasualDemo(recursive: VariableFont) = Stage {
  RemoteVariableFontText(
    "Recursive",
    recursive,
    mapOf(
      "CASL" to rememberNamedRemoteFloat("CASL", 1f.rf),
      "wght" to rememberNamedRemoteFloat("wght", 600f.rf),
    ),
    fontSize = 80.rdp,
    color = blue.rc,
  )
}

// endregion

// region arabic
@Composable
@RemoteComposable
private fun ArabicDemo(notoSansArabic: VariableFont) = Stage {
  RemoteVariableFontText(
    "السَّلَامُ عَلَيْكُمْ",
    notoSansArabic,
    mapOf("wght" to rememberNamedRemoteFloat("wght", 500f.rf)),
    fontSize = 64.rdp,
    color = ink.rc,
  )
}

// endregion

private const val TYPED_CHARACTERS = "ABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789 !?&"
private const val TYPED_LENGTH = 12

// region typed
@Composable
@RemoteComposable
private fun TypedDemo(robotoFlex: VariableFont) =
  Stage(RemoteAlignment.CenterStart) {
    RemoteVariableFontText(
      text = rememberNamedRemoteString("text", "TYPE HERE"),
      characters = TYPED_CHARACTERS,
      maxLength = TYPED_LENGTH,
      font = robotoFlex,
      axes = mapOf("wght" to rememberNamedRemoteFloat("wght", 700f.rf)),
      fontSize = 40.rdp,
      modifier = RemoteModifier.padding(horizontal = 24.rdp),
      color = ink.rc,
    )
  }

// endregion

// region badges
@Composable
@RemoteComposable
private fun BadgesDemo(font: SymbolFont) = Icons {
  val axes =
    mapOf(
      SymbolAxis.Fill to rememberNamedRemoteFloat("fill", 0f.rf),
      SymbolAxis.Weight to rememberNamedRemoteFloat("weight", 400f.rf),
      SymbolAxis.Roundness to rememberNamedRemoteFloat("roundness", 100f.rf),
    )
  for (symbol in
    listOf(
      MaterialSymbols.Notifications.badge(MaterialSymbols.AddCircle, BadgeCorner.TopEnd),
      MaterialSymbols.Notifications.slash(),
      MaterialSymbols.Folder.containing(MaterialSymbols.Star),
    )) {
    RemoteVariableSymbol(
      symbol,
      font,
      96.rdp,
      axes = axes,
      colors = {
        when (it.role) {
          SymbolRole.Badge,
          SymbolRole.Inset -> pink
          else -> ink
        }.rc
      },
    )
  }
}

// endregion

// region levels
@Composable
@RemoteComposable
private fun LevelsDemo(font: SymbolFont) = Icons {
  val level = rememberNamedRemoteFloat("level", 60f.rf)
  for (icon in
    listOf(
      MaterialSymbols.BatteryAndroid0,
      MaterialSymbols.HumidityLow,
      MaterialSymbols.Wifi,
      MaterialSymbols.Speed,
    )) {
    RemoteVariableSymbol(
      icon.showingLevel(0f..100f),
      font,
      72.rdp,
      value = level,
      location = mapOf(SymbolAxis.Roundness to 100f),
      colors = {
        when (it.role) {
          SymbolRole.Level -> blue
          SymbolRole.Track -> ink.copy(alpha = 0.3f)
          else -> ink
        }.rc
      },
    )
  }
}

// endregion

// region clock
@Composable
@RemoteComposable
private fun ClockDemo(font: SymbolFont) = Icons {
  val clock = MaterialSymbols.Schedule.showingTime()
  val round = mapOf(SymbolAxis.Roundness to 100f)
  // Set by the page.
  val hours = rememberNamedRemoteFloat("hours", 10.15f.rf)
  RemoteVariableSymbol(clock, font, 96.rdp, value = hours, location = round, color = ink.rc)
  // Given no time, it follows the player's clock.
  RemoteVariableSymbol(clock, font, 96.rdp, location = round, color = pink.rc)
}

// endregion

// region toggles
@SuppressLint("RestrictedApi")
@Composable
@RemoteComposable
private fun TogglesDemo(font: SymbolFont) = Icons {
  for (icon in listOf(MaterialSymbols.Bookmark, MaterialSymbols.Favorite, MaterialSymbols.Star)) {
    val on = remember { MutableRemoteBoolean(false) }
    RemoteVariableSymbolToggle(
      icon,
      font,
      checked = on,
      size = 72.rdp,
      animationSpec = remoteTween(300),
      location = mapOf(SymbolAxis.Roundness to 100f),
      color = pink.rc,
    )
  }
}

// endregion

// region stepper
@SuppressLint("RestrictedApi")
@Composable
@RemoteComposable
private fun StepperDemo(font: SymbolFont) = Icons {
  // The document keeps the value: a tap changes it without asking the page.
  val charge = remember { MutableRemoteFloat(50f) }
  fun step(by: Float) =
    RemoteModifier.clickable(valueChangeAction(charge, clamp(charge + by, 0f.rf, 100f.rf)))
  RemoteVariableSymbol(MaterialSymbols.Remove, font, 56.rdp, step(-10f), color = ink.rc)
  RemoteVariableSymbol(
    MaterialSymbols.BatteryAndroid0.showingLevel(0f..100f),
    font,
    96.rdp,
    value = animateRemoteFloatAsState(charge, remoteTween(300)),
    colors = { (if (it.role == SymbolRole.Level) blue else ink).rc },
  )
  RemoteVariableSymbol(MaterialSymbols.Add, font, 56.rdp, step(10f), color = ink.rc)
}

// endregion

/** The demos written for the site; the others have previews of their own. */
private class SiteDemoNames : PreviewParameterProvider<String> {
  override val values = siteDemos.asSequence().map { it.name }.takeWhile { it != "symbols" }
}

@SuppressLint("RestrictedApi")
@Preview(backgroundColor = 0xff1b1b1f, showBackground = true, widthDp = 640, heightDp = 150)
@Composable
fun SiteDemoPreview(@PreviewParameter(SiteDemoNames::class) name: String) {
  val context = LocalContext.current
  val fonts = remember { SiteFonts(context) }
  val demo = siteDemos.first { it.name == name }
  SelfAnimatedDocumentPreview(
    Modifier.size(demo.width.dp, demo.height.dp),
    documentWidth = demo.width,
    documentHeight = demo.height,
  ) {
    demo.content(fonts)
  }
}
