# Motion Principles

Owner-mandated UX rules for FT-Files (both products; desktop implementation in
`apps/desktop/.../ui/common/Motion.kt`).

1. **Squash & stretch** — interactive elements deform with anisotropic scale on
   press (shorter + wider) and overshoot on release. Text itself never deforms.
2. **Staggering** — lists and grids enter item by item (`FtMotion.STAGGER_STEP_MS`
   per item), never all at once.
3. **Exaggeration** — springs are deliberately under-damped (damping < 1) so
   motion reads as alive; restrained enough to stay premium.
4. **Rubber banding** — dragging or scrolling past a limit resists
   asymptotically (`rubberBand`), never a hard wall.
5. **Doherty threshold** — every action acknowledges within 400 ms
   (`FtMotion.DOHERTY_MS`); anything slower shows a skeleton screen, never a
   frozen UI.
6. **Skeleton screens** — loading placeholders are neutral shimmering blocks
   (`SkeletonRows`); never fake file names, sizes or content.
7. **Interruptible motion** — gestures and transitions use springs that
   retarget from the current value; no tween may trap input mid-flight.
8. **Fling** — drag gestures keep their velocity and decay naturally; nothing
   snaps dead when the pointer lifts.

## Implementation status

- `FtMotion` spring vocabulary, `rubberBand`, `Modifier.pressSquash`,
  `SkeletonRows` implemented in the desktop module (compiled).
- Wiring into rows, list entrances, explorer loading and the image viewer is
  incremental work tracked in `docs/progress/STATUS.md`.
