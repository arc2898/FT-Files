---
description: Run the full FT-Files verification suite
---

Run and report honestly (Windows):

.\gradlew.bat assembleDebug
.\gradlew.bat test
.\gradlew.bat lint

Report each command's real result. Then, if an emulator/device is available,
install the debug APK, launch the app, and capture screenshots of: first
launch/onboarding, home (granted + denied states), explorer, settings,
tools. Never report a step as passed unless it actually ran.
