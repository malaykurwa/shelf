package dev.malay.shelf;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.robolectric.Shadows.shadowOf;

import android.app.Notification;
import android.content.Context;
import android.os.Process;
import android.service.notification.StatusBarNotification;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;

/** Counts follow the notification tray, and Clear notifications empties one app's part of it. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 35)
public class DotServiceTest {
    private static final String CHAT = "com.example.chat", MAIL = "com.example.mail";
    private Context c;
    private DotService s;

    @Before
    public void connect() {
        c = RuntimeEnvironment.getApplication();
        s = Robolectric.setupService(DotService.class);
        s.onListenerConnected();
    }

    @After
    public void disconnect() {
        s.onListenerDisconnected();
    }

    private void post(String pkg, int id, int flags) {
        Notification n = new Notification.Builder(c, "ch").setContentTitle("t").setContentText("x").build();
        n.flags |= flags;
        StatusBarNotification sbn = new StatusBarNotification(pkg, pkg, id, null, 10000, 1, 0, n,
                Process.myUserHandle(), System.currentTimeMillis());
        shadowOf(s).addActiveNotification(sbn);
        s.onNotificationPosted(sbn);
    }

    private static int count(String pkg) { return DotService.count(new String[] {pkg}); }

    private int inTray(String pkg) {
        int n = 0;
        for (StatusBarNotification x : s.getActiveNotifications()) if (x.getPackageName().equals(pkg)) n++;
        return n;
    }

    @Test
    public void clearingEmptiesOneAppAndLeavesTheOthers() {
        post(CHAT, 1, 0);
        post(CHAT, 2, 0);
        post(CHAT, 3, Notification.FLAG_GROUP_SUMMARY);
        post(MAIL, 1, 0);
        assertEquals(2, count(CHAT));
        assertTrue(DotService.canClear(CHAT, 0));
        DotService.clear(CHAT, 0);
        assertEquals("the group's summary goes too", 0, inTray(CHAT));
        assertEquals(1, inTray(MAIL));
        DotService.resync(c);
        assertEquals(0, count(CHAT));
        assertEquals(1, count(MAIL));
        assertFalse("nothing left to offer", DotService.canClear(CHAT, 0));
    }

    /** A call or a playing song cannot be swiped away in the tray either. */
    @Test
    public void whatTheTrayCannotDismissStays() {
        post(CHAT, 1, Notification.FLAG_ONGOING_EVENT);
        assertFalse("nothing counted, nothing to clear", DotService.canClear(CHAT, 0));
        post(CHAT, 2, 0);
        DotService.clear(CHAT, 0);
        assertEquals("the ongoing one", 1, inTray(CHAT));
    }

    @Test
    public void countedButNotDismissableIsNotOffered() {
        post(CHAT, 1, Notification.FLAG_NO_CLEAR);
        assertEquals(1, count(CHAT));
        assertFalse(DotService.canClear(CHAT, 0));
    }

    @Test
    public void theOtherProfilesCopyIsNotTouched() {
        post(CHAT, 1, 0);
        assertFalse(DotService.canClear(CHAT, 10));
        DotService.clear(CHAT, 10);
        assertEquals(1, inTray(CHAT));
    }

    @Test
    public void withoutTheListenerThereIsNothingToClear() {
        post(CHAT, 1, 0);
        s.onListenerDisconnected();
        assertFalse(DotService.canClear(CHAT, 0));
        DotService.clear(CHAT, 0);
        assertEquals(1, inTray(CHAT));
    }
}
