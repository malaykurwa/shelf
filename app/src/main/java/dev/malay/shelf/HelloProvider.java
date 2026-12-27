package dev.malay.shelf;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.net.Uri;

/**
 * Lets an app that reports unread counts see that Shelf is there. Since Android 11 an app cannot find
 * a home screen it does not name in its manifest, so it decides counts are not supported and never
 * sends one. Being granted a URI of another app is one of the documented ways to see that app
 * (developer.android.com/training/package-visibility/automatic). The URI leads to nothing.
 */
public final class HelloProvider extends ContentProvider {
    private static final Uri HELLO = Uri.parse("content://dev.malay.shelf.hello/");

    /** Greet the app if it reports counts. Lasts until the phone restarts, so say it again then. */
    static void greet(Context c, PackageInfo p) {
        if (!reportsCounts(p) || p.packageName.equals(c.getPackageName())) return;
        try {
            c.grantUriPermission(p.packageName, HELLO, Intent.FLAG_GRANT_READ_URI_PERMISSION);
        } catch (RuntimeException e) {
            U.warn(e);
        }
    }

    /** Every installed app. Slow: not for the main thread. */
    static void greetAll(Context c) {
        for (PackageInfo p : c.getPackageManager().getInstalledPackages(PackageManager.GET_PERMISSIONS)) greet(c, p);
    }

    /** Apps that set a count ask for the badge permissions of the phone makers' home screens. */
    static boolean reportsCounts(PackageInfo p) {
        if (p.requestedPermissions == null) return false;
        for (String s : p.requestedPermissions) if (s.contains("BADGE") || s.contains(".badge.")) return true;
        return false;
    }

    @Override public boolean onCreate() { return true; }
    @Override public Cursor query(Uri u, String[] p, String s, String[] a, String o) { return null; }
    @Override public String getType(Uri u) { return null; }
    @Override public Uri insert(Uri u, ContentValues v) { return null; }
    @Override public int delete(Uri u, String s, String[] a) { return 0; }
    @Override public int update(Uri u, ContentValues v, String s, String[] a) { return 0; }
}
