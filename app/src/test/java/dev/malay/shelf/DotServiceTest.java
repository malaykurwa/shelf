package dev.malay.shelf;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.robolectric.Shadows.shadowOf;

import android.app.Notification;
import android.content.Context;
import android.content.Intent;
import android.os.Looper;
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

/** Counts follow what the app reports, or else the notification tray, and Clear notifications empties one app's part of it. */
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

    /** The app sends its own unread count, as Google Messages does. */
    private void report(String pkg, int count) {
        c.sendBroadcast(new Intent("android.intent.action.BADGE_COUNT_UPDATE").putExtra("badge_count", count)
                .putExtra("badge_count_package_name", pkg).putExtra("badge_count_class_name", pkg + ".Main"));
        shadowOf(Looper.getMainLooper()).idle();
    }

    @Test
    public void anAppsOwnCountWinsOverTheTray() {
        install(CHAT);
        post(CHAT, 1, 0);
        post(CHAT, 2, 0);
        report(CHAT, 5);
        assertEquals("five unread in two notifications", 5, count(CHAT));
        report(CHAT, 0);
        assertEquals("all read, though the tray still has them", 0, count(CHAT));
        DotService.resync(c);
        assertEquals("still, back on the home screen", 0, count(CHAT));
        post(MAIL, 1, 0);
        assertEquals("an app that reports nothing counts its notifications", 1, count(MAIL));
    }

    /** Messages empties the tray when it opens, read or not. */
    @Test
    public void unreadStaysWhenTheTrayIsEmpty() {
        install(CHAT);
        report(CHAT, 3);
        assertEquals(3, count(CHAT));
    }

    @Test
    public void clearingAlsoQuietsTheAppsOwnCount() {
        install(CHAT);
        report(CHAT, 3);
        assertTrue(DotService.canClear(CHAT, 0));
        DotService.clear(CHAT, 0);
        assertEquals(0, count(CHAT));
        report(CHAT, 4);
        assertEquals("until the app has news", 4, count(CHAT));
    }

    @Test
    public void nonsenseReportsAreIgnored() {
        report("not.installed", 3);
        assertEquals(0, count("not.installed"));
        install(CHAT);
        report(CHAT, -1);
        c.sendBroadcast(new Intent("android.intent.action.BADGE_COUNT_UPDATE"));
        shadowOf(Looper.getMainLooper()).idle();
        assertEquals(0, count(CHAT));
    }

    /** Without the listener a later report would be missed, so an old one must not linger. */
    @Test
    public void reportsAreForgottenWithTheListener() {
        install(CHAT);
        report(CHAT, 3);
        s.onListenerDisconnected();
        assertEquals(0, count(CHAT));
        report(CHAT, 3);
        assertEquals(0, count(CHAT));
        s.onListenerConnected();
        assertEquals(0, count(CHAT));
    }

    /** Apps look for a receiver in the manifest before they send anything. */
    @Test
    public void appsCanFindTheReceiver() {
        for (String action : DotService.REPORT_ACTIONS) {
            assertEquals(action, 1, c.getPackageManager().queryBroadcastReceivers(new Intent(action), 0).size());
        }
    }

    @Test
    public void onlyAppsThatReportCountsAreGreeted() {
        android.content.pm.PackageInfo p = new android.content.pm.PackageInfo();
        assertFalse("asks for nothing", HelloProvider.reportsCounts(p));
        p.requestedPermissions = new String[] {"android.permission.INTERNET"};
        assertFalse(HelloProvider.reportsCounts(p));
        p.requestedPermissions = new String[] {"android.permission.INTERNET", "com.sec.android.provider.badge.permission.WRITE"};
        assertTrue("Samsung's, as Messages asks", HelloProvider.reportsCounts(p));
        p.requestedPermissions = new String[] {"com.huawei.android.launcher.permission.CHANGE_BADGE"};
        assertTrue(HelloProvider.reportsCounts(p));
    }

    private void install(String pkg) {
        android.content.pm.PackageInfo p = new android.content.pm.PackageInfo();
        p.packageName = pkg;
        p.applicationInfo = new android.content.pm.ApplicationInfo();
        p.applicationInfo.packageName = pkg;
        shadowOf(c.getPackageManager()).installPackage(p);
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
