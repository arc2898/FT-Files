# Storage architecture

## Provider abstraction (`:core:storage`)

`StorageProvider` is the single contract every backend implements:

- `listChildren / getMetadata / openRead / openWrite`
- `createDirectory / createFile / rename / delete / copy / move`
- `capabilities(): Set<StorageCapability>` — providers that cannot do an
  operation say so; the UI disables/hides accordingly instead of failing blindly.
- Every call returns `StorageResult<T>` with typed `StorageError`
  (PermissionDenied, NotFound, AlreadyExists, ReadOnly, Unsupported,
  InsufficientSpace, InvalidName, Disconnected, Corrupt, IoFailure).

Locators are opaque strings: absolute paths (file provider) or document
content-URIs (SAF). Callers never assume a locator is a path.

## Backends

- **FileStorageProvider** — java.io.File; used with all-files access and for
  app-private storage. Recursive copy/move/delete, name validation.
- **SafStorageProvider** — DocumentsContract over a persisted tree grant;
  children/metadata via cursor queries, create/rename/delete via provider
  APIs, copy via streamed create+write. Revoked grants surface as
  PermissionDenied with a recovery path in the UI.
- **MediaStoreCatalog** — read-only catalogue queries (counts + listings)
  for Home categories and the category screens. Not a general provider.
- **DriveRegistry** — volume enumeration (see ARCHITECTURE.md). Letters are
  FT-Files display labels assigned deterministically + persisted overrides;
  identity is volume UUID/path so reconnected media keeps its letter.

## Cross-provider operations

Copy/move between providers (e.g. SAF → internal) stream through
`openRead → createFile → openWrite` (directories recurse), so operations
work across backends without staging through temp files. Compression is
the one exception: sources are materialised to a temp dir first, then the
ZIP engine streams them (see ExplorerViewModel).

## Permissions model

Three independent grants, each shown live in UI:
1. All-files (`MANAGE_EXTERNAL_STORAGE`, special app access via Settings).
2. SAF tree (user-picked folder, persisted URI permission).
3. Media library (`READ_MEDIA_*` on API 33+, legacy read before).

App-private storage always works. The app is fully usable (limited) with
zero grants: home shows real capacities with a permission-required state.
