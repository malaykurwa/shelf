# Changelog

All notable changes to this project are documented here. Format: [Keep a Changelog](https://keepachangelog.com/en/1.1.0/).

## [Unreleased]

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
- New install-time permission `EXPAND_STATUS_BAR` (no prompt), so search can open the notification shade.

## [0.2.0] - 2026-11-27

Renamed from Nook to Shelf (package `dev.malay.shelf`). It installs beside Nook rather than replacing it.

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
