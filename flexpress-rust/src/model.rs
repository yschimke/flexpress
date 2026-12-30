//! What an outline is made of once the font is read: a base, and layers of movement that each count
//! as much as the axes' values say.

use crate::PathSink;
use crate::bytes::from_f2dot14;
use alloc::vec;
use alloc::vec::Vec;

/// One axis' factor of a variation region's weight, in the font's normalized coordinates: up from 0
/// at `start` to 1 at `peak`, and down to 0 at `end`.
#[derive(Clone, Copy, Debug, PartialEq, Eq)]
pub(crate) struct Tent {
    pub(crate) axis: usize,
    pub(crate) start: i16,
    pub(crate) peak: i16,
    pub(crate) end: i16,
}

impl Tent {
    /// `None` for a factor that is always 1, as OpenType says the odd ones are.
    pub(crate) fn new(axis: usize, start: i16, peak: i16, end: i16) -> Option<Tent> {
        let ignored = peak == 0 || start > peak || peak > end || (start < 0 && end > 0);
        (!ignored).then_some(Tent {
            axis,
            start,
            peak,
            end,
        })
    }

    pub(crate) fn at(&self, coords: &[f32]) -> f32 {
        self.at_value(coords.get(self.axis).copied().unwrap_or(0.0))
    }

    pub(crate) fn at_value(&self, n: f32) -> f32 {
        let [start, peak, end] = [self.start, self.peak, self.end].map(from_f2dot14);
        if n == peak {
            1.0
        } else if n <= start || end <= n {
            0.0
        } else if n < peak {
            (n - start) / (peak - start)
        } else {
            (end - n) / (end - peak)
        }
    }
}

/// How much of a movement counts, by an axis' own value, such as a weight of 400: straight lines
/// between points.
#[derive(Clone, Debug, PartialEq)]
pub struct Curve {
    /// Which of the animated axes it follows, as a place in their list.
    pub axis: usize,
    /// The axis' value and how much counts there, from the lowest value up. Beyond the first and
    /// the last it stays as it is at them.
    pub points: Vec<(f32, f32)>,
}

impl Curve {
    /// How much counts at `value`.
    pub fn at(&self, value: f32) -> f32 {
        let mut before: Option<(f32, f32)> = None;
        for &(x, y) in &self.points {
            if value <= x {
                return match before {
                    Some((x0, y0)) if value < x => y0 + (value - x0) * (y - y0) / (x - x0),
                    _ => y,
                };
            }
            before = Some((x, y));
        }
        before.map_or(0.0, |(_, y)| y)
    }
}

/// The variation regions that move a set of outlines, and how much each counts now.
#[derive(Clone, Debug)]
pub(crate) struct Model {
    pub(crate) curves: Vec<Curve>,
    /// Each region's curves. Its weight is their product.
    pub(crate) regions: Vec<Vec<usize>>,
    /// The animated axes' values.
    pub(crate) values: Vec<f32>,
    /// The regions' weights at `values`.
    weights: Vec<f32>,
}

impl Model {
    pub(crate) fn new(curves: Vec<Curve>, regions: Vec<Vec<usize>>, values: Vec<f32>) -> Self {
        let mut model = Model {
            curves,
            regions,
            values,
            weights: Vec::new(),
        };
        model.refresh();
        model
    }

    /// Moves the axis at `index`.
    pub(crate) fn set(&mut self, index: usize, value: f32) {
        if let Some(old) = self.values.get_mut(index) {
            if *old != value {
                *old = value;
                self.refresh();
            }
        }
    }

    /// Works the weights out again. It allocates only if there are more regions than before.
    pub(crate) fn refresh(&mut self) {
        let mut weights = core::mem::take(&mut self.weights);
        weights.clear();
        weights.extend(self.regions.iter().map(|r| self.weight(r, &self.values)));
        self.weights = weights;
    }

    pub(crate) fn weight(&self, region: &[usize], values: &[f32]) -> f32 {
        region
            .iter()
            .filter_map(|&curve| self.curves.get(curve))
            .map(|curve| curve.at(values.get(curve.axis).copied().unwrap_or(0.0)))
            .product()
    }

    fn weight_of(&self, region: usize) -> f32 {
        self.weights.get(region).copied().unwrap_or(0.0)
    }
}

/// A number that moves with the axes: `base`, plus each region's weight times its delta.
#[derive(Clone, Debug, Default)]
pub(crate) struct Varied {
    pub(crate) base: f32,
    pub(crate) terms: Vec<(usize, f32)>,
}

impl Varied {
    pub(crate) fn add(&mut self, region: usize, delta: f32) {
        match self.terms.iter_mut().find(|(r, _)| *r == region) {
            Some((_, sum)) => *sum += delta,
            None => self.terms.push((region, delta)),
        }
    }

    pub(crate) fn now(&self, model: &Model) -> f32 {
        let moved: f32 = self
            .terms
            .iter()
            .map(|&(region, delta)| model.weight_of(region) * delta)
            .sum();
        self.base + moved
    }
}

/// A command of a path.
#[derive(Clone, Copy, Debug, PartialEq, Eq)]
pub enum Verb {
    /// Starts a contour at a point.
    Move,
    /// A straight line to a point.
    Line,
    /// A quadratic curve, with a control point and an end.
    Quad,
    /// Ends the contour, back where it started.
    Close,
}

/// How far every coordinate of an outline moves in one region.
#[derive(Clone, Debug, PartialEq)]
pub struct Layer {
    /// The region, as a place in the list of them.
    pub region: usize,
    /// How far each coordinate moves when the region counts in full.
    pub deltas: Vec<f32>,
}

/// A line of text as numbers, to write into something that can work it out for itself, such as a
/// document of paths and expressions. Nothing that plays it needs the font, or this crate.
///
/// Each coordinate is `base`, plus each layer's delta times how much the layer's region counts,
/// which is the product of the region's curves. All are in font units, with y going up from the
/// baseline.
#[derive(Clone, Debug, PartialEq)]
#[non_exhaustive]
pub struct TextModel {
    /// How many font units make the font size.
    pub units_per_em: f32,
    /// How far the font reaches above the baseline.
    pub ascender: f32,
    /// How far the font reaches below the baseline: negative when it does.
    pub descender: f32,
    /// The most that the text can be wide, wherever the axes move.
    pub width: f32,
    /// The tags of the axes that move.
    pub axes: Vec<crate::Tag>,
    /// How much counts at each axis' values.
    pub curves: Vec<Curve>,
    /// Each region's curves, as places in the list of them.
    pub regions: Vec<Vec<usize>>,
    /// The path's commands. Fill it by the non-zero rule.
    pub verbs: Vec<Verb>,
    /// x then y of each of the commands' points.
    pub base: Vec<f32>,
    /// What moves the coordinates.
    pub layers: Vec<Layer>,
}

impl TextModel {
    /// Leaves out the regions and curves that no layer uses, such as those of other texts.
    pub(crate) fn without_unused(mut self) -> Self {
        let mut regions: Vec<Vec<usize>> = Vec::new();
        let mut curves: Vec<Curve> = Vec::new();
        let mut kept: Vec<usize> = Vec::new();
        for layer in &mut self.layers {
            let used = self.regions.get(layer.region).into_iter().flatten();
            let region = used
                .filter_map(|&curve| {
                    let at = kept.iter().position(|&k| k == curve);
                    at.or_else(|| {
                        curves.push(self.curves.get(curve)?.clone());
                        kept.push(curve);
                        curves.len().checked_sub(1)
                    })
                })
                .collect();
            layer.region = regions.len();
            regions.push(region);
        }
        self.regions = regions;
        self.curves = curves;
        self
    }
}

/// A path whose coordinates move with the axes.
#[derive(Clone, Debug)]
pub(crate) struct Outline {
    pub(crate) verbs: Vec<Verb>,
    /// x then y of each verb's points.
    pub(crate) base: Vec<f32>,
    pub(crate) layers: Vec<Layer>,
    pub(crate) advance: Varied,
}

/// Where to draw an outline: its origin, and the size of a font unit.
#[derive(Clone, Copy, Debug)]
pub(crate) struct Place {
    pub(crate) x: f32,
    pub(crate) y: f32,
    pub(crate) scale: f32,
}

impl Outline {
    /// Writes the coordinates at the model's values over `coordinates`.
    pub(crate) fn evaluate(&self, model: &Model, coordinates: &mut Vec<f32>) {
        coordinates.clear();
        coordinates.extend_from_slice(&self.base);
        for layer in &self.layers {
            let weight = model.weight_of(layer.region);
            if weight != 0.0 {
                for (coordinate, delta) in coordinates.iter_mut().zip(&layer.deltas) {
                    *coordinate += weight * delta;
                }
            }
        }
    }

    /// Draws the outline at the model's values, using `coordinates` to work them out in.
    pub(crate) fn draw(
        &self,
        model: &Model,
        coordinates: &mut Vec<f32>,
        place: Place,
        sink: &mut (impl PathSink + ?Sized),
    ) {
        self.evaluate(model, coordinates);
        let mut points = coordinates
            .chunks_exact(2)
            .filter_map(|point| match *point {
                [x, y] => Some((place.x + x * place.scale, place.y - y * place.scale)),
                _ => None,
            });
        let mut next = || points.next().unwrap_or((place.x, place.y));
        for verb in &self.verbs {
            match verb {
                Verb::Move => {
                    let (x, y) = next();
                    sink.move_to(x, y);
                }
                Verb::Line => {
                    let (x, y) = next();
                    sink.line_to(x, y);
                }
                Verb::Quad => {
                    let (cx, cy) = next();
                    let (x, y) = next();
                    sink.quad_to(cx, cy, x, y);
                }
                Verb::Close => sink.close(),
            }
        }
    }
}

/// A TrueType glyph's points, with every region's deltas.
#[derive(Debug, Default)]
pub(crate) struct Points {
    pub(crate) ends: Vec<usize>,
    pub(crate) on_curve: Vec<bool>,
    /// x then y of each point.
    pub(crate) base: Vec<f32>,
    pub(crate) layers: Vec<Layer>,
}

impl Points {
    /// The deltas of `region`, all 0 when it is new here.
    pub(crate) fn layer(&mut self, region: usize) -> &mut Vec<f32> {
        let at = match self.layers.iter().position(|l| l.region == region) {
            Some(at) => at,
            None => {
                self.layers.push(Layer {
                    region,
                    deltas: vec![0.0; self.base.len()],
                });
                self.layers.len().saturating_sub(1)
            }
        };
        #[expect(clippy::indexing_slicing, reason = "found or pushed above")]
        &mut self.layers[at].deltas
    }

    /// The same shape as path commands. Those depend only on which points are on the curve, never
    /// on where they are, so the base and every layer go through them alike.
    pub(crate) fn into_outline(self, advance: Varied) -> Outline {
        let mut verbs = Vec::new();
        // Each coordinate pair of the path is halfway between two of the points, or on one of them.
        let mut picks: Vec<(usize, usize)> = Vec::new();
        let mut start = 0usize;
        for &end in &self.ends {
            let next = end.saturating_add(1);
            if let Some(contour) = self.on_curve.get(start..next) {
                contour_path(contour, start, &mut verbs, &mut picks);
            }
            start = next;
        }
        let path = |points: &[f32]| -> Vec<f32> {
            let at = |i: usize, c: usize| {
                let i = crate::bytes::record(c, i, 2);
                points.get(i).copied().unwrap_or(0.0)
            };
            let mut coordinates = Vec::with_capacity(picks.len().saturating_mul(2));
            for &(a, b) in &picks {
                for c in 0..2 {
                    coordinates.push(if a == b {
                        at(a, c)
                    } else {
                        (at(a, c) + at(b, c)) / 2.0
                    });
                }
            }
            coordinates
        };
        Outline {
            base: path(&self.base),
            layers: self
                .layers
                .iter()
                .filter(|layer| layer.deltas.iter().any(|&d| d != 0.0))
                .map(|layer| Layer {
                    region: layer.region,
                    deltas: path(&layer.deltas),
                })
                .collect(),
            verbs,
            advance,
        }
    }
}

/// Adds the path of the contour whose points start at `start`: once round it, from its first point
/// on the curve, or from between the last and the first when none is.
fn contour_path(
    on_curve: &[bool],
    start: usize,
    verbs: &mut Vec<Verb>,
    picks: &mut Vec<(usize, usize)>,
) {
    let Some(last) = on_curve.len().checked_sub(1) else {
        return;
    };
    let point = |i: usize| start.saturating_add(i);
    let first = on_curve.iter().position(|&on| on);
    verbs.push(Verb::Move);
    picks.push(first.map_or((point(last), point(0)), |i| (point(i), point(i))));
    // The control point that waits for the end of its curve.
    let mut pending = if first.is_none() {
        Some(point(0))
    } else {
        None
    };
    let from = first.unwrap_or(0).saturating_add(1);
    let round = (from..on_curve.len()).chain(0..from);
    for i in round {
        let on = on_curve.get(i) == Some(&true);
        let i = point(i);
        match pending {
            Some(control) => {
                verbs.push(Verb::Quad);
                let end = if on { (i, i) } else { (control, i) };
                picks.extend([(control, control), end]);
            }
            None if on => {
                verbs.push(Verb::Line);
                picks.push((i, i));
            }
            None => {}
        }
        pending = (!on).then_some(i);
    }
    verbs.push(Verb::Close);
}
