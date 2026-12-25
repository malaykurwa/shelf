package dev.malay.shelf;

import java.text.Normalizer;
import java.util.Locale;
import java.util.regex.Pattern;

/** How well a search query matches a title (and its keywords). Pure Java, no Android. */
final class Match {
    private Match() {}

    static final int EXACT = 100, PREFIX = 80, WORD_START = 60, SUBSTRING = 40, FUZZY = 20, TYPO = 15;
    /** A keyword hit ranks just below the same kind of hit on the title. */
    static final int KEYWORD_PENALTY = 10;

    // compiled once: these run for every title and keyword on every keystroke
    private static final Pattern MARKS = Pattern.compile("\\p{M}"), WORD_BREAK = Pattern.compile("[^\\p{L}\\p{N}]+");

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
        if (!ascii(s)) s = MARKS.matcher(Normalizer.normalize(s, Normalizer.Form.NFD)).replaceAll("");
        return s.toLowerCase(Locale.ROOT).trim();
    }

    /** Plain ASCII has no accents to strip. */
    private static boolean ascii(String s) {
        for (int i = 0; i < s.length(); i++) if (s.charAt(i) >= 0x80) return false;
        return true;
    }

    private static int tier(String q, String t) {
        if (t.isEmpty()) return 0;
        if (t.equals(q)) return EXACT;
        if (t.startsWith(q)) return PREFIX;
        int at = t.indexOf(q);
        if (at < 0) return inOrder(q, t) ? FUZZY : typo(q, t) ? TYPO : 0;
        for (; at > 0; at = t.indexOf(q, at + 1)) {
            if (!Character.isLetterOrDigit(t.charAt(at - 1))) return WORD_START;
        }
        return SUBSTRING;
    }

    /**
     * One slip in a query of four or more letters: a letter missing, extra, wrong or swapped
     * ("stetings" for Settings). Checked against the whole title and each of its words, and against
     * the start of each, so a half-typed word with a slip still finds it.
     */
    private static boolean typo(String q, String t) {
        if (q.length() < 4) return false;
        for (String w : WORD_BREAK.split(t)) {
            if (w.isEmpty()) continue;
            for (int len = q.length() - 1; len <= q.length() + 1; len++) {
                if (len > 0 && len <= w.length() && oneEdit(q, w.substring(0, len))) return true;
            }
        }
        return oneEdit(q, t);
    }

    /** True when a and b differ by one insertion, deletion, substitution or swap of neighbours. */
    static boolean oneEdit(String a, String b) {
        if (a.equals(b)) return false;
        int la = a.length(), lb = b.length();
        if (Math.abs(la - lb) > 1) return false;
        int i = 0;
        while (i < la && i < lb && a.charAt(i) == b.charAt(i)) i++;
        if (la == lb) {
            if (a.substring(i + 1).equals(b.substring(i + 1))) return true; // one wrong letter
            return i + 1 < la && a.charAt(i) == b.charAt(i + 1) && a.charAt(i + 1) == b.charAt(i)
                    && a.substring(i + 2).equals(b.substring(i + 2)); // two neighbours swapped
        }
        return la < lb ? a.substring(i).equals(b.substring(i + 1)) : a.substring(i + 1).equals(b.substring(i));
    }

    private static boolean inOrder(String q, String t) {
        int j = 0;
        for (int i = 0; i < t.length() && j < q.length(); i++) if (t.charAt(i) == q.charAt(j)) j++;
        return j == q.length();
    }
}
