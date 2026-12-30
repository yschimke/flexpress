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
import java.io.File
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray

/**
 * The outlines that `flexpress-rust` is checked against in its `tests/kotlin.rs`: texts [encode]d
 * here, and their coordinates at some axis values. They are committed, so that each side's tests
 * run without the other's tools.
 *
 * After a change to the encoding or to an outline, run this test with `RUST_FIXTURES_WRITE=1` in
 * the environment to write them again.
 */
val RustFixturesTest by testSuite {
  for (case in cases) {
    test(case.name) {
      val file = File(fontsDir, "../flexpress-rust/tests/fixtures/${case.name}.json")
      val current = case.fixture().toString() + "\n"
      if (System.getenv("RUST_FIXTURES_WRITE") == "1") {
        file.parentFile.mkdirs()
        file.writeText(current)
      }
      assertWithMessage("$file exists").that(file.isFile).isTrue()
      assertWithMessage("$file is what the Kotlin encodes now")
        .that(file.readText() == current)
        .isTrue()
    }
  }

  test("both kinds of outline are covered") {
    val kinds = cases.map { it.outline.body::class }.toSet()
    assertThat(kinds)
      .containsExactly(VariableTextOutline.Keys::class, VariableTextOutline.Forms::class)
  }
}

private class RustCase(
  val name: String,
  val resource: String,
  val text: String,
  /** The axes that move, each with the values it is checked at. */
  val axes: Map<String, List<Float>>,
  val location: Map<String, Float> = emptyMap(),
) {
  private val font = VariableFont.parse(File(fontsDir, "res/raw/$resource.ttf").readBytes())

  val outline = font.outline(text, axes.keys.toList(), location, location, null, 0f, true)

  fun fixture(): JsonObject = buildJsonObject {
    put("font", resource)
    put("text", text)
    putFloats("location", location)
    put("encoded", outline.encode())
    put("width", outline.width)
    putJsonArray("frames") {
      for (i in axes.values.first().indices) {
        val at = axes.mapValues { it.value[i] }
        addJsonObject {
          putFloats("axes", at)
          putJsonArray("coordinates") {
            outline.evaluate(at.values.toFloatArray()).forEach { add(JsonPrimitive(it)) }
          }
        }
      }
    }
  }
}

private fun JsonObjectBuilder.putFloats(key: String, values: Map<String, Float>) =
  put(key, buildJsonObject { values.forEach { (tag, value) -> put(tag, value) } })

private val cases by lazy {
  listOf(
    RustCase("one-axis", "roboto_flex", "AVA 10:47", mapOf("wght" to listOf(100f, 437f, 1000f))),
    RustCase(
      "one-axis-overlapping",
      "google_sans_flex_wght_rond",
      "To. é",
      mapOf("wght" to listOf(1f, 555f, 1000f)),
      mapOf("ROND" to 60f),
    ),
    RustCase(
      "three-axes",
      "roboto_flex",
      "Ty9",
      mapOf(
        "wght" to listOf(400f, 850f, 150f),
        "wdth" to listOf(100f, 130f, 30f),
        "slnt" to listOf(0f, -7f, -10f),
      ),
      mapOf("GRAD" to 80f),
    ),
    RustCase("ligature", "fira_code", "a => b", mapOf("wght" to listOf(300f, 520f, 700f))),
    RustCase(
      "right-to-left",
      "noto_sans_arabic",
      "\u0633\u064E\u0644\u0627\u0645 12",
      mapOf("wght" to listOf(100f, 333f, 900f)),
    ),
  )
}
