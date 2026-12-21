# Security

## Design goal

The app is a read-only diagnostic instrument. It must not be able to change a
vehicle setting, even if the UI is misused.

## Read-only guarantees

1. **One frame builder.** The Rust function `read_frame` accepts only `0x70`,
   `0x72`, `0x73` and `0x74`. Kotlin has no frame builder.
2. **One TX validation.** Before a session is built, every TX frame is compared
   with the exact allowed bytes. A foreign TX frame rejects the whole session.
3. **One GATT write path.** `GattLink.write` sends a byte array that came from
   `Engine.readFrame`. There is no free-form hex input and no other write call.
4. **BLE descriptor write.** Enabling notifications writes the standard CCCD
   descriptor (`2902`). This is BLE configuration, not a vehicle command.
5. **No forbidden features.** There is no code for flashing, OTA, firmware
   patching, speed, drive mode, motor, brake, BMS, region, account binding or
   authentication.
6. **No network.** No `INTERNET` permission.

This document is the current security summary. The historical static audit
remains in the local workspace and is not part of this repository.

## Failure handling

- Connect 20 s, service discovery 10 s, CCCD 5 s, MTU 5 s, write 5 s, reply 3 s.
- A missing reply becomes a communication error.
- A lost connection aborts the session.
- Cancel, error, background and process end all close the GATT link.
- Only one diagnosis and one connection exist at a time.
- A panic in native code is caught and returned as a JSON error; it never
  crosses the FFI boundary.

## Attack surface

- One exported activity (the launcher). It reads no intent extras.
- A non-exported `FileProvider` for the share cache.
- JNI functions take strings and byte arrays and return JSON. Inputs are
  length-limited; frames are checksum-validated.
- No deep links, no services, no receivers, no background scan, no WebView.

## Non-goals

The app does not protect against a rooted phone, a modified APK, a compromised
operating system, a malicious Bluetooth device or a modified Rust build. It also
does not protect the scooter from other tools.

## Reporting a vulnerability

Do not publish an exploit before the project owner has reviewed it. Send:

- app version and APK hash,
- Android version and phone model,
- the exact steps,
- the smallest relevant JSON or log excerpt (sessions are already masked).

Do not attach a full serial number, an HCI log with account data, or firmware
images.

## Legal and safety notice

Use the app on your own vehicle. Reading data does not change it. Never use a
diagnostic tool while riding. Raising a speed limit can void the operating
permit (ABE) and insurance cover; this app has no function to do that.
