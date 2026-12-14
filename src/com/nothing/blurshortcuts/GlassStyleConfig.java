package com.nothing.blurshortcuts;

import android.content.Context;
import android.graphics.Color;
import android.graphics.ColorMatrix;
import android.graphics.ColorMatrixColorFilter;
import android.graphics.RenderEffect;
import android.graphics.Shader;
import android.os.Build;
import android.view.View;

/**
 * Unified optical configuration, live per-surface Glass Customizer state, and view helpers
 * for NothingLayer frosted glass surfaces (inspired by Nothing OS FrostedBackdropConfig).
 */
public final class GlassStyleConfig {

    // Default optical constants
    public static final float HUN_BLUR_RADIUS_DP = 32.0f;
    public static final int HUN_LIGHT_TINT_ALPHA_BOOST = 24;
    public static final int HUN_LIGHT_TINT_ALPHA_MAX = 225;
    public static final int[] HUN_BORDER_COLORS_DARK = new int[]{0x64FFFFFF, 0x20FFFFFF, 0x36FFFFFF};
    public static final int[] HUN_BORDER_COLORS_LIGHT = new int[]{0x22000000, 0x16000000, 0x26000000};
    public static final float[] BORDER_GRADIENT_STOPS = new float[]{0.0f, 0.48f, 1.0f};

    public static final int VOLUME_STROKE_COLOR_DARK = 0x28FFFFFF;
    public static final int VOLUME_STROKE_COLOR_LIGHT = 0x1E000000;

    public static final float SNAPSHOT_BLUR_DOWNSCALE = 0.25f;
    public static final float SNAPSHOT_BLUR_UPSCALE = 4.0f;
    public static final float RECENTS_SATURATION_FACTOR = 1.18f;
    public static final int[] RECENTS_BORDER_COLORS_DARK = new int[]{0x64FFFFFF, 0x20FFFFFF, 0x36FFFFFF};
    public static final int[] RECENTS_BORDER_COLORS_LIGHT = new int[]{0x90FFFFFF, 0x38FFFFFF, 0x52FFFFFF};

    // Live per-surface Glass Customizer parameters (updated from XSharedPreferences & Broadcast)
    public static volatile String sTintMode = BlurPrefs.GLASS_TINT_NOTHING;
    public static volatile int sHunBlurDp = BlurPrefs.DEFAULT_GLASS_HUN_BLUR;
    public static volatile int sHunOpacity = BlurPrefs.DEFAULT_GLASS_OPACITY;
    public static volatile int sVolBlurDp = BlurPrefs.DEFAULT_GLASS_VOL_BLUR;
    public static volatile int sVolOpacity = BlurPrefs.DEFAULT_GLASS_OPACITY;
    public static volatile int sRecentsBlurDp = BlurPrefs.DEFAULT_GLASS_RECENTS_BLUR;
    public static volatile int sRecentsOpacity = BlurPrefs.DEFAULT_GLASS_OPACITY;
    public static volatile int sWidgetBlurRadius = BlurPrefs.DEFAULT_GLASS_WIDGET_BLUR;
    public static volatile int sWidgetOpacity = BlurPrefs.DEFAULT_GLASS_OPACITY;
    public static volatile int sToastBlurDp = BlurPrefs.DEFAULT_GLASS_TOAST_BLUR;
    public static volatile int sToastOpacity = BlurPrefs.DEFAULT_GLASS_OPACITY;
    public static volatile int sPowerBlurDp = BlurPrefs.DEFAULT_GLASS_POWER_BLUR;
    public static volatile int sPowerOpacity = BlurPrefs.DEFAULT_GLASS_OPACITY;
    public static volatile int sOverlayBlurDp = BlurPrefs.DEFAULT_GLASS_OVERLAY_BLUR;
    public static volatile int sOverlayOpacity = BlurPrefs.DEFAULT_GLASS_OPACITY;

    private static ColorMatrixColorFilter sRecentsSaturationFilter;
    private static volatile int sCachedAccentDark = 0;
    private static volatile int sCachedAccentLight = 0;
    private static volatile long sAccentCacheTs = 0L;

    private GlassStyleConfig() {}

    /**
     * Updates live Glass Customizer settings. Returns true if widget blur radius changed
     * (requiring FrostedBackdropProvider to rebuild its blurred wallpaper bitmap).
     */
    public static boolean updateLive(
            String tintMode,
            int hunBlurDp, int hunOpacity,
            int volBlurDp, int volOpacity,
            int recentsBlurDp, int recentsOpacity,
            int widgetBlurRadius, int widgetOpacity
    ) {
        int prevWidgetBlur = sWidgetBlurRadius;
        sTintMode = BlurPrefs.GLASS_TINT_MATERIAL.equals(tintMode)
                ? BlurPrefs.GLASS_TINT_MATERIAL
                : BlurPrefs.GLASS_TINT_NOTHING;
        sHunBlurDp = clamp(hunBlurDp, 0, 64);
        sHunOpacity = clamp(hunOpacity, 0, 100);
        sVolBlurDp = clamp(volBlurDp, 0, 64);
        sVolOpacity = clamp(volOpacity, 0, 100);
        sRecentsBlurDp = clamp(recentsBlurDp, 0, 64);
        sRecentsOpacity = clamp(recentsOpacity, 0, 100);
        sWidgetBlurRadius = clamp(widgetBlurRadius, 0, 35);
        sWidgetOpacity = clamp(widgetOpacity, 0, 100);
        return sWidgetBlurRadius != prevWidgetBlur;
    }

    public static void updateSystemGlass(
            int toastBlurDp, int toastOpacity,
            int powerBlurDp, int powerOpacity,
            int overlayBlurDp, int overlayOpacity
    ) {
        sToastBlurDp = clamp(toastBlurDp, 0, 64);
        sToastOpacity = clamp(toastOpacity, 0, 100);
        sPowerBlurDp = clamp(powerBlurDp, 0, 64);
        sPowerOpacity = clamp(powerOpacity, 0, 100);
        sOverlayBlurDp = clamp(overlayBlurDp, 0, 64);
        sOverlayOpacity = clamp(overlayOpacity, 0, 100);
    }

    private static int clamp(int v, int min, int max) {
        return Math.max(min, Math.min(max, v));
    }

    /**
     * Adjusts a base frosted glass ARGB tint color using the selected tint mode
     * (Neutral Nothing vs Material You wallpaper accent) and opacity slider (0..100%, 50 = stock).
     */
    public static int adjustTintColor(Context ctx, int baseColor, boolean isDark, int opacityPct) {
        int r = Color.red(baseColor);
        int g = Color.green(baseColor);
        int b = Color.blue(baseColor);
        int a = Color.alpha(baseColor);

        if (BlurPrefs.GLASS_TINT_MATERIAL.equals(sTintMode) && ctx != null && Build.VERSION.SDK_INT >= 31) {
            try {
                long now = android.os.SystemClock.uptimeMillis();
                int accent = isDark ? sCachedAccentDark : sCachedAccentLight;
                if (accent == 0 || (now - sAccentCacheTs) > 2000L) {
                    sCachedAccentDark = ctx.getColor(android.R.color.system_accent1_500);
                    sCachedAccentLight = ctx.getColor(android.R.color.system_accent1_300);
                    sAccentCacheTs = now;
                    accent = isDark ? sCachedAccentDark : sCachedAccentLight;
                }
                float mix = isDark ? 0.48f : 0.45f;
                r = Math.round(r * (1f - mix) + Color.red(accent) * mix);
                g = Math.round(g * (1f - mix) + Color.green(accent) * mix);
                b = Math.round(b * (1f - mix) + Color.blue(accent) * mix);
            } catch (Throwable ignored) {}
        }

        int p = clamp(opacityPct, 0, 100);
        float scale;
        if (p <= 50) {
            scale = p / 50.0f;
        } else {
            scale = 1.0f + ((p - 50) / 50.0f) * 0.85f;
        }
        int newA = clamp(Math.round(a * scale), 0, 242);
        return Color.argb(newA, clamp(r, 0, 255), clamp(g, 0, 255), clamp(b, 0, 255));
    }

    /** Returns true if the user customized widget blur radius away from stock (15). */
    public static boolean isCustomWidgetBlur() {
        return sWidgetBlurRadius != BlurPrefs.DEFAULT_GLASS_WIDGET_BLUR;
    }

    /** Returns true if the user customized widget tint opacity or Material You tint mode. */
    public static boolean isCustomWidgetTint() {
        return sWidgetOpacity != BlurPrefs.DEFAULT_GLASS_OPACITY
                || BlurPrefs.GLASS_TINT_MATERIAL.equals(sTintMode);
    }

    /**
     * Prevents Android's Override Force-Dark from inverting or muddying frosted glass
     * tint/border colors on custom glass surfaces (API 29+).
     */
    public static void disableForceDark(View view) {
        if (view != null && Build.VERSION.SDK_INT >= 29) {
            try {
                if (view.isForceDarkAllowed()) {
                    view.setForceDarkAllowed(false);
                }
            } catch (Throwable ignored) {}
        }
    }

    /**
     * Builds a chained GPU RenderEffect for Recents glass: Gaussian blur + subtle Lucent
     * saturation boost so blurred app cards keep vibrant color depth instead of graying out.
     */
    public static RenderEffect createRecentsBlurEffect(float scaledBlurPx) {
        if (Build.VERSION.SDK_INT < 31) return null;
        if (scaledBlurPx < 0.5f) return null;
        RenderEffect blur = RenderEffect.createBlurEffect(scaledBlurPx, scaledBlurPx, Shader.TileMode.CLAMP);
        try {
            if (sRecentsSaturationFilter == null) {
                ColorMatrix cm = new ColorMatrix();
                cm.setSaturation(RECENTS_SATURATION_FACTOR);
                sRecentsSaturationFilter = new ColorMatrixColorFilter(cm);
            }
            RenderEffect sat = RenderEffect.createColorFilterEffect(sRecentsSaturationFilter);
            return RenderEffect.createChainEffect(sat, blur);
        } catch (Throwable ignored) {
            return blur;
        }
    }
}
