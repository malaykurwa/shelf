package dev.malay.shelf;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.graphics.Point;
import android.graphics.Rect;
import android.view.accessibility.AccessibilityNodeInfo;

import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import androidx.test.uiautomator.By;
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
    }

    @After
    public void leaveClean() throws IOException {
        d.executeShellCommand("cmd uimode night no");
        d.pressBack();
        d.pressBack();
        d.pressHome();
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
        assertNotNull("undo offered", find(By.text("UNDO")));
        find(By.text("UNDO")).click();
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
        assertNotNull("settings dialog", find(By.text("Apply")));
        find(By.text("Cancel")).click();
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
    public void contactsPillIsAbsentWhileTheSettingIsOff() {
        Point p = new Point(d.getDisplayWidth() / 2, d.getDisplayHeight() / 2);
        d.swipe(p.x, p.y, p.x, p.y, 200); // ~1 s hold on empty space
        find(By.text("Settings")).click();
        UiObject2 box = find(By.text("Search contacts"));
        if (box.isChecked()) box.click();
        find(By.text("Cancel")).click();
        assertTrue("dialog closed", d.wait(Until.gone(By.text("Search contacts")), WAIT));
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
        Point to = new Point(d.getDisplayWidth() / 2, d.getDisplayHeight() * 2 / 3);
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

    // ---- helpers ----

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
