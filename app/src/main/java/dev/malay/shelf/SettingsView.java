package dev.malay.shelf;

import android.annotation.SuppressLint;
import android.content.Context;
import android.content.Intent;
import android.content.IntentSender;
import android.content.res.ColorStateList;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.provider.Settings;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.Switch;
import android.widget.TextView;

/**
 * Settings as a page of its own: grouped, every setting with a line saying what it changes, the
 * grid with a live picture, and changes that apply as you make them (no Apply button to forget).
 */
// built in code for the launcher only; it is never inflated from XML
@SuppressLint("ViewConstructor")
final class SettingsView extends FrameLayout {
    private static final int GRID_COLS = 6, GRID_ROWS = 8;

    private final LauncherActivity h;
    private final ScrollView scroll;
    private final LinearLayout page, top;
    private boolean open, hiddenPage;

    // what the sliders and switches currently say; the layout is re-applied from these
    private int cols, rows, drawerCols, pct, searchRows;
    private boolean searchBottom;
    private GridPreview preview, drawerPreview;
    private TextView previewCaption;

    SettingsView(LauncherActivity host) {
        super(host);
        h = host;
        setBackgroundColor(Th.page(h)); // solid: it is all text
        setClickable(true); // nothing leaks through to the home screen
        setVisibility(GONE);
        scroll = new ScrollView(h);
        scroll.setVerticalScrollBarEnabled(false);
        page = new LinearLayout(h);
        page.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(page, new ViewGroup.LayoutParams(-1, -2));
        // the title bar stays put, so nothing scrolls under the status bar
        top = new LinearLayout(h);
        top.setOrientation(LinearLayout.VERTICAL);
        LinearLayout column = new LinearLayout(h);
        column.setOrientation(LinearLayout.VERTICAL);
        column.addView(top, new LinearLayout.LayoutParams(-1, -2));
        column.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1f));
        addView(column, new LayoutParams(-1, -1));
    }

    boolean isOpen() { return open; }

    void open() {
        if (open) return;
        open = true;
        hiddenPage = false;
        build();
        scroll.scrollTo(0, 0);
        setVisibility(VISIBLE);
        h.pageBars(true);
        setTranslationY(h.getResources().getDisplayMetrics().heightPixels);
        animate().translationY(0).setDuration(220).start();
    }

    /** Back: out of a sub-page first, then out of Settings. */
    void back() {
        if (!hiddenPage) {
            close();
            return;
        }
        hiddenPage = false;
        build();
        scroll.scrollTo(0, 0);
    }

    void close() {
        if (!open) return;
        open = false;
        h.contactsBox = null;
        h.pageBars(false);
        animate().translationY(getHeight()).setDuration(180).withEndAction(() -> {
            if (!open) setVisibility(GONE);
        }).start();
    }

    /** Back from another screen (notification access, say): show what changed there. */
    void refresh() {
        if (!open) return;
        int y = scroll.getScrollY();
        build();
        scroll.post(() -> scroll.scrollTo(0, y));
    }

    // ---- the page ------------------------------------------------------------------------

    private void build() {
        page.removeAllViews();
        android.content.SharedPreferences sp = h.getSharedPreferences("prefs", Context.MODE_PRIVATE);
        cols = h.cols;
        rows = h.rows;
        drawerCols = h.drawerCols;
        pct = Math.round(h.iconScale * 100);
        searchBottom = h.drawer.isSearchBottom();
        searchRows = sp.getInt(SpotlightView.ROWS_PREF, SpotlightView.ROWS_DEFAULT);
        page.setPadding(0, 0, 0, h.insetBottom + U.dp(h, 28));

        preview = drawerPreview = null;
        if (hiddenPage) {
            hiddenApps();
            return;
        }
        header("Settings");

        LinearLayout home = section("Home screen");
        preview = new GridPreview(h);
        home.addView(preview, new LinearLayout.LayoutParams(-1, U.dp(h, 236)));
        previewCaption = text("", 13, Th.textDim(h));
        previewCaption.setGravity(Gravity.CENTER);
        previewCaption.setPadding(0, 0, 0, U.dp(h, 8));
        home.addView(previewCaption);
        choice(home, "Columns", "Icons across each page.", 3, 6, cols, v -> cols = v);
        choice(home, "Rows", "Icons down each page.", 4, 8, rows, v -> rows = v);
        slider(home, "Icon size", "How big icons and their names are, on home and in the drawer.", 70, 125, 5, pct,
                h.getString(R.string.percent), v -> pct = v);
        toggle(home, "Lock layout", "Stops icons and widgets from being moved or removed by accident.",
                h.layoutLocked, h::setLayoutLocked);
        updatePreview();

        LinearLayout drawer = section("App drawer");
        drawerPreview = new GridPreview(h);
        drawerPreview.drawer = true;
        drawer.addView(drawerPreview, new LinearLayout.LayoutParams(-1, U.dp(h, 236)));
        choice(drawer, "Columns", "Apps across each row of the list.", 3, 7, drawerCols, v -> drawerCols = v);
        toggle(drawer, "Search bar at the bottom", "Moves the search box (and the Apps and Private tabs) down, closer to your thumb.",
                searchBottom, on -> {
                    searchBottom = on;
                    updatePreview();
                    apply();
                });
        updatePreview();

        LinearLayout search = section("Search");
        slider(search, "Results shown", "How many matches the pull-down search lists at once.", SpotlightView.ROWS_MIN,
                SpotlightView.ROWS_MAX, 1, searchRows, null, v -> searchRows = v);
        h.contactsBox = toggle(search, "Search contacts",
                "Adds people to the pull-down search. Asks to read your contacts; they stay on your phone.",
                Search.Contacts.enabled(h), h::setContactSearch);

        LinearLayout look = section("Icons and notifications");
        toggle(look, "Themed icons", "Colours icons with your wallpaper. Only apps that offer a themed icon change.",
                h.apps.themed, h::setThemedIcons);
        boolean dots = DotService.granted(h);
        link(look, "Notification dots", dots ? "On. A dot shows which apps have something new since you last opened them. Tap to change."
                        : "Off. Show a dot on apps that have something new since you last opened them. Android asks you to allow it.",
                () -> h.startSafely(DotService.accessSettings(h)));
        // hold it to see what the listener has received: counts and package names, never text
        look.getChildAt(look.getChildCount() - 1).setOnLongClickListener(v -> {
            new android.app.AlertDialog.Builder(h, Th.dialog(h)).setTitle("What Shelf counts")
                    .setMessage(DotService.report(h)).setPositiveButton("Done", null).show();
            return true;
        });
        Switch count = toggle(look, "Show the number", "Writes how many are new instead of a plain dot.",
                DotService.showCount, h::setNotificationCount);
        if (!dots) {
            count.setEnabled(false);
            ((View) count.getParent()).setAlpha(0.45f);
        }

        IntentSender privateSpace = h.apps.privateSpaceSettings();
        LinearLayout apps = section("Apps");
        if (privateSpace != null) {
            link(apps, "Private space", "Set up or manage a locked space for apps you want out of sight.",
                    () -> h.startSafely(privateSpace));
        }
        if (!h.apps.hiddenList.isEmpty()) {
            int n = h.apps.hiddenList.size();
            link(apps, "Hidden apps", n + " hidden from the drawer. Search still finds them. Tap to show some again.",
                    () -> {
                        hiddenPage = true;
                        build();
                        scroll.scrollTo(0, 0);
                    });
        }
        link(apps, "Default home app", "Shelf needs to be your home app for shortcuts and for work and private apps.",
                () -> h.startSafely(new Intent(Settings.ACTION_HOME_SETTINGS)));
        link(apps, "Wallpaper and style", "Change the wallpaper and the colours Shelf follows.",
                () -> h.startSafely(new Intent(Intent.ACTION_SET_WALLPAPER)));

        LinearLayout backup = section("Backup");
        link(backup, "Back up layout", "Saves your icons, folders, pages and these settings to Documents/Shelf. "
                + "The last 10 are kept. Widgets are not included.", false, h::backUp);
        link(backup, "Save a copy elsewhere", "Choose where the file goes, such as Google Drive.", h::backUpTo);
        link(backup, "Restore layout", "Loads a saved file over your home screen. You can undo it afterwards.", h::chooseBackup);

        LinearLayout reset = section(null);
        link(reset, "Reset to defaults", "Puts the grid, icon size and search results back to normal. Icons stay where they are.",
                false, () -> {
                    h.applyLayoutSettings(5, 6, 5, 100, false, SpotlightView.ROWS_DEFAULT);
                    refresh();
                });

        LinearLayout about = section(null);
        link(about, "What\u2019s new", "What this version added.", h::showNews);
        link(about, "Release log", "Everything each version added and fixed.", h::showLog);
        link(about, "Welcome tour", "The three moves and the optional set-up, shown again.", h::showWelcome);

        TextView version = text(h.getString(R.string.version, WelcomeView.version(h)), 12, Th.textDim(h));
        version.setGravity(Gravity.CENTER);
        version.setPadding(0, U.dp(h, 12), 0, 0);
        page.addView(version);
    }

    /** The apps left out of the drawer, each with a button that brings it back. */
    private void hiddenApps() {
        header("Hidden apps");
        LinearLayout card = section(null);
        for (Apps.App a : new java.util.ArrayList<>(h.apps.hiddenList)) {
            LinearLayout line = new LinearLayout(h);
            line.setGravity(Gravity.CENTER_VERTICAL);
            line.setPadding(U.dp(h, 22), U.dp(h, 8), U.dp(h, 16), U.dp(h, 8));
            ImageView icon = new ImageView(h);
            Apps.Face f = h.apps.get(a.key);
            if (f != null) icon.setImageBitmap(f.icon);
            line.addView(icon, new LinearLayout.LayoutParams(U.dp(h, 40), U.dp(h, 40)));
            TextView name = text(a.label, 16, Th.text(h));
            name.setPadding(U.dp(h, 16), 0, U.dp(h, 8), 0);
            line.addView(name, new LinearLayout.LayoutParams(0, -2, 1f));
            TextView show = text("Show", 14, Th.text(h));
            show.setGravity(Gravity.CENTER);
            show.setContentDescription("Show " + a.label);
            styleChoice(show, false);
            show.setOnClickListener(v -> {
                h.apps.unhide(a.key);
                h.rebind();
                if (h.apps.hiddenList.isEmpty()) hiddenPage = false;
                build();
            });
            line.addView(show, new LinearLayout.LayoutParams(U.dp(h, 72), U.dp(h, 40)));
            card.addView(line);
        }
        TextView note = text("Hidden apps stay out of the drawer. Search still finds them.", 13, Th.textDim(h));
        note.setPadding(U.dp(h, 28), U.dp(h, 12), U.dp(h, 28), 0);
        page.addView(note);
    }

    private void header(String name) {
        LinearLayout bar = new LinearLayout(h);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setPadding(U.dp(h, 8), h.insetTop + U.dp(h, 8), U.dp(h, 16), U.dp(h, 8));
        Chevron back = new Chevron(h, true, Th.text(h), 2.5f, 11);
        back.setContentDescription("Back");
        back.setOnClickListener(v -> back());
        bar.addView(back, new LinearLayout.LayoutParams(U.dp(h, 48), U.dp(h, 48)));
        TextView title = text(name, 22, Th.text(h));
        title.setPadding(U.dp(h, 8), 0, 0, 0);
        bar.addView(title);
        top.removeAllViews();
        top.addView(bar);
    }

    /** A titled card; {@code title} null for a card without one. */
    private LinearLayout section(String title) {
        if (title != null) {
            TextView t = text(title, 13, Th.accent(h));
            t.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
            t.setPadding(U.dp(h, 28), U.dp(h, 20), U.dp(h, 28), U.dp(h, 8));
            page.addView(t);
        } else {
            page.addView(new View(h), new LinearLayout.LayoutParams(-1, U.dp(h, 20)));
        }
        LinearLayout card = new LinearLayout(h);
        card.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(Th.card(h));
        bg.setCornerRadius(U.dp(h, 20));
        card.setBackground(bg);
        card.setPadding(0, U.dp(h, 6), 0, U.dp(h, 6));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.setMargins(U.dp(h, 16), 0, U.dp(h, 16), 0);
        page.addView(card, lp);
        return card;
    }

    private interface IntChange { void to(int value); }

    private interface BoolChange { void to(boolean on); }

    private void slider(LinearLayout card, String title, String what, int min, int max, int step, int value,
                        String unit, IntChange change) {
        LinearLayout box = rowBox();
        LinearLayout top = new LinearLayout(h);
        top.setGravity(Gravity.CENTER_VERTICAL);
        TextView name = text(title, 16, Th.text(h));
        top.addView(name, new LinearLayout.LayoutParams(0, -2, 1f));
        TextView shown = text(valueText(value, unit), 16, Th.accent(h));
        top.addView(shown);
        box.addView(top);
        box.addView(text(what, 13, Th.textDim(h)));
        SeekBar sb = new SeekBar(h);
        sb.setMax((max - min) / step);
        sb.setProgress((value - min) / step);
        sb.setContentDescription(title);
        sb.setPadding(U.dp(h, 4), U.dp(h, 10), U.dp(h, 4), U.dp(h, 4));
        sb.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            private boolean dragging;

            @Override public void onProgressChanged(SeekBar b, int p, boolean fromUser) {
                int v = min + p * step;
                shown.setText(valueText(v, unit));
                if (!fromUser) return;
                change.to(v);
                updatePreview();
                if (!dragging) apply(); // TalkBack and the keyboard step it with no touch to release
            }
            @Override public void onStartTrackingTouch(SeekBar b) { dragging = true; }
            @Override public void onStopTrackingTouch(SeekBar b) {
                dragging = false;
                apply();
            }
        });
        box.addView(sb);
        card.addView(box);
    }

    /** A few whole values side by side: one tap, and every choice is in sight. */
    private void choice(LinearLayout card, String title, String what, int min, int max, int value, IntChange change) {
        LinearLayout box = rowBox();
        box.addView(text(title, 16, Th.text(h)));
        box.addView(text(what, 13, Th.textDim(h)));
        LinearLayout bar = new LinearLayout(h);
        bar.setPadding(0, U.dp(h, 10), 0, 0);
        for (int v = min; v <= max; v++) {
            final int pick = v;
            TextView b = text(Integer.toString(v), 15, Th.text(h));
            b.setGravity(Gravity.CENTER);
            b.setContentDescription(title + " " + v);
            styleChoice(b, v == value);
            b.setOnClickListener(x -> {
                for (int i = 0; i < bar.getChildCount(); i++) styleChoice((TextView) bar.getChildAt(i), bar.getChildAt(i) == x);
                change.to(pick);
                updatePreview();
                apply();
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, U.dp(h, 40), 1f);
            lp.rightMargin = v == max ? 0 : U.dp(h, 6);
            bar.addView(b, lp);
        }
        box.addView(bar);
        card.addView(box);
    }

    private void styleChoice(TextView b, boolean on) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(on ? Th.accent(h) : Th.fill(h));
        g.setCornerRadius(U.dp(h, 20));
        b.setBackground(g);
        b.setTextColor(on ? Th.onAccent(h) : Th.text(h));
        b.setSelected(on);
    }

    private static String valueText(int v, String unit) {
        return unit == null ? Integer.toString(v) : String.format(unit, v);
    }

    private Switch toggle(LinearLayout card, String title, String what, boolean on, BoolChange change) {
        LinearLayout box = rowBox();
        Switch sw = new Switch(h);
        sw.setText(title);
        sw.setTextSize(16);
        sw.setTextColor(Th.text(h));
        sw.setChecked(on);
        sw.setOnCheckedChangeListener((b, checked) -> change.to(checked));
        box.addView(sw, new LinearLayout.LayoutParams(-1, -2));
        TextView d = text(what, 13, Th.textDim(h));
        d.setPadding(0, 0, U.dp(h, 56), 0); // clear of the switch
        box.addView(d);
        card.addView(box);
        return sw;
    }

    /** A row that opens something else: a title, what it does, and a chevron. */
    private void link(LinearLayout card, String title, String what, Runnable open) { link(card, title, what, true, open); }

    /** {@code leaves} false for a row that acts in place (Reset): no chevron, since nothing opens. */
    private void link(LinearLayout card, String title, String what, boolean leaves, Runnable open) {
        LinearLayout box = rowBox();
        LinearLayout top = new LinearLayout(h);
        top.setGravity(Gravity.CENTER_VERTICAL);
        top.addView(text(title, 16, Th.text(h)), new LinearLayout.LayoutParams(0, -2, 1f));
        if (leaves) top.addView(new Chevron(h, false, Th.textDim(h), 2f, 7), new LinearLayout.LayoutParams(U.dp(h, 20), U.dp(h, 20)));
        box.addView(top);
        box.addView(text(what, 13, Th.textDim(h)));
        TypedValue tv = new TypedValue();
        h.getTheme().resolveAttribute(android.R.attr.selectableItemBackground, tv, true);
        box.setForeground(h.getDrawable(tv.resourceId));
        box.setOnClickListener(v -> open.run());
        card.addView(box);
    }

    private LinearLayout rowBox() {
        LinearLayout box = new LinearLayout(h);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(U.dp(h, 22), U.dp(h, 12), U.dp(h, 22), U.dp(h, 12));
        return box;
    }

    private TextView text(String s, float sp, int color) {
        TextView t = new TextView(h);
        t.setText(s);
        t.setTextSize(sp);
        t.setTextColor(color);
        return t;
    }

    private void apply() {
        h.applyLayoutSettings(cols, rows, drawerCols, pct, searchBottom, searchRows);
    }

    private void updatePreview() {
        if (drawerPreview != null) {
            drawerPreview.searchBottom = searchBottom;
            drawerPreview.set(drawerCols, 6, pct);
        }
        if (preview == null) return;
        preview.set(cols, rows, pct);
        previewCaption.setText(h.getString(R.string.grid_summary, cols, rows));
    }

    /** A drawn chevron (the "<" or ">" of navigation): round-capped strokes that stay crisp at any density. */
    private static final class Chevron extends View {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path path = new Path();
        private final boolean left;
        private final float half;

        Chevron(Context c, boolean left, int color, float strokeDp, float halfHeightDp) {
            super(c);
            this.left = left;
            half = U.dp(c, halfHeightDp);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeCap(Paint.Cap.ROUND);
            paint.setStrokeJoin(Paint.Join.ROUND);
            paint.setStrokeWidth(U.dp(c, strokeDp));
            paint.setColor(color);
        }

        @Override protected void onDraw(Canvas c) {
            float cx = getWidth() / 2f, cy = getHeight() / 2f, d = half * 0.55f;
            float tip = left ? cx - d : cx + d, tail = left ? cx + d : cx - d;
            path.rewind();
            path.moveTo(tail, cy - half);
            path.lineTo(tip, cy);
            path.lineTo(tail, cy + half);
            c.drawPath(path, paint);
        }
    }

    /** A screen as a small picture: home (grid, icon size, dock) or the drawer (search box, folders, list). */
    private static final class GridPreview extends View {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF r = new RectF();
        private int cols = 5, rows = 6, pct = 100;
        boolean drawer, searchBottom;

        GridPreview(Context c) { super(c); }

        void set(int cols, int rows, int pct) {
            this.cols = cols;
            this.rows = rows;
            this.pct = pct;
            invalidate();
        }

        @Override protected void onDraw(Canvas c) {
            Context ctx = getContext();
            float w = U.dp(ctx, 124), h = U.dp(ctx, 220);
            float left = (getWidth() - w) / 2f, top = (getHeight() - h) / 2f;
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(Th.fill(ctx));
            c.drawRoundRect(left, top, left + w, top + h, U.dp(ctx, 16), U.dp(ctx, 16), paint);
            float pad = U.dp(ctx, 8), dock = U.dp(ctx, 26);
            float gx = left + pad, gy = top + U.dp(ctx, 14), gw = w - 2 * pad, gh = h - U.dp(ctx, 14) - dock - pad;
            float cw = gw / cols, ch = gh / rows;
            // icons are 56dp in a cell about 70 x 70dp on a real screen; the picture keeps that proportion
            float tile = Math.min(cw, ch) * 0.8f * pct / 100f;
            if (drawer) {
                drawDrawer(c, ctx, left, top, w, h);
                return;
            }
            paint.setColor(Th.withAlpha(Th.accent(ctx), 200));
            for (int y = 0; y < rows; y++) {
                for (int x = 0; x < cols; x++) {
                    float cx = gx + cw * (x + 0.5f), cy = gy + ch * (y + 0.5f);
                    r.set(cx - tile / 2, cy - tile / 2, cx + tile / 2, cy + tile / 2);
                    c.drawRoundRect(r, tile * 0.32f, tile * 0.32f, paint);
                }
            }
            float dw = gw / cols, dy = top + h - pad - dock / 2f;
            float dtile = Math.min(dw, dock) * 0.7f * pct / 100f;
            paint.setColor(Th.withAlpha(Th.text(ctx), 90));
            for (int x = 0; x < Math.min(cols, 4); x++) {
                float cx = gx + dw * (x + 0.5f);
                r.set(cx - dtile / 2, dy - dtile / 2, cx + dtile / 2, dy + dtile / 2);
                c.drawRoundRect(r, dtile * 0.32f, dtile * 0.32f, paint);
            }
        }

        private void drawDrawer(Canvas c, Context ctx, float left, float top, float w, float h) {
            float pad = U.dp(ctx, 8), bar = U.dp(ctx, 16), folders = U.dp(ctx, 26);
            float gx = left + pad, gw = w - 2 * pad, cw = gw / cols, ch = U.dp(ctx, 24);
            float barTop = searchBottom ? top + h - pad - bar : top + pad;
            paint.setColor(Th.withAlpha(Th.text(ctx), 90));
            r.set(gx, barTop, gx + gw, barTop + bar);
            c.drawRoundRect(r, bar / 2, bar / 2, paint);
            float y = searchBottom ? top + pad : barTop + bar + pad;
            float folder = Math.min(cw, folders) * 0.8f * pct / 100f;
            paint.setColor(Th.withAlpha(Th.accent(ctx), 90));
            for (int x = 0; x < Math.min(cols, 3); x++) {
                float cx = gx + cw * (x + 0.5f), cy = y + folders / 2;
                r.set(cx - folder / 2, cy - folder / 2, cx + folder / 2, cy + folder / 2);
                c.drawRoundRect(r, folder * 0.3f, folder * 0.3f, paint);
            }
            y += folders + pad / 2;
            float end = searchBottom ? barTop - pad : top + h - pad;
            float tile = Math.min(cw, ch) * 0.8f * pct / 100f;
            paint.setColor(Th.withAlpha(Th.accent(ctx), 200));
            for (; y + ch <= end; y += ch) {
                for (int x = 0; x < cols; x++) {
                    float cx = gx + cw * (x + 0.5f), cy = y + ch / 2;
                    r.set(cx - tile / 2, cy - tile / 2, cx + tile / 2, cy + tile / 2);
                    c.drawOval(r, paint);
                }
            }
        }
    }
}
