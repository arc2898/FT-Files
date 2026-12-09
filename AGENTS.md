# FT-Files — AGENTS.md (persistent engineering rules)

This file is the durable contract for every agent and human working on FT-Files.
Read it before changing code. When in doubt, the product spec (issue description
"FT-FILES — COMPLETE FROM-SCRATCH PRODUCT SPECIFICATION") and `docs/progress/STATUS.md`
define truth; this file defines how we work.

## Product identity

- **FT-Files** is an advanced Android storage workstation: file management, drive
  abstraction, USB tools, partition/image inspection, archives, media/documents,
  encrypted Shadow Vault, plugins/icon packs, deep customization.
- Design direction: iOS-inspired minimalism with restrained Liquid Glass. Premium,
  calm, organized. Never a generic Material template.
- It must be useful on ordinary unrooted Android devices. Advanced operations are
  capability-gated and labelled honestly (root / hardware / later milestone).

## The no-fake-data rule (absolute, no exceptions in production)

- Never fabricate drives, partitions, filesystems, capacities, recent files,
  connected devices, USB ids, progress, encryption state, plugin installs, or success.
- Every production value comes from the device, a provider, a real operation, or a
  verified local record the user created.
- Data unavailable → show why (permission, not connected, not reported by Android).
- Sample data lives only in `@Preview`s and test fixtures.

## Architecture & modules

```
:apps:android        UI shell, features, navigation, ViewModels, manual DI graph
:apps:desktop        FT-Files for Windows (Compose Multiplatform Desktop, JVM)
:core:model          Pure-Kotlin domain models (no Android deps, JVM-testable)
:core:designsystem   Theme engine, tokens, icons registry, glass dock, components
:core:storage-core   StorageProvider contract + real filesystem provider (pure JVM)
:core:storage        Android providers (SAF, MediaStore, Shizuku), drive registry, USB
:engines:archive     Pure-Kotlin streaming ZIP engine (zip-slip protected)
:engines:partitions  Pure-Kotlin defensive GPT/MBR parser + fs signature sniffing
:engines:office      OOXML/ODF pull-parser
```

Dependency rules: features → domain contracts → providers/engines → core.
Features never reach into another feature's internals. No circular dependencies.
Add a module only when a real implementation needs it (no empty ceremony modules).
`:apps:desktop` depends on `:core:model`, `:core:storage-core` and `:engines:*` only;
it must never depend on Android-only modules.

## Language & native policy

- **Kotlin + Jetpack Compose** is the app. Java only for library compatibility.
- **Rust/C/C++ only where they earn it**: filesystem/partition parsers, archive
  engines, USB transport, performance-sensitive processing. Android lifecycle,
  permissions and UI stay in Kotlin. See `docs/architecture/NATIVE_INTEGRATION.md`.
- No JavaScript anywhere in app code. No web wrappers.
- AGP 9+: do **not** apply `org.jetbrains.kotlin.android` (built-in Kotlin).
  The Compose Compiler plugin aligns the Kotlin version. See ADR-0001.

## Design rules

- Use tokens from `:core:designsystem` (spacing, radii, typography, accents).
  Screens must not invent magic numbers or one-off colors.
- Icons resolve through `FtIconRegistry` semantic ids. Never hardcode a glyph
  per screen.
- Glass (dock/floating controls only): translucent material + hairline border +
  soft shadow. File lists/text stay fully readable. Respect the reduced-effects setting.
- Every screen has loading, empty, permission-denied and error states.
- Adaptive: phone = bottom dock + slide-over sidebar; ≥700dp = persistent sidebar.

## Security rules

- No invented cryptography. Vault = AES-256-GCM + PBKDF2-HMAC-SHA256 via JCE
  (`VaultCrypto`), unique salts/IVs, AAD-bound entries. Passwords never persisted.
- Archive extraction: traversal/symlink/size guards are mandatory, always.
- USB/destructive ops: exact target identity shown, explicit confirmation,
  never default to internal storage, never fake completion.
- Plugins: no arbitrary DEX/JAR/SO execution. Signed, declared, opt-in only.
- No telemetry. No private file info leaves the device. No secrets in logs.

## Build & verify (Windows)

```powershell
.\gradlew.bat assembleDebug
.\gradlew.bat test
.\gradlew.bat lint
```

- Pin every dependency in `gradle/libs.versions.toml`. Never dynamic (`+`) versions.
- A build is only "successful" if the command actually ran and exited 0.
- Native code (when added) must be built/tested for the documented ABIs.
- Keep the project openable in current Android Studio; verify after dependency bumps.

## Testing standards

- Pure logic (models, engines, crypto) gets JVM unit tests first.
- Distinguish honestly: implemented ≠ compiled ≠ unit-tested ≠ emulator-verified
  ≠ physical-device-verified ≠ hardware-verified. Record which level in STATUS.md.
- Emulator screenshots are required evidence for major UI milestones.
- USB/raw features require physical hardware before any compatibility claim.

## Milestone discipline

- Work incrementally; every milestone leaves a building, documented tree.
- Update `docs/progress/STATUS.md`, `ROADMAP.md` and `ENGINEERING_LOG.md` after
  every meaningful session: files changed, deps added, decisions, tests actually
  run, failures, known issues, exact next action.
- Commit at verified checkpoints. Never destroy verified work in a refactor.
- If blocked (hardware/permissions), build the testable slice and record the limit.
  Never mark a milestone complete with unmet acceptance criteria.

## Dedicated agents (.opencode/agents)

- **architect** — module boundaries, dependency graph, ADRs.
- **android-engineer** — Kotlin/Compose features, Android APIs, runtime correctness.
- **ui-reviewer** — hierarchy, tokens, screenshots, accessibility.
- **security-reviewer** — vault, archives, USB destructive flows, plugins, permissions.
- **test-reviewer** — coverage, failure handling, regression risk.

The primary build agent integrates all work; sub-agents do not invent independent
architecture.
