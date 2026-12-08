# ADR-0001 — Toolchain versions (AGP 9.5, built-in Kotlin, compileSdk 37.1)

Date: 2026-12-08 · Status: accepted · Verified by successful builds on this machine.

## Context

The development machine ships Android SDK platform **android-37.0** only, an
API-37 emulator image, build-tools 36.0.0, NDK 27.2, JDK 21, Rust 1.100.
Current stable (researched 2026-12-08 against developer.android.com):
AGP 9.5.3 (Android Studio Rabbit 2), Gradle 9.6.0, Kotlin 2.4.10,
Compose BOM 2026.11.01 (Compose 1.13 / Material3 1.5).

## Decision

- **AGP 9.5.3 + Gradle 9.6.0 + Kotlin 2.4.10 via the Compose Compiler plugin.**
  AGP 9 enables *built-in Kotlin*: applying `org.jetbrains.kotlin.android`
  is an error ("Cannot add extension 'kotlin'…"). The Kotlin version is
  aligned by declaring `org.jetbrains.kotlin.plugin.compose` (2.4.10) in the
  version catalog and applying it to Compose modules. Pure-JVM modules apply
  `org.jetbrains.kotlin.jvm` 2.4.10 explicitly.
- **compileSdk 37.1** via AGP 9's minor-level DSL
  (`compileSdk { version = release(37) { minorApiLevel = 1 } }`) because
  Compose 1.13 libraries require API 37.1. `targetSdk = 37` (minor levels
  cannot be targeted). AGP auto-installed `platforms;android-37.1` during
  the first build (license pre-accepted). `minSdk = 24`.
- New DSL is on by default (`android.newDsl=true` in AGP 9); classic
  `android {}` blocks used here compile against the new interfaces.

## Alternatives considered

- AGP 8.13 + Kotlin 2.3: proven, but max compileSdk 36.1 and would need a
  platform install + older Compose BOM; the machine is provisioned for 37.
- AGP 9.5 with `android.builtInKotlin=false` opt-out: works but is removed
  in AGP 10; built-in Kotlin is the documented forward path.

## Consequences

- `android.kotlinOptions {}` must not be used; use `kotlin { compilerOptions {} }`
  (jvmTarget defaults from compileOptions; we pin JVM_17 explicitly).
- Kapt is effectively unavailable with built-in Kotlin → prefer KSP or
  manual DI (see ADR-0003).
- Dependency verification: DataStore 1.3.0, Navigation-Compose 2.10.2,
  lifecycle 2.11.1, activity-compose 1.13.0, core-ktx 1.19.1, coroutines
  1.11.0 were each verified against live Maven metadata before pinning.
