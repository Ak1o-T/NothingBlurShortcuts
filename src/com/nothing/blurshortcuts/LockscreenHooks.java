package com.nothing.blurshortcuts;

import android.content.Context;
import android.content.res.Resources;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.provider.Settings;
import android.telephony.TelephonyManager;
import android.util.Log;
import android.view.View;
import android.view.WindowManager;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;

/**
 * Lock screen UI & UX hooks for Nothing OS 5.0 (Android 17):
 *  Stage 1 (Group A):
 *   1. Even lock screen shortcut margins + hide with lockscreen on unlock
 *   2. Hide navigation handle on lock screen + center indication text
 *   3. Unlock sound plays once (fixes double fingerprint unlock sound)
 *   4. No black flash on unlock (keeps wallpaper target while home relaunches)
 *   5. Lock screen media player spacing + clean hide on unlock
 */
public final class LockscreenHooks {
    private static final String TAG = "NothingBlurLS";

    private static volatile boolean sPrefShortcutSpacing = true;
    private static volatile boolean sPrefHideNavHandle = true;
    private static volatile boolean sPrefUnlockSoundOnce = true;
    private static volatile boolean sPrefKeepWallpaper = true;
    private static volatile boolean sPrefMediaSpacing = true;

    private static boolean sSystemUiInstalled = false;
    private static boolean sLauncherInstalled = false;
    private static boolean sSystemServerInstalled = false;

    private LockscreenHooks() {}

    public static void updatePrefs(boolean shortcutSpacing, boolean hideNavHandle,
                                   boolean unlockSoundOnce, boolean keepWallpaper,
                                   boolean mediaSpacing) {
        sPrefShortcutSpacing = shortcutSpacing;
        sPrefHideNavHandle = hideNavHandle;
        sPrefUnlockSoundOnce = unlockSoundOnce;
        sPrefKeepWallpaper = keepWallpaper;
        sPrefMediaSpacing = mediaSpacing;
    }

    // =========================================================================
    // Compose reflection helper (targets host SystemUI classloader)
    // =========================================================================
    private static final class ComposeHelper {
        final Class<?> modifierCls;
        final Method paddingMethod;
        final Method offsetMethod;

        ComposeHelper(ClassLoader cl) {
            Class<?> mod = null;
            Method pad = null;
            Method off = null;
            try {
                mod = Class.forName("androidx.compose.ui.Modifier", false, cl);
                Class<?> padCls = Class.forName("androidx.compose.foundation.layout.PaddingKt", false, cl);
                for (Method m : padCls.getDeclaredMethods()) {
                    if ("padding-qDBjuR0".equals(m.getName()) && m.getParameterTypes().length == 5) {
                        m.setAccessible(true);
                        pad = m;
                        break;
                    }
                }
                Class<?> offCls = Class.forName("androidx.compose.foundation.layout.OffsetKt", false, cl);
                for (Method m : offCls.getDeclaredMethods()) {
                    if ("offset-VpY3zN4".equals(m.getName()) && m.getParameterTypes().length == 3) {
                        m.setAccessible(true);
                        off = m;
                        break;
                    }
                }
            } catch (Throwable t) {
                Log.w(TAG, "ComposeHelper init partial: " + t.getMessage());
            }
            this.modifierCls = mod;
            this.paddingMethod = pad;
            this.offsetMethod = off;
        }

        boolean isModifier(Object val) {
            return val != null && modifierCls != null && modifierCls.isInstance(val);
        }

        Object offset(Object modifier, float xDp, float yDp) {
            if (offsetMethod == null || modifier == null) return modifier;
            try {
                return offsetMethod.invoke(null, modifier, xDp, yDp);
            } catch (Throwable ignored) {
                return modifier;
            }
        }

        Object padding(Object modifier, float startDp, float topDp, float endDp, float bottomDp) {
            if (paddingMethod == null || modifier == null) return modifier;
            try {
                return paddingMethod.invoke(null, modifier, startDp, topDp, endDp, bottomDp);
            } catch (Throwable ignored) {
                return modifier;
            }
        }
    }

    // =========================================================================
    // 1. Launcher side: Hide navigation gesture handle on lock screen
    // =========================================================================
    private static final long SYSUI_BOUNCER_SHOWING = 1L << 3;
    private static final long SYSUI_KEYGUARD_SHOWING = 1L << 6;
    private static final long SYSUI_KEYGUARD_OCCLUDED = 1L << 9;
    private static final long SYSUI_KEYGUARD_GOING_AWAY = 1L << 31;

    public static synchronized void initLauncher(ClassLoader cl) {
        if (sLauncherInstalled || cl == null) return;
        sLauncherInstalled = true;

        try {
            Class<?> ctrlCls = findClassSafe("com.android.launcher3.taskbar.StashedHandleViewController", cl);
            if (ctrlCls == null) return;
            final Field handleField = findFieldSafe(ctrlCls, "mStashedHandleView");
            Method update = ctrlCls.getDeclaredMethod("updateStateForSysuiFlags", long.class);
            XposedBridge.hookMethod(update, new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    if (handleField == null) return;
                    try {
                        Object v = handleField.get(param.thisObject);
                        if (!(v instanceof View)) return;
                        if (!sPrefHideNavHandle) {
                            ((View) v).setVisibility(View.VISIBLE);
                            return;
                        }
                        long flags = (Long) param.args[0];
                        boolean onLockscreen = (flags & (SYSUI_KEYGUARD_SHOWING | SYSUI_BOUNCER_SHOWING)) != 0L
                                && (flags & (SYSUI_KEYGUARD_OCCLUDED | SYSUI_KEYGUARD_GOING_AWAY)) == 0L;
                        ((View) v).setVisibility(onLockscreen ? View.INVISIBLE : View.VISIBLE);
                    } catch (Throwable ignored) {}
                }
            });
            Log.i(TAG, "Lockscreen nav handle hook installed");
        } catch (Throwable t) {
            Log.e(TAG, "initLauncher failed: " + t.getMessage());
        }
    }

    // =========================================================================
    // 2. SystemUI side: Shortcuts spacing, Indication offset, Unlock sound once, Media spacing
    // =========================================================================
    private static volatile boolean sUnlockSoundPlayed = false;
    private static volatile int sUnlockHideSeq = 0;

    public static synchronized void initSystemUI(final ClassLoader cl, final Context appCtx) {
        if (sSystemUiInstalled || cl == null) return;
        sSystemUiInstalled = true;

        final ComposeHelper compose = new ComposeHelper(cl);

        // 2a. LockscreenElement modifier hook (shared by Shortcut spacing & Indication offset)
        installLockscreenElementHook(cl, appCtx, compose);

        // 2b. Shortcuts hide cleanly with lockscreen on unlock
        installShortcutsUnlockHide(cl);

        // 2c. Unlock sound plays once
        installUnlockSoundOnce(cl);

        // 2d. Lockscreen media player spacing & clean hide on unlock
        installMediaStyle(cl, appCtx, compose);
    }

    private static void installLockscreenElementHook(final ClassLoader cl, final Context appCtx,
                                                     final ComposeHelper compose) {
        try {
            final String pkg = "com.android.systemui.keyguard.ui.composable.elements";
            Class<?> scopeCls = findClassSafe(pkg + ".LockscreenScopeImpl", cl);
            Class<?> keyCls = findClassSafe("com.android.compose.animation.scene.Key", cl);
            Class<?> modCls = findClassSafe("androidx.compose.ui.Modifier", cl);
            Class<?> composerCls = findClassSafe("androidx.compose.runtime.Composer", cl);
            if (scopeCls == null || keyCls == null || modCls == null || composerCls == null) {
                Log.w(TAG, "LockscreenScopeImpl classes not found");
                return;
            }

            final Object startKey = getLockscreenElementKey(cl, "getStart", "Shortcuts");
            final Object endKey = getLockscreenElementKey(cl, "getEnd", "Shortcuts");
            final Object indicationKey = getLockscreenElementKey(cl, "getIndicationArea", null);

            final Set<Object> shortcutKeys = new HashSet<>();
            if (startKey != null) shortcutKeys.add(startKey);
            if (endKey != null) shortcutKeys.add(endKey);

            Method elemMethod = scopeCls.getDeclaredMethod(
                    "LockscreenElement", keyCls, modCls, composerCls, int.class);
            XposedBridge.hookMethod(elemMethod, new XC_MethodHook() {
                private Float cachedLiftDp = null;

                private float getLiftDp() {
                    if (cachedLiftDp != null) return cachedLiftDp;
                    float lift = 16f;
                    try {
                        Context c = (appCtx != null) ? appCtx : XposedInit.sAppContext;
                        if (c != null) {
                            Resources r = c.getResources();
                            float d = r.getDisplayMetrics().density;
                            int sideId = r.getIdentifier("keyguard_affordance_horizontal_offset", "dimen", "com.android.systemui");
                            int botId = r.getIdentifier("nt_keyguard_lower_region_bottom_padding", "dimen", "com.android.systemui");
                            if (sideId != 0 && botId != 0 && d > 0f) {
                                float sideDp = r.getDimension(sideId) / d;
                                float botDp = r.getDimension(botId) / d;
                                lift = Math.max(0f, sideDp - botDp);
                            }
                        }
                    } catch (Throwable ignored) {}
                    cachedLiftDp = lift;
                    return lift;
                }

                @Override
                protected void beforeHookedMethod(MethodHookParam param) {
                    Object key = param.args[0];
                    Object modifier = param.args[1];
                    if (key == null || !compose.isModifier(modifier)) return;

                    if (sPrefShortcutSpacing && shortcutKeys.contains(key)) {
                        float lift = getLiftDp();
                        if (lift > 0.1f) {
                            param.args[1] = compose.offset(modifier, 0f, -lift);
                        }
                    } else if (sPrefHideNavHandle && key.equals(indicationKey)) {
                        try {
                            Context c = (appCtx != null) ? appCtx : XposedInit.sAppContext;
                            if (c != null && Settings.Secure.getInt(c.getContentResolver(), "navigation_mode", 0) == 2) {
                                param.args[1] = compose.offset(modifier, 0f, 16f / 3f);
                            }
                        } catch (Throwable ignored) {}
                    }
                }
            });
            Log.i(TAG, "LockscreenElement modifier hook installed");
        } catch (Throwable t) {
            Log.e(TAG, "installLockscreenElementHook failed: " + t.getMessage());
        }
    }

    private static void installShortcutsUnlockHide(ClassLoader cl) {
        try {
            String base = "com.android.systemui.keyguard.ui.viewmodel.LockscreenToGoneTransitionViewModel";
            int hooked = 0;
            for (int i = 0; i < 16; i++) {
                Class<?> lambdaCls = findClassSafe(base + "$$ExternalSyntheticLambda" + i, cl);
                if (lambdaCls == null) continue;
                for (Method m : lambdaCls.getDeclaredMethods()) {
                    if ("invoke".equals(m.getName()) && m.getParameterTypes().length == 1) {
                        XposedBridge.hookMethod(m, new XC_MethodHook() {
                            @Override
                            protected void afterHookedMethod(MethodHookParam param) {
                                if (!sPrefShortcutSpacing) return;
                                Object step = param.args[0];
                                Object res = param.getResult();
                                if (step instanceof Float && res instanceof Float) {
                                    float s = (Float) step;
                                    float r = (Float) res;
                                    if (Math.abs(r - (1f - s)) < 0.0001f) {
                                        param.setResult(0f);
                                    }
                                }
                            }
                        });
                        hooked++;
                    }
                }
            }
            if (hooked > 0) {
                Log.i(TAG, "Lockscreen shortcuts unlock-hide hooked (" + hooked + " lambdas)");
            }
        } catch (Throwable t) {
            Log.e(TAG, "installShortcutsUnlockHide failed: " + t.getMessage());
        }
    }

    private static void installUnlockSoundOnce(ClassLoader cl) {
        try {
            Class<?> mediatorCls = findClassSafe("com.android.systemui.keyguard.KeyguardViewMediator", cl);
            if (mediatorCls == null) return;

            final Method playSounds = mediatorCls.getDeclaredMethod("playSounds", boolean.class);
            playSounds.setAccessible(true);
            final Field phoneStateField = findFieldSafe(mediatorCls, "mPhoneState");
            final Handler mainHandler = new Handler(Looper.getMainLooper());

            Method handleShow = null;
            Method handleHide = null;
            for (Method m : mediatorCls.getDeclaredMethods()) {
                if ("handleShow".equals(m.getName()) && m.getParameterTypes().length == 1) handleShow = m;
                else if ("handleHide".equals(m.getName()) && m.getParameterTypes().length == 0) handleHide = m;
            }

            if (handleShow != null) {
                XposedBridge.hookMethod(handleShow, new XC_MethodHook() {
                    @Override
                    protected void beforeHookedMethod(MethodHookParam param) {
                        sUnlockSoundPlayed = false;
                        sUnlockHideSeq++;
                    }
                });
            }

            if (handleHide != null) {
                XposedBridge.hookMethod(handleHide, new XC_MethodHook() {
                    @Override
                    protected void beforeHookedMethod(MethodHookParam param) {
                        if (!sPrefUnlockSoundOnce) return;
                        final Object self = param.thisObject;
                        final int seq = ++sUnlockHideSeq;
                        mainHandler.postDelayed(new Runnable() {
                            @Override
                            public void run() {
                                if (!sPrefUnlockSoundOnce || seq != sUnlockHideSeq || sUnlockSoundPlayed) return;
                                try {
                                    Object state = (phoneStateField != null) ? phoneStateField.get(self) : null;
                                    if (TelephonyManager.EXTRA_STATE_IDLE.equals(state)) {
                                        playSounds.invoke(self, false);
                                    }
                                } catch (Throwable ignored) {}
                            }
                        }, 700L);
                    }
                });
            }

            XposedBridge.hookMethod(playSounds, new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam param) {
                    if (!sPrefUnlockSoundOnce) return;
                    boolean locked = (Boolean) param.args[0];
                    if (locked) {
                        sUnlockSoundPlayed = false;
                        return;
                    }
                    if (sUnlockSoundPlayed) {
                        param.setResult(null);
                        return;
                    }
                    sUnlockSoundPlayed = true;
                }
            });
            Log.i(TAG, "Unlock sound once hook installed");
        } catch (Throwable t) {
            Log.e(TAG, "installUnlockSoundOnce failed: " + t.getMessage());
        }
    }

    private static void installMediaStyle(final ClassLoader cl, final Context appCtx,
                                          final ComposeHelper compose) {
        try {
            Class<?> mediaKtCls = findClassSafe("com.android.systemui.media.remedia.ui.compose.MediaKt", cl);
            Class<?> locationCls = findClassSafe("com.android.systemui.media.remedia.ui.compose.Media$Location", cl);
            if (mediaKtCls != null && locationCls != null) {
                Method targetMedia = null;
                int modIdx = -1;
                int locIdx = -1;
                for (Method m : mediaKtCls.getDeclaredMethods()) {
                    if (m.getName().startsWith("Media-") && !m.getName().contains("$")) {
                        Class<?>[] pts = m.getParameterTypes();
                        int mi = -1, li = -1;
                        for (int i = 0; i < pts.length; i++) {
                            if (pts[i] == locationCls) li = i;
                            else if ("androidx.compose.ui.Modifier".equals(pts[i].getName())) mi = i;
                        }
                        if (li >= 0 && mi >= 0) {
                            targetMedia = m;
                            modIdx = mi;
                            locIdx = li;
                            break;
                        }
                    }
                }
                if (targetMedia != null) {
                    final int finalModIdx = modIdx;
                    final int finalLocIdx = locIdx;
                    XposedBridge.hookMethod(targetMedia, new XC_MethodHook() {
                        private Float cachedGutterDp = null;
                        private Float cachedExtraBottomDp = null;

                        private void ensureDimens() {
                            if (cachedGutterDp != null) return;
                            float gutter = 29f / 3f;
                            float divider = 4f;
                            try {
                                Context c = (appCtx != null) ? appCtx : XposedInit.sAppContext;
                                if (c != null) {
                                    Resources r = c.getResources();
                                    float d = r.getDisplayMetrics().density;
                                    int gId = r.getIdentifier("keyguard_status_view_bottom_margin", "dimen", "com.android.systemui");
                                    int dId = r.getIdentifier("notification_section_divider_height_lockscreen", "dimen", "com.android.systemui");
                                    if (gId != 0 && d > 0f) gutter = r.getDimension(gId) / d;
                                    if (dId != 0 && d > 0f) divider = r.getDimension(dId) / d;
                                }
                            } catch (Throwable ignored) {}
                            cachedGutterDp = gutter;
                            cachedExtraBottomDp = Math.max(0f, 2f * gutter - divider);
                        }

                        @Override
                        protected void beforeHookedMethod(MethodHookParam param) {
                            if (!sPrefMediaSpacing) return;
                            Object loc = param.args[finalLocIdx];
                            Object mod = param.args[finalModIdx];
                            if (!(loc instanceof Enum<?>) || !"LOCKSCREEN".equals(((Enum<?>) loc).name())) return;
                            if (!compose.isModifier(mod)) return;
                            ensureDimens();
                            param.args[finalModIdx] = compose.padding(mod, 0f, cachedGutterDp, 0f, cachedExtraBottomDp);
                        }
                    });
                    Log.i(TAG, "Lockscreen media spacing hook installed");
                }
            }

            // Hide media card immediately on unlock
            Class<?> vmCls = findClassSafe("com.android.systemui.keyguard.ui.viewmodel.KeyguardMediaViewModel", cl);
            if (vmCls != null) {
                Method fullyAwake = null;
                final List<Method> hideGetters = new ArrayList<>();
                for (Method m : vmCls.getDeclaredMethods()) {
                    if (m.getParameterTypes().length != 0) continue;
                    String n = m.getName();
                    if ("isFullyAwake".equals(n)) fullyAwake = m;
                    else if ("getHideByUnlockTransition".equals(n)
                            || "isKeyguardGoingAway".equals(n)
                            || "getHideByWakeToGoneTransition".equals(n)) {
                        m.setAccessible(true);
                        hideGetters.add(m);
                    }
                }
                if (fullyAwake != null && !hideGetters.isEmpty()) {
                    XposedBridge.hookMethod(fullyAwake, new XC_MethodHook() {
                        @Override
                        protected void afterHookedMethod(MethodHookParam param) {
                            if (!sPrefMediaSpacing) return;
                            if (!Boolean.TRUE.equals(param.getResult())) return;
                            for (Method hm : hideGetters) {
                                try {
                                    if (Boolean.TRUE.equals(hm.invoke(param.thisObject))) {
                                        param.setResult(false);
                                        return;
                                    }
                                } catch (Throwable ignored) {}
                            }
                        }
                    });
                }
            }
        } catch (Throwable t) {
            Log.e(TAG, "installMediaStyle failed: " + t.getMessage());
        }
    }

    // =========================================================================
    // 3. System framework side (android): No black flash on unlock
    // =========================================================================
    private static final long MAX_WALLPAPER_KEEP_MS = 600L;
    private static final int TYPE_NOTIFICATION_SHADE = 2040;
    private static volatile long sKeepWallpaperSince = 0L;

    public static synchronized void initSystemServer(ClassLoader cl) {
        if (sSystemServerInstalled || cl == null) return;
        sSystemServerInstalled = true;

        try {
            String ctrlName = "com.android.server.wm.WallpaperController";
            Class<?> ctrlCls = findClassSafe(ctrlName, cl);
            Class<?> resultCls = findClassSafe(ctrlName + "$FindWallpaperTargetResult", cl);
            Class<?> winStateCls = findClassSafe("com.android.server.wm.WindowState", cl);
            Class<?> dcCls = findClassSafe("com.android.server.wm.DisplayContent", cl);
            Class<?> tdaCls = findClassSafe("com.android.server.wm.TaskDisplayArea", cl);
            Class<?> taskCls = findClassSafe("com.android.server.wm.Task", cl);
            Class<?> arCls = findClassSafe("com.android.server.wm.ActivityRecord", cl);
            if (ctrlCls == null || resultCls == null || winStateCls == null || dcCls == null
                    || tdaCls == null || taskCls == null || arCls == null) {
                return;
            }

            final Field currentTargetF = findFieldSafe(ctrlCls, "mWallpaperTarget");
            final Field displayF = findFieldSafe(ctrlCls, "mDisplayContent");
            final Field newTargetF = findFieldSafe(resultCls, "wallpaperTarget");
            final Field arF = findFieldSafe(winStateCls, "mActivityRecord");
            final Field attrsF = findFieldSafe(winStateCls, "mAttrs");
            final Method isVisReq = findMethodSafe(winStateCls, "isVisibleRequested");
            final Method defaultArea = findMethodSafe(dcCls, "getDefaultTaskDisplayArea");
            final Method homeTask = findMethodSafe(tdaCls, "getRootHomeTask");
            final Method topAct = findMethodSafe(taskCls, "getTopNonFinishingActivity");
            final Method isRelaunching = findMethodSafe(arCls, "isRelaunching");

            Method updateTarget = ctrlCls.getDeclaredMethod("updateWallpaperWindowsTarget", resultCls);
            XposedBridge.hookMethod(updateTarget, new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam param) {
                    if (!sPrefKeepWallpaper) {
                        sKeepWallpaperSince = 0L;
                        return;
                    }
                    try {
                        Object result = param.args[0];
                        Object prev = currentTargetF.get(param.thisObject);
                        long now = SystemClock.uptimeMillis();
                        if (newTargetF.get(result) != null || prev == null || arF.get(prev) != null) {
                            sKeepWallpaperSince = 0L;
                            return;
                        }
                        WindowManager.LayoutParams lp = (WindowManager.LayoutParams) attrsF.get(prev);
                        if (lp == null || lp.type != TYPE_NOTIFICATION_SHADE) {
                            sKeepWallpaperSince = 0L;
                            return;
                        }
                        if (sKeepWallpaperSince != 0L) {
                            if (now - sKeepWallpaperSince <= MAX_WALLPAPER_KEEP_MS) {
                                newTargetF.set(result, prev);
                            }
                            return;
                        }
                        if (Boolean.TRUE.equals(isVisReq.invoke(prev))) {
                            Object dc = displayF.get(param.thisObject);
                            Object area = (dc != null) ? defaultArea.invoke(dc) : null;
                            Object home = (area != null) ? homeTask.invoke(area) : null;
                            Object top = (home != null) ? topAct.invoke(home) : null;
                            if (top != null && Boolean.TRUE.equals(isRelaunching.invoke(top))) {
                                sKeepWallpaperSince = now;
                                newTargetF.set(result, prev);
                            }
                        }
                    } catch (Throwable ignored) {}
                }
            });

            Method updateTokens = ctrlCls.getDeclaredMethod("updateWallpaperTokens", boolean.class, boolean.class);
            XposedBridge.hookMethod(updateTokens, new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam param) {
                    if (!sPrefKeepWallpaper) return;
                    long since = sKeepWallpaperSince;
                    if (since != 0L && SystemClock.uptimeMillis() - since <= MAX_WALLPAPER_KEEP_MS) {
                        param.args[0] = true;
                    }
                }
            });

            Log.i(TAG, "Unlock keep-wallpaper hook installed in system_server");
        } catch (Throwable t) {
            Log.e(TAG, "initSystemServer failed: " + t.getMessage());
        }
    }

    // =========================================================================
    // Reflection utilities
    // =========================================================================
    private static Object getLockscreenElementKey(ClassLoader cl, String getter, String nested) {
        try {
            String base = "com.android.systemui.plugins.keyguard.ui.composable.elements.LockscreenElementKeys";
            Class<?> cls = Class.forName(nested == null ? base : (base + "$" + nested), false, cl);
            Object instance = cls.getField("INSTANCE").get(null);
            return cls.getMethod(getter).invoke(instance);
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static Class<?> findClassSafe(String name, ClassLoader cl) {
        try {
            return XposedHelpers.findClass(name, cl);
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static Field findFieldSafe(Class<?> cls, String name) {
        Class<?> cur = cls;
        while (cur != null && cur != Object.class) {
            try {
                Field f = cur.getDeclaredField(name);
                f.setAccessible(true);
                return f;
            } catch (NoSuchFieldException ignored) {
                cur = cur.getSuperclass();
            }
        }
        return null;
    }

    private static Method findMethodSafe(Class<?> cls, String name, Class<?>... params) {
        Class<?> cur = cls;
        while (cur != null && cur != Object.class) {
            try {
                Method m = cur.getDeclaredMethod(name, params);
                m.setAccessible(true);
                return m;
            } catch (NoSuchMethodException ignored) {
                cur = cur.getSuperclass();
            }
        }
        return null;
    }
}
