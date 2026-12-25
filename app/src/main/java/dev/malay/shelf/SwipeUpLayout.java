package dev.malay.shelf;

import android.content.Context;
import android.view.MotionEvent;
import android.view.ViewConfiguration;
import android.widget.FrameLayout;

/** FrameLayout that turns an upward swipe into a callback (used on the dock). */
final class SwipeUpLayout extends FrameLayout {
    Runnable onSwipeUp;
    private final int slop, dist;
    private float downX, downY;
    private boolean swiping;

    SwipeUpLayout(Context c) {
        super(c);
        slop = ViewConfiguration.get(c).getScaledTouchSlop();
        dist = U.dp(c, 40);
    }

    @Override
    public boolean onInterceptTouchEvent(MotionEvent e) {
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                downX = e.getX();
                downY = e.getY();
                swiping = false;
                break;
            case MotionEvent.ACTION_MOVE:
                detectSwipe(e);
                break;
        }
        return swiping;
    }

    private void detectSwipe(MotionEvent e) {
        float dy = e.getY() - downY, dx = e.getX() - downX;
        if (dy < -slop && Math.abs(dy) > Math.abs(dx)) swiping = true;
    }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        // on an empty slot no child takes the touch, so its moves come only here, never to onInterceptTouchEvent
        if (e.getActionMasked() == MotionEvent.ACTION_MOVE) detectSwipe(e);
        if (e.getActionMasked() == MotionEvent.ACTION_UP && swiping && downY - e.getY() > dist
                && onSwipeUp != null) {
            onSwipeUp.run();
        }
        return true;
    }
}
