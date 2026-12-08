# Device capabilities (as reported at runtime)

FT-Files checks capabilities live; this page lists the checks, not promises.

| Capability | How FT-Files detects it | Where shown |
|---|---|---|
| All-files access | `Environment.isExternalStorageManager()` (API 30+) | Onboarding, Permissions, Settings, Inspector, Home banner |
| SAF folder grant | Persisted tree URI + live query success | Permissions, Browse/Drives, Explorer errors |
| Media library access | `READ_MEDIA_*` / legacy checks | Categories, Settings, Inspector |
| USB host support | `UsbManager` service presence | USB Center, Inspector |
| USB devices | `UsbManager.deviceList` (real enumeration) | USB Center, Tools subtitle |
| USB permission | `UsbManager.hasPermission()` re-checked after broadcasts | USB Center chips |
| Mounted volumes | `StorageManager.storageVolumes` + `state` | Home, Browse, Drive details, Inspector |
| Volume capacity | `StatFs` total/available | Home hero, drive cards/details |
| Filesystem type | `/proc/self/mounts` match for mount point (best effort) | Drive details, Inspector ("Not reported" otherwise) |
| Raw block access | **Not available to ordinary apps** — reported as such | Image Writer step 3, Partitions note |
| PDF rendering | `PdfRenderer` constructor success/failure per file | PDF viewer error state |

Anything not detectable is displayed as unavailable/unknown with the reason.
Capability claims are never upgraded on emulator evidence alone for hardware.
