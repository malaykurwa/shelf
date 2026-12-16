---
name: verify-shelf-layout
description: Check that no sequence of edits can lose, duplicate, overlap or strand anything in Shelf's layout. Use before reporting done on any change to Store.java or Item.java, or to code that calls Store (LauncherActivity drop, add, remove, restore, grid settings; Widgets; AppDrawer folders).
---

# Verify the Shelf layout model

**The promise:** whatever you do on the home screen or drawer, nothing disappears, doubles, overlaps or is left in a place the screen cannot show. A break costs a user the layout they built.

## Run it

From the repo root:

```
JAVA_HOME=/opt/homebrew/opt/openjdk@21 ./gradlew testDebugUnitTest --tests dev.malay.shelf.LayoutExplorationTest --rerun
```

About 15 s. It also runs in `control-shelf check`. If it passes you are done; if it fails, the report is in
`app/build/test-results/testDebugUnitTest/TEST-dev.malay.shelf.LayoutExplorationTest.xml`. Check that the file is new:
a run that dies early leaves the previous result behind.

## What it checks

It drives the real `Store` class (no separate model) on a 2x2 grid with three apps, one work-profile app, a
shortcut and a 2x1 widget, at most four icons and two pages:

- **every** sequence of up to 3 actions from an empty layout, then
- 5,000 random runs of 60 actions each, with fixed seeds, so a failure repeats.

Rules, checked after each action:

- Everything on a page is inside the grid, and no two things share a cell or dock slot.
- Folders hold only apps and shortcuts; a home folder has two or more, a drawer folder one or more; nothing is left in a folder that is gone.
- An app is in one drawer folder at most; the drawer order names no missing folder and nothing twice.
- Nothing on the home screen is lost or duplicated, except what the action adds or removes.
- An add that fails changes nothing. A saved layout loads back the same. Nothing crashes.

## Reading a failure

The report names the rule, then the actions that break it, shortest found. Replay them as a case in
`app/src/test/java/dev/malay/shelf/StoreChecks.java`, or by hand with the `verify-shelf` skill.

- It happens that way in the launcher: a real bug. Fix `Store`, keep the rule.
- The launcher cannot take that step, or makes different calls: the action in the test is wrong. Read the caller and correct the action.

Never loosen a rule or delete an action to get a pass. To show a finding to a person, model it in TLA+ and use the pstack `/statechart` skill.

## Coverage record

Each action in `LayoutExplorationTest.steps` stands for this code:

| Action | Code |
|---|---|
| Add to Home, pin a shortcut | `LauncherActivity.addToHome`, `takePins` → `newApp` / `newShortcut`, `place`, `normalize` |
| carry from the drawer, drag to a cell or dock | `LauncherActivity.onDrop` → `place`, `normalize` |
| add / drag / resize a widget | `Widgets.addPending`, `LauncherActivity.dropWidget`, `Widgets.startResize` |
| Remove | `LauncherActivity.removeItem`, `Widgets.remove` |
| reorder, A-Z / Manual, pages | `onDrop` → `reorderInFolder`; `toggleFolderSort`, `applyFolderSorts`; `addHomePage`, `removeHomePage` |
| change the grid | `LauncherActivity.applyLayoutSettings` → `fitToGrid`, `normalize` |
| drawer folders and order | `onDrop`, `reorderDrawer`, `AppDrawer` `takeOut` / `moveToFolder` / `promptNewFolder` |
| uninstall, delete profile | `Apps.Listener.onRemoved`, `pruneDeletedProfiles` |

**Synced at:** `v0.5.0`. After a change to `Store.java`, `Item.java` or a caller above, compare
(`git diff <sync> -- app/src/main/java/dev/malay/shelf`). New or changed calls into `Store` need a new or changed
action. Move the commit forward only once the table and the actions match the code.

## Not covered

Longer exhaustive sequences and larger grids; restoring a backup made elsewhere and loading damaged data;
`pruneMissing`; first-run defaults; the order of items in the saved list; threads; Lock layout (a UI rule, not a
`Store` rule); anything the views draw. `SHELF_DEPTH` and `SHELF_WALKS` deepen the search; depth 4 needs more heap.
