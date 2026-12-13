package com.nothing.blurshortcuts;

import android.app.Application;
import android.content.Context;
import android.content.res.Resources;
import android.hardware.display.DisplayManager;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.Looper;
import android.util.DisplayMetrics;
import android.util.Log;
import android.view.Display;
import android.view.Surface;
import android.view.SurfaceControl;

import java.lang.reflect.Field;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.Arrays;
import java.util.List;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;

/**
 * PIN Bouncer & AOD Wake Optimization hooks for Nothing OS 5.0 (Android 17 / SystemUI):
 *  1. Larger bouncer prompt (14sp -> 20sp)
 *  2. Better PIN pad (round translucent digit circles + even 20dp grid spacing)
 *  3. PIN dots under the prompt (16dp below status message instead of against keypad)
 *  4. Emergency call aligned with under-display fingerprint sensor
 *  5. Bouncer follows your finger (1:1 swipe translation + normalized easeOutExpo settle)
 *  6. Lighter wake from AOD (async AOD cover release + skip status icon audit & looper statsd)
 */
public final class BouncerHooks {
    private static final String TAG = "NothingBlurBouncer";

    private static volatile boolean sPrefMessageSize = true;
    private static volatile boolean sPrefPinPadStyle = true;
    private static volatile boolean sPrefPinDotsPos = true;
    private static volatile boolean sPrefEmergencyAlign = true;
    private static volatile boolean sPrefSwipeFollow = true;
    private static volatile boolean sPrefAodWakeLean = true;

    private static boolean sInstalled = false;

    private BouncerHooks() {}

    public static void updatePrefs(boolean messageSize, boolean pinPadStyle,
                                   boolean pinDotsPos, boolean emergencyAlign,
                                   boolean swipeFollow, boolean aodWakeLean) {
        sPrefMessageSize = messageSize;
        sPrefPinPadStyle = pinPadStyle;
        sPrefPinDotsPos = pinDotsPos;
        sPrefEmergencyAlign = emergencyAlign;
        sPrefSwipeFollow = swipeFollow;
        sPrefAodWakeLean = aodWakeLean;
    }

    public static synchronized void initSystemUI(ClassLoader cl) {
        if (sInstalled || cl == null) return;
        sInstalled = true;

        installMessageSize(cl);
        installPinPadStyle(cl);
        installPinDotsPosition(cl);
        installEmergencyAlign(cl);
        installSwipeFollow(cl);
        installAodWakeLean(cl);
    }

    // =========================================================================
    // 1. Larger bouncer prompt (14sp -> 20sp)
    // =========================================================================
    private static final long UNIT_TYPE_SP = 0x1_0000_0000L;
    private static final long SP_14 = packSp(14f);
    private static final long SP_20 = packSp(20f);
    private static final ThreadLocal<Integer> sMsgDepth = new ThreadLocal<Integer>() {
        @Override protected Integer initialValue() { return 0; }
    };

    private static long packSp(float val) {
        return UNIT_TYPE_SP | (Float.floatToRawIntBits(val) & 0xFFFFFFFFL);
    }

    private static void installMessageSize(ClassLoader cl) {
        try {
            Class<?> singletonsCls = findClassSafe(
                    "com.android.systemui.bouncer.ui.composable.ComposableSingletons$BouncerContentKt", cl);
            Class<?> textKtCls = findClassSafe("androidx.compose.material3.TextKt", cl);
            Class<?> marqueeCls = findClassSafe(
                    "com.nothing.systemui.qs.workspace.workspace.NTIsolatedMarqueeKt", cl);
            if (singletonsCls == null || textKtCls == null) return;

            Method lambdaMethod = null;
            for (Method m : singletonsCls.getDeclaredMethods()) {
                if ("lambda__249896952$lambda$9".equals(m.getName())) {
                    lambdaMethod = m;
                    break;
                }
            }
            Method textMethod = null;
            for (Method m : textKtCls.getDeclaredMethods()) {
                if ("Text-Nvy7gAk".equals(m.getName()) && m.getParameterTypes().length > 4
                        && m.getParameterTypes()[0] == String.class) {
                    textMethod = m;
                    break;
                }
            }
            if (lambdaMethod == null || textMethod == null) return;

            XposedBridge.hookMethod(lambdaMethod, new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam param) {
                    sMsgDepth.set(sMsgDepth.get() + 1);
                }
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    sMsgDepth.set(Math.max(0, sMsgDepth.get() - 1));
                }
            });

            XposedBridge.hookMethod(textMethod, new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam param) {
                    if (!sPrefMessageSize || sMsgDepth.get() <= 0) return;
                    if (param.args[4] instanceof Long && ((Long) param.args[4]) == SP_14) {
                        param.args[4] = SP_20;
                    }
                }
            });

            if (marqueeCls != null) {
                Method marqueeMethod = null;
                for (Method m : marqueeCls.getDeclaredMethods()) {
                    if ("NTIsolatedMarqueeText-Y2L_72g".equals(m.getName())) {
                        marqueeMethod = m;
                        break;
                    }
                }
                Method copyDefault = null;
                try {
                    Class<?> tsCls = Class.forName("androidx.compose.ui.text.TextStyle", false, cl);
                    for (Method m : tsCls.getDeclaredMethods()) {
                        if ("copy-p1EtxEg$default".equals(m.getName())) {
                            m.setAccessible(true);
                            copyDefault = m;
                            break;
                        }
                    }
                } catch (Throwable ignored) {}
                final Method finalCopy = copyDefault;
                if (marqueeMethod != null && finalCopy != null) {
                    XposedBridge.hookMethod(marqueeMethod, new XC_MethodHook() {
                        @Override
                        protected void beforeHookedMethod(MethodHookParam param) {
                            if (!sPrefMessageSize || sMsgDepth.get() <= 0 || param.args[2] == null) return;
                            try {
                                Class<?>[] types = finalCopy.getParameterTypes();
                                int valueParams = types.length - 3;
                                Object[] args = new Object[types.length];
                                for (int i = 0; i < types.length; i++) {
                                    if (types[i] == long.class) args[i] = 0L;
                                    else if (types[i] == int.class) args[i] = 0;
                                    else if (types[i] == float.class) args[i] = 0f;
                                    else if (types[i] == boolean.class) args[i] = false;
                                }
                                args[0] = param.args[2];
                                args[2] = SP_20;
                                args[types.length - 2] = ((1 << valueParams) - 1) & ~2;
                                Object replaced = finalCopy.invoke(null, args);
                                if (replaced != null) param.args[2] = replaced;
                            } catch (Throwable ignored) {}
                        }
                    });
                }
            }
            Log.i(TAG, "Bouncer message size hook installed");
        } catch (Throwable t) {
            Log.e(TAG, "installMessageSize failed: " + t.getMessage());
        }
    }

    // =========================================================================
    // 2. Better PIN pad (round translucent circles + even 20dp spacing)
    // =========================================================================
    private static final float PIN_SPACING_DP = 20f;
    private static final long PIN_BUTTON_COLOR = 0x26FFFFFFL << 32;
    private static final ThreadLocal<Integer> sPinDepth = new ThreadLocal<Integer>() {
        @Override protected Integer initialValue() { return 0; }
    };

    private static void installPinPadStyle(ClassLoader cl) {
        try {
            Class<?> pinCls = findClassSafe("com.android.systemui.bouncer.ui.composable.PinBouncerKt", cl);
            Class<?> gridCls = findClassSafe("com.android.compose.grid.GridsKt", cl);
            if (pinCls == null || gridCls == null) return;

            Method contentMethod = null;
            Method digitMethod = null;
            for (Method m : pinCls.getDeclaredMethods()) {
                if ("PinPadContent-EUb7tLY".equals(m.getName())) contentMethod = m;
                else if ("DigitButton-3EhgFcU".equals(m.getName())) digitMethod = m;
            }
            Method gridMethod = null;
            for (Method m : gridCls.getDeclaredMethods()) {
                if ("VerticalGrid-K4TaLZ0".equals(m.getName())) {
                    gridMethod = m;
                    break;
                }
            }
            if (contentMethod == null || digitMethod == null || gridMethod == null) return;

            float stableDensity = DisplayMetrics.DENSITY_DEVICE_STABLE / 160f;
            final int spacingPx = Math.round(PIN_SPACING_DP * stableDensity);

            XposedBridge.hookMethod(contentMethod, new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam param) {
                    sPinDepth.set(sPinDepth.get() + 1);
                }
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    sPinDepth.set(Math.max(0, sPinDepth.get() - 1));
                }
            });

            XposedBridge.hookMethod(gridMethod, new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam param) {
                    if (!sPrefPinPadStyle || sPinDepth.get() <= 0) return;
                    if (param.args.length > 5 && Integer.valueOf(3).equals(param.args[0])) {
                        param.args[2] = PIN_SPACING_DP;
                        param.args[3] = spacingPx;
                        param.args[4] = PIN_SPACING_DP;
                        param.args[5] = spacingPx;
                    }
                }
            });

            XposedBridge.hookMethod(digitMethod, new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam param) {
                    if (!sPrefPinPadStyle || param.args.length <= 6) return;
                    param.args[6] = PIN_BUTTON_COLOR;
                }
            });
            Log.i(TAG, "Bouncer PIN pad style hook installed");
        } catch (Throwable t) {
            Log.e(TAG, "installPinPadStyle failed: " + t.getMessage());
        }
    }

    // =========================================================================
    // 3. PIN dots under the prompt
    // =========================================================================
    private static final float PIN_DOTS_GAP_DP = 16f;
    private static final ThreadLocal<Boolean> sInPinTop = new ThreadLocal<>();

    private static void installPinDotsPosition(ClassLoader cl) {
        try {
            Class<?> contentCls = findClassSafe("com.android.systemui.bouncer.ui.composable.BouncerContentKt", cl);
            Class<?> pinDisplayCls = findClassSafe("com.android.systemui.bouncer.ui.composable.PinInputDisplayKt", cl);
            if (contentCls == null || pinDisplayCls == null) return;

            Method topMethod = null, statusMsgMethod = null, outputMethod = null;
            for (Method m : contentCls.getDeclaredMethods()) {
                if ("StandardLayout$lambda$14".equals(m.getName())) topMethod = m;
                else if ("StatusMessage".equals(m.getName()) && m.getParameterTypes().length == 5) statusMsgMethod = m;
                else if ("OutputArea".equals(m.getName()) && m.getParameterTypes().length == 6) outputMethod = m;
            }
            Method pinDisplayMethod = null;
            for (Method m : pinDisplayCls.getDeclaredMethods()) {
                if ("PinInputDisplay".equals(m.getName()) && m.getParameterTypes().length == 6) {
                    pinDisplayMethod = m;
                    break;
                }
            }
            if (topMethod == null || statusMsgMethod == null || outputMethod == null || pinDisplayMethod == null) return;

            Class<?> modCls = Class.forName("androidx.compose.ui.Modifier", false, cl);
            Class<?> fn1Cls = Class.forName("kotlin.jvm.functions.Function1", false, cl);
            final Object unitObj = Class.forName("kotlin.Unit", false, cl).getField("INSTANCE").get(null);
            final Method onPositioned = Class.forName("androidx.compose.ui.layout.OnGloballyPositionedModifierKt", false, cl)
                    .getMethod("onGloballyPositioned", modCls, fn1Cls);
            Class<?> alignCls = Class.forName("androidx.compose.ui.Alignment", false, cl);
            Object alignComp = alignCls.getField("Companion").get(null);
            final Object alignTop = alignComp.getClass().getMethod("getTop").invoke(alignComp);
            final Method wrapContentHeight = Class.forName("androidx.compose.foundation.layout.SizeKt", false, cl)
                    .getMethod("wrapContentHeight", modCls,
                            Class.forName("androidx.compose.ui.Alignment$Vertical", false, cl), boolean.class);
            final Method offsetFn = Class.forName("androidx.compose.foundation.layout.OffsetKt", false, cl)
                    .getMethod("offset", modCls, fn1Cls);
            final Method boxIntOffset = Class.forName("androidx.compose.ui.unit.IntOffset", false, cl)
                    .getDeclaredMethod("box-impl", long.class);
            Class<?> coordsCls = Class.forName("androidx.compose.ui.layout.LayoutCoordinates", false, cl);
            final Method getSize = coordsCls.getMethod("getSize-YbymL2g");
            final Method localPosOf = coordsCls.getMethod("localPositionOf-R5De75A", coordsCls, long.class);
            final Method isAttached = coordsCls.getMethod("isAttached");

            Class<?> snapStateCls = Class.forName("androidx.compose.runtime.SnapshotStateKt", false, cl);
            Object policy = snapStateCls.getMethod("structuralEqualityPolicy").invoke(null);
            Method mutableStateOf = snapStateCls.getMethod("mutableStateOf", Object.class,
                    Class.forName("androidx.compose.runtime.SnapshotMutationPolicy", false, cl));
            Class<?> msCls = Class.forName("androidx.compose.runtime.MutableState", false, cl);
            final Method getValue = msCls.getMethod("getValue");
            final Method setValue = msCls.getMethod("setValue", Object.class);

            final Object shiftY = mutableStateOf.invoke(null, 0, policy);
            final float gapPx = PIN_DOTS_GAP_DP * Resources.getSystem().getDisplayMetrics().density;
            final Object[] coordsHolder = new Object[2]; // [0]=msg, [1]=dots

            final Runnable update = new Runnable() {
                @Override
                public void run() {
                    Object msg = coordsHolder[0];
                    Object dots = coordsHolder[1];
                    if (msg == null || dots == null) return;
                    try {
                        if (!Boolean.TRUE.equals(isAttached.invoke(msg)) || !Boolean.TRUE.equals(isAttached.invoke(dots))) return;
                        int height = (int) (((Long) getSize.invoke(msg)) & 0xFFFFFFFFL);
                        int cur = (Integer) getValue.invoke(shiftY);
                        long packedOffset = Float.floatToRawIntBits((float) height) & 0xFFFFFFFFL;
                        long pos = (Long) localPosOf.invoke(dots, msg, packedOffset);
                        float bottom = Float.intBitsToFloat((int) (pos & 0xFFFFFFFFL)) - cur;
                        int shift = Math.round(-bottom - gapPx);
                        if (!Integer.valueOf(shift).equals(getValue.invoke(shiftY))) {
                            setValue.invoke(shiftY, shift);
                        }
                    } catch (Throwable ignored) {}
                }
            };

            final Object msgPositioned = makeFn1(cl, fn1Cls, "PinMsgPos", new Fn1Body() {
                @Override public Object invoke(Object arg) {
                    coordsHolder[0] = arg;
                    update.run();
                    return unitObj;
                }
            });
            final Object dotsPositioned = makeFn1(cl, fn1Cls, "PinDotsPos", new Fn1Body() {
                @Override public Object invoke(Object arg) {
                    coordsHolder[1] = arg;
                    update.run();
                    return unitObj;
                }
            });
            final Object offsetLambda = makeFn1(cl, fn1Cls, "PinDotsOff", new Fn1Body() {
                @Override public Object invoke(Object arg) throws Throwable {
                    int dy = sPrefPinDotsPos ? -((Integer) getValue.invoke(shiftY)) : 0;
                    return boxIntOffset.invoke(null, ((long) dy) & 0xFFFFFFFFL);
                }
            });

            XposedBridge.hookMethod(topMethod, new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam param) {
                    param.setObjectExtra("nbPrevPinTop", sInPinTop.get());
                    if (!sPrefPinDotsPos) return;
                    try {
                        Object vm = param.args[0];
                        Object auth = invokeGetAuthMethodVm(vm);
                        if (auth != null && "PinBouncerViewModel".equals(auth.getClass().getSimpleName())) {
                            sInPinTop.set(Boolean.TRUE);
                        }
                    } catch (Throwable ignored) {}
                }
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    sInPinTop.set((Boolean) param.getObjectExtra("nbPrevPinTop"));
                }
            });

            XposedBridge.hookMethod(statusMsgMethod, new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam param) {
                    if (!sPrefPinDotsPos || !Boolean.TRUE.equals(sInPinTop.get()) || param.args[1] == null) return;
                    try {
                        Object nat = wrapContentHeight.invoke(null, param.args[1], alignTop, true);
                        param.args[1] = onPositioned.invoke(null, nat, msgPositioned);
                    } catch (Throwable ignored) {}
                }
            });

            XposedBridge.hookMethod(outputMethod, new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam param) {
                    if (!sPrefPinDotsPos || !Boolean.TRUE.equals(sInPinTop.get()) || param.args[2] == null) return;
                    try {
                        param.args[2] = offsetFn.invoke(null, param.args[2], offsetLambda);
                    } catch (Throwable ignored) {}
                }
            });

            XposedBridge.hookMethod(pinDisplayMethod, new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam param) {
                    if (!sPrefPinDotsPos || !Boolean.TRUE.equals(sInPinTop.get()) || param.args[2] == null) return;
                    try {
                        param.args[2] = onPositioned.invoke(null, param.args[2], dotsPositioned);
                    } catch (Throwable ignored) {}
                }
            });

            Log.i(TAG, "Bouncer PIN dots position hook installed");
        } catch (Throwable t) {
            Log.e(TAG, "installPinDotsPosition failed: " + t.getMessage());
        }
    }

    // =========================================================================
    // 4. Emergency call aligned with under-display fingerprint sensor
    // =========================================================================
    private static volatile Float sCachedSensorY = null;

    private static Float getSensorCenterY() {
        if (sCachedSensorY != null) return sCachedSensorY;
        try {
            Context app = XposedInit.sAppContext;
            if (app == null) {
                app = (Application) Class.forName("android.app.ActivityThread")
                        .getDeclaredMethod("currentApplication").invoke(null);
            }
            if (app == null) return null;
            Object fpm = app.getSystemService("fingerprint");
            if (fpm == null) return null;
            List<?> props = (List<?>) fpm.getClass().getMethod("getSensorPropertiesInternal").invoke(fpm);
            if (props == null) return null;
            Object udfps = null;
            for (Object p : props) {
                if (p != null && Boolean.TRUE.equals(p.getClass().getMethod("isAnyUdfpsType").invoke(p))) {
                    udfps = p;
                    break;
                }
            }
            if (udfps == null) return null;
            Object loc = udfps.getClass().getMethod("getLocation").invoke(udfps);
            if (loc == null) return null;
            int y = loc.getClass().getField("sensorLocationY").getInt(loc);
            Display display = app.getSystemService(DisplayManager.class).getDisplay(Display.DEFAULT_DISPLAY);
            int nativeW = 0;
            for (Display.Mode m : display.getSupportedModes()) {
                if (m.getPhysicalWidth() > nativeW) nativeW = m.getPhysicalWidth();
            }
            int curW = display.getMode().getPhysicalWidth();
            float scaled = (nativeW > 0) ? (y * (float) curW / (float) nativeW) : (float) y;
            sCachedSensorY = scaled;
            return scaled;
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static void installEmergencyAlign(ClassLoader cl) {
        try {
            Class<?> contentCls = findClassSafe("com.android.systemui.bouncer.ui.composable.BouncerContentKt", cl);
            if (contentCls == null) return;

            Method actionAreaMethod = null, bouncerContentMethod = null;
            for (Method m : contentCls.getDeclaredMethods()) {
                if ("ActionArea".equals(m.getName()) && m.getParameterTypes().length == 5) actionAreaMethod = m;
                else if ("BouncerContent".equals(m.getName()) && m.getParameterTypes().length == 7) bouncerContentMethod = m;
            }
            if (actionAreaMethod == null || bouncerContentMethod == null) return;

            Class<?> modCls = Class.forName("androidx.compose.ui.Modifier", false, cl);
            Class<?> fn1Cls = Class.forName("kotlin.jvm.functions.Function1", false, cl);
            final Object unitObj = Class.forName("kotlin.Unit", false, cl).getField("INSTANCE").get(null);
            final Method onPositioned = Class.forName("androidx.compose.ui.layout.OnGloballyPositionedModifierKt", false, cl)
                    .getMethod("onGloballyPositioned", modCls, fn1Cls);
            final Method offsetFn = Class.forName("androidx.compose.foundation.layout.OffsetKt", false, cl)
                    .getMethod("offset", modCls, fn1Cls);
            final Method boxIntOffset = Class.forName("androidx.compose.ui.unit.IntOffset", false, cl)
                    .getDeclaredMethod("box-impl", long.class);
            Class<?> coordsCls = Class.forName("androidx.compose.ui.layout.LayoutCoordinates", false, cl);
            final Method getSize = coordsCls.getMethod("getSize-YbymL2g");
            final Method localPosOf = coordsCls.getMethod("localPositionOf-R5De75A", coordsCls, long.class);
            final Method isAttached = coordsCls.getMethod("isAttached");

            Class<?> snapStateCls = Class.forName("androidx.compose.runtime.SnapshotStateKt", false, cl);
            Object policy = snapStateCls.getMethod("structuralEqualityPolicy").invoke(null);
            Method mutableStateOf = snapStateCls.getMethod("mutableStateOf", Object.class,
                    Class.forName("androidx.compose.runtime.SnapshotMutationPolicy", false, cl));
            Class<?> msCls = Class.forName("androidx.compose.runtime.MutableState", false, cl);
            final Method getValue = msCls.getMethod("getValue");
            final Method setValue = msCls.getMethod("setValue", Object.class);

            final Object shiftY = mutableStateOf.invoke(null, 0, policy);
            final Object[] coordsHolder = new Object[2]; // [0]=root, [1]=button

            final Runnable update = new Runnable() {
                @Override
                public void run() {
                    Object root = coordsHolder[0];
                    Object btn = coordsHolder[1];
                    if (root == null || btn == null) return;
                    try {
                        if (!Boolean.TRUE.equals(isAttached.invoke(root)) || !Boolean.TRUE.equals(isAttached.invoke(btn))) return;
                        Float sensorY = getSensorCenterY();
                        if (sensorY == null) return;
                        int height = (int) (((Long) getSize.invoke(btn)) & 0xFFFFFFFFL);
                        long pos = (Long) localPosOf.invoke(root, btn, 0L);
                        float top = Float.intBitsToFloat((int) (pos & 0xFFFFFFFFL));
                        int shift = Math.round(sensorY - (top + height * 0.5f));
                        if (!Integer.valueOf(shift).equals(getValue.invoke(shiftY))) {
                            setValue.invoke(shiftY, shift);
                        }
                    } catch (Throwable ignored) {}
                }
            };

            final Object rootPos = makeFn1(cl, fn1Cls, "EmergRoot", new Fn1Body() {
                @Override public Object invoke(Object arg) {
                    coordsHolder[0] = arg;
                    update.run();
                    return unitObj;
                }
            });
            final Object btnPos = makeFn1(cl, fn1Cls, "EmergBtn", new Fn1Body() {
                @Override public Object invoke(Object arg) {
                    coordsHolder[1] = arg;
                    update.run();
                    return unitObj;
                }
            });
            final Object offLambda = makeFn1(cl, fn1Cls, "EmergOff", new Fn1Body() {
                @Override public Object invoke(Object arg) throws Throwable {
                    int dy = sPrefEmergencyAlign ? ((Integer) getValue.invoke(shiftY)) : 0;
                    return boxIntOffset.invoke(null, ((long) dy) & 0xFFFFFFFFL);
                }
            });

            XposedBridge.hookMethod(actionAreaMethod, new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam param) {
                    if (!sPrefEmergencyAlign || param.args[1] == null) return;
                    try {
                        Object vm = param.args[0];
                        Object auth = invokeGetAuthMethodVm(vm);
                        if (auth == null || !"PinBouncerViewModel".equals(auth.getClass().getSimpleName())) return;
                        if (getSensorCenterY() == null) return;
                        Object posMod = onPositioned.invoke(null, param.args[1], btnPos);
                        param.args[1] = offsetFn.invoke(null, posMod, offLambda);
                    } catch (Throwable ignored) {}
                }
            });

            XposedBridge.hookMethod(bouncerContentMethod, new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam param) {
                    if (!sPrefEmergencyAlign || param.args[3] == null) return;
                    try {
                        param.args[3] = onPositioned.invoke(null, param.args[3], rootPos);
                    } catch (Throwable ignored) {}
                }
            });

            Log.i(TAG, "Bouncer emergency align hook installed");
        } catch (Throwable t) {
            Log.e(TAG, "installEmergencyAlign failed: " + t.getMessage());
        }
    }

    // =========================================================================
    // 5. Bouncer follows your finger (1:1 translation + smooth easeOutExpo settle)
    // =========================================================================
    private static volatile Float sCachedHalfScreenDp = null;
    private static final float EXPO_SCALE = 1f - (float) Math.pow(2.0, -10.0);

    private static Float getHalfScreenDp() {
        if (sCachedHalfScreenDp != null) return sCachedHalfScreenDp;
        try {
            Context app = XposedInit.sAppContext;
            if (app == null) {
                app = (Application) Class.forName("android.app.ActivityThread")
                        .getDeclaredMethod("currentApplication").invoke(null);
            }
            if (app == null) return null;
            Display display = app.getSystemService(DisplayManager.class).getDisplay(Display.DEFAULT_DISPLAY);
            DisplayMetrics dm = new DisplayMetrics();
            display.getRealMetrics(dm);
            float dp = dm.heightPixels / 2f / dm.density;
            sCachedHalfScreenDp = dp;
            return dp;
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static void installSwipeFollow(ClassLoader cl) {
        try {
            Class<?> fromBouncerCls = findClassSafe(
                    "com.android.systemui.scene.ui.composable.transitions.FromBouncerTransitionKt", cl);
            if (fromBouncerCls != null) {
                for (Method m : fromBouncerCls.getDeclaredMethods()) {
                    if (m.getName().startsWith("getBOUNCER_INITIAL_TRANSLATION")) {
                        XposedBridge.hookMethod(m, new XC_MethodHook() {
                            @Override
                            protected void beforeHookedMethod(MethodHookParam param) {
                                if (!sPrefSwipeFollow) return;
                                Float half = getHalfScreenDp();
                                if (half != null) param.setResult(half);
                            }
                        });
                        break;
                    }
                }
            }

            // Build normalized easeOutExpo tween(500ms) spec for SwipeAnimation.animateOffset
            Class<?> swipeCls = findClassSafe("com.android.compose.animation.scene.SwipeAnimation", cl);
            Class<?> easingCls = findClassSafe("androidx.compose.animation.core.Easing", cl);
            Class<?> animSpecKt = findClassSafe("androidx.compose.animation.core.AnimationSpecKt", cl);
            if (swipeCls == null || easingCls == null || animSpecKt == null) return;

            Method tween = animSpecKt.getMethod("tween", int.class, int.class, easingCls);
            Object easeOutExpo = Proxy.newProxyInstance(cl, new Class<?>[]{easingCls}, new InvocationHandler() {
                @Override
                public Object invoke(Object proxy, Method method, Object[] args) {
                    String n = method.getName();
                    if ("transform".equals(n)) {
                        float t = (Float) args[0];
                        return (t >= 1f) ? 1f : (1f - (float) Math.pow(2.0, -10.0 * t)) / EXPO_SCALE;
                    }
                    if ("equals".equals(n)) return proxy == args[0];
                    if ("hashCode".equals(n)) return System.identityHashCode(proxy);
                    if ("toString".equals(n)) return "NothingBlurEaseOutExpo";
                    return null;
                }
            });
            final Object settleSpec = tween.invoke(null, 500, 0, easeOutExpo);

            Method animateOffset = null;
            for (Method m : swipeCls.getDeclaredMethods()) {
                if ("animateOffset".equals(m.getName()) && m.getParameterTypes().length == 5) {
                    animateOffset = m;
                    break;
                }
            }
            if (animateOffset == null || settleSpec == null) return;
            final Method getFrom = swipeCls.getMethod("getFromContent");
            final Method getTo = swipeCls.getMethod("getToContent");

            XposedBridge.hookMethod(animateOffset, new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam param) {
                    if (!sPrefSwipeFollow || param.args[2] != null) return;
                    try {
                        Object f = getFrom.invoke(param.thisObject);
                        Object t = getTo.invoke(param.thisObject);
                        boolean isBouncer = (f != null && f.toString().contains("debugName=bouncer"))
                                || (t != null && t.toString().contains("debugName=bouncer"));
                        if (isBouncer) {
                            param.args[2] = settleSpec;
                        }
                    } catch (Throwable ignored) {}
                }
            });
            Log.i(TAG, "Bouncer swipe follow hook installed");
        } catch (Throwable t) {
            Log.e(TAG, "installSwipeFollow failed: " + t.getMessage());
        }
    }

    // =========================================================================
    // 6. Lighter wake from AOD (async cover release + skip status icon audit & looper statsd)
    // =========================================================================
    private static volatile Method sGetAuthMethodVm = null;
    private static volatile Class<?> sGetAuthMethodVmClass = null;

    private static Object invokeGetAuthMethodVm(Object vm) throws Throwable {
        if (vm == null) return null;
        Class<?> cls = vm.getClass();
        Method m = sGetAuthMethodVm;
        if (m == null || sGetAuthMethodVmClass != cls) {
            m = cls.getMethod("getAuthMethodViewModel");
            sGetAuthMethodVm = m;
            sGetAuthMethodVmClass = cls;
        }
        return m.invoke(vm);
    }

    private static Handler sReleaserHandler = null;

    private static synchronized Handler getReleaser() {
        if (sReleaserHandler == null) {
            HandlerThread ht = new HandlerThread("NothingBlurAodRelease");
            ht.start();
            sReleaserHandler = new Handler(ht.getLooper());
        }
        return sReleaserHandler;
    }

    private static void installAodWakeLean(ClassLoader cl) {
        // 6a. Silence per-message Looper compat statsd logging
        try {
            if (sPrefAodWakeLean) {
                Class<?> compatCls = Class.forName("android.compat.Compatibility");
                Field cbF = compatCls.getDeclaredField("sCallbacks");
                cbF.setAccessible(true);
                Object callbacks = cbF.get(null);
                if (callbacks != null && "android.app.AppCompatCallbacks".equals(callbacks.getClass().getName())) {
                    Field idF = Looper.class.getDeclaredField("LOOPER_CLEARS_THREAD_INTERRUPTED");
                    idF.setAccessible(true);
                    long changeId = idF.getLong(null);
                    Field statsdF = callbacks.getClass().getDeclaredField("mLogChangeChecksToStatsD");
                    statsdF.setAccessible(true);
                    if (statsdF.getBoolean(callbacks)) statsdF.setBoolean(callbacks, false);
                    Field loggableF = callbacks.getClass().getDeclaredField("mLoggableChanges");
                    loggableF.setAccessible(true);
                    long[] list = (long[]) loggableF.get(callbacks);
                    if (list != null && Arrays.binarySearch(list, changeId) >= 0) {
                        long[] filtered = new long[list.length - 1];
                        int idx = 0;
                        for (long v : list) {
                            if (v != changeId && idx < filtered.length) filtered[idx++] = v;
                        }
                        loggableF.set(callbacks, filtered);
                    }
                }
            }
        } catch (Throwable ignored) {}

        // 6b. Skip status bar debug blank-reservation audit on every layout
        try {
            Class<?> ctrlCls = findClassSafe("com.nothing.systemui.statusbar.phone.NTStatusIconShowHideController", cl);
            if (ctrlCls != null) {
                for (Method m : ctrlCls.getDeclaredMethods()) {
                    if ("ntAuditBlankReservations".equals(m.getName()) && m.getParameterTypes().length == 0) {
                        XposedBridge.hookMethod(m, new XC_MethodHook() {
                            @Override
                            protected void beforeHookedMethod(MethodHookParam param) {
                                if (sPrefAodWakeLean) param.setResult(null);
                            }
                        });
                        break;
                    }
                }
            }
        } catch (Throwable ignored) {}

        // 6c. Offload AOD clock cover surface release to background thread
        try {
            Class<?> coverCls = findClassSafe("com.nothing.systemui.doze.AODClockCoverController", cl);
            Class<?> queueCls = findClassSafe("android.graphics.BLASTBufferQueue", cl);
            if (coverCls != null && queueCls != null) {
                Method destroySurface = null;
                for (Method m : coverCls.getDeclaredMethods()) {
                    Class<?>[] pts = m.getParameterTypes();
                    if ("destroySurface".equals(m.getName()) && pts.length == 3
                            && pts[0] == Surface.class && pts[1] == SurfaceControl.class && pts[2] == queueCls) {
                        destroySurface = m;
                        break;
                    }
                }
                final Field lockF = findFieldSafe(coverCls, "mLock");
                final Method destroyQueue = queueCls.getMethod("destroy");
                final Method removeSc = SurfaceControl.Transaction.class.getMethod("remove", SurfaceControl.class);
                if (destroySurface != null && lockF != null) {
                    XposedBridge.hookMethod(destroySurface, new XC_MethodHook() {
                        @Override
                        protected void beforeHookedMethod(MethodHookParam param) {
                            if (!sPrefAodWakeLean) return;
                            try {
                                final Surface surface = (Surface) param.args[0];
                                final SurfaceControl control = (SurfaceControl) param.args[1];
                                final Object queue = param.args[2];
                                if (control == null) {
                                    param.setResult(null);
                                    return;
                                }
                                Object lock = lockF.get(param.thisObject);
                                if (lock != null) {
                                    synchronized (lock) {
                                        SurfaceControl.Transaction t = new SurfaceControl.Transaction();
                                        try {
                                            removeSc.invoke(t, control);
                                            t.apply();
                                        } finally {
                                            t.close();
                                        }
                                    }
                                }
                                getReleaser().post(new Runnable() {
                                    @Override
                                    public void run() {
                                        try {
                                            if (surface != null) surface.release();
                                            if (queue != null) destroyQueue.invoke(queue);
                                        } catch (Throwable ignored) {}
                                    }
                                });
                                param.setResult(null);
                            } catch (Throwable ignored) {}
                        }
                    });
                }
            }
            Log.i(TAG, "AOD wake lean optimizations installed");
        } catch (Throwable t) {
            Log.e(TAG, "installAodWakeLean failed: " + t.getMessage());
        }
    }

    // =========================================================================
    // Reflection / Proxy utilities
    // =========================================================================
    private interface Fn1Body {
        Object invoke(Object arg) throws Throwable;
    }

    private static Object makeFn1(ClassLoader cl, Class<?> fn1Cls, final String name, final Fn1Body body) {
        return Proxy.newProxyInstance(cl, new Class<?>[]{fn1Cls}, new InvocationHandler() {
            @Override
            public Object invoke(Object proxy, Method method, Object[] args) throws Throwable {
                String n = method.getName();
                if ("invoke".equals(n)) return body.invoke(args != null && args.length > 0 ? args[0] : null);
                if ("equals".equals(n)) return proxy == args[0];
                if ("hashCode".equals(n)) return System.identityHashCode(proxy);
                if ("toString".equals(n)) return "NothingBlur." + name;
                return null;
            }
        });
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
}
