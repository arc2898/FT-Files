#!/usr/bin/env python3
"""Build + register a declarative FT-Files icon pack without inventing checksums."""

from __future__ import annotations

import hashlib
import json
import shutil
import tempfile
import zipfile
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
PACK_ID = "ft-classic"
SOURCE = ROOT / "plugins" / "icon-packs" / PACK_ID
OUT_DIR = ROOT / "plugins" / "packs"
OUT_ZIP = OUT_DIR / f"{PACK_ID}.zip"
INDEX = ROOT / "plugins" / "index.json"
REPO = "https://raw.githubusercontent.com/arc2898/FT-Files/main"
URL = f"{REPO}/plugins/packs/{PACK_ID}.zip"


def main() -> None:
    manifest = json.loads((SOURCE / "manifest.json").read_text(encoding="utf-8"))
    if manifest.get("id") != PACK_ID or manifest.get("kind") != "icon-pack":
        raise SystemExit("Unexpected pack id/kind")

    OUT_DIR.mkdir(parents=True, exist_ok=True)
    with tempfile.TemporaryDirectory() as tmp:
        staging = Path(tmp) / PACK_ID
        staging.mkdir()
        shutil.copy2(SOURCE / "manifest.json", staging / "manifest.json")
        if OUT_ZIP.exists():
            OUT_ZIP.unlink()
        with zipfile.ZipFile(OUT_ZIP, "w", compression=zipfile.ZIP_DEFLATED) as zf:
            zf.write(staging / "manifest.json", "manifest.json")

    data = OUT_ZIP.read_bytes()
    sha256 = hashlib.sha256(data).hexdigest()
    size_bytes = len(data)

    root = json.loads(INDEX.read_text(encoding="utf-8"))
    plugins = [p for p in root.get("plugins", []) if p.get("id") != PACK_ID]
    plugins.append(
        {
            "id": PACK_ID,
            "name": manifest["name"],
            "version": manifest["version"],
            "author": manifest.get("author", ""),
            "description": "FT-Files original classic stroke icon pack (declarative; no code).",
            "kind": "icon-pack",
            "url": URL,
            "sha256": sha256,
            "sizeBytes": size_bytes,
        }
    )
    root["plugins"] = sorted(plugins, key=lambda p: p["name"].lower())
    INDEX.write_text(json.dumps(root, indent=2, ensure_ascii=False) + "\n", encoding="utf-8")

    print(json.dumps({"zip": str(OUT_ZIP), "sha256": sha256, "sizeBytes": size_bytes, "url": URL}, indent=2))


if __name__ == "__main__":
    main()
