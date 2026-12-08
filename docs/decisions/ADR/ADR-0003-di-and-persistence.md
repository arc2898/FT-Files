# ADR-0003 — Manual dependency graph (Hilt deferred) and persistence choices

Date: 2026-12-08 · Status: accepted

## Decision

- **Dependency injection:** a single manual graph (`AppGraph`) constructed in
  `FtFilesApplication`. Hilt is deferred: it needs KSP whose version must
  align with AGP 9.5's built-in Kotlin (KGP 2.2.10+), an avoidable risk at
  foundation stage. The graph is the only construction site, so swapping to
  Hilt later touches no call sites. ViewModels receive `AppGraph` via a tiny
  `GraphViewModelFactory`.
- **Preferences:** DataStore Preferences (`SettingsRepository`) exposing a
  `StateFlow<FtSettings?>`. Every setting changes real behaviour.
- **History/favorites/tool events:** app-private JSON file
  (`HistoryRepository`, atomic write-then-rename, tolerant parse). Entries are
  created only by real user actions. Room is deferred until query/index needs
  justify its KSP/codegen cost (search indexing milestone).
- **Navigation:** Navigation Compose 2.10.2 with string routes. The custom
  glass dock drives it with `popUpTo(saveState)` tab semantics; typed routes
  (kotlinx.serialization) can be adopted when the route graph stabilises.

## Consequences

Fewer moving parts at foundation time; all choices are reversible behind the
repository/graph seams. Revisit when: background operations need WorkManager
scheduling (Milestone 3+), or search indexing needs Room (Milestone 3).
