# Privacy

FERRUM NAVEE is built privacy-first. It has no network permission and no
automatic data transfer.

## What is processed

| Data | Where it lives | Exported |
|---|---|---|
| Bluetooth name | memory; digits masked before saving | masked |
| Bluetooth address | memory; **never** saved in clear text | only a salted SHA-256 hash |
| RSSI | session file | yes |
| PID, region | session file | yes |
| Serial number | session file, masked | masked |
| Firmware versions | session file | yes |
| Parameters, battery, live values | session file | yes |
| Protocol frames | session file; `0x74` and unknown replies masked | masked |
| Communication errors, notes | session file | yes |
| Timestamps, app/engine version | session file | yes |

Not collected: account ID, tokens, passwords, contacts, location, advertising
ID, device identifiers, usage analytics, crash reports.

## Masking rules

- Serial: the first five characters (family and PID) and the region at
  positions 8–10 stay. All other characters become `•`.
- The `0x74` raw frame is masked the same way. Its checksum becomes invalid on
  purpose; the session carries a note.
- Unknown RX commands: the header and length stay, the payload is set to zero
  and the frame is marked `redacted`. An unknown block could contain a key, a
  token or a binding code.
- Bluetooth address: SHA-256 over a random 16-byte salt plus the address. The
  salt is not stored, so the hash cannot be matched against a known address.
- Bluetooth name: digits become `•` before saving.

## Where data is stored

- `filesDir/sessions/*.json` in the app's private storage.
- Android backup and device transfer are excluded in the manifest
  (`allowBackup="false"`, `data_extraction_rules.xml`).
- No database, no preferences with personal data, no cache of sessions.

## Export and share

- The user starts every export. There is no automatic upload.
- **Save** uses the Android Storage Access Framework.
- **Share** writes one file to `cacheDir/exports/`, exposes it through a
  non-exported `FileProvider`, and opens the system share sheet. Older export
  files are deleted first.
- The JSON preview shows exactly what will be exported.

## Deletion

- Delete one session: history row → **LÖSCHEN**.
- Delete all: history or settings → **ALLE LÖSCHEN**. This removes every session
  file and clears the dashboard's last-session view.
- Uninstalling the app removes its private storage.

## No network

The manifest has no `INTERNET` permission. The app cannot send data anywhere,
even if a library tried. The only radio use is Bluetooth LE, and only after a
user action.

## Permissions

| Android | Permission | Why |
|---|---|---|
| 12+ | `BLUETOOTH_SCAN` | find scooters; `neverForLocation` is set |
| 12+ | `BLUETOOTH_CONNECT` | connect and read |
| 8–11 | `BLUETOOTH`, `BLUETOOTH_ADMIN` | install-time BLE access |
| 8–11 | `ACCESS_FINE_LOCATION` | Android requires it for a BLE scan; the app does not read or store location |

## Limits

- A Bluetooth name can contain letters from a serial. Only digits are masked.
- Each hash uses a fresh random salt that is not stored. Two sessions from the
  same scooter therefore have different hashes and cannot be correlated by
  address.
- Unknown values stay unknown and are shown that way. The app does not invent
  defaults.
- The exported file is only as private as the place the user saves or sends it.
