package dev.malay.shelf;

import android.app.Notification;
import android.app.NotificationManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.provider.Settings;
import android.service.notification.NotificationListenerService;
import android.service.notification.StatusBarNotification;
import android.text.TextUtils;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Notification dots. An app that reports its own unread count ({@link BadgeReceiver}) shows that; any
 * other shows how many notifications it has in the tray. Android binds this only after the user grants notification access. It keeps
 * how many things each package has waiting, and nothing else: no titles, no text, nothing saved.
 */
public class DotService extends NotificationListenerService {
    static final String COUNT_PREF = "notificationCount";
    /** What apps send, from the ShortcutBadger library that most of them use or copy. */
    static final List<String> REPORT_ACTIONS = List.of("android.intent.action.BADGE_COUNT_UPDATE",
            "me.leolin.shortcutbadger.BADGE_COUNT_UPDATE");

    /** Waiting notifications by {@link AppKey#pkg}. Touched on the main thread only. */
    private static Map<String, Integer> waiting = new HashMap<>();
    /** The same from the tray alone. */
    private static Map<String, Integer> tray = new HashMap<>();
    /** What apps said about themselves; not saved, since a report missed while away would leave it wrong. */
    private static final Map<String, Integer> reported = new HashMap<>();
    private final BadgeReceiver reports = new BadgeReceiver();
    private boolean listening;
    private final Set<String> greeted = new HashSet<>();
    static Runnable onChange;
    /** The bound listener, or null while Android has not (or no longer) bound it. */
    private static DotService live;

    // What Settings > hold Notification dots shows, to see why a count looks wrong. Numbers and
    // package names only, never a title or text, and nothing is saved.
    private static int posted, removed, rebinds;
    private static long lastEventAt, connectedAt;
    private static String lastEvent = "none yet", lastTally = "";
    /** Write the number on the icon instead of a plain dot. */
    static boolean showCount;

    /** What an icon standing for these packages has waiting; 0 means no dot. */
    static int count(String[] keys) {
        int n = 0;
        // two shortcuts of one app in a folder name it twice
        for (String k : new HashSet<>(Arrays.asList(keys))) n += waiting.getOrDefault(k, 0);
        return n;
    }

    /**
     * Counts only change when Android calls this service, and it can miss a call (the process was
     * frozen, the binding dropped). Recount when the home screen shows, and ask for a rebind if the
     * listener is gone while access is still granted.
     */
    static void resync(Context c) {
        if (live != null) live.refresh(null);
        else if (granted(c)) requestRebind(new ComponentName(c, DotService.class));
    }

    /** Does this app's icon show a count that {@link #clear} can bring down? */
    static boolean canClear(String pkg, long user) {
        String key = AppKey.pkg(pkg, user);
        return count(new String[] {key}) > 0 && live != null
                && (reported.containsKey(key) || live.clearable(pkg, user).length > 0);
    }

    /**
     * Dismiss an app's notifications, as swiping them all away in the tray does, and forget its own
     * count until it reports again. Only when the user asks.
     */
    static void clear(String pkg, long user) {
        if (live == null) return;
        for (String key : live.clearable(pkg, user)) live.cancelNotification(key);
        if (reported.remove(AppKey.pkg(pkg, user)) != null) publish(tray);
    }

    /** Keys of the app's notifications that the tray lets the user dismiss. */
    private String[] clearable(String pkg, long user) {
        ArrayList<String> keys = new ArrayList<>();
        try {
            for (StatusBarNotification n : getActiveNotifications()) {
                if (n.isClearable() && n.getPackageName().equals(pkg) && AppKey.serial(this, n.getUser()) == user) {
                    keys.add(n.getKey());
                }
            }
        } catch (SecurityException e) {
            U.warn(e); // disconnecting
        }
        return keys.toArray(new String[0]);
    }

    /**
     * An app says how much it has unread. Android does not tell who sent this, so a wrong number is
     * possible; it can change nothing but that number. Apps in another profile are not heard.
     */
    static void reported(Context c, Intent i) {
        String pkg = i.getStringExtra("badge_count_package_name");
        int n = i.getIntExtra("badge_count", -1);
        if (live == null || pkg == null || n < 0) return;
        try {
            c.getPackageManager().getPackageInfo(pkg, 0);
        } catch (PackageManager.NameNotFoundException e) {
            return;
        }
        noteEvent("count from an app");
        reported.put(AppKey.pkg(pkg, 0), n);
        publish(tray);
    }

    static boolean granted(Context c) {
        return c.getSystemService(NotificationManager.class)
                .isNotificationListenerAccessGranted(new ComponentName(c, DotService.class));
    }

    /** Shelf's own notification access switch. */
    static Intent accessSettings(Context c) {
        return new Intent(Settings.ACTION_NOTIFICATION_LISTENER_DETAIL_SETTINGS).putExtra(
                Settings.EXTRA_NOTIFICATION_LISTENER_COMPONENT_NAME, new ComponentName(c, DotService.class).flattenToString());
    }

    @Override public void onListenerConnected() {
        live = this;
        connectedAt = System.currentTimeMillis();
        if (!listening) {
            IntentFilter f = new IntentFilter();
            for (String action : REPORT_ACTIONS) f.addAction(action);
            registerReceiver(reports, f, Context.RECEIVER_EXPORTED);
            listening = true;
            new Thread(() -> HelloProvider.greetAll(getApplicationContext())).start();
        }
        refresh(null);
    }

    @Override public void onListenerDisconnected() {
        if (live == this) live = null;
        if (listening) unregisterReceiver(reports);
        listening = false;
        reported.clear();
        publish(new HashMap<>());
        // Android sends nothing more until asked; only requestRebind is allowed here. Not when the
        // user turned access off, or it would ask forever.
        if (granted(this)) {
            rebinds++;
            requestRebind(new ComponentName(this, DotService.class));
        }
    }

    @Override public void onNotificationPosted(StatusBarNotification n) {
        posted++;
        // an app installed since; greeted once, as every later post finds it here
        if (greeted.add(n.getPackageName())) {
            try {
                HelloProvider.greet(this, getPackageManager().getPackageInfo(n.getPackageName(), PackageManager.GET_PERMISSIONS));
            } catch (PackageManager.NameNotFoundException e) {
                U.warn(e); // another profile's app
            }
        }
        noteEvent("posted");
        refresh(null);
    }

    @Override public void onNotificationRemoved(StatusBarNotification n) {
        removed++;
        noteEvent("removed");
        refresh(n.getKey());
    }

    private static void noteEvent(String what) {
        lastEvent = what;
        lastEventAt = System.currentTimeMillis();
    }

    @Override public void onNotificationRankingUpdate(RankingMap map) { refresh(null); }

    /** {@code gone} is a key that was just removed: the active list can still hold it when this runs. */
    private void refresh(String gone) {
        Map<String, Integer> next = new HashMap<>();
        StringBuilder tally = new StringBuilder();
        try {
            RankingMap map = getCurrentRanking();
            Ranking r = new Ranking();
            for (StatusBarNotification n : getActiveNotifications()) {
                String why = skipReason(n, map, r, gone);
                String pkg = n.getPackageName();
                if (why != null) {
                    tally.append("  ").append(pkg).append(": skipped, ").append(why).append('\n');
                    continue;
                }
                long user = AppKey.serial(this, n.getUser());
                // an app may say one notification stands for several (unread messages)
                int number = Math.max(1, n.getNotification().number);
                tally.append("  ").append(pkg).append(": counted ").append(number).append('\n');
                next.merge(AppKey.pkg(pkg, user), number, Integer::sum);
            }
        } catch (SecurityException e) {
            U.warn(e);
            return; // disconnecting: onListenerDisconnected clears
        }
        lastTally = tally.toString();
        publish(next);
    }

    /** Why this notification adds nothing to a count, or null when it counts. */
    private static String skipReason(StatusBarNotification n, RankingMap map, Ranking r, String gone) {
        if (n.getKey().equals(gone)) return "just removed";
        // the app, its channel or Android's "dot on app icon" setting said no
        if (map.getRanking(n.getKey(), r) && !r.canShowBadge()) return "badge off";
        // music players and the like are not news; a group's summary repeats its children
        int flags = n.getNotification().flags;
        if ((flags & Notification.FLAG_ONGOING_EVENT) != 0) return "ongoing";
        if ((flags & Notification.FLAG_FOREGROUND_SERVICE) != 0) return "foreground service";
        if ((flags & Notification.FLAG_GROUP_SUMMARY) != 0) return "group summary";
        // a placeholder with no words is not news either (Launcher3 skips these too)
        Bundle x = n.getNotification().extras;
        if (TextUtils.isEmpty(x.getCharSequence(Notification.EXTRA_TITLE))
                && TextUtils.isEmpty(x.getCharSequence(Notification.EXTRA_TEXT))) return "no title or text";
        return null;
    }

    /** A plain-text account of what the listener has seen, for Settings. */
    static String report(Context c) {
        java.text.DateFormat t = java.text.DateFormat.getTimeInstance();
        StringBuilder b = new StringBuilder();
        b.append("Access: ").append(granted(c) ? "allowed" : "off").append('\n');
        b.append("Listener: ").append(live != null ? "connected" : "not connected").append('\n');
        if (connectedAt > 0) b.append("Connected at ").append(t.format(connectedAt)).append('\n');
        b.append("Posted ").append(posted).append(", removed ").append(removed)
                .append(", rebinds asked ").append(rebinds).append('\n');
        b.append("Last event: ").append(lastEvent);
        if (lastEventAt > 0) b.append(" at ").append(t.format(lastEventAt));
        b.append("\n\nCounts apps report themselves:\n").append(reported.isEmpty() ? "  none\n" : "");
        for (Map.Entry<String, Integer> e : reported.entrySet()) {
            b.append("  ").append(e.getKey()).append(": ").append(e.getValue()).append('\n');
        }
        b.append("\nIn the tray now:\n").append(lastTally.isEmpty() ? "  nothing\n" : lastTally);
        return b.toString();
    }

    private static void publish(Map<String, Integer> fromTray) {
        tray = fromTray;
        Map<String, Integer> next = new HashMap<>(fromTray);
        next.putAll(reported); // the app knows what was read; the tray does not
        if (next.equals(waiting)) return;
        waiting = next;
        if (onChange != null) onChange.run();
    }
}
