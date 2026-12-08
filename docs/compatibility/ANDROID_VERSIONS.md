# Android version policy

- **compileSdk 37.1** (minor-level DSL, ADR-0001), **targetSdk 37**,
  **minSdk 24** (Android 7.0). Compose 1.13 requires API 37.1 to compile.
- Runtime permission behaviour branches handled in code:
  - Media: `READ_MEDIA_IMAGES/VIDEO/AUDIO` (API 33+) vs legacy
    `READ_EXTERNAL_STORAGE` (≤32), declared with `maxSdkVersion` guards.
  - All-files: `Environment.isExternalStorageManager()` (API 30+), legacy
    permission check below.
  - Storage volumes: `StorageManager.storageVolumes` (API 30+) with a
    pre-30 fallback to the primary external directory.
  - USB parcelable extras: typed `getParcelableExtra` on API 33+.
  - PackageInfo version code: longVersionCode on API 28+, versionCode below.
- Emulator evidence: Medium_Phone_API_37.0 (google_apis_playstore x86_64).
  Physical-device verification is still required for USB/OTG claims
  (see DEVICE_TESTING.md) — emulator results never imply hardware support.
- Play target requirements: API 36+ today (2026), API 37 required from
  Aug 2027 — targetSdk 37 already satisfies the upcoming requirement;
  behaviour changes at 37 are handled by testing on the API 37 emulator.
