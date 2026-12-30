//! Pair kerning from `GPOS`: the `kern` feature's pair lookups, formats 1 and 2.

use crate::bytes::{Bytes, record};
use crate::store::ItemVariationStore;
use alloc::collections::BTreeSet;
use alloc::vec::Vec;

const PAIR: u16 = 2;
const EXTENSION: u16 = 9;
const X_ADVANCE: u16 = 0x0004;
const X_ADVANCE_DEVICE: u16 = 0x0040;
const VARIATION_INDEX: u16 = 0x8000;

#[derive(Clone, Debug, Default)]
pub(crate) struct Kerning<'a> {
    /// Each lookup's pair subtables.
    lookups: Vec<Vec<Bytes<'a>>>,
    variations: Option<ItemVariationStore<'a>>,
}

impl<'a> Kerning<'a> {
    /// Reads the `GPOS` table `gpos`; `variations` is `GDEF`'s item variation store.
    pub(crate) fn read(
        gpos: Bytes<'a>,
        variations: Option<ItemVariationStore<'a>>,
    ) -> Option<Kerning<'a>> {
        let features = gpos.at(gpos.size(6)?)?;
        let lookup_list = gpos.at(gpos.size(8)?)?;
        let mut indices = BTreeSet::new();
        for f in 0..features.size(0)? {
            let at = record(2, f, 6);
            if features.tag(at)? != *b"kern" {
                continue;
            }
            let feature = features.at(features.size(at.saturating_add(4))?)?;
            for l in 0..feature.size(2)? {
                indices.insert(feature.size(record(4, l, 2))?);
            }
        }
        let mut lookups = Vec::new();
        for index in indices {
            let lookup = lookup_list.at(lookup_list.size(record(2, index, 2))?)?;
            let kind = lookup.u16(0)?;
            let mut subtables = Vec::new();
            for s in 0..lookup.size(4)? {
                let sub = lookup.at(lookup.size(record(6, s, 2))?)?;
                if kind == PAIR {
                    subtables.push(sub);
                } else if kind == EXTENSION && sub.u16(2)? == PAIR {
                    subtables.push(sub.at32(sub.u32(4)?)?);
                }
            }
            lookups.push(subtables);
        }
        Some(Kerning {
            lookups,
            variations,
        })
    }

    /// The kerning between two glyphs at normalized `coords`, in font units.
    pub(crate) fn between(&self, first: u16, second: u16, coords: &[f32]) -> f32 {
        // The first subtable that covers the pair applies, and the lookups add up.
        self.lookups
            .iter()
            .filter_map(|lookup| {
                lookup
                    .iter()
                    .find_map(|sub| self.pair(*sub, first, second, coords))
            })
            .sum()
    }

    fn pair(&self, sub: Bytes<'a>, first: u16, second: u16, coords: &[f32]) -> Option<f32> {
        let covered = coverage(sub.at(sub.size(2)?)?, first)?;
        let format = sub.u16(4)?;
        let size = value_size(format).saturating_add(value_size(sub.u16(6)?));
        match sub.u16(0)? {
            1 => {
                let set = sub.at(sub.size(record(10, covered, 2))?)?;
                let size = size.saturating_add(2);
                let glyph = |i| set.u16(record(2, i, size));
                let i = search(set.size(0)?, |i| Some(glyph(i)?.cmp(&second)))?;
                let value = record(4, i, size);
                self.x_advance(set, value, format, coords)
            }
            2 => {
                let class1 = class(sub.at(sub.size(8)?)?, first)?;
                let class2 = class(sub.at(sub.size(10)?)?, second)?;
                let classes = sub.size(14)?;
                let value = record(16, record(class2, class1, classes), size);
                self.x_advance(sub, value, format, coords)
            }
            _ => None,
        }
    }

    /// The x advance of the value record at `at`, whose device offsets are from `base`.
    fn x_advance(&self, base: Bytes<'a>, at: usize, format: u16, coords: &[f32]) -> Option<f32> {
        if format & X_ADVANCE == 0 {
            return Some(0.0);
        }
        let field = |flag: u16| {
            let before = format & flag.wrapping_sub(1);
            at.saturating_add(value_size(before))
        };
        let advance = f32::from(base.i16(field(X_ADVANCE))?);
        if format & X_ADVANCE_DEVICE == 0 {
            return Some(advance);
        }
        let device = base.size(field(X_ADVANCE_DEVICE))?;
        let Some(store) = self.variations.filter(|_| device != 0) else {
            return Some(advance);
        };
        let device = base.at(device)?;
        if device.u16(4)? != VARIATION_INDEX {
            return Some(advance);
        }
        Some(advance + store.delta(device.size(0)?, device.size(2)?, coords))
    }
}

/// The bytes of a value record: two for each field in its format.
fn value_size(format: u16) -> usize {
    record(0, (format & 0xFF).count_ones() as usize, 2)
}

/// Finds one of `count` sorted records; `compare` says how a record compares with what is wanted.
pub(crate) fn search(
    count: usize,
    compare: impl Fn(usize) -> Option<core::cmp::Ordering>,
) -> Option<usize> {
    let (mut low, mut high) = (0, count);
    while low < high {
        let mid = low.midpoint(high);
        match compare(mid)? {
            core::cmp::Ordering::Less => low = mid.saturating_add(1),
            core::cmp::Ordering::Greater => high = mid,
            core::cmp::Ordering::Equal => return Some(mid),
        }
    }
    None
}

/// The record at `4 + 6 * i` whose first two numbers are the glyph range that has `glyph`.
fn range(table: Bytes<'_>, glyph: u16) -> Option<usize> {
    use core::cmp::Ordering;
    let i = search(table.size(2)?, |i| {
        let at = record(4, i, 6);
        Some(if table.u16(at.saturating_add(2))? < glyph {
            Ordering::Less
        } else if table.u16(at)? > glyph {
            Ordering::Greater
        } else {
            Ordering::Equal
        })
    })?;
    Some(record(4, i, 6))
}

fn coverage(table: Bytes<'_>, glyph: u16) -> Option<usize> {
    match table.u16(0)? {
        1 => search(table.size(2)?, |i| {
            Some(table.u16(record(4, i, 2))?.cmp(&glyph))
        }),
        2 => {
            let at = range(table, glyph)?;
            let into = usize::from(glyph.checked_sub(table.u16(at)?)?);
            Some(table.size(at.saturating_add(4))?.saturating_add(into))
        }
        _ => None,
    }
}

/// `glyph`'s class in a class definition table, 0 when it has none.
fn class(table: Bytes<'_>, glyph: u16) -> Option<usize> {
    match table.u16(0)? {
        1 => match glyph.checked_sub(table.u16(2)?) {
            Some(i) if i < table.u16(4)? => table.size(record(6, usize::from(i), 2)),
            _ => Some(0),
        },
        // Unlike a coverage table, the ranges follow the format and the count directly.
        2 => match range(table, glyph) {
            Some(at) => table.size(at.saturating_add(4)),
            None => Some(0),
        },
        _ => Some(0),
    }
}
