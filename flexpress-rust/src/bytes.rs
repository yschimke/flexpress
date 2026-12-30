//! Bounds-checked big-endian reads over a font file.

/// Part of a font file. A read past its end is `None`, never a panic.
#[derive(Clone, Copy, Debug)]
pub(crate) struct Bytes<'a>(pub(crate) &'a [u8]);

/// The offset of record `index` in an array of `size`-byte records that starts at `base`.
pub(crate) fn record(base: usize, index: usize, size: usize) -> usize {
    index.saturating_mul(size).saturating_add(base)
}

impl<'a> Bytes<'a> {
    /// What follows `offset`.
    pub(crate) fn at(self, offset: usize) -> Option<Self> {
        self.0.get(offset..).map(Bytes)
    }

    /// What follows the 32-bit `offset`.
    pub(crate) fn at32(self, offset: u32) -> Option<Self> {
        self.at(usize::try_from(offset).ok()?)
    }

    fn array<const N: usize>(self, p: usize) -> Option<[u8; N]> {
        self.0.get(p..)?.first_chunk::<N>().copied()
    }

    pub(crate) fn u8(self, p: usize) -> Option<u8> {
        self.0.get(p).copied()
    }

    pub(crate) fn u16(self, p: usize) -> Option<u16> {
        self.array(p).map(u16::from_be_bytes)
    }

    /// The 16-bit count, index or offset at `p`.
    pub(crate) fn size(self, p: usize) -> Option<usize> {
        self.u16(p).map(usize::from)
    }

    pub(crate) fn i16(self, p: usize) -> Option<i16> {
        self.array(p).map(i16::from_be_bytes)
    }

    pub(crate) fn u32(self, p: usize) -> Option<u32> {
        self.array(p).map(u32::from_be_bytes)
    }

    pub(crate) fn tag(self, p: usize) -> Option<[u8; 4]> {
        self.array(p)
    }

    /// The 16.16 number at `p`.
    pub(crate) fn fixed(self, p: usize) -> Option<f32> {
        self.array(p)
            .map(|b| i32::from_be_bytes(b) as f32 / 65536.0)
    }
}

pub(crate) fn from_f2dot14(raw: i16) -> f32 {
    f32::from(raw) / 16384.0
}

/// Reads a font's packed data in order.
pub(crate) struct Cursor<'a> {
    data: Bytes<'a>,
    p: usize,
}

impl<'a> Cursor<'a> {
    pub(crate) fn new(data: Bytes<'a>) -> Self {
        Cursor { data, p: 0 }
    }

    /// What has not been read yet.
    pub(crate) fn rest(&self) -> Option<Bytes<'a>> {
        self.data.at(self.p)
    }

    pub(crate) fn skip(&mut self, n: usize) {
        self.p = self.p.saturating_add(n);
    }

    fn array<const N: usize>(&mut self) -> Option<[u8; N]> {
        let read = self.data.array(self.p)?;
        self.skip(N);
        Some(read)
    }

    pub(crate) fn u8(&mut self) -> Option<u8> {
        self.array().map(u8::from_be_bytes)
    }

    pub(crate) fn i8(&mut self) -> Option<i8> {
        self.array().map(i8::from_be_bytes)
    }

    pub(crate) fn u16(&mut self) -> Option<u16> {
        self.array().map(u16::from_be_bytes)
    }

    pub(crate) fn i16(&mut self) -> Option<i16> {
        self.array().map(i16::from_be_bytes)
    }

    pub(crate) fn i32(&mut self) -> Option<i32> {
        self.array().map(i32::from_be_bytes)
    }

    pub(crate) fn f2dot14(&mut self) -> Option<f32> {
        self.i16().map(from_f2dot14)
    }
}
