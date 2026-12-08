# Design System

FT-Files visual identity: iOS-inspired minimalism, restrained Liquid Glass,
recognisably FT-Files (never a generic Material template, never copied Apple assets).

## Principles

- Calm, premium, highly organized; clear hierarchy; predictable navigation.
- Translucency and soft depth only on the dock and floating controls.
- One accent at a time; neutral surfaces do the heavy lifting.
- Every screen: loading / empty / permission / error states designed, not improvised.

## Tokens (in `:core:designsystem`)

- **Spacing** (`FtSpacing`): 4 / 8 / 12 / 16 / 20 / 24 / 32 / 40 dp grid.
- **Radii** (`FtRadii`): controls 10dp, inputs 12dp, containers 16dp,
  large surfaces 22dp, hero (primary storage) 26dp, dock = full capsule.
- **Typography** (`FtTypography`): Display 34 → Label 11, semibold tight
  headlines, system typeface (no bundled proprietary fonts).
- **Accents** (`FtAccent`): Porcelain (blue), Sage, Amber, Violet, Rose —
  hand-tuned light/dark pairs with verified contrast on neutral surfaces.
- **Themes**: System / Light / Dark on iOS-grouped neutrals
  (light bg `#F5F5F7`, dark bg `#0A0A0C`).

## Glass (`FtGlassSurface`, ADR-0002)

Translucent material (72% alpha full-effects / 96% reduced), 1dp hairline,
top-highlight ridge, soft shadow. Applied to: bottom dock, selection action
bar, clipboard pill, operation indicator. Never to lists or text surfaces.

## Icons (`FtIconRegistry`)

Hand-drawn 24dp stroke set (1.7dp stroke, round caps) mapped by semantic id
(home, folder, usb, partition, shield…). Screens request ids, never glyphs;
unknown ids fall back to the folder glyph. Future declarative packs remap
the registry without touching screens (Milestone 7).

## Components

`FtCard` (hairline surface), `FtGroupCard` (settings groups), `FtNavRow` /
`FtSwitchRow` (iOS-settings rows), `FtSectionHeader`, `FtEmptyState`,
`FtLoadingState`, `FtCircleIconButton`, `FtLetterBadge` (drive letters),
`FtGlassDock` (animated active pill, haptics, TalkBack-selected semantics).

## Adaptive shell

- Phone (<700dp): floating dock + slide-over sidebar (hamburger on Home,
  edge-swipe anywhere).
- Tablet/large (≥700dp): persistent 276dp sidebar, dock hidden.
- All destinations preserve state per tab (Navigation Compose save-state).
