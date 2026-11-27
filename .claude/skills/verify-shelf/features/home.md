# Home screen and dock

The home screen shows pages of apps and folders over the wallpaper, with a dock at the bottom. A tap opens an app. A long press opens a frosted menu.

## Sub-features

- `home-launch`: tapping an app opens it.
- `home-app-menu`: a long press on an app shows **App info**, **Remove** and **Uninstall**.
- `home-space-menu`: a long press on empty space shows **Add page**, **Widgets** and **Settings**.
- `home-button`: Home returns to Shelf from another app.

## How to get to it (user POV)

- Press Home.
- Long-press an icon, or long-press empty space on the home screen.

## Driving it with control-shelf

Preconditions: `control-shelf launch` printed `ready:`.

- **Launch an app.** Run `control-shelf tap --desc Chrome`. Then run `control-shelf doctor`. Chrome is in front, so `ui` no longer lists `More options`. Run `control-shelf home` and `control-shelf expect --desc Phone`.
- **App menu.** Run `control-shelf longpress --desc Phone`, then `control-shelf expect --desc "App info"`. Save `control-shelf shot home-app-menu`. Run `control-shelf back`.
- **Empty-space menu.** Run `control-shelf longpress --empty`, then `control-shelf expect --text "Add page"` and `control-shelf expect --text Settings`. Run `control-shelf back`.

## Gotchas

- `longpress --empty` holds the middle of the screen. If a widget or icon sits there, the app menu opens instead. Read `ui` first.
- The menu closes as soon as the finger moves. A `drag` never opens it.
