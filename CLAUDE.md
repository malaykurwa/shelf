# Shelf: notes for Claude Code

Shelf is a minimal Android launcher (package `dev.malay.shelf`, minSdk 33, targetSdk 35) built around folders.
Read `README.md` first, then `docs/WORKLOG.md` (decisions, principles, open items) and `docs/TESTING.md` (manual checklist).

## Where things stand
- All code was written and compiled in a cloud container **without an Android SDK, emulator or device**. It was compiled with a hand-assembled toolchain (`tools/build-apk.sh`) and the layout model was tested on a plain JVM. The owner has been testing builds on a Pixel and reporting bugs.
- **Never verified here:** the Gradle build (`./gradlew assembleDebug lintDebug testDebugUnitTest`), the Robolectric wrapper test, lint, and every UI behaviour on an emulator. **First job on a machine with the real SDK:** run the Gradle build, fix whatever breaks (versions in `gradle/libs.versions.toml`, `lint` is set to `abortOnError = false` for now), then run the checklist in `docs/TESTING.md` on an API 35 emulator with `adb logcat -s AndroidRuntime:E` open.
- The code needs the owner's verification for the newest changes: see the "Newest changes" table in `docs/TESTING.md`.

## Conventions
- Plain Java, framework APIs only, no AndroidX in the app.
- **No lambdas or method references.** This rule exists only because `tools/build-apk.sh` uses the old `dx` tool, which produced a build that crashed at class load. With the Gradle build (D8) lambdas are fine; drop the rule and the script together if you want.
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
ANDROID_JAR=<android-all jar> tools/run-unit-checks.sh        # model checks without Gradle
```
