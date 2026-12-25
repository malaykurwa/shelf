package dev.malay.shelf;

import android.app.Activity;
import android.appwidget.AppWidgetHost;
import android.appwidget.AppWidgetHostView;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProviderInfo;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.ApplicationInfo;
import android.content.pm.LauncherApps;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.os.Bundle;
import android.os.UserHandle;
import android.util.DisplayMetrics;
import android.view.Gravity;
import android.view.View;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;

/** The home screen's widgets: the picker, adding (bind and setup screens), placed views and resizing. */
final class Widgets {
    static final int HOST_ID = 1024;
    private static final int REQ_BIND = 71, REQ_CONFIGURE = 72, REQ_RECONFIGURE = 74;

    private final LauncherActivity host;
    private final AppWidgetHost appWidgets;
    private final AppWidgetManager awm;
    /** The widget being added while the system asks permission or its setup screen is open. */
    private int pendingWidgetId = -1;
    private AppWidgetProviderInfo pendingInfo;
    private Store.Spot pendingSpot;

    Widgets(LauncherActivity h) {
        host = h;
        awm = AppWidgetManager.getInstance(h);
        appWidgets = new AppWidgetHost(h, HOST_ID) {
            @Override
            protected AppWidgetHostView onCreateView(Context c, int id, AppWidgetProviderInfo info) {
                return new WidgetHostView(c);
            }
        };
    }

    void startListening() {
        try {
            appWidgets.startListening();
        } catch (Exception e) {
            U.warn(e);
        }
    }

    void stopListening() {
        try {
            appWidgets.stopListening();
        } catch (Exception e) {
            U.warn(e);
        }
    }

    AppWidgetProviderInfo info(int widgetId) { return awm.getAppWidgetInfo(widgetId); }

    void delete(int widgetId) { appWidgets.deleteAppWidgetId(widgetId); }

    void release(List<Integer> ids) {
        for (int id : ids) delete(id);
    }

    private int cellWidthDp() {
        DisplayMetrics dm = host.getResources().getDisplayMetrics();
        return Math.round((dm.widthPixels / dm.density - 16) / host.cols);
    }

    private int cellHeightDp() {
        DisplayMetrics dm = host.getResources().getDisplayMetrics();
        return Math.round((dm.heightPixels / dm.density - 190) / host.rows);
    }

    View makeView(Item it) {
        View.OnLongClickListener lift = v -> {
            host.beginDragFromWidget(it, v);
            return true;
        };
        AppWidgetProviderInfo info = info(it.widgetId);
        AppWidgetHostView hv = null;
        if (info != null) {
            try {
                hv = appWidgets.createView(host, it.widgetId, info);
            } catch (Exception e) {
                U.warn(e);
            }
        }
        if (hv == null) {
            // The provider is updating or gone for now. Keep the widget (and its place) so it can
            // come back; Remove in its menu deletes it for good.
            TextView ph = new TextView(host);
            ph.setText(R.string.widget_unavailable);
            ph.setTextColor(Color.argb(190, 255, 255, 255));
            ph.setTextSize(12);
            ph.setGravity(Gravity.CENTER);
            ph.setOnLongClickListener(lift);
            if (host.dragging && host.dragItem == it) ph.setAlpha(0f);
            return ph;
        }
        int w = cellWidthDp() * it.spanX, h = cellHeightDp() * it.spanY;
        hv.updateAppWidgetSize(new Bundle(), w, h, w, h);
        hv.setOnLongClickListener(lift);
        if (host.dragging && host.dragItem == it) hv.setAlpha(0f); // the lifted widget stays hidden after any rebuild
        return hv;
    }

    /** Cells a provider wants (uses its declared target cells, else the classic 70n-30 rule). */
    int[] spansFor(AppWidgetProviderInfo info) {
        float d = host.getResources().getDisplayMetrics().density;
        int sx = info.targetCellWidth > 0 ? info.targetCellWidth : (int) Math.ceil((info.minWidth / d + 30) / 70f);
        int sy = info.targetCellHeight > 0 ? info.targetCellHeight : (int) Math.ceil((info.minHeight / d + 30) / 70f);
        return new int[]{Math.max(1, Math.min(host.cols, sx)), Math.max(1, Math.min(host.rows, sy))};
    }

    /** Widgets on offer in every profile but private space. */
    private List<AppWidgetProviderInfo> providers() {
        ArrayList<AppWidgetProviderInfo> out = new ArrayList<>();
        for (UserHandle u : host.getSystemService(LauncherApps.class).getProfiles()) {
            if (!host.apps.isPrivate(host.apps.serialOf(u))) out.addAll(awm.getInstalledProvidersForProfile(u));
        }
        return out;
    }

    void showPicker() {
        PackageManager pm = host.getPackageManager();
        HashMap<String, String> appLabels = new HashMap<>();
        ArrayList<WidgetCatalog.Entry<AppWidgetProviderInfo>> all = new ArrayList<>();
        for (AppWidgetProviderInfo info : providers()) {
            if ((info.widgetCategory & AppWidgetProviderInfo.WIDGET_CATEGORY_HOME_SCREEN) == 0
                    || (info.widgetFeatures & AppWidgetProviderInfo.WIDGET_FEATURE_HIDE_FROM_PICKER) != 0) continue;
            // one group per app and profile
            String group = AppKey.pkg(info.provider.getPackageName(), host.apps.serialOf(info.getProfile()));
            String app = appLabels.computeIfAbsent(group, k -> appLabel(info));
            CharSequence desc = info.loadDescription(host);
            int[] sp = spansFor(info);
            WidgetSpans.Span def = new WidgetSpans.Span(sp[0], sp[1]);
            all.add(new WidgetCatalog.Entry<>(group, app, info.loadLabel(pm), desc == null ? "" : desc.toString(),
                    def, WidgetSpans.choices(spanRange(info, def), def), info.resizeMode != AppWidgetProviderInfo.RESIZE_NONE, info));
        }
        if (all.isEmpty()) {
            toast("No widgets available");
            return;
        }
        float d = host.getResources().getDisplayMetrics().density;
        host.widgetPicker.open(all, Math.round(cellWidthDp() * d), Math.round(cellHeightDp() * d));
    }

    private String appLabel(AppWidgetProviderInfo info) {
        String pkg = info.provider.getPackageName();
        try {
            PackageManager pm = host.getPackageManager();
            ApplicationInfo ai = host.getSystemService(LauncherApps.class).getApplicationInfo(pkg, 0, info.getProfile());
            return String.valueOf(pm.getUserBadgedLabel(pm.getApplicationLabel(ai), info.getProfile()));
        } catch (Exception e) {
            U.warn(e);
            return pkg;
        }
    }

    /**
     * The sizes a widget can take on this grid: from its minimum resize size (else its minimum
     * size) to its maximum resize size (else the grid), only along the axes it resizes in, and
     * always including {@code size} (its default, or its current size once placed).
     */
    private WidgetSpans.Range spanRange(AppWidgetProviderInfo info, WidgetSpans.Span size) {
        int[] def = {size.x, size.y};
        float d = host.getResources().getDisplayMetrics().density, cw = cellWidthDp(), ch = cellHeightDp();
        boolean rx = (info.resizeMode & AppWidgetProviderInfo.RESIZE_HORIZONTAL) != 0;
        boolean ry = (info.resizeMode & AppWidgetProviderInfo.RESIZE_VERTICAL) != 0;
        int minX = rx ? WidgetSpans.cells((info.minResizeWidth > 0 ? info.minResizeWidth : info.minWidth) / d, cw) : def[0];
        int minY = ry ? WidgetSpans.cells((info.minResizeHeight > 0 ? info.minResizeHeight : info.minHeight) / d, ch) : def[1];
        int maxX = !rx ? def[0] : info.maxResizeWidth > 0 ? WidgetSpans.cells(info.maxResizeWidth / d, cw) : host.cols;
        int maxY = !ry ? def[1] : info.maxResizeHeight > 0 ? WidgetSpans.cells(info.maxResizeHeight / d, ch) : host.rows;
        return WidgetSpans.range(new WidgetSpans.Span(def[0], def[1]), new WidgetSpans.Span(minX, minY),
                new WidgetSpans.Span(maxX, maxY), host.cols, host.rows);
    }

    /** Picker: add the widget at this size in the first free spot, starting on the current page. */
    void addAtFreeSpot(AppWidgetProviderInfo info, WidgetSpans.Span size) {
        Store.Spot spot = host.store.freeSpot(null, host.pager.getCurrentPage(), size.x, size.y, host.cols, host.rows);
        if (spot == null) {
            toast("No room on the home screen");
            return;
        }
        startAdd(info, spot);
    }

    /** Binds the widget (asking the user the first time), runs its setup screen if any, then puts it at {@code spot}. */
    void startAdd(AppWidgetProviderInfo info, Store.Spot spot) {
        pendingInfo = info;
        pendingSpot = spot;
        pendingWidgetId = appWidgets.allocateAppWidgetId();
        prefs().edit().putInt("pendW", pendingWidgetId)
                .putString("pendP", info.provider.flattenToString()).putString("pendS", spot.flatten())
                .putLong("pendU", host.apps.serialOf(info.getProfile())).apply();
        boolean bound = false;
        try {
            bound = awm.bindAppWidgetIdIfAllowed(pendingWidgetId, info.getProfile(), info.provider, null);
        } catch (Exception e) {
            U.warn(e);
        }
        if (bound) {
            configureOrAdd();
        } else {
            // First time: Android asks the user to allow this launcher to show the widget.
            Intent i = new Intent(AppWidgetManager.ACTION_APPWIDGET_BIND)
                    .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, pendingWidgetId)
                    .putExtra(AppWidgetManager.EXTRA_APPWIDGET_PROVIDER, info.provider)
                    .putExtra(AppWidgetManager.EXTRA_APPWIDGET_PROVIDER_PROFILE, info.getProfile());
            try {
                host.startActivityForResult(i, REQ_BIND);
            } catch (Exception e) {
                U.warn(e);
                cancelPending("Can't add this widget");
            }
        }
    }

    private void configureOrAdd() {
        if (pendingInfo != null && pendingInfo.configure != null) {
            try {
                appWidgets.startAppWidgetConfigureActivityForResult(host, pendingWidgetId, 0, REQ_CONFIGURE, null);
                return;
            } catch (Exception e) {
                U.warn(e); // no usable configure screen: add it with defaults
            }
        }
        addPending();
    }

    /** After the screen was rebuilt in the middle of adding a widget: pick the pending one up again. */
    void restorePending() {
        SharedPreferences sp = prefs();
        int id = sp.getInt("pendW", -1);
        String prov = sp.getString("pendP", null);
        Store.Spot spot = Store.Spot.parse(sp.getString("pendS", null));
        if (id < 0 || prov == null || pendingWidgetId >= 0) return;
        ComponentName cn = ComponentName.unflattenFromString(prov);
        long user = sp.getLong("pendU", 0);
        if (spot != null) {
            for (AppWidgetProviderInfo i : providers()) {
                if (i.provider.equals(cn) && host.apps.serialOf(i.getProfile()) == user) {
                    pendingInfo = i;
                    pendingWidgetId = id;
                    pendingSpot = spot;
                    return;
                }
            }
        }
        delete(id);
        forgetPending();
    }

    private void addPending() {
        if (pendingInfo == null || pendingWidgetId < 0 || pendingSpot == null) return;
        Item w = host.store.newWidget(pendingInfo.provider, host.apps.serialOf(pendingInfo.getProfile()),
                pendingWidgetId, pendingSpot.spanX, pendingSpot.spanY);
        if (!host.store.placeWidgetAt(w, pendingSpot, host.cols, host.rows)) {
            cancelPending("No room there");
            return;
        }
        forgetPending();
        host.store.normalize();
        host.store.save();
        host.rebind();
        host.pager.jumpToPage(w.page);
        host.dots.setPos(w.page);
    }

    private void cancelPending(String msg) {
        if (pendingWidgetId >= 0) delete(pendingWidgetId);
        forgetPending();
        host.rebind(); // a widget dropped on a new page leaves that page showing until it is added
        if (msg != null) toast(msg);
    }

    private void forgetPending() {
        pendingInfo = null;
        pendingSpot = null;
        pendingWidgetId = -1;
        prefs().edit().remove("pendW").remove("pendP").remove("pendS").apply();
    }

    void onActivityResult(int req, int res) {
        if (req == REQ_BIND) {
            if (res == Activity.RESULT_OK) configureOrAdd();
            else cancelPending(null);
        } else if (req == REQ_CONFIGURE) {
            if (res == Activity.RESULT_OK) addPending();
            else cancelPending(null);
        }
    }

    /** Reopens a placed widget's own setup screen. */
    void reconfigure(Item w) {
        try {
            appWidgets.startAppWidgetConfigureActivityForResult(host, w.widgetId, 0, REQ_RECONFIGURE, null);
        } catch (Exception e) {
            U.warn(e);
            toast("Not available on this device");
        }
    }

    void remove(Item w) {
        delete(w.widgetId);
        host.store.remove(w);
        host.store.normalize();
        host.store.save();
        host.rebind();
    }

    /** Resize: a frame with edge handles around the widget; it keeps its new size when the frame closes. */
    void startResize(Item w) {
        AppWidgetProviderInfo info = info(w.widgetId);
        WidgetSpans.Span now = new WidgetSpans.Span(w.spanX, w.spanY);
        WidgetSpans.Range r = info != null ? spanRange(info, now)
                : WidgetSpans.range(now, new WidgetSpans.Span(1, 1), new WidgetSpans.Span(host.cols, host.rows),
                        host.cols, host.rows);
        if (r.min.equals(r.max)) {
            toast("This widget has one size");
            return;
        }
        host.resizeFrame.open((CellLayout) host.pager.getPage(w.page), new WidgetSpans.Area(w.x, w.y, now), r,
                a -> host.store.areaFree(w, w.page, a.x, a.y, a.span.x, a.span.y, host.cols, host.rows),
                a -> {
                    if (host.store.resizeWidget(w, a.x, a.y, a.span.x, a.span.y, host.cols, host.rows)) {
                        host.store.save();
                        host.rebind();
                    }
                });
    }

    private SharedPreferences prefs() { return host.getSharedPreferences("prefs", Context.MODE_PRIVATE); }

    private void toast(String s) { Toast.makeText(host, s, Toast.LENGTH_SHORT).show(); }
}
