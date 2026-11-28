---
name: verify-shelf
description: Build, launch and drive the Shelf Android launcher on an emulator to prove a change works, using the deterministic control-shelf script. Use before saying any Shelf change is done, to reproduce a bug a user reports from their phone, or to check a screen in light and dark mode.
---

# Verify Shelf

Shelf is an Android home-screen app. You prove a change by running it as the home app on an emulator and driving it the way a user does. All steps go through one script. Each command prints a few lines and writes full logs and screenshots to `build/verify/artifacts/`, so read those files only when a step fails.

```
S=.claude/skills/verify-shelf/scripts/control-shelf    # from the repo root
```

## Prove a change

1. Run `$S check`. It runs the whole gate and prints one PASS or FAIL line per step:
   - `gradle`: `assembleDebug lintDebug testDebugUnitTest` (build, lint gate, layout-model checks).
   - `uitree-tests`: unit tests for this skill's parser.
   - `launch`: boots the `shelf-api36` emulator if no device is attached, installs the debug build, sets Shelf as home.
   - `ui-tests`: clears Shelf's data, then runs `connectedDebugAndroidTest` (`app/src/androidTest/.../LauncherFlowsTest.java`) on the default layout.
   - `relaunch`: reinstalls the app, because the UI test run uninstalls it when it ends.
   - `smoke`: home, drawer, search, Back, a screenshot, and a crash scan.
2. Use `$S check --fast` while you iterate. It skips `ui-tests` (about 90 s). Run the full `check` before you report done.
3. Drive the feature you changed with the recipe in `features/`. Capture evidence with `$S shot <name>`.
4. Run `$S crashes`. A change is not done while it reports a crash.
5. Report what you ran, what passed, and the artifact paths. Say which features you did not drive.

When a step fails, open the log path that the FAIL line prints. Do not rerun the whole gate to read an error.

## Commands

| Command | What it does |
|---|---|
| `doctor` | Read-only: device and API level, installed version, debug or release build, whether Shelf is home, crash count. Run it first when anything looks wrong. |
| `launch [--no-build]` | Boot `$AVD` (default `shelf-api36`) if no device, install debug, set Shelf as home, clear the log. Prints `ready:` when Shelf is in front. |
| `ui` | List visible labelled elements as `label @x,y`. Use it instead of a screenshot to see what is on screen. |
| `tap --desc L` / `--text T` / `--text-prefix P` | Tap an element by its label. Waits up to `TIMEOUT` seconds (default 8). |
| `longpress --desc L`, `longpress --empty` | Hold for 1 s on an element, or on empty home space. |
| `drag --desc A --to-desc B` | Drag and drop one element onto another. |
| `drawer`, `home`, `back`, `key NAME`, `type TEXT` | Open the app drawer, press Home or Back, send a key, type text. |
| `pulldown` | Swipe down on the home screen to open search. Fails unless the search field appeared. |
| `expect [--gone] --desc L` | Exit 0 when the element appears (or disappears with `--gone`), else exit 1. |
| `night yes`, `night no` | Switch dark mode. |
| `shot NAME` | Save `NAME.png` and `NAME.ui.txt` (the element list) in the artifacts folder. |
| `crashes` | Exit 1 if the app crashed since launch. Saves the stack traces. |
| `cleanup` | Stop an emulator that this script booted, and switch dark mode off. Artifacts stay. |

## Driving rules

- Find elements by label, never by coordinates. App icons and folders are labelled by their accessibility description (`--desc Chrome`). Buttons and fields show text (`--text "Search apps"`, `--text Done`).
- Use `expect` after each action instead of `sleep`.
- The home layout differs between runs. Choose apps that the recipe names as always present (the dock apps **Phone**, **Messages** and **Chrome**), or read `ui` first.
- Do not drive an emulator or phone that another session is using. If `doctor` shows a device you did not start, ask first.

## Gotchas

- `connectedDebugAndroidTest` uninstalls Shelf when it ends. Home then falls back to Google search. Run `$S launch --no-build` after it. `check` does this for you.
- A release-signed install blocks a debug install. `launch` detects this and reinstalls, which resets the home layout.
- The emulator treats mouse input as a stylus, so Gboard shows a handwriting pad. `launch` turns stylus handwriting off.
- `uiautomator dump` sees only the focused app window. Toasts and the keyboard never appear in `ui`. Check a toast's result, not the toast.
- Labels use the app name, so `--desc YouTube` and not `--desc "YouTube app"`.

## Feature map

`features/README.md` indexes one recipe per user-facing feature. Keep it current. When you add or change a feature, update its file in the same commit.
