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
import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.remote.core.CoreDocument
import androidx.compose.remote.creation.compose.capture.rememberRemoteDocument
import androidx.compose.remote.creation.compose.layout.RemoteColumn
import androidx.compose.remote.creation.compose.state.RemoteFloat
import androidx.compose.remote.creation.compose.state.RemoteString
import androidx.compose.remote.creation.compose.state.asRdp
import androidx.compose.remote.creation.compose.state.rc
import androidx.compose.remote.creation.compose.state.rf
import androidx.compose.remote.player.compose.RemoteDocumentPlayer
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import com.google.common.truth.Truth.assertThat
import com.google.common.truth.Truth.assertWithMessage
import de.infix.testBalloon.framework.core.JUnit4RulesContext
import de.infix.testBalloon.integration.robolectric.RobolectricTestSuiteContent
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Two [RemoteString] texts sharing one [VariableFontGlyphs] draw exactly what two texts with their
 * own glyphs draw, follow their strings independently, and cost the glyphs only once.
 */
internal class SharedGlyphsTestContent :
  RobolectricTestSuiteContent({
    testFixture {
      object : JUnit4RulesContext() {
        val composeRule = rule(createAndroidComposeRule<ComponentActivity>())

        var first by mutableStateOf("")

        var second by mutableStateOf("")

        val sizes = HashMap<String, Int>()

        @SuppressLint("RestrictedApi")
        @Composable
        fun Player(tag: String, content: @Composable () -> Unit) {
          val doc = rememberRemoteDocument { content() }
          Box(Modifier.size(WIDTH.dp, HEIGHT.dp).testTag(tag)) {
            doc.value?.let { document: CoreDocument ->
              LaunchedEffect(document) { sizes[tag] = document.toWireBuffer().size }
              RemoteDocumentPlayer(
                document,
                WIDTH,
                HEIGHT,
                Modifier.size(WIDTH.dp, HEIGHT.dp),
                update = { p ->
                  p.setUserLocalString("first", first)
                  p.setUserLocalString("second", second)
                },
              )
            }
          }
        }

        fun capture(tag: String): Bitmap {
          val root = composeRule.activity.window.decorView
          val whole = Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888)
          composeRule.runOnUiThread { root.draw(Canvas(whole)) }
          val b = composeRule.onNodeWithTag(tag).fetchSemanticsNode().boundsInWindow
          return Bitmap.createBitmap(
            whole,
            b.left.roundToInt(),
            b.top.roundToInt(),
            b.width.roundToInt(),
            b.height.roundToInt(),
          )
        }
      }
    } asContextForEach
      {
        test("shared glyphs draw the same and cost once") {
          val font = testFonts[1].font
          composeRule.setContent {
            Column(Modifier.background(Color.Black)) {
              Player("shared") {
                val weight = 700f.rf * 1f
                val glyphs = rememberVariableFontGlyphs(font, CHARACTERS, mapOf("wght" to weight))
                RemoteColumn {
                  RemoteVariableFontText(named("first"), 5, glyphs, SIZE.dp.asRdp(), color = WHITE)
                  RemoteVariableFontText(named("second"), 5, glyphs, SIZE.dp.asRdp(), color = WHITE)
                }
              }
              Player("separate") {
                val weight = 700f.rf * 1f
                RemoteColumn {
                  separate(named("first"), font, weight)
                  separate(named("second"), font, weight)
                }
              }
            }
          }
          val report = StringBuilder()
          for ((a, b) in listOf("12:45" to "09:30", "7" to "23:59", "" to "10:01", "11:11" to "")) {
            first = a
            second = b
            composeRule.waitForIdle()
            val d = difference(capture("shared"), capture("separate"))
            report.appendLine("'$a' / '$b': difference=$d")
            assertWithMessage(report.toString()).that(d).isLessThan(0.001f)
          }
          report.appendLine("sizes: $sizes")
          println(report)
          // The second text costs only its positions: well under twice the first.
          assertThat(sizes.getValue("shared")).isLessThan(sizes.getValue("separate") - 4000)
        }
      }
  })

@Composable
private fun separate(text: RemoteString, font: VariableFont, weight: RemoteFloat) {
  RemoteVariableFontText(
    text,
    CHARACTERS,
    5,
    font,
    mapOf("wght" to weight),
    SIZE.dp.asRdp(),
    color = WHITE,
  )
}

private fun named(name: String) = RemoteString.createNamedRemoteString(name, "")

private fun difference(a: Bitmap, b: Bitmap): Float {
  var diff = 0.0
  var ink = 0.0
  for (y in 0 until minOf(a.height, b.height)) {
    for (x in 0 until minOf(a.width, b.width)) {
      val la = (a.getPixel(x, y) and 0xff) / 255.0
      val lb = (b.getPixel(x, y) and 0xff) / 255.0
      diff += abs(la - lb)
      ink += maxOf(la, lb)
    }
  }
  return if (ink == 0.0) 0f else (diff / ink).toFloat()
}

private const val CHARACTERS = "0123456789:"

private const val SIZE = 24

private const val WIDTH = 200

private const val HEIGHT = 80

private val WHITE = Color.White.rc
