# App drawer and search

Swiping up opens the app drawer: a search field, a **⋮** menu, then drawer folders and apps A-Z. Typing filters the list, including apps inside drawer folders.

## Sub-features

- `drawer-open`: swipe up opens the drawer.
- `drawer-search`: typing filters to matching apps.
- `drawer-back`: Back clears the keyboard, then closes the drawer.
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
