# Library compatibility & licence inventory

Researched 2026-12-10. All versions pinned in `gradle/libs.versions.toml`
(verified against live Maven metadata where noted).

## Shipped dependencies

| Library | Version | Licence | Used for |
|---|---|---|---|
| Android Gradle Plugin | 9.4.1 | Apache-2.0 | Build |
| Kotlin / Compose Compiler plugin | 2.5.0 | Apache-2.0 | Language (AGP built-in Kotlin aligns via compose plugin) |
| Compose BOM (UI 1.13.1, Material3 1.5.0, Foundation) | 2026.12.00 | Apache-2.0 | UI |
| activity-compose | 1.13.0 | Apache-2.0 | Activity Compose host |
| lifecycle (viewmodel/runtime compose/ktx) | 2.11.1 | Apache-2.0 | ViewModels, lifecycle-aware collection |
| navigation-compose | 2.10.2 | Apache-2.0 | Navigation graph |
| datastore-preferences | 1.3.0 | Apache-2.0 | Settings persistence |
| core-ktx | 1.19.1 | Apache-2.0 | FileProvider, compat helpers |
| kotlinx-coroutines-android | 1.11.0 | Apache-2.0 | Dispatchers, flows |
| JUnit 4 | 4.13.2 | EPL-1.0 / EDL-1.0 | Unit tests |
| androidx.test.ext:junit | 1.3.0 | Apache-2.0 | Instrumented tests (declared) |
| Shizuku API + provider | 13.1.5 | MIT | Optional privileged Android storage bridge |

## Researched, not (yet) shipped

- **AnExplorer** (github.com/1hakr/AnExplorer) — **Apache-2.0** (verified via
  GitHub license API 2026-12-08; © Hari Krishna Dulipudi). Reference only so
  far: no code has been copied. Any future reuse must keep attribution/NOTICE
  and follow the licence. Its architecture is pre-modern-Android (old sdk
  levels, Java-era patterns) — ideas may be mined, structure must not.
- **LibVLC / vlc-android** — the vlc-android *app* is **GPL-2.0** (verified
  via GitHub license API), while LibVLC native libraries are **LGPL**-licensed
  by VideoLAN. Milestone 5 must therefore integrate the official LibVLC
  binaries/APIs without copying GPL application code into FT-Files'
  Apache-2.0 tree, and ship the required LGPL notices/source offer for the
  libraries. This needs a dedicated licence review before any integration.
- **Coil** — evaluated for image loading; deferred. Current viewer/thumbnails
  use sampled BitmapFactory decoding (no dependency). Revisit at Milestone 5
  with AVIF/GIF requirements.
- **Room / Hilt / KSP** — deferred (ADR-0003). No kapt anywhere (incompatible
  with AGP 9 built-in Kotlin).

## Policy

- No dynamic versions. New deps need: maintenance check, licence check,
  binary-size/ABI impact, and an entry in this file + `third_party/`.
- `third_party/README.md` tracks vendored code (currently: none vendored).
