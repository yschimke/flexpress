//! The outlines and advances that `fontTools` gives for the same fonts, which the Kotlin reader is
//! checked against too.
#![allow(clippy::arithmetic_side_effects, reason = "a test may panic")]

mod common;

use common::{Coordinates, font};
use flexpress::{AnimatedFont, PathSink, VariableFont};
use serde_json::Value;
use std::io::Read;

/// In font units. The recorded coordinates are rounded to 3 or 4 decimal places.
const TOLERANCE: f32 = 0.01;

fn golden(name: &str) -> Value {
    let path = format!(
        "{}/../flexpress-core/src/test/resources/{name}_golden.json.gz",
        env!("CARGO_MANIFEST_DIR")
    );
    let mut json = String::new();
    flate2::read::GzDecoder::new(std::fs::File::open(path).unwrap())
        .read_to_string(&mut json)
        .unwrap();
    serde_json::from_str(&json).unwrap()
}

fn number(value: &Value) -> f32 {
    value.as_f64().unwrap() as f32
}

/// The path of recorded TrueType points, by the same rules as TrueType's: a point between two that
/// are off the curve is halfway.
fn path(contours: &Value) -> Coordinates {
    let mut path = Coordinates::default();
    for contour in contours.as_array().unwrap() {
        let points: Vec<(f32, f32, bool)> = contour
            .as_array()
            .unwrap()
            .iter()
            .map(|p| (number(&p[0]), number(&p[1]), p[2].as_bool().unwrap()))
            .collect();
        let half =
            |a: (f32, f32, bool), b: (f32, f32, bool)| ((a.0 + b.0) / 2.0, (a.1 + b.1) / 2.0);
        let n = points.len();
        let first = points.iter().position(|p| p.2);
        let from = first.unwrap_or(0);
        let start = match first {
            Some(i) => (points[i].0, points[i].1),
            None => half(points[n - 1], points[0]),
        };
        path.move_to(start.0, start.1);
        let mut control = first.is_none().then(|| points[0]);
        for k in 1..=n {
            let p = points[(from + k) % n];
            match control {
                Some(c) => {
                    let end = if p.2 { (p.0, p.1) } else { half(c, p) };
                    path.quad_to(c.0, c.1, end.0, end.1);
                }
                None if p.2 => path.line_to(p.0, p.1),
                None => {}
            }
            control = (!p.2).then_some(p);
        }
        path.close();
    }
    path
}

/// Every glyph of the recorded text at the font's defaults, at each axis' lowest and highest, and
/// at three random places. The axes in `animated` move there and the others are fixed there.
fn check(name: &str, animated: impl Fn(&VariableFont) -> Vec<[u8; 4]>) {
    let bytes = font(name);
    let font = VariableFont::parse(&bytes).unwrap();
    let units = f32::from(font.units_per_em());
    let animated = animated(&font);
    let mut points = 0;
    for case in golden(name)["cases"].as_array().unwrap() {
        let location: Vec<([u8; 4], f32)> = case["location"]
            .as_object()
            .unwrap()
            .iter()
            .map(|(tag, value)| (tag.as_bytes().try_into().unwrap(), number(value)))
            .collect();
        let fixed: Vec<_> = location
            .iter()
            .copied()
            .filter(|(tag, _)| !animated.contains(tag))
            .collect();
        let mut font = AnimatedFont::new(font.clone(), &animated, &fixed).unwrap();
        for (tag, value) in &location {
            if animated.contains(tag) {
                font.set(*tag, *value).unwrap();
            }
        }
        for (text, glyph) in case["glyphs"].as_object().unwrap() {
            let c = text.chars().next().unwrap();
            let at = format!("{text:?} of {name} at {location:?}");
            let id = font.font().glyph_id(c).unwrap_or(0);
            assert_eq!(u64::from(id), glyph["glyph"].as_u64().unwrap(), "{at}");
            let mut drawn = Coordinates::default();
            // One pixel to a font unit, and y goes down.
            let advance = font.draw(text, units, 0.0, 0.0, &mut drawn).unwrap();
            assert!(
                (advance - number(&glyph["advance"])).abs() < TOLERANCE,
                "{at}"
            );
            assert!(
                (advance - font.advance(text, units).unwrap()).abs() < 1e-3,
                "{at}"
            );
            let widest = font.max_advance(text, units).unwrap();
            assert!(
                advance <= widest + TOLERANCE,
                "{at}: {advance} is over {widest}"
            );
            let wanted = path(&glyph["contours"]);
            assert_eq!(drawn.verbs, wanted.verbs, "{at}");
            for (drawn, wanted) in drawn.points.iter().zip(&wanted.points) {
                let off = (drawn.0 - wanted.0).abs().max((-drawn.1 - wanted.1).abs());
                assert!(off < TOLERANCE, "{at}: {drawn:?}, not {wanted:?}");
                points += 1;
            }
        }
    }
    assert!(points > 1_000, "only {points} points");
}

macro_rules! fonts {
    ($($name:ident)*) => {
        $(mod $name {
            #[test]
            fn all_axes_moving() {
                super::check(stringify!($name), |font| font.axes().iter().map(|a| a.tag).collect());
            }

            #[test]
            fn one_axis_moving() {
                super::check(stringify!($name), |font| vec![font.axes()[0].tag]);
            }

            #[test]
            fn no_axis_moving() {
                super::check(stringify!($name), |_| Vec::new());
            }
        })*
    };
}

fonts!(google_sans_flex_wght_rond roboto_flex recursive fraunces noto_sans inter);
