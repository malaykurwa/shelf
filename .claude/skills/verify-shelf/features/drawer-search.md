# App drawer and search

Swiping up opens the app drawer: a search field, a **⋮** menu, then drawer folders and apps A-Z. Typing filters the list, including apps inside drawer folders.

- `letter-strip`: with 12 or more entries, an A-Z strip (`Jump to letter`) sits at the right edge; sliding on it scrolls without closing the drawer, and it hides while searching or organizing.

## Sub-features

- `drawer-open`: swipe up opens the drawer.
- `drawer-search`: typing filters to matching apps.
- `drawer-back`: Back clears the keyboard, then closes the drawer.
- `drawer-hide`: hold an app > **Hide** (an icon button named Hide) removes it from the list with **UNDO**; Settings > **Hidden apps** shows it again.
- `drawer-menu`: **⋮** lists **Organize apps**, **Sort A–Z** and **Settings**.

## How to get to it (user POV)

- Swipe up anywhere on the home screen or the dock.

## Driving it with control-shelf

Preconditions: Shelf is home.

- **Open.** Run `control-shelf drawer`. It fails unless the drawer opened.
- **Search.** Run `control-shelf tap --text "Search apps"`, then `control-shelf type chro`. Run `control-shelf expect --desc Chrome` and `control-shelf expect --gone --desc Clock`. Save `control-shelf shot drawer-search`.
- **Close.** Run `control-shelf back` twice, then `control-shelf expect --gone --desc "More options"`.
- **Menu.** Run `control-shelf drawer`, `control-shelf tap --desc "More options"`, then `control-shelf expect --text "Organize apps"`. Run `control-shelf back` twice.

## Gotchas

- After you type, the field's label is the typed text, not `Search apps`. Tap it with `--text <query>`.
- The first Back only hides the keyboard.
