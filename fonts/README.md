# Fonts

The fonts used by Flexpress' previews and unit tests. Each text font is an OFL variable font from
[google/fonts](https://github.com/google/fonts), reduced with `fontTools`: `subset` to the
characters listed, then `varLib.instancer` to pin every axis not listed to its default.

| File | Font | Characters | Axes kept | Source |
|------|------|------------|-----------|--------|
| `res/raw/google_sans_flex_wght_rond.ttf` | Google Sans Flex | U+0020–007E, U+00A0–00FF | `wght`, `ROND` | [`ofl/googlesansflex`](https://github.com/google/fonts/tree/main/ofl/googlesansflex) |
| `res/raw/roboto_flex.ttf` | Roboto Flex | U+0020–007E | `wght`, `wdth`, `slnt`, `opsz`, `GRAD`, `XTRA` | [`ofl/robotoflex`](https://github.com/google/fonts/tree/main/ofl/robotoflex) |
| `res/raw/recursive.ttf` | Recursive | U+0020–007E | `wght`, `slnt`, `CASL`, `MONO` | [`ofl/recursive`](https://github.com/google/fonts/tree/main/ofl/recursive) |
| `res/raw/fraunces.ttf` | Fraunces | U+0020–007E | `wght`, `opsz`, `SOFT` | [`ofl/fraunces`](https://github.com/google/fonts/tree/main/ofl/fraunces) |
| `res/raw/fira_code.ttf` | Fira Code, keeping its `calt` programming ligatures (`=>`, `!=`, `->`) for the ligature limitation preview | U+0020–007E | `wght` | [`ofl/firacode`](https://github.com/google/fonts/tree/main/ofl/firacode) |
| `res/raw/noto_sans_arabic.ttf` | Noto Sans Arabic, keeping its shaping features, for the complex-script limitation preview | U+0020–007E, U+0600–06FF | `wght` | [`ofl/notosansarabic`](https://github.com/google/fonts/tree/main/ofl/notosansarabic) |
| `res/raw/noto_sans_syriac.ttf` | Noto Sans Syriac, keeping its shaping features, for the Syriac joining tests | U+0020, U+0640, U+0700–074F, U+200C–200D | `wght` | [`ofl/notosanssyriac`](https://github.com/google/fonts/tree/main/ofl/notosanssyriac) |
| `res/raw/noto_sans.ttf` | Noto Sans | U+0020–007E | `wght`, `wdth` | [`ofl/notosans`](https://github.com/google/fonts/tree/main/ofl/notosans) |
| `res/raw/inter.ttf` | Inter | U+0020–007E | `wght`, `opsz` | [`ofl/inter`](https://github.com/google/fonts/tree/main/ofl/inter) |
| `res/raw/inter_tnum.ttf` | Inter, keeping its `tnum` tabular figures (its default figures are proportional) for the tabular-figures tests | U+0020–007E | `wght` | [`ofl/inter`](https://github.com/google/fonts/tree/main/ofl/inter) |
| `res/raw/material_symbols_sharp.ttf`, `res/raw/material_symbols_rounded.ttf` | Material Symbols Sharp and Rounded 2.978, keeping the `rlig` ligatures that name the icons | 36 icons: `add`, `add_circle`, `assistant_navigation`, `battery_android_0`, `bolt`, `bookmark`, `cancel`, `chat_bubble`, `check`, `check_circle`, `circle`, `close`, `cloud`, `favorite`, `folder`, `home`, `humidity_low`, `image`, `lock`, `mail`, `near_me`, `notifications`, `person`, `photo_camera`, `priority_high`, `remove`, `schedule`, `settings`, `shield`, `signal_cellular_alt`, `signal_wifi_0_bar`, `speed`, `star`, `thermometer`, `volume_up`, `wifi` | `FILL`, `GRAD`, `opsz`, `wght` | [`google/material-design-icons`](https://github.com/google/material-design-icons/tree/master/variablefont) |

Recursive's `CRSV` and Fraunces' `WONK` are pinned: they mostly swap glyphs through GSUB feature
variations, which the module's cmap-only layout does not apply.

`flexpress-core/src/test/resources/<font>_golden.json.gz` holds each font's outlines and advances at its
default, minimum, maximum and three random locations, produced by `fontTools`
`getGlyphSet(location=...)` with `DecomposingRecordingPointPen`. The unit tests check the Kotlin
reader against them.

## License & Copyright

Material Symbols is licensed under the Apache License, Version 2.0; its two files here are subsets,
otherwise unchanged. All of the other fonts are licensed under the SIL Open Font License, Version
1.1. Each license, with its copyright notice, is in [`licenses/`](licenses). The reduced OFL fonts are Modified Versions under
that license and keep the original name tables, as the license permits for fonts without a
Reserved Font Name.
