# Changelog

All notable changes to this project are documented here. Format: [Keep a Changelog](https://keepachangelog.com/en/1.1.0/).

## [Unreleased]

## [0.5.5] - 2026-12-27

### Fixed
- Apps that keep their own unread count, such as Google Messages, now show that number. It goes down when you read something in the app and stays when you leave it unread. Other apps still show how many notifications they have in the tray. The app may need a restart to notice.

### Added
- Hold an app that shows a notification dot or count, then tap Clear notifications. It dismisses that app's notifications, so a count left over from something you already read in the app goes away. For an app with its own count, the number stays away until the app reports again.

## [0.5.4] - 2026-12-24

### Fixed
- Tapping a widget too big for any page crashed Shelf. It now waits on a new page.
- Going Home or Back while dragging a widget's resize handle could crash Shelf.
- Moving a second app or folder in the drawer undid every earlier move.
- Holding a drawer app low on the screen closed the drawer, and holding an icon near the edge could turn the page, before you dragged anything.
- After the home screen menu opened, moving the same finger could open the drawer or turn the page behind it.
- Swiping up from an empty dock slot opens the drawer.
- Holding the drawer's search field no longer picks up an app scrolled behind it.
- Icon size and other sliders apply when changed with TalkBack or a keyboard.
- App names follow a change of the phone's language.
- Notification dots sit on the icon when columns are narrow or icons are large.
- The widget picker treats the personal and work copies of an app's widgets separately.
- Restoring a backup with out-of-range grid sizes no longer breaks the home screen.
- Cancelling a widget's setup no longer leaves an empty page showing.
- Calculator: a percentage inside a power, as in 100+2^50%, is a plain number.

### Changed
- Installing, updating or removing an app redraws only the icons that changed.

## [0.5.3] - 2026-12-18

### Fixed
- Notification counts could stay frozen. Shelf now recounts whenever the home screen shows, and asks Android to reconnect its notification listener if it drops.

### Added
- Hold Notification dots in Settings to see what Shelf is counting: listener state, events received, and what each app counts or skips. It shows package names and numbers only, never message text.

## [0.5.2] - 2026-12-17

### Fixed
- With the layout locked, holding an icon shows its menu again (App info, Uninstall, shortcuts) without lifting it or offering Remove. Dropping an app from the drawer onto a home icon no longer makes a folder while locked.

## [0.5.1] - 2026-12-17

### Fixed
- A notification dot or count could stay after the notification was dismissed. Notifications with no title and no text no longer count.

## [0.5.0] - 2026-12-16

### Added
- Settings > Release log shows every version's notes in the app, and What’s new links to it.
- After an update, a one-page What’s new shows once (Settings > What’s new shows it again).
- A-Z strip at the edge of a long app drawer: slide along it to jump to a letter.
- Lock layout (Settings, or hold empty home space): icons and widgets cannot be moved or removed by accident.
- A first-run welcome: what Shelf is, the three gestures, and optional set-up (home app, notification dots, contacts search). Shown once; reopen it from Settings > Welcome tour.
- Drag an app shortcut out of the long-press menu to make it an icon of its own. It shows the app's icon in its corner.
- "Add to Home screen" and "Add widget" requests from other apps now work.
- Pull-down search finds app shortcuts.
- Work profile: work apps and widgets your work policy allows, with "Pause work apps" in the drawer menu.
- Private space (Android 15): its apps have their own "Private" tab in the drawer, with Lock and Unlock. On Android 16, Settings > Private space opens its setup and settings.
- Notification dots, once you grant notification access (Settings > Notification dots), with an optional count (Settings > Show notification count).
- Themed icons (Settings > Themed icons).
- "Widget settings" in the long-press menu of widgets that can be set up again.
- Hide apps: hold an app in the drawer > **Hide**. It leaves the drawer but search still finds it and its home icons still open it. Settings > Hidden apps shows them again. Included in backups.
- Hold a search result > **Add to Home**.
- **Rename** for pinned shortcut icons. The name is yours: the app cannot change it back.
- Search learns: what you open after typing something comes first the next time you type it (or its start).
- Search forgives one slip in a word of four or more letters ("stetings" finds Settings), and the calculator does percentages ("80 + 20%" is 96).
- An archived app shows a small download badge.
- "Undo" after removing an icon, folder or widget on the home screen.
- Settings > Back up layout and Restore layout, to a file you choose. Widgets are not included.

### Changed
- Swiping up in the app drawer, once the list is at its end, goes back to the home screen.
- Search has a Notifications button, and a second pull down says what it will do.
- Back up layout saves a dated file to Documents/Shelf in one tap and keeps the last 10; Save a copy elsewhere picks another place, such as Google Drive.
- Hidden apps is a page in Settings; the drawer has a live picture there; drawer folders follow Icon size; the Undo bar counts down; hold menus are sized to their buttons.
- A new install fills the home screen with your phone's own default apps, so it works on Samsung and other Android phones, not only with Google's apps.
- The welcome tour's last step offers to make Shelf the home app; the A-Z strip appears from 12 apps.
- Menus name every button. The first home screen starts at the bottom, with a centred dock. Columns and rows are one-tap choices. Clearer text and cards in light mode.
- Settings is now a full-screen page in sections, with a line under every setting saying what it does, a live picture of the home grid, changes that apply as you make them, and **Reset to defaults**.
- Private space needs one new permission. Android does not prompt you for it.

### Fixed
- Backup and restore now include Lock layout.

## [0.4.0] - 2026-11-27

### Changed
- Widget picker: widgets are grouped by app, each with its real preview, name, description and the size it takes on your grid (`2 × 2`). Tap an app to see its widgets, or search by app or widget name. Size chips on each card (up to four of the sizes the widget supports) choose the size it is added at. Hold a card and drag the widget where you want it on the home screen; an outline shows where it will land (red when the cells are taken). A tap starts the same placing, and TalkBack offers "Add to first free spot".
- Resize a widget with handles: long-press it > Resize shows a frame with a handle on each edge. Drag a handle to grow or shrink it a cell at a time, within the sizes the widget supports; the frame turns red over taken cells. Tap elsewhere or press Back to keep the size. This replaces the list of sizes.

### Fixed
- Placed widgets can be moved again: a long press on a widget's own buttons (a search bar, a clock face) lifted nothing and opened the widget's app instead.

## [0.3.0] - 2026-11-27

### Added
- Pull-down search: swipe down on the home screen to search apps and system settings from one frosted field, with scope pills. It does sums (`12*7+3` shows `= 87`, Enter copies it) and offers a web search. With an empty field it shows your recent picks. It shows at most 5 rows; change that in Settings > Search results. A gear button opens Android Settings, and a second swipe down opens the notification shade.
- Opt-in contacts search: turn on "Search contacts" in Settings to find people by name or number.
- Search asks for contacts access only when you turn contacts search on.

### Changed
- Licensed under GPL-3.0.
- The crash screen asks you to report the crash as a GitHub issue.
- Search can open the notification shade, which needs one new permission. Android does not prompt you for it.

## [0.2.0] - 2026-11-27

Renamed from Nook to Shelf. It installs beside Nook rather than replacing it.

### Added
- New folders are named after the category both apps share (Games, Social, Photos...) when the apps declare one.
- Automated UI tests (UiAutomator) for the core flows, run on Android 15 and 16 emulators.

### Changed
- Targets Android 16 (API 36). Back uses the predictive-back callback.
- Light mode is light throughout: dialogs, text fields and ripples follow the system theme.
- "Tick some apps first" now reads "Select some apps first".

### Fixed
- Folder name text was white on the light "New folder" dialog.
- The keyboard covered a folder card opened low on the screen (e.g. in the dock) while renaming it.
- Drawer icons were invisible to TalkBack, and some went missing after searching.

## [0.1.0] - 2026-11-27

First tracked version.

### Added
- Home screen with pages, dock, home folders and widgets.
- App drawer with drawer folders, free ordering, search (top or bottom) and Organize mode with undo.
- Frosted long-press menu with the app's own shortcuts.
- Per-folder A-Z / manual order, grid and icon-size settings, light and dark themes.

### Known issues (fixed in 0.2.0)
- Back handling used `onBackPressed()`.
- The rename keyboard could cover a folder card anchored low on the screen.
- Light mode used the dark system theme for ripples and dialog chrome.
