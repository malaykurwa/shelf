package dev.malay.shelf;

import android.content.ComponentName;

import org.json.JSONException;
import org.json.JSONObject;

/** One thing on the home screen: an app shortcut or a folder. */
final class Item {
    static final int APP = 0, FOLDER = 1, WIDGET = 2;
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

    ComponentName component() {
        return pkg == null ? null : new ComponentName(pkg, cls);
    }

    JSONObject toJson() throws JSONException {
        JSONObject o = new JSONObject();
        o.put("id", id).put("type", type).put("container", container).put("folderId", folderId)
                .put("page", page).put("x", x).put("y", y);
        if (pkg != null) o.put("pkg", pkg).put("cls", cls);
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
        i.spanX = o.optInt("spanX", 1);
        i.spanY = o.optInt("spanY", 1);
        i.widgetId = o.optInt("wid", 0);
        i.sort = o.optInt("sort", 0);
        return i;
    }
}
