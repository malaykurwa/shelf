package dev.malay.shelf;

import android.annotation.SuppressLint;
import android.appwidget.AppWidgetHostView;
import android.appwidget.AppWidgetProviderInfo;
import android.content.ComponentName;
import android.content.Context;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.text.Editable;
import android.text.InputType;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewGroup;
import android.view.accessibility.AccessibilityNodeInfo;
import android.view.animation.DecelerateInterpolator;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.RemoteViews;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;

/**
 * The widget picker: every installed widget grouped by app, each shown with its preview, name,
 * description and the sizes it can take on this grid. Pick a size chip, then touch and hold a card
 * and drag the widget where it should go on the home screen; a tap starts the same placing.
 */
@SuppressLint("ViewConstructor") // built in code by LauncherActivity, never inflated
final class WidgetPicker extends FrameLayout {
    private static final int PREVIEW_DP = 120;
    static final String ADD_FREE_SPOT = "Add to first free spot";

    private final LauncherActivity host;
    private final View behind;
    /** What the launcher does with a picked widget. */
    interface Listener {
        /** Start placing the widget by dragging: {@code held} when a finger is down on the card, else after a tap. */
        void place(AppWidgetProviderInfo info, WidgetSpans.Span size, View preview, boolean held);

        /** The accessibility path: add it at the first free spot. */
        void addAtFreeSpot(AppWidgetProviderInfo info, WidgetSpans.Span size);
    }

    /** OPEN on screen; PARKED out of the way while a picked widget is being placed, ready to come back. */
    private enum State { CLOSED, OPEN, PARKED }

    private final Listener listener;
    private final LinearLayout top, list;
    private final ScrollView scroll;
    private final EditText field;
    private final int slop, swipeDist, rowBg;

    private List<WidgetCatalog.Entry<AppWidgetProviderInfo>> all;
    /** A widget's natural size in px: span times the home cell. */
    private int cellW, cellH;
    private final HashSet<String> expanded = new HashSet<>();
    private final HashMap<String, Drawable> appIcons = new HashMap<>();
    /** Cards are built the first time their app is expanded and kept while the picker is open. */
    private final HashMap<ComponentName, View> cards = new HashMap<>();
    private final HashMap<ComponentName, WidgetSpans.Span> chosen = new HashMap<>();
    private State state = State.CLOSED;

    private float downY;
    private boolean swipingDown, downInTop;

    WidgetPicker(LauncherActivity host, View behind, Listener listener) {
        super(host);
        this.host = host;
        this.behind = behind;
        this.listener = listener;
        slop = ViewConfiguration.get(host).getScaledTouchSlop();
        swipeDist = U.dp(host, 72);
        TypedValue tv = new TypedValue();
        host.getTheme().resolveAttribute(android.R.attr.selectableItemBackground, tv, true);
        rowBg = tv.resourceId;
        setVisibility(GONE);
        setBackgroundColor(Th.surface(host));
        setClickable(true); // nothing leaks through to the home screen

        LinearLayout col = new LinearLayout(host);
        col.setOrientation(LinearLayout.VERTICAL);
        addView(col, new LayoutParams(-1, -1));

        top = new LinearLayout(host);
        top.setOrientation(LinearLayout.VERTICAL);
        top.setPadding(U.dp(host, 16), U.dp(host, 6), U.dp(host, 16), U.dp(host, 10));
        View grip = new View(host);
        grip.setBackground(round(Th.divider(host), 2));
        LinearLayout.LayoutParams glp = new LinearLayout.LayoutParams(U.dp(host, 36), U.dp(host, 4));
        glp.gravity = Gravity.CENTER_HORIZONTAL;
        glp.bottomMargin = U.dp(host, 8);
        top.addView(grip, glp);
        TextView title = text("Widgets", 24, Th.text(host), 1);
        title.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        title.setPadding(U.dp(host, 4), 0, 0, U.dp(host, 10));
        top.addView(title);
        field = new EditText(host);
        field.setHint("Search widgets");
        field.setHintTextColor(Th.textDim(host));
        field.setTextColor(Th.text(host));
        field.setTextSize(16);
        field.setSingleLine(true);
        field.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        field.setImeOptions(EditorInfo.IME_ACTION_SEARCH | EditorInfo.IME_FLAG_NO_EXTRACT_UI);
        field.setPadding(U.dp(host, 20), 0, U.dp(host, 20), 0);
        field.setBackground(round(Th.fill(host), 26));
        top.addView(field, new LinearLayout.LayoutParams(-1, U.dp(host, 52)));
        col.addView(top, new LinearLayout.LayoutParams(-1, -2));

        scroll = new ScrollView(host);
        scroll.setVerticalScrollBarEnabled(false);
        scroll.setClipToPadding(false);
        list = new LinearLayout(host);
        list.setOrientation(LinearLayout.VERTICAL);
        list.setPadding(0, 0, 0, U.dp(host, 16));
        scroll.addView(list, new LayoutParams(-1, -2));
        col.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1f));

        field.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int b, int c) {}
            @Override public void onTextChanged(CharSequence s, int a, int b, int c) {}
            @Override public void afterTextChanged(Editable s) { render(); }
        });
        field.setOnEditorActionListener((v, action, e) -> {
            hideKeyboard();
            return true;
        });
    }

    boolean isOpen() { return state == State.OPEN; }

    void applyInsets(int left, int topInset, int right, int bottom) {
        setPadding(left, topInset, right, 0);
        scroll.setPadding(0, 0, 0, bottom);
    }

    void open(List<WidgetCatalog.Entry<AppWidgetProviderInfo>> entries, int cellWpx, int cellHpx) {
        if (state != State.CLOSED) return;
        all = entries;
        cellW = cellWpx;
        cellH = cellHpx;
        state = State.OPEN;
        field.setText(""); // renders
        scroll.scrollTo(0, 0);
        show();
    }

    /** Back after a placing that did not land: as it was, scroll position and open sections included. */
    void unpark() {
        if (state != State.PARKED) return;
        state = State.OPEN;
        show();
    }

    private void show() {
        setVisibility(VISIBLE);
        behind.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
        setAlpha(0f);
        setTranslationY(U.dp(host, 40));
        animate().alpha(1f).translationY(0).setDuration(220).setInterpolator(new DecelerateInterpolator(1.6f)).start();
        behind.animate().alpha(0f).setDuration(220).start(); // the surface is translucent: no home icons through it
    }

    /** Slides away so the home screen is free for placing, keeping everything for {@link #unpark}. */
    private void park() {
        state = State.PARKED;
        hide();
    }

    void close() {
        if (state == State.CLOSED) return;
        state = State.CLOSED;
        hide();
    }

    private void hide() {
        hideKeyboard();
        behind.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_AUTO);
        behind.animate().alpha(1f).setDuration(160).start();
        animate().alpha(0f).translationY(getHeight()).setDuration(200).withEndAction(() -> {
            if (state == State.OPEN) return;
            setVisibility(GONE);
            if (state == State.PARKED) return;
            list.removeAllViews();
            cards.clear();
            chosen.clear();
            appIcons.clear();
            expanded.clear();
            all = null;
        }).start();
    }

    private void hideKeyboard() {
        InputMethodManager imm = (InputMethodManager) host.getSystemService(Context.INPUT_METHOD_SERVICE);
        imm.hideSoftInputFromWindow(getWindowToken(), 0);
        field.clearFocus();
    }

    // ---- sections ------------------------------------------------------------------------------

    private void render() {
        if (state == State.CLOSED || all == null) return;
        list.removeAllViews();
        String q = field.getText().toString().trim();
        List<WidgetCatalog.Group<AppWidgetProviderInfo>> groups = WidgetCatalog.group(all, q);
        if (groups.isEmpty()) {
            TextView none = text("No widgets match", 15, Th.textDim(host), 1);
            none.setGravity(Gravity.CENTER_HORIZONTAL);
            none.setPadding(0, U.dp(host, 40), 0, 0);
            list.addView(none, new LinearLayout.LayoutParams(-1, -2));
            return;
        }
        for (WidgetCatalog.Group<AppWidgetProviderInfo> g : groups) {
            boolean isOpen = !q.isEmpty() || expanded.contains(g.pkg);
            list.addView(header(g, isOpen, q.isEmpty()), new LinearLayout.LayoutParams(-1, U.dp(host, 64)));
            if (isOpen) list.addView(strip(g), new LinearLayout.LayoutParams(-1, -2));
        }
    }

    private View header(WidgetCatalog.Group<AppWidgetProviderInfo> g, boolean isOpen, boolean toggles) {
        LinearLayout r = new LinearLayout(host);
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setPadding(U.dp(host, 20), 0, U.dp(host, 16), 0);
        if (rowBg != 0) r.setBackgroundResource(rowBg);
        ImageView icon = new ImageView(host);
        icon.setImageDrawable(appIcon(g.pkg));
        r.addView(icon, new LinearLayout.LayoutParams(U.dp(host, 36), U.dp(host, 36)));
        LinearLayout texts = new LinearLayout(host);
        texts.setOrientation(LinearLayout.VERTICAL);
        texts.setPadding(U.dp(host, 14), 0, 0, 0);
        texts.addView(text(g.appLabel, 16, Th.text(host), 1));
        texts.addView(text(g.count(), 13, Th.textDim(host), 1));
        r.addView(texts, new LinearLayout.LayoutParams(0, -2, 1f));
        ImageView chevron = new ImageView(host);
        Drawable caret = host.getDrawable(R.drawable.ic_expand).mutate();
        caret.setTint(Th.textDim(host));
        chevron.setImageDrawable(caret);
        chevron.setRotation(isOpen ? 180 : 0);
        r.addView(chevron, new LinearLayout.LayoutParams(U.dp(host, 24), U.dp(host, 24)));
        r.setStateDescription(isOpen ? "Expanded" : "Collapsed");
        if (toggles) {
            r.setOnClickListener(v -> {
                if (!expanded.remove(g.pkg)) expanded.add(g.pkg);
                render();
            });
        }
        return r;
    }

    private View strip(WidgetCatalog.Group<AppWidgetProviderInfo> g) {
        HorizontalScrollView hs = new HorizontalScrollView(host);
        hs.setHorizontalScrollBarEnabled(false);
        hs.setClipToPadding(false);
        LinearLayout row = new LinearLayout(host);
        row.setPadding(U.dp(host, 16), U.dp(host, 4), U.dp(host, 8), U.dp(host, 14));
        for (WidgetCatalog.Entry<AppWidgetProviderInfo> e : g.entries) {
            View c = card(e);
            if (c.getParent() != null) ((ViewGroup) c.getParent()).removeView(c);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2);
            lp.rightMargin = U.dp(host, 12);
            row.addView(c, lp);
        }
        hs.addView(row);
        return hs;
    }

    // ---- cards ---------------------------------------------------------------------------------

    private View card(WidgetCatalog.Entry<AppWidgetProviderInfo> e) {
        View cached = cards.get(e.handle.provider);
        if (cached != null) return cached;
        int previewH = U.dp(host, PREVIEW_DP);
        int naturalW = cellW * e.size.x, naturalH = cellH * e.size.y;
        // as wide as the widget's shape at the preview height, within sensible bounds, and wide
        // enough for its size chips
        int w = Math.max(U.dp(host, 136), Math.min(U.dp(host, 280), Math.round(previewH * naturalW / (float) naturalH)));
        w = Math.max(w, e.sizes.size() * U.dp(host, 50));

        LinearLayout c = new LinearLayout(host);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setPadding(U.dp(host, 4), U.dp(host, 4), U.dp(host, 4), U.dp(host, 4));
        if (rowBg != 0) c.setForeground(host.getDrawable(rowBg));
        FrameLayout well = new FrameLayout(host);
        well.setBackground(round(Th.fill(host), 16));
        int pad = U.dp(host, 10);
        well.setPadding(pad, pad, pad, pad);
        well.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
        well.addView(preview(e, naturalW, naturalH), new LayoutParams(-1, -1));
        c.addView(well, new LinearLayout.LayoutParams(w, previewH));

        LinearLayout title = new LinearLayout(host);
        title.setGravity(Gravity.CENTER_VERTICAL);
        title.setPadding(U.dp(host, 2), U.dp(host, 8), 0, 0);
        title.addView(text(e.label, 14, Th.text(host), 1), new LinearLayout.LayoutParams(0, -2, 1f));
        if (e.resizable) {
            TextView r = text("Resizable", 11, Th.textDim(host), 1);
            r.setPadding(U.dp(host, 6), U.dp(host, 1), U.dp(host, 6), U.dp(host, 1));
            r.setBackground(round(Th.fill(host), 8));
            title.addView(r);
        }
        c.addView(title, new LinearLayout.LayoutParams(w, -2));

        LinearLayout chips = new LinearLayout(host);
        chips.setPadding(0, U.dp(host, 6), 0, 0);
        ArrayList<TextView> all = new ArrayList<>();
        for (WidgetSpans.Span sz : e.sizes) {
            TextView t = text(sz.toString(), 12, Th.text(host), 1);
            t.setGravity(Gravity.CENTER);
            t.setPadding(U.dp(host, 8), U.dp(host, 4), U.dp(host, 8), U.dp(host, 4));
            t.setOnClickListener(v -> {
                chosen.put(e.handle.provider, sz);
                markChips(all, e.sizes, sz);
                c.setContentDescription(e.label + ", " + sz);
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2);
            lp.rightMargin = U.dp(host, 6);
            chips.addView(t, lp);
            all.add(t);
        }
        markChips(all, e.sizes, chosen(e));
        c.addView(chips);
        if (!e.description.isEmpty()) {
            TextView d = text(e.description, 12, Th.textDim(host), 2);
            d.setPadding(U.dp(host, 2), U.dp(host, 6), 0, 0);
            c.addView(d, new LinearLayout.LayoutParams(w, -2));
        }
        c.setContentDescription(e.label + ", " + chosen(e));
        c.setOnClickListener(v -> {
            park();
            listener.place(e.handle, chosen(e), well.getChildAt(0), false);
        });
        c.setOnLongClickListener(v -> {
            park();
            listener.place(e.handle, chosen(e), well.getChildAt(0), true);
            return true;
        });
        c.setAccessibilityDelegate(new AccessibilityDelegate() {
            @Override public void onInitializeAccessibilityNodeInfo(View v, AccessibilityNodeInfo info) {
                super.onInitializeAccessibilityNodeInfo(v, info);
                info.addAction(new AccessibilityNodeInfo.AccessibilityAction(R.id.action_add_free_spot, ADD_FREE_SPOT));
            }

            @Override public boolean performAccessibilityAction(View v, int action, android.os.Bundle args) {
                if (action != R.id.action_add_free_spot) return super.performAccessibilityAction(v, action, args);
                close();
                listener.addAtFreeSpot(e.handle, chosen(e));
                return true;
            }
        });
        cards.put(e.handle.provider, c);
        return c;
    }

    /** The size picked on this card, else the default. */
    private WidgetSpans.Span chosen(WidgetCatalog.Entry<AppWidgetProviderInfo> e) {
        WidgetSpans.Span s = chosen.get(e.handle.provider);
        return s != null ? s : e.size;
    }

    private void markChips(List<TextView> views, List<WidgetSpans.Span> sizes, WidgetSpans.Span on) {
        for (int i = 0; i < views.size(); i++) {
            TextView t = views.get(i);
            boolean sel = sizes.get(i).equals(on);
            t.setSelected(sel);
            t.setTypeface(Typeface.create(sel ? "sans-serif-medium" : "sans-serif", Typeface.NORMAL));
            t.setBackground(round(sel ? Th.withAlpha(Th.accent(host), 120) : Th.fill(host), 10));
        }
    }

    /**
     * The provider's own preview: its preview layout (rendered at the widget's real size, then
     * scaled down), else its preview image, else the app icon.
     */
    private View preview(WidgetCatalog.Entry<AppWidgetProviderInfo> e, int naturalW, int naturalH) {
        AppWidgetProviderInfo info = e.handle;
        if (info.previewLayout != 0) {
            PreviewHost v = new PreviewHost(host, info);
            try {
                v.updateAppWidget(new RemoteViews(info.provider.getPackageName(), info.previewLayout));
            } catch (Exception ex) {
                U.warn(ex);
                v.failed = true;
            }
            if (!v.failed) return new Fit(host, v, naturalW, naturalH);
            // a preview the provider cannot draw here: try its image
        }
        ImageView img = new ImageView(host);
        img.setScaleType(ImageView.ScaleType.FIT_CENTER);
        Drawable d = null;
        try {
            d = info.loadPreviewImage(host, getResources().getDisplayMetrics().densityDpi);
        } catch (Exception ex) {
            U.warn(ex);
            // fall through to the app icon
        }
        if (d != null) {
            img.setImageDrawable(d);
            return img;
        }
        int inset = U.dp(host, 26); // a 48 dp icon in the middle of the well
        img.setPadding(inset, inset, inset, inset);
        img.setImageDrawable(loadIcon(e.pkg)); // its own copy: the header shows the cached one
        return img;
    }

    /**
     * Inflates a preview layout the way a placed widget is: inside an AppWidgetHostView, whose
     * layout params resolve against the provider's resources (a plain parent resolves them
     * against ours, and most providers' previews then fail to inflate).
     */
    private static final class PreviewHost extends AppWidgetHostView {
        boolean failed;

        PreviewHost(Context c, AppWidgetProviderInfo info) {
            super(c);
            setAppWidget(-1, info);
            setPadding(0, 0, 0, 0);
        }

        @Override protected View getErrorView() {
            failed = true;
            return new View(getContext());
        }
    }

    /** Lays a rendered widget out at its real size and scales it down to fit, centered. Touches stay with the card. */
    private static final class Fit extends FrameLayout {
        private final ViewGroup widget;
        private final int cw, ch;
        /** The size the preview is laid out at: the widget's own, or larger when the preview's root asks for more. */
        private int lw, lh;

        Fit(Context c, ViewGroup widget, int cw, int ch) {
            super(c);
            this.widget = widget;
            this.cw = cw;
            this.ch = ch;
            addView(widget);
        }

        @Override protected void onMeasure(int wSpec, int hSpec) {
            lw = cw;
            lh = ch;
            measureWidget();
            // Some previews are drawn at a fixed, larger size (the Clock app's at ten times) for
            // the launcher to scale down: give the root its size instead of cropping it.
            View root = widget.getChildCount() > 0 ? widget.getChildAt(0) : null;
            if (root != null && (root.getMeasuredWidth() > lw || root.getMeasuredHeight() > lh)) {
                lw = Math.max(lw, root.getMeasuredWidth());
                lh = Math.max(lh, root.getMeasuredHeight());
                measureWidget();
            }
            setMeasuredDimension(MeasureSpec.getSize(wSpec), MeasureSpec.getSize(hSpec));
        }

        private void measureWidget() {
            widget.measure(MeasureSpec.makeMeasureSpec(lw, MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(lh, MeasureSpec.EXACTLY));
        }

        @Override protected void onLayout(boolean changed, int l, int t, int r, int b) {
            int w = r - l, h = b - t;
            float s = Math.min(1f, Math.min(w / (float) lw, h / (float) lh));
            widget.layout(0, 0, lw, lh);
            widget.setPivotX(0);
            widget.setPivotY(0);
            widget.setScaleX(s);
            widget.setScaleY(s);
            widget.setTranslationX((w - lw * s) / 2f);
            widget.setTranslationY((h - lh * s) / 2f);
        }

        @Override public boolean onInterceptTouchEvent(MotionEvent ev) { return true; }
    }

    // ---- bits ----------------------------------------------------------------------------------

    private Drawable appIcon(String pkg) {
        return appIcons.computeIfAbsent(pkg, this::loadIcon);
    }

    /** The app's icon for a group key, "pkg" or "pkg#serial" (badged in another profile). */
    private Drawable loadIcon(String group) {
        android.content.pm.PackageManager pm = host.getPackageManager();
        try {
            if (AppKey.userOf(group) == 0) return pm.getApplicationIcon(group);
            android.os.UserHandle u = host.apps.handle(AppKey.userOf(group));
            Drawable d = host.getSystemService(android.content.pm.LauncherApps.class)
                    .getApplicationInfo(AppKey.pkgOf(group), 0, u).loadIcon(pm);
            return pm.getUserBadgedIcon(d, u);
        } catch (Exception ex) {
            U.warn(ex);
            return pm.getDefaultActivityIcon();
        }
    }

    private TextView text(CharSequence s, float sp, int color, int lines) {
        TextView t = new TextView(host);
        t.setText(s);
        t.setTextSize(sp);
        t.setTextColor(color);
        t.setMaxLines(lines);
        t.setEllipsize(TextUtils.TruncateAt.END);
        return t;
    }

    private GradientDrawable round(int color, float radiusDp) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(U.dp(host, radiusDp));
        return g;
    }

    // ---- a swipe down on the title closes ------------------------------------------------------

    @Override
    public boolean dispatchTouchEvent(MotionEvent e) {
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                downY = e.getRawY();
                swipingDown = false;
                downInTop = e.getY() < top.getBottom() + getPaddingTop();
                break;
            case MotionEvent.ACTION_MOVE:
                if (downInTop && !swipingDown && e.getRawY() - downY > slop) {
                    swipingDown = true;
                    MotionEvent cancel = MotionEvent.obtain(e);
                    cancel.setAction(MotionEvent.ACTION_CANCEL);
                    super.dispatchTouchEvent(cancel);
                    cancel.recycle();
                }
                if (swipingDown) {
                    setTranslationY(Math.max(0, e.getRawY() - downY));
                    return true;
                }
                break;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                if (swipingDown) {
                    swipingDown = false;
                    if (e.getActionMasked() == MotionEvent.ACTION_UP && e.getRawY() - downY > swipeDist) close();
                    else animate().translationY(0).setDuration(160).start();
                    return true;
                }
                break;
        }
        return super.dispatchTouchEvent(e);
    }
}
