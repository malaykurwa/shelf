package dev.malay.shelf;

import android.content.pm.ApplicationInfo;

/** A new folder's name: the category both apps share (as the Play Store files them), else "Folder". */
final class FolderNames {
    private FolderNames() {}

    static final String DEFAULT = "Folder";

    static String suggest(int a, int b) {
        if (a != b) return DEFAULT;
        switch (a) {
            case ApplicationInfo.CATEGORY_GAME: return "Games";
            case ApplicationInfo.CATEGORY_AUDIO: return "Music & audio";
            case ApplicationInfo.CATEGORY_VIDEO: return "Video";
            case ApplicationInfo.CATEGORY_IMAGE: return "Photos";
            case ApplicationInfo.CATEGORY_SOCIAL: return "Social";
            case ApplicationInfo.CATEGORY_NEWS: return "News";
            case ApplicationInfo.CATEGORY_MAPS: return "Travel";
            case ApplicationInfo.CATEGORY_PRODUCTIVITY: return "Productivity";
            case ApplicationInfo.CATEGORY_ACCESSIBILITY: return "Accessibility";
            default: return DEFAULT;
        }
    }
}
