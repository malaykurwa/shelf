package dev.malay.shelf;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** The widget picker's model: installed widgets grouped by app, filtered by a query. Pure Java, no Android. */
final class WidgetCatalog {
    private WidgetCatalog() {}

    /** One widget an app offers, with the size it is added at and the sizes it can be added at. */
    static final class Entry<H> {
        final String pkg, appLabel, label, description;
        final WidgetSpans.Span size;
        /** Smallest first; holds {@link #size}. One entry for a widget that cannot be resized. */
        final List<WidgetSpans.Span> sizes;
        final boolean resizable;
        /** Back to the provider, for the preview and for adding it. */
        final H handle;

        Entry(String pkg, String appLabel, String label, String description,
              WidgetSpans.Span size, List<WidgetSpans.Span> sizes, boolean resizable, H handle) {
            this.pkg = pkg;
            this.appLabel = appLabel;
            this.label = label;
            this.description = description == null ? "" : description;
            this.size = size;
            this.sizes = sizes;
            this.resizable = resizable;
            this.handle = handle;
        }
    }

    static final class Group<H> {
        final String pkg, appLabel;
        final List<Entry<H>> entries;

        Group(String pkg, String appLabel, List<Entry<H>> entries) {
            this.pkg = pkg;
            this.appLabel = appLabel;
            this.entries = entries;
        }

        /** "1 widget", "3 widgets". */
        String count() { return entries.size() + (entries.size() == 1 ? " widget" : " widgets"); }
    }

    /**
     * One group per app, A-Z by app name; inside, the smallest widgets first. A query keeps every
     * widget of an app whose name matches, and otherwise only the widgets whose name or description
     * matches. Apps left with no widget are dropped.
     */
    static <H> List<Group<H>> group(List<Entry<H>> all, String query) {
        String q = query == null ? "" : query.trim();
        Map<String, List<Entry<H>>> byPkg = new LinkedHashMap<>();
        for (Entry<H> e : all) byPkg.computeIfAbsent(e.pkg, k -> new ArrayList<>()).add(e);
        ArrayList<Group<H>> out = new ArrayList<>();
        for (List<Entry<H>> entries : byPkg.values()) {
            String appLabel = entries.get(0).appLabel;
            boolean appHit = q.isEmpty() || Match.score(q, appLabel) > 0;
            ArrayList<Entry<H>> kept = new ArrayList<>();
            for (Entry<H> e : entries) if (appHit || matches(q, e)) kept.add(e);
            if (kept.isEmpty()) continue;
            kept.sort(Comparator.<Entry<H>>comparingInt(e -> e.size.area())
                    .thenComparing(e -> e.label, String.CASE_INSENSITIVE_ORDER));
            out.add(new Group<>(entries.get(0).pkg, appLabel, kept));
        }
        out.sort(Comparator.<Group<H>, String>comparing(g -> g.appLabel, String.CASE_INSENSITIVE_ORDER)
                .thenComparing(g -> g.pkg));
        return out;
    }

    /**
     * The label matches like any search title. A description is long prose, where the query's
     * letters in order are almost always found, so it needs a real substring hit.
     */
    private static boolean matches(String q, Entry<?> e) {
        return Match.score(q, e.label) > 0 || Match.score(q, e.description) > Match.FUZZY;
    }
}
