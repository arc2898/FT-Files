# Google Drive integration

## Model

Each connected Google account mounts as its own network drive
(letter assigned by DriveRegistry order, label `Google Drive · <email>`),
browsable through the same `StorageProvider` contract
(`GoogleDriveProvider`, locator `gdrive:<accountId>:<fileId>`).

## Auth (OAuth2 + PKCE, installed-app flow)

- Settings → Storage & USB → Google Drive: paste an **Android-type OAuth
  Client ID** from your Google Cloud project (secret optional for
  Android clients), tap *Open Google sign-in*, approve the `drive` +
  `userinfo.email` scopes, then paste the `code` from the redirect URL.
- Code exchange uses PKCE (S256) against `oauth2.googleapis.com/token`;
  e-mail is read from the OIDC userinfo endpoint.
- Refresh tokens are stored **wrapped by an AndroidKeyStore AES-256-GCM key**
  in app-private storage; access tokens live in memory only and refresh
  proactively. Removing an account deletes its wrapped credential.

## Sync (near-real-time, honest limits)

`GoogleDriveSyncManager` polls Drive `changes.list` on the configured
interval (Settings: manual/1/5/15/30 min, default 5) using a stored
pageToken cursor, updates `lastSync`, and logs detected changes in the
tool-event history. True push requires Google's webhook channel with a
public HTTPS endpoint — FT-Files operates no server, so polling is the
honest ceiling for a serverless client. File operations always read live
API state, never a stale cache.

## Known limits

- Google-native Docs/Sheets/Slides cannot be byte-downloaded (export
  formats needed) — listing/metadata work; downloads report Unsupported.
- Uploads buffer in memory before the media upload completes (32 MB practical
  comfort zone); resumable chunked uploads are a later hardening step.
- Cross-account copy/move is refused explicitly.
- The `drive` scope is Google-restricted: personal use is fine; public
  distribution requires Google's verification process.
