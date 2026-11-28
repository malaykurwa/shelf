package dev.malay.shelf;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.ArrayList;
import java.util.List;

/** The widget picker's model: grouping by app, order, and what a search keeps. */
public class WidgetCatalogTest {
    private static WidgetCatalog.Entry<String> e(String pkg, String app, String label, String desc, int x, int y) {
        WidgetSpans.Span size = new WidgetSpans.Span(x, y);
        return new WidgetCatalog.Entry<>(pkg, app, label, desc, size, List.of(size), true, pkg + "/" + label);
    }

    private static final List<WidgetCatalog.Entry<String>> ALL = List.of(
            e("com.clock", "Clock", "Digital clock", "Time and next alarm", 2, 1),
            e("com.maps", "maps", "Traffic", "Live traffic near you", 4, 2),
            e("com.clock", "Clock", "World clock", "", 3, 2),
            e("com.clock", "Clock", "Analog clock", null, 2, 2),
            e("com.clock", "Clock", "Stopwatch", "", 2, 1),
            e("com.agenda", "Agenda", "Month", "The month at a glance", 4, 4));

    private static List<String> apps(List<WidgetCatalog.Group<String>> groups) {
        List<String> out = new ArrayList<>();
        for (WidgetCatalog.Group<String> g : groups) out.add(g.appLabel);
        return out;
    }

    private static List<String> labels(WidgetCatalog.Group<String> g) {
        List<String> out = new ArrayList<>();
        for (WidgetCatalog.Entry<String> x : g.entries) out.add(x.label);
        return out;
    }

    @Test
    public void groupsOnePerAppSortedByAppNameIgnoringCase() {
        List<WidgetCatalog.Group<String>> g = WidgetCatalog.group(ALL, "");
        assertEquals(List.of("Agenda", "Clock", "maps"), apps(g));
        assertEquals("com.clock", g.get(1).pkg);
        assertEquals("4 widgets", g.get(1).count());
        assertEquals("1 widget", g.get(0).count());
    }

    @Test
    public void entriesRunSmallestFirstThenByName() {
        WidgetCatalog.Group<String> clock = WidgetCatalog.group(ALL, null).get(1);
        assertEquals(List.of("Digital clock", "Stopwatch", "Analog clock", "World clock"), labels(clock));
        assertEquals("com.clock/World clock", clock.entries.get(3).handle);
    }

    @Test
    public void sizeReadsWidthTimesHeight() {
        assertEquals("3 \u00D7 2", ALL.get(2).size.toString());
        assertEquals("", ALL.get(3).description); // a missing description reads as empty
    }

    @Test
    public void anAppNameMatchKeepsAllOfItsWidgets() {
        List<WidgetCatalog.Group<String>> g = WidgetCatalog.group(ALL, "clo");
        assertEquals(List.of("Clock"), apps(g));
        assertEquals(4, g.get(0).entries.size()); // Stopwatch too, though its name has no "clo"
    }

    @Test
    public void otherwiseOnlyMatchingWidgetsStayAndEmptyAppsGo() {
        List<WidgetCatalog.Group<String>> g = WidgetCatalog.group(ALL, "stopw");
        assertEquals(List.of("Clock"), apps(g));
        assertEquals(List.of("Stopwatch"), labels(g.get(0)));
    }

    @Test
    public void aDescriptionMatchesBySubstringNotByScatteredLetters() {
        List<WidgetCatalog.Group<String>> g = WidgetCatalog.group(ALL, "glance");
        assertEquals(List.of("Agenda"), apps(g));
        // "lve" is in order inside "Live traffic near you" but not a word of it
        assertTrue(WidgetCatalog.group(ALL, "lve").isEmpty());
        assertEquals(List.of("maps"), apps(WidgetCatalog.group(ALL, "live")));
    }

    @Test
    public void noMatchLeavesNothing() {
        assertTrue(WidgetCatalog.group(ALL, "zzz").isEmpty());
    }
}
