package dev.malay.shelf;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.text.TextPaint;
import android.text.TextUtils;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;

import java.util.ArrayList;

/** App icon or folder icon with an optional single-line label, drawn by hand. */
final class IconView extends View {
    Item item;
    private Bitmap icon;
    private ArrayList<Bitmap> preview;
    private String label;
    private boolean showLabel = true;
    private float iconSize;

    private final Paint bmp = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG | Paint.DITHER_FLAG);
    private final Paint bg = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final TextPaint text = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private final RectF r = new RectF();
    private boolean checked;
    /** {@link AppKey#pkg} of what this icon stands for (a folder: of everything inside). */
    private String[] dotKeys = {};
    private final Paint ring = new Paint(Paint.ANTI_ALIAS_FLAG);
    private float downX, downY;
    private final float moveSlop;
    /** Lift the icon after ~0.2 s instead of the system's slower long-press. */
    private final Runnable quickLift = new Runnable() {
        @Override public void run() {
            if (isPressed() && isLongClickable()) performLongClick();
        }
    };

    IconView(Context c) {
        super(c);
        bg.setColor(Color.argb(90, 255, 255, 255));
        text.setColor(Color.WHITE);
        text.setTextSize(U.sp(c, 12));
        text.setTextAlign(Paint.Align.CENTER);
        text.setShadowLayer(U.dp(c, 3), 0, U.dp(c, 1), Color.argb(170, 0, 0, 0));
        iconSize = U.dp(c, 56);
        moveSlop = ViewConfiguration.get(c).getScaledTouchSlop() * 2.5f;
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_YES);
    }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                downX = e.getX();
                downY = e.getY();
                postDelayed(quickLift, 220);
                break;
            case MotionEvent.ACTION_MOVE:
                if (Math.abs(e.getX() - downX) > moveSlop || Math.abs(e.getY() - downY) > moveSlop) {
                    removeCallbacks(quickLift);
                }
                break;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                removeCallbacks(quickLift);
                break;
        }
        return super.onTouchEvent(e);
    }

    void setDotKeys(String... keys) { dotKeys = keys; invalidate(); }

    void setIconSize(float px) { iconSize = px; invalidate(); }

    void setCompact(boolean compact) {
        text.setTextSize(U.sp(getContext(), compact ? 11 : 12));
        invalidate();
    }

    /**
     * For icons that sit on a themed surface (drawer, folder card, tray) rather than directly on the
     * wallpaper: label and folder tile follow the light/dark theme.
     */
    void setOnSurface() {
        Context c = getContext();
        text.setColor(Th.text(c));
        if (Th.dark(c)) {
            text.setShadowLayer(U.dp(c, 3), 0, U.dp(c, 1), Color.argb(170, 0, 0, 0));
            bg.setColor(Color.argb(90, 255, 255, 255));
        } else {
            text.clearShadowLayer();
            bg.setColor(Color.argb(46, 0, 0, 0));
        }
        invalidate();
    }

    /** Selection state used by Organize mode: soft highlight + a check badge. */
    void setChecked(boolean c) {
        if (checked == c) return;
        checked = c;
        invalidate();
    }

    void setLabelVisible(boolean v) { showLabel = v; invalidate(); }

    void bindApp(Item it, String label, Bitmap icon) {
        this.item = it;
        this.label = label;
        this.icon = icon;
        this.preview = null;
        setContentDescription(label);
        invalidate();
    }

    void bindFolder(Item it, ArrayList<Bitmap> preview) {
        this.item = it;
        this.label = it.title;
        this.icon = null;
        this.preview = preview;
        setContentDescription(it.title);
        invalidate();
    }

    boolean isFolder() { return preview != null; }

    /** The icon artwork alone (no label), e.g. for the drag proxy. */
    Bitmap snapshot() {
        if (!isFolder() && icon != null) return icon;
        int s = Math.max(1, Math.round(iconSize));
        Bitmap b = Bitmap.createBitmap(s, s, Bitmap.Config.ARGB_8888);
        drawArt(new Canvas(b), 0, 0, s);
        return b;
    }

    private void drawArt(Canvas c, float left, float top, float size) {
        if (isFolder()) {
            r.set(left, top, left + size, top + size);
            c.drawRoundRect(r, size * 0.3f, size * 0.3f, bg);
            float pad = size * 0.13f, gap = size * 0.07f;
            float cell = (size - 2 * pad - gap) / 2f;
            for (int i = 0; i < Math.min(4, preview.size()); i++) {
                float cx = left + pad + (i % 2) * (cell + gap);
                float cy = top + pad + (i / 2) * (cell + gap);
                r.set(cx, cy, cx + cell, cy + cell);
                c.drawBitmap(preview.get(i), null, r, bmp);
            }
        } else if (icon != null) {
            r.set(left, top, left + size, top + size);
            c.drawBitmap(icon, null, r, bmp);
        }
    }

    @Override
    protected void onDraw(Canvas c) {
        float w = getWidth(), h = getHeight();
        final float iconSize = Math.min(this.iconSize, w * 0.9f); // never wider than the cell
        float gap = showLabel ? U.dp(getContext(), 5) : 0;
        float textH = showLabel ? (text.descent() - text.ascent()) : 0;
        float total = iconSize + gap + textH;
        float top = Math.max(0, (h - total) / 2f);
        float left = (w - iconSize) / 2f;
        if (checked) {
            float pad = U.dp(getContext(), 4);
            r.set(left - pad, top - pad, left + iconSize + pad, top + iconSize + pad);
            ring.setStyle(Paint.Style.FILL);
            ring.setColor(Th.withAlpha(Th.accent(getContext()), 70));
            c.drawRoundRect(r, iconSize * 0.34f, iconSize * 0.34f, ring);
            ring.setStyle(Paint.Style.STROKE);
            ring.setStrokeWidth(U.dp(getContext(), 2));
            ring.setColor(Th.accent(getContext()));
            c.drawRoundRect(r, iconSize * 0.34f, iconSize * 0.34f, ring);
        }
        drawArt(c, left, top, iconSize);
        int waiting = checked ? 0 : DotService.count(dotKeys);
        if (waiting > 0) drawBadge(c, left, top, iconSize, waiting);
        if (checked) {
            float br = U.dp(getContext(), 10), bx = left + iconSize + U.dp(getContext(), 1), by = top;
            ring.setStyle(Paint.Style.FILL);
            ring.setColor(Th.accent(getContext()));
            c.drawCircle(bx, by, br, ring);
            ring.setStyle(Paint.Style.STROKE);
            ring.setStrokeWidth(U.dp(getContext(), 2));
            ring.setStrokeCap(Paint.Cap.ROUND);
            ring.setColor(Color.WHITE);
            c.drawLine(bx - br * 0.45f, by + br * 0.02f, bx - br * 0.12f, by + br * 0.38f, ring);
            c.drawLine(bx - br * 0.12f, by + br * 0.38f, bx + br * 0.48f, by - br * 0.32f, ring);
        }
        if (showLabel && label != null) {
            CharSequence s = TextUtils.ellipsize(label, text, w - U.dp(getContext(), 6), TextUtils.TruncateAt.END);
            c.drawText(s, 0, s.length(), w / 2f, top + iconSize + gap - text.ascent(), text);
        }
    }

    /** A dot on the icon's top right corner, or a pill with the number when the user asked for counts. */
    private void drawBadge(Canvas c, float left, float top, float size, int waiting) {
        boolean count = DotService.showCount;
        float radius = size * (count ? 0.18f : 0.11f), edge = U.dp(getContext(), 1.5f);
        String n = waiting > 99 ? "99+" : String.valueOf(waiting);
        ring.setStyle(Paint.Style.FILL);
        ring.setTextSize(radius * 1.3f);
        ring.setTextAlign(Paint.Align.CENTER);
        ring.setFakeBoldText(true);
        float width = count ? Math.max(radius * 2, ring.measureText(n) + radius) : radius * 2;
        float right = left + size, cy = top + radius;
        r.set(right - width, cy - radius, right, cy + radius);
        r.inset(-edge, -edge);
        ring.setColor(Color.WHITE);
        c.drawRoundRect(r, r.height() / 2, r.height() / 2, ring);
        r.inset(edge, edge);
        ring.setColor(Th.accent(getContext()));
        c.drawRoundRect(r, radius, radius, ring);
        if (!count) return;
        // the accent is pale in dark mode and deep in light
        ring.setColor(Th.dark(getContext()) ? Color.BLACK : Color.WHITE);
        c.drawText(n, r.centerX(), r.centerY() - (ring.ascent() + ring.descent()) / 2, ring);
    }
}
