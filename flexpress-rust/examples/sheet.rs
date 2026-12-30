//! Draws a word at several weights and widths as an 800x480 panel would show it, with no
//! antialiasing, and times it: `cargo run --release --example sheet -- out.pbm`.

#![allow(clippy::arithmetic_side_effects, clippy::indexing_slicing)]

use flexpress::{AnimatedFont, Filler, FontError, VariableFont};
use std::time::Instant;

const WIDTH: usize = 800;
const HEIGHT: usize = 480;

fn main() -> Result<(), Box<dyn std::error::Error>> {
    let out = std::env::args().nth(1).ok_or("the file to write")?;
    let fonts = concat!(env!("CARGO_MANIFEST_DIR"), "/../fonts/res/raw");
    let bytes = std::fs::read(format!("{fonts}/roboto_flex.ttf"))?;
    let font = VariableFont::parse(&bytes)?;
    let mut font = AnimatedFont::new(font, &[*b"wght", *b"wdth"], &[])?;
    let started = Instant::now();
    font.prepare("Living room 21:45")?;
    println!("prepared in {:?}", started.elapsed());

    let mut filler = Filler::new();
    let mut pixels = vec![false; WIDTH * HEIGHT];
    let rows = 7u8;
    for row in 0..rows {
        let t = f32::from(row) / f32::from(rows - 1);
        font.set(*b"wght", 100.0 + 900.0 * t)?;
        font.set(*b"wdth", 60.0 + 65.0 * t)?;
        let y = 60.0 + 65.0 * f32::from(row);
        font.draw("Living room 21:45", 56.0, 16.0, y, &mut filler)?;
        filler.fill(0..HEIGHT as i32, |y, xs| {
            let xs = xs.start.max(0) as usize..(xs.end.max(0) as usize).min(WIDTH);
            if !xs.is_empty() {
                pixels[y as usize * WIDTH..][xs].fill(true);
            }
        });
    }

    let mut frame = |frames: u16| -> Result<(), FontError> {
        for i in 0..frames {
            font.set(*b"wght", 100.0 + f32::from(i % 900))?;
            font.draw("21:45", 96.0, 0.0, 96.0, &mut filler)?;
            filler.fill(0..HEIGHT as i32, |y, xs| {
                std::hint::black_box((y, xs));
            });
        }
        Ok(())
    };
    let started = Instant::now();
    frame(2000)?;
    println!(
        "a frame of a 96-pixel clock takes {:?}",
        started.elapsed() / 2000
    );

    let mut image = format!("P1\n{WIDTH} {HEIGHT}\n");
    for row in pixels.chunks(WIDTH) {
        image.extend(row.iter().map(|&ink| if ink { '1' } else { '0' }));
        image.push('\n');
    }
    std::fs::write(out, image)?;
    Ok(())
}
