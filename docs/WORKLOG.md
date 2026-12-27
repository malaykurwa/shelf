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

- **Pixel Launcher features (2026-12-14):** shortcut icons, pin requests, shortcuts in search, work profile, private space,
  widget settings, themed icons and notification dots. The dot listener is a deliberate exception to "nothing in the
  background": it is off until the user grants notification access.
- **Shelf never clears a count by itself (2026-12-27).** Some apps leave a notification in the tray after it was read. Clearing the
  count when the app opens was tried and dropped: it also hid messages left unread, and Android does not tell a launcher which is
  which. An app that reports its own unread count (Google Messages does) knows, so its number wins over the tray, but Android hides
  Shelf from apps that do not name it: HelloProvider makes it visible to those that ask for a badge permission. For the rest,
  **Clear notifications** in the hold menu lets the user do it.
- Undo after Remove, and layout backup to a file (2026-12-14). Android's own cloud backup stays off: widget ids do not survive a restore.
- Left out on purpose: At a Glance and the Discover feed (tied to Google's apps), app suggestions, recents and gestures.

## Done (needs verification on a device)
Organize mode (tap to tick, folder bar on top with pinned "+ New", A-Z/Newest/Select all, undo), search bar top/bottom with
keyboard glide, free drawer order with an insertion line, per-folder A-Z/manual order, frosted menu with icon header,
widgets (picker grouped by app with previews and size chips, drag a picked widget into place, move by dragging, resize with edge handles), pages (add/remove from the long-press menu, dots are display only), "Add to dock",
settings (grid, icon size, search position), light/dark theme.

## Open items
- Dock drag reliability: defensive fixes were made, the original failure was never reproduced (ask what the first try did).
- Widgets: the resize handles have no TalkBack actions yet (the old size list was the accessible path); placing has "Add to first free spot".
- Automate more of the manual checklist (drag and drop, pages) in `LauncherFlowsTest`; burn down `app/lint-baseline.xml`.

- Work widgets: verified only that Android withholds them on a test work profile without an admin. Check on a real work phone.
- Private space with a screen lock: the unlock prompt was not exercised (the emulator has no lock).
- App loading runs on the main thread (about 200 ms on the emulator with a work profile). Move it off if it shows.

## Parked ideas
Widgets inside the drawer; built-in note/checklist cards and a "suggested widgets" starter page; drawer quick strip (recent
apps / actions was dropped).
