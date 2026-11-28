package dev.malay.shelf;

import android.appwidget.AppWidgetHostView;
import android.content.Context;
import android.view.MotionEvent;
import android.view.ViewConfiguration;

/**
 * A placed widget. A widget's own views (a search bar, a clock face) take every touch that lands
 * on them, so the host view's long press never fired and the widget could not be lifted. This
 * view watches each touch on its way down and performs the long click itself after the usual
 * timeout, unless the finger moved or lifted first. Lifting the widget cancels the touch, which
 * also stops the widget's own tap and View's long press, so neither runs twice.
 */
final class WidgetHostView extends AppWidgetHostView {
    private final int slop;
    private final Runnable longPress = this::performLongClick;
    private float downX, downY;

    WidgetHostView(Context c) {
        super(c);
        slop = ViewConfiguration.get(c).getScaledTouchSlop();
    }

    @Override
    public boolean dispatchTouchEvent(MotionEvent e) {
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                downX = e.getX();
                downY = e.getY();
                removeCallbacks(longPress);
                postDelayed(longPress, ViewConfiguration.getLongPressTimeout());
                break;
            case MotionEvent.ACTION_MOVE:
                if (Math.hypot(e.getX() - downX, e.getY() - downY) > slop) removeCallbacks(longPress);
                break;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
            case MotionEvent.ACTION_POINTER_DOWN:
                removeCallbacks(longPress);
                break;
        }
        return super.dispatchTouchEvent(e);
    }

    @Override
    public void cancelLongPress() {
        super.cancelLongPress();
        removeCallbacks(longPress);
    }
}
