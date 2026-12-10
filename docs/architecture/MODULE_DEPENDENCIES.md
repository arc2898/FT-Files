# Module dependencies

The shared KMP layer is intentionally small. Platform features depend on it;
common code must not depend on either application.

```
:apps:android ─┬──► :core:model (KMP: commonMain + Android/JVM targets)
              ├──► :core:designsystem (KMP: commonMain + Android/JVM targets)
              ├──► :core:storage ─────► :core:storage-core
              └──► :engines:*

:apps:desktop ─┬──► :core:model (JVM target)
              ├──► :core:designsystem (JVM target)
              ├──► :core:storage-core (JVM)
              └──► :engines:*
```

Rules (enforced by review; see `CONTRIBUTING.md`):

- `:core:model` contains portable domain models, file classification and
  sorting rules in `commonMain`. It must not depend on Android, Desktop,
  storage providers, or either app module.
- `:core:designsystem` contains shared Compose UI in `commonMain` and may
  depend on `:core:model`. It must not depend on storage providers or feature
  state. Platform-specific rendering or APIs belong in platform source sets.
- `:core:storage-core` remains JVM-based because its current stream contract
  exposes `java.io.InputStream` and `OutputStream`. It is usable by Android
  and Desktop but is not common Kotlin yet.
- `:core:storage` contains Android-only providers and depends on
  `:core:storage-core` and `:core:model`. Providers know nothing about UI.
- Engines depend on domain contracts and their required processing libraries;
  they must not depend on app or UI modules.
- Each app wires platform services and repositories. Feature modules must not
  import another feature's internal state.

## Adding a module — checklist

1. A real implementation needs isolation (not a placeholder).
2. Document it here + in ARCHITECTURE.md in the same change.
3. Choose `commonMain`, JVM, Android or platform source sets based on actual
   API portability. Do not move Java stream, filesystem, Android or Win32 APIs
   into common code unchanged.
4. Add unit tests in the same commit and verify every supported consuming target.
