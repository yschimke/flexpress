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

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import androidx.compose.remote.creation.compose.capture.RemoteCreationDisplayInfo
import androidx.compose.remote.creation.compose.capture.captureSingleRemoteDocument
import androidx.compose.remote.player.core.RemoteDocument
import androidx.compose.remote.player.view.RemoteComposePlayer
import androidx.compose.runtime.Composable
import com.google.common.truth.Truth.assertThat
import com.google.common.truth.Truth.assertWithMessage
import de.infix.testBalloon.integration.robolectric.RobolectricTestSuiteContent
import ee.schimke.composeai.rccreation.compose.capture.RemoteCreationDisplayInfo as CmpDisplayInfo
import ee.schimke.composeai.rccreation.compose.capture.captureCommonRemoteDocument
import ee.schimke.composeai.rcplayer.protocol.RcComponentValue
import ee.schimke.composeai.rcplayer.protocol.RcDocumentCodec
import ee.schimke.composeai.rcplayer.protocol.RcDrawTweenPath
import ee.schimke.composeai.rcplayer.protocol.RcNamedVariable
import ee.schimke.composeai.rcplayer.protocol.RcPathData
import ee.schimke.flexpress.cmp.bindingContent as cmpBindingContent
import org.robolectric.RuntimeEnvironment

/**
 * Each composable's document as the two bindings write it: the same operations, and the same
 * picture in AndroidX's own View player.
 */
internal class BindingParityTestContent :
  RobolectricTestSuiteContent({
    for ((case, cmp) in bindingContent zip cmpBindingContent) {
      val (name, androidx) = case
      test(name) {
        val context: Context = RuntimeEnvironment.getApplication()
        val expected = androidxDocument(context, androidx)
        val actual = cmpDocument(cmp.second)
        assertThat(cmp.first).isEqualTo(name)
        val picture = picture(context, expected)
        assertWithMessage("ink").that(ink(picture)).isGreaterThan(100)
        assertWithMessage("same picture").that(picture(context, actual).sameAs(picture)).isTrue()
        if (name !in differentOperations) {
          assertThat(operations(actual)).isEqualTo(operations(expected))
        }
      }
    }
  })

/** Cases whose pictures are the same but whose operations are not. */
private val differentOperations
  get() =
    setOf(
      // Two canvases reading one text: rc-players' library measures it again in the second.
      "two texts sharing glyphs",
      // Two hidden fonts: rc-players' library writes their one-pixel glyph once, AndroidX's twice.
      "echo",
    )

private const val WIDTH = 300

private const val HEIGHT = 120

private suspend fun androidxDocument(context: Context, content: @Composable () -> Unit) =
  captureSingleRemoteDocument(
      context = context,
      creationDisplayInfo = RemoteCreationDisplayInfo(WIDTH, HEIGHT, 160),
      content = content,
    )
    .bytes

private suspend fun cmpDocument(content: @Composable () -> Unit) =
  captureCommonRemoteDocument(CmpDisplayInfo(WIDTH, HEIGHT, 160), content = content)

/**
 * The operations of [bytes], one a line, without what the two libraries only write differently:
 * - they number components differently, so each is written as the order it first appears in;
 * - rc-players' writes a named value ahead of the layout, AndroidX's where it is first read, so
 *   named values come first here;
 * - AndroidX's canvas writes a path each time it is drawn and rc-players' once, so a tween names
 *   its paths by outline, and an outline's second copy is left out.
 */
private fun operations(bytes: ByteArray): String {
  val operations = RcDocumentCodec.decode(bytes).operations
  val named =
    operations.indices
      .filter { operations[it] is RcNamedVariable }
      .flatMap { listOf(it, it + 1) }
      .toSet()
  val components = HashMap<String, Int>()
  val outlines = HashMap<Any, Int>()
  val paths = HashMap<Int, Int>()
  return (named + operations.indices).mapNotNull { i ->
      when (val operation = operations[i]) {
        // Belongs to the component it is written in, whatever id it carries.
        is RcComponentValue -> operation.toString().replace(Regex("omponentId=-\\d+"), "")
        is RcPathData -> {
          val known = operation.words in outlines
          paths[operation.idAndWinding] = outlines.getOrPut(operation.words) { outlines.size }
          "path=${paths[operation.idAndWinding]} ${operation.words}".takeIf { !known }
        }
        is RcDrawTweenPath ->
          operation
            .toString()
            .replace("path1Id=${operation.path1Id}", "path1=${paths[operation.path1Id]}")
            .replace("path2Id=${operation.path2Id}", "path2=${paths[operation.path2Id]}")
        else ->
          Regex("omponentId=(-\\d+)").replace(operation.toString()) { match ->
            "omponentId=#" + components.getOrPut(match.groupValues[1]) { components.size }
          }
      }
    }
    .joinToString("\n")
}

private fun picture(context: Context, bytes: ByteArray): Bitmap {
  val player = RemoteComposePlayer(context).apply { setDocument(RemoteDocument(bytes)) }
  val picture = Bitmap.createBitmap(WIDTH, HEIGHT, Bitmap.Config.ARGB_8888)
  // Text read by measuring settles over a few frames.
  repeat(4) {
    player.measure(
      View.MeasureSpec.makeMeasureSpec(WIDTH, View.MeasureSpec.EXACTLY),
      View.MeasureSpec.makeMeasureSpec(HEIGHT, View.MeasureSpec.EXACTLY),
    )
    player.layout(0, 0, WIDTH, HEIGHT)
    picture.eraseColor(android.graphics.Color.GRAY)
    player.draw(Canvas(picture))
  }
  return picture
}

private fun ink(picture: Bitmap): Int {
  val pixels = IntArray(WIDTH * HEIGHT)
  picture.getPixels(pixels, 0, WIDTH, 0, 0, WIDTH, HEIGHT)
  return pixels.count { it != android.graphics.Color.GRAY }
}
