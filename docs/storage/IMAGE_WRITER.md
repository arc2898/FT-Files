# Image Writer — capability status

Spec §10 workflow, implemented as an honest capability-gated flow today.

## What exists now (verified by build)

1. **Select image** — system document picker; real name/size/MIME read from
   the provider. Compressed images (.xz/.gz/.bz2/.zst) are flagged: the
   decompression-into-write-stream path is not wired yet.
2. **Select target** — real USB mass-storage devices from `UsbManager`
   (class-8 interface filter). Empty list ⇒ guided empty state (OTG, powered
   hub, emulator limits). Internal storage is never offered.
3. **Compatibility & safety check** — exact target identity shown; USB
   permission requested through the real Android flow; re-check available.

## What stops the write (deliberately)

Stock Android does not grant ordinary apps raw block access to USB devices
(especially while the kernel has the volume mounted). Writing a bootable
image needs a verified USB Mass Storage Bulk-Only Transport implementation
(SCSI INQUIRY/READ CAPACITY/WRITE(10)/SYNCHRONIZE CACHE, stall/timeout and
disconnect handling) validated on physical hardware.

Until Milestone 4 delivers that with hardware evidence, the flow ends at an
explicit capability report. There is **no** simulated progress, no
"file copy masquerading as image write", and success is never claimed.

## When raw writing lands, the remaining steps are already specified

Capacity vs image-length validation → full-screen destructive confirmation
(target name/size, image name/size) → streamed block writes with real
progress/speed/ETA + cancellation → flush/sync → read-back checksum
verification with four honest outcomes (verified / completed-unverified /
verification unavailable / failed) → finish screen with safe-removal steps.
Mid-write disconnect ⇒ incomplete state + "layout may be invalid" warning.
