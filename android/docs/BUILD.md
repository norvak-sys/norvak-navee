# Build

## Toolchain used for this APK

| Tool | Version |
|---|---|
| JDK | Temurin 17.0.21.1 |
| Gradle | 8.11.1 |
| Android Gradle Plugin | 8.7.3 |
| Kotlin / Compose compiler | 2.0.21 |
| Compose BOM | 2024.12.01 |
| Android SDK | 35 (build-tools 35.0.0, 34.0.0 also installed by AGP) |
| Android NDK | 27.2.12479018 |
| Rust | 1.100.1 |
| Rust target | `aarch64-linux-android` (min API 26) |

The machine used for this build had no JDK, SDK, NDK or Gradle. They were
installed **portably** into a temp folder; no system-wide change was made.
`scripts/fetch-toolchain.sh` downloads the same versions without admin rights:

```bash
bash scripts/fetch-toolchain.sh
# default target: /tmp/ferrum-tc
```

Set `FERRUM_TC` to use another folder. The script accepts the SDK licences and
installs platform-tools, `platforms;android-35`, `build-tools;35.0.0` and
`ndk;27.2.12479018`.

## Environment variables

Use native (Windows) paths when Gradle runs on Windows. In Git Bash:

```bash
export JAVA_HOME=$(cygpath -m /tmp/ferrum-tc/jdk)
export ANDROID_HOME=$(cygpath -m /tmp/ferrum-tc/sdk)
export ANDROID_NDK_HOME=$(cygpath -m /tmp/ferrum-tc/sdk/ndk/27.2.12479018)
export GRADLE_USER_HOME=$(cygpath -m /tmp/ferrum-tc/gradle-home)
export PATH="/tmp/ferrum-tc/gradle/bin:$PATH"
```

`ANDROID_NDK_HOME` must point to the NDK, not to the SDK. If it is missing,
Gradle fails with a clear message before Cargo runs.

## Commands

```bash
# Rust checks (run in the ferrum-navee folder)
cargo fmt --check
cargo check
cargo check --no-default-features --features jni
cargo clippy --all-targets --all-features -- -D warnings
cargo test
cargo build --release

# Android checks and APK (run in ferrum-navee/android)
gradle :app:testDebugUnitTest
gradle :app:lintDebug
gradle :app:assembleDebug

# JNI entry points on the host (Windows DLL + JVM)
bash scripts/jni-smoke.sh
```

The APK lands in `app/build/outputs/apk/debug/app-debug.apk`. Copy it to
`dist/FERRUM_NAVEE_v0.1.0-alpha.apk` if you want the documented file name.

## How the native library is built

`app/build.gradle.kts` registers `cargoBuildArm64`:

```text
cargo build --release --target aarch64-linux-android \
  --no-default-features --features jni
```

The task sets the NDK `clang.exe` as linker and passes the target API and
sysroot through `RUSTFLAGS`. `preBuild` depends on `copyRustLib`, which copies
`libferrum_navee.so` into `build/rustJniLibs/arm64-v8a`. The source tree stays
clean.

Pinned:
- `Cargo.lock` for the Rust engine.
- Gradle 8.11.1 and plugin versions in `build.gradle.kts`.
- Compose BOM. AndroidX versions are fixed literals.

The build is reproducible on the same toolchain. It is not bit-for-bit
reproducible across machines: timestamps and the debug signing certificate
differ.

## Signing

Only the Android debug certificate is used. Its SHA-256 is
`f1e126f24373f0108d955d4c0428f0149263c059d6de97cc29810afc6f958cc6`
(DN `CN=Android Debug`). Do **not** publish this APK as a production build.
A release key needs a separate, approved signing setup; none was created.

## No system-wide changes

- The SDK, NDK, JDK and Gradle live in a temp folder.
- `rustup target add aarch64-linux-android` adds a Rust standard library
  component to the user's Rust installation. Remove it with
  `rustup target remove aarch64-linux-android`.
- Gradle writes to `GRADLE_USER_HOME` (set to the temp folder above).

## Troubleshooting

| Symptom | Cause and fix |
|---|---|
| `Android NDK not found` | `ANDROID_NDK_HOME` unset or points to SDK; set the NDK path. |
| `ld.lld: cannot open crtbegin_so.o` | Sysroot path is a Unix `/tmp` path; pass a Windows path (`cygpath -m`). |
| `cargo: could not find Cargo.toml` | Wrong project folder; the Gradle task expects `ferrum-navee/` one level above `android/`. |
| Lint `WrongConstant` | Compile SDK 35 returns `BluetoothStatusCodes`; use the constant, not `0`. |
| `SDK location not found` | `ANDROID_HOME` not set or not a native path. |
