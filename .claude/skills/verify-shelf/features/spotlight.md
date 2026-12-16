# Pull-down search

Swiping down on the home screen opens a frosted search panel over the blurred home screen: a field, scope pills (**All**, **Apps**, **Contacts** when turned on, **Settings**) and ranked results, at most 5 rows by default (Settings > **Search results**, 3 to 10). Arithmetic shows `= <result>` first, and the last row searches the web. With no query, the panel shows **Recent** (the things opened from it last). Enter opens the top row. A gear button opens Android **Settings**; a **Notifications** button, or a second swipe down, opens the notification shade, which holds the quick toggles.

## Sub-features

- `spotlight-open`: swipe down opens the panel with the keyboard up.
- `spotlight-search`: typing ranks matches across apps and settings.
- `spotlight-scope`: a pill limits results to one source.
- `spotlight-calc`: `12*7+3` shows `= 87`; Enter copies 87 and closes the panel.
- `spotlight-percent`: `80+20%` shows `= 96`.
- `spotlight-typo`: `stetings` still finds Settings; `chorme` finds Chrome.
- `spotlight-hold`: holding an app or shortcut result offers **Add to Home**.
- `spotlight-learn`: the app opened for a typed word leads the next time.
- `spotlight-recent`: an item opened from search heads **Recent** next time.
- `spotlight-contacts`: with **Search contacts** on, a **Contacts** pill appears and people match by name or number.
- `spotlight-settings-button`: the gear next to the field opens Android Settings.
- `spotlight-shade`: a swipe down on the open panel closes it and pulls down the notification shade.
- `spotlight-limit`: a query that matches many apps shows at most the configured number of rows, the web row included.
- `spotlight-close`: Back (keyboard first), Home, a swipe up, or a tap outside the panel closes it.

## How to get to it (user POV)

- Swipe down anywhere on the home screen. Swipe down again for notifications and quick settings.
- Contacts: long-press empty home space > **Settings** > **Search contacts**, then allow access.

## Driving it with control-shelf

Preconditions: Shelf is home, light mode.

- **Open.** Run `control-shelf pulldown`, then `control-shelf expect --desc "Android settings"`. Save `control-shelf shot spotlight-empty`.
- **Settings button.** Run `control-shelf tap --desc "Android settings"`. Run `adb shell dumpsys window | grep mCurrentFocus`: it names `com.android.settings`. Run `control-shelf home`.
- **Shade.** Run `control-shelf pulldown`, then `adb shell input swipe 540 450 540 1300 150` (a swipe down on the panel, above the keyboard). `mCurrentFocus` names `NotificationShade`. Close it with `adb shell cmd statusbar collapse`.
- **Search.** Run `control-shelf type chro`, then `control-shelf expect --text Chrome`. Save `control-shelf shot spotlight-search`. Run `control-shelf back` twice.
- **Scope.** Run `control-shelf pulldown`, `control-shelf tap --text Settings`, `control-shelf type wifi`, then `control-shelf expect --text Wi-Fi`. Save `control-shelf shot spotlight-settings`. Run `control-shelf key ENTER`: Wi-Fi settings opens. Run `control-shelf home`.
- **Recent.** Run `control-shelf pulldown`, then `control-shelf expect --text Recent` and `control-shelf expect --text Wi-Fi`. Run `control-shelf back` twice.
- **Calculator.** Run `control-shelf pulldown`, `control-shelf type "12*7+3"`, `control-shelf expect --text "= 87"`, then `control-shelf key ENTER` and `control-shelf expect --gone --text "= 87"`.
- **Contacts.** Run `control-shelf longpress --empty`, `control-shelf tap --text Settings` and `control-shelf tap --text "Search contacts"`, then `control-shelf tap --text Allow` in the system prompt (or grant it with `adb shell pm grant dev.malay.shelf android.permission.READ_CONTACTS`). Run `control-shelf tap --text Cancel`, then `control-shelf pulldown` and `control-shelf expect --text Contacts`. Type part of a contact's name or 3+ digits of the number and expect the name.
- **Limit.** Run `control-shelf pulldown` and `control-shelf type a`. `control-shelf ui` lists at most 5 result rows (subtitles `App`, `Settings` or `Web`). Run `control-shelf back` twice.
- **Dark.** Run `control-shelf night yes`, `control-shelf pulldown`, and save `control-shelf shot spotlight-dark`. Run `control-shelf back` twice and `control-shelf night no`.
- **Percent and typo.** Run `control-shelf pulldown`, `control-shelf type "80+20%"` and `control-shelf expect --text "= 96"`. Clear the field and type `chorme`: `control-shelf expect --text Chrome`.
- **Hold.** Type `calendar`, hold the result row with `adb shell input swipe 603 488 603 488 1100`, then tap the home button of the menu (`Add to Home`, found in a screenshot: `ui` does not list it while the keyboard is up). The icon is on the home screen. Remove it again.
- **Learn.** Type `c`, open an app that is not first, reopen search, type `c`: it is first.
- **Close.** After `control-shelf pulldown`, run `control-shelf back` twice and `control-shelf expect --gone --text Apps`. Then `control-shelf drawer` must still open the drawer.
- End with `control-shelf crashes`.

## Gotchas

- The emulator has no contacts. Add one with the Contacts app, or with `adb shell content insert --uri content://com.android.contacts/raw_contacts --bind account_type:n: --bind account_name:n:`, then two `content insert --uri content://com.android.contacts/data` calls binding `raw_contact_id:i:<id>` with `mimetype:s:vnd.android.cursor.item/name` and `data1:s:<name>`, and with `mimetype:s:vnd.android.cursor.item/phone_v2` and `data1:s:<number>`.
- Revoking a permission with `pm revoke` kills Shelf. Run `control-shelf home` afterwards.
- `adb shell input swipe` over the keyboard types by gesture. Hide the keyboard with `control-shelf back` before you swipe up on the panel.
- Text colour cannot be read from `ui`. Check both modes in the PNGs.
