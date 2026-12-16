package dev.malay.shelf;

import static org.junit.Assert.fail;

import android.content.ComponentName;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;

/**
 * Bounded exhaustive check of the real {@link Store}: every sequence of up to DEPTH launcher actions
 * on a tiny grid, with the layout's rules checked after each one. Each action is the same calls the
 * launcher makes (see .claude/skills/verify-shelf-layout/SKILL.md, which maps them).
 *
 * Exhaustive search cannot go deep, so it is followed by long random runs (seeded, so they repeat).
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 35)
public class LayoutExplorationTest {
    private static final int DEPTH = Integer.parseInt(
            System.getenv().getOrDefault("SHELF_DEPTH", "3"));
    private static final int WALKS = Integer.parseInt(
            System.getenv().getOrDefault("SHELF_WALKS", "5000"));
    private static final int WALK_LENGTH = 60;
    private static final AppKey A = key("a", 0), B = key("b", 0), C = key("c", 0), WORK = key("a", 1);
    private static final AppKey[] APPS = {A, B, C, WORK};
    private static final int MAX_ICONS = 4, MAX_PAGES = 2;

    private static AppKey key(String pkg, long user) {
        return new AppKey(new ComponentName("pkg." + pkg, "Main"), user);
    }

    /** A layout, the grid it sits on, and how it was reached. */
    private static final class State {
        String snap;
        int cols = 2, rows = 2;
        String path = "";
    }

    /** One launcher action. It returns what it is meant to add to or take from the home screen. */
    private interface Act { Delta run(Store s, State g); }

    private static final class Delta {
        final List<String> added = new ArrayList<>(), removed = new ArrayList<>();
        boolean failed; // the launcher shows "No room" and saves nothing
    }

    private static final class Step {
        final String name;
        final Act act;

        Step(String name, Act act) {
            this.name = name;
            this.act = act;
        }
    }

    @Test
    public void everySequenceKeepsTheLayoutRules() {
        State start = new State();
        start.snap = new Store(null).snapshot();
        HashSet<String> seen = new HashSet<>();
        seen.add(canonical(load(start), start));
        ArrayList<State> frontier = new ArrayList<>();
        frontier.add(start);
        HashMap<String, String> broken = new HashMap<>(); // rule -> shortest path to it
        long transitions = 0;
        for (int depth = 1; depth <= DEPTH; depth++) {
            ArrayList<State> next = new ArrayList<>();
            for (State from : frontier) {
                for (Step step : steps(load(from), from)) {
                    transitions++;
                    State to = apply(from, step, broken);
                    if (to != null && seen.add(canonical(load(to), to)) && depth < DEPTH) next.add(to);
                }
            }
            frontier = next;
            System.out.println("depth " + depth + ": " + seen.size() + " layouts, " + transitions + " actions tried");
        }
        for (int walk = 0; walk < WALKS; walk++) {
            Random random = new Random(walk);
            State at = start;
            for (int n = 0; n < WALK_LENGTH; n++) {
                List<Step> possible = steps(load(at), at);
                State to = apply(at, possible.get(random.nextInt(possible.size())), broken);
                if (to != null) at = to;
            }
        }
        System.out.println(WALKS + " random runs of " + WALK_LENGTH + " actions");
        if (!broken.isEmpty()) {
            StringBuilder out = new StringBuilder("layout rules broken:");
            broken.forEach((r, p) -> out.append("\n\n").append(r).append(p));
            fail(out.toString());
        }
    }

    /** Runs one action and checks the rules; null if it broke one, failed or left the bounds. */
    private static State apply(State from, Step step, Map<String, String> broken) {
        Store s = load(from);
        State to = new State();
        to.cols = from.cols;
        to.rows = from.rows;
        to.path = from.path + "\n    " + step.name;
        List<String> before = homeThings(s);
        String beforeShape = canonical(s, from);
        String rule;
        Delta d = null;
        try {
            d = step.act.run(s, to);
            rule = check(s, to, d, before, beforeShape);
        } catch (RuntimeException e) {
            rule = "no action crashes (" + e + ")";
        }
        if (rule != null) {
            String known = broken.get(rule);
            if (known == null || to.path.length() < known.length()) broken.put(rule, to.path);
            return null;
        }
        if (d.failed || s.pageCount() > MAX_PAGES) return null;
        to.snap = s.snapshot();
        return to;
    }

    private static Store load(State g) {
        Store s = new Store(null);
        if (!s.restore(g.snap)) throw new IllegalStateException("snapshot does not load: " + g.snap);
        return s;
    }

    // ---- actions ------------------------------------------------------------------------

    private static List<Step> steps(Store s, State g) {
        List<Step> out = new ArrayList<>();
        int cols = g.cols, rows = g.rows, pages = s.pageCount();
        long icons = s.items.stream().filter(i -> i.type != Item.FOLDER).count();

        if (icons < MAX_ICONS) {
            for (AppKey k : APPS) {
                out.add(new Step("Add to Home: " + k, (st, x) -> addToHome(st, st.newApp(k), x, 0)));
            }
            out.add(new Step("pin a shortcut", (st, x) -> addToHome(st, st.newShortcut("pkg.a", "compose", 0, "Compose"), x, 0)));
            out.add(new Step("add a 2x1 widget", (st, x) -> {
                Delta d = new Delta();
                Item w = st.newWidget(new ComponentName("pkg.b", "Widget"), 0, 7, 2, 1);
                if (st.placeWidget(w, 0, x.cols, x.rows)) {
                    st.normalize();
                    d.added.add(id(w));
                } else {
                    d.failed = true;
                }
                return d;
            }));
        }

        // onDrop, carrying an app out of the drawer onto a page or the dock
        if (icons < MAX_ICONS) {
            for (AppKey k : APPS) {
                for (boolean merge : new boolean[]{false, true}) {
                    String how = merge ? " (held)" : "";
                    for (int c = 0; c < cols * rows + cols; c++) {
                        boolean dock = c >= cols * rows;
                        int x = c % cols, y = dock ? 0 : c / cols;
                        out.add(new Step("carry " + k + " from the drawer to " + (dock ? "dock slot " + x : "cell " + x + "," + y) + how,
                                (st, z) -> {
                                    Item n = st.newApp(k);
                                    Delta d = drop(st, n, dock ? Item.DOCK : Item.DESKTOP, 0, x, y, merge, z);
                                    if (st.items.contains(n)) d.added.add(id(n));
                                    return d;
                                }));
                    }
                }
            }
        }

        // LauncherActivity.reorderDrawer: freeze what the drawer shows, then move one entry
        List<String> shown = drawerEntries(s);
        for (String dragged : shown) {
            for (String target : shown) {
                for (boolean after : new boolean[]{false, true}) {
                    if (dragged.equals(target)) continue;
                    out.add(new Step("drawer: drag " + dragged + (after ? " after " : " before ") + target, (st, z) -> {
                        st.drawerOrder.clear();
                        st.drawerOrder.addAll(shown);
                        st.moveDrawerKey(dragged, target, after);
                        return new Delta();
                    }));
                }
            }
        }

        for (Item it : s.items) {
            long id = it.id;
            String name = describe(s, it);
            boolean onHome = onHome(s, it);
            if (onHome && it.type == Item.WIDGET) {
                for (int p = 0; p <= pages; p++) {
                    for (int y = 0; y < rows; y++) {
                        for (int x = 0; x < cols; x++) {
                            int page = p, cx = x, cy = y;
                            out.add(new Step("drag " + name + " to page " + p + " cell " + x + "," + y, (st, z) -> {
                                Item w = st.find(id);
                                if (st.areaFree(w, page, cx, cy, w.spanX, w.spanY, z.cols, z.rows)) {
                                    st.moveTo(w, Item.DESKTOP, page, cx, cy);
                                }
                                st.normalize();
                                return new Delta();
                            }));
                        }
                    }
                }
                for (int[] span : new int[][]{{1, 1}, {2, 1}, {2, 2}}) {
                    out.add(new Step("resize " + name + " to " + span[0] + "x" + span[1], (st, z) -> {
                        Item w = st.find(id);
                        st.resizeWidget(w, w.x, w.y, span[0], span[1], z.cols, z.rows);
                        return new Delta();
                    }));
                }
            }
            if (it.type == Item.FOLDER) {
                // toggleFolderSort, then applyFolderSorts in rebind
                out.add(new Step("tap A-Z / Manual on " + name, (st, z) -> {
                    Item f = st.find(id);
                    f.sort = f.sort == 1 ? 0 : 1;
                    if (f.sort == 1) st.sortFolderBy(f, (a, b) -> a.pkg.compareTo(b.pkg));
                    return new Delta();
                }));
            }
            if (onHome && it.type != Item.WIDGET) {
                for (boolean merge : new boolean[]{false, true}) {
                    String how = merge ? " (held)" : "";
                    for (int p = 0; p <= pages; p++) {
                        for (int y = 0; y < rows; y++) {
                            for (int x = 0; x < cols; x++) {
                                int page = p, cx = x, cy = y;
                                out.add(new Step("drag " + name + " to page " + p + " cell " + x + "," + y + how,
                                        (st, z) -> drop(st, st.find(id), Item.DESKTOP, page, cx, cy, merge, z)));
                            }
                        }
                    }
                    for (int x = 0; x < cols; x++) {
                        int cx = x;
                        out.add(new Step("drag " + name + " to dock slot " + x + how,
                                (st, z) -> drop(st, st.find(id), Item.DOCK, 0, cx, 0, merge, z)));
                    }
                }
            }
            if (onHome) {
                out.add(new Step("Remove " + name, (st, z) -> {
                    Delta d = new Delta();
                    Item t = st.find(id);
                    if (t.type == Item.FOLDER) for (Item c : st.children(id)) d.removed.add(id(c));
                    else d.removed.add(id(t));
                    st.remove(t);
                    st.normalize();
                    return d;
                }));
            }
            if (it.container == Item.IN_FOLDER) {
                for (int i = 0; i < 3; i++) {
                    int to = i;
                    out.add(new Step("reorder " + name + " to position " + i, (st, z) -> {
                        st.reorderInFolder(st.find(id), to);
                        st.normalize();
                        return new Delta();
                    }));
                }
                if (!onHome) {
                    out.add(new Step("drag " + name + " out to the drawer list", (st, z) -> {
                        st.items.remove(st.find(id));
                        st.normalize();
                        return new Delta();
                    }));
                }
            }
        }

        for (int i = 0; i < APPS.length; i++) {
            AppKey k = APPS[i];
            for (int j = 0; j < APPS.length; j++) {
                AppKey onto = APPS[j];
                if (i != j && !s.drawerMembers().contains(k) && !s.drawerMembers().contains(onto)) {
                    out.add(new Step("drawer: drop " + k + " onto " + onto, (st, z) -> {
                        st.createDrawerFolder(onto, k);
                        st.normalize();
                        return new Delta();
                    }));
                }
            }
            for (Item f : s.drawerFolders()) {
                long fid = f.id;
                out.add(new Step("drawer: move " + k + " to folder " + f.title + " #" + f.x, (st, z) -> {
                    st.addOrMoveToDrawerFolder(k, st.find(fid));
                    st.normalize();
                    return new Delta();
                }));
            }
            out.add(new Step("drawer: New folder with " + k, (st, z) -> {
                st.createDrawerFolderNamed("New", Collections.singletonList(k));
                st.normalize();
                return new Delta();
            }));
            out.add(new Step("uninstall " + k.cn.getPackageName() + " in profile " + k.user, (st, z) -> {
                Delta d = new Delta();
                for (Item t : st.items) {
                    if (t.type != Item.FOLDER && onHome(st, t) && t.user == k.user && k.cn.getPackageName().equals(t.pkg)) {
                        d.removed.add(id(t));
                    }
                }
                st.removePackage(k.cn.getPackageName(), k.user);
                return d;
            }));
        }

        // AppDrawer.takeOut: "Remove from folder" on ticked apps
        for (AppKey k : s.drawerMembers()) {
            out.add(new Step("drawer: Remove " + k + " from its folder", (st, z) -> {
                st.removeFromDrawerFolders(k);
                st.normalize();
                return new Delta();
            }));
        }
        out.add(new Step("delete the work profile", (st, z) -> {
            Delta d = new Delta();
            for (Item t : st.items) if (t.type != Item.FOLDER && onHome(st, t) && t.user == 1) d.removed.add(id(t));
            st.removeUser(1);
            return d;
        }));

        if (pages < MAX_PAGES) out.add(new Step("Add page", (st, z) -> {
            st.addPage();
            return new Delta();
        }));
        for (int p = 0; p < pages; p++) {
            int page = p;
            out.add(new Step("Remove page " + p, (st, z) -> {
                st.removePage(page);
                return new Delta();
            }));
        }
        for (int[] grid : new int[][]{{1, 2}, {2, 2}, {3, 2}}) {
            out.add(new Step("change the grid to " + grid[0] + "x" + grid[1], (st, z) -> {
                z.cols = grid[0];
                z.rows = grid[1];
                st.fitToGrid(z.cols, z.rows, z.cols);
                st.normalize();
                return new Delta();
            }));
        }
        return out;
    }

    /** The drawer's folders and loose apps, in the order it shows them (AppDrawer.currentKeys). */
    private static List<String> drawerEntries(Store s) {
        List<String> all = new ArrayList<>();
        for (Item f : s.drawerFolders()) all.add(Store.keyOf(f));
        for (AppKey k : APPS) if (!s.drawerMembers().contains(k)) all.add(Store.keyOf(k));
        List<String> out = new ArrayList<>();
        for (String k : s.drawerOrder) if (all.remove(k)) out.add(k);
        out.addAll(all);
        return out;
    }

    /** LauncherActivity.addToHome, addToDock and takePins: place, then normalize only if it fit. */
    private static Delta addToHome(Store s, Item it, State g, int page) {
        Delta d = new Delta();
        if (s.place(it, Item.DESKTOP, page, 0, 0, false, g.cols, g.rows, g.cols) == Store.FAILED) {
            d.failed = true;
        } else {
            s.normalize();
            d.added.add(id(it));
        }
        return d;
    }

    /** LauncherActivity.onDrop: place, then normalize whatever the result. */
    private static Delta drop(Store s, Item it, int container, int page, int x, int y, boolean merge, State g) {
        Delta d = new Delta();
        s.place(it, container, page, x, y, merge, g.cols, g.rows, g.cols);
        s.normalize();
        return d;
    }

    // ---- rules --------------------------------------------------------------------------

    private static String check(Store s, State g, Delta d, List<String> before, String beforeShape) {
        if (d.failed) return canonical(s, g).equals(beforeShape) ? null : "an action that fails changes nothing";

        HashSet<String> cells = new HashSet<>();
        HashSet<Long> ids = new HashSet<>();
        HashSet<AppKey> inDrawer = new HashSet<>();
        for (Item i : s.items) {
            if (!ids.add(i.id) || i.id >= s.nextId) return "every item has its own id";
            switch (i.container) {
                case Item.DESKTOP:
                    if (i.x < 0 || i.y < 0 || i.x + i.spanX > g.cols || i.y + i.spanY > g.rows || i.page < 0) {
                        return "everything on a page is inside the grid";
                    }
                    for (int x = i.x; x < i.x + i.spanX; x++) {
                        for (int y = i.y; y < i.y + i.spanY; y++) {
                            if (!cells.add(i.page + ":" + x + "," + y)) return "no two things share a cell";
                        }
                    }
                    if (i.page >= s.pages) return "the page count covers every page in use";
                    break;
                case Item.DOCK:
                    if (i.x < 0 || i.x >= g.cols) return "everything in the dock has a slot";
                    if (!cells.add("dock:" + i.x)) return "no two things share a dock slot";
                    if (i.type == Item.WIDGET) return "widgets never go in the dock";
                    break;
                case Item.IN_FOLDER: {
                    Item f = s.find(i.folderId);
                    if (f == null || f.type != Item.FOLDER) return "nothing is left inside a folder that is gone";
                    if (!i.isIcon()) return "folders hold only apps and shortcuts";
                    if (f.container == Item.DRAWER && !inDrawer.add(i.key())) return "an app is in one drawer folder at most";
                    break;
                }
                case Item.DRAWER:
                    if (i.type != Item.FOLDER) return "only folders live in the drawer";
                    break;
                default:
                    return "nothing is saved without a place";
            }
            if (i.type == Item.FOLDER) {
                List<Item> ch = s.children(i.id);
                if (ch.size() < (i.container == Item.DRAWER ? 1 : 2)) return "no home folder of one, no empty folder";
                for (int n = 0; n < ch.size(); n++) if (ch.get(n).x != n) return "folder contents are numbered 0..n-1";
            }
        }
        HashSet<String> keys = new HashSet<>();
        for (String k : s.drawerOrder) {
            if (!keys.add(k)) return "the drawer order lists nothing twice";
            if (k.startsWith("f:") && s.drawerFolders().stream().noneMatch(f -> k.equals(Store.keyOf(f)))) {
                return "the drawer order names only folders that exist";
            }
        }

        List<String> expected = new ArrayList<>(before);
        expected.addAll(d.added);
        for (String gone : d.removed) expected.remove(gone);
        Collections.sort(expected);
        if (!expected.equals(homeThings(s))) return "nothing on the home screen is lost or duplicated";

        State again = new State();
        again.snap = s.snapshot();
        if (!load(again).snapshot().equals(again.snap)) return "a saved layout loads back the same";
        return null;
    }

    private static boolean onHome(Store s, Item i) {
        if (i.container == Item.DESKTOP || i.container == Item.DOCK) return true;
        if (i.container != Item.IN_FOLDER) return false;
        Item f = s.find(i.folderId);
        return f != null && f.container != Item.DRAWER;
    }

    private static String id(Item i) {
        return i.type + "|" + i.pkg + "|" + i.cls + "|" + i.shortcutId + "|" + i.user;
    }

    /** What is on the home screen, wherever it sits (folders themselves are only containers). */
    private static List<String> homeThings(Store s) {
        List<String> out = new ArrayList<>();
        for (Item i : s.items) if (i.type != Item.FOLDER && onHome(s, i)) out.add(id(i));
        Collections.sort(out);
        return out;
    }

    private static String describe(Store s, Item i) {
        String what = i.type == Item.FOLDER ? "folder " + i.title : i.type == Item.WIDGET ? "widget"
                : i.type == Item.SHORTCUT ? "shortcut" : i.key().flat();
        if (i.container == Item.IN_FOLDER) {
            return what + " (in " + (onHome(s, i) ? "a home" : "drawer") + " folder, #" + i.x + ")";
        }
        return what + (i.container == Item.DOCK ? " (dock " + i.x + ")" : " (page " + i.page + " " + i.x + "," + i.y + ")");
    }

    /** The layout without ids, so that two routes to one screen count as one state. */
    private static String canonical(Store s, State g) {
        HashMap<Long, String> folder = new HashMap<>();
        List<String> lines = new ArrayList<>();
        for (Item i : s.items) {
            if (i.type == Item.FOLDER) folder.put(i.id, "F" + i.container + "," + i.page + "," + i.x + "," + i.y + "," + i.title);
        }
        for (Item i : s.items) {
            lines.add(i.type == Item.FOLDER ? folder.get(i.id) : id(i) + " " + i.container + "," + i.page + ","
                    + i.x + "," + i.y + "," + i.spanX + "x" + i.spanY + " " + folder.get(i.folderId));
        }
        Collections.sort(lines);
        List<String> order = new ArrayList<>();
        for (String k : s.drawerOrder) {
            order.add(k.startsWith("f:") ? folder.get(Long.parseLong(k.substring(2))) : k);
        }
        return g.cols + "x" + g.rows + " p" + s.pages + " " + lines + " " + order;
    }
}
