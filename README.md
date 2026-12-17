# Shelf

A minimal Android launcher built around folders. Sort your apps in bulk instead of dragging them one at a time, keep the home screen for the few you use daily, and let search do the rest.

<p>
  <img src="docs/screenshots/home.png" width="23%" alt="Home screen with a folder and a dock">
  <img src="docs/screenshots/folder.png" width="23%" alt="An open folder">
  <img src="docs/screenshots/drawer.png" width="23%" alt="App drawer with the A–Z strip">
  <img src="docs/screenshots/search.png" width="23%" alt="Pull-down search">
</p>

No network access, no analytics, no ads. Free software under the GPL v3.

## Install

Download the APK from the [latest release](https://github.com/malaykurwa/shelf/releases/latest) and open it. `SHA256SUMS` is on the same page. Then set Shelf as your home app: Settings > Apps > Default apps > Home app. Shelf needs Android 13 or newer and has only been tried on Pixel phones. Android blocks a few steps for apps installed from a file (unknown sources, notification access); [docs/INSTALL.md](docs/INSTALL.md) walks through each.

## What it does

**Home screen**
- Any number of pages, a dock, folders and widgets.
- Pick widgets from a sheet grouped by app, with live previews. Drag to move, pull the edge handles to resize.
- Lock layout stops icons and widgets from being moved by accident.
- Removing something shows Undo. Back up and restore your layout from Settings.

**App drawer**
- Your own order, with folders inside the drawer, or A–Z.
- Organize mode: tick several apps, then tap a folder to move them all in.
- A–Z strip once the list gets long, and a search bar at the top or bottom.
- Hide apps you never open.
- Work apps sit in the same list and can be paused. Private space gets its own tab.

**Search**
- Swipe down on the home screen. It finds apps, app shortcuts, settings and, if you turn it on, contacts. It also does sums and percentages.
- It forgives typos and learns what you open for what you type.
- Hold a result to add it to the home screen. Swipe down again for notifications.

**Everything else**
- Long-press an app for its info, shortcuts and Uninstall. Drag a shortcut out as its own icon.
- "Add to Home screen" requests from browsers and other apps work.
- Notification dots or counts, and themed icons (both off until you turn them on).
- Light and dark follow Android, with accents from your wallpaper.
- A short welcome tour on first run, and a one-page What's new after each update.

<p>
  <img src="docs/screenshots/settings.png" width="23%" alt="Settings">
</p>

## Privacy and permissions

Nothing leaves your phone. The only background piece is the notification dot listener, and only if you grant it.

| Permission | Why |
|---|---|
| `QUERY_ALL_PACKAGES` | List your installed apps |
| `REQUEST_DELETE_PACKAGES` | The Uninstall button |
| `EXPAND_STATUS_BAR` | The second swipe down for notifications |
| `ACCESS_HIDDEN_PROFILES` | Private space |
| `READ_CONTACTS` | Contacts search, asked for only when you turn it on |

## Build

Gradle needs JDK 21.

```
./gradlew assembleDebug                      # app/build/outputs/apk/debug/app-debug.apk
./gradlew lintDebug testDebugUnitTest
```

To try it on an emulator, run `.claude/skills/verify-shelf/scripts/control-shelf launch`. `control-shelf check` runs every check. [AGENTS.md](AGENTS.md) explains the rest, including how to cut a release.

## Docs

- [CHANGELOG.md](CHANGELOG.md): what changed in each release
- [docs/INSTALL.md](docs/INSTALL.md): installing, permissions to grant by hand and what blocks sideloading
- [docs/WORKLOG.md](docs/WORKLOG.md): product principles and past decisions
- [docs/MAP.md](docs/MAP.md): what each class does and what depends on it
- [docs/TESTING.md](docs/TESTING.md): the manual test checklist

## License

[GNU General Public License v3.0](LICENSE).
