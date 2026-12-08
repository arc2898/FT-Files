# Plugin & extension architecture

Status: registry + built-in pack implemented; downloadable packs/extensions
are Milestone 7. The security model is decided now so nothing paints us into a corner.

## Extension kinds

1. **Icon packs** (implemented seam): declarative semantic-id → glyph maps.
   `FtIconRegistry` is the single resolution point; packs register overrides,
   unknown ids fall back to the built-in folder glyph. Removal restores the
   built-in map atomically.
2. **Theme packs**: declarative token overrides (accent/surface/radii) — assets only.
3. **Feature extensions** (archive formats, viewers, providers): separately
   installed **signed Android packages** with explicit IPC contracts
   (intents/bound services), never in-process arbitrary code.

## Manifest (declarative packs)

```json
{
  "id": "com.example.pack.neon",
  "name": "Neon",
  "version": "1.0.0",
  "author": "…",
  "apiVersion": 1,
  "kind": "icon-pack",
  "permissions": [],
  "mappings": { "home": "res/home.xml", "folder": "res/folder.xml" }
}
```

## Online delivery (implemented)

- Index: HTTPS JSON at `plugins/index.json` in the GitHub repo
  (raw.githubusercontent.com/<owner>/FT-Files/main/plugins/index.json;
  user-overridable in Plugins → Change URL). Empty `plugins: []` publishes none.
- Install: download (25 MiB cap) → SHA-256 must equal the index hash →
  zip-slip-safe extraction to staging → manifest parse → atomic swap into
  `filesDir/plugins/<id>`. Any mismatch/corruption aborts the install.
- Icon packs: manifest `icons` maps semantic ids to SVG path data
  (M/L/H/V/C/Z) parsed by the built-in `SvgPathParser` into ImageVectors,
  registered app-wide via `FtIconRegistry`. Unknown ids fall back safely.
- Activation persists (`activeIconPackId`); removing the active pack
  restores FT Line immediately.

## Security rules (non-negotiable)

- No downloaded DEX/JAR/SO executes inside FT-Files. Ever.
- Packages must be signed; signatures and hashes verified before activation.
- Permissions declared in the manifest and shown before enabling; no pack
  receives blanket file access by being installed.
- API/version compatibility checked against `FT_PLUGIN_API` currents.
- Uninstall: registry entries + icon mappings revoked, caches dropped,
  unrelated user files untouched, defaults restored.

*Distribution note:* current Play policy restricts dynamic code loading;
the signed-separate-package model is designed to comply. Verify policy
again before any Play release (Milestone 9).
