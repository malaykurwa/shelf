package dev.malay.shelf;

import android.Manifest;
import android.app.SearchManager;
import android.content.ContentResolver;
import android.content.ContentUris;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.Drawable;
import android.net.Uri;
import android.os.Bundle;
import android.provider.ContactsContract;
import android.provider.Settings;

import java.io.InputStream;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.function.Supplier;

/** The pull-down search's model: what a result is, the scopes, and the source behind each scope. */
final class Search {
    private Search() {}

    /** What a result is. {@code remembered}: it goes into Recent. {@code closes}: running it closes the overlay. */
    enum Kind {
        APP(true, true), CONTACT(true, true), SETTING(true, true), WEB(true, true),
        CALC(false, true);

        final boolean remembered, closes;

        Kind(boolean remembered, boolean closes) {
            this.remembered = remembered;
            this.closes = closes;
        }
    }

    /** One result row. {@code key} is stable across launches (it is what Recent stores). */
    static final class Item {
        final Kind kind;
        final String key, title, subtitle;
        /** Loaded only for rows on screen (shortcut icons are slow to load). Returns null for no icon. */
        final Supplier<Drawable> icon;
        final Runnable run;
        int score;

        Item(Kind kind, String key, String title, String subtitle, Supplier<Drawable> icon, int score, Runnable run) {
            this.kind = kind;
            this.key = key;
            this.title = title;
            this.subtitle = subtitle;
            this.icon = icon;
            this.score = score;
            this.run = run;
        }
    }

    enum Scope {
        ALL("All"), APPS("Apps"), CONTACTS("Contacts"), SETTINGS("Settings");

        final String label;

        Scope(String label) { this.label = label; }
    }

    interface Source {
        /** Items matching q, each with its Match score (> 0). */
        List<Item> search(String q);

        /** May this source run in the All scope, without the user asking for it? */
        default boolean silent() { return true; }

        /** The item with this key (for Recent), or null when it is gone. */
        default Item find(String key) {
            for (Item i : search("")) if (i.key.equals(key)) return i;
            return null;
        }
    }

    /**
     * One source per scope except All, which merges the silent ones. A scope without a source (Contacts
     * while it is off) has no pill. Built once per overlay open.
     */
    static EnumMap<Scope, Source> sources(LauncherActivity h) {
        EnumMap<Scope, Source> m = new EnumMap<>(Scope.class);
        m.put(Scope.APPS, apps(h));
        if (Contacts.enabled(h)) m.put(Scope.CONTACTS, new Contacts(h));
        m.put(Scope.SETTINGS, settings(h));
        return m;
    }

    static Item web(LauncherActivity h, String q) {
        Intent i = new Intent(Intent.ACTION_WEB_SEARCH).putExtra(SearchManager.QUERY, q);
        return new Item(Kind.WEB, "web:" + q, "Search the web for ‘" + q + "’", "Web",
                () -> glyph(h, R.drawable.ic_search), 0, () -> h.startSafely(i));
    }

    static Item calc(LauncherActivity h, String q, double v) {
        String result = Calc.format(v);
        return new Item(Kind.CALC, "calc:" + q, "= " + result, q + " · Enter to copy", () -> null, 0,
                () -> h.copyToClipboard(result));
    }

    /** A LIKE pattern for "contains q", with q's own wildcards escaped by backslash. */
    static String like(String q) {
        return "%" + q.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_") + "%";
    }

    /** One of our white vector icons, tinted for the current theme. */
    static Drawable glyph(Context c, int res) {
        Drawable d = c.getDrawable(res).mutate();
        d.setTint(Th.text(c));
        return d;
    }

    private static Source apps(LauncherActivity h) {
        return q -> {
            ArrayList<Item> out = new ArrayList<>();
            for (Apps.App a : h.apps.list) {
                int s = Match.score(q, a.label);
                if (s > 0) out.add(new Item(Kind.APP, "app:" + a.cn.flattenToShortString(), a.label, "App",
                        () -> new BitmapDrawable(h.getResources(), a.icon), s, () -> h.launchApp(a.cn, null)));
            }
            return out;
        };
    }

    /** The catalog entries this phone can open, under the Settings app's icon. */
    private static Source settings(LauncherActivity h) {
        PackageManager pm = h.getPackageManager();
        ArrayList<SettingsCatalog.Entry> ok = new ArrayList<>();
        for (SettingsCatalog.Entry e : SettingsCatalog.ALL) {
            if (new Intent(e.action).resolveActivity(pm) != null) ok.add(e);
        }
        Drawable icon = null;
        try {
            icon = pm.getActivityIcon(new Intent(Settings.ACTION_SETTINGS));
        } catch (PackageManager.NameNotFoundException ignored) {
        }
        Drawable settingsIcon = icon;
        return q -> {
            ArrayList<Item> out = new ArrayList<>();
            for (SettingsCatalog.Entry e : ok) {
                int s = e.score(q);
                if (s > 0) out.add(new Item(Kind.SETTING, "setting:" + e.title, e.title, "Settings", () -> settingsIcon, s,
                        () -> h.startSafely(new Intent(e.action))));
            }
            return out;
        };
    }

    /**
     * People by name or phone number. Opt-in: the "Search contacts" setting and READ_CONTACTS must
     * both be on; a permission revoked in system settings simply turns it off.
     */
    static final class Contacts implements Source {
        static final String PREF = "searchContacts";
        private static final int LIMIT = 20;
        private static final String NAME = ContactsContract.Contacts.DISPLAY_NAME_PRIMARY;
        private static final String[] PHONE_COLS = {
                ContactsContract.CommonDataKinds.Phone.CONTACT_ID, ContactsContract.Contacts.LOOKUP_KEY, NAME,
                ContactsContract.Contacts.PHOTO_THUMBNAIL_URI, ContactsContract.CommonDataKinds.Phone.NUMBER};
        private static final String[] CONTACT_COLS = {
                ContactsContract.Contacts._ID, ContactsContract.Contacts.LOOKUP_KEY, NAME,
                ContactsContract.Contacts.PHOTO_THUMBNAIL_URI};

        private final LauncherActivity h;

        Contacts(LauncherActivity h) { this.h = h; }

        static boolean enabled(Context c) {
            return c.getSharedPreferences("prefs", Context.MODE_PRIVATE).getBoolean(PREF, false)
                    && c.checkSelfPermission(Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED;
        }

        @Override public List<Item> search(String q) {
            String like = like(q);
            String digits = q.replaceAll("[^0-9]", "");
            String phoneSel = NAME + " LIKE ? ESCAPE '\\'";
            ArrayList<String> phoneArgs = new ArrayList<>(List.of(like));
            if (digits.length() >= 3) {
                phoneSel += " OR " + ContactsContract.CommonDataKinds.Phone.NORMALIZED_NUMBER + " LIKE ? OR "
                        + ContactsContract.CommonDataKinds.Phone.NUMBER + " LIKE ?";
                phoneArgs.add("%" + digits + "%");
                phoneArgs.add("%" + digits + "%");
            }
            List<Item> out = rows(q, phoneSel, phoneArgs.toArray(new String[0]),
                    NAME + " LIKE ? ESCAPE '\\'", new String[]{like});
            out.sort((a, b) -> Integer.compare(b.score, a.score));
            return out.size() > LIMIT ? new ArrayList<>(out.subList(0, LIMIT)) : out;
        }

        @Override public Item find(String key) {
            if (!key.startsWith("contact:")) return null;
            String[] lookup = {key.substring("contact:".length())};
            String sel = ContactsContract.Contacts.LOOKUP_KEY + " = ?";
            List<Item> out = rows("", sel, lookup, sel, lookup);
            return out.isEmpty() ? null : out.get(0);
        }

        /** Contacts with a phone number first (primary number as the subtitle), then any others by name. */
        private List<Item> rows(String q, String phoneSel, String[] phoneArgs, String contactSel, String[] contactArgs) {
            LinkedHashMap<Long, Item> byId = new LinkedHashMap<>();
            String order = NAME + ", " + ContactsContract.CommonDataKinds.Phone.IS_SUPER_PRIMARY + " DESC, "
                    + ContactsContract.CommonDataKinds.Phone.IS_PRIMARY + " DESC";
            read(ContactsContract.CommonDataKinds.Phone.CONTENT_URI, PHONE_COLS, phoneSel, phoneArgs, order, 3 * LIMIT, q, byId);
            read(ContactsContract.Contacts.CONTENT_URI, CONTACT_COLS, contactSel, contactArgs, NAME, LIMIT, q, byId);
            return new ArrayList<>(byId.values());
        }

        private void read(Uri uri, String[] cols, String sel, String[] args, String order, int limit, String q,
                          LinkedHashMap<Long, Item> byId) {
            Uri limited = uri.buildUpon().appendQueryParameter(ContactsContract.LIMIT_PARAM_KEY, String.valueOf(limit)).build();
            try (Cursor c = h.getContentResolver().query(limited, cols, sel, args, order)) {
                if (c == null) return;
                while (c.moveToNext()) {
                    long id = c.getLong(0);
                    String lookup = c.getString(1), name = c.getString(2), photo = c.getString(3);
                    String number = cols.length > 4 ? c.getString(4) : null;
                    if (name == null || lookup == null || byId.containsKey(id)) continue;
                    // a number hit scores like a substring hit on the name
                    int s = Math.max(Match.score(q, name), number != null ? Match.SUBSTRING : 0);
                    Uri contact = ContactsContract.Contacts.getLookupUri(id, lookup);
                    byId.put(id, new Item(Kind.CONTACT, "contact:" + lookup, name, number != null ? number : "Contact",
                            () -> avatar(name, photo), s,
                            () -> h.startSafely(new Intent(Intent.ACTION_VIEW, contact))));
                }
            } catch (RuntimeException e) {
                // permission revoked mid-search, or no contacts provider: show what we have
            }
        }

        private Drawable avatar(String name, String photo) {
            Bitmap b = null;
            if (photo != null) {
                try (InputStream in = h.getContentResolver().openInputStream(Uri.parse(photo))) {
                    b = BitmapFactory.decodeStream(in);
                } catch (Exception ignored) {
                    // no photo after all: the letter stands in
                }
            }
            return new Avatar(h, name, b);
        }
    }

    /** A round contact photo, or the name's first letter on an accent circle. */
    static final class Avatar extends Drawable {
        private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG), text = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final String letter;
        private final Bitmap photo;

        Avatar(Context c, String name, Bitmap photo) {
            this.photo = photo;
            letter = name.isEmpty() ? "?" : name.substring(0, name.offsetByCodePoints(0, 1)).toUpperCase(Locale.getDefault());
            fill.setColor(Th.withAlpha(Th.accent(c), 130));
            text.setColor(Th.text(c));
            text.setTextAlign(Paint.Align.CENTER);
            text.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        }

        @Override public void draw(Canvas cv) {
            Rect b = getBounds();
            float r = Math.min(b.width(), b.height()) / 2f, cx = b.exactCenterX(), cy = b.exactCenterY();
            if (photo != null) {
                BitmapShader sh = new BitmapShader(photo, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
                Matrix m = new Matrix();
                m.setRectToRect(new RectF(0, 0, photo.getWidth(), photo.getHeight()),
                        new RectF(cx - r, cy - r, cx + r, cy + r), Matrix.ScaleToFit.CENTER);
                sh.setLocalMatrix(m);
                fill.setShader(sh);
            }
            cv.drawCircle(cx, cy, r, fill);
            if (photo == null) {
                text.setTextSize(r);
                cv.drawText(letter, cx, cy - (text.descent() + text.ascent()) / 2, text);
            }
        }

        @Override public void setAlpha(int a) {
            fill.setAlpha(a);
            text.setAlpha(a);
        }

        @Override public void setColorFilter(ColorFilter f) {
            fill.setColorFilter(f);
            text.setColorFilter(f);
        }

        @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    }
}
