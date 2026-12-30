//! The `glyf` table: a glyph's points, or the components it is made of.

use crate::FontError;
use crate::bytes::{Bytes, Cursor};
use alloc::vec::Vec;

pub(crate) enum Glyph {
    Simple(Simple),
    Composite(Vec<Component>),
}

pub(crate) struct Simple {
    /// The last point of each contour.
    pub(crate) ends: Vec<usize>,
    pub(crate) on_curve: Vec<bool>,
    /// x then y of each point.
    pub(crate) points: Vec<f32>,
}

pub(crate) struct Component {
    pub(crate) glyph: u16,
    pub(crate) dx: f32,
    pub(crate) dy: f32,
    pub(crate) xx: f32,
    pub(crate) xy: f32,
    pub(crate) yx: f32,
    pub(crate) yy: f32,
    /// Whether the offset is in the component's own units, and so transformed with it. The
    /// offset's variation deltas never are.
    pub(crate) scaled_offset: bool,
}

const ON_CURVE: u8 = 0x01;
const X_SHORT: u8 = 0x02;
const Y_SHORT: u8 = 0x04;
const REPEAT: u8 = 0x08;
const X_SAME_OR_POSITIVE: u8 = 0x10;
const Y_SAME_OR_POSITIVE: u8 = 0x20;

const ARG_1_AND_2_ARE_WORDS: u16 = 0x0001;
const ARGS_ARE_XY_VALUES: u16 = 0x0002;
const WE_HAVE_A_SCALE: u16 = 0x0008;
const MORE_COMPONENTS: u16 = 0x0020;
const WE_HAVE_AN_X_AND_Y_SCALE: u16 = 0x0040;
const WE_HAVE_A_TWO_BY_TWO: u16 = 0x0080;
const SCALED_COMPONENT_OFFSET: u16 = 0x0800;
const UNSCALED_COMPONENT_OFFSET: u16 = 0x1000;

impl Glyph {
    pub(crate) fn read(data: Bytes<'_>) -> Result<Glyph, FontError> {
        let contours = data.i16(0).ok_or(FontError::Malformed)?;
        let body = Cursor::new(data.at(10).ok_or(FontError::Malformed)?);
        match usize::try_from(contours) {
            Ok(contours) => read_simple(body, contours)
                .map(Glyph::Simple)
                .ok_or(FontError::Malformed),
            Err(_) => read_composite(body).map(Glyph::Composite),
        }
    }
}

fn read_simple(mut data: Cursor<'_>, contours: usize) -> Option<Simple> {
    let mut ends = Vec::with_capacity(contours);
    for _ in 0..contours {
        let end = usize::from(data.u16()?);
        if ends.last().is_some_and(|&last| end < last) {
            return None;
        }
        ends.push(end);
    }
    let count = ends.last().map_or(0, |&end| end.saturating_add(1));
    let instructions = data.u16()?;
    data.skip(usize::from(instructions));

    let mut flags = Vec::with_capacity(count);
    while flags.len() < count {
        let flag = data.u8()?;
        let repeats = if flag & REPEAT != 0 { data.u8()? } else { 0 };
        for _ in 0..=repeats {
            flags.push(flag);
        }
    }
    flags.truncate(count);

    let mut read_axis = |short: u8, same: u8| -> Option<Vec<f32>> {
        let mut value = 0i32;
        let mut values = Vec::with_capacity(count);
        for flag in &flags {
            let delta = match (flag & short != 0, flag & same != 0) {
                (true, true) => i32::from(data.u8()?),
                (true, false) => i32::from(data.u8()?).saturating_neg(),
                (false, true) => 0,
                (false, false) => i32::from(data.i16()?),
            };
            value = value.saturating_add(delta);
            values.push(value as f32);
        }
        Some(values)
    };
    let xs = read_axis(X_SHORT, X_SAME_OR_POSITIVE)?;
    let ys = read_axis(Y_SHORT, Y_SAME_OR_POSITIVE)?;
    Some(Simple {
        ends,
        on_curve: flags.iter().map(|flag| flag & ON_CURVE != 0).collect(),
        points: xs.into_iter().zip(ys).flat_map(|(x, y)| [x, y]).collect(),
    })
}

fn read_composite(mut data: Cursor<'_>) -> Result<Vec<Component>, FontError> {
    let mut components = Vec::new();
    loop {
        let (component, more) = read_component(&mut data)
            .ok_or(FontError::Malformed)?
            .ok_or(FontError::PointMatching)?;
        components.push(component);
        if !more {
            return Ok(components);
        }
    }
}

/// The next component and whether another follows; `Some(None)` if it is placed by matching points.
fn read_component(data: &mut Cursor<'_>) -> Option<Option<(Component, bool)>> {
    let flags = data.u16()?;
    let glyph = data.u16()?;
    let (dx, dy) = if flags & ARG_1_AND_2_ARE_WORDS != 0 {
        (f32::from(data.i16()?), f32::from(data.i16()?))
    } else {
        (f32::from(data.i8()?), f32::from(data.i8()?))
    };
    if flags & ARGS_ARE_XY_VALUES == 0 {
        return Some(None);
    }
    let (mut xx, mut xy, mut yx, mut yy) = (1.0, 0.0, 0.0, 1.0);
    if flags & WE_HAVE_A_SCALE != 0 {
        xx = data.f2dot14()?;
        yy = xx;
    } else if flags & WE_HAVE_AN_X_AND_Y_SCALE != 0 {
        xx = data.f2dot14()?;
        yy = data.f2dot14()?;
    } else if flags & WE_HAVE_A_TWO_BY_TWO != 0 {
        xx = data.f2dot14()?;
        xy = data.f2dot14()?;
        yx = data.f2dot14()?;
        yy = data.f2dot14()?;
    }
    let component = Component {
        glyph,
        dx,
        dy,
        xx,
        xy,
        yx,
        yy,
        scaled_offset: flags & (SCALED_COMPONENT_OFFSET | UNSCALED_COMPONENT_OFFSET)
            == SCALED_COMPONENT_OFFSET,
    };
    Some(Some((component, flags & MORE_COMPONENTS != 0)))
}
