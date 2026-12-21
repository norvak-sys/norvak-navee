# NORVAK NAVEE — Mobile Diagnostics

Android companion to the Windows CLI. It reads a NAVEE scooter over Bluetooth LE
and saves the result as JSON. It sends **only** the read commands `0x70`, `0x72`,
`0x73` and `0x74`.

- Build documented in this repository: **0.1.0-alpha**
- Latest hardware validation: **0.1.1-alpha** (local debug build; see Status)
- Application ID: `com.ferrumindustries.navee`
- Platform: Android 8.0 (API 26) and newer, `arm64-v8a`
- Distribution: local debug APK; no store release

NORVAK NAVEE is an independent diagnostic tool. It is not an official NAVEE
product. NAVEE is a trademark of its owner; the name is used only to say which
scooters the app can read.

## APK (0.1.0-alpha)

| Item | Value |
|---|---|
| File | `dist/FERRUM_NAVEE_v0.1.0-alpha.apk` |
| Size | 11,579,676 bytes (11.04 MiB) |
| SHA-256 | `49c21256ce4bed302f88bee62e736bd8ccbf92933b748573ebd92b288ca2b4df` |
| Signing | Android debug certificate only, **not for production** |
| Native ABI | `arm64-v8a` only |
| minSdk / targetSdk | 26 / 35 |
| 16 KB page alignment | yes, verified with `zipalign -c -P 16` |

The APK was built and structurally checked. It was installed on a physical
Android phone and used for one live read-only diagnosis against a NAVEE XT5 Max
on 2026-12-13. Serial/PID/region, firmware, parameters and battery data were
read, and the JSON export succeeded. Four request-response pairs completed with
no communication error. Repeatability and full semantic validation remain open.
The APK, live export and screenshots remain in the local workspace and are not
part of this repository.

## What it does

- Manual BLE scan; NAVEE names are highlighted.
- One read-only diagnosis: serial/PID/region, firmware, parameters, battery and
  a passive live window.
- Local session history, JSON export through the Android document picker, share
  through the Android share sheet, and a JSON preview.
- Offline demo with synthetic data, marked as simulated everywhere.
- No cloud, no telemetry, no analytics, no ads, no accounts, no INTERNET
  permission.

## Safety

- The Rust engine builds the only allowed frames. Kotlin never builds a frame.
- Every TX frame in the session is checked again against the allowlist.
- No flash, no firmware patch, no speed or mode change, no motor, brake, BMS or
  region command, no authentication bypass, no free-form hex.
- One diagnosis and one connection at a time. Every BLE operation has a timeout.
  Cancellation and every error path close the GATT link.
- A missing reply is an error entry, not a crash.

See [SECURITY.md](docs/SECURITY.md).

## Build (short)

```bash
# once: portable JDK 17 + Android SDK 35 + NDK 27 + Gradle 8.11
bash scripts/fetch-toolchain.sh

export JAVA_HOME=/path/to/jdk
export ANDROID_HOME=/path/to/sdk
export ANDROID_NDK_HOME=$ANDROID_HOME/ndk/27.2.12479018
export GRADLE_USER_HOME=/path/to/gradle-home

gradle :app:testDebugUnitTest :app:lintDebug :app:assembleDebug
```

Cargo builds the arm64 library through the Gradle task `cargoBuildArm64`.
Full details: [docs/BUILD.md](docs/BUILD.md).

## Documentation

- [Install](docs/INSTALL.md)
- [User guide](docs/USER_GUIDE.md)
- [Build](docs/BUILD.md)
- [Privacy](docs/PRIVACY.md)
- [Security](docs/SECURITY.md)
- [Licenses](docs/LICENSES.md) and [third-party notices](docs/THIRD_PARTY_NOTICES.md)
- [Compatibility](docs/COMPATIBILITY.md)
- [Known limitations](docs/KNOWN_LIMITATIONS.md)
- [Report a bug](docs/BUG_REPORT.md)
- [JSON schema](docs/JSON_SCHEMA.md)
- [Changelog](CHANGELOG.md)

Research reports remain in the local workspace and are not part of this repository.

## Status

- **0.1.0-alpha:** One read-only hardware session on an XT5 Max confirmed the initial diagnosis and JSON export.
- **0.1.1-alpha (R07):** Four read-only sessions on a physical Android phone with a NAVEE XT5 Max each returned four diagnostic replies and produced a JSON export. This confirms repeatability for that setup.
- **Still open:** Continuous live telemetry was not observed. Reported mode values do not establish the controller state. This is not a public release; the newer APK and raw test evidence are not in this repository.
