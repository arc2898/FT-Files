# Device testing log

Record exact hardware for every claim. Emulator ≠ device.

## Emulator
- AVD: Medium_Phone_API_37.0 (google_apis_playstore, x86_64), skin 1080×2400.
- Boot: completed in 46,748 ms (headless, swiftshader) — 2026-12-08.
- App install + guided walkthrough: **pending** (host pwsh spawn fault,
  see STATUS.md). Commands ready: install APK → grant via appops →
  onboarding walk → home/explorer/tools/settings screenshots.

## Physical devices
None tested yet. Required before upgrading any USB/SD/raw claim:
record device model, Android build, USB adapter/hub, storage media,
filesystem, and the exact operations exercised (enumerate, permission,
browse, inspect, write-attempt-gate behaviour).
