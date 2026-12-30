#![doc = include_str!("../README.md")]
#![no_std]
#![forbid(unsafe_code)]

extern crate alloc;

mod animated;
mod bytes;
mod encoded;
mod fill;
mod font;
mod glyf;
mod gvar;
mod kern;
mod model;
mod store;

pub use animated::AnimatedFont;
pub use encoded::TextOutline;
pub use fill::Filler;
pub use font::{Axis, VariableFont};
pub use model::{Curve, Layer, TextModel, Verb};

/// The four letters that name an axis or a table, such as `*b"wght"`.
pub type Tag = [u8; 4];

/// Why a font can't be used.
#[derive(Clone, Copy, Debug, PartialEq, Eq)]
#[non_exhaustive]
pub enum FontError {
    /// The font has no table of this name. Without `glyf`, its outlines are of a kind that isn't
    /// supported.
    MissingTable(Tag),
    /// The font has no axis of this name, or it isn't one of those that were to move.
    NoSuchAxis(Tag),
    /// A glyph places one of its components by matching points, which isn't supported.
    PointMatching,
    /// Part of the font isn't what it should be.
    Malformed,
}

impl core::fmt::Display for FontError {
    fn fmt(&self, f: &mut core::fmt::Formatter<'_>) -> core::fmt::Result {
        match self {
            FontError::MissingTable(tag) => {
                write!(f, "the font has no '{}' table", tag.escape_ascii())
            }
            FontError::NoSuchAxis(tag) => write!(f, "there is no '{}' axis", tag.escape_ascii()),
            FontError::PointMatching => {
                f.write_str("a glyph places a component by matching points")
            }
            FontError::Malformed => f.write_str("the font is damaged"),
        }
    }
}

impl core::error::Error for FontError {}

/// Takes a path, one command at a time.
///
/// Whatever fills it has to use the non-zero rule: a variable font's contours overlap.
pub trait PathSink {
    /// Starts a contour.
    fn move_to(&mut self, x: f32, y: f32);
    /// A straight line from the last point.
    fn line_to(&mut self, x: f32, y: f32);
    /// A quadratic curve from the last point, with a control point and an end.
    fn quad_to(&mut self, cx: f32, cy: f32, x: f32, y: f32);
    /// Ends the contour, back where it started.
    fn close(&mut self);
}
