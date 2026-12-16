package dev.malay.shelf;

import android.annotation.SuppressLint;
import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.Switch;
import android.widget.TextView;

/**
 * First run: three short steps (what Shelf is, the gestures, the optional set-up), then the
 * home screen. Shown once on a fresh install, and again from Settings > Welcome tour. Every
 * step can be skipped; nothing here is required.
 */
// built in code for the launcher only; it is never inflated from XML
@SuppressLint("ViewConstructor")
final class WelcomeView extends FrameLayout {
    static final String PREF = "welcomed";
    /** The build whose "What's new" the user has dealt with (shown once per version). */
    static final String NEWS_PREF = "newsSeen";
    /**
     * What this release added, one line each. Update it with every release (see AGENTS.md): it is
     * shown once to people updating, so it should list only what changed for them.
     */
    private static final String[][] NEWS = {
        {"A new Settings", "Full screen, with a line under each choice and a picture of your home grid."},
        {"Private and work apps", "Private space has its own drawer tab; work apps can be paused."},
        {"Backup and Undo", "Save your layout to a file, and undo a removal."},
        {"Hide and Lock", "Hide apps from the drawer. Lock the layout so icons stay put."},
        {"Smarter search", "It forgives typos, learns what you open and works out percentages."},
    };
    private static final int STEPS = 3;

    private final LauncherActivity h;
    private final LinearLayout body;
    private LinearLayout content;
    private boolean open;
    private int step;
    private boolean news, log;

    WelcomeView(LauncherActivity host) {
        super(host);
        h = host;
        setBackgroundColor(Th.page(h));
        setClickable(true); // nothing leaks through to the home screen
        setVisibility(GONE);
        body = new LinearLayout(h);
        body.setOrientation(LinearLayout.VERTICAL);
        addView(body, new LayoutParams(-1, -1));
    }

    boolean isOpen() { return open; }

    static boolean seen(Context c) {
        return c.getSharedPreferences("prefs", Context.MODE_PRIVATE).getBoolean(PREF, false);
    }

    /** True once for each new version after the first one the user installed. */
    static boolean newsDue(Context c) {
        return !version(c).equals(c.getSharedPreferences("prefs", Context.MODE_PRIVATE).getString(NEWS_PREF, ""));
    }

    static String version(Context c) {
        try {
            return c.getPackageManager().getPackageInfo(c.getPackageName(), 0).versionName;
        } catch (android.content.pm.PackageManager.NameNotFoundException e) {
            U.warn(e);
            return "";
        }
    }

    void open() { show(false, false); }

    /** The one-page "What's new", for people who already know Shelf. */
    void openNews() { show(true, false); }

    /** Every release, newest first: the CHANGELOG bundled with the app. */
    void openLog() { show(true, true); }

    private void show(boolean asNews, boolean asLog) {
        if (open) return;
        open = true;
        news = asNews;
        log = asLog;
        step = 0;
        build();
        setAlpha(0f);
        setVisibility(VISIBLE);
        h.pageBars(true);
        animate().alpha(1f).setDuration(220).start();
    }

    /** Leaves the tour; Back, Skip and Start all end here, so it is only ever shown once. */
    void close() {
        if (!open) return;
        open = false;
        h.contactsBox = null;
        h.pageBars(false);
        // a fresh install has seen this version's news by taking the tour
        h.getSharedPreferences("prefs", Context.MODE_PRIVATE).edit().putBoolean(PREF, true)
                .putString(NEWS_PREF, version(h)).apply();
        animate().alpha(0f).setDuration(180).withEndAction(() -> {
            if (!open) setVisibility(GONE);
        }).start();
    }

    /** Back steps back, and leaves from the first step. */
    void back() {
        if (news || step == 0) close();
        else go(step - 1);
    }

    /** Back from the system screens the set-up opens: show what changed there. */
    void refresh() {
        if (open && !news && step == STEPS - 1) build();
    }

    // ---- layout: a top bar, a scrolling middle and a fixed action bar, in Settings' card style ----

    private void build() {
        body.removeAllViews();
        insetsChanged();
        if (!news) body.addView(topBar(), new LinearLayout.LayoutParams(-1, U.dp(h, 56)));

        android.widget.ScrollView scroll = new android.widget.ScrollView(h);
        scroll.setVerticalScrollBarEnabled(false);
        content = new LinearLayout(h);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(0, U.dp(h, news ? 24 : 8), 0, U.dp(h, 16));
        scroll.addView(content, new android.view.ViewGroup.LayoutParams(-1, -2));
        body.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1f));

        if (log) logPage();
        else if (news) newsPage();
        else if (step == 0) welcomePage();
        else if (step == 1) movesPage();
        else setupPage();

        body.addView(actionBar());
    }

    /** The system bars' height can arrive after the first build, on a fresh start. */
    void insetsChanged() {
        if (open) h.pageBars(true); // the window's bar controller may not have existed at first open
        body.setPadding(0, h.insetTop, 0, h.insetBottom + U.dp(h, 16));
    }

    /** Moves to a step, sliding the page in from the side it comes from. */
    private void go(int to) {
        float from = U.dp(h, to > step ? 32 : -32);
        step = to;
        build();
        content.setAlpha(0f);
        content.setTranslationX(from);
        content.animate().alpha(1f).translationX(0f).setDuration(220).start();
    }

    /** A segmented progress bar with Skip beside it. */
    private View topBar() {
        LinearLayout bar = new LinearLayout(h);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setPadding(U.dp(h, 28), 0, U.dp(h, 16), 0);
        LinearLayout segments = new LinearLayout(h);
        segments.setContentDescription("Step " + (step + 1) + " of " + STEPS);
        for (int i = 0; i < STEPS; i++) {
            View v = new View(h);
            v.setBackground(round(i <= step ? Th.accent(h) : Th.fill(h), 2));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, U.dp(h, 4), 1f);
            lp.rightMargin = U.dp(h, 6);
            segments.addView(v, lp);
        }
        bar.addView(segments, new LinearLayout.LayoutParams(U.dp(h, 120), -2));
        bar.addView(new View(h), new LinearLayout.LayoutParams(0, 1, 1f));
        boolean askHome = step == STEPS - 1 && !h.apps.isDefaultHome();
        TextView skip = text(askHome ? "Not now" : "Skip", 15, Th.textDim(h));
        skip.setPadding(U.dp(h, 12), U.dp(h, 12), U.dp(h, 12), U.dp(h, 12));
        skip.setOnClickListener(v -> close());
        skip.setVisibility(step == STEPS - 1 && !askHome ? INVISIBLE : VISIBLE);
        bar.addView(skip);
        return bar;
    }

    /** Back on the left after the first step, and the one main action filling the rest. */
    private View actionBar() {
        LinearLayout bar = new LinearLayout(h);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setPadding(U.dp(h, 16), U.dp(h, 8), U.dp(h, 16), 0);
        if (!news && step > 0) {
            TextView back = text("Back", 16, Th.accent(h));
            back.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
            back.setGravity(Gravity.CENTER);
            back.setPadding(U.dp(h, 20), 0, U.dp(h, 24), 0);
            back.setOnClickListener(v -> back());
            bar.addView(back, new LinearLayout.LayoutParams(-2, U.dp(h, 56)));
        }
        boolean last = news || step == STEPS - 1;
        // the last step's one job, until it is done: make Shelf the home screen
        boolean askHome = !news && last && !h.apps.isDefaultHome();
        TextView next = text(news ? "Done" : askHome ? "Set as home app" : last ? "Start" : "Next", 17, Th.onAccent(h));
        next.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        next.setGravity(Gravity.CENTER);
        next.setBackground(ripple(round(Th.accent(h), 28)));
        next.setOnClickListener(v -> {
            if (askHome) h.requestDefaultHome(); // coming back rebuilds this step with Start
            else if (last) close();
            else go(step + 1);
        });
        bar.addView(next, new LinearLayout.LayoutParams(0, U.dp(h, 56), 1f));
        return bar;
    }

    // ---- the pages ----------------------------------------------------------------------

    private void welcomePage() {
        ImageView icon = new ImageView(h);
        icon.setImageDrawable(h.getApplicationInfo().loadIcon(h.getPackageManager()));
        icon.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(U.dp(h, 96), U.dp(h, 96));
        ilp.leftMargin = U.dp(h, 28);
        ilp.topMargin = U.dp(h, 24);
        ilp.bottomMargin = U.dp(h, 20);
        content.addView(icon, ilp);
        title("Welcome to Shelf", "A quiet home screen built around folders.");
        LinearLayout card = card(null);
        item(card, "Built around folders", "Group apps your way, on the home screen and in the drawer.");
        item(card, "No feeds, no ads", "Just your apps and widgets, where you put them.");
        item(card, "Private by design", "No network access, so nothing about you leaves your phone.");
    }

    private void movesPage() {
        title("Three moves", "Learn these and you know Shelf.");
        LinearLayout card = card(null);
        move(card, Gesture.UP, "Swipe up", "All your apps, with search at the top of the list.");
        move(card, Gesture.DOWN, "Swipe down", "Search apps, settings and quick sums. Swipe again for notifications.");
        move(card, Gesture.HOLD, "Hold", "An icon to move or remove it. Empty space for widgets and settings.");
    }

    private void setupPage() {
        title("Make it yours", "All optional. You can change any of this later in Settings.");
        LinearLayout card = card("Set up");
        action(card, "Home app", "Shelf as your home screen, with app shortcuts and work apps.",
                h.apps.isDefaultHome() ? null : "Set", h::requestDefaultHome);
        boolean dots = DotService.granted(h);
        action(card, "Notification dots", "A dot on apps with something waiting.", dots ? null : "Allow",
                () -> h.startSafely(DotService.accessSettings(h)));
        LinearLayout row = row(card);
        row.addView(words("Search contacts", "People in the pull-down search. They stay on your phone."),
                new LinearLayout.LayoutParams(0, -2, 1f));
        Switch sw = new Switch(h);
        sw.setChecked(Search.Contacts.enabled(h));
        sw.setContentDescription("Search contacts");
        sw.setOnCheckedChangeListener((b, on) -> h.setContactSearch(on));
        h.contactsBox = sw;
        row.addView(sw);
    }

    private void newsPage() {
        title("What\u2019s new", "Shelf " + version(h));
        LinearLayout card = card(null);
        for (String[] n : NEWS) item(card, n[0], n[1]);
        TextView all = text("Full release log", 15, Th.accent(h));
        all.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        all.setPadding(U.dp(h, 28), U.dp(h, 20), U.dp(h, 28), U.dp(h, 12));
        all.setOnClickListener(v -> {
            log = true;
            build();
        });
        content.addView(all);
    }

    /** The CHANGELOG as cards, one per version: section labels and bullets, markup stripped. */
    private void logPage() {
        title("Release log", "Every version, newest first.");
        try (java.io.BufferedReader r = new java.io.BufferedReader(
                new java.io.InputStreamReader(h.getAssets().open("CHANGELOG.md"), java.nio.charset.StandardCharsets.UTF_8))) {
            LinearLayout card = null;
            String line;
            while ((line = r.readLine()) != null) {
                String plain = line.trim().replace("**", "").replace("`", "");
                if (plain.startsWith("## ")) card = card(versionHeading(plain));
                else if (card == null || plain.isEmpty() || plain.startsWith("[")) continue;
                else if (plain.startsWith("### ")) {
                    TextView t = text(plain.substring(4), 13, Th.textDim(h));
                    t.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
                    t.setPadding(U.dp(h, 22), U.dp(h, 12), U.dp(h, 22), U.dp(h, 2));
                    card.addView(t);
                } else {
                    TextView t = text(plain.startsWith("- ") ? "\u2022  " + plain.substring(2) : plain, 14, Th.text(h));
                    t.setPadding(U.dp(h, 22), U.dp(h, 4), U.dp(h, 22), U.dp(h, 4));
                    card.addView(t);
                }
            }
        } catch (java.io.IOException e) {
            U.warn(e);
            item(card(null), "Unavailable", "The release log could not be read.");
        }
    }

    /** "## [0.4.0] - date" reads as "0.4.0 - date"; the not-yet-released section is this build. */
    private static String versionHeading(String h2) {
        String t = h2.substring(3).replace("[", "").replace("]", "");
        return t.equalsIgnoreCase("Unreleased") ? "This build" : t;
    }

    // ---- pieces (the same type sizes, card shape and spacing as SettingsView) -------------

    private void title(String heading, String sub) {
        TextView t = text(heading, 28, Th.text(h));
        t.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        t.setPadding(U.dp(h, 28), U.dp(h, 8), U.dp(h, 28), 0);
        content.addView(t);
        TextView s = text(sub, 15, Th.textDim(h));
        s.setPadding(U.dp(h, 28), U.dp(h, 6), U.dp(h, 28), U.dp(h, 4));
        content.addView(s);
    }

    private LinearLayout card(String section) {
        if (section != null) {
            TextView t = text(section, 13, Th.accent(h));
            t.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
            t.setPadding(U.dp(h, 28), U.dp(h, 20), U.dp(h, 28), U.dp(h, 8));
            content.addView(t);
        }
        LinearLayout card = new LinearLayout(h);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(round(Th.card(h), 20));
        card.setPadding(0, U.dp(h, 6), 0, U.dp(h, 6));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.setMargins(U.dp(h, 16), U.dp(h, section == null ? 20 : 0), U.dp(h, 16), 0);
        content.addView(card, lp);
        return card;
    }

    private LinearLayout row(LinearLayout card) {
        LinearLayout row = new LinearLayout(h);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(U.dp(h, 22), U.dp(h, 12), U.dp(h, 22), U.dp(h, 12));
        card.addView(row);
        return row;
    }

    private LinearLayout words(String name, String what) {
        LinearLayout words = new LinearLayout(h);
        words.setOrientation(LinearLayout.VERTICAL);
        words.addView(text(name, 16, Th.text(h)));
        words.addView(text(what, 13, Th.textDim(h)));
        return words;
    }

    private void item(LinearLayout card, String name, String what) {
        row(card).addView(words(name, what), new LinearLayout.LayoutParams(0, -2, 1f));
    }

    private void move(LinearLayout card, int kind, String name, String what) {
        LinearLayout row = row(card);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(U.dp(h, 56), U.dp(h, 56));
        lp.rightMargin = U.dp(h, 16);
        row.addView(new Gesture(h, kind), lp);
        row.addView(words(name, what), new LinearLayout.LayoutParams(0, -2, 1f));
    }

    /** A row with a button on the right, or "On" once it is done. */
    private void action(LinearLayout card, String name, String what, String button, Runnable run) {
        LinearLayout row = row(card);
        row.addView(words(name, what), new LinearLayout.LayoutParams(0, -2, 1f));
        TextView b = text(button == null ? "On" : button, 14, button == null ? Th.textDim(h) : Th.accent(h));
        b.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        b.setGravity(Gravity.CENTER);
        b.setMinWidth(U.dp(h, 64));
        b.setPadding(U.dp(h, 16), U.dp(h, 10), U.dp(h, 16), U.dp(h, 10));
        if (button != null) {
            b.setBackground(ripple(round(Th.withAlpha(Th.accent(h), 36), 20)));
            b.setOnClickListener(v -> run.run());
        }
        row.addView(b);
    }

    private GradientDrawable round(int color, int radiusDp) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(U.dp(h, radiusDp));
        return g;
    }

    private RippleDrawable ripple(GradientDrawable shape) {
        return new RippleDrawable(ColorStateList.valueOf(Th.fill(h)), shape, null);
    }

    private TextView text(String s, float sp, int color) {
        TextView t = new TextView(h);
        t.setText(s);
        t.setTextSize(sp);
        t.setTextColor(color);
        return t;
    }

    /** A little phone showing one gesture: a finger dot with its path, or a ring for a hold. */
    private static final class Gesture extends View {
        static final int UP = 0, DOWN = 1, HOLD = 2;

        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF r = new RectF();
        private final Path path = new Path();
        private final int kind;

        Gesture(Context c, int kind) {
            super(c);
            this.kind = kind;
            setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO); // the words beside it say it
        }

        @Override protected void onDraw(Canvas c) {
            Context ctx = getContext();
            float cx = getWidth() / 2f, cy = getHeight() / 2f, u = U.dp(ctx, 1);
            int accent = Th.accent(ctx);
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(Th.withAlpha(accent, 36));
            r.set(0, 0, getWidth(), getHeight());
            c.drawRoundRect(r, 16 * u, 16 * u, paint);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(2 * u);
            paint.setStrokeCap(Paint.Cap.ROUND);
            paint.setStrokeJoin(Paint.Join.ROUND);
            paint.setColor(Th.withAlpha(accent, 150));
            r.set(cx - 13 * u, cy - 21 * u, cx + 13 * u, cy + 21 * u);
            c.drawRoundRect(r, 6 * u, 6 * u, paint);
            paint.setColor(accent);
            if (kind == HOLD) {
                c.drawCircle(cx, cy, 8 * u, paint);
            } else {
                int dir = kind == UP ? -1 : 1; // which way the finger travels
                float tip = cy + dir * 12 * u;
                c.drawLine(cx, cy - dir * 6 * u, cx, tip, paint);
                path.rewind();
                path.moveTo(cx - 5 * u, tip - dir * 5 * u);
                path.lineTo(cx, tip);
                path.lineTo(cx + 5 * u, tip - dir * 5 * u);
                c.drawPath(path, paint);
            }
            paint.setStyle(Paint.Style.FILL);
            c.drawCircle(cx, kind == HOLD ? cy : kind == UP ? cy + 10 * u : cy - 10 * u, 4 * u, paint);
        }
    }
}
