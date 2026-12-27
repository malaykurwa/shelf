# Shelf component map

Use this before changing anything. Find the classes you touch, read **Keep** and **Also check**, then list who is reached:

```
python3 .claude/skills/verify-shelf/scripts/test_map.py impact Store
```

`check` fails when a class is missing here or a Uses / Used by line is stale (`test_map.py --write` refreshes them). The test cannot judge the prose: when you change a rule, edit it here in the same commit.

## Rules that cross components

| If you change | Also change or check |
|---|---|
| A setting (add, rename, default) | SettingsView row, its Reset to defaults, Backup lists, restore and its undo in LauncherActivity, the README and the feature recipe |
| What a saved layout holds | Item JSON, Store.snapshot and restore, Backup, loading an older layout |
| How an app is identified | AppKey, Store drawer keys, hidden apps, Search recents and Picks, DotService keys |
| Private space handling | Search (no Add to Home), takePins, drawer drag and menu, widget picker, shortcut search |
| A gesture | PagedView, SwipeUpLayout, AppDrawer, SpotlightView and Android's own edge gestures; a gesture has one meaning per screen |
| A label or content description | LauncherFlowsTest and the verify-shelf recipes find things by it |
| A permission | Manifest, README, AGENTS.md list; ask first |

Preferences: `prefs` holds the settings (names are the `*_PREF` constants, plus homeCols, homeRows, drawerCols, iconPct, searchBottom, orgSort); Store holds `layout`; `pins` is PinInbox's queue.

## Known gaps (checked 2026-12-17)

- Lock layout: dropping a drawer app on a home icon no longer makes a folder (read from the code, not driven on a device).

## Model and rules

### Store
Uses: AppKey, FolderNames, Item, U
Used by: AppDrawer, Backup, LauncherActivity, Widgets

The layout model, persistence, undo snapshots, every placement and ordering rule.

- **Keep:** No view code. The launcher process is its only writer. restore() parses everything before changing anything.
- **Also check:** StoreChecks for any rule; the `verify-shelf-layout` skill (a new call into Store needs an action there); Backup (uses snapshot); undo; old saved layouts still load.

### Item
Uses: AppKey
Used by: AppDrawer, Apps, Backup, FolderPopup, IconView, LauncherActivity, Search, SpotlightView, Store, Widgets

One app, folder, widget or shortcut, and its JSON form.

- **Keep:** A new field must be written in toJson and read in fromJson with a default. key() is null for folders and shortcuts.
- **Also check:** Store, Backup, saved layouts from older versions.

### AppKey
Uses: nothing
Used by: AppDrawer, Apps, DotService, Item, LauncherActivity, PinActivity, Search, Store, WidgetPicker, Widgets

App identity: component plus profile serial (0 is Shelf's own).

- **Keep:** Used everywhere an app is saved or compared. Changing the string form breaks saved layouts, hidden apps, recents and picks.
- **Also check:** Store, Apps, Search recents, hidden apps, DotService keys.

### Apps
Uses: AppKey, Item, Th, U
Used by: AppDrawer, Backup, LauncherActivity, Search, SettingsView

Installed apps, icons, profiles, shortcuts, hidden list.

- **Keep:** Lists: list (drawer), hiddenList (search only), privateList (never saved). A paused profile lists nothing, which is not uninstall. reload() reuses an App while its basis (sourceDir, category, themed, paused, archived) is the same and no package event marked it stale; anything new that changes a label or icon must join the basis, mark the package or recreate the activity. The listener's onChanged must call reload(): the marks are cleared right after it.
- **Also check:** Drawer, search, pruneMissing, pin sync, private guards.

### Backup
Uses: Apps, DotService, Item, LauncherActivity, SpotlightView, Store
Used by: LauncherActivity

The layout and settings as a dated file.

- **Keep:** A setting is saved only if listed here AND applied (and undone) in LauncherActivity's restore. Widgets are left out.
- **Also check:** Every new setting.

### FolderNames
Uses: nothing
Used by: LauncherActivity, Store

Names a new folder from the apps' category.

- **Keep:** Pure.
- **Also check:** Store's naming hook.

## Home screen

### LauncherActivity
Uses: AppDrawer, AppKey, Apps, Backup, CellLayout, CrashScreen, DotService, FolderNames, FolderPopup, GlassMenu, IconView, Item, PageDots, PagedView, PinInbox, Search, SettingsView, SpotlightView, Store, SwipeUpLayout, Th, U, UndoBar, WelcomeView, WidgetPicker, WidgetResizeFrame, WidgetSpans, Widgets
Used by: AppDrawer, Backup, FolderPopup, Search, SettingsView, SpotlightView, UndoBar, WelcomeView, WidgetPicker, WidgetResizeFrame, Widgets

The hub: home, drag and drop, menus, settings values, restore, gestures.

- **Keep:** rebind() redraws from Store; Back order is in handleBack; Lock layout is checked in beginDragFromItem and beginDragFromWidget only. A drag counts as moved only once the finger leaves its start (dragMoved); until then no page flip, pill or auto-scroll. Grid and icon sizes are set only in setSizes(), which clamps them.
- **Also check:** The UI flow tests. Almost any change lands here.

### PagedView
Uses: U
Used by: LauncherActivity

Pages, long press on empty space, swipe up (drawer) and down (search).

- **Keep:** Gesture thresholds decide what the other gestures mean. After the long press fires, the rest of that touch does nothing. layoutPages() lays new pages out at once for a drag that reads their cells.
- **Also check:** Drawer, search, widget drag.

### SwipeUpLayout
Uses: U
Used by: LauncherActivity

Swipe up on the dock.

- **Keep:** Same meaning as swipe up on a page. Works from an empty slot as well as from an icon.
- **Also check:** PagedView.

### CellLayout
Uses: nothing
Used by: FolderPopup, LauncherActivity, WidgetResizeFrame, Widgets

Fixed grid of cells.

- **Keep:** One child per cell position; also lays out folder contents.
- **Also check:** Folders, widgets, resize frame.

### IconView
Uses: DotService, Item, Th, U
Used by: AppDrawer, FolderPopup, LauncherActivity

Draws an app or folder icon, label and dot.

- **Keep:** Also used by drawer, folder card and tray: size changes show in all of them.
- **Also check:** Icon size setting, themed icons, dots.

### PageDots
Uses: U
Used by: LauncherActivity

Page indicator.

- **Keep:** Hidden while the Undo bar is up.
- **Also check:** UndoBar.

### UndoBar
Uses: LauncherActivity, U
Used by: LauncherActivity

One undo at a time, with a countdown.

- **Keep:** Goes away if the layout changes under it, or on stop.
- **Also check:** Remove, Hide, Restore.

### GlassMenu
Uses: Th, U
Used by: LauncherActivity

The hold menu: header buttons or a short list.

- **Keep:** Every button and row has a content description; tests find actions by it.
- **Also check:** UI tests, all hold menus.

### FolderPopup
Uses: CellLayout, IconView, Item, LauncherActivity, Th, U
Used by: LauncherActivity

The folder card.

- **Keep:** Opens next to its icon; rises above the keyboard.
- **Also check:** Drag out of a folder, drawer folders, organize mode.

## Drawer and search

### AppDrawer
Uses: AppKey, Apps, IconView, Item, LauncherActivity, LetterStrip, Store, Th, U
Used by: LauncherActivity

App list, folders tray, tabs, organize mode.

- **Keep:** Pull down from the top or swipe up from a rested end dismisses; the A-Z strip never does. Its search bar setting is its own (searchBottom). positionAt is -1 outside the visible grid; every hit test goes through it.
- **Also check:** Back, keyboard insets, drag from drawer, private tab.

### LetterStrip
Uses: Th, U
Used by: AppDrawer

A-Z jump strip.

- **Keep:** Shown from 12 entries.
- **Also check:** AppDrawer touch handling.

### SpotlightView
Uses: Calc, Item, LauncherActivity, Picks, Search, Th, U
Used by: Backup, LauncherActivity, SettingsView

Pull-down search panel.

- **Keep:** Down again opens notifications (and says so); up closes. The best result is the first row and what Enter runs.
- **Also check:** EXPAND_STATUS_BAR, keyboard insets, UI tests that search.

### Search
Uses: AppKey, Apps, Calc, Item, LauncherActivity, Match, SettingsCatalog, Th, U
Used by: LauncherActivity, SettingsView, SpotlightView, WelcomeView

Result model and the source behind each scope.

- **Keep:** Private apps can be found but get no Add to Home. Hidden apps are found.
- **Also check:** Picks, recents keys, contacts permission.

### Match
Uses: nothing
Used by: Picks, Search, SettingsCatalog, WidgetCatalog

Scores a query against a title.

- **Keep:** Pure; drawer of results, settings and widget picker all rank with it.
- **Also check:** SearchLogicTest, WidgetCatalogTest.

### Calc
Uses: nothing
Used by: Search, SpotlightView

Arithmetic in search.

- **Keep:** Pure. Only a bare N% after + or - is a share of the left side; in a power or brackets it is a plain number.
- **Also check:** SearchLogicTest.

### Picks
Uses: Match
Used by: SpotlightView

Remembers what you opened for what you typed.

- **Keep:** Pure; keyed by Search item keys.
- **Also check:** Search keys.

### SettingsCatalog
Uses: Match
Used by: Search

System settings search can open.

- **Keep:** Entries the phone cannot open are dropped at run time.
- **Also check:** SearchLogicTest.

## Widgets and pinning

### Widgets
Uses: AppKey, CellLayout, Item, LauncherActivity, Store, U, WidgetCatalog, WidgetHostView, WidgetSpans
Used by: LauncherActivity, PinActivity

Picker, binding, setup screens, placed views.

- **Keep:** Widget ids must be released when an item goes. Private space widgets are not offered. Pending state survives a restart. Cancelling a pending widget rebinds, so a page added for it goes away.
- **Also check:** Restore, remove, uninstall, profile removal.

### WidgetPicker
Uses: AppKey, LauncherActivity, Th, U, WidgetCatalog, WidgetSpans
Used by: LauncherActivity

The picker sheet.

- **Keep:** Draws WidgetCatalog; sizes come from WidgetSpans. Cards and picked sizes are kept per entry (app and profile), never per component.
- **Also check:** Keyboard insets.

### WidgetCatalog
Uses: Match, WidgetSpans
Used by: WidgetPicker, Widgets

Grouping and search for the picker.

- **Keep:** Pure.
- **Also check:** WidgetCatalogTest.

### WidgetSpans
Uses: nothing
Used by: LauncherActivity, WidgetCatalog, WidgetPicker, WidgetResizeFrame, Widgets

dp sizes to cells and size choices.

- **Keep:** Pure; depends on the grid.
- **Also check:** WidgetSpansTest, grid settings.

### WidgetHostView
Uses: nothing
Used by: Widgets

A placed widget; owns the long press that lifts it.

- **Keep:** The widget's own views swallow touches.
- **Also check:** Lock layout, drag.

### WidgetResizeFrame
Uses: CellLayout, LauncherActivity, Th, U, WidgetSpans
Used by: LauncherActivity

Resize handles.

- **Keep:** Only free cells inside the grid. It can close while a handle is still held.
- **Also check:** Store.resizeWidget.

### PinActivity
Uses: AppKey, PinInbox, Th, U, Widgets
Used by: Android only

Answers 'Add to Home screen' from other apps.

- **Keep:** Never writes the layout; only PinInbox.
- **Also check:** takePins.

### PinInbox
Uses: U
Used by: LauncherActivity, PinActivity

Queue of accepted pins.

- **Keep:** Read once, by takePins, which drops private space pins.
- **Also check:** PinActivity, LauncherActivity.

## Screens and support

### SettingsView
Uses: Apps, DotService, LauncherActivity, Search, SpotlightView, Th, U, WelcomeView
Used by: LauncherActivity

Settings and Hidden apps pages.

- **Keep:** Changes apply at once. Back leaves a sub-page first. A new setting also needs Reset and Backup considered. A slider applies on release, or at once when TalkBack or the keyboard moves it.
- **Also check:** theme-settings recipe, UI tests.

### WelcomeView
Uses: DotService, LauncherActivity, Search, Th, U
Used by: LauncherActivity, SettingsView

First-run tour, What's new, Release log.

- **Keep:** NEWS is rewritten each release; the log is the bundled CHANGELOG.md.
- **Also check:** Release steps, smoke test (skips the tour).

### CrashScreen
Uses: U
Used by: LauncherActivity

Shows the last crash instead of looping.

- **Keep:** Must not depend on app state.
- **Also check:** Nothing else.

### BadgeReceiver
Uses: DotService
Used by: DotService

An app reporting its own unread count (`BADGE_COUNT_UPDATE`).

- **Keep:** In the manifest so apps can find it, and registered by DotService while connected, because most reports name no package and Android delivers those only to a running receiver. Any app can send one, so it may change nothing but a number.
- **Also check:** DotServiceTest.

### HelloProvider
Uses: U
Used by: DotService

An empty provider whose URI is granted to apps that report counts, so that they can see Shelf at all (package visibility).

- **Keep:** Never return data, never export it, and greet only apps that ask for a badge permission. Grants end when the phone restarts, so DotService greets again when it connects.
- **Also check:** DotService, BadgeReceiver.

### DotService
Uses: AppKey, BadgeReceiver, HelloProvider, U
Used by: Backup, BadgeReceiver, IconView, LauncherActivity, SettingsView, WelcomeView

Counts per package: what the app reports, or else its notifications in the tray.

- **Keep:** Keeps counts only, never content. A reported count wins, 0 included, and is forgotten when the listener drops, since a missed report would leave it wrong. Recounts from the active list, leaving out the key just removed (the list can still hold it) and notifications with no title and text. LauncherActivity.onResume calls resync() to recount and to ask Android to rebind a dropped listener, because a missed callback otherwise leaves the count stale until the next one. report() feeds the dialog on a long press of Notification dots in Settings: counts and package names only. clear() dismisses one app's notifications and runs only from Clear notifications in the hold menu: never clear or hide a count by itself, because Android does not say what was read.
- **Also check:** Privacy promise in README; DotServiceTest.

### Th
Uses: U
Used by: AppDrawer, Apps, FolderPopup, GlassMenu, IconView, LauncherActivity, LetterStrip, PinActivity, Search, SettingsView, SpotlightView, WelcomeView, WidgetPicker, WidgetResizeFrame

Colour tokens, light and dark.

- **Keep:** Screens take colours from here.
- **Also check:** Every screen in both themes.

### U
Uses: nothing
Used by: AppDrawer, Apps, CrashScreen, DotService, FolderPopup, GlassMenu, HelloProvider, IconView, LauncherActivity, LetterStrip, PageDots, PagedView, PinActivity, PinInbox, Search, SettingsView, SpotlightView, Store, SwipeUpLayout, Th, UndoBar, WelcomeView, WidgetPicker, WidgetResizeFrame, Widgets

dp and logging.

- **Keep:** Stateless.
- **Also check:** Everything.
