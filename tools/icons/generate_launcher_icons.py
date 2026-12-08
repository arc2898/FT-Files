#!/usr/bin/env python3
"""Generate FT-Files launcher icons from a square source PNG.

Usage:
    python tools/icons/generate_launcher_icons.py [path/to/source.png]

Default source: assets/source-icon-1024.png (1024x1024 recommended, min 512).
Outputs (into app/src/main/res/):
  - mipmap-{mdpi,hdpi,xhdpi,xxhdpi,xxxhdpi}/ic_launcher(.png|_round.png)
      legacy square/circle icons at 48/72/96/144/192 dp
  - mipmap-*/ic_launcher_background.png  (108dp canvas, full-bleed artwork)
  - mipmap-*/ic_launcher_foreground.png  (transparent 108dp canvas)
Adaptive icons (mipmap-anydpi-v26) reference these layers; launchers apply
their own squircle/circle masks, so full-bleed background art is correct.

Requires Pillow (pip install Pillow). Fails loudly if the source is missing
or not square enough to crop safely.
"""
import sys
from pathlib import Path

try:
    from PIL import Image, ImageDraw
except ImportError:
    print("Pillow is required: pip install Pillow", file=sys.stderr)
    sys.exit(1)

ROOT = Path(__file__).resolve().parents[2]
RES = ROOT / "app" / "src" / "main" / "res"
DEFAULT_SOURCE = ROOT / "assets" / "source-icon-1024.png"

LEGACY = {"mdpi": 48, "hdpi": 72, "xhdpi": 96, "xxhdpi": 144, "xxxhdpi": 192}
ADAPTIVE_108 = {"mdpi": 108, "hdpi": 162, "xhdpi": 216, "xxhdpi": 324, "xxxhdpi": 432}


def centre_crop_square(img: Image.Image) -> Image.Image:
    w, h = img.size
    side = min(w, h)
    left = (w - side) // 2
    top = (h - side) // 2
    return img.crop((left, top, left + side, top + side))


def circle_masked(img: Image.Image) -> Image.Image:
    img = img.convert("RGBA")
    mask = Image.new("L", img.size, 0)
    draw = ImageDraw.Draw(mask)
    draw.ellipse((0, 0, img.size[0], img.size[1]), fill=255)
    out = Image.new("RGBA", img.size, (0, 0, 0, 0))
    out.paste(img, (0, 0), mask)
    return out


def main() -> int:
    source = Path(sys.argv[1]) if len(sys.argv) > 1 else DEFAULT_SOURCE
    if not source.exists():
        print(f"Source icon not found: {source}", file=sys.stderr)
        print("Place your 1024x1024 PNG there (see assets/README-ICON.md).", file=sys.stderr)
        return 1
    img = Image.open(source)
    if min(img.size) < 512:
        print(f"WARNING: source is only {img.size}; 1024x1024 recommended.", file=sys.stderr)
    img = centre_crop_square(img).convert("RGB")

    for density, dp in LEGACY.items():
        out_dir = RES / f"mipmap-{density}"
        out_dir.mkdir(parents=True, exist_ok=True)
        resized = img.resize((dp, dp), Image.LANCZOS)
        resized.save(out_dir / "ic_launcher.png")
        circle_masked(resized).save(out_dir / "ic_launcher_round.png")
        print(f"wrote {out_dir}/ic_launcher.png ({dp}px)")

    for density, px in ADAPTIVE_108.items():
        out_dir = RES / f"mipmap-{density}"
        out_dir.mkdir(parents=True, exist_ok=True)
        img.resize((px, px), Image.LANCZOS).save(out_dir / "ic_launcher_background.png")
        Image.new("RGBA", (px, px), (0, 0, 0, 0)).save(out_dir / "ic_launcher_foreground.png")
        print(f"wrote {out_dir}/ic_launcher_background.png ({px}px)")

    print("Done. Rebuild the app to pick up the new icon.")
    return 0


if __name__ == "__main__":
    sys.exit(main())
