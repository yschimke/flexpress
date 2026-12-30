//! Variations of single numbers: `HVAR`'s advances and the item variation stores.

use crate::bytes::{Bytes, Cursor, record};
use crate::model::Tent;
use alloc::vec::Vec;

#[derive(Clone, Copy, Debug)]
pub(crate) struct ItemVariationStore<'a>(pub(crate) Bytes<'a>);

impl<'a> ItemVariationStore<'a> {
    /// Calls `each` with the tents of a region.
    fn tents(&self, region: usize, mut each: impl FnMut(Tent)) -> Option<()> {
        let list = self.0.at32(self.0.u32(2)?)?;
        let axes = list.size(0)?;
        if region >= list.size(2)? {
            return None;
        }
        let first = record(4, region, axes.saturating_mul(6));
        let mut data = Cursor::new(list.at(first)?);
        for axis in 0..axes {
            let (start, peak, end) = (data.i16()?, data.i16()?, data.i16()?);
            if let Some(tent) = Tent::new(axis, start, peak, end) {
                each(tent);
            }
        }
        Some(())
    }

    /// Calls `each` with every region that varies an item, and its delta.
    fn for_each(
        &self,
        outer: usize,
        inner: usize,
        mut each: impl FnMut(usize, f32) -> Option<()>,
    ) -> Option<()> {
        if outer >= self.0.size(6)? {
            return Some(());
        }
        let data = self.0.at32(self.0.u32(record(8, outer, 4))?)?;
        if inner >= data.size(0)? {
            return Some(());
        }
        let word_field = data.u16(2)?;
        let long = word_field & 0x8000 != 0;
        let words = usize::from(word_field & 0x7FFF);
        let regions = data.size(4)?;
        let (wide, narrow) = if long { (4, 2) } else { (2, 1) };
        let row = words
            .saturating_mul(wide)
            .saturating_add(regions.saturating_sub(words).saturating_mul(narrow));
        let rows = record(6, regions, 2);
        let mut deltas = Cursor::new(data.at(record(rows, inner, row))?);
        for r in 0..regions {
            let delta = match (long, r < words) {
                (true, true) => deltas.i32()? as f32,
                (true, false) | (false, true) => f32::from(deltas.i16()?),
                (false, false) => f32::from(deltas.i8()?),
            };
            if delta != 0.0 {
                each(data.size(record(6, r, 2))?, delta)?;
            }
        }
        Some(())
    }

    /// An item's delta at normalized `coords`. It is worked out while drawing, so without memory.
    pub(crate) fn delta(&self, outer: usize, inner: usize, coords: &[f32]) -> f32 {
        let mut sum = 0.0;
        let read = self.for_each(outer, inner, |region, delta| {
            let mut weight = 1.0;
            self.tents(region, |tent| weight *= tent.at(coords))?;
            sum += delta * weight;
            Some(())
        });
        // A malformed store leaves the value as it is without variations.
        if read.is_some() { sum } else { 0.0 }
    }
}

#[derive(Clone, Copy, Debug)]
pub(crate) struct Hvar<'a>(pub(crate) Bytes<'a>);

impl Hvar<'_> {
    /// Calls `each` with the tents and the delta of every region that varies `glyph`'s advance.
    pub(crate) fn for_each(&self, glyph: u16, mut each: impl FnMut(&[Tent], f32)) -> Option<()> {
        let store = ItemVariationStore(self.0.at32(self.0.u32(4)?)?);
        let (outer, inner) = match self.0.u32(8)? {
            0 => (0, usize::from(glyph)),
            map => item(self.0.at32(map)?, usize::from(glyph))?,
        };
        let mut tents = Vec::new();
        store.for_each(outer, inner, |region, delta| {
            tents.clear();
            store.tents(region, |tent| tents.push(tent))?;
            each(&tents, delta);
            Some(())
        })
    }
}

/// The (outer, inner) item that a `DeltaSetIndexMap` gives for `glyph`.
fn item(map: Bytes<'_>, glyph: usize) -> Option<(usize, usize)> {
    let entry_format = map.u8(1)?;
    let (count, entries) = match map.u8(0)? {
        0 => (map.size(2)?, 4),
        _ => (usize::try_from(map.u32(2)?).ok()?, 6),
    };
    let size = usize::from((entry_format >> 4) & 3).saturating_add(1);
    let inner_bits = u32::from(entry_format & 0xF).saturating_add(1);
    let index = glyph.min(count.checked_sub(1)?);
    let mut entry = 0u32;
    for b in 0..size {
        let byte = map.u8(record(entries, index, size).saturating_add(b))?;
        entry = (entry << 8) | u32::from(byte);
    }
    let inner = entry & !(u32::MAX << inner_bits);
    Some((
        usize::try_from(entry >> inner_bits).ok()?,
        usize::try_from(inner).ok()?,
    ))
}
