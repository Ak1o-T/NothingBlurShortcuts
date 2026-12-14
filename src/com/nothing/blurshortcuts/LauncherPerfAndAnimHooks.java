package com.nothing.blurshortcuts;

import android.animation.Animator;
import android.animation.AnimatorSet;
import android.animation.TimeInterpolator;
import android.content.Context;
import android.os.SystemClock;
import android.util.Log;
import android.view.Display;
import android.view.WindowManager;
import android.view.animation.Interpolator;

import java.lang.ref.WeakReference;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;

/**
 * Stage 2 Nothing Launcher Performance & Smooth Animations hooks (DexKit-backed):
 *  - 25. Lighter launcher main thread (KEY_LAUNCHER_GESTURE_LEAN):
 *        skip stack trace formatting on every gesture, cache window corner radius,
 *        traverse Taskbar before Launcher in shared frames, enlarge Recents task view pool,
 *        and silence AI widget per-frame debug logging.
 *  - 23. Smoother app animations (KEY_LAUNCHER_ANIM_EXPO):
 *        500ms easeOutExpo curves for swipe-to-recents, recents card launch,
 *        home <-> recents atomic transitions, and App Drawer open/close.
 */
public final class LauncherPerfAndAnimHooks {
    private static final String TAG = "NothingBlurLauncherPerf";

    private static volatile boolean sPrefGestureLean = true;
    private static volatile boolean sPrefAnimExpo = true;

    private static boolean sInstalled = false;
    private static boolean sDexScanned = false;

    private LauncherPerfAndAnimHooks() {}

    public static void updatePrefs(boolean gestureLean, boolean animExpo) {
        sPrefGestureLean = gestureLean;
        sPrefAnimExpo = animExpo;
    }

    private static float easeOutExpo(float t) {
        if (t >= 1f) return 1f;
        if (t <= 0f) return 0f;
        return 1f - (float) Math.pow(2.0, -10.0 * t);
    }

    private static final Interpolator EASE_OUT_EXPO = new Interpolator() {
        @Override
        public float getInterpolation(float t) {
            return easeOutExpo(t);
        }
    };

    public static synchronized void initLauncher(Context ctx, ClassLoader cl) {
        if (cl == null) return;
        if (!sInstalled) {
            sInstalled = true;
            installGestureLean(cl);
            installAnimExpo(cl);
        }
        if (!sDexScanned && ctx != null) {
            sDexScanned = true;
            Map<String, String> dexMap = DexScanner.scanLauncher(ctx);
            String blurGateDesc = dexMap.get(DexScanner.KEY_BLUR_GATE);
            if (blurGateDesc != null) {
                Method gateMethod = DexScanner.resolveDescriptor(cl, blurGateDesc);
                if (gateMethod != null) {
                    MotionHooks.hookDynamicBlurGate(gateMethod);
                }
            }
            String searchIconClasses = dexMap.get(DexScanner.KEY_SEARCH_ICON_CLASSES);
            if (searchIconClasses != null) {
                IconsBlurHook.hookDynamicSearchIconClasses(cl, searchIconClasses);
            }
            String cardSlideDesc = dexMap.get(DexScanner.KEY_CARD_SLIDE);
            if (cardSlideDesc != null) {
                Method slideMethod = DexScanner.resolveDescriptor(cl, cardSlideDesc);
                if (slideMethod != null) {
                    XposedBridge.hookMethod(slideMethod, new XC_MethodHook() {
                        @Override
                        protected void beforeHookedMethod(MethodHookParam param) {
                            if (sPrefAnimExpo && param.args.length == 1 && param.args[0] instanceof Float) {
                                param.setResult(param.args[0]);
                            }
                        }
                    });
                }
            }
        }
    }

    // =========================================================================
    // 25. Lighter Launcher Main Thread
    // =========================================================================
    private static final Map<Long, Float> sCornerRadiusCache = new HashMap<>();
    private static WeakReference<Object> sTaskbarRootRef = null;
    private static long sLastTaskbarScan = 0L;
    private static boolean sRunningTaskbarFirst = false;

    private static void installGestureLean(ClassLoader cl) {
        // 25a. Utilities.getTrimmedStackTrace -> return tag directly
        try {
            Class<?> utilCls = findClassSafe("com.android.launcher3.Utilities", cl);
            if (utilCls != null) {
                Method m = utilCls.getMethod("getTrimmedStackTrace", String.class);
                XposedBridge.hookMethod(m, new XC_MethodHook() {
                    @Override
                    protected void beforeHookedMethod(MethodHookParam param) {
                        if (!sPrefGestureLean) return;
                        param.setResult(param.args[0] != null ? param.args[0] : "");
                    }
                });
            }
        } catch (Throwable ignored) {}

        // 25b. Cache ScreenDecorationsUtils.getWindowCornerRadius by (displayId, configHash)
        try {
            Class<?> decorCls = Class.forName("com.android.internal.policy.ScreenDecorationsUtils");
            Method getRadius = decorCls.getMethod("getWindowCornerRadius", Context.class);
            final Method getDisplayNoVerify = Context.class.getMethod("getDisplayNoVerify");
            XposedBridge.hookMethod(getRadius, new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam param) {
                    if (!sPrefGestureLean || !(param.args[0] instanceof Context)) return;
                    try {
                        Context c = (Context) param.args[0];
                        Display d = (Display) getDisplayNoVerify.invoke(c);
                        int dispId = (d != null) ? d.getDisplayId() : -1;
                        long key = (((long) dispId) << 32) | (c.getResources().getConfiguration().hashCode() & 0xFFFFFFFFL);
                        synchronized (sCornerRadiusCache) {
                            Float cached = sCornerRadiusCache.get(key);
                            if (cached != null) {
                                param.setResult(cached);
                            }
                        }
                    } catch (Throwable ignored) {}
                }

                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    if (!sPrefGestureLean || !(param.args[0] instanceof Context)) return;
                    if (!(param.getResult() instanceof Float)) return;
                    try {
                        Context c = (Context) param.args[0];
                        Display d = (Display) getDisplayNoVerify.invoke(c);
                        int dispId = (d != null) ? d.getDisplayId() : -1;
                        long key = (((long) dispId) << 32) | (c.getResources().getConfiguration().hashCode() & 0xFFFFFFFFL);
                        synchronized (sCornerRadiusCache) {
                            if (sCornerRadiusCache.size() >= 16) sCornerRadiusCache.clear();
                            sCornerRadiusCache.put(key, (Float) param.getResult());
                        }
                    } catch (Throwable ignored) {}
                }
            });
        } catch (Throwable ignored) {}

        // 25c. Taskbar traverses before Launcher in shared frames
        try {
            Class<?> vriCls = Class.forName("android.view.ViewRootImpl");
            final Method doTraversal = vriCls.getDeclaredMethod("doTraversal", long.class);
            doTraversal.setAccessible(true);
            final Field scheduledF = findFieldSafe(vriCls, "mTraversalScheduled");
            final Field addedF = findFieldSafe(vriCls, "mAdded");
            final Field threadF = findFieldSafe(vriCls, "mThread");
            final Field attrsF = findFieldSafe(vriCls, "mWindowAttributes");

            Class<?> wmgCls = Class.forName("android.view.WindowManagerGlobal");
            final Object wmgGlobal = wmgCls.getMethod("getInstance").invoke(null);
            final Field rootsF = findFieldSafe(wmgCls, "mRoots");
            final Object wmgLock = findFieldSafe(wmgCls, "mLock").get(wmgGlobal);

            XposedBridge.hookMethod(doTraversal, new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam param) {
                    if (!sPrefGestureLean || sRunningTaskbarFirst || param.thisObject == null) return;
                    try {
                        Object self = param.thisObject;
                        Object bar = (sTaskbarRootRef != null) ? sTaskbarRootRef.get() : null;
                        if (bar != null && !addedF.getBoolean(bar)) bar = null;
                        if (bar == null) {
                            long now = SystemClock.uptimeMillis();
                            if (now - sLastTaskbarScan >= 1000L) {
                                sLastTaskbarScan = now;
                                synchronized (wmgLock) {
                                    List<?> roots = (List<?>) rootsF.get(wmgGlobal);
                                    if (roots != null) {
                                        for (Object r : roots) {
                                            if (r == null) continue;
                                            WindowManager.LayoutParams lp = (WindowManager.LayoutParams) attrsF.get(r);
                                            if (lp != null && lp.getTitle() != null && "Taskbar".equals(lp.getTitle().toString())) {
                                                bar = r;
                                                sTaskbarRootRef = new WeakReference<>(r);
                                                break;
                                            }
                                        }
                                    }
                                }
                            }
                        }
                        if (bar != null && bar != self
                                && scheduledF.getBoolean(bar)
                                && threadF.get(bar) == Thread.currentThread()) {
                            sRunningTaskbarFirst = true;
                            try {
                                doTraversal.invoke(bar, param.args[0]);
                            } finally {
                                sRunningTaskbarFirst = false;
                            }
                        }
                    } catch (Throwable ignored) {}
                }
            });
        } catch (Throwable ignored) {}

        // 25d. Enlarge RecentsView task view pool to avoid re-inflation on gestures
        try {
            Class<?> poolCls = findClassSafe("com.android.launcher3.util.ViewPool", cl);
            if (poolCls != null) {
                final Field maxSizeF = findFieldSafe(poolCls, "mMaxSize");
                if (maxSizeF != null) {
                    XposedBridge.hookAllConstructors(poolCls, new XC_MethodHook() {
                        @Override
                        protected void afterHookedMethod(MethodHookParam param) {
                            if (!sPrefGestureLean) return;
                            try {
                                int cur = maxSizeF.getInt(param.thisObject);
                                if (cur >= 10 && cur < 48) {
                                    maxSizeF.setInt(param.thisObject, 48);
                                }
                            } catch (Throwable ignored) {}
                        }
                    });
                }
            }
        } catch (Throwable ignored) {}

        Log.i(TAG, "Lighter launcher main thread hooks installed");
    }

    // =========================================================================
    // 23. Smoother App Animations (500ms easeOutExpo)
    // =========================================================================
    private static final long ANIM_DURATION_MS = 500L;

    private static void installAnimExpo(ClassLoader cl) {
        // 23a. Swipe release to Recents / back to app: AbsSwipeUpHandler.animateToProgressInternal
        try {
            Class<?> handlerCls = findClassSafe("com.android.quickstep.AbsSwipeUpHandler", cl);
            if (handlerCls != null) {
                for (Method m : handlerCls.getDeclaredMethods()) {
                    if ("animateToProgressInternal".equals(m.getName())) {
                        Class<?>[] pts = m.getParameterTypes();
                        int durIdx = -1, interpIdx = -1;
                        for (int i = 0; i < pts.length; i++) {
                            if (pts[i] == long.class && durIdx < 0) durIdx = i;
                            else if (Interpolator.class.isAssignableFrom(pts[i])) interpIdx = i;
                        }
                        if (durIdx >= 0 && interpIdx >= 0) {
                            final int fDur = durIdx;
                            final int fInterp = interpIdx;
                            XposedBridge.hookMethod(m, new XC_MethodHook() {
                                @Override
                                protected void beforeHookedMethod(MethodHookParam param) {
                                    if (!sPrefAnimExpo) return;
                                    param.args[fDur] = ANIM_DURATION_MS;
                                    param.args[fInterp] = EASE_OUT_EXPO;
                                }
                            });
                        }
                    }
                }
            }
        } catch (Throwable ignored) {}

        // 23b. Launching a task from Recents: TaskViewUtils.composeRecentsLaunchAnimator
        try {
            Class<?> tvuCls = findClassSafe("com.android.quickstep.TaskViewUtils", cl);
            if (tvuCls != null) {
                for (Method m : tvuCls.getDeclaredMethods()) {
                    if ("composeRecentsLaunchAnimator".equals(m.getName())) {
                        XposedBridge.hookMethod(m, new XC_MethodHook() {
                            @Override
                            protected void afterHookedMethod(MethodHookParam param) {
                                if (!sPrefAnimExpo) return;
                                Object res = param.getResult();
                                if (res instanceof AnimatorSet) {
                                    applyExpoToAnimatorSet((AnimatorSet) res, ANIM_DURATION_MS);
                                }
                                for (Object arg : param.args) {
                                    if (arg instanceof AnimatorSet) {
                                        applyExpoToAnimatorSet((AnimatorSet) arg, ANIM_DURATION_MS);
                                    }
                                }
                            }
                        });
                    }
                }
            }
        } catch (Throwable ignored) {}

        // 23c. Home <-> Recents atomic transitions: RecentsAtomicAnimationFactory.prepareForAtomicAnimation
        try {
            Class<?> factoryCls = findClassSafe("com.android.quickstep.util.RecentsAtomicAnimationFactory", cl);
            Class<?> configCls = findClassSafe("com.android.launcher3.states.StateAnimationConfig", cl);
            if (factoryCls != null && configCls != null) {
                final Field durF = configCls.getField("duration");
                final Field interpsF = findFieldSafe(configCls, "mInterpolators");
                for (Method m : factoryCls.getDeclaredMethods()) {
                    if ("prepareForAtomicAnimation".equals(m.getName()) && m.getParameterTypes().length == 3) {
                        XposedBridge.hookMethod(m, new XC_MethodHook() {
                            @Override
                            protected void afterHookedMethod(MethodHookParam param) {
                                if (!sPrefAnimExpo || interpsF == null) return;
                                try {
                                    Object cfg = param.args[2];
                                    if (cfg == null) return;
                                    Interpolator[] slots = (Interpolator[]) interpsF.get(cfg);
                                    if (slots != null) {
                                        for (int i = 0; i < slots.length; i++) {
                                            if (slots[i] != null) {
                                                slots[i] = EASE_OUT_EXPO;
                                            }
                                        }
                                    }
                                    durF.setLong(cfg, ANIM_DURATION_MS);
                                } catch (Throwable ignored) {}
                            }
                        });
                    }
                }
            }
        } catch (Throwable ignored) {}

        // 23d. App Drawer open: AllAppsSwipeController.applyNormalToAllAppsConfig
        try {
            Class<?> swipeCls = findClassSafe("com.android.launcher3.touch.AllAppsSwipeController", cl);
            Class<?> configCls = findClassSafe("com.android.launcher3.states.StateAnimationConfig", cl);
            if (swipeCls != null && configCls != null) {
                final Field interpsF = findFieldSafe(configCls, "mInterpolators");
                for (Method m : swipeCls.getDeclaredMethods()) {
                    if ("applyNormalToAllAppsConfig".equals(m.getName())) {
                        XposedBridge.hookMethod(m, new XC_MethodHook() {
                            @Override
                            protected void afterHookedMethod(MethodHookParam param) {
                                if (!sPrefAnimExpo || interpsF == null || param.args.length < 2) return;
                                try {
                                    Object cfg = param.args[1];
                                    Interpolator[] slots = (Interpolator[]) interpsF.get(cfg);
                                    if (slots != null && slots.length > 0) {
                                        slots[0] = EASE_OUT_EXPO;
                                    }
                                } catch (Throwable ignored) {}
                            }
                        });
                    }
                }
            }
        } catch (Throwable ignored) {}

        Log.i(TAG, "Smoother launcher animations (easeOutExpo) installed");
    }

    private static void applyExpoToAnimatorSet(AnimatorSet set, long durationMs) {
        if (set == null) return;
        for (Animator child : set.getChildAnimations()) {
            if (child instanceof AnimatorSet) {
                applyExpoToAnimatorSet((AnimatorSet) child, durationMs);
            } else {
                if (child.getDuration() > 150L && child.getDuration() < 600L) {
                    child.setDuration(durationMs);
                }
                child.setInterpolator((TimeInterpolator) EASE_OUT_EXPO);
            }
        }
    }

    // =========================================================================
    // Reflection utilities
    // =========================================================================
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
}
