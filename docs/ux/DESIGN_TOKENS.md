# Design tokens (reference)

Canonical definitions live in `core/designsystem/.../theme/Tokens.kt` and
`Theme.kt`. This page mirrors them for reviewers.

## Spacing (FtSpacing)
xxs 4 · xs 8 · sm 12 · md 16 · lg 20 · xl 24 · xxl 32 · xxxl 40 (dp)

## Radii (FtRadii)
small 10dp (controls) · control 12dp (inputs) · container 16dp (cards) ·
large 22dp (icon tiles/sheets) · hero 26dp (primary storage) · dock capsule

## Accents (FtAccent: light / dark primary)
- Porcelain `#2F6FED` / `#7AA8FF`
- Sage `#2E7D52` / `#7FCB9B`
- Amber `#B4690E` / `#FFB35C`
- Violet `#6D4AC8` / `#B79CFF`
- Rose `#C93A5E` / `#FF8FA3`

## Neutrals
Light: bg `#F5F5F7`, surface `#FFFFFF`, surfaceVariant `#ECECF1`,
onSurface `#1C1C1E`, onSurfaceVariant `#636366`, outlineVariant `#E3E3EA`.
Dark: bg `#0A0A0C`, surface `#1C1C21`, surfaceVariant `#2C2C30`,
onSurface `#F2F2F7`, onSurfaceVariant `#AEAEB2`, outlineVariant `#333338`.

## Category tints (file badges/tiles)
Images violet `#7C5CD6` · Videos red `#E5484D` · Audio orange `#E8833A` ·
Documents blue `#3E7CD6` · Archives amber-brown `#A06A2C` ·
APK green `#3E9B6B` · Other gray `#8A8A92` · Folders = current accent.

## Glass (FtGlass)
Full effects: surface alpha 0.72, shadow 14dp. Reduced: alpha 0.96, shadow 3dp.
Border: onSurface at 10% alpha, 1dp. (ADR-0002 explains why no backdrop blur.)

## Type scale (FtTypography)
Display 34/40 · Headline L 28/34 · Headline M 24/30 · Headline S 21/27 ·
Title L 19/25 · Title M 17/22 · Title S 15/20 · Body L 17/24 · Body M 15/21 ·
Body S 13/18 · Label L 14/18 · Label M 12/16 · Label S 11/14.
