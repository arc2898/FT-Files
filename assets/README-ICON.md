# Launcher icon source

Drop your square FT-Files artwork here as:

```
assets/source-icon-1024.png
```

Requirements:
- **1024 × 1024 px** (512 px minimum), square, sRGB PNG.
- Full-bleed artwork (the blue background should reach the edges — launcher
  masks crop it into squircle/circle shapes automatically).

Then generate every density (needs Python + Pillow):

```powershell
pip install Pillow
python tools/icons/generate_launcher_icons.py
```

This writes legacy icons plus adaptive-icon background/foreground layers
into `app/src/main/res/mipmap-*`. Until a source PNG is present, the app
ships a close vector recreation of the same layered-folder design
(`res/drawable/ic_launcher_foreground.xml` + gradient background).

Note: Android cannot render the "FT Files" text from a vector drawable, so
the supplied raster artwork is the only way to keep the lettering — hence
this file-based workflow.
