package dev.malay.shelf;

import android.content.Context;
import android.view.MotionEvent;
import android.view.VelocityTracker;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewGroup;
import android.view.animation.DecelerateInterpolator;
import android.widget.Scroller;

import java.util.List;

/**
 * Horizontally paged container. Also reports a long press on empty space, an upward swipe (opens
 * the app drawer) and a downward swipe (opens search).
 */
final class PagedView extends ViewGroup {
    interface Listener {
        void onSwipeUp();
        void onSwipeDown();
        void onLongPress(float x, float y);
        void onScroll(float pagePosition);
    }

    private static final int REST = 0, SCROLL = 1, SWIPE = 2, // SWIPE is vertical, either way
            HELD = 3; // the long press fired: the rest of this touch does nothing

    Listener listener;
    private final Scroller scroller;
    private final int slop, flingVelocity, swipeDist;
    private VelocityTracker vt;
    private int state = REST;
    private float downX, downY, lastX;
    private int current;

    private final Runnable longPress = new Runnable() {
        @Override public void run() {
            if (state == REST && listener != null && !hitsChild(downX, downY)) {
                state = HELD;
                listener.onLongPress(downX, downY);
            }
        }
    };

    PagedView(Context c) {
        super(c);
        scroller = new Scroller(c, new DecelerateInterpolator(1.5f));
        ViewConfiguration vc = ViewConfiguration.get(c);
        slop = vc.getScaledTouchSlop();
        flingVelocity = U.dp(c, 400);
        swipeDist = U.dp(c, 56);
    }

    // ---- pages -------------------------------------------------------------------------

    void setPages(List<? extends View> pages) {
        removeAllViews();
        for (View v : pages) addView(v);
        current = Math.max(0, Math.min(current, pages.size() - 1));
        scroller.abortAnimation();
        scrollTo(current * getWidth(), 0);
        requestLayout();
    }

    int getPageCount() { return getChildCount(); }

    View getPage(int i) { return getChildAt(i); }

    int getCurrentPage() { return current; }

    void snapToPage(int p) {
        p = Math.max(0, Math.min(p, getChildCount() - 1));
        current = p;
        int dx = p * getWidth() - getScrollX();
        scroller.startScroll(getScrollX(), 0, dx, 0, 300);
        postInvalidateOnAnimation();
    }

    void jumpToPage(int p) {
        current = Math.max(0, Math.min(p, getChildCount() - 1));
        scroller.abortAnimation();
        scrollTo(current * getWidth(), 0);
    }

    // ---- layout ------------------------------------------------------------------------

    /** Lays out pages that were just set now, not in the next frame, for a caller about to read their cells. */
    void layoutPages() {
        measure(MeasureSpec.makeMeasureSpec(getWidth(), MeasureSpec.EXACTLY),
                MeasureSpec.makeMeasureSpec(getHeight(), MeasureSpec.EXACTLY));
        layout(getLeft(), getTop(), getRight(), getBottom());
    }

    @Override
    protected void onMeasure(int wSpec, int hSpec) {
        int w = MeasureSpec.getSize(wSpec), h = MeasureSpec.getSize(hSpec);
        setMeasuredDimension(w, h);
        for (int i = 0; i < getChildCount(); i++) {
            getChildAt(i).measure(MeasureSpec.makeMeasureSpec(w, MeasureSpec.EXACTLY),
                    MeasureSpec.makeMeasureSpec(h, MeasureSpec.EXACTLY));
        }
    }

    @Override
    protected void onLayout(boolean changed, int l, int t, int r, int b) {
        int w = r - l, h = b - t;
        for (int i = 0; i < getChildCount(); i++) getChildAt(i).layout(i * w, 0, (i + 1) * w, h);
    }

    @Override
    protected void onSizeChanged(int w, int h, int ow, int oh) {
        scrollTo(current * w, 0);
    }

    @Override
    protected void onScrollChanged(int l, int t, int ol, int ot) {
        super.onScrollChanged(l, t, ol, ot);
        if (listener != null && getWidth() > 0) listener.onScroll(l / (float) getWidth());
    }

    @Override
    public void computeScroll() {
        if (scroller.computeScrollOffset()) {
            scrollTo(scroller.getCurrX(), 0);
            postInvalidateOnAnimation();
        }
    }

    // ---- touch -------------------------------------------------------------------------

    private boolean hitsChild(float x, float y) {
        if (current >= getChildCount()) return false;
        ViewGroup page = (ViewGroup) getChildAt(current);
        float px = x + getScrollX() - page.getLeft(), py = y - page.getTop();
        for (int i = 0; i < page.getChildCount(); i++) {
            View c = page.getChildAt(i);
            if (px >= c.getLeft() && px < c.getRight() && py >= c.getTop() && py < c.getBottom()) return true;
        }
        return false;
    }

    private void track(MotionEvent e) {
        if (vt == null) vt = VelocityTracker.obtain();
        vt.addMovement(e);
    }

    private void releaseTracker() {
        if (vt != null) {
            vt.recycle();
            vt = null;
        }
    }

    private void begin(MotionEvent e) {
        downX = e.getX();
        downY = e.getY();
        lastX = downX;
        state = REST;
        releaseTracker();
        track(e);
        removeCallbacks(longPress);
        postDelayed(longPress, ViewConfiguration.getLongPressTimeout());
    }

    private void detectGesture(MotionEvent e) {
        if (state != REST) return;
        float dx = e.getX() - downX, dy = e.getY() - downY;
        if (Math.abs(dx) > slop && Math.abs(dx) > Math.abs(dy)) {
            state = SCROLL;
            lastX = e.getX();
            removeCallbacks(longPress);
            getParent().requestDisallowInterceptTouchEvent(true);
        } else if (Math.abs(dy) > slop && Math.abs(dy) > Math.abs(dx)) {
            state = SWIPE;
            removeCallbacks(longPress);
        }
    }

    @Override
    public boolean onInterceptTouchEvent(MotionEvent e) {
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                begin(e);
                if (!scroller.isFinished()) {
                    scroller.abortAnimation();
                    state = SCROLL;
                }
                return state == SCROLL;
            case MotionEvent.ACTION_MOVE:
                track(e);
                detectGesture(e);
                return state != REST;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                removeCallbacks(longPress);
                if (state == REST) releaseTracker();
                return false;
        }
        return false;
    }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        track(e);
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                if (state == REST) begin(e); // nobody below us took the touch
                return true;
            case MotionEvent.ACTION_MOVE:
                detectGesture(e);
                if (state == SCROLL) {
                    float dx = lastX - e.getX();
                    lastX = e.getX();
                    int max = (getChildCount() - 1) * getWidth();
                    scrollTo(Math.max(0, Math.min(max, Math.round(getScrollX() + dx))), 0);
                }
                return true;
            case MotionEvent.ACTION_UP:
                removeCallbacks(longPress);
                if (state == SCROLL) {
                    vt.computeCurrentVelocity(1000);
                    float vx = vt.getXVelocity();
                    float pos = getScrollX() / (float) Math.max(1, getWidth());
                    int target;
                    if (Math.abs(vx) > flingVelocity) {
                        target = vx < 0 ? (int) Math.floor(pos) + 1 : (int) Math.ceil(pos) - 1;
                    } else {
                        target = Math.round(pos);
                    }
                    snapToPage(target);
                } else if (state == SWIPE && listener != null) {
                    float dy = e.getY() - downY;
                    if (dy < -swipeDist) listener.onSwipeUp();
                    else if (dy > swipeDist) listener.onSwipeDown();
                }
                state = REST;
                releaseTracker();
                return true;
            case MotionEvent.ACTION_CANCEL:
                removeCallbacks(longPress);
                if (state == SCROLL) snapToPage(Math.round(getScrollX() / (float) Math.max(1, getWidth())));
                state = REST;
                releaseTracker();
                return true;
        }
        return true;
    }
}
