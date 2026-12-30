# Flexpress in Rust

Animates variable-font axes (weight, width, slant, roundness, grade) on a device with no operating
system. It is the Rust counterpart of [`flexpress-core`](../flexpress-core): the font's own variation
model, worked out once per glyph and then evaluated on each frame.

It is `no_std` with `alloc`, has no dependencies and no `unsafe`, and reads the font where it is, such
as in flash.

![A line of text in Roboto Flex from thin and narrow to black and wide, drawn without antialiasing](https://raw.githubusercontent.com/yschimke/flexpress/main/docs/rust-sheet.png)

```rust,no_run
use flexpress::{AnimatedFont, Filler, VariableFont};

# fn main() -> Result<(), flexpress::FontError> {
# let font_file: &[u8] = &[];
# let fill_pixels = |y: i32, xs: core::ops::Range<i32>| {};
let font = VariableFont::parse(font_file)?;
let mut font = AnimatedFont::new(font, &[*b"wght"], &[(*b"wdth", 90.0)])?;
font.prepare("0123456789:")?;
let mut filler = Filler::new();

// On each frame:
font.set(*b"wght", 650.0)?;
font.draw("12:45", 96.0, 10.0, 110.0, &mut filler)?;
filler.fill(0..480, |y, xs| fill_pixels(y, xs));
# Ok(())
# }
```

## Two ways to draw text

| | `AnimatedFont` | `TextOutline` |
| --- | --- | --- |
| Needs the font on the device | yes | no |
| The text | anything, changed at any time | one line, fixed when it was made |
| Shaping | a glyph per character, left to right, with pair kerning | the Kotlin library's: ligatures, joined scripts, marks and right-to-left text too |
| Made by | this crate | `font.outline("Hamburg", axes = listOf("wght")).encode()` in `flexpress-core` |

To draw text with neither the font nor this crate on the device, `model` gives either kind as plain
numbers: a path, and how far each of its coordinates moves with the axes. An editor can write those
into a Remote Compose document as paths and expressions.

`max_advance` gives the widest that a text gets wherever its axes go, so a layout needn't move.

Both draw into a `PathSink`, which any path renderer can implement. `Filler` is one for panels that
can't blend: it gives runs of whole pixels. Another renderer has to use the non-zero rule, since a
variable font's contours overlap.

## What it costs

With Roboto Flex, on a 64-bit computer (its glyphs are about as large on a 32-bit chip, as they are
nearly all `f32`s):

| Prepared | Memory it keeps |
| --- | --- |
| Digits and `:`, `wght` moving | 15 KB |
| Digits and `:`, `wght` and `wdth` moving | 35 KB |
| 68 letters, digits and signs, `wght` moving | 77 KB |

Every moving axis adds to each glyph, so name only those that move. Once the glyphs are prepared, a
frame allocates nothing, apart from a `Filler` or sink that grows for a larger path. It has not been
timed on a microcontroller yet.

## Limits

- TrueType outlines (`glyf` and `gvar`), not `CFF2`, and no components placed by matching points.
- `AnimatedFont` doesn't substitute glyphs, so it has no ligatures or tabular figures.
- Kerning is taken at the font's starting location, and doesn't follow the axes.
- `Filler` has hard edges.

## Checks

`cargo test` compares outlines and advances with what `fontTools` gives for six fonts, at each
axis' lowest and highest and at random places, to 0.01 of a font unit. It also compares both kinds
of text with `flexpress-core`'s, from `tests/fixtures`, which `RustFixturesTest` there keeps up to
date, and draws damaged fonts to see that they don't panic. `cargo run --release --example sheet --
out.pbm` draws the picture above.
