package dev.malay.shelf;

import android.app.AlertDialog;
import android.content.Context;
import android.content.DialogInterface;
import android.graphics.Color;
import android.graphics.Rect;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.view.WindowManager;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.AbsListView;
import android.widget.AdapterView;
import android.widget.BaseAdapter;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.GridView;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.Locale;

/**
 * Full-screen app list with search.
 *
 * Normal mode: drawer folders first, then every app that is not inside one; hold an app for its
 * menu (and keep going to drag it).
 * Organize mode: a compact grid of only the apps that are not in a folder yet. Tap to tick, then
 * tap a folder in the bar at the top to move all ticked apps into it, or "+ New" to make a folder.
 *
 * The search bar can sit at the top or the bottom of the screen.
 */
final class AppDrawer extends FrameLayout {
    private static final int SORT_AZ = 0, SORT_NEWEST = 2;
    /** Below this many entries the whole list is in view and a letter strip is only clutter. */
    private static final int LETTER_STRIP_FROM = 12;

    private final LauncherActivity host;
    private final EditText search;
    private final TextView organizeBtn, moreBtn;
    private final LinearLayout col, topRow;
    private final GridView grid;
    private final LetterStrip strip;
    private final FrameLayout gridBox;
    private final ArrayList<Object> shown = new ArrayList<>();
    private final BaseAdapter adapter;
    private float downY;
    private boolean atTopOnDown, closeFired;
    private boolean atEndOnDown;
    /** How long the list must have rested at its end before a swipe up leaves the drawer. */
    private static final int END_REST_MS = 400;
    private boolean scrolling;
    private long scrollStopped;
    private float pressX, pressY;
    private int pressPos = -1;
    private boolean searchBottom;

    // the private space tab; the row shows only while there is a private space to offer
    private final LinearLayout tabs, lockedPane;
    private final TextView tabApps, tabPrivate, lockChip;
    private boolean privateTab;

    // organize mode
    private boolean organizing;
    private int sortMode;
    private final LinkedHashSet<AppKey> selected = new LinkedHashSet<>();
    private int anchor = -1;
    private final HorizontalScrollView chipsScroll;
    private final TextView leftTxt, chipAz, chipNewest, chipAll;
    private final LinearLayout snack;
    private final TextView snackMsg;
    private final LinearLayout trayPanel;
    private final TextView newTile;
    private final HorizontalScrollView trayScroll;
    private final LinearLayout tray;
    private String undoSnapshot;
    private boolean backArmed;
    private final Runnable hideSnack = new Runnable() {
        @Override public void run() { hideUndo(); }
    };
    private final Runnable disarm = new Runnable() {
        @Override public void run() { backArmed = false; }
    };

    /** Lift an entry after ~0.25 s, like on the home screen. */
    private final Runnable lift = new Runnable() {
        @Override public void run() {
            if (pressPos >= 0 && pressPos < shown.size()) {
                int p = pressPos;
                pressPos = -1;
                host.onDrawerEntryHeld(shown.get(p), viewAt(p));
            }
        }
    };

    AppDrawer(final LauncherActivity host) {
        super(host);
        this.host = host;
        setBackgroundColor(Th.surface(host));
        // swallow touches so nothing leaks through to the home screen underneath
        setClickable(true);
        sortMode = host.getSharedPreferences("prefs", Context.MODE_PRIVATE).getInt("orgSort", SORT_AZ);
        if (sortMode != SORT_NEWEST) sortMode = SORT_AZ; // the old "Color" sort is gone
        searchBottom = host.getSharedPreferences("prefs", Context.MODE_PRIVATE).getBoolean("searchBottom", false);

        col = new LinearLayout(host);
        col.setOrientation(LinearLayout.VERTICAL);
        addView(col, new LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        // ---- search row: search field + quiet "more" button (becomes "Done" while organizing) ----
        topRow = new LinearLayout(host);
        topRow.setOrientation(LinearLayout.HORIZONTAL);
        topRow.setGravity(Gravity.CENTER_VERTICAL);

        search = new EditText(host);
        search.setHint("Search apps");
        search.setHintTextColor(Th.textDim(host));
        search.setTextColor(Th.text(host));
        search.setTextSize(16);
        search.setSingleLine(true);
        search.setInputType(InputType.TYPE_CLASS_TEXT);
        search.setImeOptions(EditorInfo.IME_ACTION_SEARCH);
        search.setPadding(U.dp(host, 20), 0, U.dp(host, 20), 0);
        search.setGravity(Gravity.CENTER_VERTICAL);
        search.setBackground(pill(Th.fill(host), 26));
        topRow.addView(search, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f));

        organizeBtn = new TextView(host);
        organizeBtn.setText("Done");
        organizeBtn.setTextColor(Th.text(host));
        organizeBtn.setTextSize(14);
        organizeBtn.setGravity(Gravity.CENTER);
        organizeBtn.setPadding(U.dp(host, 16), 0, U.dp(host, 16), 0);
        organizeBtn.setBackground(pill(Th.withAlpha(Th.accent(host), 110), 26));
        organizeBtn.setOnClickListener(new OnClickListener() {
            @Override public void onClick(View v) { requestExit(); }
        });
        LinearLayout.LayoutParams olp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.MATCH_PARENT);
        olp.leftMargin = U.dp(host, 8);
        topRow.addView(organizeBtn, olp);
        organizeBtn.setVisibility(GONE); // only shown while organizing

        moreBtn = new TextView(host);
        moreBtn.setText("⋮");
        moreBtn.setTextColor(Th.text(host));
        moreBtn.setTextSize(22);
        moreBtn.setGravity(Gravity.CENTER);
        moreBtn.setContentDescription("More options");
        moreBtn.setBackground(pill(Th.fill(host), 26));
        moreBtn.setOnClickListener(new OnClickListener() {
            @Override public void onClick(View v) { host.showDrawerMenu(v); }
        });
        LinearLayout.LayoutParams mlp = new LinearLayout.LayoutParams(U.dp(host, 48), ViewGroup.LayoutParams.MATCH_PARENT);
        mlp.leftMargin = U.dp(host, 8);
        topRow.addView(moreBtn, mlp);

        // ---- tabs: Apps | Private, with Lock at the far end ----
        tabs = new LinearLayout(host);
        tabs.setOrientation(LinearLayout.HORIZONTAL);
        tabs.setPadding(U.dp(host, 16), U.dp(host, 2), U.dp(host, 16), U.dp(host, 6));
        tabApps = chip("Apps", new OnClickListener() {
            @Override public void onClick(View v) { showTab(false); }
        }, tabs);
        tabPrivate = chip("Private", new OnClickListener() {
            @Override public void onClick(View v) { showTab(true); }
        }, tabs);
        tabs.addView(new View(host), new LinearLayout.LayoutParams(0, 0, 1f));
        lockChip = chip("Lock", new OnClickListener() {
            @Override public void onClick(View v) { host.setProfilePaused(host.apps.privateProfile, true); }
        }, tabs);
        // an action, not a third tab: outlined, with a padlock
        GradientDrawable outline = pill(Color.TRANSPARENT, 17);
        outline.setStroke(U.dp(host, 1), Th.accent(host));
        lockChip.setBackground(outline);
        lockChip.setTextColor(Th.accent(host));
        android.graphics.drawable.Drawable padlock = host.getDrawable(R.drawable.ic_lock).mutate();
        padlock.setTint(Th.accent(host));
        padlock.setBounds(0, 0, U.dp(host, 16), U.dp(host, 16));
        lockChip.setCompoundDrawables(padlock, null, null, null);
        lockChip.setCompoundDrawablePadding(U.dp(host, 6));
        lockedPane = new LinearLayout(host);
        lockedPane.setGravity(Gravity.CENTER);
        TextView unlock = chip("Unlock private space", new OnClickListener() {
            @Override public void onClick(View v) { host.setProfilePaused(host.apps.privateProfile, false); }
        }, lockedPane);
        styleChip(unlock, true);

        // ---- organize: chips row ----
        chipsScroll = new HorizontalScrollView(host);
        chipsScroll.setHorizontalScrollBarEnabled(false);
        chipsScroll.setVisibility(GONE);
        LinearLayout chips = new LinearLayout(host);
        chips.setOrientation(LinearLayout.HORIZONTAL);
        chips.setGravity(Gravity.CENTER_VERTICAL);
        chips.setPadding(U.dp(host, 16), U.dp(host, 6), U.dp(host, 16), U.dp(host, 6));
        chipsScroll.addView(chips);

        leftTxt = new TextView(host);
        leftTxt.setTextColor(Th.textDim(host));
        leftTxt.setTextSize(13);
        leftTxt.setPadding(0, 0, U.dp(host, 12), 0);
        leftTxt.setOnClickListener(new OnClickListener() {
            @Override public void onClick(View v) {
                if (!selected.isEmpty()) {
                    selected.clear();
                    refreshOrganizeUi();
                }
            }
        });
        chips.addView(leftTxt);
        chipAz = chip("A–Z", new OnClickListener() {
            @Override public void onClick(View v) { setSort(SORT_AZ); }
        }, chips);
        chipNewest = chip("Newest", new OnClickListener() {
            @Override public void onClick(View v) { setSort(SORT_NEWEST); }
        }, chips);
        chipAll = chip("Select all", new OnClickListener() {
            @Override public void onClick(View v) { toggleSelectAll(); }
        }, chips);

        // ---- organize: folder bar. "+ New" is pinned first, the folders scroll beside it ----
        trayPanel = new LinearLayout(host);
        trayPanel.setOrientation(LinearLayout.HORIZONTAL);
        trayPanel.setGravity(Gravity.CENTER_VERTICAL);
        trayPanel.setVisibility(GONE);
        GradientDrawable bp = new GradientDrawable();
        bp.setColor(Th.withAlpha(Th.card(host), 215));
        bp.setCornerRadius(U.dp(host, 24));
        trayPanel.setBackground(bp);
        trayPanel.setPadding(U.dp(host, 10), U.dp(host, 6), U.dp(host, 6), U.dp(host, 6));

        newTile = new TextView(host);
        newTile.setText("+\nNew");
        newTile.setTextColor(Th.text(host));
        newTile.setTextSize(13);
        newTile.setGravity(Gravity.CENTER);
        GradientDrawable nt = new GradientDrawable();
        nt.setColor(Th.fill(host));
        nt.setCornerRadius(U.dp(host, 18));
        nt.setStroke(U.dp(host, 1), Th.stroke(host));
        newTile.setBackground(nt);
        newTile.setTag("new");
        newTile.setOnClickListener(new OnClickListener() {
            @Override public void onClick(View v) { promptNewFolder(usableSelection()); }
        });
        trayPanel.addView(newTile, new LinearLayout.LayoutParams(U.dp(host, 64), U.dp(host, 64)));

        View sep = new View(host);
        sep.setBackgroundColor(Th.divider(host));
        LinearLayout.LayoutParams sepLp = new LinearLayout.LayoutParams(Math.max(1, U.dp(host, 1)), U.dp(host, 44));
        sepLp.setMargins(U.dp(host, 8), 0, U.dp(host, 4), 0);
        trayPanel.addView(sep, sepLp);

        trayScroll = new HorizontalScrollView(host);
        trayScroll.setHorizontalScrollBarEnabled(false);
        tray = new LinearLayout(host);
        tray.setOrientation(LinearLayout.HORIZONTAL);
        trayScroll.addView(tray);
        trayPanel.addView(trayScroll, new LinearLayout.LayoutParams(0, U.dp(host, 88), 1f));

        // ---- grid ----
        grid = new GridView(host);
        grid.setNumColumns(host.drawerCols);
        grid.setStretchMode(GridView.STRETCH_COLUMN_WIDTH);
        grid.setVerticalSpacing(U.dp(host, 4));
        grid.setSelector(new ColorDrawable(Color.TRANSPARENT));
        grid.setVerticalScrollBarEnabled(false);
        grid.setOverScrollMode(OVER_SCROLL_NEVER);
        grid.setPadding(U.dp(host, 8), U.dp(host, 4), U.dp(host, 8), U.dp(host, 8));
        grid.setClipToPadding(false);
        grid.setOnScrollListener(new android.widget.AbsListView.OnScrollListener() {
            @Override public void onScrollStateChanged(android.widget.AbsListView v, int state) {
                boolean now = state != SCROLL_STATE_IDLE;
                if (scrolling && !now) scrollStopped = android.os.SystemClock.uptimeMillis();
                scrolling = now;
            }
            @Override public void onScroll(android.widget.AbsListView v, int first, int visible, int total) {}
        });
        strip = new LetterStrip(host, this::jumpToLetter);
        gridBox = new FrameLayout(host);
        gridBox.addView(grid, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        gridBox.addView(strip, new FrameLayout.LayoutParams(U.dp(host, 20), ViewGroup.LayoutParams.MATCH_PARENT, Gravity.END));

        // ---- undo snackbar ----
        snack = new LinearLayout(host);
        snack.setOrientation(LinearLayout.HORIZONTAL);
        snack.setGravity(Gravity.CENTER_VERTICAL);
        snack.setBackground(pill(Color.argb(235, 52, 56, 66), 18));
        snack.setPadding(U.dp(host, 18), 0, U.dp(host, 6), 0);
        snack.setVisibility(GONE);
        snackMsg = new TextView(host);
        snackMsg.setTextColor(Color.WHITE);
        snackMsg.setTextSize(14);
        snack.addView(snackMsg, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView undo = new TextView(host);
        undo.setText("Undo");
        undo.setTextColor(Color.rgb(138, 180, 248));
        undo.setTextSize(14);
        undo.setGravity(Gravity.CENTER);
        undo.setPadding(U.dp(host, 14), 0, U.dp(host, 14), 0);
        undo.setOnClickListener(new OnClickListener() {
            @Override public void onClick(View v) { undo(); }
        });
        snack.addView(undo, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.MATCH_PARENT));

        layoutColumn();

        adapter = new BaseAdapter() {
            @Override public int getCount() { return shown.size(); }
            @Override public Object getItem(int i) { return shown.get(i); }
            @Override public long getItemId(int i) { return i; }

            @Override
            public View getView(int i, View convert, ViewGroup parent) {
                // A fresh cell per bind: a recycled GridView cell drops out of the accessibility tree once its
                // app changes (search, Organize), so TalkBack and UI tests miss it. Cells are cheap to make.
                IconView v = new IconView(host);
                v.setOnSurface();
                v.setIconSize(organizing ? U.dp(host, 52 * host.iconScale) : host.iconSize);
                v.setCompact(organizing);
                v.setAlpha(1f);
                v.setScaleX(1f);
                v.setScaleY(1f);
                v.setLayoutParams(new AbsListView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                        Math.round(U.dp(host, organizing ? 94 : 100) * Math.max(1f, host.iconScale))));
                Object e = shown.get(i);
                if (e instanceof Item) {
                    v.setChecked(false);
                    v.bindFolder((Item) e, host.previewFor((Item) e));
                    v.setDotKeys(host.dotKeys(host.store.children(((Item) e).id)));
                } else {
                    Apps.App a = (Apps.App) e;
                    v.bindApp(null, a.label, a.icon);
                    v.setChecked(organizing && selected.contains(a.key));
                    v.setDotKeys(AppKey.pkg(a.key.cn.getPackageName(), a.key.user));
                }
                return v;
            }
        };
        grid.setAdapter(adapter);
        grid.setOnItemClickListener(new AdapterView.OnItemClickListener() {
            @Override public void onItemClick(AdapterView<?> p, View v, int pos, long id) {
                Object e = shown.get(pos);
                if (organizing) {
                    if (e instanceof Apps.App) onOrganizeTap(pos, v);
                } else if (e instanceof Item) {
                    host.openFolder((Item) e, v);
                } else {
                    host.launchApp(((Apps.App) e).key, v);
                }
            }
        });
        grid.setOnItemLongClickListener(new AdapterView.OnItemLongClickListener() {
            @Override public boolean onItemLongClick(AdapterView<?> p, View v, int pos, long id) {
                return true; // the quick lift in dispatchTouchEvent handles holds in both modes
            }
        });

        search.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int b, int c) {}
            @Override public void onTextChanged(CharSequence s, int a, int b, int c) {}
            @Override public void afterTextChanged(Editable s) { rebuild(); }
        });
        search.setOnEditorActionListener(new TextView.OnEditorActionListener() {
            @Override public boolean onEditorAction(TextView v, int action, android.view.KeyEvent ev) {
                if (!organizing && !shown.isEmpty() && shown.get(0) instanceof Apps.App) {
                    host.launchApp(((Apps.App) shown.get(0)).key, null);
                }
                return true;
            }
        });
    }

    // ---- layout: the search row is first (top) or last (bottom) -------------------------------

    private void layoutColumn() {
        col.removeAllViews();
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, U.dp(host, 52));
        if (searchBottom) tlp.setMargins(U.dp(host, 16), U.dp(host, 6), U.dp(host, 16), U.dp(host, 10));
        else tlp.setMargins(U.dp(host, 16), U.dp(host, 12), U.dp(host, 16), U.dp(host, 8));
        if (!searchBottom) {
            col.addView(topRow, tlp);
            col.addView(tabs);
        }
        col.addView(chipsScroll, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        LinearLayout.LayoutParams plp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        plp.setMargins(U.dp(host, 12), 0, U.dp(host, 12), U.dp(host, 4));
        col.addView(trayPanel, plp);
        col.addView(gridBox, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        col.addView(lockedPane, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, U.dp(host, 48));
        slp.setMargins(U.dp(host, 16), U.dp(host, 4), U.dp(host, 16), U.dp(host, 6));
        col.addView(snack, slp);
        if (searchBottom) { // within thumb reach, like the search box
            col.addView(tabs);
            col.addView(topRow, tlp);
        }
    }

    /** Setting: search bar at the bottom (thumb reach) or the top. */
    void setSearchBottom(boolean bottom) {
        if (searchBottom == bottom) return;
        searchBottom = bottom;
        host.getSharedPreferences("prefs", Context.MODE_PRIVATE).edit().putBoolean("searchBottom", bottom).apply();
        layoutColumn();
    }

    boolean isSearchBottom() { return searchBottom; }

    // ---- small view helpers ----------------------------------------------------------

    private GradientDrawable pill(int color, float radiusDp) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(U.dp(host, radiusDp));
        return g;
    }

    private TextView chip(String text, OnClickListener l, LinearLayout parent) {
        TextView t = new TextView(host);
        t.setText(text);
        t.setTextColor(Th.text(host));
        t.setTextSize(13);
        t.setGravity(Gravity.CENTER);
        t.setPadding(U.dp(host, 14), 0, U.dp(host, 14), 0);
        t.setOnClickListener(l);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, U.dp(host, 34));
        lp.rightMargin = U.dp(host, 8);
        parent.addView(t, lp);
        return t;
    }

    private void styleChip(TextView t, boolean active) {
        t.setBackground(pill(active ? Th.withAlpha(Th.accent(host), 120) : Th.fill(host), 17));
    }

    // ---- list building -----------------------------------------------------------------

    /** Re-read apps and drawer folders from the launcher and redraw the list. */
    void rebuild() {
        String q = search.getText().toString().trim().toLowerCase(Locale.getDefault());
        shown.clear();
        refreshTabs();
        HashSet<AppKey> members = host.store.drawerMembers();
        if (organizing) {
            int left = 0;
            ArrayList<Apps.App> list = new ArrayList<>();
            for (Apps.App a : host.apps.list) {
                if (members.contains(a.key)) continue;
                left++;
                if (q.isEmpty() || a.label.toLowerCase(Locale.getDefault()).contains(q)) list.add(a);
            }
            if (sortMode == SORT_NEWEST) {
                Collections.sort(list, new Comparator<Apps.App>() {
                    @Override public int compare(Apps.App a, Apps.App b) { return Long.compare(b.installed, a.installed); }
                });
            }
            shown.addAll(list);
            unsortedLeft = left;
            // drop ticks for apps that are no longer installed
            selected.retainAll(installedSet());
        } else if (q.isEmpty() && !privateTab) {
            shown.addAll(autoOrder(members));
            applyFreeOrder(shown);
        } else {
            for (Apps.App a : privateTab ? host.apps.privateList : host.apps.list) {
                if (a.label.toLowerCase(Locale.getDefault()).contains(q)) shown.add(a);
            }
        }
        adapter.notifyDataSetChanged();
        updateStrip(q.isEmpty());
        if (organizing) refreshOrganizeUi();
    }

    private String labelOf(Object e) {
        return e instanceof Item ? ((Item) e).title : ((Apps.App) e).label;
    }

    /** The A-Z strip is for a long list in its normal view: not while searching or organizing. */
    private void updateStrip(boolean noQuery) {
        boolean on = noQuery && !organizing && shown.size() >= LETTER_STRIP_FROM;
        strip.setVisibility(on ? VISIBLE : GONE);
        if (!on) return;
        boolean[] present = new boolean[LetterStrip.SLOTS];
        for (Object e : shown) present[LetterStrip.slot(labelOf(e))] = true;
        strip.setPresent(present);
    }

    /** The first entry under the letter; a letter with none goes to the next one that has some. */
    private void jumpToLetter(int slot) {
        int best = LetterStrip.SLOTS, at = -1;
        for (int i = 0; i < shown.size(); i++) {
            int s = LetterStrip.slot(labelOf(shown.get(i)));
            if (s >= slot && s < best) {
                best = s;
                at = i;
            }
        }
        if (at >= 0) grid.setSelection(at);
        else grid.setSelection(shown.size() - 1);
    }

    private int unsortedLeft;

    private void showTab(boolean isPrivate) {
        if (privateTab == isPrivate) return;
        privateTab = isPrivate;
        search.setText(""); // rebuilds
        grid.setSelection(0);
    }

    private void refreshTabs() {
        boolean offered = host.apps.privateProfile != null && !host.apps.privateHidden;
        if (!offered || organizing) privateTab = false;
        tabs.setVisibility(offered && !organizing ? VISIBLE : GONE);
        styleChip(tabApps, !privateTab);
        tabApps.setSelected(!privateTab);
        styleChip(tabPrivate, privateTab);
        tabPrivate.setSelected(privateTab);
        boolean locked = privateTab && host.apps.privateLocked;
        lockChip.setVisibility(privateTab && !locked ? VISIBLE : GONE);
        lockedPane.setVisibility(locked ? VISIBLE : GONE);
        grid.setVisibility(locked ? GONE : VISIBLE);
    }

    /** Automatic order: folders in their own order, then apps A-Z. */
    private ArrayList<Object> autoOrder(HashSet<AppKey> members) {
        ArrayList<Object> base = new ArrayList<>(host.store.drawerFolders());
        for (Apps.App a : host.apps.list) if (!members.contains(a.key)) base.add(a);
        return base;
    }

    static String keyOfEntry(Object o) {
        return o instanceof Item ? Store.keyOf((Item) o) : Store.keyOf(((Apps.App) o).key);
    }

    /** Keys of the drawer exactly as it looks right now (so a reorder never makes anything jump). */
    ArrayList<String> currentKeys() {
        ArrayList<Object> list = autoOrder(host.store.drawerMembers());
        applyFreeOrder(list);
        ArrayList<String> out = new ArrayList<>();
        for (Object o : list) out.add(keyOfEntry(o));
        return out;
    }

    /** Stable sort by the user's free order; entries not in it (new apps) stay at the end. */
    private void applyFreeOrder(ArrayList<Object> list) {
        ArrayList<String> order = host.store.drawerOrder;
        if (order.isEmpty()) return;
        HashMap<String, Integer> rankOfKey = new HashMap<>();
        for (int i = 0; i < order.size(); i++) rankOfKey.putIfAbsent(order.get(i), i);
        HashMap<Object, Integer> rank = new HashMap<>();
        for (Object o : list) rank.put(o, rankOfKey.getOrDefault(keyOfEntry(o), Integer.MAX_VALUE));
        list.sort(Comparator.comparing(rank::get));
    }

    private HashSet<AppKey> installedSet() {
        HashSet<AppKey> s = new HashSet<>();
        for (Apps.App a : host.apps.list) s.add(a.key);
        return s;
    }

    // ---- selection API used by the folder popup and by drag & drop ----

    boolean isTicked(AppKey k) { return selected.contains(k); }

    int tickedCount() { return selected.size(); }

    /** Tick / untick an app (used for apps inside an open folder). */
    void toggleTick(AppKey k) {
        if (!selected.remove(k)) selected.add(k);
        refreshOrganizeUi();
    }

    /** The folder-bar tile under a raw screen point: a folder (Item) or the "+ New" tile ("new"). */
    Object trayTargetAt(float rawX, float rawY) {
        if (!organizing) return null;
        Rect r = new Rect();
        if (newTile.getGlobalVisibleRect(r) && r.contains((int) rawX, (int) rawY)) return newTile.getTag();
        for (int i = 0; i < tray.getChildCount(); i++) {
            View c = tray.getChildAt(i);
            if (c.getGlobalVisibleRect(r) && r.contains((int) rawX, (int) rawY)) return c.getTag();
        }
        return null;
    }

    /** Grow the tile a drag is hovering over. */
    void highlightTray(Object target) {
        grow(newTile, target != null && newTile.getTag() == target);
        for (int i = 0; i < tray.getChildCount(); i++) {
            View c = tray.getChildAt(i);
            grow(c, target != null && c.getTag() == target);
        }
    }

    private void grow(View v, boolean on) {
        float s = on ? 1.18f : 1f;
        if (v.getScaleX() != s) v.animate().scaleX(s).scaleY(s).setDuration(100).start();
    }

    /** An app was dropped on a tile. Dragging a ticked app carries every ticked app along. */
    void handleTrayDrop(Object target, AppKey dragged) {
        ArrayList<AppKey> list = new ArrayList<>();
        if (selected.contains(dragged)) list.addAll(usableSelection()); else list.add(dragged);
        if (target instanceof Item) moveToFolder(list, (Item) target);
        else promptNewFolder(list);
    }

    /** Dragged out of an open folder and dropped on the list: back to the plain list. */
    void handleTakeOut(AppKey dragged) {
        ArrayList<AppKey> list = new ArrayList<>();
        if (selected.contains(dragged)) list.addAll(usableSelection()); else list.add(dragged);
        takeOut(list);
    }

    /** "Remove from folder" button of an open folder: ticked apps go back to the plain list. */
    void takeOutSelected() {
        takeOut(usableSelection());
    }

    private void takeOut(ArrayList<AppKey> list) {
        HashSet<AppKey> members = host.store.drawerMembers();
        ArrayList<AppKey> real = new ArrayList<>();
        for (AppKey k : list) if (members.contains(k)) real.add(k);
        if (real.isEmpty()) return;
        String snap = host.store.snapshot();
        for (AppKey k : real) host.store.removeFromDrawerFolders(k);
        finishBulk(snap, real.size() + (real.size() == 1 ? " app" : " apps") + " removed from folder");
    }

    void moveSelectedTo(Item folder) {
        moveToFolder(usableSelection(), folder);
    }

    void newFolderForSelection() {
        promptNewFolder(usableSelection());
    }

    // ---- organize mode -----------------------------------------------------------------

    boolean isOrganizing() { return organizing; }

    /** Re-apply the drawer column count (after the settings changed). */
    void applyColumns() {
        grid.setNumColumns(organizing ? Math.min(8, host.drawerCols + 1) : host.drawerCols);
        adapter.notifyDataSetChanged();
    }

    void startOrganize() {
        if (!organizing) enterOrganize();
    }

    private void enterOrganize() {
        organizing = true;
        selected.clear();
        anchor = -1;
        backArmed = false;
        organizeBtn.setVisibility(VISIBLE);
        moreBtn.setVisibility(GONE);
        chipsScroll.setVisibility(VISIBLE);
        trayPanel.setVisibility(VISIBLE);
        grid.setNumColumns(Math.min(8, host.drawerCols + 1));
        hideKeyboard();
        rebuild();
    }

    void exitOrganize() {
        if (!organizing) return;
        organizing = false;
        selected.clear();
        backArmed = false;
        hideUndo();
        organizeBtn.setVisibility(GONE);
        moreBtn.setVisibility(VISIBLE);
        chipsScroll.setVisibility(GONE);
        trayPanel.setVisibility(GONE);
        grid.setNumColumns(host.drawerCols);
        rebuild();
    }

    /** "Done": leaves at once, unless apps are ticked; then it asks you to press again. */
    private void requestExit() {
        if (!selected.isEmpty() && !backArmed) {
            armDiscard();
            return;
        }
        exitOrganize();
    }

    private void armDiscard() {
        backArmed = true;
        removeCallbacks(disarm);
        postDelayed(disarm, 2500);
        Toast.makeText(host, selected.size() + " selected. Press again to discard", Toast.LENGTH_SHORT).show();
    }

    private boolean keyboardShown() {
        WindowInsets wi = getRootWindowInsets();
        return wi != null && wi.isVisible(WindowInsets.Type.ime());
    }

    /**
     * Back button / gesture while the drawer is open. Returns true if it was used. In Organize mode
     * it never throws the selection away by accident: keyboard, then search text, then a "press
     * again" hint, then leave.
     */
    boolean onBack() {
        if (keyboardShown()) {
            hideKeyboard();
            search.clearFocus();
            return true;
        }
        if (!organizing) return false;
        if (search.getText().length() > 0) {
            search.setText("");
            return true;
        }
        requestExit();
        return true;
    }

    private void setSort(int mode) {
        sortMode = mode;
        host.getSharedPreferences("prefs", Context.MODE_PRIVATE).edit().putInt("orgSort", mode).apply();
        rebuild();
    }

    private void onOrganizeTap(int pos, View v) {
        Apps.App a = (Apps.App) shown.get(pos);
        if (!selected.remove(a.key)) selected.add(a.key);
        anchor = pos;
        backArmed = false;
        v.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
        refreshOrganizeUi();
    }

    private boolean allShownSelected() {
        if (shown.isEmpty()) return false;
        for (Object o : shown) if (!(o instanceof Apps.App) || !selected.contains(((Apps.App) o).key)) return false;
        return true;
    }

    private void toggleSelectAll() {
        boolean all = allShownSelected();
        for (Object o : shown) {
            if (!(o instanceof Apps.App)) continue;
            AppKey k = ((Apps.App) o).key;
            if (all) selected.remove(k); else selected.add(k);
        }
        refreshOrganizeUi();
    }

    /** Update the count, chips and the folder bar to match the current state. */
    private void refreshOrganizeUi() {
        styleChip(chipAz, sortMode == SORT_AZ);
        styleChip(chipNewest, sortMode == SORT_NEWEST);
        styleChip(chipAll, allShownSelected());
        chipAll.setText(allShownSelected() ? "Clear" : "Select all");
        if (selected.isEmpty()) {
            leftTxt.setText(unsortedLeft + " left");
        } else {
            leftTxt.setText(selected.size() + " selected  ✕");
        }
        adapter.notifyDataSetChanged();
        rebuildTray();
        host.refreshFolderPopup(); // keeps the open folder's buttons and ticks in step
    }

    private void rebuildTray() {
        tray.removeAllViews();
        float icon = 44 * host.iconScale; // folders grow with the Icon size setting, like everything else
        ViewGroup.LayoutParams tlp = trayScroll.getLayoutParams();
        tlp.height = U.dp(host, 44 + icon);
        trayScroll.setLayoutParams(tlp);
        for (final Item f : host.store.drawerFolders()) {
            IconView v = new IconView(host);
            v.setOnSurface();
            v.setIconSize(U.dp(host, icon));
            v.setCompact(true);
            v.bindFolder(f, host.previewFor(f));
            v.setOnClickListener(new OnClickListener() {
                @Override public void onClick(View x) {
                    if (selected.isEmpty()) host.openFolder(f, x); else moveToFolder(usableSelection(), f);
                }
            });
            v.setOnLongClickListener(new OnLongClickListener() {
                @Override public boolean onLongClick(View x) {
                    host.showFolderMenu(f, x); // rename / remove
                    return true;
                }
            });
            v.setTag(f);
            tray.addView(v, new LinearLayout.LayoutParams(U.dp(host, Math.max(76, icon + 24)), U.dp(host, 38 + icon)));
        }
    }

    private ArrayList<AppKey> usableSelection() {
        ArrayList<AppKey> out = new ArrayList<>();
        for (AppKey k : selected) if (host.apps.get(k) != null) out.add(k);
        return out;
    }

    /** Move apps into a folder, taking them out of any other drawer folder first. */
    private void moveToFolder(ArrayList<AppKey> list, Item folder) {
        if (list.isEmpty()) return;
        String snap = host.store.snapshot();
        for (AppKey k : list) host.store.addOrMoveToDrawerFolder(k, folder);
        finishBulk(snap, list.size() + (list.size() == 1 ? " app" : " apps") + " → " + folder.title);
    }

    private void promptNewFolder(final ArrayList<AppKey> toMove) {
        if (toMove.isEmpty()) {
            Toast.makeText(host, "Select some apps first", Toast.LENGTH_SHORT).show();
            return;
        }
        AlertDialog.Builder b = new AlertDialog.Builder(host, Th.dialog(host));
        // Views inside the dialog take the dialog's theme, not the launcher's dark wallpaper theme.
        final EditText et = new EditText(b.getContext());
        et.setSingleLine(true);
        et.setHint("Folder name");
        et.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_WORDS);
        FrameLayout box = new FrameLayout(b.getContext());
        box.setPadding(U.dp(host, 22), U.dp(host, 8), U.dp(host, 22), 0);
        box.addView(et);
        AlertDialog d = b
                .setTitle("New folder")
                .setView(box)
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Create", new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface dialog, int which) {
                        String name = et.getText().toString().trim();
                        if (name.isEmpty()) name = "Folder";
                        if (toMove.isEmpty()) return;
                        String snap = host.store.snapshot();
                        host.store.createDrawerFolderNamed(name, toMove);
                        finishBulk(snap, toMove.size() + (toMove.size() == 1 ? " app" : " apps") + " → " + name);
                    }
                }).create();
        d.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_VISIBLE);
        d.show();
        et.requestFocus();
    }

    private void finishBulk(String snapshot, String message) {
        selected.clear();
        anchor = -1;
        backArmed = false;
        host.store.normalize();
        host.store.save();
        host.rebind(); // refreshes this list (apps leave it) and the folder bar
        showUndo(message, snapshot);
    }

    private void showUndo(String message, String snapshot) {
        undoSnapshot = snapshot;
        snackMsg.setText(message);
        snack.setVisibility(VISIBLE);
        removeCallbacks(hideSnack);
        postDelayed(hideSnack, 7000);
    }

    private void hideUndo() {
        removeCallbacks(hideSnack);
        snack.setVisibility(GONE);
        undoSnapshot = null;
    }

    private void undo() {
        if (undoSnapshot == null) return;
        host.store.restore(undoSnapshot);
        host.store.normalize();
        host.store.save();
        hideUndo();
        host.rebind();
    }

    // ---- hit testing for drag & drop (normal mode) ------------------------------------

    /** Index of the entry under a raw screen point, or -1. */
    int positionAt(float rawX, float rawY) {
        int[] l = new int[2];
        grid.getLocationOnScreen(l);
        int x = (int) (rawX - l[0]), y = (int) (rawY - l[1]);
        // pointToPosition also finds the clipped part of a half-scrolled row, behind the views around the grid
        if (grid.getVisibility() != VISIBLE || x < 0 || y < 0 || x >= grid.getWidth() || y >= grid.getHeight()) return -1;
        return grid.pointToPosition(x, y);
    }

    View viewAt(int pos) {
        return grid.getChildAt(pos - grid.getFirstVisiblePosition());
    }

    Object entryAt(int pos) {
        return pos >= 0 && pos < shown.size() ? shown.get(pos) : null;
    }

    /** True if the raw point is in the middle of entry {@code pos}'s cell. */
    boolean inCenter(int pos, float rawX, float rawY) {
        View v = viewAt(pos);
        if (v == null) return false;
        Rect r = new Rect();
        if (!v.getGlobalVisibleRect(r)) return false;
        return Math.abs(rawX - r.centerX()) <= r.width() * 0.35f && Math.abs(rawY - r.centerY()) <= r.height() * 0.35f;
    }

    /** Scroll a bit when a drag is near the top or bottom of the list. */
    void autoScroll(float rawY) {
        int[] l = new int[2];
        grid.getLocationOnScreen(l);
        int zone = U.dp(host, 72), step = U.dp(host, 16);
        if (rawY > l[1] + grid.getHeight() - zone) grid.smoothScrollBy(step, 0);
        else if (rawY < l[1] + zone) grid.smoothScrollBy(-step, 0);
    }

    private void hideKeyboard() {
        InputMethodManager imm = (InputMethodManager) host.getSystemService(Context.INPUT_METHOD_SERVICE);
        imm.hideSoftInputFromWindow(getWindowToken(), 0);
    }

    /** Clear the search box and hide the keyboard (called when the drawer closes). */
    void reset() {
        exitOrganize();
        privateTab = false; // never what the drawer opens on
        search.setText("");
        search.clearFocus();
        hideKeyboard();
        grid.setSelection(0);
    }

    private boolean gridAtTop() {
        if (grid.getChildCount() == 0) return true;
        return grid.getFirstVisiblePosition() == 0 && grid.getChildAt(0).getTop() >= grid.getPaddingTop();
    }

    /** Pull down from the top of the list, or up from its end, to go home; also drives the quick lift. */
    @Override
    public boolean dispatchTouchEvent(MotionEvent e) {
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                downY = e.getRawY();
                atTopOnDown = gridAtTop();
                // at the end and at rest: a quick second flick after scrolling there must not leave
                atEndOnDown = !grid.canScrollList(1) && !scrolling
                        && android.os.SystemClock.uptimeMillis() - scrollStopped > END_REST_MS;
                closeFired = strip.hit(e.getRawX(), e.getRawY()); // sliding along the strip must not close the drawer
                pressX = e.getRawX();
                pressY = e.getRawY();
                pressPos = strip.hit(pressX, pressY) ? -1 : positionAt(pressX, pressY); // the strip is not an icon
                removeCallbacks(lift);
                if (pressPos >= 0) postDelayed(lift, organizing ? 450 : 250); // a slow tap while organizing still ticks
                break;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                removeCallbacks(lift);
                pressPos = -1;
                break;
            case MotionEvent.ACTION_MOVE:
                float slop = ViewConfiguration.get(host).getScaledTouchSlop() * 2.5f;
                if (Math.abs(e.getRawX() - pressX) > slop || Math.abs(e.getRawY() - pressY) > slop) {
                    removeCallbacks(lift);
                    pressPos = -1;
                }
                float travel = e.getRawY() - downY;
                // a swipe that scrolls the list is never also a dismiss: it must start at that end
                if (!organizing && !closeFired && (atTopOnDown && gridAtTop() && travel > U.dp(host, 110)
                        || atEndOnDown && !grid.canScrollList(1) && -travel > U.dp(host, 110))) {
                    closeFired = true;
                    host.closeDrawer(travel < 0);
                }
                break;
        }
        return super.dispatchTouchEvent(e);
    }
}
