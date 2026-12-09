# ADR-0004 — Windows desktop product on Compose Multiplatform (JVM)

Date: 2026-12-09 · Status: accepted

## Context

FT-Files started as an Android app. The owner wants the same product on Windows,
"as it is, but more advanced" — PCs expose real filesystem paths, real drive letters,
raw disk handles with elevation and unrestricted background work. The project rules
forbid JavaScript and web wrappers, and the design language must stay FT-Files.

## Decision

- Build **FT-Files for Windows** as a Compose Multiplatform Desktop app on the JVM
  (`:apps:desktop`), using Kotlin 2.4.10 and Compose Multiplatform 1.12.2.
- Restructure the repository into product-level modules:
  `:apps:android`, `:apps:desktop`, `:core:*`, `:engines:*`.
- Extract Android-free storage code into `:core:storage-core`
  (`StorageProvider`, `FileStorageProvider`) so both products share one contract.
- Reuse `:core:model` and `:engines:*` unchanged; the pure-Kotlin engines are the
  same code on both platforms.
- Compile the existing `:core:designsystem` Compose sources in the desktop module
  (they contain no Android APIs). A proper multi-platform source set replaces this
  when the shared UI surface grows.
- Windows integration uses real OS data: `java.nio.file`/`FileStore`, PowerShell CIM
  queries, and `\\.\PhysicalDriveN` raw handles whose access is probed, never assumed.

## Consequences

- The Android app keeps its exact behaviour; its build gains one dependency
  (`:core:storage` → `:core:storage-core`).
- The desktop app can exceed the Android app where the OS allows it (drive letters,
  raw disks, unlimited background work) without faking mobile-only features.
- Two UI products must be kept consistent by the shared design system and docs.
- Compose Multiplatform versions must be pinned in the version catalog like every
  other dependency; no dynamic versions.
- Native integrations (7-Zip via JNI, Win32 writer via JNA) stay behind Kotlin
  interfaces so the app remains testable without them.

## Alternatives considered

- **Electron/Tauri web UI** — rejected by project rules (no JavaScript, no web
  wrappers) and by the design-system investment in Compose.
- **Separate non-Kotlin native app** (C#/WPF) — would fork the product and discard
  the engines and models already written.
- **Making the whole repo Kotlin Multiplatform at once** — rejected for now: it puts
  the verified Android build at risk in one large step. Modules become
  multi-platform incrementally, starting with the storage core.
