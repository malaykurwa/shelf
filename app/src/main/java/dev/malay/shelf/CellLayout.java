package dev.malay.shelf;

import android.content.Context;
import android.view.View;
import android.view.ViewGroup;

/** A fixed grid; every child sits in exactly one cell given by its LayoutParams. */
final class CellLayout extends ViewGroup {
    static final class LP extends ViewGroup.LayoutParams {
        final int cx, cy, spanX, spanY;

        LP(int cx, int cy) {
            this(cx, cy, 1, 1);
        }

        LP(int cx, int cy, int spanX, int spanY) {
            super(WRAP_CONTENT, WRAP_CONTENT);
            this.cx = cx;
            this.cy = cy;
            this.spanX = spanX;
            this.spanY = spanY;
        }
    }

    int cols, rows;
    /** If > 0 the height is rows * fixedCellHeight regardless of the measure spec. */
    int fixedCellHeight;
    private int cellW, cellH;

    CellLayout(Context c, int cols, int rows) {
        super(c);
        this.cols = cols;
        this.rows = rows;
        setClipChildren(false);
    }

    @Override protected boolean checkLayoutParams(LayoutParams p) { return p instanceof LP; }

    @Override protected LayoutParams generateDefaultLayoutParams() { return new LP(0, 0); }

    @Override
    protected void onMeasure(int wSpec, int hSpec) {
        int w = MeasureSpec.getSize(wSpec);
        int h = fixedCellHeight > 0
                ? fixedCellHeight * rows + getPaddingTop() + getPaddingBottom()
                : MeasureSpec.getSize(hSpec);
        cellW = Math.max(0, (w - getPaddingLeft() - getPaddingRight()) / cols);
        cellH = Math.max(0, (h - getPaddingTop() - getPaddingBottom()) / rows);
        for (int i = 0; i < getChildCount(); i++) {
            LP lp = (LP) getChildAt(i).getLayoutParams();
            getChildAt(i).measure(MeasureSpec.makeMeasureSpec(cellW * lp.spanX, MeasureSpec.EXACTLY),
                    MeasureSpec.makeMeasureSpec(cellH * lp.spanY, MeasureSpec.EXACTLY));
        }
        setMeasuredDimension(w, h);
    }

    @Override
    protected void onLayout(boolean changed, int l, int t, int r, int b) {
        for (int i = 0; i < getChildCount(); i++) {
            View v = getChildAt(i);
            LP lp = (LP) v.getLayoutParams();
            int x = getPaddingLeft() + lp.cx * cellW;
            int y = getPaddingTop() + lp.cy * cellH;
            v.layout(x, y, x + cellW * lp.spanX, y + cellH * lp.spanY);
        }
    }

    /** Pixel rectangle of a block of cells, in this view's own coordinates. */
    android.graphics.Rect cellRect(int cx, int cy, int sx, int sy) {
        int x = getPaddingLeft() + cx * cellW, y = getPaddingTop() + cy * cellH;
        return new android.graphics.Rect(x, y, x + cellW * sx, y + cellH * sy);
    }

    /** True if the point is within the middle {@code frac} (0..1) of the given cell. */
    boolean inCenter(float x, float y, int cx, int cy, float frac) {
        float mx = getPaddingLeft() + (cx + 0.5f) * cellW, my = getPaddingTop() + (cy + 0.5f) * cellH;
        return Math.abs(x - mx) <= cellW * frac / 2f && Math.abs(y - my) <= cellH * frac / 2f;
    }

    /**
     * Top-left cell of an {@code sx} by {@code sy} block centred on a point in this view's own
     * coordinates, kept inside the grid.
     */
    int[] spanAt(float x, float y, int sx, int sy) {
        int cx = cellW == 0 ? 0 : Math.round((x - getPaddingLeft()) / cellW - sx / 2f);
        int cy = cellH == 0 ? 0 : Math.round((y - getPaddingTop()) / cellH - sy / 2f);
        return new int[]{Math.max(0, Math.min(cols - sx, cx)), Math.max(0, Math.min(rows - sy, cy))};
    }

    /** Cell under a point given in this view's own coordinates (clamped). */
    int[] cellAt(float x, float y) {
        int cx = cellW == 0 ? 0 : (int) ((x - getPaddingLeft()) / cellW);
        int cy = cellH == 0 ? 0 : (int) ((y - getPaddingTop()) / cellH);
        return new int[]{Math.max(0, Math.min(cols - 1, cx)), Math.max(0, Math.min(rows - 1, cy))};
    }
}
