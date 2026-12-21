# Compatibility

## Android

| Android | API | Status |
|---|---|---|
| 8.0 – 11 | 26–30 | Built; no per-version validation |
| 12 – 15 | 31–35 | Built; no per-version validation |
| 16+ | 36 | Not targeted |

- `minSdk` 26, `targetSdk` 35, `compileSdk` 35.
- ABI: `arm64-v8a` only. No x86/x86_64 emulator build.
- The app needs Bluetooth LE (`android.hardware.bluetooth_le` is declared as not
  required, so installation is possible on a device without BLE; the app then
  reports "kein Bluetooth LE").
- A phone with Android 12+ must grant "Nearby devices"; Android 11 and older
  must grant location for the scan. The app requests this at the scan.

The APK was built and validated statically. One live read-only diagnosis ran on
a physical phone with an XT5 Max. No emulator run was done. The exact Android
version, repeatability and per-version behavior are not documented.

## Scooter

| Device | Status |
|---|---|
| NAVEE XT5 Max (PID 2529) | Protocol supported; **one live read diagnosis** (2026-12-13); repeatability open |
| NAVEE XT5 Pro (PID 2416) | Protocol supported; **no live test** |
| Other NAVEE models on the same `d0ff`/`b002`/`b003` service | Expected, **unverified** |
| Other brands or services | Not supported |

Requirements on the scooter:

- Switched on and in range.
- Not connected to the official app or another phone. BLE allows one central at
  a time.
- Service `0000d0ff-3c17-d293-8e48-14fe2e4da212`, write characteristic
  `b002`, notify characteristic `b003`.

The `0x73` firmware layout is not stable on every build. The app keeps the raw
bytes and every printable block; an unknown layout is marked, not guessed.

## Phone app / tooling

- Windows CLI: same schema `ferrum-navee/1`; `ferrum-navee import <file>` and
  `compare` read Android sessions. Tested with the Android demo output.
- Android sessions are imported on a PC with `ferrum-navee import` and can be
  compared there. The app itself has no file-import dialog.
- JSON is UTF-8, pretty-printed, and contains only masked personal data.

## Not tested

- Repeatability of the live BLE connection, MTU handling across phones, and
  notification fragmentation across firmware builds.
- Rotation, process death, Bluetooth off/on during a session.
- Samsung/Xiaomi/Huawei background restrictions.
- Doze and screen-off behavior (the diagnosis stops on background by design).

## Not validated

- Full hardware and semantic validation of all reported values.
- Gear 4 / mode 4. The live read diagnosis did not prove a working mode 4.
- Continuous live telemetry; no `0x90` data was present in the live export.
- Other NAVEE models and other phones.
