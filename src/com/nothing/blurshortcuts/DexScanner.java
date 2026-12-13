package com.nothing.blurshortcuts;

import android.content.Context;
import android.content.SharedPreferences;
import android.util.Log;

import org.luckypray.dexkit.DexKitBridge;
import org.luckypray.dexkit.query.FindMethod;
import org.luckypray.dexkit.query.matchers.MethodMatcher;
import org.luckypray.dexkit.result.MethodData;
import org.luckypray.dexkit.result.MethodDataList;

import java.io.File;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/**
 * Runtime DexKit scanner for obfuscated methods in Nothing Launcher.
 * Scans the launcher APK once per APK version/mtime and caches resolved descriptors
 * in device-protected SharedPreferences so subsequent launches take < 1 ms.
 */
public final class DexScanner {
    private static final String TAG = "NothingBlurDex";
    private static final String PREFS = "nothing_blur_dex_cache";

    public static final String KEY_BLUR_GATE = "blur_gate";
    public static final String KEY_CARD_SLIDE = "card_slide";
    public static final String KEY_AI_WIDGET_ALPHA = "ai_widget_alpha";

    private static volatile boolean sLibLoaded = false;
    private static volatile boolean sLibFailed = false;
    private static volatile Map<String, String> sLauncherCache = null;

    private DexScanner() {}

    private static synchronized boolean ensureNativeLib() {
        if (sLibLoaded) return true;
        if (sLibFailed) return false;
        try {
            System.loadLibrary("dexkit");
            sLibLoaded = true;
            return true;
        } catch (Throwable t) {
            sLibFailed = true;
            Log.w(TAG, "libdexkit.so not loaded: " + t.getMessage());
            return false;
        }
    }

    public static synchronized Map<String, String> scanLauncher(Context ctx) {
        if (sLauncherCache != null) return sLauncherCache;
        Map<String, String> result = new HashMap<>();
        if (ctx == null) return result;

        try {
            String apkPath = ctx.getApplicationInfo().sourceDir;
            long mtime = (apkPath != null) ? new File(apkPath).lastModified() : 0L;
            SharedPreferences sp = ctx.createDeviceProtectedStorageContext()
                    .getSharedPreferences(PREFS, Context.MODE_PRIVATE);

            String cachedStamp = sp.getString("launcher_stamp", "");
            String currentStamp = apkPath + ":" + mtime;
            if (currentStamp.equals(cachedStamp)) {
                for (String k : new String[]{KEY_BLUR_GATE, KEY_CARD_SLIDE, KEY_AI_WIDGET_ALPHA}) {
                    String v = sp.getString(k, null);
                    if (v != null && !v.isEmpty()) result.put(k, v);
                }
                sLauncherCache = result;
                Log.i(TAG, "Loaded cached launcher descriptors: " + result);
                return result;
            }

            if (apkPath == null || !ensureNativeLib()) {
                return result;
            }

            long t0 = android.os.SystemClock.uptimeMillis();
            DexKitBridge bridge = DexKitBridge.create(apkPath);
            if (bridge == null) return result;
            try {
                // 1. BLUR_GATE: static boolean() called by BaseDepthControllerImpl near
                //    "mSurface is null and mCurrentBlur is: " AND called by QuickstepLauncher
                try {
                    MethodDataList updates = bridge.findMethod(FindMethod.create().matcher(
                            MethodMatcher.create()
                                    .declaredClass("com.android.quickstep.util.BaseDepthControllerImpl")
                                    .usingStrings("mSurface is null and mCurrentBlur is: ")
                    ));
                    MethodDataList qsMethods = bridge.findMethod(FindMethod.create().matcher(
                            MethodMatcher.create().declaredClass("com.android.launcher3.uioverrides.QuickstepLauncher")
                    ));
                    Set<String> qsCalls = new HashSet<>();
                    for (MethodData qm : qsMethods) {
                        for (MethodData inv : qm.getInvokes()) {
                            qsCalls.add(inv.getDescriptor());
                        }
                    }
                    for (MethodData up : updates) {
                        for (MethodData inv : up.getInvokes()) {
                            if (inv.isMethod() && inv.getParamCount() == 0
                                    && "boolean".equals(inv.getReturnTypeName())
                                    && Modifier.isStatic(inv.getModifiers())
                                    && !inv.getClassName().startsWith("android.")
                                    && !inv.getClassName().startsWith("com.android.")
                                    && qsCalls.contains(inv.getDescriptor())) {
                                result.put(KEY_BLUR_GATE, inv.getDescriptor());
                                break;
                            }
                        }
                        if (result.containsKey(KEY_BLUR_GATE)) break;
                    }
                } catch (Throwable t) {
                    Log.w(TAG, "BLUR_GATE scan error: " + t.getMessage());
                }

                // 2. AI_WIDGET_ALPHA: updateWidgetsAlpha in launcher
                try {
                    MethodDataList alphaMethods = bridge.findMethod(FindMethod.create().matcher(
                            MethodMatcher.create()
                                    .name("updateWidgetsAlpha")
                                    .usingStrings("updateWidgetsAlpha")
                    ));
                    if (!alphaMethods.isEmpty()) {
                        result.put(KEY_AI_WIDGET_ALPHA, alphaMethods.get(0).getDescriptor());
                    }
                } catch (Throwable ignored) {}

                // 3. CARD_SLIDE: static float(float) or similar in RecentsView / Nothing recents shaper
                try {
                    MethodDataList recentsCalls = bridge.findMethod(FindMethod.create().matcher(
                            MethodMatcher.create()
                                    .declaredClass("com.android.quickstep.views.RecentsView")
                                    .name("updateCurveProperties")
                    ));
                    for (MethodData rc : recentsCalls) {
                        for (MethodData inv : rc.getInvokes()) {
                            if (inv.isMethod() && inv.getParamCount() == 1
                                    && "float".equals(inv.getReturnTypeName())
                                    && Modifier.isStatic(inv.getModifiers())
                                    && !inv.getClassName().startsWith("android.")
                                    && !inv.getClassName().startsWith("com.android.")
                                    && !inv.getClassName().startsWith("java.")) {
                                result.put(KEY_CARD_SLIDE, inv.getDescriptor());
                                break;
                            }
                        }
                        if (result.containsKey(KEY_CARD_SLIDE)) break;
                    }
                } catch (Throwable ignored) {}
            } finally {
                bridge.close();
            }

            SharedPreferences.Editor ed = sp.edit().putString("launcher_stamp", currentStamp);
            for (Map.Entry<String, String> e : result.entrySet()) {
                ed.putString(e.getKey(), e.getValue());
            }
            ed.apply();
            sLauncherCache = result;
            Log.i(TAG, "DexKit scanned launcher in " + (android.os.SystemClock.uptimeMillis() - t0) + "ms: " + result);
        } catch (Throwable t) {
            Log.e(TAG, "scanLauncher failed: " + t.getMessage());
        }
        return result;
    }

    /** Resolves a JVM method descriptor (e.g. "Lq9/a;->c()Z") to a java.lang.reflect.Method. */
    public static Method resolveDescriptor(ClassLoader cl, String descriptor) {
        if (cl == null || descriptor == null || !descriptor.contains("->")) return null;
        try {
            int arrow = descriptor.indexOf("->");
            int lparen = descriptor.indexOf('(', arrow);
            int rparen = descriptor.indexOf(')', lparen);
            if (arrow < 2 || lparen < 0 || rparen < 0) return null;

            int endCls = (descriptor.charAt(arrow - 1) == ';') ? (arrow - 1) : arrow;
            String clsName = descriptor.substring(1, endCls).replace('/', '.');
            String methodName = descriptor.substring(arrow + 2, lparen);
            String paramsDesc = descriptor.substring(lparen + 1, rparen);

            Class<?> cls = Class.forName(clsName, false, cl);
            Class<?>[] paramTypes = parseParams(cl, paramsDesc);
            Method m = cls.getDeclaredMethod(methodName, paramTypes);
            m.setAccessible(true);
            return m;
        } catch (Throwable t) {
            Log.w(TAG, "resolveDescriptor failed for " + descriptor + ": " + t.getMessage());
            return null;
        }
    }

    private static Class<?>[] parseParams(ClassLoader cl, String desc) throws ClassNotFoundException {
        java.util.List<Class<?>> list = new java.util.ArrayList<>();
        int i = 0;
        while (i < desc.length()) {
            char c = desc.charAt(i);
            if (c == 'Z') { list.add(boolean.class); i++; }
            else if (c == 'B') { list.add(byte.class); i++; }
            else if (c == 'C') { list.add(char.class); i++; }
            else if (c == 'S') { list.add(short.class); i++; }
            else if (c == 'I') { list.add(int.class); i++; }
            else if (c == 'J') { list.add(long.class); i++; }
            else if (c == 'F') { list.add(float.class); i++; }
            else if (c == 'D') { list.add(double.class); i++; }
            else if (c == 'L') {
                int semi = desc.indexOf(';', i);
                String name = desc.substring(i + 1, semi).replace('/', '.');
                list.add(Class.forName(name, false, cl));
                i = semi + 1;
            } else if (c == '[') {
                int start = i;
                while (i < desc.length() && desc.charAt(i) == '[') i++;
                if (i < desc.length() && desc.charAt(i) == 'L') {
                    int semi = desc.indexOf(';', i);
                    i = semi + 1;
                } else {
                    i++;
                }
                String arrName = desc.substring(start, i).replace('/', '.');
                list.add(Class.forName(arrName, false, cl));
            } else {
                i++;
            }
        }
        return list.toArray(new Class<?>[0]);
    }
}
