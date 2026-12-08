# ADR-0002 — Liquid Glass rendering without fake backdrop blur

Date: 2026-12-08 · Status: accepted

## Context

The design brief asks for a Liquid-Glass floating dock with background blur.
Investigation of current Compose APIs (2026-12):

- `Modifier.blur()` and `RenderEffect.createBlurEffect` blur the element's
  **own** rendering layer — they do not sample the backdrop behind the view.
- There is no stable public backdrop-blur modifier for arbitrary Compose
  content; doing it properly needs a custom capture/shader pipeline with
  significant GPU/overdraw cost and API-level fragmentation.

## Decision

Implement glass as the spec-sanctioned fallback, done properly:

- Translucent surface (`surface` at 72% alpha in full-effects mode) over
  scrolling content — content genuinely shows through the dock.
- 1dp hairline border, soft top-highlight gradient ridge, restrained shadow.
- Reduced-effects setting raises opacity to 96% and lowers shadow, also
  serving low-end GPUs.
- No blur applied anywhere else; lists/text remain fully opaque and readable.

## Consequences / future

If a maintained backdrop-blur technique for Compose becomes available and
measurable on target devices, the dock can adopt it behind the existing
`FtGlassSurface` abstraction without call-site changes. Until then, claiming
"real blur" would be dishonest — the visible result (translucency over live
content) is what users perceive as glass.
