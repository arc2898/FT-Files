# Security testing

Covered by automated tests today (`VaultCryptoTest`, `ZipArchiveEngineTest`):
- Vault: byte round-trip, wrong-password authentication failure, ciphertext
  tamper detection, streaming AAD entry-binding (wrong entry id fails).
- Archives: traversal (`../`, absolute) rejection, safe extraction contents,
  entry-count/size limit paths in engine design.

Manual/device checks required per milestone:
- Revoke SAF grant mid-session → explorer shows PermissionDenied + recovery.
- Revoke all-files via Settings → home falls back to permission-required state.
- Malicious ZIP fixtures (zip-slip, overlapping entries, huge declared sizes,
  nested archives) extracted only through Archive Manager.
- Wrong vault password ×3 → stays locked, no crash, key wiped (lock screen).
- USB permission denied → USB Center stays honest, event logged as error.
- Corrupt GPT/MBR fixtures (truncated, random) → warnings, no crash
  (unit-tested; re-verify on device when picker available).
- Intent exposure audit: share/open never emit raw file:// URIs (code review
  + logcat check for FileUriExposedException).
