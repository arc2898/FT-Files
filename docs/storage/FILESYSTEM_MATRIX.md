# Filesystem capability matrix

Honest capability registry (spec §7.1). "Support" below means what FT-Files
actually does today — never inferred from a signature alone.

| Filesystem | Detection | Read (mounted) | Read (userspace) | Write | Notes |
|---|---|---|---|---|---|
| FAT32 | Kernel mount type via `/proc/self/mounts` (best effort) + boot-sector signature in parser | Via Android volumes (SAF / all-files) | — | Via Android where granted | No raw formatting yet |
| exFAT | Same + `EXFAT␠␠␠` signature | Via Android volumes | — | Via Android where granted | Signature ≠ full support claim |
| NTFS | Same + `NTFS␠␠␠␠` OEM signature | Via Android volumes when kernel mounts it | — | Via Android where granted | Userspace NTFS read is a later milestone |
| ext2/3/4 | Superblock magic `0xEF53` at offset 1080 (parser) | Via Android volumes when kernel mounts it | **Planned** (read-only userspace, Milestone 4+) | Never | Magic proves family only; variant/feature flags need superblock parse |
| Btrfs | `_BHRfS_M` magic at 0x40 (parser) | Via Android volumes when kernel mounts it | **Planned** (read-only userspace, Milestone 4+) | Never | No Btrfs structures are interpreted yet |
| F2FS | Not detected beyond kernel mount type | Via Android volumes when kernel mounts it | — | Via Android where granted | — |
| Swap | `SWAPSPACE2`/`SWAP-SPACE` trail (parser) | n/a | Signature only | Never | — |

## How detection works today

- **Mounted volumes:** `DriveRegistry` enumerates `StorageManager` volumes,
  reads capacity via `StatFs`, and resolves the kernel filesystem name from
  `/proc/self/mounts` for the exact mount point. When Android does not expose
  it, the UI shows "Not reported by Android" — it never guesses.
- **Disk images:** `PartitionTableParser.detectFilesystemSignature` matches
  conservative magics (above) over a bounded prefix. A match is labelled
  "(signature)" and claims nothing more.

## Planned (Milestone 4+, hardware-gated)

Userspace read-only ext2/3/4 and Btrfs readers behind the `StorageProvider`
contract, with superblock/feature validation, corrupted-image handling, and
a compatibility test suite over generated fixtures. Writing is out of scope
until read-only proves itself on real media.

## Privilege separation (always!)

Standard Android access → userspace read-only → optional privileged (root)
access → unsupported. Each is labelled in the UI; internal system partitions
are never modification targets.
