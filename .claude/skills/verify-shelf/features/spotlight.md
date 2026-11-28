# Pull-down search

Swiping down on the home screen opens a frosted search panel over the blurred home screen: a field, scope pills (**All**, **Apps**, **Contacts** when turned on, **Shortcuts**, **Settings**, **Files**) and ranked results. Arithmetic shows `= <result>` first, and the last row searches the web. With no query, the panel shows **Recent** (the last 8 things opened from it). Enter opens the top row. A gear button opens Android **Settings**, and a second swipe down opens the notification shade, which holds the quick toggles.

## Sub-features

- `spotlight-open`: swipe down opens the panel with the keyboard up.
- `spotlight-search`: typing ranks matches across apps, shortcuts and settings.
- `spotlight-scope`: a pill limits results to one source.
- `spotlight-calc`: `12*7+3` shows `= 87`; Enter copies 87 and closes the panel.
- `spotlight-recent`: an item opened from search heads **Recent** next time.
- `spotlight-files`: the **Files** pill asks for media access, then finds photos, videos and music by name.
- `spotlight-contacts`: with **Search contacts** on, a **Contacts** pill appears and people match by name or number.
- `spotlight-settings-button`: the gear next to the field opens Android Settings.
- `spotlight-shade`: a swipe down on the open panel closes it and pulls down the notification shade.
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
- **Files.** Run `control-shelf pulldown` and `control-shelf tap --text Files`, then `control-shelf expect --text "Allow Shelf to find photos, videos and music"`. To search, grant access with `adb shell pm grant dev.malay.shelf android.permission.READ_MEDIA_IMAGES`, push a picture (`adb push some.png /sdcard/Pictures/shelf-beach.png`, then `adb shell content call --method scan_volume --uri content://media --arg external_primary`), and expect `--text shelf-beach.png` after typing `beach`.
- **Contacts.** Run `control-shelf longpress --empty`, `control-shelf tap --text Settings` and `control-shelf tap --text "Search contacts"`, then `control-shelf tap --text Allow` in the system prompt (or grant it with `adb shell pm grant dev.malay.shelf android.permission.READ_CONTACTS`). Run `control-shelf tap --text Cancel`, then `control-shelf pulldown` and `control-shelf expect --text Contacts`. Type part of a contact's name or 3+ digits of the number and expect the name.
- **Dark.** Run `control-shelf night yes`, `control-shelf pulldown`, and save `control-shelf shot spotlight-dark`. Run `control-shelf back` twice and `control-shelf night no`.
- **Close.** After `control-shelf pulldown`, run `control-shelf back` twice and `control-shelf expect --gone --text Apps`. Then `control-shelf drawer` must still open the drawer.
- End with `control-shelf crashes`.

## Gotchas

- The emulator has no contacts. Add one with the Contacts app, or with `adb shell content insert --uri content://com.android.contacts/raw_contacts --bind account_type:n: --bind account_name:n:`, then two `content insert --uri content://com.android.contacts/data` calls binding `raw_contact_id:i:<id>` with `mimetype:s:vnd.android.cursor.item/name` and `data1:s:<name>`, and with `mimetype:s:vnd.android.cursor.item/phone_v2` and `data1:s:<number>`.
- Revoking a permission with `pm revoke` kills Shelf. Run `control-shelf home` afterwards.
- `adb shell input swipe` over the keyboard types by gesture. Hide the keyboard with `control-shelf back` before you swipe up on the panel.
- Shortcuts appear only while Shelf is the default home. `launch` makes it so.
- Text colour cannot be read from `ui`. Check both modes in the PNGs.
