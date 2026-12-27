# Work profile, private space, dots and themed icons

## Driving it with control-shelf

- **Work profile.** `adb shell pm create-user --profileOf 0 --managed work`, note the id, then `adb shell am start-user -w ID`. Give it a minute: packages keep arriving. The drawer shows second copies with a briefcase. Drawer ⋮ (`--desc "More options"`) has **Pause work apps** / **Turn on work apps**. Work widgets are withheld without a work policy that allows them.
- **Private space.** `adb shell pm create-user --profileOf 0 --user-type android.os.usertype.profile.PRIVATE private`, then `am start-user -w ID`. The drawer gets **Apps** and **Private** tabs; **Lock** is on the Private tab, and **Unlock private space** takes its apps' place while locked. Settings > **Private space** opens Android's setup; with no screen lock the emulator shows "Set a screen lock" first.
- **Clean up.** `adb shell pm remove-user ID`. Its icons leave the home screen at once.
- **Dots.** `adb shell cmd notification allow_listener dev.malay.shelf/dev.malay.shelf.DotService`, then make an app on the home screen post a notification. Save `control-shelf shot dots`. `adb emu sms send 5551234 hi` makes the dock's Messages post one; a second sender makes two. Tick **Show notification count** in Settings and save `control-shelf shot count`. `control-shelf longpress --desc Messages`, `control-shelf tap --text "Clear notifications"`: the count goes, and so do its lines in `adb shell cmd notification list`.
- **Themed icons.** `control-shelf longpress --empty`, `control-shelf tap --text Settings`, `control-shelf tap --text "Themed icons"`, `control-shelf tap --text Cancel` (it applies at once). Save shots in light and dark.
- End with `control-shelf crashes`.
