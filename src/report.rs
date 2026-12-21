//! Console summary, comparison table and anonymisation helpers.

use chrono::Utc;
use sha2::{Digest, Sha256};

use crate::session::{Diff, Session};

/// Export file name used by the Android app and the CLI documentation.
/// Falls back to the current time if `started_at` is not RFC 3339.
pub fn export_file_name(started_at: &str) -> String {
    let stamp = chrono::DateTime::parse_from_rfc3339(started_at)
        .map(|d| d.with_timezone(&Utc))
        .unwrap_or_else(|_| Utc::now());
    format!(
        "FERRUM_NAVEE_DIAGNOSTICS_{}.json",
        stamp.format("%Y-%m-%d_%H%M%S")
    )
}

pub fn new_session_id() -> String {
    format!(
        "{}-{:08x}",
        Utc::now().format("%Y-%m-%dT%H:%M:%SZ"),
        random_u32()
    )
}

pub fn random_u32() -> u32 {
    let mut b = [0u8; 4];
    if getrandom::getrandom(&mut b).is_err() {
        // Fallback: time based. Only used for a session id, never for crypto.
        return (Utc::now().timestamp_subsec_nanos() ^ std::process::id()) as u32;
    }
    u32::from_le_bytes(b)
}

/// SHA-256 over a random salt and the address. The salt is not stored, so the
/// hash cannot be matched against a known address later.
pub fn hash_address(address: &str) -> String {
    let mut salt = [0u8; 16];
    let _ = getrandom::getrandom(&mut salt);
    let mut h = Sha256::new();
    h.update(salt);
    h.update(address.as_bytes());
    let digest = h.finalize();
    let mut out = String::with_capacity(64);
    for b in digest {
        use std::fmt::Write;
        let _ = write!(out, "{:02x}", b);
    }
    out
}

/// Show only the last three bytes of a Bluetooth address. Scan output is on
/// screen for a moment, but there is no reason to show the full address.
pub fn mask_address(address: &str) -> String {
    let parts: Vec<&str> = address.split(':').collect();
    if parts.len() == 6 {
        format!("••:••:••:{}:{}:{}", parts[3], parts[4], parts[5])
    } else {
        "••".to_string()
    }
}

/// Replace digits in a Bluetooth name. A name can contain a serial.
pub fn mask_name(name: &str) -> String {
    name.chars()
        .map(|c| if c.is_ascii_digit() { '•' } else { c })
        .collect()
}

fn opt<T: ToString>(v: &Option<T>) -> String {
    v.as_ref()
        .map(|x| x.to_string())
        .unwrap_or_else(|| "-".to_string())
}

pub fn summary(s: &Session) -> String {
    let mut out = String::new();
    out.push_str(&format!("Sitzung: {}\n", s.session_id));
    out.push_str(&format!("Quelle:  {}\n", s.source));
    if let Some(name) = &s.device.name {
        out.push_str(&format!("Geraet:  {}\n", name));
    }
    if let Some(rssi) = s.device.rssi {
        out.push_str(&format!("RSSI:    {} dBm\n", rssi));
    }
    let model = s
        .scooter
        .model_guess
        .clone()
        .unwrap_or_else(|| "unbekannt".to_string());
    out.push_str(&format!(
        "Modell:  {} (PID {}, Region {})\n",
        model,
        opt(&s.scooter.pid),
        opt(&s.scooter.region)
    ));
    if let Some(sn) = &s.scooter.serial_masked {
        out.push_str(&format!("Serie:   {}\n", sn));
    }
    out.push_str(&format!(
        "Firmware: Meter {} | Controller {} | BMS {}\n",
        opt(&s.firmware.meter),
        opt(&s.firmware.bldc),
        opt(&s.firmware.bms)
    ));
    out.push_str(&format!(
        "Modus:   {} (0x70) / {} (0x90)\n",
        opt(&s.params.drive_mode),
        opt(&s.live.drive_mode)
    ));
    out.push_str(&format!("Fehler:  {}\n", opt(&s.live.fault_code)));
    let soc = opt(&s.battery.soc);
    let mv = s
        .battery
        .pack_mv
        .map(|v| format!("{:.2} V", v as f64 / 1000.0))
        .unwrap_or_else(|| "-".to_string());
    let ma = s
        .battery
        .current_ma
        .map(|v| format!("{:.2} A", v as f64 / 1000.0))
        .unwrap_or_else(|| "-".to_string());
    out.push_str(&format!(
        "Akku:    {} % | {} | {} | SOH {} % | {} C | {} Zyklen\n",
        soc,
        mv,
        ma,
        opt(&s.battery.soh),
        opt(&s.battery.temp_c),
        opt(&s.battery.cycles)
    ));
    let tx = s.frames.iter().filter(|f| f.dir == "tx").count();
    let rx = s.frames.len() - tx;
    out.push_str(&format!(
        "Rahmen:  {} (TX {}, RX {})\n",
        s.frames.len(),
        tx,
        rx
    ));
    if !s.notes.is_empty() {
        out.push_str("Hinweise:\n");
        for n in &s.notes {
            out.push_str(&format!(" - {}\n", n));
        }
    }
    out
}

pub fn compare_table(diffs: &[Diff]) -> String {
    if diffs.is_empty() {
        return "Keine Unterschiede in den verglichenen Feldern.\n".to_string();
    }
    let w1 = diffs
        .iter()
        .map(|d| d.field.len())
        .max()
        .unwrap_or(5)
        .max(5);
    let w2 = diffs.iter().map(|d| d.a.len()).max().unwrap_or(1).max(1);
    let w3 = diffs.iter().map(|d| d.b.len()).max().unwrap_or(1).max(1);
    let mut out = String::new();
    out.push_str(&format!(
        "{:<w1$}  {:<w2$}  {:<w3$}\n",
        "Feld", "Sitzung A", "Sitzung B"
    ));
    out.push_str(&format!(
        "{}  {}  {}\n",
        "-".repeat(w1),
        "-".repeat(w2),
        "-".repeat(w3)
    ));
    for d in diffs {
        out.push_str(&format!("{:<w1$}  {:<w2$}  {:<w3$}\n", d.field, d.a, d.b));
    }
    out
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn export_name_uses_the_session_time() {
        assert_eq!(
            export_file_name("2026-12-13T22:17:00Z"),
            "FERRUM_NAVEE_DIAGNOSTICS_2026-12-13_221700.json"
        );
    }

    #[test]
    fn export_name_is_safe_for_a_bad_time() {
        let name = export_file_name("not a time");
        assert!(name.starts_with("FERRUM_NAVEE_DIAGNOSTICS_"));
        assert!(name.ends_with(".json"));
        assert!(!name.contains(' '));
    }
}
