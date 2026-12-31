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
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.sqrt

/** A point whose coordinates follow the animated axes. */
internal data class FormPoint(val x: AnimatedForm, val y: AnimatedForm) {
  operator fun plus(o: FormPoint) = FormPoint(x + o.x, y + o.y)

  operator fun times(k: Float) = FormPoint(x * k, y * k)

  fun at(coords: FloatArray) = Point(x.evaluate(coords), y.evaluate(coords))
}

internal data class Point(val x: Float, val y: Float) {
  operator fun plus(o: Point) = Point(x + o.x, y + o.y)

  operator fun minus(o: Point) = Point(x - o.x, y - o.y)

  operator fun times(k: Float) = Point(x * k, y * k)

  infix fun dot(o: Point) = x * o.x + y * o.y

  val length: Float
    get() = hypot(x, y)
}

/** The curve from [nodes]`[i]` to the next through [controls]`[i]`, or a line where it is null. */
internal class SymbolContour(val nodes: List<FormPoint>, val controls: List<FormPoint?>) {
  fun map(transform: (FormPoint) -> FormPoint): SymbolContour =
    SymbolContour(nodes.map(transform), controls.map { it?.let(transform) })

  /** The same shape the other way round. */
  fun reversed(): SymbolContour {
    val n = nodes.size
    // From node i back to node i - 1, along what was the curve out of node i - 1.
    return SymbolContour(
      List(n) { nodes[(n - it) % n] },
      List(n) { controls[(2 * n - it - 1) % n] },
    )
  }

  /** The polygon of the nodes and controls at normalized [coords], in order. */
  fun controlPolygon(coords: FloatArray): List<Point> = buildList {
    for (i in nodes.indices) {
      add(nodes[i].at(coords))
      controls[i]?.let { add(it.at(coords)) }
    }
  }

  /** The contour as a polygon at normalized [coords], each curve in [CURVE_STEPS] lines. */
  fun flatten(coords: FloatArray): List<Point> = buildList {
    for (i in nodes.indices) {
      val a = nodes[i].at(coords)
      val b = nodes[(i + 1) % nodes.size].at(coords)
      add(a)
      val c = controls[i]?.at(coords) ?: continue
      for (s in 1 until CURVE_STEPS) {
        val t = s / CURVE_STEPS.toFloat()
        add(a * ((1 - t) * (1 - t)) + c * (2 * t * (1 - t)) + b * (t * t))
      }
    }
  }

  /** This contour's path commands, added to [verbs] and [coords]. */
  fun emit(verbs: MutableList<Int>, coords: MutableList<AnimatedForm>) {
    fun add(p: FormPoint) {
      coords += p.x
      coords += p.y
    }
    verbs += MOVE
    add(nodes[0])
    for (i in nodes.indices) {
      val c = controls[i]
      // Closing draws the last line.
      if (c == null && i == nodes.lastIndex) break
      verbs += if (c == null) LINE else QUAD
      c?.let(::add)
      add(nodes[(i + 1) % nodes.size])
    }
    verbs += CLOSE
  }
}

private const val CURVE_STEPS = 6

/** The area inside this polygon: negative when it runs clockwise, as a TrueType outer edge does. */
internal fun List<Point>.signedArea(): Float {
  var sum = 0f
  for (i in indices) {
    val a = this[i]
    val b = this[(i + 1) % size]
    sum += a.x * b.y - b.x * a.y
  }
  return sum / 2
}

internal fun List<Point>.encloses(p: Point): Boolean {
  var inside = false
  for (i in indices) {
    val a = this[i]
    val b = this[(i + 1) % size]
    if ((a.y > p.y) != (b.y > p.y) && p.x < (b.x - a.x) * (p.y - a.y) / (b.y - a.y) + a.x) {
      inside = !inside
    }
  }
  return inside
}

/** How far [p] is from this polygon's nearest edge. */
internal fun List<Point>.distanceTo(p: Point): Float = indices.minOf { i ->
  val a = this[i]
  val edge = this[(i + 1) % size] - a
  val length2 = edge dot edge
  val t = if (length2 == 0f) 0f else (((p - a) dot edge) / length2).coerceIn(0f, 1f)
  (p - (a + edge * t)).length
}

/**
 * The contours of glyph [id] with every axis folded into [specialize]'s forms, the outermost
 * running clockwise as TrueType's should. A few icons are drawn the other way round in one style.
 */
internal fun VariableFont.symbolContours(
  id: Int,
  specialize: (LinearForm) -> AnimatedForm,
): List<SymbolContour> {
  val outline = variedOutline(id)
  val largest =
    outline.contours.map { c -> c.evaluate(FloatArray(axes.size)) }.maxByOrNull { abs(it.area()) }
  val contours = outline.symbolContours(specialize)
  return if (largest == null || largest.area() <= 0) contours else contours.map { it.reversed() }
}

/** The signed area of the polygon of this contour's points. */
private fun Contour.area(): Float = List(size) { Point(xs[it], ys[it]) }.signedArea()

private fun VariedOutline.symbolContours(
  specialize: (LinearForm) -> AnimatedForm,
): List<SymbolContour> {
  val contours = mutableListOf<SymbolContour>()
  val nodes = mutableListOf<FormPoint>()
  val controls = mutableListOf<FormPoint?>()
  fun point(x: LinearForm, y: LinearForm) = FormPoint(specialize(x), specialize(y))
  emit(
    object : PathSink<LinearForm> {
      override fun moveTo(x: LinearForm, y: LinearForm) {
        nodes += point(x, y)
      }

      override fun lineTo(x: LinearForm, y: LinearForm) {
        controls += null
        nodes += point(x, y)
      }

      override fun quadTo(x1: LinearForm, y1: LinearForm, x2: LinearForm, y2: LinearForm) {
        controls += point(x1, y1)
        nodes += point(x2, y2)
      }

      override fun close() {
        // Every contour is emitted back round to its first point.
        contours += SymbolContour(nodes.dropLast(1), controls.toList())
        nodes.clear()
        controls.clear()
      }
    },
  )
  return contours
}

/**
 * [sharp] and [rounded], two drawings of one shape, as one contour that is the first when [blend]
 * is 0 and the second when it is 1, exactly, whatever the other axes are.
 *
 * The two need not have the same points: a rounded corner has several where a sharp one has one. So
 * the points are aligned, in order, by where they are at all of [places], and a point with several
 * partners stays put along the curves between them. On the way from one to the other a corner then
 * grows as an arc.
 */
internal fun blendContours(
  sharp: SymbolContour,
  rounded: SymbolContour,
  places: List<FloatArray>,
  blend: (FormPoint, FormPoint) -> FormPoint,
): SymbolContour {
  val nodes = mutableListOf<FormPoint>()
  val controls = mutableListOf<FormPoint?>()
  val steps = align(sharp, rounded, places)
  for ((k, step) in steps.withIndex()) {
    val (i, j) = step
    val (i2, j2) = steps[(k + 1) % steps.size]
    nodes += blend(sharp.nodes[i], rounded.nodes[j])
    fun control(c: SymbolContour, from: Int, to: Int): FormPoint =
      if (from == to) c.nodes[from] else c.controls[from] ?: ((c.nodes[from] + c.nodes[to]) * 0.5f)
    val curved = (i != i2 && sharp.controls[i] != null) || (j != j2 && rounded.controls[j] != null)
    controls += if (curved) blend(control(sharp, i, i2), control(rounded, j, j2)) else null
  }
  return SymbolContour(nodes, controls)
}

/** Pairs of node indices, once round both contours, that keep partners close. */
private fun align(
  a: SymbolContour,
  b: SymbolContour,
  places: List<FloatArray>,
): List<Pair<Int, Int>> {
  val m = a.nodes.size
  val n = b.nodes.size
  val distances = FloatArray(m * n)
  for (coords in places) {
    val p = a.nodes.map { it.at(coords) }
    val q = b.nodes.map { it.at(coords) }
    for (i in 0 until m) for (j in 0 until n) distances[i * n + j] +=
      (p[i] - q[j]).let { it dot it }
  }
  fun distance(i: Int, j: Int) = distances[i % m * n + j % n]
  // Going round starts from a pair that surely belongs together: try the few closest.
  val starts =
    a.nodes.indices
      .flatMap { i -> b.nodes.indices.map { j -> i to j } }
      .sortedBy { (i, j) -> distance(i, j) }
      .take(START_PAIRS)
  var best: List<Pair<Int, Int>> = emptyList()
  var bestCost = Float.POSITIVE_INFINITY
  for ((i0, j0) in starts) {
    val cost = Array(m + 1) { FloatArray(n + 1) { Float.POSITIVE_INFINITY } }
    cost[0][0] = 0f
    for (i in 0..m) {
      for (j in 0..n) {
        if (i == 0 && j == 0) continue
        val before =
          minOf(
            if (i > 0 && j > 0) cost[i - 1][j - 1] else Float.POSITIVE_INFINITY,
            if (i > 0) cost[i - 1][j] else Float.POSITIVE_INFINITY,
            if (j > 0) cost[i][j - 1] else Float.POSITIVE_INFINITY,
          )
        cost[i][j] = before + distance(i0 + i, j0 + j)
      }
    }
    if (cost[m][n] >= bestCost) continue
    bestCost = cost[m][n]
    val path = mutableListOf<Pair<Int, Int>>()
    var i = m
    var j = n
    while (i > 0 || j > 0) {
      val both = if (i > 0 && j > 0) cost[i - 1][j - 1] else Float.POSITIVE_INFINITY
      val first = if (i > 0) cost[i - 1][j] else Float.POSITIVE_INFINITY
      val second = if (j > 0) cost[i][j - 1] else Float.POSITIVE_INFINITY
      when (minOf(both, first, second)) {
        both -> {
          i--
          j--
        }
        first -> i--
        else -> j--
      }
      path += (i0 + i) % m to (j0 + j) % n
    }
    best = path.reversed()
  }
  return best
}

private const val START_PAIRS = 6

/**
 * How far each point of the control [polygon], an outer edge, moves so that its edges move out by
 * [distance]: to where the moved edges meet, or a bounded way towards that at a sharp corner.
 */
internal fun outwardOffsets(polygon: List<Point>, distance: Float): List<Point> {
  val n = polygon.size
  // Outer edges run clockwise, with the outside on their left.
  val normals =
    List(n) { i ->
      val e = polygon[(i + 1) % n] - polygon[i]
      if (e.length < SAME_POINT) null else Point(-e.y / e.length, e.x / e.length)
    }
  if (normals.all { it == null }) return List(n) { Point(0f, 0f) }
  return List(n) { i ->
    val after = generateSequence(i) { (it + 1) % n }.firstNotNullOf { normals[it] }
    val before =
      generateSequence((i + n - 1) % n) { (it + n - 1) % n }.firstNotNullOf { normals[it] }
    val sum = before + after
    if (sum.length < 0.01f) before * distance
    else {
      // The meeting point is distance / cos(half the turn) along the bisector.
      val cosHalf = sqrt((1 + (before dot after)).coerceAtLeast(0f) / 2)
      sum * (min(distance / cosHalf.coerceAtLeast(0.01f), distance * MITER_LIMIT) / sum.length)
    }
  }
}

private const val SAME_POINT = 0.5f
private const val MITER_LIMIT = 1.5f

/** The smallest box around [this]. */
internal fun Iterable<Point>.bounds(): Bounds =
  Bounds(minOf { it.x }, minOf { it.y }, maxOf { it.x }, maxOf { it.y })

internal data class Bounds(val left: Float, val bottom: Float, val right: Float, val top: Float) {
  val width: Float
    get() = right - left

  val height: Float
    get() = top - bottom

  val center: Point
    get() = Point((left + right) / 2, (bottom + top) / 2)

  operator fun contains(o: Bounds) =
    o.left >= left - TOUCH &&
      o.right <= right + TOUCH &&
      o.bottom >= bottom - TOUCH &&
      o.top <= top + TOUCH

  private companion object {
    const val TOUCH = 1f
  }
}
