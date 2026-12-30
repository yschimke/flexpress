//! Text that was worked out ahead of time, by `VariableTextOutline.encode` in `flexpress-core`.

use crate::model::{Curve, Layer, Model, Outline, Place, TextModel, Varied, Verb};
use crate::{PathSink, Tag};
use alloc::vec;
use alloc::vec::Vec;

/// A line of text with some axes moving, drawn without its font.
///
/// It comes from Kotlin, at build time or from a server:
///
/// ```kotlin
/// font.outline("Hamburg", axes = listOf("wght")).encode()
/// ```
///
/// That shapes the text in full, with ligatures, joined scripts, marks and right-to-left runs.
///
/// ```no_run
/// # fn draw(encoded: &str, sink: &mut impl flexpress::PathSink) -> Option<()> {
/// let mut text = flexpress::TextOutline::decode(encoded)?;
/// // On each frame:
/// text.set(*b"wght", 650.0);
/// text.draw(48.0, 10.0, 60.0, sink);
/// # Some(())
/// # }
/// ```
#[derive(Clone, Debug)]
pub struct TextOutline {
    axes: Vec<Tag>,
    units_per_em: f32,
    ascender: f32,
    descender: f32,
    width: f32,
    model: Model,
    outline: Outline,
    coordinates: Vec<f32>,
}

const FORMAT: i32 = 1;

/// More coordinates and variations than any line of text has. It keeps a damaged string from
/// asking for all of the memory.
const MAX_DELTAS: usize = 1 << 22;

impl TextOutline {
    /// Reads an encoded outline, or `None` if it isn't a whole one.
    pub fn decode(encoded: &str) -> Option<TextOutline> {
        let mut data = Unpacker(encoded.chars());
        if data.int()? != FORMAT {
            return None;
        }
        let axes = data.list(|data| {
            let mut tag = [0; 4];
            for letter in &mut tag {
                *letter = u8::try_from(data.int()?).ok()?;
            }
            Some(tag)
        })?;
        let units_per_em = data.int().filter(|&units| units > 0)? as f32;
        let ascender = data.int()? as f32;
        let descender = data.int()? as f32;
        let width = data.float()?;
        let curves = data.list(Unpacker::curve)?;
        let verbs = data.list(|data| {
            Some(match data.int()? {
                0 => Verb::Move,
                1 => Verb::Line,
                2 => Verb::Quad,
                3 => Verb::Close,
                _ => return None,
            })
        })?;
        let (base, regions, layers) = match data.int()? {
            0 => data.keys(curves.len())?,
            1 => data.forms(curves.len())?,
            _ => return None,
        };
        let model = Model::new(curves, regions, vec![0.0; axes.len()]);
        Some(TextOutline {
            axes,
            units_per_em,
            ascender,
            descender,
            width,
            model,
            coordinates: Vec::with_capacity(base.len()),
            outline: Outline {
                verbs,
                base,
                layers,
                advance: Varied::default(),
            },
        })
    }

    /// The tags of the axes that move.
    pub fn animated(&self) -> &[Tag] {
        &self.axes
    }

    /// Moves an animated axis, and says whether the text has it. A value outside the axis' range
    /// counts as the nearest in it.
    ///
    /// Set every axis before the first draw: the text doesn't have the font's defaults.
    pub fn set(&mut self, axis: Tag, value: f32) -> bool {
        let index = self.axes.iter().position(|&tag| tag == axis);
        if let Some(index) = index {
            self.model.set(index, value);
        }
        index.is_some()
    }

    /// The most that the text can be wide, wherever the axes move, at a font size of `size`.
    pub fn max_advance(&self, size: f32) -> f32 {
        self.width * size / self.units_per_em
    }

    /// The text as numbers.
    pub fn model(&self) -> TextModel {
        TextModel {
            units_per_em: self.units_per_em,
            ascender: self.ascender,
            descender: self.descender,
            width: self.width,
            axes: self.axes.clone(),
            curves: self.model.curves.clone(),
            regions: self.model.regions.clone(),
            verbs: self.outline.verbs.clone(),
            base: self.outline.base.clone(),
            layers: self.outline.layers.clone(),
        }
        .without_unused()
    }

    /// How far the font reaches above the baseline, at a font size of `size`.
    pub fn ascent(&self, size: f32) -> f32 {
        self.ascender * size / self.units_per_em
    }

    /// How far the font reaches below the baseline, at a font size of `size`.
    pub fn descent(&self, size: f32) -> f32 {
        -self.descender * size / self.units_per_em
    }

    /// Draws the text as one path at the axes' values, starting at `x` on the baseline `y`, at a
    /// font size of `size`, with y going down. It allocates nothing.
    ///
    /// Fill it by the non-zero rule: a variable font's contours overlap.
    pub fn draw(&mut self, size: f32, x: f32, y: f32, sink: &mut (impl PathSink + ?Sized)) {
        let place = Place {
            x,
            y,
            scale: size / self.units_per_em,
        };
        self.outline
            .draw(&self.model, &mut self.coordinates, place, sink);
    }
}

/// A coordinate of each kind of body: its base, the regions, and how each region moves it.
type Body = (Vec<f32>, Vec<Vec<usize>>, Vec<Layer>);

/// Reads what `Packer` in `VariableTextOutline.kt` writes: a whole number is one character, or
/// three after `BIG`, and any other is its bits in three characters after `BITS`.
struct Unpacker<'a>(core::str::Chars<'a>);

const BIG: u32 = 0x20;
const BITS: u32 = 0x21;
const FIRST: u32 = 0x22;
/// What the characters of a longer number start from.
const DIGITS: u32 = 0x100;

impl Unpacker<'_> {
    fn next(&mut self) -> Option<u32> {
        self.0.next().map(u32::from)
    }

    /// Three characters of `bits` bits each.
    fn long(&mut self, bits: u32) -> Option<u32> {
        let mut value = 0u32;
        for _ in 0..3 {
            value = (value << bits) | self.next()?.checked_sub(DIGITS)?;
        }
        Some(value)
    }

    fn int(&mut self) -> Option<i32> {
        let zigzag = match self.next()? {
            BIG => self.long(15)?,
            c => c.checked_sub(FIRST)?,
        };
        let sign = if zigzag & 1 != 0 { u32::MAX } else { 0 };
        let bits = (zigzag >> 1) ^ sign;
        Some(i32::from_ne_bytes(bits.to_ne_bytes()))
    }

    fn size(&mut self) -> Option<usize> {
        usize::try_from(self.int()?).ok()
    }

    /// The bits of a float, if that is what is next.
    fn bits(&mut self) -> Option<Option<f32>> {
        if self.0.clone().next().map(u32::from) != Some(BITS) {
            return Some(None);
        }
        self.next()?;
        Some(Some(f32::from_bits(self.long(11)?)))
    }

    fn float(&mut self) -> Option<f32> {
        match self.bits()? {
            Some(value) => Some(value),
            None => Some(self.int()? as f32),
        }
    }

    /// `count` items. It takes no memory for those that aren't there.
    fn items<T>(
        &mut self,
        count: usize,
        mut item: impl FnMut(&mut Self) -> Option<T>,
    ) -> Option<Vec<T>> {
        (0..count).map(|_| item(self)).collect()
    }

    /// A count, and that many items.
    fn list<T>(&mut self, item: impl FnMut(&mut Self) -> Option<T>) -> Option<Vec<T>> {
        let count = self.size()?;
        self.items(count, item)
    }

    /// A tent: its value at the lowest axis value, and the ramps it goes up and down from there.
    fn curve(&mut self) -> Option<Curve> {
        let axis = self.size()?;
        let mut y = self.float()?;
        let count = self.size()?;
        let knots = self.items(count, Self::float)?;
        let widths = self.items(count, Self::float)?;
        let slopes = self.items(count, Self::float)?;
        let mut points: Vec<(f32, f32)> = Vec::with_capacity(count.saturating_add(1));
        let mut add = |x: f32, y: f32| {
            // Adding up the ramps leaves a value that should be 0 or 1 a little off it. At 0, that
            // would cost a whole layer of adding next to nothing.
            let y = [0.0, 1.0]
                .into_iter()
                .find(|whole| (y - whole).abs() < 1e-5)
                .unwrap_or(y);
            if points.last().is_none_or(|&(last, _)| last < x) {
                points.push((x, y));
            }
        };
        if count == 0 {
            add(0.0, y);
        }
        for (knot, (width, slope)) in knots.iter().zip(widths.iter().zip(&slopes)) {
            add(*knot, y);
            y += slope * width;
            add(knot + width, y);
        }
        Some(Curve { axis, points })
    }

    /// Coordinates as differences from `base`, or else from the last x or y.
    fn path(&mut self, count: usize, base: Option<&[f32]>) -> Option<Vec<f32>> {
        let mut last = [0.0, 0.0];
        let mut path = Vec::new();
        for i in 0..count {
            let value = match self.bits()? {
                Some(value) => value,
                None => {
                    let from = match base {
                        Some(base) => *base.get(i)?,
                        None => last[0],
                    };
                    from + self.int()? as f32
                }
            };
            last = [last[1], value];
            path.push(value);
        }
        Some(path)
    }

    /// The outline, and the whole of it again with each curve at its peak.
    fn keys(&mut self, curves: usize) -> Option<Body> {
        let count = self.size()?;
        let base = self.path(count, None)?;
        let mut layers = Vec::new();
        for region in 0..curves {
            let mut deltas = self.path(count, Some(&base))?;
            for (delta, base) in deltas.iter_mut().zip(&base) {
                *delta -= base;
            }
            layers.push(Layer { region, deltas });
        }
        Some((base, (0..curves).map(|curve| vec![curve]).collect(), layers))
    }

    /// Regions, and a list of the ways that coordinates move, which each coordinate picks from.
    fn forms(&mut self, curves: usize) -> Option<Body> {
        let regions = self.list(|data| data.list(|data| data.size().filter(|&c| c < curves)))?;
        let count = self.size()?;
        let constants = self.items(count, Self::float)?;
        let starts = self.items(count.saturating_add(1), Self::size)?;
        let terms = *starts.last()?;
        let region_of = self.items(terms, Self::size)?;
        let coefficients = self.items(terms, Self::float)?;

        let coordinates = self.size()?;
        let mut base = Vec::new();
        let mut layers: Vec<Layer> = Vec::new();
        for i in 0..coordinates {
            let Some(form) = self.size()?.checked_sub(1) else {
                base.push(self.float()?);
                continue;
            };
            base.push(*constants.get(form)?);
            let terms = *starts.get(form)?..*starts.get(form.saturating_add(1))?;
            let terms = region_of
                .get(terms.clone())?
                .iter()
                .zip(coefficients.get(terms)?);
            for (&region, &coefficient) in terms {
                if region >= regions.len() {
                    return None;
                }
                let at = layers.iter().position(|layer| layer.region == region);
                let at = at.unwrap_or(layers.len());
                if at == layers.len() {
                    if record_count(coordinates, at) > MAX_DELTAS {
                        return None;
                    }
                    layers.push(Layer {
                        region,
                        deltas: vec![0.0; coordinates],
                    });
                }
                *layers.get_mut(at)?.deltas.get_mut(i)? += coefficient;
            }
        }
        Some((base, regions, layers))
    }
}

/// How many numbers `layers` layers and one more have, of `coordinates` each.
fn record_count(coordinates: usize, layers: usize) -> usize {
    crate::bytes::record(coordinates, layers, coordinates)
}
