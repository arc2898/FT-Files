# Data flow

## Flows that matter

- **Settings:** DataStore → `SettingsRepository.settingsState` (StateFlow)
  → `FtTheme` + screens. Writes go through `update(transform)`; the flow
  re-emits and every consumer recomposes. No stale copies.
- **Drives/access:** `ShellViewModel` recomputes on (a) settings emission
  (SAF grant / letter overrides), (b) `ON_RESUME`. `DriveRegistry.enumerate`
  reads StorageManager + StatFs + /proc/self/mounts fresh each time —
  nothing is cached across recomputes except persisted letter overrides.
- **History:** real `recordOpen`/`toggleFavorite`/tool events →
  `HistoryRepository` (StateFlow + atomic JSON file). Home/Recent/Favorites
  render exactly this state; empty means empty.
- **File operations:** UI action → ViewModel → `OperationManager`
  (PENDING→RUNNING→COMPLETED/FAILED/CANCELLED, real progress fractions
  from byte/entry counts) → provider calls on IO → reload current folder →
  snackbar + shell operation pill.
- **Vault:** password → PBKDF2 key (memory only) → manifest decrypt →
  entries state. Import streams provider → AES-GCM blob; export streams
  blob → user-picked destination. Lock wipes key + clears entries state.
- **Archives:** provider stream → `ZipArchiveEngine` (list drains entries
  for true sizes; extract streams with traversal/size guards) → report
  surfaced verbatim; failures are failures.

## Threading

UI: Main. All storage/crypto/engine work: `Dispatchers.IO`. ViewModels use
`viewModelScope`; app-scoped repositories use the `AppGraph` scope
(IO + Supervisor). No file work on the main thread anywhere (lint + review gated).

## Single sources of truth

Settings → DataStore flow. Drives → last registry enumeration. History →
HistoryRepository state. Vault entries → decrypted manifest in memory.
Everything else is derived at render time from those.
