<p align="center">
  <img src="https://raw.githubusercontent.com/norvak-sys/.github/main/profile/assets/norvak-banner.png" alt="NORVAK" width="100%">
</p>

# NORVAK NAVEE Diagnostics

Inspect scooter firmware and battery reports over Bluetooth Low Energy, or replay a saved session offline. A shared Rust library powers the Windows CLI and the [Android app](android/README.md).

This independent project is unaffiliated with NAVEE. The name identifies compatible hardware. The CLI executable and Android application ID retain their original names for compatibility.

## Hardware coverage

The [XT5 Max test record](android/docs/COMPATIBILITY.md) describes four successful read sessions with a local Android 0.1.1-alpha build. The checked-in Android source documents 0.1.0-alpha. Continuous live telemetry and the meaning of individual mode values remain unverified. Try the Android demo without a scooter using synthetic data.

## Windows CLI

The tool sends **only** four read commands: `0x70`, `0x72`, `0x73`, `0x74`.
It has no write path, no firmware update and no authentication. It cannot
change a speed limit, a mode or a battery setting.

## Build

```bash
cargo build --release
cargo test
```

The binary is `target/release/ferrum-navee.exe`.

## Use

```bash
# list scooters in range
ferrum-navee scan --seconds 8

# read one scooter and save a session
ferrum-navee read --scan 8 --listen 8 --out session.json

# build a session from a saved capture (JSON or text with hex frames)
ferrum-navee replay capture.txt --out session.json

# compare two sessions
ferrum-navee compare before.json after.json

# decode one frame
ferrum-navee decode 55aa00730d00333032333030313333333234d7fefd
```

Before a read, switch the scooter on and disconnect any phone app. BLE allows
only one central at a time.

## What it reads

| Command | Content |
|---|---|
| `0x74` | serial number, PID, region |
| `0x73` | firmware versions (meter, controller, BMS, screen, UWB) |
| `0x70` | parameters, including the drive mode at offset 26 |
| `0x72` | battery: charge, voltage, current, SOH, temperature, cycles |
| `0x90`/`0x91`/`0x92` | live reports, passive only |

## Privacy

- The serial number is masked. The PID and the region stay visible.
- The `0x74` frame in the log is masked too. Its checksum is then invalid.
- The Bluetooth address is stored only as a SHA-256 hash with a random salt.
  The salt is not stored. The scan shows only the last three bytes.
- Digits in the Bluetooth name are masked.
- No account ID is read, and no authentication is used.

## Connection safety

- Connect, service discovery, subscribe and every read request have a timeout.
- The tool disconnects on success and on every error path.
- A missing reply is a warning, not a crash.
- The GATT write is only the carrier for a read request. Its bytes come from
  the allowlist, and there is no other write path.

## Limits

- The `0x73` layout is not stable on every firmware. The tool keeps the raw
  bytes and every printable 4-byte block. Check the raw hex if a version
  looks wrong.
- A native tool still uses the Windows BLE stack. A connection can fail.
- The tool does not measure speed. It reads what the scooter reports.

## Safety

This tool is for diagnosis only. It does not flash and does not unlock.
Use the tool only on your own vehicle.

## Contributing

Start with [known limitations](android/docs/KNOWN_LIMITATIONS.md) and the [bug report guide](android/docs/BUG_REPORT.md). Include the platform, firmware version and steps to reproduce. Use synthetic fixtures in public reports. Keep device identifiers, raw captures and exports private.

## License

Original code is available under the [MIT License](LICENSE). See [third-party notices](android/docs/THIRD_PARTY_NOTICES.md) and [distribution notes](android/docs/LICENSES.md).
