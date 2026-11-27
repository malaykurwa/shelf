# Theme and settings

Shelf follows the system light or dark mode with no setting of its own. The Settings dialog changes the grid, the icon size and the search bar position.

## Sub-features

- `theme-switch`: switching dark mode rebuilds the screen once, with no crash.
- `theme-dialog-text`: dialog text is readable in both modes.
- `settings-open`: long-press empty space > **Settings** opens a dialog with **Apply** and **Cancel**.

## How to get to it (user POV)

- Android quick settings > Dark theme.
- Long-press empty home space, then choose **Settings**.

## Driving it with control-shelf

Preconditions: Shelf is home.

- **Dark mode.** Run `control-shelf night yes`, then `control-shelf expect --desc Phone`. Open the drawer with `control-shelf drawer` and save `control-shelf shot theme-dark-drawer`. Run `control-shelf back` and `control-shelf night no`.
- **Dialog text.** Follow `organize.md` up to the New folder dialog in each mode. Save `control-shelf shot theme-<mode>-dialog` after typing. The typed name must be dark on light and light on dark in the PNG.
- **Settings.** Run `control-shelf longpress --empty`, `control-shelf tap --text Settings`, then `control-shelf expect --text Apply`. Run `control-shelf tap --text Cancel`.
- End with `control-shelf crashes`.

## Gotchas

- Text colour cannot be read from `ui`. Check it in the PNG.
- `control-shelf cleanup` switches dark mode off if a run stops halfway.
