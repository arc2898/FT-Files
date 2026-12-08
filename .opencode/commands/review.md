---
description: Review current changes for architecture, security and no-fake-data compliance
---

Review the current diff/working tree as three lenses:
1. Architect — module boundaries, dependency direction, ADR needs.
2. Security reviewer — vault, archives, USB/destructive flows, permissions, intents.
3. Test reviewer — coverage of new logic and failure paths.

Also enforce AGENTS.md absolutely: no fabricated production data, no empty
handlers, no silent catches, no unpinned dependencies. List findings by
severity with file paths; fix blockers before finishing.
