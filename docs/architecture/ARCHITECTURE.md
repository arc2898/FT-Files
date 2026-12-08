# Architecture

FT-Files is a modular native Android app. Kotlin owns the platform lifecycle,
permissions, UI state and navigation. Pure-Kotlin engines own testable logic.
Android-library modules own platform integrations (storage providers, USB).

## Layers

```
UI (Compose screens, per-feature packages in :app)
  │  state via ViewModels (StateFlow<UiState>)
Domain models (:core:model) — FileEntry, DriveInfo, StorageResult/Error, FileTypes
Repositories (:app data) — Settings (DataStore), History (JSON file),
                         OperationManager (tracked background ops), VaultManager
Providers (:core:storage) — StorageProvider: FileStorageProvider, SafStorageProvider
                            DriveRegistry (StorageManager), MediaStoreCatalog, UsbCatalog
Engines (pure JVM) — ZipArchiveEngine, PartitionTableParser (unit-tested)
Design system (:core:designsystem) — theme/tokens/icons/glass/components
```

## Key contracts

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
