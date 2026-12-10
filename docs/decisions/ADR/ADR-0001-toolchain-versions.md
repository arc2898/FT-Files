# ADR-0001 — Toolchain versions (Android + shared Compose migration baseline)

Date: 2026-12-10 · Status: accepted · Android and Desktop toolchain baseline verified by GitHub Actions.

## Context

FT-Files ships an Android application and a Windows Compose Desktop companion. Before this migration, Android and Desktop used independently configured Compose stacks, and Desktop manually compiled the Android design-system source directory. That source-copy arrangement was a temporary bridge, not a shared UI module.

A Kotlin Multiplatform shared UI module must use a mutually supported Kotlin Gradle Plugin (KGP), Android Gradle Plugin (AGP), Gradle and Compose Multiplatform combination. The official KMP compatibility matrix lists KGP 2.5.0 as fully supported with Gradle 8.14–9.8.1 and AGP 8.8.2–9.4.1. The current AGP 9.5.3 / Kotlin 2.4.10 pair is outside that documented KMP range.

AGP 9.4.1 supports Android API 37.2 and requires Gradle 9.6.0. Kotlin 2.5.0 supports Gradle 9.6.0. Compose Multiplatform 1.13.0 is the current stable version and supports Android, iOS 14+, Windows 10+, Ubuntu 20.04+ and macOS 13 arm64. The Jetpack Compose BOM 2026.12.00 maps the Android UI dependencies to the December 2026 stable Compose release.

## Decision

Use this pinned baseline for the KMP/UI migration:

- **AGP 9.4.1** — within the KMP compatibility matrix and supports the project's API 37.2 compile target.
- **Gradle 9.6.0** — minimum required by AGP 9.4 and fully supported by Kotlin 2.5.0.
- **Kotlin 2.5.0** — language, JVM and Compose compiler plugin version.
- **Compose Multiplatform 1.13.0** — shared Compose toolchain for Android and Desktop first, with iOS/macOS/Linux targets added after platform adapters are ready.
- **Compose BOM 2026.12.00** — Android Compose library alignment.

AGP 9 built-in Kotlin remains enabled. Do not apply `org.jetbrains.kotlin.android` to Android application modules. Apply the Kotlin Compose compiler plugin at the same Kotlin version. Do not change the Gradle wrapper until a supported reason requires it.

## Implementation status (2026-12-10)

The shared-layer migration has started on `main`:

- `:core:model` is a Kotlin Multiplatform module with `commonMain`, Android and JVM targets. File-domain models, MIME/category classification and deterministic sorting are in common code.
- `:core:designsystem` is a Kotlin Multiplatform module with `commonMain`, Android and JVM targets. Themes, tokens, icons, glass surfaces and shared file-entry presentation components are common Compose code.
- `:apps:desktop` now depends on `:core:designsystem`; it no longer compiles the design-system source directory directly.
- Android and Desktop builds plus JVM unit tests passed in GitHub Actions for commit `87668881607c108598b824aac9bfcd9d94a2082a`. Later file-presentation and sorting changes are validated by their own CI runs.

The storage provider contracts remain JVM-based because they expose `java.io.InputStream` and `OutputStream`. They are not yet a KMP common API. Android and Desktop feature orchestration and platform adapters also remain separate.

## Alternatives considered

- **Keep AGP 9.5.3 / Kotlin 2.4.10:** this currently builds Android and Desktop, but falls outside the published KMP compatibility matrix. It is not the correct base for the shared UI target.
- **Move to an earlier AGP/Kotlin combination:** unnecessary because AGP 9.4.1 supports API 37.2 while matching the KGP 2.5.0 compatibility ceiling.
- **Rewrite the UI in a different framework:** rejected. Compose Multiplatform permits progressive reuse of the existing Compose components and limits the migration to platform-specific APIs and state wiring.

## Consequences and constraints

- Validate Android assemble, Desktop compile and all unit tests after changing the toolchain.
- Keep domain models and shared Compose presentation in `commonMain`; add tests for common rules and verify Android + Desktop consumers in CI.
- Keep `:core:designsystem` as the Android KMP library plugin with Android and JVM targets; do not reintroduce manual source-directory copying into Desktop.
- Keep Android-only effects, window APIs, storage pickers and system integration behind platform-specific source sets.
- The KMP compatibility table currently documents macOS 13 arm64; do not advertise Intel macOS support until an appropriate target is verified.
- `:core:storage-core` remains JVM-based for now. Do not migrate Java `InputStream`/`OutputStream` contracts into common code unchanged. Adopt a multiplatform streaming abstraction before sharing storage operations.
- Do not mark iOS, Linux, Android TV or ChromeOS as shipped until each has a real application shell and platform acceptance tests.

## Sources

- Kotlin Multiplatform compatibility: https://kotlinlang.org/docs/multiplatform-compatibility-guide.html
- Compose Multiplatform platform support: https://kotlinlang.org/docs/multiplatform/compose-compatibility-and-versioning.html
- AGP release and API-level requirements: https://developer.android.com/build/releases/about-agp
- Jetpack Compose BOM: https://developer.android.com/develop/ui/compose/bom
