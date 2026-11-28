package dev.malay.shelf;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.ArrayList;
import java.util.List;

/** Widget sizes in cells: dp to cells, the resize range, and the size chips a picker card offers. */
public class WidgetSpansTest {
    private static WidgetSpans.Span s(int x, int y) { return new WidgetSpans.Span(x, y); }

    private static List<String> names(List<WidgetSpans.Span> spans) {
        List<String> out = new ArrayList<>();
        for (WidgetSpans.Span sp : spans) out.add(sp.x + "x" + sp.y);
        return out;
    }

    @Test
    public void cellsRoundUpButForgiveASliver() {
        assertEquals(1, WidgetSpans.cells(40, 80));
        assertEquals(1, WidgetSpans.cells(80, 80));
        assertEquals(1, WidgetSpans.cells(85, 80)); // 1.06 cells: not worth a second one
        assertEquals(2, WidgetSpans.cells(100, 80));
        assertEquals(2, WidgetSpans.cells(161, 80));
        assertEquals(3, WidgetSpans.cells(170, 80));
        assertEquals(1, WidgetSpans.cells(0, 80)); // an unset size still takes a cell
        assertEquals(1, WidgetSpans.cells(120, 0));
    }

    @Test
    public void rangeClampsToTheGridAndHoldsTheDefault() {
        WidgetSpans.Range r = WidgetSpans.range(s(3, 2), s(2, 1), s(9, 9), 5, 6);
        assertEquals(s(2, 1), r.min);
        assertEquals(s(5, 6), r.max);
        // a provider whose minimum is above its default still gets the default
        WidgetSpans.Range up = WidgetSpans.range(s(2, 2), s(3, 3), s(4, 4), 5, 6);
        assertEquals(s(2, 2), up.min);
        // and a maximum below it
        WidgetSpans.Range down = WidgetSpans.range(s(4, 2), s(1, 1), s(2, 1), 5, 6);
        assertEquals(s(4, 2), down.max);
        assertTrue(down.contains(3, 2));
        assertFalse(down.contains(5, 2));
        assertEquals(s(4, 1), down.clamp(9, 0));
    }

    @Test
    public void aFixedSizeWidgetOffersOneChip() {
        WidgetSpans.Range r = WidgetSpans.range(s(3, 3), s(3, 3), s(3, 3), 5, 6);
        assertEquals(List.of("3x3"), names(WidgetSpans.choices(r, s(3, 3))));
    }

    @Test
    public void aResizableWidgetOffersAtMostFourStepsIncludingTheDefault() {
        WidgetSpans.Range r = WidgetSpans.range(s(3, 2), s(1, 1), s(5, 6), 5, 6);
        List<WidgetSpans.Span> c = WidgetSpans.choices(r, s(3, 2));
        assertEquals(List.of("1x1", "3x2", "4x4", "5x6"), names(c));
        assertTrue(c.size() <= WidgetSpans.MAX_CHOICES);
    }

    @Test
    public void aWideBarStepsAlongItsWidth() {
        WidgetSpans.Range r = WidgetSpans.range(s(4, 1), s(2, 1), s(5, 1), 5, 6);
        assertEquals(List.of("2x1", "3x1", "4x1", "5x1"), names(WidgetSpans.choices(r, s(4, 1))));
    }

    @Test
    public void aSmallRangeOffersWhatThereIs() {
        WidgetSpans.Range r = WidgetSpans.range(s(2, 2), s(2, 2), s(3, 2), 5, 6);
        assertEquals(List.of("2x2", "3x2"), names(WidgetSpans.choices(r, s(2, 2))));
    }

    private static WidgetSpans.Area a(int x, int y, int w, int h) { return new WidgetSpans.Area(x, y, s(w, h)); }

    @Test
    public void dragTheRightOrBottomEdgeGrowsAndShrinksInWholeCells() {
        WidgetSpans.Range r = WidgetSpans.range(s(2, 2), s(1, 1), s(5, 6), 5, 6);
        assertEquals(a(1, 1, 4, 2), WidgetSpans.resize(a(1, 1, 2, 2), WidgetSpans.Edge.RIGHT, 2, r, 5, 6));
        assertEquals(a(1, 1, 2, 1), WidgetSpans.resize(a(1, 1, 2, 2), WidgetSpans.Edge.BOTTOM, -1, r, 5, 6));
    }

    @Test
    public void dragTheLeftOrTopEdgeKeepsTheOppositeEdge() {
        WidgetSpans.Range r = WidgetSpans.range(s(2, 2), s(1, 1), s(5, 6), 5, 6);
        assertEquals(a(0, 1, 3, 2), WidgetSpans.resize(a(1, 1, 2, 2), WidgetSpans.Edge.LEFT, -1, r, 5, 6));
        assertEquals(a(1, 2, 2, 1), WidgetSpans.resize(a(1, 1, 2, 2), WidgetSpans.Edge.TOP, 1, r, 5, 6));
    }

    @Test
    public void resizingStopsAtTheWidgetsLimitsAndTheGrid() {
        WidgetSpans.Range r = WidgetSpans.range(s(2, 2), s(2, 1), s(4, 3), 5, 6);
        assertEquals("never below the minimum", a(1, 1, 2, 2), WidgetSpans.resize(a(1, 1, 2, 2), WidgetSpans.Edge.RIGHT, -3, r, 5, 6));
        assertEquals("never above the maximum", a(1, 1, 4, 2), WidgetSpans.resize(a(1, 1, 2, 2), WidgetSpans.Edge.RIGHT, 9, r, 5, 6));
        assertEquals("never past the left edge of the grid", a(0, 1, 3, 2), WidgetSpans.resize(a(1, 1, 2, 2), WidgetSpans.Edge.LEFT, -5, r, 5, 6));
        assertEquals("never past the bottom of the grid", a(1, 4, 2, 2), WidgetSpans.resize(a(1, 4, 2, 2), WidgetSpans.Edge.BOTTOM, 3, r, 5, 6));
        WidgetSpans.Range fixed = WidgetSpans.range(s(3, 3), s(3, 3), s(3, 3), 5, 6);
        assertEquals("a fixed widget does not change", a(0, 0, 3, 3), WidgetSpans.resize(a(0, 0, 3, 3), WidgetSpans.Edge.TOP, -1, fixed, 5, 6));
    }

    @Test
    public void spanReadsWidthTimesHeight() {
        assertEquals("2 × 3", s(2, 3).toString());
        assertEquals(s(2, 3), s(2, 3));
    }
}
