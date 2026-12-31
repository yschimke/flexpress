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

import kotlin.math.sqrt

/**
 * A [Symbol] worked out for a set of animated axes: [layers] to draw in order, each a filled
 * outline with holes cut in it. The font is no longer involved, and each outline can be written
 * ahead of time with [VariableTextOutline.encode].
 *
 * Every outline is in the same box, [VariableTextOutline.width] square with its top at the
 * ascender, and takes the same axis values.
 */
public class SymbolOutline
@InternalFlexpressApi
constructor(
  /** The animated axes, in the order each outline takes them. */
  public val axes: List<SymbolAxis>,
  /** The animated angles, times, levels and headings. */
  public val angles: List<SymbolAttribute>,
  /** What to draw, from the back to the front. */
  public val layers: List<SymbolLayer>,
)

/**
 * One filled shape of a [SymbolOutline]: [outline] moved by [moves], except inside any of [cuts].
 */
public class SymbolLayer
@InternalFlexpressApi
constructor(
  public val role: SymbolRole,
  /** The name of the icon this is, or is a part of. */
  public val icon: String,
  /** Which of the icon's [SymbolFont.parts] this is, or null when it is all of them. */
  public val part: Int?,
  public val outline: VariableTextOutline,
  public val moves: List<SymbolMove>,
  public val cuts: List<SymbolCut>,
)

/**
 * A region left out of a [SymbolLayer]: the inside of [outline], moved by [moves] of its own. Where
 * it [keeps], it is the only region drawn instead.
 */
public class SymbolCut
@InternalFlexpressApi
constructor(
  public val outline: VariableTextOutline,
  public val moves: List<SymbolMove>,
  /** The winding numbers there are inside [outline]: -1, 1 or both. Outside it is 0. */
  @InternalFlexpressApi public val windings: Set<Int>,
  public val keeps: Boolean = false,
)

/** How a [SymbolMove] moves what it applies to, by its amount. */
public enum class SymbolMotion {
  /** Clockwise about the move's point, by the amount in degrees. */
  Turn,
  /** Along the move's vector, the amount times its length. */
  Slide,
  /** To the amount times its size, about the move's point. The amount is above 0. */
  Grow,
}

/**
 * A [motion] that follows [by]: its amount is [scale] times that attribute's value plus [offset],
 * kept between [least] and [most]. [x] and [y] are its point or vector, in font units with y up. In
 * a list, the first is the outermost.
 */
public class SymbolMove
@InternalFlexpressApi
constructor(
  /** The angle, time, level or heading it follows. */
  public val by: SymbolAttribute,
  public val motion: SymbolMotion,
  public val x: Float,
  public val y: Float,
  /** The amount for each unit of the value: 1 for an angle, 30 for the hours of an hour hand. */
  public val scale: Float = 1f,
  public val offset: Float = 0f,
  public val least: Float = Float.NEGATIVE_INFINITY,
  public val most: Float = Float.POSITIVE_INFINITY,
) {
  /** The amount where [by]'s value is [value]. */
  public fun amount(value: Float): Float = (value * scale + offset).coerceIn(least, most)
}

/**
 * The fonts [Symbol]s are drawn from: one variable icon font such as Material Symbols, or its sharp
 * and rounded styles, which adds a [SymbolAxis.Roundness] between them that neither font has.
 *
 * At roundness 0 an outline is exactly [font]'s and at 100 exactly [rounded]'s, at every value of
 * the other axes. Between them each corner is an arc on its way to the rounded one.
 *
 * Google's single `Material Symbols` font has a `ROND` axis of its own, but it only swaps whole
 * glyphs at 25 and 75, which is not applied here: use the Sharp and Rounded fonts instead.
 *
 * @param font The icon font, or its sharp style.
 * @param rounded The same icons in a rounded style, with the same axes.
 */
public class SymbolFont(
  public val font: VariableFont,
  public val rounded: VariableFont? = null,
) {
  init {
    require(rounded == null || rounded.unitsPerEm == font.unitsPerEm && rounded.axes == font.axes) {
      "the two styles must have the same axes and units per em"
    }
  }

  /** The axes that can be animated or fixed. */
  public val axes: List<FontAxis> =
    font.axes +
      if (rounded == null) emptyList()
      else listOf(FontAxis(SymbolAxis.Roundness.tag, 0f, 0f, ROUNDNESS_MAX))

  /** Whether the font has [icon], which must be a single one. */
  public operator fun contains(icon: Symbol): Boolean = glyph(font, icon.name) != null

  private val outlines =
    object : LinkedHashMap<List<Any?>, SymbolOutline>(CACHE_SIZE, 0.75f, true) {
      override fun removeEldestEntry(eldest: MutableMap.MutableEntry<List<Any?>, SymbolOutline>) =
        size > CACHE_SIZE
    }

  /**
   * The separate shapes of [icon], which must be a single one, the largest first: what
   * [Symbol.inParts] draws one by one and [Symbol.turning] can turn. They are the shapes of the
   * unfilled icon.
   */
  public fun parts(icon: Symbol): List<SymbolPart> = parts(icon.name)

  internal fun parts(name: String): List<SymbolPart> = partsOf(name).map { it.part }

  private val Symbol.name: String
    get() = requireNotNull(node as? SymbolNode.Glyph) { "$this is not a single icon" }.name

  internal fun partsOf(name: String): List<ContourGroup> {
    val id = requireNotNull(glyph(font, name)) { "the font has no icon '$name'" }
    return synchronized(groups) { groups.getOrPut(id) { findParts(font, id) } }
  }

  private val groups = HashMap<Int, List<ContourGroup>>()

  /**
   * [symbol] worked out for animating [axes], the others held at [location]. They can be any of the
   * font's axes, any angle the symbol is [turning][Symbol.turning] by and any time, level or
   * heading it is showing. A badge or inset is a little bolder than its place in the font's
   * weights, so that it stays legible at its smaller size.
   *
   * With [pixelSize], the size in pixels the symbol will be drawn at, the outlines are simplified
   * as [VariableFont.outline] does. [rightToLeft] puts the start on the right; icons are not
   * mirrored.
   *
   * Recent results are kept, so asking again is quick.
   *
   * @throws IllegalArgumentException when the font lacks an icon, an axis or, to animate roundness,
   *   the same parts in both styles of an icon.
   */
  public fun outline(
    symbol: Symbol,
    axes: List<SymbolAttribute>,
    location: Map<out SymbolAttribute, Float> = emptyMap(),
    pixelSize: Float? = null,
    rightToLeft: Boolean = false,
  ): SymbolOutline {
    val key = listOf(symbol, axes, location, pixelSize, rightToLeft)
    synchronized(outlines) { outlines[key] }
      ?.let {
        return it
      }
    val made = SymbolLayout(this, axes, location, pixelSize, rightToLeft).outline(symbol.node)
    synchronized(outlines) { outlines[key] = made }
    return made
  }

  internal companion object {
    const val ROUNDNESS_MAX = 100f
    private const val CACHE_SIZE = 32

    fun glyph(font: VariableFont, name: String): Int? =
      font.shape(name).singleOrNull()?.takeIf { it != 0 }
  }
}

/** A filled outline being placed, with the weight it takes from the axis. */
private data class Piece(
  val role: SymbolRole,
  val icon: String,
  val contours: List<SymbolContour>,
  val weight: WeightMap,
  val part: Int? = null,
  val moves: List<SymbolMove> = emptyList(),
  val cuts: List<Cut> = emptyList(),
)

/**
 * A region taken out of a piece, following the weight and moves of the piece it comes from. With
 * [part] it is that part of the same base icon, and moves when the part does.
 */
private data class Cut(
  val contours: List<SymbolContour>,
  val weight: WeightMap,
  val moves: List<SymbolMove>,
  val windings: Set<Int>,
  val part: Int? = null,
  /** Whether this is the only region left instead. */
  val keeps: Boolean = false,
)

/**
 * The weight a part drawn small takes when the symbol's is `v`: `gain × v + offset`. Stroke width
 * is close to linear in Material Symbols' weight, as `k × (weight + STROKE_ORIGIN)`.
 */
private data class WeightMap(val gain: Float) {
  val offset: Float
    get() = STROKE_ORIGIN * (gain - 1)

  operator fun invoke(weight: Float) = gain * weight + offset

  /**
   * For something drawn at [scale] of this: strokes keep half (geometrically) of what they lose.
   */
  fun at(scale: Float) = if (scale >= 1f) this else WeightMap(gain / sqrt(scale))

  private companion object {
    const val STROKE_ORIGIN = 76f
  }
}

/** Places the parts of a symbol, in font units with the em box from 0 to [em] both ways. */
private class SymbolLayout(
  private val symbols: SymbolFont,
  variables: List<SymbolAttribute>,
  private val fixed: Map<out SymbolAttribute, Float>,
  private val pixelSize: Float?,
  private val rightToLeft: Boolean,
) {
  private val font = symbols.font
  private val tags = symbols.axes.map { it.tag }.toSet()
  private val animated = variables.filterIsInstance<SymbolAxis>()
  private val axes = animated.map { it.tag }
  private val angles = variables.filter { it !is SymbolAxis }
  private val location = buildMap {
    for ((attribute, value) in fixed) if (attribute is SymbolAxis) put(attribute.tag, value)
  }
  private val em = font.unitsPerEm.toFloat()
  private val weightIndex = font.axes.indexOfFirst { it.tag == WEIGHT_AXIS }
  /** The [SymbolAxis.Roundness]'s index, after the font's own axes. */
  private val roundnessIndex = font.axes.size
  private val indices = axes.map { tag -> symbols.axes.indexOfFirst { it.tag == tag } }
  private val roundness =
    (location[SymbolAxis.Roundness.tag] ?: 0f).coerceIn(0f, SymbolFont.ROUNDNESS_MAX) /
      SymbolFont.ROUNDNESS_MAX
  private val roundnessTent = listOf(Tent(roundnessIndex, 0f, 1f, 1f))
  private val gap = em * GAP

  private val turned = mutableSetOf<SymbolAttribute>()

  fun outline(node: SymbolNode): SymbolOutline {
    val pieces = build(node, WeightMap(1f), 1f)
    val unknown =
      (animated + angles + fixed.keys).filter {
        if (it is SymbolAxis) it.tag !in tags else it !in turned
      }
    require(unknown.isEmpty()) {
      "$unknown are neither the font's axes, $tags, "
    }
    return SymbolOutline(
      animated,
      angles,
      pieces.map { piece ->
        SymbolLayer(
          piece.role,
          piece.icon,
          piece.part,
          compile(piece.contours, piece.weight, allowKeys = true),
          piece.moves,
          piece.cuts.map {
            SymbolCut(
              compile(it.contours, it.weight, allowKeys = false),
              it.moves,
              it.windings,
              it.keeps,
            )
          },
        )
      },
    )
  }

  /**
   * [node]'s pieces filling the em box, to be drawn at [scale] of it by whoever asked: gaps are
   * made larger by as much, to be the same width in the end.
   */
  private fun build(node: SymbolNode, weight: WeightMap, scale: Float): List<Piece> =
    when (node) {
      is SymbolNode.Glyph ->
        listOf(Piece(SymbolRole.Base, node.name, glyph(node.name, weight), weight))
      is SymbolNode.Parted ->
        build(node.base, weight, scale).flatMap { if (it.splits) split(it) else listOf(it) }
      is SymbolNode.Turned -> turned(node, build(node.base, weight, scale))
      is SymbolNode.Telling -> telling(node, build(node.base, weight, scale))
      is SymbolNode.Levelled -> levelled(node, build(node.base, weight, scale).single())
      is SymbolNode.Headed -> headed(node, build(node.base, weight, scale))
      is SymbolNode.Slashed -> slashed(build(node.base, weight, scale), weight)
      is SymbolNode.Badged -> {
        val base = build(node.base, weight, scale)
        val size = node.size.scale
        val badge = build(node.badge, weight.at(size), scale * size)
        val ink = ink(base)
        val own = ink(badge)
        val start = node.corner == BadgeCorner.TopStart || node.corner == BadgeCorner.BottomStart
        val top = node.corner == BadgeCorner.TopStart || node.corner == BadgeCorner.TopEnd
        val width = own.width * size
        val height = own.height * size
        // Hang a little past the base's own corner, but not out of the box.
        val left = start != rightToLeft
        val x =
          if (left) (ink.left - width * OVERHANG).coerceAtLeast(0f)
          else (ink.right + width * OVERHANG).coerceAtMost(em) - width
        val y =
          if (top) (ink.top + height * OVERHANG).coerceAtMost(em) - height
          else (ink.bottom - height * OVERHANG).coerceAtLeast(0f)
        val towardsEnd = if (rightToLeft) -node.x else node.x
        val placed =
          badge.placed(
            size,
            x - own.left * size + towardsEnd * em,
            y - own.bottom * size - node.y * em,
            SymbolRole.Badge,
          )
        base.cutBy(silhouettes(placed, gap / scale)) + placed
      }
      is SymbolNode.Stacked -> {
        val back = build(node.back, weight, scale)
        val front = build(node.front, weight.at(node.scale), scale * node.scale)
        val from = ink(front).center
        val to = ink(back).center
        val towardsEnd = if (rightToLeft) -node.x else node.x
        val placed =
          front.placed(
            node.scale,
            to.x - from.x * node.scale + towardsEnd * em,
            to.y - from.y * node.scale - node.y * em,
            SymbolRole.Inset,
          )
        back.cutBy(silhouettes(placed, gap / scale)) + placed
      }
      is SymbolNode.Contained -> contained(node, weight, scale)
    }

  /** All of this as a region to take out of something else. */
  private fun Piece.cut(): Cut {
    val windings =
      symbols.partsOf(icon).filter { part == null || it.part.index == part }.map { it.winding }
    return Cut(contours, weight, moves, windings.toSet())
  }

  private val Piece.splits: Boolean
    get() = role == SymbolRole.Base && part == null

  /** [piece], a whole icon, as its separate parts. */
  private fun split(piece: Piece): List<Piece> {
    val groups = symbols.partsOf(piece.icon)
    require(groups.flatMap { it.contours }.distinct().size == piece.contours.size) {
      "'${piece.icon}' is drawn from different shapes when it is round, so it has no parts there"
    }
    return groups.map { group ->
      val contours = group.contours.map { piece.contours[it] }
      val own =
        group.hand?.let { hand ->
          contours.map {
            requireNotNull(hand.of(it, rest(piece.weight))) {
              "'${piece.icon}' has no separate ${hand.hand} hand here"
            }
          }
        }
      piece.copy(part = group.part.index, contours = own ?: contours)
    }
  }

  private fun turned(node: SymbolNode.Turned, base: List<Piece>): List<Piece> {
    turned += node.angle
    val part =
      node.part?.let {
        // The first icon drawn is the one whose parts are meant.
        val icon = base.first { piece -> piece.splits || piece.part != null }.icon
        requireNotNull(symbols.parts(icon).getOrNull(it)) { "'$icon' has no part $it" }
      }
    val turn =
      SymbolMove(
        node.angle,
        SymbolMotion.Turn,
        em * (node.pivotX ?: part?.pivotX ?: 0.5f),
        em * (1 - (node.pivotY ?: part?.pivotY ?: 0.5f)),
      )
    if (part != null) return base.apart().turn(part.index, turn)
    return base.map { piece ->
      piece.copy(
        moves = listOf(turn) + piece.moves,
        cuts = piece.cuts.map { it.copy(moves = listOf(turn) + it.moves) },
      )
    }
  }

  private fun List<Piece>.apart() = flatMap { if (it.splits) apart(it) else listOf(it) }

  /**
   * Only the base icon's [part] turned, with the holes it makes in others: not a badge, nor the
   * badge's gap. [reshape] changes the part first.
   */
  private fun List<Piece>.turn(
    part: Int,
    turn: SymbolMove,
    reshape: (SymbolContour, WeightMap) -> SymbolContour = { contour, _ -> contour },
  ): List<Piece> = map { piece ->
    val cuts =
      piece.cuts.map { cut ->
        if (cut.part != part) cut
        else
          cut.copy(
            contours = cut.contours.map { reshape(it, cut.weight) },
            moves = listOf(turn) + cut.moves,
          )
      }
    if (piece.role != SymbolRole.Base || piece.part != part) piece.copy(cuts = cuts)
    else
      piece.copy(
        contours = piece.contours.map { reshape(it, piece.weight) },
        moves = listOf(turn) + piece.moves,
        cuts = cuts,
      )
  }

  private fun telling(node: SymbolNode.Telling, base: List<Piece>): List<Piece> {
    turned += node.time
    val icon = base.first().icon
    val hands =
      symbols.partsOf(icon).mapNotNull { group -> group.hand?.let { group.part.index to it } }
    require(hands.isNotEmpty()) { "'$icon' has no clock hands" }
    val minute = hands.first { it.second.hand == ClockHand.Minute }.second
    return hands.fold(base.apart()) { pieces, (part, hand) ->
      val hour = hand.hand == ClockHand.Hour
      val rate = if (hour) HOUR_DEGREES else MINUTE_DEGREES
      val turn =
        SymbolMove(node.time, SymbolMotion.Turn, hand.pivot.x, hand.pivot.y, rate, -hand.rest)
      val spare = if (hour) hand.length - minute.length * HOUR_LENGTH else 0f
      if (spare <= 0) pieces.turn(part, turn)
      else
        pieces.turn(part, turn) { contour, weight ->
          hand.shortened(contour, spare, rest(weight))
        }
    }
  }

  private fun headed(node: SymbolNode.Headed, base: List<Piece>): List<Piece> {
    turned += node.heading
    val pointer = POINTERS[node.base.name]
    val part = pointer?.part?.let { symbols.parts(node.base.name).getOrNull(it) }
    val move =
      SymbolMove(
        node.heading,
        SymbolMotion.Turn,
        em * (part?.pivotX ?: 0.5f),
        em * (1 - (part?.pivotY ?: 0.5f)),
        offset = -(pointer?.drawn ?: 0f),
      )
    return if (part != null) base.apart().turn(part.index, move)
    else base.map { it.copy(moves = listOf(move) + it.moves) }
  }

  /** [piece], a whole icon, with the level it shows: see [Symbol.showingLevel]. */
  private fun levelled(node: SymbolNode.Levelled, piece: Piece): List<Piece> {
    turned += node.level
    val scale = LEVEL_SCALES[piece.icon]
    scale?.needle?.let {
      return needled(node, piece, it)
    }
    // Where the level reaches is the same whatever moves, so it has to fit every size there is.
    val places = extremes(piece.weight)
    fun List<Piece>.polygons() = flatMap { p ->
      p.contours.flatMap { c -> places.map { c.flatten(it) } }
    }
    val openings = if (scale?.lights == true) emptyList() else openings(piece)
    val filled = openings.isNotEmpty()
    val (still, rising) =
      if (filled) listOf(piece) to openings
      else if (scale == null || scale.still == 0) emptyList<Piece>() to listOf(piece)
      else split(piece).partition { it.part!! < scale.still }
    val shape = rising.polygons()
    val box = shape.flatten().bounds()
    val direction =
      node.direction
        ?: scale?.direction
        ?: if (box.width > box.height * WIDE) LevelDirection.Right else LevelDirection.Up
    val reaches = reaches(node.level, direction, shape, scale)
    val lit = rising.flatMap { p ->
      reaches.map { p.copy(role = SymbolRole.Level, cuts = p.cuts + it) }
    }
    return if (filled) still + lit
    else still + rising.map { it.copy(role = SymbolRole.Track) } + lit
  }

  /** The dial [piece] with its needle turned from one end of its [sweep] to the other. */
  private fun needled(node: SymbolNode.Levelled, piece: Piece, sweep: Needle): List<Piece> {
    val group = symbols.partsOf(piece.icon)[sweep.part]
    val shape = piece.contours[group.contours.single()].flatten(rest(piece.weight))
    // It turns about the middle of its hub, which is as far from its edges as it gets.
    val box = shape.bounds()
    val hub =
      (0..NEEDLE_GRID)
        .flatMap { i ->
          (0..NEEDLE_GRID).map { j ->
            Point(box.left + box.width * i / NEEDLE_GRID, box.bottom + box.height * j / NEEDLE_GRID)
          }
        }
        .filter { shape.encloses(it) }
        .maxBy { shape.distanceTo(it) }
    val tip = shape.maxBy { (it - hub).length } - hub
    val drawn = Math.toDegrees(kotlin.math.atan2(tip.x, tip.y).toDouble()).toFloat()
    val move = move(node.level, SymbolMotion.Turn, hub, sweep.from - drawn, sweep.to - drawn)
    val spare = 1 - sweep.size
    return apart(piece).turn(sweep.part, move) { contour, _ ->
      contour.map { it * sweep.size + FormPoint(constant(hub.x * spare), constant(hub.y * spare)) }
    }
  }

  /** A move that goes [from] one amount [to] another as [level] goes over its range. */
  private fun move(
    level: SymbolLevel,
    motion: SymbolMotion,
    at: Point,
    from: Float,
    to: Float,
    least: Float = minOf(from, to),
    most: Float = maxOf(from, to),
  ): SymbolMove {
    val scale = (to - from) / (level.range.endInclusive - level.range.start)
    val offset = from - level.range.start * scale
    return SymbolMove(level, motion, at.x, at.y, scale, offset, least, most)
  }

  /**
   * The region [level] has reached of [shape], as the regions to keep of it, together. Going round
   * takes two: a half turn each.
   */
  private fun reaches(
    level: SymbolLevel,
    direction: LevelDirection,
    shape: List<List<Point>>,
    scale: LevelScale?,
  ): List<List<Cut>> {
    val points = shape.flatten()
    val box = points.bounds()
    val start = scale?.start ?: 0f
    fun keep(contour: List<Point>, controls: List<Point?>, vararg moves: SymbolMove): Cut {
      fun form(p: Point) = FormPoint(constant(p.x), constant(p.y))
      val outline = SymbolContour(contour.map(::form), controls.map { it?.let(::form) })
      return Cut(listOf(outline), WeightMap(1f), moves.toList(), OUTER_EDGE, keeps = true)
    }
    /** Everything behind the line through [at] across [along]. */
    fun behind(at: Point, along: Point, vararg moves: SymbolMove): Cut {
      val far = em * BEYOND
      val side = Point(-along.y, along.x) * far
      val back = along * -far
      return keep(
        listOf(at - side, at - side + back, at + side + back, at + side),
        List(4) { null },
        *moves,
      )
    }
    fun rising(at: Point, along: Point, length: Float) =
      listOf(
        listOf(
          behind(at, along, move(level, SymbolMotion.Slide, along, length * start, length)),
        ),
      )
    return when (direction) {
      LevelDirection.Up -> rising(Point(0f, box.bottom), Point(0f, 1f), box.height)
      LevelDirection.Down -> rising(Point(0f, box.top), Point(0f, -1f), box.height)
      LevelDirection.Left -> rising(Point(box.right, 0f), Point(-1f, 0f), box.width)
      LevelDirection.Right -> rising(Point(box.left, 0f), Point(1f, 0f), box.width)
      LevelDirection.Outward -> {
        val from = scale?.source ?: Point(0.5f, 0f)
        val source = Point(box.left + box.width * from.x, box.bottom + box.height * from.y)
        val near =
          if (shape.any { it.encloses(source) }) 0f else shape.minOf { it.distanceTo(source) }
        val far = points.maxOf { (it - source).length } * 1.001f
        val step = 2 * Math.PI / CIRCLE_CURVES
        fun around(angle: Double, radius: Float) =
          source +
            Point(kotlin.math.sin(angle).toFloat(), kotlin.math.cos(angle).toFloat()) * radius
        val bend = (far / kotlin.math.cos(step / 2)).toFloat()
        val least = maxOf(near / far, SMALLEST)
        listOf(
          listOf(
            keep(
              List(CIRCLE_CURVES) { around(step * it, far) },
              List(CIRCLE_CURVES) { around(step * (it + 0.5), bend) },
              move(level, SymbolMotion.Grow, source, least, 1f),
            ),
          ),
        )
      }
      LevelDirection.Around -> {
        // Half planes to the right and left of the middle.
        val right = Point(-1f, 0f)
        val left = Point(1f, 0f)
        val seam = em * AROUND_SEAM
        /** One whose edge comes in, all but at once, when the level passes [from]. */
        fun half(side: Point, from: Float, over: Float): Cut {
          val steep = (over + 2 * seam) / AROUND_SNAP
          val span = level.range.endInclusive - level.range.start
          val zero = level.range.start + from * span
          val scale = steep / span
          val offset = -2 * seam - zero * scale
          val move =
            SymbolMove(
              level,
              SymbolMotion.Slide,
              side.x,
              side.y,
              scale,
              offset,
              -2 * seam,
              over,
            )
          return behind(box.center, side, move)
        }
        fun turning(over: Float, least: Float, most: Float) =
          behind(
            box.center + right * over,
            right,
            move(level, SymbolMotion.Turn, box.center, -180f, 180f, least, most),
          )
        // Neither shows a sliver along the middle before its turn, nor is there a seam after.
        listOf(
          listOf(half(right, 0f, 0f), turning(0f, -180f, 0f)),
          listOf(half(left, 0.5f, seam), turning(seam, 0f, 180f)),
        )
      }
    }
  }

  /** The openings of [piece], a whole icon, filled up to the middle of the lines round them. */
  private fun openings(piece: Piece): List<Piece> {
    val rest = rest(piece.weight)
    val groups = symbols.partsOf(piece.icon).filter { it.part.inside == null }
    val holes =
      groups
        .flatMap { it.contours }
        .filter { it in piece.contours.indices }
        .map { piece.contours[it] }
        .map { it to it.flatten(rest).signedArea() }
    val largest = holes.maxOfOrNull { it.second } ?: return emptyList()
    if (largest < em * em * OPENING) return emptyList()
    val filling =
      holes
        .filter { it.second > largest * SAME_OPENING }
        .map { (hole, _) -> grown(hole.reversed(), rest, em * SEAM * 2) }
    // What is in an opening stays clear of what fills it.
    val inside =
      split(piece)
        .filter { p -> symbols.parts(piece.icon)[p.part!!].inside != null }
        .flatMap { p ->
          p.contours
            .map { if (it.flatten(rest).signedArea() > 0) it.reversed() else it }
            .map { Cut(listOf(grown(it, rest, gap / 2)), piece.weight, emptyList(), OUTER_EDGE) }
        }
    return listOf(piece.copy(contours = filling, cuts = inside))
  }

  /** [rest], and both ends of each of the font's axes that is animated. */
  private fun extremes(weight: WeightMap): List<FloatArray> {
    val rest = rest(weight)
    return listOf(rest) +
      indices
        .filter { it < roundnessIndex && font.axes[it].tag != FILL_AXIS }
        .flatMap { i ->
          val axis = font.axes[i]
          listOf(axis.minValue, axis.maxValue).map { value ->
            val at = if (axis.tag == WEIGHT_AXIS) weight(value) else value
            rest.copyOf().also { it[i] = font.normalize(mapOf(axis.tag to at))[i] }
          }
        }
  }

  /**
   * [piece], a whole icon, as parts that can move. One inside another is a hole in it where that is
   * filled, and filled where it is not, so each is cut out of the other.
   */
  private fun apart(piece: Piece): List<Piece> {
    val parts = symbols.parts(piece.icon)
    val pieces = split(piece)
    return pieces.map { one ->
      val i = one.part!!
      val related = pieces.filter { parts[it.part!!].inside == i || parts[i].inside == it.part }
      one.copy(cuts = one.cuts + related.map { it.cut().copy(part = it.part) })
    }
  }

  private fun contained(
    node: SymbolNode.Contained,
    weight: WeightMap,
    scale: Float,
  ): List<Piece> {
    val name =
      requireNotNull((node.container as? SymbolNode.Glyph)?.name) {
        "only a single icon can contain another, not ${node.container}"
      }
    val container = build(node.container, weight, scale).single()
    // The opening is the largest inner edge of the outline, even when the container is drawn
    // filled.
    val outlined = SymbolLayout(symbols, emptyList(), fixed - SymbolAxis.Fill, null, rightToLeft)
    val opening =
      outlined
        .glyph(name, weight)
        .map { it.flatten(outlined.rest(weight)) }
        .filter { it.signedArea() > 0 }
        .maxByOrNull { it.signedArea() }
    requireNotNull(opening) { "'$name' has no opening to put another icon in" }
    val outline =
      build(node.content, weight, scale).flatMap { piece ->
        piece.contours.flatMap { it.flatten(rest(piece.weight)) }
      }
    val (size, x, y) = fit(outline, opening, gap / scale)
    val content =
      build(node.content, weight.at(size), scale * size).placed(size, x, y, SymbolRole.Inset)
    // A level is part of the icon it fills, not a hole of its own.
    val holes = content.filter { it.role != SymbolRole.Level }
    // Where the container is filled the content is a hole in it; elsewhere the content is filled.
    return listOf(container).cutBy(holes.map { it.cut() }) + content.cutBy(listOf(container.cut()))
  }

  /** The largest scale and the offsets that put [shape] in [opening], [margin] from its edge. */
  private fun fit(
    shape: List<Point>,
    opening: List<Point>,
    margin: Float,
  ): Triple<Float, Float, Float> {
    val center = shape.bounds().center
    // The points that can touch the edge first: the furthest out in each of several directions.
    val hull =
      List(HULL_DIRECTIONS) { i ->
          val angle = 2 * Math.PI * i / HULL_DIRECTIONS
          val d = Point(kotlin.math.cos(angle).toFloat(), kotlin.math.sin(angle).toFloat())
          shape.maxBy { it dot d } - center
        }
        .distinct()
    val box = opening.bounds()
    var best = 0f
    var at = box.center
    fun fits(scale: Float, c: Point) = hull.all {
      val p = c + it * scale
      opening.encloses(p) && opening.distanceTo(p) >= margin
    }
    // From the middle out, so that an equally good place nearer the middle wins.
    val places =
      (0..FIT_GRID)
        .flatMap { i ->
          (0..FIT_GRID).map { j ->
            Point(
              box.left + box.width * (i / FIT_GRID.toFloat()),
              box.bottom + box.height * (j / FIT_GRID.toFloat()),
            )
          }
        }
        .sortedBy { (it - box.center).length }
    var bestScore = 0f
    for (place in places) {
      // Being off the middle has to be worth it.
      val price = OFF_CENTER * (place - box.center).length / em
      var scale = bestScore + price + FIT_STEP
      if (scale > MAX_INSET) break
      if (!fits(scale, place)) continue
      while (scale + FIT_STEP <= MAX_INSET && fits(scale + FIT_STEP, place)) scale += FIT_STEP
      best = scale
      bestScore = scale - price
      at = place
    }
    require(best > 0f) { "the container's opening is too small for another icon" }
    return Triple(best, at.x - center.x * best, at.y - center.y * best)
  }

  /** [base] struck through by the font's own minus sign, lengthened and turned. */
  private fun slashed(base: List<Piece>, weight: WeightMap): List<Piece> {
    val bar = glyph(SLASH_GLYPH, weight)
    val rest = rest(weight)
    val center = bar.flatMap { it.flatten(rest) }.bounds().center
    val middle = em / 2
    fun placed(p: FormPoint, dy: Float): FormPoint {
      val at = p.at(rest)
      val along = p.x + constant((if (at.x < center.x) -em else em) * SLASH_EXTRA - center.x)
      val across = p.y + constant(dy - center.y)
      // Along runs down to the right, so across points up to the right.
      return FormPoint(
        (along + across) * SQRT_HALF + constant(middle),
        (across - along) * SQRT_HALF + constant(middle),
      )
    }
    val slash = bar.map { c -> c.map { placed(it, 0f) } }
    // As in Material's own struck-through icons, only the upper right side has a gap. The other
    // side of the cut is just under the slash, so that no seam shows between them.
    val cut = bar.map { c ->
      c.map { placed(it, if (it.at(rest).y > center.y) em * SLASH_GAP else em * SEAM) }
    }
    return base.cutBy(listOf(Cut(cut, weight, emptyList(), OUTER_EDGE))) +
      Piece(SymbolRole.Slash, SLASH_GLYPH, slash, weight)
  }

  /** The icon [name]'s contours at [weight], with the animated axes in their forms. */
  private fun glyph(name: String, weight: WeightMap): List<SymbolContour> {
    val sharp = contours(font, name, weight)
    val rounded = symbols.rounded ?: return sharp
    val animated = roundnessIndex in indices
    if (!animated && roundness == 0f) return sharp
    val other = contours(rounded, name, weight)
    // An icon drawn from different shapes in the two styles still has each style's own outline.
    if (!animated && roundness == 1f && sharp.size != other.size) return other
    require(sharp.size == other.size) {
      "'$name' has ${sharp.size} parts in one style and ${other.size} in the other, " +
        "so its roundness cannot be animated"
    }
    val rest = rest(weight)
    // A contour that fills a hole is a single point when the icon is not filled, so look at it
    // filled as well.
    val places =
      if (FILL_AXIS !in axes) listOf(rest)
      else {
        val filled =
          rest.copyOf().also { it[font.axes.indexOfFirst { a -> a.tag == FILL_AXIS }] = 1f }
        listOf(rest, filled)
      }
    // In the sharp font's order, which is what the parts go by.
    val pairs = pair(sharp, other, places)
    if (!animated && roundness == 1f) return pairs.map { it.second }
    return pairs.map { (a, b) ->
      blendContours(a, b, places) { p, q ->
        if (animated) FormPoint(blend(p.x, q.x), blend(p.y, q.y))
        else p * (1 - roundness) + q * roundness
      }
    }
  }

  /** Each contour of [a] with the one of [b] that moves the same way and is closest to it. */
  private fun pair(
    a: List<SymbolContour>,
    b: List<SymbolContour>,
    places: List<FloatArray>,
  ): List<Pair<SymbolContour, SymbolContour>> {
    fun off(one: List<Point>, other: List<Point>): Float {
      val p = one.bounds()
      val q = other.bounds()
      val apart =
        Point(p.left - q.left, p.bottom - q.bottom).length +
          Point(p.right - q.right, p.top - q.top).length
      return if (one.signedArea() * other.signedArea() < 0) apart + 2 * em else apart
    }
    val left = b.map { c -> c to places.map { c.flatten(it) } }.toMutableList()
    return a.map { contour ->
      val polygons = places.map { contour.flatten(it) }
      val match = left.minBy { (_, others) -> polygons.zip(others) { p, q -> off(p, q) }.sum() }
      left -= match
      contour to match.first
    }
  }

  private fun contours(
    from: VariableFont,
    name: String,
    weight: WeightMap,
  ): List<SymbolContour> {
    val id = requireNotNull(SymbolFont.glyph(from, name)) { "the font has no icon '$name'" }
    val specialization =
      AxisSpecialization(indices.filter { it < roundnessIndex }.toSet(), fixedCoords(weight))
    val center = from.variedOutline(id).advance.constant
    // Icons are drawn an em wide; anything else is moved to the middle of it.
    val shift = constant((em - center) / 2)
    return from.symbolContours(id, specialization::specialize).map { c ->
      if (center == em) c else c.map { FormPoint(it.x + shift, it.y) }
    }
  }

  private fun fixedCoords(weight: WeightMap): FloatArray {
    val moved =
      if (weightIndex < 0) location
      else
        location +
          (WEIGHT_AXIS to weight(location[WEIGHT_AXIS] ?: font.axes[weightIndex].defaultValue))
    return font.normalize(moved)
  }

  /** Where things are placed: the animated axes at their defaults, and the rest where they are. */
  private fun rest(weight: WeightMap): FloatArray {
    val at = location - axes.toSet()
    val moved =
      if (weightIndex < 0) at
      else at + (WEIGHT_AXIS to weight(at[WEIGHT_AXIS] ?: font.axes[weightIndex].defaultValue))
    return font.normalize(moved) + 0f
  }

  /** `p + roundness × (q − p)`, each of the two with its own variation. */
  private fun blend(p: AnimatedForm, q: AnimatedForm): AnimatedForm {
    if (p == q) return p
    val delta = q - p
    val terms = LinkedHashMap(p.terms)
    if (delta.constant != 0f) terms[roundnessTent] = delta.constant
    for ((region, k) in delta.terms) if (k != 0f) terms[region + roundnessTent] = k
    return AnimatedForm(p.constant, terms)
  }

  private fun ink(pieces: List<Piece>): Bounds =
    pieces.flatMap { p -> p.contours.flatMap { it.flatten(rest(p.weight)) } }.bounds()

  private fun List<Piece>.placed(
    scale: Float,
    dx: Float,
    dy: Float,
    role: SymbolRole,
  ): List<Piece> {
    val x = constant(dx)
    val y = constant(dy)
    fun List<SymbolContour>.placed() = map { c ->
      c.map { FormPoint(it.x * scale + x, it.y * scale + y) }
    }
    fun List<SymbolMove>.moved() = map {
      // A distance has no place.
      val at = if (it.motion == SymbolMotion.Slide) Point(0f, 0f) else Point(dx, dy)
      val px = it.x * scale + at.x
      val py = it.y * scale + at.y
      SymbolMove(it.by, it.motion, px, py, it.scale, it.offset, it.least, it.most)
    }
    return map { p ->
      val shows = p.role == SymbolRole.Level || p.role == SymbolRole.Track
      p.copy(
        role = if (shows) p.role else role,
        contours = p.contours.placed(),
        moves = p.moves.moved(),
        cuts =
          p.cuts.map {
            it.copy(contours = it.contours.placed(), moves = it.moves.moved(), part = null)
          },
      )
    }
  }

  private fun List<Piece>.cutBy(cuts: List<Cut>): List<Piece> = map {
    it.copy(cuts = it.cuts + cuts)
  }

  /** Everything within the outer edges of [pieces] or [grow] outside them, one cut per edge. */
  private fun silhouettes(pieces: List<Piece>, grow: Float): List<Cut> {
    val outer = pieces.flatMap { piece ->
      val rest = rest(piece.weight)
      piece.contours
        .map { Triple(it, it.flatten(rest), piece) }
        .filter { (_, polygon, _) -> polygon.signedArea() < 0 }
    }
    return outer.indices
      .filter { i ->
        // An edge inside another's shape adds nothing.
        outer.indices.none { j ->
          j != i &&
            outer[i].third.moves == outer[j].third.moves &&
            outer[i].second.isInside(outer[j].second) &&
            (j < i || !outer[j].second.isInside(outer[i].second))
        }
      }
      .map { i ->
        val (contour, _, piece) = outer[i]
        val edge = grown(contour, rest(piece.weight), grow)
        Cut(listOf(edge), piece.weight, piece.moves, OUTER_EDGE)
      }
  }

  /** [contour] with its edges moved out by [distance], as measured at [rest] and both styles. */
  private fun grown(contour: SymbolContour, rest: FloatArray, distance: Float): SymbolContour {
    val sharp = outwardOffsets(contour.controlPolygon(rest), distance)
    val moves =
      if (roundnessIndex !in indices) sharp.map { FormPoint(constant(it.x), constant(it.y)) }
      else {
        val round = rest.copyOf().also { it[roundnessIndex] = 1f }
        val rounded = outwardOffsets(contour.controlPolygon(round), distance)
        sharp.zip(rounded) { a, b ->
          FormPoint(blend(constant(a.x), constant(b.x)), blend(constant(a.y), constant(b.y)))
        }
      }
    val next = moves.iterator()
    val nodes = mutableListOf<FormPoint>()
    val controls = mutableListOf<FormPoint?>()
    for (i in contour.nodes.indices) {
      nodes += contour.nodes[i] + next.next()
      controls += contour.controls[i]?.let { it + next.next() }
    }
    return SymbolContour(nodes, controls)
  }

  private fun compile(
    contours: List<SymbolContour>,
    weight: WeightMap,
    allowKeys: Boolean,
  ): VariableTextOutline {
    val verbs = mutableListOf<Int>()
    val coords = mutableListOf<AnimatedForm>()
    contours.forEach { it.emit(verbs, coords) }
    return font.assembleOutline(
      verbs,
      coords,
      axes,
      { tent -> indices.indexOf(tent.axis) to ramps(tent, weight) },
      width = em,
      ascender = font.unitsPerEm,
      descender = 0,
      pixelSize = pixelSize,
      tolerancePixels = DEFAULT_TOLERANCE_PIXELS,
      allowKeys = allowKeys,
    )
  }

  /** [tent] as ramps of the symbol's axis value, which [weight] maps to the piece's own. */
  private fun ramps(
    tent: Tent,
    weight: WeightMap,
  ): Pair<Float, List<Triple<Float, Float, Float>>> {
    if (tent.axis == roundnessIndex) {
      val max = SymbolFont.ROUNDNESS_MAX
      return 0f to listOf(Triple(0f, max, 1f / max))
    }
    val (y0, ramps) = font.tentRamps(tent)
    if (tent.axis != weightIndex) return y0 to ramps
    return y0 to
      ramps.map { (knot, width, slope) ->
        Triple((knot - weight.offset) / weight.gain, width / weight.gain, slope * weight.gain)
      }
  }

  private fun constant(v: Float) = AnimatedForm(v, emptyMap())

  private companion object {
    const val WEIGHT_AXIS = "wght"
    /** How far each hand goes in an hour. */
    const val HOUR_DEGREES = 30f
    const val MINUTE_DEGREES = 360f
    /** The most an hour hand telling the time is of the minute hand. */
    const val HOUR_LENGTH = 0.65f
    /** The gap around a badge, as a fraction of the em: 1.25 of Material's 24. */
    const val GAP = 0.052f
    /** How much of a badge hangs past the corner of the ink it sits on. */
    const val OVERHANG = 0.12f
    val OUTER_EDGE = setOf(-1)
    const val SLASH_GLYPH = "remove"
    /** How much longer each half of the slash is than half the minus sign. */
    const val SLASH_EXTRA = 0.3f
    const val SLASH_GAP = 0.083f
    const val SEAM = 0.004f
    /** An opening this many times as wide as high fills from the left rather than from below. */
    const val WIDE = 1.6f
    /** The least area of an opening worth filling, as a fraction of the em's. */
    const val OPENING = 0.03f
    /** Openings at least this fraction of the largest are filled with it. */
    const val SAME_OPENING = 0.25f
    const val NEEDLE_GRID = 40
    const val BEYOND = 3f
    const val CIRCLE_CURVES = 12
    /** How far the second half of a level going round reaches over the first. */
    const val AROUND_SEAM = 0.01f
    /** The part of the range in which a half going round appears. */
    const val AROUND_SNAP = 0.001f
    /** What grows cannot start from nothing. */
    const val SMALLEST = 0.001f
    val SQRT_HALF = sqrt(0.5f)
    const val HULL_DIRECTIONS = 32
    const val FIT_GRID = 16
    const val FIT_STEP = 0.01f
    const val OFF_CENTER = 1.5f
    const val MAX_INSET = 0.7f
  }
}
