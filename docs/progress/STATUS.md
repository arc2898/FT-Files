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

## Session 7 addendum — Desktop D3 (tabs, split, layouts, live drives/EFI, menus, drag source)

Owner review: previous launch had not landed the requested visible changes.
Implemented and compile-verified in `:apps:desktop`:

- **Sidebar Quick Access** section (Desktop/Documents/Downloads/Pictures/Music/Videos/Home),
  hideable in Settings → Sidebar; pinned Favorites remain separate and editable.
- **Live drive detection:** drives re-enumerated every 3s in `AppState`; state only
  changes when the OS-visible signature changes. **EFI partitions** are detected
  periodically and shown under Locations with Mount/Unmount (Z: preferred) and Browse.
- **Compact search:** 30dp field (Enter searches, Esc clears) replacing the tall field.
- **Layouts:** List / Grid / Columns view modes (`explorerViewMode` persisted),
  switchable from the explorer title row.
- **Tabs + split view:** tab strip with new/close/select, independent explorer
  state per tab, Split view button showing two panes side by side.
- **Context menu:** Windows-style grouped menu (quick Cut/Copy/Rename/Delete row,
  Open/Open with/Show in Explorer, archive/compress group, Pin/Copy path/Properties),
  34dp rows instead of the tall tower list.
- **Drag & drop:** rows/cells are drag sources (Compose `dragAndDropSource` with an
  AWT file-list transferable for cross-app drops) and folder rows/grid cells +
  list/grid backgrounds are drop targets importing with collision-safe names.
- **Verification:** `:apps:desktop:compileKotlin` ✅; app launched via
  `:apps:desktop:run` (window started, no runtime exception in log). A screenshot
  capture was attempted but the host `pwsh` spawn failed (os error 5, known fault);
  graphical sign-off is the owner's live test of the running window.

## Session 9 addendum — natural glass, no shine animation, same-folder drop guard

Owner feedback on D4 screenshots:

- **Shining animation removed:** the travelling sheen band and pointer-tracked
  specular radial highlights are gone from desktop glass surfaces and cards.
- **Natural liquid glass:** dark tint removed. Glass is now a near-clear white
  material (low alpha) with a bright rim and faint static top light. When a
  wallpaper is set and glass effects are on, the wallpaper itself is genuinely
  blurred with a Skia blur (`decodeBlurredImage`) behind the clear material -
  the honest Compose Desktop equivalent of frosted glass, since the platform
  exposes no backdrop-sampling blur for live UI content. Glass off = opaque
  surfaces + sharp wallpaper.
- **Same-folder drag/drop bug fixed:** `importFiles` now skips sources already
  in the destination folder and destinations inside the source itself, instead
  of manufacturing "(2)" duplicates; status reports skipped items.
- **Verification:** `:apps:desktop:compileKotlin` ✅ after the previous window
  closed; the natural-glass build was relaunched via `:apps:desktop:run` and
  started cleanly. Screenshot capture remains blocked by the host `pwsh` spawn
  fault while the app runs; graphical sign-off is the owner's live test.

## Session 8 addendum — Desktop D4 (grid, reactive glass, colour wheel, menu placement, search)

Owner screenshots from the D3 build drove these fixes (all in code):

- **Grid arrangement:** uniform `GridCells.Fixed(columns)` computed from pane width,
  cells `fillMaxWidth` at a fixed 118dp height (previously intrinsic widths).
- **Reactive liquid glass:** the Glass effects toggle now actually controls
  `LocalFtGlassEnabled`, provided by the desktop shell. `FtCard` and desktop
  `glassSurface` become translucent with a pointer-tracked specular highlight,
  press spring and a travelling sheen over the wallpaper/gradient backdrop;
  off = fully opaque. (True backdrop-sampled blur is not exposed by Compose
  Desktop; translucency + speculars are the honest desktop equivalent.)
- **Colour wheel accent:** rainbow pills replaced by an HSV wheel (draggable hue
  ring + marker) and a brightness bar; hue/brightness persist and feed
  `FtTheme(customAccentBrightness)`.
- **Search:** debounced live search as you type, archive-aware results, and
  text-field focus tracking so Enter/Ctrl+A inside search/address no longer
  trigger explorer shortcuts (the preview-key hijack bug).
- **Context menus:** one root-anchored `Popup` per pane at the exact cursor
  (list root position + local offset), shared by List/Grid/Columns — Columns
  right-click now works; per-row anchored dropdowns removed.
- **Tabs:** fixed 168dp tab width with ellipsis titles.
- **Verification:** `:apps:desktop:compileKotlin` ✅; `:apps:desktop:run` started
  the window cleanly. Screenshot capture again blocked by the host `pwsh` spawn
  fault (os error 5); graphical sign-off is the owner's live test.

## Session 6 addendum — Desktop D2 (menus, glass, media, ports)

Owner review round on the Windows app. All items below are in `:apps:desktop`:

- **Archives integrated, section removed:** Archive Manager page deleted; archive
  actions live in the right-click and three-dot menus (open/extract/compress), and
  archives open like folders (browse entries, extract entry or all, breadcrumb
  `zip › inner/path`). ZIP entry count previewed in the details panel.
- **Glass everywhere + themeable background:** transparent chrome panels
  (sidebar/status/details) over an accent-gradient or user wallpaper backdrop
  (`%APPDATA%\FT-Files\settings.properties` persists the image path). Restores
  the FT glass identity the owner expected to "detect".
- **Media:** built-in image viewer (wheel zoom, pan, rotate, gallery next/prev);
  preview pane for images/text/ZIP/video facts. Video player deferred: `vlcj` is
  GPLv3, so the planned binding is LibVLC directly via JNA (LGPL).
- **Port Manager:** Settings → Network ports; real listening TCP/UDP endpoints,
  owning processes, per-process bar chart.
- **Sidebar:** Home row added, Tools group removed, collapsible sections.
- **Right-click:** opens at the cursor, selects the clicked row first, row and
  background menus no longer overlap.
- **Open with:** default app, Windows "Open with another app…" dialog, built-in
  image viewer.
- **Drag & drop in:** files/folders dropped from Windows Explorer are copied into
  the current folder with collision-safe names.
- **App icon:** `assets/source-icon-1024.png` used for the window/taskbar icon.
- **Plans:** `docs/plans/DESKTOP_SUITES.md` (media, office, partitioning suites).
- **Verification:** `:apps:desktop:compileKotlin` ✅ and `:apps:desktop:run` ✅
  (app launched and closed cleanly). Deferred: grid/icon layouts, tabs, split
  view, drag-out source, sidebar item reordering, LibVLC player, Mac icon packs.

## Exact next action (when shell works)

1. `git init`, add LICENSE canonical text, first checkpoint commit.
2. Re-run `assembleDebug test lint` fresh; install APK on the booted
   emulator; capture onboarding→home→explorer→tools→settings screenshots
   into `docs/evidence/`; fix any runtime crashes found.
3. Grant all-files via appops; verify explorer lists real /sdcard content;
   exercise vault create/import/export on-device; record evidence levels.
4. Then: M4 spike — install cargo-ndk, decide UniFFI vs raw JNI for
   filesystem-core; LibVLC licence review for M5.

## Session 5 continuation checkpoint — Android multi-select + Liquid Glass

**Code areas touched (verification pending):**
- `apps/android/src/main/kotlin/com/ftfiles/app/feature/library/LibraryScreens.kt`
- `apps/android/src/main/kotlin/com/ftfiles/app/feature/categories/CategoryScreen.kt`
- `apps/android/src/main/kotlin/com/ftfiles/app/ui/common/LibraryCompress.kt` (new)
- `apps/android/src/main/kotlin/com/ftfiles/app/ui/common/LibraryShare.kt` (new)
- `core/designsystem/src/main/kotlin/com/ftfiles/designsystem/components/Glass.kt`
- `apps/android/src/main/kotlin/com/ftfiles/app/ui/FtFilesRoot.kt`
- `apps/android/src/main/kotlin/com/ftfiles/app/feature/settings/SettingsScreen.kt`
- `apps/android/src/main/kotlin/com/ftfiles/app/data/SettingsRepository.kt`

**What changed:** recursive real-content Compress + recursive Share for selected
files/folders; no silent filtering/overwriting; per-item failures; multi-select
Delete confirmation; rename/delete/favorite/reload; `dockStyle`, `dockTransparency`,
`transitionStyle` surfaced in Settings and consumed by rendered shell; Glass style
hooks forwarded; Slide/Fade/Scale/Spring page transitions; reduced-motion handling.

**Verification actually available in this checkpoint:** prior baseline scheduled
compile passed before this addendum; **final assembleDebug + test + lint not run
successfully** because `pwsh.exe` cannot spawn (WindowsApps alias, os error 5);
`ft-full-check` was attempted and failed at shell spawn before Gradle output;
git status/diff also unavailable through shell. No emulator/device verification
or full test/lint success is claimed for these changes. Concurrent unrelated
changes must not be overwritten. Other `ft-*` checks were cleaned.

**Next when shell works:** `git diff` inspection incl. concurrent work; `git status`;
`.\gradlew.bat :apps:android:assembleDebug :apps:android:testDebugUnitTest :apps:android:lint -x test`;
record exact failures; emulator checks for multi-select, recursive ZIP/share,
dock styles/opacity + transitions; update verification levels.

## Session 5 user-requested simplification + customization checkpoint

**Requested + implemented in source (compile checks pending):** Home remove
folder + Settings top-right; single internal-storage Home; Sidebar Archives
removed; Private Folder replaces Tools + scoped `Remove all data` + dedicated
settings + locked/no-clutter; Android Folders Drives removed; Settings only
Confirm before deleting; rainbow accent + custom hue + presets + shared
Desktop; **FT Classic** online icon pack + generated checksum + in-app restore
+ launcher alias + version restore; transparent floating dock + Kyant0
Backdrop; Slide/Fade/Scale/Spring; version 0.5.0; Windows shared accent + docs.

**Architecture:** `apps:android`, `apps:desktop`, `core:model`,
`core:designsystem`, `core:storage-core`, `engines:*`; no Android deps in
Desktop; shared FtTheme/FtIconRegistry; Android Kyant Liquid Glass vs separate
Windows transparent styling; **Kyant Liquid Glass not silently claimed on
Desktop**; concurrent changes detected + not intentionally reverted.

**Dock motion addendum:** squash & stretch, exaggeration, staggering,
interruptible, fling, rubber banding, Doherty 400ms, skeleton screens;
`FtDockMotion`, `FtSkeleton`, `FtSkeletonScreen`, `FtDockSkeleton`;
`FtLoadingState` skeleton.

**Dock motion verification (emulator):** unit-tested (`:core:designsystem`
`commonTest` via `jvmTest`), compiled for Android + Windows, and emulator-verified:
onboarding, Home dock navigation (Home/Android/Tools/Settings), and the
Dock/Capsule/Minimal selector all work and persist (`dock_behaviour` in DataStore).
Full `test` + `:apps:android:lint` passed after rebasing onto the newer remote
main (KMP design-system migration). Evidence: `docs/evidence/23-home-dock.png`,
`docs/evidence/24-settings-dock-styles.png`. Not yet verified on physical
hardware; press/fling feel needs a human eye on a real device.

**Known environment issue:** the local `third_party/shizuku/api` composite build
uses AGP 9.5.3 while this project pins 9.4.1, so Android resolution fails with
`AgpVersionCompatibilityRule`. Use `-PftSkipShizukuComposite` to build from the
pinned published Shizuku artifacts until the checkout's AGP is aligned.
