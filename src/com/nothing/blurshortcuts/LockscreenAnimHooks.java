package com.nothing.blurshortcuts;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.TimeInterpolator;
import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Matrix;
import android.graphics.Picture;
import android.graphics.PixelFormat;
import android.graphics.Point;
import android.graphics.Rect;
import android.graphics.RenderNode;
import android.graphics.drawable.Drawable;
import android.hardware.display.DisplayManager;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.SystemClock;
import android.provider.Settings;
import android.util.Log;
import android.view.Choreographer;
import android.view.Display;
import android.view.RoundedCorner;
import android.view.SurfaceControl;
import android.view.View;
import android.view.ViewGroup;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.List;
import java.util.WeakHashMap;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;

/**
 * Lock screen animation hooks (Stage 2 / Group B) for Nothing OS 5.0 (Android 17):
 *  1. AOD widget crossfade (500ms easeOutExpo RenderNode snapshot crossfade)
 *  2. Unlock zoom animation (80% -> 100% easeOutExpo on Shell Transitions leash)
 *  3. Better wake / sleep animations (smooth easeOutExpo rise/fade on wake & fade-out on sleep)
 */
public final class LockscreenAnimHooks {
    private static final String TAG = "NothingBlurLSAnim";

    private static volatile boolean sPrefWidgetAodCrossfade = true;
    private static volatile boolean sPrefUnlockZoom = true;
    private static volatile boolean sPrefWakeAnim = true;

    private static boolean sInstalled = false;

    private LockscreenAnimHooks() {}

    public static void updatePrefs(boolean widgetAodCrossfade, boolean unlockZoom, boolean wakeAnim) {
        sPrefWidgetAodCrossfade = widgetAodCrossfade;
        sPrefUnlockZoom = unlockZoom;
        sPrefWakeAnim = wakeAnim;
    }

    private static float easeOutExpo(float t) {
        if (t >= 1f) return 1f;
        if (t <= 0f) return 0f;
        return 1f - (float) Math.pow(2.0, -10.0 * t);
    }

    public static synchronized void initSystemUI(ClassLoader cl) {
        if (sInstalled || cl == null) return;
        sInstalled = true;

        installWidgetAodCrossfade(cl);
        installUnlockZoom(cl);
        installWakeSleepAnim(cl);
    }

    // =========================================================================
    // 1. AOD Widget Crossfade
    // =========================================================================
    private static final long CROSSFADE_DURATION_MS = 500L;
    private static final WeakHashMap<View, ValueAnimator> sRunningCrossfades = new WeakHashMap<>();
    private static volatile long sWidgetOpaqueUntil = 0L;
    private static volatile boolean sWidgetAodStyle = false;

    private static final class PictureSnapshotDrawable extends Drawable {
        private final Picture mPicture;
        private final RenderNode mNode;
        private int mAlpha = 255;

        PictureSnapshotDrawable(Picture picture, int width, int height) {
            mPicture = picture;
            if (Build.VERSION.SDK_INT >= 29) {
                RenderNode rn = new RenderNode("NothingBlurWidgetSnap");
                rn.setPosition(0, 0, width, height);
                Canvas c = rn.beginRecording(width, height);
                c.drawPicture(picture);
                rn.endRecording();
                mNode = rn;
            } else {
                mNode = null;
            }
        }

        @Override
        public void draw(Canvas canvas) {
            if (mAlpha <= 0) return;
            Rect b = getBounds();
            if (mNode != null && canvas.isHardwareAccelerated() && Build.VERSION.SDK_INT >= 29) {
                mNode.setAlpha(mAlpha / 255f);
                int save = canvas.save();
                canvas.translate(b.left, b.top);
                canvas.drawRenderNode(mNode);
                canvas.restoreToCount(save);
            } else {
                int save = canvas.saveLayerAlpha(b.left, b.top, b.right, b.bottom, mAlpha);
                canvas.translate(b.left, b.top);
                canvas.drawPicture(mPicture);
                canvas.restoreToCount(save);
            }
        }

        @Override
        public void setAlpha(int alpha) {
            if (mAlpha != alpha) {
                mAlpha = alpha;
                invalidateSelf();
            }
        }

        @Override
        public int getAlpha() { return mAlpha; }

        @Override
        public void setColorFilter(ColorFilter colorFilter) {}

        @Override
        @SuppressWarnings("deprecation")
        public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    }

    private static void installWidgetAodCrossfade(ClassLoader cl) {
        try {
            Class<?> hostCls = findClassSafe("com.nothing.cardhost.CardWidgetHostView", cl);
            if (hostCls == null) return;
            final Field fCurrentMode = findFieldSafe(hostCls, "currentViewMode");
            final Field fInitialStyle = findFieldSafe(hostCls, "initialStyle");
            final Field fNormalView = findFieldSafe(hostCls, "normalStyleView");
            final Field fSimpleView = findFieldSafe(hostCls, "simpleStyleView");

            Method switchStyle = null;
            for (Method m : hostCls.getDeclaredMethods()) {
                if ("switchStyle".equals(m.getName()) && m.getParameterTypes().length == 3
                        && m.getParameterTypes()[0] == int.class) {
                    switchStyle = m;
                    break;
                }
            }
            if (switchStyle == null) return;

            XposedBridge.hookMethod(switchStyle, new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam param) {
                    if (!sPrefWidgetAodCrossfade) return;
                    try {
                        View view = (View) param.thisObject;
                        int style = (Integer) param.args[0];
                        sWidgetAodStyle = (style == 2);
                        Object target = ((style == 1) ? fNormalView : fSimpleView).get(view);
                        boolean switches = (fCurrentMode != null && fCurrentMode.getInt(view) == 1)
                                && (fInitialStyle != null && fInitialStyle.getInt(view) != style)
                                && target != null;
                        if (!switches || !(view.getParent() instanceof ViewGroup)
                                || !view.isAttachedToWindow() || !view.isShown()
                                || view.getWidth() <= 0 || view.getHeight() <= 0) {
                            return;
                        }
                        ValueAnimator prev = sRunningCrossfades.remove(view);
                        if (prev != null) prev.end();

                        Picture pic = new Picture();
                        view.draw(pic.beginRecording(view.getWidth(), view.getHeight()));
                        pic.endRecording();
                        param.setObjectExtra("nbPendingSnap",
                                new PictureSnapshotDrawable(pic, view.getWidth(), view.getHeight()));
                        param.setObjectExtra("nbPendingParent", view.getParent());
                    } catch (Throwable ignored) {}
                }

                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    final Drawable snap = (Drawable) param.getObjectExtra("nbPendingSnap");
                    final ViewGroup parent = (ViewGroup) param.getObjectExtra("nbPendingParent");
                    if (snap == null || parent == null) return;
                    try {
                        final View view = (View) param.thisObject;
                        int left = (int) (view.getLeft() + view.getTranslationX());
                        int top = (int) (view.getTop() + view.getTranslationY());
                        snap.setBounds(left, top, left + view.getWidth(), top + view.getHeight());
                        parent.getOverlay().add(snap);
                        sWidgetOpaqueUntil = SystemClock.uptimeMillis() + CROSSFADE_DURATION_MS + 50L;

                        View p = view;
                        while (p.getParent() instanceof View) {
                            p = (View) p.getParent();
                            if ("com.nothing.systemui.widget.NTWidgetContainer".equals(p.getClass().getName())) {
                                if (p.getVisibility() == View.VISIBLE) p.setAlpha(1f);
                                break;
                            }
                        }

                        view.setAlpha(0f);
                        ValueAnimator anim = ValueAnimator.ofFloat(0f, 1f).setDuration(CROSSFADE_DURATION_MS);
                        anim.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
                            @Override
                            public void onAnimationUpdate(ValueAnimator a) {
                                float e = easeOutExpo(a.getAnimatedFraction());
                                view.setAlpha(e);
                                snap.setAlpha((int) ((1f - e) * 255f));
                            }
                        });
                        anim.addListener(new AnimatorListenerAdapter() {
                            @Override
                            public void onAnimationEnd(Animator animation) {
                                parent.getOverlay().remove(snap);
                                view.setAlpha(1f);
                                if (sRunningCrossfades.get(view) == animation) {
                                    sRunningCrossfades.remove(view);
                                }
                            }
                        });
                        sRunningCrossfades.put(view, anim);
                        anim.start();
                    } catch (Throwable ignored) {}
                }
            });

            // Keep widget container opaque while crossfade runs on wake
            Class<?> wakeCls = findClassSafe("com.android.systemui.keyguard.WakefulnessLifecycle", cl);
            if (wakeCls != null) {
                Method waking = findMethodSafe(wakeCls, "dispatchStartedWakingUp", int.class);
                if (waking != null) {
                    XposedBridge.hookMethod(waking, new XC_MethodHook() {
                        @Override
                        protected void beforeHookedMethod(MethodHookParam param) {
                            if (sPrefWidgetAodCrossfade && sWidgetAodStyle) {
                                sWidgetOpaqueUntil = SystemClock.uptimeMillis() + CROSSFADE_DURATION_MS + 50L;
                            }
                        }
                    });
                }
            }

            Class<?> elemCls = findClassSafe("com.android.systemui.keyguard.ui.composable.elements.NTWidgetElementProvider", cl);
            if (elemCls != null) {
                for (Method m : elemCls.getDeclaredMethods()) {
                    if ("NTWidget$lambda$12$lambda$11".equals(m.getName()) && m.getParameterTypes().length == 3) {
                        XposedBridge.hookMethod(m, new XC_MethodHook() {
                            @Override
                            protected void afterHookedMethod(MethodHookParam param) {
                                if (!sPrefWidgetAodCrossfade) return;
                                if (param.args[2] instanceof View) {
                                    View container = (View) param.args[2];
                                    if (container.getVisibility() == View.VISIBLE
                                            && SystemClock.uptimeMillis() < sWidgetOpaqueUntil) {
                                        container.setAlpha(1f);
                                    }
                                }
                            }
                        });
                        break;
                    }
                }
            }

            Log.i(TAG, "AOD widget crossfade hook installed");
        } catch (Throwable t) {
            Log.e(TAG, "installWidgetAodCrossfade failed: " + t.getMessage());
        }
    }

    // =========================================================================
    // 2. Unlock Zoom Animation (80% -> 100% easeOutExpo)
    // =========================================================================
    private static final float ZOOM_DURATION_MS = 500f;
    private static final float ZOOM_START_SCALE = 0.8f;
    private static final float ZOOM_MAX_FRAME_MS = 50f;
    private static final long ZOOM_WINDOW_MS = 600L;
    private static final long ZOOM_VISIBLE_WAIT_MS = 400L;
    private static final float ZOOM_REVEAL_VISIBLE = 0.3f;
    private static final long ZOOM_HOLD_LIMIT_MS = 1500L;
    private static final int TRANSIT_OPEN = 1;
    private static final int TRANSIT_TO_FRONT = 3;
    private static final int TRANSIT_WAKE = 11;
    private static final int KEYGUARD_FLAGS = 0x100 | 0x800;

    private static volatile long sUnlockAt = 0L;
    private static volatile float sRevealAmount = 1f;

    private static final class ActiveZoom {
        final IBinder token;
        final SurfaceControl leash;
        final Rect bounds;
        final float offsetX;
        final float offsetY;
        final long begin = SystemClock.uptimeMillis();
        boolean started = false;
        float elapsed = 0f;
        long last = 0L;
        volatile boolean done = false;
        volatile boolean finishHeld = false;
        volatile Object heldWct = null;

        ActiveZoom(IBinder token, SurfaceControl leash, Rect bounds, float ox, float oy) {
            this.token = token;
            this.leash = leash;
            this.bounds = bounds;
            this.offsetX = ox;
            this.offsetY = oy;
        }
    }

    private static volatile ActiveZoom sActiveZoom = null;

    private static void installUnlockZoom(ClassLoader cl) {
        try {
            final Class<?> txCls = SurfaceControl.Transaction.class;
            final Method setMatrix = txCls.getMethod("setMatrix", SurfaceControl.class, Matrix.class, float[].class);
            final Method setCornerRadius = txCls.getMethod("setCornerRadius", SurfaceControl.class, float.class);

            // Track unlock decision & light reveal scrim
            Class<?> mediatorCls = findClassSafe("com.android.systemui.keyguard.KeyguardViewMediator", cl);
            if (mediatorCls != null) {
                for (Method m : mediatorCls.getDeclaredMethods()) {
                    if ("handleHide".equals(m.getName()) && m.getParameterTypes().length == 0) {
                        XposedBridge.hookMethod(m, new XC_MethodHook() {
                            @Override
                            protected void beforeHookedMethod(MethodHookParam param) {
                                if (sPrefUnlockZoom) sUnlockAt = SystemClock.uptimeMillis();
                            }
                        });
                    } else if ("handleShow".equals(m.getName()) && m.getParameterTypes().length == 1) {
                        XposedBridge.hookMethod(m, new XC_MethodHook() {
                            @Override
                            protected void beforeHookedMethod(MethodHookParam param) {
                                sUnlockAt = 0L;
                            }
                        });
                    }
                }
            }

            Class<?> scrimCls = findClassSafe("com.android.systemui.statusbar.LightRevealScrim", cl);
            if (scrimCls != null) {
                Method setRev = findMethodSafe(scrimCls, "setRevealAmount", float.class);
                if (setRev != null) {
                    XposedBridge.hookMethod(setRev, new XC_MethodHook() {
                        @Override
                        protected void beforeHookedMethod(MethodHookParam param) {
                            sRevealAmount = (Float) param.args[0];
                        }
                    });
                }
            }

            // Hook WM Shell Transitions
            Class<?> transCls = findClassSafe("com.android.wm.shell.transition.Transitions", cl);
            Class<?> activeCls = findClassSafe("com.android.wm.shell.transition.Transitions$ActiveTransition", cl);
            Class<?> wctCls = findClassSafe("android.window.WindowContainerTransaction", cl);
            if (transCls == null || activeCls == null || wctCls == null) return;

            final Field tokenF = findFieldSafe(activeCls, "mToken");
            final Field infoF = findFieldSafe(activeCls, "mInfo");
            final Field startTF = findFieldSafe(activeCls, "mStartT");

            Method playMethod = null;
            Method onFinishMethod = null;
            for (Method m : transCls.getDeclaredMethods()) {
                if ("playTransition".equals(m.getName()) && m.getParameterTypes().length == 1) {
                    playMethod = m;
                } else if (!Modifier.isStatic(m.getModifiers()) && m.getParameterTypes().length == 2
                        && m.getParameterTypes()[0] == IBinder.class && m.getParameterTypes()[1] == wctCls) {
                    if ("onFinish".equals(m.getName()) || onFinishMethod == null) {
                        onFinishMethod = m;
                    }
                }
            }
            if (playMethod == null || onFinishMethod == null || tokenF == null || infoF == null) return;
            final Method finalOnFinish = onFinishMethod;
            finalOnFinish.setAccessible(true);

            final Class<?> infoCls = infoF.getType();
            final Method getChanges = infoCls.getMethod("getChanges");
            final Method getType = infoCls.getMethod("getType");
            final Method getFlags = infoCls.getMethod("getFlags");

            final Class<?> changeCls = findClassSafe("android.window.TransitionInfo$Change", cl);
            if (changeCls == null) return;
            final Method getMode = changeCls.getMethod("getMode");
            final Method getLeash = changeCls.getMethod("getLeash");
            final Method getTaskInfo = changeCls.getMethod("getTaskInfo");
            final Method getEndAbsBounds = changeCls.getMethod("getEndAbsBounds");
            final Method getEndRelOffset = changeCls.getMethod("getEndRelOffset");

            final Matrix matrix = new Matrix();
            final float[] matVals = new float[9];

            XposedBridge.hookMethod(playMethod, new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam param) {
                    if (!sPrefUnlockZoom || sActiveZoom != null) return;
                    long at = sUnlockAt;
                    if (at == 0L || SystemClock.uptimeMillis() - at > ZOOM_WINDOW_MS) return;
                    try {
                        Object active = param.args[0];
                        if (active == null) return;
                        IBinder token = (IBinder) tokenF.get(active);
                        Object info = infoF.get(active);
                        if (token == null || info == null) return;

                        int type = (Integer) getType.invoke(info);
                        int flags = (Integer) getFlags.invoke(info);
                        if (type != TRANSIT_WAKE && (flags & KEYGUARD_FLAGS) == 0) return;

                        List<?> changes = (List<?>) getChanges.invoke(info);
                        Object targetChange = null;
                        if (changes != null) {
                            for (Object ch : changes) {
                                int mode = (Integer) getMode.invoke(ch);
                                if (getTaskInfo.invoke(ch) != null
                                        && (mode == TRANSIT_OPEN || mode == TRANSIT_TO_FRONT)) {
                                    Object l = getLeash.invoke(ch);
                                    if (l instanceof SurfaceControl && ((SurfaceControl) l).isValid()) {
                                        targetChange = ch;
                                        break;
                                    }
                                }
                            }
                        }
                        if (targetChange == null) return;

                        SurfaceControl leash = (SurfaceControl) getLeash.invoke(targetChange);
                        Rect absBounds = (Rect) getEndAbsBounds.invoke(targetChange);
                        Point offset = (Point) getEndRelOffset.invoke(targetChange);
                        if (absBounds == null || offset == null) return;

                        final float cornerRadius = getScreenCornerRadius();
                        final ActiveZoom z = new ActiveZoom(
                                token, leash, new Rect(0, 0, absBounds.width(), absBounds.height()),
                                offset.x, offset.y);
                        SurfaceControl.Transaction startT = (startTF != null)
                                ? (SurfaceControl.Transaction) startTF.get(active) : null;
                        if (startT != null) {
                            applyZoomFrame(startT, z, 0f, cornerRadius, matrix, matVals, setMatrix, setCornerRadius);
                        } else {
                            SurfaceControl.Transaction t = new SurfaceControl.Transaction();
                            try {
                                applyZoomFrame(t, z, 0f, cornerRadius, matrix, matVals, setMatrix, setCornerRadius);
                                t.apply();
                            } finally {
                                t.close();
                            }
                        }

                        sActiveZoom = z;
                        sUnlockAt = 0L;
                        runZoomLoop(param.thisObject, z, cornerRadius, matrix, matVals,
                                setMatrix, setCornerRadius, finalOnFinish);
                    } catch (Throwable t) {
                        Log.e(TAG, "Unlock zoom start error: " + t.getMessage());
                    }
                }
            });

            XposedBridge.hookMethod(finalOnFinish, new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam param) {
                    ActiveZoom z = sActiveZoom;
                    if (z != null && z.token == param.args[0] && !z.done) {
                        z.finishHeld = true;
                        z.heldWct = param.args[1];
                        param.setResult(null);
                    }
                }
            });

            Log.i(TAG, "Unlock zoom animation hook installed");
        } catch (Throwable t) {
            Log.e(TAG, "installUnlockZoom failed: " + t.getMessage());
        }
    }

    private static float getScreenCornerRadius() {
        try {
            Context c = XposedInit.sAppContext;
            if (c != null && Build.VERSION.SDK_INT >= 31) {
                DisplayManager dm = c.getSystemService(DisplayManager.class);
                Display d = (dm != null) ? dm.getDisplay(Display.DEFAULT_DISPLAY) : null;
                RoundedCorner rc = (d != null) ? d.getRoundedCorner(RoundedCorner.POSITION_TOP_LEFT) : null;
                if (rc != null) return rc.getRadius();
            }
        } catch (Throwable ignored) {}
        return 0f;
    }

    private static void applyZoomFrame(SurfaceControl.Transaction t, ActiveZoom z, float e,
                                       float cornerRadius, Matrix matrix, float[] vals,
                                       Method setMatrix, Method setCornerRadius) throws Throwable {
        float scale = ZOOM_START_SCALE + (1f - ZOOM_START_SCALE) * e;
        matrix.setScale(scale, scale, z.bounds.width() * 0.5f, z.bounds.height() * 0.5f);
        matrix.postTranslate(z.offsetX, z.offsetY);
        setMatrix.invoke(t, z.leash, matrix, vals);
        if (e < 1f) {
            t.setCrop(z.leash, z.bounds);
            setCornerRadius.invoke(t, z.leash, cornerRadius);
        } else {
            setCornerRadius.invoke(t, z.leash, 0f);
        }
    }

    private static void releaseZoom(Object transitionsObj, ActiveZoom z, Method onFinish) {
        z.done = true;
        if (sActiveZoom == z) sActiveZoom = null;
        if (!z.finishHeld) return;
        z.finishHeld = false;
        try {
            onFinish.invoke(transitionsObj, z.token, z.heldWct);
        } catch (Throwable ignored) {}
    }

    private static void runZoomLoop(final Object transitionsObj, final ActiveZoom z,
                                    final float cornerRadius, final Matrix matrix, final float[] vals,
                                    final Method setMatrix, final Method setCornerRadius,
                                    final Method onFinish) {
        final Choreographer choreographer = Choreographer.getInstance();
        Looper looper = Looper.myLooper();
        if (looper != null) {
            new Handler(looper).postDelayed(new Runnable() {
                @Override
                public void run() {
                    if (!z.done) releaseZoom(transitionsObj, z, onFinish);
                }
            }, ZOOM_HOLD_LIMIT_MS);
        }

        choreographer.postFrameCallback(new Choreographer.FrameCallback() {
            @Override
            public void doFrame(long frameTimeNanos) {
                if (z.done) return;
                long nowMs = frameTimeNanos / 1_000_000L;
                if (!z.started) {
                    boolean visible = (sRevealAmount >= ZOOM_REVEAL_VISIBLE);
                    if (visible || (SystemClock.uptimeMillis() - z.begin > ZOOM_VISIBLE_WAIT_MS)) {
                        z.started = true;
                    }
                } else if (z.last != 0L) {
                    z.elapsed += Math.min((float) (nowMs - z.last), ZOOM_MAX_FRAME_MS);
                }
                if (z.started) z.last = nowMs;

                float p = Math.min(1f, z.elapsed / ZOOM_DURATION_MS);
                boolean end = (p >= 1f) || !z.leash.isValid();
                try {
                    if (z.leash.isValid()) {
                        SurfaceControl.Transaction t = new SurfaceControl.Transaction();
                        try {
                            applyZoomFrame(t, z, end ? 1f : easeOutExpo(p), cornerRadius,
                                    matrix, vals, setMatrix, setCornerRadius);
                            t.apply();
                        } finally {
                            t.close();
                        }
                    }
                } catch (Throwable ignored) {
                    releaseZoom(transitionsObj, z, onFinish);
                    return;
                }
                if (end) {
                    releaseZoom(transitionsObj, z, onFinish);
                } else {
                    choreographer.postFrameCallback(this);
                }
            }
        });
    }

    // =========================================================================
    // 3. Better Wake / Sleep Animations (easeOutExpo fade-out on sleep & rise/fade-in on wake)
    // =========================================================================
    private static final long WAKE_SLEEP_DURATION_MS = 480L;
    private static volatile Object sShadeWindowController = null;
    private static Drawable sSleepSnapshot = null;
    private static ViewGroup sSleepOverlayHost = null;
    private static ValueAnimator sSleepFadeAnim = null;
    private static ValueAnimator sWakeRiseAnim = null;

    private static void installWakeSleepAnim(ClassLoader cl) {
        try {
            Class<?> shadeCls = findClassSafe("com.android.systemui.shade.NotificationShadeWindowControllerImpl", cl);
            Class<?> wakeCls = findClassSafe("com.android.systemui.keyguard.WakefulnessLifecycle", cl);
            if (shadeCls == null || wakeCls == null) return;

            final Field rootViewField = findFieldSafe(shadeCls, "mWindowRootView");
            for (Method m : shadeCls.getDeclaredMethods()) {
                if ("attach".equals(m.getName()) || "applyWindowLayoutParams".equals(m.getName())) {
                    XposedBridge.hookMethod(m, new XC_MethodHook() {
                        @Override
                        protected void afterHookedMethod(MethodHookParam param) {
                            sShadeWindowController = param.thisObject;
                        }
                    });
                }
            }

            final TimeInterpolator expo = new TimeInterpolator() {
                @Override
                public float getInterpolation(float t) {
                    return easeOutExpo(t);
                }
            };

            Method goingToSleep = findMethodSafe(wakeCls, "dispatchStartedGoingToSleep", int.class);
            if (goingToSleep != null) {
                XposedBridge.hookMethod(goingToSleep, new XC_MethodHook() {
                    @Override
                    protected void beforeHookedMethod(MethodHookParam param) {
                        if (!sPrefWakeAnim || rootViewField == null) return;
                        try {
                            Context ctx = XposedInit.sAppContext;
                            if (ctx != null && Settings.Secure.getInt(ctx.getContentResolver(), "doze_always_on", 0) == 1) {
                                return; // Keep AOD transition untouched when AOD is active
                            }
                            Object ctrl = sShadeWindowController;
                            if (ctrl == null) return;
                            Object rootObj = rootViewField.get(ctrl);
                            if (!(rootObj instanceof ViewGroup)) return;
                            final ViewGroup root = (ViewGroup) rootObj;
                            if (!root.isShown() || root.getWidth() <= 0 || root.getHeight() <= 0) return;

                            clearSleepSnapshot();
                            Picture pic = new Picture();
                            root.draw(pic.beginRecording(root.getWidth(), root.getHeight()));
                            pic.endRecording();
                            final Drawable snap = new PictureSnapshotDrawable(pic, root.getWidth(), root.getHeight());
                            snap.setBounds(0, 0, root.getWidth(), root.getHeight());
                            root.getOverlay().add(snap);
                            sSleepSnapshot = snap;
                            sSleepOverlayHost = root;

                            ValueAnimator anim = ValueAnimator.ofInt(255, 0).setDuration(WAKE_SLEEP_DURATION_MS);
                            anim.setInterpolator(expo);
                            anim.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
                                @Override
                                public void onAnimationUpdate(ValueAnimator a) {
                                    snap.setAlpha((Integer) a.getAnimatedValue());
                                }
                            });
                            anim.addListener(new AnimatorListenerAdapter() {
                                @Override
                                public void onAnimationEnd(Animator animation) {
                                    clearSleepSnapshot();
                                }
                            });
                            sSleepFadeAnim = anim;
                            anim.start();
                        } catch (Throwable ignored) {}
                    }
                });
            }

            Method wakingUp = findMethodSafe(wakeCls, "dispatchStartedWakingUp", int.class);
            if (wakingUp != null) {
                XposedBridge.hookMethod(wakingUp, new XC_MethodHook() {
                    @Override
                    protected void afterHookedMethod(MethodHookParam param) {
                        clearSleepSnapshot();
                        if (!sPrefWakeAnim || rootViewField == null) return;
                        try {
                            Context ctx = XposedInit.sAppContext;
                            if (ctx != null && Settings.Secure.getInt(ctx.getContentResolver(), "doze_always_on", 0) == 1) {
                                return;
                            }
                            Object ctrl = sShadeWindowController;
                            if (ctrl == null) return;
                            Object rootObj = rootViewField.get(ctrl);
                            if (!(rootObj instanceof ViewGroup)) return;
                            final ViewGroup root = (ViewGroup) rootObj;
                            if (!root.isShown()) return;

                            if (sWakeRiseAnim != null) sWakeRiseAnim.cancel();
                            final float risePx = 28f * root.getResources().getDisplayMetrics().density;
                            root.setTranslationY(risePx);
                            root.setAlpha(0f);
                            ValueAnimator anim = ValueAnimator.ofFloat(0f, 1f).setDuration(WAKE_SLEEP_DURATION_MS);
                            anim.setInterpolator(expo);
                            anim.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
                                @Override
                                public void onAnimationUpdate(ValueAnimator a) {
                                    float f = (Float) a.getAnimatedValue();
                                    root.setTranslationY(risePx * (1f - f));
                                    root.setAlpha(f);
                                }
                            });
                            anim.addListener(new AnimatorListenerAdapter() {
                                @Override
                                public void onAnimationEnd(Animator animation) {
                                    root.setTranslationY(0f);
                                    root.setAlpha(1f);
                                    if (sWakeRiseAnim == animation) sWakeRiseAnim = null;
                                }
                            });
                            sWakeRiseAnim = anim;
                            anim.start();
                        } catch (Throwable ignored) {}
                    }
                });
            }

            Log.i(TAG, "Lockscreen wake/sleep animation hook installed");
        } catch (Throwable t) {
            Log.e(TAG, "installWakeSleepAnim failed: " + t.getMessage());
        }
    }

    private static void clearSleepSnapshot() {
        if (sSleepFadeAnim != null) {
            ValueAnimator a = sSleepFadeAnim;
            sSleepFadeAnim = null;
            a.cancel();
        }
        if (sSleepSnapshot != null && sSleepOverlayHost != null) {
            try { sSleepOverlayHost.getOverlay().remove(sSleepSnapshot); } catch (Throwable ignored) {}
        }
        sSleepSnapshot = null;
        sSleepOverlayHost = null;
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
