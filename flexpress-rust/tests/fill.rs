//! Filled pixels.
#![allow(clippy::arithmetic_side_effects, reason = "a test may panic")]

mod common;

use common::font;
use flexpress::{AnimatedFont, Filler, PathSink, VariableFont};
use std::ops::Range;

fn square(filler: &mut Filler, x: Range<f32>, y: Range<f32>, clockwise: bool) {
    let (a, b) = if clockwise {
        (x.end, x.start)
    } else {
        (x.start, x.end)
    };
    filler.move_to(a, y.start);
    filler.line_to(b, y.start);
    filler.line_to(b, y.end);
    filler.line_to(a, y.end);
    filler.close();
}

fn runs(filler: &mut Filler) -> Vec<(i32, Range<i32>)> {
    let mut runs = Vec::new();
    assert!(filler.fill(0..100, |y, xs| runs.push((y, xs))));
    runs
}

#[test]
fn a_pixel_is_in_when_its_centre_is() {
    let mut filler = Filler::new();
    square(&mut filler, 1.4..3.6, 2.6..4.6, false);
    assert_eq!(runs(&mut filler), [(3, 1..4), (4, 1..4)]);
}

#[test]
fn shapes_side_by_side_share_no_pixel() {
    let mut filler = Filler::new();
    square(&mut filler, 0.0..2.5, 0.0..1.0, false);
    assert_eq!(runs(&mut filler), [(0, 0..2)]);
    square(&mut filler, 2.5..5.0, 0.0..1.0, false);
    assert_eq!(runs(&mut filler), [(0, 2..5)]);
}

#[test]
fn overlapping_contours_are_one_shape() {
    let mut filler = Filler::new();
    square(&mut filler, 0.0..6.0, 0.0..1.0, false);
    square(&mut filler, 3.0..9.0, 0.0..1.0, false);
    assert_eq!(runs(&mut filler), [(0, 0..9)]);
}

#[test]
fn a_contour_the_other_way_round_is_a_hole() {
    let mut filler = Filler::new();
    square(&mut filler, 0.0..9.0, 0.0..1.0, false);
    square(&mut filler, 3.0..6.0, 0.0..1.0, true);
    assert_eq!(runs(&mut filler), [(0, 0..3), (0, 6..9)]);
}

#[test]
fn rows_off_the_screen_are_left_out() {
    let mut filler = Filler::new();
    square(&mut filler, 0.0..1.0, -1e9..1e9, false);
    let mut rows = Vec::new();
    filler.fill(5..8, |y, _| rows.push(y));
    assert_eq!(rows, [5, 6, 7]);
    assert!(runs(&mut filler).is_empty(), "the path is forgotten");
}

#[test]
fn more_weight_is_more_ink() {
    let bytes = font("roboto_flex");
    let font = VariableFont::parse(&bytes).unwrap();
    let mut font = AnimatedFont::new(font, &[*b"wght"], &[]).unwrap();
    let mut filler = Filler::new();
    let mut ink = |weight| {
        font.set(*b"wght", weight).unwrap();
        font.draw("Hello", 60.0, 0.0, 60.0, &mut filler).unwrap();
        runs(&mut filler)
            .iter()
            .map(|(_, xs)| xs.len())
            .sum::<usize>()
    };
    let [thin, regular, black] = [100.0, 400.0, 1000.0].map(&mut ink);
    assert!(
        thin * 3 < regular * 2 && regular * 3 < black * 2,
        "{thin} {regular} {black}"
    );
}
