package dev.malay.shelf;

import android.app.Activity;
import android.app.AlertDialog;
import android.appwidget.AppWidgetHost;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProviderInfo;
import android.content.Intent;
import android.content.pm.LauncherApps;
import android.content.pm.ShortcutInfo;
import android.graphics.drawable.Drawable;
import android.os.Bundle;
import android.widget.Toast;

/**
 * The confirmation Android shows when an app asks for an icon or widget on the home screen ("Add to
 * Home screen" in a browser, "Add widget" inside an app). It answers Android and leaves the result
 * in {@link PinInbox}.
 */
public class PinActivity extends Activity {
    private static final int REQ_BIND = 1;
    private static final String WIDGET_ID = "wid";

    private LauncherApps.PinItemRequest request;
    private int widgetId = -1;

    @Override
    protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        LauncherApps la = getSystemService(LauncherApps.class);
        request = la.getPinItemRequest(getIntent());
        if (request == null || !request.isValid()) {
            finish();
            return;
        }
        if (saved != null && saved.getInt(WIDGET_ID, -1) >= 0) {
            widgetId = saved.getInt(WIDGET_ID); // waiting for the permission screen
            return;
        }
        CharSequence label;
        Drawable icon = null;
        if (request.getRequestType() == LauncherApps.PinItemRequest.REQUEST_TYPE_SHORTCUT) {
            ShortcutInfo s = request.getShortcutInfo();
            if (s == null) {
                finish();
                return;
            }
            label = s.getShortLabel();
            try {
                icon = la.getShortcutBadgedIconDrawable(s, 0);
            } catch (SecurityException e) {
                U.warn(e);
                // no icon in the dialog
            }
        } else {
            AppWidgetProviderInfo info = request.getAppWidgetProviderInfo(this);
            if (info == null) {
                finish();
                return;
            }
            label = info.loadLabel(getPackageManager());
            icon = info.loadIcon(this, 0);
        }
        new AlertDialog.Builder(this, Th.dialog(this))
                .setTitle("Add to Home screen?")
                .setMessage(label)
                .setIcon(icon)
                .setNegativeButton("Cancel", (d, w) -> finish())
                .setPositiveButton("Add", (d, w) -> accept())
                .setOnCancelListener(d -> finish())
                .show();
    }

    @Override
    protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        out.putInt(WIDGET_ID, widgetId);
    }

    private void accept() {
        if (!request.isValid()) {
            done(false);
        } else if (request.getRequestType() == LauncherApps.PinItemRequest.REQUEST_TYPE_SHORTCUT) {
            ShortcutInfo s = request.getShortcutInfo();
            boolean ok = s != null && request.accept();
            if (ok) {
                PinInbox.addShortcut(this, s.getPackage(), s.getId(), String.valueOf(s.getShortLabel()),
                        AppKey.serial(this, s.getUserHandle()));
            }
            done(ok);
        } else {
            AppWidgetProviderInfo info = request.getAppWidgetProviderInfo(this);
            if (info == null) { // its app was removed or is updating while the dialog was up
                done(false);
                return;
            }
            widgetId = new AppWidgetHost(this, Widgets.HOST_ID).allocateAppWidgetId();
            if (AppWidgetManager.getInstance(this)
                    .bindAppWidgetIdIfAllowed(widgetId, info.getProfile(), info.provider, null)) {
                addWidget();
            } else {
                // First time: Android asks the user to allow this launcher to show the widget.
                startActivityForResult(new Intent(AppWidgetManager.ACTION_APPWIDGET_BIND)
                        .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId)
                        .putExtra(AppWidgetManager.EXTRA_APPWIDGET_PROVIDER, info.provider)
                        .putExtra(AppWidgetManager.EXTRA_APPWIDGET_PROVIDER_PROFILE, info.getProfile()), REQ_BIND);
            }
        }
    }

    @Override
    protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (res == RESULT_OK && request.isValid()) {
            addWidget();
        } else {
            new AppWidgetHost(this, Widgets.HOST_ID).deleteAppWidgetId(widgetId);
            done(false);
        }
    }

    private void addWidget() {
        AppWidgetProviderInfo info = request.getAppWidgetProviderInfo(this);
        Bundle b = new Bundle();
        b.putInt(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId);
        boolean ok = info != null && request.accept(b);
        if (ok) PinInbox.addWidget(this, info.provider, widgetId, AppKey.serial(this, info.getProfile()));
        else new AppWidgetHost(this, Widgets.HOST_ID).deleteAppWidgetId(widgetId);
        done(ok);
    }

    private void done(boolean added) {
        Toast.makeText(this, added ? "Added to Home screen" : "Not added", Toast.LENGTH_SHORT).show();
        finish();
    }
}
