# Symbols

`Symbol` composes icons from an icon font such as Material Symbols, after the way
[SF Giant](https://sfgiant.app/docs/) does it for SF Symbols. Everything stays the font's own live
outline, so any axis can animate and the gaps follow.

![Badges, slash, containers, stack, parts and turning, played from one Remote Compose document](symbols/remote.gif)

```kotlin
val font = SymbolFont(sharp, rounded) // two VariableFonts: Material Symbols Sharp and Rounded

val alerts = Symbol("notifications").badge("add_circle", BadgeCorner.TopEnd)
Symbol("notifications").slash()
Symbol("folder").containing("star")
Symbol("favorite").on(Symbol("photo_camera"), scale = 0.6f, x = 0.25f, y = 0.25f)
Symbol("settings").turning("gear").badge("bolt") // the gear turns, the badge stays upright
Symbol("schedule").inParts().turning("hands", part = 1)

// Remote Compose: played by the document, from any RemoteFloats.
RemoteVariableSymbol(alerts, font, mapOf("wght" to weight, "ROND" to roundness), size = 48.rdp)

// Compose UI: read while drawing.
VariableSymbol(alerts, font, mapOf("FILL" to { fill }), 48.dp, contentDescription = "Add an alert",
  location = mapOf("wght" to 300f, "ROND" to 100f),
  colors = { if (it.role == SymbolRole.Badge) Color.Red else Color.Black })
```

## Badges

Any of the four corners (start and end follow the reading direction), `Regular` or `Large`, nudged
by `x` and `y`. The gap is cut to the badge's own shape. A badge, an inset or a scaled symbol is
drawn at a heavier weight so that its strokes keep up with the symbol's.

![Each corner, regular then large, outlined and filled, from sharp to round](symbols/corners.png)

![Slash, containers, stack, parts and a turned part at weights 100, 400 and 700](symbols/compositions.png)

## What moves and what is fixed

Every attribute, that is each axis, `ROND` and each angle, is either in `axes` and animated or in
`location` and folded into the outline when it is made. Fixed ones cost nothing. One moving axis is
usually a tween between whole outlines; several together make every coordinate an expression. An
angle is only a rotation, whatever else moves. Remote Compose document sizes at 48 dp:

| Symbol | Moving | Bytes |
| --- | --- | --- |
| `notifications` with an `add_circle` badge | nothing | 2,516 |
| | `FILL` | 3,388 |
| | `ROND` | 4,529 |
| | `wght` | 10,735 |
| | `wght` and `ROND` | 14,101 |
| | `FILL`, `wght` and `ROND` | 15,455 |
| `mail`, slashed | `FILL`, `wght` and `ROND` | 11,300 |
| `folder` containing `star` | `FILL`, `wght` and `ROND` | 15,700 |

## Roundness

The Sharp, Outlined and Rounded fonts have `FILL`, `GRAD`, `opsz` and `wght` but no roundness.
Google's combined `Material Symbols` font (2.989) has a `ROND` axis, but it swaps whole glyphs, at
25 and 75, so an animation snaps between three styles. `SymbolFont(sharp, rounded)` makes a smooth one
instead: it pairs the two fonts' contours, lines up their points, and blends them. It is exactly
Sharp at 0 and exactly Rounded at 100, at every value of the other axes.

Of the 4,004 icons in version 2.978, 35 are drawn from a different number of shapes in the two styles
(`brightness_7`, `helicopter`, `rowing`, `spa`) and are an error with two fonts; use one font for them. A
few others (8 of 1,001 sampled, such as `globe_2_question` and `mode_fan_off`) have both ends right but an odd shape half way.

## Finding the parts

The font says nothing about what an icon's shapes mean, but its contours do say which are separate.
`SymbolFont.parts(name)` groups each outer contour with its holes, and gives for each part its box,
what it is `inside` of, its rotational `symmetry`, and a pivot: the center of its symmetry, else
the middle of what it is inside of, else its own middle.

| What `parts` shows | What it is good for | Icons sampled |
| --- | --- | --- |
| Two parts or more | A color for each, with `inParts()` | 807 of 1,001 |
| A part inside another | Turning in place: a clock's hands | 294 |
| A part with symmetry 3 to 12 | Something that spins: a gear, a fan | 182 |

These are hints for choosing, not a decision: a star has five-fold symmetry and does not spin. What
is drawn as one connected shape, such as a clock's two hands or a bolt joined to its battery, is one part
and cannot be split.

## Limits

- Material Symbols swaps some glyphs near `FILL` 1 (`rclt`). It is not applied. For most icons the
  shape is the same, though a hairline of the join can show faintly where the fill meets the outline;
  a few (`delete_sweep`, `add_location_alt`, `wrong_location`) are drawn differently.
- An icon in a container needs an opening in it, and a container must be a single icon.
- Remote Compose playback is checked in AndroidX's View and embedded Compose players, against the same shapes
  drawn directly on a canvas (`RemoteSymbolTest`).
