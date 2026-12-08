# USB compatibility

| Scenario | Expected FT-Files behaviour | Evidence level |
|---|---|---|
| Emulator (no USB host devices) | USB Center: honest empty state; Browse shows internal + private volumes | Emulator pass pending (M1 evidence) |
| Phone w/o OTG plugged | Same empty state + guidance | Code path ready |
| Phone + OTG mass-storage (mounted by Android) | Volume appears under Browse/Drives; device appears in USB Center; no raw ops claimed | ⏳ physical test required |
| Phone + OTG mass-storage (not mounted / raw) | Device listed with interfaces; permission flow; raw write still gated until transport milestone | ⏳ physical test required |
| HID/keyboard/mouse | Listed with class info; no storage claims | ⏳ physical test required |
| Hubs | Listed as hub class; downstream devices enumerated by Android | ⏳ physical test required |
| Underpowered device | May not enumerate — UI copy explains powered hubs | Known platform behaviour |

Rules: no compatibility claim is upgraded beyond its evidence level.
OTG host support, power delivery, and kernel mass-storage handling vary by
device; FT-Files reports what `UsbManager` actually returns at runtime.
