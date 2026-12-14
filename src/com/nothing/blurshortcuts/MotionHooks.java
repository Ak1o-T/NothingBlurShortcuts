package com.nothing.blurshortcuts;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.AnimatorSet;
import android.animation.ArgbEvaluator;
import android.animation.ValueAnimator;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.Resources;
import android.graphics.Color;
import android.graphics.Point;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffColorFilter;
import android.graphics.Rect;
import android.graphics.RectF;
import android.os.Build;
import android.os.Handler;
import android.os.SystemClock;
import android.util.Log;
import android.util.Property;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.LinearInterpolator;

import java.lang.ref.WeakReference;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;

/**
 * Modular motion, transition blur, and display corner hooks for Nothing OS 5.0:
 *  - App Transition & Recents Depth Blur (Launcher3 BaseDepthControllerImpl)
 *  - Heads-Up Fly-in / Fly-out (easeOutExpo / easeInExpo)
 *  - Volume Dialog Motion (easeOutExpo / easeInExpo)
 *  - Screen Corners at Glass Radius (115 -> 127 px on Nothing Phone (3) / Metroid)
 */
public final class MotionHooks {
    private static final String TAG = "NothingBlurMotion";

    private static volatile boolean sPrefAppTransitionBlur = true;
    private static volatile boolean sPrefHunFly = true;
    private static volatile boolean sPrefVolumeMotion = true;
    private static volatile boolean sPrefGlassCornerRadius = true;
    private static volatile boolean sPrefNotifPopupExpo = true;
    private static volatile boolean sPrefShadeQsExpo = true;
    private static volatile boolean sPrefHapticNoThrottle = true;

    private static boolean sLauncherBlurInstalled = false;
    private static boolean sHunFlyInstalled = false;
    private static boolean sVolumeMotionInstalled = false;
    private static boolean sGlassCornerInstalled = false;
    private static boolean sNotifPopupInstalled = false;
    private static boolean sShadeQsInstalled = false;
    private static boolean sHapticNoThrottleInstalled = false;

    private static final float EXPO_NORM = 1f - (float) Math.pow(2.0, -10.0);

    private MotionHooks() {}

    public static void updatePrefs(boolean appTransitionBlur, boolean hunFly,
                                   boolean volumeMotion, boolean glassCornerRadius,
                                   boolean notifPopupExpo, boolean shadeQsExpo,
                                   boolean hapticNoThrottle) {
        sPrefAppTransitionBlur = appTransitionBlur;
        sPrefHunFly = hunFly;
        sPrefVolumeMotion = volumeMotion;
        sPrefGlassCornerRadius = glassCornerRadius;
        sPrefNotifPopupExpo = notifPopupExpo;
        sPrefShadeQsExpo = shadeQsExpo;
        sPrefHapticNoThrottle = hapticNoThrottle;
    }

    private static float easeOutExpo(float t) {
        if (t >= 1f) return 1f;
        if (t <= 0f) return 0f;
        return (1f - (float) Math.pow(2.0, -10.0 * t)) / EXPO_NORM;
    }

    private static float easeInExpo(float t) {
        if (t <= 0f) return 0f;
        if (t >= 1f) return 1f;
        return ((float) Math.pow(2.0, 10.0 * (t - 1.0)) - (float) Math.pow(2.0, -10.0)) / EXPO_NORM;
    }

    // =========================================================================
    // 1. App Transition & Recents Depth Blur (com.nothing.launcher)
    // =========================================================================
    private static final float FULL_BLUR_DEPTH = 0.7f;
    private static final float CLEAR_BY_DEPTH = 0.35f;
    private static float sLastDepth = 0f;
    private static boolean sDepthFalling = false;

    private static boolean sDynamicBlurGateHooked = false;

    public static synchronized void hookDynamicBlurGate(Method gateMethod) {
        if (sDynamicBlurGateHooked || gateMethod == null) return;
        sDynamicBlurGateHooked = true;
        try {
            XposedBridge.hookMethod(gateMethod, new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam param) {
                    if (sPrefAppTransitionBlur) {
                        param.setResult(false);
                    }
                }
            });
            Log.i(TAG, "Dynamic DexKit blur gate hooked: " + gateMethod.getDeclaringClass().getName() + "." + gateMethod.getName());
        } catch (Throwable ignored) {}
    }

    public static synchronized void initLauncherTransitionBlur(ClassLoader cl) {
        if (sLauncherBlurInstalled || cl == null) return;
        sLauncherBlurInstalled = true;

        try {
            // Static launcher blur gate is resolved dynamically by DexScanner (DexKit)
            // and hooked via hookDynamicBlurGate(Method), surviving R8 renames across OTAs.

            final Class<?> depthControllerClass = findClassSafe(
                    "com.android.quickstep.util.BaseDepthControllerImpl", cl);
            final Class<?> launcherStateClass = findClassSafe(
                    "com.android.launcher3.LauncherState", cl);
            if (depthControllerClass == null || launcherStateClass == null) {
                Log.w(TAG, "BaseDepthControllerImpl or LauncherState not found");
                return;
            }

            final Object stateAllApps = getStaticFieldSafe(launcherStateClass, "ALL_APPS");
            final Object stateOverview = getStaticFieldSafe(launcherStateClass, "OVERVIEW");
            final Set<Object> skipStates = new HashSet<>();
            for (String name : new String[]{
                    "ALL_APPS", "SPRING_LOADED", "EDIT_MODE",
                    "FOLDER_STATE", "FOLDER_SPRING_LOADED",
                    "DESKTOP_DRAG_MODE", "HINT_STATE", "HINT_STATE_TWO_BUTTON"
            }) {
                Object st = getStaticFieldSafe(launcherStateClass, name);
                if (st != null) skipStates.add(st);
            }

            final Field containerField = findFieldSafe(depthControllerClass, "mContainer");
            final Class<?> statefulCls = findClassSafe(
                    "com.android.launcher3.statemanager.StatefulContainer", cl);
            final Class<?> smCls = findClassSafe(
                    "com.android.launcher3.statemanager.StateManager", cl);
            final Method getStateManager = (statefulCls != null) ? findMethodSafe(statefulCls, "getStateManager") : null;
            final Method getState = (smCls != null) ? findMethodSafe(smCls, "getState") : null;
            final Method getTargetState = (smCls != null) ? findMethodSafe(smCls, "getTargetState") : null;
            final Method getStableState = (smCls != null) ? findMethodSafe(smCls, "getCurrentStableState") : null;

            XposedHelpers.findAndHookMethod(depthControllerClass, "shouldBlur", new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    if (!sPrefAppTransitionBlur) return;
                    Object res = param.getResult();
                    boolean orig = (res instanceof Boolean) && (Boolean) res;
                    if (!orig) return;

                    // Do not blur while in ALL_APPS or arranging / open folders
                    if (isControllerInAnyState(param.thisObject, containerField, getStateManager,
                            getState, getTargetState, getStableState, skipStates)) {
                        param.setResult(false);
                    }
                }
            });

            // Smoothly map depth -> blur so launch/recents ramp up across 0..0.7 and going home clears by 0.35
            Method mapDepthMethod = null;
            for (Method m : depthControllerClass.getDeclaredMethods()) {
                if ("mapDepthToBlur".equals(m.getName()) && m.getParameterTypes().length == 1
                        && m.getParameterTypes()[0] == float.class) {
                    mapDepthMethod = m;
                    break;
                }
            }
            if (mapDepthMethod != null) {
                XposedBridge.hookMethod(mapDepthMethod, new XC_MethodHook() {
                    @Override
                    protected void beforeHookedMethod(MethodHookParam param) {
                        if (!sPrefAppTransitionBlur) return;
                        float depth = (Float) param.args[0];
                        if (isControllerInAnyState(param.thisObject, containerField, getStateManager,
                                getState, getTargetState, getStableState, skipStates)) {
                            // Keep wallpaper sharp in drawer / folder / edit mode
                            if (depth <= 0.55f) {
                                param.setResult(0f);
                                return;
                            }
                        }

                        if (depth < sLastDepth - 0.001f) {
                            sDepthFalling = true;
                        } else if (depth > sLastDepth + 0.001f) {
                            sDepthFalling = false;
                        }
                        sLastDepth = depth;

                        boolean fromOverview = isControllerStableState(param.thisObject, containerField,
                                getStateManager, getStableState, stateOverview);
                        float mapped;
                        if (sDepthFalling && !fromOverview) {
                            mapped = Math.max(0f, Math.min(1f,
                                    (depth - CLEAR_BY_DEPTH) / (FULL_BLUR_DEPTH - CLEAR_BY_DEPTH)));
                        } else {
                            mapped = Math.max(0f, Math.min(1f, depth / FULL_BLUR_DEPTH));
                        }
                        param.setResult(mapped);
                    }
                });
            }

            Log.i(TAG, "App Transition & Recents depth blur hooked");
        } catch (Throwable t) {
            Log.e(TAG, "initLauncherTransitionBlur failed: " + t.getMessage());
        }
    }

    private static boolean isControllerInAnyState(Object controller, Field containerField,
                                                  Method getStateManager, Method getState,
                                                  Method getTarget, Method getStable,
                                                  Set<Object> targets) {
        if (controller == null || containerField == null || getStateManager == null || targets.isEmpty()) {
            return false;
        }
        try {
            Object container = containerField.get(controller);
            if (container == null) return false;
            Object sm = getStateManager.invoke(container);
            if (sm == null) return false;
            if (getState != null && targets.contains(getState.invoke(sm))) return true;
            if (getTarget != null && targets.contains(getTarget.invoke(sm))) return true;
            if (getStable != null && targets.contains(getStable.invoke(sm))) return true;
        } catch (Throwable ignored) {}
        return false;
    }

    private static boolean isControllerStableState(Object controller, Field containerField,
                                                   Method getStateManager, Method getStable,
                                                   Object expected) {
        if (controller == null || containerField == null || getStateManager == null
                || getStable == null || expected == null) {
            return false;
        }
        try {
            Object container = containerField.get(controller);
            if (container == null) return false;
            Object sm = getStateManager.invoke(container);
            if (sm == null) return false;
            return getStable.invoke(sm) == expected;
        } catch (Throwable ignored) {}
        return false;
    }

    // =========================================================================
    // 2. Volume Dialog Motion (com.android.systemui)
    // =========================================================================
    private static final long VOLUME_DURATION_MS = 480L;

    private static final class VolumeTrack {
        final Object binder;
        final View view;
        float progress = 0f;
        ValueAnimator driver = null;

        VolumeTrack(Object binder, View view) {
            this.binder = binder;
            this.view = view;
        }
    }

    private static final WeakHashMap<Object, VolumeTrack> sVolumeTracks = new WeakHashMap<>();
    private static boolean sVolumePassing = false;

    public static synchronized void initVolumeMotion(ClassLoader cl) {
        if (sVolumeMotionInstalled || cl == null) return;
        sVolumeMotionInstalled = true;

        try {
            final String binderName = "com.android.systemui.volume.dialog.ui.binder.VolumeDialogViewBinder";
            final Class<?> binderCls = findClassSafe(binderName, cl);
            final Class<?> springCls = findClassSafe(
                    "androidx.dynamicanimation.animation.SpringAnimation", cl);
            final Class<?> collectorCls = findClassSafe(
                    binderName + "$animateVisibility$1", cl);
            if (binderCls == null || springCls == null || collectorCls == null) {
                Log.w(TAG, "Volume motion classes not found");
                return;
            }

            final Method applyMethod = binderCls.getDeclaredMethod(
                    "applyAnimationProgress", View.class, float.class);
            applyMethod.setAccessible(true);
            final Method setStartMethod = springCls.getMethod("setStartValue", float.class);
            final Method animateToMethod = springCls.getMethod("animateToFinalPosition", float.class);

            XposedBridge.hookAllConstructors(collectorCls, new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    if (param.args == null) return;
                    Object binderObj = null;
                    Object springObj = null;
                    View viewObj = null;
                    for (Object arg : param.args) {
                        if (arg == null) continue;
                        if (binderObj == null && binderCls.isInstance(arg)) binderObj = arg;
                        else if (springObj == null && springCls.isInstance(arg)) springObj = arg;
                        else if (viewObj == null && arg instanceof View) viewObj = (View) arg;
                    }
                    if (binderObj != null && springObj != null && viewObj != null) {
                        if (!sVolumeTracks.containsKey(springObj)) {
                            sVolumeTracks.put(springObj, new VolumeTrack(binderObj, viewObj));
                        }
                    }
                }
            });

            final android.view.animation.PathInterpolator closeInterp =
                    new android.view.animation.PathInterpolator(0.3f, 0f, 0.2f, 1f);

            XposedBridge.hookMethod(animateToMethod, new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam param) {
                    if (!sPrefVolumeMotion || sVolumePassing) return;
                    final Object springObj = param.thisObject;
                    final VolumeTrack track = sVolumeTracks.get(springObj);
                    if (track == null) return;

                    final float target = (Float) param.args[0];
                    try {
                        if (track.driver != null) {
                            track.driver.cancel();
                        }
                        final float from = track.progress;
                        final boolean showing = target > from;
                        final long dur = showing ? VOLUME_DURATION_MS : 280L;
                        final ValueAnimator driver = ValueAnimator.ofFloat(0f, 1f).setDuration(dur);
                        driver.setInterpolator(new LinearInterpolator());
                        driver.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
                            @Override
                            public void onAnimationUpdate(ValueAnimator a) {
                                float t = a.getAnimatedFraction();
                                float eased = showing ? easeOutExpo(t) : closeInterp.getInterpolation(t);
                                float p = from + (target - from) * eased;
                                track.progress = p;
                                try {
                                    applyMethod.invoke(track.binder, track.view, p);
                                } catch (Throwable t2) {
                                    a.cancel();
                                }
                            }
                        });
                        driver.addListener(new AnimatorListenerAdapter() {
                            private boolean cancelled = false;

                            @Override
                            public void onAnimationCancel(Animator animation) {
                                cancelled = true;
                            }

                            @Override
                            public void onAnimationEnd(Animator animation) {
                                if (track.driver == animation) track.driver = null;
                                if (cancelled) return;
                                track.progress = target;
                                try {
                                    setStartMethod.invoke(springObj, target);
                                    sVolumePassing = true;
                                    try {
                                        animateToMethod.invoke(springObj, target);
                                    } finally {
                                        sVolumePassing = false;
                                    }
                                } catch (Throwable ignored) {}
                            }
                        });
                        track.driver = driver;
                        driver.start();
                        param.setResult(null);
                    } catch (Throwable t) {
                        Log.e(TAG, "Volume motion drive error: " + t.getMessage());
                    }
                }
            });

            Log.i(TAG, "Volume dialog expo motion hooked");
        } catch (Throwable t) {
            Log.e(TAG, "initVolumeMotion failed: " + t.getMessage());
        }
    }

    // =========================================================================
    // 3. Heads-Up Fly-in / Fly-out (com.android.systemui)
    // =========================================================================
    private static final long HUN_DURATION_MS = 480L;
    private static final float HUN_SHADOW_DP = 16f;
    private static final float BAR_IN_START = 0.6f;
    private static final float BAR_OUT_END = 0.3f;
    private static final long HIDE_GRACE_MS = 80L;
    private static final Set<String> HUN_REASONS = new HashSet<>(Arrays.asList(
            "StackStateAnimator.processAnimationEvents.headsUpAppear",
            "StackStateAnimator.processAnimationEvents.disappear",
            "StackScrollAlgorithm.updateHeadsUpStates.notDozing"
    ));

    private static final class HunFlight {
        final boolean out;
        final long until;
        ValueAnimator driver;
        float target;
        Runnable afterEnd;

        HunFlight(boolean out, long until) {
            this.out = out;
            this.until = until;
        }
    }

    private static final WeakHashMap<View, HunFlight> sHunFlights = new WeakHashMap<>();
    private static boolean sHunDriving = false;
    private static Float sPendingHunTop = null;
    private static Object sHeadsUpAnimatorInstance = null;

    public static synchronized void initHunFly(ClassLoader cl) {
        if (sHunFlyInstalled || cl == null) return;
        sHunFlyInstalled = true;

        try {
            final String pkg = "com.android.systemui.statusbar.notification";
            final Class<?> headsUpAnimatorCls = findClassSafe(
                    pkg + ".stack.HeadsUpAnimator", cl);
            final Class<?> viewStateCls = findClassSafe(
                    pkg + ".stack.ViewState", cl);
            final Class<?> expandableStateCls = findClassSafe(
                    pkg + ".stack.ExpandableViewState", cl);
            final Class<?> physicsAnimKtCls = findClassSafe(
                    pkg + ".PhysicsPropertyAnimatorKt", cl);
            final Class<?> physicsPropCls = findClassSafe(
                    pkg + ".PhysicsProperty", cl);
            final Class<?> companionCls = findClassSafe(
                    pkg + ".PhysicsPropertyAnimator$Companion", cl);
            final Class<?> propsCls = findClassSafe(
                    pkg + ".stack.AnimationProperties", cl);
            final Class<?> activatableCls = findClassSafe(
                    pkg + ".row.ActivatableNotificationView", cl);
            final Class<?> rowCls = findClassSafe(
                    pkg + ".row.ExpandableNotificationRow", cl);

            if (headsUpAnimatorCls == null || viewStateCls == null || expandableStateCls == null
                    || physicsAnimKtCls == null || physicsPropCls == null || companionCls == null
                    || propsCls == null || activatableCls == null || rowCls == null) {
                Log.w(TAG, "HUN fly classes not fully present");
                return;
            }

            final float shadowPx = HUN_SHADOW_DP * Resources.getSystem().getDisplayMetrics().density;
            final Field fHeight = findFieldSafe(expandableStateCls, "height");
            final Field fIsHeadsUp = findFieldSafe(rowCls, "mIsHeadsUp");
            final Field fCycling = findFieldSafe(rowCls, "mHeadsUpCycling");

            final Method getStackTopMargin = findMethodSafe(headsUpAnimatorCls, "getStackTopMargin");
            final Method getAppearBottom = findMethodSafe(headsUpAnimatorCls, "getHeadsUpAppearHeightBottom");

            for (Method m : headsUpAnimatorCls.getDeclaredMethods()) {
                if ("getHeadsUpYTranslation".equals(m.getName()) && m.getParameterTypes().length >= 1) {
                    XposedBridge.hookMethod(m, new XC_MethodHook() {
                        @Override
                        protected void afterHookedMethod(MethodHookParam param) {
                            if (!sPrefHunFly) return;
                            sHeadsUpAnimatorInstance = param.thisObject;
                            if (param.args.length > 0 && Boolean.FALSE.equals(param.args[0]) && getStackTopMargin != null) {
                                try {
                                    int topMargin = (Integer) getStackTopMargin.invoke(param.thisObject);
                                    sPendingHunTop = (float) (-topMargin);
                                } catch (Throwable ignored) {}
                            } else {
                                sPendingHunTop = null;
                            }
                        }
                    });
                }
            }

            XposedHelpers.findAndHookMethod(viewStateCls, "setYTranslation", float.class, String.class,
                    new XC_MethodHook() {
                        @Override
                        protected void beforeHookedMethod(MethodHookParam param) {
                            if (!sPrefHunFly) return;
                            Float pending = sPendingHunTop;
                            sPendingHunTop = null;
                            String reason = (String) param.args[1];
                            if (reason == null || !HUN_REASONS.contains(reason)
                                    || !expandableStateCls.isInstance(param.thisObject)
                                    || fHeight == null) {
                                return;
                            }
                            Float top = pending;
                            if (top == null && sHeadsUpAnimatorInstance != null && getStackTopMargin != null) {
                                try {
                                    float stock = (Float) param.args[0];
                                    int bottom = (getAppearBottom != null)
                                            ? (Integer) getAppearBottom.invoke(sHeadsUpAnimatorInstance) : 0;
                                    if (bottom <= 0 || stock < bottom) {
                                        int topMargin = (Integer) getStackTopMargin.invoke(sHeadsUpAnimatorInstance);
                                        top = (float) (-topMargin);
                                    }
                                } catch (Throwable ignored) {}
                            }
                            if (top == null) return;
                            try {
                                int height = fHeight.getInt(param.thisObject);
                                param.args[0] = top - height - shadowPx;
                            } catch (Throwable ignored) {}
                        }
                    });

            // Track appear / disappear flights on ActivatableNotificationView
            XposedHelpers.findAndHookMethod(activatableCls, "performAddAnimation",
                    long.class, long.class, boolean.class, boolean.class, Runnable.class,
                    new XC_MethodHook() {
                        @Override
                        protected void beforeHookedMethod(MethodHookParam param) {
                            if (!sPrefHunFly || !rowCls.isInstance(param.thisObject)) return;
                            try {
                                boolean isHun = (fIsHeadsUp != null && fIsHeadsUp.getBoolean(param.thisObject));
                                boolean cycling = (fCycling != null && fCycling.getBoolean(param.thisObject));
                                if (!isHun || cycling) return;
                                View v = (View) param.thisObject;
                                HunFlight old = sHunFlights.remove(v);
                                if (old != null && old.driver != null) old.driver.cancel();
                                sHunFlights.put(v, new HunFlight(false, SystemClock.uptimeMillis() + 250L));
                                Runnable onFinished = (Runnable) param.args[4];
                                if (onFinished != null) onFinished.run();
                                param.setResult(null);
                            } catch (Throwable ignored) {}
                        }
                    });

            // Intercept PhysicsPropertyAnimator$Companion.setProperty (7 params)
            Method setPropMethod = null;
            for (Method m : companionCls.getDeclaredMethods()) {
                if ("setProperty".equals(m.getName()) && m.getParameterTypes().length == 7) {
                    setPropMethod = m;
                    break;
                }
            }
            final Method finalSetProp = setPropMethod;
            final Method obtainData = physicsAnimKtCls.getDeclaredMethod("obtainPropertyData", View.class, physicsPropCls);
            obtainData.setAccessible(true);
            final Method getProperty = physicsPropCls.getMethod("getProperty");
            final Method getSpring = obtainData.getReturnType().getMethod("getAnimator");
            final Method getFinishListener = propsCls.getMethod("getAnimationFinishListener", Property.class);

            if (finalSetProp != null) {
                XposedBridge.hookMethod(finalSetProp, new XC_MethodHook() {
                    @Override
                    protected void beforeHookedMethod(MethodHookParam param) {
                        if (!sPrefHunFly || sHunDriving || sHunFlights.isEmpty()) return;
                        View view = (View) param.args[0];
                        HunFlight flight = sHunFlights.get(view);
                        if (flight == null) return;
                        try {
                            if (getProperty.invoke(param.args[1]) != View.TRANSLATION_Y) return;
                            float value = (Float) param.args[2];
                            if (flight.driver != null) {
                                flight.target = value;
                                param.setResult(null);
                                return;
                            }
                            if (!Boolean.TRUE.equals(param.args[4])) return;
                            if (SystemClock.uptimeMillis() > flight.until) {
                                sHunFlights.remove(view);
                                return;
                            }
                            Object data = obtainData.invoke(null, view, param.args[1]);
                            Object spring = (data != null) ? getSpring.invoke(data) : null;
                            if (spring != null) {
                                try { spring.getClass().getMethod("cancel").invoke(spring); } catch (Throwable ignored) {}
                            }
                            flight.target = value;
                            AnimatorListenerAdapter finishListener = null;
                            if (param.args[3] != null) {
                                Object fl = getFinishListener.invoke(param.args[3], View.TRANSLATION_Y);
                                if (fl instanceof AnimatorListenerAdapter) finishListener = (AnimatorListenerAdapter) fl;
                            }
                            startHunFlight(view, flight, param.thisObject, finalSetProp,
                                    param.args[1], finishListener, param.args[5]);
                            param.setResult(null);
                        } catch (Throwable t) {
                            sHunFlights.remove(view);
                        }
                    }
                });
            }

            // Smooth pop-bar fade on Nothing's ExpandableNotificationRowEx
            hookHunPopBar(cl);
            Log.i(TAG, "Heads-Up fly motion hooked");
        } catch (Throwable t) {
            Log.e(TAG, "initHunFly failed: " + t.getMessage());
        }
    }

    private static void startHunFlight(final View view, final HunFlight flight,
                                       final Object companion, final Method setProperty,
                                       final Object property, final AnimatorListenerAdapter finishListener,
                                       final Object endListener) {
        final float from = view.getTranslationY();
        View popBarTemp = null;
        try {
            Object ex = view.getClass().getMethod("getEx").invoke(view);
            if (ex != null) {
                Object b = ex.getClass().getMethod("getHeadsupLaunchPopBarView").invoke(ex);
                if (b instanceof View) popBarTemp = (View) b;
            }
        } catch (Throwable ignored) {}
        final View bar = popBarTemp;
        if (bar != null) {
            bar.setAlpha(flight.out ? 1f : 0f);
        }

        final ValueAnimator driver = ValueAnimator.ofFloat(0f, 1f).setDuration(HUN_DURATION_MS);
        driver.setInterpolator(new LinearInterpolator());
        driver.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
            @Override
            public void onAnimationUpdate(ValueAnimator a) {
                float f = a.getAnimatedFraction();
                if (bar != null) {
                    float ba = flight.out
                            ? Math.max(0f, Math.min(1f, 1f - f / BAR_OUT_END))
                            : Math.max(0f, Math.min(1f, (f - BAR_IN_START) / (1f - BAR_IN_START)));
                    bar.setAlpha(ba);
                }
                float eased = flight.out ? easeInExpo(f) : easeOutExpo(f);
                float val = from + (flight.target - from) * eased;
                sHunDriving = true;
                try {
                    setProperty.invoke(companion, view, property, val, null, false, null, null);
                } catch (Throwable t) {
                    a.cancel();
                } finally {
                    sHunDriving = false;
                }
            }
        });
        if (finishListener != null) driver.addListener(finishListener);
        driver.addListener(new AnimatorListenerAdapter() {
            @Override
            public void onAnimationEnd(Animator animation) {
                if (sHunFlights.get(view) == flight) sHunFlights.remove(view);
                if (flight.afterEnd != null) {
                    try { flight.afterEnd.run(); } catch (Throwable ignored) {}
                    flight.afterEnd = null;
                }
                if (bar != null) bar.setAlpha(1f);
                sHunDriving = true;
                try {
                    setProperty.invoke(companion, view, property, flight.target, null, false, null, null);
                } catch (Throwable ignored) {
                } finally {
                    sHunDriving = false;
                }
                if (endListener != null) {
                    try {
                        for (Method m : endListener.getClass().getMethods()) {
                            if ("onAnimationEnd".equals(m.getName()) && m.getParameterTypes().length == 4) {
                                m.setAccessible(true);
                                m.invoke(endListener, null, false, flight.target, 0f);
                                break;
                            }
                        }
                    } catch (Throwable ignored) {}
                }
            }
        });
        flight.driver = driver;
        if (finishListener != null) finishListener.onAnimationStart(driver);
        driver.start();
    }

    private static void hookHunPopBar(ClassLoader cl) {
        try {
            final Class<?> exCls = findClassSafe(
                    "com.nothing.systemui.statusbar.notification.row.ExpandableNotificationRowEx", cl);
            final Class<?> threadUtilsCls = findClassSafe(
                    "com.android.settingslib.utils.ThreadUtils", cl);
            if (exCls == null || threadUtilsCls == null) return;
            final Method getUiHandler = threadUtilsCls.getMethod("getUiThreadHandler");
            final Method getRunnable = exCls.getMethod("getShowHeadsupLaunchPopBarViewRunnable");
            final Field fRow = findFieldSafe(exCls, "row");
            final Method update = exCls.getDeclaredMethod("updateHeadsupLaunchPopBarViewVisibility");
            update.setAccessible(true);
            final Method getBar = exCls.getMethod("getHeadsupLaunchPopBarView");

            XposedBridge.hookMethod(update, new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam param) {
                    if (!sPrefHunFly) return;
                    try {
                        View row = (fRow != null) ? (View) fRow.get(param.thisObject) : null;
                        HunFlight f = (row != null) ? sHunFlights.get(row) : null;
                        if (f != null && f.out && f.driver != null && f.driver.isRunning()) {
                            final Object targetObj = param.thisObject;
                            f.afterEnd = new Runnable() {
                                @Override
                                public void run() {
                                    try { update.invoke(targetObj); } catch (Throwable ignored) {}
                                }
                            };
                            param.setResult(null);
                            return;
                        }
                        Object b = getBar.invoke(param.thisObject);
                        param.setObjectExtra("nbWasVisible",
                                Boolean.valueOf(b instanceof View && ((View) b).getVisibility() == View.VISIBLE));
                    } catch (Throwable ignored) {}
                }

                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    if (!sPrefHunFly) return;
                    try {
                        boolean wasVisible = Boolean.TRUE.equals(param.getObjectExtra("nbWasVisible"));
                        Handler h = (Handler) getUiHandler.invoke(null);
                        Runnable r = (Runnable) getRunnable.invoke(param.thisObject);
                        if (h != null && r != null && h.hasCallbacks(r)) {
                            h.removeCallbacks(r);
                            r.run();
                        }
                        final View row = (fRow != null) ? (View) fRow.get(param.thisObject) : null;
                        final View bar = (View) getBar.invoke(param.thisObject);
                        if (row != null && bar != null && wasVisible && bar.getVisibility() != View.VISIBLE) {
                            bar.setVisibility(View.VISIBLE);
                            row.postDelayed(new Runnable() {
                                @Override
                                public void run() {
                                    HunFlight f = sHunFlights.get(row);
                                    if (f != null && f.out && f.driver != null && f.driver.isRunning()) {
                                        final Runnable prev = f.afterEnd;
                                        f.afterEnd = new Runnable() {
                                            @Override
                                            public void run() {
                                                if (prev != null) prev.run();
                                                bar.setVisibility(View.GONE);
                                            }
                                        };
                                    } else {
                                        bar.setVisibility(View.GONE);
                                    }
                                }
                            }, HIDE_GRACE_MS);
                        }
                    } catch (Throwable ignored) {}
                }
            });
        } catch (Throwable ignored) {}
    }

    // =========================================================================
    // 4. Screen Corners at Glass Radius (Nothing Phone (3) / Metroid: 115 -> 127 px)
    // =========================================================================
    public static synchronized void initGlassCornerRadius(ClassLoader cl) {
        if (sGlassCornerInstalled) return;
        sGlassCornerInstalled = true;

        final int configPx;
        final int glassPx;
        if ("Metroid".equals(Build.DEVICE)) {
            configPx = 115;
            glassPx = 127;
        } else {
            return;
        }

        try {
            Class<?> cornersCls = Class.forName("android.view.RoundedCorners");
            for (Method m : cornersCls.getDeclaredMethods()) {
                if ("getRoundedCornerRadius".equals(m.getName()) && m.getReturnType() == int.class) {
                    XposedBridge.hookMethod(m, new XC_MethodHook() {
                        @Override
                        protected void afterHookedMethod(MethodHookParam param) {
                            if (!sPrefGlassCornerRadius) return;
                            Object r = param.getResult();
                            if (r instanceof Integer && ((Integer) r) == configPx) {
                                param.setResult(glassPx);
                            }
                        }
                    });
                }
            }
        } catch (Throwable t) {
            Log.e(TAG, "RoundedCorners hook failed: " + t.getMessage());
        }

        try {
            Class<?> decorCls = Class.forName("com.android.internal.policy.ScreenDecorationsUtils");
            Method getWinRadius = decorCls.getMethod("getWindowCornerRadius", Context.class);
            XposedBridge.hookMethod(getWinRadius, new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    if (!sPrefGlassCornerRadius) return;
                    Object r = param.getResult();
                    if (r instanceof Float && Math.abs(((Float) r) - configPx) < 0.5f) {
                        param.setResult((float) glassPx);
                    }
                }
            });
            Log.i(TAG, "Glass corner radius hooked (" + configPx + " -> " + glassPx + " px)");
        } catch (Throwable t) {
            Log.e(TAG, "ScreenDecorationsUtils hook failed: " + t.getMessage());
        }
    }

    // =========================================================================
    // 5. Quick Settings Expand / Collapse Motion (QQS <-> QS easeOutExpo)
    // =========================================================================
    public static synchronized void initShadeQsExpo(ClassLoader cl) {
        if (sShadeQsInstalled || cl == null) return;
        sShadeQsInstalled = true;

        try {
            Class<?> easingCls = findClassSafe("androidx.compose.animation.core.Easing", cl);
            Class<?> animSpecKt = findClassSafe("androidx.compose.animation.core.AnimationSpecKt", cl);
            Class<?> animSpecCls = findClassSafe("androidx.compose.animation.core.AnimationSpec", cl);
            if (easingCls == null || animSpecKt == null || animSpecCls == null) return;

            Method tween = animSpecKt.getMethod("tween", int.class, int.class, easingCls);
            Object easeOutExpoEasing = Proxy.newProxyInstance(cl, new Class<?>[]{easingCls}, new InvocationHandler() {
                @Override
                public Object invoke(Object proxy, Method method, Object[] args) {
                    String n = method.getName();
                    if ("transform".equals(n)) {
                        return easeOutExpo((Float) args[0]);
                    }
                    if ("equals".equals(n)) return proxy == args[0];
                    if ("hashCode".equals(n)) return System.identityHashCode(proxy);
                    if ("toString".equals(n)) return "NothingBlurQsEaseOutExpo";
                    return null;
                }
            });
            final Object settleSpec = tween.invoke(null, 500, 0, easeOutExpoEasing);
            if (settleSpec == null) return;

            // 5a. Programmatic QQS <-> QS transitions
            Class<?> transCls = findClassSafe(
                    "com.android.systemui.scene.ui.composable.transitions.FromShadeToQuickSettingsTransitionKt", cl);
            Class<?> builderCls = findClassSafe("com.android.compose.animation.scene.TransitionBuilder", cl);
            if (transCls != null && builderCls != null) {
                final Method setSpec = builderCls.getMethod("setSpec", animSpecCls);
                for (Method m : transCls.getDeclaredMethods()) {
                    if (("shadeToQuickSettingsTransition".equals(m.getName())
                            || "quickSettingsToShadeTransition".equals(m.getName()))
                            && m.getParameterTypes().length == 3) {
                        XposedBridge.hookMethod(m, new XC_MethodHook() {
                            @Override
                            protected void afterHookedMethod(MethodHookParam param) {
                                if (!sPrefShadeQsExpo) return;
                                try {
                                    setSpec.invoke(param.args[0], settleSpec);
                                } catch (Throwable ignored) {}
                            }
                        });
                    }
                }
            }

            // 5b. Released swipes between Shade and QuickSettings
            Class<?> scenesCls = findClassSafe("com.android.systemui.scene.shared.model.Scenes", cl);
            Class<?> swipeCls = findClassSafe("com.android.compose.animation.scene.SwipeAnimation", cl);
            if (scenesCls != null && swipeCls != null) {
                final Object shadeScene = getStaticFieldSafe(scenesCls, "Shade");
                final Object qsScene = getStaticFieldSafe(scenesCls, "QuickSettings");
                Method animateOffset = null;
                for (Method m : swipeCls.getDeclaredMethods()) {
                    if ("animateOffset".equals(m.getName()) && m.getParameterTypes().length == 5) {
                        animateOffset = m;
                        break;
                    }
                }
                if (animateOffset != null && shadeScene != null && qsScene != null) {
                    final Method getFrom = swipeCls.getMethod("getFromContent");
                    final Method getTo = swipeCls.getMethod("getToContent");
                    XposedBridge.hookMethod(animateOffset, new XC_MethodHook() {
                        @Override
                        protected void beforeHookedMethod(MethodHookParam param) {
                            if (!sPrefShadeQsExpo || param.args[2] != null) return;
                            try {
                                Object from = getFrom.invoke(param.thisObject);
                                Object to = getTo.invoke(param.thisObject);
                                boolean isShadeQs = (from == shadeScene && to == qsScene)
                                        || (from == qsScene && to == shadeScene);
                                if (isShadeQs) {
                                    param.args[2] = settleSpec;
                                }
                            } catch (Throwable ignored) {}
                        }
                    });
                }
            }
            Log.i(TAG, "Shade <-> QS expo motion hooked");
        } catch (Throwable t) {
            Log.e(TAG, "initShadeQsExpo failed: " + t.getMessage());
        }
    }

    // =========================================================================
    // 6. Smooth Notification -> Pop-up Window (single path + easeOutExpo settle)
    // =========================================================================
    private static final String POPUP_PREFS = "nothing_blur_popup_targets";
    private static final float POPUP_SMALL_FACTOR = 2f / 3f;
    private static final float POPUP_DRAG_SHARE = 0.5f;
    private static final long POPUP_PATH_MS = 1000L;
    private static final long POPUP_SETTLE_MS = 420L;

    private static final Map<String, Rect> sPopUpTargets = new HashMap<>();
    private static volatile String sPopUpCurrentKey = null;
    private static volatile RectF sPopUpCurrentTarget = null;
    private static volatile Integer sPopUpSolidColor = null;
    private static volatile WeakReference<Object> sPopUpFadeRow = null;
    private static volatile Integer sPopUpFadeColor = null;

    private static void releasePopUpTint(Method updateTint) {
        WeakReference<Object> ref = sPopUpFadeRow;
        Object row = (ref != null) ? ref.get() : null;
        sPopUpFadeRow = null;
        sPopUpFadeColor = null;
        if (row != null && updateTint != null) {
            try { updateTint.invoke(row); } catch (Throwable ignored) {}
        }
    }

    public static synchronized void initNotificationPopUpExpo(ClassLoader cl) {
        if (sNotifPopupInstalled || cl == null) return;
        sNotifPopupInstalled = true;

        try {
            Class<?> helperCls = findClassSafe(
                    "com.nothing.systemui.statusbar.notification.headsup.HeadsUpTouchHelperEx", cl);
            Class<?> rowCls = findClassSafe(
                    "com.android.systemui.statusbar.notification.row.ExpandableNotificationRow", cl);
            Class<?> humCls = findClassSafe(
                    "com.android.systemui.statusbar.notification.headsup.HeadsUpManager", cl);
            Class<?> panelCls = findClassSafe(
                    "com.android.systemui.statusbar.notification.headsup.HeadsUpTouchHelper$HeadsUpNotificationViewController", cl);
            Class<?> anvCls = findClassSafe(
                    "com.android.systemui.statusbar.notification.row.ActivatableNotificationView", cl);
            if (helperCls == null || rowCls == null || humCls == null || panelCls == null || anvCls == null) {
                Log.w(TAG, "Pop-up window classes not found");
                return;
            }

            final Field fProgress = findFieldSafe(helperCls, "launchPopProgress");
            final Field fForce = findFieldSafe(helperCls, "forceLaunchPop");
            final Field fScreenOn = findFieldSafe(helperCls, "isScreenOn");
            final Field fTracking = findFieldSafe(helperCls, "trackingAnimator");
            final Field fAnimView = findFieldSafe(helperCls, "animationView");
            final Field fLayout = findFieldSafe(helperCls, "layout");
            final Field fShouldLaunch = findFieldSafe(helperCls, "shouldLaunchPop");
            final Field fContext = findFieldSafe(helperCls, "context");

            final Method launchPopView = helperCls.getDeclaredMethod("launchPopView", humCls, rowCls, panelCls);
            launchPopView.setAccessible(true);
            final Method startAlpha = helperCls.getDeclaredMethod("startAlphaAnimateViewAnimation", View.class, rowCls);
            startAlpha.setAccessible(true);
            final Method neutralize = helperCls.getDeclaredMethod("neutralizeForScreenOff", humCls, rowCls, panelCls, String.class);
            neutralize.setAccessible(true);
            final Method leftAnchor = helperCls.getDeclaredMethod("leftAnchorInParent", boolean.class, int.class, float.class);
            leftAnchor.setAccessible(true);

            final Method getTint = anvCls.getMethod("getCurrentBackgroundTint");
            final Method setTint = anvCls.getDeclaredMethod("setBackgroundTintColor", int.class);
            setTint.setAccessible(true);
            final Method updateTint = anvCls.getDeclaredMethod("updateBackgroundTint");
            updateTint.setAccessible(true);
            final Field fOpaque = findFieldSafe(anvCls, "mOpaqueColor");

            // 6a. Replace predicted rect so its 2/3 equals the real target window bounds
            Method calcRect = helperCls.getDeclaredMethod("calculatePopWindowRect",
                    int.class, int.class, Rect.class, boolean.class, boolean.class, Point.class);
            XposedBridge.hookMethod(calcRect, new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    if (!sPrefNotifPopupExpo || !(param.getResult() instanceof RectF)) return;
                    try {
                        RectF predicted = (RectF) param.getResult();
                        String key = param.args[0] + "x" + param.args[1] + "_" + param.args[3] + "_" + param.args[4];
                        Point center = (Point) param.args[5];
                        Rect known;
                        synchronized (sPopUpTargets) {
                            known = sPopUpTargets.get(key);
                            if (known == null && fContext != null) {
                                Context c = (Context) fContext.get(param.thisObject);
                                if (c != null) {
                                    SharedPreferences sp = c.createDeviceProtectedStorageContext()
                                            .getSharedPreferences(POPUP_PREFS, Context.MODE_PRIVATE);
                                    String flat = sp.getString(key, null);
                                    if (flat != null) {
                                        known = Rect.unflattenFromString(flat);
                                        if (known != null) sPopUpTargets.put(key, known);
                                    }
                                }
                            }
                        }
                        RectF target;
                        if (known != null) {
                            target = new RectF(known);
                        } else {
                            float d = Resources.getSystem().getDisplayMetrics().density;
                            target = new RectF(predicted.left + 12f * d, predicted.top + 16f * d,
                                    predicted.right - 12f * d, predicted.bottom - 8f * d);
                        }
                        sPopUpCurrentKey = key;
                        sPopUpCurrentTarget = target;
                        float w = target.width() / POPUP_SMALL_FACTOR;
                        float left = center.x + (target.left - center.x) / POPUP_SMALL_FACTOR;
                        param.setResult(new RectF(left, target.top, left + w, target.top + target.height() / POPUP_SMALL_FACTOR));
                    } catch (Throwable ignored) {}
                }
            });

            // 6b. Linear drag path + translucent-to-opaque tint fade
            Method createMove = helperCls.getDeclaredMethod("createMoveToSmallPopWindowAnimator", rowCls, Rect.class);
            XposedBridge.hookMethod(createMove, new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    if (!sPrefNotifPopupExpo || !(param.getResult() instanceof AnimatorSet)) return;
                    try {
                        AnimatorSet set = (AnimatorSet) param.getResult();
                        set.setInterpolator(new LinearInterpolator());
                        for (Animator child : set.getChildAnimations()) {
                            child.setInterpolator(new LinearInterpolator());
                            child.setDuration(POPUP_PATH_MS);
                        }
                        sPopUpSolidColor = null;
                        final Object picked = param.args[0];
                        releasePopUpTint(updateTint);
                        final int from = (Integer) getTint.invoke(picked);
                        if (Color.alpha(from) < 255 && fOpaque != null) {
                            final int to = fOpaque.getInt(picked) | 0xFF000000;
                            sPopUpSolidColor = to;
                            sPopUpFadeRow = new WeakReference<>(picked);
                            final ArgbEvaluator eval = new ArgbEvaluator();
                            if (!set.getChildAnimations().isEmpty()
                                    && set.getChildAnimations().get(0) instanceof ValueAnimator) {
                                ((ValueAnimator) set.getChildAnimations().get(0)).addUpdateListener(
                                        new ValueAnimator.AnimatorUpdateListener() {
                                            @Override
                                            public void onAnimationUpdate(ValueAnimator a) {
                                                WeakReference<Object> ref = sPopUpFadeRow;
                                                if (ref == null || ref.get() != picked) return;
                                                float k = Math.max(0f, Math.min(1f, a.getAnimatedFraction()));
                                                int col = (Integer) eval.evaluate(k, from, to);
                                                sPopUpFadeColor = col;
                                                try { setTint.invoke(picked, col); } catch (Throwable ignored) {}
                                            }
                                        });
                            }
                        }
                    } catch (Throwable ignored) {}
                }
            });

            XposedBridge.hookMethod(setTint, new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam param) {
                    Integer col = sPopUpFadeColor;
                    WeakReference<Object> ref = sPopUpFadeRow;
                    if (col != null && ref != null && ref.get() == param.thisObject) {
                        param.args[0] = col;
                    }
                }
            });

            // Restore tint when drag cancels or completes
            Method restoreDefaultTemp = null;
            for (Method m : helperCls.getDeclaredMethods()) {
                if ("restoreState".equals(m.getName()) && m.getParameterTypes().length == 6) {
                    XposedBridge.hookMethod(m, new XC_MethodHook() {
                        @Override
                        protected void afterHookedMethod(MethodHookParam param) {
                            releasePopUpTint(updateTint);
                        }
                    });
                } else if ("restoreState$default".equals(m.getName())) {
                    m.setAccessible(true);
                    restoreDefaultTemp = m;
                }
            }
            final Method restoreDefault = restoreDefaultTemp;

            Method completeHandoff = findMethodSafe(helperCls, "completeLaunchHandoff");
            if (completeHandoff != null) {
                XposedBridge.hookMethod(completeHandoff, new XC_MethodHook() {
                    @Override
                    protected void beforeHookedMethod(MethodHookParam param) {
                        releasePopUpTint(updateTint);
                    }
                });
            }

            // 6c. Smooth easeOutExpo return when released short of launch threshold
            Method restoreDrag = helperCls.getDeclaredMethod("restoreDragToLaunchPop", humCls, rowCls, panelCls, boolean.class);
            XposedBridge.hookMethod(restoreDrag, new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam param) {
                    if (!sPrefNotifPopupExpo || Boolean.TRUE.equals(param.args[3]) || restoreDefault == null) return;
                    try {
                        final Object self = param.thisObject;
                        final AnimatorSet tracking = (AnimatorSet) fTracking.get(self);
                        if (tracking == null) return;
                        final long start = tracking.getCurrentPlayTime();
                        final Object humArg = param.args[0];
                        final Object rowArg = param.args[1];
                        final Object panelArg = param.args[2];
                        ValueAnimator driver = ValueAnimator.ofFloat(0f, 1f).setDuration(POPUP_SETTLE_MS);
                        driver.setInterpolator(new LinearInterpolator());
                        driver.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
                            @Override
                            public void onAnimationUpdate(ValueAnimator a) {
                                try {
                                    if (fTracking.get(self) != tracking) { a.cancel(); return; }
                                    long t = (long) (start * (1f - easeOutExpo(a.getAnimatedFraction())));
                                    tracking.setCurrentPlayTime(t);
                                } catch (Throwable ignored) { a.cancel(); }
                            }
                        });
                        driver.addListener(new AnimatorListenerAdapter() {
                            private boolean cancelled = false;
                            @Override public void onAnimationCancel(Animator animation) { cancelled = true; }
                            @Override
                            public void onAnimationEnd(Animator animation) {
                                if (cancelled) return;
                                try {
                                    restoreDefault.invoke(null, self, humArg, rowArg, panelArg, false, false, false, 48, null);
                                } catch (Throwable ignored) {}
                            }
                        });
                        driver.start();
                        param.setResult(null);
                    } catch (Throwable ignored) {}
                }
            });

            // 6d. Record real pop-up window bounds on handoff
            Method handoffMorph = helperCls.getDeclaredMethod("startLaunchHandoffMorph", Rect.class, long.class);
            XposedBridge.hookMethod(handoffMorph, new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam param) {
                    if (!sPrefNotifPopupExpo) return;
                    try {
                        Rect bounds = new Rect((Rect) param.args[0]);
                        String key = sPopUpCurrentKey;
                        if (key != null) {
                            synchronized (sPopUpTargets) { sPopUpTargets.put(key, bounds); }
                            if (fContext != null) {
                                Context c = (Context) fContext.get(param.thisObject);
                                if (c != null) {
                                    c.createDeviceProtectedStorageContext()
                                            .getSharedPreferences(POPUP_PREFS, Context.MODE_PRIVATE)
                                            .edit().putString(key, bounds.flattenToString()).apply();
                                }
                            }
                        }
                    } catch (Throwable ignored) {}
                }
            });

            // 6e. Smooth easeOutExpo finish into the exact pop-up target rect
            Method finalAnim = helperCls.getDeclaredMethod("startFinalAnimator", humCls, rowCls, panelCls, boolean.class);
            finalAnim.setAccessible(true);
            XposedBridge.hookMethod(finalAnim, new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam param) {
                    if (!sPrefNotifPopupExpo) return;
                    try {
                        Object self = param.thisObject;
                        float prog = (Float) fProgress.get(self);
                        boolean force = Boolean.TRUE.equals(fForce.get(self));
                        boolean screenOn = Boolean.TRUE.equals(fScreenOn.get(self));
                        boolean launching = (prog > 0.5f || force) && Boolean.FALSE.equals(param.args[3]) && screenOn;
                        AnimatorSet tracking = (AnimatorSet) fTracking.get(self);
                        View view = (View) fAnimView.get(self);
                        if (!launching || tracking == null || view == null || sPopUpCurrentTarget == null) return;
                        param.setObjectExtra("nbSavedTracking", tracking);
                        fTracking.set(self, new AnimatorSet());
                    } catch (Throwable ignored) {}
                }

                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    final AnimatorSet tracking = (AnimatorSet) param.getObjectExtra("nbSavedTracking");
                    if (tracking == null) return;
                    try {
                        final Object self = param.thisObject;
                        fTracking.set(self, tracking);
                        final View view = (View) fAnimView.get(self);
                        final RectF target = sPopUpCurrentTarget;
                        if (view == null || target == null) return;
                        final Object humArg = param.args[0];
                        final Object rowArg = param.args[1];
                        final Object panelArg = param.args[2];
                        final float from = Math.max(0f, Math.min(1f, ((Float) fProgress.get(self)) * POPUP_DRAG_SHARE));

                        ValueAnimator driver = ValueAnimator.ofFloat(0f, 1f).setDuration(POPUP_SETTLE_MS);
                        driver.setInterpolator(new LinearInterpolator());
                        driver.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
                            @Override
                            public void onAnimationUpdate(ValueAnimator a) {
                                try {
                                    if (fTracking.get(self) != tracking) { a.cancel(); return; }
                                    float f = from + (1f - from) * easeOutExpo(a.getAnimatedFraction());
                                    tracking.setCurrentPlayTime((long) (f * POPUP_PATH_MS));
                                } catch (Throwable ignored) { a.cancel(); }
                            }
                        });
                        driver.addListener(new AnimatorListenerAdapter() {
                            private boolean cancelled = false;
                            @Override public void onAnimationCancel(Animator animation) { cancelled = true; }
                            @Override
                            public void onAnimationEnd(Animator animation) {
                                if (cancelled) return;
                                try {
                                    if (!Boolean.TRUE.equals(fShouldLaunch.get(self))) return;
                                    if (!Boolean.TRUE.equals(fScreenOn.get(self))) {
                                        neutralize.invoke(self, humArg, rowArg, panelArg, "popUpExpoEnd");
                                        return;
                                    }
                                    View layout = (View) fLayout.get(self);
                                    if (layout != null) {
                                        int[] loc = new int[2];
                                        layout.getLocationOnScreen(loc);
                                        ViewGroup.LayoutParams lp = view.getLayoutParams();
                                        lp.width = (int) target.width();
                                        lp.height = (int) target.height();
                                        view.setLayoutParams(lp);
                                        int parentW = (view.getParent() instanceof View)
                                                ? ((View) view.getParent()).getWidth() : layout.getWidth();
                                        boolean rtl = layout.getLayoutDirection() == View.LAYOUT_DIRECTION_RTL;
                                        float anchor = (Float) leftAnchor.invoke(self, rtl, parentW, target.width());
                                        view.setTranslationX(target.left - loc[0] - anchor);
                                        view.setTranslationY(target.top - loc[1]);
                                    }
                                    Integer solid = sPopUpSolidColor;
                                    if (solid != null && view.getBackground() != null) {
                                        view.getBackground().setColorFilter(
                                                new PorterDuffColorFilter(solid, PorterDuff.Mode.SRC_ATOP));
                                    }
                                    view.setAlpha(1f);
                                    view.setVisibility(View.VISIBLE);
                                    launchPopView.invoke(self, humArg, rowArg, panelArg);
                                    startAlpha.invoke(self, view, rowArg);
                                } catch (Throwable ignored) {}
                            }
                        });
                        driver.start();
                    } catch (Throwable ignored) {}
                }
            });

            Log.i(TAG, "Notification -> pop-up window expo motion hooked");
        } catch (Throwable t) {
            Log.e(TAG, "initNotificationPopUpExpo failed: " + t.getMessage());
        }
    }

    // =========================================================================
    // 7. No Lost Haptics on Fast Taps (system_server: NtVibratorManagerImpl)
    // =========================================================================
    public static synchronized void initHapticNoThrottle(ClassLoader cl) {
        if (sHapticNoThrottleInstalled || cl == null) return;
        sHapticNoThrottleInstalled = true;

        try {
            Class<?> implCls = findClassSafe("com.nothing.server.vibrator.NtVibratorManagerImpl", cl);
            if (implCls == null) return;
            for (Method m : implCls.getDeclaredMethods()) {
                if ("isNeedToSkipVibrate".equals(m.getName()) && m.getParameterTypes().length == 2) {
                    XposedBridge.hookMethod(m, new XC_MethodHook() {
                        @Override
                        protected void beforeHookedMethod(MethodHookParam param) {
                            if (sPrefHapticNoThrottle) {
                                param.setResult(false);
                            }
                        }
                    });
                    Log.i(TAG, "Haptic no-throttle hook installed in system_server");
                    break;
                }
            }
        } catch (Throwable t) {
            Log.e(TAG, "initHapticNoThrottle failed: " + t.getMessage());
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

    private static Object getStaticFieldSafe(Class<?> cls, String name) {
        try {
            Field f = cls.getField(name);
            f.setAccessible(true);
            return f.get(null);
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
        try {
            Method m = cls.getMethod(name, params);
            m.setAccessible(true);
            return m;
        } catch (Throwable ignored) {
            return null;
        }
    }
}
