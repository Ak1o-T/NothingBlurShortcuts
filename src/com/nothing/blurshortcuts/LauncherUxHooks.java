package com.nothing.blurshortcuts;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.TimeInterpolator;
import android.animation.ValueAnimator;
import android.app.Activity;
import android.graphics.Rect;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.Interpolator;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;

/**
 * Nothing Launcher UX & Gesture hooks (Stage 1 — no DexKit):
 *  - 27. App drawer back gesture (no predictive-back shrink, light 0.96 home pull-back, 300ms easeOutExpo close)
 *  - 28. One-handed reach (swipe up from left/right screen edge on home screen to gather icons toward thumb)
 */
public final class LauncherUxHooks {
    private static final String TAG = "NothingBlurLauncherUX";

    private static volatile boolean sPrefDrawerBack = true;
    private static volatile boolean sPrefThumbReach = true;

    private static boolean sInstalled = false;

    private LauncherUxHooks() {}

    public static void updatePrefs(boolean drawerBack, boolean thumbReach) {
        sPrefDrawerBack = drawerBack;
        sPrefThumbReach = thumbReach;
    }

    private static float easeOutExpo(float t) {
        if (t >= 1f) return 1f;
        if (t <= 0f) return 0f;
        return 1f - (float) Math.pow(2.0, -10.0 * t);
    }

    public static synchronized void initLauncher(ClassLoader cl) {
        if (sInstalled || cl == null) return;
        sInstalled = true;

        installDrawerBack(cl);
        installThumbReach(cl);
    }

    // =========================================================================
    // 27. App Drawer Back Gesture
    // =========================================================================
    private static final long DRAWER_CLOSE_MS = 300L;
    private static final float DRAWER_PULLBACK_SCALE = 0.96f;
    private static final int ANIM_VERTICAL_PROGRESS = 0;
    private static final int ANIM_WORKSPACE_FADE = 3;
    private static final int ANIM_ALL_APPS_FADE = 10;
    private static final int ANIM_SCRIM_FADE = 11;
    private static final int ANIM_DEPTH = 13;
    private static final int ANIM_HOTSEAT_FADE = 16;

    private static boolean sInDrawerBack = false;
    private static boolean sInHomePullback = false;
    private static Object sPullbackScaleObj = null;

    private static void installDrawerBack(ClassLoader cl) {
        try {
            Class<?> stateCls = findClassSafe("com.android.launcher3.LauncherState", cl);
            Class<?> ctrlCls = findClassSafe("com.android.launcher3.allapps.AllAppsTransitionController", cl);
            if (stateCls == null || ctrlCls == null) return;

            Method onBackProgressed = ctrlCls.getDeclaredMethod("onBackProgressed", stateCls, float.class);
            XposedBridge.hookMethod(onBackProgressed, new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam param) {
                    if (sPrefDrawerBack) param.setResult(null);
                }
            });

            // Lighter home pull-back scale (0.96 easeOutExpo)
            try {
                Class<?> touchCls = findClassSafe("com.android.launcher3.uioverrides.touchcontrollers.NavBarToHomeTouchController", cl);
                Class<?> animFloatCls = findClassSafe("com.android.launcher3.anim.AnimatedFloat", cl);
                Class<?> pendingCls = findClassSafe("com.android.launcher3.anim.PendingAnimation", cl);
                if (touchCls != null && animFloatCls != null && pendingCls != null) {
                    Method getAllAppScale = ctrlCls.getDeclaredMethod("getAllAppScale");
                    XposedBridge.hookMethod(getAllAppScale, new XC_MethodHook() {
                        @Override
                        protected void afterHookedMethod(MethodHookParam param) {
                            if (sInHomePullback) sPullbackScaleObj = param.getResult();
                        }
                    });
                    Method addAnimFloat = pendingCls.getDeclaredMethod("addAnimatedFloat",
                            animFloatCls, float.class, float.class, TimeInterpolator.class);
                    XposedBridge.hookMethod(addAnimFloat, new XC_MethodHook() {
                        @Override
                        protected void beforeHookedMethod(MethodHookParam param) {
                            if (!sPrefDrawerBack || !sInHomePullback || sPullbackScaleObj == null) return;
                            if (param.args[0] == sPullbackScaleObj) {
                                param.args[2] = DRAWER_PULLBACK_SCALE;
                                param.args[3] = new TimeInterpolator() {
                                    @Override public float getInterpolation(float t) { return easeOutExpo(t); }
                                };
                            }
                        }
                    });
                    Method initCurAnim = touchCls.getDeclaredMethod("initCurrentAnimation");
                    XposedBridge.hookMethod(initCurAnim, new XC_MethodHook() {
                        @Override
                        protected void beforeHookedMethod(MethodHookParam param) {
                            sInHomePullback = true;
                        }
                        @Override
                        protected void afterHookedMethod(MethodHookParam param) {
                            sInHomePullback = false;
                            sPullbackScaleObj = null;
                        }
                    });
                }
            } catch (Throwable ignored) {}

            // Quick 300ms easeOutExpo close on back invoked
            try {
                Class<?> launcherCls = findClassSafe("com.android.launcher3.Launcher", cl);
                Class<?> allAppsStateCls = findClassSafe("com.android.launcher3.uioverrides.states.AllAppsState", cl);
                Class<?> configCls = findClassSafe("com.android.launcher3.states.StateAnimationConfig", cl);
                Class<?> swipeCls = findClassSafe("com.android.launcher3.touch.AllAppsSwipeController", cl);
                if (launcherCls != null && allAppsStateCls != null && configCls != null && swipeCls != null) {
                    Method onBackInvoked = allAppsStateCls.getDeclaredMethod("onBackInvoked", launcherCls);
                    XposedBridge.hookMethod(onBackInvoked, new XC_MethodHook() {
                        @Override
                        protected void beforeHookedMethod(MethodHookParam param) {
                            if (sPrefDrawerBack) sInDrawerBack = true;
                        }
                        @Override
                        protected void afterHookedMethod(MethodHookParam param) {
                            sInDrawerBack = false;
                        }
                    });

                    final Field durF = configCls.getField("duration");
                    final Field interpF = findFieldSafe(configCls, "mInterpolators");
                    for (Method m : swipeCls.getDeclaredMethods()) {
                        if ("applyAllAppsToNormalConfig".equals(m.getName())) {
                            XposedBridge.hookMethod(m, new XC_MethodHook() {
                                @Override
                                protected void afterHookedMethod(MethodHookParam param) {
                                    if (!sPrefDrawerBack || !sInDrawerBack || interpF == null) return;
                                    try {
                                        Object cfg = param.args[1];
                                        Interpolator[] slots = (Interpolator[]) interpF.get(cfg);
                                        if (slots == null) return;
                                        Interpolator linear = new Interpolator() {
                                            @Override public float getInterpolation(float t) { return t; }
                                        };
                                        Interpolator secondHalf = new Interpolator() {
                                            @Override public float getInterpolation(float t) { return Math.max(0f, 2f * t - 1f); }
                                        };
                                        if (slots.length > ANIM_HOTSEAT_FADE) {
                                            slots[ANIM_DEPTH] = linear;
                                            slots[ANIM_ALL_APPS_FADE] = linear;
                                            slots[ANIM_SCRIM_FADE] = linear;
                                            slots[ANIM_WORKSPACE_FADE] = secondHalf;
                                            slots[ANIM_HOTSEAT_FADE] = secondHalf;
                                        }
                                        for (int i = 0; i < slots.length; i++) {
                                            final Interpolator orig = slots[i];
                                            if (orig == null) continue;
                                            if (i == ANIM_VERTICAL_PROGRESS) {
                                                slots[i] = new Interpolator() {
                                                    @Override public float getInterpolation(float t) { return easeOutExpo(t); }
                                                };
                                            } else {
                                                slots[i] = new Interpolator() {
                                                    @Override public float getInterpolation(float t) {
                                                        return orig.getInterpolation(easeOutExpo(t));
                                                    }
                                                };
                                            }
                                        }
                                        durF.setLong(cfg, DRAWER_CLOSE_MS);
                                    } catch (Throwable ignored) {}
                                }
                            });
                        }
                    }
                }
            } catch (Throwable ignored) {}

            Log.i(TAG, "App drawer back gesture hook installed");
        } catch (Throwable t) {
            Log.e(TAG, "installDrawerBack failed: " + t.getMessage());
        }
    }

    // =========================================================================
    // 28. One-Handed Reach (ThumbReach)
    // =========================================================================
    private static final float TR_EDGE_DP = 36f;
    private static final float TR_TRIGGER_DP = 14f;
    private static final float TR_BOTTOM_EXCLUDE_DP = 72f;
    private static final long TR_HOLD_MS = 280L;
    private static final float TR_ICON_SCALE = 0.82f;
    private static final float TR_GAP_DP = 4f;
    private static final float TR_EDGE_MARGIN_DP = 16f;
    private static final float TR_PICK_SCALE = 1.15f;
    private static final long TR_GATHER_MS = 380L;
    private static final long TR_RESTORE_MS = 320L;

    private static final int MODE_IDLE = 0;
    private static final int MODE_PENDING = 1;
    private static final int MODE_PASS = 2;
    private static final int MODE_ACTIVE = 3;

    private static final class ReachItem {
        final View view;
        final boolean icon;
        final float tx, ty, sx, sy, alpha;
        final View label;
        final float labelVisibility;
        final float pivotX, pivotY;
        float size, px, py, ox, oy, dx, dy, cx, cy, hl;
        ValueAnimator hlAnim;

        ReachItem(View view, boolean icon, View label, float labelVis) {
            this.view = view;
            this.icon = icon;
            this.tx = view.getTranslationX();
            this.ty = view.getTranslationY();
            this.sx = view.getScaleX();
            this.sy = view.getScaleY();
            this.alpha = view.getAlpha();
            this.label = label;
            this.labelVisibility = labelVis;
            this.pivotX = view.getPivotX();
            this.pivotY = view.getPivotY();
        }
    }

    private static final class ClippedGroup {
        final ViewGroup group;
        final boolean clipChildren;
        final boolean clipToPadding;

        ClippedGroup(ViewGroup g) {
            this.group = g;
            this.clipChildren = g.getClipChildren();
            this.clipToPadding = g.getClipToPadding();
        }
    }

    private static int sMode = MODE_IDLE;
    private static MotionEvent sHeld = null;
    private static List<ReachItem> sItems = Collections.emptyList();
    private static final List<ClippedGroup> sClipped = new ArrayList<>();
    private static float sProgress = 0f;
    private static ValueAnimator sGatherAnim = null;
    private static ReachItem sPicked = null;
    private static boolean sFromLeft = false;
    private static float sPickRadius = 0f;
    private static boolean sReplaying = false;
    private static Runnable sPendingReplay = null;
    private static Handler sMainHandler = null;

    // Cached reflection for ThumbReach
    private static Class<?> sBubbleTextCls;
    private static Class<?> sFolderIconCls;
    private static Method sGetWorkspace;
    private static Method sGetHotseat;
    private static Method sGetCurrentPage;
    private static Method sGetPageAt;
    private static Method sIsPageInTransition;
    private static Method sGetShortcuts;
    private static Method sSetTextVis;
    private static Method sGetTextVis;
    private static Method sGetFolderName;
    private static Object sNormalState;
    private static Method sGetStateManager;
    private static Method sGetState;
    private static Method sGetTopOpenView;
    private static Method sGetDragController;
    private static Method sIsDragging;

    private static Handler mainHandler() {
        if (sMainHandler == null) sMainHandler = new Handler(Looper.getMainLooper());
        return sMainHandler;
    }

    private static void installThumbReach(ClassLoader cl) {
        try {
            Class<?> launcherCls = findClassSafe("com.android.launcher3.Launcher", cl);
            sBubbleTextCls = findClassSafe("com.android.launcher3.BubbleTextView", cl);
            sFolderIconCls = findClassSafe("com.android.launcher3.folder.BaseFolderIcon", cl);
            Class<?> pagedCls = findClassSafe("com.android.launcher3.PagedView", cl);
            Class<?> cellLayoutCls = findClassSafe("com.android.launcher3.CellLayout", cl);
            if (launcherCls == null || sBubbleTextCls == null || pagedCls == null || cellLayoutCls == null) return;

            sGetWorkspace = launcherCls.getMethod("getWorkspace");
            sGetHotseat = launcherCls.getMethod("getHotseat");
            sGetCurrentPage = pagedCls.getMethod("getCurrentPage");
            sGetPageAt = pagedCls.getMethod("getPageAt", int.class);
            try { sIsPageInTransition = pagedCls.getMethod("isPageInTransition"); } catch (Throwable ignored) {}
            sGetShortcuts = cellLayoutCls.getMethod("getShortcutsAndWidgets");
            try { sSetTextVis = sBubbleTextCls.getMethod("setContainerTextVisibility", boolean.class); } catch (Throwable ignored) {}
            try { sGetTextVis = sBubbleTextCls.getMethod("getTextContainerVisibility"); } catch (Throwable ignored) {}
            if (sFolderIconCls != null) {
                try { sGetFolderName = sFolderIconCls.getMethod("getFolderName"); } catch (Throwable ignored) {}
            }
            try {
                Class<?> stateCls = findClassSafe("com.android.launcher3.LauncherState", cl);
                if (stateCls != null) sNormalState = stateCls.getField("NORMAL").get(null);
                sGetStateManager = launcherCls.getMethod("getStateManager");
                sGetState = sGetStateManager.getReturnType().getMethod("getState");
            } catch (Throwable ignored) {}
            try {
                Class<?> floatingCls = findClassSafe("com.android.launcher3.AbstractFloatingView", cl);
                if (floatingCls != null) {
                    for (Method m : floatingCls.getMethods()) {
                        if ("getTopOpenView".equals(m.getName()) && m.getParameterTypes().length == 1) {
                            sGetTopOpenView = m;
                            break;
                        }
                    }
                }
            } catch (Throwable ignored) {}
            try {
                sGetDragController = launcherCls.getMethod("getDragController");
                sIsDragging = sGetDragController.getReturnType().getMethod("isDragging");
            } catch (Throwable ignored) {}

            Method dispatchTouch = launcherCls.getDeclaredMethod("dispatchTouchEvent", MotionEvent.class);
            XposedBridge.hookMethod(dispatchTouch, new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam param) {
                    if (sReplaying) return;
                    if (!sPrefThumbReach) {
                        if (sMode != MODE_IDLE || !sItems.isEmpty()) resetThumbReach();
                        return;
                    }
                    Activity activity = (Activity) param.thisObject;
                    MotionEvent ev = (MotionEvent) param.args[0];
                    if (activity == null || ev == null) return;
                    try {
                        Boolean handled = onThumbTouch(activity, ev);
                        if (handled != null) {
                            param.setResult(handled);
                        }
                    } catch (Throwable t) {
                        resetThumbReach();
                    }
                }
            });
            Log.i(TAG, "One-handed thumb reach hook installed");
        } catch (Throwable t) {
            Log.e(TAG, "installThumbReach failed: " + t.getMessage());
        }
    }

    private static boolean dispatchThrough(Activity activity, MotionEvent e) {
        sReplaying = true;
        try {
            return activity.dispatchTouchEvent(e);
        } finally {
            sReplaying = false;
        }
    }

    private static Boolean onThumbTouch(final Activity activity, MotionEvent ev) {
        float density = activity.getResources().getDisplayMetrics().density;
        int action = ev.getActionMasked();
        if (action == MotionEvent.ACTION_DOWN) {
            cancelPendingReplay();
            if (sMode == MODE_ACTIVE) return Boolean.TRUE;
            sMode = MODE_IDLE;
            int w = activity.getWindow().getDecorView().getWidth();
            int h = activity.getWindow().getDecorView().getHeight();
            if (ev.getRawY() > h - TR_BOTTOM_EXCLUDE_DP * density || ev.getRawY() < h * 0.2f) return null;
            float edge = TR_EDGE_DP * density;
            boolean left = ev.getRawX() <= edge;
            if (!left && ev.getRawX() < w - edge) return null;
            if (!canStartThumbReach(activity)) return null;
            sMode = MODE_PENDING;
            sFromLeft = left;
            sHeld = MotionEvent.obtain(ev);
            sPendingReplay = new Runnable() {
                @Override
                public void run() {
                    if (sMode == MODE_PENDING && !activity.isDestroyed()) {
                        replayHeld(activity);
                    }
                }
            };
            mainHandler().postDelayed(sPendingReplay, TR_HOLD_MS);
            return Boolean.TRUE;
        }

        if (sMode == MODE_IDLE) return null;
        if (sMode == MODE_PASS) {
            if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) sMode = MODE_IDLE;
            return null;
        }
        if (sMode == MODE_PENDING) {
            MotionEvent down = sHeld;
            if (down == null) {
                sMode = MODE_IDLE;
                return null;
            }
            float dx = ev.getRawX() - down.getRawX();
            float dy = ev.getRawY() - down.getRawY();
            if (action == MotionEvent.ACTION_MOVE && -dy > TR_TRIGGER_DP * density && -dy > Math.abs(dx) * 1.2f) {
                cancelPendingReplay();
                if (!canStartThumbReach(activity) || !gatherIcons(activity, ev.getRawY())) {
                    replayHeld(activity);
                    return dispatchThrough(activity, ev);
                }
                sMode = MODE_ACTIVE;
                activity.getWindow().getDecorView().performHapticFeedback(HapticFeedbackConstants.GESTURE_THRESHOLD_ACTIVATE);
                updatePick(ev);
                return Boolean.TRUE;
            }
            if (action == MotionEvent.ACTION_MOVE && Math.hypot(dx, dy) <= TR_TRIGGER_DP * density) {
                return Boolean.TRUE;
            }
            cancelPendingReplay();
            replayHeld(activity);
            if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) sMode = MODE_IDLE;
            return dispatchThrough(activity, ev);
        }

        // MODE_ACTIVE
        if (action == MotionEvent.ACTION_MOVE) {
            updatePick(ev);
        } else if (action == MotionEvent.ACTION_UP) {
            releaseThumbReach(true);
        } else if (action == MotionEvent.ACTION_CANCEL) {
            releaseThumbReach(false);
        }
        return Boolean.TRUE;
    }

    private static void cancelPendingReplay() {
        if (sPendingReplay != null) {
            mainHandler().removeCallbacks(sPendingReplay);
            sPendingReplay = null;
        }
    }

    private static void replayHeld(Activity activity) {
        MotionEvent down = sHeld;
        sHeld = null;
        sMode = MODE_PASS;
        if (down != null) {
            dispatchThrough(activity, down);
            down.recycle();
        }
    }

    private static boolean canStartThumbReach(Activity activity) {
        try {
            if (sGetStateManager != null && sGetState != null && sNormalState != null) {
                Object sm = sGetStateManager.invoke(activity);
                if (sm != null && sGetState.invoke(sm) != sNormalState) return false;
            }
            if (sGetTopOpenView != null && sGetTopOpenView.invoke(null, activity) != null) return false;
            if (sGetDragController != null && sIsDragging != null) {
                Object dc = sGetDragController.invoke(activity);
                if (dc != null && Boolean.TRUE.equals(sIsDragging.invoke(dc))) return false;
            }
            Object ws = sGetWorkspace.invoke(activity);
            if (ws == null) return false;
            if (sIsPageInTransition != null && Boolean.TRUE.equals(sIsPageInTransition.invoke(ws))) return false;
            return sGatherAnim == null || !sGatherAnim.isRunning();
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static boolean gatherIcons(Activity activity, float fingerY) {
        try {
            Object ws = sGetWorkspace.invoke(activity);
            int pageIdx = (Integer) sGetCurrentPage.invoke(ws);
            Object page = sGetPageAt.invoke(ws, pageIdx);
            Object hotseat = sGetHotseat.invoke(activity);
            List<ViewGroup> sections = new ArrayList<>();
            if (page != null) {
                Object sc = sGetShortcuts.invoke(page);
                if (sc instanceof ViewGroup) sections.add((ViewGroup) sc);
            }
            if (hotseat != null) {
                Object sc = sGetShortcuts.invoke(hotseat);
                if (sc instanceof ViewGroup) sections.add((ViewGroup) sc);
            }

            List<ReachItem> allItems = new ArrayList<>();
            List<ReachItem> iconItems = new ArrayList<>();
            int[] loc = new int[2];
            Rect bounds = new Rect();

            for (ViewGroup container : sections) {
                for (int i = 0; i < container.getChildCount(); i++) {
                    View v = container.getChildAt(i);
                    if (v.getVisibility() != View.VISIBLE) continue;
                    boolean isIcon = sBubbleTextCls.isInstance(v)
                            || (sFolderIconCls != null && sFolderIconCls.isInstance(v));
                    View label = null;
                    if (sBubbleTextCls.isInstance(v)) label = v;
                    else if (sFolderIconCls != null && sFolderIconCls.isInstance(v) && sGetFolderName != null) {
                        Object fn = sGetFolderName.invoke(v);
                        if (fn instanceof View) label = (View) fn;
                    }
                    float labelVis = 1f;
                    if (label != null && sGetTextVis != null && sBubbleTextCls.isInstance(label)) {
                        try { labelVis = (Float) sGetTextVis.invoke(label); } catch (Throwable ignored) {}
                    }
                    ReachItem item = new ReachItem(v, isIcon, label, labelVis);
                    allItems.add(item);
                    if (!isIcon) continue;

                    bounds.setEmpty();
                    try { v.getClass().getMethod("getIconBounds", Rect.class).invoke(v, bounds); } catch (Throwable ignored) {}
                    if (bounds.isEmpty()) bounds.set(0, 0, v.getWidth(), v.getHeight());
                    item.size = bounds.width();
                    item.px = bounds.exactCenterX();
                    item.py = bounds.exactCenterY();
                    v.getLocationOnScreen(loc);
                    item.ox = loc[0] - item.tx + item.px;
                    item.oy = loc[1] - item.ty + item.py;
                    iconItems.add(item);
                }
            }
            if (iconItems.isEmpty()) return false;

            float density = activity.getResources().getDisplayMetrics().density;
            List<Float> sizes = new ArrayList<>();
            for (ReachItem it : iconItems) sizes.add(it.size);
            Collections.sort(sizes);
            float medSize = sizes.get(sizes.size() / 2) * TR_ICON_SCALE;
            float target = medSize + TR_GAP_DP * density;
            sPickRadius = target * 0.6f;

            float pitchX = Float.MAX_VALUE;
            float pitchY = Float.MAX_VALUE;
            for (ReachItem a : iconItems) {
                for (ReachItem b : iconItems) {
                    if (Math.abs(a.oy - b.oy) < medSize * 0.5f && (b.ox - a.ox) > medSize * 0.5f) {
                        pitchX = Math.min(pitchX, b.ox - a.ox);
                    }
                    if (Math.abs(a.ox - b.ox) < medSize * 0.5f && (b.oy - a.oy) > medSize * 0.5f) {
                        pitchY = Math.min(pitchY, b.oy - a.oy);
                    }
                }
            }
            if (pitchX == Float.MAX_VALUE) pitchX = medSize * 1.4f;
            if (pitchY == Float.MAX_VALUE) pitchY = medSize * 1.4f;
            float fx = Math.min(1f, target / pitchX);
            float fy = Math.min(1f, target / pitchY);

            float ax = sFromLeft ? Float.MAX_VALUE : -Float.MAX_VALUE;
            float ay = -Float.MAX_VALUE;
            for (ReachItem it : iconItems) {
                if (sFromLeft) ax = Math.min(ax, it.ox);
                else ax = Math.max(ax, it.ox);
                ay = Math.max(ay, it.oy);
            }
            float minCy = Float.MAX_VALUE, maxCy = -Float.MAX_VALUE;
            for (ReachItem it : iconItems) {
                it.cx = ax + (it.ox - ax) * fx;
                it.cy = ay + (it.oy - ay) * fy;
                minCy = Math.min(minCy, it.cy);
                maxCy = Math.max(maxCy, it.cy);
            }

            float half = medSize * 0.5f;
            float top = minCy - half;
            float bottom = maxCy + half;
            View decor = activity.getWindow().getDecorView();
            int insetTop = 0;
            if (decor.getRootWindowInsets() != null) {
                insetTop = decor.getRootWindowInsets().getSystemWindowInsetTop();
            }
            float minTop = insetTop + TR_EDGE_MARGIN_DP * density;
            float shift = Math.min(0f, fingerY - (top + bottom) * 0.5f);
            shift = Math.max(minTop - top, shift);

            for (ReachItem it : iconItems) {
                it.cy += shift;
                it.dx = it.cx - it.ox;
                it.dy = it.cy - it.oy;
                it.view.setPivotX(it.px);
                it.view.setPivotY(it.py);
                if (it.label != null && sSetTextVis != null && sBubbleTextCls.isInstance(it.label)) {
                    try { sSetTextVis.invoke(it.label, false); } catch (Throwable ignored) {}
                }
            }

            sItems = allItems;
            sPicked = null;
            unclipContainers(sections);
            animateThumbProgress(1f, TR_GATHER_MS, null);
            return true;
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static void unclipContainers(List<ViewGroup> containers) {
        reclipContainers();
        Set<ViewGroup> seen = new HashSet<>();
        for (ViewGroup c : containers) {
            ViewGroup g = c;
            while (g != null && seen.add(g)) {
                sClipped.add(new ClippedGroup(g));
                g.setClipChildren(false);
                g.setClipToPadding(false);
                g = (g.getParent() instanceof ViewGroup) ? (ViewGroup) g.getParent() : null;
            }
        }
    }

    private static void reclipContainers() {
        for (ClippedGroup cg : sClipped) {
            cg.group.setClipChildren(cg.clipChildren);
            cg.group.setClipToPadding(cg.clipToPadding);
        }
        sClipped.clear();
    }

    private static void animateThumbProgress(float target, long duration, final Runnable onEnd) {
        if (sGatherAnim != null) sGatherAnim.cancel();
        final float from = sProgress;
        final float delta = target - from;
        ValueAnimator anim = ValueAnimator.ofFloat(0f, 1f).setDuration(duration);
        anim.setInterpolator(new Interpolator() {
            @Override public float getInterpolation(float t) { return easeOutExpo(t); }
        });
        anim.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
            @Override
            public void onAnimationUpdate(ValueAnimator a) {
                sProgress = from + delta * (Float) a.getAnimatedValue();
                for (ReachItem it : sItems) applyReachItem(it);
            }
        });
        if (onEnd != null) {
            anim.addListener(new AnimatorListenerAdapter() {
                private boolean cancelled = false;
                @Override public void onAnimationCancel(Animator animation) { cancelled = true; }
                @Override public void onAnimationEnd(Animator animation) { if (!cancelled) onEnd.run(); }
            });
        }
        sGatherAnim = anim;
        anim.start();
    }

    private static void applyReachItem(ReachItem item) {
        float p = sProgress;
        View v = item.view;
        if (!item.icon) {
            v.setAlpha(item.alpha * (1f - Math.max(0f, Math.min(1f, p))));
            return;
        }
        v.setTranslationX(item.tx + item.dx * p);
        v.setTranslationY(item.ty + item.dy * p);
        float base = 1f + (TR_ICON_SCALE - 1f) * p;
        float s = base * (1f + (TR_PICK_SCALE - 1f) * item.hl);
        v.setScaleX(item.sx * s);
        v.setScaleY(item.sy * s);
    }

    private static void updatePick(MotionEvent ev) {
        ReachItem hit = null;
        double bestDist = sPickRadius;
        for (ReachItem it : sItems) {
            if (!it.icon) continue;
            double d = Math.hypot(it.cx - ev.getRawX(), it.cy - ev.getRawY());
            if (d <= bestDist) {
                bestDist = d;
                hit = it;
            }
        }
        if (hit == sPicked) return;
        if (sPicked != null) highlightItem(sPicked, 0f);
        sPicked = hit;
        if (hit != null) {
            highlightItem(hit, 1f);
            hit.view.performHapticFeedback(HapticFeedbackConstants.SEGMENT_TICK);
        }
    }

    private static void highlightItem(final ReachItem item, float target) {
        if (item.hlAnim != null) item.hlAnim.cancel();
        final float from = item.hl;
        final float delta = target - from;
        ValueAnimator anim = ValueAnimator.ofFloat(0f, 1f).setDuration(180L);
        anim.setInterpolator(new Interpolator() {
            @Override public float getInterpolation(float t) { return easeOutExpo(t); }
        });
        anim.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
            @Override
            public void onAnimationUpdate(ValueAnimator a) {
                item.hl = from + delta * (Float) a.getAnimatedValue();
                applyReachItem(item);
            }
        });
        item.hlAnim = anim;
        anim.start();
    }

    private static void releaseThumbReach(boolean open) {
        sMode = MODE_IDLE;
        ReachItem target = open ? sPicked : null;
        sPicked = null;
        if (target != null) {
            if (target.hlAnim != null) target.hlAnim.cancel();
            target.hl = 0f;
            applyReachItem(target);
            target.view.performClick();
            mainHandler().postDelayed(new Runnable() {
                @Override public void run() { restoreThumbReach(); }
            }, 250L);
        } else {
            for (ReachItem it : sItems) {
                if (it.hlAnim != null) it.hlAnim.cancel();
                it.hl = 0f;
            }
            restoreThumbReach();
        }
    }

    private static void restoreThumbReach() {
        final List<ReachItem> list = sItems;
        if (list.isEmpty()) return;
        animateThumbProgress(0f, TR_RESTORE_MS, new Runnable() {
            @Override public void run() { finishThumbReach(list); }
        });
    }

    private static void finishThumbReach(List<ReachItem> list) {
        for (ReachItem item : list) {
            if (item.hlAnim != null) item.hlAnim.cancel();
            View v = item.view;
            v.setTranslationX(item.tx);
            v.setTranslationY(item.ty);
            v.setScaleX(item.sx);
            v.setScaleY(item.sy);
            v.setAlpha(item.alpha);
            v.setPivotX(item.pivotX);
            v.setPivotY(item.pivotY);
            if (item.label != null && sSetTextVis != null && sBubbleTextCls.isInstance(item.label)) {
                try { sSetTextVis.invoke(item.label, item.labelVisibility >= 0.5f); } catch (Throwable ignored) {}
            }
        }
        if (sItems == list) sItems = Collections.emptyList();
        sProgress = 0f;
        reclipContainers();
    }

    private static void resetThumbReach() {
        cancelPendingReplay();
        if (sHeld != null) {
            sHeld.recycle();
            sHeld = null;
        }
        sMode = MODE_IDLE;
        if (sGatherAnim != null) sGatherAnim.cancel();
        finishThumbReach(sItems);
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
