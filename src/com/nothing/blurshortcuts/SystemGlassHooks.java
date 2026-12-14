package com.nothing.blurshortcuts;

import android.app.Dialog;
import android.content.Context;
import android.content.res.Configuration;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.util.Log;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewParent;
import android.view.ViewTreeObserver;
import android.view.Window;
import android.view.WindowManager;
import android.widget.ImageView;

import java.lang.ref.WeakReference;
import java.lang.reflect.Method;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;

/**
 * Adds 120Hz animation-synchronized hardware frosted glass (BackgroundBlurDrawable + adaptive tint
 * + specular border) to additional SystemUI surfaces:
 *  1. System Toast pills (SystemUIToast + ToastUI)
 *  2. Screenshot & Clipboard overlay action shelf & chips (ScreenshotShelfView, ClipboardOverlayView)
 *  3. Android 17-style Power Menu frosted glass container card (GlobalActionsDialogLite)
 */
public final class SystemGlassHooks {

    private static final String TAG = "NothingLayerGlass";

    private static volatile boolean sPrefToastBlur = true;
    private static volatile boolean sPrefOverlayBlur = true;
    private static volatile boolean sPrefPowerMenuBlur = true;
    private static boolean sInstalled = false;

    private static Method sGetViewRootImpl;
    private static Method sCreateBackgroundBlurDrawable;
    private static Method sSetBlurRadius;
    private static Method sSetCornerRadius;
    private static Method sCurrentAppMethod;
    private static boolean sReflectInit = false;

    private SystemGlassHooks() {}

    public static void updatePrefs(boolean toastBlur, boolean overlayBlur, boolean powerMenuBlur) {
        sPrefToastBlur = toastBlur;
        sPrefOverlayBlur = overlayBlur;
        sPrefPowerMenuBlur = powerMenuBlur;
    }

    private static void ensureReflection(ClassLoader cl) {
        if (sReflectInit) return;
        sReflectInit = true;
        try {
            sGetViewRootImpl = View.class.getMethod("getViewRootImpl");
            sGetViewRootImpl.setAccessible(true);
        } catch (Throwable ignored) {}
        try {
            Class<?> vriCls = Class.forName("android.view.ViewRootImpl");
            sCreateBackgroundBlurDrawable = vriCls.getMethod("createBackgroundBlurDrawable");
            sCreateBackgroundBlurDrawable.setAccessible(true);
        } catch (Throwable ignored) {}
        try {
            Class<?> bbdCls = (cl != null)
                    ? cl.loadClass("com.android.internal.graphics.drawable.BackgroundBlurDrawable")
                    : Class.forName("com.android.internal.graphics.drawable.BackgroundBlurDrawable");
            sSetBlurRadius = bbdCls.getMethod("setBlurRadius", int.class);
            sSetBlurRadius.setAccessible(true);
            sSetCornerRadius = bbdCls.getMethod("setCornerRadius", float.class);
            sSetCornerRadius.setAccessible(true);
        } catch (Throwable ignored) {}
    }

    public static synchronized void initSystemUI(ClassLoader cl) {
        if (sInstalled || cl == null) return;
        sInstalled = true;
        ensureReflection(cl);

        hookToasts(cl);
        hookClipboardAndScreenshot(cl);
        hookPowerMenu(cl);
    }

    // =========================================================================
    // 1. Toast Notifications (SystemUIToast + ToastUI)
    // =========================================================================
    private static void hookToasts(ClassLoader cl) {
        try {
            Class<?> toastCls = cl.loadClass("com.android.systemui.toast.SystemUIToast");
            XposedBridge.hookAllMethods(toastCls, "inflateToastView", new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    if (!sPrefToastBlur) return;
                    Object res = param.getResult();
                    if (!(res instanceof View)) return;
                    View root = (View) res;
                    View target = findFirstWithBackground(root);
                    if (target != null) {
                        attachLiveGlass(target, true, 24f, KIND_TOAST);
                    }
                }
            });
            Log.i(TAG, "Hooked SystemUIToast for frosted glass");
        } catch (Throwable t) {
            Log.w(TAG, "SystemUIToast hook skipped: " + t.getMessage());
        }

        // Toast blur smoothly tracks effectiveAlpha (1.0 -> 0.0) in LiveGlassDrawable.onPreDraw/draw
        // so blur radius and tint fade out in 1:1 lockstep with the toast out-animation.
    }

    private static View findFirstWithBackground(View root) {
        if (root == null) return null;
        if (root.getBackground() != null) return root;
        if (root instanceof ViewGroup) {
            ViewGroup vg = (ViewGroup) root;
            for (int i = 0; i < vg.getChildCount(); i++) {
                View found = findFirstWithBackground(vg.getChildAt(i));
                if (found != null) return found;
            }
        }
        return root;
    }

    // =========================================================================
    // 2. Screenshot & Clipboard Overlay
    // =========================================================================
    private static void hookClipboardAndScreenshot(ClassLoader cl) {
        try {
            Class<?> clipCls = cl.loadClass("com.android.systemui.clipboardoverlay.ClipboardOverlayView");
            XC_MethodHook clipHook = new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    if (!sPrefOverlayBlur || !(param.thisObject instanceof View)) return;
                    View ov = (View) param.thisObject;
                    styleOverlayField(ov, "mActionContainerBackground", false, 24f);
                    styleOverlayField(ov, "mPreviewBorder", false, 20f);
                    styleOverlayField(ov, "mMinimizedPreview", true, 24f);
                }
            };
            XposedBridge.hookAllMethods(clipCls, "onFinishInflate", clipHook);
            XposedBridge.hookAllMethods(clipCls, "bindDefaultActionChips", clipHook);
            XposedBridge.hookAllMethods(clipCls, "constructShelfActionChip", new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    if (!sPrefOverlayBlur) return;
                    if (param.getResult() instanceof View) {
                        attachLiveGlass((View) param.getResult(), true, 20f, KIND_OVERLAY);
                    }
                }
            });
        } catch (Throwable ignored) {}

        try {
            Class<?> shotCls = cl.loadClass("com.android.systemui.screenshot.ui.ScreenshotShelfView");
            XC_MethodHook shotHook = new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    if (!sPrefOverlayBlur || !(param.thisObject instanceof View)) return;
                    View root = (View) param.thisObject;
                    Context ctx = root.getContext();
                    if (ctx == null) return;
                    styleById(root, ctx, "actions_container_background", false, 24f);
                    styleById(root, ctx, "screenshot_preview_border", false, 22f);
                    styleById(root, ctx, "screenshot_dismiss_image", true, 24f);
                    hookScreenshotActionsContainer(root, ctx);
                }
            };
            XposedBridge.hookAllMethods(shotCls, "onFinishInflate", shotHook);
            XposedBridge.hookAllMethods(shotCls, "onAttachedToWindow", shotHook);
        } catch (Throwable ignored) {}

        // Ensure ScreenshotWindow enables FLAG_BLUR_BEHIND + TRANSLUCENT on its WindowManager.LayoutParams before addView
        try {
            Class<?> swCls = cl.loadClass("com.android.systemui.screenshot.ScreenshotWindow");
            XC_MethodHook swParamsHook = new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam param) {
                    if (!sPrefOverlayBlur || param.thisObject == null) return;
                    applyScreenshotWindowBlurParams(param.thisObject);
                }
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    if (!sPrefOverlayBlur || param.thisObject == null) return;
                    applyScreenshotWindowBlurParams(param.thisObject);
                }
            };
            XposedBridge.hookAllConstructors(swCls, swParamsHook);
            XposedBridge.hookAllMethods(swCls, "attachWindow", swParamsHook);
            XposedBridge.hookAllMethods(swCls, "whenWindowAttached", swParamsHook);
            Log.i(TAG, "Hooked ScreenshotWindow params for FLAG_BLUR_BEHIND");
        } catch (Throwable ignored) {}

        try {
            Class<?> tidCls = cl.loadClass("com.android.systemui.screenshot.ui.TransitioningIconDrawable");
            XposedBridge.hookAllMethods(tidCls, "setIcon", new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam param) {
                    if (!sPrefOverlayBlur || param.args == null || param.args.length == 0) return;
                    if (!(param.args[0] instanceof Drawable)) return;
                    Drawable orig = (Drawable) param.args[0];
                    if (orig instanceof StrippedIconDrawable) return;
                    android.content.res.Resources res = getAppResources();
                    if (res == null) return;
                    Drawable clean = stripBakedCircleDrawable(orig, res);
                    if (clean != null) {
                        param.args[0] = clean;
                    }
                }
            });
            Log.i(TAG, "Hooked TransitioningIconDrawable.setIcon for zero-flash baked circle stripping");
        } catch (Throwable ignored) {}

        try {
            Class<?> binderCls = cl.loadClass("com.android.systemui.screenshot.ui.binder.ActionButtonViewBinder");
            XC_MethodHook chipHook = new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    if (!sPrefOverlayBlur || param.args == null || param.args.length == 0) return;
                    if (param.args[0] instanceof View) {
                        styleScreenshotActionChip((View) param.args[0]);
                    }
                }
            };
            XposedBridge.hookAllMethods(binderCls, "bind", chipHook);
            XposedBridge.hookAllMethods(binderCls, "bindSmartAction", chipHook);
        } catch (Throwable ignored) {}
    }

    private static void hookScreenshotActionsContainer(View root, Context ctx) {
        try {
            int id = ctx.getResources().getIdentifier("screenshot_actions", "id", ctx.getPackageName());
            if (id <= 0) id = ctx.getResources().getIdentifier("screenshot_actions", "id", "com.android.systemui");
            if (id <= 0) return;
            View v = root.findViewById(id);
            if (!(v instanceof ViewGroup)) return;
            ViewGroup actions = (ViewGroup) v;
            for (int i = 0; i < actions.getChildCount(); i++) {
                styleScreenshotActionChip(actions.getChildAt(i));
            }
            actions.setOnHierarchyChangeListener(new ViewGroup.OnHierarchyChangeListener() {
                @Override
                public void onChildViewAdded(View parent, final View child) {
                    if (!sPrefOverlayBlur || child == null) return;
                    styleScreenshotActionChip(child);
                    child.post(new Runnable() {
                        @Override
                        public void run() {
                            if (sPrefOverlayBlur) styleScreenshotActionChip(child);
                        }
                    });
                }

                @Override
                public void onChildViewRemoved(View parent, View child) {}
            });
        } catch (Throwable ignored) {}
    }

    private static void styleScreenshotActionChip(View chip) {
        if (chip == null) return;
        Context ctx = chip.getContext();
        View iconView = null;
        if (ctx != null) {
            try {
                int iconId = ctx.getResources().getIdentifier("overlay_action_chip_icon", "id", ctx.getPackageName());
                if (iconId <= 0) iconId = ctx.getResources().getIdentifier("overlay_action_chip_icon", "id", "com.android.systemui");
                if (iconId > 0) iconView = chip.findViewById(iconId);
            } catch (Throwable ignored) {}
        }
        // In Nothing OS (nt_shelf_action_chip_portrait), the circular background is baked into overlay_action_chip_icon's VectorDrawable.
        // The outer screenshot_preview_border card already renders the live SurfaceFlinger frosted glass blur behind all buttons,
        // so inner action circles use a clean translucent glass pill (avoiding double-stacked BackgroundBlurDrawable inside saveLayerAlpha).
        if (iconView != null) {
            if (chip.getBackground() instanceof LiveGlassDrawable) {
                chip.setBackground(null);
            }
            if (iconView instanceof ImageView) {
                stripBakedCircleFromIcon((ImageView) iconView);
            }
            try { iconView.setBackgroundTintList(null); } catch (Throwable ignored) {}
            applyGlassButtonCircle(iconView);
            return;
        }
        // SmartAction chips (e.g. top Eye button) also sit inside the blurred screenshot card
        if (chip instanceof ViewGroup) {
            stripBakedCirclesInTree((ViewGroup) chip);
        } else if (chip instanceof ImageView) {
            stripBakedCircleFromIcon((ImageView) chip);
        }
        View target = findFirstWithBackground(chip);
        if (target == null) target = chip;
        try { target.setBackgroundTintList(null); } catch (Throwable ignored) {}
        applyGlassButtonCircle(target);
    }

    private static void stripBakedCirclesInTree(ViewGroup group) {
        if (group == null) return;
        for (int i = 0; i < group.getChildCount(); i++) {
            View c = group.getChildAt(i);
            if (c instanceof ImageView) {
                stripBakedCircleFromIcon((ImageView) c);
            } else if (c instanceof ViewGroup) {
                stripBakedCirclesInTree((ViewGroup) c);
            }
        }
    }

    private static void applyGlassButtonCircle(View v) {
        if (v == null) return;
        Context ctx = v.getContext();
        if (ctx == null) return;
        GlassStyleConfig.disableForceDark(v);
        float d = ctx.getResources().getDisplayMetrics().density;
        boolean isDark = (ctx.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK)
                == Configuration.UI_MODE_NIGHT_YES;
        GradientDrawable circle = new GradientDrawable();
        circle.setShape(GradientDrawable.OVAL);
        circle.setColor(isDark ? 0x18FFFFFF : 0x0C000000);
        circle.setStroke(Math.max(1, Math.round(1.0f * d)), isDark ? 0x2EFFFFFF : 0x22000000);
        v.setBackground(circle);
    }

    private static final int TAG_KEY_STRIPPED_ICON = 0x7e0b9231;

    private static final class StrippedIconDrawable extends BitmapDrawable {
        StrippedIconDrawable(android.content.res.Resources res, Bitmap bitmap) {
            super(res, bitmap);
        }

        @Override
        public void setTintList(android.content.res.ColorStateList tint) {
            // Preserve our adaptive high-contrast glyph color; do not let TransitioningIconDrawable overwrite it
        }
    }

    private static android.content.res.Resources getAppResources() {
        try {
            if (sCurrentAppMethod == null) {
                Class<?> at = Class.forName("android.app.ActivityThread");
                sCurrentAppMethod = at.getMethod("currentApplication");
            }
            Object app = sCurrentAppMethod.invoke(null);
            if (app instanceof Context) {
                return ((Context) app).getResources();
            }
        } catch (Throwable ignored) {}
        return null;
    }

    /**
     * Nothing OS bakes a solid 48dp circle as the first path of nt_ic_screenshot_*.xml VectorDrawables.
     * Strips that solid circle out while preserving the crisp anti-aliased center glyph so our
     * live frosted glass background shines through.
     */
    private static Drawable stripBakedCircleDrawable(Drawable d, android.content.res.Resources res) {
        if (d == null || res == null) return null;
        if (d instanceof StrippedIconDrawable) return null;
        try {
            int size = 96;
            Bitmap bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
            Canvas c = new Canvas(bmp);
            Rect prevBounds = d.copyBounds();
            d.setBounds(0, 0, size, size);
            d.draw(c);
            d.setBounds(prevBounds);

            // Sample top-inner edge of the 48dp circle (outside the 12..36 center glyph clip-path)
            int sample = bmp.getPixel(size / 2, size / 10);
            if (Color.alpha(sample) < 200) {
                bmp.recycle();
                return null;
            }

            int bgR = Color.red(sample);
            int bgG = Color.green(sample);
            int bgB = Color.blue(sample);
            boolean isDark = (res.getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK)
                    == Configuration.UI_MODE_NIGHT_YES;
            int glyphRgb = isDark ? 0x00F5F5F7 : 0x001C1C1E;

            int[] pixels = new int[size * size];
            bmp.getPixels(pixels, 0, size, 0, 0, size, size);
            boolean anyGlyph = false;
            for (int i = 0; i < pixels.length; i++) {
                int px = pixels[i];
                int pa = Color.alpha(px);
                if (pa < 16) {
                    pixels[i] = 0;
                    continue;
                }
                int dist = Math.abs(Color.red(px) - bgR)
                        + Math.abs(Color.green(px) - bgG)
                        + Math.abs(Color.blue(px) - bgB);
                if (dist <= 28) {
                    pixels[i] = 0;
                } else {
                    int a = Math.min(255, ((dist - 28) * 255) / 140);
                    a = (a * pa) / 255;
                    if (a > 24) anyGlyph = true;
                    pixels[i] = (a << 24) | glyphRgb;
                }
            }
            if (!anyGlyph) {
                bmp.recycle();
                return null;
            }
            bmp.setPixels(pixels, 0, size, 0, 0, size, size);
            return new StrippedIconDrawable(res, bmp);
        } catch (Throwable ignored) {}
        return null;
    }

    private static void stripBakedCircleFromIcon(ImageView iv) {
        if (iv == null) return;
        Drawable d = iv.getDrawable();
        if (d == null || d instanceof StrippedIconDrawable) return;
        if (d == iv.getTag(TAG_KEY_STRIPPED_ICON)) return;
        Context ctx = iv.getContext();
        if (ctx == null) return;
        android.content.res.Resources res = ctx.getResources();
        // Safety net: if wrapped in TransitioningIconDrawable, strip its inner drawable & enteringDrawable directly
        if ("com.android.systemui.screenshot.ui.TransitioningIconDrawable".equals(d.getClass().getName())) {
            try {
                Object cur = XposedHelpers.getObjectField(d, "drawable");
                if (cur instanceof Drawable && !(cur instanceof StrippedIconDrawable)) {
                    Drawable cleanCur = stripBakedCircleDrawable((Drawable) cur, res);
                    if (cleanCur != null) XposedHelpers.setObjectField(d, "drawable", cleanCur);
                }
                Object ent = XposedHelpers.getObjectField(d, "enteringDrawable");
                if (ent instanceof Drawable && !(ent instanceof StrippedIconDrawable)) {
                    Drawable cleanEnt = stripBakedCircleDrawable((Drawable) ent, res);
                    if (cleanEnt != null) XposedHelpers.setObjectField(d, "enteringDrawable", cleanEnt);
                }
            } catch (Throwable ignored) {}
            return;
        }
        Drawable clean = stripBakedCircleDrawable(d, res);
        if (clean != null) {
            iv.setTag(TAG_KEY_STRIPPED_ICON, clean);
            try { iv.setImageTintList(null); } catch (Throwable ignored) {}
            iv.setImageDrawable(clean);
        } else {
            // Remember this drawable was already inspected so we never re-allocate a bitmap on future frames
            iv.setTag(TAG_KEY_STRIPPED_ICON, d);
        }
    }

    private static void applyScreenshotWindowBlurParams(Object sw) {
        if (sw == null) return;
        try {
            for (java.lang.reflect.Field f : sw.getClass().getDeclaredFields()) {
                f.setAccessible(true);
                if (WindowManager.LayoutParams.class.isAssignableFrom(f.getType())) {
                    Object lpObj = f.get(sw);
                    if (lpObj instanceof WindowManager.LayoutParams) {
                        WindowManager.LayoutParams lp = (WindowManager.LayoutParams) lpObj;
                        lp.flags |= WindowManager.LayoutParams.FLAG_BLUR_BEHIND;
                        lp.format = PixelFormat.TRANSLUCENT;
                        if (Build.VERSION.SDK_INT >= 31) {
                            lp.setBlurBehindRadius(0);
                        }
                    }
                } else if (Window.class.isAssignableFrom(f.getType())) {
                    Object wObj = f.get(sw);
                    if (wObj instanceof Window) {
                        Window win = (Window) wObj;
                        win.setFormat(PixelFormat.TRANSLUCENT);
                        win.addFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND);
                        if (Build.VERSION.SDK_INT >= 31) {
                            win.setBackgroundBlurRadius(0);
                        }
                    }
                }
            }
        } catch (Throwable ignored) {}
    }

    private static void styleOverlayField(View owner, String fieldName, boolean pill, float cornerDp) {
        try {
            Object obj = XposedHelpers.getObjectField(owner, fieldName);
            if (obj instanceof View) {
                attachLiveGlass((View) obj, pill, cornerDp, KIND_OVERLAY);
            }
        } catch (Throwable ignored) {}
    }

    private static void styleById(View root, Context ctx, String idName, boolean pill, float cornerDp) {
        try {
            int id = ctx.getResources().getIdentifier(idName, "id", ctx.getPackageName());
            if (id <= 0) id = ctx.getResources().getIdentifier(idName, "id", "com.android.systemui");
            if (id > 0) {
                View v = root.findViewById(id);
                if (v != null) {
                    try { v.setBackgroundTintList(null); } catch (Throwable ignored) {}
                    attachLiveGlass(v, pill, cornerDp, KIND_OVERLAY);
                }
            }
        } catch (Throwable ignored) {}
    }

    // =========================================================================
    // 3. Android 17-Style Power Menu (Single Frosted Glass Container Card + Circular Buttons)
    // =========================================================================
    private static void hookPowerMenu(ClassLoader cl) {
        // 3a. ActionsDialogLiteDelegate (Android 17 / Nothing OS 5.0): clear opaque ScrimDrawable & enable live blur
        XC_MethodHook dialogWindowHook = new XC_MethodHook() {
            @Override
            protected void afterHookedMethod(MethodHookParam param) {
                if (!sPrefPowerMenuBlur) return;
                // Clear ActionsDialogLiteDelegate's opaque ScrimDrawable so screen behind window is visible for blur
                try {
                    Object scrimBg = XposedHelpers.getObjectField(param.thisObject, "mBackgroundDrawable");
                    if (scrimBg instanceof Drawable) {
                        ((Drawable) scrimBg).setAlpha(0);
                    }
                } catch (Throwable ignored) {}

                Dialog dlg = null;
                if (param.thisObject instanceof Dialog) {
                    dlg = (Dialog) param.thisObject;
                } else if (param.args != null && param.args.length > 0 && param.args[0] instanceof Dialog) {
                    dlg = (Dialog) param.args[0];
                } else {
                    try {
                        Object curDlg = XposedHelpers.getObjectField(param.thisObject, "mCurrentDialog");
                        if (curDlg instanceof Dialog) dlg = (Dialog) curDlg;
                    } catch (Throwable ignored) {}
                }
                if (dlg != null) {
                    Window win = dlg.getWindow();
                    if (win != null) {
                        try {
                            win.setFormat(PixelFormat.TRANSLUCENT);
                            win.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
                            View decor = win.getDecorView();
                            if (decor != null) {
                                decor.setBackground(null);
                            }
                            win.addFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND
                                    | WindowManager.LayoutParams.FLAG_DIM_BEHIND);
                            if (Build.VERSION.SDK_INT >= 31) {
                                win.setBackgroundBlurRadius(0);
                            }
                            WindowManager.LayoutParams lp = win.getAttributes();
                            if (lp != null) {
                                lp.dimAmount = 0.28f;
                                win.setAttributes(lp);
                            }
                        } catch (Throwable ignored) {}
                    }
                }
                try {
                    Object layoutObj = XposedHelpers.getObjectField(param.thisObject, "mGlobalActionsLayout");
                    if (layoutObj instanceof View) {
                        stylePowerMenuCard((View) layoutObj);
                    }
                } catch (Throwable ignored) {}
            }
        };

        try {
            Class<?> delegateCls = cl.loadClass("com.android.systemui.globalactions.GlobalActionsDialogLite$ActionsDialogLiteDelegate");
            XposedBridge.hookAllMethods(delegateCls, "onCreate", dialogWindowHook);
            XposedBridge.hookAllMethods(delegateCls, "onStart", dialogWindowHook);
            XposedBridge.hookAllMethods(delegateCls, "initializeLayout", dialogWindowHook);
            XposedBridge.hookAllMethods(delegateCls, "startAnimation", dialogWindowHook);
            Log.i(TAG, "Hooked GlobalActionsDialogLite$ActionsDialogLiteDelegate for A17 frosted glass");
        } catch (Throwable t) {
            Log.w(TAG, "ActionsDialogLiteDelegate hook skipped: " + t.getMessage());
        }

        // Fallback for older Android builds using ActionsDialogLite directly
        try {
            Class<?> dlgCls = cl.loadClass("com.android.systemui.globalactions.GlobalActionsDialogLite$ActionsDialogLite");
            XposedBridge.hookAllMethods(dlgCls, "show", dialogWindowHook);
            XposedBridge.hookAllMethods(dlgCls, "onStart", dialogWindowHook);
        } catch (Throwable ignored) {}

        // 3b. GlobalActionsLayoutLite: ensure card styling survives layout passes
        try {
            Class<?> layoutCls = cl.loadClass("com.android.systemui.globalactions.GlobalActionsLayoutLite");
            XposedBridge.hookAllMethods(layoutCls, "onAttachedToWindow", new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    if (!sPrefPowerMenuBlur || !(param.thisObject instanceof View)) return;
                    stylePowerMenuCard((View) param.thisObject);
                }
            });
        } catch (Throwable ignored) {}

        // 3c. MyAdapter.getView: keep action buttons clean & circular inside the glass card
        //     (preserving red Emergency button, darkening Power Off / Restart circles softly)
        try {
            Class<?> adapterCls = cl.loadClass("com.android.systemui.globalactions.GlobalActionsDialogLite$MyAdapter");
            XposedBridge.hookAllMethods(adapterCls, "getView", new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    if (!sPrefPowerMenuBlur || !(param.getResult() instanceof View)) return;
                    View item = (View) param.getResult();
                    stylePowerMenuButton(item);
                }
            });
        } catch (Throwable ignored) {}
    }

    private static void stylePowerMenuCard(View layoutView) {
        if (layoutView == null) return;
        Context ctx = layoutView.getContext();
        if (ctx == null) return;
        float d = ctx.getResources().getDisplayMetrics().density;

        // Find the compact inner list/grid container if mGlobalActionsLayout is full-screen
        View cardTarget = layoutView;
        if (layoutView instanceof ViewGroup) {
            View listView = layoutView.findViewById(android.R.id.list);
            if (listView != null) {
                cardTarget = listView;
            }
        }

        int padH = Math.round(18f * d);
        int padV = Math.round(20f * d);
        if (cardTarget.getPaddingLeft() < padH) {
            cardTarget.setPadding(padH, padV, padH, padV);
        }
        attachLiveGlass(cardTarget, false, 32f, KIND_POWER_MENU);
    }

    private static void stylePowerMenuButton(View itemView) {
        if (itemView == null) return;
        Context ctx = itemView.getContext();
        if (ctx == null) return;
        GlassStyleConfig.disableForceDark(itemView);
        boolean isDark = (ctx.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK)
                == Configuration.UI_MODE_NIGHT_YES;

        // Remove any opaque outer rectangular box on the item root so it floats cleanly inside the glass card
        if (itemView.getBackground() != null && !(itemView.getBackground() instanceof LiveGlassDrawable)) {
            itemView.setBackground(null);
        }

        // Style the icon circle softly unless it is already an Emergency red circle
        View iconView = itemView.findViewById(android.R.id.icon);
        if (iconView != null) {
            Drawable bg = iconView.getBackground();
            if (bg instanceof GradientDrawable) {
                // Keep Emergency red tint untouched; soften neutral action circles to A17 translucent style
                boolean looksEmergency = false;
                try {
                    CharSequence desc = itemView.getContentDescription();
                    if (desc != null) {
                        String s = desc.toString().toLowerCase(java.util.Locale.ROOT);
                        if (s.contains("emerg") || s.contains("sos") || s.contains("экстр")) {
                            looksEmergency = true;
                        }
                    }
                } catch (Throwable ignored) {}
                if (!looksEmergency) {
                    GradientDrawable circle = new GradientDrawable();
                    circle.setShape(GradientDrawable.OVAL);
                    circle.setColor(isDark ? 0x66000000 : 0x22000000);
                    iconView.setBackground(circle);
                }
            }
        }
    }

    // =========================================================================
    // Shared 120Hz Animation-Synchronized LiveGlassDrawable
    // =========================================================================
    private static final int KIND_TOAST = 1;
    private static final int KIND_OVERLAY = 2;
    private static final int KIND_POWER_MENU = 3;

    private static float computeEffectiveAlpha(View view) {
        float a = 1.0f;
        View cur = view;
        int guard = 0;
        while (cur != null && guard++ < 16) {
            if (cur.getVisibility() != View.VISIBLE) return 0f;
            a *= cur.getAlpha();
            if (a < 0.01f) return 0f;
            ViewParent p = cur.getParent();
            cur = (p instanceof View) ? (View) p : null;
        }
        return Math.max(0f, Math.min(1f, a));
    }

    private static float computeMinScale(View view) {
        float s = 1.0f;
        View cur = view;
        int guard = 0;
        while (cur != null && guard++ < 12) {
            s = Math.min(s, Math.min(cur.getScaleX(), cur.getScaleY()));
            ViewParent p = cur.getParent();
            cur = (p instanceof View) ? (View) p : null;
        }
        return s;
    }

    private static LiveGlassDrawable attachLiveGlass(final View view, boolean pill, float cornerDp, int kind) {
        if (view == null) return null;
        if (view.getBackground() instanceof LiveGlassDrawable) {
            return (LiveGlassDrawable) view.getBackground();
        }
        GlassStyleConfig.disableForceDark(view);
        Drawable stock = view.getBackground();
        final LiveGlassDrawable lgd = new LiveGlassDrawable(view, stock, pill, cornerDp, kind);
        view.setBackground(lgd);
        view.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener() {
            @Override
            public void onViewAttachedToWindow(View v) {
                lgd.onAttached(v);
            }

            @Override
            public void onViewDetachedFromWindow(View v) {
                lgd.onDetached(v);
            }
        });
        if (view.isAttachedToWindow()) {
            lgd.onAttached(view);
        }
        return lgd;
    }

    private static final class LiveGlassDrawable extends GradientDrawable {
        private final WeakReference<View> mHostRef;
        private final Drawable mStockBg;
        private final boolean mPill;
        private final float mCornerDp;
        private final int mKind;
        private Drawable mBlurDrawable;
        private int mLastBlurR = -1;
        private float mLastCornerR = -1f;
        private final RectF mRectF = new RectF();
        private final Path mPath = new Path();
        private final Paint mTintPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint mBorderPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

        private float mEmaVx = 0f;
        private float mEmaVy = 0f;
        private int mLastScreenX = Integer.MIN_VALUE;
        private int mLastScreenY = Integer.MIN_VALUE;
        private float mLastTrackedAlpha = -1f;
        private float mLastMinScale = 1f;
        private int mLastW = -1;
        private int mLastH = -1;
        private boolean mBlurHidden = true;
        private final int[] mLoc = new int[2];
        private ViewTreeObserver.OnPreDrawListener mPreDrawListener;

        LiveGlassDrawable(View host, Drawable stockBg, boolean pill, float cornerDp, int kind) {
            mHostRef = new WeakReference<>(host);
            mStockBg = stockBg;
            mPill = pill;
            mCornerDp = cornerDp;
            mKind = kind;
            mTintPaint.setStyle(Paint.Style.FILL);
            mBorderPaint.setStyle(Paint.Style.STROKE);
        }

        private boolean isEnabled() {
            if (mKind == KIND_TOAST) return sPrefToastBlur;
            if (mKind == KIND_OVERLAY) return sPrefOverlayBlur;
            return sPrefPowerMenuBlur;
        }

        void onAttached(View host) {
            ensureBlurDrawable(host);
            if (mPreDrawListener == null && host != null) {
                mPreDrawListener = new ViewTreeObserver.OnPreDrawListener() {
                    @Override
                    public boolean onPreDraw() {
                        View h = mHostRef.get();
                        if (h == null || !h.isAttachedToWindow() || !h.isShown() || !isEnabled()) {
                            hideBlur();
                            return true;
                        }
                        if (mKind == KIND_OVERLAY && h instanceof ImageView) {
                            stripBakedCircleFromIcon((ImageView) h);
                        }
                        float effA = computeEffectiveAlpha(h);
                        float minScale = computeMinScale(h);
                        if (effA < 0.02f) {
                            if (!mBlurHidden) {
                                hideBlur();
                                h.invalidate();
                            }
                            return true;
                        }

                        h.getLocationOnScreen(mLoc);
                        int sx = mLoc[0];
                        int sy = mLoc[1];
                        int w = h.getWidth();
                        int hPx = h.getHeight();

                        boolean moved = false;
                        if (mKind == KIND_OVERLAY) {
                            moved = (mLastScreenX != Integer.MIN_VALUE && (sx != mLastScreenX || sy != mLastScreenY));
                            if (moved) {
                                float rawVx = (float) (sx - mLastScreenX);
                                float rawVy = (float) (sy - mLastScreenY);
                                mEmaVx = 0.65f * rawVx + 0.35f * mEmaVx;
                                mEmaVy = 0.65f * rawVy + 0.35f * mEmaVy;
                            } else if (Math.abs(mEmaVx) > 0.1f || Math.abs(mEmaVy) > 0.1f) {
                                mEmaVx = 0f;
                                mEmaVy = 0f;
                                moved = true;
                            }
                        }

                        boolean changed = mBlurHidden
                                || moved
                                || Math.abs(effA - mLastTrackedAlpha) > 0.008f
                                || Math.abs(minScale - mLastMinScale) > 0.005f
                                || w != mLastW || hPx != mLastH;

                        if (changed) {
                            mBlurHidden = false;
                            mLastScreenX = sx;
                            mLastScreenY = sy;
                            mLastTrackedAlpha = effA;
                            mLastMinScale = minScale;
                            mLastW = w;
                            mLastH = hPx;
                            h.invalidate();
                        }
                        return true;
                    }
                };
                try {
                    ViewTreeObserver vto = host.getViewTreeObserver();
                    if (vto != null && vto.isAlive()) {
                        vto.addOnPreDrawListener(mPreDrawListener);
                    }
                } catch (Throwable ignored) {}
            }
            if (host != null) host.invalidate();
        }

        void onDetached(View host) {
            hideBlur(true);
            mBlurDrawable = null;
            mLastBlurR = -1;
            mLastCornerR = -1f;
            if (mPreDrawListener != null && host != null) {
                try {
                    ViewTreeObserver vto = host.getViewTreeObserver();
                    if (vto != null && vto.isAlive()) {
                        vto.removeOnPreDrawListener(mPreDrawListener);
                    }
                } catch (Throwable ignored) {}
                mPreDrawListener = null;
            }
        }

        void ensureBlurDrawable(View host) {
            if (mBlurDrawable != null || host == null) return;
            if (sGetViewRootImpl == null || sCreateBackgroundBlurDrawable == null) return;
            try {
                Object vri = sGetViewRootImpl.invoke(host);
                if (vri == null && host.getRootView() != null) {
                    vri = sGetViewRootImpl.invoke(host.getRootView());
                }
                if (vri != null) {
                    Object created = sCreateBackgroundBlurDrawable.invoke(vri);
                    if (created instanceof Drawable) {
                        mBlurDrawable = (Drawable) created;
                        mLastBlurR = -1;
                        mLastCornerR = -1f;
                        // Pre-warm overlay blur layer with alpha=0 so Frame 0 has zero 1-frame SurfaceFlinger pop-in
                        if (mKind == KIND_OVERLAY) {
                            Context ctx = host.getContext();
                            if (ctx != null) {
                                float d = ctx.getResources().getDisplayMetrics().density;
                                int blurPx = Math.round(GlassStyleConfig.sOverlayBlurDp * d);
                                if (blurPx > 0 && sSetBlurRadius != null) {
                                    try { sSetBlurRadius.invoke(mBlurDrawable, blurPx); mLastBlurR = blurPx; } catch (Throwable ignored) {}
                                }
                                float cPx = mCornerDp * d;
                                if (sSetCornerRadius != null) {
                                    try { sSetCornerRadius.invoke(mBlurDrawable, cPx); mLastCornerR = cPx; } catch (Throwable ignored) {}
                                }
                                mBlurDrawable.setAlpha(0);
                                mBlurDrawable.setVisible(true, false);
                            }
                        }
                    }
                }
            } catch (Throwable ignored) {}
        }

        void hideBlur() {
            hideBlur(false);
        }

        void hideBlur(boolean detach) {
            mBlurHidden = true;
            mEmaVx = 0f;
            mEmaVy = 0f;
            mLastScreenX = Integer.MIN_VALUE;
            mLastScreenY = Integer.MIN_VALUE;
            mLastTrackedAlpha = -1f;
            if (mBlurDrawable != null) {
                mBlurDrawable.setAlpha(0);
                if (detach || mKind != KIND_OVERLAY) {
                    mBlurDrawable.setVisible(false, false);
                }
            }
        }

        @Override
        public Drawable mutate() {
            return this;
        }

        @Override
        public void draw(Canvas canvas) {
            View host = mHostRef.get();
            if (host == null) return;
            Rect b = getBounds();
            int w = b.width();
            int h = b.height();
            int alpha255 = getAlpha();
            float effA = computeEffectiveAlpha(host);
            int blurAlpha255 = Math.max(0, Math.min(255, Math.round(alpha255 * effA)));
            if (w <= 0 || h <= 0 || blurAlpha255 <= 6 || !host.isShown()) {
                hideBlur();
                return;
            }

            if (!isEnabled()) {
                hideBlur();
                if (mStockBg != null) {
                    mStockBg.setBounds(b);
                    mStockBg.setAlpha(alpha255);
                    mStockBg.draw(canvas);
                }
                return;
            }
            if (mKind == KIND_OVERLAY && host instanceof ImageView) {
                stripBakedCircleFromIcon((ImageView) host);
            }

            Context ctx = host.getContext();
            if (ctx == null) return;
            float density = ctx.getResources().getDisplayMetrics().density;
            boolean isDark = (ctx.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK)
                    == Configuration.UI_MODE_NIGHT_YES;
            float cornerPx = mPill ? (Math.min(w, h) / 2.0f)
                    : Math.min(mCornerDp * density, Math.min(w, h) / 2.0f);

            mRectF.set(b.left, b.top, b.right, b.bottom);
            mPath.reset();
            mPath.addRoundRect(mRectF, cornerPx, cornerPx, Path.Direction.CW);

            canvas.save();
            canvas.clipPath(mPath);

            // 1. Live GPU window background blur (scales blur radius smoothly with effA on Toast & Overlay fade)
            if (effA >= 0.02f) {
                if (mBlurDrawable == null && host.isAttachedToWindow()) {
                    ensureBlurDrawable(host);
                }
                int blurDp = (mKind == KIND_POWER_MENU) ? GlassStyleConfig.sPowerBlurDp
                        : ((mKind == KIND_OVERLAY) ? GlassStyleConfig.sOverlayBlurDp : GlassStyleConfig.sToastBlurDp);
                float radiusScale = (mKind == KIND_TOAST) ? effA : 1.0f;
                int blurPx = Math.round(blurDp * density * radiusScale);
                if (mBlurDrawable != null && blurPx > 0) {
                    if (blurPx != mLastBlurR && sSetBlurRadius != null) {
                        try {
                            sSetBlurRadius.invoke(mBlurDrawable, blurPx);
                            mLastBlurR = blurPx;
                        } catch (Throwable ignored) {}
                    }
                    if (Math.abs(cornerPx - mLastCornerR) > 0.25f && sSetCornerRadius != null) {
                        try {
                            sSetCornerRadius.invoke(mBlurDrawable, cornerPx);
                            mLastCornerR = cornerPx;
                        } catch (Throwable ignored) {}
                    }
                    int leadX = (mKind == KIND_OVERLAY) ? Math.max(-140, Math.min(140, Math.round(mEmaVx * 1.15f))) : 0;
                    int leadY = (mKind == KIND_OVERLAY) ? Math.max(-140, Math.min(140, Math.round(mEmaVy * 1.15f))) : 0;
                    mBlurDrawable.setBounds(b.left + leadX, b.top + leadY, b.right + leadX, b.bottom + leadY);
                    mBlurDrawable.setAlpha(blurAlpha255);
                    mBlurDrawable.setVisible(true, false);
                    mBlurDrawable.draw(canvas);
                } else {
                    hideBlur();
                }
            } else {
                hideBlur();
            }

            // 2. Adaptive frosted glass tint
            int baseColor = isDark ? 0xA81E1E22 : 0xB8F5F5F7;
            int opPct = (mKind == KIND_POWER_MENU) ? GlassStyleConfig.sPowerOpacity
                    : ((mKind == KIND_OVERLAY) ? GlassStyleConfig.sOverlayOpacity : GlassStyleConfig.sToastOpacity);
            int tinted = GlassStyleConfig.adjustTintColor(ctx, baseColor, isDark, opPct);
            int finalA = Math.round(Color.alpha(tinted) * (alpha255 / 255f));
            if (finalA > 0) {
                mTintPaint.setColor((tinted & 0x00FFFFFF) | (finalA << 24));
                canvas.drawPath(mPath, mTintPaint);
            }

            // 3. Crisp specular glass border
            int strokeColor = isDark ? 0x2EFFFFFF : 0x20000000;
            mBorderPaint.setColor(strokeColor);
            mBorderPaint.setAlpha(Math.round(Color.alpha(strokeColor) * (alpha255 / 255f)));
            mBorderPaint.setStrokeWidth(Math.max(1.5f, 1.0f * density));
            canvas.drawPath(mPath, mBorderPaint);

            canvas.restore();
        }
    }
}
