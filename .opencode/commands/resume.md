---
description: Resume FT-Files from the latest documented state
---

Read AGENTS.md, then docs/progress/STATUS.md, ROADMAP.md and the tail of
ENGINEERING_LOG.md. Summarize: last verified state, build/test status, known
issues, and the exact next action. Then continue from that state — do not
restart analysis from zero. Verify the tree still builds before changing code:

.\gradlew.bat assembleDebug test
