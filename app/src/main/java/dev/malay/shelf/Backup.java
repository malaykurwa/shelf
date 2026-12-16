package dev.malay.shelf;

import android.content.ContentResolver;
import android.content.ContentUris;
import android.content.ContentValues;
import android.content.SharedPreferences;
import android.database.Cursor;
import android.net.Uri;
import android.provider.MediaStore;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/**
 * The layout and its settings as one file the user keeps. Widgets are left out: Android hands out
 * new widget ids on every phone, so a saved one would point at nothing.
 */
final class Backup {
    private Backup() {}

    private static final String FORMAT = "shelf-backup";
    private static final int VERSION = 1;
    static final String FOLDER = "Documents/Shelf";
    private static final int KEPT = 10;
    private static final String[] INTS = {"homeCols", "homeRows", "drawerCols", "iconPct", SpotlightView.ROWS_PREF};
    private static final String[] FLAGS = {"searchBottom", LauncherActivity.LOCK_PREF, LauncherActivity.THEMED_PREF, DotService.COUNT_PREF};

    /** What a backup file holds, ready to apply. */
    static final class Contents {
        /** A {@link Store#snapshot} without widgets. */
        String layout;
        int widgets;
        JSONObject prefs;
    }

    /** {@code prefs} may be null (nothing but the layout is saved). */
    static String write(Store store, SharedPreferences prefs) throws JSONException {
        JSONObject p = new JSONObject();
        if (prefs != null) {
            for (String k : INTS) if (prefs.contains(k)) p.put(k, prefs.getInt(k, 0));
            for (String k : FLAGS) if (prefs.contains(k)) p.put(k, prefs.getBoolean(k, false));
            java.util.Set<String> hidden = prefs.getStringSet(Apps.HIDDEN_PREF, null);
            if (hidden != null && !hidden.isEmpty()) p.put(Apps.HIDDEN_PREF, new JSONArray(new java.util.TreeSet<>(hidden)));
        }
        return new JSONObject().put("format", FORMAT).put("version", VERSION)
                .put("layout", new JSONObject(store.snapshot())).put("prefs", p).toString(1);
    }

    /**
     * Writes a new dated file into {@link #FOLDER} and drops all but the newest {@link #KEPT}. Needs
     * no permission: an app may add files there, and it only ever sees (and deletes) its own.
     */
    static void saveVersion(ContentResolver files, String text) throws IOException {
        Uri all = MediaStore.Files.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY);
        ContentValues v = new ContentValues();
        v.put(MediaStore.MediaColumns.DISPLAY_NAME, "shelf-backup-"
                + new SimpleDateFormat("yyyy-MM-dd-HHmmss", Locale.US).format(new Date()) + ".json");
        v.put(MediaStore.MediaColumns.MIME_TYPE, "application/json");
        v.put(MediaStore.MediaColumns.RELATIVE_PATH, FOLDER);
        Uri to = files.insert(all, v);
        if (to == null) throw new IOException("no file in " + FOLDER);
        try (OutputStream out = files.openOutputStream(to)) {
            out.write(text.getBytes(StandardCharsets.UTF_8));
        }
        try (Cursor c = files.query(all, new String[] {MediaStore.MediaColumns._ID},
                MediaStore.MediaColumns.RELATIVE_PATH + "=?", new String[] {FOLDER + "/"},
                MediaStore.MediaColumns.DISPLAY_NAME + " DESC")) {
            for (int i = 0; c != null && c.moveToNext(); i++) {
                if (i >= KEPT) files.delete(ContentUris.withAppendedId(all, c.getLong(0)), null, null);
            }
        }
    }

    /** Throws when the text is not a Shelf backup. */
    static Contents read(String text) throws JSONException {
        JSONObject root = new JSONObject(text);
        if (!FORMAT.equals(root.optString("format")) || root.getInt("version") > VERSION) {
            throw new JSONException("not a Shelf backup");
        }
        JSONObject layout = root.getJSONObject("layout");
        JSONArray all = layout.getJSONArray("items"), kept = new JSONArray();
        Contents c = new Contents();
        for (int i = 0; i < all.length(); i++) {
            JSONObject it = all.getJSONObject(i);
            if (it.getInt("type") == Item.WIDGET) c.widgets++;
            else kept.put(it);
        }
        c.layout = layout.put("items", kept).toString();
        c.prefs = root.optJSONObject("prefs") == null ? new JSONObject() : root.getJSONObject("prefs");
        return c;
    }
}
