# Navigation map

Tab roots (dock): `home`, `androidFolders`, `tools`, `settings` (icon-only).
Sidebar adds: Recent, Favorites, categories, drives, tools incl. Device Care,
Shadow Vault, Plugins. Routable non-tab: `vault` (sidebar/Tools/Home tile).
Tab switches use save-state popUpTo so each tab keeps its stack/scroll.
Compact dock behaviours (Settings → Dock behaviour):
- **Dock** — full dock always visible.
- **Capsule** — scroll up compresses to pill (current page + settings); scroll down expands.
- **Minimal** — two corner circles: left current page (opens switcher sheet), right Settings.

## Routes

| Route | Screen | Notes |
|---|---|---|
| `home` | Home dashboard | Hero storage, drives, quick access, categories, recent, tools |
| `androidFolders` | Android folders | Drives (usage bars), internal root folders, Android/data·media·obb entry cards; locked volumes route to drive details |
| `androidPackages/{kind}` | Android packages | Per-kind package folders w/ app icons + computed sizes; honest lock state |
| `tools` | Tools hub | USB Center / Image Writer / Partitions / Archives / Inspector / Vault / recent tool events |
| `vault` | Shadow Vault | Create / unlock / import / export / auto-lock |
| `settings` | Settings | Appearance, files, storage, media, archives, security, plugins, advanced |
| `explorer/{provider}/{locator}?title=` | File explorer | Breadcrumbs, list/grid, sort, search-in-folder, multi-select, ops |
| `drive/{driveId}` | Drive details | Capacity, fs, access, letter picker, browse |
| `category/{category}` | MediaStore category | Images/Videos/Audio/Documents/Archives/APK |
| `recent` / `favorites` | History lists | Only real recorded entries |
| `search?provider=&locator=&title=` | Search | Bounded provider walk + recent queries |
| `image/{provider}/{locator}?name=` | Image viewer | Internal: zoom/pan/rotate/share |
| `pdf/{provider}/{locator}?name=` | PDF viewer | PdfRenderer, continuous scroll |
| `systemCare` | Device Care | Cache categories + clean, RAM/CPU telemetry, other-apps caches (Usage Access) |
| `about` / `privacy` / `terms` | About & legal | Publisher info, Privacy Policy, Terms & Conditions |
| `usbCenter` | USB Center | Real UsbManager enumeration + permission requests |
| `inspector` | Storage Inspector | Live device/volume/permission diagnostics |
| `partitions` | Partition Inspector | Mounted volumes + GPT/MBR image parsing (read-only) |
| `imageWriter` | Image Writer | Capability-gated flow (see IMAGE_WRITER.md) |
| `archives?locator=&provider=&name=` | Archive Manager | ZIP browse/extract |
| `plugins` | Plugins & icon packs | Built-in pack active; downloadable packs gated to Milestone 7 |
| `permissions` | Storage access | All-files / SAF / media, live status |

## Sidebar groups

MAIN (Home, Browse) · LIBRARY (Recent, Favorites, Images, Videos, Music,
Documents) · LOCATIONS (one row per real drive) · TOOLS (USB Center, Image
Writer, Partitions, Archives, Storage Inspector, Shadow Vault) ·
MANAGE (Plugins & icons, Settings).

## Back behaviour

Explorer intercepts back to pop its breadcrumb stack before leaving the
destination. Vault never locks on picker-pause (auto-lock timer only).
Onboarding is pager-internal; system back exits the app from page 1.
