package dev.malay.shelf;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.view.View;

/** Page indicator: one dot per page, the current one follows the scroll. Display only. */
final class PageDots extends View {
    private int count = 1;
    private float pos;
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);

    PageDots(Context c) {
        super(c);
    }

    void setCount(int n) {
        count = Math.max(1, n);
        invalidate();
    }

    void setPos(float pos) {
        this.pos = pos;
        invalidate();
    }

    @Override
    protected void onDraw(Canvas c) {
        float r = U.dp(getContext(), 3), step = U.dp(getContext(), 14);
        float x = (getWidth() - (count - 1) * step) / 2f, y = getHeight() / 2f;
        for (int i = 0; i < count; i++) {
            float sel = Math.max(0f, 1f - Math.abs(i - pos));
            p.setColor(Color.argb((int) (110 + 145 * sel), 255, 255, 255));
            c.drawCircle(x + i * step, y, r * (1f + 0.35f * sel), p);
        }
    }
}
