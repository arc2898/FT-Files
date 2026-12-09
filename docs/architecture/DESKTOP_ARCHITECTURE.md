# Desktop Architecture — FT-Files for Windows

Status: Milestone D1 (shell + file manager) in progress. This document describes the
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
| Language | Kotlin 2.4.10 (JVM 17 bytecode, JDK 21 runtime) |
| UI | Compose Multiplatform 1.12.2 (Desktop), Material 3 |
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
:apps:desktop ──► :core:designsystem (same Compose sources)
              ──► :core:model
              ──► :core:storage-core (StorageProvider + FileStorageProvider)
              ──► :engines:archive, :engines:partitions, :engines:office
```

`:apps:desktop` never depends on `:apps:android` or `:core:storage` (Android-only).
`:core:storage-core` exists precisely so both products share the provider contract.

The design-system sources contain no Android APIs, so the desktop module compiles the
same files today. When the shared library set grows, they move to a proper
multi-platform source set.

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

`StorageProvider` is the seam. Planned order: WebDAV/SFTP (no OAuth), then Google Drive
and OneDrive via OAuth, then the Windows Cloud Files API for Explorer-style placeholders.
Each provider declares its capabilities; unsupported operations are hidden or explained.

## Icon pipeline

Desktop icon sources are pluggable:

- Windows shell icons for real file types (`FileSystemView.getSystemIcon`),
- the built-in FT Line set,
- Mac-style icon packs installed through the existing plugin system.

Apple's own icon artwork is proprietary and is never bundled.

## Known limits (honest)

- Image writing to a disk whose volumes are mounted can be refused by Windows until a
  volume lock/dismount path lands (Win32 via JNA).
- 7-Zip native integration and cloud providers are planned, not implemented.
- Raw access needs elevation; standard runs stay fully usable for file management.
