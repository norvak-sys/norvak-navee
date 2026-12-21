# Known limitations

1. **One live read diagnosis only.** The BLE path ran once against an XT5 Max on
   2026-12-13. It was compiled, unit-tested with a fake transport and statically
   audited. Repeatability, other phones and other models are open.
2. **No emulator test.** The APK ran on one physical phone. The UI was reviewed
   through the live result screens, not across Android versions or screen sizes.
3. **Debug signing only.** No production key exists.
4. **arm64 only.** 32-bit phones and x86 emulators are not supported.
5. **German only.** Screen text is not localized; the JSON field names are
   English.
6. **The 0x73 layout can differ.** The app keeps raw data and printable blocks
   and marks unknown layouts. A wrong version string is possible if a firmware
   changes the layout.
7. **Live data is passive.** `0x90`, `0x91`, `0x92` are only recorded if the
   scooter sends them during the 5-second window. The app never requests them.
8. **No speed measurement.** Speed comes from a live report, if present.
9. **The demo is synthetic.** It must never be used as evidence for a real
   scooter.
10. **Masking is lossy by design.** The serial is partially hidden; a masked
    `0x74` frame has an invalid checksum.
11. **Unverified Android versions.** One physical phone run is documented. Runtime
    behavior on Android 8–15 is not verified per version.
12. **No firmware analysis on the phone.** The app reads the reported firmware
    version strings; it does not analyze firmware images.
13. **No cloud, no crash reports.** A crash leaves no automatic trace; the user
    must reproduce it and export the session.
14. **Public release is blocked.** Full validation, a release signing key and the
    license/trademark review are open.
15. **Gear 4 / mode 4 is not validated.** The live diagnosis did not prove a
    working mode 4 or a mode change.
16. **No general vehicle support claim.** Only the tested XT5 Max read path is
    documented; other models remain unverified.
