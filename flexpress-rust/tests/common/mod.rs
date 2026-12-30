//! What the tests share.
#![allow(dead_code, reason = "not every test uses all of it")]

use flexpress::PathSink;

/// A path, as it was drawn.
#[derive(Default, Debug)]
pub(crate) struct Coordinates {
    pub(crate) verbs: String,
    pub(crate) points: Vec<(f32, f32)>,
}

impl PathSink for Coordinates {
    fn move_to(&mut self, x: f32, y: f32) {
        self.verbs.push('M');
        self.points.push((x, y));
    }

    fn line_to(&mut self, x: f32, y: f32) {
        self.verbs.push('L');
        self.points.push((x, y));
    }

    fn quad_to(&mut self, cx: f32, cy: f32, x: f32, y: f32) {
        self.verbs.push('Q');
        self.points.extend([(cx, cy), (x, y)]);
    }

    fn close(&mut self) {
        self.verbs.push('Z');
    }
}

/// The bytes of one of the repository's test fonts.
pub(crate) fn font(name: &str) -> Vec<u8> {
    let fonts = concat!(env!("CARGO_MANIFEST_DIR"), "/../fonts/res/raw");
    std::fs::read(format!("{fonts}/{name}.ttf")).unwrap()
}
