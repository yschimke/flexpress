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

package ee.schimke.flexpress.cmp

import ee.schimke.composeai.rccreation.common.PaintBundle
import ee.schimke.composeai.rccreation.common.RemoteDocumentWriter
import ee.schimke.composeai.rccreation.common.RemoteWriter
import ee.schimke.composeai.rccreation.compose.capture.writer
import ee.schimke.composeai.rccreation.compose.path.RemotePath
import ee.schimke.composeai.rccreation.compose.state.RemoteConstantCacheKey
import ee.schimke.composeai.rccreation.compose.state.RemoteImageBitmap
import ee.schimke.composeai.rccreation.document.RemoteBitmapId
import kotlin.io.encoding.Base64

// The calls the shared sources make on AndroidX's `RemoteComposeWriter` that rc-players' writer has
// no equal of, each writing what AndroidX's does.

internal fun RemoteWriter.addPathData(path: RemotePath): Int = addPathData(path.toFloatArray())

/** The paint of the next operations, set all at once by [LinePaint.commit]. */
internal val RemoteWriter.linePaint: LinePaint
  get() = LinePaint(this)

/** AndroidX's `RcPaint`, with the setters the shared sources use. */
internal class LinePaint(private val writer: RemoteWriter) {
  private val paint = PaintBundle()

  fun setAntiAlias(value: Boolean) = apply { paint.setAntiAlias(value) }

  fun setColor(argb: Int) = apply { paint.setColor(argb) }

  fun setColorId(id: Int) = apply { paint.setColorId(id) }

  fun commit() = writer.applyPaint(paint)
}

/**
 * The transparent pixel every glyph of a hidden bitmap font has: a player measures a glyph with no
 * image one short. It is written as a PNG made ahead of time, because rc-players' capture writes an
 * `ImageBitmap` only when it is given an encoder, and leaves the image out without one.
 */
internal fun glyphPixel(): RemoteImageBitmap =
  RemoteImageBitmap(null, RemoteConstantCacheKey("flexpress-glyph-pixel"), 1, 1) { state ->
    val writer = state.writer
    RemoteBitmapId(
      if (writer is RemoteDocumentWriter) writer.addBitmapPng(pixelPng, 1, 1)
      else writer.createBitmap(1, 1),
    )
  }

private val pixelPng: ByteArray by lazy {
  Base64.decode(
    "iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAAAXNSR0IArs4c6QAAAARzQklUCAgICHwI" +
      "ZIgAAAALSURBVAiZY2AAAgAABQABYlUyiAAAAABJRU5ErkJggg==",
  )
}
