//! What a frame allocates: nothing, once the glyphs are prepared.
//!
//! Alone in its file, since it counts the whole process.
#![allow(
    unsafe_code,
    clippy::arithmetic_side_effects,
    reason = "counting allocations takes an allocator"
)]

mod common;

use common::font;
use flexpress::{AnimatedFont, Filler, VariableFont};
use std::alloc::{GlobalAlloc, Layout, System};
use std::cell::Cell;

struct Counting;

thread_local! {
    static ALLOCATIONS: Cell<usize> = const { Cell::new(0) };
}

// SAFETY: it passes everything on to the system's allocator.
unsafe impl GlobalAlloc for Counting {
    unsafe fn alloc(&self, layout: Layout) -> *mut u8 {
        ALLOCATIONS.with(|count| count.set(count.get() + 1));
        // SAFETY: as the caller promises.
        unsafe { System.alloc(layout) }
    }

    unsafe fn dealloc(&self, pointer: *mut u8, layout: Layout) {
        // SAFETY: as the caller promises.
        unsafe { System.dealloc(pointer, layout) }
    }
}

#[global_allocator]
static ALLOCATOR: Counting = Counting;

#[test]
fn a_frame_of_prepared_text_allocates_nothing() {
    let bytes = font("roboto_flex");
    let font = VariableFont::parse(&bytes).unwrap();
    // Every pair here is kerned, by amounts that vary with the weight.
    let text = "AVATAR To. Yes, We 0123";
    let mut font = AnimatedFont::new(font, &[*b"wght"], &[(*b"wdth", 80.0)]).unwrap();
    font.prepare(text).unwrap();
    let mut filler = Filler::new();
    let mut frame = |weight| {
        font.set(*b"wght", weight).unwrap();
        font.draw(text, 48.0, 0.0, 48.0, &mut filler).unwrap();
        filler.fill(0..100, |_, _| {});
    };
    // The filler grows to the size of its largest path first.
    for weight in 100u16..=1000 {
        frame(f32::from(weight));
    }
    let before = ALLOCATIONS.with(Cell::get);
    for weight in 100u16..=1000 {
        frame(f32::from(weight));
    }
    assert_eq!(ALLOCATIONS.with(Cell::get) - before, 0);
}
