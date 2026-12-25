package dev.malay.shelf;

import android.annotation.SuppressLint;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.drawable.GradientDrawable;
import android.view.MotionEvent;
import android.view.View;
import android.widget.FrameLayout;

import java.util.EnumMap;
import java.util.function.Consumer;
import java.util.function.Predicate;

/**
 * Resizing a placed widget: a frame around it with a handle on each edge. Dragging a handle moves
 * that edge in whole cells, within the widget's limits and the grid; the frame turns red over
 * taken cells and springs back when let go there. A tap anywhere else, or Back, keeps the size.
 */
@SuppressLint("ViewConstructor") // built in code by LauncherActivity, never inflated
final class WidgetResizeFrame extends FrameLayout {
    private final LauncherActivity host;
    private final Paint stroke = new Paint(Paint.ANTI_ALIAS_FLAG), fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final EnumMap<WidgetSpans.Edge, View> handles = new EnumMap<>(WidgetSpans.Edge.class);
    private final RectF box = new RectF();

    private CellLayout page;
    private WidgetSpans.Range range;
    private Predicate<WidgetSpans.Area> free;
    private Consumer<WidgetSpans.Area> commit;
    /** The size the widget keeps when the frame closes; {@code shown} while a handle is dragged. */
    private WidgetSpans.Area kept, shown;
    private boolean blocked;

    WidgetResizeFrame(LauncherActivity host) {
        super(host);
        this.host = host;
        setWillNotDraw(false);
        setVisibility(GONE);
        setOnClickListener(v -> finish()); // a tap off the handles
        stroke.setStyle(Paint.Style.STROKE);
        stroke.setStrokeWidth(U.dp(host, 2));
        int size = U.dp(host, 44);
        for (WidgetSpans.Edge e : WidgetSpans.Edge.values()) {
            View h = new View(host);
            GradientDrawable dot = new GradientDrawable();
            dot.setShape(GradientDrawable.OVAL);
            dot.setColor(Th.accent(host));
            dot.setStroke(U.dp(host, 2), 0xFFFFFFFF);
            int inset = (size - U.dp(host, 18)) / 2;
            h.setBackground(new android.graphics.drawable.InsetDrawable(dot, inset));
            h.setContentDescription("Resize " + e.name().toLowerCase(java.util.Locale.ROOT) + " edge");
            h.setOnTouchListener(new HandleDrag(e));
            addView(h, new LayoutParams(size, size));
            handles.put(e, h);
        }
    }

    boolean isOpen() { return getVisibility() == VISIBLE; }

    /**
     * Shows the frame around {@code at} on {@code page}. {@code free} says whether an area is
     * free for the widget; {@code commit} gets the final area when the frame closes.
     */
    void open(CellLayout page, WidgetSpans.Area at, WidgetSpans.Range range,
              Predicate<WidgetSpans.Area> free, Consumer<WidgetSpans.Area> commit) {
        this.page = page;
        this.range = range;
        this.free = free;
        this.commit = commit;
        kept = shown = at;
        blocked = false;
        setVisibility(VISIBLE);
        post(this::place);
    }

    /** Keeps the current size and closes. */
    void finish() {
        if (!isOpen()) return;
        setVisibility(GONE);
        Consumer<WidgetSpans.Area> c = commit;
        commit = null;
        page = null;
        if (c != null) c.accept(kept);
    }

    /** Puts the frame and handles over {@code shown}. */
    private void place() {
        if (page == null) return;
        Rect r = page.cellRect(shown.x, shown.y, shown.span.x, shown.span.y);
        int[] pl = new int[2], me = new int[2];
        page.getLocationOnScreen(pl);
        getLocationOnScreen(me);
        r.offset(pl[0] - me[0], pl[1] - me[1]);
        float in = U.dp(host, 4);
        box.set(r.left + in, r.top + in, r.right - in, r.bottom - in);
        for (WidgetSpans.Edge e : WidgetSpans.Edge.values()) {
            View h = handles.get(e);
            float cx = e == WidgetSpans.Edge.LEFT ? box.left : e == WidgetSpans.Edge.RIGHT ? box.right : box.centerX();
            float cy = e == WidgetSpans.Edge.TOP ? box.top : e == WidgetSpans.Edge.BOTTOM ? box.bottom : box.centerY();
            h.setTranslationX(cx - h.getLayoutParams().width / 2f);
            h.setTranslationY(cy - h.getLayoutParams().height / 2f);
        }
        invalidate();
    }

    @Override
    protected void onDraw(Canvas c) {
        int color = blocked ? Th.danger() : Th.accent(host);
        fill.setColor(Th.withAlpha(color, blocked ? 60 : 36));
        stroke.setColor(color);
        float r = U.dp(host, 14);
        c.drawRoundRect(box, r, r, fill);
        c.drawRoundRect(box, r, r, stroke);
    }

    /** Dragging one handle: the edge snaps to whole cells as the finger passes half a cell. */
    private final class HandleDrag implements OnTouchListener {
        private final WidgetSpans.Edge edge;
        private float downX, downY;

        HandleDrag(WidgetSpans.Edge edge) { this.edge = edge; }

        @SuppressLint("ClickableViewAccessibility") // a drag, not a click; the frame's own tap commits
        @Override
        public boolean onTouch(View v, MotionEvent e) {
            if (page == null) return true; // Home or Back closed the frame under the finger
            switch (e.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    downX = e.getRawX();
                    downY = e.getRawY();
                    return true;
                case MotionEvent.ACTION_MOVE: {
                    Rect cell = page.cellRect(0, 0, 1, 1);
                    boolean horizontal = edge == WidgetSpans.Edge.LEFT || edge == WidgetSpans.Edge.RIGHT;
                    float d = horizontal ? e.getRawX() - downX : e.getRawY() - downY;
                    int cells = Math.round(d / Math.max(1, horizontal ? cell.width() : cell.height()));
                    WidgetSpans.Area next = WidgetSpans.resize(kept, edge, cells, range, page.cols, page.rows);
                    blocked = !free.test(next);
                    if (!next.equals(shown)) performHapticFeedback(android.view.HapticFeedbackConstants.CLOCK_TICK);
                    shown = next;
                    place();
                    return true;
                }
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL:
                    if (!blocked) kept = shown;
                    blocked = false;
                    shown = kept;
                    place();
                    return true;
            }
            return false;
        }
    }
}
