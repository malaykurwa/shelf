# Folder card

Tapping a folder opens a card next to it with the folder's apps, an editable name, and an order pill (**Manual** or **A–Z**). The card moves above the keyboard while the name is edited.

## Sub-features

- `folder-open`: tapping a folder opens its card.
- `folder-rename`: editing the name and pressing Done saves it.
- `folder-keyboard`: a card opened low on the screen stays above the keyboard.
- `folder-order`: the pill switches between **Manual** and **A–Z**.

## How to get to it (user POV)

- Tap a folder on the home screen, in the dock, or in the drawer.

## Driving it with control-shelf

Preconditions: a fresh install has the home folder **Google** in the top row.

- **Open.** Run `control-shelf tap --desc Google`, then `control-shelf expect --text Manual` (or `--text A–Z`).
- **Move it low.** Close the card with `control-shelf back`. Run `control-shelf drag --desc Google --to-desc Chrome` to drop it in the dock, then tap it again.
- **Rename with the keyboard up.** Run `control-shelf tap --text Google`, then `control-shelf type Mine` and `control-shelf key ENTER`. Run `control-shelf expect --desc Mine`. Save `control-shelf shot folder-rename` while the keyboard is up, and confirm in the PNG that the card sits above the keyboard.
- **Order.** Run `control-shelf tap --text Manual`, then `control-shelf expect --text A–Z`.

## Gotchas

- Dropping onto the middle of **Chrome** makes a new folder. Check `ui` afterwards and drop on an empty dock slot if that happened.
- The name field selects all text on focus, so typing replaces the old name.
