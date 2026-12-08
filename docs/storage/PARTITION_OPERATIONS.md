# Partition operations — status

## Implemented (read-only, unit-tested)

- Mounted-volume listing from `StorageManager` (label, virtual letter,
  kernel filesystem when reported, capacity, access state).
- GPT/MBR parsing of user-chosen disk images (`PartitionTableParser`):
  protective-MBR handling, GPT header/entry validation with bounds checks,
  mixed-endian GUID decoding, UTF-16LE labels, sector-size auto-detection
  (512/4096), per-entry warnings instead of crashes on corrupt input.
- Filesystem signature sniffing (FAT32/exFAT/NTFS/ext/Btrfs/swap magics) —
  labelled as signatures only.
- Visual proportional partition bar + detailed entry list.

## Not implemented (gated, by design)

Create/delete/resize/format partitions and partition-table backup/restore.
These require verified raw block access to a physical target (Milestone 4),
tested libraries/parsers, flush+verify discipline, and the destructive-
operation safety flow (exact target, capacity, identity, explicit confirm,
internal-device exclusion). Nothing in FT-Files edits partition bytes today;
arbitrary-offset editing is explicitly rejected by the spec and by design.

## Safety rules for when editing lands

1. Identify exact device + capacity + identity before any change.
2. Verify write access and that the target is not a mounted/live system volume.
3. Full-screen data-loss warning + typed confirmation.
4. Write via tested structures only; flush/sync; verify by re-reading.
5. Any failure/disconnect ⇒ recorded incomplete state, never "success".
