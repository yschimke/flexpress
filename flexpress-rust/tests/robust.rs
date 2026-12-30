//! Damaged fonts and texts give an error or an odd shape, never a panic.
#![allow(clippy::arithmetic_side_effects, reason = "a test may panic")]

mod common;

use common::{Coordinates, font};
use flexpress::{AnimatedFont, TextOutline, VariableFont};

/// A small random number generator, the same on each run.
struct Random(u32);

impl Random {
    fn below(&mut self, limit: usize) -> usize {
        self.0 ^= self.0 << 13;
        self.0 ^= self.0 >> 17;
        self.0 ^= self.0 << 5;
        self.0 as usize % limit
    }
}

fn draw(bytes: &[u8]) {
    let Ok(font) = VariableFont::parse(bytes) else {
        return;
    };
    let tags: Vec<_> = font.axes().iter().map(|axis| axis.tag).collect();
    let Ok(mut font) = AnimatedFont::new(font, &tags, &[]) else {
        return;
    };
    for tag in &tags {
        font.set(*tag, 300.0).unwrap();
    }
    for c in ["A", "V", "é", "g", "8"] {
        let _ = font.draw(c, 40.0, 0.0, 40.0, &mut Coordinates::default());
    }
}

#[test]
fn a_font_with_any_byte_changed() {
    let mut random = Random(2_463_534_242);
    for name in ["noto_sans", "google_sans_flex_wght_rond"] {
        let good = font(name);
        for round in 0..1500 {
            let mut bytes = good.clone();
            // Half of the rounds go for the tables' headers, where more depends on each byte.
            for _ in 0..8 {
                let limit = if round % 2 == 0 { 4096 } else { bytes.len() };
                let at = random.below(limit);
                bytes[at] = random.below(256) as u8;
            }
            draw(&bytes);
        }
    }
}

#[test]
fn a_font_cut_short() {
    let good = font("inter");
    for length in (0..good.len()).step_by(97) {
        draw(&good[..length]);
    }
}

#[test]
fn an_encoded_text_with_characters_changed() {
    let json = include_str!("fixtures/three-axes.json");
    let fixture: serde_json::Value = serde_json::from_str(json).unwrap();
    let good: Vec<char> = fixture["encoded"].as_str().unwrap().chars().collect();
    let mut random = Random(88_675_123);
    for _ in 0..3000 {
        let mut encoded = good.clone();
        let at = random.below(encoded.len());
        encoded[at] = char::from_u32(0x20 + random.below(0x300) as u32).unwrap();
        if let Some(mut text) = TextOutline::decode(&encoded.iter().collect::<String>()) {
            text.set(*b"wght", 700.0);
            text.draw(40.0, 0.0, 40.0, &mut Coordinates::default());
        }
    }
}
