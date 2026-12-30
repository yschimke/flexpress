//! A font whose axes are moving.

use crate::font::VariableFont;
use crate::model::{Layer, Model, Outline, Place, Tent, TextModel, Varied};
use crate::{FontError, PathSink, Tag};
use alloc::collections::{BTreeMap, BTreeSet};
use alloc::vec;
use alloc::vec::Vec;

/// A variable font with some of its axes moving, ready to draw at any value of them.
///
/// Each glyph is worked out from the font once, when it is first drawn or by
/// [`prepare`](Self::prepare). After that, drawing it is a multiplication and an addition per
/// coordinate for each of the font's variations that counts at the axes' values.
///
/// Characters are drawn left to right, one glyph each, with the font's pair kerning. There are no
/// ligatures, joined scripts, marks placed by the font or right-to-left text: for those, work the
/// text out in Kotlin and draw it as a [`TextOutline`](crate::TextOutline).
///
/// ```no_run
/// # fn draw(sink: &mut impl flexpress::PathSink) -> Result<(), flexpress::FontError> {
/// # let font_bytes = &[];
/// use flexpress::{AnimatedFont, VariableFont};
///
/// let font = VariableFont::parse(font_bytes)?;
/// let mut font = AnimatedFont::new(font, &[*b"wght"], &[(*b"wdth", 90.0)])?;
/// font.prepare("0123456789:")?;
/// // On each frame:
/// font.set(*b"wght", 650.0)?;
/// font.draw("12:45", 48.0, 10.0, 60.0, sink)?;
/// # Ok(())
/// # }
/// ```
#[derive(Clone, Debug)]
pub struct AnimatedFont<'a> {
    font: VariableFont<'a>,
    /// The animated axes, as places in the font's list.
    axes: Vec<usize>,
    tags: Vec<Tag>,
    /// Where the other axes stay, normalized.
    fixed: Vec<f32>,
    /// The tents of the model's curves.
    tents: Vec<Tent>,
    model: Model,
    glyphs: BTreeMap<u16, Outline>,
    coordinates: Vec<f32>,
}

impl<'a> AnimatedFont<'a> {
    /// `font` with the axes in `animated` free to move, from their values in `location` or their
    /// defaults. The others stay where `location` has them.
    ///
    /// Each animated axis takes memory in every glyph, so name only those that move. The kerning
    /// is the font's at `location`, and doesn't follow the axes.
    pub fn new(
        font: VariableFont<'a>,
        animated: &[Tag],
        location: &[(Tag, f32)],
    ) -> Result<Self, FontError> {
        for (tag, _) in location {
            font.axis_index(*tag)?;
        }
        let mut tags: Vec<Tag> = Vec::new();
        for tag in animated {
            if !tags.contains(tag) {
                tags.push(*tag);
            }
        }
        let axes = tags
            .iter()
            .map(|&tag| font.axis_index(tag))
            .collect::<Result<Vec<_>, _>>()?;
        let values = axes
            .iter()
            .filter_map(|&axis| font.axes().get(axis))
            .map(|axis| {
                let given = location.iter().find(|(tag, _)| *tag == axis.tag);
                given.map_or(axis.default, |&(_, value)| value)
            })
            .collect();
        Ok(AnimatedFont {
            fixed: font.normalize(location),
            font,
            axes,
            tags,
            tents: Vec::new(),
            model: Model::new(Vec::new(), Vec::new(), values),
            glyphs: BTreeMap::new(),
            coordinates: Vec::new(),
        })
    }

    /// The font.
    pub fn font(&self) -> &VariableFont<'a> {
        &self.font
    }

    /// The tags of the axes that move.
    pub fn animated(&self) -> &[Tag] {
        &self.tags
    }

    /// Moves an animated axis. A value outside the axis' range counts as the nearest in it.
    pub fn set(&mut self, axis: Tag, value: f32) -> Result<(), FontError> {
        let index = self.tags.iter().position(|&tag| tag == axis);
        self.model
            .set(index.ok_or(FontError::NoSuchAxis(axis))?, value);
        Ok(())
    }

    /// Works out the glyphs of `characters`, so that drawing or measuring them takes no memory and
    /// no reading of the font.
    pub fn prepare(&mut self, characters: &str) -> Result<(), FontError> {
        for c in characters.chars() {
            let glyph = self.glyph(c);
            self.load(glyph)?;
        }
        Ok(())
    }

    /// Whether `c` is in the font and has been worked out.
    pub fn is_prepared(&self, c: char) -> bool {
        self.font
            .glyph_id(c)
            .is_some_and(|glyph| self.glyphs.contains_key(&glyph))
    }

    /// How wide `text` is now, at a font size of `size`.
    pub fn advance(&mut self, text: &str, size: f32) -> Result<f32, FontError> {
        let scale = self.scale(size);
        let mut width = 0.0;
        let mut previous = None;
        for c in text.chars() {
            let glyph = self.glyph(c);
            self.load(glyph)?;
            width += self.kerning(previous, glyph);
            if let Some(outline) = self.glyphs.get(&glyph) {
                width += outline.advance.now(&self.model);
            }
            previous = Some(glyph);
        }
        Ok(width * scale)
    }

    /// The most that `text` can be wide, wherever the axes move, at a font size of `size`. A box
    /// this wide never has to change.
    pub fn max_advance(&mut self, text: &str, size: f32) -> Result<f32, FontError> {
        let scale = self.scale(size);
        let mut width = Varied::default();
        let mut previous = None;
        for c in text.chars() {
            let glyph = self.glyph(c);
            self.load(glyph)?;
            width.base += self.kerning(previous, glyph);
            if let Some(outline) = self.glyphs.get(&glyph) {
                width.base += outline.advance.base;
                for &(region, delta) in &outline.advance.terms {
                    width.add(region, delta);
                }
            }
            previous = Some(glyph);
        }
        Ok(self.highest(&width) * scale)
    }

    /// Draws `text` as one path at the axes' values, starting at `x` on the baseline `y`, at a
    /// font size of `size`, with y going down. Returns where the next character would go.
    ///
    /// Fill it by the non-zero rule: a variable font's contours overlap.
    pub fn draw(
        &mut self,
        text: &str,
        size: f32,
        x: f32,
        y: f32,
        sink: &mut (impl PathSink + ?Sized),
    ) -> Result<f32, FontError> {
        let scale = self.scale(size);
        let mut pen = 0.0;
        let mut previous = None;
        for c in text.chars() {
            let glyph = self.glyph(c);
            self.load(glyph)?;
            pen += self.kerning(previous, glyph);
            if let Some(outline) = self.glyphs.get(&glyph) {
                let place = Place {
                    x: x + pen * scale,
                    y,
                    scale,
                };
                outline.draw(&self.model, &mut self.coordinates, place, sink);
                pen += outline.advance.now(&self.model);
            }
            previous = Some(glyph);
        }
        Ok(x + pen * scale)
    }

    /// `text` as numbers, laid out as [`draw`](Self::draw) does.
    pub fn model(&mut self, text: &str) -> Result<TextModel, FontError> {
        let width = self.max_advance(text, f32::from(self.font.units_per_em()))?;
        let mut verbs = Vec::new();
        let mut base: Vec<f32> = Vec::new();
        let mut layers: Vec<Layer> = Vec::new();
        let mut pen = Varied::default();
        let mut previous = None;
        for c in text.chars() {
            let glyph = self.glyph(c);
            pen.base += self.kerning(previous, glyph);
            previous = Some(glyph);
            let Some(outline) = self.glyphs.get(&glyph) else {
                continue;
            };
            let from = base.len();
            let to = from.saturating_add(outline.base.len());
            verbs.extend(&outline.verbs);
            // x and y take turns, and the pen only moves along x.
            let along = |dx: f32| [dx, 0.0].into_iter().cycle();
            base.extend(outline.base.iter().zip(along(pen.base)).map(|(v, d)| v + d));
            let moves = outline
                .layers
                .iter()
                .map(|layer| layer.region)
                .chain(pen.terms.iter().map(|&(region, _)| region));
            let regions: BTreeSet<usize> = moves.collect();
            for region in regions {
                let at = layers.iter().position(|layer| layer.region == region);
                let at = at.unwrap_or_else(|| {
                    layers.push(Layer {
                        region,
                        deltas: Vec::new(),
                    });
                    layers.len().saturating_sub(1)
                });
                let Some(layer) = layers.get_mut(at) else {
                    continue;
                };
                layer.deltas.resize(from, 0.0);
                let term = pen.terms.iter().find(|&&(r, _)| r == region);
                let dx = term.map_or(0.0, |&(_, delta)| delta);
                match outline.layers.iter().find(|l| l.region == region) {
                    Some(own) => {
                        let deltas = own.deltas.iter().zip(along(dx)).map(|(v, d)| v + d);
                        layer.deltas.extend(deltas);
                    }
                    None => layer.deltas.extend(along(dx).take(outline.base.len())),
                }
                layer.deltas.resize(to, 0.0);
            }
            pen.base += outline.advance.base;
            for &(region, delta) in &outline.advance.terms {
                pen.add(region, delta);
            }
        }
        for layer in &mut layers {
            layer.deltas.resize(base.len(), 0.0);
        }
        layers.retain(|layer| layer.deltas.iter().any(|&delta| delta != 0.0));
        Ok(TextModel {
            units_per_em: f32::from(self.font.units_per_em()),
            ascender: f32::from(self.font.ascender()),
            descender: f32::from(self.font.descender()),
            width,
            axes: self.tags.clone(),
            curves: self.model.curves.clone(),
            regions: self.model.regions.clone(),
            verbs,
            base,
            layers,
        }
        .without_unused())
    }

    fn scale(&self, size: f32) -> f32 {
        size / f32::from(self.font.units_per_em())
    }

    /// The glyph for `c`, or the one that stands in for characters the font doesn't have.
    fn glyph(&self, c: char) -> u16 {
        self.font.glyph_id(c).unwrap_or(0)
    }

    fn kerning(&self, previous: Option<u16>, glyph: u16) -> f32 {
        previous.map_or(0.0, |p| self.font.kerning(p, glyph, &self.fixed))
    }

    fn load(&mut self, glyph: u16) -> Result<(), FontError> {
        if self.glyphs.contains_key(&glyph) {
            return Ok(());
        }
        let (font, axes, fixed) = (&self.font, &self.axes, &self.fixed);
        let (tents, model) = (&mut self.tents, &mut self.model);
        let regions = model.regions.len();
        let outline = font.outline(glyph, &mut |region| {
            let mut factor = 1.0;
            let mut curves = Vec::new();
            for tent in region {
                let Some(follows) = axes.iter().position(|&axis| axis == tent.axis) else {
                    factor *= tent.at(fixed);
                    continue;
                };
                let known = tents.iter().position(|t| t == tent);
                curves.push(known.unwrap_or_else(|| {
                    tents.push(*tent);
                    model.curves.push(font.curve(tent, follows));
                    tents.len().saturating_sub(1)
                }));
            }
            if factor == 0.0 {
                return None;
            }
            if curves.is_empty() {
                return Some((None, factor));
            }
            let known = model.regions.iter().position(|r| *r == curves);
            let region = known.unwrap_or_else(|| {
                model.regions.push(curves);
                model.regions.len().saturating_sub(1)
            });
            Some((Some(region), factor))
        });
        // Whatever became of the glyph, the regions it added have to have weights.
        if model.regions.len() != regions {
            model.refresh();
        }
        let outline = outline?;
        let more = outline.base.len().saturating_sub(self.coordinates.len());
        self.coordinates.reserve(more);
        self.glyphs.insert(glyph, outline);
        Ok(())
    }

    /// The most that `width` can be. It is straight between the points where the curves bend, so
    /// it is highest at one of those: each axis has its own best one, except for axes that share a
    /// region, whose points have to be tried together.
    fn highest(&self, width: &Varied) -> f32 {
        let axes_of = |region: usize| {
            let curves = self.model.regions.get(region).into_iter().flatten();
            curves.filter_map(|&curve| self.model.curves.get(curve))
        };
        let mut coupled = vec![false; self.axes.len()];
        for &(region, _) in &width.terms {
            if axes_of(region).count() > 1 {
                for curve in axes_of(region) {
                    if let Some(coupled) = coupled.get_mut(curve.axis) {
                        *coupled = true;
                    }
                }
            }
        }
        // Each group is axes to try together, with the terms that they move.
        let alone = (0..self.axes.len()).filter(|&axis| coupled.get(axis) == Some(&false));
        let mut groups: Vec<Vec<usize>> = alone.map(|axis| vec![axis]).collect();
        groups.push(
            (0..self.axes.len())
                .filter(|&a| coupled.get(a) == Some(&true))
                .collect(),
        );

        let mut highest = width.base;
        for group in groups {
            let terms: Vec<_> = width
                .terms
                .iter()
                .filter(|&&(region, _)| axes_of(region).any(|curve| group.contains(&curve.axis)))
                .collect();
            if terms.is_empty() {
                continue;
            }
            let mut places = vec![self.model.values.clone()];
            for &axis in &group {
                let mut points: Vec<f32> = terms
                    .iter()
                    .flat_map(|(region, _)| axes_of(*region))
                    .filter(|curve| curve.axis == axis)
                    .flat_map(|curve| curve.points.iter().map(|&(x, _)| x))
                    .collect();
                points.sort_unstable_by(f32::total_cmp);
                points.dedup();
                places = places
                    .iter()
                    .flat_map(|place| {
                        points.iter().map(|&point| {
                            let mut place = place.clone();
                            if let Some(value) = place.get_mut(axis) {
                                *value = point;
                            }
                            place
                        })
                    })
                    .collect();
            }
            let at = |place: &Vec<f32>| -> f32 {
                let weigh = |region: usize| match self.model.regions.get(region) {
                    Some(curves) => self.model.weight(curves, place),
                    None => 0.0,
                };
                terms.iter().map(|&&(region, d)| weigh(region) * d).sum()
            };
            highest += places.iter().map(at).fold(f32::NEG_INFINITY, f32::max);
        }
        highest
    }
}
