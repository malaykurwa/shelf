package dev.malay.shelf;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;

/** Widget sizes in home-screen cells: what a provider's dp sizes come to, and which sizes to offer. Pure Java. */
final class WidgetSpans {
    private WidgetSpans() {}

    /** Most size chips a picker card shows. */
    static final int MAX_CHOICES = 4;

    /** A size in cells. */
    static final class Span {
        final int x, y;

        Span(int x, int y) {
            this.x = x;
            this.y = y;
        }

        int area() { return x * y; }

        @Override public boolean equals(Object o) {
            return o instanceof Span && ((Span) o).x == x && ((Span) o).y == y;
        }

        @Override public int hashCode() { return x * 31 + y; }

        /** "2 × 2". */
        @Override public String toString() { return x + " × " + y; }
    }

    /** The sizes a widget may take: every span from min to max, both inclusive. */
    static final class Range {
        final Span min, max;

        Range(Span min, Span max) {
            this.min = min;
            this.max = max;
        }

        boolean contains(int x, int y) { return x >= min.x && x <= max.x && y >= min.y && y <= max.y; }

        /** The nearest span inside the range. */
        Span clamp(int x, int y) {
            return new Span(Math.max(min.x, Math.min(max.x, x)), Math.max(min.y, Math.min(max.y, y)));
        }
    }

    /** Where a placed widget sits: its top-left cell and its size. */
    static final class Area {
        final int x, y;
        final Span span;

        Area(int x, int y, Span span) {
            this.x = x;
            this.y = y;
            this.span = span;
        }

        @Override public boolean equals(Object o) {
            return o instanceof Area && ((Area) o).x == x && ((Area) o).y == y && ((Area) o).span.equals(span);
        }

        @Override public int hashCode() { return (x * 31 + y) * 31 + span.hashCode(); }

        @Override public String toString() { return "(" + x + "," + y + ") " + span; }
    }

    /** The side of a widget a resize handle sits on. */
    enum Edge { LEFT, TOP, RIGHT, BOTTOM }

    /**
     * {@code a} after its {@code edge} moved {@code cells} cells (positive is right or down). The
     * opposite edge stays put; the size stays within {@code r} and the area within the grid.
     */
    static Area resize(Area a, Edge edge, int cells, Range r, int cols, int rows) {
        int x = a.x, y = a.y, w = a.span.x, h = a.span.y;
        switch (edge) {
            case RIGHT:
                w = clamp(w + cells, r.min.x, Math.min(r.max.x, cols - x));
                break;
            case BOTTOM:
                h = clamp(h + cells, r.min.y, Math.min(r.max.y, rows - y));
                break;
            case LEFT: {
                int right = x + w;
                w = clamp(w - cells, r.min.x, Math.min(r.max.x, right));
                x = right - w;
                break;
            }
            case TOP: {
                int bottom = y + h;
                h = clamp(h - cells, r.min.y, Math.min(r.max.y, bottom));
                y = bottom - h;
                break;
            }
        }
        return new Area(x, y, new Span(w, h));
    }

    private static int clamp(int v, int lo, int hi) { return Math.max(lo, Math.min(hi, v)); }

    /**
     * Cells a widget dimension of {@code dp} needs when a cell is {@code cellDp}: at least one, and
     * a sliver over a cell boundary (under a tenth of a cell) does not cost a whole cell.
     */
    static int cells(float dp, float cellDp) {
        if (dp <= 0 || cellDp <= 0) return 1;
        return Math.max(1, (int) Math.ceil(dp / cellDp - 0.1f));
    }

    /**
     * The range a widget can be resized in, inside a {@code cols} by {@code rows} grid. {@code min}
     * and {@code max} come from the provider (max is the grid when it sets none); the range always
     * holds {@code def}, the size it is added at.
     */
    static Range range(Span def, Span min, Span max, int cols, int rows) {
        int dx = Math.min(def.x, cols), dy = Math.min(def.y, rows);
        Span lo = new Span(Math.max(1, Math.min(min.x, dx)), Math.max(1, Math.min(min.y, dy)));
        Span hi = new Span(Math.min(cols, Math.max(max.x, dx)), Math.min(rows, Math.max(max.y, dy)));
        return new Range(lo, hi);
    }

    /**
     * A few sizes to offer, smallest first: the smallest, the default, the largest, then the
     * steps halfway between the default and either end, up to {@link #MAX_CHOICES}.
     */
    static List<Span> choices(Range r, Span def) {
        Span d = r.clamp(def.x, def.y);
        LinkedHashSet<Span> picks = new LinkedHashSet<>();
        picks.add(r.min);
        picks.add(d);
        picks.add(r.max);
        for (Span s : new Span[]{mid(d, r.max), mid(r.min, d)}) {
            if (picks.size() < MAX_CHOICES) picks.add(s);
        }
        ArrayList<Span> out = new ArrayList<>(picks);
        out.sort(Comparator.comparingInt(Span::area).thenComparingInt(s -> s.x));
        return out;
    }

    private static Span mid(Span a, Span b) {
        return new Span(Math.round((a.x + b.x) / 2f), Math.round((a.y + b.y) / 2f));
    }
}
