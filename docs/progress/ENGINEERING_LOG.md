# Engineering log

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

Files created this session: full Gradle project (settings/root/catalog/
wrapper), 6 module build files, core:model (2 files + tests), designsystem
(theme/tokens/icons/glass/common), storage (providers/registry/catalog/USB),
engines archive+partitions (+tests), app (manifest/res/icon, data layer,
vault crypto+manager, shell/navigation/sidebar, 15 feature screens),
AGENTS.md, opencode.jsonc, .opencode/agents×5 + commands×5, README,
docs/ tree (product/ux/architecture/security/storage/compatibility/testing/
decisions/progress). No production fake data anywhere; samples only in tests.
