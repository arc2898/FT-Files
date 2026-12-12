# Desktop Architecture — FT-Files for Windows

Status: Milestone D1 (shell + file manager) in progress; Android and Desktop share KMP model and design-system modules. This document describes the
Windows product target: what it is, which code it shares with Android, and how the
PC-only capabilities are built honestly.

## Why a desktop build

Android constrains a storage workstation: scoped storage, SAF indirection, per-app
USB permission prompts, no real drive letters, no raw block access for normal apps.
Windows gives a process real filesystem paths, real volumes, raw device handles with
elevation, and long-running background work. FT-Files for Windows keeps the product
identity and design language while using those capabilities instead of emulating
the mobile limits.

## Technology stack

| Layer | Choice |
|---|---|
| Language | Kotlin 2.5.0 (JVM 17 bytecode, JDK 21 runtime) |
| UI | Compose Multiplatform 1.13.0, Material 3 |
| Build | Gradle 9.6 wrapper, `:apps:desktop` module |
| Storage | `java.nio.file` / `java.io.File`, `FileStore`, shared `StorageProvider` |
| Windows data | PowerShell + CIM/Win32 (`Get-Disk`, `Win32_LogicalDisk`, `Get-Partition`) |
| Raw devices | `\\.\PhysicalDriveN` via `RandomAccessFile`, access probed for real |
| Archives | Shared streaming ZIP engine today; native 7-Zip (JNI) planned |
| Packaging | `compose.desktop` native distribution → MSI |

No JavaScript and no web wrapper: the desktop app is native Kotlin/Compose exactly
like the Android app.

## Module relationships

```
:apps:desktop ──► :core:designsystem (KMP JVM target)
              ──► :core:model (KMP JVM target)
              ──► :core:storage-core (StorageProvider + FileStorageProvider)
              ──► :engines:archive, :engines:partitions, :engines:office
```

`:apps:desktop` never depends on `:apps:android` or `:core:storage` (Android-only).
`:core:storage-core` exists precisely so both products share the provider contract.

The design-system is now a proper Kotlin Multiplatform module with `commonMain`,
Android and JVM targets. Desktop depends on its JVM variant; it no longer points
directly at the Android module's source directory. File-type icon mapping and
shared entry badges are in common Compose code. Platform-specific menus, keyboard
shortcuts, native file opening and window integration remain in Desktop.

## Windows storage model

- Real Windows drive letters: `DriveInfo.letter` is the actual letter (`C:`, `D:`), not
  a virtual FT-Files label. The Android app assigns virtual letters; Windows already
  has them.
- Capacity/free space from `FileStore`; labels, filesystem and drive type enriched from
  `Win32_LogicalDisk` when PowerShell is available. Unavailable values stay `null` and
  the UI says "not reported".
- Removable volumes are detected from Win32 drive type (`2`) or the shell type
  description; they are never assumed.

## Raw disk access

`RawDisk.probeAccess()` genuinely opens `\\.\PhysicalDrive0` read-only:

- success → `GRANTED` (process is elevated),
- access denied → `DENIED` (the UI explains, never pretends),
- anything else → `UNKNOWN` with the OS message.

The Partition Inspector reads the first MiB and parses it with the shared defensive
GPT/MBR engine. The Image Writer is reached from the file context menu ("Write to USB…")
for ISO/IMG/RAW files; it never offers the system/boot disk, shows exact target identity,
and requires the user to type the disk number before writing.

## Performance strategy (beat Explorer, measurably)

Claims come only after measurement (see `docs/performance/BENCHMARKS.md`):

1. Enumerate with Win32 `FindFirstFileExW` (via JNA) instead of legacy `java.io.File`,
   with parallel metadata reads.
2. Kernel-path copies (`CopyFileExW`) with progress, not user-space byte loops.
3. Virtualized Compose lists with stable keys; never load a folder's icons eagerly.
4. Cancel stale listings when the user navigates again.
5. Background index for search instead of walking the tree on each query.
6. Lazy, cached shell icons and thumbnails.

## Cloud drives

`StorageProvider` is the seam. Google Drive OAuth and the Android Drive provider are
implemented in the Android app; the Windows provider is not wired yet. WebDAV/SFTP,
OneDrive and the Windows Cloud Files API remain future work. Each provider declares
its capabilities; unsupported operations are hidden or explained.

## Icon pipeline

Desktop icon sources are pluggable:

- Windows shell icons for real file types (`FileSystemView.getSystemIcon`),
- the built-in FT Line set,
- verified online declarative packs registered through `FtIconRegistry`, including
  original **FT Classic** (`plugins/packs/ft-classic.zip` + checksum + HTTPS),
- Mac-style icon packs installed through the existing plugin system if verified.

No proprietary Apple artwork or downloaded code is bundled. Android
`LauncherIconSwitcher` changes a real system launcher alias for FT Classic on
Android; Windows title/window icon replacement and `.exe` icon rebuilding are
separate packaging steps, not silently claimed. **FT Classic** currently remaps
shared icons consumed by FtIconRegistry; not every legacy call site has been
migrated.

## Shared accent + customization checkpoint (0.5.0)

- `FtAccent.CUSTOM`, `customAccentHue`, `FtTheme(customAccentHue=...)`, full
  rainbow + presets are shared. Android persistence key `CUSTOM_ACCENT_HUE`;
  Desktop `customAccentHue`; `customAccentHue` clamps `0..360`, invalid hue
  falls back safely; on-primary contrast; preset accents retained.
- `FtSettings` Android-only fields are not leaked into Desktop. Desktop
  `DesktopSettingsState` mirrors only what it uses; no Android `DataStore`.
- Shared `FtGlassSurface` + Kyant Backdrop `FtLiquidGlassSurface` are
  **Android** in `core:designsystem`, while `apps:desktop` excludes `Glass.kt`
  + `LiquidGlass.kt`; `apps:desktop` uses own `glassSurface`, transparent
  backdrop + real wallpaper. No Kyant Android artifact added to Windows.
  **Transparent Dock + squash/stretch/stagger/fling + skeleton + Doherty**
  currently target shared `FtGlassDock` on Android; Windows parity requires a
  separate verified Compose Desktop implementation, not fake reuse. `FtSkeleton`
  + `FtSkeletonScreen` are shared components; Android + Desktop compilation and
  rendering remain to be verified.
- Private Folder in Android Tools is app-private; no private-folder claim for
  Windows in this checkpoint. Windows `FileStorageProvider`, real drives,
  confirm-before-delete remain separate.
- Sidebar Archives removed from Android; any direct `archives` routes are not
  Windows parity claims. Tools simplification does not rename/remove concurrent
  Desktop ArchiveManager changes without separate verification.

## Known limits (honest)

- Image writing to a disk whose volumes are mounted can be refused by Windows until a
  volume lock/dismount path lands (Win32 via JNA).
- 7-Zip native integration and cloud providers are planned, not implemented.
- Raw access needs elevation; standard runs stay fully usable for file management.
