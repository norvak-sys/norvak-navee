# Third-party notices

FERRUM NAVEE bundles or links the following unmodified components. The full
dependency graph is pinned in `ferrum-navee/Cargo.lock` and in the Gradle
dependency declarations.

## Rust (native engine)

| Component | Version | License |
|---|---|---|
| anyhow | 1.0.105 | MIT OR Apache-2.0 |
| chrono | 0.4.46 | MIT OR Apache-2.0 |
| getrandom | 0.2.17 | MIT OR Apache-2.0 |
| jni | 0.21.1 | MIT OR Apache-2.0 |
| serde | 1.0.230 | MIT OR Apache-2.0 |
| serde_json | 1.0.157 | MIT OR Apache-2.0 |
| sha2 | 0.10.9 | MIT OR Apache-2.0 |
| thiserror | 1.0.69 | MIT OR Apache-2.0 |
| clap | 4.6.10 | MIT OR Apache-2.0 (CLI only) |
| btleplug | 0.13.5 | MIT (CLI only) |
| futures | 0.3.34 | MIT OR Apache-2.0 (CLI only) |
| tokio | 1.54.2 | MIT (CLI only) |

Transitive Rust dependencies use MIT, Apache-2.0, BSD-3-Clause, Zlib,
Unlicense, or Unicode-3.0. `cargo metadata` shows no copyleft license.

## Android

| Component | License |
|---|---|
| AndroidX Core, Activity, Lifecycle | Apache-2.0 |
| Jetpack Compose (UI, Material 3, Animation) | Apache-2.0 |
| Kotlin standard library and coroutines | Apache-2.0 |
| Android NDK / LLVM runtime | Apache-2.0 with LLVM exception |
| Gradle and Android Gradle Plugin | Apache-2.0 |

## Not included

- No NAVEE firmware, no OTA image, no proprietary NAVEE file.
- No source code or artwork from `nv-unlock` (CC BY-NC-ND 4.0).
- No source code or artwork from `nv-lb-edition` (PolyForm Noncommercial 1.0.0).
- No third-party logos.

## License texts

The MIT text for this project is in [LICENSE](../LICENSE). Apache-2.0 and the
other licenses are available from the respective upstream projects and from
the artifacts in the local Gradle/Cargo caches. When distributing an APK, ship
this notice and the MIT license with it.
