//! Data model of one scooter snapshot.

use serde::{Deserialize, Serialize};

#[derive(Debug, Clone, Default, Serialize, Deserialize)]
pub struct AppInfo {
    #[serde(default)]
    pub name: String,
    #[serde(default)]
    pub version: String,
    #[serde(default)]
    pub os: String,
    /// Version of the Rust protocol engine. Added in phase 03; older
    /// sessions do not have it.
    #[serde(default, skip_serializing_if = "String::is_empty")]
    pub engine_version: String,
}

#[derive(Debug, Clone, Default, Serialize, Deserialize)]
pub struct DeviceInfo {
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub name: Option<String>,
    /// SHA-256 of a random per-session salt plus the address. The salt is not stored.
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub address_hash: Option<String>,
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub rssi: Option<i16>,
}

#[derive(Debug, Clone, Default, Serialize, Deserialize)]
pub struct Scooter {
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub pid: Option<String>,
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub model_guess: Option<String>,
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub region: Option<String>,
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub serial_masked: Option<String>,
}

/// A small, honest model table. Unknown PIDs stay unknown.
pub fn model_for_pid(pid: &str) -> Option<&'static str> {
    Some(match pid {
        "2416" => "XT5 Pro",
        "2443" => "XT5 Ultra",
        "2529" => "XT5 Max",
        "2538" => "UT5 Max",
        "2543" => "NT5 Max",
        "2585" => "UT5 Ultra X",
        "2509" => "N65i II",
        "2345" => "ST3 Pro",
        "2402" => "GT3",
        "2418" => "GT3 Max",
        _ => return None,
    })
}
