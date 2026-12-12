# Engineering log

## 2026-12-09 — Dock motion + simplification checkpoint

**Dock animation principles implemented in `FtGlassDock`:** squash & stretch
(press squash; release stretch + spring); exaggerated selection; staggered
entrance with cap; interruptible `Animatable` + `animateFloatAsState`
retargeting; horizontal `horizontalScroll` + `ScrollableDefaults.flingBehavior`
fling; platform/Compose rubber banding + `FtDockMotion.rubberBand`; fling
squash/stretch pulse; immediate press; **Doherty threshold** 400 ms; quick
feedback target 100 ms; `FtDockMotion`. Applies to transparent floating
Dock/Capsule expanded + shared `FtGlassDock`; FtCompressedPill/FtMinimalDock
retain FtLiquidGlassSurface/FtGlassSurface + squash/stretch spring press;
Capsule `AnimatedContent` reuses selected page `navEnter`/`navExit` + Doherty
honoring transitions instead of fixed independent motion; no fabricated
animation progress.
`FtSkeleton`, `FtSkeletonScreen`, `FtDockSkeleton`; `FtLoadingState` skeleton;
no placeholder data; loading skeletons honest. `fullEffects` gates
exaggeration/stagger/fling pulse, not core state.

**Verification:** source changes only until Gradle results recorded; compile
retries blocked by intermittent `pwsh` os error 5; no emulator/screenshot or
physical test claimed.

## 2026-12-08 — Session 1: foundation + M1/M2/M3 core + engines + vault

Environment inspection: JDK 21.0.13 (Microsoft), Android SDK at
%LOCALAPPDATA%\Android\Sdk (platform 37.0 only, build-tools 35/36, NDK
27.2.12479018, CMake 3.22.1, emulator + AVD Medium_Phone_API_37.0),
Rust/Cargo 1.100.1 (cargo-ndk absent), Android Studio installed, Git 2.56.
No system Gradle — downloaded Gradle 9.6.0 distribution to bootstrap wrapper.

Version research (developer.android.com + live Maven metadata):
AGP 9.5.3 / Gradle 9.6.0 / Kotlin 2.4.10 (built-in Kotlin via compose
compiler plugin) / Compose BOM 2026.11.01 / compileSdk 37.1 minor DSL.
Verified: datastore-preferences 1.3.0, navigation-compose 2.10.2,
coroutines-android 1.11.0, core-ktx 1.19.1 (latest stable, not -rc).

Build iterations (all resolved):
1. Compose 1.13 needs compileSdk ≥ 37.1 → minor-level DSL; AGP
   auto-installed android-37.1 (licence pre-accepted). ✓
2. Pure JVM modules: compileJava(21) vs Kotlin(17) → JVM_17 alignment. ✓
3. Missing `dp` imports; icon registry init order; StorageVolume.state
   (no isMounted); UsbDevice hub via class 9; GPT loop index Long→Int. ✓
4. Lint: PackageInfo.longVersionCode API-28 guard for minSdk 24. ✓

Tests caught two real bugs (fixed + now green):
- ZIP `listEntries` reported size -1 for data-descriptor entries → engine
  now drains/counts each entry (sizes + CRC trustworthy).
- GPT GUID decoding used little-endian for the final 8 bytes → corrected
  to mixed-endian (first 3 fields LE, last 8 BE); type names now resolve.

Verification results (actually executed):
- `assembleDebug` BUILD SUCCESSFUL (full UI, 6 modules).
- `test` BUILD SUCCESSFUL — 16 unit tests (model/archive/partitions/vault).
- `lint` BUILD SUCCESSFUL after the NewApi fix.
- Emulator Medium_Phone_API_37.0 booted headless: "Boot completed in
  46748 ms" (emulator log). Skin 1080x2400.

Blocker encountered: host shell spawn began failing machine-wide
("failed to spawn pwsh.exe: Access is denied", os error 5) right after the
emulator launch — reproduced in the main session, a subagent session, and
an automation shell run. Consequences: git init/commit, canonical LICENSE
download, adb install/screenshot flow could not complete this session.
App/APK are unaffected (already built). Next session: restore pwsh
execution (WindowsApps alias/install health), then follow STATUS.md
"Exact next action" steps 1–3 verbatim.

## 2026-12-08 — Session 2: user-requested feature wave (compile pending)

Host pwsh spawn still denied machine-wide (checked repeatedly, incl. after
user said they'd restore it). All session-2 work is therefore code-complete
but **not yet compiled/device-verified** — first action on shell recovery is
`assembleDebug test lint` and fixing any session-2 compile errors.

User decisions: icon via supplied PNG (path `assets/source-icon-1024.png`
requested; vector recreation shipped meanwhile + generator script);
GitHub repo = public "FT-Files", push immediately when shell+gh auth work
(Oct 30/31 backdating explained as impossible on GitHub creation dates);
publisher details to be filled from the owner's GitHub profile after repo
creation (`DeveloperInfo` single-point TODO); minimal dock left circle opens
page switcher; Android tab = root folders + Android/data|media|obb.

Code changes: FtSettings.dockBehaviour/pluginIndexUrl/activeIconPackId;
FtCompressedPill + FtMinimalDock (designsystem); shell nested-scroll capsule
logic + switcher sheet + dock tabs (Home/Android/Tools/Settings, Vault out);
AndroidFoldersScreen + AndroidPackagesScreen replacing Browse;
DriveUsageBar everywhere drives appear; rich thumbnails (video/audio/PDF +
disk cache) + PreviewSheet + explorer preview bar; Device Care screen;
About/Privacy/Terms screens; PluginRepository (HTTPS+SHA-256, SVG parser)
+ PluginsScreen online discover/install/activate; launcher icon redraw +
tools/icons generator; plugins/index.json + publishing guide;
PACKAGE_USAGE_STATS permission. Docs updated (STATUS addendum, FEATURES,
NAVIGATION_MAP, DESIGN_SYSTEM, PLUGIN_ARCHITECTURE).

## 2026-12-08 — Session 3: shell restored, repo shipped, third feature wave

Server restart killed the stuck emulator shell session; pwsh spawns recovered
immediately. Session-2 code compiled after 8 fixes (gradient attr, Long const,
addPath pathData→List<PathNode> via PathParser.toNodes() — verified against
the Compose 1.13 jar with javap, queryStatsForUid uid ints, missing imports,
PluginsScreen graph param). assembleDebug+test+lint green; APK rebuilt.

Git/gh: initialised repo, first commit, `gh repo create FT-Files --public
--source=. --push` → https://github.com/arc2898/FT-Files (owner arc2898).
Second commit pointed DeveloperInfo + plugin index default at the real repo;
third commit (session-3 wave) pushed. Repo description shortened via gh.

Emulator (tools/verify-emulator.ps1, WMI-launched so qemu stays out of the
shell job): full walkthrough screenshots 00–15 in docs/evidence. Physical
phone (tools/verify-physical.ps1): install Success; Drive Details + Rename
+ inset fix visible in screenshots; guided taps unreliable because the
device was in active personal use (float tap coords also fixed in both
scripts). No further taps automated on the user's phone.

Session-3 code: app-wide statusBarsPadding (top-edge overlap fix — verified
in screenshot 15); internal VideoPlayerScreen (MediaPlayer + custom glass
controls/seek/speed/fullscreen, LibVLC later); ImageGalleryScreen
(HorizontalPager siblings for file/SAF/MediaStore, per-page zoom/rotate);
category animations (staggered entrance + float, reduced-effects aware);
drive rename (persisted labels via ShellViewModel overrides, Drive Details
dialog — sighted working on physical device); Media/Archives moved
Settings→About; copy trimmed (onboarding, tools, vault, repo description).

Icon: attached chat image never reached disk (`assets/source-icon-1024.png`
absent on re-check) — launcher still shows the vector recreation. User must
drop the PNG at that path; generator script is ready in tools/icons/.

## 2026-12-08 — Session 4: icon, office, Drive, Shizuku, polish wave

User dropped assets/source-icon-1024.png (1.28 MB). pip-installed Pillow,
generated legacy + adaptive densities; repointed anydpi layers to the PNG
artwork (transparent fg, vector monochrome). Launcher screenshot confirms
the new FT Files icon (duplicate shortcut on emulator = two installs).

LibreOffice: sparse blobless clone (android/kit/include, 17.8 MB, HEAD
5d0d470) into gitignored third_party/libreoffice-core + honest evaluation
doc. Shipped :engines:office (pure-JVM OOXML/ODF parser; subtree-scoped
DOM walk after first test failure exposed whole-document search bug) +
OfficeViewerScreen (word blocks, sheet grid, slide pager). Clone-free
fallback keeps the app shippable today; full LibreOfficeKit build is a
documented Linux-CI milestone, not a Windows session task.

Google Drive: PKCE auth + Keystore-wrapped refresh tokens + userinfo email,
Drive v3 provider behind StorageProvider (gdrive:<account>:<fileId>),
per-account mounted drives in DriveRegistry, changes.list polling sync with
tool-event logging. Needs user's own Android OAuth client id to exercise.

Shizuku: api+provider 13.1.5 (verified latest stable; class rikka.shizuku),
reflective newProcess (private in 13.x — verified via javap), shell-backed
provider for Android/data+obb, Settings status/permission flow, packages
screen "Open with Shizuku". Lint needed app-module deps for the manifest
provider class.

Also: status-bar inset verification (screenshot 15/17), description copy
trims, internal video player + side-swipe gallery + gallery grid, category
animations, drive rename (sighted on physical phone), Media/Archives moved
to About, animation/transition/language settings, advanced-tools gating,
pointer-tracked glass reflection physics, explorer address line + Modified
toggle + folder dates, selection-bar Compress + create-archive flow,
category/library grid toggles.

Verification actually run: assembleDebug+test+lint ✅ (20 unit tests),
emulator screenshots 00–17, install Success on emulator AND physical phone
(latest APK both). Git: session commits pushed to arc2898/FT-Files.
Interaction-verified pending: video playback of a real file, Drive sign-in
round-trip, Shizuku permutation on a Shizuku-running device.

Files created this session: full Gradle project (settings/root/catalog/
wrapper), 6 module build files, core:model (2 files + tests), designsystem
(theme/tokens/icons/glass/common), storage (providers/registry/catalog/USB),
engines archive+partitions (+tests), app (manifest/res/icon, data layer,
vault crypto+manager, shell/navigation/sidebar, 15 feature screens),
AGENTS.md, opencode.jsonc, .opencode/agents×5 + commands×5, README,
docs/ tree (product/ux/architecture/security/storage/compatibility/testing/
decisions/progress). No production fake data anywhere; samples only in tests.

## 2026-12-09 — Session 5 addendum (current repo reconstruction + feature wiring)

Library + Category multi-select:
- Shared `compressSelectedEntries` helper (`apps/android/src/main/kotlin/com/ftfiles/app/ui/common/LibraryCompress.kt`):
  real provider byte copying; recursive folder staging; nested depth guard; safe
  local staging names without renaming real children; unique output; no silent
  folder dropping; ZIP output; Downloads-if-writable else app cache; temp cleanup;
  no overwriting an existing output ZIP; honest failures. Both LibraryScreens and
  CategoryScreen call it. Empty + mixed selections are preserved; unreadable
  children throw; folders are not silently filtered.
- Shared `shareSelectedEntries` (`LibraryShare.kt`): ACTION_SEND_MULTIPLE;
  folders expanded to real contained files; empty folders reported; cache staging;
  FileProvider `content://` grants; no fabricated share success; read/copy errors
  reported. Both Library + Category call it.
- Library + Category selection keys are providerId|locator; Category list keys
  match; Delete confirmation lists exact real names; per-item delete results are
  checked; partial failures name items; rename/delete/reload/favorite cleanup
  wired where provider APIs permit; failed operations surface `Operation failed`.
- Info + rename flows no longer silently swallow rename/delete/share results.
- `FtCard` + `FileListRow` long-press/selected rendering reused; selection bar
  Delete/Compress/Favorite/Share/Info remains.

Customization:
- `FtGlassSurface`, `FtGlassDock`, `FtCompressedPill`, `FtMinimalDock` accept +
  forward `surfaceAlpha`, `style`; style hooks affect border, highlight, shadow
  treatment. No backdrop blur claim; standard Compose limitation documented.
- `FtFilesRoot` maps `FtDockStyle`→`FtGlassStyle`, passes `dockSurfaceAlpha` +
  `dockStyle` through Dock/Capsule/Minimal, clamps `dockTransparency` 0..1,
  consumes persisted `transitionStyle` for NavHost Slide/Fade/Scale/Spring +
  reduced-motion durations.
- Settings adds real Dock style, Dock opacity slider, Transition style controls;
  persisted `DOCK_STYLE`, `DOCK_TRANSPARENCY`, `TRANSITION_STYLE` keys were
  already present in `SettingsRepository`, now surfaced + consumed.
- Settings Full effects copy no longer promises opacity control; opacity has
  its own slider.

Verification in this session:
- A baseline scheduled compile (`ft-compile-check-once`) reported BUILD
  SUCCESSFUL before these edits.
- Final assemble + unit-test + lint check `ft-full-check` attempted. It failed
  at shell spawn before Gradle output. Full checks are NOT claimed green for
  this addendum. Host shell currently fails to spawn
  `C:\Users\arc\AppData\Local\Microsoft\WindowsApps\pwsh.exe` (os error 5);
  scheduled shell retries also report that host-spawn failure, not app errors.
- No emulator/device verification for this addendum; no fake success.
