package dev.malay.shelf;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Outline;
import android.graphics.Rect;
import android.graphics.RenderEffect;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewOutlineProvider;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.List;

/**
 * Frosted-glass menu next to an icon: an optional header (name + round icon buttons) and an
 * optional list of rows (e.g. the app's shortcuts). The glass is a strongly blurred snapshot of
 * what is behind the panel, a tint and a faint milky layer. It fills the screen with an invisible
 * layer so a tap anywhere else dismisses it.
 */
final class GlassMenu extends FrameLayout {
    /** One round button in the header. */
    static final class Action {
        final int icon;
        final String label;
        final Runnable run;
        final boolean danger;

        Action(int icon, String label, boolean danger, Runnable run) {
            this.icon = icon;
            this.label = label;
            this.danger = danger;
            this.run = run;
        }
    }

    private final Runnable onGone;
    private boolean gone;
    /** The list rows, without dividers. */
    private final java.util.ArrayList<View> rows = new java.util.ArrayList<>();

    /**
     * @param title   header text, or null for a list-only menu
     * @param actions header buttons (ignored without a title)
     * @param labels  list rows; a null label draws a divider
     * @param icons   optional icons for the rows (may be null)
     */
    GlassMenu(Context c, int rootW, int rootH, Rect anchor, int safeTop, int safeBottom,
              String title, List<Action> actions,
              String[] labels, final Runnable[] rowActions, Drawable[] icons,
              View blurSource, Runnable onGone) {
        super(c);
        this.onGone = onGone;
        setOnClickListener(new OnClickListener() {
            @Override public void onClick(View v) { dismiss(); }
        });

        final boolean hasHeader = title != null;
        final boolean hasActions = hasHeader && !actions.isEmpty();
        final int rowH = U.dp(c, 50), titleH = U.dp(c, 44), actH = U.dp(c, 76), pad = U.dp(c, 6), divH = U.dp(c, 9);
        int rowCount = 0, divCount = 0;
        for (String l : labels) {
            if (l == null) divCount++; else rowCount++;
        }
        boolean hasRows = labels.length > 0;
        // as wide as what is in it: a box for two buttons should not be the size of one for five
        final int w = U.dp(c, !hasHeader ? (rowCount == 1 ? 200 : 220)
                : hasRows ? 280 : Math.min(280, Math.max(180, actions.size() * 84 + 12)));
        final int headH = titleH + (hasActions ? actH : 0);
        final int h = 2 * pad + (hasHeader ? headH : 0) + (hasHeader && hasRows ? divH : 0)
                + rowCount * rowH + divCount * divH;
        final int radius = U.dp(c, 22), gap = U.dp(c, 8), edge = U.dp(c, 12);
        int left = Math.max(edge, Math.min(rootW - w - edge, anchor.centerX() - w / 2));
        int top = anchor.bottom + gap;
        if (top + h > rootH - safeBottom - edge) top = anchor.top - gap - h; // no room below: go above
        top = Math.max(top, safeTop + edge);

        final int textColor = Th.text(c);
        FrameLayout panel = new FrameLayout(c);

        // 1) strongly blurred snapshot of what is behind the panel
        try {
            if (blurSource != null && blurSource.getWidth() > 0) {
                int m = U.dp(c, 28); // extra margin so the blur has real pixels at the edges
                Bitmap b = Bitmap.createBitmap(Math.max(1, (w + 2 * m) / 2), Math.max(1, (h + 2 * m) / 2),
                        Bitmap.Config.ARGB_8888);
                Canvas cv = new Canvas(b);
                cv.scale(0.5f, 0.5f);
                cv.translate(-(left - m), -(top - m));
                blurSource.draw(cv);
                ImageView iv = new ImageView(c);
                iv.setImageBitmap(b);
                iv.setScaleType(ImageView.ScaleType.FIT_XY);
                iv.setRenderEffect(RenderEffect.createBlurEffect(22f, 22f, Shader.TileMode.CLAMP));
                LayoutParams ilp = new LayoutParams(w + 2 * m, h + 2 * m);
                ilp.leftMargin = -m;
                ilp.topMargin = -m;
                panel.addView(iv, ilp);
            }
        } catch (Throwable e) {
            U.warn(e);
            // no blur: the tint below still reads as glass
        }

        // 2) tint, then a faint milky layer
        View tint = new View(c);
        tint.setBackgroundColor(Th.menuTint(c));
        panel.addView(tint, new LayoutParams(-1, -1));
        View frost = new View(c);
        frost.setBackgroundColor(Th.frost(c));
        panel.addView(frost, new LayoutParams(-1, -1));

        // 3) content
        LinearLayout col = new LinearLayout(c);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(0, pad, 0, pad);
        TypedValue tv = new TypedValue();
        c.getTheme().resolveAttribute(android.R.attr.selectableItemBackground, tv, true);

        if (hasHeader) {
            TextView t = new TextView(c);
            t.setText(title);
            t.setTextColor(textColor);
            t.setTextSize(16);
            t.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
            t.setSingleLine(true);
            t.setEllipsize(TextUtils.TruncateAt.END);
            t.setGravity(Gravity.CENTER_VERTICAL);
            t.setPadding(U.dp(c, 20), 0, U.dp(c, 20), 0);
            col.addView(t, new LinearLayout.LayoutParams(-1, titleH));
            if (hasActions) col.addView(actionRow(c, actions, textColor), new LinearLayout.LayoutParams(-1, actH));
            if (hasRows) addDivider(c, col, divH);
        }

        for (int i = 0; i < labels.length; i++) {
            if (labels[i] == null) {
                addDivider(c, col, divH);
                continue;
            }
            final Runnable action = rowActions[i];
            TextView t = new TextView(c);
            t.setText(labels[i]);
            t.setContentDescription(labels[i]);
            t.setSingleLine(true);
            t.setEllipsize(TextUtils.TruncateAt.END);
            if (icons != null && icons[i] != null) {
                Drawable ic = icons[i];
                ic.setBounds(0, 0, U.dp(c, 24), U.dp(c, 24));
                t.setCompoundDrawables(ic, null, null, null);
                t.setCompoundDrawablePadding(U.dp(c, 14));
            }
            t.setTextColor(textColor);
            t.setTextSize(16);
            t.setGravity(Gravity.CENTER_VERTICAL);
            t.setPadding(U.dp(c, 20), 0, U.dp(c, 20), 0);
            if (tv.resourceId != 0) t.setBackgroundResource(tv.resourceId);
            t.setOnClickListener(new OnClickListener() {
                @Override public void onClick(View v) {
                    dismiss();
                    action.run();
                }
            });
            col.addView(t, new LinearLayout.LayoutParams(-1, rowH));
            rows.add(t);
        }
        panel.addView(col, new LayoutParams(-1, -1));

        // 4) thin edge
        View ring = new View(c);
        GradientDrawable g = new GradientDrawable();
        g.setColor(Color.TRANSPARENT);
        g.setStroke(Math.max(1, U.dp(c, 1)), Th.stroke(c));
        g.setCornerRadius(radius);
        ring.setBackground(g);
        panel.addView(ring, new LayoutParams(-1, -1));

        panel.setOutlineProvider(new ViewOutlineProvider() {
            @Override public void getOutline(View v, Outline o) {
                o.setRoundRect(0, 0, v.getWidth(), v.getHeight(), radius);
            }
        });
        panel.setClipToOutline(true);
        // no elevation: its shadow would show through the translucent glass as a dark rim

        LayoutParams lp = new LayoutParams(w, h, Gravity.TOP | Gravity.LEFT);
        lp.leftMargin = left;
        lp.topMargin = top;
        addView(panel, lp);

        panel.setAlpha(0f);
        panel.setScaleX(0.92f);
        panel.setScaleY(0.92f);
        panel.setPivotX(Math.max(0, Math.min(w, anchor.centerX() - left)));
        panel.setPivotY(top >= anchor.bottom ? 0 : h);
        panel.animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(140).start();
    }

    /** The header's buttons: each an icon in a circle with its name under it, so none has to be guessed. */
    private View actionRow(Context c, List<Action> actions, int textColor) {
        LinearLayout bar = new LinearLayout(c);
        bar.setPadding(U.dp(c, 6), 0, U.dp(c, 6), 0);
        for (final Action a : actions) {
            LinearLayout b = new LinearLayout(c);
            b.setOrientation(LinearLayout.VERTICAL);
            b.setGravity(Gravity.CENTER_HORIZONTAL);
            ImageView icon = new ImageView(c);
            Drawable d = c.getDrawable(a.icon).mutate();
            d.setTint(a.danger ? Th.danger() : textColor);
            icon.setImageDrawable(d);
            icon.setPadding(U.dp(c, 9), U.dp(c, 9), U.dp(c, 9), U.dp(c, 9));
            GradientDrawable circle = new GradientDrawable();
            circle.setShape(GradientDrawable.OVAL);
            circle.setColor(Th.fill(c));
            icon.setBackground(circle);
            b.addView(icon, new LinearLayout.LayoutParams(U.dp(c, 40), U.dp(c, 40)));
            TextView name = new TextView(c);
            name.setText(a.label);
            name.setTextColor(a.danger ? Th.danger() : textColor);
            name.setTextSize(11);
            name.setGravity(Gravity.CENTER);
            name.setMaxLines(2);
            name.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO); // the button says it
            b.addView(name, new LinearLayout.LayoutParams(-1, -2));
            b.setContentDescription(a.label);
            b.setOnClickListener(v -> {
                dismiss();
                a.run.run();
            });
            bar.addView(b, new LinearLayout.LayoutParams(0, -1, 1f));
        }
        return bar;
    }

    private static void addDivider(Context c, LinearLayout col, int divH) {
        View d = new View(c);
        d.setBackgroundColor(Th.divider(c));
        LinearLayout.LayoutParams dl = new LinearLayout.LayoutParams(-1, Math.max(1, U.dp(c, 1)));
        dl.setMargins(U.dp(c, 16), (divH - 1) / 2, U.dp(c, 16), (divH - 1) / 2);
        col.addView(d, dl);
    }

    /** Holding row {@code i} starts {@code drag}, which is given the row's place on screen. */
    void setRowDrag(int i, java.util.function.Consumer<Rect> drag) {
        if (drag == null) return;
        View row = rows.get(i);
        row.setOnLongClickListener(v -> {
            Rect r = new Rect();
            v.getGlobalVisibleRect(r);
            drag.accept(r);
            return true;
        });
    }

    void dismiss() {
        if (gone) return;
        gone = true;
        if (getParent() instanceof ViewGroup) ((ViewGroup) getParent()).removeView(this);
        if (onGone != null) onGone.run();
    }
}
