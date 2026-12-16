package dev.malay.shelf;

import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.view.MotionEvent;
import android.view.View;

/**
 * The A-Z strip at the edge of the drawer: touch or slide along it to jump to the first app that
 * starts with that letter. Letters with no app are dimmed; everything that is not A-Z shares "#".
 */
// built in code for the drawer only; it is never inflated from XML
@SuppressLint("ViewConstructor")
final class LetterStrip extends View {
    static final int SLOTS = 27; // A-Z, then "#"

    interface Jump { void to(int slot); }

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final boolean[] present = new boolean[SLOTS];
    private final Jump jump;
    private int active = -1;

    LetterStrip(Context c, Jump jump) {
        super(c);
        this.jump = jump;
        paint.setTextAlign(Paint.Align.CENTER);
        paint.setTextSize(U.dp(c, 11));
        setContentDescription("Jump to letter");
    }

    /** Which slot a name belongs to: its first letter ignoring accents, case and leading spaces, else "#". */
    static int slot(String label) {
        if (label == null) return SLOTS - 1;
        String s = java.text.Normalizer.normalize(label.trim(), java.text.Normalizer.Form.NFD);
        if (s.isEmpty()) return SLOTS - 1;
        char ch = Character.toUpperCase(s.charAt(0));
        return ch >= 'A' && ch <= 'Z' ? ch - 'A' : SLOTS - 1;
    }

    void setPresent(boolean[] p) {
        System.arraycopy(p, 0, present, 0, SLOTS);
        invalidate();
    }

    @Override protected void onDraw(Canvas c) {
        float cell = getHeight() / (float) SLOTS, x = getWidth() / 2f;
        for (int i = 0; i < SLOTS; i++) {
            boolean on = i == active;
            paint.setFakeBoldText(on);
            paint.setColor(on ? Th.accent(getContext()) : present[i] ? Th.text(getContext()) : Th.withAlpha(Th.textDim(getContext()), 70));
            String s = i == SLOTS - 1 ? "#" : String.valueOf((char) ('A' + i));
            c.drawText(s, x, cell * (i + 0.5f) - (paint.ascent() + paint.descent()) / 2f, paint);
        }
    }

    @Override public boolean onTouchEvent(MotionEvent e) {
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                getParent().requestDisallowInterceptTouchEvent(true);
                // fall through
            case MotionEvent.ACTION_MOVE:
                int slot = Math.max(0, Math.min(SLOTS - 1, (int) (e.getY() / getHeight() * SLOTS)));
                if (slot != active) {
                    active = slot;
                    invalidate();
                    jump.to(slot);
                    performHapticFeedback(android.view.HapticFeedbackConstants.CLOCK_TICK);
                }
                return true;
            case MotionEvent.ACTION_UP:
                performClick(); // lint and accessibility: a lift is a click
                // fall through
            case MotionEvent.ACTION_CANCEL:
                active = -1;
                invalidate();
                return true;
            default:
                return true;
        }
    }

    @Override public boolean performClick() { return super.performClick(); }

    boolean hit(float rawX, float rawY) {
        if (getVisibility() != VISIBLE) return false;
        int[] l = new int[2];
        getLocationOnScreen(l);
        return rawX >= l[0] - U.dp(getContext(), 8) && rawX <= l[0] + getWidth() && rawY >= l[1] && rawY <= l[1] + getHeight();
    }
}
