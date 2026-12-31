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
import androidx.compose.remote.creation.RemotePath
import androidx.compose.remote.creation.compose.layout.RemoteDrawScope
import androidx.compose.remote.creation.compose.state.RemoteFloat
import androidx.compose.remote.creation.compose.state.RemotePaint
import androidx.compose.remote.creation.compose.state.mad
import androidx.compose.remote.creation.compose.state.rf

/**
 * Writes [VariableTextOutline]s into one canvas, in font units with y up, with their axes driven by
 * [axes]. Outlines written by the same writer share the tents and region scalars they have in
 * common.
 */
@SuppressLint("RestrictedApi")
internal class RemoteOutlineWriter(
  private val scope: RemoteDrawScope,
  private val axes: Map<String, RemoteFloat>,
) {
  private class Shared(val key: Any, val value: RemoteFloat)

  private val tents = HashMap<Any, Shared>()
  private val products = HashMap<Any, RemoteFloat>()

  private fun tents(outline: VariableTextOutline): List<Shared> =
    outline.tents.map { t ->
      val tag = outline.axes[t.axis]
      val key = listOf(tag, t.y0, t.knots.toList(), t.widths.toList(), t.slopes.toList())
      tents.getOrPut(key) { Shared(key, t.remote(axes.getValue(tag)).createReference()) }
    }

  /** Fills [outline] with [paint]. */
  fun draw(outline: VariableTextOutline, paint: RemotePaint) {
    val body = outline.body
    if (body !is VariableTextOutline.Keys) {
      scope.drawPath(path(outline), paint)
      return
    }
    // At most one tent is above zero: tween from the default outline towards its key. The first
    // tent's tween also draws the default outline, when none is.
    val base = outline.path(body.base) { it }
    val tents = tents(outline).map { it.value }
    if (tents.isEmpty()) {
      scope.drawPath(base, paint)
      return
    }
    // Later outlines share these. One first written inside a condition below would stop updating
    // whenever that condition is false.
    tents.forEach { scope.remoteComposeCreationState.getFloatId(it) }
    val keys = body.keys.map { key -> outline.path(key) { it } }
    tents.forEachIndexed { i, scalar ->
      val draw = { scope.drawTweenPath(base, keys[i], scalar, 0f.rf, 1f.rf, paint) }
      val others = tents.filterIndexed { j, _ -> j != i }
      when {
        i > 0 -> scope.remoteCanvas.drawConditionally(scalar.isGreaterThan(0f.rf), draw)
        others.isEmpty() -> draw()
        else ->
          scope.remoteCanvas.drawConditionally(
            others.reduce { a, b -> a + b }.isLessThanOrEqualTo(0f.rf),
            draw,
          )
      }
    }
  }

  /** [outline], which is not held as moving key outlines, as a path that follows the axes. */
  private fun path(outline: VariableTextOutline, start: RemotePath = RemotePath()): RemotePath =
    outline.path(coordinates(outline), start) { it }

  /** The coordinates of [outline]: literals, and the ids of expressions. */
  private fun coordinates(outline: VariableTextOutline): FloatArray {
    val body =
      when (val b = outline.body) {
        is VariableTextOutline.Forms -> b
        is VariableTextOutline.Keys -> {
          require(b.keys.isEmpty()) { "an outline of key outlines is not one path" }
          return b.base
        }
      }
    val state = scope.remoteComposeCreationState
    val tents = tents(outline)
    val regions =
      body.regions.map { r ->
        if (r.size == 1) tents[r[0]].value
        else
          products.getOrPut(r.map { tents[it].key }) {
            r.map { tents[it].value }.reduce { a, b -> a * b }.createReference()
          }
      }
    val forms =
      body.constants.indices.map { f ->
        val terms = body.termStart[f] until body.termStart[f + 1]
        // Each multiply-add holds two more values on the stack until the chain unwinds, so a long
        // chain is written in parts that fit an expression's 32 tokens.
        terms.chunked(TERMS_PER_EXPRESSION).fold(body.constants[f].rf) { sum, part ->
          part
            .fold(sum) { s, t -> mad(regions[body.regionOf[t]], body.coefficients[t].rf, s) }
            .createReference()
        }
      }
    val ids = forms.map { state.getFloatId(it) }
    return FloatArray(body.slots.size) {
      if (body.slots[it] < 0) body.literals[it] else ids[body.slots[it]]
    }
  }

  /** Clips to what [cut] leaves. */
  fun clip(cut: SymbolCut) {
    if (cut.keeps) scope.remoteCanvas.clipPath(path(cut.outline)) else clipOutside(cut)
  }

  /**
   * Clips to everything outside [cut].
   *
   * The player only intersects clips, and fills by the non-zero rule. So this clips to a
   * surrounding rectangle that winds against the outline, which leaves zero where the outline is
   * filled. An icon can wind either way inside (see [SymbolCut]), and then takes a clip for each.
   */
  private fun clipOutside(cut: SymbolCut) {
    val outline = cut.outline
    val coordinates = coordinates(outline)
    val near = -outline.unitsPerEm * 2f
    val far = outline.unitsPerEm * 3f
    for (winding in cut.windings) {
      val path = RemotePath()
      path.moveTo(near, near)
      if (winding < 0) path.lineTo(far, near) else path.lineTo(near, far)
      path.lineTo(far, far)
      if (winding < 0) path.lineTo(near, far) else path.lineTo(far, near)
      path.close()
      scope.remoteCanvas.clipPath(outline.path(coordinates, path) { it })
    }
  }
}
