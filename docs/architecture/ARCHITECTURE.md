# Architecture

FT-Files is an Android-first application with a Windows Compose Desktop companion.
Kotlin Multiplatform shares the domain model, deterministic file sorting and
Compose design-system layer. Kotlin/JVM and Android adapters own platform
lifecycle, permissions, storage providers, devices, windowing and feature
orchestration. Pure-Kotlin engines own testable format and data-processing logic.

## Layers

```
Android UI (:apps:android) ── Compose screens, navigation, ViewModels
Windows UI (:apps:desktop) ─ Compose Desktop screens, native window/input adapters
Shared domain (:core:model) ─ KMP commonMain: FileEntry, DriveInfo, StorageResult,
                              FileTypes, FileSortMode, sortFileEntries
Shared UI (:core:designsystem) ─ KMP commonMain: theme, tokens, icons, glass,
                                 shared file-entry icons and badges
Repositories / feature state ─ platform app modules (DataStore, history, vault,
                               Google Drive OAuth, operation orchestration)
Providers ─ JVM storage-core + Android storage providers (SAF, MediaStore,
            Shizuku, DriveRegistry, USB)
Engines (JVM) ─ ZipArchiveEngine, PartitionTableParser, Office parsers
```

## Key contracts

- **KMP boundary**: shared model and Compose design-system code stay in `commonMain`. Android and Desktop own their app lifecycle, permissions, windowing and device integration.
- **StorageProvider**: every storage backend implements one interface and
  declares `capabilities()`. Locators are opaque (path for File, content URI
  for SAF/MediaStore). All failures are typed `StorageError`s in a
  `StorageResult` — no silent catches, no exceptions escaping to UI.
- **OperationManager**: copy/move/delete/extract/compress/import run as
  tracked operations with real progress callbacks; the shell shows a live
  operation pill (cancel/dismiss). Progress is never fabricated.
- **DriveRegistry**: enumerates real volumes via `StorageManager`, StatFs
  capacities, best-effort filesystem type from `/proc/self/mounts`, stable
  identity (UUID/path), deterministic virtual letters A:, B:, C:… with
  persisted user overrides. Disconnected volumes disappear (state from
  `StorageVolume.state`).
- **AccessChecker**: live snapshot of all-files/media/SAF state; re-checked
  on resume and after grants. The UI never assumes a grant.

## Navigation

Navigation Compose with string routes; tab destinations (home/browse/tools/
vault/settings) use save-state tab switching so per-tab state survives.
Phone: floating glass dock + slide-over sidebar (ModalNavigationDrawer).
≥700dp: persistent sidebar, no dock. Onboarding is a separate pager flow
gated on the persisted `onboardingCompleted` flag.

## Native roadmap

Rust (filesystem/partition/archive/USB transport) plugs in behind the same
provider/engine contracts via JNI/UniFFI when a milestone proves the need
and hardware verification exists. No native code ships until it builds for
the documented ABIs and passes its unit/protocol tests. See NATIVE_INTEGRATION.md.
