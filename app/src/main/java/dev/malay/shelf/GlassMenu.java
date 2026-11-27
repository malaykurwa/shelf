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
        final int rowH = U.dp(c, 50), headH = U.dp(c, 56), pad = U.dp(c, 6), divH = U.dp(c, 9);
        final int w = U.dp(c, hasHeader ? 280 : 240);
        int rowCount = 0, divCount = 0;
        for (String l : labels) {
            if (l == null) divCount++; else rowCount++;
        }
        boolean hasRows = labels.length > 0;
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
        } catch (Throwable ignored) {
            // no blur: the tint below still reads as glass
        }

        // 2) tint, then a faint milky layer
        View tint = new View(c);
        tint.setBackgroundColor(Th.glassTint(c));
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
            LinearLayout head = new LinearLayout(c);
            head.setOrientation(LinearLayout.HORIZONTAL);
            head.setGravity(Gravity.CENTER_VERTICAL);
            head.setPadding(U.dp(c, 20), 0, U.dp(c, 8), 0);
            TextView t = new TextView(c);
            t.setText(title);
            t.setTextColor(textColor);
            t.setTextSize(16);
            t.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
            t.setSingleLine(true);
            t.setEllipsize(TextUtils.TruncateAt.END);
            head.addView(t, new LinearLayout.LayoutParams(0, -2, 1f));
            for (final Action a : actions) {
                ImageView b = new ImageView(c);
                Drawable d = c.getDrawable(a.icon).mutate();
                d.setTint(a.danger ? Th.danger() : textColor);
                b.setImageDrawable(d);
                b.setPadding(U.dp(c, 9), U.dp(c, 9), U.dp(c, 9), U.dp(c, 9));
                b.setContentDescription(a.label);
                b.setTooltipText(a.label);
                GradientDrawable circle = new GradientDrawable();
                circle.setShape(GradientDrawable.OVAL);
                circle.setColor(Th.fill(c));
                b.setBackground(circle);
                b.setOnClickListener(new OnClickListener() {
                    @Override public void onClick(View v) {
                        dismiss();
                        a.run.run();
                    }
                });
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(U.dp(c, 40), U.dp(c, 40));
                lp.leftMargin = U.dp(c, 6);
                head.addView(b, lp);
            }
            col.addView(head, new LinearLayout.LayoutParams(-1, headH));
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

    private static void addDivider(Context c, LinearLayout col, int divH) {
        View d = new View(c);
        d.setBackgroundColor(Th.divider(c));
        LinearLayout.LayoutParams dl = new LinearLayout.LayoutParams(-1, Math.max(1, U.dp(c, 1)));
        dl.setMargins(U.dp(c, 16), (divH - 1) / 2, U.dp(c, 16), (divH - 1) / 2);
        col.addView(d, dl);
    }

    void dismiss() {
        if (gone) return;
        gone = true;
        if (getParent() instanceof ViewGroup) ((ViewGroup) getParent()).removeView(this);
        if (onGone != null) onGone.run();
    }
}
