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

import com.google.common.truth.Truth.assertThat
import com.google.common.truth.Truth.assertWithMessage
import de.infix.testBalloon.framework.core.testSuite

val SymbolReadingTest by testSuite {
  val percent = SymbolLevel(0f..100f)

  fun SymbolOutline.size(role: SymbolRole, values: Map<out SymbolAttribute, Float>) =
    layers.filter { it.role == role }.sumOf { it.area(values).size }

  for ((name, direction) in
    listOf(
      "battery_android_0" to null,
      "humidity_low" to null,
      "signal_wifi_0_bar" to null,
      "star" to null,
      "wifi" to null,
      "signal_cellular_alt" to null,
      "volume_up" to null,
      "circle" to LevelDirection.Around,
      "home" to LevelDirection.Down,
      "shield" to LevelDirection.Left,
    )) {
    val cases =
      listOf(null to 0f) +
        listOf(100f, 700f).map { SymbolAxis.Weight to it } +
        listOf(0f, 100f).map { SymbolAxis.Roundness to it }
    for ((moving, end) in cases) {
      test("$name goes from empty to full" + if (moving == null) "" else " at $moving $end") {
        val symbol = Symbol(name).showingLevel(percent, direction)
        val outline = materialSymbols.outline(symbol, listOfNotNull(percent, moving))
        val at = if (moving == null) emptyMap() else mapOf(moving to end)
        val sizes =
          listOf(-10f, 0f, 10f, 30f, 50f, 70f, 90f, 100f, 110f).map {
            outline.size(SymbolRole.Level, at + (percent to it))
          }
        val whole =
          outline.layers.filter { it.role == SymbolRole.Level }.maxOf { it.uncut().area(at).size }
        assertWithMessage("empty").that(sizes[1]).isLessThan(whole * 0.002)
        assertWithMessage("full").that(sizes[7]).isGreaterThan(whole * 0.99)
        assertThat(sizes[0]).isEqualTo(sizes[1])
        assertThat(sizes[8]).isEqualTo(sizes[7])
        assertThat(sizes).isInOrder()
        assertThat(sizes[4]).isGreaterThan(whole * 0.1)
        assertThat(sizes[4]).isLessThan(whole * 0.8)
      }
    }
  }

  test("a needle goes from one end of its dial to the other") {
    val outline = materialSymbols.outline(Symbol("speed").showingLevel(percent), listOf(percent))
    val needle = outline.layers.single { it.part == 1 }
    fun middle(value: Float) =
      needle.area(mapOf(percent to value)).bounds2D.let { it.centerX / 960 to it.centerY / 960 }
    assertThat(middle(0f).first).isLessThan(0.45)
    assertThat(middle(50f).first).isWithin(0.02).of(0.5)
    assertThat(middle(50f).second).isLessThan(0.5)
    assertThat(middle(100f).first).isGreaterThan(0.55)
  }

  for (name in listOf("near_me", "assistant_navigation")) {
    test("$name points up at heading 0 and right at 90") {
      val heading = SymbolHeading()
      val outline = materialSymbols.outline(Symbol(name).showingHeading(), listOf(heading))
      val arrow = outline.layers.last()
      val up = arrow.area(mapOf(heading to 0f)).bounds2D
      val right = arrow.area(mapOf(heading to 90f)).bounds2D
      // The same on both sides of the way it points.
      assertThat(up.centerX).isWithin(10.0).of(480.0)
      assertThat(right.centerY).isWithin(10.0).of(480.0)
      assertThat(up.width).isLessThan(up.height * 1.01)
    }
  }

  test("a value goes to the one thing a symbol shows") {
    fun Symbol.given(value: Int?, fixed: Map<SymbolAttribute, Float> = emptyMap()) =
      withValue(emptyMap(), fixed, value)
    val battery = Symbol("battery_android_0").showingLevel(percent)
    val clock = Symbol("schedule").showingTime()
    assertThat(battery.given(5)).containsExactly(percent, 5)
    assertThat(clock.given(5)).containsExactly(SymbolTime(), 5)
    assertThat(clock.given(null)).isEmpty()
    assertThat(clock.badge(battery).given(5)).containsExactly(percent, 5)
    assertThat(battery.given(null, mapOf(percent to 3f))).isEmpty()
    fun message(block: () -> Unit) = runCatching(block).exceptionOrNull()?.message
    assertThat(message { battery.given(null) }).contains("needs a value")
    assertThat(message { Symbol("home").given(5) }).contains("shows nothing")
    val two = battery.badge(Symbol("near_me").showingHeading())
    assertThat(message { two.given(5) }).contains("more than one")
  }

  test("a clock with no time given follows the time of day") {
    val outline = materialSymbols.outline(Symbol("schedule").showingTime(), emptyList())
    assertThat(outline.timesOfDay(emptySet(), emptySet())).containsExactly(SymbolTime())
    assertThat(outline.timesOfDay(emptySet(), setOf(SymbolTime()))).isEmpty()
  }

  test("a toggle is off at its fixed value, or else the default") {
    val angle = SymbolAngle("tilt")
    val on = mapOf(SymbolAxis.Fill to 1f, SymbolAxis.Weight to 700f, angle to 20f)
    assertThat(materialSymbols.offValues(on, mapOf(SymbolAxis.Fill to 0.2f)))
      .containsExactly(SymbolAxis.Fill, 0.2f, SymbolAxis.Weight, 400f, angle, 0f)
  }

  test("only a single icon shows a level") {
    val error = runCatching { Symbol("home").slash().showingLevel(percent) }
    assertThat(error.exceptionOrNull()).hasMessageThat().contains("single icon")
  }
}

private fun SymbolLayer.uncut() = SymbolLayer(role, icon, part, outline, moves, emptyList())
