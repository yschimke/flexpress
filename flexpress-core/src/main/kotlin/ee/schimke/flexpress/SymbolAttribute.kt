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

/** Something about a [Symbol] that can be animated or fixed at a value. */
public sealed interface SymbolAttribute

/** An axis of the icon font, by its [tag]. The companion has those of Material Symbols. */
public data class SymbolAxis(public val tag: String) : SymbolAttribute {
  public companion object {
    /** From 0, outlined, to 1, filled. */
    public val Fill: SymbolAxis = SymbolAxis(FILL_AXIS)
    /** Stroke weight, 100 to 700; 400 is regular. */
    public val Weight: SymbolAxis = SymbolAxis("wght")
    /** A finer adjustment of the stroke, -50 to 200; 0 is regular. */
    public val Grade: SymbolAxis = SymbolAxis("GRAD")
    /** The size in dp the icon is drawn for, 20 to 48. */
    public val OpticalSize: SymbolAxis = SymbolAxis("opsz")
    /** From 0, the sharp font of a [SymbolFont] of two styles, to 100, its rounded one. */
    public val Roundness: SymbolAxis = SymbolAxis("ROND")
  }
}

/**
 * An angle a symbol is [turning][Symbol.turning] by, in degrees clockwise. The [name] tells it from
 * the symbol's other angles.
 */
public data class SymbolAngle(public val name: String) : SymbolAttribute

/**
 * A time a clock is [showing][Symbol.showingTime], in hours: 13.5 is half past one. The [name]
 * tells it from the symbol's other times. Drawn without a value, it is the time of day.
 */
public data class SymbolTime(public val name: String = "time") : SymbolAttribute

/**
 * A reading a symbol is [showing][Symbol.showingLevel], such as a battery's charge: empty at the
 * start of [range] or below, and full at its end or above. The range is in whatever units the
 * reading has, such as `0f..100f` for a percentage. The [name] tells it from the symbol's others.
 */
public data class SymbolLevel(
  public val range: ClosedFloatingPointRange<Float> = 0f..1f,
  public val name: String = "level",
) : SymbolAttribute {
  init {
    require(range.start < range.endInclusive) { "$range is empty" }
  }
}

/**
 * The way a symbol is [pointing][Symbol.showingHeading], in degrees clockwise from the top. The
 * [name] tells it from the symbol's other headings.
 */
public data class SymbolHeading(public val name: String = "heading") : SymbolAttribute
