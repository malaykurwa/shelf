package dev.malay.shelf;

import android.content.ComponentName;

public class StoreChecks {
    static int fails = 0;
    static void check(boolean ok, String what) { System.out.println((ok ? "PASS " : "FAIL ") + what); if (!ok) fails++; }

    static AppKey key(String pkg, String cls) { return new AppKey(new ComponentName(pkg, cls), 0); }

    static Item app(Store s, String n) { return s.newApp(key("pkg." + n, "Main")); }

    static int run() {
        fails = 0;
        Store s = new Store(null);
        Item A = app(s, "a"), B = app(s, "b"), C = app(s, "c"), D = app(s, "d");

        check(s.place(A, Item.DESKTOP, 0, 2, 2, false, 5, 6, 5) == Store.PLACED && A.x == 2 && A.y == 2, "place on empty cell");
        // drop B on A without hover => nearest free cell, no folder
        check(s.place(B, Item.DESKTOP, 0, 2, 2, false, 5, 6, 5) == Store.PLACED, "drop on occupied cell w/o merge is placed");
        check(!(B.x == 2 && B.y == 2) && Math.abs(B.x - 2) + Math.abs(B.y - 2) == 1, "…lands in an adjacent free cell (" + B.x + "," + B.y + ")");
        // drop C on A with merge => new folder at A's cell holding A then C
        check(s.place(C, Item.DESKTOP, 0, 2, 2, true, 5, 6, 5) == Store.NEW_FOLDER, "merge creates folder");
        Item f = s.find(s.lastFolderId);
        check(f != null && f.type == Item.FOLDER && f.container == Item.DESKTOP && f.x == 2 && f.y == 2, "folder sits in A's old cell");
        check(s.children(f.id).size() == 2 && s.children(f.id).get(0) == A && s.children(f.id).get(1) == C, "folder = [A, C]");
        // add D to the folder
        check(s.place(D, Item.DESKTOP, 0, 2, 2, true, 5, 6, 5) == Store.PLACED && D.container == Item.IN_FOLDER, "drop on folder adds to it");
        s.normalize();
        check(s.children(f.id).size() == 3 && s.children(f.id).get(2) == D, "folder = [A, C, D], indexes re-packed");
        // reorder: move D to front
        s.reorderInFolder(D, 0);
        check(s.children(f.id).get(0) == D && s.children(f.id).get(1) == A, "reorder in folder");
        // drag C out to the dock
        check(s.place(C, Item.DOCK, 0, 0, 0, false, 5, 6, 5) == Store.PLACED && C.container == Item.DOCK && C.folderId == 0, "drag out of folder to dock");
        s.normalize();
        check(s.find(f.id) != null && s.children(f.id).size() == 2, "folder keeps 2 apps");
        // drag A out => folder has 1 app => dissolves back to the app
        s.place(A, Item.DESKTOP, 0, 0, 0, false, 5, 6, 5);
        s.normalize();
        check(s.find(f.id) == null, "one-app folder dissolves");
        check(D.container == Item.DESKTOP && D.x == 2 && D.y == 2, "remaining app takes the folder's cell");
        // folder can't be merged into another app
        Item F2 = app(s, "f1"), F3 = app(s, "f2");
        s.place(F2, Item.DESKTOP, 0, 4, 5, false, 5, 6, 5);
        s.place(F3, Item.DESKTOP, 0, 4, 5, true, 5, 6, 5);
        Item fold2 = s.find(s.lastFolderId);
        Item X = app(s, "x");
        s.place(X, Item.DESKTOP, 0, 0, 3, false, 5, 6, 5);
        check(s.place(fold2, Item.DESKTOP, 0, 0, 3, true, 5, 6, 5) == Store.PLACED && fold2.container == Item.DESKTOP && !(fold2.x == 0 && fold2.y == 3), "dragging a folder onto an app doesn't nest");
        // dock full => next free slot / fail
        Store d = new Store(null);
        for (int i = 0; i < 5; i++) d.place(app(d, "k" + i), Item.DOCK, 0, i, 0, false, 5, 6, 5);
        check(d.place(app(d, "k5"), Item.DOCK, 0, 2, 0, false, 5, 6, 5) == Store.FAILED && d.items.size() == 5, "full dock rejects and doesn't leak the item");
        // full page => spills to a new page
        Store p = new Store(null);
        for (int i = 0; i < 30; i++) p.place(app(p, "p" + i), Item.DESKTOP, 0, i % 5, i / 5, false, 5, 6, 5);
        Item extra = app(p, "extra");
        check(p.place(extra, Item.DESKTOP, 0, 1, 1, false, 5, 6, 5) == Store.PLACED && extra.page == 1, "full page spills onto a new page");
        // pages are explicit and persistent
        Store q = new Store(null);
        Item q1 = app(q, "q1"), q2 = app(q, "q2");
        q.place(q1, Item.DESKTOP, 0, 0, 0, false, 5, 6, 5);
        q.place(q2, Item.DESKTOP, 3, 0, 0, false, 5, 6, 5);
        q.normalize();
        check(q2.page == 3 && q.pageCount() == 4, "empty pages in the middle are kept");
        q.addPage();
        check(q.pageCount() == 5 && q.pageEmpty(4), "add page appends an empty page");
        check(!q.removePage(3) && q.pageCount() == 5, "a page with icons cannot be removed");
        check(q.removePage(1) && q2.page == 2 && q.pageCount() == 4, "removing an empty page shifts later pages down");
        q.movePage(0, 2);
        check(q1.page == 2 && q2.page == 0, "moving a page swaps it with its neighbour");
        String snapq = q.snapshot();
        Store q9 = new Store(null); q9.restore(snapq);
        check(q9.pageCount() == 4, "page count survives save/restore (undo)");
        Store one = new Store(null);
        check(!one.removePage(0) && one.pageCount() == 1, "the last page cannot be removed");
        q.removePackage("pkg.q1", 0); q.normalize();
        check(q.items.size() == 1 && q2.page == 0 && q.pageCount() == 4, "uninstall removes the shortcut but keeps the pages");
        // ---- widgets ----
        Store w = new Store(null);
        Item wg = w.newWidget(key("pkg.weather", "Widget").cn, 0, 7, 4, 2);
        check(w.placeWidget(wg, 0, 5, 6) && wg.page == 0 && wg.x == 0 && wg.y == 0, "widget placed top-left (4x2)");
        check(w.at(Item.DESKTOP, 0, 3, 1, null) == wg && w.at(Item.DESKTOP, 0, 4, 1, null) == null, "widget covers its whole area only");
        Item ap = app(w, "wa");
        check(w.place(ap, Item.DESKTOP, 0, 1, 1, true, 5, 6, 5) == Store.PLACED && !(ap.x <= 3 && ap.y <= 1), "dropping an app on a widget never merges or overlaps");
        Item wg2 = w.newWidget(key("pkg.clock", "Widget").cn, 0, 8, 5, 6);
        check(w.placeWidget(wg2, 0, 5, 6) && wg2.page == 1, "widget that doesn't fit spills to a new page");
        check(!w.resizeWidget(wg, 0, 0, 4, 3, 5, 6) || w.at(Item.DESKTOP, 0, 0, 2, ap) == wg, "resize only into free cells");
        check(w.resizeWidget(wg, 0, 0, 5, 2, 5, 6) && wg.spanX == 5, "resize wider into free cells");
        check(!w.resizeWidget(wg, 0, 0, 6, 2, 5, 6) && wg.spanX == 5, "resize never leaves the grid");
        Store rz = new Store(null);
        Item rw = rz.newWidget(key("pkg.rz", "W").cn, 0, 12, 2, 2);
        rz.placeWidgetAt(rw, new Store.Spot(0, 2, 2, 2, 2), 5, 6);
        check(rz.resizeWidget(rw, 1, 1, 3, 3, 5, 6) && rw.x == 1 && rw.y == 1 && rw.spanX == 3 && rw.spanY == 3,
                "growing from the left and top edges moves the widget's corner");
        // placing a new widget at a chosen spot
        Store.Spot spot = w.freeSpot(null, 0, 2, 2, 5, 6);
        check(spot != null && spot.page == 0 && w.areaFree(null, 0, spot.x, spot.y, 2, 2, 5, 6), "freeSpot finds a free 2x2 area on the page");
        Item wg3 = w.newWidget(key("pkg.notes", "Widget").cn, 0, 9, 1, 1);
        check(w.placeWidgetAt(wg3, new Store.Spot(0, 3, 4, 2, 2), 5, 6) && wg3.x == 3 && wg3.y == 4 && wg3.spanX == 2 && wg3.spanY == 2,
                "a widget lands exactly at the chosen spot, at the chosen size");
        Item wg4 = w.newWidget(key("pkg.notes", "Widget").cn, 0, 10, 2, 2);
        check(!w.placeWidgetAt(wg4, new Store.Spot(0, 4, 4, 2, 2), 5, 6) && !w.items.contains(wg4), "a taken or off-grid spot is refused and adds nothing");
        check(w.freeSpot(null, 0, 6, 1, 5, 6) == null, "no spot for a widget wider than the grid");
        Store.Spot rt = Store.Spot.parse(new Store.Spot(2, 1, 3, 4, 2).flatten());
        check(rt != null && rt.page == 2 && rt.x == 1 && rt.y == 3 && rt.spanX == 4 && rt.spanY == 2, "a spot survives flatten/parse");
        check(Store.Spot.parse("1,2") == null && Store.Spot.parse(null) == null && Store.Spot.parse("a,b,c,d,e") == null, "a bad spot string reads as none");
        // persistence round-trip of span/widget id
        try {
            org.json.JSONObject o = wg.toJson();
            Item back = Item.fromJson(o);
            check(back.type == Item.WIDGET && back.spanX == 5 && back.spanY == 2 && back.widgetId == 7 && "pkg.weather".equals(back.pkg), "widget survives save/load");
        } catch (Exception e) { check(false, "json round trip " + e); }
        w.removePackage("pkg.weather", 0);
        check(w.find(wg.id) == null, "uninstalling a widget's app removes the widget");
        // ---- drawer folders ----
        Store dr = new Store(null);
        AppKey ca = key("pkg.a", "Main"), cb = key("pkg.b", "Main"), cc = key("pkg.c", "Main");
        long fid = dr.createDrawerFolder(ca, cb);
        Item df = dr.find(fid);
        check(df != null && df.container == Item.DRAWER && dr.children(fid).size() == 2, "drawer folder holds two apps");
        check(dr.drawerFolders().size() == 1 && dr.drawerMembers().contains(ca) && dr.drawerMembers().contains(cb) && !dr.drawerMembers().contains(cc), "members are hidden from the main list, others are not");
        check(dr.pageCount() == 1 && dr.at(Item.DESKTOP, 0, 0, 0, null) == null, "drawer folders never appear on the home screen");
        dr.addToDrawerFolder(cc, df);
        dr.normalize();
        check(dr.children(fid).size() == 3 && dr.children(fid).get(2).key().equals(cc), "add a third app to a drawer folder");
        Item c3 = dr.children(fid).get(2);
        dr.items.remove(c3); dr.normalize();
        check(dr.find(fid) != null && dr.children(fid).size() == 2, "removing one of three keeps the folder");
        dr.items.remove(dr.children(fid).get(0)); dr.normalize();
        check(dr.find(fid) != null && dr.children(fid).size() == 1, "a named drawer folder keeps a single app");
        dr.items.remove(dr.children(fid).get(0)); dr.normalize();
        check(dr.find(fid) == null && dr.items.isEmpty(), "an empty drawer folder disappears");
        long f2 = dr.createDrawerFolder(ca, cb);
        dr.removePackage("pkg.a", 0); dr.removePackage("pkg.b", 0); dr.normalize();
        check(dr.find(f2) == null, "uninstalling all its apps removes the drawer folder");
        // ---- organize mode: bulk add, undo ----
        Store bo = new Store(null);
        long bank = bo.createDrawerFolderNamed("Banking", java.util.Arrays.asList(ca));
        String before = bo.snapshot();
        bo.addToDrawerFolder(cb, bo.find(bank)); bo.addToDrawerFolder(cc, bo.find(bank)); bo.normalize();
        check(bo.children(bank).size() == 3 && bo.find(bank).title.equals("Banking"), "bulk add keeps order and name");
        long fresh = bo.createDrawerFolderNamed("Games", java.util.Arrays.asList(key("pkg.g1", "M"), key("pkg.g2", "M")));
        check(bo.children(fresh).size() == 2 && bo.drawerFolders().size() == 2 && bo.drawerFolders().get(0).title.equals("Banking"), "named folder from selection, folders sorted by name");
        bo.restore(before); bo.normalize();
        check(bo.children(bank).size() == 1 && bo.find(fresh) == null && bo.drawerFolders().size() == 1, "undo restores the exact previous layout");
        check(bo.nextId > fresh, "ids are never reused after undo");
        // ---- move between folders / take out ----
        Store mv = new Store(null);
        long fa = mv.createDrawerFolderNamed("A", java.util.Arrays.asList(ca, cb));
        long fb = mv.createDrawerFolderNamed("B", java.util.Arrays.asList(cc));
        mv.addOrMoveToDrawerFolder(cb, mv.find(fb)); mv.normalize();
        check(mv.children(fa).size() == 1 && mv.children(fb).size() == 2, "moving an app between folders takes it out of the old one");
        int before2 = mv.items.size();
        mv.addOrMoveToDrawerFolder(cb, mv.find(fb)); mv.normalize();
        check(mv.items.size() == before2 && mv.children(fb).size() == 2, "moving into the same folder is a no-op");
        mv.removeFromDrawerFolders(cc); mv.normalize();
        check(mv.children(fb).size() == 1 && !mv.drawerMembers().contains(cc), "take out returns the app to the plain list");
        mv.addOrMoveToDrawerFolder(ca, mv.find(fb)); mv.normalize();
        check(mv.find(fa) == null && mv.children(fb).size() == 2, "moving the last app out removes the empty folder");
        long nf = mv.createDrawerFolderNamed("C", java.util.Arrays.asList(ca, cb));
        check(mv.children(nf).size() == 2 && mv.find(fb) == null || mv.children(fb).isEmpty(), "new folder from members of another folder takes them along");
        // ---- custom drawer folder order ----
        Store od = new Store(null);
        long oa = od.createDrawerFolderNamed("Zeta", java.util.Arrays.asList(ca));
        long ob = od.createDrawerFolderNamed("Alpha", java.util.Arrays.asList(cb));
        long oc = od.createDrawerFolderNamed("Mid", java.util.Arrays.asList(cc));
        check(od.drawerFolders().get(0).id == oa && od.drawerFolders().get(2).id == oc, "folders keep creation order, not A-Z");
        od.moveDrawerFolder(od.find(oc), od.find(oa)); od.normalize();
        check(od.drawerFolders().get(0).id == oc && od.drawerFolders().get(1).id == oa && od.drawerFolders().get(2).id == ob, "dragging a folder onto another takes its place");
        od.shiftDrawerFolder(od.find(oc), 1); od.normalize();
        check(od.drawerFolders().get(0).id == oa && od.drawerFolders().get(1).id == oc, "move later nudges one place");
        od.shiftDrawerFolder(od.find(oa), -1); od.normalize();
        check(od.drawerFolders().get(0).id == oa, "move earlier at the start is a no-op");
        long od4 = od.createDrawerFolderNamed("Aaa", java.util.Arrays.asList(key("pkg.d", "M")));
        check(od.drawerFolders().get(3).id == od4, "a new folder goes to the end");
        od.items.remove(od.find(oa).id == oa ? od.children(oa).get(0) : null); od.normalize();
        check(od.drawerFolders().size() == 3 && od.drawerFolders().get(0).id == oc && od.drawerFolders().get(2).id == od4, "deleting a folder keeps the others' order");

        // ---- changing the grid size ----
        Store gs = new Store(null);
        Item g1 = app(gs, "g1"), g2 = app(gs, "g2"), g3 = app(gs, "g3"), g4 = app(gs, "g4"), g5 = app(gs, "g5");
        gs.place(g1, Item.DESKTOP, 0, 4, 5, false, 5, 6, 5);
        gs.place(g2, Item.DESKTOP, 0, 0, 0, false, 5, 6, 5);
        gs.place(g3, Item.DESKTOP, 0, 3, 1, false, 5, 6, 5);
        gs.place(g4, Item.DOCK, 0, 4, 0, false, 5, 6, 5);
        gs.place(g5, Item.DOCK, 0, 0, 0, false, 5, 6, 5);
        Item gw = gs.newWidget(key("pkg.w", "W").cn, 0, 3, 5, 3);
        gs.placeWidget(gw, 0, 5, 6);
        gs.fitToGrid(3, 4, 3); gs.normalize();
        boolean inside = true;
        for (Item i : gs.items) {
            if (i.type == Item.WIDGET) inside &= i.x + i.spanX <= 3 && i.y + i.spanY <= 4;
            else if (i.container == Item.DESKTOP) inside &= i.x < 3 && i.y < 4;
            else if (i.container == Item.DOCK) inside &= i.x < 3;
        }
        check(inside, "after shrinking to 3x4 everything is inside the grid");
        check(gw.spanX == 3 && gw.spanY == 3, "widget is clamped to the new grid");
        boolean overlap = false;
        for (Item a1 : gs.items) for (Item b1 : gs.items) {
            if (a1 == b1 || a1.container != Item.DESKTOP || b1.container != Item.DESKTOP || a1.page != b1.page) continue;
            for (int cy = 0; cy < 4; cy++) for (int cx = 0; cx < 3; cx++)
                if (gs.at(Item.DESKTOP, a1.page, cx, cy, null) != null && gs.at(Item.DESKTOP, a1.page, cx, cy, a1) == b1 && gs.at(Item.DESKTOP, a1.page, cx, cy, b1) == a1) overlap = true;
        }
        check(!overlap, "nothing overlaps after the resize");
        check(gs.items.size() == 6, "nothing is lost when the grid shrinks");
        check(g4.container == Item.DOCK && g4.x < 3, "dock icon beyond the new dock stays in the dock");
        gs.fitToGrid(6, 8, 6); gs.normalize();
        check(gs.items.size() == 6 && g1.x < 6 && g1.y < 8, "growing the grid keeps everything");
        // ---- per-folder sort ----
        Store sf = new Store(null);
        Item sA = app(sf, "c"), sB = app(sf, "a"), sC = app(sf, "b");
        sf.place(sA, Item.DESKTOP, 0, 0, 0, false, 5, 6, 5);
        sf.place(sB, Item.DESKTOP, 0, 0, 0, true, 5, 6, 5);   // folder [c, a]
        Item fold = sf.find(sf.lastFolderId);
        sf.place(sC, Item.DESKTOP, 0, 0, 0, true, 5, 6, 5);   // + b
        sf.normalize();
        check(sf.children(fold.id).get(0) == sA && sf.children(fold.id).get(2) == sC, "manual order is the order apps were added");
        java.util.Comparator<Item> byPkg = new java.util.Comparator<Item>() {
            public int compare(Item x, Item y) { return x.pkg.compareTo(y.pkg); }
        };
        sf.sortFolderBy(fold, byPkg);
        check(sf.children(fold.id).get(0) == sB && sf.children(fold.id).get(1) == sC && sf.children(fold.id).get(2) == sA, "A-Z sorts the folder by name");
        sf.reorderInFolder(sA, 0);
        check(sf.children(fold.id).get(0) == sA, "manual reorder works after sorting");
        fold.sort = 1;
        try {
            Item back = Item.fromJson(fold.toJson());
            check(back.sort == 1 && back.type == Item.FOLDER, "a folder's sort mode is saved");
        } catch (Exception e) { check(false, "sort json " + e); }
        Item late = app(sf, "0late");
        sf.place(late, Item.DESKTOP, 0, 0, 0, true, 5, 6, 5);
        sf.normalize(); sf.sortFolderBy(fold, byPkg);
        check(sf.children(fold.id).get(0) == late, "an app added to an A-Z folder lands in sorted position");
        // ---- free drawer order ----
        Store dd = new Store(null);
        dd.drawerOrder.addAll(java.util.Arrays.asList("f:1", "a:x", "a:y", "a:z"));
        dd.moveDrawerKey("a:z", "f:1", false);
        check(dd.drawerOrder.toString().equals("[a:z, f:1, a:x, a:y]"), "drop before an entry");
        dd.moveDrawerKey("a:z", "a:y", true);
        check(dd.drawerOrder.toString().equals("[f:1, a:x, a:y, a:z]"), "drop after an entry");
        dd.moveDrawerKey("f:1", "a:y", true);
        check(dd.drawerOrder.toString().equals("[a:x, a:y, f:1, a:z]"), "a folder can sit between apps");
        dd.moveDrawerKey("a:new", null, false);
        check(dd.drawerOrder.get(dd.drawerOrder.size() - 1).equals("a:new"), "unknown target appends");
        String snapd = dd.snapshot();
        Store d2 = new Store(null); d2.restore(snapd);
        check(d2.drawerOrder.equals(dd.drawerOrder), "free order survives save/restore");
        Store d3 = new Store(null);
        long dq1 = d3.createDrawerFolderNamed("One", java.util.Arrays.asList(ca));
        long dq2 = d3.createDrawerFolderNamed("Two", java.util.Arrays.asList(cb));
        d3.drawerOrder.addAll(java.util.Arrays.asList("f:" + dq2, "a:p", "f:" + dq1));
        d3.sortDrawerAlphabetically();
        check(d3.drawerOrder.isEmpty() && d3.drawerFolders().get(0).id == dq1 && d3.drawerFolders().get(1).id == dq2,
                "Sort A-Z sorts the folders by name and forgets the free order");
        // ---- review fixes ----
        Store rv = new Store(null);
        rv.drawerOrder.addAll(java.util.Arrays.asList("a:x", "a:y", "a:z"));
        rv.moveDrawerKey("a:y", "a:y", true);
        check(rv.drawerOrder.toString().equals("[a:x, a:y, a:z]"), "dropping an entry on itself does not move it");
        String before3 = rv.snapshot();
        rv.restore("{not json");
        rv.restore("{\"next\":5,\"pages\":9,\"dorder\":[\"a:q\"],\"items\":[{\"type\":0}]}");
        check(rv.snapshot().equals(before3) && rv.pages == 1, "a damaged snapshot changes nothing (undo is all-or-nothing)");
        Store fg = new Store(null);
        for (int i = 0; i < 12; i++) fg.place(app(fg, "s" + i), Item.DESKTOP, 0, i % 5, i / 5, false, 5, 6, 5);
        Item bigw = fg.newWidget(key("pkg.big", "W").cn, 0, 11, 5, 3);
        fg.placeWidget(bigw, 0, 5, 6);
        fg.fitToGrid(3, 3, 3); fg.normalize();
        boolean allPlaced = true;
        for (Item i : fg.items) if (i.container == Item.UNPLACED) allPlaced = false;
        check(allPlaced && fg.items.size() == 13, "shrinking the grid never leaves an item unplaced or lost");
        Store pk = new Store(null);
        Item pw = pk.newWidget(key("pkg.wid", "W").cn, 0, 42, 2, 2);
        pk.placeWidget(pw, 0, 5, 6);
        Item pa = app(pk, "pa");
        pk.place(pa, Item.DESKTOP, 0, 4, 5, false, 5, 6, 5);
        pk.drawerOrder.addAll(java.util.Arrays.asList("a:pkg.wid/W", "a:pkg.other/M"));
        java.util.ArrayList<Integer> ids = pk.removePackage("pkg.wid", 0);
        check(ids.size() == 1 && ids.get(0) == 42 && pk.find(pw.id) == null && pk.drawerOrder.toString().equals("[a:pkg.other/M]"),
                "uninstall returns the widget ids and forgets the app in the drawer order");
        Store wp = new Store(null);
        Item w1 = wp.newWidget(key("pkg.a", "W").cn, 0, 1, 2, 2), w2 = wp.newWidget(key("pkg.b", "W").cn, 0, 2, 2, 2);
        wp.place(w1, Item.DESKTOP, 0, 0, 0, false, 5, 6, 5);
        wp.place(w2, Item.DESKTOP, 0, 1, 1, false, 5, 6, 5);
        check(!(w2.page == 0 && w2.x < 2 && w2.y < 2), "place() never lets a widget overlap another widget");
        Store ds = new Store(null);
        long dsf = ds.createDrawerFolderNamed("D", java.util.Arrays.asList(ca));
        ds.drawerOrder.add("f:" + dsf); ds.drawerOrder.add("f:999");
        ds.normalize();
        check(ds.drawerOrder.toString().equals("[f:" + dsf + "]"), "normalize forgets drawer-order keys of deleted folders");
        // ---- second review round ----
        Store r2 = new Store(null);
        long ra = r2.createDrawerFolderNamed("A", java.util.Arrays.asList(ca, cb));
        long rb = r2.createDrawerFolderNamed("B", java.util.Arrays.asList(cc));
        r2.addToDrawerFolder(ca, r2.find(rb)); r2.normalize();
        int inA = 0, inB = 0, copies = 0;
        for (Item i : r2.items) if (i.container == Item.IN_FOLDER && ca.equals(i.key())) { copies++; if (i.folderId == ra) inA++; if (i.folderId == rb) inB++; }
        check(copies == 1 && inB == 1 && inA == 0, "an app can only be in one drawer folder");
        r2.addToDrawerFolder(ca, r2.find(rb)); r2.normalize();
        int again = 0;
        for (Item i : r2.items) if (i.container == Item.IN_FOLDER && ca.equals(i.key())) again++;
        check(again == 1, "adding an app to the folder it is already in does not duplicate it");
        Store r3 = new Store(null);
        r3.drawerOrder.addAll(java.util.Arrays.asList(Store.keyOf(ca), Store.keyOf(cb), Store.keyOf(cc)));
        long rf = r3.createDrawerFolderNamed("N", java.util.Arrays.asList(cb));
        check(r3.drawerOrder.indexOf("f:" + rf) == 1, "in a free order a new folder takes the place of its first app");
        // ---- folder names from app categories ----
        int game = android.content.pm.ApplicationInfo.CATEGORY_GAME, social = android.content.pm.ApplicationInfo.CATEGORY_SOCIAL;
        check(FolderNames.suggest(game, game).equals("Games"), "two games make a Games folder");
        check(FolderNames.suggest(game, social).equals("Folder"), "mixed categories fall back to Folder");
        check(FolderNames.suggest(android.content.pm.ApplicationInfo.CATEGORY_UNDEFINED,
                android.content.pm.ApplicationInfo.CATEGORY_UNDEFINED).equals("Folder"), "uncategorised apps fall back to Folder");
        Store n1 = new Store(null);
        n1.namer = new Store.Namer() {
            @Override public String name(AppKey a, AppKey b) { return a.cn.getPackageName() + "+" + b.cn.getPackageName(); }
        };
        Item na = app(n1, "x"), nb = app(n1, "y");
        n1.place(na, Item.DESKTOP, 0, 1, 1, false, 5, 6, 5);
        check(n1.place(nb, Item.DESKTOP, 0, 1, 1, true, 5, 6, 5) == Store.NEW_FOLDER
                && n1.find(n1.lastFolderId).title.equals("pkg.y+pkg.x"), "home merge names the folder (dragged, target)");
        long nd = n1.createDrawerFolder(key("pkg.p", "M"), key("pkg.q", "M"));
        check(n1.find(nd).title.equals("pkg.p+pkg.q"), "drawer merge names the folder");
        profilesAndShortcuts();
        try { backups(); } catch (Exception e) { check(false, "backups: " + e); }
        try { aliases(); } catch (Exception e) { check(false, "aliases: " + e); }
        System.out.println(fails == 0 ? "ALL PASSED" : fails + " FAILED");
        return fails;
    }

    /** Profiles keep the same app apart; pinned shortcuts are icons; old layouts still load. */
    private static void aliases() throws Exception {
        Store s = new Store(null);
        Item sc = s.newShortcut("pkg.mail", "compose", 0, "Compose");
        s.place(sc, Item.DESKTOP, 0, 1, 1, false, 5, 6, 5);
        s.setAlias(sc, "  Write mail ");
        check("Write mail".equals(sc.alias), "a shortcut's own name is trimmed and kept");
        Store back = new Store(null);
        back.restore(s.snapshot());
        check("Write mail".equals(back.items.get(0).alias) && "Compose".equals(back.items.get(0).title),
                "the name survives saving, and the app's own name is still there under it");
        s.setAlias(sc, "   ");
        check(sc.alias == null, "a blank name goes back to the app's own");
        Backup.Contents b = Backup.read(Backup.write(back, null));
        Store again = new Store(null);
        again.restore(b.layout);
        check("Write mail".equals(again.items.get(0).alias), "a backup keeps shortcut names");
    }

    private static void backups() throws Exception {
        Store s = new Store(null);
        Item a = s.newApp(key("pkg.mail", "Main"));
        s.place(a, Item.DESKTOP, 0, 2, 3, false, 5, 6, 5);
        Item w = s.newWidget(key("pkg.mail", "Main").cn, 0, 7, 2, 2);
        s.placeWidget(w, 0, 5, 6);
        s.drawerOrder.add(Store.keyOf(key("pkg.mail", "Main")));
        Backup.Contents b = Backup.read(Backup.write(s, null));
        check(b.widgets == 1, "a backup counts the widgets it leaves out");
        Store back = new Store(null);
        back.restore(b.layout);
        check(back.items.size() == 1 && back.items.get(0).type == Item.APP && back.items.get(0).x == 2
                && back.items.get(0).y == 3, "a backup brings back the icons where they were");
        check(back.drawerOrder.equals(s.drawerOrder), "…and the drawer order");
        boolean refused = false;
        try { Backup.read("{\"hello\":1}"); } catch (org.json.JSONException e) { refused = true; }
        check(refused, "a file that is not a Shelf backup is refused");
    }

    private static void profilesAndShortcuts() {
        AppKey mine = key("pkg.mail", "Main"), work = new AppKey(mine.cn, 10);
        check(!mine.equals(work) && !mine.flat().equals(work.flat()), "the same app in two profiles is two apps");
        check(mine.flat().equals("pkg.mail/Main"), "the personal key is saved as before profiles existed");

        Store s = new Store(null);
        long f = s.createDrawerFolderNamed("Mail", java.util.Arrays.asList(mine, work));
        check(s.children(f).size() == 2, "both profiles' copies can share a folder");
        s.drawerOrder.addAll(java.util.Arrays.asList(Store.keyOf(mine), Store.keyOf(work)));
        s.removePackage("pkg.mail", 10);
        check(s.children(f).size() == 1 && s.children(f).get(0).key().equals(mine), "removing the work copy keeps the personal one");
        check(s.drawerOrder.contains(Store.keyOf(mine)) && !s.drawerOrder.contains(Store.keyOf(work)), "…also in the free order");

        Store w = new Store(null);
        Item pa = w.newApp(mine), wa = w.newApp(work);
        w.place(pa, Item.DESKTOP, 0, 0, 0, false, 5, 6, 5);
        w.place(wa, Item.DESKTOP, 0, 1, 0, false, 5, 6, 5);
        Item ww = w.newWidget(mine.cn, 10, 5, 2, 2);
        w.placeWidget(ww, 0, 5, 6);
        java.util.ArrayList<Integer> gone = w.removeUser(10);
        check(w.items.size() == 1 && w.items.get(0) == pa && gone.equals(java.util.Arrays.asList(5)),
                "a deleted profile takes its icons and widgets with it");

        Store p = new Store(null);
        Item sc = p.newShortcut("pkg.web", "tab", 0, "New tab"), sc2 = p.newShortcut("pkg.web", "tab2", 0, "Other");
        p.place(sc, Item.DESKTOP, 0, 0, 0, false, 5, 6, 5);
        check(p.place(sc2, Item.DESKTOP, 0, 0, 0, true, 5, 6, 5) == Store.NEW_FOLDER, "two shortcuts make a folder");
        check(p.pinnedShortcuts().get("pkg.web").size() == 2, "shortcuts in folders stay pinned");
        p.remove(sc);
        p.normalize();
        check(p.pinnedShortcuts().get("pkg.web").size() == 1 && sc2.container == Item.DESKTOP, "a removed shortcut is unpinned");
        Store back = new Store(null);
        back.restore(p.snapshot());
        Item r = back.items.get(0);
        check(r.type == Item.SHORTCUT && "tab2".equals(r.shortcutId) && "Other".equals(r.title) && r.key() == null,
                "a pinned shortcut survives a save");
        p.removePackage("pkg.web", 0);
        check(p.items.isEmpty(), "uninstalling removes the app's shortcuts");

        Store old = new Store(null);
        old.restore("{\"next\":2,\"pages\":1,\"items\":[{\"id\":1,\"type\":0,\"container\":0,\"page\":0,\"x\":1,\"y\":2,"
                + "\"pkg\":\"pkg.mail\",\"cls\":\"Main\"}],\"dorder\":[]}");
        check(old.items.size() == 1 && old.items.get(0).key().equals(mine) && old.items.get(0).x == 1, "a 0.4.0 layout loads unchanged");
    }

    public static void main(String[] args) {
        System.exit(run() == 0 ? 0 : 1);
    }
}
