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
import android.graphics.Paint
import android.graphics.Path
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.remote.creation.compose.capture.rememberRemoteDocument
import androidx.compose.remote.creation.compose.state.asRdp
import androidx.compose.remote.creation.compose.state.rc
import androidx.compose.remote.creation.compose.state.rememberNamedRemoteFloat
import androidx.compose.remote.creation.compose.state.rf
import androidx.compose.remote.player.compose.ExperimentalRemotePlayerApi
import androidx.compose.remote.player.compose.RemoteComposePlayerFlags
import androidx.compose.remote.player.compose.RemoteDocumentPlayer
import androidx.compose.remote.player.compose.embedded.RcPlayer
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import com.google.common.truth.Truth.assertWithMessage
import de.infix.testBalloon.framework.core.JUnit4RulesContext
import de.infix.testBalloon.integration.robolectric.RobolectricTestSuiteContent
import ee.schimke.flexpress.materialsymbols.MaterialSymbols
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * A composed symbol on both players, with its attributes changed after the document is loaded (View
 * player) and as expressions (embedded player), against the same outlines drawn on an Android
 * canvas, which can clip to the outside of a path as the players cannot.
 */
@SuppressLint("RestrictedApi")
internal class RemoteSymbolTestContent :
  RobolectricTestSuiteContent({
    testFixture {
      object : JUnit4RulesContext() {
        val composeRule = rule(createAndroidComposeRule<ComponentActivity>())

        val values = mutableStateMapOf<SymbolAttribute, Float>()

        var stats by mutableStateOf<DocumentStats?>(null)

        @Composable
        fun Player(symbol: Symbol, location: Map<SymbolAttribute, Float>) {
          val initial = values.toMap()
          val doc = rememberRemoteDocument {
            RemoteVariableSymbol(
              symbol,
              materialSymbols,
              initial.mapValues { (tag, v) -> rememberNamedRemoteFloat("axis.$tag", v.rf) },
              SIZE.dp.asRdp(),
              color = Color.White.rc,
              location = location,
            )
          }
          Box(Modifier.size(SIZE.dp).testTag("view")) {
            doc.value?.let {
              LaunchedEffect(it) { stats = DocumentStats.of(it) }
              RemoteDocumentPlayer(
                it,
                SIZE,
                SIZE,
                Modifier.size(SIZE.dp),
                update = { player ->
                  values.forEach { (tag, v) -> player.setUserLocalFloat("axis.$tag", v) }
                },
              )
            }
          }
          val current = values.toMap()
          key(current) {
            val embedded = rememberRemoteDocument {
              RemoteVariableSymbol(
                symbol,
                materialSymbols,
                current.mapValues { (_, v) -> v.rf * 1f },
                SIZE.dp.asRdp(),
                color = Color.White.rc,
                location = location,
              )
            }
            Box(Modifier.size(SIZE.dp).testTag("embedded")) {
              embedded.value?.let { RcPlayer(it, Modifier.size(SIZE.dp)) }
            }
          }
        }

        fun check(
          symbol: Symbol,
          places: List<Map<out SymbolAttribute, Float>>,
          location: Map<SymbolAttribute, Float> = emptyMap(),
        ) {
          RemoteComposePlayerFlags.isEmbeddedPlayerEnabled = true
          values.putAll(places.first())
          composeRule.setContent {
            Row(Modifier.background(Color.Black)) { Player(symbol, location) }
          }
          val density = composeRule.activity.resources.displayMetrics.density
          val outline =
            materialSymbols.outline(symbol, places.first().keys.toList(), location, SIZE * density)
          for (place in places) {
            values.putAll(place)
            val drawn = settled()
            val expected =
              reference(
                outline,
                buildMap {
                  putAll(location)
                  putAll(place)
                },
                (SIZE * density).roundToInt(),
              )
            for ((player, bitmap) in drawn) {
              val off = difference(bitmap, expected)
              assertWithMessage("$player player of $symbol at $place differs by $off of the ink")
                .that(off)
                .isLessThan(0.02f)
            }
          }
          println("$symbol moving ${places.first().keys}: $stats")
        }

        fun settled(): Map<String, Bitmap> {
          var last: Map<String, Bitmap>? = null
          repeat(20) {
            composeRule.mainClock.advanceTimeByFrame()
            composeRule.waitForIdle()
            val now = listOf("view", "embedded").associateWith(::capture)
            if (last?.all { (tag, bitmap) -> bitmap.sameAs(now.getValue(tag)) } == true) return now
            last = now
          }
          return last!!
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
    } closeWith
      {
        RemoteComposePlayerFlags.isEmbeddedPlayerEnabled = false
      } asContextForEach
      {
        val all = listOf(SymbolAxis.Fill, SymbolAxis.Weight, SymbolAxis.Roundness)
        val ends =
          listOf(
            mapOf(SymbolAxis.Fill to 0f, SymbolAxis.Weight to 400f, SymbolAxis.Roundness to 0f),
            mapOf(SymbolAxis.Fill to 1f, SymbolAxis.Weight to 700f, SymbolAxis.Roundness to 100f),
            mapOf(SymbolAxis.Fill to 0.4f, SymbolAxis.Weight to 230f, SymbolAxis.Roundness to 60f),
          )
        // What moves is up to the caller: nothing, any one attribute, or several.
        for (moving in
          listOf(emptyList<SymbolAxis>()) + all.map { listOf(it) } + listOf(all.drop(1), all)) {
          test("a badged symbol moving $moving") {
            check(
              MaterialSymbols.Notifications.badge(MaterialSymbols.AddCircle),
              ends.map { end -> end.filterKeys { it in moving } }.distinct(),
            )
          }
        }

        for (corner in BadgeCorner.entries) {
          test("a badge at $corner") {
            check(
              MaterialSymbols.Home.badge(MaterialSymbols.Star, corner, BadgeSize.Large),
              ends.map { it - SymbolAxis.Fill },
            )
          }
        }

        for (symbol in
          listOf(
            MaterialSymbols.Mail.slash(),
            MaterialSymbols.Folder.containing(MaterialSymbols.Star),
            // The clock's hands wind the other way from its face.
            MaterialSymbols.Shield.containing(MaterialSymbols.Schedule),
            MaterialSymbols.Favorite.on(MaterialSymbols.PhotoCamera, 0.6f, 0.25f, 0.25f),
          )) {
          test("$symbol") { check(symbol, ends) }
        }

        for (fill in listOf(0f, 1f)) {
          test("turning a part and a whole at fill $fill") {
            check(
              MaterialSymbols.Schedule.turning(SymbolAngle("hands"), part = 1)
                .turning(SymbolAngle("all"))
                .badge(MaterialSymbols.Bolt),
              listOf(
                mapOf(SymbolAngle("hands") to 0f, SymbolAngle("all") to 0f),
                mapOf(SymbolAngle("hands") to 130f, SymbolAngle("all") to 20f),
              ),
              location = mapOf(SymbolAxis.Fill to fill),
            )
          }
        }

        for (fill in listOf(0f, 1f)) {
          test("a clock at several times at fill $fill") {
            check(
              MaterialSymbols.Schedule.showingTime(time).badge(MaterialSymbols.Bolt),
              listOf(0f, 4.5f, 10.15f, 21.9f).map { mapOf(time to it) },
              location = mapOf(SymbolAxis.Fill to fill),
            )
          }
        }

        test("a clock at a fixed time") {
          check(MaterialSymbols.Schedule.showingTime(time), listOf(emptyMap()), mapOf(time to 8.3f))
        }

        test("a fixed angle") {
          check(
            MaterialSymbols.Settings.turning(SymbolAngle("a")),
            listOf(emptyMap()),
            mapOf(SymbolAngle("a") to 20f),
          )
        }
      }
  })

/** [outline] drawn white on black, [size] pixels square. */
private fun reference(
  outline: SymbolOutline,
  values: Map<SymbolAttribute, Float>,
  size: Int,
): Bitmap {
  val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
  val canvas = Canvas(bitmap)
  canvas.drawColor(android.graphics.Color.BLACK)
  val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = android.graphics.Color.WHITE }
  val em = outline.layers.first().outline.unitsPerEm.toFloat()
  canvas.scale(size / em, -size / em)
  canvas.translate(0f, -em)
  fun turn(turns: List<SymbolTurn>, direction: Float) {
    for (t in if (direction > 0) turns.asReversed() else turns) {
      canvas.rotate(t.degrees(values[t.by] ?: 0f) * direction, t.pivotX, t.pivotY)
    }
  }
  for (layer in outline.layers) {
    canvas.save()
    for (cut in layer.cuts) {
      turn(cut.turns, -1f)
      canvas.clipOutPath(cut.outline.androidPath(values))
      turn(cut.turns, 1f)
    }
    turn(layer.turns, -1f)
    canvas.drawPath(layer.outline.androidPath(values), paint)
    canvas.restore()
  }
  return bitmap
}

private fun VariableTextOutline.androidPath(values: Map<SymbolAttribute, Float>): Path {
  val c = evaluate(FloatArray(axes.size) { checkNotNull(values[SymbolAxis(axes[it])]) })
  val path = Path()
  var p = 0
  for (verb in verbs) {
    when (verb.toInt()) {
      MOVE -> path.moveTo(c[p], c[p + 1]).also { p += 2 }
      LINE -> path.lineTo(c[p], c[p + 1]).also { p += 2 }
      QUAD -> path.quadTo(c[p], c[p + 1], c[p + 2], c[p + 3]).also { p += 4 }
      else -> path.close()
    }
  }
  return path
}

/** The sum of the differences between [a] and [b] as a fraction of [b]'s ink. */
private fun difference(a: Bitmap, b: Bitmap): Float {
  assertWithMessage("size").that(a.width to a.height).isEqualTo(b.width to b.height)
  var off = 0L
  var ink = 0L
  for (y in 0 until b.height) {
    for (x in 0 until b.width) {
      val q = b.getPixel(x, y) and 0xff
      off += abs((a.getPixel(x, y) and 0xff) - q)
      ink += q
    }
  }
  assertWithMessage("ink").that(ink).isGreaterThan(0)
  return off.toFloat() / ink
}

private const val SIZE = 48
private val time = SymbolTime()
