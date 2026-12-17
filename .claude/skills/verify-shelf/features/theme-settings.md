# Theme and settings

Shelf follows the system light or dark mode with no setting of its own. Settings is a full-screen page with sections, a line under each setting saying what it changes, and a live picture of the home grid. Changes apply as they are made.

## Sub-features

- `theme-switch`: switching dark mode rebuilds the screen once, with no crash.
- `theme-dialog-text`: dialog text is readable in both modes.
- `settings-open`: long-press empty space > **Settings** opens the Settings page (sections **Home screen**, **App drawer**, **Search**, **Icons and notifications**, **Apps**, **Backup**); Back closes it.

- `welcome-tour`: a fresh install shows **Welcome to Shelf** > **Next** > **Three moves** > **Next** > **Make it yours** > **Start**, once; **Skip** and Back also leave it. Settings > **Welcome tour** shows it again.

- `lock-layout`: Settings > **Lock layout** (or hold empty home space > **Lock layout**) stops a held home icon or widget from lifting. The hold menu still opens, with **App info**, **Uninstall** and the app's shortcuts but no **Remove**, **Add to dock** or **Resize**; a widget with nothing left to show gets a toast. **Unlock layout** brings the full menu back.

- `whats-new`: after an update the first launch shows **What’s new** once (**Done** closes it); Settings > **What’s new** shows it again. To see it: `adb shell run-as dev.malay.shelf` is unavailable on release builds, so install a build with a different version name over an old one.

- `release-log`: Settings > **Release log** lists every version from the bundled CHANGELOG, newest first; **Done** closes it.

## How to get to it (user POV)

- Android quick settings > Dark theme.
- Long-press empty home space, then choose **Settings**.

## Driving it with control-shelf

Preconditions: Shelf is home.

- **Dark mode.** Run `control-shelf night yes`, then `control-shelf expect --desc Phone`. Open the drawer with `control-shelf drawer` and save `control-shelf shot theme-dark-drawer`. Run `control-shelf back` and `control-shelf night no`.
- **Dialog text.** Follow `organize.md` up to the New folder dialog in each mode. Save `control-shelf shot theme-<mode>-dialog` after typing. The typed name must be dark on light and light on dark in the PNG.
- **Settings.** Run `control-shelf longpress --empty`, `control-shelf tap --text Settings`, then `control-shelf expect --text "Icons across each page."`. Tap `--desc "Columns 4"`, check `Columns × rows` in `ui`, press `control-shelf back`, and check the home grid changed. **Reset to defaults** is at the bottom.
- **Welcome.** `adb shell pm clear dev.malay.shelf`, `control-shelf launch --no-build`, then `tap --text Next` twice and `tap --text Start`; `expect --desc Phone`. Force-stop and relaunch: the tour must not return.
- End with `control-shelf crashes`.

## Gotchas

- Fresh data opens the welcome tour over Home; `smoke` taps **Skip** first. Do the same when you drive by hand after `pm clear`.

- Text colour cannot be read from `ui`. Check it in the PNG.
- `control-shelf cleanup` switches dark mode off if a run stops halfway.
