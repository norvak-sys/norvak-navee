//! One diagnostic session: decoded values plus every frame, ready for JSON.

use std::path::Path;

use anyhow::{bail, Context, Result};
use chrono::Utc;
use serde::{Deserialize, Serialize};

use crate::model::{model_for_pid, AppInfo, DeviceInfo, Scooter};
use crate::proto::decode::{
    decode_battery, decode_firmware, decode_live, decode_params, decode_serial, merge_live,
    Battery, Firmware, Live, Params,
};
use crate::proto::frame::{to_hex, Frame, READ_ALLOWLIST};
use crate::{APP_NAME, APP_VERSION, SCHEMA};

#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub enum Dir {
    Tx,
    Rx,
}

impl Dir {
    pub fn as_str(self) -> &'static str {
        match self {
            Dir::Tx => "tx",
            Dir::Rx => "rx",
        }
    }
}

#[derive(Debug, Clone)]
pub struct RecordedFrame {
    pub t_ms: u64,
    pub dir: Dir,
    pub frame: Frame,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct FrameRecord {
    pub t_ms: u64,
    pub dir: String,
    /// Command of a recorded frame (TX and RX). Older sessions only have it
    /// for TX; the fallback parser reads it from the hex for TX.
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub cmd: Option<u8>,
    pub hex: String,
    #[serde(default, skip_serializing_if = "is_false")]
    pub redacted: bool,
}

fn is_false(value: &bool) -> bool {
    !*value
}

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct Session {
    pub schema: String,
    pub session_id: String,
    pub started_at: String,
    pub source: String,
    pub app: AppInfo,
    pub device: DeviceInfo,
    pub scooter: Scooter,
    pub firmware: Firmware,
    pub params: Params,
    pub battery: Battery,
    pub live: Live,
    pub frames: Vec<FrameRecord>,
    #[serde(default, skip_serializing_if = "Vec::is_empty")]
    pub comm_errors: Vec<String>,
    /// Short ordered log of the diagnosis (frames and errors).
    #[serde(default, skip_serializing_if = "Vec::is_empty")]
    pub timeline: Vec<String>,
    /// Wall-clock duration of the diagnosis. Added in phase 03.
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub duration_ms: Option<u64>,
    /// True only for the offline demo. Never true for a BLE session.
    #[serde(default, skip_serializing_if = "is_false")]
    pub demo: bool,
    pub notes: Vec<String>,
}

impl Default for Session {
    fn default() -> Self {
        Self {
            schema: SCHEMA.to_string(),
            session_id: String::new(),
            started_at: String::new(),
            source: String::new(),
            app: AppInfo::default(),
            device: DeviceInfo::default(),
            scooter: Scooter::default(),
            firmware: Firmware::default(),
            params: Params::default(),
            battery: Battery::default(),
            live: Live::default(),
            frames: Vec::new(),
            comm_errors: Vec::new(),
            timeline: Vec::new(),
            duration_ms: None,
            demo: false,
            notes: Vec::new(),
        }
    }
}

impl Session {
    pub fn from_frames(frames: &[RecordedFrame], device: DeviceInfo, source: &str) -> Self {
        let mut s = Session {
            session_id: crate::report::new_session_id(),
            started_at: Utc::now().to_rfc3339_opts(chrono::SecondsFormat::Secs, true),
            source: source.to_string(),
            app: AppInfo {
                name: APP_NAME.to_string(),
                version: APP_VERSION.to_string(),
                os: std::env::consts::OS.to_string(),
                engine_version: APP_VERSION.to_string(),
            },
            device,
            ..Session::default()
        };

        for rf in frames {
            let redacted = needs_redaction(rf.dir, rf.frame.cmd);
            s.frames.push(FrameRecord {
                t_ms: rf.t_ms,
                dir: rf.dir.as_str().to_string(),
                cmd: Some(rf.frame.cmd),
                hex: if redacted {
                    redact_hex(&rf.frame)
                } else {
                    to_hex(&rf.frame.raw)
                },
                redacted,
            });
            match rf.frame.cmd {
                0x73 => s.firmware = decode_firmware(&rf.frame.data),
                0x74 => {
                    let info = decode_serial(&rf.frame.data);
                    s.scooter.pid = info.pid.clone();
                    s.scooter.region = info.region.clone();
                    s.scooter.serial_masked = info.serial_masked.clone();
                    if let Some(pid) = &info.pid {
                        s.scooter.model_guess = model_for_pid(pid).map(|m| m.to_string());
                    }
                }
                0x70 => s.params = decode_params(&rf.frame.data),
                0x72 => s.battery = decode_battery(&rf.frame.data),
                0x90..=0x92 => merge_live(&mut s.live, decode_live(rf.frame.cmd, &rf.frame.data)),
                _ => {}
            }
        }

        s.timeline = frames
            .iter()
            .map(|rf| {
                let dir = rf.dir.as_str().to_uppercase();
                if rf.dir == Dir::Rx {
                    format!(
                        "{} ms {} 0x{:02x} (err {})",
                        rf.t_ms, dir, rf.frame.cmd, rf.frame.err
                    )
                } else {
                    format!("{} ms {} 0x{:02x}", rf.t_ms, dir, rf.frame.cmd)
                }
            })
            .collect();
        s.add_notes();
        s
    }

    fn add_notes(&mut self) {
        if self.firmware.bldc.as_deref() == Some("0013") {
            self.notes.push(
                "Controller 0.0.1.3: Der Modus-4-Zweig fehlt. Gang 4 faellt auf rund 10 km/h zurueck (siehe Bericht 04)."
                    .to_string(),
            );
        }
        if self.params.drive_mode == Some(4) || self.live.drive_mode == Some(4) {
            self.notes
                .push("Fahrmodus 4 ist gemeldet. Das Display bleibt in D.".to_string());
        }
        if let Some(fault) = self.live.fault_code {
            if fault != 0 {
                self.notes
                    .push(format!("Fehlercode 0x{fault:02x} gemeldet."));
            }
        }
        if self.firmware.bldc.is_none() && !self.firmware.raw_hex.is_empty() {
            self.notes.push(
                "0x73-Format unklar: kein lesbarer Controller-Block. Rohdaten pruefen.".to_string(),
            );
        }
        if self.scooter.pid.as_deref() == Some("2529") {
            self.notes.push("Modell XT5 Max (PID 2529).".to_string());
        }
        if self
            .frames
            .iter()
            .any(|f| f.redacted && f.cmd == Some(0x74))
        {
            self.notes.push(
                "0x74-Rahmen ist maskiert. Die Pruefsumme im maskierten Hex ist deshalb ungueltig."
                    .to_string(),
            );
        }
        let mut unknown: Vec<u8> = self
            .frames
            .iter()
            .filter(|f| f.dir == "rx" && f.redacted && f.cmd != Some(0x74))
            .filter_map(|f| f.cmd)
            .collect();
        unknown.sort_unstable();
        unknown.dedup();
        if !unknown.is_empty() {
            let list: Vec<String> = unknown.iter().map(|c| format!("0x{c:02x}")).collect();
            self.notes.push(format!(
                "Unbekannte RX-Rahmen ({}): Nutzdaten maskiert, weil sie sensible Daten enthalten koennen.",
                list.join(", ")
            ));
        }
        let outside: Vec<String> = frames_outside_allowlist(&self.frames);
        if !outside.is_empty() {
            self.notes.push(format!(
                "Mitschnitt enthaelt TX-Befehle ausserhalb der Lese-Allowlist ({}); sie wurden nicht gesendet.",
                outside.join(", ")
            ));
        }
        if self.frames.is_empty() {
            self.notes.push("Keine Rahmen aufgezeichnet.".to_string());
        }
    }

    /// Reject a file that is not a session of this schema.
    pub fn validate(&self) -> Result<()> {
        if self.schema != SCHEMA {
            bail!(
                "unknown session schema {:?} (this build reads {})",
                self.schema,
                SCHEMA
            );
        }
        Ok(())
    }

    pub fn from_json(text: &str) -> Result<Self> {
        let s: Session =
            serde_json::from_str(text).context("not a ferrum-navee session (invalid JSON)")?;
        s.validate()?;
        Ok(s)
    }

    pub fn to_json(&self) -> Result<String> {
        Ok(serde_json::to_string_pretty(self)?)
    }

    pub fn save(&self, path: &Path) -> Result<()> {
        let text = self.to_json()?;
        std::fs::write(path, text).with_context(|| format!("cannot write {}", path.display()))?;
        Ok(())
    }

    pub fn load(path: &Path) -> Result<Self> {
        let text = std::fs::read_to_string(path)
            .with_context(|| format!("cannot read {}", path.display()))?;
        Session::from_json(&text)
            .with_context(|| format!("{} is not a ferrum-navee session", path.display()))
    }
}

/// Commands whose payload is documented and does not carry secrets.
fn known_payload(cmd: u8) -> bool {
    READ_ALLOWLIST.contains(&cmd) || (0x90..=0x92).contains(&cmd) || cmd == 0x58
}

fn needs_redaction(dir: Dir, cmd: u8) -> bool {
    dir == Dir::Rx && (cmd == 0x74 || !known_payload(cmd))
}

/// The 0x74 reply carries the serial. Keep the PID and region, mask the rest.
/// Unknown replies keep their header but lose the payload: an unknown block
/// can hold a key, a token or a binding code.
fn redact_hex(frame: &Frame) -> String {
    let mut raw = frame.raw.clone();
    let data_len = raw.len().saturating_sub(9);
    if frame.cmd == 0x74 {
        if let Some(data) = raw.get_mut(6..6 + data_len) {
            for (i, byte) in data.iter_mut().enumerate() {
                if i < 5 || (8..10).contains(&i) {
                    continue;
                }
                if (0x20..0x7f).contains(byte) {
                    *byte = b'*';
                }
            }
        }
    } else if let Some(data) = raw.get_mut(6..6 + data_len) {
        for byte in data.iter_mut() {
            *byte = 0;
        }
    }
    to_hex(&raw)
}

fn frames_outside_allowlist(frames: &[FrameRecord]) -> Vec<String> {
    let mut cmds: Vec<u8> = frames
        .iter()
        .filter(|f| f.dir == "tx")
        .filter_map(|f| f.cmd.or_else(|| command_from_tx_hex(&f.hex)))
        .filter(|cmd| !READ_ALLOWLIST.contains(cmd))
        .collect();
    cmds.sort_unstable();
    cmds.dedup();
    cmds.iter().map(|c| format!("0x{c:02x}")).collect()
}

/// Fallback for sessions written before `FrameRecord::cmd` existed.
fn command_from_tx_hex(hex: &str) -> Option<u8> {
    let raw = crate::proto::frame::from_hex(hex)?;
    if raw.len() == 7 && raw[0] == 0x55 && raw[1] == 0xAA {
        Some(raw[3])
    } else {
        None
    }
}

#[derive(Debug, Clone)]
pub struct Diff {
    pub field: String,
    pub a: String,
    pub b: String,
}

fn opt<T: ToString>(v: &Option<T>) -> String {
    v.as_ref()
        .map(|x| x.to_string())
        .unwrap_or_else(|| "-".to_string())
}

pub fn compare(a: &Session, b: &Session) -> Vec<Diff> {
    let mut out = Vec::new();
    let mut add = |field: &str, av: String, bv: String| {
        if av != bv {
            out.push(Diff {
                field: field.to_string(),
                a: av,
                b: bv,
            });
        }
    };
    add("PID", opt(&a.scooter.pid), opt(&b.scooter.pid));
    add("Region", opt(&a.scooter.region), opt(&b.scooter.region));
    add(
        "Modell",
        opt(&a.scooter.model_guess),
        opt(&b.scooter.model_guess),
    );
    add("Meter", opt(&a.firmware.meter), opt(&b.firmware.meter));
    add("Controller", opt(&a.firmware.bldc), opt(&b.firmware.bldc));
    add("BMS", opt(&a.firmware.bms), opt(&b.firmware.bms));
    add(
        "Fahrmodus (0x70)",
        opt(&a.params.drive_mode),
        opt(&b.params.drive_mode),
    );
    add(
        "Fahrmodus (0x90)",
        opt(&a.live.drive_mode),
        opt(&b.live.drive_mode),
    );
    add(
        "maxSpeed-Parameter",
        opt(&a.params.max_speed_param),
        opt(&b.params.max_speed_param),
    );
    add(
        "eigene Grenze",
        opt(&a.params.custom_limit),
        opt(&b.params.custom_limit),
    );
    add(
        "Anfahrschwelle",
        opt(&a.params.start_speed),
        opt(&b.params.start_speed),
    );
    add(
        "Fehlercode",
        opt(&a.live.fault_code),
        opt(&b.live.fault_code),
    );
    add("SOH", opt(&a.battery.soh), opt(&b.battery.soh));
    add("Zyklen", opt(&a.battery.cycles), opt(&b.battery.cycles));
    add(
        "Rahmen",
        a.frames.len().to_string(),
        b.frames.len().to_string(),
    );
    out
}

#[cfg(test)]
mod tests {
    use super::*;
    use crate::proto::frame::checksum;

    fn rx(cmd: u8, data: &[u8]) -> Frame {
        let len = 1 + data.len();
        let mut raw = vec![0x55, 0xAA, 0x00, cmd, len as u8, 0x00];
        raw.extend_from_slice(data);
        let ck = checksum(&raw);
        raw.push(ck);
        raw.push(0xFE);
        raw.push(0xFD);
        Frame::parse(&raw).unwrap()
    }

    #[test]
    fn session_decodes_and_redacts() {
        let frames = vec![
            RecordedFrame {
                t_ms: 1,
                dir: Dir::Rx,
                frame: rx(0x74, b"T2529ABCDE12345\x00"),
            },
            RecordedFrame {
                t_ms: 2,
                dir: Dir::Rx,
                frame: rx(0x73, b"302300133324"),
            },
        ];
        let s = Session::from_frames(&frames, DeviceInfo::default(), "test");
        assert_eq!(s.scooter.pid.as_deref(), Some("2529"));
        assert_eq!(s.firmware.bldc.as_deref(), Some("0013"));
        assert!(s.frames[0].redacted);
        assert!(!s.frames[0].hex.contains("41424344")); // "ABCD" is masked
        assert!(s.notes.iter().any(|n| n.contains("0.0.1.3")));
    }

    #[test]
    fn compare_finds_firmware_change() {
        let a = Session::default();
        let b = Session {
            firmware: Firmware {
                bldc: Some("0013".to_string()),
                ..Default::default()
            },
            ..Default::default()
        };
        let d = compare(&a, &b);
        assert!(d.iter().any(|x| x.field == "Controller" && x.b == "0013"));
    }

    #[test]
    fn tx_074_is_not_redacted_but_rx_is() {
        let tx = RecordedFrame {
            t_ms: 1,
            dir: Dir::Tx,
            frame: Frame::tx(0x74, crate::proto::frame::read_frame(0x74).unwrap()),
        };
        let rx_frame = rx(0x74, b"T2529ABCDE12345\x00");
        let rx = RecordedFrame {
            t_ms: 2,
            dir: Dir::Rx,
            frame: rx_frame,
        };
        let s = Session::from_frames(&[tx, rx], DeviceInfo::default(), "test");
        assert!(!s.frames[0].redacted);
        assert!(s.frames[1].redacted);
        assert!(s.notes.iter().any(|n| n.contains("0x74-Rahmen")));
    }

    #[test]
    fn unknown_firmware_is_noted() {
        let f = rx(0x73, b"\x01\x02\x03\x04");
        let s = Session::from_frames(
            &[RecordedFrame {
                t_ms: 1,
                dir: Dir::Rx,
                frame: f,
            }],
            DeviceInfo::default(),
            "test",
        );
        assert!(s.firmware.bldc.is_none());
        assert!(s.notes.iter().any(|n| n.contains("0x73-Format")));
    }

    #[test]
    fn timeline_lists_frames_in_order() {
        let frames = vec![
            RecordedFrame {
                t_ms: 10,
                dir: Dir::Tx,
                frame: Frame::tx(0x74, crate::proto::frame::read_frame(0x74).unwrap()),
            },
            RecordedFrame {
                t_ms: 120,
                dir: Dir::Rx,
                frame: rx(0x73, b"302300133324"),
            },
        ];
        let s = Session::from_frames(&frames, DeviceInfo::default(), "test");
        assert_eq!(s.timeline.len(), 2);
        assert!(s.timeline[0].contains("TX 0x74"));
        assert!(s.timeline[1].contains("RX 0x73"));
    }

    #[test]
    fn unknown_reply_payload_is_zeroed() {
        let f = rx(0x7A, b"SECRET-KEY");
        let s = Session::from_frames(
            &[RecordedFrame {
                t_ms: 1,
                dir: Dir::Rx,
                frame: f,
            }],
            DeviceInfo::default(),
            "test",
        );
        assert!(s.frames[0].redacted);
        assert!(!s.frames[0].hex.contains("534543524554")); // "SECRET"
        assert!(s.frames[0].hex.contains("000000000000"));
        assert!(s.notes.iter().any(|n| n.contains("0x7a")));
    }

    #[test]
    fn legacy_record_without_cmd_is_still_checked() {
        let rec = FrameRecord {
            t_ms: 1,
            dir: "tx".to_string(),
            cmd: None,
            hex: "55aa005857fefd".to_string(),
            redacted: false,
        };
        assert_eq!(frames_outside_allowlist(&[rec]), vec!["0x58".to_string()]);
    }

    #[test]
    fn write_command_in_capture_is_noted_but_not_sent() {
        let raw = vec![0x55, 0xAA, 0x00, 0x58, 0x57, 0xFE, 0xFD];
        let f = Frame::tx(0x58, raw);
        let s = Session::from_frames(
            &[RecordedFrame {
                t_ms: 1,
                dir: Dir::Tx,
                frame: f,
            }],
            DeviceInfo::default(),
            "replay",
        );
        assert!(s.notes.iter().any(|n| n.contains("0x58")));
    }

    #[test]
    fn wrong_schema_is_rejected() {
        let s = Session {
            schema: "other/9".to_string(),
            ..Session::default()
        };
        assert!(s.validate().is_err());
        let text = serde_json::to_string(&s).unwrap();
        assert!(Session::from_json(&text).is_err());
    }

    #[test]
    fn old_session_without_new_fields_still_loads() {
        let json = r#"{
            "schema":"ferrum-navee/1","session_id":"x","started_at":"2026-12-13T22:17:00Z",
            "source":"live","app":{"name":"ferrum-navee","version":"0.1.0","os":"windows"},
            "device":{},"scooter":{},"firmware":{},"params":{},"battery":{},"live":{},
            "frames":[],"notes":[]
        }"#;
        let s = Session::from_json(json).unwrap();
        assert!(s.comm_errors.is_empty());
        assert!(!s.demo);
    }
}
