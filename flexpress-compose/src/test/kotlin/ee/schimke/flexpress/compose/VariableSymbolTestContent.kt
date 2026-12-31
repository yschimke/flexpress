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

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import com.google.common.truth.Truth.assertThat
import de.infix.testBalloon.framework.core.JUnit4RulesContext
import de.infix.testBalloon.integration.robolectric.RobolectricTestSuiteContent
import ee.schimke.flexpress.SymbolAngle
import ee.schimke.flexpress.SymbolAxis
import ee.schimke.flexpress.SymbolRole
import ee.schimke.flexpress.materialSymbols
import ee.schimke.flexpress.materialsymbols.MaterialSymbols
import java.time.LocalTime
import kotlin.math.roundToInt

/** [VariableSymbol] redraws as an attribute moves, colors each layer and does nothing else. */
internal class VariableSymbolTestContent :
  RobolectricTestSuiteContent({
    testFixture {
      object : JUnit4RulesContext() {
        val composeRule = rule(createAndroidComposeRule<ComponentActivity>())

        fun capture(): Bitmap {
          composeRule.waitForIdle()
          val root = composeRule.activity.window.decorView
          val whole = Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888)
          composeRule.runOnUiThread { root.draw(Canvas(whole)) }
          return whole
        }

        /** How many pixels of the symbol are red, and how many green. */
        fun ink(): Pair<Int, Int> {
          composeRule.waitForIdle()
          val whole = capture()
          val box = composeRule.onNodeWithTag("symbol").fetchSemanticsNode().boundsInWindow
          val width = box.width.roundToInt()
          val pixels = IntArray(width * box.height.roundToInt())
          whole.getPixels(
            pixels,
            0,
            width,
            box.left.roundToInt(),
            box.top.roundToInt(),
            width,
            box.height.roundToInt(),
          )
          return pixels.count { it shr 16 and 0xff > 128 } to
            pixels.count { it shr 8 and 0xff > 128 }
        }
      }
    } asContextForEach
      {
        val badged = MaterialSymbols.Notifications.badge(MaterialSymbols.AddCircle)
        for ((attribute, from, to) in
          listOf(
            Triple(SymbolAxis.Weight, 100f, 700f),
            Triple(SymbolAxis.Fill, 0f, 1f),
            Triple(SymbolAngle("bell"), 0f, 180f),
          )) {
          test("moving $attribute redraws without recomposition") {
            var value by mutableFloatStateOf(from)
            var compositions = 0
            composeRule.setContent {
              SideEffect { compositions++ }
              Box(Modifier.background(Color.Black)) {
                VariableSymbol(
                  MaterialSymbols.Notifications.turning(SymbolAngle("bell"))
                    .badge(MaterialSymbols.AddCircle),
                  materialSymbols,
                  48.dp,
                  contentDescription = "Alerts",
                  modifier = Modifier.testTag("symbol"),
                  axes = mapOf(attribute to { value }),
                  location = mapOf(SymbolAxis.Roundness to 50f),
                  colors = { if (it.role == SymbolRole.Badge) Color.Red else Color.Green },
                )
              }
            }
            val (badge, bell) = ink()
            val before = compositions
            value = to
            val (movedBadge, movedBell) = ink()

            assertThat(compositions).isEqualTo(before)
            assertThat(badge).isGreaterThan(0)
            assertThat(movedBell).isNotEqualTo(bell)
            // Turning the bell leaves its badge upright and where it was.
            if (attribute == SymbolAngle("bell")) assertThat(movedBadge).isEqualTo(badge)
            else assertThat(movedBadge).isGreaterThan(badge)
            composeRule.onNodeWithContentDescription("Alerts").assertExists()
          }
        }

        test("a level fills up as its value rises") {
          var value by mutableFloatStateOf(0f)
          composeRule.setContent {
            Box(Modifier.background(Color.Black)) {
              VariableSymbol(
                MaterialSymbols.BatteryAndroid0.showingLevel(0f..100f),
                materialSymbols,
                48.dp,
                contentDescription = "Battery",
                modifier = Modifier.testTag("symbol"),
                value = { value },
                colors = { if (it.role == SymbolRole.Level) Color.Red else Color.Green },
              )
            }
          }
          val filled =
            listOf(0f, 50f, 100f).map {
              value = it
              ink().first
            }
          assertThat(filled[0]).isEqualTo(0)
          assertThat(filled[1] * 2f / filled[2]).isWithin(0.1f).of(1f)
        }

        test("a clock without a time shows the time of day") {
          val clock = MaterialSymbols.Schedule.showingTime()
          fun hours() = LocalTime.now().let { it.hour + it.minute / 60f }
          var fixed by mutableStateOf<Float?>(null)
          composeRule.setContent {
            Box(Modifier.background(Color.Black)) {
              VariableSymbol(
                clock,
                materialSymbols,
                48.dp,
                contentDescription = null,
                modifier = Modifier.testTag("symbol"),
                color = Color.White,
                value = fixed?.let { { it } },
              )
            }
          }
          // The minute may change between the two, but not twice.
          val same =
            (1..3).any {
              fixed = null
              val now = capture()
              fixed = hours()
              now.sameAs(capture())
            }
          assertThat(same).isTrue()
          val now = capture()
          fixed = hours() + 3
          assertThat(now.sameAs(capture())).isFalse()
        }

        for (spec in listOf(tween(400, easing = LinearEasing), spring<Float>())) {
          test("a tap toggles it with $spec") {
            var checked by mutableStateOf(false)
            var compositions = 0
            composeRule.mainClock.autoAdvance = false
            composeRule.setContent {
              SideEffect { compositions++ }
              Box(Modifier.background(Color.Black)) {
                VariableSymbolToggle(
                  MaterialSymbols.Bookmark,
                  materialSymbols,
                  checked,
                  { checked = it },
                  48.dp,
                  contentDescription = "Bookmark",
                  modifier = Modifier.testTag("symbol"),
                  on = mapOf(SymbolAxis.Fill to 1f, SymbolAxis.Weight to 700f),
                  animationSpec = spec,
                  color = Color.Red,
                )
              }
            }
            val toggle = composeRule.onNodeWithContentDescription("Bookmark")
            toggle.assertIsOff()
            val off = ink().first
            toggle.performClick()
            composeRule.mainClock.advanceTimeByFrame()
            composeRule.mainClock.advanceTimeByFrame()
            toggle.assertIsOn()
            val changed = compositions
            composeRule.mainClock.advanceTimeBy(80)
            val between = ink().first
            composeRule.mainClock.advanceTimeBy(2000)
            val on = ink().first
            assertThat(compositions).isEqualTo(changed)
            assertThat(between).isGreaterThan(off)
            assertThat(on).isGreaterThan(between)
          }
        }

        test("an attribute without a value is an error") {
          val outline = materialSymbols.outline(badged, listOf(SymbolAxis.Weight))
          val error = runCatching {
            composeRule.setContent { VariableSymbol(outline, 48.dp, null) }
          }
          assertThat(error.exceptionOrNull()).hasMessageThat().contains("wght")
        }
      }
  })
