# Changelog

All notable changes to FERRUM NAVEE Mobile Diagnostics.

## 0.1.1-alpha — Android hardware validation (R07)

- A local debug build completed four read-only sessions on a physical Android phone with a NAVEE XT5 Max. Each session returned four diagnostic replies and produced a JSON export.
- The reported mode is an observed diagnostic value, not proof of the controller state. Continuous live telemetry was not observed.
- This entry records a test milestone, not a release. The APK and raw test evidence are not included.

## 0.1.0-alpha — 2026-12-13

First Android build.

### Added

- Kotlin + Jetpack Compose app `com.ferrumindustries.navee`.
- Rust engine on Android through JNI, reusing the Windows protocol core.
- Manual BLE scan with NAVEE highlighting; no auto-connect.
- Read-only diagnosis with `0x70`, `0x72`, `0x73`, `0x74` and passive live data.
- Local session history, JSON export, share sheet and preview.
- Offline demo with clearly marked synthetic data.
- Privacy masking for serial, Bluetooth name, address and unknown frames.
- Single-session lifecycle with timeouts, cancel and disconnect.
- 28 Android unit tests, 44 Rust tests and a host JNI smoke test.
- Installable debug APK for `arm64-v8a`.

### Changed

- Session schema extended additively: `comm_errors`, `duration_ms`, `demo`,
  `app.engine_version`, and `cmd` on RX frames.
- Windows CLI gained `import` for validation of Android sessions.
- Unknown RX payloads are zeroed before saving.

### Known limits

- One live read-only diagnosis on an XT5 Max; no emulator run and no full
  hardware/semantic validation.
- Debug signing only.
- No public release; full validation, release signing and license review remain
  open.
