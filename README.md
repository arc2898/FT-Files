# FT-Files

**FT-Files** is an advanced Android storage workstation: a premium file manager
with drive abstraction (virtual letters), USB tooling, partition/image
inspection, archive management, document/media viewing, an encrypted Shadow
Vault, and an extensible plugin/icon-pack system — built natively in Kotlin
with Jetpack Compose and an iOS-inspired Liquid Glass design language.

> Status: foundation + visual system + core file management are implemented
> and unit-tested (see `docs/progress/STATUS.md` for the exact, honest state
> of every subsystem). Advanced hardware features (raw USB block access,
> partition editing, image writing, userspace ext/Btrfs reading, LibVLC
> playback) are capability-gated until their milestones land — the app says
> plainly what it cannot do on a given device and never fakes a result.

## Principles

- **No fake data, ever.** Every drive, file, capacity, and progress value comes
  from the device, a real provider, or a real operation.
- **Functionality over claims.** Every visible button does its advertised job.
- **Security over convenience.** Authenticated encryption, zip-slip-safe
  extraction, exact-target destructive confirmations.
- **Kotlin first.** Rust/C/C++ only for native engines that earn it.

## Build

Requirements: JDK 17+ (developed on JDK 21), Android Studio (Rabbit 2+),
Android SDK with platform 37.1 (AGP auto-installs it when licenses are accepted).

```powershell
.\gradlew.bat assembleDebug
.\gradlew.bat test
.\gradlew.bat lint
```

## Layout

| Module | Responsibility |
|---|---|
| `:app` | Shell, navigation, features, ViewModels |
| `:core:model` | Pure-Kotlin domain models |
| `:core:designsystem` | Theme, tokens, icon registry, glass dock |
| `:core:storage` | Storage providers (File/SAF), drive registry, MediaStore, USB detection |
| `:engines:archive` | Streaming ZIP engine |
| `:engines:partitions` | GPT/MBR parser, filesystem signatures |

Start with `AGENTS.md` (working rules), `docs/progress/STATUS.md` (current
state), and `docs/ux/DESIGN_SYSTEM.md` (visual system).

## License

Apache License 2.0 — see `LICENSE` and `NOTICE`.
