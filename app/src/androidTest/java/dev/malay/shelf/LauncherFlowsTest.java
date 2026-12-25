package dev.malay.shelf;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.content.Intent;
import android.content.pm.ShortcutInfo;
import android.content.pm.ShortcutManager;
import android.graphics.drawable.Icon;
import android.net.Uri;
import android.graphics.Point;
import android.graphics.Rect;
import android.view.accessibility.AccessibilityNodeInfo;

import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import androidx.test.uiautomator.By;
import androidx.test.uiautomator.Direction;
import androidx.test.uiautomator.BySelector;
import androidx.test.uiautomator.UiDevice;
import androidx.test.uiautomator.UiObject2;
import androidx.test.uiautomator.Until;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.io.IOException;
import java.util.regex.Pattern;

/**
 * End-to-end flows from docs/TESTING.md, driven through the real launcher as the home app.
 * Each test starts from Home and leaves the drawer closed; none depends on the exact layout.
 */
@RunWith(AndroidJUnit4.class)
public class LauncherFlowsTest {
    private static final String PKG = "dev.malay.shelf";
    private static final long WAIT = 5000;

    private UiDevice d;

    @Before
    public void goHome() throws IOException {
        d = UiDevice.getInstance(InstrumentationRegistry.getInstrumentation());
        d.executeShellCommand("cmd package set-home-activity " + PKG + "/.LauncherActivity");
        d.executeShellCommand("settings put secure stylus_handwriting_enabled 0");
        d.pressHome();
        assertTrue("launcher shows", d.wait(Until.hasObject(By.pkg(PKG).depth(0)), WAIT));
        dismissCrashReport();
        if (d.hasObject(By.text("Welcome to Shelf"))) find(By.text("Skip")).click(); // first run on cleared data
        if (d.hasObject(By.text("What\u2019s new"))) find(By.text("Done")).click(); // first launch of an updated build
    }

    @After
    public void leaveClean() throws IOException {
        d.executeShellCommand("cmd uimode night no");
        d.pressBack();
        d.pressBack();
        d.pressHome();
    }

    @Test
    public void welcomeTourWalksThroughAndStaysOut() {
        Point p = new Point(d.getDisplayWidth() / 2, d.getDisplayHeight() / 2);
        d.swipe(p.x, p.y, p.x, p.y, 200);
        find(By.text("Settings")).click();
        find(By.scrollable(true)).scrollUntil(Direction.DOWN, Until.findObject(By.text("Welcome tour"))).click();
        assertTrue("welcome shows", d.wait(Until.hasObject(By.text("Welcome to Shelf")), WAIT));
        find(By.text("Next")).click();
        assertTrue("moves show", d.wait(Until.hasObject(By.text("Three moves")), WAIT));
        find(By.text("Next")).click();
        assertTrue("set-up shows", d.wait(Until.hasObject(By.text("Make it yours")), WAIT));
        find(By.text("Start")).click();
        assertTrue("home again", d.wait(Until.gone(By.text("Make it yours")), WAIT));
        assertNotNull("Phone is in the dock", find(By.desc("Phone")));
    }

    @Test
    public void lockedLayoutKeepsIconsInPlace() {
        Point p = new Point(d.getDisplayWidth() / 2, d.getDisplayHeight() / 2);
        d.swipe(p.x, p.y, p.x, p.y, 200);
        find(By.text("Lock layout")).click();
        find(By.desc("Phone")).click(900);
        assertTrue("App info stays reachable while locked", d.wait(Until.hasObject(By.desc("App info")), WAIT));
        assertFalse("nothing that moves or removes it", d.hasObject(By.desc("Remove")) || d.hasObject(By.desc("Add to dock")));
        d.pressBack();
        d.swipe(p.x, p.y, p.x, p.y, 200);
        find(By.text("Unlock layout")).click();
        find(By.desc("Phone")).click(900);
        assertTrue("menu again once unlocked", d.wait(Until.hasObject(By.desc("Remove")), WAIT));
        d.pressBack();
    }

    @Test
    public void whatsNewOpensFromSettingsAndCloses() {
        Point p = new Point(d.getDisplayWidth() / 2, d.getDisplayHeight() / 2);
        d.swipe(p.x, p.y, p.x, p.y, 200);
        find(By.text("Settings")).click();
        find(By.scrollable(true)).scrollUntil(Direction.DOWN, Until.findObject(By.text("What\u2019s new"))).click();
        assertTrue("news shows", d.wait(Until.hasObject(By.text("Full release log")), WAIT));
        find(By.text("Done")).click();
        assertTrue("home again", d.wait(Until.gone(By.text("Done")), WAIT));
    }

    @Test
    public void releaseLogListsEveryVersion() {
        Point p = new Point(d.getDisplayWidth() / 2, d.getDisplayHeight() / 2);
        d.swipe(p.x, p.y, p.x, p.y, 200);
        find(By.text("Settings")).click();
        find(By.scrollable(true)).scrollUntil(Direction.DOWN, Until.findObject(By.text("Release log"))).click();
        assertTrue("log shows", d.wait(Until.hasObject(By.text("Release log").clazz("android.widget.TextView")), WAIT));
        assertNotNull("0.4.0 is in it", find(By.scrollable(true)).scrollUntil(Direction.DOWN, Until.findObject(By.textContains("0.4.0"))));
        find(By.text("Done")).click();
    }

    @Test
    public void homeShowsDockApps() {
        assertNotNull("Phone is in the dock", find(By.desc("Phone")));
    }

    @Test
    public void swipeUpOpensDrawerAndBackClosesIt() {
        openDrawer();
        d.pressBack();
        assertTrue("drawer closed", d.wait(Until.gone(By.text("Search apps")), WAIT));
    }

    @Test
    public void swipeUpInTheDrawerGoesHome() {
        openDrawer();
        // the emulator's apps fit on one screen, so the list is already at its end
        int x = d.getDisplayWidth() / 2, h = d.getDisplayHeight();
        d.swipe(x, h * 3 / 4, x, h / 4, 20);
        awaitHome();
    }

    @Test
    public void searchFiltersTheDrawer() {
        openDrawer();
        find(By.text("Search apps")).setText("chro");
        assertTrue("Chrome matches", d.wait(Until.hasObject(By.desc("Chrome")), WAIT));
        assertFalse("Clock is filtered out", d.hasObject(By.desc("Clock")));
    }

    @Test
    public void longPressAppShowsMenu() {
        UiObject2 phone = find(By.desc("Phone"));
        phone.click(900);
        assertTrue("menu shows App info", d.wait(Until.hasObject(By.desc("App info").pkg(PKG)), WAIT)
                || d.hasObject(By.text("App info")));
        d.pressBack();
    }

    @Test
    public void organizeCreatesNamedFolder() {
        openDrawer();
        find(By.desc("More options")).click();
        find(By.text("Organize apps")).click();
        assertNotNull("Done replaces the menu button", find(By.text("Done")));

        organizeGridApp(0).click();
        organizeGridApp(1).click();
        find(By.textStartsWith("+")).click();

        String name = "T" + (System.currentTimeMillis() % 100000);
        UiObject2 field = find(By.clazz("android.widget.EditText").text("Folder name"));
        field.setText(name);
        find(By.text("Create")).click();

        assertNotNull("new folder in the tray", find(By.desc(name)));
        assertNotNull("undo offered", find(By.text("Undo")));
        find(By.text("Undo")).click();
        assertTrue("undo removes it", d.wait(Until.gone(By.desc(name)), WAIT));
        find(By.text("Done")).click();
    }

    @Test
    public void folderNameIsReadableInLightAndDark() throws IOException {
        for (String mode : new String[]{"no", "yes"}) {
            d.executeShellCommand("cmd uimode night " + mode);
            d.waitForIdle();
            d.pressHome();
            openDrawer();
            find(By.desc("More options")).click();
            find(By.text("Organize apps")).click();
            organizeGridApp(0).click();
            find(By.textStartsWith("+")).click();
            UiObject2 field = find(By.clazz("android.widget.EditText").text("Folder name"));
            field.setText("Readable");
            assertTrue("dialog shows the typed name (" + mode + ")",
                    d.wait(Until.hasObject(By.text("Readable")), WAIT));
            find(By.text("Cancel")).click();
            d.pressBack(); // keyboard / selection prompt
            d.pressBack();
            d.pressBack();
        }
    }

    @Test
    public void settingsOpenFromEmptyHomeSpace() {
        Point p = new Point(d.getDisplayWidth() / 2, d.getDisplayHeight() / 2);
        d.swipe(p.x, p.y, p.x, p.y, 200); // ~1 s hold on empty space
        find(By.text("Settings")).click();
        assertNotNull("settings page", find(By.text("Home screen")));
        assertNotNull("each setting says what it does", find(By.text("Icons across each page.")));
        d.pressBack();
        assertTrue("Back closes it", d.wait(Until.gone(By.text("Home screen")), WAIT));
    }

    @Test
    public void darkModeSwitchKeepsLauncherAlive() throws IOException {
        d.executeShellCommand("cmd uimode night yes");
        assertTrue(d.wait(Until.hasObject(By.desc("Phone")), WAIT));
        openDrawer();
        d.pressBack();
        d.executeShellCommand("cmd uimode night no");
        assertTrue(d.wait(Until.hasObject(By.desc("Phone")), WAIT));
        assertFalse("no crash report", d.hasObject(By.textStartsWith("Shelf crashed")));
    }

    @Test
    public void pullDownOpensSearchAndFindsChrome() {
        openSearch();
        find(By.text(SEARCH_HINT)).setText("chro");
        assertNotNull("Chrome result", find(By.text("Chrome")));
    }

    @Test
    public void settingsScopeFindsWifi() {
        openSearch();
        find(By.text("Settings")).click();
        find(By.text(SEARCH_HINT)).setText("wifi");
        assertNotNull("Wi-Fi settings result", find(By.text("Wi-Fi")));
    }

    @Test
    public void searchCalculates() {
        openSearch();
        find(By.text(SEARCH_HINT)).setText("12*7+3");
        assertNotNull("calculator row", find(By.text("= 87")));
    }

    @Test
    public void backClosesSearchAndSwipeUpStillOpensDrawer() {
        openSearch();
        d.pressBack(); // the keyboard goes first
        if (d.hasObject(By.text(SEARCH_HINT))) d.pressBack();
        assertTrue("search closed", d.wait(Until.gone(By.text(SEARCH_HINT)), WAIT));
        openDrawer();
    }

    @Test
    public void searchShowsFiveRowsByDefault() {
        openSearch();
        find(By.text(SEARCH_HINT)).setText("a"); // matches far more than 5 apps and settings
        assertNotNull(find(By.textStartsWith("Search the web for")));
        // Every row has a subtitle naming its kind. The Settings pill shares that text, so subtract it.
        int rows = d.findObjects(By.text(java.util.regex.Pattern.compile("App|Settings|Web"))).size() - 1;
        assertEquals("rows shown", 5, rows);
    }

    @Test
    public void gearButtonOpensAndroidSettings() {
        openSearch();
        find(By.desc("Android settings")).click();
        assertTrue("Settings app in front", d.wait(Until.hasObject(By.pkg("com.android.settings").depth(0)), WAIT));
    }

    @Test
    public void secondSwipeDownOpensNotificationShade() throws IOException {
        openSearch();
        int w = d.getDisplayWidth(), h = d.getDisplayHeight();
        d.swipe(w / 2, h / 5, w / 2, h / 2, 20); // on the panel, above the keyboard
        assertTrue("search closed", d.wait(Until.gone(By.text(SEARCH_HINT)), WAIT));
        long end = System.currentTimeMillis() + WAIT;
        boolean shade = false;
        while (!shade && System.currentTimeMillis() < end) {
            shade = d.executeShellCommand("dumpsys window").matches("(?s).*mCurrentFocus=\\S+ \\S+ NotificationShade.*");
        }
        d.executeShellCommand("cmd statusbar collapse");
        assertTrue("notification shade has focus", shade);
    }

    @Test
    public void notificationsButtonOpensNotificationShade() throws IOException {
        openSearch();
        find(By.text("Notifications")).click();
        assertTrue("search closed", d.wait(Until.gone(By.text(SEARCH_HINT)), WAIT));
        long end = System.currentTimeMillis() + WAIT;
        boolean shade = false;
        while (!shade && System.currentTimeMillis() < end) {
            shade = d.executeShellCommand("dumpsys window").matches("(?s).*mCurrentFocus=\\S+ \\S+ NotificationShade.*");
        }
        d.executeShellCommand("cmd statusbar collapse");
        assertTrue("notification shade has focus", shade);
    }

    @Test
    public void contactsPillIsAbsentWhileTheSettingIsOff() {
        Point p = new Point(d.getDisplayWidth() / 2, d.getDisplayHeight() / 2);
        d.swipe(p.x, p.y, p.x, p.y, 200); // ~1 s hold on empty space
        find(By.text("Settings")).click();
        UiObject2 page = find(By.scrollable(true));
        UiObject2 box = page.scrollUntil(Direction.DOWN, Until.findObject(By.text("Search contacts")));
        assertNotNull("the contacts switch", box);
        if (box.isChecked()) box.click();
        d.pressBack();
        assertTrue("settings closed", d.wait(Until.gone(By.text("Search contacts")), WAIT));
        d.waitForIdle();
        openSearch();
        assertNotNull(find(By.text("Apps")));
        assertFalse("no Contacts pill", d.hasObject(By.text("Contacts")));
    }

    @Test
    public void widgetPickerGroupsWidgetsByAppWithSizes() {
        openWidgetPicker();
        assertNotNull("Calendar is listed", find(By.text("Calendar")));

        find(By.text("Clock")).click(); // the Clock app's section opens
        Pattern size = Pattern.compile("\\d+ \u00D7 \\d+");
        UiObject2 card = find(By.desc(Pattern.compile("Analog, \\d+ \u00D7 \\d+")));
        assertNotNull("the default size chip is selected", card.findObject(By.text(size).selected(true)));
        UiObject2 other = card.findObject(By.text(size).selected(false)); // the clock is resizable
        assertNotNull("Analog offers other sizes", other);
        String picked = other.getText();
        other.click();
        assertTrue("the card now adds at the picked size", d.wait(Until.hasObject(By.desc("Analog, " + picked)), WAIT));

        find(By.text("Search widgets")).setText("stopw");
        assertNotNull("Stopwatch matches", find(By.text("Stopwatch")));
        assertTrue("other apps are filtered out", d.wait(Until.gone(By.text("Calendar")), WAIT));

        d.pressBack();
        if (!d.wait(Until.gone(By.text("Widgets")), WAIT)) d.pressBack(); // the first Back may only hide the keyboard
        assertTrue("Back closes the picker", d.wait(Until.gone(By.text("Widgets")), WAIT));
        assertNotNull("home again", find(By.desc("Phone")));
    }

    @Test
    public void placedWidgetMovesByLongPressAndDrag() throws IOException {
        Rect before = addChromeSearchWidget().getVisibleBounds();
        // hold on the widget's own search box (it takes taps), then drag it two rows down
        Point from = new Point(before.centerX(), before.centerY());
        Point to = new Point(before.centerX(), before.centerY() + before.height());
        d.swipe(new Point[]{from, from, to, to}, 60);
        assertTrue("the drag did not open Chrome", d.wait(Until.hasObject(By.desc("Phone").pkg(PKG)), WAIT));
        assertTrue("widget moved down", topReaches("Chrome search", before.bottom - 4));
        removeWidget("Chrome search");
    }

    @Test
    public void pickedWidgetLandsWhereItIsDropped() throws IOException {
        Rect card = findChromeSearchCard().getVisibleBounds();
        Point from = new Point(card.centerX(), card.centerY());
        // mid-screen: the default layout fills the bottom row, where a two-row widget cannot land
        Point to = new Point(d.getDisplayWidth() / 2, d.getDisplayHeight() / 2);
        d.swipe(new Point[]{from, from, to, to}, 60); // hold the card, drag it over the home screen, let go
        assertTrue("picker went away", d.wait(Until.gone(By.text("Widgets")), WAIT));
        awaitHome();
        Rect placed = find(By.desc("Chrome search")).getVisibleBounds();
        assertTrue("the widget covers the drop point: " + placed, placed.contains(to.x, to.y));
        removeWidget("Chrome search");
    }

    @Test
    public void resizeHandleWidensAWidget() throws IOException {
        Rect before = addChromeSearchWidget().getVisibleBounds();
        find(By.desc("Chrome search")).longClick();
        find(By.desc("Resize")).click();
        Rect h = find(By.desc("Resize right edge")).getVisibleBounds();
        int cell = before.width() / 4; // Chrome's search bar is added 4 cells wide
        Point from = new Point(h.centerX(), h.centerY()), to = new Point(h.centerX() + cell, h.centerY());
        d.swipe(new Point[]{from, to, to}, 20);
        d.pressBack(); // keeps the new size
        assertTrue("the frame closed", d.wait(Until.gone(By.desc("Resize right edge")), WAIT));
        long end = System.currentTimeMillis() + WAIT;
        int width = 0;
        while (System.currentTimeMillis() < end && width <= before.width()) {
            UiObject2 w = d.findObject(By.desc("Chrome search"));
            if (w != null) width = w.getVisibleBounds().width();
            d.waitForIdle();
        }
        assertTrue("one cell wider: " + before.width() + " -> " + width, width > before.width() + cell / 2);
        removeWidget("Chrome search");
    }

    @Test
    public void draggedAppShortcutBecomesAnIcon() {
        awaitHome();
        Point chrome = find(By.desc("Chrome")).getVisibleCenter();
        d.swipe(chrome.x, chrome.y, chrome.x, chrome.y, 200); // hold: Chrome's menu
        Point row = find(By.text("New tab")).getVisibleCenter();
        Point to = new Point(d.getDisplayWidth() / 2, d.getDisplayHeight() / 2);
        d.swipe(new Point[]{row, row, to, to}, 60); // hold the row, carry it to the home screen
        awaitHome();
        assertNotNull("New tab is on the home screen", find(By.desc("New tab")));
        removeIcon("New tab");
    }

    @Test
    public void appsPinRequestAddsAnIconToHome() {
        awaitHome();
        Context app = InstrumentationRegistry.getInstrumentation().getTargetContext();
        ShortcutInfo s = new ShortcutInfo.Builder(app, "flow")
                .setShortLabel("Pinned flow")
                .setIcon(Icon.createWithResource(app, android.R.drawable.star_big_on))
                .setIntent(new Intent(Intent.ACTION_VIEW, Uri.parse("https://example.com")))
                .build();
        assertTrue("Android offers pinning", app.getSystemService(ShortcutManager.class).requestPinShortcut(s, null));
        assertNotNull("Shelf asks first", find(By.text("Add to Home screen?")));
        find(By.text("Add")).click();
        awaitHome();
        assertNotNull("the icon is on the home screen", find(By.desc("Pinned flow")));
        ShortcutInfo renamed = new ShortcutInfo.Builder(app, "flow").setShortLabel("Renamed flow").build();
        assertTrue(app.getSystemService(ShortcutManager.class).updateShortcuts(java.util.List.of(renamed)));
        assertNotNull("the app's new label shows", find(By.desc("Renamed flow")));
        removeIcon("Renamed flow");
    }

    @Test
    public void removedIconComesBackWithUndo() {
        awaitHome();
        Context app = InstrumentationRegistry.getInstrumentation().getTargetContext();
        ShortcutInfo s = new ShortcutInfo.Builder(app, "undo")
                .setShortLabel("Undo flow")
                .setIcon(Icon.createWithResource(app, android.R.drawable.star_big_on))
                .setIntent(new Intent(Intent.ACTION_VIEW, Uri.parse("https://example.com")))
                .build();
        assertTrue(app.getSystemService(ShortcutManager.class).requestPinShortcut(s, null));
        find(By.text("Add")).click();
        awaitHome();
        removeIcon("Undo flow");
        find(By.text("Undo")).click();
        assertNotNull("Undo puts the icon back", find(By.desc("Undo flow")));
        removeIcon("Undo flow");
        assertTrue("the bar goes away by itself", d.wait(Until.gone(By.text("Undo")), 12000));
    }

    @Test
    public void searchDoesPercentagesAndForgivesATypo() {
        openSearch();
        find(By.text(SEARCH_HINT)).setText("80+20%");
        assertNotNull("percentage of the first number", find(By.text("= 96")));
        UiObject2 field = find(By.clazz("android.widget.EditText"));
        field.setText("chorme");
        assertNotNull("one swapped pair still finds Chrome", find(By.text("Chrome")));
    }

    @Test
    public void hiddenAppLeavesTheDrawerButNotSearch() {
        openDrawer();
        Point p = find(By.desc("Clock")).getVisibleCenter();
        d.swipe(p.x, p.y, p.x, p.y, 200);
        find(By.desc("Hide")).click();
        assertTrue("gone from the drawer", d.wait(Until.gone(By.desc("Clock")), WAIT));
        find(By.text("Undo")).click();
        assertNotNull("undo puts it back", find(By.desc("Clock")));
        p = find(By.desc("Clock")).getVisibleCenter();
        d.swipe(p.x, p.y, p.x, p.y, 200);
        find(By.desc("Hide")).click();
        assertTrue(d.wait(Until.gone(By.text("Undo")), 12000));
        d.pressBack();
        awaitHome();
        openSearch();
        find(By.clazz("android.widget.EditText")).setText("clock");
        assertNotNull("search still finds it", find(By.text("App")));
        d.pressBack(); // keyboard
        d.pressBack();
        awaitHome();
        // put it back for the other tests: Settings > Hidden apps
        Point q = new Point(d.getDisplayWidth() / 2, d.getDisplayHeight() / 2);
        d.swipe(q.x, q.y, q.x, q.y, 200);
        find(By.text("Settings")).click();
        UiObject2 row = find(By.scrollable(true)).scrollUntil(Direction.DOWN, Until.findObject(By.text("Hidden apps")));
        assertNotNull("the Hidden apps row", row);
        row.click();
        find(By.desc("Show Clock")).click();
        assertTrue("the row goes when nothing is hidden", d.wait(Until.gone(By.text("Hidden apps")), WAIT));
        d.pressBack();
    }

    @Test
    public void holdingASearchResultAddsItToHome() {
        openSearch();
        find(By.clazz("android.widget.EditText")).setText("calendar");
        UiObject2 row = find(By.text("Calendar"));
        Point p = row.getVisibleCenter();
        d.swipe(p.x, p.y, p.x, p.y, 200);
        find(By.text("Add to Home")).click();
        awaitHome();
        assertNotNull("the icon is on the home screen", find(By.desc("Calendar")));
        removeIcon("Calendar");
    }

    @Test
    public void renamedShortcutKeepsItsOwnName() {
        Context app = InstrumentationRegistry.getInstrumentation().getTargetContext();
        ShortcutInfo s = new ShortcutInfo.Builder(app, "rename")
                .setShortLabel("Rename flow")
                .setIcon(Icon.createWithResource(app, android.R.drawable.star_big_on))
                .setIntent(new Intent(Intent.ACTION_VIEW, Uri.parse("https://example.com")))
                .build();
        assertTrue(app.getSystemService(ShortcutManager.class).requestPinShortcut(s, null));
        find(By.text("Add")).click();
        awaitHome();
        Point p = find(By.desc("Rename flow")).getVisibleCenter();
        d.swipe(p.x, p.y, p.x, p.y, 200);
        find(By.desc("Rename")).click();
        find(By.clazz("android.widget.EditText")).setText("My own name");
        find(By.clazz("android.widget.Button").text("Rename")).click(); // the dialog's title says Rename too
        assertNotNull("the new name shows", find(By.desc("My own name")));
        ShortcutInfo again = new ShortcutInfo.Builder(app, "rename").setShortLabel("App changed it").build();
        assertTrue(app.getSystemService(ShortcutManager.class).updateShortcuts(java.util.List.of(again)));
        d.waitForIdle();
        assertNotNull("the app cannot take it back", find(By.desc("My own name")));
        removeIcon("My own name");
    }

    @Test
    public void draggingOnAfterTheHomeMenuOpensDoesNothingElse() {
        awaitHome();
        Point from = new Point(d.getDisplayWidth() / 2, d.getDisplayHeight() / 2);
        Point to = new Point(from.x, d.getDisplayHeight() / 6);
        d.swipe(new Point[]{from, from, to}, 200); // ~1 s hold, then up without letting go
        assertNotNull("the menu stays", find(By.text("Add page")));
        d.waitForIdle();
        assertFalse("the drawer did not open under it", d.hasObject(By.text("Search apps")));
        d.pressBack();
    }

    @Test
    public void swipeUpFromAnEmptyDockSlotOpensTheDrawer() {
        awaitHome();
        Point slot = find(By.desc("Camera")).getVisibleCenter();
        removeIcon("Camera");
        d.swipe(slot.x, slot.y, slot.x, d.getDisplayHeight() / 2, 20);
        assertNotNull("drawer open", find(By.text("Search apps")));
        d.pressBack();
        awaitHome();
        find(By.text("Undo")).click();
        assertNotNull("Camera is back", find(By.desc("Camera")));
    }

    @Test
    public void widgetWithNoRoomOnAnyPageWaitsOnANewOne() {
        openWidgetPicker();
        find(By.text("Search widgets")).setText("analog");
        find(By.desc(Pattern.compile("Analog, .*"))).findObject(By.text(Pattern.compile("5 \u00D7 6"))).click(); // the whole grid
        find(By.desc("Analog, 5 \u00D7 6")).click();
        assertTrue("picker went away", d.wait(Until.gone(By.text("Widgets")), WAIT));
        awaitHome();
        assertFalse("the new page is in view, not the one with icons", d.hasObject(By.desc("Clock")));
        d.pressBack();
        assertNotNull("Back returns to the picker", find(By.text("Widgets")));
        d.pressHome();
        assertNotNull("the first page again", find(By.desc("Clock")));
    }

    @Test
    public void iconSizeAppliesWithoutATouch() {
        Point p = new Point(d.getDisplayWidth() / 2, d.getDisplayHeight() / 2);
        d.swipe(p.x, p.y, p.x, p.y, 200);
        find(By.text("Settings")).click();
        assertNotNull(find(By.scrollable(true)).scrollUntil(Direction.DOWN, Until.findObject(By.desc("Icon size"))));
        assertEquals("105% is saved", 105, iconPctAfterSetting(7)); // steps of 5 from 70
        assertEquals("back to normal", 100, iconPctAfterSetting(6));
        d.pressBack();
    }

    @Test
    public void secondDrawerReorderKeepsTheFirst() {
        openDrawer();
        dragInDrawer("YouTube", "Chrome");
        assertEquals("YouTube is just before Chrome", drawerIndex("Chrome") - 1, drawerIndex("YouTube"));
        dragInDrawer("Photos", "Files");
        assertEquals("Photos is just before Files", drawerIndex("Files") - 1, drawerIndex("Photos"));
        assertEquals("YouTube stayed", drawerIndex("Chrome") - 1, drawerIndex("YouTube"));
        find(By.desc("More options")).click();
        find(By.textStartsWith("Sort A")).click(); // back to automatic for the other tests
        d.pressBack();
    }

    // ---- helpers ----

    /** Carries a drawer app to the left edge of another, which puts it before that one. */
    private void dragInDrawer(String app, String target) {
        Point from = find(By.desc(app)).getVisibleCenter();
        Rect cell = find(By.desc(target)).getVisibleBounds();
        Point to = new Point(cell.left + cell.width() / 25, cell.centerY()); // past the merge zone, which grows on hover
        d.swipe(new Point[]{from, from, to, to}, 60);
        d.waitForIdle();
    }

    private int drawerIndex(String app) {
        java.util.List<UiObject2> cells = find(By.clazz("android.widget.GridView")).getChildren();
        for (int i = 0; i < cells.size(); i++) if (app.equals(cells.get(i).getContentDescription())) return i;
        return -1;
    }

    /** Moves the Icon size slider the way TalkBack does and returns what was saved. */
    private int iconPctAfterSetting(int progress) {
        AccessibilityNodeInfo root = InstrumentationRegistry.getInstrumentation().getUiAutomation().getRootInActiveWindow();
        android.os.Bundle to = new android.os.Bundle();
        to.putFloat(AccessibilityNodeInfo.ACTION_ARGUMENT_PROGRESS_VALUE, progress);
        for (AccessibilityNodeInfo n : root.findAccessibilityNodeInfosByText("Icon size")) {
            if ("android.widget.SeekBar".contentEquals(n.getClassName())) {
                assertTrue(n.performAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_SET_PROGRESS.getId(), to));
            }
        }
        InstrumentationRegistry.getInstrumentation().waitForIdleSync();
        return InstrumentationRegistry.getInstrumentation().getTargetContext()
                .getSharedPreferences("prefs", Context.MODE_PRIVATE).getInt("iconPct", 100);
    }

    private void removeIcon(String desc) {
        Point p = find(By.desc(desc)).getVisibleCenter();
        d.swipe(p.x, p.y, p.x, p.y, 200);
        find(By.desc("Remove")).click();
        assertTrue("icon removed", d.wait(Until.gone(By.desc(desc)), WAIT));
    }

    private void openWidgetPicker() {
        awaitHome();
        Point p = new Point(d.getDisplayWidth() / 2, d.getDisplayHeight() / 2);
        d.swipe(p.x, p.y, p.x, p.y, 200); // ~1 s hold on empty space
        find(By.text("Widgets")).click();
        assertNotNull("picker open", find(By.text("Search widgets")));
    }

    /**
     * Adds Chrome's search bar (no setup screen) through the picker card's TalkBack action "Add to
     * first free spot", and returns it on the home screen.
     */
    private UiObject2 addChromeSearchWidget() throws IOException {
        findChromeSearchCard();
        assertTrue("the card offers adding without a drag", performCustomAction("Chrome search, ", "Add to first free spot"));
        assertTrue("picker closed", d.wait(Until.gone(By.text("Widgets")), WAIT));
        awaitHome(); // the page is rebuilt with the new widget
        return find(By.desc("Chrome search"));
    }

    private UiObject2 findChromeSearchCard() throws IOException {
        d.executeShellCommand("appwidget grantbind --package " + PKG + " --user 0");
        openWidgetPicker();
        find(By.text("Search widgets")).setText("chrome search");
        return find(By.desc(Pattern.compile("Chrome search, \\d+ \u00D7 \\d+")));
    }

    /** Runs the accessibility action labelled {@code label} on the node whose description starts with {@code desc}. */
    private boolean performCustomAction(String desc, String label) {
        AccessibilityNodeInfo root = InstrumentationRegistry.getInstrumentation().getUiAutomation().getRootInActiveWindow();
        for (AccessibilityNodeInfo n : root.findAccessibilityNodeInfosByText(desc)) {
            for (AccessibilityNodeInfo.AccessibilityAction a : n.getActionList()) {
                if (label.contentEquals(a.getLabel() == null ? "" : a.getLabel())) return n.performAction(a.getId());
            }
        }
        return false;
    }

    private void removeWidget(String desc) {
        find(By.desc(desc)).longClick();
        find(By.desc("Remove")).click();
        assertTrue("widget removed", d.wait(Until.gone(By.desc(desc)), WAIT));
    }

    /** Waits until the element's top edge is at or below {@code y} (after a drop the page is rebuilt). */
    private boolean topReaches(String desc, int y) {
        long end = System.currentTimeMillis() + WAIT;
        while (System.currentTimeMillis() < end) {
            UiObject2 o = d.findObject(By.desc(desc));
            if (o != null && o.getVisibleBounds().top >= y) return true;
            d.waitForIdle();
        }
        return false;
    }

    private static final String SEARCH_HINT = "Search apps and settings";

    private void openSearch() {
        awaitHome();
        int w = d.getDisplayWidth(), h = d.getDisplayHeight();
        d.swipe(w / 2, h / 6, w / 2, h * 2 / 3, 20);
        assertNotNull("search open", find(By.text(SEARCH_HINT)));
    }

    private void openDrawer() {
        awaitHome();
        int w = d.getDisplayWidth(), h = d.getDisplayHeight();
        d.swipe(w / 2, h * 2 / 3, w / 2, h / 6, 20);
        assertNotNull("drawer open", find(By.text("Search apps")));
    }

    /**
     * Home is settled: Shelf is in front, the dock shows and the UI is idle. A swipe sent while the
     * launcher is still returning from another app or rebuilding after a theme switch is dropped.
     */
    private void awaitHome() {
        assertTrue("home ready", d.wait(Until.hasObject(By.desc("Phone").pkg(PKG)), WAIT));
        d.waitForIdle();
    }

    /** The n-th app in the Organize grid (apps not yet in a folder), whatever the current layout is. */
    private UiObject2 organizeGridApp(int n) {
        UiObject2 grid = find(By.clazz("android.widget.GridView"));
        assertTrue("at least " + (n + 1) + " unfiled apps", grid.getChildCount() > n);
        return grid.getChildren().get(n);
    }

    private UiObject2 find(BySelector s) {
        UiObject2 o = d.wait(Until.findObject(s), WAIT);
        assertNotNull("not found: " + s, o);
        return o;
    }

    private void dismissCrashReport() {
        assertEquals("a previous crash report is showing", false, d.hasObject(By.textStartsWith("Shelf crashed")));
    }
}
