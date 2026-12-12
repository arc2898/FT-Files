# Roadmap

Milestones from the product spec, with honest state. A milestone is done
only when its acceptance criteria are evidenced (build + tests + device
verification where user-visible).

## M0 — Foundation ✅
Repo, Gradle 9.6/AGP 9.5.3/Kotlin 2.4.10/Compose BOM 2026.11.01 pinned,
modules (:core:model, :core:designsystem, :core:storage, :engines:archive,
:engines:partitions, :app), AGENTS.md, OpenCode agents/commands, docs tree,
licence inventory (AnExplorer Apache-2.0 reference-only; LibVLC GPL/LGPL
split documented). Git checkpoint pending shell recovery.

## M1 — Visual foundation + real shell 🟡 (code complete, device evidence in progress)
Design system (theme engine, 5 accents, tokens, custom icon set + registry),
glass dock, adaptive shell (drawer/persistent sidebar), onboarding with real
permission flows, home dashboard (real data only), explorer/search/settings
UIs wired to real state, loading/empty/error everywhere.
Remaining: emulator screenshots + fixes, physical-device pass.

## M2 — Storage foundation 🟡
Permission architecture ✅, SAF persisted trees ✅, MediaStore catalog ✅,
drive registry + virtual letters ✅, internal/external volumes ✅,
USB device discovery ✅ (enumeration). Remaining: SD/USB mounted-volume
device testing, filesystem detection hardening on real hardware.

## M3 — Complete file manager ✅ (core) / 🟡 (depth)
Browse/breadcrumbs/sort/grid-list/search-in-folder/details(SHA-256)/
rename/copy/move/delete/create/share/favorites/recent/operation manager ✅.
Remaining: WorkManager-backed scheduling for very large ops, drag-and-drop,
archive extraction conflict UX depth, provider capability polish (SAF rename
edge cases), search indexing (Room) if walk-based search proves slow.

## M4 — USB & storage workstation 🚧
Done: USB Center enumeration+permissions, GPT/MBR parser, partition
inspector (read-only), Image Writer capability flow, fs signature detection.
Next: cargo-ndk setup, Rust filesystem-core (ext read-only), USB Mass
Storage Bulk-Only Transport prototype in Kotlin→Rust, physical-hardware
verification matrix, only then partition editing/image writing claims.

## M5 — Media & documents 🟡
Done: internal image viewer, internal PDF viewer (PdfRenderer).
Next: LibVLC integration (licence-reviewed, LGPL binaries only), audio
service + mini-player, office rendering evaluation (LibreOfficeKit size/
licence study first).

## M6 — Archives 🟡
Done: ZIP browse/extract/compress (zip-slip safe, limits, progress).
Next: 7z/TAR/GZIP/BZIP2/XZ/Zstd via evaluated engines, password archives,
conflict resolution UX, decompression-bomb heuristics tuning.

## M7 — Plugins & customization 🚧
Done: icon registry seam + built-in FT Line pack + Plugins screen.
Next: declarative pack loading (signed, manifest-verified), theme packs,
plugin registry/discovery/install/remove lifecycle.

## M8 — Security & advanced 🟡
Done: Shadow Vault (AES-256-GCM/PBKDF2) + auto-lock.
Next: Keystore wrapping evaluation, network providers (SMB/SFTP/WebDAV)
with secure credential storage, storage diagnostics depth.

## M9 — Integration & release readiness ⏳
Full test matrix (unit/instrumentation/emulator/physical/USB hardware),
security + performance + accessibility reviews, licence audit, signed
release build. No release claim before this gate.

### 2026-12-09 session-5 checkpoint
- Library + Category multi-select hardened: recursive real-content Compress,
  recursive Share, honest per-item errors, rename/delete/favorite/reload wiring.
- Dock styling + transparency and page transition styles now wired from persisted
  settings through rendered shell + Settings; no backdrop-blur overclaim.
- Final `assembleDebug test lint` verification attempted; blocked by host shell
  spawn restrictions before Gradle ran, not a product failure or success.
  Emulator/device verification for this checkpoint remains pending.
