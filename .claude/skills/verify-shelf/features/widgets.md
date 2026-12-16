# Widgets

Long-press empty home space > **Widgets** opens the widget picker: a full-height sheet titled **Widgets** with a **Search widgets** field and one section per app, A-Z. A section header shows the app icon, name and "N widgets". Tapping it opens a row of cards, one per widget: the provider's own preview, the name, a **Resizable** tag when it can be resized, size chips (`2 × 1`, `3 × 2`...) and the description. The chips are the sizes that widget supports on this grid, at most four, the default one selected. Touching and holding a card slides the picker away and the widget follows the finger over the home screen, with an outline of the selected size where it would land (red when the cells are taken; holding at a screen edge flips the page). Letting go on free cells adds it there. Letting go on taken cells says "No room there" and brings the picker back as it was. A tap on a card starts the same placing: the widget waits over the first free spot, and the next touch drags it or drops it where it lands. Back while placing returns to the picker. TalkBack users get the card action **Add to first free spot**.

## Sub-features

- `widgets-open`: the menu item opens the picker with every app collapsed.
- `widgets-groups`: one section per app, A-Z, with a widget count.
- `widgets-expand`: a header tap opens or closes its section; several can be open.
- `widgets-preview`: cards show the provider's real preview (its preview layout, else its preview image), not the app icon.
- `widgets-size`: each card shows its sizes as `W × H` chips, the default selected; smallest widgets first. A widget that cannot be resized shows one chip.
- `widgets-size-pick`: tapping a chip selects it, the card's label becomes `<name>, <W> × <H>`, and the widget is added at that size.
- `widgets-search`: a query keeps apps whose name matches and, in other apps, the widgets whose name or description matches. Matching sections open. No match shows "No widgets match".
- `widgets-place-drag`: hold a card and drag: the picker slides away, an outline of the chosen size follows the finger; letting go on free cells adds the widget there, through the system bind prompt and the widget's own setup screen when it has one.
- `widgets-place-blocked`: over taken cells the outline is red; letting go says "No room there" and the picker comes back with its search and open sections.
- `widgets-place-tap`: a tap on a card shows "Drag the widget into place, or tap where it should go" with the outline over the first free spot; the next touch moves or drops it. Back returns to the picker.
- `widgets-place-a11y`: the card's accessibility action **Add to first free spot** adds it without a drag.
- `widgets-close`: Back (keyboard first), Home, or a swipe down on the title closes the picker.
- `widgets-resize`: long-press a placed widget > **Resize** shows a frame with handles **Resize left/top/right/bottom edge**; dragging one moves that edge in whole cells within the widget's limits and the grid; over taken cells the frame is red and springs back on release; a tap elsewhere or Back keeps the new size.
- `widgets-move`: a long press anywhere on a placed widget, its own buttons included, lifts it (menu **Resize** / **Remove**, plus **Widget settings** when the widget can be set up again); dragging shows an outline and dropping on free cells moves it. A plain tap still reaches the widget.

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
- **Place by dragging.** Search `chrome search` and hide the keyboard. Read the card's centre from `ui` (`Chrome search, 4 × 2 @X,Y`), then `adb shell "input motionevent DOWN X Y; sleep 0.9; input motionevent MOVE 540 1100; input motionevent MOVE 540 1500; sleep 0.5"` and save `control-shelf shot widgets-place-drag` (outline under the finger), then `adb shell "input motionevent UP 540 1500"`. The widget's bounds in `adb shell uiautomator dump` contain (540, 1500).
- **Blocked.** Drag a card the same way onto the top icon row and save `control-shelf shot widgets-place-blocked` before letting go: the outline is red. After `UP`, `control-shelf expect --text Widgets` passes and the search text is still there.
- **Tap to place.** Tap a card: the outline waits over the first free spot. Run `control-shelf back`: the picker is back. Tap the card again, then `adb shell input tap X Y` on free cells: the widget lands there.
- **Add.** Open the picker, expand Clock, tap the Analog card (or hold and drag it), then tap free cells. If Android asks "Create widget and allow access?", tap **Always allow Shelf to create widgets and access their data**, then **Create**. The Clock app then asks for a face: `control-shelf tap --text Scallop`. `control-shelf expect --desc Analog` passes on the home screen, and its bounds in `adb shell uiautomator dump` span the picked number of cells. Save `control-shelf shot widgets-added`.
- **Move.** Add Chrome's search bar (search `chrome search`, tap `Chrome search, 4 × 2`; it has no setup screen). Run `control-shelf longpress --desc "Chrome search"`, then `control-shelf expect --desc Remove`: the menu shows and Chrome did not open. Run `control-shelf back`. Read its centre from `ui`, then hold and drag it two rows down: `adb shell "input motionevent DOWN X Y; sleep 0.8; input motionevent MOVE X Y2; sleep 0.6; input motionevent UP X Y2"`. `ui` shows `Chrome search` lower. Do the same on the Clock widget. Save `control-shelf shot widgets-moved`.
- **Resize.** With a resizable widget placed (Analog, or Chrome's search bar), run `control-shelf longpress --desc Analog` and `control-shelf tap --desc Resize`. `ui` lists `Resize left edge`, `Resize top edge`, `Resize right edge`, `Resize bottom edge`. Drag the right handle one cell right: `adb shell "input motionevent DOWN X Y; input motionevent MOVE X+210 Y; sleep 0.4"`, save `control-shelf shot widgets-resize-drag` (the frame is a cell wider), then `input motionevent UP`. Drag the top handle up into the icon row and save `control-shelf shot widgets-resize-blocked` before letting go: the frame is red, and it springs back after. Run `control-shelf back`: the widget's bounds in `adb shell uiautomator dump` are a cell wider.
- End with `control-shelf crashes`.

## Gotchas

- The bind prompt appears only until "Always allow" is granted, and the grant can survive a reinstall on the emulator. Do not count a missing prompt as a failure. `adb shell appwidget grantbind --package dev.malay.shelf --user 0` grants it up front.
- Clock widgets open a setup screen (a face or a style) before they land. Back from it adds nothing.
- Previews are hidden from `ui` on purpose (they are pictures). Judge them in the PNG.
- The Clock app draws its previews at ten times their size for the launcher to scale down. A card that shows one giant digit means that scaling broke.
- The UI tests long-press the middle of the screen. A widget left there from manual driving makes them fail: remove it, or run `adb shell pm clear dev.malay.shelf` before `check`.
- `control-shelf drag` (`input draganddrop`) starts moving right at the long-press timeout, so it races the widget's lift. Hold with `input motionevent` as above.
- The widget menu buttons are icons: find them with `--desc Resize` and `--desc Remove`, not `--text`.
- The home screen behind the picker is hidden while it is open, so `--desc` of a home icon does not match until it closes.
