# Shelf

A calm, minimal Android launcher built around **folders**: organize your apps in bulk with taps instead of
repeated long-presses and drags, keep the home screen for quick access, and stay out of the way.

> Status: early (0.2.0). Developed and tested on a Pixel; see [docs/TESTING.md](docs/TESTING.md).

## Highlights

- **Home screen:** any number of pages, a dock, home folders, widgets (picked from a sheet grouped by app, with live previews and the size each takes; move by dragging, resize with edge handles).
- **App drawer:** your own order for apps and folders (drag to rearrange, or A-Z), folders inside the drawer, search at the top or bottom.
- **Organize mode:** tap to tick apps, then tap a folder (or "+ New") to move them all in. Undo for every bulk change.
- **Frosted long-press menu:** app name with icon buttons (info, remove, uninstall...), plus the app's own shortcuts.
- **Pull-down search:** swipe down on the home screen to find apps and settings (and contacts, if you turn it on) or do quick sums. It shows 5 results by default (Settings > Search results). Swipe down again for notifications and quick settings.
- **Per-folder order:** A-Z or manual, set on each folder.
- **Light and dark:** follows Android automatically; accents come from your wallpaper.
- **Frugal:** no network access, no analytics, no background services. Permissions: `QUERY_ALL_PACKAGES` (to list your apps), `REQUEST_DELETE_PACKAGES` (the Uninstall button), `EXPAND_STATUS_BAR` (a second swipe down opens notifications) and, asked for only when you turn on contacts search, `READ_CONTACTS`.

The home screen and the drawer are deliberately separate: the drawer is where you *organize*, the home screen is for *quick access*.

## Requirements

Android 13 (API 33) or newer. Shelf has no device-specific code, but it has only been tried on Pixel phones.
For an app's own shortcuts (such as "New incognito tab") Shelf must be your **default home app**: Settings > Apps > Default apps > Home app.

## Build

```
./gradlew assembleDebug            # app/build/outputs/apk/debug/app-debug.apk
./gradlew lintDebug testDebugUnitTest
```

Releases: bump `versionCode`/`versionName`, add a CHANGELOG section, then `tools/release.sh`. It reads the signing key settings from `~/.config/shelf/release.env`, builds a signed APK and AAB, verifies them, tags and publishes a GitHub release.

Release builds are signed from environment variables, so no secret is ever committed:
`SHELF_KEYSTORE`, `SHELF_KEYSTORE_PASSWORD`, `SHELF_KEY_ALIAS`, `SHELF_KEY_PASSWORD`, then `./gradlew assembleRelease`.

Run it on an emulator: `.claude/skills/verify-shelf/scripts/control-shelf launch` (boots the `shelf-api36` AVD, installs, sets Shelf as home). `control-shelf check` runs every check. See `AGENTS.md`.

## Project layout

```
app/src/main/java/dev/malay/shelf/
  LauncherActivity   the home screen; owns drag and drop, menus, settings
  Store, Item        the layout model, persistence, undo snapshots (plain Java, unit-tested)
  AppDrawer          drawer, search, Organize mode
  FolderPopup        the folder card
  GlassMenu          the frosted long-press menu
  SpotlightView, Search   pull-down search: the panel, and its results and sources
  Match, Calc, SettingsCatalog   search ranking, sums, settings screens (plain Java, unit-tested)
  Apps               installed apps, icons, app shortcuts
  PagedView, CellLayout, IconView, PageDots, SwipeUpLayout   small custom views
  Th                 light/dark colour tokens
  FolderNames        names a new folder from the apps' shared category
app/src/test/        layout-model checks (JUnit wrapper + StoreChecks), SearchLogicTest
app/src/androidTest/ UI flow tests (UiAutomator) run on an emulator
.claude/skills/verify-shelf/   agent verification skill: control-shelf script, feature recipes
docs/TESTING.md      manual test checklist and definition of done
tools/release.sh     signed GitHub release
```

## Conventions

- Plain Java 17, framework APIs only (no AndroidX in the app).
- All model rules live in `Store` and are covered by `StoreChecks`; views only draw and forward touches.
- Same words everywhere in the UI: Add, Remove, Rename, Resize, Undo.

## License

Not yet chosen. Until a license file is added, all rights are reserved.

## License

Shelf is free software under the [GNU General Public License v3.0](LICENSE). You may use, change and share it. If you distribute a modified version, you must publish its source under the same license.
