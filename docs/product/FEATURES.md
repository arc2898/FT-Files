# Feature matrix (honest status)

Legend: ✅ shipped+tested · 🟡 shipped (needs more device verification) ·
🚧 gated by capability/milestone (UI explains why) · ⏳ planned

| Area | Feature | Status |
|---|---|---|
| Shell | Glass dock + Dock/Capsule/Minimal behaviours (scroll-compress pill, twin-circle minimal w/ page switcher), sidebar (phone drawer / tablet persistent), adaptive layout | 🟡 session-2 code, compile pending |
| Android folders tab | Root folders + Android/data·media·obb package browsers (app icons/sizes, honest locks) | 🟡 session-2 code |
| Device Care | Cache cleaning per category, RAM/CPU live telemetry, StorageStats | 🟡 session-2 code |
| Previews | Rich thumbnails (video/PDF/audio) + preview sheet + selection preview bar | 🟡 session-2 code |
| Legal/About | About, Privacy Policy, Terms screens (publisher details from GitHub owner) | 🟡 session-2 code |
| Home | Real primary storage, connected drives, quick access, categories w/ MediaStore counts, recent (real history), tool shortcuts | ✅ |
| Explorer | Browse File/SAF, breadcrumbs, sort, list/grid, search-in-folder, multi-select, copy/cut/paste, rename, delete, create folder, share, favorite, details+SHA-256, compress ZIP | ✅ |
| Search | Filename walk (bounded, cancellable) + recent queries | ✅ |
| Permissions | All-files settings flow, SAF picker+persist, media runtime, live recheck | ✅ |
| Settings | Theme/accent/effects/haptics/dock labels/default view+sort/hidden/confirm-delete/vault auto-lock — all persisted & wired | ✅ |
| Drives | Registry, virtual letters (persisted overrides), capacity/fs/access, drive details | ✅ |
| USB Center | Real enumeration, interface inspection, real permission requests, event log | 🟡 (no physical device yet) |
| Partitions | Mounted info + GPT/MBR image parser (unit-tested) + fs signatures | ✅ read-only |
| Image Writer | Step flow w/ real picker + USB detection; raw write gated | 🚧 Milestone 4 HW |
| Archives | ZIP browse/extract (zip-slip safe), compress ZIP; 7z/tar/… ⏳ | 🟡 ZIP done |
| Image viewer | Internal sampled decode, zoom/pan/rotate/share | ✅ |
| PDF viewer | Internal PdfRenderer continuous scroll + zoom | ✅ |
| Office viewer | — | ⏳ Milestone 5 engine evaluation |
| Media playback | External apps today; LibVLC internal | 🚧 Milestone 5 |
| Shadow Vault | AES-256-GCM + PBKDF2, import/export/delete, auto-lock (unit-tested crypto) | ✅ |
| Plugins | Built-in icon pack; online index (GitHub raw) + SHA-256-verified declarative pack installs/activation | 🟡 session-2 code (index live after repo push) |
| Icon packs | FT Line built-in, registry seam | 🟡 |
| Network (SMB/SFTP/WebDAV) | — | ⏳ Milestone 8 |
| Filesystem userspace readers (ext/Btrfs) | Signature detection only | 🚧 Milestone 4+ |
| Root/privileged ops | — (separated, labelled, not shipped) | ⏳ optional |
