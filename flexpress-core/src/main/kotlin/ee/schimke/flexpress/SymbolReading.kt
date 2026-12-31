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

/** What the font does not say about how an icon shows a level. */
internal class LevelScale(
  val direction: LevelDirection? = null,
  /** Whether it lights up rather than fills. */
  val lights: Boolean = false,
  /** How many of its parts, the first ones, are not part of the level. */
  val still: Int = 0,
  /** Where [LevelDirection.Outward] starts, as fractions of what is lit from its bottom left. */
  val source: Point? = null,
  /** How much is full even when the level is at its lowest, as the bulb of a thermometer is. */
  val start: Float = 0f,
  val needle: Needle? = null,
)

/** The needle of a dial: which part it is, and where it points when empty and full. */
internal class Needle(
  val part: Int,
  val from: Float,
  val to: Float,
  /** How much of its size it keeps, to be clear of a dial it was not drawn to turn in. */
  val size: Float = 1f,
)

/** Which way an icon points as it is drawn, and which [part] of it does if not all of it. */
internal class Pointer(val drawn: Float, val part: Int? = null)

private val bars = LevelScale(LevelDirection.Right, lights = true)
private val waves = LevelScale(LevelDirection.Outward, lights = true, source = Point(0.5f, 0.12f))
private val fan = LevelScale(LevelDirection.Outward)

private fun volume(source: Float) =
  LevelScale(LevelDirection.Outward, lights = true, still = 1, source = Point(source, 0.5f))

private val thermometer = LevelScale(LevelDirection.Up, start = 0.45f)
private val across = LevelScale(LevelDirection.Right)

/** Material Symbols whose level is not simply what fills their opening from below. */
internal val LEVEL_SCALES: Map<String, LevelScale> =
  mapOf(
    "signal_cellular_alt" to bars,
    "android_cell_4_bar" to bars,
    "android_cell_5_bar" to bars,
    "wifi" to waves,
    "android_wifi_3_bar" to waves,
    "android_wifi_4_bar" to waves,
    "rss_feed" to LevelScale(LevelDirection.Outward, lights = true, source = Point(0.1f, 0.1f)),
    "signal_wifi_0_bar" to fan,
    "signal_cellular_0_bar" to across,
    "volume_up" to volume(-0.3f),
    "volume_down" to volume(-0.8f),
    "volume_down_alt" to volume(-0.8f),
    "star" to across,
    "star_rate" to across,
    "grade" to across,
    // Its end is on the left.
    "battery_horiz_000" to LevelScale(LevelDirection.Left),
    "thermometer" to thermometer,
    "donut_large" to LevelScale(LevelDirection.Around, lights = true),
    "speed" to LevelScale(needle = Needle(1, -110f, 110f, size = 0.8f)),
    "swap_driving_apps_wheel" to LevelScale(needle = Needle(1, -68f, 68f)),
    "scale" to LevelScale(needle = Needle(1, -60f, 60f)),
  )

/** Material Symbols that point somewhere other than up, or only in part. */
internal val POINTERS: Map<String, Pointer> =
  mapOf(
    "explore" to Pointer(45f, part = 1),
    "assistant_navigation" to Pointer(0f, part = 1),
    "near_me" to Pointer(45f),
    "north_east" to Pointer(45f),
    "arrow_outward" to Pointer(45f),
    "east" to Pointer(90f),
    "arrow_forward" to Pointer(90f),
    "arrow_right_alt" to Pointer(90f),
    "send" to Pointer(90f),
    "south_east" to Pointer(135f),
    "south" to Pointer(180f),
    "arrow_downward" to Pointer(180f),
    "south_west" to Pointer(225f),
    "west" to Pointer(270f),
    "arrow_back" to Pointer(270f),
    "north_west" to Pointer(315f),
  )

/** How much of its color a [SymbolRole.Track] has unless given another. */
@InternalFlexpressApi public const val TRACK_ALPHA: Float = 0.3f

/** Every angle, time, level and heading in this. */
private val SymbolNode.readings: Set<SymbolAttribute>
  get() = (listOfNotNull(reading) + children.flatMap { it.readings }).toSet()

/**
 * [axes] with [value] for the one thing this shows that neither they nor [location] have. A time is
 * only meant if there is nothing else, since a clock can do without.
 */
@InternalFlexpressApi
public fun <T : Any> Symbol.withValue(
  axes: Map<out SymbolAttribute, T>,
  location: Map<out SymbolAttribute, Float>,
  value: T?,
): Map<SymbolAttribute, T> {
  val open = node.readings - axes.keys - location.keys
  val given = open.filter { it !is SymbolTime }.ifEmpty { open.toList() }
  if (value == null) {
    val missing = given.filter { it is SymbolLevel || it is SymbolHeading }
    require(missing.isEmpty()) { "$this needs a value for $missing" }
    return axes.toMap()
  }
  require(given.size == 1) {
    if (given.isEmpty()) "$this shows nothing that needs a value"
    else "$this shows more than one thing, so give each its value in axes: $given"
  }
  return axes + (given.single() to value)
}

/** The times this shows that neither [axes] nor [location] have: they are the time of day. */
@InternalFlexpressApi
public fun SymbolOutline.timesOfDay(
  axes: Set<SymbolAttribute>,
  location: Set<SymbolAttribute>,
): List<SymbolTime> =
  layers
    .flatMap { layer -> layer.moves + layer.cuts.flatMap { it.moves } }
    .mapNotNull { it.by as? SymbolTime }
    .distinct()
    .filter { it !in axes && it !in location }

/**
 * Where each of the attributes of [on] is when a toggle is off: at its value in [location], or else
 * an axis' default in this font, or 0.
 */
@InternalFlexpressApi
public fun SymbolFont.offValues(
  on: Map<out SymbolAttribute, Float>,
  location: Map<out SymbolAttribute, Float>,
): Map<SymbolAttribute, Float> = on.mapValues { (attribute, _) ->
  location[attribute]
    ?: (attribute as? SymbolAxis)?.let { axis ->
      requireNotNull(axes.find { it.tag == axis.tag }) { "the font has no axis $axis" }.defaultValue
    }
    ?: 0f
}
