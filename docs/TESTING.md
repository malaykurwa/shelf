# Shelf: test checklist

Shelf has two layers of checks.

| Layer | How to run | Covers |
|---|---|---|
| Layout model (folders, pages, widgets, drawer order, undo, grid resize) | `./gradlew testDebugUnitTest` | Everything in `Store.java` |
| Everything you can touch | The manual checklist below, ideally on an API 35 emulator **and** a real phone | Touch handling, drag and drop, menus, drawer, widgets, theme, keyboard |

Steps for an emulator (`.claude/skills/verify-shelf/scripts/control-shelf launch` does all of this, booting the `shelf-api36` AVD if needed):

```
adb install -r app/build/outputs/apk/debug/app-debug.apk
adb shell cmd package set-home-activity dev.malay.shelf/.LauncherActivity
adb shell input keyevent KEYCODE_HOME
adb logcat -s AndroidRuntime:E        # keep open: any line here fails the run
```

Preconditions for the checklist: fresh install (clear app data), Shelf set as the default home app, at least six apps installed.
Pass = the **Expected** column happens and nothing crashes (no `AndroidRuntime` errors, no crash screen).

## Newest changes (retest these first)

| # | Step | Expected |
|---|------|----------|
| N1 | Long-press any app | **Frosted** menu: app name with round icon buttons (App info / Remove / Uninstall in red; Add to Home / Add to dock where they apply), the app's shortcuts below. Text is clearly readable over a busy wallpaper |
| N2 | Switch Android between dark and light mode | Drawer, menus, folder card, Organize bar all follow it immediately (screen rebuilds once); light mode has dark text and dark status-bar icons while the drawer is open |
| N3 | Settings (long-press empty home space, or drawer ⋮) | A full page in sections, each setting with a line saying what it does. The grid has a live picture; changes apply when you let go, no Apply button. Back closes it. **Reset to defaults** at the bottom |
| N4 | Pull down for search, pull down again (slide back to cancel, then release past the label); tap **Notifications**; open a folder high on the screen | The pull labels itself and opens notifications, as does the button. The folder card opens next to its icon |
| N4b | Drawer search bar at the bottom: tap it | It rides up with the keyboard smoothly and the list shrinks above it; Back closes the keyboard first, then the drawer |
| N5 | Home long-press menu | Only: Add page, Remove this page (if more than one), Widgets, Settings |
| N6 | Page dots | Display only: tapping them does nothing, there is no "+" |
| N7 | Organize: chips | Only **A-Z, Newest, Select all** (no Color, no Range) |
| N8 | Organize: folder bar | **+ New** is pinned first; the folders scroll beside it; no selected strip at the bottom; header shows "3 selected ✕" (tap to clear) |
| N9 | Organize: press Back with apps ticked | Keyboard closes first; then search clears; then toast "N selected. Press again to discard"; second Back leaves. **Done** behaves the same |
| N10 | Drawer: drag a folder or an app and hover over another entry's left/right half | A thin accent line shows the insertion point; releasing puts it there; first time the toast says "Drawer order is now manual"; a second move keeps the first; order survives restart |
| N11 | Drawer ⋮ -> **Sort A-Z** (always listed) | Folders and apps are both sorted by name and the free order is forgotten; toast "Sorted A–Z"; dragging again switches back to manual |
| N12 | Drop an app on the **middle** of a folder or app (it grows) | Still adds to the folder / makes a folder, no reordering |
| N13 | Home: long-press a widget and drag it, also on the widget's own buttons (a search bar, a clock face) | Widget lifts instead of opening its app, an outline shows where it will land (dim if blocked), page flips at the edge; releasing on free cells moves it; otherwise "No room there". Menu shows Resize / Remove |
| N14 | Home: long-press an app -> **Add to dock** | Goes to the first free dock slot; "The dock is full" when none |
| N15 | Drag an app into the dock repeatedly (10 tries, also releasing near the dock's top edge) | Lands in the dock every time |

### S. Shortcuts, profiles, dots and icons
| # | Step | Expected |
|---|------|----------|
| S8 | Hold Chrome, then hold **New tab** in the menu and drag it to the home screen | An icon with Chrome's icon in its corner lands where you let go; tap opens a new tab; it survives a restart |
| S9 | In Chrome, open a page > ⋮ > **Add to Home screen** | "Add to Home screen?"; after **Add** the icon is on home |
| S10 | In an app that offers "Add widget", use it | Same confirmation; the widget is on home |
| S11 | Pull down and type a shortcut's name | It is listed with its app; tapping runs it |
| S12 | With a work profile: open the drawer, add a work app to home, drawer ⋮ > **Pause work apps** | Work icons have a briefcase; paused ones are grey and offer to turn work apps on; nothing is lost after a restart |
| S13 | With private space: open the drawer > **Private**, then **Lock** and **Unlock private space** (with a screen lock) | Only private apps on that tab, none on **Apps**; their menu has App info and Uninstall only; the drawer reopens on **Apps** |
| S14 | Settings > **Notification dots**, grant access, get a notification; then dismiss it | A dot on the icon (and its folder), gone after dismissing. With **Show notification count** ticked, the number instead |
| S14b | With a dot on Messages, hold its icon > **Clear notifications**. Also hold an app without a dot | The dot and Messages' notifications in the tray go; other apps keep theirs. The app without a dot does not offer it |
| S14c | Get two texts in Google Messages, open it, read neither, go Home; then read one conversation and go Home | The count stays while they are unread and drops by what you read |
| S15 | Settings > **Themed icons**, then switch dark mode | Icons with a monochrome layer follow wallpaper colours in light and dark |
| S16 | Hold a widget that has a setup screen > **Widget settings** | Its setup opens again; the widget stays where it was |
| S17 | Settings > **Private space** (Android 16) | Android's private space setup opens, or its settings once set up |
| S18 | Hold an icon > **Remove**; do the same to a widget | "Removed ..." with **UNDO** for 7 s; UNDO puts it back where it was (the widget keeps its settings) |
| S20 | Drawer > hold an app > **Hide** | The app leaves the drawer with **UNDO**; search still finds it; Settings > **Hidden apps** lists it, **Show** brings it back; a layout backup keeps it hidden |
| S21 | Pull-down search: type `80+20%`, `stetings`; hold a result > **Add to Home** | `= 96`; Settings is found; the icon lands on the current page |
| S22 | Search `c`, open the app that is not first; search `c` again | That app is first now |
| S23 | Hold a pinned shortcut icon > **Rename** | Your name shows and stays, even if the app updates the shortcut's own name |
| S24 | An archived app (Play Store archiving) in the drawer | A small download badge; tapping it restores the app |
| S25 | Fresh install, or Settings > Welcome tour | Three steps (Next, Next, Start); Skip and Back leave it; it does not return on relaunch; the set-up step opens notification access; when Shelf is not the home app its main button is Set as home app (Not now skips) |
| S26 | Lock layout on, then hold a home icon and a widget | Nothing lifts; a toast says the layout is locked; Unlock layout restores the menu |
| S27 | A drawer with 12 or more entries: slide along the A-Z strip | The list jumps to each letter and the drawer stays open; hidden while searching |
| S19 | Settings > **Back up layout** (a dated file appears in Documents/Shelf), change the home screen, then **Restore layout** with that file | The icons are back where they were, with **UNDO**; a widget in the file is not restored |

### A. Start-up and system
| # | Step | Expected |
|---|---|---|
| A1 | Install the APK, tap the app icon | Home screen appears; no "keeps stopping"; no red crash screen |
| A2 | Set as Home app, press Home | Launcher shows over the wallpaper; status/nav bars readable; no content under the gesture bar |
| A3 | Rotate / change font size or dark mode, then return | Launcher survives and keeps its layout |
| A4 | Force-stop and reopen | Layout identical to before |

### B. Home screen
| # | Step | Expected |
|---|---|---|
| B1 | Tap an app icon | App opens |
| B2 | Swipe left/right on the home screen | Pages scroll and snap; dots follow |
| B3 | Press-and-hold an icon ~0.25 s and drag it to an empty cell | Icon lifts with a buzz, dark bar at the top, icon follows the finger; drops into that cell |
| B4 | Drag an icon to the left/right screen edge and hold | Page flips; past the last page a new page appears and accepts the drop |
| B5 | Drag an icon into the dock / drag one out of the dock | Moves both ways |
| B6 | Press-and-hold an icon and release without moving | A frosted-glass menu appears **next to that icon** (below it, or above if there is no room): Remove / App info / Uninstall. Tapping outside closes it |
| B6b | Hold Chrome / Gmail / Camera (any app that publishes shortcuts), release without moving | The menu starts with the app's own shortcuts (e.g. "New incognito tab", "Compose") with their icons, a thin divider, then Remove / App info / Uninstall |
| B6f | Shelf **not** the default home: hold any app | First row "Turn on app shortcuts…" (then a divider). Tapping it shows Android's "Set as default home app" prompt; accept it. Re-open the menu: the app's shortcuts are listed |
| B6g | Default home, but an app's shortcut lookup fails | First row "Shortcuts unavailable (tap for details)"; tapping shows the error text |
| B6c | Tap one of those shortcuts | That shortcut opens directly (e.g. an incognito tab); the drawer/folder closes |
| B6d | Same in the drawer (D5) and inside a folder | Shortcuts appear there too. Apps without shortcuts just show the normal items |
| B7 | In that menu tap **Remove** | Shortcut disappears; the app is **not** uninstalled and is still in the drawer |
| B7b | Tap **App info** / **Uninstall** | System app-info page / uninstall dialog for that app; icon stays if cancelled |
| B7c | Press-and-hold, then start dragging | The menu disappears as soon as the finger moves; drag works as in B3 |
| B7d | Press-and-hold a folder | Menu: Rename / Remove folder |

### C. Folders
| # | Step | Expected |
|---|---|---|
| C1 | Drag app A onto the **middle** of app B | B grows slightly; on release a folder holding A and B appears and opens |
| C2 | Drag app A onto the **edge** of app B | No folder; A lands in the nearest free cell |
| C3 | Tap the folder name, type a new name, Done | Name saved; shows under the folder icon; survives force-stop |
| C4 | Drag a third app onto the folder icon | Added; folder icon shows up to 4 previews |
| C5 | Open a folder, drag an app within the card | Order changes |
| C6 | Open a folder, drag an app out of the card onto the home screen | Card closes, app lands where released |
| C7 | Remove apps until one is left | Folder turns back into the single app in the same cell |
| C8 | Drag a folder onto an app | No nesting; folder moves to the nearest free cell |
| C9 | Tap outside an open folder / press Back | Card closes |

### D. App drawer
| # | Step | Expected |
|---|---|---|
| D1 | Swipe up on the home screen and on the dock | Drawer slides up, apps alphabetical |
| D2 | Type in the search box | List filters; keyboard action launches the first result |
| D3 | Pull down from the top of the list / swipe up once the list is at its end / press Back | Drawer closes; a swipe that only scrolls the list does not close it, nor does a second flick made right as it reaches the end |
| D4 | Tap an app | App opens, drawer closes |
| D5 | Press-and-hold an app **without moving** | Glass menu next to the app: Add to Home screen / App info / Uninstall. **Nothing is placed on the home screen by itself** |
| D6 | Choose Add to Home screen | Icon appears on the current page in the first free cell |
| D7 | Press-and-hold an app and **drag** it | Drawer slides away, icon follows, drops where released (and makes a folder over the middle of another icon) |
| D8 | Scroll the list with a normal swipe | Scrolls; no accidental lift |
| D9 | Press-and-hold app A, drag onto the **middle** of app B (both in the drawer) | The drawer stays open; B grows; on release a **drawer folder** with A and B appears (first in the list) and opens. **Nothing lands on the home screen** |
| D10 | Drag another app onto that drawer folder | Added to the folder; it disappears from the main list |
| D11 | Tap a drawer folder; tap an app inside | Folder opens; app launches |
| D12 | Press-and-hold a drawer folder | Menu: Rename / Remove folder (apps return to the list) |
| D13 | Drag an app out of an open drawer folder and release over the drawer | App returns to the main list; a folder left with one app dissolves |
| D13b | Open drawer folder A, drag an app out and drop it on the **middle** of drawer folder B (it grows) | App moves from A to B (A closes; if A had 1 app left it stays with that app). Not just "taken out" |
| D13c | Same on the home screen: drag an app out of a home folder onto another home folder | It joins that folder; a one-app source folder turns back into the app |
| D14 | Press-and-hold an app in a drawer folder, release without moving | Menu: Add to Home screen / Remove from folder / App info / Uninstall |
| D15a | Press-and-hold a drawer app and start dragging | A blue pill "Hold here to place on Home screen" appears at the bottom. Hover on it ~0.3 s: drawer closes and the drag continues over the home screen. Releasing on the pill adds the app to the first free home cell |
| D15b | After releasing a press-and-hold (no movement) on a drawer app | The icon is **not** left dark or stuck; the glass menu stays until you tap outside |
| D16 | Drag near the top/bottom of a long drawer list | List scrolls while you keep moving |
| D17 | Force-stop and reopen | Drawer folders and their names are still there |
| D18 | Menu look (B6/D5) | Frosted panel with **no dark rim or inner black border** |

### D+. Organize mode (bulk folders)
| # | Step | Expected |
|---|---|---|
| O1 | Drawer ⋮ -> **Organize apps** | ⋮ becomes **Done**; chips row (N left, A-Z, Color, Newest, Range, Select all); the **folder tray is at the top** under the chips with your folders and **+ New**; below it a compact grid (52dp icons) of apps **not in a folder** |
| O2 | Tap three apps | Each gets a blue ring and check badge and a light tick; a strip **at the bottom** shows their icons and "3 selected ✕". The grid and tray do not move when the strip appears |
| O3 | Tap a folder in the tray | The 3 apps leave the list, "N left" drops by 3, snackbar "3 apps → Name · UNDO" |
| O4 | Tap **UNDO** within 7 s | Everything is back exactly as before |
| O5 | Tick two apps, tap **+ New**, type a name, Create | A named folder appears in the tray and (after Done) first in the normal drawer |
| O6 | **+ New** with nothing ticked | Toast "Select some apps first" |
| O7 | Tick an app, scroll, tick another, search a word, clear it | All ticks survive scrolling and searching |
| O9 | Search "bank" then **Select all** | Only the matching apps are ticked; the chip now says **Clear** |
| O10 | Tap **Color** | Similar-coloured icons sit together (blues, greens...), greys last. **Newest** puts the latest installs first. The choice is remembered after closing the drawer |
| O12 | Tap a folder in the tray with nothing ticked | The folder opens |
| O13 | Press Back while organizing | Leaves Organize mode, drawer stays open. Back again closes the drawer |
| O14 | In Organize mode press and hold an app | Nothing lifts, no menu (taps only) |
| O15 | Organize ~20 apps into 3 folders | Takes under 2 minutes, roughly one tap per app plus one per folder |

### G. Folder card position, folder order, settings
| # | Step | Expected |
|---|---|---|
| G1 | Tap a home-screen folder (top, middle and bottom rows) | The card grows **out of the folder** and sits next to it (below it, or above if there is no room); it is not centred. Same for a folder in the dock |
| G2 | Tap a drawer folder / a tray folder in Organize mode | Card grows from that folder's position |
| G3 | Create a folder by dropping one app on another | The new card opens where you dropped |
| G5 | Hold a drawer folder, drag it onto another folder (it grows) and release | It takes that folder's place; others shift |
| G6 | Create a new drawer folder | It is added at the end |
| S1 | Drawer: top-right shows a quiet **⋮** (no big Organize button). Tap it | Glass menu: **Organize apps**, **Grid & icon size** |
| S2 | Choose Organize apps | Organize mode starts; the ⋮ is replaced by **Done** until you leave |
| S3 | Long-press empty home space | Menu includes **Grid & icon size** |
| S4 | Grid & icon size: sliders Home columns 3-6, Home rows 4-8, Drawer columns 3-7, Icon size 70-125%. **Apply** | Home grid, dock height, drawer columns and icon size all change at once; nothing is lost: icons outside a smaller grid move to the nearest free cell (new pages are added if needed); widgets shrink to fit |
| S5 | **Defaults** | Back to 5x6, drawer 5, 100% |
| S6 | Force-stop and reopen | Settings are kept |
| S7 | 6 columns with 125% icons | Icons shrink to fit their cell rather than overlap |

### Q. Per-folder order (A-Z / Manual)
| # | Step | Expected |
|---|---|---|
| Q1 | Open any folder (home, dock or drawer) | The header shows the name centred and a small pill on the right: **Manual** (dim) or **A–Z** (highlighted) |
| Q2 | Tap the pill while it says Manual | Folder sorts A–Z immediately, pill turns blue, toast "Sorted A–Z" |
| Q3 | Add an app to an A–Z folder (drag or Organize) | It lands in alphabetical position by itself |
| Q4 | Tap the pill while it says A–Z | Switches to Manual; current order is kept; toast "Manual order – drag to rearrange" |
| Q5 | In a Manual folder drag an app to another slot | Order changes and stays after restart |
| Q6 | In an **A–Z** folder drag an app to another slot | Folder switches to Manual (toast "Folder switched to manual order") and the drag takes effect |
| Q7 | Two folders, one A–Z and one Manual | Each keeps its own mode; both survive force-stop |

### P. Home pages
| # | Step | Expected |
|---|---|---|
| P3 | Tap a dot | Jumps to that page |
| P4 | Long-press empty space | Glass menu next to your finger: Add page, Move page left/right (only when possible), Remove this page (when more than one page), then Widgets, Grid & icon size, Wallpaper & style, All apps, Default home app settings |
| P5 | Add page from the menu | Same as P2 |
| P6 | Drag an icon to the new empty page and drop it | Icon lands there; page stays |
| P7 | Empty a page completely (drag its icons away) | The empty page is **kept** (no auto-delete) |
| P8 | Remove this page on an empty page | Page disappears, later pages shift left; on a page with icons you get "Move or remove this page's icons first" |
| P9 | Remove this page with only one page | "You need at least one page" |
| P11 | Drag an icon to the right edge on the last page and hold | Still creates a new page on the fly; if you drop elsewhere it disappears again |
| P12 | Shrink the grid in Grid & icon size with several pages | Pages stay; icons that no longer fit move to free cells (extra pages added if needed) |

### E. Widgets
| # | Step | Expected |
|---|---|---|
| E1 | Long-press empty home space → Widgets | Picker sheet: one section per app (A-Z, "N widgets"); tapping a header shows cards with the widget's real preview, name, "Resizable" tag, size chips (up to 4, default selected) and description; a chip picks the size it is added at; search narrows to matching apps and widgets; Back, Home or a swipe down on the title closes it |
| E2 | Hold a card in the picker and drag it over the home screen (first time) | Picker slides away; an outline of the selected size follows the finger (red over taken cells, page flips at the edge). On free cells: Android asks to allow Shelf to show it; after Allow the widget appears exactly there, at the selected size |
| E3 | Pick a widget with a setup screen | Setup screen opens; after finishing, widget appears; Back from setup adds nothing |
| E4 | Let a picked widget go on taken cells | "No room there"; the picker comes back as it was (search text, open sections). Tap a card instead: the outline waits over the first free spot (next page if this one is full); the next tap drops it there, Back returns to the picker. TalkBack: the card's "Add to first free spot" action adds it without dragging |
| E5 | Swipe pages with a widget on screen | Pages still scroll; widget stays live |
| E6 | Long-press a widget → glass menu → Resize, drag a handle | A frame with a handle on each edge; dragging moves that edge in whole cells within the widget's limits and the grid; over taken cells the frame is red and springs back when let go; a tap elsewhere or Back keeps the size and the widget re-lays out. A widget with one size says "This widget has one size" |
| E7 | Long-press a widget → glass menu → Remove widget | Widget gone; its cells free |
| E8 | Drop an app onto a widget | Never merges or overlaps; lands in a free cell |
| E9 | Uninstall an app that owns a widget | Widget disappears |
| E10 | Force-stop and reopen | Widgets are back, with live content |

### F. Housekeeping
| # | Step | Expected |
|---|---|---|
| F1 | Uninstall an app that is on the home screen / in a folder | Shortcut removed; folder fixes itself |
| F2 | Install an app | Appears in the drawer immediately |
| F3 | Home button inside a folder / drawer / page 3 | Closes folder and drawer, returns to page 1 |
| F4 | Back button with nothing open | Stays on the launcher |
| F5 | Long-press empty space → Wallpaper & style / Default home app settings | The system screens open |

Known limits (not defects): no settings screen.

## Definition of done

A change is done only when all of these hold, and the hand-off says what was and was not checked:

1. `./gradlew assembleDebug lintDebug testDebugUnitTest` passes (CI does this on every push).
2. Any new placement, ordering or persistence rule has a check in `StoreChecks`.
3. The relevant checklist sections above were run on an emulator and on a real phone, with `AndroidRuntime` empty. If that was not possible, say so in plain words and list the steps that are unverified.
4. A crash reaches the on-screen crash report, never the system "keeps stopping" dialog.
5. README, this checklist and CHANGELOG describe what the build actually does.
