package dev.malay.shelf;

import android.annotation.SuppressLint;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.RenderEffect;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.LayerDrawable;
import android.provider.Settings;
import android.text.Editable;
import android.text.InputType;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.view.animation.DecelerateInterpolator;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.List;

/**
 * Pull-down search: a frosted panel at the top with one field, scope pills and ranked results,
 * over the blurred home screen. With no query it shows Recent.
 */
@SuppressLint("ViewConstructor") // built in code by LauncherActivity, never inflated
final class SpotlightView extends FrameLayout {
    private static final int RECENT_MAX = 10, RECENT_BOOST = 15;
    /** Rows the panel shows at most (calculator and web rows included); set in Settings. */
    static final String ROWS_PREF = "searchRows";
    static final int ROWS_DEFAULT = 5, ROWS_MIN = 3, ROWS_MAX = 10;
    private static final int BLUR_DP = 36;
    private static final String RECENT_PREF = "spotlightRecent", PICKS_PREF = "spotlightPicks";

    private final LauncherActivity host;
    private final View behind;
    private final LinearLayout panel, list;
    private View divider;
    private final ScrollView scroll;
    private final EditText field;
    private final EnumMap<Search.Scope, TextView> pills = new EnumMap<>(Search.Scope.class);
    private final int slop, swipeDist, rowBg;
    private EnumMap<Search.Scope, Search.Source> sources;
    private Search.Scope scope = Search.Scope.ALL;
    /** What Enter runs: the first row shown. */
    private Search.Item top;
    private boolean open;
    /** Says what letting go of a downward pull will do. */
    private final TextView hint;

    private float downX, downY;
    private boolean upAllowed, downAllowed;
    /** -1 while swiping up, +1 while swiping down, 0 otherwise. */
    private int swipeDir;


    SpotlightView(LauncherActivity host, View behind) {
        super(host);
        this.host = host;
        this.behind = behind;
        slop = ViewConfiguration.get(host).getScaledTouchSlop();
        swipeDist = U.dp(host, 56);
        TypedValue tv = new TypedValue();
        host.getTheme().resolveAttribute(android.R.attr.selectableItemBackground, tv, true);
        rowBg = tv.resourceId;
        setVisibility(GONE);
        setBackgroundColor(Th.scrim(host));
        setOnClickListener(v -> close()); // a tap outside the panel

        panel = new LinearLayout(host);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setClickable(true); // taps on the panel never reach the scrim
        panel.setBackground(glass());
        panel.setPadding(0, 0, 0, U.dp(host, 6));

        LinearLayout fieldRow = new LinearLayout(host);
        fieldRow.setGravity(Gravity.CENTER_VERTICAL);
        fieldRow.setPadding(U.dp(host, 18), 0, U.dp(host, 12), 0);
        ImageView lens = new ImageView(host);
        Drawable lensIcon = Search.glyph(host, R.drawable.ic_search);
        lensIcon.setTint(Th.textDim(host));
        lens.setImageDrawable(lensIcon);
        fieldRow.addView(lens, new LinearLayout.LayoutParams(U.dp(host, 22), U.dp(host, 22)));
        field = new EditText(host);
        field.setBackground(null);
        field.setHint("Search apps and settings");
        field.setTextColor(Th.text(host));
        field.setHintTextColor(Th.textDim(host));
        field.setTextSize(18);
        field.setSingleLine(true);
        field.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        field.setImeOptions(EditorInfo.IME_ACTION_GO | EditorInfo.IME_FLAG_NO_EXTRACT_UI);
        field.setPadding(U.dp(host, 12), 0, 0, 0);
        fieldRow.addView(field, new LinearLayout.LayoutParams(0, -1, 1f));
        ImageView gear = new ImageView(host);
        Drawable gearIcon = Search.glyph(host, R.drawable.ic_settings);
        gearIcon.setTint(Th.text(host));
        gear.setImageDrawable(gearIcon);
        gear.setContentDescription("Android settings");
        int gp = U.dp(host, 10);
        gear.setPadding(gp, gp, gp, gp);
        if (rowBg != 0) gear.setBackgroundResource(rowBg);
        gear.setOnClickListener(v -> {
            close();
            host.startSafely(new Intent(Settings.ACTION_SETTINGS));
        });
        fieldRow.addView(gear, new LinearLayout.LayoutParams(U.dp(host, 44), U.dp(host, 44)));
        panel.addView(fieldRow, new LinearLayout.LayoutParams(-1, U.dp(host, 58)));

        HorizontalScrollView pillScroll = new HorizontalScrollView(host);
        pillScroll.setHorizontalScrollBarEnabled(false);
        LinearLayout pillRow = new LinearLayout(host);
        pillRow.setPadding(U.dp(host, 12), 0, U.dp(host, 12), 0);
        for (Search.Scope s : Search.Scope.values()) {
            TextView p = new TextView(host);
            p.setText(s.label);
            p.setTextSize(14);
            p.setTextColor(Th.text(host));
            p.setGravity(Gravity.CENTER);
            p.setPadding(U.dp(host, 14), 0, U.dp(host, 14), 0);
            p.setOnClickListener(v -> {
                scope = s;
                render();
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, U.dp(host, 34));
            lp.rightMargin = U.dp(host, 6);
            pillRow.addView(p, lp);
            pills.put(s, p);
        }
        pillScroll.addView(pillRow);
        TextView shade = new TextView(host);
        String shadeName = "Notifications";
        shade.setText(shadeName);
        shade.setTextSize(14);
        shade.setTextColor(Th.text(host));
        shade.setGravity(Gravity.CENTER);
        shade.setPadding(U.dp(host, 14), 0, U.dp(host, 14), 0);
        shade.setBackground(pill(Th.fill(host)));
        shade.setOnClickListener(v -> {
            close();
            host.expandNotifications();
        });
        LinearLayout scopes = new LinearLayout(host);
        scopes.addView(pillScroll, new LinearLayout.LayoutParams(0, -2, 1f));
        LinearLayout.LayoutParams shlp = new LinearLayout.LayoutParams(-2, U.dp(host, 34));
        shlp.rightMargin = U.dp(host, 12);
        scopes.addView(shade, shlp); // outside the scroller: always in the same place
        LinearLayout.LayoutParams plp = new LinearLayout.LayoutParams(-1, -2);
        plp.bottomMargin = U.dp(host, 8);
        panel.addView(scopes, plp);

        divider = new View(host);
        divider.setBackgroundColor(Th.divider(host));
        panel.addView(divider, new LinearLayout.LayoutParams(-1, Math.max(1, U.dp(host, 1))));

        scroll = new ScrollView(host);
        scroll.setVerticalScrollBarEnabled(false);
        scroll.setOverScrollMode(OVER_SCROLL_NEVER);
        list = new LinearLayout(host);
        list.setOrientation(LinearLayout.VERTICAL);
        list.setPadding(U.dp(host, 6), U.dp(host, 6), U.dp(host, 6), 0);
        scroll.addView(list, new LayoutParams(-1, -2));
        panel.addView(scroll, new LinearLayout.LayoutParams(-1, -2));

        addView(panel, new LayoutParams(-1, -2, Gravity.TOP));

        hint = new TextView(host);
        hint.setTextColor(Th.text(host));
        hint.setTextSize(14);
        hint.setBackground(pill(Th.menuTint(host)));
        hint.setPadding(U.dp(host, 16), U.dp(host, 8), U.dp(host, 16), U.dp(host, 8));
        hint.setVisibility(GONE);
        // above the keyboard: the end the panel is not at
        addView(hint, new LayoutParams(-2, -2, Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL));
        setClipToPadding(false);

        field.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int b, int c) {}
            @Override public void onTextChanged(CharSequence s, int a, int b, int c) {}
            @Override public void afterTextChanged(Editable s) { render(); }
        });
        field.setOnEditorActionListener((v, action, e) -> {
            // a hardware Enter calls this on key down and again on key up: act once
            if (e == null || e.getAction() == KeyEvent.ACTION_DOWN) {
                if (top != null) run(top);
            }
            return true;
        });
    }

    private Drawable glass() {
        float r = U.dp(host, 26);
        GradientDrawable tint = new GradientDrawable();
        tint.setColor(Th.glassTint(host));
        tint.setCornerRadius(r);
        GradientDrawable frost = new GradientDrawable();
        frost.setColor(Th.frostHeavy(host));
        frost.setStroke(Math.max(1, U.dp(host, 1)), Th.stroke(host));
        frost.setCornerRadius(r);
        return new LayerDrawable(new Drawable[]{tint, frost});
    }

    boolean isOpen() { return open; }

    /** Keeps the panel below the status bar and above the keyboard. */
    void applyInsets(int left, int top, int right, int bottom) {
        int m = U.dp(host, 12);
        setPadding(left + m, top + U.dp(host, 8), right + m, bottom + m);
    }

    void open() {
        if (open) return;
        field.setText("");
        open = true;
        sources = Search.sources(host);
        scope = Search.Scope.ALL;
        hint.setVisibility(GONE);
        panel.setTranslationY(0);
        render();
        setVisibility(VISIBLE);
        behind.setRenderEffect(RenderEffect.createBlurEffect(U.dp(host, BLUR_DP), U.dp(host, BLUR_DP), Shader.TileMode.CLAMP));
        behind.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
        setAlpha(0f);
        animate().alpha(1f).setDuration(160).start();
        panel.setTranslationY(-U.dp(host, 24));
        panel.animate().translationY(0).setDuration(240).setInterpolator(new DecelerateInterpolator(1.6f)).start();
        field.requestFocus();
        field.post(() -> {
            WindowInsetsController c = field.getWindowInsetsController();
            if (open && c != null) c.show(WindowInsets.Type.ime());
        });
    }

    void close() {
        if (!open) return;
        open = false;
        InputMethodManager imm = (InputMethodManager) host.getSystemService(Context.INPUT_METHOD_SERVICE);
        imm.hideSoftInputFromWindow(getWindowToken(), 0);
        field.clearFocus();
        behind.setRenderEffect(null);
        behind.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_AUTO);
        animate().alpha(0f).setDuration(140).withEndAction(() -> {
            if (open) return;
            setVisibility(GONE);
            list.removeAllViews();
            sources = null;
        }).start();
    }


    // ---- results ---------------------------------------------------------------------------

    private void render() {
        if (!open || sources == null) return;
        if (scope != Search.Scope.ALL && !sources.containsKey(scope)) scope = Search.Scope.ALL;
        for (Search.Scope s : pills.keySet()) {
            TextView p = pills.get(s);
            p.setVisibility(s == Search.Scope.ALL || sources.containsKey(s) ? VISIBLE : GONE);
            boolean on = s == scope;
            p.setSelected(on);
            p.setBackground(pill(on ? Th.withAlpha(Th.accent(host), 130) : Th.fill(host)));
        }
        list.removeAllViews();
        top = null;
        String q = field.getText().toString().trim();
        List<String> recent = recentKeys();
        if (q.isEmpty() && scope == Search.Scope.ALL) {
            renderStart(recent);
            divider.setVisibility(list.getChildCount() > 0 ? VISIBLE : GONE); // no line over nothing
            return;
        }
        ArrayList<Search.Item> hits = new ArrayList<>();
        for (Search.Source s : scope == Search.Scope.ALL ? silentSources() : List.of(sources.get(scope))) {
            hits.addAll(s.search(q));
        }
        String picks = prefs().getString(PICKS_PREF, "");
        for (Search.Item i : hits) {
            if (recent.contains(i.key)) i.score += RECENT_BOOST;
            i.score += Picks.boost(picks, q, i.key); // what you opened for what you typed comes first
        }
        hits.sort((a, b) -> a.score != b.score ? Integer.compare(b.score, a.score) : a.title.compareToIgnoreCase(b.title));

        ArrayList<Search.Item> rows = new ArrayList<>();
        Double v = Calc.eval(q);
        if (v != null) rows.add(Search.calc(host, q, v));
        int room = rowLimit() - rows.size() - (q.isEmpty() ? 0 : 1); // keep a slot for the web row
        rows.addAll(hits.subList(0, Math.max(0, Math.min(hits.size(), room))));
        if (!q.isEmpty()) rows.add(Search.web(host, q));
        if (rows.isEmpty()) list.addView(label("No results", U.dp(host, 16)));
        for (Search.Item i : rows) addRow(i);
        divider.setVisibility(VISIBLE);
        scroll.scrollTo(0, 0);
    }

    private List<Search.Source> silentSources() {
        ArrayList<Search.Source> out = new ArrayList<>();
        for (Search.Source s : sources.values()) if (s.silent()) out.add(s);
        return out;
    }

    /** Empty query: what you opened last. */
    private void renderStart(List<String> recent) {
        boolean header = false;
        int shown = 0;
        for (String key : recent) {
            if (shown == rowLimit()) break;
            Search.Item i = resolve(key);
            if (i == null) continue;
            shown++;
            if (!header) list.addView(label("Recent", U.dp(host, 8)));
            header = true;
            addRow(i);
        }
    }

    private Search.Item resolve(String key) {
        for (Search.Source s : sources.values()) {
            Search.Item i = s.find(key);
            if (i != null) return i;
        }
        return key.startsWith("web:") ? Search.web(host, key.substring(4)) : null;
    }

    private void addRow(Search.Item it) {
        LinearLayout r = new LinearLayout(host);
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setPadding(U.dp(host, 12), 0, U.dp(host, 12), 0);
        if (top == null) {
            top = it; // Enter runs this one: show it
            r.setBackground(pill(Th.fill(host)));
        } else if (rowBg != 0) {
            r.setBackgroundResource(rowBg);
        }
        ImageView icon = new ImageView(host);
        icon.setImageDrawable(it.icon.get());
        r.addView(icon, new LinearLayout.LayoutParams(U.dp(host, 34), U.dp(host, 34)));
        LinearLayout texts = new LinearLayout(host);
        texts.setOrientation(LinearLayout.VERTICAL);
        texts.setPadding(U.dp(host, 14), 0, 0, 0);
        TextView title = new TextView(host);
        title.setText(it.title);
        title.setTextColor(Th.text(host));
        title.setTextSize(16);
        title.setSingleLine(true);
        title.setEllipsize(TextUtils.TruncateAt.END);
        if (it.kind == Search.Kind.CALC) title.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        texts.addView(title);
        TextView sub = new TextView(host);
        sub.setText(it.subtitle);
        sub.setTextColor(Th.textDim(host));
        sub.setTextSize(12);
        sub.setSingleLine(true);
        sub.setEllipsize(TextUtils.TruncateAt.END);
        texts.addView(sub);
        r.addView(texts, new LinearLayout.LayoutParams(0, -2, 1f));
        r.setOnClickListener(v -> run(it));
        if (it.addToHome != null) {
            r.setOnLongClickListener(v -> {
                host.showResultMenu(r, () -> {
                    close();
                    it.addToHome.run();
                });
                return true;
            });
        }
        list.addView(r, new LinearLayout.LayoutParams(-1, U.dp(host, 58)));
    }

    private void run(Search.Item it) {
        if (it.kind.remembered) {
            remember(it.key);
            String typed = field.getText().toString();
            if (!typed.trim().isEmpty()) {
                prefs().edit().putString(PICKS_PREF, Picks.record(prefs().getString(PICKS_PREF, ""), typed, it.key)).apply();
            }
        }
        if (it.kind.closes) close();
        it.run.run();
    }

    private TextView label(String text, int top) {
        TextView t = new TextView(host);
        t.setText(text);
        t.setTextColor(Th.textDim(host));
        t.setTextSize(13);
        t.setPadding(U.dp(host, 12), top, U.dp(host, 12), U.dp(host, 6));
        return t;
    }

    private GradientDrawable pill(int color) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(U.dp(host, 17));
        return g;
    }

    // ---- recent ----------------------------------------------------------------------------

    private SharedPreferences prefs() { return host.getSharedPreferences("prefs", Context.MODE_PRIVATE); }

    private int rowLimit() {
        return Math.max(ROWS_MIN, Math.min(ROWS_MAX, prefs().getInt(ROWS_PREF, ROWS_DEFAULT)));
    }

    private List<String> recentKeys() {
        String s = prefs().getString(RECENT_PREF, "");
        return s.isEmpty() ? new ArrayList<>() : new ArrayList<>(Arrays.asList(s.split("\n")));
    }

    private void remember(String key) {
        List<String> keys = recentKeys();
        keys.remove(key);
        keys.add(0, key);
        if (keys.size() > RECENT_MAX) keys = keys.subList(0, RECENT_MAX);
        prefs().edit().putString(RECENT_PREF, String.join("\n", keys)).apply();
    }

    // ---- swipe up closes; swipe down opens the notification shade ----------------------------------------------------------

    @Override
    public boolean dispatchTouchEvent(MotionEvent e) {
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                downX = e.getX();
                downY = e.getY();
                swipeDir = 0;
                // inside the results, a swipe scrolls them until they reach that end
                upAllowed = !inside(scroll, e) || !scroll.canScrollVertically(1);
                downAllowed = !inside(scroll, e) || !scroll.canScrollVertically(-1);
                break;
            case MotionEvent.ACTION_MOVE:
                if (swipeDir == 0) {
                    float dy = e.getY() - downY, dx = e.getX() - downX;
                    boolean vertical = Math.abs(dy) > slop && Math.abs(dy) > Math.abs(dx);
                    if (vertical && (dy < 0 ? upAllowed : downAllowed)) {
                        swipeDir = dy < 0 ? -1 : 1;
                        MotionEvent cancel = MotionEvent.obtain(e);
                        cancel.setAction(MotionEvent.ACTION_CANCEL);
                        super.dispatchTouchEvent(cancel);
                        cancel.recycle();
                    }
                }
                if (swipeDir != 0) {
                    follow(e.getY() - downY);
                    return true;
                }
                break;
            case MotionEvent.ACTION_UP:
                if (swipeDir != 0) {
                    int dir = swipeDir;
                    swipeDir = 0;
                    hint.setVisibility(GONE);
                    panel.animate().translationY(0).setDuration(160).start();
                    // a pull is judged by where it ends, so sliding back cancels it
                    if ((e.getY() - downY) * dir > swipeDist) {
                        close();
                        if (dir > 0) host.expandNotifications();
                    }
                    return true;
                }
                break;
        }
        if (e.getActionMasked() == MotionEvent.ACTION_CANCEL && swipeDir != 0) {
            swipeDir = 0;
            hint.setVisibility(GONE);
            panel.animate().translationY(0).setDuration(160).start();
        }
        return super.dispatchTouchEvent(e);
    }

    /** While a swipe is under way the panel follows the finger, and a pull down says where it leads. */
    private void follow(float dy) {
        float most = U.dp(host, 24);
        panel.setTranslationY(Math.max(-most, Math.min(most, dy * 0.4f)));
        hint.setVisibility(dy > slop ? VISIBLE : GONE);
        hint.setText(dy > swipeDist ? "Release for notifications" : "Pull for notifications");
    }

    private static boolean inside(View v, MotionEvent e) {
        int[] l = new int[2];
        v.getLocationOnScreen(l);
        float x = e.getRawX(), y = e.getRawY();
        return x >= l[0] && x < l[0] + v.getWidth() && y >= l[1] && y < l[1] + v.getHeight();
    }
}
