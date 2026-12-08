# Non-goals

Deliberately out of scope (to keep the product honest and buildable):

- **Not a web app / no JavaScript UI.** Native Kotlin/Compose only.
- **Not a root tool by default.** Privileged operations, if ever shipped,
  are a separate, loudly-labelled optional backend — never the standard path.
- **Not a backup/sync service.** No cloud accounts, no uploads, no telemetry.
- **Not a ROM flasher / internal-partition editor.** Internal system
  partitions are never modification targets.
- **Not a media editor suite.** Image tools are view/organise/share level;
  heavy editing is out of scope.
- **Not an office editor.** Document rendering is read-only; editing is a
  separate future evaluation (LibreOfficeKit-class), never implied by opening.
- **No arbitrary plugin code execution.** Declarative packs + signed
  separate packages only (PLUGIN_ARCHITECTURE.md).
- **No password recovery for the Vault.** By cryptographic design.
- **No emulator-claimed hardware support.** USB/raw features require
  physical-device evidence before any compatibility statement.
