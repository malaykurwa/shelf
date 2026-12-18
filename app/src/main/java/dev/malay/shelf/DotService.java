package dev.malay.shelf;

import android.app.Notification;
import android.app.NotificationManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.provider.Settings;
import android.service.notification.NotificationListenerService;
import android.service.notification.StatusBarNotification;
import android.text.TextUtils;

import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;

/**
 * Notification dots. Android binds this only after the user grants notification access. It keeps
 * how many things each package has waiting, and nothing else: no titles, no text, nothing saved.
 */
public class DotService extends NotificationListenerService {
    static final String COUNT_PREF = "notificationCount";

    /** Waiting notifications by {@link AppKey#pkg}. Touched on the main thread only. */
    private static Map<String, Integer> waiting = new HashMap<>();
    static Runnable onChange;
    /** The bound listener, or null while Android has not (or no longer) bound it. */
    private static DotService live;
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
        refresh(null);
    }

    @Override public void onListenerDisconnected() {
        if (live == this) live = null;
        publish(new HashMap<>());
    }

    @Override public void onNotificationPosted(StatusBarNotification n) { refresh(null); }

    @Override public void onNotificationRemoved(StatusBarNotification n) { refresh(n.getKey()); }

    @Override public void onNotificationRankingUpdate(RankingMap map) { refresh(null); }

    /** {@code gone} is a key that was just removed: the active list can still hold it when this runs. */
    private void refresh(String gone) {
        Map<String, Integer> next = new HashMap<>();
        try {
            RankingMap map = getCurrentRanking();
            Ranking r = new Ranking();
            for (StatusBarNotification n : getActiveNotifications()) {
                if (n.getKey().equals(gone)) continue;
                // the app, its channel or Android's "dot on app icon" setting said no
                if (map.getRanking(n.getKey(), r) && !r.canShowBadge()) continue;
                // music players and the like are not news; a group's summary repeats its children
                int skip = Notification.FLAG_ONGOING_EVENT | Notification.FLAG_FOREGROUND_SERVICE
                        | Notification.FLAG_GROUP_SUMMARY;
                if ((n.getNotification().flags & skip) != 0) continue;
                // a placeholder with no words is not news either (Launcher3 skips these too)
                Bundle x = n.getNotification().extras;
                if (TextUtils.isEmpty(x.getCharSequence(Notification.EXTRA_TITLE))
                        && TextUtils.isEmpty(x.getCharSequence(Notification.EXTRA_TEXT))) continue;
                long user = AppKey.serial(this, n.getUser());
                // an app may say one notification stands for several (unread messages)
                next.merge(AppKey.pkg(n.getPackageName(), user), Math.max(1, n.getNotification().number), Integer::sum);
            }
        } catch (SecurityException e) {
            U.warn(e);
            return; // disconnecting: onListenerDisconnected clears
        }
        publish(next);
    }

    private static void publish(Map<String, Integer> next) {
        if (next.equals(waiting)) return;
        waiting = next;
        if (onChange != null) onChange.run();
    }
}
