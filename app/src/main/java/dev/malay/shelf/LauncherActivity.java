package dev.malay.shelf;

import android.app.Activity;
import android.app.ActivityOptions;
import android.appwidget.AppWidgetProviderInfo;
import android.content.Intent;
import android.content.IntentSender;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Rect;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import java.util.Collections;
import java.util.List;
import java.util.Comparator;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.provider.Settings;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.view.WindowInsetsAnimation;
import android.view.WindowInsetsController;
import android.view.WindowManager;
import android.view.animation.DecelerateInterpolator;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.HashMap;

/**
 * The home screen. Swipe between pages, swipe up for the app drawer, long-press an icon to
 * drag it; drop it on another app to make a folder (like One UI), on a folder to add to it.
 */
public class LauncherActivity extends Activity {
    /** Grid sizes (user settings; see {@link SettingsView}). */
    int cols = 5, rows = 6, dockCols = 5, drawerCols = 5;
    float iconScale = 1f;

    private static final int FROM_HOME = 0, FROM_DOCK = 1, FROM_FOLDER = 2, FROM_DRAWER = 3, FROM_DFOLDER = 4, FROM_DFENTRY = 5, FROM_WIDGET = 6, FROM_PICKER = 7, FROM_SHORTCUT = 8, FROM_PRIVATE = 9;
    private static final int T_NONE = 0, T_CELL = 1, T_DOCK = 2, T_FOLDER = 3,
            T_DRAWER = 4;

    Store store;
    Apps apps;
    float iconSize;

    private final Handler ui = new Handler(Looper.getMainLooper());
    private FrameLayout root;
    private LinearLayout home;
    PagedView pager;
    PageDots dots;
    private SwipeUpLayout dockWrap;
    private CellLayout dock;
    AppDrawer drawer;
    private FolderPopup folderPopup;
    private SpotlightView spotlight;
    WidgetPicker widgetPicker;
    WidgetResizeFrame resizeFrame;
    /** The Settings dialog's "Search contacts" box while the dialog is up (the permission answer unticks it). */
    android.widget.CompoundButton contactsBox;
    private SettingsView settings;
    private WelcomeView welcome;
    /** Home icons and widgets cannot be moved or removed (Settings > Lock layout). */
    boolean layoutLocked;
    static final String LOCK_PREF = "layoutLocked";
    private boolean firstRun;
    private TextView homePill;
    private boolean overPill;
    private GlassMenu menu;
    int insetTop, insetBottom;
    private boolean drawerOpen;

    private static final int REQ_CONTACTS = 75, REQ_BACKUP = 76, REQ_RESTORE = 77;
    static final String THEMED_PREF = "themedIcons";
    Widgets widgets;
    private UndoBar undoBar;
    /** The layout right after the change the bar can undo; if it differs, the chance is over. */
    private String undoAfter;
    private AppWidgetProviderInfo placingInfo;
    /** The pinned shortcuts Android was last told about. */
    private HashMap<String, java.util.TreeSet<String>> pinned;

    // drag state
    boolean dragging;
    private boolean dragExtraPage, mergeReady;
    /** The finger has left the spot where the drag began. Until then it is a hold, which only shows the menu. */
    private boolean dragMoved;
    Item dragItem;
    private int dragFrom;
    private ImageView proxy;
    private int proxyW, proxyH;
    private float flipX, flipY;
    private boolean flipped;
    private int dReorderPos = -1;
    private boolean dReorderAfter;
    private View dropOutline;
    private GradientDrawable outlineBg;
    private int insL, insR;
    private boolean lastDark;
    private float lastFontScale;
    private int lastDensity;
    private android.os.LocaleList lastLocales;
    private float lastX, lastY, dragStartX, dragStartY;
    private int tKind, tPage, tX, tY, tIndex;
    private Object trayTarget;
    private int drawerHoverPos = -1;
    private View drawerHoverView;
    private boolean drawerMergeReady;
    private long hoverKey = -1;
    private Item hoverOcc;
    private IconView hoverView;
    private int edgeDir;
    private long pendingFolder;

    // ------------------------------------------------------------------------------------
    // lifecycle
    // ------------------------------------------------------------------------------------

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        getOnBackInvokedDispatcher().registerOnBackInvokedCallback(
                android.window.OnBackInvokedDispatcher.PRIORITY_DEFAULT, onBack);
        // Crash reporter: remember the stack trace and show it on screen instead of looping.
        final java.io.File crashFile = new java.io.File(getFilesDir(), "crash.txt");
        CrashScreen.record(crashFile);
        if (crashFile.exists()) {
            CrashScreen.show(this, crashFile);
            return;
        }
        try {
            init();
        } catch (Throwable t) {
            U.warn(t);
            CrashScreen.save(crashFile, t);
            CrashScreen.show(this, crashFile);
        }
    }

    private void init() {
        getWindow().setDecorFitsSystemWindows(false);
        getWindow().setNavigationBarContrastEnforced(false);
        WindowManager.LayoutParams wlp = getWindow().getAttributes();
        wlp.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS;
        getWindow().setAttributes(wlp);
        loadSettings();
        widgets = new Widgets(this);
        store = new Store(getSharedPreferences("layout", MODE_PRIVATE));
        store.namer = new Store.Namer() {
            @Override public String name(AppKey a, AppKey b) {
                Apps.App x = apps.get(a), y = apps.get(b);
                return x == null || y == null ? FolderNames.DEFAULT : FolderNames.suggest(x.category, y.category);
            }
        };
        DotService.showCount = getSharedPreferences("prefs", MODE_PRIVATE).getBoolean(DotService.COUNT_PREF, false);
        apps = new Apps(this);
        apps.themed = getSharedPreferences("prefs", MODE_PRIVATE).getBoolean(THEMED_PREF, false);
        apps.reload();
        firstRun = store.fresh;
        if (store.fresh) populateDefaults(); else pruneMissing();
        store.fitToGrid(cols, rows, dockCols);

        buildUi();
        drawer.rebuild();
        rebind();
        lastDark = Th.dark(this);
        lastFontScale = getResources().getConfiguration().fontScale;
        lastDensity = getResources().getConfiguration().densityDpi;
        lastLocales = systemLocales();
        widgets.restorePending();

        apps.listen(new Apps.Listener() {
            @Override public void onChanged() {
                apps.reload();
                pruneDeletedProfiles();
                rebind();
            }

            @Override public void onRemoved(String pkg, long user) {
                apps.reload();
                widgets.release(store.removePackage(pkg, user));
                store.save();
                rebind();
            }

            @Override public void onShortcuts(String pkg) {
                if (!store.pinnedShortcuts().containsKey(pkg)) return;
                apps.forgetShortcuts();
                // only labels and icons can differ: a rebuild would recreate every page and widget
                refreshShortcutIcons(root, pkg);
                folderPopup.refresh();
            }
        }, ui);
        DotService.onChange = dotsChanged;
    }

    /** A work profile or private space was deleted: its icons and widgets go with it. */
    private void pruneDeletedProfiles() {
        java.util.HashSet<Long> gone = new java.util.HashSet<>();
        for (Item i : store.items) if (i.user != 0 && !apps.exists(i.user)) gone.add(i.user);
        if (gone.isEmpty()) return;
        for (long user : gone) widgets.release(store.removeUser(user));
        store.save();
    }

    /** Back on screen: pick up anything added from another app's "Add to Home screen". */
    @Override
    protected void onResume() {
        super.onResume();
        if (settings != null) settings.refresh(); // back from a screen that changed something
        if (welcome != null) welcome.refresh();
        DotService.resync(this); // a missed notification event must not leave a stale count
        if (pager != null && !PinInbox.isEmpty(this)) rebind();
    }

    /** Turns pin requests (see {@link PinActivity}) into items. Called only from here: one writer. */
    private void takePins() {
        ArrayList<PinInbox.Pin> pins = PinInbox.take(this);
        if (pins.isEmpty()) return;
        int page = pager == null ? 0 : pager.getCurrentPage();
        for (PinInbox.Pin p : pins) {
            if (apps.isPrivate(p.user)) { // private space apps are never saved in the layout
                if (p.widget != null) widgets.delete(p.widgetId);
                continue;
            }
            if (p.widget == null) {
                Item it = store.newShortcut(p.pkg, p.id, p.user, p.label);
                if (store.place(it, Item.DESKTOP, page, 0, 0, false, cols, rows, dockCols) == Store.FAILED) {
                    Toast.makeText(this, "No room on the home screen", Toast.LENGTH_SHORT).show();
                }
            } else {
                AppWidgetProviderInfo info = widgets.info(p.widgetId);
                if (info == null) {
                    widgets.delete(p.widgetId);
                    continue;
                }
                int[] sp = widgets.spansFor(info);
                Item w = store.newWidget(p.widget, p.user, p.widgetId, sp[0], sp[1]);
                if (!store.placeWidget(w, page, cols, rows)) widgets.delete(p.widgetId);
            }
        }
        store.normalize();
        store.save();
    }

    /** Notification dots changed: redraw the icons that are showing, without rebuilding them. */
    private final Runnable dotsChanged = this::redrawDots;

    private void redrawDots() {
        if (root != null) redrawIcons(root);
    }

    private static void redrawIcons(View v) {
        if (v instanceof IconView) v.invalidate();
        if (!(v instanceof ViewGroup)) return;
        ViewGroup g = (ViewGroup) v;
        for (int i = 0; i < g.getChildCount(); i++) redrawIcons(g.getChildAt(i));
    }

    /** Redraws what one app's shortcuts appear on: their own icons, and folders holding them. */
    private void refreshShortcutIcons(View v, String pkg) {
        if (v instanceof IconView) {
            IconView icon = (IconView) v;
            Item it = icon.item;
            if (it == null) return;
            if (it.type == Item.FOLDER) {
                for (String k : dotKeys(store.children(it.id))) {
                    if (k.equals(pkg)) {
                        icon.bindFolder(it, previewFor(it));
                        return;
                    }
                }
            } else if (it.type == Item.SHORTCUT && AppKey.pkg(it.pkg, it.user).equals(pkg)) {
                Apps.Face f = apps.face(it);
                if (f != null) icon.bindApp(it, f.label, f.icon);
            }
        } else if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) refreshShortcutIcons(g.getChildAt(i), pkg);
        }
    }

    @Override
    protected void onStart() {
        super.onStart();
        if (widgets != null) widgets.startListening();
    }

    @Override
    protected void onStop() {
        if (widgets != null) widgets.stopListening();
        if (undoBar != null) undoBar.hide();
        super.onStop();
    }

    @Override
    protected void onDestroy() {
        if (apps != null) apps.stopListening();
        // a newer screen may already own the callback (recreate): leave it alone
        if (DotService.onChange == dotsChanged) DotService.onChange = null;
        super.onDestroy();
    }

    /** Home button pressed while we are already on top: back to a clean first page. */
    @Override
    protected void onNewIntent(Intent i) {
        super.onNewIntent(i);
        if (pager == null || !Intent.ACTION_MAIN.equals(i.getAction())) return;
        dismissMenu();
        settings.close();
        resizeFrame.finish();
        if (dragging) cancelDrag();
        folderPopup.close(true);
        spotlight.close();
        widgetPicker.close();
        if (drawerOpen) closeDrawer();
        pager.snapToPage(0);
    }

    /** Back closes the top-most thing; with nothing open a launcher stays put. */
    private final android.window.OnBackInvokedCallback onBack = new android.window.OnBackInvokedCallback() {
        @Override public void onBackInvoked() { handleBack(); }
    };

    void showWelcome() { settings.close(); welcome.open(); }

    void showNews() { settings.close(); welcome.openNews(); }

    void showLog() { settings.close(); welcome.openLog(); }

    private void handleBack() {
        if (pager == null) finish();
        else if (menu != null) dismissMenu();
        else if (welcome.isOpen()) welcome.back();
        else if (settings.isOpen()) settings.back();
        else if (resizeFrame.isOpen()) resizeFrame.finish();
        else if (dragging) cancelDrag();
        else if (spotlight.isOpen()) spotlight.close();
        else if (widgetPicker.isOpen()) widgetPicker.close();
        else if (folderPopup.isOpen()) folderPopup.close(true);
        else if (drawerOpen) { if (!drawer.onBack()) closeDrawer(); }
        else if (pager.getCurrentPage() != 0) pager.snapToPage(0);
    }

    // ------------------------------------------------------------------------------------
    // grid & icon size settings
    // ------------------------------------------------------------------------------------

    private static int clampInt(int v, int lo, int hi) {
        return Math.max(lo, Math.min(hi, v));
    }

    private void loadSettings() {
        android.content.SharedPreferences sp = getSharedPreferences("prefs", MODE_PRIVATE);
        setSizes(sp.getInt("homeCols", 5), sp.getInt("homeRows", 6), sp.getInt("drawerCols", 5), sp.getInt("iconPct", 100));
        layoutLocked = sp.getBoolean(LOCK_PREF, false);
    }

    /** The one place sizes are set, held to their limits: a backup file can carry any number. */
    private void setSizes(int c, int r, int dc, int pct) {
        cols = clampInt(c, 3, 6);
        rows = clampInt(r, 4, 8);
        drawerCols = clampInt(dc, 3, 7);
        iconScale = clampInt(pct, 70, 125) / 100f;
        dockCols = cols;
        iconSize = U.dp(this, 56) * iconScale;
    }

    void setLayoutLocked(boolean on) {
        layoutLocked = on;
        getSharedPreferences("prefs", MODE_PRIVATE).edit().putBoolean(LOCK_PREF, on).apply();
    }

    /**
     * A held icon or widget on a locked home screen does not lift. It still shows its menu, minus
     * what would change the layout, so shortcuts, App info and Uninstall stay reachable.
     */
    private void holdLocked(Item it, int from, View v) {
        cancelTouch(); // or letting go would also tap it
        if (!showItemMenu(it, from, screenRect(v))) {
            root.performHapticFeedback(android.view.HapticFeedbackConstants.REJECT);
            Toast.makeText(this, "Layout is locked. Unlock it in Settings.", Toast.LENGTH_SHORT).show();
        }
    }

    /** Takes effect at once, like "Search contacts". */
    void setThemedIcons(boolean on) {
        getSharedPreferences("prefs", MODE_PRIVATE).edit().putBoolean(THEMED_PREF, on).apply();
        apps.themed = on;
        apps.reload();
        rebind();
    }

    void setNotificationCount(boolean on) {
        getSharedPreferences("prefs", MODE_PRIVATE).edit().putBoolean(DotService.COUNT_PREF, on).apply();
        DotService.showCount = on;
        redrawDots();
    }

    void applyLayoutSettings(int c, int r, int dc, int pct, boolean searchBottom, int searchRows) {
        setSizes(c, r, dc, pct);
        getSharedPreferences("prefs", MODE_PRIVATE).edit().putInt("homeCols", cols).putInt("homeRows", rows)
                .putInt("drawerCols", drawerCols).putInt("iconPct", Math.round(iconScale * 100))
                .putInt(SpotlightView.ROWS_PREF, clampInt(searchRows, SpotlightView.ROWS_MIN, SpotlightView.ROWS_MAX)).apply();
        store.fitToGrid(cols, rows, dockCols); // icons outside the new grid move to the nearest free cell
        store.normalize();
        store.save();
        dock.cols = dockCols;
        ViewGroup.LayoutParams dl = dockWrap.getLayoutParams();
        dl.height = U.dp(this, 28 + 56 * iconScale);
        dockWrap.setLayoutParams(dl);
        drawer.setSearchBottom(searchBottom);
        drawer.applyColumns();
        rebind();
    }

    /** The quiet "more" menu next to the drawer's search box. */
    void showDrawerMenu(View anchor) {
        ArrayList<String> labels = new ArrayList<>();
        ArrayList<Runnable> acts = new ArrayList<>();
        labels.add("Organize apps");
        acts.add(new Runnable() { @Override public void run() { drawer.startOrganize(); } });
        labels.add("Sort A\u2013Z");
        acts.add(new Runnable() {
            @Override public void run() {
                store.sortDrawerAlphabetically(); // folders and apps, by name
                store.save();
                rebind();
                Toast.makeText(LauncherActivity.this, "Sorted A\u2013Z", Toast.LENGTH_SHORT).show();
            }
        });
        android.os.UserHandle work = apps.workProfile();
        if (work != null) {
            boolean paused = apps.isPaused(work);
            labels.add(paused ? "Turn on work apps" : "Pause work apps");
            acts.add(() -> setProfilePaused(work, !paused));
        }
        labels.add("Settings");
        acts.add(new Runnable() { @Override public void run() { settings.open(); } });
        showMenu(screenRect(anchor), labels.toArray(new String[0]), acts.toArray(new Runnable[0]));
    }

    void setProfilePaused(android.os.UserHandle u, boolean paused) {
        if (!apps.setPaused(u, paused)) {
            Toast.makeText(this, "Set Shelf as your home app first", Toast.LENGTH_SHORT).show();
        }
    }

    // ------------------------------------------------------------------------------------
    // first run / housekeeping
    // ------------------------------------------------------------------------------------

    private static Intent category(String category) {
        return new Intent(Intent.ACTION_MAIN).addCategory(category);
    }

    /** The app behind each intent (the user's default when there is one), without repeats. */
    private ArrayList<Apps.App> defaultApps(Intent... intents) {
        ArrayList<Apps.App> out = new ArrayList<>();
        for (Intent i : intents) {
            Apps.App a = apps.forIntent(i);
            if (a != null && !out.contains(a)) out.add(a);
        }
        return out;
    }

    private void populateDefaults() {
        // Ask the phone for its defaults, so a Galaxy or any other Android gets its own apps, not Google's
        ArrayList<Apps.App> docked = defaultApps(
                new Intent(Intent.ACTION_DIAL),
                new Intent(Intent.ACTION_SENDTO, android.net.Uri.parse("smsto:")),
                new Intent(Intent.ACTION_VIEW, android.net.Uri.parse("https://example.com")),
                new Intent(android.provider.MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA),
                category(Intent.CATEGORY_APP_MARKET),
                category(Intent.CATEGORY_APP_GALLERY)); // fills the last slot where there is no store
        while (docked.size() > dockCols) docked.remove(docked.size() - 1);
        int slot = Math.max(0, (dockCols - docked.size()) / 2); // centred
        for (Apps.App a : docked) {
            Item it = store.newApp(a.key);
            store.moveTo(it, Item.DOCK, 0, slot++, 0);
            store.items.add(it);
        }

        // A starter "Google" folder so the feature is visible right away.
        String[] google = {"com.google.android.gm", "com.google.android.apps.maps",
                "com.google.android.youtube", "com.google.android.apps.docs",
                "com.google.android.apps.photos", "com.google.android.calendar"};
        ArrayList<Item> members = new ArrayList<>();
        for (String p : google) {
            Apps.App a = apps.firstForPackage(p);
            if (a != null && !docked.contains(a)) members.add(store.newApp(a.key));
        }
        int n = 0;
        if (members.size() >= 2) {
            Item f = store.newFolder("Google");
            store.moveTo(f, Item.DESKTOP, 0, 0, rows - 1);
            store.items.add(f);
            for (int i = 0; i < members.size(); i++) {
                Item m = members.get(i);
                store.addToFolder(m, f);
                m.x = i;
                store.items.add(m);
            }
            n = 1;
        } else {
            for (Item m : members) {
                store.moveTo(m, Item.DESKTOP, 0, n % cols, rows - 1 - n / cols);
                store.items.add(m);
                n++;
            }
        }
        ArrayList<Apps.App> loose = defaultApps(
                new Intent(Settings.ACTION_SETTINGS),
                new Intent(android.provider.AlarmClock.ACTION_SHOW_ALARMS),
                category(Intent.CATEGORY_APP_CALCULATOR),
                category(Intent.CATEGORY_APP_CONTACTS),
                category(Intent.CATEGORY_APP_FILES));
        for (Apps.App a : loose) {
            Item it = store.newApp(a.key);
            store.moveTo(it, Item.DESKTOP, 0, n % cols, rows - 1 - n / cols);
            store.items.add(it);
            n++;
        }
        store.normalize();
        store.save();
    }

    /** Drop icons whose app was uninstalled while we weren't running. */
    private void pruneMissing() {
        if (apps.list.isEmpty()) return;
        pruneDeletedProfiles();
        for (Item i : new ArrayList<>(store.items)) {
            // a paused or locked profile lists nothing: that does not mean its apps are gone
            if (!i.isIcon() || !apps.available(i.user)) continue;
            boolean gone = i.type == Item.APP ? apps.get(i.key()) == null
                    : apps.appFor(i.pkg, i.user) == null;
            if (gone) store.items.remove(i);
        }
        store.normalize();
        store.save();
    }

    // ------------------------------------------------------------------------------------
    // UI construction
    // ------------------------------------------------------------------------------------

    private void buildUi() {
        root = new FrameLayout(this);

        home = new LinearLayout(this);
        home.setOrientation(LinearLayout.VERTICAL);
        root.addView(home, new FrameLayout.LayoutParams(-1, -1));

        pager = new PagedView(this);
        pager.listener = new PagedView.Listener() {
            @Override public void onSwipeUp() { openDrawer(); }
            @Override public void onSwipeDown() { spotlight.open(); }
            @Override public void onLongPress(float x, float y) { showHomeMenu(x, y); }
            @Override public void onScroll(float pos) { dots.setPos(pos); }
        };
        home.addView(pager, new LinearLayout.LayoutParams(-1, 0, 1f));

        dots = new PageDots(this);
        home.addView(dots, new LinearLayout.LayoutParams(-1, U.dp(this, 30)));

        dockWrap = new SwipeUpLayout(this);
        dockWrap.onSwipeUp = new Runnable() {
            @Override public void run() { openDrawer(); }
        };
        GradientDrawable dockBg = new GradientDrawable();
        dockBg.setColor(Th.dock(this));
        dockBg.setCornerRadius(U.dp(this, 32));
        dockWrap.setBackground(dockBg);
        dock = new CellLayout(this, dockCols, 1);
        dock.setPadding(U.dp(this, 6), 0, U.dp(this, 6), 0);
        dockWrap.addView(dock, new FrameLayout.LayoutParams(-1, -1));
        LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(-1, U.dp(this, 28 + 56 * iconScale));
        dlp.setMargins(U.dp(this, 12), U.dp(this, 2), U.dp(this, 12), U.dp(this, 10));
        home.addView(dockWrap, dlp);

        drawer = new AppDrawer(this);
        drawer.setVisibility(View.GONE);
        root.addView(drawer, new FrameLayout.LayoutParams(-1, -1));

        folderPopup = new FolderPopup(this);
        root.addView(folderPopup, new FrameLayout.LayoutParams(-1, -1));

        spotlight = new SpotlightView(this, home);
        root.addView(spotlight, new FrameLayout.LayoutParams(-1, -1));

        widgetPicker = new WidgetPicker(this, home, new WidgetPicker.Listener() {
            @Override public void place(AppWidgetProviderInfo info, WidgetSpans.Span size, View preview, boolean held) {
                beginPlaceWidget(info, size, preview, held);
            }

            @Override public void addAtFreeSpot(AppWidgetProviderInfo info, WidgetSpans.Span size) {
                widgets.addAtFreeSpot(info, size);
            }
        });
        root.addView(widgetPicker, new FrameLayout.LayoutParams(-1, -1));

        settings = new SettingsView(this);
        root.addView(settings, new FrameLayout.LayoutParams(-1, -1));

        welcome = new WelcomeView(this);
        root.addView(welcome, new FrameLayout.LayoutParams(-1, -1));
        if (firstRun && !WelcomeView.seen(this)) welcome.open();
        else if (!firstRun && WelcomeView.newsDue(this)) welcome.openNews(); // an update: what changed

        undoBar = new UndoBar(this);
        root.addView(undoBar, new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM));
        FrameLayout.LayoutParams ulp = (FrameLayout.LayoutParams) undoBar.getLayoutParams();
        ulp.leftMargin = ulp.rightMargin = U.dp(this, 16);
        undoBar.setLayoutParams(ulp);

        // outline that shows where a dragged widget will land
        dropOutline = new View(this);
        outlineBg = new GradientDrawable();
        outlineBg.setCornerRadius(U.dp(this, 14));
        dropOutline.setBackground(outlineBg);
        dropOutline.setVisibility(View.GONE);
        root.addView(dropOutline, new FrameLayout.LayoutParams(0, 0));

        resizeFrame = new WidgetResizeFrame(this);
        root.addView(resizeFrame, new FrameLayout.LayoutParams(-1, -1));

        // Visible drop target while dragging an app out of the drawer: hold on it (or drop on it)
        // to put the app on the home screen.
        homePill = new TextView(this);
        homePill.setText("Hold here to place on Home screen");
        homePill.setTextColor(Color.WHITE);
        homePill.setTextSize(14);
        homePill.setGravity(Gravity.CENTER);
        homePill.setPadding(U.dp(this, 22), U.dp(this, 13), U.dp(this, 22), U.dp(this, 13));
        GradientDrawable pillBg = new GradientDrawable();
        pillBg.setColor(Color.argb(235, 66, 133, 244));
        pillBg.setCornerRadius(U.dp(this, 28));
        homePill.setBackground(pillBg);
        homePill.setVisibility(View.GONE);
        FrameLayout.LayoutParams hpl = new FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
        hpl.bottomMargin = U.dp(this, 36);
        root.addView(homePill, hpl);

        root.setOnApplyWindowInsetsListener(new View.OnApplyWindowInsetsListener() {
            @Override public WindowInsets onApplyWindowInsets(View v, WindowInsets ins) {
                android.graphics.Insets i = ins.getInsets(
                        WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
                home.setPadding(i.left, i.top + U.dp(LauncherActivity.this, 8), i.right, i.bottom);
                insL = i.left;
                insR = i.right;
                insetTop = i.top;
                insetBottom = i.bottom;
                if (welcome != null) welcome.insetsChanged();
                applyIme(ins.getInsets(WindowInsets.Type.ime()).bottom);
                FrameLayout.LayoutParams hp = (FrameLayout.LayoutParams) homePill.getLayoutParams();
                hp.bottomMargin = i.bottom + U.dp(LauncherActivity.this, 28);
                homePill.setLayoutParams(hp);
                return WindowInsets.CONSUMED;
            }
        });
        setContentView(root);
        root.requestApplyInsets();
        // the drawer glides up and down with the keyboard, frame by frame
        root.setWindowInsetsAnimationCallback(new WindowInsetsAnimation.Callback(
                WindowInsetsAnimation.Callback.DISPATCH_MODE_CONTINUE_ON_SUBTREE) {
            @Override
            public WindowInsets onProgress(WindowInsets insets, List<WindowInsetsAnimation> running) {
                applyIme(insets.getInsets(WindowInsets.Type.ime()).bottom);
                return insets;
            }
        });
    }

    /** Keyboard height changed: the drawer pads above it and an open folder card moves out of its way. */
    private void applyIme(int imeBottom) {
        drawer.setPadding(insL, insetTop, insR, Math.max(insetBottom, imeBottom));
        folderPopup.avoidIme(imeBottom);
        spotlight.applyInsets(insL, insetTop, insR, Math.max(insetBottom, imeBottom));
        widgetPicker.applyInsets(insL, insetTop, insR, Math.max(insetBottom, imeBottom));
    }

    /** Settings and the welcome pages are solid: in light mode their status bar needs dark icons. */
    void pageBars(boolean pageShown) {
        setLightBars((pageShown || drawerOpen) && !Th.dark(this));
    }

    private void setLightBars(boolean light) {
        // Window.getInsetsController() throws before the decor exists, as on a first run while the UI is built
        if (getWindow().peekDecorView() == null) return;
        WindowInsetsController c = getWindow().getInsetsController();
        if (c == null) return;
        int mask = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS
                | WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS;
        c.setSystemBarsAppearance(light ? mask : 0, mask);
    }

    @Override
    public void onConfigurationChanged(android.content.res.Configuration c) {
        super.onConfigurationChanged(c);
        boolean sizeChanged = c.fontScale != lastFontScale || c.densityDpi != lastDensity;
        if (pager != null && (Th.dark(this) != lastDark || sizeChanged || !systemLocales().equals(lastLocales))) {
            recreate(); // new colours, sizes or app names
        }
    }

    /** The phone's languages, which app names follow. Our own configuration may list them in another order. */
    private android.os.LocaleList systemLocales() {
        return getSystemService(android.app.LocaleManager.class).getSystemLocales();
    }

    /** Rebuild every page and the dock from the model. Cheap enough to call after any change. */
    private final Comparator<Item> byLabel = new Comparator<Item>() {
        @Override public int compare(Item a, Item b) {
            Apps.Face x = apps.face(a), y = apps.face(b);
            String lx = x == null ? "" : x.label, ly = y == null ? "" : y.label;
            return lx.compareToIgnoreCase(ly);
        }
    };

    /** Keep every A-Z folder sorted by app name (also after apps are added or renamed). */
    private void applyFolderSorts() {
        for (Item f : store.items) {
            if (f.type == Item.FOLDER && f.sort == 1) store.sortFolderBy(f, byLabel);
        }
    }

    /** Folder card button: switch this folder between A-Z and manual order. */
    void toggleFolderSort(Item f) {
        if (f == null) return;
        f.sort = f.sort == 1 ? 0 : 1; // switching back to Manual keeps the current order
        store.save();
        rebind();
        Toast.makeText(this, f.sort == 1 ? "Sorted A\u2013Z" : "Manual order \u2013 drag to rearrange",
                Toast.LENGTH_SHORT).show();
    }

    void rebind() {
        takePins();
        applyFolderSorts();
        int count = Math.max(1, store.pageCount()) + (dragExtraPage ? 1 : 0);
        ArrayList<CellLayout> pages = new ArrayList<>();
        for (int p = 0; p < count; p++) {
            CellLayout cl = new CellLayout(this, cols, rows);
            cl.setPadding(U.dp(this, 8), U.dp(this, 8), U.dp(this, 8), U.dp(this, 4));
            pages.add(cl);
        }
        dock.removeAllViews();
        for (Item it : store.items) {
            if (it.type == Item.WIDGET) {
                if (it.page >= count) continue;
                View wv = widgets.makeView(it); // never null: a placeholder is shown if the provider is unavailable
                pages.get(it.page).addView(wv, new CellLayout.LP(it.x, it.y, it.spanX, it.spanY));
            } else if (it.container == Item.DESKTOP) {
                if (it.page >= count) continue;
                IconView v = makeView(it, true);
                if (v != null) pages.get(it.page).addView(v, new CellLayout.LP(it.x, it.y));
            } else if (it.container == Item.DOCK) {
                IconView v = makeView(it, false);
                if (v != null) dock.addView(v, new CellLayout.LP(it.x, 0));
            }
        }
        drawer.rebuild();
        pager.setPages(pages);
        if (dragging || dragExtraPage) pager.layoutPages(); // the drag reads their cells, maybe before the next frame
        dots.setCount(count);
        dots.setPos(pager.getCurrentPage());
        folderPopup.refresh();
        if (undoBar.isShowing() && !store.snapshot().equals(undoAfter)) undoBar.hide(); // something else changed
        HashMap<String, java.util.TreeSet<String>> wanted = store.pinnedShortcuts();
        if (!dragging && !wanted.equals(pinned)) {
            if (apps.syncPins(wanted)) pinned = wanted;
        }
    }

    /** Builds the view for a model item; null if its app is gone. */
    IconView makeView(final Item it, boolean labels) {
        final IconView v = new IconView(this);
        v.setIconSize(iconSize);
        v.setLabelVisible(labels);
        if (it.type == Item.FOLDER) {
            v.bindFolder(it, previewFor(it));
            v.setDotKeys(dotKeys(store.children(it.id)));
        } else {
            Apps.Face f = apps.face(it);
            if (f == null) return null;
            v.bindApp(it, f.label, f.icon);
            v.setDotKeys(dotKeys(Collections.singletonList(it)));
        }
        v.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View x) {
                if (it.type == Item.FOLDER) {
                    folderPopup.open(it, screenRect(v));
                } else if (organizing() && it.container == Item.IN_FOLDER) {
                    drawer.toggleTick(it.key()); // inside a folder: tap ticks instead of opening
                    v.setChecked(drawer.isTicked(it.key()));
                } else {
                    open(it, v);
                }
            }
        });
        v.setOnLongClickListener(new View.OnLongClickListener() {
            @Override public boolean onLongClick(View x) {
                beginDragFromItem(it, v);
                return true;
            }
        });
        if (dragging && dragItem == it) v.setAlpha(0f);
        return v;
    }

    ArrayList<Bitmap> previewFor(Item folder) {
        ArrayList<Bitmap> pv = new ArrayList<>();
        for (Item c : store.children(folder.id)) {
            Apps.Face f = apps.face(c);
            if (f != null) pv.add(f.icon);
            if (pv.size() == 4) break;
        }
        return pv;
    }

    /** The packages (per profile) whose notifications put a dot on these icons. */
    String[] dotKeys(List<Item> items) {
        String[] out = new String[items.size()];
        for (int i = 0; i < out.length; i++) out[i] = AppKey.pkg(items.get(i).pkg, items.get(i).user);
        return out;
    }

    void refreshFolderPopup() {
        if (folderPopup != null) folderPopup.refresh();
    }

    void openFolder(Item f, View origin) {
        folderPopup.open(f, origin != null ? screenRect(origin) : null);
    }

    /** A small rect around the last touch (where a folder was just made). */
    private Rect fingerRect() {
        int r = U.dp(this, 30);
        return new Rect((int) lastX - r, (int) lastY - r, (int) lastX + r, (int) lastY + r);
    }

    /** Menu for a folder tile in the Organize bar: rename or remove. */
    void showFolderMenu(final Item f, final View v) {
        final Rect anchor = v != null ? screenRect(v) : new Rect();
        ArrayList<GlassMenu.Action> acts = new ArrayList<>();
        acts.add(act(R.drawable.ic_edit, "Rename", false,
                new Runnable() { @Override public void run() { folderPopup.open(f, anchor); } }));
        acts.add(act(R.drawable.ic_remove, "Remove", false,
                new Runnable() { @Override public void run() { removeItem(f); } }));
        presentActionList(anchor, acts);
    }

    /** A drawer entry was pressed and held: apps lift for dragging, folders get a menu. */
    void onDrawerEntryHeld(Object entry, View view) {
        if (isPrivate(entry)) {
            cancelTouch(); // or letting go would also tap the app
            Item n = store.newApp(((Apps.App) entry).key);
            showItemMenu(n, FROM_PRIVATE, screenRect(view)); // never saved, so it cannot be dragged
        } else if (entry instanceof Apps.App) {
            beginDragFromDrawer((Apps.App) entry, view);
        } else if (entry instanceof Item) {
            // Hold a drawer folder: menu (rename / move) and it lifts, so it can be dragged onto
            // another folder to take that place.
            Item f = (Item) entry;
            if (view != null) view.setAlpha(0.35f);
            beginDrag(f, FROM_DFENTRY, f.type == Item.FOLDER && view instanceof IconView
                    ? ((IconView) view).snapshot() : null, null,
                    view != null ? screenRect(view) : new Rect((int) lastX, (int) lastY, (int) lastX, (int) lastY));
        }
    }

    private boolean isPrivate(Object drawerEntry) {
        return drawerEntry instanceof Apps.App && apps.isPrivate(((Apps.App) drawerEntry).key.user);
    }

    private IconView findView(Item it) {
        if (pager.getCurrentPage() < pager.getPageCount()) {
            ViewGroup page = (ViewGroup) pager.getPage(pager.getCurrentPage());
            for (int i = 0; i < page.getChildCount(); i++) {
                View c = page.getChildAt(i);
                if (c instanceof IconView && ((IconView) c).item == it) return (IconView) c;
            }
        }
        for (int i = 0; i < dock.getChildCount(); i++) {
            IconView v = (IconView) dock.getChildAt(i);
            if (v.item == it) return v;
        }
        return null;
    }

    // ------------------------------------------------------------------------------------
    // launching & menus
    // ------------------------------------------------------------------------------------

    /** True while the drawer is in Organize mode (apps must not open). */
    boolean organizing() {
        return drawerOpen && drawer.isOrganizing();
    }

    boolean isTicked(AppKey k) { return drawer.isTicked(k); }

    int tickedCount() { return drawer.tickedCount(); }

    void drawerTakeOutSelected() {
        if (drawer.tickedCount() == 0) {
            Toast.makeText(this, "Select apps in the folder first", Toast.LENGTH_SHORT).show();
            return;
        }
        drawer.takeOutSelected();
    }

    /** Glass menu next to the "Move to..." button: every other drawer folder, plus a new one. */
    void showMoveMenu(View anchor) {
        if (drawer.tickedCount() == 0) {
            Toast.makeText(this, "Select apps in the folder first", Toast.LENGTH_SHORT).show();
            return;
        }
        ArrayList<String> labels = new ArrayList<>();
        ArrayList<Runnable> acts = new ArrayList<>();
        final long current = folderPopup.folderId();
        for (final Item f : store.drawerFolders()) {
            if (f.id == current) continue;
            labels.add(f.title);
            acts.add(new Runnable() { @Override public void run() { drawer.moveSelectedTo(f); } });
        }
        labels.add("New folder\u2026");
        acts.add(new Runnable() { @Override public void run() { drawer.newFolderForSelection(); } });
        showMenu(screenRect(anchor), labels.toArray(new String[0]), acts.toArray(new Runnable[0]));
    }

    void launchApp(AppKey k, View from) {
        if (organizing()) return; // Organize mode: tapping must never open an app
        if (apps.launch(k, bounds(from))) closeOverlays();
        else Toast.makeText(this, "Can't open this app", Toast.LENGTH_SHORT).show();
    }

    /** Tap on an app or pinned shortcut. */
    private void open(Item it, View from) {
        if (it.type != Item.SHORTCUT) launchApp(it.key(), from);
        else if (apps.startShortcut(it, bounds(from))) closeOverlays();
        else Toast.makeText(this, "Can't open this shortcut", Toast.LENGTH_SHORT).show();
    }

    private static Rect bounds(View from) {
        if (from == null) return null;
        Rect r = new Rect();
        from.getGlobalVisibleRect(r);
        return r;
    }

    private void closeOverlays() {
        folderPopup.close(false);
        if (drawerOpen) closeDrawer();
    }

    // ---- home pages ----

    private void addHomePage() {
        store.addPage();
        store.save();
        rebind();
        pager.snapToPage(store.pageCount() - 1);
        Toast.makeText(this, "Page " + store.pageCount() + " added", Toast.LENGTH_SHORT).show();
    }

    private void removeHomePage() {
        int cur = pager.getCurrentPage();
        if (!store.removePage(cur)) {
            Toast.makeText(this, store.pageCount() <= 1 ? "You need at least one page"
                    : "Move or remove this page's icons first", Toast.LENGTH_SHORT).show();
            return;
        }
        store.save();
        rebind();
        int to = Math.min(cur, store.pageCount() - 1);
        pager.jumpToPage(to);
        dots.setPos(to);
    }

    /** Long-press on empty space: a short menu next to your finger. */
    private void showHomeMenu(float x, float y) {
        int[] l = new int[2];
        pager.getLocationOnScreen(l);
        int g = U.dp(this, 8);
        Rect anchor = new Rect((int) x + l[0] - g, (int) y + l[1] - g, (int) x + l[0] + g, (int) y + l[1] + g);
        ArrayList<String> labels = new ArrayList<>();
        ArrayList<Runnable> acts = new ArrayList<>();
        labels.add("Add page");
        acts.add(new Runnable() { @Override public void run() { addHomePage(); } });
        if (store.pageCount() > 1) {
            labels.add("Remove this page");
            acts.add(new Runnable() { @Override public void run() { removeHomePage(); } });
        }
        labels.add(null);
        acts.add(null);
        labels.add("Widgets");
        acts.add(new Runnable() { @Override public void run() { widgets.showPicker(); } });
        labels.add(layoutLocked ? "Unlock layout" : "Lock layout");
        acts.add(() -> setLayoutLocked(!layoutLocked));
        labels.add("Settings");
        acts.add(new Runnable() { @Override public void run() { settings.open(); } });
        showMenu(anchor, labels.toArray(new String[0]), acts.toArray(new Runnable[0]));
    }

    /**
     * Pulls down the notification shade. Android has no public API for this; launchers call the hidden
     * StatusBarManager.expandNotificationsPanel(), which needs the install-time EXPAND_STATUS_BAR permission.
     */
    @android.annotation.SuppressLint("WrongConstant") // "statusbar" is a hidden service name, on purpose
    void expandNotifications() {
        try {
            Object bar = getSystemService("statusbar");
            bar.getClass().getMethod("expandNotificationsPanel").invoke(bar);
        } catch (ReflectiveOperationException | RuntimeException e) {
            U.warn(e);
            Toast.makeText(this, "Could not open notifications", Toast.LENGTH_SHORT).show();
        }
    }

    void startSafely(IntentSender i) {
        try {
            // the system made this one: Android drops it unless the sender vouches for it
            Bundle options = Build.VERSION.SDK_INT < 36 ? null : ActivityOptions.makeBasic()
                    .setPendingIntentBackgroundActivityStartMode(ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOW_IF_VISIBLE)
                    .toBundle();
            startIntentSender(i, null, 0, 0, 0, options);
        } catch (Exception e) {
            U.warn(e);
            Toast.makeText(this, "Not available on this device", Toast.LENGTH_SHORT).show();
        }
    }

    void startSafely(Intent i) {
        try {
            startActivity(i);
        } catch (Exception e) {
            U.warn(e);
            Toast.makeText(this, "Not available on this device", Toast.LENGTH_SHORT).show();
        }
    }

    void copyToClipboard(String text) {
        getSystemService(android.content.ClipboardManager.class)
                .setPrimaryClip(android.content.ClipData.newPlainText("Result", text));
        Toast.makeText(this, "Copied " + text, Toast.LENGTH_SHORT).show();
    }

    /** "Search contacts" takes effect at once; turning it on asks for READ_CONTACTS if needed. */
    void setContactSearch(boolean on) {
        getSharedPreferences("prefs", MODE_PRIVATE).edit().putBoolean(Search.Contacts.PREF, on).apply();
        if (on && checkSelfPermission(android.Manifest.permission.READ_CONTACTS) != android.content.pm.PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{android.Manifest.permission.READ_CONTACTS}, REQ_CONTACTS);
        }
    }

    @Override
    public void onRequestPermissionsResult(int req, String[] perms, int[] results) {
        super.onRequestPermissionsResult(req, perms, results);
        if (req == REQ_CONTACTS && !Search.Contacts.enabled(this)) {
            getSharedPreferences("prefs", MODE_PRIVATE).edit().putBoolean(Search.Contacts.PREF, false).apply();
            if (contactsBox != null) contactsBox.setChecked(false);
            Toast.makeText(this, "Contacts search needs access to your contacts", Toast.LENGTH_LONG).show();
        }
    }

    @Override
    protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (pager == null) return; // the crash screen is showing
        widgets.onActivityResult(req, res);
        if (res != RESULT_OK || data == null || data.getData() == null) return;
        if (req == REQ_BACKUP) writeBackup(data.getData());
        else if (req == REQ_RESTORE) readBackup(data.getData());
    }

    private void openAppInfo(Item it) {
        if (it.pkg == null || !apps.showAppInfo(it.pkg, it.user)) {
            Toast.makeText(this, "Not available on this device", Toast.LENGTH_SHORT).show();
        }
    }

    private void uninstall(Item it) {
        android.os.UserHandle u = apps.handle(it.user);
        if (it.pkg == null || u == null) return;
        startSafely(new Intent(Intent.ACTION_DELETE, Uri.fromParts("package", it.pkg, null))
                .putExtra(Intent.EXTRA_USER, u).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
    }

    // ------------------------------------------------------------------------------------
    // app drawer
    // ------------------------------------------------------------------------------------

    void openDrawer() {
        if (drawerOpen) return;
        drawerOpen = true;
        setLightBars(!Th.dark(this)); // dark status-bar icons on the light drawer
        final float h = root.getHeight();
        drawer.setVisibility(View.VISIBLE);
        drawer.setTranslationY(h);
        drawer.animate().translationY(0).setDuration(300)
                .setInterpolator(new DecelerateInterpolator(1.6f))
                .setUpdateListener(new android.animation.ValueAnimator.AnimatorUpdateListener() {
                    @Override public void onAnimationUpdate(android.animation.ValueAnimator a) { applyDrawerFx(h); }
                }).start();
    }

    void closeDrawer() { closeDrawer(false); }

    /** {@code up} when a swipe up dismissed it: the drawer leaves the way the finger went. */
    void closeDrawer(boolean up) {
        if (!drawerOpen) return;
        drawerOpen = false;
        setLightBars(false);
        final float h = root.getHeight();
        drawer.animate().translationY(up ? -h : h).setDuration(240)
                .setInterpolator(new DecelerateInterpolator(1.2f))
                .setUpdateListener(new android.animation.ValueAnimator.AnimatorUpdateListener() {
                    @Override public void onAnimationUpdate(android.animation.ValueAnimator a) { applyDrawerFx(h); }
                })
                .withEndAction(new Runnable() {
                    @Override public void run() {
                        if (!drawerOpen) {
                            drawer.setVisibility(View.GONE);
                            drawer.reset();
                        }
                    }
                }).start();
    }

    /** Fade/shrink the home screen as the drawer slides over it. */
    private void applyDrawerFx(float h) {
        float f = Math.max(0f, Math.min(1f, 1f - Math.abs(drawer.getTranslationY()) / Math.max(1f, h)));
        home.setAlpha(1f - f);
        home.setScaleX(1f - 0.05f * f);
        home.setScaleY(1f - 0.05f * f);
    }

    // ------------------------------------------------------------------------------------
    // drag & drop
    // ------------------------------------------------------------------------------------

    @Override
    public boolean dispatchTouchEvent(MotionEvent e) {
        lastX = e.getRawX();
        lastY = e.getRawY();
        if (dragging) {
            switch (e.getActionMasked()) {
                case MotionEvent.ACTION_MOVE: onDragMove(lastX, lastY); break;
                case MotionEvent.ACTION_UP: onDragMove(lastX, lastY); onDrop(); break; // use the final finger position
                case MotionEvent.ACTION_CANCEL: cancelDrag(); break;
            }
            return true;
        }
        return super.dispatchTouchEvent(e);
    }

    private void beginDragFromItem(Item it, IconView v) {
        Item parent = it.container == Item.IN_FOLDER ? store.find(it.folderId) : null;
        int from = it.container == Item.DOCK ? FROM_DOCK
                : parent != null && parent.container == Item.DRAWER ? FROM_DFOLDER
                : it.container == Item.IN_FOLDER ? FROM_FOLDER : FROM_HOME;
        if (from != FROM_DFOLDER && layoutLocked) { // the drawer's own folders stay editable
            holdLocked(it, from, v);
            return;
        }
        beginDrag(it, from, v.snapshot(), v, screenRect(v));
    }

    /** Long-press on a widget: it lifts so it can be dragged to another spot (menu shows Resize / Remove). */
    void beginDragFromWidget(Item w, View v) {
        if (layoutLocked) {
            holdLocked(w, FROM_WIDGET, v);
            return;
        }
        beginDrag(w, FROM_WIDGET, widgetArt(v), v, screenRect(v));
    }

    /** A widget's picture for the drag proxy, at most 180 dp on its longer side. */
    private Bitmap widgetArt(View v) {
        int bw = Math.max(1, v.getWidth()), bh = Math.max(1, v.getHeight());
        float sc = Math.min(1f, U.dp(this, 180) / (float) Math.max(bw, bh));
        Bitmap b = Bitmap.createBitmap(Math.max(1, (int) (bw * sc)), Math.max(1, (int) (bh * sc)), Bitmap.Config.ARGB_8888);
        try {
            Canvas c = new Canvas(b);
            c.scale(sc, sc);
            v.draw(c);
        } catch (Throwable e) {
            U.warn(e);
        }
        return b;
    }

    /**
     * A widget picked in the picker follows the finger over the home screen with an outline of
     * its size where it would land; letting go on free cells adds it there. After a tap (no finger
     * down) it starts over the first free spot, and the next touch drags it or drops it where it lands.
     */
    private void beginPlaceWidget(AppWidgetProviderInfo info, WidgetSpans.Span size, View preview, boolean held) {
        if (!held) {
            Store.Spot s = store.freeSpot(null, pager.getCurrentPage(), size.x, size.y, cols, rows);
            if (s == null) {
                Toast.makeText(this, "No room on the home screen", Toast.LENGTH_SHORT).show();
                widgetPicker.unpark();
                return;
            }
            if (s.page >= pager.getPageCount()) { // no page has room: show a new one, saved only if the widget lands
                dragExtraPage = true;
                rebind();
            }
            if (s.page != pager.getCurrentPage()) {
                pager.jumpToPage(s.page);
                dots.setPos(s.page);
            }
            CellLayout cl = (CellLayout) pager.getPage(s.page);
            Rect r = cl.cellRect(s.x, s.y, s.spanX, s.spanY);
            int[] l = new int[2];
            cl.getLocationOnScreen(l);
            lastX = l[0] + r.exactCenterX();
            lastY = l[1] + r.exactCenterY();
            Toast.makeText(this, "Drag the widget into place, or tap where it should go", Toast.LENGTH_LONG).show();
        }
        placingInfo = info;
        beginDrag(store.newWidget(info.provider, apps.serialOf(info.getProfile()), -1, size.x, size.y), FROM_PICKER, widgetArt(preview), null, null);
        dragMoved = !held; // after a tap there is no hold to wait out
    }

    /** The picked widget was let go: add it at {@code spot}, or back to the picker when it could not land. */
    private void finishPlacing(Store.Spot spot) {
        AppWidgetProviderInfo info = placingInfo;
        placingInfo = null;
        if (spot == null) {
            Toast.makeText(this, "No room there", Toast.LENGTH_SHORT).show();
            rebind();
            widgetPicker.unpark();
            return;
        }
        widgetPicker.close();
        widgets.startAdd(info, spot);
    }

    void beginDragFromDrawer(Apps.App a, View anchorView) {
        // The drawer stays open while dragging so apps can be dropped onto each other to make a
        // drawer folder; hold at the left/right screen edge to carry the app over to the home screen.
        // A press-and-hold without moving just shows the menu.
        Item n = store.newApp(a.key);
        if (anchorView != null) anchorView.setAlpha(0.35f);
        beginDrag(n, FROM_DRAWER, a.icon, null, anchorView != null ? screenRect(anchorView) : new Rect(
                (int) lastX, (int) lastY, (int) lastX, (int) lastY));
    }

    private void beginDrag(Item it, int from, Bitmap art, View src, Rect anchor) {
        if (dragging) return;
        cancelTouch();

        dragStartX = lastX;
        dragStartY = lastY;
        dragging = true;
        dragItem = it;
        dragFrom = from;
        dragMoved = false;
        mergeReady = false;
        hoverKey = -1;
        proxyW = proxyH = Math.round(iconSize * 1.15f);
        if (it.type == Item.WIDGET) {
            proxyW = art.getWidth();
            proxyH = art.getHeight();
        }
        proxy = new ImageView(this);
        proxy.setImageBitmap(art);
        proxy.setScaleType(ImageView.ScaleType.FIT_XY);
        proxy.setAlpha(0.95f);
        root.addView(proxy, new FrameLayout.LayoutParams(proxyW, proxyH));
        if (src != null) src.setAlpha(0f);

        if (!organizing() && from != FROM_PICKER && from != FROM_SHORTCUT) showItemMenu(it, from, anchor);
        if (from == FROM_DRAWER && !organizing()) homePill.setVisibility(View.VISIBLE);
        root.performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS);
        onDragMove(lastX, lastY);
    }

    /** Tell whatever view currently owns the touch that it is over. */
    private void cancelTouch() {
        long now = SystemClock.uptimeMillis();
        MotionEvent cancel = MotionEvent.obtain(now, now, MotionEvent.ACTION_CANCEL, lastX, lastY, 0);
        super.dispatchTouchEvent(cancel);
        cancel.recycle();
    }

    private boolean movedFromStart(float x, float y) {
        return Math.hypot(x - dragStartX, y - dragStartY) > U.dp(this, 24);
    }

    // ---- contextual glass menu next to the pressed icon ----

    private void dismissMenu() {
        if (menu != null) {
            GlassMenu m = menu;
            menu = null;
            m.dismiss();
        }
    }

    void showMenu(Rect anchorOnScreen, String[] labels, Runnable[] actions) {
        showMenu(anchorOnScreen, labels, actions, null);
    }

    void showMenu(Rect anchorOnScreen, String[] labels, Runnable[] actions,
                  android.graphics.drawable.Drawable[] icons) {
        presentMenu(anchorOnScreen, null, null, labels, actions, icons);
    }

    /** A few actions as a short list: for things with no shortcuts, where a header card would be mostly air. */
    private void presentActionList(Rect anchor, List<GlassMenu.Action> acts) {
        String[] labels = new String[acts.size()];
        Runnable[] runs = new Runnable[acts.size()];
        android.graphics.drawable.Drawable[] icons = new android.graphics.drawable.Drawable[acts.size()];
        for (int i = 0; i < labels.length; i++) {
            GlassMenu.Action act = acts.get(i);
            labels[i] = act.label;
            runs[i] = act.run;
            icons[i] = getDrawable(act.icon).mutate();
            icons[i].setTint(Th.text(this));
        }
        presentMenu(anchor, null, null, labels, runs, icons);
    }

    /** The one place menus are shown: optional header (name + icon buttons) and optional rows. */
    private void presentMenu(Rect anchorOnScreen, String title, List<GlassMenu.Action> acts,
                             String[] labels, Runnable[] rowActs, android.graphics.drawable.Drawable[] icons) {
        dismissMenu();
        int[] l = new int[2];
        root.getLocationOnScreen(l);
        Rect a = new Rect(anchorOnScreen);
        a.offset(-l[0], -l[1]);
        menu = new GlassMenu(this, root.getWidth(), root.getHeight(), a, insetTop, insetBottom,
                title, acts, labels, rowActs, icons, drawerOpen ? drawer : home, new Runnable() {
            @Override public void run() { menu = null; }
        });
        root.addView(menu, new FrameLayout.LayoutParams(-1, -1));
        if (proxy != null) proxy.bringToFront();
    }

    private GlassMenu.Action act(int icon, String label, boolean danger, Runnable r) {
        return new GlassMenu.Action(icon, label, danger, r);
    }

    private String labelFor(Item it) {
        if (it.type == Item.FOLDER) return it.title == null || it.title.isEmpty() ? "Folder" : it.title;
        Apps.Face f = apps.face(it);
        return f != null ? f.label : String.valueOf(it.pkg);
    }

    private Rect screenRect(View v) {
        Rect r = new Rect();
        v.getGlobalVisibleRect(r);
        return r;
    }

    /** Ask Android to make Shelf the default home app (needed to read app shortcuts). */
    void requestDefaultHome() {
        try {
            android.app.role.RoleManager rm = (android.app.role.RoleManager) getSystemService(ROLE_SERVICE);
            if (rm != null && rm.isRoleAvailable(android.app.role.RoleManager.ROLE_HOME)
                    && !rm.isRoleHeld(android.app.role.RoleManager.ROLE_HOME)) {
                startActivityForResult(rm.createRequestRoleIntent(android.app.role.RoleManager.ROLE_HOME), 73);
                return;
            }
        } catch (Exception e) {
            U.warn(e);
        }
        startSafely(new Intent(Settings.ACTION_HOME_SETTINGS));
    }

    /** Run an app shortcut published by the app (e.g. "New incognito tab"). */
    void launchShortcut(android.content.pm.ShortcutInfo s) {
        if (apps.startShortcut(s)) {
            closeOverlays();
        } else {
            Toast.makeText(this, "Can't open this shortcut", Toast.LENGTH_SHORT).show();
        }
    }

    /** A menu row held and dragged: that app shortcut becomes an icon of its own. */
    private void dragShortcut(android.content.pm.ShortcutInfo s, Rect row) {
        if (dragging) return;
        dismissMenu();
        closeOverlays();
        Item n = store.newShortcut(s.getPackage(), s.getId(), apps.serialOf(s.getUserHandle()),
                String.valueOf(s.getShortLabel()));
        Apps.Face f = apps.face(n);
        if (f == null) return;
        beginDrag(n, FROM_SHORTCUT, f.icon, null, row);
    }

    /**
     * Long-press menu: the name with round icon buttons, then the app's own shortcuts. Same words
     * everywhere: Add, Remove, Rename, Resize.
     */
    /** Shows the hold menu; false when a locked layout left nothing to show. */
    private boolean showItemMenu(final Item it, int from, Rect anchor) {
        // locked: no Resize, Remove or Add to dock, which change where things are
        final boolean edit = !layoutLocked || from == FROM_DRAWER || from == FROM_DFOLDER || from == FROM_PRIVATE;
        final Rect a = new Rect(anchor);
        ArrayList<GlassMenu.Action> acts = new ArrayList<>();
        ArrayList<String> labels = new ArrayList<>();
        ArrayList<Runnable> rowActs = new ArrayList<>();
        ArrayList<android.graphics.drawable.Drawable> icons = new ArrayList<>();
        ArrayList<java.util.function.Consumer<Rect>> drags = new ArrayList<>();
        // first, so it is in the same place whatever shortcuts the app has
        if ((it.type == Item.APP || it.type == Item.SHORTCUT) && DotService.canClear(it.pkg, it.user)) {
            labels.add("Clear notifications");
            rowActs.add(() -> DotService.clear(it.pkg, it.user));
            icons.add(null);
            drags.add(null);
        }
        String title;
        if (it.type == Item.WIDGET) {
            AppWidgetProviderInfo info = widgets.info(it.widgetId);
            title = info != null ? String.valueOf(info.loadLabel(getPackageManager())) : "Widget";
            if (edit) acts.add(act(R.drawable.ic_resize, "Resize", false, new Runnable() {
                @Override public void run() { widgets.startResize(it); }
            }));
            if (info != null && info.configure != null
                    && (info.widgetFeatures & AppWidgetProviderInfo.WIDGET_FEATURE_RECONFIGURABLE) != 0) {
                acts.add(act(R.drawable.ic_settings, "Widget settings", false, () -> widgets.reconfigure(it)));
            }
            if (edit) acts.add(act(R.drawable.ic_remove, "Remove", false, new Runnable() {
                @Override public void run() { removeItem(it); }
            }));
        } else if (it.type == Item.FOLDER) {
            title = labelFor(it);
            acts.add(act(R.drawable.ic_edit, "Rename", false, new Runnable() {
                @Override public void run() { folderPopup.open(it, a); }
            }));
            if (from == FROM_HOME && edit) {
                acts.add(act(R.drawable.ic_dock, "Add to dock", false, new Runnable() {
                    @Override public void run() { addToDock(it); }
                }));
            }
            if (edit) acts.add(act(R.drawable.ic_remove, "Remove", false, new Runnable() {
                @Override public void run() { removeItem(it); }
            }));
        } else if (it.type == Item.SHORTCUT) {
            title = labelFor(it);
            acts.add(act(R.drawable.ic_edit, "Rename", false, () -> promptRenameShortcut(it)));
            if (from == FROM_HOME && edit) acts.add(act(R.drawable.ic_dock, "Add to dock", false, () -> addToDock(it)));
            acts.add(act(R.drawable.ic_info, "App info", false, () -> openAppInfo(it)));
            if (edit) acts.add(act(R.drawable.ic_remove, "Remove", false, () -> removeItem(it)));
        } else {
            title = labelFor(it);
            if (from == FROM_DRAWER) {
                acts.add(act(R.drawable.ic_home, "Add to Home", false, new Runnable() {
                    @Override public void run() { addToHome(it); }
                }));
                acts.add(act(R.drawable.ic_hide, "Hide", false, () -> hideApp(it.key())));
            } else if (from == FROM_DFOLDER) {
                acts.add(act(R.drawable.ic_home, "Add to Home", false, new Runnable() {
                    @Override public void run() { addToHome(store.newApp(it.key())); }
                }));
                acts.add(act(R.drawable.ic_folder_out, "Remove from folder", false, new Runnable() {
                    @Override public void run() { removeItem(it); }
                }));
            } else if (from == FROM_HOME && edit) {
                acts.add(act(R.drawable.ic_dock, "Add to dock", false, new Runnable() {
                    @Override public void run() { addToDock(it); }
                }));
            }
            acts.add(act(R.drawable.ic_info, "App info", false, new Runnable() {
                @Override public void run() { openAppInfo(it); }
            }));
            if (edit && (from == FROM_HOME || from == FROM_DOCK || from == FROM_FOLDER)) {
                acts.add(act(R.drawable.ic_remove, "Remove", false, new Runnable() {
                    @Override public void run() { removeItem(it); }
                }));
            }
            acts.add(act(R.drawable.ic_delete, "Uninstall", true, new Runnable() {
                @Override public void run() { uninstall(it); }
            }));
            // the app's own shortcuts ("New incognito tab", "Compose"...) as rows below the header
            if (!apps.isDefaultHome()) {
                labels.add("Turn on app shortcuts\u2026");
                rowActs.add(new Runnable() { @Override public void run() { requestDefaultHome(); } });
                icons.add(null);
            } else {
                int n = 0;
                for (final android.content.pm.ShortcutInfo sc : apps.shortcuts(it.key())) {
                    if (n == 4) break;
                    CharSequence l = sc.getShortLabel();
                    if (l == null) continue;
                    labels.add(l.toString());
                    rowActs.add(new Runnable() { @Override public void run() { launchShortcut(sc); } });
                    icons.add(apps.shortcutIcon(sc));
                    // private space never reaches the home screen
                    drags.add(from == FROM_PRIVATE || !edit ? null : row -> dragShortcut(sc, row));
                    n++;
                }
                if (n == 0 && apps.lastShortcutError != null) {
                    final String err = apps.lastShortcutError;
                    labels.add("Shortcuts unavailable (tap for details)");
                    rowActs.add(new Runnable() {
                        @Override public void run() { Toast.makeText(LauncherActivity.this, err, Toast.LENGTH_LONG).show(); }
                    });
                    icons.add(null);
                }
            }
        }
        if (acts.isEmpty() && labels.isEmpty()) return false;
        if (it.type == Item.FOLDER) presentActionList(a, acts); // its name is right there under it
        else presentMenu(a, title, acts, labels.toArray(new String[0]), rowActs.toArray(new Runnable[0]),
                icons.isEmpty() ? null : icons.toArray(new android.graphics.drawable.Drawable[0]));
        // every row before the last shortcut has a drag or null, so they line up with the rows
        for (int i = 0; i < drags.size(); i++) menu.setRowDrag(i, drags.get(i));
        return true;
    }

    /** Free drawer order: put the dragged app or folder before/after the entry it was dropped on. */
    private void reorderDrawer(Item dragged, Object target, boolean after) {
        String dk = dragged.type == Item.FOLDER ? Store.keyOf(dragged) : Store.keyOf(dragged.key());
        String tk = AppDrawer.keyOfEntry(target);
        if (dk.equals(tk)) return;
        boolean wasAuto = store.drawerOrder.isEmpty();
        ArrayList<String> now = drawer.currentKeys(); // what you see, including apps installed since
        store.drawerOrder.clear(); // only now: currentKeys reads it
        store.drawerOrder.addAll(now);
        if (wasAuto) Toast.makeText(this, "Drawer order is now manual", Toast.LENGTH_SHORT).show();
        store.moveDrawerKey(dk, tk, after);
        store.save();
    }

    private void addToDock(Item it) {
        int res = store.place(it, Item.DOCK, 0, 0, 0, false, cols, rows, dockCols);
        if (res == Store.FAILED) {
            Toast.makeText(this, "The dock is full", Toast.LENGTH_SHORT).show();
        } else {
            store.normalize();
            store.save();
            rebind();
        }
    }

    /** Settings > Back up layout: the system file picker chooses where; no storage permission needed. */
    /** One tap: a dated file in Documents/Shelf. */
    void backUp() {
        try {
            Backup.saveVersion(getContentResolver(), Backup.write(store, getSharedPreferences("prefs", MODE_PRIVATE)));
            Toast.makeText(this, "Saved to Documents/Shelf", Toast.LENGTH_SHORT).show();
        } catch (Exception e) {
            U.warn(e);
            Toast.makeText(this, "Could not save the backup", Toast.LENGTH_SHORT).show();
        }
    }

    /** A copy wherever the user says (Drive, say). */
    void backUpTo() {
        String day = new java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(new java.util.Date());
        startActivityForResult(new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
                .setType("application/json").putExtra(Intent.EXTRA_TITLE, "shelf-backup-" + day + ".json"), REQ_BACKUP);
    }

    void chooseBackup() {
        startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
                .setType("*/*")
                // start where Back up saves
                .putExtra(android.provider.DocumentsContract.EXTRA_INITIAL_URI, android.provider.DocumentsContract
                        .buildDocumentUri("com.android.externalstorage.documents", "primary:" + Backup.FOLDER)), REQ_RESTORE);
    }

    private void writeBackup(Uri to) {
        try (java.io.OutputStream out = getContentResolver().openOutputStream(to)) {
            out.write(Backup.write(store, getSharedPreferences("prefs", MODE_PRIVATE))
                    .getBytes(java.nio.charset.StandardCharsets.UTF_8));
            Toast.makeText(this, "Layout backed up", Toast.LENGTH_SHORT).show();
        } catch (Exception e) {
            U.warn(e);
            Toast.makeText(this, "Could not save the backup", Toast.LENGTH_SHORT).show();
        }
    }

    private void readBackup(Uri from) {
        String text;
        try (java.io.InputStream in = getContentResolver().openInputStream(from)) {
            text = new String(in.readNBytes(1 << 20), java.nio.charset.StandardCharsets.UTF_8);
        } catch (Exception e) {
            U.warn(e);
            Toast.makeText(this, "Could not read that file", Toast.LENGTH_SHORT).show();
            return;
        }
        Backup.Contents b;
        try {
            b = Backup.read(text);
        } catch (Exception e) {
            U.warn(e);
            Toast.makeText(this, "That is not a Shelf backup", Toast.LENGTH_SHORT).show();
            return;
        }
        String before = store.snapshot();
        ArrayList<Integer> widgetIds = new ArrayList<>(); // the ones on screen now, which the restore drops
        for (Item i : store.items) if (i.type == Item.WIDGET) widgetIds.add(i.widgetId);
        if (!store.restore(b.layout)) { // a layout this build cannot read: change nothing
            Toast.makeText(this, "That is not a Shelf backup", Toast.LENGTH_SHORT).show();
            return;
        }
        settings.close(); // the undo bar belongs to the home screen
        android.content.SharedPreferences sp = getSharedPreferences("prefs", MODE_PRIVATE);
        int c = cols, r = rows, dc = drawerCols, pct = Math.round(iconScale * 100);
        int searchRows = sp.getInt(SpotlightView.ROWS_PREF, SpotlightView.ROWS_DEFAULT);
        boolean bottom = drawer.isSearchBottom(), lockBefore = layoutLocked, themedBefore = apps.themed, countBefore = DotService.showCount;
        java.util.Set<String> hiddenBefore = apps.hiddenSet();
        org.json.JSONObject p = b.prefs;
        applyLayoutSettings(p.optInt("homeCols", c), p.optInt("homeRows", r), p.optInt("drawerCols", dc),
                p.optInt("iconPct", pct), p.optBoolean("searchBottom", bottom),
                p.optInt(SpotlightView.ROWS_PREF, searchRows));
        org.json.JSONArray hid = p.optJSONArray(Apps.HIDDEN_PREF);
        java.util.HashSet<String> hiddenNow = new java.util.HashSet<>();
        for (int i = 0; hid != null && i < hid.length(); i++) hiddenNow.add(hid.optString(i));
        apps.setHiddenSet(hiddenNow); // a backup without any means none were hidden
        setLayoutLocked(p.optBoolean(LOCK_PREF, lockBefore));
        setThemedIcons(p.optBoolean(THEMED_PREF, apps.themed));
        setNotificationCount(p.optBoolean(DotService.COUNT_PREF, DotService.showCount));
        pruneMissing(); // apps this phone does not have
        store.fitToGrid(cols, rows, dockCols);
        store.normalize();
        store.save();
        rebind();
        showUndo(b.widgets > 0 ? "Layout restored. Add your widgets again" : "Layout restored", before,
                () -> widgets.release(widgetIds), () -> {
                    applyLayoutSettings(c, r, dc, pct, bottom, searchRows);
                    apps.setHiddenSet(hiddenBefore);
                    setLayoutLocked(lockBefore);
                    setThemedIcons(themedBefore);
                    setNotificationCount(countBefore);
                });
    }

    private void removeItem(Item it) {
        String before = store.snapshot();
        String what = it.type == Item.WIDGET ? "widget" : labelFor(it);
        ArrayList<Integer> widgetIds = new ArrayList<>();
        if (it.type == Item.WIDGET) widgetIds.add(it.widgetId);
        store.remove(it);
        store.normalize();
        store.save();
        rebind();
        showUndo("Removed " + what, before, () -> widgets.release(widgetIds), null);
    }

    /**
     * Offers to put the layout back to {@code before}. A widget Android was told to forget cannot
     * come back, so such cleanup waits in {@code finish} until the chance has passed.
     */
    void showUndo(String message, String before, Runnable finish, Runnable alsoUndo) {
        undoAfter = store.snapshot();
        undoBar.placeAbove(insetBottom + dockWrap.getHeight() + U.dp(this, 20));
        undoBar.covers = dots;
        undoBar.show(message, () -> {
            if (alsoUndo != null) alsoUndo.run();
            store.restore(before);
            store.normalize();
            store.save();
            rebind();
        }, finish);
    }

    /** Take an app out of the drawer. It stays in search, and Settings > Hidden apps brings it back. */
    private void hideApp(AppKey key) {
        Apps.Face f = apps.get(key);
        apps.hide(key);
        undoAfter = store.snapshot();
        undoBar.placeAbove(insetBottom + U.dp(this, 20));
        undoBar.show("Hidden " + (f != null ? f.label : "app") + ". Still in search", () -> {
            apps.unhide(key);
            rebind();
        }, null);
        rebind(); // the drawer list loses it
    }

    /** From a search result: put an app on the current page. */
    void addAppToHome(AppKey key) {
        addToHome(store.newApp(key));
    }

    void addShortcutToHome(android.content.pm.ShortcutInfo s) {
        addToHome(store.newShortcut(s.getPackage(), s.getId(), apps.serialOf(s.getUserHandle()),
                String.valueOf(s.getShortLabel())));
    }

    /** Hold a search result: the one choice, Add to Home, as a single row by the result. */
    void showResultMenu(View row, Runnable addToHome) {
        android.graphics.drawable.Drawable icon = getDrawable(R.drawable.ic_home).mutate();
        icon.setTint(Th.text(this));
        presentMenu(screenRect(row), null, null, new String[] {"Add to Home"}, new Runnable[] {addToHome},
                new android.graphics.drawable.Drawable[] {icon});
    }

    private void promptRenameShortcut(Item it) {
        android.app.AlertDialog.Builder b = new android.app.AlertDialog.Builder(this);
        final android.widget.EditText et = new android.widget.EditText(b.getContext());
        et.setSingleLine(true);
        Apps.Face f = apps.face(it);
        et.setHint("Name");
        et.setText(f != null ? f.label : "");
        et.selectAll();
        android.widget.FrameLayout box = new android.widget.FrameLayout(b.getContext());
        box.setPadding(U.dp(this, 22), U.dp(this, 8), U.dp(this, 22), 0);
        box.addView(et);
        android.app.AlertDialog d = b.setTitle("Rename").setView(box)
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Rename", (dialog, which) -> {
                    store.setAlias(it, et.getText().toString());
                    store.save();
                    rebind();
                }).create();
        d.getWindow().setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_VISIBLE);
        d.show();
        et.requestFocus();
    }

    private void addToHome(Item it) {
        int res = store.place(it, Item.DESKTOP, pager.getCurrentPage(), 0, 0, false, cols, rows, dockCols);
        if (res == Store.FAILED) {
            Toast.makeText(this, "No room on the home screen", Toast.LENGTH_SHORT).show();
        } else {
            store.normalize();
            store.save();
            folderPopup.close(false);
            rebind();
            closeDrawer();
            spotlight.close();
        }
    }

    private void onDragMove(float rx, float ry) {
        if (movedFromStart(rx, ry)) {
            dragMoved = true;
            dismissMenu();
        }
        int[] rl = new int[2];
        root.getLocationOnScreen(rl);
        float x = rx - rl[0], y = ry - rl[1];
        proxy.setTranslationX(x - proxyW / 2f);
        proxy.setTranslationY(y - proxyH / 2f);

        int kind = T_NONE, page = 0, cx = 0, cy = 0, index = 0, edge = 0;
        boolean center = false;
        int[] l = new int[2];
        boolean outlineWanted = false;

        {
            if (folderPopup.isOpen() && (dragFrom == FROM_FOLDER || dragFrom == FROM_DFOLDER)
                    && !folderPopup.contains(rx, ry)) {
                folderPopup.close(false); // dragged out of the card: carry on over the home screen
            }
            if (folderPopup.isOpen()) {
                if (folderPopup.contains(rx, ry)) {
                    kind = T_FOLDER;
                    index = folderPopup.indexAt(rx, ry);
                }
            } else if (drawerOpen) {
                kind = T_DRAWER;
                if (dragMoved) drawer.autoScroll(ry);
                if (drawer.isOrganizing()) {
                    trayTarget = drawer.trayTargetAt(rx, ry);
                    drawer.highlightTray(trayTarget);
                } else if (dragMoved && dragFrom == FROM_DRAWER && hoverPill(rx, ry)) {
                    edge = 2;
                }
            } else {
                dockWrap.getLocationOnScreen(l);
                if (ry >= l[1] - U.dp(this, 18)) { // a little forgiving above the dock
                    dock.getLocationOnScreen(l);
                    kind = T_DOCK;
                    if (flipped && Math.hypot(rx - flipX, ry - flipY) < U.dp(this, 48)) kind = T_NONE; // just arrived from the pill
                    cx = dock.cellAt(rx - l[0], 0)[0];
                    center = dock.inCenter(rx - l[0], ry - l[1], cx, 0, 0.7f);
                } else {
                    page = pager.getCurrentPage();
                    CellLayout cl = (CellLayout) pager.getPage(page);
                    cl.getLocationOnScreen(l);
                    int[] c = cl.cellAt(rx - l[0], ry - l[1]);
                    kind = T_CELL;
                    cx = c[0];
                    cy = c[1];
                    center = cl.inCenter(rx - l[0], ry - l[1], cx, cy, 0.7f);
                    if (dragItem.type == Item.WIDGET) {
                        // the widget lands with the finger in its middle, if the cells are free
                        int sx = dragItem.spanX, sy = dragItem.spanY;
                        int[] tl = cl.spanAt(rx - l[0], ry - l[1], sx, sy);
                        cx = tl[0];
                        cy = tl[1];
                        Rect cr = cl.cellRect(cx, cy, sx, sy);
                        cr.offset(l[0] - rl[0], l[1] - rl[1]);
                        showOutline(cr, store.areaFree(dragItem, page, cx, cy, sx, sy, cols, rows));
                        outlineWanted = true;
                    }
                    int w = root.getWidth(), m = U.dp(this, 28);
                    edge = !dragMoved ? 0 : rx < m ? -1 : rx > w - m ? 1 : 0;
                }
            }
        }
        if (!outlineWanted) dropOutline.setVisibility(View.GONE);
        tKind = kind;
        tPage = page;
        tX = cx;
        tY = cy;
        tIndex = index;

        setEdge(edge);
        if (kind == T_DRAWER) {
            clearHover();
            if ((dragFrom == FROM_DRAWER || dragFrom == FROM_DFOLDER) && !drawer.isOrganizing()) {
                updateDrawerHover(rx, ry);
            }
            showInsertionLine(rx, ry, rl);
        } else {
            clearDrawerHover();
            if (kind == T_CELL) updateHover(Item.DESKTOP, page, cx, cy, center);
            else if (kind == T_DOCK) updateHover(Item.DOCK, 0, cx, 0, center);
            else clearHover();
        }
    }

    /** Whether a drawer drag is over (or near) the "place on Home screen" pill; grows the pill if so. */
    private boolean hoverPill(float rx, float ry) {
        Rect pr = new Rect();
        boolean over = homePill.getVisibility() == View.VISIBLE && homePill.getGlobalVisibleRect(pr);
        if (over) {
            pr.inset(-U.dp(this, 14), -U.dp(this, 14));
            over = pr.contains((int) rx, (int) ry);
        }
        overPill = over;
        float sc = over ? 1.08f : 1f;
        if (homePill.getScaleX() != sc) homePill.animate().scaleX(sc).scaleY(sc).setDuration(100).start();
        return over;
    }

    /** Free order: an insertion line shows where the dragged app or folder will land. */
    private void showInsertionLine(float rx, float ry, int[] rootAt) {
        dReorderPos = -1;
        if (drawer.isOrganizing() || (dragFrom != FROM_DRAWER && dragFrom != FROM_DFENTRY)) return;
        int rp = drawer.positionAt(rx, ry);
        View cell = rp >= 0 ? drawer.viewAt(rp) : null;
        if (cell == null || drawerHoverPos >= 0 || isPrivate(drawer.entryAt(rp))) return;
        Rect cr = screenRect(cell);
        dReorderPos = rp;
        dReorderAfter = rx > cr.centerX();
        int lw = U.dp(this, 4);
        FrameLayout.LayoutParams ll = new FrameLayout.LayoutParams(lw, cr.height());
        ll.leftMargin = (dReorderAfter ? cr.right : cr.left) - rootAt[0] - lw / 2;
        ll.topMargin = cr.top - rootAt[1];
        dropOutline.setLayoutParams(ll);
        outlineColor(true);
        dropOutline.setVisibility(View.VISIBLE);
    }

    /** The frame where a widget would land (or what a resize would cover), in root coordinates; red when blocked. */
    private void showOutline(Rect onRoot, boolean ok) {
        FrameLayout.LayoutParams olp = new FrameLayout.LayoutParams(onRoot.width(), onRoot.height());
        olp.leftMargin = onRoot.left;
        olp.topMargin = onRoot.top;
        dropOutline.setLayoutParams(olp);
        outlineColor(ok);
        dropOutline.setVisibility(View.VISIBLE);
    }

    private void outlineColor(boolean ok) {
        int c = ok ? Th.accent(this) : Th.danger();
        outlineBg.setColor(Th.withAlpha(c, ok ? 40 : 60));
        outlineBg.setStroke(U.dp(this, 2), c);
    }

    // -- hover => "this will make a folder" --

    private final Runnable hoverRun = new Runnable() {
        @Override public void run() {
            if (hoverOcc == null) return;
            mergeReady = true;
            hoverView = findView(hoverOcc);
            if (hoverView != null) hoverView.animate().scaleX(1.18f).scaleY(1.18f).setDuration(120).start();
        }
    };

    private void updateHover(int container, int page, int cx, int cy, boolean center) {
        long key = ((long) container << 40) | ((long) page << 20) | (cy << 8) | (cx << 1) | (center ? 1 : 0);
        if (key == hoverKey) return;
        clearHover();
        hoverKey = key;
        Item occ = store.at(container, page, cx, cy, dragItem);
        if (center && !layoutLocked && occ != null && occ.type != Item.WIDGET && dragItem.isIcon()) {
            // aimed at the middle of another icon: it grows to show a folder will be made
            hoverOcc = occ;
            ui.postDelayed(hoverRun, 150);
        }
    }

    // -- hover inside the drawer => "this will make a drawer folder" --

    private final Runnable drawerHoverRun = new Runnable() {
        @Override public void run() {
            if (drawerHoverPos < 0) return;
            drawerMergeReady = true;
            drawerHoverView = drawer.viewAt(drawerHoverPos);
            if (drawerHoverView != null) drawerHoverView.animate().scaleX(1.18f).scaleY(1.18f).setDuration(120).start();
        }
    };

    private void updateDrawerHover(float rx, float ry) {
        int pos = drawer.positionAt(rx, ry);
        Object target = drawer.entryAt(pos);
        boolean aimed = pos >= 0 && drawer.inCenter(pos, rx, ry) && dragItem != null;
        if (dragFrom == FROM_DFENTRY) {
            aimed = aimed && target instanceof Item && target != dragItem; // folders swap with folders only
        } else if (dragFrom == FROM_DFOLDER) {
            // an app dragged out of a drawer folder can be dropped onto a different folder
            aimed = aimed && target instanceof Item && ((Item) target).id != dragItem.folderId;
        } else {
            aimed = aimed && !(target instanceof Apps.App && ((Apps.App) target).key.equals(dragItem.key()));
        }
        aimed = aimed && !isPrivate(target);
        int key = aimed ? pos : -1;
        if (key == drawerHoverPos) return;
        clearDrawerHover();
        if (aimed) {
            drawerHoverPos = pos;
            ui.postDelayed(drawerHoverRun, 150);
        }
    }

    private void clearDrawerHover() {
        ui.removeCallbacks(drawerHoverRun);
        if (drawerHoverView != null) drawerHoverView.animate().scaleX(1f).scaleY(1f).setDuration(120).start();
        drawerHoverView = null;
        drawerHoverPos = -1;
        drawerMergeReady = false;
    }

    private void clearHover() {
        ui.removeCallbacks(hoverRun);
        if (hoverView != null) hoverView.animate().scaleX(1f).scaleY(1f).setDuration(120).start();
        hoverView = null;
        hoverOcc = null;
        mergeReady = false;
        hoverKey = -1;
    }

    // -- edge hold => flip page --

    private final Runnable edgeRun = new Runnable() {
        @Override public void run() {
            if (!dragging || edgeDir == 0) return;
            if (drawerOpen && dragFrom == FROM_DRAWER) {
                closeDrawer(); // continue the same drag over the home screen
                flipX = lastX;
                flipY = lastY;
                flipped = true;
                homePill.setVisibility(View.GONE);
                overPill = false;
                edgeDir = 0;
                return;
            }
            int cur = pager.getCurrentPage(), n = pager.getPageCount();
            if (edgeDir < 0) {
                if (cur > 0) pager.snapToPage(cur - 1);
            } else if (cur < n - 1) {
                pager.snapToPage(cur + 1);
            } else if (!dragExtraPage && lastPageHasItems(cur)) {
                dragExtraPage = true; // dragging past the last page creates a new one
                rebind();
                pager.snapToPage(n);
            }
            ui.postDelayed(this, 800);
        }
    };

    private boolean lastPageHasItems(int page) {
        for (Item i : store.items) {
            if (i != dragItem && i.container == Item.DESKTOP && i.page == page) return true;
        }
        return false;
    }

    private void setEdge(int dir) {
        if (dir == edgeDir) return;
        ui.removeCallbacks(edgeRun);
        edgeDir = dir;
        if (dir != 0) ui.postDelayed(edgeRun, dir == 2 ? 350 : 600);
    }

    // -- finishing --

    private void endDragUi() {
        ui.removeCallbacks(edgeRun);
        edgeDir = 0;
        clearHover();
        clearDrawerHover();
        drawer.highlightTray(null);
        trayTarget = null;
        flipped = false;
        dropOutline.setVisibility(View.GONE);
        homePill.setVisibility(View.GONE);
        homePill.setScaleX(1f);
        homePill.setScaleY(1f);
        if (proxy != null) root.removeView(proxy);
        proxy = null;
        dragging = false;
        dragItem = null;
        dragExtraPage = false;
    }

    private void cancelDrag() {
        boolean placing = dragFrom == FROM_PICKER;
        dismissMenu();
        endDragUi();
        rebind();
        if (placing) {
            placingInfo = null;
            widgetPicker.unpark();
        }
    }

    private void onDrop() {
        Item it = dragItem;
        boolean merge = mergeReady;
        int kind = tKind, page = tPage, x = tX, y = tY, index = tIndex;
        int from = dragFrom;
        int dPos = drawerHoverPos;
        boolean dMerge = drawerMergeReady;
        Object tray = trayTarget;
        int rPos = dReorderPos;
        boolean rAfter = dReorderAfter;
        boolean onPill = overPill;
        overPill = false;
        boolean orgMode = drawerOpen && drawer.isOrganizing();
        boolean tapHold = !dragMoved; // held but not dragged: nothing moves, menu stays
        endDragUi();
        if (from == FROM_PICKER) {
            boolean lands = kind == T_CELL && store.areaFree(it, page, x, y, it.spanX, it.spanY, cols, rows);
            finishPlacing(lands ? new Store.Spot(page, x, y, it.spanX, it.spanY) : null);
            return;
        }
        if (tapHold) {
            drawer.rebuild(); // un-dim the held icon; any menu stays open for the user to tap
            rebind();
            return;
        }

        pendingFolder = 0;
        if (it.type == Item.WIDGET) {
            dropWidget(it, kind, page, x, y);
            return;
        }
        switch (kind) {
            case T_FOLDER:
                if (it.container == Item.IN_FOLDER) {
                    Item parent = store.find(it.folderId);
                    if (parent != null && parent.sort == 1) {
                        parent.sort = 0; // dragging means "I want it my way"
                        Toast.makeText(this, "Folder switched to manual order", Toast.LENGTH_SHORT).show();
                    }
                    store.reorderInFolder(it, index);
                }
                break;
            case T_DRAWER:
                if (orgMode) {
                    // Organize mode: drop on a tray folder (or "+ New"); dropping on the list takes
                    // an app out of its folder. Everything is undoable from the snackbar.
                    if (it.key() == null) break; // a folder or shortcut has no app to move
                    if (tray != null) drawer.handleTrayDrop(tray, it.key());
                    else if (from == FROM_DFOLDER) drawer.handleTakeOut(it.key());
                } else if (from == FROM_DRAWER && onPill) {
                    addToHome(it); // released on the "place on Home screen" target
                } else if (from == FROM_DFENTRY) {
                    Object target = drawer.entryAt(rPos);
                    if (target != null && target != it) reorderDrawer(it, target, rAfter);
                } else if (from == FROM_DFOLDER) {
                    Object target = dMerge && dPos >= 0 ? drawer.entryAt(dPos) : null;
                    if (target instanceof Item && ((Item) target).id != it.folderId && it.key() != null) {
                        store.addOrMoveToDrawerFolder(it.key(), (Item) target); // folder -> folder
                    } else {
                        store.items.remove(it); // dropped on the list: back to the plain list
                    }
                } else if (from == FROM_DRAWER && dMerge && dPos >= 0 && it.key() != null) {
                    Object target = drawer.entryAt(dPos);
                    if (target instanceof Item) {
                        store.addOrMoveToDrawerFolder(it.key(), (Item) target);
                    } else if (target instanceof Apps.App) {
                        pendingFolder = store.createDrawerFolder(((Apps.App) target).key, it.key());
                    }
                } else if (from == FROM_DRAWER && rPos >= 0) {
                    Object target = drawer.entryAt(rPos);
                    if (target != null) reorderDrawer(it, target, rAfter);
                }
                break;
            case T_DOCK:
            case T_CELL: {
                int container = kind == T_DOCK ? Item.DOCK : Item.DESKTOP;
                // locked: an icon dropped on another lands in the nearest free cell, it never makes a folder
                int res = store.place(it, container, kind == T_DOCK ? 0 : page, x,
                        kind == T_DOCK ? 0 : y, merge && !layoutLocked, cols, rows, dockCols);
                if (res == Store.FAILED) {
                    Toast.makeText(this, "No room on the home screen", Toast.LENGTH_SHORT).show();
                } else if (res == Store.NEW_FOLDER) {
                    pendingFolder = store.lastFolderId;
                }
                break;
            }
            default:
                break; // dropped on nothing: item stays where it was
        }
        store.normalize();
        store.save();
        rebind();
        if (pendingFolder != 0) {
            Item f = store.find(pendingFolder);
            if (f != null) folderPopup.open(f, fingerRect());
        }
    }

    private void dropWidget(Item w, int kind, int page, int x, int y) {
        if (kind == T_CELL && store.areaFree(w, page, x, y, w.spanX, w.spanY, cols, rows)) {
            store.moveTo(w, Item.DESKTOP, page, x, y);
        } else if (kind == T_CELL || kind == T_DOCK) {
            Toast.makeText(this, "No room there", Toast.LENGTH_SHORT).show();
        }
        store.normalize();
        store.save();
        rebind();
    }
}
