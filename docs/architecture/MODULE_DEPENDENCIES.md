# Module dependencies

```
:app ──► :core:model
  ├───► :core:designsystem ──► :core:model
  ├───► :core:storage ───────► :core:model
  ├───► :engines:archive ────► :core:model
  └───► :engines:partitions ► :core:model
```

Rules (enforced by review, see AGENTS.md):

- `:core:model` depends on nothing. It must stay Android-free so engines and
  tests run on the JVM.
- `:core:designsystem` depends only on `:core:model` (+ Compose). No storage,
  no feature knowledge.
- `:core:storage` depends on `:core:model` (+ coroutines). Providers know
  nothing about UI.
- Engines depend only on `:core:model` (currently not even that for most
  types) and the JDK — fully unit-testable.
- `:app` wires everything together through `AppGraph`. Feature packages
  (`feature/home`, `feature/explorer`, …) communicate via navigation routes
  and shared repositories, never feature-to-feature imports of internals.

## Adding a module — checklist

1. A real implementation needs isolation (not a placeholder).
2. Document it here + in ARCHITECTURE.md in the same change.
3. Pure-Kotlin modules: `kotlin.jvm` plugin + JVM 17 target alignment
   (see ADR-0001). Android libraries: `android.library`, namespace + minSdk 24.
4. Add unit tests in the same commit.
