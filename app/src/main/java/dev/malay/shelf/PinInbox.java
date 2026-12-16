package dev.malay.shelf;

import android.content.ComponentName;
import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;

/**
 * Accepted pin requests waiting for the home screen. {@link PinActivity} only writes here, so the
 * layout keeps a single writer and a request survives the launcher not running.
 */
final class PinInbox {
    private PinInbox() {}

    /** A pinned shortcut ({@code pkg}, {@code id}, {@code label}) or a bound widget. */
    static final class Pin {
        String pkg, id, label;
        ComponentName widget;
        int widgetId;
        long user;
    }

    private static SharedPreferences sp(Context c) { return c.getSharedPreferences("pins", Context.MODE_PRIVATE); }

    static boolean isEmpty(Context c) { return !sp(c).contains("q"); }

    static void addShortcut(Context c, String pkg, String id, String label, long user) {
        add(c, new String[]{"pkg", pkg, "id", id, "label", label}, user, 0);
    }

    static void addWidget(Context c, ComponentName provider, int widgetId, long user) {
        add(c, new String[]{"widget", provider.flattenToString()}, user, widgetId);
    }

    private static void add(Context c, String[] fields, long user, int widgetId) {
        try {
            JSONArray q = new JSONArray(sp(c).getString("q", "[]"));
            JSONObject o = new JSONObject().put("u", user).put("wid", widgetId);
            for (int i = 0; i < fields.length; i += 2) o.put(fields[i], fields[i + 1]);
            sp(c).edit().putString("q", q.put(o).toString()).apply();
        } catch (JSONException e) {
            U.warn(e);
            // only this class writes the queue
        }
    }

    static ArrayList<Pin> take(Context c) {
        ArrayList<Pin> out = new ArrayList<>();
        String s = sp(c).getString("q", null);
        if (s == null) return out;
        try {
            JSONArray q = new JSONArray(s);
            for (int i = 0; i < q.length(); i++) {
                JSONObject o = q.getJSONObject(i);
                Pin p = new Pin();
                p.user = o.getLong("u");
                p.widgetId = o.getInt("wid");
                if (o.has("widget")) {
                    p.widget = ComponentName.unflattenFromString(o.getString("widget"));
                } else {
                    p.pkg = o.getString("pkg");
                    p.id = o.getString("id");
                    p.label = o.getString("label");
                }
                out.add(p);
            }
        } catch (JSONException e) {
            U.warn(e);
            // drop a damaged queue
        }
        sp(c).edit().remove("q").apply();
        return out;
    }
}
