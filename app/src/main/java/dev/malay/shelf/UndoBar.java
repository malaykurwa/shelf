package dev.malay.shelf;

import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.os.SystemClock;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

/**
 * "Removed Chrome  UNDO" over the home screen. It offers one undo at a time and goes away after a
 * few seconds; {@code onGone} runs when the chance has passed (not when it was used).
 */
// built in code for the launcher only; it is never inflated from XML
@SuppressLint("ViewConstructor")
final class UndoBar extends LinearLayout {
    private static final long SHOW_MS = 7000;

    private final TextView message, undo;
    private Runnable onGone;
    /** The page dots sit where the bar does; they step aside while it is up. */
    View covers;
    private final Runnable expire = this::hide;
    private final Countdown countdown;

    UndoBar(LauncherActivity host) {
        super(host);
        setOrientation(HORIZONTAL);
        setGravity(Gravity.CENTER_VERTICAL);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(Color.argb(235, 52, 56, 66));
        bg.setCornerRadius(U.dp(host, 18));
        setBackground(bg);
        setPadding(U.dp(host, 18), 0, U.dp(host, 6), 0);
        setVisibility(GONE);
        message = new TextView(host);
        message.setTextColor(Color.WHITE);
        message.setTextSize(14);
        message.setSingleLine(true);
        message.setEllipsize(android.text.TextUtils.TruncateAt.END);
        addView(message, new LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        countdown = new Countdown(host);
        LayoutParams clp = new LayoutParams(U.dp(host, 26), U.dp(host, 26));
        clp.leftMargin = U.dp(host, 10);
        addView(countdown, clp);
        undo = new TextView(host);
        undo.setText(R.string.undo);
        undo.setTextColor(Color.rgb(138, 180, 248));
        undo.setTextSize(14);
        undo.setGravity(Gravity.CENTER);
        undo.setPadding(U.dp(host, 14), 0, U.dp(host, 14), 0);
        addView(undo, new LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.MATCH_PARENT));
        setMinimumHeight(U.dp(host, 48));
    }

    boolean isShowing() { return getVisibility() == VISIBLE; }

    /** Replaces any bar already up, letting its chance go. */
    void show(String text, Runnable onUndo, Runnable onGone) {
        hide();
        message.setText(text);
        this.onGone = onGone;
        undo.setOnClickListener((View v) -> {
            this.onGone = null; // used: nothing is final yet
            hide();
            onUndo.run();
        });
        countdown.start();
        setVisibility(VISIBLE);
        if (covers != null) covers.setVisibility(INVISIBLE);
        postDelayed(expire, SHOW_MS);
    }

    void hide() {
        removeCallbacks(expire);
        setVisibility(GONE);
        if (covers != null) covers.setVisibility(VISIBLE);
        Runnable r = onGone;
        onGone = null;
        if (r != null) r.run();
    }

    void placeAbove(int bottomPx) {
        FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) getLayoutParams();
        lp.bottomMargin = bottomPx;
        setLayoutParams(lp);
    }

    /** A ring that drains while the chance lasts, with the seconds left inside it. */
    private static final class Countdown extends View {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF ring = new RectF();
        private long end;

        Countdown(Context c) {
            super(c);
            setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
            paint.setTextAlign(Paint.Align.CENTER);
            paint.setTextSize(U.dp(c, 11));
        }

        void start() {
            end = SystemClock.uptimeMillis() + SHOW_MS;
            invalidate();
        }

        @Override protected void onDraw(Canvas c) {
            long left = Math.max(0, end - SystemClock.uptimeMillis());
            float stroke = U.dp(getContext(), 2);
            ring.set(stroke, stroke, getWidth() - stroke, getHeight() - stroke);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(stroke);
            paint.setColor(Color.argb(60, 255, 255, 255));
            c.drawOval(ring, paint);
            paint.setColor(Color.WHITE);
            c.drawArc(ring, -90, 360f * left / SHOW_MS, false, paint);
            paint.setStyle(Paint.Style.FILL);
            c.drawText(Long.toString((left + 999) / 1000), getWidth() / 2f,
                    getHeight() / 2f - (paint.ascent() + paint.descent()) / 2, paint);
            if (left > 0) postInvalidateDelayed(50);
        }
    }
}
