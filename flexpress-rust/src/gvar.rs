//! The `gvar` table: how each point of a glyph moves in each variation region.

use crate::bytes::{Bytes, Cursor, record};
use crate::model::Tent;
use alloc::vec;
use alloc::vec::Vec;

const SHARED_POINT_NUMBERS: u16 = 0x8000;
const TUPLE_COUNT_MASK: u16 = 0x0FFF;
const EMBEDDED_PEAK_TUPLE: u16 = 0x8000;
const INTERMEDIATE_REGION: u16 = 0x4000;
const PRIVATE_POINT_NUMBERS: u16 = 0x2000;
const TUPLE_INDEX_MASK: u16 = 0x0FFF;
const DELTAS_ARE_ZERO: u8 = 0x80;
const DELTAS_ARE_WORDS: u8 = 0x40;
const DELTAS_ARE_LONGS: u8 = 0xC0;

#[derive(Clone, Copy, Debug)]
pub(crate) struct Gvar<'a> {
    table: Bytes<'a>,
    axes: usize,
}

impl<'a> Gvar<'a> {
    pub(crate) fn new(table: Bytes<'a>, axes: usize) -> Self {
        Gvar { table, axes }
    }

    fn glyph_data(&self, glyph: u16) -> Option<Bytes<'a>> {
        let t = self.table;
        let glyph = usize::from(glyph);
        if glyph >= t.size(12)? {
            return None;
        }
        let next = glyph.saturating_add(1);
        let (start, end) = if t.u16(14)? & 1 != 0 {
            (t.u32(record(20, glyph, 4))?, t.u32(record(20, next, 4))?)
        } else {
            let half = |i| Some(u32::from(t.u16(record(20, i, 2))?).saturating_mul(2));
            (half(glyph)?, half(next)?)
        };
        if end <= start {
            return None;
        }
        t.at32(t.u32(16)?)?.at32(start)
    }

    /// Calls `each` with the deltas (x then y per point) of every tuple of `glyph` that `region`
    /// accepts, given the tuple's tents. What `region` returns is passed on.
    ///
    /// `points` are the glyph's points, x then y, and `ends` a simple glyph's contour ends, which
    /// the deltas of points a tuple leaves out are worked out from. Those of a composite glyph's
    /// components are 0.
    pub(crate) fn for_each<R>(
        &self,
        glyph: u16,
        points: &[f32],
        ends: Option<&[usize]>,
        mut region: impl FnMut(&[Tent]) -> Option<R>,
        mut each: impl FnMut(R, &[f32]),
    ) -> Option<()> {
        let Some(data) = self.glyph_data(glyph) else {
            return Some(());
        };
        let count = points.len() / 2;
        let count_and_flags = data.u16(0)?;
        let mut headers = Cursor::new(data.at(4)?);
        let mut serialized = Cursor::new(data.at(data.size(2)?)?);
        let shared = if count_and_flags & SHARED_POINT_NUMBERS != 0 {
            read_points(&mut serialized, count)?
        } else {
            None
        };
        let mut deltas = vec![0.0; points.len()];
        let mut touched = vec![false; count];
        for _ in 0..count_and_flags & TUPLE_COUNT_MASK {
            let size = headers.u16()?;
            let index = headers.u16()?;
            let tents = self.tents(&mut headers, index)?;
            let mut tuple = Cursor::new(serialized.rest()?);
            serialized.skip(usize::from(size));
            let Some(accepted) = region(&tents) else {
                continue;
            };
            let private;
            let numbers = if index & PRIVATE_POINT_NUMBERS != 0 {
                private = read_points(&mut tuple, count)?;
                &private
            } else {
                &shared
            };
            deltas.fill(0.0);
            touched.fill(false);
            let listed = numbers.as_ref().map_or(count, Vec::len);
            for coordinate in 0..2 {
                let mut packed = PackedDeltas::new(&mut tuple);
                for i in 0..listed {
                    let delta = packed.next()?;
                    let point = match numbers {
                        Some(numbers) => usize::from(*numbers.get(i)?),
                        None => i,
                    };
                    if let Some(d) = deltas.get_mut(record(coordinate, point, 2)) {
                        *d += delta;
                    }
                    if let Some(t) = touched.get_mut(point) {
                        *t = true;
                    }
                }
            }
            if let (Some(ends), Some(_)) = (ends, numbers) {
                interpolate_untouched(ends, points, &mut deltas, &touched)?;
            }
            each(accepted, &deltas);
        }
        Some(())
    }

    /// The tents of the tuple whose header is being read.
    fn tents(&self, headers: &mut Cursor<'_>, index: u16) -> Option<Vec<Tent>> {
        let mut read = || -> Option<Vec<i16>> { (0..self.axes).map(|_| headers.i16()).collect() };
        let peak = if index & EMBEDDED_PEAK_TUPLE != 0 {
            read()?
        } else {
            let tuple = usize::from(index & TUPLE_INDEX_MASK);
            if tuple >= self.table.size(6)? {
                return None;
            }
            let size = self.axes.saturating_mul(2);
            let shared = self.table.at32(self.table.u32(8)?)?;
            let shared = shared.at(record(0, tuple, size))?;
            (0..self.axes)
                .map(|axis| shared.i16(record(0, axis, 2)))
                .collect::<Option<_>>()?
        };
        let (start, end) = if index & INTERMEDIATE_REGION != 0 {
            (read()?, read()?)
        } else {
            (
                peak.iter().map(|&p| p.min(0)).collect(),
                peak.iter().map(|&p| p.max(0)).collect(),
            )
        };
        Some(
            peak.iter()
                .zip(start.iter().zip(&end))
                .enumerate()
                .filter_map(|(axis, (&peak, (&start, &end)))| Tent::new(axis, start, peak, end))
                .collect(),
        )
    }
}

/// Packed point numbers, or `None` for all of the points.
#[allow(clippy::option_option)]
fn read_points(data: &mut Cursor<'_>, count: usize) -> Option<Option<Vec<u16>>> {
    let first = data.u8()?;
    let listed = match first {
        0 => return Some(None),
        1..=0x7F => usize::from(first),
        _ => usize::from(u16::from_be_bytes([first & 0x7F, data.u8()?])),
    };
    let mut points = Vec::with_capacity(listed.min(count));
    let mut last = 0u16;
    while points.len() < listed {
        let control = data.u8()?;
        for _ in 0..=control & 0x7F {
            if points.len() == listed {
                break;
            }
            let step = if control & 0x80 != 0 {
                data.u16()?
            } else {
                u16::from(data.u8()?)
            };
            last = last.wrapping_add(step);
            points.push(last);
        }
    }
    Some(Some(points))
}

/// Run-length packed deltas. The runs of x and those of y are apart.
struct PackedDeltas<'c, 'a> {
    data: &'c mut Cursor<'a>,
    kind: u8,
    left: u8,
}

impl<'c, 'a> PackedDeltas<'c, 'a> {
    fn new(data: &'c mut Cursor<'a>) -> Self {
        PackedDeltas {
            data,
            kind: 0,
            left: 0,
        }
    }

    fn next(&mut self) -> Option<f32> {
        if let Some(left) = self.left.checked_sub(1) {
            self.left = left;
        } else {
            let control = self.data.u8()?;
            self.kind = control & 0xC0;
            self.left = control & 0x3F;
        }
        Some(match self.kind {
            DELTAS_ARE_ZERO => 0.0,
            DELTAS_ARE_WORDS => f32::from(self.data.i16()?),
            DELTAS_ARE_LONGS => self.data.i32()? as f32,
            _ => f32::from(self.data.i8()?),
        })
    }
}

/// OpenType's "IUP": each point a tuple leaves out moves as the touched points either side of it on
/// its contour do, by where it was between them. A contour with no touched point stays put.
fn interpolate_untouched(
    ends: &[usize],
    points: &[f32],
    deltas: &mut [f32],
    touched: &[bool],
) -> Option<()> {
    let mut start = 0usize;
    for &end in ends {
        let next_contour = end.saturating_add(1);
        let is_touched = |i: &usize| touched.get(*i) == Some(&true);
        let first = (start..next_contour).find(is_touched);
        if let Some(first) = first {
            let mut a = first;
            loop {
                let next = (a.saturating_add(1)..next_contour).find(is_touched);
                let b = next.unwrap_or(first);
                // From after `a` up to `b`, going round the end of the contour for the last.
                let (tail, head) = match next {
                    Some(b) => (a.saturating_add(1)..b, 0..0),
                    None => (a.saturating_add(1)..next_contour, start..first),
                };
                for i in tail.chain(head) {
                    for c in 0..2 {
                        let at = |p| record(c, p, 2);
                        let delta = interpolate(
                            *points.get(at(i))?,
                            (*points.get(at(a))?, *deltas.get(at(a))?),
                            (*points.get(at(b))?, *deltas.get(at(b))?),
                        );
                        *deltas.get_mut(at(i))? = delta;
                    }
                }
                match next {
                    Some(b) => a = b,
                    None => break,
                }
            }
        }
        start = next_contour;
    }
    Some(())
}

/// The delta at `x`, given two (position, delta) pairs.
fn interpolate(x: f32, a: (f32, f32), b: (f32, f32)) -> f32 {
    if a.0 == b.0 {
        return if a.1 == b.1 { a.1 } else { 0.0 };
    }
    let (low, high) = if a.0 < b.0 { (a, b) } else { (b, a) };
    if x <= low.0 {
        low.1
    } else if x >= high.0 {
        high.1
    } else {
        low.1 + (x - low.0) * (high.1 - low.1) / (high.0 - low.0)
    }
}
