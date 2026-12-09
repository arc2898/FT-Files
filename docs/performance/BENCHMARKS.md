# Performance Benchmarks — FT-Files for Windows

Goal: **beat Windows Explorer on real, reproducible measurements** for everyday
storage operations. A win is only claimed when the numbers below say so.

## Rules

- Never claim "faster" without a measurement on the same machine, same source data,
  same destination disk.
- Report the distribution (median of ≥5 runs), not the best run.
- Separate cold-cache from warm-cache results.
- Record the environment: CPU, RAM, disk model, filesystem, Windows build.
- If FT-Files loses, say so and keep the number in the table.

## Workloads

| ID | Workload | Metric |
|---|---|---|
| W1 | Enumerate a folder with 10,000 files | items/s, wall ms |
| W2 | Recursive walk of a 100,000-file tree | files/s |
| W3 | Copy one 1 GiB file (NTFS → NTFS, same disk) | MiB/s |
| W4 | Copy 5,000 small files (64 KiB) | files/s, MiB/s |
| W5 | Move within one volume (rename) | ops/s |
| W6 | Move across volumes | MiB/s |
| W7 | Search a folder tree by name substring | results/s, wall ms |
| W8 | App cold start to first usable frame | ms |
| W9 | Idle memory after browsing 10 folders | RSS MiB |

## Baselines

- **Windows Explorer** for copy/move/search/startup: manual timed runs on identical
  source and destination, screen-recorded or stopwatch-logged (Explorer exposes no
  scriptable timing; its copy engine is the kernel `CopyFileEx` path).
- **robocopy** as the scriptable proxy for Explorer's kernel copy path:
  `robocopy src dst /E /NFL /NDL /NJH /NJS`.
- **java.io.File** enumeration as the JVM baseline for W1/W2.

## Targets (to be validated, not asserted)

- W1/W2: ≥ 1.2× Explorer-equivalent enumeration (Win32 `FindFirstFileExW` + parallel metadata).
- W3: ≥ 1.0× robocopy (kernel copy via `CopyFileExW`), with responsive UI and progress.
- W7: ≥ 2× Explorer search on the same tree (background index vs. on-demand walk).
- W8: < 1.5 s cold start.

## Harness

The in-repo harness lives in `tools/benchmark` (JVM) and exercises the shared
storage layer directly:

```
.\gradlew.bat :tools:benchmark:run --args="<directory>"
```

It prints per-workload medians for the JVM implementations. Explorer/robocopy
baselines are run manually with the same directory arguments and recorded beside
them in `docs/performance/RESULTS.md` (created when the first run is executed).
