//! Fills a path on a screen that has no antialiasing.

use crate::PathSink;
use alloc::vec::Vec;
use core::ops::Range;

/// Turns a path into runs of pixels, by the non-zero rule. A pixel is in if its centre is, so edges
/// are hard, which suits a panel that can't blend.
///
/// Draw into it, then call [`fill`](Self::fill). It keeps its memory from one path to the next, and
/// a path that memory runs out for isn't drawn.
///
/// ```no_run
/// # fn draw(mut text: flexpress::TextOutline, mut set_pixels: impl FnMut(i32, core::ops::Range<i32>)) {
/// let mut filler = flexpress::Filler::new();
/// text.draw(48.0, 10.0, 60.0, &mut filler);
/// filler.fill(0..480, |y, xs| set_pixels(y, xs));
/// # }
/// ```
#[derive(Clone, Debug, Default)]
pub struct Filler {
    edges: Vec<Edge>,
    active: Vec<Edge>,
    start: (f32, f32),
    last: (f32, f32),
    out_of_memory: bool,
}

#[derive(Clone, Copy, Debug)]
struct Edge {
    /// The rows whose centres it crosses.
    first: i32,
    end: i32,
    /// Where it crosses the centre of `first`, and how much further along it is each row.
    x: f32,
    slope: f32,
    down: bool,
}

/// How far a line may be from the curve it stands for, in pixels.
const TOLERANCE: f32 = 0.1;

/// The most lines that a curve becomes.
const MAX_LINES: u8 = 64;

impl Filler {
    /// A filler with no path. It takes memory once a path is drawn into it.
    pub fn new() -> Self {
        Filler::default()
    }

    /// Calls `span` with each run of pixels that the path covers in `rows`, from the top down and
    /// from the left, and forgets the path. Returns whether there was the memory for all of it;
    /// if not, nothing is drawn.
    ///
    /// The runs aren't clipped to the sides of the screen.
    pub fn fill(&mut self, rows: Range<i32>, mut span: impl FnMut(i32, Range<i32>)) -> bool {
        self.close();
        self.start = (0.0, 0.0);
        self.last = (0.0, 0.0);
        self.active.clear();
        let fits = !self.out_of_memory && self.active.try_reserve(self.edges.len()).is_ok();
        self.out_of_memory = false;
        if fits {
            self.edges.sort_unstable_by_key(|edge| edge.first);
            self.scan(&rows, &mut span);
        }
        self.edges.clear();
        fits
    }

    fn scan(&mut self, rows: &Range<i32>, span: &mut impl FnMut(i32, Range<i32>)) {
        let bottom = self.edges.iter().map(|edge| edge.end).max();
        let top = self.edges.first().map(|edge| edge.first);
        let (Some(top), Some(bottom)) = (top, bottom) else {
            return;
        };
        let mut waiting = self.edges.iter().peekable();
        for y in top.max(rows.start)..bottom.min(rows.end) {
            self.active.retain(|edge| edge.end > y);
            while let Some(edge) = waiting.next_if(|edge| edge.first <= y) {
                if edge.end > y {
                    self.active.push(*edge);
                }
            }
            let x = |edge: &Edge| edge.x + edge.slope * y.saturating_sub(edge.first) as f32;
            // They are nearly in order already, from the row before.
            for i in 1..self.active.len() {
                let mut i = i;
                while let Some([left, right]) = i
                    .checked_sub(1)
                    .and_then(|l| self.active.get_mut(l..=i)?.first_chunk_mut())
                {
                    if x(left) <= x(right) {
                        break;
                    }
                    core::mem::swap(left, right);
                    i = i.saturating_sub(1);
                }
            }
            let mut winding = 0i32;
            let mut from = 0;
            for edge in &self.active {
                let before = winding;
                winding = winding.saturating_add(if edge.down { 1 } else { -1 });
                let at = first_centre(x(edge));
                if before == 0 {
                    from = at;
                } else if winding == 0 && from < at {
                    span(y, from..at);
                }
            }
        }
    }

    fn edge(&mut self, a: (f32, f32), b: (f32, f32)) {
        let down = a.1 < b.1;
        let (top, bottom) = if down { (a, b) } else { (b, a) };
        let (first, end) = (first_centre(top.1), first_centre(bottom.1));
        if first >= end {
            return;
        }
        if self.edges.try_reserve(1).is_err() {
            self.out_of_memory = true;
            return;
        }
        let slope = (bottom.0 - top.0) / (bottom.1 - top.1);
        self.edges.push(Edge {
            first,
            end,
            x: top.0 + (first as f32 + 0.5 - top.1) * slope,
            slope,
            down,
        });
    }
}

/// The first pixel whose centre is at `v` or after it.
fn first_centre(v: f32) -> i32 {
    let v = v - 0.5;
    let whole = v as i32;
    if (whole as f32) < v {
        whole.saturating_add(1)
    } else {
        whole
    }
}

impl PathSink for Filler {
    fn move_to(&mut self, x: f32, y: f32) {
        self.close();
        self.start = (x, y);
        self.last = (x, y);
    }

    fn line_to(&mut self, x: f32, y: f32) {
        self.edge(self.last, (x, y));
        self.last = (x, y);
    }

    fn quad_to(&mut self, cx: f32, cy: f32, x: f32, y: f32) {
        let (x0, y0) = self.last;
        // A curve cut into n equal parts is at most this over 4n² from its lines.
        let (bend_x, bend_y) = (x0 - 2.0 * cx + x, y0 - 2.0 * cy + y);
        let bend = bend_x * bend_x + bend_y * bend_y;
        let close_enough = |lines: &u8| {
            let n = f32::from(*lines);
            let reach = 4.0 * TOLERANCE * n * n;
            reach * reach >= bend
        };
        let lines = (1..MAX_LINES).find(close_enough).unwrap_or(MAX_LINES);
        for i in 1..lines {
            let t = f32::from(i) / f32::from(lines);
            let s = 1.0 - t;
            let at = |a: f32, c: f32, b: f32| s * s * a + 2.0 * s * t * c + t * t * b;
            self.line_to(at(x0, cx, x), at(y0, cy, y));
        }
        self.line_to(x, y);
    }

    fn close(&mut self) {
        self.edge(self.last, self.start);
        self.last = self.start;
    }
}
