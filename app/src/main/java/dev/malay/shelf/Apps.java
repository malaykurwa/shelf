package dev.malay.shelf;

import android.content.BroadcastReceiver;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.IntentSender;
import android.content.pm.ApplicationInfo;
import android.content.pm.LauncherActivityInfo;
import android.content.pm.LauncherApps;
import android.content.pm.LauncherUserInfo;
import android.content.pm.ShortcutInfo;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Path;
import android.graphics.Color;
import android.graphics.ColorMatrix;
import android.graphics.ColorMatrixColorFilter;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.drawable.AdaptiveIconDrawable;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Process;
import android.os.UserHandle;
import android.os.UserManager;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;

/**
 * Installed launchable apps in every profile (personal, work, private space), their labels and
 * pre-rendered icons, and the app shortcuts Android lets the default home app read and pin.
 */
final class Apps {
    /** What an icon on screen shows. */
    static class Face {
        final String label;
        final Bitmap icon;

        Face(String label, Bitmap icon) {
            this.label = label;
            this.icon = icon;
        }
    }

    static final class App extends Face {
        final AppKey key;
        final long installed;
        /** ApplicationInfo.CATEGORY_*, used to name new folders. */
        final int category;
        /** What this was drawn from: {@link #reload} keeps the app while it is the same. */
        private final List<Object> basis;

        App(AppKey key, String label, Bitmap icon, long installed, int category, List<Object> basis) {
            super(label, icon);
            this.key = key;
            this.installed = installed;
            this.category = category;
            this.basis = basis;
        }
    }

    interface Listener {
        void onChanged();
        void onRemoved(String pkg, long user);
        /** An app changed its shortcuts; {@code pkg} is an {@link AppKey#pkg}. */
        void onShortcuts(String pkg);
    }

    /** Personal and work apps, A-Z. */
    final ArrayList<App> list = new ArrayList<>();
    /** Apps the user hid from the drawer, A-Z. Search still finds them and home icons still open them. */
    final ArrayList<App> hiddenList = new ArrayList<>();
    static final String HIDDEN_PREF = "hiddenApps";
    /** Private space apps, A-Z; empty while it is locked. They are never saved in the layout. */
    final ArrayList<App> privateList = new ArrayList<>();
    /** The private space profile, or null when there is none. As of the last {@link #reload}. */
    UserHandle privateProfile;
    boolean privateLocked;
    /** Locked, and the user asked Android not to show that it exists. */
    boolean privateHidden;
    /** Draw icons that offer a monochrome layer in the wallpaper's colours. */
    boolean themed;

    private final HashMap<AppKey, App> map = new HashMap<>();
    /** Packages ({@link AppKey#pkg}) that changed since the last {@link Listener#onChanged}: draw them again. */
    private final HashSet<String> stale = new HashSet<>();
    private final HashMap<String, Face> shortcutFaces = new HashMap<>();
    private final Context ctx;
    private final LauncherApps la;
    private final UserManager um;
    private final UserHandle me = Process.myUserHandle();
    private final int iconPx;
    private LauncherApps.Callback callback;
    private BroadcastReceiver profiles;
    private Handler handler;
    private Runnable changed;

    Apps(Context c) {
        ctx = c;
        la = (LauncherApps) c.getSystemService(Context.LAUNCHER_APPS_SERVICE);
        um = (UserManager) c.getSystemService(Context.USER_SERVICE);
        iconPx = U.dp(c, 76); // big enough for the largest icon size setting
    }

    // ---- profiles ----------------------------------------------------------------------

    /** The number an item saves for a profile: 0 for Shelf's own. */
    long serialOf(UserHandle u) {
        return AppKey.serial(ctx, u);
    }

    /** Null when that profile has been deleted. */
    UserHandle handle(long user) {
        return user == 0 ? me : um.getUserForSerialNumber(user);
    }

    /** False once a profile is deleted (Android can still resolve it while it is on its way out). */
    boolean exists(long user) {
        for (UserHandle u : la.getProfiles()) if (serialOf(u) == user) return true;
        return false;
    }

    private String userType(UserHandle u) {
        if (Build.VERSION.SDK_INT < 35) return null;
        LauncherUserInfo i = la.getLauncherUserInfo(u);
        return i == null ? null : i.getUserType();
    }

    private boolean isPrivate(UserHandle u) {
        return Build.VERSION.SDK_INT >= 35 && UserManager.USER_TYPE_PROFILE_PRIVATE.equals(userType(u));
    }

    boolean isPrivate(long user) {
        UserHandle u = handle(user);
        return user != 0 && u != null && isPrivate(u);
    }

    /** True when that profile's apps can be listed now (not paused or locked). */
    boolean available(long user) {
        UserHandle u = handle(user);
        return u != null && (user == 0 || (!um.isQuietModeEnabled(u) && um.isUserUnlocked(u)));
    }

    /** The work profile, or null. */
    UserHandle workProfile() {
        for (UserHandle u : la.getProfiles()) {
            if (!u.equals(me) && !isPrivate(u)) return u;
        }
        return null;
    }

    /**
     * Android's private space screen, which starts setup when there is no private space yet. Null
     * before Android 16, or when Android does not offer it to Shelf.
     */
    IntentSender privateSpaceSettings() {
        if (Build.VERSION.SDK_INT < 36) return null;
        try {
            return la.getPrivateSpaceSettingsIntent();
        } catch (SecurityException e) {
            U.warn(e); // Shelf is not the default home app
            return null;
        }
    }

    boolean isPaused(UserHandle u) { return um.isQuietModeEnabled(u); }

    /** Pause or resume work apps, lock or unlock private space. Android may ask for the screen lock. */
    boolean setPaused(UserHandle u, boolean paused) {
        try {
            um.requestQuietModeEnabled(paused, u);
            return true;
        } catch (SecurityException e) {
            U.warn(e);
            return false; // only the default home app may
        }
    }

    // ---- apps --------------------------------------------------------------------------

    /** Lists every app again. Only new or changed ones are drawn: that is most of the time this takes. */
    void reload() {
        ArrayList<App> mine = new ArrayList<>(), hidden = new ArrayList<>(), tucked = new ArrayList<>();
        java.util.Set<String> hiddenKeys = hiddenKeys();
        privateProfile = null;
        privateLocked = privateHidden = false;
        for (UserHandle u : la.getProfiles()) {
            boolean priv = isPrivate(u);
            boolean paused = !u.equals(me) && um.isQuietModeEnabled(u);
            if (priv) {
                privateProfile = u;
                privateLocked = paused;
                privateHidden = paused && entryHidden(u);
                if (paused) continue; // locked: none of its apps show
            }
            long user = serialOf(u);
            for (LauncherActivityInfo i : la.getActivityList(null, u)) {
                ComponentName cn = i.getComponentName();
                if (cn.getPackageName().equals(ctx.getPackageName())) continue; // hide ourselves
                AppKey key = new AppKey(cn, user);
                ApplicationInfo ai = i.getApplicationInfo();
                boolean archived = Build.VERSION.SDK_INT >= 35 && ai.isArchived;
                // every install or update gets a new sourceDir
                List<Object> basis = Arrays.asList(ai.sourceDir, ai.category, themed, paused, archived);
                App app = map.get(key);
                if (app == null || ai.sourceDir == null || !app.basis.equals(basis)
                        || stale.contains(AppKey.pkg(cn.getPackageName(), user))) {
                    Drawable d = themed ? themedIcon(i) : null;
                    if (d == null) d = i.getBadgedIcon(0);
                    app = new App(key, String.valueOf(i.getLabel()), render(d, paused, archived), i.getFirstInstallTime(),
                            ai.category, basis);
                }
                (priv ? hidden : hiddenKeys.contains(key.flat()) ? tucked : mine).add(app);
            }
        }
        Comparator<App> byName = (a, b) -> a.label.compareToIgnoreCase(b.label);
        Collections.sort(mine, byName);
        Collections.sort(hidden, byName);
        Collections.sort(tucked, byName);
        list.clear();
        list.addAll(mine);
        hiddenList.clear();
        hiddenList.addAll(tucked);
        privateList.clear();
        privateList.addAll(hidden);
        map.clear();
        for (App a : mine) map.put(a.key, a);
        for (App a : hidden) map.put(a.key, a);
        for (App a : tucked) map.put(a.key, a);
        shortcutFaces.clear();
    }

    /** Android 16's "hide private space when locked". */
    private boolean entryHidden(UserHandle u) {
        if (Build.VERSION.SDK_INT < 36) return false;
        LauncherUserInfo i = la.getLauncherUserInfo(u);
        return i != null && i.getUserConfig().getBoolean(LauncherUserInfo.PRIVATE_SPACE_ENTRYPOINT_HIDDEN);
    }

    private java.util.Set<String> hiddenKeys() {
        return new java.util.HashSet<>(ctx.getSharedPreferences("prefs", Context.MODE_PRIVATE)
                .getStringSet(HIDDEN_PREF, java.util.Collections.emptySet()));
    }

    /** The hidden apps as saved ({@link AppKey#flat}), for backups. */
    java.util.Set<String> hiddenSet() { return hiddenKeys(); }

    /** Replace the hidden set (a restored backup, or undoing one) and redraw the lists. */
    void setHiddenSet(java.util.Set<String> keys) {
        ctx.getSharedPreferences("prefs", Context.MODE_PRIVATE).edit().putStringSet(HIDDEN_PREF, new java.util.HashSet<>(keys)).apply();
        reload();
    }

    boolean isHidden(AppKey k) {
        return hiddenKeys().contains(k.flat());
    }

    /** Take an app out of the drawer. No reload: it just changes list. */
    void hide(AppKey k) {
        setHidden(k, true);
    }

    void unhide(AppKey k) {
        setHidden(k, false);
    }

    private void setHidden(AppKey k, boolean hide) {
        java.util.Set<String> keys = hiddenKeys();
        if (hide ? !keys.add(k.flat()) : !keys.remove(k.flat())) return;
        ctx.getSharedPreferences("prefs", Context.MODE_PRIVATE).edit().putStringSet(HIDDEN_PREF, keys).apply();
        App a = map.get(k);
        if (a == null) return;
        (hide ? list : hiddenList).remove(a);
        ArrayList<App> to = hide ? hiddenList : list;
        to.add(a);
        Collections.sort(to, (x, y) -> x.label.compareToIgnoreCase(y.label));
    }

    /** A small round badge with a down arrow: this app is archived and downloads when you open it. */
    private void drawCloud(Canvas cv) {
        float r = iconPx * 0.2f, cx = iconPx - r, cy = iconPx - r;
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setColor(Color.WHITE);
        cv.drawCircle(cx, cy, r, p);
        p.setColor(Color.rgb(60, 70, 110));
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(r * 0.2f);
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setStrokeJoin(Paint.Join.ROUND);
        Path a = new Path();
        a.moveTo(cx, cy - r * 0.5f);
        a.lineTo(cx, cy + r * 0.45f);
        a.moveTo(cx - r * 0.4f, cy + r * 0.05f);
        a.lineTo(cx, cy + r * 0.45f);
        a.lineTo(cx + r * 0.4f, cy + r * 0.05f);
        cv.drawPath(a, p);
    }

    private Bitmap render(Drawable d, boolean grey, boolean archived) {
        Bitmap b = Bitmap.createBitmap(iconPx, iconPx, Bitmap.Config.ARGB_8888);
        d = d.mutate();
        if (grey) {
            ColorMatrix m = new ColorMatrix();
            m.setSaturation(0);
            d.setColorFilter(new ColorMatrixColorFilter(m));
            d.setAlpha(150);
        }
        d.setBounds(0, 0, iconPx, iconPx);
        Canvas cv = new Canvas(b);
        d.draw(cv);
        if (archived) drawCloud(cv);
        return b;
    }

    /** The icon's monochrome layer on a wallpaper-coloured plate, or null when the app has none. */
    private Drawable themedIcon(LauncherActivityInfo i) {
        Drawable d = i.getIcon(0);
        if (!(d instanceof AdaptiveIconDrawable)) return null;
        Drawable mono = ((AdaptiveIconDrawable) d).getMonochrome();
        if (mono == null) return null;
        boolean dark = Th.dark(ctx);
        mono = mono.mutate();
        mono.setTint(ctx.getColor(dark ? android.R.color.system_accent1_100 : android.R.color.system_accent1_700));
        ColorDrawable plate = new ColorDrawable(ctx.getColor(
                dark ? android.R.color.system_neutral1_800 : android.R.color.system_accent1_100));
        return ctx.getPackageManager().getUserBadgedIcon(new AdaptiveIconDrawable(plate, mono), i.getUser());
    }

    App get(AppKey k) {
        return k == null ? null : map.get(k);
    }

    /** What an app or pinned shortcut item shows, or null when it cannot be shown now. */
    Face face(Item it) {
        Face f = systemFace(it);
        // the user's own name for a pinned shortcut wins over the app's
        return f != null && it.alias != null ? new Face(it.alias, f.icon) : f;
    }

    private Face systemFace(Item it) {
        if (it.type != Item.SHORTCUT) return get(it.key());
        String id = AppKey.pkg(it.pkg, it.user) + "/" + it.shortcutId;
        Face f = shortcutFaces.get(id);
        if (f != null) return f;
        App app = null;
        for (App a : map.values()) {
            if (a.key.user == it.user && a.key.cn.getPackageName().equals(it.pkg)) {
                app = a;
                break;
            }
        }
        ShortcutInfo s = pinned(it);
        Drawable d = null;
        if (s != null) {
            try {
                d = la.getShortcutBadgedIconDrawable(s, 0);
            } catch (Exception e) {
                U.warn(e);
                // not the default home app any more
            }
        }
        if (d == null && app == null) return null;
        CharSequence label = s != null && s.getShortLabel() != null ? s.getShortLabel() : it.title;
        // without access to shortcuts (not the default home) the app's icon stands in
        Bitmap icon = app == null ? null : app.icon;
        if (d != null) {
            icon = render(d, !available(it.user), false);
            if (app != null) { // the app it belongs to, in the corner
                int size = iconPx * 2 / 5;
                new Canvas(icon).drawBitmap(app.icon, null,
                        new Rect(iconPx - size, iconPx - size, iconPx, iconPx), new Paint(Paint.FILTER_BITMAP_FLAG));
            }
        }
        f = new Face(String.valueOf(label), icon);
        if (d != null) shortcutFaces.put(id, f);
        return f;
    }

    void forgetShortcuts() { shortcutFaces.clear(); }

    /** An app of this package in this profile (personal, hidden or private), or null. */
    App appFor(String pkg, long user) {
        for (ArrayList<App> l : java.util.List.of(list, hiddenList, privateList)) {
            for (App a : l) if (a.key.user == user && a.key.cn.getPackageName().equals(pkg)) return a;
        }
        return null;
    }

    /** The first app of a package in Shelf's own profile. */
    App firstForPackage(String pkg) {
        for (App a : list) if (a.key.user == 0 && a.key.cn.getPackageName().equals(pkg)) return a;
        for (App a : hiddenList) if (a.key.user == 0 && a.key.cn.getPackageName().equals(pkg)) return a;
        return null;
    }

    boolean launch(AppKey k, Rect bounds) {
        UserHandle u = handle(k.user);
        if (u == null) return false;
        try {
            la.startMainActivity(k.cn, u, bounds, new Bundle());
            return true;
        } catch (Exception e) {
            U.warn(e);
            if (k.user != 0) return false;
            // Fall back to a plain intent if the system refuses the LauncherApps route.
            try {
                ctx.startActivity(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
                        .setComponent(k.cn).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED));
                return true;
            } catch (Exception e2) {
                U.warn(e2);
                return false;
            }
        }
    }

    boolean showAppInfo(String pkg, long user) {
        UserHandle u = handle(user);
        if (u == null) return false;
        List<LauncherActivityInfo> infos = la.getActivityList(pkg, u);
        if (infos.isEmpty()) return false;
        la.startAppDetailsActivity(infos.get(0).getComponentName(), u, null, null);
        return true;
    }

    // ---- shortcuts ---------------------------------------------------------------------

    /** Why the last shortcut query returned nothing, if it failed (shown to the user). */
    String lastShortcutError;

    /**
     * The launchable app that answers {@code intent}: the default one if the user has one (with
     * no default Android names its chooser, which is no app), else the first that can.
     */
    App forIntent(android.content.Intent intent) {
        android.content.pm.PackageManager pm = ctx.getPackageManager();
        android.content.pm.ResolveInfo def = pm.resolveActivity(intent, android.content.pm.PackageManager.MATCH_DEFAULT_ONLY);
        App a = def == null ? null : firstForPackage(def.activityInfo.packageName);
        if (a != null) return a;
        for (android.content.pm.ResolveInfo r : pm.queryIntentActivities(intent, 0)) {
            a = firstForPackage(r.activityInfo.packageName);
            if (a != null) return a;
        }
        return null;
    }

    /** True when Shelf is the default home app (the only app Android lets read shortcuts). */
    boolean isDefaultHome() {
        try {
            return la.hasShortcutHostPermission();
        } catch (Exception e) {
            U.warn(e);
            return false;
        }
    }

    private static final int SHORTCUT_FLAGS =
            LauncherApps.ShortcutQuery.FLAG_MATCH_DYNAMIC | LauncherApps.ShortcutQuery.FLAG_MATCH_MANIFEST;

    /**
     * Android app shortcuts (the "New incognito tab", "Compose" ... entries apps publish). Only
     * returned once Shelf is the default home app; otherwise the list is empty.
     */
    ArrayList<ShortcutInfo> shortcuts(AppKey k) {
        lastShortcutError = null;
        try {
            UserHandle u = handle(k.user);
            if (u == null || !la.hasShortcutHostPermission()) return new ArrayList<>();
            ArrayList<ShortcutInfo> out = query(u, k.cn.getPackageName(), k.cn, null, SHORTCUT_FLAGS);
            // some apps attach shortcuts to another activity: ask for the whole package
            if (out.isEmpty()) out = query(u, k.cn.getPackageName(), null, null, SHORTCUT_FLAGS);
            out.removeIf(s -> !s.isEnabled());
            out.sort(Comparator.comparingInt(ShortcutInfo::getRank));
            return out;
        } catch (Exception e) {
            U.warn(e);
            lastShortcutError = e.getClass().getSimpleName() + ": " + e.getMessage();
            return new ArrayList<>();
        }
    }

    /** Every app's shortcuts, for search. Private space is left out. */
    ArrayList<ShortcutInfo> allShortcuts() {
        ArrayList<ShortcutInfo> out = new ArrayList<>();
        if (!isDefaultHome()) return out;
        for (UserHandle u : la.getProfiles()) {
            if (isPrivate(u)) continue;
            try {
                out.addAll(query(u, null, null, null, SHORTCUT_FLAGS));
            } catch (Exception e) {
                U.warn(e);
                // a locked or paused profile has none to offer
            }
        }
        out.removeIf(s -> !s.isEnabled());
        return out;
    }

    private ArrayList<ShortcutInfo> query(UserHandle u, String pkg, ComponentName activity, List<String> ids, int flags) {
        LauncherApps.ShortcutQuery q = new LauncherApps.ShortcutQuery();
        if (pkg != null) q.setPackage(pkg);
        if (activity != null) q.setActivity(activity);
        if (ids != null) q.setShortcutIds(ids);
        q.setQueryFlags(flags);
        List<ShortcutInfo> list = la.getShortcuts(q, u);
        return list == null ? new ArrayList<>() : new ArrayList<>(list);
    }

    private ShortcutInfo pinned(Item it) {
        UserHandle u = handle(it.user);
        if (u == null || !isDefaultHome()) return null;
        try {
            ArrayList<ShortcutInfo> l = query(u, it.pkg, null, Arrays.asList(it.shortcutId),
                    SHORTCUT_FLAGS | LauncherApps.ShortcutQuery.FLAG_MATCH_PINNED);
            return l.isEmpty() ? null : l.get(0);
        } catch (Exception e) {
            U.warn(e);
            return null;
        }
    }

    Drawable shortcutIcon(ShortcutInfo s) {
        try {
            return la.getShortcutIconDrawable(s, 0);
        } catch (Exception e) {
            U.warn(e);
            return null;
        }
    }

    boolean startShortcut(ShortcutInfo s) {
        try {
            la.startShortcut(s, null, null);
            return true;
        } catch (Exception e) {
            U.warn(e);
            return false;
        }
    }

    boolean startShortcut(Item it, Rect bounds) {
        UserHandle u = handle(it.user);
        if (u == null) return false;
        try {
            la.startShortcut(it.pkg, it.shortcutId, bounds, null, u);
            return true;
        } catch (Exception e) {
            U.warn(e);
            return false;
        }
    }

    /**
     * Tell Android exactly which shortcuts the layout holds ({@link Store#pinnedShortcuts}): pin
     * what was added, let go of what was removed.
     */
    /** True when every pin that had to change did; false means try again on the next change. */
    boolean syncPins(Map<String, TreeSet<String>> wanted) {
        if (!isDefaultHome()) return true;
        boolean ok = true;
        for (UserHandle u : la.getProfiles()) {
            long user = serialOf(u);
            if (isPrivate(u) || !available(user)) continue;
            try {
                HashMap<String, TreeSet<String>> have = new HashMap<>();
                for (ShortcutInfo s : query(u, null, null, null, LauncherApps.ShortcutQuery.FLAG_MATCH_PINNED)) {
                    have.computeIfAbsent(AppKey.pkg(s.getPackage(), user), k -> new TreeSet<>()).add(s.getId());
                }
                TreeSet<String> changed = new TreeSet<>(have.keySet());
                for (String k : wanted.keySet()) {
                    if (AppKey.userOf(k) == user) changed.add(k);
                }
                for (String k : changed) {
                    TreeSet<String> ids = wanted.getOrDefault(k, new TreeSet<>());
                    if (ids.equals(have.get(k))) continue;
                    try {
                        la.pinShortcuts(AppKey.pkgOf(k), new ArrayList<>(ids), u);
                    } catch (Exception e) { // one disabled app must not stop the others
                        U.warn(e);
                        ok = false;
                    }
                }
            } catch (Exception e) {
                U.warn(e);
                ok = false; // the profile just locked: the next change tries again
            }
        }
        return ok;
    }

    // ---- changes -----------------------------------------------------------------------

    void listen(final Listener l, Handler h) {
        // installs and profile changes come in bursts (a new work profile is dozens): reload once
        handler = h;
        // cleared only here: a reload for another reason during the wait must not use the marks up
        changed = () -> {
            l.onChanged();
            stale.clear();
        };
        callback = new LauncherApps.Callback() {
            @Override public void onPackageRemoved(String p, UserHandle u) { l.onRemoved(p, serialOf(u)); }
            @Override public void onPackageAdded(String p, UserHandle u) { changedSoon(u, p); }
            @Override public void onPackageChanged(String p, UserHandle u) { changedSoon(u, p); }
            @Override public void onPackagesAvailable(String[] p, UserHandle u, boolean r) { changedSoon(u, p); }
            @Override public void onPackagesUnavailable(String[] p, UserHandle u, boolean r) { changedSoon(u, p); }
            @Override public void onShortcutsChanged(String p, List<ShortcutInfo> s, UserHandle u) {
                l.onShortcuts(AppKey.pkg(p, serialOf(u)));
            }
        };
        la.registerCallback(callback, h);
        // a profile was added, removed, paused, resumed, locked or unlocked
        profiles = new BroadcastReceiver() {
            @Override public void onReceive(Context c, Intent i) { changedSoon(); }
        };
        IntentFilter f = new IntentFilter();
        for (String a : new String[]{"MANAGED_PROFILE_ADDED", "MANAGED_PROFILE_REMOVED", "MANAGED_PROFILE_AVAILABLE",
                "MANAGED_PROFILE_UNAVAILABLE", "MANAGED_PROFILE_UNLOCKED", "PROFILE_ADDED", "PROFILE_REMOVED",
                "PROFILE_AVAILABLE", "PROFILE_UNAVAILABLE", "PROFILE_ACCESSIBLE"}) {
            f.addAction("android.intent.action." + a);
        }
        ctx.registerReceiver(profiles, f, null, h, Context.RECEIVER_NOT_EXPORTED);
    }

    private void changedSoon(UserHandle u, String... pkgs) {
        long user = serialOf(u);
        for (String p : pkgs) stale.add(AppKey.pkg(p, user));
        changedSoon();
    }

    private void changedSoon() {
        handler.removeCallbacks(changed);
        handler.postDelayed(changed, 250);
    }

    void stopListening() {
        if (handler != null) handler.removeCallbacks(changed);
        if (callback != null) la.unregisterCallback(callback);
        if (profiles != null) ctx.unregisterReceiver(profiles);
        callback = null;
        profiles = null;
    }
}
