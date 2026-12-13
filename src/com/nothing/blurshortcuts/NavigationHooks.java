package com.nothing.blurshortcuts;

import android.content.ComponentCallbacks;
import android.content.Context;
import android.content.res.Configuration;
import android.content.res.Resources;
import android.graphics.Canvas;
import android.graphics.Outline;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Region;
import android.graphics.drawable.Drawable;
import android.util.DisplayMetrics;
import android.util.Log;
import android.util.TypedValue;
import android.view.Choreographer;
import android.view.InputEvent;
import android.view.MotionEvent;
import android.view.VelocityTracker;
import android.view.View;
import android.view.WindowManager;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.WeakHashMap;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;

/**
 * Navigation hooks for Nothing OS 5.0 (Android 17):
 *  - 29. AOSP-width gesture handle (108dp instead of 48dp, in com.nothing.launcher)
 *  - 30. Gesture handle follows finger with resistance + damped spring (in com.nothing.launcher)
 *  - 31. AOSP-style back gesture with Material You capsule + Nothing dot arrow (in com.android.systemui)
 *  - 32. Hide-keyboard button under keyboard replacing Essential Voice (in IME processes)
 */
public final class NavigationHooks {
    private static final String TAG = "NothingBlurNav";

    private static volatile boolean sPrefNavHandleWidth = true;
    private static volatile boolean sPrefNavHandleFollow = true;
    private static volatile boolean sPrefBackGestureAosp = true;
    private static volatile boolean sPrefImeHideButton = true;

    private static boolean sLauncherInstalled = false;
    private static boolean sSystemUiInstalled = false;
    private static boolean sImeInstalled = false;

    private NavigationHooks() {}

    public static void updatePrefs(boolean navHandleWidth, boolean navHandleFollow,
                                   boolean backGestureAosp, boolean imeHideButton) {
        sPrefNavHandleWidth = navHandleWidth;
        sPrefNavHandleFollow = navHandleFollow;
        sPrefBackGestureAosp = backGestureAosp;
        sPrefImeHideButton = imeHideButton;
    }

    // =========================================================================
    // 29 & 30. Launcher side: AOSP Handle Width + Handle Follows Finger
    // =========================================================================
    private static final float LIFT_DP = 32f;
    private static final float SHIFT_DP = 32f;
    private static final float WINDOW_EXTRA_DP = 64f;
    private static final double DAMPING = 0.8;
    private static final double RESPONSE_S = 0.3;
    private static final float MAX_REL_VEL = 30f;
    private static final int GESTURE_TYPES = 2 | 4 | 128; // LAUNCHER | OTHER_ACTIVITY | LAUNCHER_WITHOUT_FOCUS
    private static final int TOUCHABLE_INSETS_REGION = 3;

    private static final Set<Object> sHandles =
            Collections.synchronizedSet(Collections.newSetFromMap(new WeakHashMap<Object, Boolean>()));
    private static volatile boolean sTaskbarWindowGrown = false;
    private static boolean sTracking = false;
    private static float sDownX, sDownY, sBaseX, sBaseY, sDragX, sDragY, sOffX, sOffY;
    private static VelocityTracker sVelocity = null;
    private static Choreographer.FrameCallback sSettling = null;

    private static final class DampedSpring {
        final double x0, w, wd, b;
        DampedSpring(double x0, double v0) {
            this.x0 = x0;
            this.w = 2.0 * Math.PI / RESPONSE_S;
            this.wd = w * Math.sqrt(1.0 - DAMPING * DAMPING);
            this.b = (v0 + DAMPING * w * x0) / wd;
        }
        double position(double t) {
            return Math.exp(-DAMPING * w * t) * (x0 * Math.cos(wd * t) + b * Math.sin(wd * t));
        }
        double velocity(double t) {
            return Math.exp(-DAMPING * w * t) * ((b * wd - DAMPING * w * x0) * Math.cos(wd * t)
                    - (x0 * wd + DAMPING * w * b) * Math.sin(wd * t));
        }
    }

    public static synchronized void initLauncher(ClassLoader cl) {
        if (sLauncherInstalled || cl == null) return;
        sLauncherInstalled = true;

        installNavHandleWidth(cl);
        installNavHandleFollow(cl);
    }

    private static void installNavHandleWidth(ClassLoader cl) {
        try {
            String ctrlName = "com.android.launcher3.taskbar.StashedHandleViewController";
            Class<?> ctrlCls = findClassSafe(ctrlName, cl);
            Class<?> providerCls = findClassSafe(ctrlName + "$1", cl);
            if (ctrlCls == null || providerCls == null) return;

            final Field widthF = findFieldSafe(ctrlCls, "mStashedHandleWidth");
            final Field boundsF = findFieldSafe(ctrlCls, "mStashedHandleBounds");
            final Field radiusF = findFieldSafe(ctrlCls, "mStashedHandleRadius");
            final Field viewF = findFieldSafe(ctrlCls, "mStashedHandleView");
            final Method updateSampled = viewF.getType().getMethod("updateSampledRegion", Rect.class);

            Field outerTemp = null;
            for (Field f : providerCls.getDeclaredFields()) {
                if (f.getType() == ctrlCls) {
                    f.setAccessible(true);
                    outerTemp = f;
                    break;
                }
            }
            final Field outerF = outerTemp;
            if (outerF == null) return;

            Method getOutline = providerCls.getDeclaredMethod("getOutline", View.class, Outline.class);
            XposedBridge.hookMethod(getOutline, new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    if (!sPrefNavHandleWidth) return;
                    try {
                        Object self = outerF.get(param.thisObject);
                        if (self == null) return;
                        int w = widthF.getInt(self);
                        Rect b = (Rect) boundsF.get(self);
                        if (w <= 0 || b == null || b.isEmpty() || b.width() >= w) return;
                        int cx = b.centerX();
                        b.left = cx - w / 2;
                        b.right = b.left + w;
                        Object v = viewF.get(self);
                        if (v != null) updateSampled.invoke(v, b);
                        ((Outline) param.args[1]).setRoundRect(b, radiusF.getFloat(self));
                    } catch (Throwable ignored) {}
                }
            });
            Log.i(TAG, "AOSP nav handle width hook installed");
        } catch (Throwable t) {
            Log.e(TAG, "installNavHandleWidth failed: " + t.getMessage());
        }
    }

    private static float zoomOut(float p) {
        return (1f - 0.35f / (p + 0.35f)) / 0.7407408f;
    }

    private static float followCurve(float dragPx, float rangePx, float limitDp, float density) {
        return Math.signum(dragPx) * limitDp * density * zoomOut(Math.abs(dragPx) / rangePx);
    }

    private static double handoffVel(float fingerVel, float dragPx, float rangePx, float limitDp, float curOff, float density) {
        float slope = (followCurve(dragPx + density, rangePx, limitDp, density)
                - followCurve(dragPx - density, rangePx, limitDp, density)) / (2f * density);
        float v = fingerVel * slope;
        float cap = MAX_REL_VEL * Math.max(Math.abs(curOff), 1f);
        return Math.max(-cap, Math.min(cap, v));
    }

    private static void installNavHandleFollow(ClassLoader cl) {
        try {
            Class<?> ctrlCls = findClassSafe("com.android.launcher3.taskbar.StashedHandleViewController", cl);
            Class<?> taskbarCls = findClassSafe("com.android.launcher3.taskbar.TaskbarActivityContext", cl);
            Class<?> insetsCls = findClassSafe("com.android.launcher3.taskbar.TaskbarInsetsController", cl);
            Class<?> handlerCls = findClassSafe("com.android.quickstep.TouchInteractionHandler", cl);
            Class<?> consumerCls = findClassSafe("com.android.quickstep.InputConsumer", cl);
            if (ctrlCls == null || taskbarCls == null || insetsCls == null || handlerCls == null || consumerCls == null) {
                return;
            }

            final Method setLift = ctrlCls.getDeclaredMethod("setTranslationYForSwipe", float.class);
            setLift.setAccessible(true);
            final Field viewF = findFieldSafe(ctrlCls, "mStashedHandleView");

            final Method isPhoneMode = taskbarCls.getMethod("isPhoneMode");
            final Method isThreeBtn = taskbarCls.getMethod("isThreeButtonNav");
            final Method isFull = taskbarCls.getMethod("isTaskbarWindowFullscreen");
            final Field winParamsF = findFieldSafe(taskbarCls, "mWindowLayoutParams");

            final DisplayMetrics metrics = Resources.getSystem().getDisplayMetrics();
            final float density = metrics.density;
            final int extraPx = (int) (WINDOW_EXTRA_DP * density);

            XposedBridge.hookMethod(taskbarCls.getMethod("getDefaultTaskbarWindowSize"), new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    if (!sPrefNavHandleFollow) return;
                    try {
                        int size = (Integer) param.getResult();
                        if (size > 0 && Boolean.TRUE.equals(isPhoneMode.invoke(param.thisObject))
                                && !Boolean.TRUE.equals(isThreeBtn.invoke(param.thisObject))) {
                            sTaskbarWindowGrown = true;
                            param.setResult(size + extraPx);
                        }
                    } catch (Throwable ignored) {}
                }
            });

            // Clip BarBackgroundDrawable so taller window never shows a dark band over fullscreen apps
            try {
                Class<?> bgCls = findClassSafe("com.android.systemui.shared.statusbar.phone.BarTransitions$BarBackgroundDrawable", cl);
                if (bgCls != null) {
                    XposedBridge.hookMethod(bgCls.getMethod("draw", Canvas.class), new XC_MethodHook() {
                        @Override
                        protected void beforeHookedMethod(MethodHookParam param) {
                            if (!sTaskbarWindowGrown && !sPrefNavHandleFollow) return;
                            Drawable d = (Drawable) param.thisObject;
                            Rect b = d.getBounds();
                            if (b != null && !b.isEmpty()) {
                                Canvas c = (Canvas) param.args[0];
                                param.setObjectExtra("nbSavedCount", c.save());
                                c.clipRect(b);
                            }
                        }
                        @Override
                        protected void afterHookedMethod(MethodHookParam param) {
                            Object saved = param.getObjectExtra("nbSavedCount");
                            if (saved instanceof Integer) {
                                ((Canvas) param.args[0]).restoreToCount((Integer) saved);
                            }
                        }
                    });
                }
            } catch (Throwable ignored) {}

            // Clip touchable region so extra top height doesn't block keyboard bottom row
            try {
                final Field ctxF = findFieldSafe(insetsCls, "context");
                Class<?> infoCls = Class.forName("android.view.ViewTreeObserver$InternalInsetsInfo");
                final Field modeF = findFieldSafe(infoCls, "mTouchableInsets");
                final Method setMode = infoCls.getMethod("setTouchableInsets", int.class);
                final Field regionF = infoCls.getField("touchableRegion");
                final Rect stockRect = new Rect();
                XposedBridge.hookMethod(insetsCls.getMethod("updateInsetsTouchability", infoCls), new XC_MethodHook() {
                    @Override
                    protected void afterHookedMethod(MethodHookParam param) {
                        if (!sTaskbarWindowGrown && !sPrefNavHandleFollow) return;
                        try {
                            Object ctxObj = ctxF.get(param.thisObject);
                            if (ctxObj == null) return;
                            boolean grows = Boolean.TRUE.equals(isPhoneMode.invoke(ctxObj))
                                    && !Boolean.TRUE.equals(isThreeBtn.invoke(ctxObj));
                            if (grows && !Boolean.TRUE.equals(isFull.invoke(ctxObj))) {
                                WindowManager.LayoutParams lp = (WindowManager.LayoutParams) winParamsF.get(ctxObj);
                                if (lp != null && lp.height > extraPx) {
                                    Object info = param.args[0];
                                    stockRect.set(0, extraPx, Integer.MAX_VALUE / 2, lp.height);
                                    Region reg = (Region) regionF.get(info);
                                    if (modeF.getInt(info) == TOUCHABLE_INSETS_REGION) {
                                        reg.op(stockRect, Region.Op.INTERSECT);
                                    } else {
                                        reg.set(stockRect);
                                        setMode.invoke(info, TOUCHABLE_INSETS_REGION);
                                    }
                                }
                            }
                        } catch (Throwable ignored) {}
                    }
                });
            } catch (Throwable ignored) {}

            XposedBridge.hookAllConstructors(ctrlCls, new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    if (param.thisObject != null) sHandles.add(param.thisObject);
                }
            });

            final Method getInputRes = handlerCls.getDeclaredMethod("getInputResource", int.class);
            getInputRes.setAccessible(true);
            final Field consumerF = findFieldSafe(getInputRes.getReturnType(), "uncheckedConsumer");
            final Method getConsumerType = consumerCls.getMethod("getType");
            final Method getDisplayId = InputEvent.class.getMethod("getDisplayId");
            final Method onInputEvent = handlerCls.getDeclaredMethod("onInputEvent", InputEvent.class);

            XposedBridge.hookMethod(onInputEvent, new XC_MethodHook() {
                private void applyHandleOffset(float x, float y) {
                    sOffX = x;
                    sOffY = y;
                    synchronized (sHandles) {
                        for (Object h : sHandles) {
                            if (h == null) continue;
                            try {
                                Object v = viewF.get(h);
                                if (v instanceof View) ((View) v).setTranslationX(x);
                                setLift.invoke(h, y);
                            } catch (Throwable ignored) {}
                        }
                    }
                }

                private void stopSettling() {
                    if (sSettling != null) {
                        Choreographer.getInstance().removeFrameCallback(sSettling);
                        sSettling = null;
                    }
                }

                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    if (!sPrefNavHandleFollow) {
                        if (sTracking || sSettling != null || sOffX != 0f || sOffY != 0f) {
                            sTracking = false;
                            stopSettling();
                            if (sVelocity != null) { sVelocity.recycle(); sVelocity = null; }
                            applyHandleOffset(0f, 0f);
                        }
                        return;
                    }
                    if (!(param.args[0] instanceof MotionEvent)) return;
                    MotionEvent ev = (MotionEvent) param.args[0];
                    try {
                        int action = ev.getActionMasked();
                        float wPx = Math.max(1, metrics.widthPixels);
                        float hPx = Math.max(1, metrics.heightPixels);
                        if (action == MotionEvent.ACTION_DOWN) {
                            Object res = getInputRes.invoke(param.thisObject, getDisplayId.invoke(ev));
                            Object cons = (res != null && consumerF != null) ? consumerF.get(res) : null;
                            int type = (cons != null) ? (Integer) getConsumerType.invoke(cons) : 0;
                            if ((type & GESTURE_TYPES) != 0) {
                                stopSettling();
                                sTracking = true;
                                sDownX = ev.getRawX();
                                sDownY = ev.getRawY();
                                sBaseX = sOffX;
                                sBaseY = sOffY;
                                sDragX = 0f;
                                sDragY = 0f;
                                if (sVelocity != null) sVelocity.recycle();
                                sVelocity = VelocityTracker.obtain();
                                sVelocity.addMovement(ev);
                            }
                        } else if (action == MotionEvent.ACTION_MOVE && sTracking) {
                            if (sVelocity != null) sVelocity.addMovement(ev);
                            sDragX = ev.getRawX() - sDownX;
                            sDragY = Math.min(0f, ev.getRawY() - sDownY);
                            applyHandleOffset(
                                    sBaseX + followCurve(sDragX, wPx, SHIFT_DP, density),
                                    sBaseY + followCurve(sDragY, hPx, LIFT_DP, density)
                            );
                        } else if ((action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) && sTracking) {
                            sTracking = false;
                            double vx = 0.0, vy = 0.0;
                            if (sVelocity != null) {
                                sVelocity.addMovement(ev);
                                sVelocity.computeCurrentVelocity(1000);
                                vx = handoffVel(sVelocity.getXVelocity(), sDragX, wPx, SHIFT_DP, sOffX, density);
                                vy = (sDragY < 0f)
                                        ? handoffVel(sVelocity.getYVelocity(), sDragY, hPx, LIFT_DP, sOffY, density)
                                        : 0.0;
                                sVelocity.recycle();
                                sVelocity = null;
                            }
                            if (sOffX != 0f || sOffY != 0f) {
                                final DampedSpring sx = new DampedSpring(sOffX, vx);
                                final DampedSpring sy = new DampedSpring(sOffY, vy);
                                final long[] startNs = new long[]{-1L};
                                Choreographer.FrameCallback cb = new Choreographer.FrameCallback() {
                                    @Override
                                    public void doFrame(long frameTimeNanos) {
                                        if (startNs[0] < 0) startNs[0] = frameTimeNanos;
                                        double t = (frameTimeNanos - startNs[0]) / 1e9;
                                        double x = sx.position(t);
                                        double y = sy.position(t);
                                        boolean atRest = Math.abs(x) < 0.5 && Math.abs(y) < 0.5
                                                && Math.abs(sx.velocity(t)) < 10.0 && Math.abs(sy.velocity(t)) < 10.0;
                                        if (atRest || t > 2.0) {
                                            applyHandleOffset(0f, 0f);
                                            sSettling = null;
                                        } else {
                                            applyHandleOffset((float) x, (float) y);
                                            Choreographer.getInstance().postFrameCallback(this);
                                        }
                                    }
                                };
                                sSettling = cb;
                                Choreographer.getInstance().postFrameCallback(cb);
                            }
                        }
                    } catch (Throwable ignored) {
                        sTracking = false;
                    }
                }
            });

            Log.i(TAG, "Nav handle follow hook installed");
        } catch (Throwable t) {
            Log.e(TAG, "installNavHandleFollow failed: " + t.getMessage());
        }
    }

    // =========================================================================
    // 31. SystemUI side: AOSP-style Back Gesture (Material You capsule + Nothing dot arrow)
    // =========================================================================
    private static final float BACK_BG_SCALE = 1.25f;
    private static final float BACK_ARROW_SCALE = 0.8f;
    private static final int BACK_DOTS = 3;

    public static synchronized void initSystemUI(ClassLoader cl) {
        if (sSystemUiInstalled || cl == null) return;
        sSystemUiInstalled = true;

        try {
            String panelName = "com.android.systemui.navigationbar.gestural.BackPanel";
            Class<?> panelCls = findClassSafe(panelName, cl);
            Class<?> animFloatCls = findClassSafe(panelName + "$AnimatedFloat", cl);
            if (panelCls == null || animFloatCls == null) return;

            final Method getPos = animFloatCls.getMethod("getPos");
            final Field arrowLengthF = findFieldSafe(panelCls, "arrowLength");
            final Field arrowHeightF = findFieldSafe(panelCls, "arrowHeight");
            final Field bgWidthF = findFieldSafe(panelCls, "backgroundWidth");
            final Field bgHeightF = findFieldSafe(panelCls, "backgroundHeight");
            final Field edgeCornerF = findFieldSafe(panelCls, "backgroundEdgeCornerRadius");
            final Field farCornerF = findFieldSafe(panelCls, "backgroundFarCornerRadius");
            final Field scaleF = findFieldSafe(panelCls, "scale");
            final Field scalePivotXF = findFieldSafe(panelCls, "scalePivotX");
            final Field horizTransF = findFieldSafe(panelCls, "horizontalTranslation");
            final Field vertTransF = findFieldSafe(panelCls, "verticalTranslation");
            final Field arrowAlphaF = findFieldSafe(panelCls, "arrowAlpha");
            final Field bgAlphaF = findFieldSafe(panelCls, "backgroundAlpha");
            final Field arrowPaintF = findFieldSafe(panelCls, "arrowPaint");
            final Field bgPaintF = findFieldSafe(panelCls, "arrowBackgroundPaint");
            final Field bgRectF = findFieldSafe(panelCls, "arrowBackgroundRect");
            final Field arrowPathF = findFieldSafe(panelCls, "arrowPath");
            final Field isLeftF = findFieldSafe(panelCls, "isLeftPanel");
            final Field arrowsPointLeftF = findFieldSafe(panelCls, "arrowsPointLeft");

            final Path bgPath = new Path();
            final float[] cornerRadii = new float[8];

            Method onDraw = panelCls.getDeclaredMethod("onDraw", Canvas.class);
            XposedBridge.hookMethod(onDraw, new XC_MethodHook() {
                private int cachedUiMode = -1;
                private long lastColorCheckMs = 0L;
                private int cachedBgColor = 0;
                private int cachedArrowColor = 0;
                private boolean paintStyleWasFill = false;

                private float pos(Object self, Field f) throws Throwable {
                    return (Float) getPos.invoke(f.get(self));
                }

                private int resolveSysColor(Context c, int resId, int fallbackColor) {
                    if (android.os.Build.VERSION.SDK_INT >= 31) {
                        try {
                            return c.getColor(resId);
                        } catch (Throwable ignored) {}
                    }
                    return fallbackColor;
                }

                @Override
                protected void beforeHookedMethod(MethodHookParam param) {
                    if (!sPrefBackGestureAosp) {
                        if (paintStyleWasFill) {
                            try {
                                Paint arrowPaint = (Paint) arrowPaintF.get(param.thisObject);
                                if (arrowPaint != null) arrowPaint.setStyle(Paint.Style.STROKE);
                                paintStyleWasFill = false;
                            } catch (Throwable ignored) {}
                        }
                        return;
                    }
                    try {
                        View self = (View) param.thisObject;
                        Canvas canvas = (Canvas) param.args[0];
                        Paint arrowPaint = (Paint) arrowPaintF.get(self);
                        Paint bgPaint = (Paint) bgPaintF.get(self);
                        Context c = self.getContext();
                        int uiMode = c.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK;
                        long nowMs = android.os.SystemClock.uptimeMillis();
                        if (uiMode != cachedUiMode || (nowMs - lastColorCheckMs) > 1000L) {
                            boolean night = (uiMode == Configuration.UI_MODE_NIGHT_YES);
                            cachedBgColor = night
                                    ? resolveSysColor(c, android.R.color.system_accent1_700, 0xFF33353A)
                                    : resolveSysColor(c, android.R.color.system_accent1_200, 0xFFD4D7DF);
                            cachedArrowColor = night
                                    ? resolveSysColor(c, android.R.color.system_accent1_100, 0xFFE8EAED)
                                    : resolveSysColor(c, android.R.color.system_accent1_900, 0xFF1A1C1E);
                            cachedUiMode = uiMode;
                            lastColorCheckMs = nowMs;
                        }
                        bgPaint.setColor(cachedBgColor);
                        arrowPaint.setColor(cachedArrowColor);
                        arrowPaint.setStyle(Paint.Style.FILL);
                        paintStyleWasFill = true;
                        float dotR = arrowPaint.getStrokeWidth();

                        float halfH = pos(self, bgHeightF) * BACK_BG_SCALE * 0.5f;
                        float width = pos(self, bgWidthF) * BACK_BG_SCALE;
                        float edge = pos(self, edgeCornerF) * BACK_BG_SCALE;
                        float far = pos(self, farCornerF) * BACK_BG_SCALE;
                        boolean left = isLeftF.getBoolean(self);

                        canvas.save();
                        if (!left) canvas.scale(-1f, 1f, self.getWidth() * 0.5f, 0f);
                        canvas.translate(pos(self, horizTransF), self.getHeight() * 0.5f + pos(self, vertTransF));
                        float s = pos(self, scaleF);
                        canvas.scale(s, s, pos(self, scalePivotXF), 0f);

                        RectF rect = (RectF) bgRectF.get(self);
                        rect.set(0f, -halfH, width, halfH);
                        cornerRadii[0] = edge; cornerRadii[1] = edge;
                        cornerRadii[2] = far;  cornerRadii[3] = far;
                        cornerRadii[4] = far;  cornerRadii[5] = far;
                        cornerRadii[6] = edge; cornerRadii[7] = edge;
                        bgPath.reset();
                        bgPath.addRoundRect(rect, cornerRadii, Path.Direction.CW);
                        float bgAlpha = pos(self, bgAlphaF);
                        bgPaint.setAlpha(Math.max(0, Math.min(255, (int) (255f * bgAlpha))));
                        canvas.drawPath(bgPath, bgPaint);

                        float dx = pos(self, arrowLengthF) * BACK_ARROW_SCALE;
                        float dy = pos(self, arrowHeightF) * BACK_ARROW_SCALE;
                        canvas.translate((width - dx) * 0.5f, 0f);
                        if (!(arrowsPointLeftF.getBoolean(self) ^ left)) {
                            canvas.scale(-1f, 1f, 0f, 0f);
                            canvas.translate(-dx, 0f);
                        }
                        Path arrowPath = (Path) arrowPathF.get(self);
                        arrowPath.reset();
                        if (dx < dotR) dx = 0f;
                        arrowPath.addCircle(0f, 0f, dotR, Path.Direction.CW);
                        for (int i = 1; i <= BACK_DOTS; i++) {
                            float x = dx * i / BACK_DOTS;
                            float y = dy * i / BACK_DOTS;
                            arrowPath.addCircle(x, y, dotR, Path.Direction.CW);
                            arrowPath.addCircle(x, -y, dotR, Path.Direction.CW);
                        }
                        float aAlpha = Math.min(pos(self, arrowAlphaF), bgAlpha);
                        arrowPaint.setAlpha(Math.max(0, Math.min(255, (int) (255f * aAlpha))));
                        canvas.drawPath(arrowPath, arrowPaint);
                        canvas.restore();
                        param.setResult(null);
                    } catch (Throwable ignored) {}
                }
            });
            Log.i(TAG, "AOSP-style back gesture hook installed");
        } catch (Throwable t) {
            Log.e(TAG, "initSystemUI failed: " + t.getMessage());
        }
    }

    // =========================================================================
    // 32. IME process side: Hide-keyboard button under keyboard (replaces Essential Voice)
    // =========================================================================
    private static final int NAVBAR_FLAG_VOICE_INPUT = 1024;
    private static final int NAV_BUTTON_FLAG_VOICE_INPUT = 128;
    private static final Set<Object> sImeControllers =
            Collections.synchronizedSet(Collections.newSetFromMap(new WeakHashMap<Object, Boolean>()));
    private static volatile boolean sImeDarkWatched = false;
    private static volatile Boolean sImeNight = null;

    public static synchronized void initIme(ClassLoader cl) {
        if (sImeInstalled || cl == null) return;
        sImeInstalled = true;

        try {
            Class<?> navViewCls = findClassSafe("android.inputmethodservice.navigationbar.NavigationBarView", cl);
            if (navViewCls != null) {
                XposedHelpers.findAndHookMethod(navViewCls, "setNavbarFlags", int.class, new XC_MethodHook() {
                    @Override
                    protected void beforeHookedMethod(MethodHookParam param) {
                        if (!sPrefImeHideButton) return;
                        int flags = (Integer) param.args[0];
                        param.args[0] = flags & ~NAVBAR_FLAG_VOICE_INPUT;
                    }
                });
            }

            Class<?> ctrlCls = findClassSafe("android.inputmethodservice.NavigationBarController", cl);
            if (ctrlCls != null) {
                for (Method m : ctrlCls.getDeclaredMethods()) {
                    if ("onNavigationButtonFlagsChanged".equals(m.getName())
                            && m.getParameterTypes().length >= 1 && m.getParameterTypes()[0] == int.class) {
                        XposedBridge.hookMethod(m, new XC_MethodHook() {
                            @Override
                            protected void beforeHookedMethod(MethodHookParam param) {
                                if (!sPrefImeHideButton) return;
                                int flags = (Integer) param.args[0];
                                param.args[0] = flags & ~NAV_BUTTON_FLAG_VOICE_INPUT;
                            }
                        });
                    }
                }
                XposedHelpers.findAndHookMethod(ctrlCls, "calculateTargetDarkIntensity",
                        int.class, boolean.class, new XC_MethodHook() {
                            @Override
                            protected void beforeHookedMethod(MethodHookParam param) {
                                if (!sPrefImeHideButton || Boolean.TRUE.equals(param.args[1])) return;
                                boolean night = (Resources.getSystem().getConfiguration().uiMode
                                        & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
                                param.setResult(night ? 0f : 1f);
                            }
                        });

                final Field appF = findFieldSafe(ctrlCls, "mAppearance");
                final Method retint = ctrlCls.getDeclaredMethod("onSystemBarAppearanceChanged", int.class);
                retint.setAccessible(true);
                XposedBridge.hookAllConstructors(ctrlCls, new XC_MethodHook() {
                    @Override
                    protected void afterHookedMethod(MethodHookParam param) {
                        if (param.thisObject == null) return;
                        sImeControllers.add(param.thisObject);
                        watchImeDarkMode(appF, retint);
                    }
                });
            }
            Log.i(TAG, "IME hide-keyboard button hook installed");
        } catch (Throwable t) {
            Log.e(TAG, "initIme failed: " + t.getMessage());
        }
    }

    private static synchronized void watchImeDarkMode(final Field appearanceF, final Method retint) {
        if (sImeDarkWatched || appearanceF == null || retint == null) return;
        try {
            Context app = (Context) Class.forName("android.app.ActivityThread")
                    .getMethod("currentApplication").invoke(null);
            if (app == null) return;
            sImeDarkWatched = true;
            sImeNight = (app.getResources().getConfiguration().uiMode
                    & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
            app.registerComponentCallbacks(new ComponentCallbacks() {
                @Override
                public void onConfigurationChanged(Configuration newConfig) {
                    boolean n = (newConfig.uiMode & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
                    if (Boolean.valueOf(n).equals(sImeNight)) return;
                    sImeNight = n;
                    List<Object> live;
                    synchronized (sImeControllers) {
                        live = new ArrayList<>(sImeControllers);
                    }
                    for (Object c : live) {
                        try { retint.invoke(c, appearanceF.getInt(c)); } catch (Throwable ignored) {}
                    }
                }
                @Override public void onLowMemory() {}
            });
        } catch (Throwable ignored) {}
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
