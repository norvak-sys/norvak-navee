# License overview

## This app

The source code of FERRUM NAVEE Mobile Diagnostics is licensed under the **MIT
License**. See [LICENSE](../LICENSE). Copyright (c) 2026 FERRUM INDUSTRIES.

The name FERRUM, the FERRUM wordmark and the geometric app icon are original
work. No NAVEE logo, artwork or protected design element is used.

## Rust engine

The engine is part of the same MIT-licensed project. Its dependencies are
permissive:

| Crate | License |
|---|---|
| anyhow, chrono, getrandom, jni, serde, serde_json, sha2, thiserror, clap, futures, tokio | MIT OR Apache-2.0 |
| btleplug (Windows CLI only) | MIT |

`cargo metadata` reports only permissive families across the dependency tree:
MIT, Apache-2.0, BSD-3-Clause, Zlib, Unlicense, Unicode-3.0. No GPL, LGPL, AGPL
or other copyleft license was found.

## Android

| Component | License |
|---|---|
| Kotlin | Apache-2.0 |
| AndroidX / Jetpack Compose | Apache-2.0 |
| Android NDK | Apache-2.0 |
| Gradle | Apache-2.0 |

Apache-2.0 requires keeping the license and any upstream NOTICE. The dependency
artifacts are unmodified. See [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md).

## Third-party project snapshots in this workspace

Two inspected projects have restrictive licenses:

- `sources/nv-unlock`: **CC BY-NC-ND 4.0**. No derivatives, no commercial use.
- `sources/nv-lb-edition`: **PolyForm Noncommercial 1.0.0** with additional
  rename, origin-notice and noncommercial terms.

**No source code, no assets, no icons and no firmware from these projects were
copied into FERRUM NAVEE.** The app is an independent implementation. Protocol
facts (frame format, command numbers, UUIDs) were used for interoperability and
are documented in the analysis reports. The `sources/` and `firmware/` paths are
local workspace artifacts and are not part of this repository.

## Scope of this source distribution

This source tree excludes third-party snapshots, proprietary firmware, private analysis reports, hardware captures and APKs. The MIT grant covers original project code only. NAVEE is used to identify compatible scooters. No trademark or patent clearance is claimed.
