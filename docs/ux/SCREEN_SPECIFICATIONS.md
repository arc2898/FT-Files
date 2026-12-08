# Screen specifications

Every screen implements: loading, empty (or honest unavailable), permission-denied,
and error states. Layouts use FtSpacing/FtRadii tokens; see DESIGN_SYSTEM.md.

- **Onboarding (4 pages):** Welcome (brand + true capability bullets) →
  Storage access (three real grant cards w/ live status) → Appearance
  (theme + accent, applied instantly) → Finish (live grant summary) → Enter.
  Skippable into limited mode; nothing is assumed granted.
- **Home:** brand header (menu/search/settings) → headline + live location
  count → permission banner (when locked) → primary-storage hero card
  (letter, kind, usage bar, used/total/free, fs only if kernel-reported,
  access chip) → Connected Drives horizontal cards → Quick Access
  (Recent/Favorites/Downloads/Documents) → Categories (MediaStore counts,
  "—" when not queryable) → Recent Files (real history or honest empty
  card) → Storage Tools grid → footnote. Bottom padding clears the dock.
- **Browse:** volume rows (locked volumes route to details instead of a
  dead explorer) + standard folders that exist on this device.
- **Explorer:** sub-header (back/title/search/view-toggle/overflow) →
  breadcrumb chips → search-in-folder field → count + sort → list or
  adaptive grid (thumbnails for images) → floating selection bar
  (copy/cut/delete/share/favorite) or clipboard pill (paste/cancel) →
  context sheet (open/details/rename/copy/cut/favorite/share/extract/
  compress/vault/delete) → details sheet (metadata + on-demand SHA-256).
- **Drive details:** hero (usage, access) → information rows (letter with
  A–H picker, type, fs-or-unknown, access, provider, location) →
  browse button or permission CTA → tools (partitions; safe-removal note
  for removable media).
- **Tools hub:** grouped tool rows with live statuses (USB device count,
  vault existence) + recent tool events (real log).
- **USB Center:** device cards (name, VID:PID, class, interfaces, permission
  chip, real permission request) or guided empty state; mounted-volume note.
- **Partition Inspector:** mounted volumes card; SAF image picker (8 MiB
  bounded read); GPT/MBR result with proportional bar, entries, warnings;
  read-only safety note.
- **Image Writer:** 3-step stepper (Image → Target → Check) with real
  picker/USB data and an explicit capability stop (see IMAGE_WRITER.md).
- **Archive Manager:** picker or explorer-handoff source; entry list with
  sizes (drained from stream); entry details dialog; Extract-all (sibling
  folder for file sources, SAF destination staging for SAF sources) and
  single-file extraction for local sources; result dialog is verbatim.
- **Vault:** status card → create (password+confirm) / unlock → entry list
  (export via save-dialog, remove with confirmation) → crypto explainer +
  no-recovery warning. Auto-lock timer from Settings.
- **Image viewer:** black canvas, sampled bitmap, pinch zoom/pan, rotate,
  fit/zoom %, dimensions + metadata subtitle, share.
- **PDF viewer:** continuous pages (lazy render, cached), Page x of y,
  zoom levels, share, honest unsupported/password message.
- **Search:** scope subtitle, debounced query, recent-query chips (when
  idle), scanning progress with live counts, capped/bounded results.
- **Categories / Recent / Favorites:** provider/history-backed lists with
  permission-aware empty states.
- **Inspector:** device/build, app, volumes, permissions, USB host sections; refresh.
- **Plugins:** installed FT Line pack + live icon preview; discover section
  explains the Milestone-7 gate (no fake listings).
- **Settings:** grouped cards per AGENTS.md; every switch writes DataStore
  and changes behaviour; stateless rows are labelled status/info.
- **Permissions:** the three live grant cards (shared with onboarding).
