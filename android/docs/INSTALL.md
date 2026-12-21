# Install

## Requirements

- Android 8.0 (API 26) or newer.
- A 64-bit ARM phone (`arm64-v8a`). The APK has no x86 build.
- Bluetooth LE.
- About 20 MB free space (APK 10.8 MB plus sessions).

The app has **no INTERNET permission**. It works fully offline.

## Install from a file

1. Copy `FERRUM_NAVEE_v0.1.0-alpha.apk` to the phone.
2. Open it in a file manager.
3. Android asks once to allow "install unknown apps" for that file manager.
   Allow it, then tap the APK again.
4. Confirm the install.

No computer and no ADB are required.

## Install with ADB (optional)

```bash
adb install -r FERRUM_NAVEE_v0.1.0-alpha.apk
```

If a build with a different signature is installed:

```bash
adb uninstall com.ferrumindustries.navee
adb install FERRUM_NAVEE_v0.1.0-alpha.apk
```

## First start

1. The app opens the dashboard. The engine status is read from the native
   library. If it says "nicht verfügbar", the APK is damaged; reinstall.
2. Tap **Fahrzeug suchen**.
3. Grant the Bluetooth permissions. On Android 11 and older, the location
   permission is required by Android for a BLE scan; the app does not store
   location data.
4. Switch the scooter on and close the official NAVEE app. BLE allows only one
   central connection at a time.

## Update

Install the new APK over the old one. The debug signature must match. Sessions
stay in app storage. Uninstalling removes them; export first if you need them.

## Verify the file

```bash
sha256sum FERRUM_NAVEE_v0.1.0-alpha.apk
# 49c21256ce4bed302f88bee62e736bd8ccbf92933b748573ebd92b288ca2b4df
```

The documented hash belongs to the local debug build. A rebuild changes it.

## Signing warning

This APK is signed with the standard Android debug certificate. It is for
testing only. Do not distribute it as a production release.
