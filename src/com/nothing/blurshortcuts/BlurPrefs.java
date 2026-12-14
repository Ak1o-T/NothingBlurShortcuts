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
    public static final String KEY_LS_SHORTCUT_SPACING = "ls_shortcut_spacing";
    public static final String KEY_LS_HIDE_NAV_HANDLE = "ls_hide_nav_handle";
    public static final String KEY_LS_UNLOCK_SOUND_ONCE = "ls_unlock_sound_once";
    public static final String KEY_LS_KEEP_WALLPAPER = "ls_keep_wallpaper";
    public static final String KEY_LS_MEDIA_SPACING = "ls_media_spacing";
    public static final String KEY_LS_WIDGET_AOD_CROSSFADE = "ls_widget_aod_crossfade";
    public static final String KEY_LS_UNLOCK_ZOOM = "ls_unlock_zoom";
    public static final String KEY_LS_WAKE_ANIM = "ls_wake_anim";

    // PIN Screen / Bouncer
    public static final String KEY_BOUNCER_MSG_SIZE = "bouncer_msg_size";
    public static final String KEY_BOUNCER_PIN_PAD = "bouncer_pin_pad";
    public static final String KEY_BOUNCER_PIN_DOTS = "bouncer_pin_dots";
    public static final String KEY_BOUNCER_EMERGENCY = "bouncer_emergency";
    public static final String KEY_BOUNCER_SWIPE = "bouncer_swipe";
    public static final String KEY_AOD_WAKE_LEAN = "aod_wake_lean";

    // Heads-Up Notifications (HUN)
    public static final String KEY_HUN_BLUR = "hun_blur";

    // Volume Dialog
    public static final String KEY_VOLUME_BLUR = "volume_blur";

    // Additional SystemUI Glass Surfaces
    public static final String KEY_TOAST_BLUR = "toast_blur";
    public static final String KEY_OVERLAY_BLUR = "overlay_blur";
    public static final String KEY_POWER_MENU_BLUR = "power_menu_blur";

    // Recents / Overview (Nothing Launcher)
    public static final String KEY_RECENTS_PILL = "recents_pill";
    public static final String KEY_RECENTS_MENU = "recents_menu";
    public static final String KEY_RECENTS_CLEAR_ALL = "recents_clear_all";
    public static final String KEY_RECENTS_NO_MENU_DIM = "recents_no_menu_dim";

    // Home Screen & Folder Icons Blur (Nothing Launcher)
    public static final String KEY_ICONS_WORKSPACE_BLUR = "icons_workspace_blur";
    public static final String KEY_ICONS_FOLDER_BLUR = "icons_folder_blur";
    public static final String KEY_ICONS_DRAG_BLUR = "icons_drag_blur";
    public static final String KEY_ICONS_ALL_APPS_MONO = "icons_all_apps_mono";

    // Polish, Transitions & Animations
    public static final String KEY_APP_TRANSITION_BLUR = "app_transition_blur";
    public static final String KEY_HUN_FLY = "hun_fly";
    public static final String KEY_VOLUME_MOTION = "volume_motion";
    public static final String KEY_GLASS_CORNER_RADIUS = "glass_corner_radius";
    public static final String KEY_NOTIF_POPUP_EXPO = "notif_popup_expo";
    public static final String KEY_SHADE_QS_EXPO = "shade_qs_expo";
    public static final String KEY_DRAWER_BACK = "drawer_back";
    public static final String KEY_THUMB_REACH = "thumb_reach";
    public static final String KEY_LAUNCHER_GESTURE_LEAN = "launcher_gesture_lean";
    public static final String KEY_LAUNCHER_ANIM_EXPO = "launcher_anim_expo";

    // Navigation
    public static final String KEY_NAV_HANDLE_WIDTH = "nav_handle_width";
    public static final String KEY_NAV_HANDLE_FOLLOW = "nav_handle_follow";
    public static final String KEY_BACK_GESTURE_AOSP = "back_gesture_aosp";
    public static final String KEY_IME_HIDE_BUTTON = "ime_hide_button";
    public static final String KEY_HAPTIC_NO_THROTTLE = "haptic_no_throttle";

    // Built-in Live Icon Generator
    public static final String KEY_ICON_GEN_ENABLED = "icon_gen_enabled";
    public static final String KEY_ICON_GEN_STYLE = "icon_gen_style";
    public static final String KEY_ICON_GEN_SCALE = "icon_gen_scale";
    public static final String KEY_ICON_GEN_CONTRAST = "icon_gen_contrast";
    public static final String KEY_ICON_GEN_OVERRIDES = "icon_gen_overrides";

    public static final String ICON_STYLE_MONOCHROME = "monochrome";
    public static final String ICON_STYLE_COLOR_GLASS = "color_glass";
    public static final String ICON_STYLE_SYSTEM = "system";
    public static final String ICON_STYLE_DEFAULT = "default";

    public static final int DEFAULT_ICON_GEN_SCALE = 100;     // 70..130 (%)
    public static final int DEFAULT_ICON_GEN_CONTRAST = 50;   // 0..100 (%)

    // Per-surface Glass Customizer (blur radius, tint opacity, tint mode)
    public static final String KEY_GLASS_TINT_MODE = "glass_tint_mode";
    public static final String GLASS_TINT_NOTHING = "nothing";
    public static final String GLASS_TINT_MATERIAL = "material";

    public static final String KEY_GLASS_HUN_BLUR = "glass_hun_blur";
    public static final String KEY_GLASS_HUN_OPACITY = "glass_hun_opacity";
    public static final String KEY_GLASS_VOL_BLUR = "glass_vol_blur";
    public static final String KEY_GLASS_VOL_OPACITY = "glass_vol_opacity";
    public static final String KEY_GLASS_RECENTS_BLUR = "glass_recents_blur";
    public static final String KEY_GLASS_RECENTS_OPACITY = "glass_recents_opacity";
    public static final String KEY_GLASS_WIDGET_BLUR = "glass_widget_blur";
    public static final String KEY_GLASS_WIDGET_OPACITY = "glass_widget_opacity";
    public static final String KEY_GLASS_TOAST_BLUR = "glass_toast_blur";
    public static final String KEY_GLASS_TOAST_OPACITY = "glass_toast_opacity";
    public static final String KEY_GLASS_POWER_BLUR = "glass_power_blur";
    public static final String KEY_GLASS_POWER_OPACITY = "glass_power_opacity";
    public static final String KEY_GLASS_OVERLAY_BLUR = "glass_overlay_blur";
    public static final String KEY_GLASS_OVERLAY_OPACITY = "glass_overlay_opacity";

    public static final int DEFAULT_GLASS_HUN_BLUR = 32;      // 0..64 dp
    public static final int DEFAULT_GLASS_VOL_BLUR = 28;      // 0..64 dp
    public static final int DEFAULT_GLASS_RECENTS_BLUR = 22;  // 0..64 dp
    public static final int DEFAULT_GLASS_WIDGET_BLUR = 15;   // 0..35 (15 = stock)
    public static final int DEFAULT_GLASS_TOAST_BLUR = 28;    // 0..64 dp
    public static final int DEFAULT_GLASS_POWER_BLUR = 28;    // 0..64 dp
    public static final int DEFAULT_GLASS_OVERLAY_BLUR = 28;  // 0..64 dp
    public static final int DEFAULT_GLASS_OPACITY = 50;       // 0..100% (50 = stock)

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
            KEY_LS_SHORTCUT_SPACING,
            KEY_LS_HIDE_NAV_HANDLE,
            KEY_LS_UNLOCK_SOUND_ONCE,
            KEY_LS_KEEP_WALLPAPER,
            KEY_LS_MEDIA_SPACING,
            KEY_LS_WIDGET_AOD_CROSSFADE,
            KEY_LS_UNLOCK_ZOOM,
            KEY_LS_WAKE_ANIM,
            KEY_BOUNCER_MSG_SIZE,
            KEY_BOUNCER_PIN_PAD,
            KEY_BOUNCER_PIN_DOTS,
            KEY_BOUNCER_EMERGENCY,
            KEY_BOUNCER_SWIPE,
            KEY_AOD_WAKE_LEAN,
            KEY_HUN_BLUR,
            KEY_VOLUME_BLUR,
            KEY_TOAST_BLUR,
            KEY_OVERLAY_BLUR,
            KEY_POWER_MENU_BLUR,
            KEY_RECENTS_PILL,
            KEY_RECENTS_MENU,
            KEY_RECENTS_CLEAR_ALL,
            KEY_RECENTS_NO_MENU_DIM,
            KEY_ICONS_WORKSPACE_BLUR,
            KEY_ICONS_FOLDER_BLUR,
            KEY_ICONS_DRAG_BLUR,
            KEY_ICONS_ALL_APPS_MONO,
            KEY_APP_TRANSITION_BLUR,
            KEY_HUN_FLY,
            KEY_VOLUME_MOTION,
            KEY_GLASS_CORNER_RADIUS,
            KEY_NOTIF_POPUP_EXPO,
            KEY_SHADE_QS_EXPO,
            KEY_DRAWER_BACK,
            KEY_THUMB_REACH,
            KEY_LAUNCHER_GESTURE_LEAN,
            KEY_LAUNCHER_ANIM_EXPO,
            KEY_NAV_HANDLE_WIDTH,
            KEY_NAV_HANDLE_FOLLOW,
            KEY_BACK_GESTURE_AOSP,
            KEY_IME_HIDE_BUTTON,
            KEY_HAPTIC_NO_THROTTLE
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
     * Broadcasts all current flags and icon generator settings so SystemUI and Nothing Launcher
     * update immediately without requiring a reboot.
     */
    public static void broadcastAll(Context ctx, SharedPreferences sp) {
        Intent intent = new Intent(ACTION_PREFS_CHANGED);
        for (String key : ALL_KEYS) {
            intent.putExtra(key, sp.getBoolean(key, true));
        }
        intent.putExtra(KEY_ICON_GEN_ENABLED, sp.getBoolean(KEY_ICON_GEN_ENABLED, true));
        intent.putExtra(KEY_ICON_GEN_STYLE, sp.getString(KEY_ICON_GEN_STYLE, ICON_STYLE_MONOCHROME));
        intent.putExtra(KEY_ICON_GEN_SCALE, sp.getInt(KEY_ICON_GEN_SCALE, DEFAULT_ICON_GEN_SCALE));
        intent.putExtra(KEY_ICON_GEN_CONTRAST, sp.getInt(KEY_ICON_GEN_CONTRAST, DEFAULT_ICON_GEN_CONTRAST));
        intent.putExtra(KEY_ICON_GEN_OVERRIDES, sp.getString(KEY_ICON_GEN_OVERRIDES, ""));
        intent.putExtra(KEY_GLASS_TINT_MODE, sp.getString(KEY_GLASS_TINT_MODE, GLASS_TINT_NOTHING));
        intent.putExtra(KEY_GLASS_HUN_BLUR, sp.getInt(KEY_GLASS_HUN_BLUR, DEFAULT_GLASS_HUN_BLUR));
        intent.putExtra(KEY_GLASS_HUN_OPACITY, sp.getInt(KEY_GLASS_HUN_OPACITY, DEFAULT_GLASS_OPACITY));
        intent.putExtra(KEY_GLASS_VOL_BLUR, sp.getInt(KEY_GLASS_VOL_BLUR, DEFAULT_GLASS_VOL_BLUR));
        intent.putExtra(KEY_GLASS_VOL_OPACITY, sp.getInt(KEY_GLASS_VOL_OPACITY, DEFAULT_GLASS_OPACITY));
        intent.putExtra(KEY_GLASS_RECENTS_BLUR, sp.getInt(KEY_GLASS_RECENTS_BLUR, DEFAULT_GLASS_RECENTS_BLUR));
        intent.putExtra(KEY_GLASS_RECENTS_OPACITY, sp.getInt(KEY_GLASS_RECENTS_OPACITY, DEFAULT_GLASS_OPACITY));
        intent.putExtra(KEY_GLASS_WIDGET_BLUR, sp.getInt(KEY_GLASS_WIDGET_BLUR, DEFAULT_GLASS_WIDGET_BLUR));
        intent.putExtra(KEY_GLASS_WIDGET_OPACITY, sp.getInt(KEY_GLASS_WIDGET_OPACITY, DEFAULT_GLASS_OPACITY));
        intent.putExtra(KEY_GLASS_TOAST_BLUR, sp.getInt(KEY_GLASS_TOAST_BLUR, DEFAULT_GLASS_TOAST_BLUR));
        intent.putExtra(KEY_GLASS_TOAST_OPACITY, sp.getInt(KEY_GLASS_TOAST_OPACITY, DEFAULT_GLASS_OPACITY));
        intent.putExtra(KEY_GLASS_POWER_BLUR, sp.getInt(KEY_GLASS_POWER_BLUR, DEFAULT_GLASS_POWER_BLUR));
        intent.putExtra(KEY_GLASS_POWER_OPACITY, sp.getInt(KEY_GLASS_POWER_OPACITY, DEFAULT_GLASS_OPACITY));
        intent.putExtra(KEY_GLASS_OVERLAY_BLUR, sp.getInt(KEY_GLASS_OVERLAY_BLUR, DEFAULT_GLASS_OVERLAY_BLUR));
        intent.putExtra(KEY_GLASS_OVERLAY_OPACITY, sp.getInt(KEY_GLASS_OVERLAY_OPACITY, DEFAULT_GLASS_OPACITY));
        try {
            ctx.sendBroadcast(intent);
        } catch (Throwable ignored) {}
    }
}
