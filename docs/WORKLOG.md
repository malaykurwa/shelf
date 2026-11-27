# Work log: decisions, principles, open items

## Goal and principles
The goal is to **reduce cognitive load**. Every feature must save taps on something done daily; no new mode unless it replaces
one; no setting unless the default cannot be right; nothing in the background; one obvious way to do each thing; the same
words and gestures everywhere.

## Decisions
- The **home screen and the app drawer stay separate**. The drawer is where apps are organized (drawer folders, Organize mode);
  the home screen and dock are for quick access (home folders, widgets, pages). Nothing is linked between them.
- Drawer folders may hold a single app (they are named by the user) and vanish only when empty.
- A press-and-hold that is not dragged never changes anything; it only shows the menu.
- Back in Organize mode never throws a selection away by accident (keyboard, then search text, then "press again").
- Light/dark follows Android automatically (no theme setting); home labels stay white with a shadow.

## Done (needs verification on a device)
Organize mode (tap to tick, folder bar on top with pinned "+ New", A-Z/Newest/Select all, undo), search bar top/bottom with
keyboard glide, free drawer order with an insertion line, per-folder A-Z/manual order, frosted menu with icon header,
widgets (move by dragging, resize list), pages (add/remove from the long-press menu, dots are display only), "Add to dock",
settings (grid, icon size, search position), light/dark theme.

## Open items
- Rename keyboard can cover a folder card anchored low (FolderPopup.positionCard ignores the IME).
- Back uses `onBackPressed()`; migrate to `OnBackInvokedCallback` before targetSdk 36.
- Light mode still uses the dark DeviceDefault theme for ripples and dialog chrome.
- Dock drag reliability: defensive fixes were made, the original failure was never reproduced (ask what the first try did).
- Widgets: drag handles for resizing were deferred (the size list stays).
- Run the whole manual checklist on an emulator; fix lint warnings and tighten `abortOnError`.
- Choose a license.

## Parked ideas
Widgets inside the drawer; built-in note/checklist cards and a "suggested widgets" starter page; drawer quick strip (recent
apps / actions was dropped); hidden apps; layout backup/restore to a file.
