package dev.malay.shelf;

import android.content.Intent;
import android.provider.Settings;

/** System settings screens that search can open: a title, words people type, and the intent action. */
final class SettingsCatalog {
    private SettingsCatalog() {}

    static final class Entry {
        final String title, action;
        final String[] keywords;

        Entry(String title, String action, String... keywords) {
            this.title = title;
            this.action = action;
            this.keywords = keywords;
        }

        int score(String query) { return Match.score(query, title, keywords); }
    }

    // The actions are compile-time constants, so this table loads without Android (unit tests).
    static final Entry[] ALL = {
            new Entry("Wi-Fi", Settings.ACTION_WIFI_SETTINGS, "wifi", "wireless", "network"),
            new Entry("Bluetooth", Settings.ACTION_BLUETOOTH_SETTINGS, "bt", "pair", "headphones"),
            new Entry("Internet", Settings.Panel.ACTION_INTERNET_CONNECTIVITY, "mobile data", "network", "cellular"),
            new Entry("Display", Settings.ACTION_DISPLAY_SETTINGS, "screen", "font size", "rotate"),
            new Entry("Brightness", Settings.ACTION_DISPLAY_SETTINGS, "screen", "dim"),
            new Entry("Dark theme", "android.settings.DARK_THEME_SETTINGS", // hidden in the SDK, exported by Settings
                    "dark mode", "night", "theme"),
            new Entry("Battery", Intent.ACTION_POWER_USAGE_SUMMARY, "power", "saver", "charge"),
            new Entry("Sound", Settings.ACTION_SOUND_SETTINGS, "volume", "ringtone", "vibrate"),
            new Entry("Notifications", Settings.ACTION_ALL_APPS_NOTIFICATION_SETTINGS, "alerts"),
            new Entry("Apps", Settings.ACTION_MANAGE_APPLICATIONS_SETTINGS, "applications", "uninstall", "app info"),
            new Entry("Default apps", Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS, "browser", "home app", "launcher"),
            new Entry("Storage", Settings.ACTION_INTERNAL_STORAGE_SETTINGS, "space", "disk"),
            new Entry("Location", Settings.ACTION_LOCATION_SOURCE_SETTINGS, "gps"),
            new Entry("Security", Settings.ACTION_SECURITY_SETTINGS, "lock screen", "password", "pin", "fingerprint"),
            new Entry("Privacy", Settings.ACTION_PRIVACY_SETTINGS, "permissions"),
            new Entry("Date & time", Settings.ACTION_DATE_SETTINGS, "clock", "time zone"),
            new Entry("Language", Settings.ACTION_LOCALE_SETTINGS, "locale", "region"),
            new Entry("Accessibility", Settings.ACTION_ACCESSIBILITY_SETTINGS, "talkback", "a11y"),
            new Entry("Hotspot & tethering", Settings.ACTION_WIRELESS_SETTINGS, "hotspot", "tethering"),
            new Entry("Airplane mode", Settings.ACTION_AIRPLANE_MODE_SETTINGS, "flight", "plane"),
            new Entry("NFC", Settings.ACTION_NFC_SETTINGS, "tap to pay", "contactless"),
            new Entry("Developer options", Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS, "developer", "adb", "usb debugging"),
            new Entry("About phone", Settings.ACTION_DEVICE_INFO_SETTINGS, "about", "version", "model", "build number"),
            new Entry("Wallpaper", Intent.ACTION_SET_WALLPAPER, "background", "style"),
    };
}
