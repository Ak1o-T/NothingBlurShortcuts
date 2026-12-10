package com.nothing.blurshortcuts;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;

/**
 * Shared preference keys, defaults, and live-sync broadcast constants
 * shared between SettingsActivity and XposedInit (SystemUI + Nothing Launcher).
 */
public final class BlurPrefs {
    public static final String PACKAGE_NAME = "com.nothing.blurshortcuts";
    public static final String PREFS_NAME = "blur_prefs";
    public static final String ACTION_PREFS_CHANGED = "com.nothing.blurshortcuts.ACTION_PREFS_CHANGED";

    // Lockscreen
    public static final String KEY_LOCKSCREEN_SHORTCUTS = "lockscreen_shortcuts";
    public static final String KEY_LOCKSCREEN_NOTIFICATIONS = "lockscreen_notifications";

    // Heads-Up Notifications (HUN)
    public static final String KEY_HUN_BLUR = "hun_blur";

    // Volume Dialog
    public static final String KEY_VOLUME_BLUR = "volume_blur";

    // Recents / Overview (Nothing Launcher)
    public static final String KEY_RECENTS_PILL = "recents_pill";
    public static final String KEY_RECENTS_MENU = "recents_menu";
    public static final String KEY_RECENTS_CLEAR_ALL = "recents_clear_all";
    public static final String KEY_RECENTS_NO_MENU_DIM = "recents_no_menu_dim";

    // App UI appearance & localization
    public static final String KEY_APP_THEME = "app_theme";
    public static final String THEME_SYSTEM = "system";
    public static final String THEME_LIGHT = "light";
    public static final String THEME_DARK = "dark";
    public static final String THEME_MATERIAL = "material";
    public static final String KEY_DARK_AMOLED = "dark_amoled";
    public static final String KEY_MATERIAL_AMOLED = "material_amoled";
    public static final String KEY_APP_LANGUAGE = "app_language";
    public static final String LANG_SYSTEM = "system";

    public static final String[] ALL_KEYS = {
            KEY_LOCKSCREEN_SHORTCUTS,
            KEY_LOCKSCREEN_NOTIFICATIONS,
            KEY_HUN_BLUR,
            KEY_VOLUME_BLUR,
            KEY_RECENTS_PILL,
            KEY_RECENTS_MENU,
            KEY_RECENTS_CLEAR_ALL,
            KEY_RECENTS_NO_MENU_DIM
    };

    private BlurPrefs() {}

    /**
     * Opens SharedPreferences in MODE_WORLD_READABLE when LSPosed xposedsharedprefs is active,
     * falling back to MODE_PRIVATE if the module is not yet active.
     */
    @SuppressWarnings("deprecation")
    public static SharedPreferences openPrefs(Context ctx, boolean[] outWorldReadable) {
        try {
            SharedPreferences sp = ctx.getSharedPreferences(PREFS_NAME, Context.MODE_WORLD_READABLE);
            if (outWorldReadable != null && outWorldReadable.length > 0) {
                outWorldReadable[0] = true;
            }
            return sp;
        } catch (SecurityException se) {
            if (outWorldReadable != null && outWorldReadable.length > 0) {
                outWorldReadable[0] = false;
            }
            return ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        }
    }

    /**
     * Broadcasts all current boolean flags so SystemUI and Nothing Launcher update immediately
     * without requiring a reboot.
     */
    public static void broadcastAll(Context ctx, SharedPreferences sp) {
        Intent intent = new Intent(ACTION_PREFS_CHANGED);
        for (String key : ALL_KEYS) {
            intent.putExtra(key, sp.getBoolean(key, true));
        }
        try {
            ctx.sendBroadcast(intent);
        } catch (Throwable ignored) {}
    }
}
