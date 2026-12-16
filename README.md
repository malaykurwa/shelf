# Shelf

A calm, minimal Android launcher built around **folders**: organize your apps in bulk with taps instead of
repeated long-presses and drags, keep the home screen for quick access, and stay out of the way.

> Status: early (0.2.0). Developed and tested on a Pixel; see [docs/TESTING.md](docs/TESTING.md).

## Highlights

- **First run:** a three-step welcome (what Shelf is, the gestures, optional set-up for home app, notification dots and contacts search), shown once and reopenable from Settings > Welcome tour. After an update, a one-page What’s new shows once (Settings > What’s new), with the full Release log beside it.
- **Home screen:** any number of pages, a dock, home folders, widgets (picked from a sheet grouped by app, with live previews and the size each takes; move by dragging, resize with edge handles).
- **Lock layout:** Settings > Lock layout stops home icons and widgets from being dragged or removed by accident.
- **App drawer:** your own order for apps and folders (drag to rearrange, or A-Z), folders inside the drawer, search at the top or bottom, and an A-Z strip once the list is long.
- **Organize mode:** tap to tick apps, then tap a folder (or "+ New") to move them all in. Undo for every bulk change.
- **Frosted long-press menu:** app name with icon buttons (info, remove, uninstall...), plus the app's own shortcuts.
- **Pull-down search:** swipe down on the home screen to find apps and settings (and contacts, if you turn it on) or do quick sums, with percentages. It forgives a typo, learns what you open for what you type, and holding a result adds it to the home screen. It shows 5 results by default (Settings > Search results). Swipe down again for notifications and quick settings.
- **App shortcuts:** hold an app, then hold one of its shortcuts and drag it out as its own icon. Search finds shortcuts too.
- **Pin requests:** "Add to Home screen" in a browser and "Add widget" inside other apps work.
- **Work profile and private space:** work apps sit in the same list with a briefcase, and can be paused from the drawer menu. Private space (Android 15) gets its own tab in the drawer, with Lock and Unlock; its apps are never put on the home screen.
- **Notification dots**, or a count (off until you grant notification access) and **themed icons** (off until you turn them on).
- **Undo** after Remove on the home screen, and **Back up layout / Restore layout** (dated files in Documents/Shelf, or a copy anywhere you choose) (widgets are added again by hand).
- **Widget settings:** reopen a widget's setup from its long-press menu.
- **Per-folder order:** A-Z or manual, set on each folder.
- **Light and dark:** follows Android automatically; accents come from your wallpaper.
- **Frugal:** no network access and no analytics. Nothing runs in the background unless you turn on notification dots, which needs a listener service; it keeps only which apps have something waiting. Permissions: `QUERY_ALL_PACKAGES` (to list your apps), `REQUEST_DELETE_PACKAGES` (the Uninstall button), `EXPAND_STATUS_BAR` (a second swipe down, or the Notifications button in search), `ACCESS_HIDDEN_PROFILES` (private space) and, asked for only when you turn on contacts search, `READ_CONTACTS`.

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
  Match, Calc, Picks, SettingsCatalog   search ranking, sums, learned picks, settings screens (plain Java, unit-tested)
  Apps, AppKey       installed apps in every profile, icons, app shortcuts
  PinActivity, PinInbox   "Add to Home screen" requests from other apps
  DotService         notification dots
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
