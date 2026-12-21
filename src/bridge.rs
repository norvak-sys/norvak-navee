//! JSON bridge for the Android app.
//!
//! Every function takes and returns JSON text. The JNI layer is only a thin
//! adapter over this module, so all protocol and privacy rules can be tested
//! on the host without an Android device or a JVM.
//!
//! Success values differ by call:
//! - `read_frame` / `decode_frame` / `session` / `demo` / `import` return an
//!   object. A failed call has `"ok": false` and an `"error"` text. A session
//!   object is a complete file and has a `schema` field.
//! - `assembler_push` returns `{"ok":true,"frames":[...]}`.

use std::collections::HashMap;
use std::sync::atomic::{AtomicU64, Ordering};
use std::sync::{Mutex, OnceLock};

use serde::Deserialize;
use serde_json::{json, Value};

use crate::model::{AppInfo, DeviceInfo};
use crate::proto::decode::{
    decode_battery, decode_firmware, decode_live, decode_params, decode_serial,
};
use crate::proto::frame::{from_hex, read_frame, to_hex, Assembler, Frame, READ_ALLOWLIST};
use crate::report;
use crate::session::{compare, Dir, RecordedFrame, Session};
use crate::{APP_VERSION, SCHEMA};

pub const ANDROID_APP_NAME: &str = "FERRUM NAVEE";
pub const ANDROID_APP_VERSION: &str = "0.1.0-alpha";

const MAX_FRAMES: usize = 1000;
const MAX_HEX: usize = 1024;

fn error(message: impl AsRef<str>) -> String {
    json!({ "ok": false, "error": message.as_ref() }).to_string()
}

pub fn version_info() -> String {
    json!({
        "ok": true,
        "app": ANDROID_APP_NAME,
        "app_version": ANDROID_APP_VERSION,
        "engine": crate::APP_NAME,
        "engine_version": APP_VERSION,
        "schema": SCHEMA,
        "allowlist": READ_ALLOWLIST,
    })
    .to_string()
}

/// Build one read request. This is the only function that creates TX bytes.
pub fn read_frame_json(cmd: u8) -> String {
    match read_frame(cmd) {
        Ok(bytes) => json!({
            "ok": true,
            "cmd": cmd,
            "hex": to_hex(&bytes),
        })
        .to_string(),
        Err(e) => json!({
            "ok": false,
            "cmd": cmd,
            "error": e.to_string(),
        })
        .to_string(),
    }
}

/// Decode a reply, or show a read request. All input is validated.
pub fn decode_frame_json(hex: &str) -> String {
    if hex.len() > MAX_HEX {
        return error("frame is too long");
    }
    let Some(bytes) = from_hex(hex) else {
        return error("not valid hex");
    };
    if bytes.len() == 7
        && bytes[0] == 0x55
        && bytes[1] == 0xAA
        && bytes[2] == 0x00
        && READ_ALLOWLIST.contains(&bytes[3])
    {
        return json!({
            "ok": true,
            "kind": "read_request",
            "cmd": bytes[3],
            "raw_hex": to_hex(&bytes),
        })
        .to_string();
    }
    let frame = match Frame::parse(&bytes) {
        Ok(f) => f,
        Err(e) => return error(e.to_string()),
    };
    let decoded = match frame.cmd {
        0x73 => serde_json::to_value(decode_firmware(&frame.data)),
        0x74 => serde_json::to_value(decode_serial(&frame.data)),
        0x70 => serde_json::to_value(decode_params(&frame.data)),
        0x72 => serde_json::to_value(decode_battery(&frame.data)),
        0x90..=0x92 => serde_json::to_value(decode_live(frame.cmd, &frame.data)),
        _ => Ok(Value::Null),
    };
    match decoded {
        Ok(value) => json!({
            "ok": true,
            "kind": "reply",
            "cmd": frame.cmd,
            "err": frame.err,
            "data_hex": to_hex(&frame.data),
            "raw_hex": to_hex(&frame.raw),
            "decoded": value,
        })
        .to_string(),
        Err(e) => error(e.to_string()),
    }
}

#[derive(Debug, Deserialize)]
struct InFrame {
    #[serde(default)]
    t_ms: u64,
    dir: String,
    hex: String,
}

#[derive(Debug, Default, Deserialize)]
#[serde(default)]
struct InDevice {
    name: Option<String>,
    address_hash: Option<String>,
    rssi: Option<i16>,
}

/// Build a complete session file from the Android frame log.
///
/// TX frames are checked against the allowlist again. One foreign TX frame
/// rejects the whole session: the Android layer must never produce one.
/// Invalid RX frames are skipped and listed in `comm_errors`.
pub fn session_json(
    frames_json: &str,
    device_json: &str,
    source: &str,
    duration_ms: i64,
    comm_errors_json: &str,
    demo: bool,
) -> String {
    let input: Vec<InFrame> = match serde_json::from_str(frames_json) {
        Ok(v) => v,
        Err(e) => return error(format!("frame log is not valid JSON: {e}")),
    };
    if input.len() > MAX_FRAMES {
        return error(format!("frame log has more than {MAX_FRAMES} records"));
    }
    let device: InDevice = match serde_json::from_str(device_json) {
        Ok(v) => v,
        Err(e) => return error(format!("device info is not valid JSON: {e}")),
    };

    let mut frames = Vec::new();
    let mut comm_errors: Vec<String> = serde_json::from_str(comm_errors_json).unwrap_or_default();
    comm_errors.truncate(200);

    for (i, item) in input.iter().enumerate() {
        if item.hex.len() > MAX_HEX {
            comm_errors.push(format!("Rahmen {i}: zu lang, verworfen"));
            continue;
        }
        let Some(bytes) = from_hex(&item.hex) else {
            comm_errors.push(format!("Rahmen {i}: kein gueltiges Hex, verworfen"));
            continue;
        };
        if item.dir == "tx" {
            let Some(cmd) = bytes.get(3).copied() else {
                return error(format!("Rahmen {i}: TX-Rahmen ist zu kurz"));
            };
            match read_frame(cmd) {
                Ok(expected) if expected == bytes => {
                    frames.push(RecordedFrame {
                        t_ms: item.t_ms,
                        dir: Dir::Tx,
                        frame: Frame::tx(cmd, bytes),
                    });
                }
                _ => {
                    return error(format!(
                        "Rahmen {i}: TX-Befehl 0x{cmd:02x} ist nicht in der Lese-Allowlist"
                    ))
                }
            }
        } else if item.dir == "rx" {
            match Frame::parse(&bytes) {
                Ok(frame) => frames.push(RecordedFrame {
                    t_ms: item.t_ms,
                    dir: Dir::Rx,
                    frame,
                }),
                Err(e) => comm_errors.push(format!("Rahmen {i}: ungueltig ({e}), verworfen")),
            }
        } else {
            return error(format!("Rahmen {i}: unbekannte Richtung {:?}", item.dir));
        }
    }

    let device = DeviceInfo {
        name: device.name.map(|n| report::mask_name(&n)),
        address_hash: device
            .address_hash
            .filter(|h| h.len() == 64 && h.bytes().all(|b| b.is_ascii_hexdigit())),
        rssi: device.rssi,
    };
    let source = match source {
        "live" | "demo" | "replay" => source,
        _ => "android",
    };

    let mut session = Session::from_frames(&frames, device, source);
    session.app = AppInfo {
        name: ANDROID_APP_NAME.to_string(),
        version: ANDROID_APP_VERSION.to_string(),
        os: "android".to_string(),
        engine_version: APP_VERSION.to_string(),
    };
    session.duration_ms = u64::try_from(duration_ms).ok();
    session.comm_errors = comm_errors;
    for error in &session.comm_errors {
        session.timeline.push(format!("Fehler: {error}"));
    }
    session.demo = demo;
    if demo {
        session.notes.insert(
            0,
            "SIMULIERT: synthetische Testdaten, kein Fahrzeug verbunden.".to_string(),
        );
    }
    match session.to_json() {
        Ok(text) => text,
        Err(e) => error(e.to_string()),
    }
}

/// Offline demo: same code path as a real session, clearly marked.
pub fn demo_session_json() -> String {
    let frames = json!([
        {"t_ms": 100, "dir": "tx", "hex": "55aa007473fefd"},
        {"t_ms": 180, "dir": "rx", "hex": rx_hex(0x74, b"T2529ABCDE00001\x00")},
        {"t_ms": 300, "dir": "tx", "hex": "55aa007372fefd"},
        {"t_ms": 360, "dir": "rx", "hex": rx_hex(0x73, b"302300133324")},
        {"t_ms": 500, "dir": "tx", "hex": "55aa00706ffefd"},
        {"t_ms": 560, "dir": "rx", "hex": rx_hex(0x70, &demo_params())},
        {"t_ms": 700, "dir": "tx", "hex": "55aa007271fefd"},
        {"t_ms": 760, "dir": "rx", "hex": rx_hex(0x72, &demo_battery())},
        {"t_ms": 900, "dir": "rx", "hex": rx_hex(0x90, &demo_live_90())},
        {"t_ms": 950, "dir": "rx", "hex": rx_hex(0x91, &[0, 0, 0, 32])},
        {"t_ms": 1000, "dir": "rx", "hex": rx_hex(0x92, &[0, 0, 0, 0, 32, 0])}
    ])
    .to_string();
    let device = json!({
        "name": "NAVEE DEMO",
        "address_hash": report::hash_address("demo"),
        "rssi": null
    })
    .to_string();
    session_json(&frames, &device, "demo", 4200, "[]", true)
}

fn demo_params() -> [u8; 41] {
    let mut p = [0u8; 41];
    p[3] = 1;
    p[7] = 0;
    p[19] = 3;
    p[20] = 0x80 | 22;
    p[25] = 0;
    p[26] = 4;
    p[32] = 1;
    p[35] = 0;
    p[37] = 1;
    p[38] = 0;
    p
}

fn demo_battery() -> [u8; 15] {
    let mut b = [0u8; 15];
    b[1] = 78;
    b[2..6].copy_from_slice(&39_000u32.to_le_bytes());
    b[6..10].copy_from_slice(&1_200u32.to_le_bytes());
    b[10] = 97;
    b[11] = 21;
    b[13..15].copy_from_slice(&42u16.to_le_bytes());
    b
}

fn demo_live_90() -> [u8; 16] {
    let mut d = [0u8; 16];
    d[0] = 0;
    d[1] = 4;
    d[2] = 78;
    d[6] = 32;
    d[7] = 1;
    d[8..12].copy_from_slice(&39_000u32.to_le_bytes());
    d[12..16].copy_from_slice(&1_200u32.to_le_bytes());
    d
}

fn rx_hex(cmd: u8, data: &[u8]) -> String {
    use crate::proto::frame::checksum;
    let len = 1 + data.len();
    let mut raw = vec![0x55, 0xAA, 0x00, cmd, len as u8, 0x00];
    raw.extend_from_slice(data);
    let ck = checksum(&raw);
    raw.push(ck);
    raw.push(0xFE);
    raw.push(0xFD);
    to_hex(&raw)
}

/// Import a session file from disk, for example from another phone or the CLI.
pub fn import_json(text: &str) -> String {
    if text.len() > 4 * 1024 * 1024 {
        return error("file is larger than 4 MB");
    }
    match Session::from_json(text) {
        Ok(session) => session.to_json().unwrap_or_else(|e| error(e.to_string())),
        Err(e) => error(format!("{e:#}")),
    }
}

pub fn compare_json(a: &str, b: &str) -> String {
    let (a, b) = match (Session::from_json(a), Session::from_json(b)) {
        (Ok(a), Ok(b)) => (a, b),
        (Err(e), _) | (_, Err(e)) => return error(format!("{e:#}")),
    };
    let diffs: Vec<Value> = compare(&a, &b)
        .into_iter()
        .map(|d| json!({ "field": d.field, "a": d.a, "b": d.b }))
        .collect();
    json!({ "ok": true, "diffs": diffs }).to_string()
}

pub fn summary_json(text: &str) -> String {
    match Session::from_json(text) {
        Ok(s) => json!({ "ok": true, "summary": report::summary(&s) }).to_string(),
        Err(e) => error(format!("{e:#}")),
    }
}

pub fn export_file_name(started_at: &str) -> String {
    report::export_file_name(started_at)
}

pub fn mask_name(name: &str) -> String {
    report::mask_name(name)
}

pub fn hash_address(address: &str) -> String {
    report::hash_address(address)
}

// --- stream assembler handles ------------------------------------------------

static NEXT_HANDLE: AtomicU64 = AtomicU64::new(1);

fn hubs() -> &'static Mutex<HashMap<u64, Assembler>> {
    static HUBS: OnceLock<Mutex<HashMap<u64, Assembler>>> = OnceLock::new();
    HUBS.get_or_init(|| Mutex::new(HashMap::new()))
}

pub fn assembler_new() -> u64 {
    let handle = NEXT_HANDLE.fetch_add(1, Ordering::Relaxed);
    hubs()
        .lock()
        .expect("assembler table poisoned")
        .insert(handle, Assembler::new());
    handle
}

/// Push one BLE notification chunk. Returns every complete, valid frame.
pub fn assembler_push(handle: u64, chunk: &[u8]) -> String {
    if chunk.len() > 512 {
        return error("notification chunk is too large");
    }
    let mut table = hubs().lock().expect("assembler table poisoned");
    let Some(assembler) = table.get_mut(&handle) else {
        return error("unknown assembler handle");
    };
    let frames: Vec<Value> = assembler
        .push(chunk)
        .into_iter()
        .map(|f| {
            json!({
                "cmd": f.cmd,
                "err": f.err,
                "hex": to_hex(&f.raw),
            })
        })
        .collect();
    json!({ "ok": true, "frames": frames }).to_string()
}

pub fn assembler_free(handle: u64) -> bool {
    hubs()
        .lock()
        .expect("assembler table poisoned")
        .remove(&handle)
        .is_some()
}

#[cfg(test)]
mod tests {
    use super::*;

    fn rx(cmd: u8, data: &[u8]) -> String {
        rx_hex(cmd, data)
    }

    #[test]
    fn every_allowed_read_frame_can_be_built() {
        for cmd in READ_ALLOWLIST {
            let v: Value = serde_json::from_str(&read_frame_json(cmd)).unwrap();
            assert_eq!(v["ok"], true);
            assert_eq!(v["hex"].as_str().unwrap().len(), 14);
        }
    }

    #[test]
    fn write_commands_are_refused() {
        for cmd in [0x58u8, 0x6E, 0x6B, 0x6D, 0x6F, 0xA0, 0xB0, 0xFF] {
            let v: Value = serde_json::from_str(&read_frame_json(cmd)).unwrap();
            assert_eq!(v["ok"], false);
            assert!(v["error"].as_str().unwrap().contains("not a read command"));
        }
    }

    #[test]
    fn decode_rejects_a_bad_checksum() {
        let v: Value =
            serde_json::from_str(&decode_frame_json("55aa00730d0033303233fefd")).unwrap();
        assert_eq!(v["ok"], false);
    }

    #[test]
    fn decode_shows_firmware_and_masks_serial() {
        let v: Value =
            serde_json::from_str(&decode_frame_json(&rx(0x74, b"T2529ABCDE12345\x00"))).unwrap();
        assert_eq!(v["ok"], true);
        assert_eq!(v["cmd"], 0x74);
        assert_eq!(v["decoded"]["pid"], "2529");
        let masked = v["decoded"]["serial_masked"].as_str().unwrap();
        assert!(!masked.contains("ABC"));
    }

    #[test]
    fn session_rejects_a_foreign_tx_frame() {
        let frames = json!([{"t_ms": 1, "dir": "tx", "hex": "55aa005857fefd"}]).to_string();
        let v: Value =
            serde_json::from_str(&session_json(&frames, "{}", "live", 100, "[]", false)).unwrap();
        assert_eq!(v["ok"], false);
        assert!(v["error"].as_str().unwrap().contains("0x58"));
    }

    #[test]
    fn session_marks_invalid_rx_as_comm_error() {
        let frames = json!([
            {"t_ms": 1, "dir": "tx", "hex": "55aa007473fefd"},
            {"t_ms": 2, "dir": "rx", "hex": "55aa00740d003330fefd"}
        ])
        .to_string();
        let v: Value =
            serde_json::from_str(&session_json(&frames, "{}", "live", 100, "[]", false)).unwrap();
        assert_eq!(v["schema"], SCHEMA);
        assert_eq!(v["comm_errors"].as_array().unwrap().len(), 1);
        assert_eq!(v["app"]["os"], "android");
        assert_eq!(v["app"]["name"], "FERRUM NAVEE");
    }

    #[test]
    fn session_accepts_the_documented_frames() {
        let frames = json!([
            {"t_ms": 1, "dir": "tx", "hex": "55aa007473fefd"},
            {"t_ms": 2, "dir": "rx", "hex": rx(0x74, b"T2529ABCDE12345\x00")},
            {"t_ms": 3, "dir": "rx", "hex": rx(0x73, b"302300133324")},
            {"t_ms": 4, "dir": "rx", "hex": rx(0x70, &demo_params())},
            {"t_ms": 5, "dir": "rx", "hex": rx(0x72, &demo_battery())}
        ])
        .to_string();
        let v: Value = serde_json::from_str(&session_json(
            &frames,
            r#"{"name":"NAVEE 123","address_hash":"00","rssi":-60}"#,
            "live",
            2500,
            "[]",
            false,
        ))
        .unwrap();
        assert_eq!(v["schema"], SCHEMA);
        assert_eq!(v["scooter"]["pid"], "2529");
        assert_eq!(v["firmware"]["bldc"], "0013");
        assert_eq!(v["params"]["drive_mode"], 4);
        assert_eq!(v["duration_ms"], 2500);
        assert_eq!(v["demo"], Value::Null); // false is not serialised
        assert_eq!(v["timeline"].as_array().unwrap().len(), 5);
        assert!(v["device"]["address_hash"].is_null()); // invalid hash dropped
        assert!(v["device"]["name"].as_str().unwrap().contains('•'));
    }

    #[test]
    fn demo_is_marked_and_imports_cleanly() {
        let text = demo_session_json();
        let v: Value = serde_json::from_str(&text).unwrap();
        assert_eq!(v["schema"], SCHEMA);
        assert_eq!(v["demo"], true);
        assert_eq!(v["source"], "demo");
        assert!(v["notes"][0].as_str().unwrap().contains("SIMULIERT"));
        let again: Value = serde_json::from_str(&import_json(&text)).unwrap();
        assert_eq!(again["schema"], SCHEMA);
        assert_eq!(again["demo"], true);
    }

    #[test]
    fn import_rejects_foreign_json() {
        let v: Value = serde_json::from_str(&import_json(r#"{"hello":"world"}"#)).unwrap();
        assert_eq!(v["ok"], false);
    }

    #[test]
    fn compare_reports_a_change() {
        let a = demo_session_json();
        let mut b: Value = serde_json::from_str(&a).unwrap();
        b["firmware"]["bldc"] = json!("0010");
        let v: Value = serde_json::from_str(&compare_json(&a, &b.to_string())).unwrap();
        assert_eq!(v["ok"], true);
        assert!(v["diffs"]
            .as_array()
            .unwrap()
            .iter()
            .any(|d| d["field"] == "Controller" && d["b"] == "0010"));
    }

    #[test]
    fn export_name_matches_the_spec() {
        assert_eq!(
            export_file_name("2026-12-13T22:17:00Z"),
            "FERRUM_NAVEE_DIAGNOSTICS_2026-12-13_221700.json"
        );
    }

    #[test]
    fn assembler_handles_are_isolated_and_freed() {
        let h = assembler_new();
        let raw = from_hex(&rx(0x73, b"302300133324")).unwrap();
        let v: Value = serde_json::from_str(&assembler_push(h, &raw[..5])).unwrap();
        assert_eq!(v["frames"].as_array().unwrap().len(), 0);
        let v: Value = serde_json::from_str(&assembler_push(h, &raw[5..])).unwrap();
        assert_eq!(v["frames"].as_array().unwrap().len(), 1);
        assert_eq!(v["frames"][0]["cmd"], 0x73);
        assert!(assembler_free(h));
        assert!(!assembler_free(h));
        let v: Value = serde_json::from_str(&assembler_push(h, &raw)).unwrap();
        assert_eq!(v["ok"], false);
    }
}
