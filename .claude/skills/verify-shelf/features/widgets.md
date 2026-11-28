# Widgets

Long-press empty home space > **Widgets** opens the widget picker: a full-height sheet titled **Widgets** with a **Search widgets** field and one section per app, A-Z. A section header shows the app icon, name and "N widgets". Tapping it opens a row of cards, one per widget: the provider's own preview, the name, a **Resizable** tag when it can be resized, size chips (`2 × 1`, `3 × 2`...) and the description. The chips are the sizes that widget supports on this grid, at most four, the default one selected. Tapping a card closes the picker and adds that widget at the selected size to the first free spot, starting on the current page.

## Sub-features

- `widgets-open`: the menu item opens the picker with every app collapsed.
- `widgets-groups`: one section per app, A-Z, with a widget count.
- `widgets-expand`: a header tap opens or closes its section; several can be open.
- `widgets-preview`: cards show the provider's real preview (its preview layout, else its preview image), not the app icon.
- `widgets-size`: each card shows its sizes as `W × H` chips, the default selected; smallest widgets first. A widget that cannot be resized shows one chip.
- `widgets-size-pick`: tapping a chip selects it, the card's label becomes `<name>, <W> × <H>`, and the widget is added at that size.
- `widgets-search`: a query keeps apps whose name matches and, in other apps, the widgets whose name or description matches. Matching sections open. No match shows "No widgets match".
- `widgets-add`: tapping a card adds the widget to the home screen, through the system bind prompt and the widget's own setup screen when it has one.
- `widgets-close`: Back (keyboard first), Home, or a swipe down on the title closes the picker.
- `widgets-move`: a long press anywhere on a placed widget, its own buttons included, lifts it (menu **Resize** / **Remove**); dragging shows an outline and dropping on free cells moves it. A plain tap still reaches the widget.

## How to get to it (user POV)

- Long-press empty space on the home screen, then tap **Widgets**.

## Driving it with control-shelf

Preconditions: Shelf is home, light mode, no widget in the middle of the screen.

- **Open.** Run `control-shelf longpress --empty`, `control-shelf tap --text Widgets`, then `control-shelf expect --text "Search widgets"`. `control-shelf ui` lists headers such as `Calendar`, `Chrome`, `Clock` with `2 widgets`, `4 widgets`, `5 widgets`. Save `control-shelf shot widgets-collapsed`.
- **Expand and size.** Run `control-shelf tap --text Calendar` and `control-shelf tap --text Clock`. `ui` now lists cards as `<name>, <W> × <H>` (for example `Analog, 3 × 2`), size chips such as `2 × 1  3 × 2  4 × 4  5 × 6`, and `Resizable`. Save `control-shelf shot widgets-expanded` and check in the PNG that the cards show real previews (a calendar, a clock face) and readable sizes.
- **Search.** Run `control-shelf tap --text "Search widgets"`, `control-shelf type traffic`, then `control-shelf expect --text "Nearby Traffic"` and `control-shelf expect --gone --text Calendar`. Run `control-shelf back` to hide the keyboard. Save `control-shelf shot widgets-search`. Then type a nonsense query and `control-shelf expect --text "No widgets match"`.
- **Close.** Run `control-shelf back`, then `control-shelf expect --gone --text "Search widgets"`. Open it again and run `control-shelf home`: it closes too. A swipe down on the title (`adb shell input swipe 540 240 540 1200 300`) closes it as well.
- **Dark.** Run `control-shelf night yes`, open the picker, expand Chrome and Clock, and save `control-shelf shot widgets-dark`. Previews follow dark mode. Run `control-shelf back` and `control-shelf night no`.
- **Pick a size.** Tap the Analog card's first chip (`2 × 1` on the emulator). `control-shelf expect --desc "Analog, 2 × 1"` passes. Save `control-shelf shot widgets-chips`.
- **Add.** Open the picker, expand Clock, then `control-shelf tap --desc "Analog, 3 × 2"` (or the size you picked). If Android asks "Create widget and allow access?", tap **Always allow Shelf to create widgets and access their data**, then **Create**. The Clock app then asks for a face: `control-shelf tap --text Scallop`. `control-shelf expect --desc Analog` passes on the home screen, and its bounds in `adb shell uiautomator dump` span the picked number of cells. Save `control-shelf shot widgets-added`.
- **Move.** Add Chrome's search bar (search `chrome search`, tap `Chrome search, 4 × 2`; it has no setup screen). Run `control-shelf longpress --desc "Chrome search"`, then `control-shelf expect --desc Remove`: the menu shows and Chrome did not open. Run `control-shelf back`. Read its centre from `ui`, then hold and drag it two rows down: `adb shell "input motionevent DOWN X Y; sleep 0.8; input motionevent MOVE X Y2; sleep 0.6; input motionevent UP X Y2"`. `ui` shows `Chrome search` lower. Do the same on the Clock widget. Save `control-shelf shot widgets-moved`.
- End with `control-shelf crashes`.

## Gotchas

- The bind prompt appears only until "Always allow" is granted, and the grant can survive a reinstall on the emulator. Do not count a missing prompt as a failure. `adb shell appwidget grantbind --package dev.malay.shelf --user 0` grants it up front.
- Clock widgets open a setup screen (a face or a style) before they land. Back from it adds nothing.
- Previews are hidden from `ui` on purpose (they are pictures). Judge them in the PNG.
- The Clock app draws its previews at ten times their size for the launcher to scale down. A card that shows one giant digit means that scaling broke.
- `control-shelf drag` (`input draganddrop`) starts moving right at the long-press timeout, so it races the widget's lift. Hold with `input motionevent` as above.
- The widget menu buttons are icons: find them with `--desc Resize` and `--desc Remove`, not `--text`.
- The home screen behind the picker is hidden while it is open, so `--desc` of a home icon does not match until it closes.
