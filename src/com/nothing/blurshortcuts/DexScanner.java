package com.nothing.blurshortcuts;

import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.PackageInfo;
import android.os.Build;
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
    public static final String KEY_SEARCH_ICON_CLASSES = "search_icon_classes";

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
            File apkFile = (apkPath != null) ? new File(apkPath) : null;
            long mtime = (apkFile != null) ? apkFile.lastModified() : 0L;
            long fileSize = (apkFile != null) ? apkFile.length() : 0L;
            long versionCode = 0L;
            try {
                PackageInfo pi = ctx.getPackageManager().getPackageInfo(ctx.getPackageName(), 0);
                if (pi != null) {
                    versionCode = (Build.VERSION.SDK_INT >= 28) ? pi.getLongVersionCode() : pi.versionCode;
                }
            } catch (Throwable ignored) {}
            SharedPreferences sp = ctx.createDeviceProtectedStorageContext()
                    .getSharedPreferences(PREFS, Context.MODE_PRIVATE);

            String cachedStamp = sp.getString("launcher_stamp", "");
            String currentStamp = apkPath + ":" + versionCode + ":" + fileSize + ":" + mtime + ":" + Build.FINGERPRINT + ":v2";
            if (currentStamp.equals(cachedStamp)) {
                for (String k : new String[]{KEY_BLUR_GATE, KEY_CARD_SLIDE, KEY_SEARCH_ICON_CLASSES}) {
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

                // 2. CARD_SLIDE: static float(float) or similar in RecentsView / Nothing recents shaper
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

                // 4. SEARCH_ICON_CLASSES: obfuscated SearchResult implementations with getIcon(): Object
                try {
                    MethodDataList iconMethods = bridge.findMethod(FindMethod.create().matcher(
                            MethodMatcher.create()
                                    .name("getIcon")
                                    .paramCount(0)
                                    .returnType("java.lang.Object")
                    ));
                    StringBuilder sb = new StringBuilder();
                    for (MethodData md : iconMethods) {
                        String cn = md.getClassName();
                        if (cn == null || cn.startsWith("com.nothing.essential.")
                                || cn.startsWith("android.") || cn.startsWith("com.android.")) {
                            continue;
                        }
                        org.luckypray.dexkit.result.ClassData cd = md.getDeclaredClass();
                        if (cd == null) continue;
                        boolean isSearchResult = false;
                        for (org.luckypray.dexkit.result.ClassData iface : cd.getInterfaces()) {
                            if ("com.nothing.essential.search.data.model.SearchResult".equals(iface.getName())) {
                                isSearchResult = true;
                                break;
                            }
                        }
                        if (isSearchResult) {
                            if (sb.length() > 0) sb.append(',');
                            sb.append(cn);
                        }
                    }
                    if (sb.length() > 0) {
                        result.put(KEY_SEARCH_ICON_CLASSES, sb.toString());
                    }
                } catch (Throwable t) {
                    Log.w(TAG, "SEARCH_ICON_CLASSES scan error: " + t.getMessage());
                }
            } finally {
                bridge.close();
            }

            SharedPreferences.Editor ed = sp.edit().clear().putString("launcher_stamp", currentStamp);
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
