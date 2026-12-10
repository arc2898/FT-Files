<div align="center">

<img src="assets/source-icon-1024.png" alt="FT-Files App Icon" width="128" height="128" />

# FT-Files

An Advanced Android Storage Workstation — File Manager, Drives, USB Tools & Encrypted Vault

![Platform](https://img.shields.io/badge/Platform-Android-3DDC84?logo=android&logoColor=white) ![Language](https://img.shields.io/badge/Language-Kotlin-7F52FF?logo=kotlin&logoColor=white) ![Framework](https://img.shields.io/badge/UI-Compose%20Multiplatform-4285F4) ![Open Source](https://img.shields.io/badge/Open%20Source-GitHub-181717?logo=github) ![Version](https://img.shields.io/badge/Version-0.4.0-orange)

Built by arc2898.

</div>

---

## Overview

FT-Files is an advanced Android storage workstation that brings together a premium file manager, drive abstraction with virtual letters, USB tools, partition and disk-image inspection, archive management, document and media viewing, an encrypted Shadow Vault, and an extensible plugin system — in one native application.

Designed around real Android storage APIs, FT-Files combines everyday file management with storage administration utilities normally found on desktop systems.

The application includes:

- A complete file manager over internal storage, SD cards, USB volumes, SAF folders and Google Drive accounts.
- Virtual drive letters (A:, B:, C:…) with persistent naming and storage indicators.
- A floating Liquid Glass dock with Dock, Capsule and Minimal behaviours.
- USB detection, partition inspection and a capability-gated Image Writer.
- Built-in image, PDF, office and video viewing.
- ZIP archives with traversal-safe extraction and creation.
- An AES-256-GCM encrypted Shadow Vault.
- A Device Care section for cache cleaning and live RAM/CPU telemetry.
- Online declarative plugins and icon packs from the project repository.

FT-Files is built using Kotlin, Jetpack Compose and modular native-style engines.

## Key Features

### 1. File Manager

A complete local file-management experience.

- Internal, external, USB-mounted and user-selected (SAF) locations.
- List and grid views, sorting, breadcrumbs and in-folder search.
- Copy, cut, paste, move, rename, delete, create and share.
- Multi-selection with a floating action bar.
- Favorites and a real recent-files history (nothing is listed until you open it).
- File details with on-demand SHA-256 checksums.

### 2. Android Folders & Drives

Every visible folder on the device, honestly labelled.

- Storage volumes with capacity, occupied/free indicators and access states.
- Internal storage root folders.
- `Android/data`, `Android/media` and `Android/obb` package browsers with app icons and sizes.
- Optional Shizuku unlock path for areas Android refuses to SAF/all-files callers.
- Virtual drive letters with persistent custom names and letters.

### 3. Floating Dock (Liquid Glass)

A floating glass dock with three behaviours.

- **Dock** — the full icon dock stays visible.
- **Capsule** — scroll up compresses it to a pill (current page + settings); scroll down expands it.
- **Minimal** — two corner circles: current page (opens the page switcher) and Settings.
- Pointer-tracked specular reflection and spring press physics.
- Glass, Frosted and Glow dock styles.
- Persistent sidebar on tablets and large screens.

### 4. Storage Tools

A workstation toolkit, capability-checked before anything destructive.

- **USB Center** — real device enumeration and Android permission flow.
- **Partition Inspector** — GPT/MBR parsing of chosen disk images (read-only).
- **Image Writer** — step-by-step, exact-target flow; raw writing unlocks only with verified hardware support.
- **Archive Manager** — browse, extract and create ZIP archives safely.
- **Storage Inspector** — live volumes, permissions and device diagnostics.
- **Device Care** — cache cleaning per category, RAM and per-core CPU telemetry.

### 5. Documents & Media

Independent built-in viewers.

- **Images** — sampled decoding, pinch zoom/pan, rotation, side-swipe gallery and photo-grid overview.
- **Video** — FT-Files' own player UI with seek, speed and fullscreen (LibVLC engine planned).
- **PDF** — internal PdfRenderer with continuous scrolling and zoom.
- **Office** — built-in read-only rendering for DOCX/XLSX/PPTX/ODT/ODS/ODP; full LibreOfficeKit evaluation in `docs/office/LIBREOFFICE.md`.

### 6. Shadow Vault

Encrypted private storage on-device.

- AES-256-GCM with fresh IVs, PBKDF2-HMAC-SHA256 at 600k iterations.
- Names exist only inside the encrypted manifest.
- Auto-lock timer, export-to-chosen-location, permanent removal.
- No password recovery — by cryptographic design.

### 7. Google Drive

Each connected account mounts as its own drive.

- OAuth 2.0 + PKCE sign-in (your Android OAuth client ID).
- Refresh tokens wrapped with an AndroidKeyStore key.
- Near-real-time polling sync via Drive `changes.list` (push webhooks need a server).

### 8. Customization

Configure FT-Files through the Settings interface.

| Setting | Options |
|---|---|
| Theme | System, Light, Dark (5 accent palettes) |
| Dock behaviour | Dock, Capsule, Minimal |
| Dock style | Glass, Frosted, Glow |
| Animations | Full, Reduced, Off |
| Page transitions | Enable / Disable |
| Language | System, English, Español |
| Advanced tools | Show / Hide rarely-used tooling |
| Icon packs | Built-in FT Line + online packs |

### 9. Plugin System

FT-Files supports declarative online plugins and icon packs.

- Index served from this repository (`plugins/index.json`).
- Downloads are HTTPS-only and SHA-256-verified before install.
- Packs are manifests + assets — no downloaded code executes in FT-Files.
- One-tap activation remaps icons app-wide; removal restores FT Line.

See [plugins/README.md](plugins/README.md) for publishing instructions.

---

## Screenshots

Captured on the Android 37 emulator and a physical device during verification (`docs/evidence/`).

---

## Platform & Application Information

| Property | Details |
|---|---|
| Project | FT-Files |
| Developer | arc2898 |
| Version | 0.4.0 |
| Language | Kotlin |
| Framework | Compose Multiplatform / Jetpack Compose |
| Architecture | Modular + Kotlin Multiplatform shared layers |
| Storage | DataStore + app-private files |
| Build System | Gradle 9.6 / AGP 9.4.1 / Kotlin 2.5.0 |
| Testing | JUnit (20+ tests) |
| Primary Platform | Android (API 24+) |

## Supported Platform

| Platform | Availability |
|---|---|
| Android 17 (API 37) | Primary target / emulator-verified |
| Android 13–16 | Supported by API guards; device-verify per feature |
| Android 7–12 | minSdk 24; scoped-storage paths degrade honestly |
| Windows desktop | In development (`:apps:desktop`, Compose Multiplatform) |
| Web | Not supported |

FT-Files is Android-first with a Windows desktop companion. Domain models, file-type sorting and design-system components are shared through Kotlin Multiplatform; storage, system integration and explorer orchestration remain platform-specific. Web is not supported.

---

## How FT-Files Works

### 1. Modular Architecture

FT-Files separates its functionality into independent modules.

| Module | Responsibility |
|---|---|
| `:apps:android` | Android shell, navigation, features, settings, vault & Drive logic |
| `:apps:desktop` | FT-Files for Windows (Compose Desktop): Finder-style UI, drives, disk tools |
| `:core:model` | Kotlin Multiplatform domain models and file-sorting rules (`commonMain`, Android + JVM targets) |
| `:core:designsystem` | Shared Compose Multiplatform theme, tokens, icons, file badges and glass components (`commonMain`) |
| `:core:storage-core` | JVM storage-provider contract + real filesystem provider (used by Android and Desktop) |
| `:core:storage` | Android providers (SAF/MediaStore/Shizuku), drive registry, USB |
| `:engines:archive` | Streaming ZIP engine (zip-slip safe) |
| `:engines:partitions` | Defensive GPT/MBR parser + filesystem signatures |
| `:engines:office` | OOXML/ODF pull-parser (Word/Sheets/Slides) |

### 2. Storage Lifecycle

Every location flows through one provider contract:

`UI → ViewModel → StorageProvider → typed StorageResult`

Providers declare capabilities up front (read/write/rename/raw…). Unsupported operations are hidden or explained — never faked.

### 3. Permissions

FT-Files holds no standing access it hasn't earned:

- **All-files access** — granted by you in system Settings.
- **SAF folder** — a tree you pick, persisted until revoked.
- **Media library** — runtime permissions per type.
- **Shizuku** (optional) — shell-level access for `Android/data` & `obb`.

### 4. Local Data Storage

FT-Files stores its application data locally.

| Data | Location (device) |
|---|---|
| Settings | DataStore (`ftfiles_settings`) |
| History & favorites | `files/ftfiles_history.json` |
| Shadow Vault | `files/vault_store/` (encrypted) |
| Drive accounts | `files/drive_accounts.json` (Keystore-wrapped) |
| Plugins | `files/plugins/` |

No external database or cloud account is required for core features. Uninstalling deletes app-private data.

---

## Building From Source

FT-Files uses the Gradle wrapper and standard Android tooling.

### Requirements

- JDK 17+ (21 recommended).
- Android Studio (Rabbit 2+) or Android SDK with platform 37.1.
- Git.

### 1. Clone Repository

```bash
git clone https://github.com/arc2898/FT-Files.git

cd FT-Files
```

### 2. Build, Test and Lint

```powershell
.\gradlew.bat assembleDebug
.\gradlew.bat test
.\gradlew.bat lint
```

### 3. Install Debug APK

```powershell
adb install -r app\build\outputs\apk\debug\app-debug.apk
```

**Build Output**

```text
app/build/outputs/apk/debug/app-debug.apk
```

---

## Plugin Development

External packs extend FT-Files without modifying built-in features.

A pack is a ZIP containing `manifest.json`:

```json
{
  "id": "com.example.pack.neon",
  "name": "Neon Line",
  "version": "1.0.0",
  "author": "Example",
  "kind": "icon-pack",
  "icons": {
    "home": { "path": "M4 11 L12 4 L20 11 V20 H4 Z", "strokeWidth": 1.7 }
  }
}
```

Publish it (HTTPS URL + SHA-256) in `plugins/index.json`; the app verifies the checksum before extraction and activation.

For complete instructions, see [plugins/README.md](plugins/README.md).

**Security:** packs are declarative — no downloaded code executes inside FT-Files. Only install packs whose checksums you trust the index for.

---

## Privacy & Data

FT-Files is designed around local device functionality.

- Files are never uploaded by FT-Files.
- No accounts, analytics, advertising or trackers.
- Settings, history and vault data stay in app-private storage.
- Diagnostics are generated only when you tap “Copy diagnostics” and contain no file names.
- Google Drive (optional) talks directly to Google's API with tokens you authorise.

Review third-party packs and OAuth clients before connecting them.

---

## Known Limitations & Verification

Some capabilities require specific hardware or user credentials.

- Raw USB block access (partition editing, image writing) — gated until hardware-verified transport lands.
- Google Drive sign-in — needs your own Android OAuth client ID.
- Shizuku unlock — needs the Shizuku app running with FT-Files approved.
- Office rendering — text/cell/slide fidelity today; full LibreOfficeKit is a documented evaluation milestone.
- Android/data & obb on some builds — may stay locked even with all-files access; FT-Files says so plainly.

Verification status per subsystem lives in [docs/progress/STATUS.md](docs/progress/STATUS.md), with emulator and physical-device evidence in `docs/evidence/`.

---

## Documentation

| Document | Description |
|---|---|
| [Architecture](docs/architecture/ARCHITECTURE.md) | Internal application architecture |
| [Design System](docs/ux/DESIGN_SYSTEM.md) | Visual language, tokens and dock behaviours |
| [Plugins](docs/architecture/PLUGIN_ARCHITECTURE.md) | Plugin model and online index |
| [Security](docs/security/SECURITY_MODEL.md) | Threat model, vault and USB safety |
| [Status](docs/progress/STATUS.md) | Honest per-feature verification levels |
| [Roadmap](docs/progress/ROADMAP.md) | Milestones and remaining work |

---

## Project Links

| Resource | Link |
|---|---|
| Source Code | [GitHub Repository](https://github.com/arc2898/FT-Files) |
| Releases | [GitHub Releases](https://github.com/arc2898/FT-Files/releases) |
| Issues | [Report an Issue](https://github.com/arc2898/FT-Files/issues) |
| Plugin Index | [plugins/index.json](https://raw.githubusercontent.com/arc2898/FT-Files/main/plugins/index.json) |
| Architecture | [Architecture Documentation](docs/architecture/ARCHITECTURE.md) |
| Build Instructions | [Building From Source](#building-from-source) |

---

<div align="center">

# FT-Files

A veterans-grade Android storage workstation.

Built by **arc2898**.

![GitHub](https://img.shields.io/badge/GitHub-FT--Files-181717?logo=github) ![Platform](https://img.shields.io/badge/Platform-Android-3DDC84?logo=android&logoColor=white) ![Version](https://img.shields.io/badge/Version-0.4.0-orange)

</div>
