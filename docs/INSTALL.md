# Installing Shelf

Shelf is not on an app store yet, so you install the APK yourself. Recent Android versions put several gates in front of that, and a few of Shelf's features sit behind more of them. This page lists each one in the order you meet it.

## 1. Download and check

1. Get `shelf-X.Y.Z.apk` and `SHA256SUMS` from the [latest release](https://github.com/malaykurwa/shelf/releases/latest).
2. Optional: check the file. In the download folder, `shasum -a 256 -c SHA256SUMS --ignore-missing` should print `OK` for the APK.

## 2. Let your browser or Files app install apps

Android lets an app install other apps only if you allow it, one app at a time.

1. Open the APK. Android says your phone is not allowed to install unknown apps from this source (the browser or Files app you opened it from).
2. Tap **Settings** in that message and turn on **Allow from this source**. The same switch lives in Settings > Apps > Special app access > Install unknown apps.
3. Go back and tap **Install**.

You can turn the switch off again afterwards.

## 3. Play Protect scans during installation

Google Play Protect checks apps that did not come from Play while they install. What you see depends on your Android and Play services versions:

- **"Scan app?" or "Send app for scanning?"**: Play Protect offers to upload the APK to Google to check it. Choose **Scan app** to let it, or **Install without scanning** to skip. The upload leaves your phone, so skip it if you would rather not send the file. Shelf is the same open source build you can compare against the checksum in step 1.
- **A wait on "Scanning app"**: the install pauses until the scan finishes, often several seconds, and can look stuck. Let it finish, or cancel and choose **Install without scanning**.
- **"App blocked to protect your device" or "Unknown developer"**: Play Protect does not recognise the signing key. Tap **More details** > **Install anyway**. A later scan can still show a warning on the installed app. Tap **Keep app**, not **Uninstall**.

To stop the scans for good, turn off Settings > Security & privacy > Google Play Protect > **Scan apps with Play Protect**. That weakens protection for every app, so turn it back on after installing.

## 4. Make Shelf your home app

Open Shelf and tap **Set as home app** in the welcome tour, or go to Settings > Apps > Default apps > Home app. Until you do:

- Pressing Home does not open Shelf.
- App shortcuts in the long-press menu are unavailable, because Android only gives them to the default home app. The first row of the menu says "Turn on app shortcuts…" and takes you to the prompt.

## 5. Permissions you grant by hand

Most of Shelf's permissions are granted at install and never prompt you (see the table in the [README](../README.md#privacy-and-permissions)). Two need you.

### Notification dots: restricted settings

Notification access is a "restricted setting" on Android 13 and newer for apps installed from a file. The **Allow** switch is greyed out and a dialog says the setting is restricted for your protection. This is the one most people get stuck on.

1. Try the switch once (Shelf Settings > Notification dots > **Allow**, then tap Shelf in the list). Android shows the restricted dialog. This step matters: the menu in step 2 does not appear until you have tried.
2. Open Settings > Apps > Shelf (App info). Tap the **⋮** menu at the top right and choose **Allow restricted settings**. Confirm with your screen lock.
3. Go back to Notification access and turn Shelf on.

Apps installed through a store, or by an installer that installs in a session, are usually not restricted, so you may not see any of this. If you do not see **⋮** in App info, you have not tried the switch yet (step 1), or your phone does not restrict the setting.

Shelf stores only a count per app, never the title or text. Dots and counts are off until you do this.

### Contacts search

Turn on Settings > Search contacts and allow the permission prompt. If you tapped Don't allow twice, Android stops asking: open Settings > Apps > Shelf > Permissions > Contacts and allow it there.

### Permissions Android never prompts for

`ACCESS_HIDDEN_PROFILES` (private space) and `EXPAND_STATUS_BAR` (the second swipe down) are not shown as a prompt and cannot be switched in Settings. They are granted when Shelf is installed. If private space does not appear in the drawer, check that Shelf is the default home app and that you are on Android 15 or newer.

## 6. Updating

Every update must be signed with the same key, so install new releases over the old one. If Android refuses with "App not installed" or a conflict with an existing package, the installed copy was signed differently (for example a debug build). Uninstalling fixes that but **erases your layout**: use Settings > Backup > **Back up layout** first, and **Restore layout** afterwards.

## Controls that can block sideloading

- **Advanced Protection** (Android 16): the account-level mode blocks installing apps from outside stores. Turn it off for the install, or install through a store.
- **Work profile or managed device**: an administrator can disable unknown sources. Ask them, or install in your personal profile.
- **Developer verification**: Google has announced that newer Android versions will require the developer of a sideloaded app to be verified, with an advanced flow for people who still want to install unverified apps. Whether and when your phone shows it depends on your region and Android version. The steps above may gain an extra confirmation; follow the prompts.

## Gotchas for developers

- **JDK 21**: Gradle must run on JDK 21. `control-shelf` sets `JAVA_HOME` for you. `tools/release.sh` does not, so run it with `JAVA_HOME=/opt/homebrew/opt/openjdk@21` or Gradle fails on a newer JDK.
- **Clean tree**: `tools/release.sh` refuses to run with any uncommitted or untracked file.
- **Debug over release**: the signatures differ, so never install a debug build over your own release install (see step 6).
- **Emulator notification dots**: grant the listener from adb instead of the settings screen: `adb shell cmd notification allow_listener dev.malay.shelf/dev.malay.shelf.DotService`. The restricted-settings gate does not apply to debug installs from Gradle.
- **UI tests uninstall Shelf** when they end. Run `control-shelf launch --no-build` afterwards.
- **Private space on an emulator** needs a screen lock first, or Android shows "Set a screen lock".
- **Adding a permission** needs the manifest, the README table and the AGENTS.md list to change together, and a CHANGELOG line saying Android does not prompt for it when that is so.
