#!/usr/bin/env bash
# Build, install and launch Shelf as the home app on an emulator, then stream crashes.
# Boots the AVD (default: shelf-api36, override with AVD=...) if no device is attached.
set -euo pipefail
cd "$(dirname "$0")/.."
SDK=${ANDROID_HOME:-$HOME/Library/Android/sdk}
AVD=${AVD:-shelf-api36}

if [ -z "$(adb devices | sed 1d | rg -w device || true)" ]; then
  "$SDK/emulator/emulator" -avd "$AVD" -no-snapshot-save -no-audio -no-boot-anim >/dev/null 2>&1 &
  adb wait-for-device
  until [ "$(adb shell getprop sys.boot_completed | tr -d '\r')" = 1 ]; do sleep 2; done
fi

# The emulator treats mouse clicks as a stylus, so Gboard shows a handwriting pad. Use the keyboard.
adb shell settings put secure stylus_handwriting_enabled 0

./gradlew --console=plain -q installDebug
adb shell cmd package set-home-activity dev.malay.shelf/.LauncherActivity >/dev/null
adb logcat -c
adb shell input keyevent KEYCODE_HOME
echo "Shelf is the home app. Crashes print below (Ctrl-C to stop)."
exec adb logcat -s AndroidRuntime:E
