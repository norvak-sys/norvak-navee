//! NAVEE frame format.
//!
//! Read:   55 AA 00 <cmd> <ck> FE FD
//! Reply:  55 AA <flag> <cmd> <len> <err> <data...> <ck> FE FD
//! `len` counts the error byte and the data. `ck` is the sum of every byte
//! from 0x55 up to the last data byte, modulo 256.

use thiserror::Error;

/// The only commands this tool may send. Everything else is refused.
pub const READ_ALLOWLIST: [u8; 4] = [0x70, 0x72, 0x73, 0x74];

#[derive(Debug, Error, PartialEq, Eq)]
pub enum FrameError {
    #[error("command 0x{0:02x} is not a read command")]
    NotAllowed(u8),
    #[error("frame is too short")]
    TooShort,
    #[error("frame has no valid trailer")]
    BadTrailer,
    #[error("frame checksum does not match")]
    BadChecksum,
}

#[derive(Debug, Clone, PartialEq, Eq)]
pub struct Frame {
    pub flag: u8,
    pub cmd: u8,
    pub err: u8,
    pub data: Vec<u8>,
    pub raw: Vec<u8>,
}

impl Frame {
    /// A frame for the log only. It is never handed to the BLE transport.
    /// Replay may use it for a foreign TX record, which can name a write
    /// command; that record is reported, never sent.
    pub(crate) fn tx(cmd: u8, raw: Vec<u8>) -> Self {
        Self {
            flag: 0,
            cmd,
            err: 0,
            data: Vec::new(),
            raw,
        }
    }

    /// Parse one complete frame. The caller must pass exactly one frame.
    pub fn parse(raw: &[u8]) -> Result<Self, FrameError> {
        Self::parse_inner(raw, true)
    }

    /// Parse a frame whose payload was redacted. The checksum is not checked.
    pub fn parse_lenient(raw: &[u8]) -> Result<Self, FrameError> {
        Self::parse_inner(raw, false)
    }

    fn parse_inner(raw: &[u8], check_ck: bool) -> Result<Self, FrameError> {
        if raw.len() < 8 {
            return Err(FrameError::TooShort);
        }
        if raw[0] != 0x55 || raw[1] != 0xAA {
            return Err(FrameError::TooShort);
        }
        let len = raw[4] as usize;
        let total = 8 + len;
        if raw.len() < total {
            return Err(FrameError::TooShort);
        }
        let t1 = raw[total - 2];
        let t2 = raw[total - 1];
        if !((t1 == 0xFE && t2 == 0xFD) || (t1 == 0xAE && t2 == 0xAD)) {
            return Err(FrameError::BadTrailer);
        }
        if check_ck {
            let ck = raw[total - 3];
            if checksum(&raw[..total - 3]) != ck {
                return Err(FrameError::BadChecksum);
            }
        }
        let err = raw[5];
        let data = raw[6..total - 3].to_vec();
        Ok(Self {
            flag: raw[2],
            cmd: raw[3],
            err,
            data,
            raw: raw[..total].to_vec(),
        })
    }
}

pub fn checksum(bytes: &[u8]) -> u8 {
    bytes.iter().fold(0u8, |acc, b| acc.wrapping_add(*b))
}

/// Build a read frame. Only the four read commands are accepted.
pub fn read_frame(cmd: u8) -> Result<Vec<u8>, FrameError> {
    if !READ_ALLOWLIST.contains(&cmd) {
        return Err(FrameError::NotAllowed(cmd));
    }
    let body = [0x55, 0xAA, 0x00, cmd];
    let ck = checksum(&body);
    Ok(vec![0x55, 0xAA, 0x00, cmd, ck, 0xFE, 0xFD])
}

/// Reassembles frames from a byte stream. BLE notifications may split or join frames.
#[derive(Debug, Default)]
pub struct Assembler {
    buf: Vec<u8>,
}

impl Assembler {
    pub fn new() -> Self {
        Self { buf: Vec::new() }
    }

    pub fn push(&mut self, chunk: &[u8]) -> Vec<Frame> {
        self.buf.extend_from_slice(chunk);
        let mut out = Vec::new();
        loop {
            // Find the start marker.
            let start = self
                .buf
                .windows(2)
                .position(|w| w[0] == 0x55 && w[1] == 0xAA);
            let Some(start) = start else {
                // Keep a trailing 0x55: the next chunk may start with 0xAA.
                if self.buf.last() == Some(&0x55) {
                    self.buf.drain(..self.buf.len() - 1);
                } else {
                    self.buf.clear();
                }
                break;
            };
            if start > 0 {
                self.buf.drain(..start);
            }
            if self.buf.len() < 5 {
                break;
            }
            let len = self.buf[4] as usize;
            let total = 8 + len;
            if self.buf.len() < total {
                break;
            }
            let t1 = self.buf[total - 2];
            let t2 = self.buf[total - 1];
            let trailer_ok = (t1 == 0xFE && t2 == 0xFD) || (t1 == 0xAE && t2 == 0xAD);
            let ck_ok = checksum(&self.buf[..total - 3]) == self.buf[total - 3];
            if trailer_ok && ck_ok {
                let raw: Vec<u8> = self.buf.drain(..total).collect();
                if let Ok(f) = Frame::parse(&raw) {
                    out.push(f);
                }
            } else {
                // Bad frame: drop one byte and look for the next start marker.
                self.buf.remove(0);
            }
        }
        out
    }
}

pub fn to_hex(bytes: &[u8]) -> String {
    let mut s = String::with_capacity(bytes.len() * 2);
    for b in bytes {
        use std::fmt::Write;
        let _ = write!(s, "{:02x}", b);
    }
    s
}

pub fn from_hex(text: &str) -> Option<Vec<u8>> {
    let digits: Vec<u8> = text.bytes().filter(|b| b.is_ascii_hexdigit()).collect();
    if digits.len() < 2 || !digits.len().is_multiple_of(2) {
        return None;
    }
    let mut out = Vec::with_capacity(digits.len() / 2);
    for pair in digits.chunks(2) {
        let hi = (pair[0] as char).to_digit(16)? as u8;
        let lo = (pair[1] as char).to_digit(16)? as u8;
        out.push((hi << 4) | lo);
    }
    Some(out)
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn read_frames_have_the_documented_bytes() {
        assert_eq!(
            read_frame(0x70).unwrap(),
            vec![0x55, 0xAA, 0x00, 0x70, 0x6F, 0xFE, 0xFD]
        );
        assert_eq!(
            read_frame(0x73).unwrap(),
            vec![0x55, 0xAA, 0x00, 0x73, 0x72, 0xFE, 0xFD]
        );
        assert_eq!(
            read_frame(0x74).unwrap(),
            vec![0x55, 0xAA, 0x00, 0x74, 0x73, 0xFE, 0xFD]
        );
        assert_eq!(
            read_frame(0x72).unwrap(),
            vec![0x55, 0xAA, 0x00, 0x72, 0x71, 0xFE, 0xFD]
        );
    }

    #[test]
    fn write_commands_are_refused() {
        for cmd in [
            0x00u8, 0x30, 0x51, 0x52, 0x58, 0x5F, 0x6A, 0x6B, 0x6D, 0x6E, 0x6F, 0xA0, 0xB0, 0xFF,
        ] {
            assert_eq!(read_frame(cmd), Err(FrameError::NotAllowed(cmd)));
        }
    }

    #[test]
    fn truncated_frame_is_rejected() {
        let full = read_frame(0x70).unwrap();
        assert_eq!(Frame::parse(&full[..6]), Err(FrameError::TooShort));
        let reply = [0x55, 0xAA, 0x00, 0x73, 0x05, 0x00, 0x33];
        assert_eq!(Frame::parse(&reply), Err(FrameError::TooShort));
    }

    #[test]
    fn assembler_resyncs_after_garbage() {
        let mut a = Assembler::new();
        let raw = [0x55, 0xAA, 0x00, 0x58, 0x01, 0x00, 0x58, 0xFE, 0xFD];
        assert!(a.push(&[0x00, 0x11, 0x22, 0x33]).is_empty());
        assert!(a.push(&raw[..3]).is_empty());
        let frames = a.push(&raw[3..]);
        assert_eq!(frames.len(), 1);
        assert_eq!(frames[0].cmd, 0x58);
    }

    #[test]
    fn assembler_drops_bad_checksum() {
        let mut a = Assembler::new();
        let bad = [0x55, 0xAA, 0x00, 0x58, 0x01, 0x00, 0x59, 0xFE, 0xFD];
        assert!(a.push(&bad).is_empty());
        let mut good = [0x55, 0xAA, 0x00, 0x70, 0x02, 0x00, 0x00, 0x00, 0xFE, 0xFD].to_vec();
        good[7] = checksum(&good[..7]);
        let frames = a.push(&good);
        assert_eq!(frames.len(), 1);
        assert_eq!(frames[0].cmd, 0x70);
    }

    #[test]
    fn assembler_survives_random_input() {
        let mut a = Assembler::new();
        let mut x = 0x1234_5678u32;
        for _ in 0..4000 {
            x = x.wrapping_mul(1_103_515_245).wrapping_add(12_345);
            let len = (x as usize % 7) + 1;
            let chunk: Vec<u8> = (0..len).map(|i| ((x >> (i * 4)) & 0xFF) as u8).collect();
            let _ = a.push(&chunk);
        }
    }

    #[test]
    fn assembler_handles_split_frames() {
        let raw = [0x55, 0xAA, 0x00, 0x58, 0x01, 0x00, 0x58, 0xFE, 0xFD];
        let mut a = Assembler::new();
        assert!(a.push(&raw[..4]).is_empty());
        let frames = a.push(&raw[4..]);
        assert_eq!(frames.len(), 1);
        assert_eq!(frames[0].cmd, 0x58);
        assert_eq!(frames[0].err, 0);
    }

    #[test]
    fn hex_round_trip() {
        let bytes = [0x55, 0xAA, 0x00, 0x70];
        assert_eq!(from_hex(&to_hex(&bytes)).unwrap(), bytes);
        assert_eq!(from_hex("55 aa 00 70").unwrap(), bytes);
    }
}
