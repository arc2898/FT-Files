# USB safety

- FT-Files enumerates via `UsbManager` only; an empty list is a lawful answer
  (emulators, no OTG host, nothing plugged in). Devices are removed from UI
  when Android stops reporting them.
- Permission requests use the system dialog (`requestPermission` with a
  package-scoped broadcast). Results are re-verified with
  `UsbManager.hasPermission` — a broadcast alone is never trusted.
- Permission outcomes (granted/denied) are recorded in the real tool-event log.
- Displayed identifiers are vendor/product/class level only. Serial numbers
  are not read (unnecessary exposure, and permission-gated on modern Android).
- Mounted USB volumes are browsed as ordinary Android external volumes.
  Raw block operations are a separate capability and remain gated until
  transport is hardware-verified (IMAGE_WRITER.md). Safe removal guidance
  follows Android's own eject flow; the app never yanks a mounted volume.
- Power reality is surfaced in empty-state copy: powered hubs/adapters are
  often required; underpowered devices may enumerate nothing.
