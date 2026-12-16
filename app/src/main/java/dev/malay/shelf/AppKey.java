package dev.malay.shelf;

import android.content.ComponentName;
import android.content.Context;
import android.os.Process;
import android.os.UserHandle;
import android.os.UserManager;

/**
 * Which app: its launcher activity and the profile it lives in. {@code user} is the profile's serial
 * number, or 0 for the profile Shelf itself runs in, so layouts saved before profiles load unchanged.
 */
final class AppKey {
    final ComponentName cn;
    final long user;

    AppKey(ComponentName cn, long user) {
        this.cn = cn;
        this.user = user;
    }

    /** The saved form: "pkg/cls", plus "#serial" in another profile. */
    String flat() { return cn.flattenToString() + suffix(user); }

    /** A package in a profile: the unit that is installed, removed, pinned for and notified about. */
    static String pkg(String pkg, long user) { return pkg + suffix(user); }

    private static String suffix(long user) { return user == 0 ? "" : "#" + user; }

    @Override public boolean equals(Object o) {
        return o instanceof AppKey && ((AppKey) o).user == user && ((AppKey) o).cn.equals(cn);
    }

    @Override public int hashCode() { return cn.hashCode() * 31 + Long.hashCode(user); }

    @Override public String toString() { return flat(); }

    /** The number saved for a profile: 0 for Shelf's own. */
    static long serial(Context c, UserHandle u) {
        return u.equals(Process.myUserHandle()) ? 0 : c.getSystemService(UserManager.class).getSerialNumberForUser(u);
    }

    /** The package in a {@link #pkg} key. */
    static String pkgOf(String key) {
        int at = key.indexOf('#');
        return at < 0 ? key : key.substring(0, at);
    }

    /** The profile in a {@link #pkg} key. */
    static long userOf(String key) {
        int at = key.indexOf('#');
        return at < 0 ? 0 : Long.parseLong(key.substring(at + 1));
    }

}
