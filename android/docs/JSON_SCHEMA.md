# FERRUM NAVEE session JSON

Schema: `ferrum-navee/1`
Encoding: UTF-8, pretty-printed
Producer: Android app `FERRUM NAVEE` or Windows CLI `ferrum-navee`

The file is one session object. A reader must ignore unknown fields and treat a
missing optional field as unknown. Additive fields do not bump the schema
version; a breaking change would use a new schema string.

## Top level

| Field | Type | Required | Meaning |
|---|---|---|---|
| `schema` | string | yes | always `ferrum-navee/1` |
| `session_id` | string | yes | timestamp plus random suffix |
| `started_at` | string | yes | RFC 3339 UTC |
| `source` | string | yes | `live`, `demo`, `replay`, `android` |
| `app` | object | yes | producer |
| `device` | object | yes | BLE device, masked |
| `scooter` | object | yes | identity |
| `firmware` | object | yes | decoded firmware |
| `params` | object | yes | decoded `0x70` parameters |
| `battery` | object | yes | decoded `0x72` battery |
| `live` | object | yes | merged `0x90`/`0x91`/`0x92` values |
| `frames` | array | yes | TX and RX frames |
| `comm_errors` | array of strings | no | missing or invalid replies |
| `timeline` | array of strings | no | ordered frame/error log of the diagnosis |
| `duration_ms` | number | no | diagnosis duration |
| `demo` | boolean | no | true only for synthetic data |
| `notes` | array of strings | yes | human-readable hints |

## `app`

| Field | Type | Meaning |
|---|---|---|
| `name` | string | `ferrum-navee` (CLI) or `FERRUM NAVEE` (Android) |
| `version` | string | app version, e.g. `0.1.0-alpha` |
| `os` | string | `android`, `windows`, `linux`, `macos` |
| `engine_version` | string | Rust engine version (optional) |

## `device`

| Field | Type | Meaning |
|---|---|---|
| `name` | string | Bluetooth name, digits masked |
| `address_hash` | string | 64 hex chars: SHA-256 of salt + address; salt not stored |
| `rssi` | number | signal at connection time |

## `scooter`

| Field | Type | Meaning |
|---|---|---|
| `pid` | string | four digits from the serial |
| `model_guess` | string | model table lookup, derived |
| `region` | string | two letters from the serial |
| `serial_masked` | string | partial serial with `•` |

## `firmware`

`meter`, `bldc`, `bms`, `screen`, `uwb`: four-character blocks, all optional.
`raw_hex` is the raw `0x73` payload. `blocks` lists every printable 4-byte
block. The layout is not stable on every build.

## `params` (selection)

`lock`, `cruise`, `unit`, `start_speed`, `custom_limit`, `custom_limit_on`,
`max_speed_param`, `drive_mode`, `tcs`, `eco`, `break_speed`, `slope_assist`,
`long_range`, `raw_hex`. All optional. `0x70` offset 26 is the reported drive
mode.

## `battery`

`soc` (%), `pack_mv` (mV), `current_ma` (signed mA), `soh` (%), `temp_c` (°C),
`cycles`, `raw_hex`. All optional.

## `live`

`speed_kmh`, `drive_mode`, `fault_code`, `soc`, `range_km`, `lock`, `pack_mv`,
`current_ma`. All optional. `0x90` has no speed; `0x91`/`0x92` are needed.

## `frames`

| Field | Type | Meaning |
|---|---|---|
| `t_ms` | number | milliseconds from diagnosis start |
| `dir` | string | `tx` or `rx` |
| `cmd` | number | command byte (TX always; RX since 0.1.0-alpha) |
| `hex` | string | full frame bytes |
| `redacted` | boolean | true if bytes were masked |

Rules:

- TX frames can only be the four read requests. The Android bridge rejects any
  other TX frame when it builds the session.
- RX frames are checksum-validated before they enter a session. Invalid frames
  become entries in `comm_errors`.
- `0x74` RX payload is masked. The checksum in `hex` is then invalid on purpose.
- Unknown RX command payloads are zeroed and marked redacted.
- The checksum of a valid, unmasked frame is the 8-bit sum of all bytes from
  `55` up to the byte before the checksum, modulo 256.

## Example

```json
{
  "schema": "ferrum-navee/1",
  "session_id": "2026-12-13T22:17:00Z-1a2b3c4d",
  "started_at": "2026-12-13T22:17:00Z",
  "source": "demo",
  "app": {
    "name": "FERRUM NAVEE",
    "version": "0.1.0-alpha",
    "os": "android",
    "engine_version": "0.1.0"
  },
  "device": {"name": "NAVEE DEMO", "address_hash": "…64 hex…", "rssi": null},
  "scooter": {
    "pid": "2529", "model_guess": "XT5 Max", "region": "DE",
    "serial_masked": "T2529•••DE•••••"
  },
  "firmware": {"meter": "3023", "bldc": "0013", "bms": "3324"},
  "params": {"drive_mode": 4, "max_speed_param": 0},
  "battery": {"soc": 78, "pack_mv": 39000, "current_ma": 1200},
  "live": {"drive_mode": 4, "fault_code": 0, "soc": 78, "range_km": 32},
  "frames": [
    {"t_ms": 100, "dir": "tx", "cmd": 116, "hex": "55aa007473fefd"},
    {"t_ms": 180, "dir": "rx", "cmd": 116, "hex": "55aa00741100…", "redacted": true}
  ],
  "comm_errors": [],
  "timeline": ["100 ms TX 0x74", "180 ms RX 0x74 (err 0)"],
  "duration_ms": 4200,
  "demo": true,
  "notes": ["SIMULIERT: synthetische Testdaten, kein Fahrzeug verbunden."]
}
```

## Windows import

```bash
ferrum-navee import session.json
ferrum-navee import session.json --out normalised.json
ferrum-navee compare older.json newer.json
```

`import` validates the schema and prints a summary. `compare` reads the same
file directly. Both were tested with the Android demo session (11 frames,
masked serial, `demo: true`).

## Privacy

Do not add unmasked serial numbers, Bluetooth addresses, account IDs, tokens or
location data to this format. The app's masking rules are part of the contract.
