# Changelog

## 0.4.0 — 2026-12-08

- Launcher icon from the supplied artwork (all densities + adaptive layers).
- Dock behaviours (Dock / Capsule scroll-compress / Minimal twin circles +
  page switcher), dock styles (Glass/Frosted/Glow), pointer-tracked glass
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
