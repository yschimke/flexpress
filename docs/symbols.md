# Symbols

`Symbol` composes icons from an icon font such as Material Symbols, after the way
[SF Giant](https://sfgiant.app/docs/) does it for SF Symbols. Everything stays the font's own live
outline, so any axis can animate and the gaps follow.

![Badges, slash, containers, stack, parts and turning, played from one Remote Compose document](symbols/remote.gif)

```kotlin
val font = SymbolFont(sharp, rounded) // two VariableFonts: Material Symbols Sharp and Rounded

val alerts = MaterialSymbols.Notifications.badge(MaterialSymbols.AddCircle, BadgeCorner.TopEnd)
MaterialSymbols.Notifications.slash()
MaterialSymbols.Folder.containing(MaterialSymbols.Star)
MaterialSymbols.Favorite.on(MaterialSymbols.PhotoCamera, scale = 0.6f, x = 0.25f, y = 0.25f)

val gear = SymbolAngle("gear")
MaterialSymbols.Settings.turning(gear).badge(MaterialSymbols.Bolt) // the gear turns, the badge stays upright

val time = SymbolTime()
MaterialSymbols.Schedule.showingTime(time)

// Remote Compose: played by the document, from any RemoteFloats.
RemoteVariableSymbol(
  alerts, font, mapOf(SymbolAxis.Weight to weight, SymbolAxis.Roundness to roundness), size = 48.rdp)

// Compose UI: read while drawing.
VariableSymbol(alerts, font, mapOf(SymbolAxis.Fill to { fill }), 48.dp, contentDescription = "Add an alert",
  location = mapOf(SymbolAxis.Weight to 300f, SymbolAxis.Roundness to 100f),
  colors = { if (it.role == SymbolRole.Badge) Color.Red else Color.Black })
```

`MaterialSymbols`, in [`flexpress-material-symbols`](../flexpress-material-symbols/README.md), has every icon
name. `Symbol("my_icon")` takes any other font's.

## Badges

Any of the four corners (start and end follow the reading direction), `Regular` or `Large`, nudged
by `x` and `y`. The gap is cut to the badge's own shape. A badge, an inset or a scaled symbol is
drawn at a heavier weight so that its strokes keep up with the symbol's.

![Each corner, regular then large, outlined and filled, from sharp to round](symbols/corners.png)

![Slash, containers, stack, parts and a turned part at weights 100, 400 and 700](symbols/compositions.png)

## What moves and what is fixed

Every attribute, a `SymbolAxis`, a `SymbolAngle` or a `SymbolTime`, is either in `axes` and animated or in
`location` and folded into the outline when it is made. Fixed ones cost nothing. One moving axis is
usually a tween between whole outlines; several together make every coordinate an expression. An
angle is only a rotation, whatever else moves. Remote Compose document sizes at 48 dp:

| Symbol | Moving | Bytes |
| --- | --- | --- |
| `notifications` with an `add_circle` badge | nothing | 2,516 |
| | `Fill` | 3,388 |
| | `Roundness` | 4,529 |
| | `Weight` | 10,735 |
| | `Weight` and `Roundness` | 14,101 |
| | `Fill`, `Weight` and `Roundness` | 15,455 |
| `mail`, slashed | `Fill`, `Weight` and `Roundness` | 11,300 |
| `folder` containing `star` | `Fill`, `Weight` and `Roundness` | 15,700 |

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
`SymbolFont.parts(icon)` groups each outer contour with its holes, and gives for each part its box,
what it is `inside` of, its rotational `symmetry`, and a pivot: the center of its symmetry, else
the middle of what it is inside of, else its own middle.

| What `parts` shows | What it is good for | Icons sampled |
| --- | --- | --- |
| Two parts or more | A color for each, with `inParts()` | 807 of 1,001 |
| A part inside another | Turning in place: a clock's hands | 294 |
| A part with symmetry 3 to 12 | Something that spins: a gear, a fan | 182 |

These are hints for choosing, not a decision: a star has five-fold symmetry and does not spin. What
is drawn as one connected shape, such as a bolt joined to its battery, is one part and cannot be split. A clock's hands
are the exception, below.

## Clocks

`schedule`, `alarm`, `history` and most of the other clocks draw both hands as one bent stroke, which could
only turn as a whole. `parts` tells such a stroke by its shape: two straight arms that meet at the center of a
ring. It splits it there into two parts, with `hand` set to `Hour` or `Minute` (the longer), each with a round end at the pivot.
24 icon names in version 2.978 are clocks by this rule, and none of them is anything else.

`showingTime(time)` turns each hand at its own rate from one value in hours, so 10.5 is half past ten. The
font draws the hands almost equally long, so the hour hand is shortened to 0.65 of the minute hand.
To drive the hands yourself, turn the two parts by angles of your own.

## Limits

- Material Symbols swaps some glyphs near `FILL` 1 (`rclt`). It is not applied. For most icons the
  shape is the same, though a hairline of the join can show faintly where the fill meets the outline;
  a few (`delete_sweep`, `add_location_alt`, `wrong_location`) are drawn differently.
- An icon in a container needs an opening in it, and a container must be a single icon.
- Remote Compose playback is checked in AndroidX's View and embedded Compose players, against the same shapes
  drawn directly on a canvas (`RemoteSymbolTest`).
