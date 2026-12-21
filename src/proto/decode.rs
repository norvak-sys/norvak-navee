//! Decoders for the read replies. Every decoder keeps the raw bytes, so a
//! wrong guess can always be checked against the original frame.

use serde::{Deserialize, Serialize};

use crate::proto::frame::to_hex;

#[derive(Debug, Clone, Default, Serialize, Deserialize)]
pub struct Firmware {
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub meter: Option<String>,
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub bldc: Option<String>,
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub bms: Option<String>,
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub screen: Option<String>,
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub uwb: Option<String>,
    #[serde(default, skip_serializing_if = "String::is_empty")]
    pub raw_hex: String,
    /// Every 4-byte printable block found in the reply, in order.
    #[serde(default)]
    pub blocks: Vec<String>,
}

#[derive(Debug, Clone, Default, Serialize, Deserialize)]
pub struct SerialInfo {
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub pid: Option<String>,
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub region: Option<String>,
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub serial_masked: Option<String>,
    #[serde(default, skip_serializing_if = "String::is_empty")]
    pub raw_hex: String,
}

#[derive(Debug, Clone, Default, Serialize, Deserialize)]
pub struct Params {
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub lock: Option<u8>,
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub cruise: Option<u8>,
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub unit: Option<u8>,
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub start_speed: Option<u8>,
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub custom_limit: Option<u8>,
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub custom_limit_on: Option<bool>,
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub max_speed_param: Option<u8>,
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub drive_mode: Option<u8>,
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub tcs: Option<u8>,
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub eco: Option<u8>,
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub break_speed: Option<u8>,
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub slope_assist: Option<u8>,
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub long_range: Option<u8>,
    #[serde(default, skip_serializing_if = "String::is_empty")]
    pub raw_hex: String,
}

#[derive(Debug, Clone, Default, Serialize, Deserialize)]
pub struct Battery {
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub soc: Option<u8>,
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub pack_mv: Option<u32>,
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub current_ma: Option<i64>,
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub soh: Option<u8>,
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub temp_c: Option<i8>,
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub cycles: Option<u16>,
    #[serde(default, skip_serializing_if = "String::is_empty")]
    pub raw_hex: String,
}

#[derive(Debug, Clone, Default, Serialize, Deserialize)]
pub struct Live {
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub speed_kmh: Option<f32>,
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub drive_mode: Option<u8>,
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub fault_code: Option<u8>,
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub soc: Option<u8>,
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub range_km: Option<u8>,
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub lock: Option<u8>,
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub pack_mv: Option<u32>,
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub current_ma: Option<i64>,
}

fn at(data: &[u8], i: usize) -> Option<u8> {
    data.get(i).copied()
}

fn le_u16(data: &[u8], off: usize) -> Option<u16> {
    let a = at(data, off)? as u16;
    let b = at(data, off + 1)? as u16;
    Some(a | (b << 8))
}

fn le_u32(data: &[u8], off: usize) -> Option<u32> {
    let a = at(data, off)? as u32;
    let b = at(data, off + 1)? as u32;
    let c = at(data, off + 2)? as u32;
    let d = at(data, off + 3)? as u32;
    Some(a | (b << 8) | (c << 16) | (d << 24))
}

fn signed_current(raw: u32) -> i64 {
    if raw & 0x8000_0000 != 0 {
        -((raw & 0x7fff_ffff) as i64)
    } else {
        raw as i64
    }
}

fn printable_block(data: &[u8]) -> Option<String> {
    if data.len() != 4 || !data.iter().all(|b| (0x20..0x7f).contains(b)) {
        return None;
    }
    Some(data.iter().map(|b| *b as char).collect())
}

/// 0x73: five 4-byte ASCII blocks (meter, controller, BMS, screen, UWB).
/// The layout is not stable on every firmware, so the raw bytes and every
/// printable block are kept.
pub fn decode_firmware(data: &[u8]) -> Firmware {
    let blocks: Vec<String> = data.chunks(4).filter_map(printable_block).collect();
    let get = |i: usize| blocks.get(i).cloned();
    Firmware {
        meter: get(0),
        bldc: get(1),
        bms: get(2),
        screen: get(3),
        uwb: get(4),
        raw_hex: to_hex(data),
        blocks,
    }
}

/// 0x74: 17-byte config block. Region is at chars 8..10, the PID is the first
/// run of four digits. The serial is masked before it leaves the tool.
pub fn decode_serial(data: &[u8]) -> SerialInfo {
    let text: String = data
        .iter()
        .filter(|b| (0x20..0x7f).contains(*b))
        .map(|b| *b as char)
        .collect();
    let chars: Vec<char> = text.chars().collect();
    let pid = first_pid(&chars);
    let region = if chars.len() >= 10 {
        let r: String = chars[8..10].iter().collect();
        if r.chars().all(|c| c.is_ascii_alphabetic()) {
            Some(r)
        } else {
            None
        }
    } else {
        None
    };
    SerialInfo {
        pid,
        region,
        serial_masked: Some(mask_serial(&chars)),
        raw_hex: to_hex(data),
    }
}

fn first_pid(chars: &[char]) -> Option<String> {
    let mut i = 0;
    while i + 4 <= chars.len() {
        if chars[i..i + 4].iter().all(|c| c.is_ascii_digit()) {
            return Some(chars[i..i + 4].iter().collect());
        }
        i += 1;
    }
    None
}

/// Keep the family letter and PID (chars 0..5) and the region (chars 8..10).
/// Everything else becomes a dot.
pub fn mask_serial(chars: &[char]) -> String {
    chars
        .iter()
        .enumerate()
        .map(|(i, c)| {
            if i < 5 || (8..10).contains(&i) {
                *c
            } else {
                '•'
            }
        })
        .collect()
}

/// 0x70: parameter block. Offsets follow the project's documented layout.
pub fn decode_params(data: &[u8]) -> Params {
    let limit = at(data, 20);
    Params {
        lock: at(data, 2),
        cruise: at(data, 3),
        unit: at(data, 7),
        start_speed: at(data, 19),
        custom_limit: limit.map(|v| v & 0x7f),
        custom_limit_on: limit.map(|v| v & 0x80 != 0),
        max_speed_param: at(data, 25),
        drive_mode: at(data, 26),
        tcs: at(data, 11),
        eco: at(data, 32),
        break_speed: at(data, 35),
        slope_assist: at(data, 37),
        long_range: at(data, 38),
        raw_hex: to_hex(data),
    }
}

/// 0x72: battery block. Little endian, current has bit 31 as sign.
pub fn decode_battery(data: &[u8]) -> Battery {
    Battery {
        soc: at(data, 1),
        pack_mv: le_u32(data, 2),
        current_ma: le_u32(data, 6).map(signed_current),
        soh: at(data, 10),
        temp_c: at(data, 11).map(|v| v as i8),
        cycles: le_u16(data, 13),
        raw_hex: to_hex(data),
    }
}

/// 0x90 / 0x91 / 0x92: live reports. Fields that are not in a frame stay None.
pub fn decode_live(cmd: u8, data: &[u8]) -> Live {
    let mut live = Live::default();
    match cmd {
        0x90 => {
            live.fault_code = at(data, 0);
            live.drive_mode = at(data, 1);
            live.soc = at(data, 2);
            live.range_km = at(data, 6);
            live.lock = at(data, 7).map(|v| if v > 0 { v - 1 } else { 0 });
            live.pack_mv = le_u32(data, 8);
            live.current_ma = le_u32(data, 12).map(signed_current);
        }
        0x91 => {
            live.speed_kmh = at(data, 2).map(|v| v as f32);
            live.range_km = at(data, 3);
        }
        0x92 => {
            live.speed_kmh = le_u16(data, 2).map(|v| v as f32 / 10.0);
            live.range_km = at(data, 4);
        }
        _ => {}
    }
    live
}

pub fn merge_live(into: &mut Live, from: Live) {
    if from.speed_kmh.is_some() {
        into.speed_kmh = from.speed_kmh;
    }
    if from.drive_mode.is_some() {
        into.drive_mode = from.drive_mode;
    }
    if from.fault_code.is_some() {
        into.fault_code = from.fault_code;
    }
    if from.soc.is_some() {
        into.soc = from.soc;
    }
    if from.range_km.is_some() {
        into.range_km = from.range_km;
    }
    if from.lock.is_some() {
        into.lock = from.lock;
    }
    if from.pack_mv.is_some() {
        into.pack_mv = from.pack_mv;
    }
    if from.current_ma.is_some() {
        into.current_ma = from.current_ma;
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn firmware_blocks_are_read_in_order() {
        let f = decode_firmware(b"302300133324");
        assert_eq!(f.meter.as_deref(), Some("3023"));
        assert_eq!(f.bldc.as_deref(), Some("0013"));
        assert_eq!(f.bms.as_deref(), Some("3324"));
        assert_eq!(f.blocks.len(), 3);
    }

    #[test]
    fn serial_is_masked_but_keeps_pid_and_region() {
        let s = decode_serial(b"T2529ABCDE12345\x00");
        assert_eq!(s.pid.as_deref(), Some("2529"));
        assert_eq!(s.region.as_deref(), Some("DE"));
        let m = s.serial_masked.unwrap();
        assert!(m.starts_with("T2529"));
        assert!(m.contains("DE"));
        assert!(!m.contains("ABC"));
        assert!(!m.contains("12345"));
    }

    #[test]
    fn params_read_drive_mode() {
        let mut p = [0u8; 41];
        p[26] = 4;
        p[25] = 0;
        p[20] = 0x80 | 22;
        let d = decode_params(&p);
        assert_eq!(d.drive_mode, Some(4));
        assert_eq!(d.max_speed_param, Some(0));
        assert_eq!(d.custom_limit, Some(22));
        assert_eq!(d.custom_limit_on, Some(true));
    }

    #[test]
    fn battery_current_sign() {
        let mut b = [0u8; 15];
        b[1] = 80;
        b[2..6].copy_from_slice(&48000u32.to_le_bytes());
        b[6..10].copy_from_slice(&(0x8000_0000u32 | 1200).to_le_bytes());
        let d = decode_battery(&b);
        assert_eq!(d.soc, Some(80));
        assert_eq!(d.pack_mv, Some(48000));
        assert_eq!(d.current_ma, Some(-1200));
    }

    #[test]
    fn live_0x92_speed_is_deci() {
        let mut d = [0u8; 16];
        d[2..4].copy_from_slice(&253u16.to_le_bytes());
        let l = decode_live(0x92, &d);
        assert_eq!(l.speed_kmh, Some(25.3));
    }
}
