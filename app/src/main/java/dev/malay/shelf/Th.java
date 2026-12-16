package dev.malay.shelf;

import android.content.Context;
import android.content.res.Configuration;
import android.graphics.Color;

/** Colour tokens: every screen asks for "text", "glass tint"... and gets the light or dark value. */
final class Th {
    private Th() {}

    static boolean dark(Context c) {
        return (c.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK)
                == Configuration.UI_MODE_NIGHT_YES;
    }

    /** The wallpaper-derived accent (Android 12+), with a sensible fallback. */
    static int accent(Context c) {
        try {
            return c.getColor(dark(c) ? android.R.color.system_accent1_300 : android.R.color.system_accent1_600);
        } catch (Throwable t) {
            U.warn(t);
            return dark(c) ? Color.rgb(138, 180, 248) : Color.rgb(26, 115, 232);
        }
    }

    static int withAlpha(int color, int a) {
        return Color.argb(a, Color.red(color), Color.green(color), Color.blue(color));
    }

    static int text(Context c) { return dark(c) ? Color.WHITE : Color.rgb(28, 27, 31); }

    static int textDim(Context c) { return dark(c) ? Color.argb(150, 255, 255, 255) : Color.argb(172, 28, 27, 31); }

    /** Solid page behind full-screen text pages (Settings, the welcome tour). */
    static int page(Context c) { return dark(c) ? Color.rgb(18, 20, 24) : Color.rgb(236, 238, 245); }

    /** Label colour on an accent-filled button. */
    static int onAccent(Context c) { return dark(c) ? Color.rgb(18, 20, 24) : Color.WHITE; }

    /** Menus sit over text (search results), so their tint is close to opaque. */
    static int menuTint(Context c) { return dark(c) ? Color.rgb(30, 32, 40) : Color.rgb(250, 251, 255); }

    /** Full-screen drawer background. */
    static int surface(Context c) { return dark(c) ? Color.argb(236, 18, 20, 24) : Color.argb(240, 246, 247, 252); }

    /** Frosted glass: tint over a blurred snapshot, plus a faint milky layer on top. */
    static int glassTint(Context c) { return dark(c) ? Color.argb(176, 30, 32, 40) : Color.argb(186, 250, 251, 255); }

    static int frost(Context c) { return dark(c) ? Color.argb(26, 255, 255, 255) : Color.argb(44, 255, 255, 255); }

    static int stroke(Context c) { return dark(c) ? Color.argb(80, 255, 255, 255) : Color.argb(45, 0, 0, 0); }

    static int divider(Context c) { return dark(c) ? Color.argb(55, 255, 255, 255) : Color.argb(40, 0, 0, 0); }

    /** Subtle fill for pills, chips and fields. */
    static int fill(Context c) { return dark(c) ? Color.argb(40, 255, 255, 255) : Color.argb(24, 0, 0, 0); }

    /** Dims the blurred home screen behind the pull-down search. */
    /** Search's heavier frost: a milkier glass over a stronger blur than the long-press menu. */
    static int frostHeavy(Context c) { return dark(c) ? Color.argb(46, 255, 255, 255) : Color.argb(120, 255, 255, 255); }

    static int scrim(Context c) { return dark(c) ? Color.argb(110, 0, 0, 0) : Color.argb(50, 0, 0, 0); }

    static int card(Context c) { return dark(c) ? Color.argb(236, 38, 42, 48) : Color.argb(244, 250, 250, 254); }

    static int dock(Context c) { return dark(c) ? Color.argb(46, 255, 255, 255) : Color.argb(120, 255, 255, 255); }

    static int danger() { return Color.rgb(255, 107, 107); }

    static int dialog(Context c) {
        return dark(c) ? android.R.style.Theme_DeviceDefault_Dialog_Alert
                : android.R.style.Theme_DeviceDefault_Light_Dialog_Alert;
    }
}
