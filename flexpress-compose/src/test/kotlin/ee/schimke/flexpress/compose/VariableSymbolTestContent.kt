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
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import com.google.common.truth.Truth.assertThat
import de.infix.testBalloon.framework.core.JUnit4RulesContext
import de.infix.testBalloon.integration.robolectric.RobolectricTestSuiteContent
import ee.schimke.flexpress.SymbolAngle
import ee.schimke.flexpress.SymbolAxis
import ee.schimke.flexpress.SymbolRole
import ee.schimke.flexpress.materialSymbols
import ee.schimke.flexpress.materialsymbols.MaterialSymbols
import kotlin.math.roundToInt

/** [VariableSymbol] redraws as an attribute moves, colors each layer and does nothing else. */
internal class VariableSymbolTestContent :
  RobolectricTestSuiteContent({
    testFixture {
      object : JUnit4RulesContext() {
        val composeRule = rule(createAndroidComposeRule<ComponentActivity>())

        /** How many pixels of the symbol are red, and how many green. */
        fun ink(): Pair<Int, Int> {
          composeRule.waitForIdle()
          val root = composeRule.activity.window.decorView
          val whole = Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888)
          composeRule.runOnUiThread { root.draw(Canvas(whole)) }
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
                  mapOf(attribute to { value }),
                  48.dp,
                  contentDescription = "Alerts",
                  modifier = Modifier.testTag("symbol"),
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

        test("an attribute without a value is an error") {
          val outline = materialSymbols.outline(badged, listOf(SymbolAxis.Weight))
          val error = runCatching {
            composeRule.setContent { VariableSymbol(outline, emptyMap(), 48.dp, null) }
          }
          assertThat(error.exceptionOrNull()).hasMessageThat().contains("wght")
        }
      }
  })
