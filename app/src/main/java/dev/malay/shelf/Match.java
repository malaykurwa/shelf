package dev.malay.shelf;

import java.text.Normalizer;
import java.util.Locale;

/** How well a search query matches a title (and its keywords). Pure Java, no Android. */
final class Match {
    private Match() {}

    static final int EXACT = 100, PREFIX = 80, WORD_START = 60, SUBSTRING = 40, FUZZY = 20;
    /** A keyword hit ranks just below the same kind of hit on the title. */
    static final int KEYWORD_PENALTY = 10;

    /**
     * 0 means no match. Exact beats prefix, then the start of a later word, then a substring, then
     * the query's letters in order ("gml" finds Gmail). Ignores case and accents. An empty query
     * matches everything at the lowest score, so a scope with no query lists all of its items.
     */
    static int score(String query, String title, String... keywords) {
        String q = norm(query);
        if (q.isEmpty()) return 1;
        int best = tier(q, norm(title));
        for (String k : keywords) best = Math.max(best, tier(q, norm(k)) - KEYWORD_PENALTY);
        return Math.max(best, 0);
    }

    static String norm(String s) {
        if (s == null) return "";
        return Normalizer.normalize(s, Normalizer.Form.NFD).replaceAll("\\p{M}", "")
                .toLowerCase(Locale.ROOT).trim();
    }

    private static int tier(String q, String t) {
        if (t.isEmpty()) return 0;
        if (t.equals(q)) return EXACT;
        if (t.startsWith(q)) return PREFIX;
        int at = t.indexOf(q);
        if (at < 0) return inOrder(q, t) ? FUZZY : 0;
        for (; at > 0; at = t.indexOf(q, at + 1)) {
            if (!Character.isLetterOrDigit(t.charAt(at - 1))) return WORD_START;
        }
        return SUBSTRING;
    }

    private static boolean inOrder(String q, String t) {
        int j = 0;
        for (int i = 0; i < t.length() && j < q.length(); i++) if (t.charAt(i) == q.charAt(j)) j++;
        return j == q.length();
    }
}
