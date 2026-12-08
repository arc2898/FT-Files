# Test strategy

## Layers

1. **JVM unit tests** (fast, every commit): pure modules + crypto.
   - `:core:model` — FileTypes, SizeFormat.
   - `:engines:archive` — list/extract/compress round-trips, zip-slip rejection.
   - `:engines:partitions` — synthetic MBR/GPT images, corrupt-input resilience,
     filesystem signatures.
   - `:app` local — VaultCrypto round-trip, wrong-password and tamper failures,
     streaming entry-binding (AAD).
2. **Lint** — `.\gradlew.bat lint` must pass (currently does; 0 errors).
3. **Emulator verification** — install debug APK, walk onboarding/home/
   explorer/tools/settings, screenshots as evidence (docs/evidence/).
4. **Physical device** — required before any USB/OTG/SD claim. Record device,
   Android version, adapter, storage hardware in DEVICE_TESTING.md entries.
5. **Instrumented tests** — test source set declared (androidx.test + compose
   ui-test); first smoke test lands with the M1 device pass.

## Commands (Windows)

```powershell
.\gradlew.bat assembleDebug
.\gradlew.bat test
.\gradlew.bat lint
```

## Evidence honesty

Status labels are never upgraded without executed evidence:
implemented → compiled → unit-tested → emulator-verified →
physical-device-verified → hardware-verified. Release notes must use the
exact level proven.
