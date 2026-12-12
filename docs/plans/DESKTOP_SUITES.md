# Desktop Suites Plan — Media, Office, Partitioning

Status: planning. Nothing below is implemented until its milestone lands in
`docs/progress/STATUS.md`.

## Media suite

| Piece | Engine | Notes |
|---|---|---|
| Image viewer | Compose + Skia decoding | **Implemented** (zoom, pan, rotate, gallery navigation) |
| Image thumbnails | Skia decode, disk cache | Planned; cache keyed by path+mtime |
| Video player | **LibVLC via JNA** | Planned. `vlcj` is GPLv3 and would force the app out of Apache-2.0, so we bind `libvlc.dll` (LGPL) directly with JNA, mirroring the Android app's LibVLC direction. Requires VLC's runtime libraries; absence is stated honestly. |
| Audio player | same LibVLC path | Planned with the video player |
| PDF viewer | Apache PDFBox (Apache-2.0) | Planned; page rendering to bitmaps |
| Quick Look | Compose overlay | Planned: Space previews the selection (image/text/PDF/office) |

## Office suite

The shared `:engines:office` pull-parser already reads DOCX/XLSX/PPTX/ODT/ODS/ODP
on both platforms. The desktop viewer reuses it for:

- read-only document rendering (text, sheets, slides),
- text export,
- later: full-fidelity editing through LibreOfficeKit (documented evaluation in
  `docs/office/LIBREOFFICE.md`).

## Partitioning suite

Read-only inspection ships first; every write step is capability-gated.

| Step | Status |
|---|---|
| Enumerate disks/partitions (Win32 + raw prefix) | Implemented |
| Parse GPT/MBR, sniff filesystems | Implemented (shared engine) |
| Backup partition table to a file | Planned (pure parser output + raw prefix copy) |
| Restore/repair partition table | Planned, admin + typed confirmation |
| Create/delete/resize partitions | Planned, admin + exact-target flow; Windows `diskpart` is never piped silently |
| Format filesystem | Planned last, explicit target + confirmation |

Rules stay: exact target identity shown, system/boot disk excluded, no operation
without explicit confirmation, and no fake progress.
