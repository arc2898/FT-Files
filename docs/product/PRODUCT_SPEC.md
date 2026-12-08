# Product specification (summary)

FT-Files is an advanced Android storage workstation — not a conventional
file browser. It combines an Apple-Files-simple organisational model with
desktop-class storage administration:

- File management across drives (virtual letters A:, B:, C:…), SAF folders,
  media library, app-private storage — with real operations throughout.
- Storage intelligence: mounted-volume registry, kernel filesystem
  detection where Android reports it, GPT/MBR inspection of disk images,
  filesystem signature detection (ext/Btrfs userspace readers are a gated
  later milestone, never implied early).
- USB/OTG toolkit: real device enumeration and permission flows today;
  partition editing and bootable image writing only after verified raw
  transport on physical hardware.
- Media & documents: internal image viewer and PdfRenderer-based PDF
  viewer now; LibVLC playback and office rendering in Milestone 5 after
  licence/engine evaluation.
- Archives: ZIP browse/extract/compress now (traversal-safe); more formats
  as evaluated engines (Milestone 6).
- Shadow Vault: AES-256-GCM encrypted private storage with PBKDF2-HMAC-SHA256.
- Extensibility: icon-pack registry now; signed declarative packs/extensions
  in Milestone 7. No arbitrary code execution, ever.
- Customisation: themes, accents, dock, density/effects, icon packs.

## Non-negotiables

1. No fabricated data in production — ever.
2. Every visible control performs its advertised function or explains its gate.
3. Honest capability reporting per device (root/hardware/milestone labels).
4. Kotlin/Compose app; Rust/C++ only where they earn it; no JavaScript.
5. Security (authenticated crypto, safe extraction, exact-target destructive
   flows) over convenience.

Full behavioural detail lives in SCREEN_SPECIFICATIONS.md, FEATURES.md,
and the subsystem docs under docs/storage, docs/security, docs/architecture.
