# Contributing to FT-Files

This document describes the engineering rules for changes to FT-Files.

## Project structure

- `:apps:android` contains the Android application shell, navigation, screens, ViewModels and manual dependency graph.
- `:apps:desktop` contains the Compose Desktop application for Windows.
- `:core:model` contains platform-independent domain models.
- `:core:designsystem` contains visual tokens, themes, icon resolution and reusable Compose components.
- `:core:storage-core` contains portable storage contracts and the JVM filesystem provider.
- `:core:storage` contains Android-specific storage providers, including SAF, MediaStore, Shizuku and USB integration.
- `:engines:archive`, `:engines:partitions` and `:engines:office` contain format and data-processing logic.

Keep dependencies flowing from application features toward domain contracts and then providers or engines. Avoid circular dependencies. Do not add an empty module solely to reserve a future name. Desktop must not depend on Android-only modules.

## Product correctness

- Never fabricate files, drives, partitions, capacity values, device identities, progress, encryption state, plugin installation state or operation success.
- Use real provider data and real operation results. When data is unavailable, explain whether the cause is permissions, missing hardware, unsupported APIs or an unimplemented capability.
- Keep planned, sample, preview and test-fixture functionality separate from production behavior.
- A capability is not complete merely because its UI is present. Record whether it is implemented, compiled, unit-tested, emulator-tested, physical-device-tested or hardware-tested.

## Kotlin and native code

- Keep UI, Android lifecycle, permission handling and application orchestration in Kotlin.
- Introduce Rust, C or C++ only where measured performance, memory control, format parsing or native interoperability justify the additional build and maintenance cost.
- Keep native interfaces narrow, versioned and explicit about ownership, buffer lifetime, cancellation and error mapping.
- Avoid Java in new application code unless required for library or platform compatibility.
- Pin dependency versions. Do not use dynamic dependency versions.

## UI and accessibility

- Use design-system tokens for spacing, radii, typography, colors and motion. Avoid screen-specific magic values.
- Resolve icons through the semantic icon registry rather than hardcoding glyphs in screens.
- Keep file names, paths, metadata and list content readable; reserve translucent effects for appropriate surfaces such as docks and floating controls.
- Respect reduced-motion and reduced-effects preferences.
- Provide loading, empty, permission-denied and error states.
- Adapt layouts for phones, tablets and desktop window sizes. Ensure keyboard, pointer and touch interactions are supported where applicable.

## Security and data integrity

- Do not invent cryptographic algorithms. Use reviewed platform or library primitives and document parameters and key lifecycle.
- Archive extraction must defend against path traversal, symlink escapes, decompression bombs and partial-write failures.
- Copy and move operations must not delete source data until destination writes and verification have completed.
- Destructive disk operations must independently validate target identity and capacity at the engine boundary, require explicit confirmation, and never default to internal storage.
- Plugins must not execute arbitrary downloaded native libraries, JARs or DEX files. Verify package integrity and publisher authenticity before enabling trusted distribution.
- Do not log secrets or private file contents. Do not transmit private file information without a clear user-initiated action.

## Testing and verification

- Add JVM unit tests for pure logic, parsers, crypto helpers and operation state machines.
- Test failures as carefully as successful paths: permission denial, cancellation, partial I/O, corrupted input, low storage and interrupted operations.
- Keep platform-specific code behind explicit adapters and test the same domain behavior against fake providers.
- Run the relevant Gradle build and test tasks before describing a change as verified.
- Record commands actually run and their exit status. Do not describe skipped or blocked checks as passing.

## Change discipline

- Prefer small, reviewable changes with a clear purpose.
- Preserve existing working Android and Windows behavior while extracting shared code.
- Update the README, compatibility notes and engineering documentation when supported platforms, dependencies or feature status changes.
- Document limitations honestly. Do not advertise a feature as complete while its acceptance criteria remain unmet.
