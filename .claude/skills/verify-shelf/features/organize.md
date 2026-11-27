# Organize mode

Organize mode files many apps into drawer folders quickly. The user selects apps, then taps a folder in the tray or **+ New**. Each move can be undone.

## Sub-features

- `organize-enter`: **⋮** > **Organize apps** replaces **⋮** with **Done**.
- `organize-new-folder`: select apps, **+ New**, type a name, **Create**. The folder appears in the tray.
- `organize-undo`: **UNDO** on the snackbar removes the folder.
- `organize-empty-new`: **+ New** with nothing selected shows a toast and no dialog.

## How to get to it (user POV)

- Open the drawer, tap **⋮**, choose **Organize apps**.

## Driving it with control-shelf

Preconditions: Shelf is home. At least two apps are not in a drawer folder.

- **Enter.** Run `control-shelf drawer`, `control-shelf tap --desc "More options"`, `control-shelf tap --text "Organize apps"`, then `control-shelf expect --text Done`.
- **Pick apps.** Run `control-shelf ui` and choose two app labels listed below the `Select all` row, for example `Camera` and `Clock`. Tap each with `control-shelf tap --desc <label>`. Then run `control-shelf expect --text-prefix "2 selected"`.
- **New folder.** Run `control-shelf tap --text-prefix "+"`, `control-shelf type Work`, then `control-shelf tap --text Create`. Run `control-shelf expect --desc Work`. Save `control-shelf shot organize-new-folder`.
- **Undo.** Run `control-shelf tap --text UNDO`, then `control-shelf expect --gone --desc Work`.
- **Leave.** Run `control-shelf tap --text Done`, then `control-shelf back`.

## Gotchas

- Organize lists only apps that are in no drawer folder. Apps from earlier runs may already be filed.
- Tray folders are labelled by description: use `--desc Work`, not `--text Work`.
- The empty-selection toast never shows in `ui`. Prove `organize-empty-new` with `control-shelf expect --gone --text Create`.
