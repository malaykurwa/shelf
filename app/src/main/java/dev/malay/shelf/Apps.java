package dev.malay.shelf;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.LauncherActivityInfo;
import android.content.pm.LauncherApps;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Rect;
import android.graphics.drawable.Drawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Process;
import android.os.UserHandle;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;

/** Installed launchable apps, their labels and pre-rendered icons. */
final class Apps {
    static final class App {
        final ComponentName cn;
        final String label;
        final Bitmap icon;
        final long installed;
        /** ApplicationInfo.CATEGORY_*, used to name new folders. */
        final int category;

        App(ComponentName cn, String label, Bitmap icon, long installed, int category) {
            this.category = category;
            this.cn = cn;
            this.label = label;
            this.icon = icon;
            this.installed = installed;
        }
    }

    interface Listener {
        void onChanged();
        void onRemoved(String pkg);
    }

    final ArrayList<App> list = new ArrayList<>();
    private final HashMap<ComponentName, App> map = new HashMap<>();
    private final Context ctx;
    private final LauncherApps la;
    private final UserHandle user = Process.myUserHandle();
    private final int iconPx;
    private LauncherApps.Callback callback;

    Apps(Context c) {
        ctx = c;
        la = (LauncherApps) c.getSystemService(Context.LAUNCHER_APPS_SERVICE);
        iconPx = U.dp(c, 76); // big enough for the largest icon size setting
    }

    void reload() {
        ArrayList<App> n = new ArrayList<>();
        List<LauncherActivityInfo> infos = la.getActivityList(null, user);
        for (LauncherActivityInfo i : infos) {
            ComponentName cn = i.getComponentName();
            if (cn.getPackageName().equals(ctx.getPackageName())) continue; // hide ourselves
            Drawable d = i.getBadgedIcon(0);
            Bitmap b = Bitmap.createBitmap(iconPx, iconPx, Bitmap.Config.ARGB_8888);
            Canvas cv = new Canvas(b);
            d.setBounds(0, 0, iconPx, iconPx);
            d.draw(cv);
            long installed = 0;
            try {
                installed = ctx.getPackageManager().getPackageInfo(cn.getPackageName(), 0).firstInstallTime;
            } catch (Exception ignored) {
            }
            n.add(new App(cn, String.valueOf(i.getLabel()), b, installed, i.getApplicationInfo().category));
        }
        Collections.sort(n, new Comparator<App>() {
            @Override public int compare(App a, App b) { return a.label.compareToIgnoreCase(b.label); }
        });
        list.clear();
        list.addAll(n);
        map.clear();
        for (App a : n) map.put(a.cn, a);
    }

    App get(ComponentName cn) {
        return cn == null ? null : map.get(cn);
    }

    App firstForPackage(String pkg) {
        for (App a : list) if (a.cn.getPackageName().equals(pkg)) return a;
        return null;
    }

    boolean launch(ComponentName cn, Rect bounds) {
        try {
            la.startMainActivity(cn, user, bounds, new Bundle());
            return true;
        } catch (Exception e) {
            // Fall back to a plain intent if the system refuses the LauncherApps route.
            try {
                ctx.startActivity(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
                        .setComponent(cn).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED));
                return true;
            } catch (Exception e2) {
                return false;
            }
        }
    }

    /**
     * Android app shortcuts (the "New incognito tab", "Compose" ... entries apps publish). Only
     * returned once Shelf is the default home app; otherwise the list is empty.
     */
    /** Why the last shortcut query returned nothing, if it failed (shown to the user). */
    String lastShortcutError;

    /** True when Shelf is the default home app (the only app Android lets read shortcuts). */
    boolean isDefaultHome() {
        try {
            return la.hasShortcutHostPermission();
        } catch (Exception e) {
            return false;
        }
    }

    ArrayList<android.content.pm.ShortcutInfo> shortcuts(ComponentName cn) {
        ArrayList<android.content.pm.ShortcutInfo> out = new ArrayList<>();
        lastShortcutError = null;
        try {
            if (!la.hasShortcutHostPermission()) return out;
            int flags = LauncherApps.ShortcutQuery.FLAG_MATCH_DYNAMIC | LauncherApps.ShortcutQuery.FLAG_MATCH_MANIFEST;
            LauncherApps.ShortcutQuery q = new LauncherApps.ShortcutQuery();
            q.setPackage(cn.getPackageName());
            q.setActivity(cn);
            q.setQueryFlags(flags);
            List<android.content.pm.ShortcutInfo> list = la.getShortcuts(q, user);
            if (list == null || list.isEmpty()) {
                // some apps attach shortcuts to another activity: ask for the whole package
                LauncherApps.ShortcutQuery q2 = new LauncherApps.ShortcutQuery();
                q2.setPackage(cn.getPackageName());
                q2.setQueryFlags(flags);
                list = la.getShortcuts(q2, user);
            }
            if (list == null) return out;
            for (android.content.pm.ShortcutInfo s : list) if (s.isEnabled()) out.add(s);
            Collections.sort(out, new Comparator<android.content.pm.ShortcutInfo>() {
                @Override public int compare(android.content.pm.ShortcutInfo a, android.content.pm.ShortcutInfo b) {
                    return Integer.compare(a.getRank(), b.getRank());
                }
            });
        } catch (Exception e) {
            lastShortcutError = e.getClass().getSimpleName() + ": " + e.getMessage();
            out.clear();
        }
        return out;
    }

    Drawable shortcutIcon(android.content.pm.ShortcutInfo s) {
        try {
            return la.getShortcutIconDrawable(s, 0);
        } catch (Exception e) {
            return null;
        }
    }

    boolean startShortcut(android.content.pm.ShortcutInfo s) {
        try {
            la.startShortcut(s, null, null);
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    void listen(final Listener l, Handler h) {
        callback = new LauncherApps.Callback() {
            @Override public void onPackageRemoved(String p, UserHandle u) { l.onRemoved(p); }
            @Override public void onPackageAdded(String p, UserHandle u) { l.onChanged(); }
            @Override public void onPackageChanged(String p, UserHandle u) { l.onChanged(); }
            @Override public void onPackagesAvailable(String[] p, UserHandle u, boolean r) { l.onChanged(); }
            @Override public void onPackagesUnavailable(String[] p, UserHandle u, boolean r) { l.onChanged(); }
        };
        la.registerCallback(callback, h);
    }

    void stopListening() {
        if (callback != null) la.unregisterCallback(callback);
        callback = null;
    }
}
