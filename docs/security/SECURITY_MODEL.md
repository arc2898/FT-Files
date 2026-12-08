# Security model

FT-Files handles the most sensitive thing on a phone — its files — so the
threat model drives design decisions (see THREAT_MODEL.md for the full list).

## Boundaries

- **Storage grants are scoped and revocable.** All-files access, SAF trees
  (persisted URI permissions), and media permissions are checked live on
  every resume/grant change. Revocation in system Settings takes effect
  immediately; stale grants surface as typed `PermissionDenied` errors.
- **No raw paths across app boundaries.** Files are opened/shared via
  content URIs (ExternalStorageProvider documents, MediaStore items, or
  FileProvider for app-private files) with `FLAG_GRANT_READ_URI_PERMISSION`.
  Raw `file://` URIs are never handed to other apps.
- **App-private data stays private.** History/favorites/vault live in
  `filesDir`; the vault manifest names exist only encrypted (VAULT_DESIGN.md).
- **No telemetry, no uploads.** Nothing leaves the device. Diagnostics are
  generated locally and copied only when the user taps the button.

## Dangerous operations

- Delete: confirmation dialog (setting-gated) listing exact items.
- Archive extraction: zip-slip/symlink traversal rejection, entry-count and
  total-size limits, streamed writes, failures reported as failures.
- USB/Image Writer: exact target identity (vendor:product, class) shown,
  permission requested explicitly, internal storage is never a default
  target, and no write is claimed without verified raw transport.
- Plugins: no arbitrary code loading. Declarative packs + signed packages
  only (PLUGIN_ARCHITECTURE.md).

## Secrets & logs

- Passwords/keys never persisted or logged. Vault keys wiped on lock.
- Import/export streams never log file contents or paths beyond user-visible
  operation titles.
- Diagnostics copy includes device model/Android version, volume letters and
  capacities — never file names. (Inspector screen is similarly content-free.)

## Known residual risks

- All-files access is inherently broad; it is opt-in via the system Settings
  screen and the SAF alternative is offered first-class.
- A rooted device or unlocked-bootloader environment defeats app-level
  protections; the vault protects against casual/backup extraction, not a
  compromised OS (documented in THREAT_MODEL.md).
