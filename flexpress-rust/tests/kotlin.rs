//! Outlines that `flexpress-core` worked out, by its `RustFixturesTest`.
#![allow(clippy::arithmetic_side_effects, reason = "a test may panic")]

mod common;

use common::{Coordinates, font};
use flexpress::{AnimatedFont, Tag, TextModel, TextOutline, VariableFont, Verb};
use serde_json::Value;

/// In font units.
const TOLERANCE: f32 = 0.02;

fn fixture(name: &str) -> Value {
    let fixtures = concat!(env!("CARGO_MANIFEST_DIR"), "/tests/fixtures");
    let json = std::fs::read_to_string(format!("{fixtures}/{name}.json")).unwrap();
    serde_json::from_str(&json).unwrap()
}

fn axes(value: &Value) -> Vec<(Tag, f32)> {
    let axes = value.as_object().unwrap().iter();
    axes.map(|(tag, v)| {
        (
            tag.as_bytes().try_into().unwrap(),
            v.as_f64().unwrap() as f32,
        )
    })
    .collect()
}

fn assert_same(drawn: &Coordinates, frame: &Value) {
    let wanted = frame["coordinates"].as_array().unwrap();
    let drawn: Vec<f32> = drawn.points.iter().flat_map(|&(x, y)| [x, -y]).collect();
    assert_eq!(drawn.len(), wanted.len());
    for (i, (drawn, wanted)) in drawn.iter().zip(wanted).enumerate() {
        let wanted = wanted.as_f64().unwrap() as f32;
        let at = &frame["axes"];
        assert!(
            (drawn - wanted).abs() < TOLERANCE,
            "{i} at {at}: {drawn}, not {wanted}"
        );
    }
}

/// Works the coordinates out from the numbers alone, as a document would.
fn assert_model(model: &TextModel, frame: &Value) {
    let values = axes(&frame["axes"]);
    let mut coordinates = model.base.clone();
    for layer in &model.layers {
        let curves = model.regions[layer.region]
            .iter()
            .map(|&c| &model.curves[c]);
        let weight: f32 = curves
            .map(|curve| {
                let tag = model.axes[curve.axis];
                curve.at(values.iter().find(|(t, _)| *t == tag).unwrap().1)
            })
            .product();
        assert_eq!(layer.deltas.len(), coordinates.len());
        for (coordinate, delta) in coordinates.iter_mut().zip(&layer.deltas) {
            *coordinate += weight * delta;
        }
    }
    let points: usize = model
        .verbs
        .iter()
        .map(|verb| match verb {
            Verb::Move | Verb::Line => 1,
            Verb::Quad => 2,
            Verb::Close => 0,
        })
        .sum();
    assert_eq!(coordinates.len(), points * 2);
    let points = coordinates.chunks(2).map(|p| (p[0], -p[1])).collect();
    let verbs = String::new();
    assert_same(&Coordinates { verbs, points }, frame);
}

/// The encoded text draws what it does in Kotlin.
fn check_encoded(name: &str) {
    let fixture = fixture(name);
    let mut text = TextOutline::decode(fixture["encoded"].as_str().unwrap()).unwrap();
    // As many pixels as font units.
    let bytes = font(fixture["font"].as_str().unwrap());
    let units = f32::from(VariableFont::parse(&bytes).unwrap().units_per_em());
    let width = fixture["width"].as_f64().unwrap() as f32;
    assert!((text.max_advance(units) - width).abs() < TOLERANCE);
    for frame in fixture["frames"].as_array().unwrap() {
        for (tag, value) in axes(&frame["axes"]) {
            assert!(text.set(tag, value));
        }
        let mut drawn = Coordinates::default();
        text.draw(units, 0.0, 0.0, &mut drawn);
        assert_same(&drawn, frame);
        assert_model(&text.model(), frame);
    }
}

/// The font draws what it does in Kotlin, kerning and all.
fn check_font(name: &str) {
    let fixture = fixture(name);
    let bytes = font(fixture["font"].as_str().unwrap());
    let text = fixture["text"].as_str().unwrap();
    let font = VariableFont::parse(&bytes).unwrap();
    let units = f32::from(font.units_per_em());
    let frames = fixture["frames"].as_array().unwrap();
    let animated: Vec<Tag> = axes(&frames[0]["axes"]).iter().map(|a| a.0).collect();
    let mut font = AnimatedFont::new(font, &animated, &axes(&fixture["location"])).unwrap();
    let width = fixture["width"].as_f64().unwrap() as f32;
    assert!((font.max_advance(text, units).unwrap() - width).abs() < TOLERANCE);
    // Another text first, whose regions the model has to leave out.
    font.prepare("Q%&@").unwrap();
    let model = font.model(text).unwrap();
    assert!((model.width - width).abs() < TOLERANCE);
    for frame in frames {
        assert_model(&model, frame);
        for (tag, value) in axes(&frame["axes"]) {
            font.set(tag, value).unwrap();
        }
        let mut drawn = Coordinates::default();
        font.draw(text, units, 0.0, 0.0, &mut drawn).unwrap();
        assert_same(&drawn, frame);
    }
}

#[test]
fn one_axis_encoded() {
    check_encoded("one-axis");
}

#[test]
fn one_axis_from_the_font() {
    check_font("one-axis");
}

#[test]
fn one_axis_with_overlapping_regions_encoded() {
    check_encoded("one-axis-overlapping");
}

#[test]
fn one_axis_with_overlapping_regions_from_the_font() {
    check_font("one-axis-overlapping");
}

#[test]
fn three_axes_encoded() {
    check_encoded("three-axes");
}

#[test]
fn three_axes_from_the_font() {
    check_font("three-axes");
}

#[test]
fn a_ligature_encoded() {
    check_encoded("ligature");
}

#[test]
fn right_to_left_with_a_mark_encoded() {
    check_encoded("right-to-left");
}

#[test]
fn a_cut_short_outline_is_refused() {
    let fixture = fixture("three-axes");
    let encoded: Vec<char> = fixture["encoded"].as_str().unwrap().chars().collect();
    for length in 0..encoded.len() {
        let short: String = encoded[..length].iter().collect();
        assert!(TextOutline::decode(&short).is_none(), "{length} characters");
    }
}
