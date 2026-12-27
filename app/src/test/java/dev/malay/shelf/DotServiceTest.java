package dev.malay.shelf;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.robolectric.Shadows.shadowOf;

import android.app.Notification;
import android.content.Context;
import android.app.NotificationManager;
import android.content.ComponentName;
import android.os.Process;
import android.service.notification.NotificationListenerService;
import android.service.notification.StatusBarNotification;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;

/** What an icon counts: notifications that arrived since its app was last opened. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 35)
public class DotServiceTest {
    private static final String CHAT = "com.example.chat", MAIL = "com.example.mail";
    private Context c;
    private DotService s;
    private long now;

    @Before
    public void connect() {
        c = RuntimeEnvironment.getApplication();
        shadowOf(c.getSystemService(NotificationManager.class))
                .setNotificationListenerAccessGranted(new ComponentName(c, DotService.class), true);
        now = System.currentTimeMillis();
        s = Robolectric.setupService(DotService.class);
        s.onListenerConnected();
    }

    @After
    public void disconnect() {
        s.onListenerDisconnected();
    }

    /** The app posts (or updates) a notification {@code ago} ms before now. */
    private StatusBarNotification post(String pkg, int id, long ago) { return post(pkg, id, ago, "text " + id); }

    private StatusBarNotification post(String pkg, int id, long ago, String text) {
        return post(pkg, id, ago, new Notification.Builder(c, "ch").setContentTitle("t").setContentText(text).build());
    }

    private StatusBarNotification post(String pkg, int id, long ago, Notification n) {
        StatusBarNotification sbn = new StatusBarNotification(pkg, pkg, id, null, 10000, 1, 0, n,
                Process.myUserHandle(), now - ago);
        // like Android, a second post under one key replaces the first
        for (StatusBarNotification old : s.getActiveNotifications()) {
            if (old.getKey().equals(sbn.getKey())) s.cancelNotification(old.getKey());
        }
        shadowOf(s).addActiveNotification(sbn);
        s.onNotificationPosted(sbn);
        return sbn;
    }

    private static int count(String pkg) { return DotService.count(new String[] {pkg}); }

    @Test
    public void openingAnAppClearsItsCountThoughTheTrayKeepsTheNotification() {
        post(CHAT, 1, 5000);
        post(CHAT, 2, 4000);
        post(MAIL, 1, 5000);
        assertEquals(2, count(CHAT));
        DotService.opened(c, CHAT, 0);
        assertEquals("cleared at once", 0, count(CHAT));
        assertEquals("another app is not touched", 1, count(MAIL));
        assertEquals("the tray is not touched", 3, s.getActiveNotifications().length);
        DotService.resync(c);
        assertEquals("still clear back on the home screen", 0, count(CHAT));
        assertTrue(DotService.report(c).contains("skipped, opened since"));
    }

    @Test
    public void whatArrivesAfterOpeningCounts() {
        post(CHAT, 1, 5000);
        DotService.opened(c, CHAT, 0);
        post(CHAT, 2, -1000);
        assertEquals("only the new one", 1, count(CHAT));
        post(MAIL, 1, 5000);
        DotService.opened(c, MAIL, 0);
        post(MAIL, 1, -1000, "another message");
        assertEquals("a new message in the same notification counts", 1, count(MAIL));
    }

    /** Messages does this on every opening with its "Enable Google Play services" warning. */
    @Test
    public void postingTheSameThingAgainIsNotNews() {
        post(CHAT, 1, 5000);
        DotService.opened(c, CHAT, 0);
        post(CHAT, 1, -1000);
        assertEquals(0, count(CHAT));
        post(CHAT, 1, -2000);
        assertEquals("nor a third time", 0, count(CHAT));
        post(CHAT, 1, -3000, "something else");
        assertEquals(1, count(CHAT));
    }

    /** A conversation can repeat its last words: the time of the message tells them apart. */
    @Test
    public void theSameWordsInANewMessageCount() {
        Notification.MessagingStyle one = new Notification.MessagingStyle(new android.app.Person.Builder().setName("me").build());
        one.addMessage("hi", 1000, (android.app.Person) null);
        post(CHAT, 1, 5000, new Notification.Builder(c, "ch").setStyle(one).setContentTitle("t").setContentText("hi").build());
        DotService.opened(c, CHAT, 0);
        Notification.MessagingStyle two = new Notification.MessagingStyle(new android.app.Person.Builder().setName("me").build());
        two.addMessage("hi", 2000, (android.app.Person) null);
        post(CHAT, 1, -1000, new Notification.Builder(c, "ch").setStyle(two).setContentTitle("t").setContentText("hi").build());
        assertEquals(1, count(CHAT));
    }

    @Test
    public void openingFromTheTrayCountsAsOpening() {
        StatusBarNotification tapped = post(CHAT, 1, 5000);
        post(CHAT, 2, 5000);
        s.onNotificationRemoved(tapped, null, NotificationListenerService.REASON_CLICK);
        assertEquals(0, count(CHAT));
    }

    @Test
    public void dismissingOneLeavesTheOthers() {
        StatusBarNotification swiped = post(CHAT, 1, 5000);
        post(CHAT, 2, 5000);
        s.onNotificationRemoved(swiped, null, NotificationListenerService.REASON_CANCEL);
        assertEquals(1, count(CHAT));
    }

    @Test
    public void theOtherProfilesCopyKeepsItsCount() {
        post(CHAT, 1, 5000);
        DotService.opened(c, CHAT, 10);
        assertEquals(1, count(CHAT));
    }

    @Test
    public void openedSurvivesARestart() {
        post(CHAT, 1, 5000);
        DotService.opened(c, CHAT, 0);
        s.onListenerDisconnected();
        s.onListenerConnected();
        assertEquals(0, count(CHAT));
        assertTrue(DotService.openedPrefs(c).contains(CHAT));
    }

    @Test
    public void nothingIsKeptForAnAppWithNothingInTheTray() {
        DotService.opened(c, CHAT, 0);
        assertFalse(DotService.openedPrefs(c).contains(CHAT));
    }

    /** The clock was set back after opening: hiding everything until it catches up would lose news. */
    @Test
    public void anOpeningInTheFutureIsIgnored() {
        DotService.openedPrefs(c).edit().putLong(CHAT, now + 3_600_000).commit();
        post(CHAT, 1, 0);
        assertEquals(1, count(CHAT));
    }
}
