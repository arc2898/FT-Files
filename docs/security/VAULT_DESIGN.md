# Shadow Vault design

Implemented in `app/.../data/vault/` (`VaultCrypto`, `VaultManager`),
UI in `feature/vault/`. Unit-tested (`VaultCryptoTest`).

## Cryptography (no invented primitives)

- **Cipher:** AES-256-GCM (JCE `AES/GCM/NoPadding`, 128-bit tag), fresh
  random 96-bit IV per manifest and per file. Additional authenticated data
  binds each blob to its purpose/entry id (`FT-FILES-VAULT-ENTRY-v1:<uuid>`).
- **KDF:** PBKDF2-HMAC-SHA256, **600,000 iterations** (OWASP recommendation
  for this KDF), fresh random 128-bit salt per vault, 256-bit output.
  Argon2id was considered; no maintained, license-clean Android-available
  implementation was verified at foundation time, and the spec explicitly
  permits PBKDF2-HMAC-SHA256 with a standard implementation. Revisit if a
  vetted Argon2id provider (e.g. BouncyCastle) is adopted with tests.
- **Keys/passwords:** never persisted. The derived key lives in memory only
  while unlocked and is wiped (`Arrays.fill`) on lock. Password char arrays
  are wiped after use. Wrong password ⇒ GCM tag failure ⇒ stays locked.

## Storage layout (app-private `filesDir/vault_store/`)

- `meta.json` — KDF parameters only (version, iterations, salt). No secrets.
- `manifest.enc` — IV ‖ AES-GCM(JSON entry list). Entry names/sizes/mimes
  exist **only** inside this encrypted manifest.
- `blobs/<uuid>.ftv` — IV ‖ AES-GCM(file bytes), streamed in 64 KiB chunks
  (large files never load fully into memory), AAD-bound to the entry uuid.

## Behaviour

- Create: password ≥ 8 chars, explicit — an existing vault is never overwritten.
- Import: stream-encrypts from any provider (file/SAF/MediaStore) via
  `StorageProvider.openRead`. Originals are untouched; secure deletion of
  originals is only ever a separate, explicit user action in the explorer.
- Export: decrypts only to a user-picked destination (SAF create-document).
- Auto-lock: inactivity timer from Settings (1/5/15/30 min or never);
  manual lock button. Locking on background-pause was rejected: system
  pickers pause the activity and would lock mid-import.
- **No recovery exists.** Forgotten password = unrecoverable vault. The UI
  states this before creation and on the unlock screen.

## Known limits (documented, not hidden)

- Key material protects confidentiality at rest; a rooted/unlocked device
  with the vault unlocked in memory is out of scope (see THREAT_MODEL.md).
- No Android Keystore wrapping yet: the derived key could additionally be
  wrapped by a Keystore-bound key in a later milestone; password remains
  the primary factor either way.
