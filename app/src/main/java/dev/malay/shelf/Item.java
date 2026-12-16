package dev.malay.shelf;

import android.content.ComponentName;

import org.json.JSONException;
import org.json.JSONObject;

/** One thing on the home screen: an app, a folder, a widget or a pinned app shortcut. */
final class Item {
    static final int APP = 0, FOLDER = 1, WIDGET = 2, SHORTCUT = 3;
    /** UNPLACED = not yet on any screen (e.g. dragged from the drawer). */
    static final int UNPLACED = -1, DESKTOP = 0, DOCK = 1, IN_FOLDER = 2, DRAWER = 3;

    long id;
    int type;
    int container;
    /** Parent folder id when container == IN_FOLDER. */
    long folderId;
    /** Desktop page. For the dock only x is used; inside a folder x is the order index. */
    int page, x, y;
    String pkg, cls, title;
    /** Cells covered (widgets only; everything else is 1x1). */
    int spanX = 1, spanY = 1;
    /** AppWidgetHost id (widgets only). */
    int widgetId;
    /** Folders only: 0 = manual order, 1 = always A-Z. */
    int sort;

    /** Profile serial number; 0 is the profile Shelf runs in (see {@link AppKey}). */
    long user;
    /** Pinned shortcuts only: the app's id for it. {@link #title} caches its label. */
    String shortcutId;
    /** Pinned shortcuts only: the name the user gave it. Null shows the app's own name for it. */
    String alias;

    /** The app this icon opens; null for folders and pinned shortcuts. */
    AppKey key() {
        return pkg == null || cls == null ? null : new AppKey(new ComponentName(pkg, cls), user);
    }

    /** A single icon (app or pinned shortcut): it can go into folders and the dock. */
    boolean isIcon() { return type == APP || type == SHORTCUT; }

    JSONObject toJson() throws JSONException {
        JSONObject o = new JSONObject();
        o.put("id", id).put("type", type).put("container", container).put("folderId", folderId)
                .put("page", page).put("x", x).put("y", y);
        if (pkg != null) o.put("pkg", pkg);
        if (cls != null) o.put("cls", cls);
        if (user != 0) o.put("u", user);
        if (shortcutId != null) o.put("sid", shortcutId);
        if (alias != null) o.put("alias", alias);
        if (type == WIDGET) o.put("spanX", spanX).put("spanY", spanY).put("wid", widgetId);
        if (type == FOLDER) o.put("sort", sort);
        if (title != null) o.put("title", title);
        return o;
    }

    static Item fromJson(JSONObject o) throws JSONException {
        Item i = new Item();
        i.id = o.getLong("id");
        i.type = o.getInt("type");
        i.container = o.getInt("container");
        i.folderId = o.optLong("folderId", 0);
        i.page = o.optInt("page", 0);
        i.x = o.optInt("x", 0);
        i.y = o.optInt("y", 0);
        i.pkg = o.optString("pkg", null);
        i.cls = o.optString("cls", null);
        i.title = o.optString("title", null);
        i.user = o.optLong("u", 0);
        i.shortcutId = o.optString("sid", null);
        i.alias = o.optString("alias", null);
        i.spanX = o.optInt("spanX", 1);
        i.spanY = o.optInt("spanY", 1);
        i.widgetId = o.optInt("wid", 0);
        i.sort = o.optInt("sort", 0);
        return i;
    }
}
