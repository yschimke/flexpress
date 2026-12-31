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

import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/**
 * A separate shape of an icon: the clock's hands, one of the sun's rays, the bell's clapper. Places
 * and sizes are fractions of the icon's box, from its top left.
 */
public class SymbolPart
@InternalFlexpressApi
constructor(
  /** Its place in [SymbolFont.parts]. */
  public val index: Int,
  public val left: Float,
  public val top: Float,
  public val right: Float,
  public val bottom: Float,
  /**
   * How many times a full turn about the pivot leaves the shape looking the same: 6 for a gear with
   * six teeth, 1 for a shape without rotational symmetry, [ROUND] for a circle. From 3 up a shape
   * usually means something that spins.
   */
  public val symmetry: Int,
  /** The part this one is inside of, as a clock's hands are inside its face, or null. */
  public val inside: Int?,
  /**
   * Where the shape would turn: the middle of its symmetry if it has any, otherwise the middle of
   * the part it is inside of, otherwise its own middle.
   */
  public val pivotX: Float,
  public val pivotY: Float,
) {
  override fun toString(): String =
    "SymbolPart($index, x $left..$right, y $top..$bottom, symmetry $symmetry, inside $inside, " +
      "pivot $pivotX, $pivotY)"

  public companion object {
    /** The [symmetry] of a circle. */
    public const val ROUND: Int = Int.MAX_VALUE
  }
}

/**
 * A part, the indices of the glyph's contours it is made of, and the winding number of what it
 * fills: -1, or 1 for a part in another's hole.
 */
internal class ContourGroup(val part: SymbolPart, val contours: List<Int>, val winding: Int)

internal const val FILL_AXIS = "FILL"

/**
 * The parts of glyph [id]: groups of contours that are connected when the icon is not filled.
 *
 * Material Symbols fills an icon with a contour that grows from nothing to cancel a hole. A shape
 * in the hole turns the other way from an outer edge, so that it is filled in the hole and becomes
 * a hole itself once that is filled. So a contour's direction does not say what it is; the winding
 * of what is around it does. The contours that are nothing when unfilled go with the hole they
 * fill.
 */
internal fun findParts(font: VariableFont, id: Int): List<ContourGroup> {
  val em = font.unitsPerEm.toFloat()
  fun at(location: Map<String, Float>): List<List<Point>> {
    val coords = font.normalize(location)
    val fold = AxisSpecialization(emptySet(), coords)
    return font.symbolContours(id, fold::specialize).map { it.flatten(coords) }
  }
  val open = at(emptyMap())
  val area = open.map { it.signedArea() }
  val small = em * em * NOTHING
  val drawn = open.indices.filter { abs(area[it]) > small }
  val parent = arrayOfNulls<Int>(open.size)
  val winding = IntArray(open.size)
  val group = IntArray(open.size) { -1 }
  val roots = mutableListOf<Int>()
  // Outside in, so that what is around a contour is known before it.
  for (i in drawn.sortedByDescending { abs(area[it]) }) {
    val around =
      drawn
        .filter { abs(area[it]) > abs(area[i]) && open[i].isInside(open[it]) }
        .minByOrNull { abs(area[it]) }
    parent[i] = around
    val outside = around?.let { winding[it] } ?: 0
    winding[i] = outside + if (area[i] < 0) -1 else 1
    if (around != null && (outside != 0 || winding[i] == 0)) group[i] = group[around]
    else {
      group[i] = i
      roots += i
    }
  }
  if (drawn.size < open.size && drawn.isNotEmpty()) {
    val filled = if (font.axes.any { it.tag == FILL_AXIS }) at(mapOf(FILL_AXIS to 1f)) else open
    for (i in open.indices) {
      if (group[i] >= 0) continue
      val box = filled[i].bounds()
      val nearest = drawn.minBy {
        val o = open[it].bounds()
        Point(o.left - box.left, o.bottom - box.bottom).length +
          Point(o.right - box.right, o.top - box.top).length
      }
      group[i] = group[nearest]
    }
  }
  val order = roots.sortedWith(compareBy({ area[it].let { a -> -abs(a) } }, { it }))
  val centers = order.map { root ->
    symmetry(drawn.filter { group[it] == root }.map { open[it] }, em)
  }
  return order.mapIndexed { index, root ->
    val box = open[root].bounds()
    val inside = parent[root]?.let { order.indexOf(group[it]) }
    val (symmetry, middle) = centers[index]
    val pivot =
      when {
        symmetry > 1 -> middle
        inside != null -> centers[inside].second
        else -> box.center
      }
    ContourGroup(
      SymbolPart(
        index,
        box.left / em,
        1 - box.top / em,
        box.right / em,
        1 - box.bottom / em,
        symmetry,
        inside,
        pivot.x / em,
        1 - pivot.y / em,
      ),
      open.indices.filter { group[it] == root },
      if (area[root] < 0) -1 else 1,
    )
  }
}

/** The rotational symmetry of a shape and the point it is about: its centroid. */
private fun symmetry(contours: List<List<Point>>, em: Float): Pair<Int, Point> {
  val center = contours.maxBy { abs(it.signedArea()) }.centroid()
  val tolerance = em * SAME_SHAPE
  fun looksSame(turn: Double): Boolean {
    val c = cos(turn).toFloat()
    val s = sin(turn).toFloat()
    return contours.all { contour ->
      contour.all { p ->
        val d = p - center
        val q = center + Point(d.x * c - d.y * s, d.x * s + d.y * c)
        contours.any { it.distanceTo(q) <= tolerance }
      }
    }
  }
  fun order(n: Int) = looksSame(2 * Math.PI / n)
  // A circle looks the same after any turn, so also after two that share no symmetry.
  if (order(7) && order(11)) return SymbolPart.ROUND to center
  return ((MAX_SYMMETRY downTo 2).firstOrNull(::order) ?: 1) to center
}

private fun List<Point>.centroid(): Point {
  var x = 0f
  var y = 0f
  val origin = first()
  for (i in indices) {
    val a = this[i] - origin
    val b = this[(i + 1) % size] - origin
    val cross = a.x * b.y - b.x * a.y
    x += (a.x + b.x) * cross
    y += (a.y + b.y) * cross
  }
  val area6 = 6 * signedArea()
  return if (area6 == 0f) bounds().center else origin + Point(x / area6, y / area6)
}

/** Whether most of this polygon's points are inside [other]: edges may touch. */
internal fun List<Point>.isInside(other: List<Point>): Boolean =
  bounds() in other.bounds() && count { other.encloses(it) } > size * 0.6f

/** A contour smaller than this fraction of the em's area is not drawn. */
private const val NOTHING = 2e-5f
private const val SAME_SHAPE = 0.008f
private const val MAX_SYMMETRY = 12
