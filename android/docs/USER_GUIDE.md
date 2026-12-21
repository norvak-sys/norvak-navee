# User guide

## 1. Dashboard

The dashboard shows:

- Bluetooth state. "Nicht geprüft" means the app has not scanned yet. The app
  never invents a state.
- Connection state. "Keine Verbindung" is normal until a diagnosis.
- Engine status and the four allowed read commands.
- The last saved session, if one exists.
- Buttons for a scan and for the offline demo.

## 2. Scan

1. Switch the scooter on.
2. Close the official NAVEE app on the phone. Only one app can hold the BLE
   connection.
3. Tap **Suche starten**. Grant the Bluetooth permission when asked.
4. The scan runs for 12 seconds. NAVEE names are sorted first and marked.
5. Tap a device to select it. The app does **not** connect automatically.

The list shows only part of the Bluetooth address and the signal strength.
Nothing is stored by the scan.

## 3. Diagnosis

1. With a device selected, tap **Diagnose starten**.
2. The app connects, discovers the service, enables notifications and sends four
   read requests, one after another:

   | Command | Content |
   |---|---|
   | `0x74` | serial number, PID, region |
   | `0x73` | meter, controller, BMS, screen, UWB firmware |
   | `0x70` | parameters, including the reported drive mode |
   | `0x72` | battery: charge, voltage, current, SOH, temperature, cycles |

3. It then listens passively for live reports for 5 seconds.
4. The session is saved locally and the result opens.

**Cancel** stops the current request and closes the connection. Leaving the app
also cancels the diagnosis. No diagnosis runs in the background.

If a reply is missing, the session still opens and lists the missing command
under "Kommunikationsfehler". A lost connection aborts the session with a clear
error.

## 4. Result

Every value has a badge:

- **EMPFANGEN**: the scooter sent the value.
- **ABGELEITET**: the app computed it, for example the model from the PID.
- **UNBEKANNT**: the frame did not contain the value.
- **SIMULIERT**: demo data only.

The frame list shows every TX and RX frame with time, command and hex. Masked
frames are marked. Masked hex has an invalid checksum on purpose; this is noted
in the session.

### Export

- **JSON speichern** opens the Android document picker. Pick a folder and
  confirm. Suggested name:
  `FERRUM_NAVEE_DIAGNOSTICS_2026-12-13_221700.json`.
- **Über Android teilen** opens the share sheet with the JSON file. Choose any
  app that accepts JSON, for example a file manager or a chat app. The app does
  not upload anything by itself.
- **Vorschau** shows the JSON before export. You can select and copy text.

Demo sessions use the prefix `DEMO_` and contain `"demo": true`.

## 5. History

- Sessions are stored only in the app's private storage.
- **ÖFFNEN** shows a saved session.
- **VERGLEICHEN** compares it with the next older session and shows changed
  fields. The older value is on the left.
- **LÖSCHEN** deletes one file; **ALLE LÖSCHEN** deletes every session.
- Backup and device transfer are disabled in the manifest.

## 6. Demo

Tap **Demo ohne Roller**. The scanner opens with one synthetic device,
`NAVEE DEMO (simuliert)`. Select it and tap **Demo-Diagnose starten**. The
diagnosis screen runs six simulated stages, then shows the result built by the
same Rust demo path. The scanner, diagnosis and result are marked as simulated;
the source is `demo`, and the JSON has `"demo": true`. No Bluetooth connection
is opened. Use it to check the UI and the export without a scooter.

## 7. Settings and information

- App, engine and schema versions.
- Safety concept, privacy text and licenses.
- Export format and **Export-Cache leeren**. That removes only the last shared
  file; saved sessions stay.
- "Alle gespeicherten Sitzungen löschen".

## 8. Problems

| Message | Meaning |
|---|---|
| "Bluetooth ist aus" | Switch Bluetooth on, then start the scan again. |
| "Berechtigung fehlt" | Grant the permission; the scan button asks again. |
| "Kein NAVEE-Roller gefunden" | Scooter off, out of range, or the official app still holds the link. |
| "Schreibmerkmal b002 nicht gefunden" | The device is not a compatible NAVEE scooter. Nothing was written. |
| "Zeitüberschreitung" | The scooter did not answer. Move closer and retry. |
| "Verbindung getrennt" | The scooter dropped the link. The session aborted safely. |

Report a problem with the exported JSON, the app version, the phone model and
the Android version. See [BUG_REPORT.md](BUG_REPORT.md).

## 9. What the app cannot do

It cannot flash, patch, unlock, change speed or mode, start the motor, change
the BMS or region, or bypass authentication. It has no free-form command input.
This is deliberate.
