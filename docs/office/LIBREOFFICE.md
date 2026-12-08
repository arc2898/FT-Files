# Office rendering — LibreOffice evaluation (2026-12-08)

## Clone status

`third_party/libreoffice-core` contains a **sparse, blobless clone** of
https://github.com/LibreOffice/core (depth 1, `--filter=blob:none`,
sparse-checkout: `android/`, `kit/`, `include/` — 17.8 MB checked out,
HEAD `5d0d470 tdf#147132`). It is **gitignored** (not committed): it is a
local reference/build tree, not vendored source. Disk has 318 GB free, so
space is not the constraint — build complexity is.

## Why a full LibreOffice Android build is not this milestone

- LibreOffice's Android target (experimental, via LibreOfficeKit in
  `android/` + `kit/`) historically builds on Linux with the full native
  toolchain (gcc/autotools + NDK cross layers, ~tens of GB intermediate
  artefacts, hours of compile time) and produces 100 MB+ of native
  libraries. Building it on Windows for shippable ABIs is a dedicated
  multi-day native-engineering effort, not a session task.
- Its licence surface (MPL-2.0/LGPL-3+, plus bundled third-party deps in
  `third_party`/`module` trees) needs a dedicated review before shipping
  binaries in an Apache-2.0 app.

## What shipped instead (honest interim)

`:engines:office` + `OfficeViewerScreen`: dependency-free read-only
rendering of the OOXML/ODF XML parts —
- .docx: paragraphs/headings/tables in reading order,
- .xlsx: shared/inline strings + cell values, sheet switching, grid view,
- .pptx: slide texts with pager + side-swipe,
- .odt/.ods/.odp: content.xml extraction.
Legacy binary .doc/.xls/.ppt are reported unsupported (no guessing).
This covers everyday "open and read" needs without pretending to be a
LibreOffice-grade layout engine. Unit-tested with synthetic packages.

## Recommended path to full fidelity (Milestone 5+)

1. Build LibreOfficeKit for Android on Linux CI (arm64-v8a first) from the
   cloned tree at a pinned commit; measure .so size/startup.
2. Licence review (MPL/LGPL redistribution + source offer) before bundling.
3. Integrate behind the same OfficeViewerScreen contract (engine swap),
   keeping the XML renderer as the lightweight fallback.
