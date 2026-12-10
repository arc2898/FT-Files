# FT-Files plugin repository

This folder is the published plugin index the app fetches from
`https://raw.githubusercontent.com/<owner>/FT-Files/main/plugins/index.json`
(HTTPS only). When the GitHub repo is created, this file becomes the live
index — no app update needed for new packs to appear in Discover.

## Publishing a pack

1. Create a folder with `manifest.json`:
   ```json
   {
     "id": "com.example.pack.neon",
     "name": "Neon Line",
     "version": "1.0.0",
     "author": "Example",
     "kind": "icon-pack",
     "icons": {
       "home": { "path": "M4 11 L12 4 L20 11 V20 H4 Z", "strokeWidth": 1.7 }
     }
   }
   ```
   Path data uses SVG commands M/L/H/V/C/Z (absolute + relative) on a 24×24 grid.
2. Zip the folder contents (manifest at zip root), upload it (repo release
   asset or any HTTPS URL), and compute its SHA-256 (`Get-FileHash file.zip`).
3. Add an entry to `index.json` with the URL + checksum + size.
4. Use a plugin ID of 1–128 ASCII letters/digits/dots/underscores/hyphens,
   beginning and ending with a letter or digit. Do not use path separators,
   credentials in URLs, or consecutive dots. Publish a 64-character SHA-256
   hex digest and the exact ZIP size (1–25 MiB).
5. Commit + push. The app accepts HTTPS URLs only (including redirects), checks
   the download size and digest, verifies that the archive manifest ID matches
   the index ID, and only then extracts (zip-slip safe) and offers **Activate**.

Packs are declarative: no code from a pack ever executes inside FT-Files.
Executable features must be separately signed Android packages (see
docs/architecture/PLUGIN_ARCHITECTURE.md).
