# Shelf

Shelf is a minimal Android home-screen app built around folders. It is written in plain Java against framework APIs. The package is `dev.malay.shelf`, minSdk is 33 and targetSdk is 36.

Read these before you change behavior:

- `README.md` is the short public page: screenshots, install, features, build. The class list is in `docs/MAP.md`.
- `docs/WORKLOG.md` holds the product principles, past decisions and open items.
- `docs/MAP.md` maps every class: what it uses, what uses it, its rules and what else to check. Read its entries for the classes you touch before editing, and update them in the same commit.
- `docs/TESTING.md` is the manual checklist for what the automated tests do not cover.
- `CHANGELOG.md` records every release.

## Verify every change

A change is done when the full gate passes and you drove the changed feature on the emulator. Use the `verify-shelf` skill in `.claude/skills/verify-shelf/`. Cursor reads the same skill through the `.cursor/skills` link.

```
S=.claude/skills/verify-shelf/scripts/control-shelf
$S check --fast     # while you iterate: build, lint, unit tests, smoke test (about 20 s on a warm build)
$S check            # before you report done: adds the UI test suite (about 2 min)
```

Each step prints one PASS or FAIL line. Full logs and screenshots go to `build/verify/artifacts/`. Open a log only when its step fails.

Then follow the recipe for the feature you changed in `.claude/skills/verify-shelf/features/`. Report what you ran, the artifact paths, and the features you did not drive.

If no emulator exists yet, set one up once:

```
brew install openjdk@21 && brew install --cask android-commandlinetools
SDK=~/Library/Android/sdk
yes | sdkmanager --sdk_root=$SDK --licenses
sdkmanager --sdk_root=$SDK "platform-tools" "platforms;android-36" "build-tools;35.0.0" "emulator" "cmdline-tools;latest" "system-images;android-36;google_apis;arm64-v8a"
echo no | $SDK/cmdline-tools/latest/bin/avdmanager create avd -n shelf-api36 -k "system-images;android-36;google_apis;arm64-v8a" -d pixel_8
echo "sdk.dir=$SDK" > local.properties
```

Gradle runs on JDK 21. `control-shelf` sets `JAVA_HOME` to it when Homebrew's `openjdk@21` exists.

## Tests

| Layer | Where | Run |
|---|---|---|
| Layout model | `app/src/test/.../StoreChecks.java`, run by `StoreLogicTest` under Robolectric | `./gradlew testDebugUnitTest` |
| Layout rules over every short action sequence | `app/src/test/.../LayoutExplorationTest.java`; see the `verify-shelf-layout` skill | `./gradlew testDebugUnitTest` |
| Search ranking, calculator, settings catalog | `app/src/test/.../SearchLogicTest.java` (plain JUnit) | `./gradlew testDebugUnitTest` |
| Widget picker model, widget sizes | `app/src/test/.../WidgetCatalogTest.java`, `WidgetSpansTest.java` (plain JUnit) | `./gradlew testDebugUnitTest` |
| Notification counts and clearing | `app/src/test/.../DotServiceTest.java` (Robolectric) | `./gradlew testDebugUnitTest` |
| UI flows | `app/src/androidTest/.../LauncherFlowsTest.java` | `./gradlew connectedDebugAndroidTest` |
| Verification script | `.claude/skills/verify-shelf/scripts/test_uitree.py` | `python3 -m unittest discover -s .claude/skills/verify-shelf/scripts` |

- Put every placement, ordering or persistence rule in `Store.java` and add a check to `StoreChecks` for it. Views only draw and forward touches.
- Add a `LauncherFlowsTest` case for a new user flow. Find elements by accessibility description or visible text, never by coordinates.
- `connectedDebugAndroidTest` uninstalls Shelf when it ends. Run `$S launch --no-build` afterwards.

## Code map

- `LauncherActivity` owns the home screen, drag and drop and menus. `Widgets` owns the picker, adding, placed widgets and resizing. `SettingsView` is the settings page, `WelcomeView` the first-run tour and the one-page What’s new after an update and `CrashScreen` shows the last crash.
- `Store` and `Item` hold the layout model, persistence and undo snapshots. They have no view code.
- `AppDrawer` is the drawer, search and Organize mode; `LetterStrip` is its A-Z strip.
- `FolderPopup` is the folder card. `GlassMenu` is the long-press menu.
- `SpotlightView` is the pull-down search. `Search` holds its result model and the source behind each scope. `Match`, `Calc`, `Picks` and `SettingsCatalog` are pure and unit-tested in `SearchLogicTest`.
- `Apps` loads installed apps, icons and categories from every profile; `AppKey` (component and profile) is how an app is identified everywhere. Private space apps are never saved in the layout.
- `PinActivity` answers pin requests and writes them to `PinInbox`, so only the home screen writes the layout. `DotService` is the notification dot listener; `BadgeReceiver` takes the counts apps report themselves and `HelloProvider` lets those apps see Shelf.
- `FolderNames` names a new folder from the apps' shared category.
- `WidgetPicker` is the widget picker sheet. `WidgetCatalog` is its pure model (grouping, order, search) and `WidgetSpans` turns provider sizes into cells and size choices; both are plain JUnit tested. `WidgetHostView` is a placed widget (it owns the long press that lifts it).
- `Th` holds the light and dark colour tokens.

## Conventions

- Use framework APIs only. AndroidX is allowed in test code and nowhere else.
- Take colours from `Th`. The base theme is DayNight, so build dialog content from the dialog's own context.
- Keep the UI words fixed: Add, Remove, Rename, Resize, Undo, Select, Hide, Lock, Unlock.
- Follow the product principles in `docs/WORKLOG.md`. Every feature must save taps on something the user does daily. Shelf does no network work. Its only background piece is the notification dot listener, which the user turns on.
- Lint fails the build on any new issue. Fix the issue. If the code is right, add `tools:ignore` with a comment that says why. Never grow `app/lint-baseline.xml` to make a build pass.
- Keep dependency versions in `gradle/libs.versions.toml`. Dependabot merges minor and patch updates after CI passes. Review major updates by hand.

## Release

1. Raise `versionCode` and `versionName` in `app/build.gradle.kts`, and rewrite the `NEWS` list in `WelcomeView` to say what this version added (people updating see it once).
2. Add a section for the version to `CHANGELOG.md`.
3. Run `DRY_RUN=1 tools/release.sh` to build and verify without publishing.
4. Run `tools/release.sh` to tag and publish the GitHub release.

Versioning: the patch number (0.5.1, 0.5.2) tracks small changes and fixes; raise the minor number (0.6.0) only for the next minor change, when Malay says so.

The release key and its passwords live in `~/.config/shelf/`. Every update must be signed with that key, and Google Play uses it as the upload key.

## Do not

- Commit signing keys (`*.jks`, `*.keystore`), `release.env` or APKs.
- Add permissions beyond `QUERY_ALL_PACKAGES`, `REQUEST_DELETE_PACKAGES`, `EXPAND_STATUS_BAR`, `ACCESS_HIDDEN_PROFILES` and `READ_CONTACTS` without asking. Never add `READ_SMS`: Google Play rejects it.
- Install a debug build over the owner's release install. The signatures differ, so Android refuses the update, and uninstalling first erases the owner's layout.
- Reintroduce the old names (Nook, `dev.malay.nook`) or the old icon.
