# Native integration plan (Rust / C / C++)

Status at foundation: **no native code shipped yet.** This page records the
verified environment and the intended integration shape so Milestone 4+
starts from facts, not assumptions.

## Verified environment (2026-12-08, this machine)

- Rust 1.100.1 + Cargo present; **`cargo-ndk` NOT installed**
  (`cargo ndk` → "no such command"). Install before any Rust-Android build:
  `cargo install cargo-ndk` (needs network + NDK present — NDK 27.2.12479018 ✓).
- Android NDK 27.2.12479018 in the SDK; CMake 3.22.1 in SDK `cmake/`
  (CLI `cmake` not on PATH — use the SDK one via AGP).
- JDK 21, Gradle 9.6.0, AGP 9.5.3 (built-in Kotlin).

## Intended shape (when a milestone needs it)

- `native/rust/crates/{filesystem-core,partition-core,image-writer,archive-core}`
  as the spec lays out, exposed to Kotlin via JNI with UniFFI evaluated
  first (typed errors map cleanly to `StorageResult`/`StorageError`).
- C/C++ only for third-party native dependencies (CMake), each with
  documented ABI coverage (arm64-v8a first, x86_64 for emulator), memory
  ownership, and panic/error containment (no unwinding across JNI).
- Kotlin keeps: permissions, lifecycle, UI state, provider orchestration.
  Native owns: binary parsing, superblock/partition interpretation,
  performance work, USB protocol chunks.

## Gate criteria before merging any native component

1. Builds for documented ABIs in CI-less local verification (assemble +
  strip checks + APK content listing).
2. Unit/protocol tests pass (fixtures generated in-test; corrupt inputs
  must fail soft, never crash).
3. Licence inventory updated (each crate's licence + transitive deps).
4. No capability claimed in UI beyond what hardware tests prove
   (physical device required for USB/raw claims).
