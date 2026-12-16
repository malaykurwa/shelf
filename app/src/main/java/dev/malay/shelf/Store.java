package dev.malay.shelf;

import android.content.ComponentName;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.TreeSet;

/**
 * The home screen model + persistence + all placement rules (folder creation, nearest free
 * slot, page compaction). Deliberately free of any View code so it can be unit tested.
 */
final class Store {
    static final int FAILED = 0, PLACED = 1, NEW_FOLDER = 2;

    final ArrayList<Item> items = new ArrayList<>();
    long nextId = 1;
    /** True when nothing was stored yet (first launch). */
    boolean fresh = true;
    /** Set by place() when it returns NEW_FOLDER. */
    long lastFolderId;
    /**
     * Free order of the drawer (folders and apps in one list). Keys are "f:&lt;folder id&gt;" and
     * "a:&lt;{@link AppKey#flat}&gt;". Empty = automatic (folders first, then apps A-Z).
     */
    final ArrayList<String> drawerOrder = new ArrayList<>();
    /** Number of home pages the user has (empty pages are kept until they remove them). */
    int pages = 1;

    /** Names a folder made from two apps. The launcher plugs in app categories; tests keep the default. */
    interface Namer { String name(AppKey a, AppKey b); }

    Namer namer = new Namer() {
        @Override public String name(AppKey a, AppKey b) { return FolderNames.DEFAULT; }
    };

    private final SharedPreferences sp;

    Store(SharedPreferences sp) {
        this.sp = sp;
        String s = sp == null ? null : sp.getString("layout", null);
        if (s == null) return;
        boolean damaged = false;
        try {
            JSONObject root = new JSONObject(s);
            long next = root.optLong("next", 1);
            int pg = Math.max(1, root.optInt("pages", 1));
            JSONArray a = root.getJSONArray("items");
            ArrayList<Item> loaded = new ArrayList<>();
            for (int i = 0; i < a.length(); i++) {
                try {
                    loaded.add(Item.fromJson(a.getJSONObject(i)));
                } catch (Exception bad) {
                    U.warn(bad);
                    damaged = true; // skip just this entry, keep everything else
                }
            }
            ArrayList<String> order = new ArrayList<>();
            JSONArray dorder = root.optJSONArray("dorder");
            if (dorder != null) {
                for (int i = 0; i < dorder.length(); i++) order.add(dorder.optString(i, ""));
            }
            for (Item it : loaded) next = Math.max(next, it.id + 1);
            items.addAll(loaded);
            drawerOrder.addAll(order);
            nextId = next;
            pages = pg;
            fresh = false;
        } catch (Exception e) {
            U.warn(e);
            damaged = true;
            items.clear();
            drawerOrder.clear();
            nextId = 1;
            pages = 1;
            fresh = true;
        }
        // Never lose the original: keep a copy before the next save() overwrites it.
        if (damaged) sp.edit().putString("layout_backup", s).apply();
    }

    /** The whole layout as a string (used for saving and for undo). */
    String snapshot() {
        try {
            JSONArray a = new JSONArray();
            for (Item i : items) a.put(i.toJson());
            JSONObject root = new JSONObject();
            JSONArray dorder = new JSONArray();
            for (String k : drawerOrder) dorder.put(k);
            root.put("next", nextId).put("pages", pages).put("items", a).put("dorder", dorder);
            return root.toString();
        } catch (Exception e) {
            U.warn(e);
            return null;
        }
    }

    /** Puts the layout back to a {@link #snapshot()}. */
    boolean restore(String s) {
        if (s == null) return false;
        try {
            // parse everything first, then apply it all at once (a bad snapshot changes nothing)
            JSONObject root = new JSONObject(s);
            int pg = Math.max(1, root.optInt("pages", 1));
            ArrayList<String> order = new ArrayList<>();
            JSONArray dorder = root.optJSONArray("dorder");
            if (dorder != null) for (int i = 0; i < dorder.length(); i++) order.add(dorder.getString(i));
            JSONArray a = root.getJSONArray("items");
            ArrayList<Item> n = new ArrayList<>();
            for (int i = 0; i < a.length(); i++) n.add(Item.fromJson(a.getJSONObject(i)));
            long next = Math.max(nextId, root.getLong("next"));
            pages = pg;
            drawerOrder.clear();
            drawerOrder.addAll(order);
            items.clear();
            items.addAll(n);
            nextId = next;
            fresh = false;
            return true;
        } catch (Exception e) {
            U.warn(e);
            return false;
        }
    }

    void save() {
        if (sp == null) return;
        String s = snapshot();
        if (s != null) sp.edit().putString("layout", s).apply();
    }

    // ---- creation / lookup -------------------------------------------------------------

    /** Creates an unplaced app item (not yet in {@link #items}). */
    Item newApp(AppKey k) {
        Item i = new Item();
        i.id = nextId++;
        i.type = Item.APP;
        i.container = Item.UNPLACED;
        i.pkg = k.cn.getPackageName();
        i.cls = k.cn.getClassName();
        i.user = k.user;
        return i;
    }

    /** Give a pinned shortcut a name of the user's own; blank goes back to the app's name for it. */
    void setAlias(Item shortcut, String name) {
        String n = name == null ? "" : name.trim();
        shortcut.alias = n.isEmpty() ? null : n;
    }

    /** An unplaced pinned shortcut. */
    Item newShortcut(String pkg, String shortcutId, long user, String label) {
        Item i = new Item();
        i.id = nextId++;
        i.type = Item.SHORTCUT;
        i.container = Item.UNPLACED;
        i.pkg = pkg;
        i.shortcutId = shortcutId;
        i.user = user;
        i.title = label;
        return i;
    }

    /**
     * The shortcut ids the layout holds, by {@link AppKey#pkg}. Android keeps a shortcut alive only
     * while the launcher says it is pinned, so this is what gets pinned.
     */
    HashMap<String, TreeSet<String>> pinnedShortcuts() {
        HashMap<String, TreeSet<String>> out = new HashMap<>();
        for (Item i : items) {
            if (i.type == Item.SHORTCUT) {
                out.computeIfAbsent(AppKey.pkg(i.pkg, i.user), k -> new TreeSet<>()).add(i.shortcutId);
            }
        }
        return out;
    }

    Item newFolder(String title) {
        Item i = new Item();
        i.id = nextId++;
        i.type = Item.FOLDER;
        i.container = Item.UNPLACED;
        i.title = title;
        return i;
    }

    Item find(long id) {
        for (Item i : items) if (i.id == id) return i;
        return null;
    }

    /** Item occupying a cell (ignoring {@code ignore}). For the dock use page 0, y 0. */
    Item at(int container, int page, int x, int y, Item ignore) {
        for (Item i : items) {
            if (i == ignore || i.container != container) continue;
            if (container == Item.DESKTOP && i.page != page) continue;
            if (x >= i.x && x < i.x + i.spanX && y >= i.y && y < i.y + i.spanY) return i;
        }
        return null;
    }

    Item newWidget(ComponentName provider, long user, int widgetId, int sx, int sy) {
        Item i = new Item();
        i.id = nextId++;
        i.type = Item.WIDGET;
        i.container = Item.UNPLACED;
        i.pkg = provider.getPackageName();
        i.cls = provider.getClassName();
        i.user = user;
        i.widgetId = widgetId;
        i.spanX = sx;
        i.spanY = sy;
        return i;
    }

    /** True if the area is inside the grid and free (ignoring {@code w} itself). */
    boolean areaFree(Item w, int page, int x, int y, int sx, int sy, int cols, int rows) {
        if (x < 0 || y < 0 || x + sx > cols || y + sy > rows) return false;
        for (int cy = y; cy < y + sy; cy++)
            for (int cx = x; cx < x + sx; cx++)
                if (at(Item.DESKTOP, page, cx, cy, w) != null) return false;
        return true;
    }

    /** Where a widget goes: a page, its top-left cell and its size in cells. */
    static final class Spot {
        final int page, x, y, spanX, spanY;

        Spot(int page, int x, int y, int spanX, int spanY) {
            this.page = page;
            this.x = x;
            this.y = y;
            this.spanX = spanX;
            this.spanY = spanY;
        }

        /** "page,x,y,spanX,spanY", read back by {@link #parse}. */
        String flatten() { return page + "," + x + "," + y + "," + spanX + "," + spanY; }

        static Spot parse(String s) {
            if (s == null) return null;
            String[] p = s.split(",");
            if (p.length != 5) return null;
            try {
                return new Spot(Integer.parseInt(p[0]), Integer.parseInt(p[1]), Integer.parseInt(p[2]),
                        Integer.parseInt(p[3]), Integer.parseInt(p[4]));
            } catch (NumberFormatException e) {
                U.warn(e);
                return null;
            }
        }
    }

    /**
     * The first free area of {@code sx} by {@code sy} cells, row by row, on {@code page}, then the
     * other pages, then a new page; null if it is larger than the grid. {@code ignore} does not block.
     */
    Spot freeSpot(Item ignore, int page, int sx, int sy, int cols, int rows) {
        int pages = pageCount();
        ArrayList<Integer> order = new ArrayList<>();
        order.add(page);
        for (int p = 0; p <= pages; p++) if (p != page) order.add(p);
        for (int p : order) {
            for (int y = 0; y + sy <= rows; y++) {
                for (int x = 0; x + sx <= cols; x++) {
                    if (areaFree(ignore, p, x, y, sx, sy, cols, rows)) return new Spot(p, x, y, sx, sy);
                }
            }
        }
        return null;
    }

    /** Puts a widget on the first page (starting at {@code page}) that has room; false if none. */
    boolean placeWidget(Item w, int page, int cols, int rows) {
        Spot s = freeSpot(w, page, w.spanX, w.spanY, cols, rows);
        return s != null && placeWidgetAt(w, s, cols, rows);
    }

    /** Puts a widget exactly at {@code s} (taking its size); false, and nothing changes, if the area is not free. */
    boolean placeWidgetAt(Item w, Spot s, int cols, int rows) {
        if (!areaFree(w, s.page, s.x, s.y, s.spanX, s.spanY, cols, rows)) return false;
        w.spanX = s.spanX;
        w.spanY = s.spanY;
        moveTo(w, Item.DESKTOP, s.page, s.x, s.y);
        if (!items.contains(w)) items.add(w);
        return true;
    }

    /** Gives a widget a new area on its page (a left or top edge moves its corner) if that area is free. */
    boolean resizeWidget(Item w, int x, int y, int sx, int sy, int cols, int rows) {
        if (!areaFree(w, w.page, x, y, sx, sy, cols, rows)) return false;
        w.x = x;
        w.y = y;
        w.spanX = sx;
        w.spanY = sy;
        return true;
    }

    /** Folder contents in display order. */
    ArrayList<Item> children(long folderId) {
        ArrayList<Item> out = new ArrayList<>();
        for (Item i : items) if (i.container == Item.IN_FOLDER && i.folderId == folderId) out.add(i);
        Collections.sort(out, new Comparator<Item>() {
            @Override public int compare(Item a, Item b) { return Integer.compare(a.x, b.x); }
        });
        return out;
    }

    static String keyOf(Item folder) { return "f:" + folder.id; }

    static String keyOf(AppKey k) { return "a:" + k.flat(); }

    /** Put {@code key} before (or after) {@code target} in the free drawer order. */
    void moveDrawerKey(String key, String target, boolean after) {
        if (key.equals(target)) return; // dropped on its own slot: nothing to do
        drawerOrder.remove(key);
        int i = target == null ? drawerOrder.size() : drawerOrder.indexOf(target);
        if (i < 0) i = drawerOrder.size();
        else if (after) i++;
        drawerOrder.add(Math.min(i, drawerOrder.size()), key);
    }

    /** "Sort A-Z": folders by name (first), apps by name; any free order is forgotten. */
    void sortDrawerAlphabetically() {
        ArrayList<Item> fs = drawerFolders();
        Collections.sort(fs, new Comparator<Item>() {
            @Override public int compare(Item a, Item b) {
                return String.valueOf(a.title).compareToIgnoreCase(String.valueOf(b.title));
            }
        });
        renumberDrawerFolders(fs);
        drawerOrder.clear();
    }

    /** Drawer folders in the user's own order (x = position; ties fall back to the name). */
    ArrayList<Item> drawerFolders() {
        ArrayList<Item> out = new ArrayList<>();
        for (Item i : items) if (i.type == Item.FOLDER && i.container == Item.DRAWER) out.add(i);
        Collections.sort(out, new Comparator<Item>() {
            @Override public int compare(Item a, Item b) {
                if (a.x != b.x) return Integer.compare(a.x, b.x);
                return String.valueOf(a.title).compareToIgnoreCase(String.valueOf(b.title));
            }
        });
        return out;
    }

    private void renumberDrawerFolders(ArrayList<Item> ordered) {
        for (int i = 0; i < ordered.size(); i++) ordered.get(i).x = i;
    }

    /** Dragged folder takes the place of {@code target}; the others shift over. */
    void moveDrawerFolder(Item dragged, Item target) {
        ArrayList<Item> list = drawerFolders();
        int to = list.indexOf(target);
        if (to < 0 || !list.remove(dragged)) return;
        list.add(Math.min(to, list.size()), dragged);
        renumberDrawerFolders(list);
    }

    /** Nudge a folder one place earlier (-1) or later (+1). */
    void shiftDrawerFolder(Item f, int delta) {
        ArrayList<Item> list = drawerFolders();
        int from = list.indexOf(f);
        if (from < 0) return;
        int to = Math.max(0, Math.min(list.size() - 1, from + delta));
        list.remove(from);
        list.add(to, f);
        renumberDrawerFolders(list);
    }

    /** Apps that are inside a drawer folder (so the main drawer list hides them). */
    java.util.HashSet<AppKey> drawerMembers() {
        java.util.HashSet<AppKey> out = new java.util.HashSet<>();
        for (Item i : items) {
            if (i.container != Item.IN_FOLDER) continue;
            Item f = find(i.folderId);
            if (f != null && f.container == Item.DRAWER) out.add(i.key());
        }
        return out;
    }

    /** Makes a drawer folder holding the two apps; returns its id. */
    long createDrawerFolder(AppKey a, AppKey b) {
        Item f = newFolder(namer.name(a, b));
        f.container = Item.DRAWER;
        f.x = drawerFolders().size(); // new folders go to the end; the user can move them
        items.add(f);
        removeFromDrawerFolders(a);
        removeFromDrawerFolders(b);
        placeFolderKey(f, a);
        Item ia = newApp(a), ib = newApp(b);
        items.add(ia);
        items.add(ib);
        addToFolder(ia, f);
        ia.x = 0;
        addToFolder(ib, f);
        ib.x = 1;
        return f.id;
    }

    /** Makes a named drawer folder holding the given apps (one is enough); returns its id. */
    long createDrawerFolderNamed(String title, java.util.List<AppKey> apps) {
        Item f = newFolder(title);
        f.container = Item.DRAWER;
        f.x = drawerFolders().size();
        items.add(f);
        if (!apps.isEmpty()) placeFolderKey(f, apps.get(0));
        for (AppKey k : apps) addOrMoveToDrawerFolder(k, f);
        return f.id;
    }

    /** In a free drawer order a new folder takes the place of the first app that moved into it. */
    private void placeFolderKey(Item folder, AppKey firstApp) {
        if (drawerOrder.isEmpty()) return;
        int at = drawerOrder.indexOf(keyOf(firstApp));
        drawerOrder.remove(keyOf(folder));
        drawerOrder.add(at < 0 ? drawerOrder.size() : at, keyOf(folder));
    }

    /** Takes an app out of whichever drawer folder holds it (it returns to the plain list). */
    void removeFromDrawerFolders(AppKey k) {
        for (Item i : new ArrayList<>(items)) {
            if (i.container == Item.IN_FOLDER && k.equals(i.key())) {
                Item f = find(i.folderId);
                if (f != null && f.container == Item.DRAWER) items.remove(i);
            }
        }
    }

    /** Puts an app into a drawer folder, moving it out of any other drawer folder first. */
    void addOrMoveToDrawerFolder(AppKey k, Item folder) {
        for (Item i : items) {
            if (i.container == Item.IN_FOLDER && i.folderId == folder.id && k.equals(i.key())) return;
        }
        removeFromDrawerFolders(k);
        addToDrawerFolder(k, folder);
    }

    /** Adds an app (by component) to an existing drawer folder. */
    void addToDrawerFolder(AppKey k, Item folder) {
        for (Item m : items) {
            if (m.container == Item.IN_FOLDER && m.folderId == folder.id && k.equals(m.key())) return; // already there
        }
        removeFromDrawerFolders(k); // never in two folders at once
        Item i = newApp(k);
        items.add(i);
        addToFolder(i, folder);
    }

    int pageCount() {
        int max = 0;
        for (Item i : items) if (i.container == Item.DESKTOP) max = Math.max(max, i.page);
        return Math.max(pages, max + 1);
    }

    void addPage() {
        pages = pageCount() + 1;
    }

    boolean pageEmpty(int p) {
        for (Item i : items) if (i.container == Item.DESKTOP && i.page == p) return false;
        return true;
    }

    /** Removes an empty page (later pages shift down). Returns false if it has icons or is the only page. */
    boolean removePage(int p) {
        int n = pageCount();
        if (n <= 1 || p < 0 || p >= n || !pageEmpty(p)) return false;
        for (Item i : items) if (i.container == Item.DESKTOP && i.page > p) i.page--;
        pages = n - 1;
        return true;
    }

    /** Swap the contents of two pages (used to reorder pages). */
    void movePage(int a, int b) {
        if (a == b) return;
        for (Item i : items) {
            if (i.container != Item.DESKTOP) continue;
            if (i.page == a) i.page = b;
            else if (i.page == b) i.page = a;
        }
    }

    // ---- mutation ----------------------------------------------------------------------

    void remove(Item it) {
        items.remove(it);
        if (it.type == Item.FOLDER) {
            for (Item c : children(it.id)) items.remove(c);
        }
    }

    /**
     * Removes every icon and widget of a package in one profile; returns the widget ids so the
     * caller can release them.
     */
    ArrayList<Integer> removePackage(String pkg, long user) {
        ArrayList<Integer> widgetIds = removeWhere(i -> i.type != Item.FOLDER && i.user == user && pkg.equals(i.pkg));
        for (String k : new ArrayList<>(drawerOrder)) {
            // app keys look like "a:pkg/cls" or "a:pkg/cls#serial"
            if (k.startsWith("a:" + pkg + "/") && userOfKey(k) == user) drawerOrder.remove(k);
        }
        normalize();
        return widgetIds;
    }

    /** A profile was deleted: everything in it goes. Returns the widget ids to release. */
    ArrayList<Integer> removeUser(long user) {
        ArrayList<Integer> widgetIds = removeWhere(i -> i.type != Item.FOLDER && i.user == user);
        for (String k : new ArrayList<>(drawerOrder)) {
            if (k.startsWith("a:") && userOfKey(k) == user) drawerOrder.remove(k);
        }
        normalize();
        return widgetIds;
    }

    private static long userOfKey(String key) {
        int at = key.lastIndexOf('#');
        return at < 0 ? 0 : Long.parseLong(key.substring(at + 1));
    }

    private ArrayList<Integer> removeWhere(java.util.function.Predicate<Item> gone) {
        ArrayList<Integer> widgetIds = new ArrayList<>();
        for (Item i : new ArrayList<>(items)) {
            if (!gone.test(i)) continue;
            if (i.type == Item.WIDGET) widgetIds.add(i.widgetId);
            items.remove(i);
        }
        return widgetIds;
    }

    void moveTo(Item it, int container, int page, int x, int y) {
        it.container = container;
        it.folderId = 0;
        it.page = page;
        it.x = x;
        it.y = y;
    }

    void addToFolder(Item it, Item folder) {
        it.container = Item.IN_FOLDER;
        it.folderId = folder.id;
        it.page = 0;
        it.y = 0;
        it.x = Integer.MAX_VALUE / 2; // last; normalize() re-indexes
    }

    /** Re-number a folder's apps in the order given by {@code cmp} (used for A-Z folders). */
    void sortFolderBy(Item folder, Comparator<Item> cmp) {
        ArrayList<Item> ch = children(folder.id);
        Collections.sort(ch, cmp);
        for (int i = 0; i < ch.size(); i++) ch.get(i).x = i;
    }

    void reorderInFolder(Item it, int index) {
        ArrayList<Item> ch = children(it.folderId);
        ch.remove(it);
        index = Math.max(0, Math.min(index, ch.size()));
        ch.add(index, it);
        for (int i = 0; i < ch.size(); i++) ch.get(i).x = i;
    }

    /**
     * Drop {@code it} on a cell.
     *
     * @param merge true when the user hovered over the occupant long enough to mean "make a
     *              folder / add to the folder".
     */
    int place(Item it, int container, int page, int x, int y, boolean merge,
              int cols, int rows, int dockCols) {
        if (it.type == Item.WIDGET) { // widgets cover several cells: use the span-aware path
            if (container == Item.DESKTOP && areaFree(it, page, x, y, it.spanX, it.spanY, cols, rows)) {
                if (!items.contains(it)) items.add(it);
                moveTo(it, Item.DESKTOP, page, x, y);
                return PLACED;
            }
            return placeWidget(it, page, cols, rows) ? PLACED : FAILED;
        }
        boolean isNew = !items.contains(it);
        Item occ = at(container, page, x, y, it);
        if (isNew) items.add(it);

        if (occ == null) {
            moveTo(it, container, page, x, y);
            return PLACED;
        }
        if (merge && it.isIcon() && occ.type != Item.WIDGET) {
            if (occ.type == Item.FOLDER) {
                addToFolder(it, occ);
                return PLACED;
            }
            Item f = newFolder(namer.name(it.key(), occ.key()));
            f.container = occ.container;
            f.page = occ.page;
            f.x = occ.x;
            f.y = occ.y;
            items.add(f);
            occ.container = Item.IN_FOLDER;
            occ.folderId = f.id;
            occ.page = 0;
            occ.y = 0;
            occ.x = 0;
            it.container = Item.IN_FOLDER;
            it.folderId = f.id;
            it.page = 0;
            it.y = 0;
            it.x = 1;
            lastFolderId = f.id;
            return NEW_FOLDER;
        }
        int[] slot = nearestFree(it, container, page, x, y, cols, rows, dockCols);
        if (slot == null) {
            if (isNew) items.remove(it);
            return FAILED;
        }
        moveTo(it, container, slot[0], slot[1], slot[2]);
        return PLACED;
    }

    /** Returns {page, x, y} of the free cell closest to the target, or null. */
    int[] nearestFree(Item it, int container, int page, int x, int y,
                      int cols, int rows, int dockCols) {
        if (container == Item.DOCK) {
            int best = -1, bd = Integer.MAX_VALUE;
            for (int i = 0; i < dockCols; i++) {
                if (at(Item.DOCK, 0, i, 0, it) == null && Math.abs(i - x) < bd) {
                    bd = Math.abs(i - x);
                    best = i;
                }
            }
            return best < 0 ? null : new int[]{0, best, 0};
        }
        int pages = pageCount(); // index == pages is a brand new page
        ArrayList<Integer> order = new ArrayList<>();
        order.add(page);
        for (int d = 1; d <= pages + 1; d++) {
            if (page - d >= 0) order.add(page - d);
            if (page + d <= pages) order.add(page + d);
        }
        for (int p : order) {
            int bx = -1, by = -1, bd = Integer.MAX_VALUE;
            for (int cy = 0; cy < rows; cy++) {
                for (int cx = 0; cx < cols; cx++) {
                    if (at(Item.DESKTOP, p, cx, cy, it) != null) continue;
                    int d = (cx - x) * (cx - x) + (cy - y) * (cy - y);
                    if (d < bd) {
                        bd = d;
                        bx = cx;
                        by = cy;
                    }
                }
            }
            if (bx >= 0) return new int[]{p, bx, by};
        }
        return null;
    }

    /**
     * After the grid size changes: pull anything that no longer fits back inside (widgets are
     * clamped to the grid, everything else goes to the nearest free cell, new pages are added
     * when needed). Nothing is ever deleted.
     */
    void fitToGrid(int cols, int rows, int dockCols) {
        ArrayList<Item> moved = new ArrayList<>();
        ArrayList<Integer> fromDock = new ArrayList<>();
        for (Item i : items) {
            if (i.type == Item.WIDGET) {
                i.spanX = Math.min(i.spanX, cols);
                i.spanY = Math.min(i.spanY, rows);
                if (i.container == Item.DESKTOP && (i.x + i.spanX > cols || i.y + i.spanY > rows)) moved.add(i);
            } else if (i.container == Item.DESKTOP && (i.x >= cols || i.y >= rows)) {
                moved.add(i);
            } else if (i.container == Item.DOCK && i.x >= dockCols) {
                moved.add(i);
            }
        }
        // take them off the grid first so they do not block each other, widgets before icons
        ArrayList<int[]> origin = new ArrayList<>();
        for (Item m : moved) {
            origin.add(new int[]{m.container, m.page, m.x, m.y});
            m.container = Item.UNPLACED;
        }
        for (int k = 0; k < moved.size(); k++) {
            Item m = moved.get(k);
            if (m.type != Item.WIDGET) continue;
            placeWidget(m, origin.get(k)[1], cols, rows);
        }
        for (int k = 0; k < moved.size(); k++) {
            Item m = moved.get(k);
            if (m.type == Item.WIDGET) continue;
            int[] o = origin.get(k);
            int[] slot = null;
            if (o[0] == Item.DOCK) slot = nearestFree(m, Item.DOCK, 0, Math.min(o[2], dockCols - 1), 0, cols, rows, dockCols);
            if (slot != null) {
                moveTo(m, Item.DOCK, 0, slot[1], 0);
                continue;
            }
            slot = nearestFree(m, Item.DESKTOP, o[0] == Item.DOCK ? 0 : o[1],
                    Math.min(o[2], cols - 1), Math.min(o[3], rows - 1), cols, rows, dockCols);
            if (slot != null) moveTo(m, Item.DESKTOP, slot[0], slot[1], slot[2]);
        }
        // Safety net: anything that is still unplaced goes to the first free cell, on a new page if needed.
        for (Item m : moved) {
            if (m.container != Item.UNPLACED) continue;
            if (m.type == Item.WIDGET) {
                m.spanX = 1;
                m.spanY = 1;
                if (placeWidget(m, 0, cols, rows)) continue;
            }
            int page = pageCount();
            for (int p = 0; p <= page && m.container == Item.UNPLACED; p++) {
                for (int y = 0; y < rows && m.container == Item.UNPLACED; y++) {
                    for (int x = 0; x < cols && m.container == Item.UNPLACED; x++) {
                        if (at(Item.DESKTOP, p, x, y, m) == null) moveTo(m, Item.DESKTOP, p, x, y);
                    }
                }
            }
        }
    }

    /**
     * Cleans up after any edit: empty folders vanish, one-app folders turn back into the app,
     * folder order is re-indexed, orphans are dropped and empty pages are compacted away.
     */
    void normalize() {
        // orphans
        for (Item i : new ArrayList<>(items)) {
            if (i.container == Item.IN_FOLDER) {
                Item f = find(i.folderId);
                if (f == null || f.type != Item.FOLDER) items.remove(i);
            }
        }
        for (Item f : new ArrayList<>(items)) {
            if (f.type != Item.FOLDER) continue;
            ArrayList<Item> ch = children(f.id);
            if (f.container == Item.DRAWER) {
                // drawer folders are named by the user, so they only disappear when empty
                if (ch.isEmpty()) items.remove(f);
                else for (int i = 0; i < ch.size(); i++) ch.get(i).x = i;
            } else if (ch.isEmpty()) {
                items.remove(f);
            } else if (ch.size() == 1) {
                Item c = ch.get(0);
                moveTo(c, f.container, f.page, f.x, f.y);
                items.remove(f);
            } else {
                for (int i = 0; i < ch.size(); i++) ch.get(i).x = i;
            }
        }
        renumberDrawerFolders(drawerFolders()); // keeps the order, closes gaps
        for (String k : new ArrayList<>(drawerOrder)) { // forget folders that no longer exist
            if (!k.startsWith("f:")) continue;
            boolean alive = false;
            for (Item f : items) if (f.type == Item.FOLDER && k.equals(keyOf(f))) alive = true;
            if (!alive) drawerOrder.remove(k);
        }
        // pages are kept even when empty; just make sure the count covers every icon
        int mx = 0;
        for (Item i : items) if (i.container == Item.DESKTOP) mx = Math.max(mx, i.page);
        pages = Math.max(Math.max(1, pages), mx + 1);
    }
}
