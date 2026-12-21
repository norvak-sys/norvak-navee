# Report a bug

Do not open a public security report with an exploit. See
[SECURITY.md](SECURITY.md) first.

## What to include

- App version (Settings → Anwendung).
- Android version and phone model.
- Scooter model, PID and firmware versions (from the exported JSON).
- What you did, what you expected, what happened.
- The exported JSON session. It is already masked: the serial is partial, the
  Bluetooth address is only a salted hash, and unknown frames are zeroed.

## How to export

1. Open the session in the app.
2. Tap **JSON speichern** or **Über Android teilen**.
3. Attach the file. Demo files start with `DEMO_`; do not send a demo as a real
   report.

## Do not include

- Full serial number or a photo of the label.
- Account ID, tokens, HCI logs with personal data.
- Firmware images. Do not redistribute proprietary binaries.
- A public proof of concept before the owner has reviewed it.

## Where

Use the project owner's issue channel when it exists. Until a public repository
is approved, send the report directly to the project owner with the subject
`FERRUM NAVEE 0.1.0-alpha`.

## What happens next

The session is compared with a second read and, if needed, with the CLI:

```bash
ferrum-navee import report.json
ferrum-navee compare before.json after.json
```

A reproducible difference in a read-only field is a bug. A missing reply is
usually a connection problem, not a protocol bug.
