# Shelf verification map

Each file here is a recipe that proves one user-facing feature on the emulator with `control-shelf`. Read this index, then open the matching file.

## Baseline

- Run `control-shelf launch` first. Shelf is the home app and the log is clear.
- The dock always holds **Phone**, **Messages** and **Chrome** on a fresh install. Other home and drawer contents vary, so read `control-shelf ui` before you pick an app.
- Light mode is the default. Recipes that switch to dark mode switch back.

## Proof

- Run `control-shelf expect` after each action. Its exit code is the proof.
- Save a `control-shelf shot <feature>-<step>` at the end state of each sub-feature you claim.
- End every recipe with `control-shelf crashes`.
- When a precondition is missing, report the sub-feature as not verified and say why. Do not count it as passed through another path.

## Features

- [Home screen and dock](./home.md): launch apps, long-press menus, pages menu.
- [App drawer and search](./drawer-search.md): open, search, close with Back.
- [Organize mode](./organize.md): select apps, make a named folder, undo.
- [Folder card](./folder-card.md): open a folder, rename it with the keyboard up, A-Z order.
- [Pull-down search](./spotlight.md): open, scopes, calculator, Recent, row limit, contacts permission, shade, Settings button, close.
- [Theme and settings](./theme-settings.md): light and dark mode, the Settings dialog.
- [Widgets](./widgets.md): the picker (apps, previews, sizes, search), placing a widget by dragging, moving and resizing a placed one.
- [Shortcut icons and pin requests](./shortcuts-pins.md): drag a shortcut out, run and unpin it, search it, accept a pin request.
- [Profiles, dots and themed icons](./profiles-dots.md): work profile, private space, notification dots, themed icons.

Not yet mapped: drag and drop of icons on the home screen, adding and removing pages. `docs/TESTING.md` sections B, E and P cover them by hand.
