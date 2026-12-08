# Interaction guidelines

- **Dock:** single tap switches tabs (state preserved); haptic tick when the
  setting is on; selected tab carries pill + label semantics for TalkBack.
- **Explorer:** tap opens (folder navigates, file opens internally/externally);
  long-press enters selection mode; ✕/Done exits; system back pops folders
  before leaving the screen. Paste bar appears only with a live clipboard.
- **Destructive actions:** always explicit — delete confirmation lists exact
  items (setting can mute it, default on); image writing (future) requires
  typed target confirmation. No undo promises we cannot keep.
- **Progress:** operation pill shows real progress stages; cancel is offered
  while running; failures stay visible with the typed error until dismissed.
- **Permissions:** explained *before* the system sheet/settings screen, with
  the SAF alternative presented as equal. Denial is a first-class state with
  a recovery path, never a dead end or a nag loop.
- **Empty states** always say (a) what is missing, (b) why, (c) what to do.
- **Motion:** short spring transitions on dock/selection; nothing decorative
  loops; reduced-effects setting lowers glass/shadow cost. Respect system
  font scaling — layouts scroll, text truncates gracefully.
- **Touch targets:** ≥40dp for icon buttons, ≥48dp rows where feasible.
- **Keyboard/switch access:** all actions are reachable buttons with labels;
  no hover-only affordances.
