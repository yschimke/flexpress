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

import com.google.common.collect.Range
import com.google.common.truth.Truth.assertThat
import com.google.common.truth.Truth.assertWithMessage
import de.infix.testBalloon.framework.core.testSuite
import java.awt.BasicStroke
import java.awt.geom.Area
import java.awt.geom.Ellipse2D

private const val EM = 960f

/** Icons with straight and curved edges, holes, several parts and parts inside others. */
private val icons =
  listOf("home", "folder", "notifications", "schedule", "settings", "favorite", "photo_camera")

private val places =
  listOf(
    mapOf("FILL" to 0f, "wght" to 400f),
    mapOf("FILL" to 1f, "wght" to 700f),
    mapOf("FILL" to 0.5f, "wght" to 150f),
  )

val SymbolOutlineTest by testSuite {
  testSuite("roundness ends at each style's own outline") {
    for (icon in icons) {
      for ((roundness, style) in
        listOf(0f to materialSymbols.font, 100f to materialSymbols.rounded!!)) {
        test("$icon at $roundness") {
          val axes = listOf("FILL", "wght", ROUNDNESS_AXIS)
          val blended = materialSymbols.outline(Symbol(icon), axes)
          val own = SymbolFont(style).outline(Symbol(icon), axes - ROUNDNESS_AXIS)
          for (place in places) {
            val expected = own.area(place)
            val off = blended.area(place + (ROUNDNESS_AXIS to roundness)).differenceFrom(expected)
            assertWithMessage("$place").that(off / expected.size).isLessThan(1e-3)
          }
        }
      }
    }
  }

  testSuite("half round is between the two") {
    for (icon in icons) {
      test(icon) {
        val outline = materialSymbols.outline(Symbol(icon), listOf("FILL", ROUNDNESS_AXIS))
        for (fill in listOf(0f, 1f)) {
          fun at(r: Float) = outline.area(mapOf("FILL" to fill, ROUNDNESS_AXIS to r))
          val apart = at(0f).differenceFrom(at(100f))
          val half = at(50f)
          assertThat(half.differenceFrom(at(0f))).isAtMost(apart * 1.05)
          assertThat(half.differenceFrom(at(100f))).isAtMost(apart * 1.05)
        }
      }
    }
  }

  // Whether an attribute moves or is fixed must not change what is drawn.
  testSuite("fixing an attribute draws what moving it does") {
    val values = mapOf("FILL" to 0.3f, "wght" to 550f, ROUNDNESS_AXIS to 70f, "swing" to 25f)
    val symbol =
      Symbol("notifications").turning("swing").badge("add_circle", BadgeCorner.TopEnd).slash()
    val moving = materialSymbols.outline(symbol, values.keys.toList())
    for (mask in 0 until (1 shl values.size)) {
      val axes = values.keys.filterIndexed { i, _ -> mask and (1 shl i) != 0 }
      test("moving $axes") {
        val outline = materialSymbols.outline(symbol, axes, values - axes.toSet())
        val expected = moving.area(values)
        // The badge is placed by where the moving axes rest, so compare it with itself in place.
        assertThat(outline.axes + outline.angles).isEqualTo(axes)
        val off =
          outline.layers.first().bare(values).differenceFrom(moving.layers.first().bare(values))
        assertThat(off / expected.size).isLessThan(2e-3)
      }
    }
  }

  testSuite("a badge sits in its corner over a gap") {
    for (corner in BadgeCorner.entries) {
      for (size in BadgeSize.entries) {
        for (rightToLeft in listOf(false, true)) {
          test("$corner $size${if (rightToLeft) " right to left" else ""}") {
            val outline =
              materialSymbols.outline(
                Symbol("photo_camera").badge("add_circle", corner, size),
                emptyList(),
                mapOf("FILL" to 1f),
                rightToLeft = rightToLeft,
              )
            val (base, badge) = outline.layers
            val box = badge.area(emptyMap()).bounds2D
            val start = corner == BadgeCorner.TopStart || corner == BadgeCorner.BottomStart
            val top = corner == BadgeCorner.TopStart || corner == BadgeCorner.TopEnd
            assertThat(box.centerX < EM / 2).isEqualTo(start != rightToLeft)
            assertThat(box.centerY < EM / 2).isEqualTo(top)
            assertThat(box.minX).isAtLeast(-1.0)
            assertThat(box.minY).isAtLeast(-1.0)
            assertThat(box.maxX).isAtMost(EM + 1.0)
            assertThat(box.maxY).isAtMost(EM + 1.0)
            // Its strokes are heavier to match the symbol's, which moves its edge out a little.
            assertThat(box.width - 800.0 * size.scale).isIn(Range.closed(0.0, 20.0))
            // Nothing of the symbol is within the gap.
            val shape = badge.outline.awtPath(emptyMap())
            val near = Area(BasicStroke(2 * 48f).createStrokedShape(shape))
            near.intersect(base.area(emptyMap()))
            assertThat(near.size).isLessThan(1.0)
          }
        }
      }
    }
  }

  testSuite("the gap follows a badge's own shape") {
    for (badge in listOf("add", "star", "bolt", "check")) {
      test(badge) {
        val outline = materialSymbols.outline(Symbol("photo_camera").badge(badge), listOf("wght"))
        for (weight in listOf(100f, 400f, 700f)) {
          val at = mapOf("wght" to weight)
          val (base, top) = outline.layers
          val badgeArea = top.area(at)
          val near = Area(BasicStroke(2 * 25f).createStrokedShape(badgeArea))
          near.intersect(base.area(at))
          assertWithMessage("at $weight").that(near.size).isLessThan(EM * EM * 1e-4)
        }
      }
    }
  }

  test("content fits its container and is cut out of it when filled") {
    val symbol = Symbol("shield").containing("star")
    val outline = materialSymbols.outline(symbol, listOf("FILL"))
    val (container, star) = outline.layers
    val open = mapOf("FILL" to 0f)
    val filled = mapOf("FILL" to 1f)
    assertThat(Area(star.area(open)).apply { intersect(container.area(open)) }.size).isLessThan(1.0)
    assertThat(star.area(open).size).isGreaterThan(1000.0)
    assertThat(star.area(filled).size).isLessThan(1.0)
    val whole = materialSymbols.outline(Symbol("shield"), listOf("FILL")).area(filled)
    assertThat(container.area(filled).size).isLessThan(whole.size * 0.97)
  }

  test("a slash leaves a gap on one side") {
    val outline =
      materialSymbols.outline(Symbol("folder").slash(), emptyList(), mapOf("FILL" to 1f))
    val (folder, slash) = outline.layers
    val area = folder.area(emptyMap())
    assertThat(slash.role).isEqualTo(SymbolRole.Slash)
    // Just above the line from corner to corner is the gap; just below it is the folder.
    assertThat(area.contains(EM / 2 + 60.0, EM / 2 - 60.0)).isFalse()
    assertThat(area.contains(EM / 2 - 60.0, EM / 2 + 60.0)).isTrue()
  }

  test("parts of a clock") {
    val (face, hands) = materialSymbols.parts("schedule")
    assertThat(face.symmetry).isEqualTo(SymbolPart.ROUND)
    assertThat(face.inside).isNull()
    assertThat(hands.inside).isEqualTo(0)
    assertThat(hands.symmetry).isEqualTo(1)
    // The hands turn about the middle of the face, not their own.
    assertThat(hands.pivotX).isWithin(0.01f).of(0.5f)
    assertThat(hands.pivotY).isWithin(0.01f).of(0.5f)
  }

  test("a gear looks the same every sixth of a turn") {
    assertThat(materialSymbols.parts("settings").first().symmetry).isEqualTo(6)
    val outline = materialSymbols.outline(Symbol("settings").turning("a"), listOf("a"))
    val still = outline.area(mapOf("a" to 0f))
    assertThat(outline.area(mapOf("a" to 60f)).differenceFrom(still) / still.size).isLessThan(0.03)
    assertThat(outline.area(mapOf("a" to 30f)).differenceFrom(still) / still.size)
      .isGreaterThan(0.1)
  }

  testSuite("a turning part that has not turned changes nothing") {
    for (fill in listOf(0f, 1f)) {
      test("at fill $fill") {
        val plain = materialSymbols.outline(Symbol("schedule"), listOf("FILL"))
        val turning =
          materialSymbols.outline(Symbol("schedule").turning("a", part = 1), listOf("FILL", "a"))
        val at = mapOf("FILL" to fill, "a" to 0f)
        assertThat(turning.area(at).differenceFrom(plain.area(at))).isLessThan(1.0)
        val turned = turning.area(at + ("a" to 90f))
        assertThat(turned.differenceFrom(plain.area(at))).isGreaterThan(1000.0)
      }
    }
  }

  testSuite("a part is the same shape at any fixed roundness") {
    for (icon in listOf("wifi", "schedule", "notifications", "priority_high", "settings")) {
      for (roundness in listOf(0f, 50f, 100f)) {
        test("$icon at $roundness") {
          val layers =
            materialSymbols
              .outline(Symbol(icon).inParts(), emptyList(), mapOf(ROUNDNESS_AXIS to roundness))
              .layers
          val parts = materialSymbols.parts(icon)
          assertThat(layers).hasSize(parts.size)
          for ((layer, part) in layers.zip(parts)) {
            val box = layer.area(emptyMap()).bounds2D
            assertThat(box.centerX / EM).isWithin(0.03).of((part.left + part.right) / 2.0)
            assertThat(box.centerY / EM).isWithin(0.03).of((part.top + part.bottom) / 2.0)
          }
        }
      }
    }
  }

  test("turning a part twice turns the hole it makes twice") {
    val clock = Symbol("schedule")
    val fill = mapOf("FILL" to 1f)
    val twice = clock.turning("a", part = 1).turning("b", part = 1)
    val half = materialSymbols.outline(twice, listOf("a", "b"), fill)
    val once = materialSymbols.outline(clock.turning("a", part = 1), listOf("a"), fill)
    assertThat(
        half.area(mapOf("a" to 90f, "b" to 90f)).differenceFrom(once.area(mapOf("a" to 180f))),
      )
      .isLessThan(1.0)
  }

  test("turning a part leaves a badge, its parts and its gap where they are") {
    val badged = Symbol("schedule").badge(Symbol("wifi").inParts())
    val outline =
      materialSymbols.outline(
        badged.turning("a", part = 1),
        listOf("a"),
        mapOf("FILL" to 1f),
      )
    val (still, turned) = listOf(0f, 90f).map { mapOf("a" to it) }
    for (layer in outline.layers.filter { it.role == SymbolRole.Badge }) {
      assertThat(layer.area(turned).differenceFrom(layer.area(still))).isLessThan(1.0)
    }
    // Away from the hands, the face and the gap in it are the same.
    val hands = Area(Ellipse2D.Double(EM * 0.25, EM * 0.25, EM * 0.5, EM * 0.5))
    val before = outline.area(still).apply { subtract(hands) }
    val after = outline.area(turned).apply { subtract(hands) }
    assertThat(after.differenceFrom(before)).isLessThan(1.0)
  }

  test("each part is a layer of its own") {
    val layers = materialSymbols.outline(Symbol("wifi").inParts(), emptyList()).layers
    assertThat(layers.map { it.part }).containsExactly(0, 1, 2).inOrder()
  }

  test("what the font lacks is an error that names it") {
    fun message(symbol: String, axes: List<String>): String? = runCatching {
      materialSymbols.outline(Symbol(symbol), axes)
    }
      .exceptionOrNull()
      ?.message
    assertThat(message("no_such_icon", emptyList())).contains("no_such_icon")
    assertThat(message("home", listOf("SLNT"))).contains("SLNT")
  }
}

/** What this layer fills before anything is cut out of it. */
private fun SymbolLayer.bare(values: Map<String, Float>): Area =
  SymbolLayer(role, icon, part, outline, turns, emptyList()).area(values)
