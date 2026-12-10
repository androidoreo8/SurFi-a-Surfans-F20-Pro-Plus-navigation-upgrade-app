# Contributors

Thank you for helping improve **SurFí** — the persistent hardware wheel and radial control layer for compact Android 12 digital audio players.

## Contributor List

Community contributors who submit merged pull requests can add their name or handle below (alphabetical order):

<!-- Format: - **Display Name / @handle** — Area of contribution -->
- **Claude Sonnet 5.5 / N/A** — Diagnosed the system crash on wheel input; added the Shizuku wheel reader, key-filtering safety switch, setup checklist and README update
Gemini 4 Hydrogen / N/A — Complete Version 1.0.0

## Areas Where Contributions Are Welcome

- **Device & Keycode Mapping:** Verified `KeyEvent` keycodes and scan codes for additional DAPs and hardware buttons.
- **Themes & Visual Polish:** New color palettes and wheel styles tailored for compact screens (480×640) and high-contrast outdoor legibility.
- **App Compatibility & Accessibility:** Improved focus-traversal heuristics, media-player button matching, and per-app preset templates.
- **Testing & Documentation:** Real-device testing notes, localization strings, and hardware setup guides.

## Contribution Guidelines

1. Keep hardware key handling zero-allocation and responsive on the accessibility service main thread.
2. Test UI layouts and floating overlays at compact display densities (`sw320dp` / `480×640`, Android 12 API 31+).
3. Preserve all existing `WheelConfigStore` preference keys for backward compatibility on upgrades.
4. Submit focused pull requests with a clear summary of the device and Android version tested.
