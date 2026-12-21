//! Ferrum NAVEE Diagnostics - read-only BLE diagnostics for NAVEE scooters.
//!
//! The library has no write path. It can build only the four read frames
//! (0x70, 0x72, 0x73, 0x74) and decode what the scooter sends back.
//!
//! The same crate is used by the Windows CLI (`cli` feature) and by the
//! Android app (`jni` feature). The Android app talks to it only through the
//! JSON bridge in [`bridge`]; the thin JNI layer is in [`jni_bridge`].

#[cfg(feature = "cli")]
pub mod ble;
pub mod bridge;
pub mod demo;
#[cfg(feature = "jni")]
pub mod jni_bridge;
pub mod model;
pub mod proto;
pub mod report;
pub mod session;

pub const APP_NAME: &str = "ferrum-navee";
pub const APP_VERSION: &str = env!("CARGO_PKG_VERSION");
pub const SCHEMA: &str = "ferrum-navee/1";
