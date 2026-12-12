# Changelog

## Unreleased

- **Simplification:** Home no longer shows a leading folder or top-right Settings;
  only one real Internal-storage drive remains on Home; Android Folders no
  longer repeats Drives; sidebar Archives removed; Settings File Management is
  reduced to **Confirm before deleting**; duplicate/unrelated clutter removed.
- **Private Folder:** Tools section replaced with completely locked Private
  Folder; no tools, files, history, diagnostics, Vault, plugins, or provider
  data shown. Dedicated top-right settings include **Remove all data** scoped
  only to `filesDir/private_folder`; no app-wide wipe.
- **Rainbow accent:** shared `FtAccent.CUSTOM` + persisted `customAccentHue`;
  full 36-hue palette on Android + Windows; preset accents retained; Android +
  Desktop persistence; readable on-primary contrast; invalid hue sanitized.
- **FT Classic online icon pack:** original declarative `ft-classic` pack
  (`home`, `folder`, `search`, `settings`, `lock`) + generated verified ZIP;
  checksum + size + HTTPS URL in `plugins/index.json`; in-app registry now
  applies packs to core icons + process restore; FT Classic activation also
  switches a real `MainActivityClassic` launcher alias + original adaptive
  vector icon when Android permits; built-in restore returns to FT Line +
  original launcher. No proprietary artwork; no downloaded code.
- **Transparent floating Liquid Glass:** dock background `surfaceAlpha=0`;
  no opaque plate; hairline/shadow/highlight floating; Kyant0 Backdrop
  `io.github.kyant0:backdrop:2.0.2` backdrop sampling + blur + vibrancy + lens
  + chromatic aberration for Dock/Capsule/Minimal; app content marked as
  backdrop; existing restrained fallback retained. Dock opacity no longer
  misrepresented. No backdrop blur overclaim beyond library verification.
- **Animations:** Slide/Fade/Scale/Spring NavHost transitions + persisted
  `transitionStyle`; reduced-motion handling; existing animation levels and
  Dock/Capsule/Minimal; page transitions. Capsule internal `AnimatedContent`
  reuses selected page transitions + reduced/off animation checks.
- **Dock motion principles:** volume-preserving squash & stretch; press squash,
  release stretch + spring; exaggerated selection; staggered entrance;
  interruptible `Animatable` + retargeting `animateFloatAsState`; horizontal
  fling + rubber-banding; fling squash/stretch pulse; immediate touch feedback;
  `FtDockMotion.DohertyThresholdMillis=400`; stagger capped within Doherty
  threshold; `QuickFeedbackMillis=100`; `RubberBandFactor`; `FlingMinVelocity`;
  `FtDockMotion.rubberBand`. `FtSkeleton`, `FtSkeletonScreen`, `FtDockSkeleton`;
  `FtLoadingState` renders skeleton, never fabricated content; reduced
  `fullEffects` disables exaggeration/stagger/fling pulse while retaining
  essential state feedback. **Unit-tested, compiled (Android + Windows) and
  emulator-verified; evidence in `docs/evidence/23-home-dock.png` and
  `24-settings-dock-styles.png`.**
- **Library + Category multi-select:** recursive real-content Compress/Share,
  per-item failure reporting, Delete confirmation, rename/delete/favorite/reload
  fixes; no overwrite for created ZIPs; empty/failed items are not silently
  dropped.
- **Version:** Android `versionCode=5`, `versionName=0.5.0`; Windows
  `packageVersion=0.5.0`.
- **Windows/shared architecture:** FT-Files uses shared `:core:model`,
  `:core:designsystem`, `:core:storage-core`, `:engines:*`; `apps:desktop`
  must not depend on Android `apps:android` / `core:storage`. Shared rainbow
  accent + icon registry seams. Kyant Backdrop is Android-only: `LiquidGlass.kt`
  lives in `core:designsystem` `androidMain`, while shared `Glass.kt` builds for
  every target without backdrop sampling; no fake parity claim.
- **Local Shizuku checkout vs pinned AGP:** the `third_party/shizuku/api`
  composite build uses AGP 9.5.3 while FT-Files pins 9.4.1, which makes Android
  dependency resolution fail with `AgpVersionCompatibilityRule`. Added
  `-PftSkipShizukuComposite` to force the pinned published Shizuku artifacts.
- **Automated verification:** `:apps:android:assembleDebug`, `all tests`
  (`test`), `:apps:android:lint` and `:apps:desktop:compileKotlin` all passed on
  the rebased tree; emulator smoke test passed (see STATUS.md).

## 0.4.0 — 2026-12-08

- Launcher icon from the supplied artwork (all densities + adaptive layers).
- Dock behaviours (Dock / Capsule scroll-compress / Minimal twin circles +
  page switcher), dock styles (Glass/Frosted/Glow/Bubble), pointer-tracked glass
  reflection physics. Icon-only dock.
- Android folders tab: drives with usage indicators, internal root folders,
  Android/data·media·obb package browsers, optional Shizuku unlock path.
- Built-in office viewer (.docx/.xlsx/.pptx/.odt/.ods/.odp), internal video
  player with custom controls, side-scrollable image gallery + grid overview.
- Google Drive: per-account mounted drives, PKCE sign-in, checksum-free
  OAuth with Keystore-wrapped tokens, polling sync.
- Device Care (cache cleaning, RAM/CPU), rich thumbnails + preview system,
  drive rename, category/library grids, explorer address line + Modified
  sorting, create-archive flow.
- Settings: animations/transitions/language, advanced-tools toggle,
  About/Privacy/Terms. LibreOffice core sparse-cloned for evaluation.

## 0.1.0 — in development (not yet released)

Foundation release in progress. Highlights:

- Gradle 9.6 / AGP 9.5.3 (built-in Kotlin) / Compose BOM 2026.11.01 project,
  6 modules, version-catalogue pinned dependencies.
- Complete design system: theme engine (System/Light/Dark × 5 accents),
  tokens, custom stroke icon set + registry, Liquid-Glass dock and surfaces.
- Adaptive shell: glass bottom dock (phone), slide-over + persistent
  sidebars, Navigation Compose graph, live operation indicator.
- Real storage foundation: File + SAF providers, drive registry with
  virtual letters, MediaStore catalogue, permission architecture.
- File manager: browse (list/grid), breadcrumbs, sort, in-folder search,
  multi-select copy/cut/paste/rename/delete/create/share/favorites,
  details with SHA-256, ZIP compression.
- Search, categories, recent/favorites (real history only).
- Internal image viewer + PDF viewer (PdfRenderer).
- Archive Manager: ZIP browse/extract (zip-slip safe).
- Partition Inspector: GPT/MBR parsing of chosen images (read-only).
- USB Center: real enumeration + Android permission flow.
- Image Writer: capability-gated flow (raw writing pending hardware milestone).
- Shadow Vault: AES-256-GCM + PBKDF2-HMAC-SHA256, import/export, auto-lock.
- Plugins screen + built-in FT Line icon pack.

Not released: no signed/play build yet. See docs/progress/STATUS.md for
verification levels per subsystem.
