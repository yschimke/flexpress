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

import java.awt.geom.AffineTransform
import java.awt.geom.Area
import java.awt.geom.Path2D
import java.awt.geom.PathIterator
import kotlin.math.abs

/** This outline at axis [values], in font units with y down and the top of the box at 0. */
internal fun VariableTextOutline.awtPath(values: Map<out SymbolAttribute, Float>): Path2D.Float {
  val c = evaluate(FloatArray(axes.size) { checkNotNull(values[SymbolAxis(axes[it])]) })
  val path = Path2D.Float(Path2D.WIND_NON_ZERO)
  var p = 0
  fun y(i: Int) = ascender - c[i]
  for (verb in verbs) {
    when (verb.toInt()) {
      MOVE -> path.moveTo(c[p], y(p + 1)).also { p += 2 }
      LINE -> path.lineTo(c[p], y(p + 1)).also { p += 2 }
      QUAD -> path.quadTo(c[p], y(p + 1), c[p + 2], y(p + 3)).also { p += 4 }
      else -> path.closePath()
    }
  }
  return path
}

private fun List<SymbolMove>.transform(em: Int, values: Map<out SymbolAttribute, Float>) =
  AffineTransform().also { t ->
    forEach {
      val amount = it.amount(values[it.by] ?: 0f).toDouble()
      val x = it.x.toDouble()
      val y = em - it.y.toDouble()
      when (it.motion) {
        SymbolMotion.Turn -> t.rotate(Math.toRadians(amount), x, y)
        SymbolMotion.Slide -> t.translate(it.x * amount, -it.y * amount)
        SymbolMotion.Grow -> {
          t.translate(x, y)
          t.scale(amount, amount)
          t.translate(-x, -y)
        }
      }
    }
  }

/** The area [this] fills at [values], cuts taken out and turns applied. */
internal fun SymbolLayer.area(values: Map<out SymbolAttribute, Float>): Area {
  val em = outline.ascender
  val area = Area(moves.transform(em, values).createTransformedShape(outline.awtPath(values)))
  for (cut in cuts) {
    val region =
      Area(cut.moves.transform(em, values).createTransformedShape(cut.outline.awtPath(values)))
    if (cut.keeps) area.intersect(region) else area.subtract(region)
  }
  return area
}

/** The area [this] fills at [values]. */
internal fun SymbolOutline.area(values: Map<out SymbolAttribute, Float>): Area =
  Area().also { all -> layers.forEach { all.add(it.area(values)) } }

/** The size of the area, in square font units. */
internal val Area.size: Double
  get() {
    val path = getPathIterator(null, 0.5)
    val c = DoubleArray(6)
    var startX = 0.0
    var startY = 0.0
    var x = 0.0
    var y = 0.0
    var sum = 0.0
    while (!path.isDone) {
      when (path.currentSegment(c)) {
        PathIterator.SEG_MOVETO -> {
          startX = c[0]
          startY = c[1]
        }
        PathIterator.SEG_LINETO -> sum += x * c[1] - c[0] * y
        else -> {
          sum += x * startY - startX * y
          c[0] = startX
          c[1] = startY
        }
      }
      x = c[0]
      y = c[1]
      path.next()
    }
    return abs(sum) / 2
  }

/** The size of what is in one of [this] and [other] but not both. */
internal fun Area.differenceFrom(other: Area): Double = Area(this).apply { exclusiveOr(other) }.size
