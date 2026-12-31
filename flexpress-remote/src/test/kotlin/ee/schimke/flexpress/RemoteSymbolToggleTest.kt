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

@file:OptIn(ExperimentalRemotePlayerApi::class)

package ee.schimke.flexpress

import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.remote.creation.compose.capture.rememberRemoteDocument
import androidx.compose.remote.creation.compose.state.MutableRemoteBoolean
import androidx.compose.remote.creation.compose.state.RemoteAnimationSpec
import androidx.compose.remote.creation.compose.state.RemoteEasing
import androidx.compose.remote.creation.compose.state.asRdp
import androidx.compose.remote.creation.compose.state.rc
import androidx.compose.remote.creation.compose.state.rememberNamedRemoteBoolean
import androidx.compose.remote.creation.compose.state.remoteSpring
import androidx.compose.remote.creation.compose.state.remoteTween
import androidx.compose.remote.player.compose.ExperimentalRemotePlayerApi
import androidx.compose.remote.player.compose.RemoteComposePlayerFlags
import androidx.compose.remote.player.compose.RemoteDocumentPlayer
import androidx.compose.remote.player.compose.embedded.RcPlayer
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import com.google.common.truth.Truth.assertThat
import com.google.common.truth.Truth.assertWithMessage
import de.infix.testBalloon.framework.core.JUnit4RulesContext
import de.infix.testBalloon.integration.robolectric.RobolectricTestSuiteContent
import ee.schimke.flexpress.materialsymbols.MaterialSymbols
import kotlin.math.roundToInt

/** A toggle in both players, tapped and set by the app, as its animation goes on. */
@SuppressLint("RestrictedApi")
internal class RemoteSymbolToggleTestContent :
  RobolectricTestSuiteContent({
    testFixture {
      object : JUnit4RulesContext() {
        val composeRule = rule(createAndroidComposeRule<ComponentActivity>())
        val clock = PreviewClock()
        var given by mutableStateOf<Boolean?>(null)

        /** The toggle in one player, starting [checked], or following [given] if that is set. */
        fun show(
          embedded: Boolean,
          spec: RemoteAnimationSpec,
          checked: Boolean = false,
          symbol: Symbol = MaterialSymbols.Bookmark,
          on: Map<SymbolAttribute, Float> = mapOf(SymbolAxis.Fill to 1f),
        ) {
          RemoteComposePlayerFlags.isEmbeddedPlayerEnabled = true
          val named = given != null
          composeRule.setContent {
            val doc =
              rememberRemoteDocument(clock = clock) {
                val state =
                  if (named) rememberNamedRemoteBoolean("on", false)
                  else remember { MutableRemoteBoolean(checked) }
                RemoteVariableSymbolToggle(
                  symbol,
                  materialSymbols,
                  state,
                  SIZE.dp.asRdp(),
                  on = on,
                  animationSpec = spec,
                  color = Color.White.rc,
                )
              }
            Box(Modifier.background(Color.Black).size(SIZE.dp).testTag("toggle")) {
              doc.value?.let {
                if (embedded) RcPlayer(it, Modifier.size(SIZE.dp))
                else
                  RemoteDocumentPlayer(
                    it,
                    SIZE,
                    SIZE,
                    Modifier.size(SIZE.dp),
                    update = { player ->
                      given?.let { on -> player.setUserLocalInt("on", if (on) 1 else 0) }
                    },
                  )
              }
            }
          }
          // Left to itself, waiting for idle would run the embedded player's animation to its end.
          composeRule.mainClock.autoAdvance = false
          pass(0)
        }

        fun tap() {
          composeRule.onNodeWithTag("toggle").performTouchInput { click() }
          pass(0)
        }

        /** Lets [millis] of the player's time go by, in frames. */
        fun pass(millis: Int) {
          repeat(millis / FRAME) {
            clock.nanos += FRAME * 1_000_000L
            composeRule.mainClock.advanceTimeByFrame()
            composeRule.waitForIdle()
            ink()
          }
          repeat(3) {
            composeRule.mainClock.advanceTimeByFrame()
            composeRule.waitForIdle()
          }
        }

        /** How much is drawn, in pixels. */
        fun ink(): Float {
          val root = composeRule.activity.window.decorView
          val whole = Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888)
          composeRule.runOnUiThread { root.draw(Canvas(whole)) }
          val b = composeRule.onNodeWithTag("toggle").fetchSemanticsNode().boundsInWindow
          val pixels = IntArray(b.width.roundToInt() * b.height.roundToInt())
          whole.getPixels(
            pixels,
            0,
            b.width.roundToInt(),
            b.left.roundToInt(),
            b.top.roundToInt(),
            b.width.roundToInt(),
            b.height.roundToInt(),
          )
          return pixels.sumOf { it and 0xff } / 255f
        }
      }
    } closeWith
      {
        RemoteComposePlayerFlags.isEmbeddedPlayerEnabled = false
      } asContextForEach
      {
        for (embedded in listOf(false, true)) {
          val player = if (embedded) "embedded" else "view"
          for ((name, spec) in
            listOf(
              "tween" to remoteTween(400, RemoteEasing.Linear),
              "custom easing" to remoteTween(400, RemoteEasing.cubic(0.2f, 0f, 0.4f, 1f)),
              "spring" to remoteSpring(1f, 400f),
            )) {
            test("a tap fills it and another empties it with a $name in the $player player") {
              show(embedded, spec)
              val off = ink()
              tap()
              pass(100)
              val between = ink()
              pass(1500)
              val on = ink()
              assertThat(on).isGreaterThan(off * 1.3f)
              assertThat(between).isGreaterThan(off * 1.02f)
              assertThat(between).isLessThan(on * 0.98f)
              tap()
              pass(1500)
              assertThat(ink()).isWithin(off * 0.01f).of(off)
            }
          }

          test("one that starts on is drawn on at once in the $player player") {
            show(embedded, remoteTween(1000), checked = true)
            val first = ink()
            pass(2000)
            assertThat(ink()).isWithin(first * 0.01f).of(first)
            tap()
            pass(2000)
            assertThat(ink()).isLessThan(first * 0.8f)
          }

          test("weight and an angle change with fill in the $player player") {
            val angle = SymbolAngle("tilt")
            show(
              embedded,
              remoteTween(200),
              symbol = MaterialSymbols.Star.turning(angle),
              on = mapOf(SymbolAxis.Fill to 1f, SymbolAxis.Weight to 700f, angle to 36f),
            )
            val off = ink()
            tap()
            pass(400)
            assertThat(ink()).isGreaterThan(off * 1.3f)
          }
        }

        test("the app's own value animates it, and a tap does not change it") {
          given = false
          show(embedded = false, remoteTween(400, RemoteEasing.Linear))
          val off = ink()
          tap()
          pass(600)
          assertThat(ink()).isEqualTo(off)
          given = true
          pass(200)
          val between = ink()
          pass(600)
          val on = ink()
          assertWithMessage("on").that(on).isGreaterThan(off * 1.3f)
          assertWithMessage("between").that(between).isLessThan(on * 0.98f)
          assertWithMessage("between").that(between).isGreaterThan(off * 1.02f)
        }
      }
  })

private const val SIZE = 48
private const val FRAME = 16
