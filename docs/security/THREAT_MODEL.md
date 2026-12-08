# Threat model (summary)

## Assets
User files (confidentiality/integrity), vault contents + password, SAF/all-files
grants, device identifiers, operation integrity (no fake success).

## Actors & threats
- **Curious/malicious app on device:** scoped storage + content-URI sharing
  limit exposure; we never hand out raw paths or over-broad grants beyond
  what the user picked. intents use FLAG_GRANT_READ with clip data.
- **Malicious archive:** zip-slip, absolute paths, symlink escape, expansion
  bombs, entry floods → canonical-path containment, count/size limits,
  streaming. Tested (`ZipArchiveEngineTest`).
- **Corrupt/malicious disk image:** parser bounds-checks every offset;
  corrupt ⇒ warnings, never crash. Tested with synthetic corrupt inputs.
- **Shoulder-surfing / unattended device:** vault auto-lock; no filename
  leakage outside the encrypted manifest; history lives in app-private storage.
- **Lost/stolen device (locked):** vault at rest is AES-256-GCM with a
  PBKDF2-derived key; meta.json carries only the salt/iterations.
- **Compromised OS / rooted device:** out of scope for app-level guarantees;
  documented honestly. Raw/root features are separated and labelled.
- **Supply-chain:** pinned versions only; licence inventory; no dynamic code
  loading; plugin signatures required before activation (Milestone 7).

## Non-threats we still avoid
Shame-based dark patterns around permissions (we explain, we don't nag-loop),
fake-capability claims, and silent failure — every error is typed and shown.
