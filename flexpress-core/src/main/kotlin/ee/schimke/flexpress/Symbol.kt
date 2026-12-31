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

/** The corner of a symbol a badge sits in. Start and end follow the reading direction. */
public enum class BadgeCorner {
  TopStart,
  TopEnd,
  BottomStart,
  BottomEnd,
}

/** How large a badge is: [scale] is its size as a fraction of the symbol's. */
public enum class BadgeSize(public val scale: Float) {
  Regular(0.5f),
  /** Easier to read in a small symbol. */
  Large(0.625f),
}

/** What a [SymbolLayer] is, so that each kind can have its own color. */
public enum class SymbolRole {
  /** The symbol itself, the container or the back of a stack. */
  Base,
  /** The symbol inside a container, or the front of a stack. */
  Inset,
  Badge,
  Slash,
  /** As much of a symbol as its [level][Symbol.showingLevel] reaches. */
  Level,
  /**
   * What is lit up as a [level][Symbol.showingLevel] rises, all of it: drawn faded, under [Level].
   */
  Track,
}

/** The way a [level][Symbol.showingLevel] rises. Left and right are the same in every language. */
public enum class LevelDirection {
  Up,
  Down,
  Left,
  Right,
  /** In arcs, from the bottom of a fan such as Wi-Fi's or the source of any other waves. */
  Outward,
  /** Clockwise from the top. */
  Around,
}

/**
 * An icon named as its font names it, or one composed from several: badged, struck through, put in
 * a container or stacked. A modifier applies to everything composed so far, so
 * `Symbol("folder").containing(Symbol("star")).slash()` strikes out the folder with the star in it.
 *
 * `flexpress-material-symbols` has a constant for every icon of Material Symbols, so that its names
 * are checked by the compiler.
 *
 * It is only a description. [SymbolFont.outline] works its outlines out.
 */
public class Symbol private constructor(internal val node: SymbolNode) {
  /** The icon [name], such as `home`: the text the font's ligatures turn into the icon. */
  public constructor(name: String) : this(SymbolNode.Glyph(name))

  /**
   * This with [badge] in a [corner], over a gap cut out of what is under it. The badge may hang
   * past the symbol, but stays in its box unless nudged out of it by [x] (towards the end) and [y]
   * (down), which are fractions of the symbol's size.
   */
  public fun badge(
    badge: Symbol,
    corner: BadgeCorner = BadgeCorner.BottomEnd,
    size: BadgeSize = BadgeSize.Regular,
    x: Float = 0f,
    y: Float = 0f,
  ): Symbol = Symbol(SymbolNode.Badged(node, badge.node, corner, size, x, y))

  /** This struck through from the top left to the bottom right, as Material's `_off` icons are. */
  public fun slash(): Symbol = Symbol(SymbolNode.Slashed(node))

  /**
   * This, which must be a single icon with an opening, with [content] fitted inside it. Where this
   * is filled, the content is cut out of it instead.
   */
  public fun containing(content: Symbol): Symbol = Symbol(SymbolNode.Contained(node, content.node))

  /**
   * This at [scale] in front of [back], over a gap cut out of it, moved from the middle by [x]
   * (towards the end) and [y] (down) as fractions of the back's size.
   */
  public fun on(back: Symbol, scale: Float = 0.75f, x: Float = 0f, y: Float = 0f): Symbol =
    Symbol(SymbolNode.Stacked(node, back.node, scale, x, y))

  /**
   * This with each separate shape of its icon as a [SymbolLayer] of its own, to be colored on its
   * own. A shape inside another, such as a clock's hands, is drawn over it rather than cut out of
   * it where it is filled. [SymbolFont.parts] lists them.
   */
  public fun inParts(): Symbol = Symbol(SymbolNode.Parted(node))

  /**
   * This turned clockwise by [angle], animated or fixed as an axis is. What is added afterwards,
   * such as a badge, stays upright.
   *
   * With [part], only that one of [SymbolFont.parts] of the icon turns. It turns about [pivotX] and
   * [pivotY], fractions of the symbol's box from its top left, or where they are not given about
   * [SymbolPart.pivotX] and [SymbolPart.pivotY] (without a part, the middle of the box).
   */
  public fun turning(
    angle: SymbolAngle,
    part: Int? = null,
    pivotX: Float? = null,
    pivotY: Float? = null,
  ): Symbol = Symbol(SymbolNode.Turned(node, angle, part, pivotX, pivotY))

  /**
   * This clock showing [time], animated or fixed as an axis is. Each hand goes round at its own
   * rate. The font draws the two about as long as each other, so the hour hand is made shorter.
   *
   * The icon must have a [SymbolPart.hand] of each kind among [SymbolFont.parts], as `schedule` and
   * `alarm` do.
   *
   * Where it is drawn without a value for [time], it follows the time of day.
   */
  public fun showingTime(time: SymbolTime = SymbolTime()): Symbol =
    Symbol(SymbolNode.Telling(node, time))

  /**
   * This, which must be a single icon, showing [level], animated or fixed as an axis is:
   * - An icon with an opening, such as `battery_android_0`, `humidity_low` or `star`, fills up.
   * - One made of bars or waves, such as `wifi`, `signal_cellular_alt` or `volume_up`, lights up,
   *   over a faded [SymbolRole.Track].
   * - A dial with a needle, such as `speed`, turns its needle.
   *
   * Where the font has an icon for each level, start from the empty one. It is meant for outlined
   * icons: one that is filled already has no opening left to fill.
   *
   * @param direction The way it rises, or null for what suits the icon. A needle has only one way.
   */
  public fun showingLevel(
    level: SymbolLevel = SymbolLevel(),
    direction: LevelDirection? = null,
  ): Symbol {
    require(node is SymbolNode.Glyph) { "only a single icon can show a level, not $node" }
    return Symbol(SymbolNode.Levelled(node, level, direction))
  }

  /** [showingLevel] for a reading from the start to the end of [range]. */
  public fun showingLevel(
    range: ClosedFloatingPointRange<Float>,
    direction: LevelDirection? = null,
  ): Symbol = showingLevel(SymbolLevel(range), direction)

  /**
   * This, which must be a single icon, turned to point to [heading], animated or fixed as an axis
   * is. The way Material's arrows and its compass, `explore`, point as drawn is allowed for; any
   * other icon is taken to point up. In `explore` and `assistant_navigation` only the needle turns.
   *
   * To show where north is on a device that faces `h` degrees, point to `-h`.
   */
  public fun showingHeading(heading: SymbolHeading = SymbolHeading()): Symbol {
    require(node is SymbolNode.Glyph) { "only a single icon can show a heading, not $node" }
    return Symbol(SymbolNode.Headed(node, heading))
  }

  override fun equals(other: Any?): Boolean = other is Symbol && other.node == node

  override fun hashCode(): Int = node.hashCode()

  override fun toString(): String = node.toString()
}

internal sealed interface SymbolNode {
  /** What this is composed of. */
  val children: List<SymbolNode>

  /** The angle, time, level or heading this adds. */
  val reading: SymbolAttribute?
    get() = null

  data class Glyph(val name: String) : SymbolNode {
    override val children
      get() = emptyList<SymbolNode>()
  }

  data class Badged(
    val base: SymbolNode,
    val badge: SymbolNode,
    val corner: BadgeCorner,
    val size: BadgeSize,
    val x: Float,
    val y: Float,
  ) : SymbolNode {
    override val children
      get() = listOf(base, badge)
  }

  data class Parted(val base: SymbolNode) : SymbolNode {
    override val children
      get() = listOf(base)
  }

  data class Turned(
    val base: SymbolNode,
    val angle: SymbolAngle,
    val part: Int?,
    val pivotX: Float?,
    val pivotY: Float?,
  ) : SymbolNode {
    override val children
      get() = listOf(base)

    override val reading
      get() = angle
  }

  data class Telling(val base: SymbolNode, val time: SymbolTime) : SymbolNode {
    override val children
      get() = listOf(base)

    override val reading
      get() = time
  }

  data class Levelled(
    val base: Glyph,
    val level: SymbolLevel,
    val direction: LevelDirection?,
  ) : SymbolNode {
    override val children
      get() = listOf(base)

    override val reading
      get() = level
  }

  data class Headed(val base: Glyph, val heading: SymbolHeading) : SymbolNode {
    override val children
      get() = listOf(base)

    override val reading
      get() = heading
  }

  data class Slashed(val base: SymbolNode) : SymbolNode {
    override val children
      get() = listOf(base)
  }

  data class Contained(val container: SymbolNode, val content: SymbolNode) : SymbolNode {
    override val children
      get() = listOf(container, content)
  }

  data class Stacked(
    val front: SymbolNode,
    val back: SymbolNode,
    val scale: Float,
    val x: Float,
    val y: Float,
  ) : SymbolNode {
    override val children
      get() = listOf(front, back)
  }
}
