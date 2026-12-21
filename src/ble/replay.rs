//! Offline replay: a saved session JSON or a text file with hex frames.

use std::path::Path;

use anyhow::{Context, Result};

use crate::proto::frame::{from_hex, Assembler, Frame};
use crate::session::{Dir, RecordedFrame};

pub fn load(path: &Path) -> Result<Vec<RecordedFrame>> {
    let text =
        std::fs::read_to_string(path).with_context(|| format!("cannot read {}", path.display()))?;

    if let Ok(value) = serde_json::from_str::<serde_json::Value>(&text) {
        if let Some(arr) = value.get("frames").and_then(|f| f.as_array()) {
            let mut out = Vec::new();
            for (i, item) in arr.iter().enumerate() {
                let hex = item.get("hex").and_then(|h| h.as_str()).unwrap_or("");
                let t_ms = item
                    .get("t_ms")
                    .and_then(|t| t.as_u64())
                    .unwrap_or(i as u64 * 100);
                let redacted = item
                    .get("redacted")
                    .and_then(|r| r.as_bool())
                    .unwrap_or(false);
                let dir = match item.get("dir").and_then(|d| d.as_str()).unwrap_or("rx") {
                    "tx" => Dir::Tx,
                    _ => Dir::Rx,
                };
                let Some(bytes) = from_hex(hex) else { continue };
                let frame = if dir == Dir::Tx {
                    tx_frame(&bytes)
                } else if redacted && bytes.get(3) == Some(&0x74) {
                    // Only the redacted 0x74 frame may skip the checksum.
                    Frame::parse_lenient(&bytes).ok()
                } else {
                    Frame::parse(&bytes).ok()
                };
                if let Some(frame) = frame {
                    out.push(RecordedFrame { t_ms, dir, frame });
                }
            }
            if !out.is_empty() {
                return Ok(out);
            }
        }
    }

    let mut out = Vec::new();
    let mut asm = Assembler::new();
    let mut t_ms = 0u64;
    for line in text.lines() {
        let line = line.trim();
        if line.is_empty() || line.starts_with('#') {
            continue;
        }
        let (dir, rest) = if let Some(r) = line.strip_prefix("TX") {
            (Dir::Tx, r)
        } else if let Some(r) = line.strip_prefix("RX") {
            (Dir::Rx, r)
        } else {
            (Dir::Rx, line)
        };
        let Some(bytes) = from_hex(rest) else {
            continue;
        };
        if dir == Dir::Tx {
            if let Some(f) = tx_frame(&bytes) {
                out.push(RecordedFrame {
                    t_ms,
                    dir,
                    frame: f,
                });
                t_ms += 100;
            }
        } else {
            for f in asm.push(&bytes) {
                out.push(RecordedFrame {
                    t_ms,
                    dir,
                    frame: f,
                });
                t_ms += 100;
            }
        }
    }
    Ok(out)
}

fn tx_frame(bytes: &[u8]) -> Option<Frame> {
    if bytes.len() == 7 && bytes[0] == 0x55 && bytes[1] == 0xAA {
        Some(Frame::tx(bytes[3], bytes.to_vec()))
    } else {
        None
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn lenient_parse_is_only_for_074() {
        let path =
            std::env::temp_dir().join(format!("ferrum-navee-replay-{}.json", std::process::id()));
        let json = r#"{"frames":[
            {"t_ms":1,"dir":"rx","hex":"55aa0058010059fefd","redacted":true},
            {"t_ms":2,"dir":"rx","hex":"55aa0074110054323532394142434445313233343500f8fefd","redacted":true}
        ]}"#;
        std::fs::write(&path, json).unwrap();
        let frames = load(&path).unwrap();
        let _ = std::fs::remove_file(&path);
        assert_eq!(frames.len(), 1);
        assert_eq!(frames[0].frame.cmd, 0x74);
    }
}
