# Shortcut icons and pin requests

An app's shortcuts can be icons of their own, and other apps can ask for an icon or widget on the home screen.

## Sub-features

- `shortcut-drag`: hold an app, hold a shortcut row, drag it onto the home screen.
- `shortcut-run`: tapping the icon runs the shortcut; its menu has **Add to dock**, **App info**, **Remove**.
- `shortcut-rename`: hold a pinned shortcut icon > **Rename**; the new name stays when the app updates the shortcut.
- `shortcut-search`: pull-down search lists shortcuts once something is typed.
- `pin-request`: "Add to Home screen?" with **Add** and **Cancel**.

## Driving it with control-shelf

Preconditions: Shelf is the default home (shortcuts need it).

- **Drag.** Run `control-shelf longpress --desc Chrome`, read `New tab @X,Y` from `control-shelf ui`, then `adb shell "input motionevent DOWN X Y; sleep 0.8; input motionevent MOVE 540 1100; input motionevent MOVE 540 1000; sleep 0.3; input motionevent UP 540 1000"`. `control-shelf expect --desc "New tab"` passes.
- **Pinned.** `adb shell dumpsys shortcut` shows `Pinned: new-tab-shortcut` under Chrome. After **Remove** from the icon's menu the line is gone.
- **Search.** `control-shelf pulldown`, `control-shelf type "new t"`, `control-shelf expect --text "New tab"`.
- **Pin request.** `LauncherFlowsTest.appsPinRequestAddsAnIconToHome` drives it. For a widget request, use an installed app that offers "Add widget".
- End with `control-shelf crashes`.
