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
4. Commit + push. The app fetches the index, verifies the checksum, and
   only then extracts (zip-slip safe) and offers **Activate**.

Packs are declarative: no code from a pack ever executes inside FT-Files.
Executable features must be separately signed Android packages (see
docs/architecture/PLUGIN_ARCHITECTURE.md).
