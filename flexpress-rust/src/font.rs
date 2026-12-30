//! Reads a variable font, and works its glyphs out for a set of animated axes.

use crate::bytes::{Bytes, Cursor, record};
use crate::glyf::Glyph;
use crate::gvar::Gvar;
use crate::kern::{Kerning, search};
use crate::model::{Curve, Outline, Points, Tent, Varied};
use crate::store::{Hvar, ItemVariationStore};
use crate::{FontError, Tag};
use alloc::vec;
use alloc::vec::Vec;
use core::cmp::Ordering;

/// One variation axis of a font, in its own units: a `wght` from 100 to 900, say.
#[derive(Clone, Copy, Debug, PartialEq)]
pub struct Axis {
    /// The axis' tag, such as `*b"wght"`.
    pub tag: Tag,
    /// The lowest value it takes.
    pub min: f32,
    /// The value it has when none is given.
    pub default: f32,
    /// The highest value it takes.
    pub max: f32,
}

/// A TrueType variable font (`glyf` outlines with `gvar` variations), read from its bytes where
/// they are, such as in flash.
///
/// A font with `CFF2` outlines isn't supported, nor is a glyph made of components that are placed
/// by matching points.
#[derive(Clone, Debug)]
pub struct VariableFont<'a> {
    glyf: Bytes<'a>,
    loca: Bytes<'a>,
    long_loca: bool,
    hmtx: Bytes<'a>,
    long_metrics: u16,
    glyphs: u16,
    cmap: Option<Bytes<'a>>,
    gvar: Option<Gvar<'a>>,
    hvar: Option<Hvar<'a>>,
    kerning: Kerning<'a>,
    axes: Vec<Axis>,
    /// Each axis' `avar` map, in order of input. Empty for an axis without one.
    avar: Vec<Vec<(f32, f32)>>,
    units_per_em: u16,
    ascender: i16,
    descender: i16,
}

/// Components can have components, but fonts nest them only a few deep.
const MAX_COMPONENT_DEPTH: u8 = 8;

/// The points after a glyph's own that `gvar` moves for its metrics.
const PHANTOM_POINTS: usize = 4;

impl<'a> VariableFont<'a> {
    /// Reads a font from the bytes of a `.ttf`. The glyphs are read only once they are used.
    pub fn parse(bytes: &'a [u8]) -> Result<Self, FontError> {
        let file = Bytes(bytes);
        let find = |tag: &Tag| -> Option<Bytes<'a>> {
            let count = file.size(4)?;
            let at = (0..count)
                .map(|i| record(12, i, 16))
                .find(|&at| file.tag(at).as_ref() == Some(tag))?;
            file.at32(file.u32(at.saturating_add(8))?)
        };
        let table = |tag: &Tag| find(tag).ok_or(FontError::MissingTable(*tag));

        let glyf = table(b"glyf")?;
        let loca = table(b"loca")?;
        let head = table(b"head")?;
        let maxp = table(b"maxp")?;
        let hhea = table(b"hhea")?;
        let hmtx = table(b"hmtx")?;
        let cmap = table(b"cmap")?;
        let axes = match find(b"fvar") {
            Some(fvar) => read_axes(fvar).ok_or(FontError::Malformed)?,
            None => Vec::new(),
        };
        let avar = match find(b"avar") {
            Some(avar) => read_avar(avar).ok_or(FontError::Malformed)?,
            None => Vec::new(),
        };
        let variations = find(b"GDEF").and_then(|gdef| {
            let has_store = gdef.u16(0)? == 1 && gdef.u16(2)? >= 3;
            let store = if has_store { gdef.u32(14)? } else { 0 };
            (store != 0).then_some(ItemVariationStore(gdef.at32(store)?))
        });
        let metrics = || {
            Some(VariableFont {
                glyf,
                loca,
                long_loca: head.i16(50)? != 0,
                hmtx,
                long_metrics: hhea.u16(34)?,
                glyphs: maxp.u16(4)?,
                cmap: character_map(cmap),
                gvar: find(b"gvar").map(|gvar| Gvar::new(gvar, axes.len())),
                hvar: find(b"HVAR").map(Hvar),
                kerning: find(b"GPOS")
                    .and_then(|gpos| Kerning::read(gpos, variations))
                    .unwrap_or_default(),
                axes: axes.clone(),
                avar,
                units_per_em: head.u16(18).filter(|&units| units != 0)?,
                ascender: hhea.i16(4)?,
                descender: hhea.i16(6)?,
            })
        };
        metrics().ok_or(FontError::Malformed)
    }

    /// The variation axes, in the font's order.
    pub fn axes(&self) -> &[Axis] {
        &self.axes
    }

    /// How many font units make the font size.
    pub fn units_per_em(&self) -> u16 {
        self.units_per_em
    }

    /// How far the font reaches above the baseline, in font units.
    pub fn ascender(&self) -> i16 {
        self.ascender
    }

    /// How far the font reaches below the baseline, in font units: negative when it does.
    pub fn descender(&self) -> i16 {
        self.descender
    }

    /// The glyph for a character, or `None` when the font has none.
    pub fn glyph_id(&self, c: char) -> Option<u16> {
        look_up(self.cmap?, u32::from(c)).filter(|&glyph| glyph != 0)
    }

    pub(crate) fn axis_index(&self, tag: Tag) -> Result<usize, FontError> {
        self.axes
            .iter()
            .position(|axis| axis.tag == tag)
            .ok_or(FontError::NoSuchAxis(tag))
    }

    /// The normalized coordinate of every axis at `location`, or at its default.
    pub(crate) fn normalize(&self, location: &[(Tag, f32)]) -> Vec<f32> {
        self.axes
            .iter()
            .enumerate()
            .map(|(i, axis)| {
                let given = location.iter().find(|(tag, _)| *tag == axis.tag);
                self.normalize_axis(i, given.map_or(axis.default, |&(_, value)| value))
            })
            .collect()
    }

    fn normalize_axis(&self, index: usize, value: f32) -> f32 {
        let Some(axis) = self.axes.get(index) else {
            return 0.0;
        };
        let value = value.max(axis.min).min(axis.max);
        let n = if value < axis.default {
            (value - axis.default) / (axis.default - axis.min)
        } else if value > axis.default {
            (value - axis.default) / (axis.max - axis.default)
        } else {
            0.0
        };
        match self.avar.get(index) {
            Some(map) => piecewise(map.iter().copied(), n),
            None => n,
        }
    }

    /// The axis' own value at the coordinate `n`, from before `avar` was applied.
    fn denormalize_linear(axis: &Axis, n: f32) -> f32 {
        if n < 0.0 {
            axis.default + n * (axis.default - axis.min)
        } else {
            axis.default + n * (axis.max - axis.default)
        }
    }

    fn denormalize(&self, index: usize, axis: &Axis, n: f32) -> f32 {
        let n = match self.avar.get(index) {
            Some(map) => piecewise(map.iter().map(|&(from, to)| (to, from)), n),
            None => n,
        };
        Self::denormalize_linear(axis, n)
    }

    /// `tent` by its axis' own values: it bends where the tent does and where `avar` does.
    /// `follows` is the axis' place among the animated ones.
    pub(crate) fn curve(&self, tent: &Tent, follows: usize) -> Curve {
        let Some(axis) = self.axes.get(tent.axis) else {
            return Curve {
                axis: follows,
                points: Vec::new(),
            };
        };
        let user = |raw| self.denormalize(tent.axis, axis, crate::bytes::from_f2dot14(raw));
        let (start, peak, end) = (user(tent.start), user(tent.peak), user(tent.end));
        // A side with no slope is a step, right next to the peak.
        let step_up = (tent.start == tent.peak && tent.start > -ONE).then(|| next_down(peak));
        let step_down = (tent.peak == tent.end && tent.end < ONE).then(|| next_up(peak));
        let mut knots = vec![axis.min, axis.max, start, peak, end];
        knots.extend(step_up);
        knots.extend(step_down);
        knots.extend(
            self.avar
                .get(tent.axis)
                .into_iter()
                .flatten()
                .map(|&(from, _)| Self::denormalize_linear(axis, from)),
        );
        knots.retain(|knot| (axis.min..=axis.max).contains(knot));
        knots.sort_unstable_by(f32::total_cmp);
        knots.dedup();
        let weight = |v: f32| {
            if v == peak {
                1.0
            } else if Some(v) == step_up || Some(v) == step_down || v == start || v == end {
                0.0
            } else {
                tent.at_value(self.normalize_axis(tent.axis, v))
            }
        };
        Curve {
            axis: follows,
            points: knots.into_iter().map(|v| (v, weight(v))).collect(),
        }
    }

    /// The kerning between two glyphs at normalized `coords`, in font units.
    pub(crate) fn kerning(&self, first: u16, second: u16, coords: &[f32]) -> f32 {
        self.kerning.between(first, second, coords)
    }

    /// Works a glyph out. `region` gives the number of the region that a tuple's tents make once
    /// the axes that don't move are taken out, with what those leave of its weight; `None` when
    /// they leave nothing.
    pub(crate) fn outline(
        &self,
        glyph: u16,
        region: &mut impl FnMut(&[Tent]) -> Option<(Option<usize>, f32)>,
    ) -> Result<Outline, FontError> {
        let (points, advance) = self.points(glyph, region, 0)?;
        Ok(points.into_outline(advance))
    }

    fn points(
        &self,
        glyph: u16,
        region: &mut impl FnMut(&[Tent]) -> Option<(Option<usize>, f32)>,
        depth: u8,
    ) -> Result<(Points, Varied), FontError> {
        if depth > MAX_COMPONENT_DEPTH {
            return Err(FontError::Malformed);
        }
        let read = match self.glyph_data(glyph).ok_or(FontError::Malformed)? {
            Some(data) => Some(Glyph::read(data)?),
            None => None,
        };
        let mut advance = Varied {
            base: self.advance(glyph).ok_or(FontError::Malformed)?,
            terms: Vec::new(),
        };
        // What `gvar` moves: a glyph's points or its components' offsets, then four for metrics.
        // The metrics points matter only by how far they move apart.
        let (mut own, ends, on_curve, components) = match read {
            Some(Glyph::Simple(simple)) => {
                (simple.points, simple.ends, simple.on_curve, Vec::new())
            }
            Some(Glyph::Composite(components)) => {
                let offsets = components.iter().flat_map(|c| [c.dx, c.dy]).collect();
                (offsets, Vec::new(), Vec::new(), components)
            }
            None => Default::default(),
        };
        let len = own.len();
        own.extend([0.0; PHANTOM_POINTS * 2]);
        let mut moved = Points {
            ends: Vec::new(),
            on_curve: Vec::new(),
            base: own,
            layers: Vec::new(),
        };
        let mut fixed = vec![0.0; moved.base.len()];
        if let Some(gvar) = &self.gvar {
            let original = moved.base.clone();
            let contours = components.is_empty().then_some(ends.as_slice());
            let each = |(region, factor): (Option<usize>, f32), deltas: &[f32]| {
                let to = match region {
                    Some(region) => moved.layer(region),
                    None => &mut fixed,
                };
                for (to, delta) in to.iter_mut().zip(deltas) {
                    *to += factor * delta;
                }
            };
            gvar.for_each(glyph, &original, contours, &mut *region, each)
                .ok_or(FontError::Malformed)?;
        }
        match &self.hvar {
            // `HVAR` has the last word: a font may leave the advances out of `gvar`.
            Some(hvar) => hvar
                .for_each(glyph, |tents, delta| match region(tents) {
                    Some((Some(region), factor)) => advance.add(region, factor * delta),
                    Some((None, factor)) => advance.base += factor * delta,
                    None => {}
                })
                .ok_or(FontError::Malformed)?,
            None => {
                let grown = |deltas: &[f32]| {
                    let x = |point| deltas.get(record(len, point, 2)).copied().unwrap_or(0.0);
                    x(1) - x(0)
                };
                advance.base += grown(&fixed);
                for layer in &moved.layers {
                    advance.add(layer.region, grown(&layer.deltas));
                }
            }
        }

        for (point, delta) in moved.base.iter_mut().zip(&fixed) {
            *point += delta;
        }
        if components.is_empty() {
            moved.base.truncate(len);
            for layer in &mut moved.layers {
                layer.deltas.truncate(len);
            }
            moved.ends = ends;
            moved.on_curve = on_curve;
            return Ok((moved, advance));
        }

        let mut whole = Points::default();
        for (i, c) in components.iter().enumerate() {
            let (child, _) = self.points(c.glyph, region, depth.saturating_add(1))?;
            let at = |values: &[f32]| {
                let x = record(0, i, 2);
                let get = |p| values.get(p).copied().unwrap_or(0.0);
                (get(x), get(x.saturating_add(1)))
            };
            let turned = |x: f32, y: f32| (x * c.xx + y * c.yx, x * c.xy + y * c.yy);
            let offset = if c.scaled_offset {
                let (dx, dy) = turned(c.dx, c.dy);
                let (vx, vy) = at(&fixed);
                (dx + vx, dy + vy)
            } else {
                at(&moved.base)
            };
            let place = |values: &[f32], (dx, dy): (f32, f32)| -> Vec<f32> {
                values
                    .chunks_exact(2)
                    .flat_map(|p| match *p {
                        [x, y] => {
                            let (x, y) = turned(x, y);
                            [x + dx, y + dy]
                        }
                        _ => [dx, dy],
                    })
                    .collect()
            };
            let from = whole.base.len();
            let first_point = whole.on_curve.len();
            whole
                .ends
                .extend(child.ends.iter().map(|end| end.saturating_add(first_point)));
            whole.on_curve.extend(&child.on_curve);
            whole.base.extend(place(&child.base, offset));
            let size = whole.base.len();
            for layer in &mut whole.layers {
                layer.deltas.resize(size, 0.0);
            }
            let mut add = |region: usize, deltas: Vec<f32>| {
                let to = whole.layer(region).iter_mut().skip(from);
                for (to, delta) in to.zip(deltas) {
                    *to += delta;
                }
            };
            for layer in &child.layers {
                add(layer.region, place(&layer.deltas, (0.0, 0.0)));
            }
            for layer in &moved.layers {
                let (dx, dy) = at(&layer.deltas);
                if dx != 0.0 || dy != 0.0 {
                    let count = child.on_curve.len();
                    add(layer.region, [dx, dy].repeat(count));
                }
            }
        }
        Ok((whole, advance))
    }

    /// The glyph's `glyf` entry; `Some(None)` for a glyph with nothing to draw.
    fn glyph_data(&self, glyph: u16) -> Option<Option<Bytes<'a>>> {
        if glyph >= self.glyphs {
            return None;
        }
        let glyph = usize::from(glyph);
        let next = glyph.saturating_add(1);
        let offset = |i| {
            if self.long_loca {
                self.loca.u32(record(0, i, 4))
            } else {
                let half = self.loca.u16(record(0, i, 2))?;
                Some(u32::from(half).saturating_mul(2))
            }
        };
        let (start, end) = (offset(glyph)?, offset(next)?);
        if end <= start {
            return Some(None);
        }
        self.glyf.at32(start).map(Some)
    }

    fn advance(&self, glyph: u16) -> Option<f32> {
        let metric = glyph.min(self.long_metrics.checked_sub(1)?);
        self.hmtx
            .u16(record(0, usize::from(metric), 4))
            .map(f32::from)
    }
}

/// 1 as a 2.14 number.
const ONE: i16 = 1 << 14;

fn read_axes(fvar: Bytes<'_>) -> Option<Vec<Axis>> {
    let (first, count, size) = (fvar.size(4)?, fvar.size(8)?, fvar.size(10)?);
    (0..count)
        .map(|i| {
            let axis = fvar.at(record(first, i, size))?;
            Some(Axis {
                tag: axis.tag(0)?,
                min: axis.fixed(4)?,
                default: axis.fixed(8)?,
                max: axis.fixed(12)?,
            })
        })
        .collect()
}

fn read_avar(avar: Bytes<'_>) -> Option<Vec<Vec<(f32, f32)>>> {
    let count = avar.u16(6)?;
    let mut data = Cursor::new(avar.at(8)?);
    (0..count)
        .map(|_| {
            let segments = data.u16()?;
            let mut map = (0..segments)
                .map(|_| Some((data.f2dot14()?, data.f2dot14()?)))
                .collect::<Option<Vec<_>>>()?;
            map.sort_by(|a, b| a.0.total_cmp(&b.0));
            Some(map)
        })
        .collect()
}

/// `v` through a map of points in order of input. Outside them it keeps its distance.
fn piecewise(map: impl Iterator<Item = (f32, f32)>, v: f32) -> f32 {
    let mut before: Option<(f32, f32)> = None;
    for (x, y) in map {
        if v <= x {
            return match before {
                Some((x0, y0)) if x0 < x => y0 + (v - x0) * (y - y0) / (x - x0),
                Some((_, y0)) => y0,
                None => y + (v - x),
            };
        }
        before = Some((x, y));
    }
    before.map_or(v, |(x, y)| y + (v - x))
}

/// The character map to use: all of Unicode over its first 65,536 characters.
fn character_map(cmap: Bytes<'_>) -> Option<Bytes<'_>> {
    let count = cmap.size(2)?;
    let tables = || {
        (0..count).filter_map(|i| {
            let at = record(4, i, 8);
            let table = cmap.at32(cmap.u32(at.saturating_add(4))?)?;
            let kind = (cmap.u16(at)?, cmap.u16(at.saturating_add(2))?);
            Some((kind, table.u16(0)?, table))
        })
    };
    let wanted = [((3, 10), 12), ((0, 4), 12), ((3, 1), 4), ((0, 3), 4)];
    wanted
        .iter()
        .find_map(|want| tables().find(|(kind, format, _)| (*kind, *format) == *want))
        .or_else(|| tables().find(|(_, format, _)| matches!(format, 4 | 12)))
        .map(|(_, _, table)| table)
}

fn look_up(cmap: Bytes<'_>, c: u32) -> Option<u16> {
    let compare = |start: u32, end: u32| {
        if end < c {
            Ordering::Less
        } else if start > c {
            Ordering::Greater
        } else {
            Ordering::Equal
        }
    };
    if cmap.u16(0)? == 12 {
        let groups = usize::try_from(cmap.u32(12)?).ok()?;
        let group = |i| cmap.at(record(16, i, 12));
        let i = search(groups, |i| {
            let group = group(i)?;
            Some(compare(group.u32(0)?, group.u32(4)?))
        })?;
        let group = group(i)?;
        let glyph = group.u32(8)?.checked_add(c.checked_sub(group.u32(0)?)?)?;
        return u16::try_from(glyph).ok();
    }
    let segments = cmap.size(6)? / 2;
    // Four arrays of a number per segment: ends, starts, deltas and offsets, with a gap after ends.
    let ends = 14;
    let starts = record(16, segments, 2);
    let deltas = record(starts, segments, 2);
    let offsets = record(deltas, segments, 2);
    let i = search(segments, |i| {
        let start = cmap.u16(record(starts, i, 2))?;
        let end = cmap.u16(record(ends, i, 2))?;
        Some(compare(u32::from(start), u32::from(end)))
    })?;
    let delta = cmap.u16(record(deltas, i, 2))?;
    let at = record(offsets, i, 2);
    let offset = cmap.size(at)?;
    let c = u16::try_from(c).ok()?;
    if offset == 0 {
        return Some(c.wrapping_add(delta));
    }
    let into = usize::from(c.checked_sub(cmap.u16(record(starts, i, 2))?)?);
    match cmap.u16(record(at.saturating_add(offset), into, 2))? {
        0 => None,
        glyph => Some(glyph.wrapping_add(delta)),
    }
}

/// The next number up. (`f32::next_up` needs Rust 1.86.)
fn next_up(v: f32) -> f32 {
    if v == 0.0 {
        f32::from_bits(1)
    } else if v > 0.0 {
        f32::from_bits(v.to_bits().wrapping_add(1))
    } else {
        f32::from_bits(v.to_bits().wrapping_sub(1))
    }
}

fn next_down(v: f32) -> f32 {
    -next_up(-v)
}
