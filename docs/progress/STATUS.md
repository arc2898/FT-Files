# STATUS — FT-Files

Last updated: 2026-12-09 (session 5). Evidence levels are exact:
implemented ≠ compiled ≠ unit-tested ≠ emulator-verified ≠ device-verified.

## Verified in this session

- **Environment:** JDK 21.0.13, Android SDK (platforms 37.0 + auto-installed
  37.1, build-tools 35/36, NDK 27.2.12479018, CMake 3.22.1), emulator 37.3.10,
  Rust 1.100.1 (cargo-ndk NOT installed), Android Studio present, Git 2.56.
- **Build:** `.\gradlew.bat assembleDebug` — **BUILD SUCCESSFUL** (full app).
- **Unit tests:** `.\gradlew.bat test` — **BUILD SUCCESSFUL**, 16 tests
  (model 4, archive 4, partitions 4, vault crypto 4). Tests caught and we
  fixed: streaming-ZIP entry sizes (drain-to-count) and GPT GUID endianness.
- **Lint:** `.\gradlew.bat lint` — **BUILD SUCCESSFUL** (1 NewApi error fixed:
  longVersionCode guard for minSdk 24).
- **Emulator:** Medium_Phone_API_37.0 booted headless — "Boot completed in
  46748 ms" in emulator log. **App install + screenshots NOT yet done**:
  the host shell spawn (`pwsh.exe`, os error 5 Access denied) failed
  machine-wide mid-session (also reproduced in a subagent session and via
  automation shell), blocking adb/gradle reruns through the harness.
  This is a host-environment fault, not an app failure; the APK exists at
  `app/build/outputs/apk/debug/app-debug.apk`.

## Implemented (compiled + unit-tested where pure)

- Toolchain: Gradle 9.6.0 wrapper, AGP 9.5.3 built-in Kotlin, Compose BOM
  2026.11.01, compileSdk 37.1 / target 37 / min 24 (ADR-0001).
- Modules: :app, :core:model, :core:designsystem, :core:storage,
  :engines:archive, :engines:partitions.
- Design system: theme engine + 5 accents, tokens, hand-drawn icon set +
  registry, glass dock/surfaces, shared components.
- Shell: Navigation Compose graph, glass dock (phone), persistent sidebar
  (≥700dp), slide-over drawer, live operation indicator.
- Onboarding + Permissions: real all-files/SAF/media flows with live status.
- Home: real drives/capacities, MediaStore category counts, real history.
- Explorer: File+SAF providers, breadcrumbs, sort, list/grid, in-folder
  search, multi-select ops (copy/cut/paste/rename/delete/create/share/
  favorite/compress), details sheet + SHA-256.
- Search: bounded provider walk + recent queries.
- Drives: registry, virtual letters + persisted overrides, drive details.
- Tools: USB Center (real enumeration + permission flow), Storage Inspector,
  Partition Inspector (mounted volumes + GPT/MBR image parser),
  Image Writer (capability-gated flow), Archive Manager (ZIP).
- Media/docs: internal image viewer (sampled decode, zoom/pan/rotate),
  internal PDF viewer (PdfRenderer).
- Vault: AES-256-GCM + PBKDF2-HMAC-SHA256(600k), create/unlock/import/
  export/delete, auto-lock. Crypto unit-tested incl. tamper/wrong-password.
- Plugins: built-in FT Line pack registered + preview; downloadable packs
  gated (Milestone 7) with security model documented.
- Settings: every control persisted via DataStore and wired to behaviour.

## Known issues / gaps

- ⚠️ Host shell spawn failure blocks: git init/commit, LICENSE canonical
  download, emulator install/screenshots, `lint` report archival. Retry
  when pwsh execution is restored; exact next steps below.
- Compose 1.13 deprecation warnings (non-blocking): `rememberModalBottomSheetState`
  → `rememberBottomSheetState`; `PasswordVisualTransformation` → secure text
  fields. Migrate during the next UI pass.
- Vault: no Keystore wrapping yet; no Argon2id (PBKDF2 per spec allowance).
- Password-protected ZIPs: extraction will fail noisily (engine has no
  decryption yet) — surfaced as an error, never silent corruption.
- Search is walk-based (bounded 30k entries); Room indexing is a later option.
- No physical-device verification of anything yet. USB/raw claims remain gated.

## Session 2 addendum — user-requested changes (code written, compile pending shell)

User decisions recorded: icon = recreate now + swap in their PNG when dropped at
`assets/source-icon-1024.png` (1024×1024 requested); GitHub = **public FT-Files,
push now** (Oct 30/31 cannot be backdated on GitHub — real dates will be used);
developer details = derive from their GitHub profile after repo creation
(`DeveloperInfo.GITHUB_URL` in LegalScreens.kt is the single TODO to update);
minimal-dock left circle = page switcher sheet; Android tab = root folders + Android/.

Implemented in code (NOT yet compiled — host pwsh spawn still failing):
- New layered-folder launcher icon (gradient bg + vector folders); generator
  script `tools/icons/generate_launcher_icons.py` + `assets/README-ICON.md`.
- Dock behaviour setting (Dock / Capsule / Minimal): Dock = current icon-only
  dock (names removed); Capsule = scroll-up compresses to pill (current page +
  settings), scroll-down expands (nested-scroll, AnimatedContent);
  Minimal = two corner circles (left = page switcher, right = Settings).
  Vault removed from dock (sidebar + Tools + Home tile remain).
- Browse dock tab replaced by **Android folders** tab: drives w/ usage bars,
  internal root folders, Android/data|media|obb package browsers (app icons,
  sizes, honest lock states; SAF limitation explained in Permissions).
- Drive occupancy indicators (DriveUsageBar) on Home hero/mini-cards,
  Android folders, sidebar, drive details.
- Thumbnail system v2: video frames, audio embedded art, PDF page-0 renders,
  disk cache (`cacheDir/thumbs`) + memory cache; Preview sheet (image/video/
  PDF/text excerpt/archive count/audio duration) + single-selection preview bar.
- Device Care screen: per-category cache cleaning, RAM (ActivityManager),
  per-core CPU freq + live utilisation (/proc), process PSS, StorageStats
  (own app; others with Usage Access). PACKAGE_USAGE_STATS declared.
- Legal: About / Privacy Policy / Terms screens + Settings section.
- Plugins online: HTTPS index fetch (default raw.githubusercontent.com
  FT-Files/FT-Files/main/plugins/index.json — owner TODO after `gh repo create`),
  SHA-256-verified installs, declarative icon-pack activation via built-in
  SVG path parser, `plugins/index.json` + publishing README in repo.
- Auto-adjust pass: Home categories adaptive columns (≥840dp → 4), explorer
  adaptive grid, wide ≥700dp persistent sidebar (existing).

## Session 3 addendum — shell restored, session-2 compiled, device-verified

- Host pwsh spawn recovered after server restart (emulator background session
  was holding the job). `assembleDebug test lint` all **BUILD SUCCESSFUL**
  with session-2 + session-3 code. New APK built and presented to user.
- **GitHub:** public repo created + pushed: https://github.com/arc2898/FT-Files
  (owner from `gh auth status`; commits ac4c78e → dd70511 → cebdc2a…).
  Plugin index default + DeveloperInfo now point at arc2898/FT-Files.
  Repo description shortened via `gh repo edit`.
- **Emulator evidence (docs/evidence/00–15):** splash (new icon), onboarding
  welcome/storage-granted/appearance/finish, home (real A:/B:/C: volumes,
  fuse+ext4 detected), Android folders, Tools, Device Care (real RAM +
  StorageStats), Settings (Dock behaviour), Capsule-compressed pill,
  Vault create form. All taps via tools/verify-emulator.ps1.
- **Physical device (FETOQ8TCXSLVIB5D):** APK installed successfully;
  screenshots show Drive Details incl. new **Rename** row working and the
  status-bar inset fix effective. Guided taps were unreliable because the
  device was simultaneously in active personal use (one screenshot caught
  the user's video app) — no further automated taps on the user's phone.
- **Session-3 features (compiled, emulator/physical evidence as noted):**
  status-bar inset padding app-wide; internal video player (custom glass
  controls, seek/speed/fullscreen; MediaPlayer engine, LibVLC later);
  side-scrollable image gallery (HorizontalPager over folder/media siblings);
  category animations (staggered entrance + gentle float, respects
  reduced-effects); drive rename (persisted labels); Media/Archives moved
  from Settings into About; copy trimmed shorter-but-detailed in
  onboarding/tools/vault/repo description.
- **Icon:** user's chat attachment never reached the workspace
  (`assets/source-icon-1024.png` absent) — launcher currently shows the
  vector recreation (splash screenshot 00). User must drop the PNG at that
  exact path; then run tools/icons/generate_launcher_icons.py + rebuild.

## Session 4 addendum — user wave 3 (built, tested, installed on both devices)

- **Icon:** user's PNG was dropped at `assets/source-icon-1024.png`; all
  densities generated (Pillow) and adaptive layers repointed — launcher
  screenshot (evidence/16) shows the new FT Files artwork on the emulator
  home screen (duplicate shortcut = two installs, harmless).
- **LibreOffice:** sparse blobless clone at third_party/libreoffice-core
  (17.8 MB, gitignored) + evaluation in docs/office/LIBREOFFICE.md.
  Shipped instead: `:engines:office` OOXML/ODF text/cell/slide renderer +
  OfficeViewerScreen (unit-tested, 20 tests total now).
- **Google Drive:** PKCE OAuth (user-supplied Android client id), Keystore-
  wrapped refresh tokens, Drive API v3 provider (list/read/write/rename/
  delete/copy/move), per-account mounted drives, changes.list polling sync
  (docs/storage/GOOGLE_DRIVE.md). Not device-verified end-to-end (needs the
  user's OAuth client + sign-in approval).
- **Android/data+obb:** Shizuku backend (api/provider 13.1.5, reflective
  newProcess, manifest provider) + Settings status/permission flow +
  "Open with Shizuku" in Android packages. Compile-verified; runtime needs
  a device with Shizuku installed/running.
- **Settings:** Animations (Full/Reduced/Off), Page transitions, Language
  (system/en/es via LocaleManager + locales_config), Advanced-tools toggle
  gating Tools/Home/sidebar advanced entries (default hidden = "normal"
  file-manager look), Google Drive section.
- **Glass dock physics:** pointer-tracked specular reflection + press spring
  on FtGlassSurface (dock/pill/minimal interactive).
- **Compression visible:** Explorer selection-bar Compress + Archive
  Manager create-from-files flow (SAF destination, tracked progress).
- **Explorer clarity:** address line under search (copyable), Modified sort
  quick-toggle, folder dates in subtitles.
- **Grids:** Category + Library list/grid toggles; gallery grid overview
  (tap thumbnail to jump); side-swipe already via pager.
- Copy trimmed (onboarding/tools/vault/repo description via gh).
- Verification: assembleDebug+test+lint ✅ (20 unit tests), emulator
  screenshots 16–17, latest APK installed on emulator AND physical phone
  (install Success on both). Video playback and Drive/Shizuku runtime
  paths remain device-interaction-verified-pending (no test media/account
  in this session).

## Session 5 addendum — Windows desktop product (FT-Files for Windows)

Owner decision: bring FT-Files to Windows "as it is, but more advanced", meeting
PC capabilities instead of mobile limits. Approach accepted: Compose Multiplatform
Desktop (Kotlin/JVM) — no JavaScript, no web wrapper (project rules). See
ADR-0004 and docs/architecture/DESKTOP_ARCHITECTURE.md.

- **Repository restructure:** `:app` → `:apps:android`, `:desktop` → `:apps:desktop`,
  new `:tools:benchmark`. Portable storage extracted to `:core:storage-core`
  (`StorageProvider`, `FileStorageProvider`); `:core:storage` keeps Android
  providers and depends on it via `api`. AGENTS.md module map updated.
- **Android build after extraction:** `:core:storage:compileDebugKotlin` ✅
  (after making `runStorage`/`validateEntryName` public provider helpers).
  Full `:apps:android:assembleDebug` after the module rename: ⏳ pending
  (host `pwsh` spawn outage mid-session; retry when the shell recovers).
- **Desktop toolchain:** Compose Multiplatform 1.12.2 + Kotlin 2.4.10, JDK 21.
  `:apps:desktop:compileKotlin` ✅ and `:apps:desktop:run` ✅ (window launched,
  closed cleanly, BUILD SUCCESSFUL). Design-system sources shared from
  `:core:designsystem` (pure Compose, no Android APIs).
- **Desktop D1 implemented (code written):** Finder-style persistent-sidebar
  shell; Home (real drives, quick access, system info); Explorer (real Windows
  paths, breadcrumbs, multi-select, copy/cut/paste, rename, delete with confirm,
  new folder, sortable columns, bounded recursive search, details panel, context
  menus, keyboard shortcuts); Drives; USB Center (real Get-Disk/Win32 data);
  Partition Inspector (raw `\\.\PhysicalDriveN` prefix + shared GPT/MBR parser,
  image files without elevation); Archive Manager (shared ZIP engine);
  Settings (persisted under %APPDATA%\FT-Files); right-click "Write to USB…"
  for ISO/IMG/RAW (system/boot disk never offered, typed confirmation, access
  probed for real).
- **Benchmark harness:** `:tools:benchmark` module + docs/performance/BENCHMARKS.md
  methodology (W1–W9 workloads, Explorer/robocopy baselines, no unmeasured claims).
  Harness compiles ✅; a first measured run is pending (host shell outage).
- **Android assembleDebug is currently blocked by pre-existing untracked WIP files**
  (`apps/android/.../feature/categories/CategoryScreen.kt`,
  `.../feature/library/LibraryScreens.kt`): they do not parse (duplicated function
  signature inside `GridEntryCard`; a syntax error in LibraryScreens). They are
  user/other-agent work and were left untouched. `:core:storage:compileDebugKotlin`
  (the module this session changed) passes.
- **Pending verification (host shell outage):** the benchmark run and the
  post-restructure Android assembleDebug. The pwsh spawn failure (os error 5) is a
  host fault, documented before in this file.

## Exact next action (when shell works)

1. `git init`, add LICENSE canonical text, first checkpoint commit.
2. Re-run `assembleDebug test lint` fresh; install APK on the booted
   emulator; capture onboarding→home→explorer→tools→settings screenshots
   into `docs/evidence/`; fix any runtime crashes found.
3. Grant all-files via appops; verify explorer lists real /sdcard content;
   exercise vault create/import/export on-device; record evidence levels.
4. Then: M4 spike — install cargo-ndk, decide UniFFI vs raw JNI for
   filesystem-core; LibVLC licence review for M5.
