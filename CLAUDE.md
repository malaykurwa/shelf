# Shelf: notes for Claude Code

Shelf is a minimal Android launcher (package `dev.malay.shelf`, minSdk 33, targetSdk 36) built around folders.
Read `README.md` first, then `docs/WORKLOG.md` (decisions, principles, open items) and `docs/TESTING.md` (manual checklist).

## Where things stand
- The Gradle build, lint and unit tests pass locally (JDK 21, SDK in `~/Library/Android/sdk`). Shelf runs as the home app on the `shelf-api35` and `shelf-api36` emulators (Pixel 8, Android 15 and 16) with no crashes on launch and drawer open. `LauncherFlowsTest` covers the core flows; drag and drop, widgets and pages are still manual (`docs/TESTING.md`).
- The code needs the owner's verification for the newest changes: see the "Newest changes" table in `docs/TESTING.md`.

## Conventions
- Plain Java, framework APIs only, no AndroidX in the app.
- All layout rules live in `Store.java` and are unit-tested in `StoreChecks.java`. Views only draw and forward touches. Add a check to `StoreChecks` for any new rule.
- UI words are fixed: Add, Remove, Rename, Resize, Undo. Colours come from `Th.java` tokens (light/dark follows the system).
- Product principles (see `docs/WORKLOG.md`): reduce cognitive load, one obvious way to do each thing, quality-of-life features only, no network or background work, home screen and drawer stay separate.

## Do not
- Commit signing keys (`*.keystore`, `*.jks`) or APKs. The owner's debug key is **not in this repo**: builds signed with a different key cannot update the app installed on the owner's phone.
- Add permissions beyond `QUERY_ALL_PACKAGES` and `REQUEST_DELETE_PACKAGES` without asking.
- Reintroduce the old names (Nook, `dev.malay.nook`), the older `com.*` package id, or the old icon.

## Useful commands
```
./gradlew assembleDebug lintDebug testDebugUnitTest
tools/emulator.sh                                           # build, install as home on the emulator, stream crashes
./gradlew connectedDebugAndroidTest                         # UI flow tests on the running emulator (uninstalls the app after)
tools/release.sh                                            # checks, sign, tag vX.Y.Z, GitHub release (bump versionName + CHANGELOG first)
```
