package dev.malay.shelf;

import android.app.Notification;
import android.app.NotificationManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.os.Parcelable;
import android.provider.Settings;
import android.service.notification.NotificationListenerService;
import android.service.notification.StatusBarNotification;
import android.text.TextUtils;

import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/**
 * Notification dots: what arrived for each app since the user last opened it. Android cannot say what
 * was read inside an app, and many apps leave a notification in the tray after it was, so opening
 * the app is what clears its count. The tray itself is never changed.
 *
 * <p>Android binds this only after the user grants notification access. It keeps a number per package
 * and, while that package still has something in the tray, when it was last opened. No titles or text: a hash in
 * memory tells whether an update says something new.
 */
public class DotService extends NotificationListenerService {
    static final String COUNT_PREF = "notificationCount";

    /** Waiting notifications by {@link AppKey#pkg}. Touched on the main thread only. */
    private static Map<String, Integer> waiting = new HashMap<>();
    /** What is in the tray now, by notification key: when it said something new. Never saved. */
    private Map<String, News> news = new HashMap<>();

    /** What a notification says, as a hash only, and when it began to say that. */
    private record News(int says, long at) {}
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

    /** The user opened this app: what it has waiting now is no longer news. */
    static void opened(Context c, String pkg, long user) {
        if (!granted(c)) return;
        openedPrefs(c).edit().putLong(AppKey.pkg(pkg, user), System.currentTimeMillis()).apply();
        if (live != null) live.refresh(null);
    }

    /** When each app was last opened, by {@link AppKey#pkg}. Saved so a restart does not bring counts back. */
    static SharedPreferences openedPrefs(Context c) {
        return c.getSharedPreferences("opened", Context.MODE_PRIVATE);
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
        refresh(null);
    }

    @Override public void onListenerDisconnected() {
        if (live == this) live = null;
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
        noteEvent("posted");
        refresh(null);
    }

    @Override public void onNotificationRemoved(StatusBarNotification n, RankingMap map, int reason) {
        removed++;
        noteEvent("removed");
        // a tap in the tray opens the app as much as a tap on its icon does
        if (reason == REASON_CLICK) opened(this, n.getPackageName(), AppKey.serial(this, n.getUser()));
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
        SharedPreferences opened = openedPrefs(this);
        Set<String> inTray = new HashSet<>();
        Map<String, News> nextNews = new HashMap<>();
        long now = System.currentTimeMillis();
        try {
            RankingMap map = getCurrentRanking();
            Ranking r = new Ranking();
            for (StatusBarNotification n : getActiveNotifications()) {
                String pkg = n.getPackageName(), key = AppKey.pkg(pkg, AppKey.serial(this, n.getUser()));
                inTray.add(key);
                String why = skipReason(n, map, r, gone);
                // an update carries a new post time, so a new message in an old notification counts,
                // but many apps post the same thing again when they open, and that is not news
                News had = news.get(n.getKey());
                int says = says(n.getNotification());
                News is = had != null && had.says == says ? had : new News(says, n.getPostTime());
                nextNews.put(n.getKey(), is);
                // an opening in the future means the clock was set back
                long at = opened.getLong(key, 0);
                if (why == null && is.at <= at && at <= now) why = "opened since";
                if (why != null) {
                    tally.append("  ").append(pkg).append(": skipped, ").append(why).append('\n');
                    continue;
                }
                // an app may say one notification stands for several (unread messages)
                int number = Math.max(1, n.getNotification().number);
                tally.append("  ").append(pkg).append(": counted ").append(number).append('\n');
                next.merge(key, number, Integer::sum);
            }
        } catch (SecurityException e) {
            U.warn(e);
            return; // disconnecting: onListenerDisconnected clears
        }
        news = nextNews;
        // nothing left in the tray for an app: anything new is posted later than its last opening
        SharedPreferences.Editor forget = opened.edit();
        boolean stale = false;
        for (String key : opened.getAll().keySet()) {
            if (inTray.contains(key)) continue;
            forget.remove(key);
            stale = true;
        }
        if (stale) forget.apply();
        lastTally = tally.toString();
        publish(next);
    }

    private static int says(Notification n) {
        Bundle x = n.extras;
        Parcelable[] messages = x.getParcelableArray(Notification.EXTRA_MESSAGES, Parcelable.class);
        // a chat can repeat its last words, so its newest message also counts by time
        long last = messages != null && messages.length > 0 && messages[messages.length - 1] instanceof Bundle
                ? ((Bundle) messages[messages.length - 1]).getLong("time") : 0;
        return Arrays.deepToString(new Object[] {n.number, x.getCharSequence(Notification.EXTRA_TITLE),
                x.getCharSequence(Notification.EXTRA_TEXT), x.getCharSequence(Notification.EXTRA_BIG_TEXT),
                x.getCharSequenceArray(Notification.EXTRA_TEXT_LINES), last}).hashCode();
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
        b.append("\n\nCounted now:\n").append(lastTally.isEmpty() ? "  nothing\n" : lastTally);
        return b.toString();
    }

    private static void publish(Map<String, Integer> next) {
        if (next.equals(waiting)) return;
        waiting = next;
        if (onChange != null) onChange.run();
    }
}
