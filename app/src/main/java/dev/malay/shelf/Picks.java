package dev.malay.shelf;

import java.util.ArrayList;
import java.util.List;

/**
 * Search that learns: what you opened after typing something comes first the next time you type that
 * (or the start of it). Kept as lines of "query TAB key TAB count", newest first, at most {@link #MAX}.
 * Pure Java; the caller stores the text.
 */
final class Picks {
    private Picks() {}

    static final int MAX = 60;
    /** Added to a result's score. Big enough to lift a prefix hit over an exact one, not a non-match. */
    static final int BOOST = 30, PER_PICK = 3, MAX_PICKS = 5;

    /** The saved text after {@code key} was opened for {@code query}. */
    static String record(String saved, String query, String key) {
        String q = Match.norm(query);
        if (q.isEmpty() || key == null || key.contains("\t") || key.contains("\n")) return saved;
        List<String[]> rows = parse(saved);
        int count = 1;
        for (int i = 0; i < rows.size(); i++) {
            String[] r = rows.get(i);
            if (r[0].equals(q) && r[1].equals(key)) {
                count = Math.min(MAX_PICKS, Integer.parseInt(r[2]) + 1);
                rows.remove(i);
                break;
            }
        }
        rows.add(0, new String[]{q, key, Integer.toString(count)});
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < rows.size() && i < MAX; i++) {
            if (i > 0) sb.append('\n');
            sb.append(rows.get(i)[0]).append('\t').append(rows.get(i)[1]).append('\t').append(rows.get(i)[2]);
        }
        return sb.toString();
    }

    /** How much to add to {@code key}'s score for what is typed now: 0 when it was never picked for it. */
    static int boost(String saved, String typed, String key) {
        String t = Match.norm(typed);
        if (t.isEmpty()) return 0;
        int best = 0;
        for (String[] r : parse(saved)) {
            if (r[1].equals(key) && r[0].startsWith(t)) best = Math.max(best, BOOST + PER_PICK * (Integer.parseInt(r[2]) - 1));
        }
        return best;
    }

    private static List<String[]> parse(String saved) {
        ArrayList<String[]> out = new ArrayList<>();
        if (saved == null || saved.isEmpty()) return out;
        for (String line : saved.split("\n")) {
            String[] r = line.split("\t");
            if (r.length != 3) continue;
            try {
                Integer.parseInt(r[2]);
            } catch (NumberFormatException e) {
                continue;
            }
            out.add(r);
        }
        return out;
    }
}
