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

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

/** Which hand of a clock a [SymbolPart] is. */
public enum class ClockHand {
  Hour,
  Minute,
}

/**
 * One of a clock's two hands, which the font draws as one bent stroke: the arm of it that points
 * along the unit vector [along] from [pivot], [length] long. In font units.
 */
internal class Hand(
  val hand: ClockHand,
  val pivot: Point,
  val along: Point,
  val length: Float,
  val halfWidth: Float,
) {
  /** The time it points at as drawn, in degrees clockwise from 12. */
  val rest: Float
    get() = Math.toDegrees(atan2(along.x, along.y).toDouble()).toFloat()

  private val across = Point(along.y, -along.x)

  private fun FormPoint.isOut(coords: FloatArray) = ((at(coords) - pivot) dot along) > length * HUB

  /**
   * This hand on its own out of [contour], which has both: the same end, sides that run on to the
   * pivot, and a round end there, so that the two still meet when they turn. Null if [contour] has
   * no such arm.
   */
  fun of(contour: SymbolContour, coords: FloatArray): SymbolContour? {
    val n = contour.nodes.size
    val out = contour.nodes.map { it.isOut(coords) }
    val first = (0 until n).singleOrNull { out[it] && !out[(it + n - 1) % n] } ?: return null
    val count = (0 until n).first { !out[(first + it) % n] }
    val arm = List(count) { contour.nodes[(first + it) % n] }
    fun constant(value: Float) = AnimatedForm(value, emptyMap())
    /** How far [p] is off the middle of the arm. */
    fun side(p: FormPoint) = p.x * across.x + p.y * across.y + constant(-(pivot dot across))
    val from = side(arm.last())
    val to = side(arm.first())
    fun around(angle: Double, reach: Float): FormPoint {
      val t = (angle / PI).toFloat()
      // The two sides are the same width but for rounding, which this spreads round the end.
      val radius = from * (1 - t) + to * -t
      val c = cos(angle).toFloat() * reach
      val s = sin(angle).toFloat() * reach * if (from.evaluate(coords) < 0) -1 else 1
      return FormPoint(
        constant(pivot.x) + radius * (across.x * c - along.x * s),
        constant(pivot.y) + radius * (across.y * c - along.y * s),
      )
    }
    val step = PI / HUB_CURVES
    val hub = List(HUB_CURVES + 1) { around(step * it, 1f) }
    val bends = List(HUB_CURVES) { around(step * (it + 0.5), (1 / cos(step / 2)).toFloat()) }
    val ends = List(count - 1) { contour.controls[(first + it) % n] }
    return SymbolContour(arm + hub, ends + listOf(null) + bends + listOf(null))
  }

  /** [contour], this hand on its own, made shorter by [amount]. */
  fun shortened(contour: SymbolContour, amount: Float, coords: FloatArray): SymbolContour =
    contour.map { p ->
      if (!p.isOut(coords)) p
      else
        FormPoint(
          p.x + AnimatedForm(-along.x * amount, emptyMap()),
          p.y + AnimatedForm(-along.y * amount, emptyMap()),
        )
    }

  private companion object {
    /** Nodes nearer the pivot than this fraction of the hand are where the two hands meet. */
    const val HUB = 0.4f
    const val HUB_CURVES = 4
  }
}

/**
 * The hands of a clock, the hour's first, if that is what [shape] is: two straight arms of one
 * width that meet at the center of a circle, or of a good part of one, among [others].
 */
internal fun findHands(shape: List<Point>, others: List<List<Point>>, em: Float): List<Hand>? {
  val polygon = shape.filterIndexed { i, p -> (p - shape[(i + 1) % shape.size]).length > 1f }
  val n = polygon.size
  if (n < 6) return null
  val direction = if (polygon.signedArea() < 0) -1 else 1
  // The only inward corner is where the arms meet, and its edges run along them.
  val corner =
    polygon.indices.singleOrNull { i ->
      val a = polygon[i] - polygon[(i + n - 1) % n]
      val b = polygon[(i + 1) % n] - polygon[i]
      val turn = asin(((a.x * b.y - a.y * b.x) / (a.length * b.length)).coerceIn(-1f, 1f))
      turn * direction < -INWARD
    } ?: return null
  val inner = polygon[corner]
  val arms =
    listOf(polygon[(corner + n - 1) % n], polygon[(corner + 1) % n]).map {
      val d = it - inner
      d * (1 / d.length)
    }
  val (u, v) = arms
  val cross = u.x * v.y - u.y * v.x
  if (abs(cross) < INWARD) return null
  // Across each arm, away from the other.
  fun away(arm: Point, other: Point) =
    Point(arm.y, -arm.x).let { if ((it dot other) > 0) it * -1f else it }
  val acrossU = away(u, v)
  val acrossV = away(v, u)
  fun width(across: Point, arm: Point): Float {
    val near = polygon.filter { ((it - inner) dot arm) > 0 }
    return near.maxOfOrNull { (it - inner) dot across } ?: 0f
  }
  val halfU = width(acrossU, u) / 2
  val halfV = width(acrossV, v) / 2
  if (halfU <= 0 || abs(halfU - halfV) > em * OFF) return null
  // The point half a width in from the inner side of both.
  val det = acrossU.x * acrossV.y - acrossU.y * acrossV.x
  if (abs(det) < INWARD) return null
  val pivot =
    inner +
      Point(
        (halfU * acrossV.y - halfV * acrossU.y) / det,
        (acrossU.x * halfV - acrossV.x * halfU) / det,
      )
  val lengths = arms.map { arm -> polygon.maxOf { (it - pivot) dot arm } }
  if (lengths.min() < halfU * 2.5f || lengths.min() < lengths.max() * 0.4f) return null
  // Nothing sticks out but the outer side of the corner, where the edges meet in a point.
  val miter = halfU / abs(sin(atan2(cross, u dot v) / 2)) + em * OFF
  val fits = polygon.all { p ->
    val d = p - pivot
    d.length <= miter ||
      arms.any { (d dot it) > 0 && abs(d.x * it.y - d.y * it.x) <= halfU + em * OFF }
  }
  if (!fits || others.none { it.isRing(pivot, lengths.max(), em) }) return null
  val hands = arms.zip(lengths).sortedBy { it.second }
  return hands.zip(ClockHand.entries) { (along, length), hand ->
    Hand(hand, pivot, along, length, (halfU + halfV) / 2)
  }
}

/** Whether a good part of this runs round [center] at one distance, more than [beyond]. */
private fun List<Point>.isRing(center: Point, beyond: Float, em: Float): Boolean {
  val radii = map { (it - center).length }.filter { it > beyond }
  return radii.any { angleAt(it, center, em) > RING_ANGLE }
}

/** How far round [center] this goes at [radius]: as an angle, since a straight side is one step. */
private fun List<Point>.angleAt(radius: Float, center: Point, em: Float): Float {
  var angle = 0f
  for (i in indices) {
    val a = this[i] - center
    val b = this[(i + 1) % size] - center
    if (abs(a.length - radius) > em * RING || abs(b.length - radius) > em * RING) continue
    val middle = (a + b) * 0.5f
    if (abs(middle.length - radius) > em * RING) continue
    angle += abs(atan2(a.x * b.y - a.y * b.x, a dot b))
  }
  return angle
}

private const val INWARD = 0.3f
/** How far off a straight, even arm may be, as a fraction of the em. */
private const val OFF = 0.012f
private const val RING = 0.012f
/** Half a turn. */
private const val RING_ANGLE = 3.14f
