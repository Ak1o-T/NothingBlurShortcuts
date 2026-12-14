package com.nothing.blurshortcuts;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.Dialog;
import android.content.ComponentName;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.graphics.drawable.StateListDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.TextWatcher;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.VelocityTracker;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.view.WindowManager;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.PathInterpolator;
import android.widget.CompoundButton;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Nothing OS–styled settings app with 3 bottom navigation tabs (Blur / Icons / Settings),
 * built-in live Icon Generator studio with real-time preview & per-app customization,
 * full theme engine (System, Light, Dark [Standard/AMOLED], Material You [Standard/AMOLED]),
 * and built-in localization for 10 popular languages.
 */
public class SettingsActivity extends Activity {

    private static final int TAB_BLUR = 0;
    private static final int TAB_ICONS = 1;
    private static final int TAB_SETTINGS = 2;

    private static final int REQ_EXPORT_BACKUP = 4101;
    private static final int REQ_IMPORT_BACKUP = 4102;
    private static final String PREF_LAST_UPD_CHECK = "_internal_last_upd_check";
    private static final String PREF_AVAIL_UPD_TAG = "_internal_avail_upd_tag";
    private static final long UPDATE_CHECK_INTERVAL_MS = 24L * 60L * 60L * 1000L;
    private static final int NOTHING_RED_DOT = 0xFFD71921;

    private SharedPreferences mPrefs;
    private boolean mWorldReadable = false;
    private float mDensity = 1f;
    private int mCurrentTab = TAB_BLUR;
    private String mLang = "en";
    private ThemePalette mPal;
    private final Map<String, Switch> mSwitches = new LinkedHashMap<>();
    private final List<Runnable> mCategorySummaryRefreshers = new ArrayList<>();
    private boolean mSuppressListeners = false;
    private ScrollView mBlurPage;
    private ScrollView mIconsPage;
    private ScrollView mSettingsPage;
    private View mNavIndicator;
    private FrameLayout mNavPillHost;
    private TextView mTabBlurTv;
    private TextView mTabIconsTv;
    private TextView mTabSettingsTv;
    private AlertDialog mLangDialog;
    private AlertDialog mPerAppDialog;
    private Dialog mCategoryDialog;
    private Dialog mUpdateDialog;
    private Dialog mGlassDialog;
    private TextView mUpdateSubTv;
    private View mSettingsBadgeDot;
    private View mUpdateRowDot;
    private boolean mUpdateBusy = false;
    private LinearLayout mPreviewIconsRow;
    private TextView mPerAppCountTv;
    private final List<AppEntry> mPreviewApps = new ArrayList<>();

    private static final class AppEntry {
        final String label;
        final String packageName;
        final ComponentName component;

        AppEntry(String label, String packageName, ComponentName component) {
            this.label = label;
            this.packageName = packageName;
            this.component = component;
        }
    }

    private static final class ThemePalette {
        int bg;
        int cardBg;
        int cardBorder;
        int navBg;
        int navPillActive;
        int navTextActive;
        int navTextInactive;
        int textPrimary;
        int textSecondary;
        int switchTrackOn;
        int switchTrackOff;
        int switchThumbOn;
        int switchThumbOff;
        int radioRingOff;
        int accent;
        int btnBg;
        int ripple;
        boolean isDark;
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        mDensity = getResources().getDisplayMetrics().density;
        boolean[] wr = new boolean[1];
        mPrefs = BlurPrefs.openPrefs(this, wr);
        mWorldReadable = wr[0];

        if (savedInstanceState != null) {
            mCurrentTab = savedInstanceState.getInt("tab", TAB_BLUR);
        }

        rebuildUi();
        handleInstallerIntent(getIntent());
        maybeRunSilentUpdateCheck();
    }

    @Override
    protected void onResume() {
        super.onResume();
        boolean[] wr = new boolean[1];
        mPrefs = BlurPrefs.openPrefs(this, wr);
        if (wr[0] != mWorldReadable) {
            mWorldReadable = wr[0];
            rebuildUi();
        }
    }

    @Override
    protected void onDestroy() {
        if (mLangDialog != null && mLangDialog.isShowing()) {
            mLangDialog.dismiss();
            mLangDialog = null;
        }
        if (mPerAppDialog != null && mPerAppDialog.isShowing()) {
            mPerAppDialog.dismiss();
            mPerAppDialog = null;
        }
        if (mCategoryDialog != null && mCategoryDialog.isShowing()) {
            mCategoryDialog.dismiss();
            mCategoryDialog = null;
        }
        if (mUpdateDialog != null && mUpdateDialog.isShowing()) {
            mUpdateDialog.dismiss();
            mUpdateDialog = null;
        }
        if (mGlassDialog != null && mGlassDialog.isShowing()) {
            mGlassDialog.dismiss();
            mGlassDialog = null;
        }
        super.onDestroy();
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        handleInstallerIntent(intent);
    }

    private void handleInstallerIntent(Intent intent) {
        if (intent == null) return;
        int status = intent.getIntExtra(android.content.pm.PackageInstaller.EXTRA_STATUS, -999);
        if (status == android.content.pm.PackageInstaller.STATUS_PENDING_USER_ACTION) {
            Intent confirm = intent.getParcelableExtra(Intent.EXTRA_INTENT);
            if (confirm != null) {
                try {
                    confirm.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                    startActivity(confirm);
                } catch (Throwable ignored) {}
            }
        }
    }

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putInt("tab", mCurrentTab);
    }

    private void rebuildUi() {
        if (mCategoryDialog != null && mCategoryDialog.isShowing()) {
            try { mCategoryDialog.dismiss(); } catch (Throwable ignored) {}
            mCategoryDialog = null;
        }
        if (mUpdateDialog != null && mUpdateDialog.isShowing()) {
            try { mUpdateDialog.dismiss(); } catch (Throwable ignored) {}
            mUpdateDialog = null;
        }
        if (mGlassDialog != null && mGlassDialog.isShowing()) {
            try { mGlassDialog.dismiss(); } catch (Throwable ignored) {}
            mGlassDialog = null;
        }
        if (mLangDialog != null && mLangDialog.isShowing()) {
            try { mLangDialog.dismiss(); } catch (Throwable ignored) {}
            mLangDialog = null;
        }
        if (mPerAppDialog != null && mPerAppDialog.isShowing()) {
            try { mPerAppDialog.dismiss(); } catch (Throwable ignored) {}
            mPerAppDialog = null;
        }
        mLang = AppStrings.resolveLang(mPrefs.getString(BlurPrefs.KEY_APP_LANGUAGE, BlurPrefs.LANG_SYSTEM));
        mPal = computePalette();
        mSwitches.clear();
        mCategorySummaryRefreshers.clear();
        View root = buildRootView();
        setContentView(root);
        setupWindowColors();
        root.requestApplyInsets();
    }

    private int dp(float v) {
        return Math.round(v * mDensity);
    }

    private String s(String key) {
        return AppStrings.get(mLang, key);
    }

    private int getSysColor(int resId, int fallback) {
        if (Build.VERSION.SDK_INT >= 31) {
            try {
                return getColor(resId);
            } catch (Throwable ignored) {}
        }
        return fallback;
    }

    private ThemePalette computePalette() {
        ThemePalette p = new ThemePalette();
        String theme = mPrefs.getString(BlurPrefs.KEY_APP_THEME, BlurPrefs.THEME_SYSTEM);
        boolean darkAmoled = mPrefs.getBoolean(BlurPrefs.KEY_DARK_AMOLED, false);
        boolean matAmoled = mPrefs.getBoolean(BlurPrefs.KEY_MATERIAL_AMOLED, false);
        int uiMode = getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK;
        boolean sysDark = (uiMode == Configuration.UI_MODE_NIGHT_YES);

        if (BlurPrefs.THEME_MATERIAL.equals(theme)) {
            boolean useDark = matAmoled || sysDark;
            p.isDark = useDark;
            if (useDark) {
                int accent = getSysColor(android.R.color.system_accent1_200, 0xFFA8C7FA);
                int onAccent = getSysColor(android.R.color.system_accent1_800, 0xFF062E6F);
                int neut900 = getSysColor(android.R.color.system_neutral1_900, 0xFF1A1C1E);
                int neut800 = getSysColor(android.R.color.system_neutral1_800, 0xFF2B2E33);
                int neut200 = getSysColor(android.R.color.system_neutral1_200, 0xFFE2E2E6);
                int neut400 = getSysColor(android.R.color.system_neutral2_300, 0xFFA5AAB2);

                p.bg = matAmoled ? 0xFF000000 : neut900;
                p.cardBg = matAmoled ? blend(0xFF000000, neut800, 0.42f) : blend(neut900, neut800, 0.55f);
                p.cardBorder = matAmoled ? 0x26FFFFFF : 0x1EFFFFFF;
                p.navBg = matAmoled ? 0xFF09090B : blend(neut900, neut800, 0.35f);
                p.navPillActive = accent;
                p.navTextActive = onAccent;
                p.navTextInactive = neut400;
                p.textPrimary = neut200;
                p.textSecondary = neut400;
                p.accent = accent;
                p.switchTrackOn = accent;
                p.switchTrackOff = 0xFF3A3D42;
                p.switchThumbOn = onAccent;
                p.switchThumbOff = 0xFFC4C7CE;
                p.radioRingOff = 0xFF636870;
                p.btnBg = matAmoled ? blend(0xFF000000, neut800, 0.55f) : neut800;
                p.ripple = 0x22FFFFFF;
            } else {
                int accent = getSysColor(android.R.color.system_accent1_600, 0xFF0B57D0);
                int neut10 = getSysColor(android.R.color.system_neutral1_10, 0xFFFCFCFF);
                int neut50 = getSysColor(android.R.color.system_neutral1_50, 0xFFF0F2F7);
                int neut100 = getSysColor(android.R.color.system_neutral2_100, 0xFFE3E7EE);
                int neut900 = getSysColor(android.R.color.system_neutral1_900, 0xFF1A1C1E);
                int neut600 = getSysColor(android.R.color.system_neutral2_600, 0xFF5D636B);

                p.bg = neut50;
                p.cardBg = neut10;
                p.cardBorder = 0x16000000;
                p.navBg = neut10;
                p.navPillActive = accent;
                p.navTextActive = 0xFFFFFFFF;
                p.navTextInactive = neut600;
                p.textPrimary = neut900;
                p.textSecondary = neut600;
                p.accent = accent;
                p.switchTrackOn = accent;
                p.switchTrackOff = 0xFFCACFD8;
                p.switchThumbOn = 0xFFFFFFFF;
                p.switchThumbOff = 0xFFFFFFFF;
                p.radioRingOff = 0xFF9EA4AE;
                p.btnBg = neut100;
                p.ripple = 0x16000000;
            }
            return p;
        }

        boolean useDark;
        if (BlurPrefs.THEME_LIGHT.equals(theme)) {
            useDark = false;
        } else if (BlurPrefs.THEME_DARK.equals(theme)) {
            useDark = true;
        } else {
            useDark = sysDark;
        }
        boolean isAmoled = BlurPrefs.THEME_DARK.equals(theme) && darkAmoled;

        p.isDark = useDark;
        if (useDark) {
            p.bg = isAmoled ? 0xFF000000 : 0xFF121215;
            p.cardBg = isAmoled ? 0xFF0E0E11 : 0xFF1C1C21;
            p.cardBorder = isAmoled ? 0x26FFFFFF : 0x1DFFFFFF;
            p.navBg = isAmoled ? 0xFF08080A : 0xFF18181C;
            p.navPillActive = 0xFFF5F5F7;
            p.navTextActive = 0xFF0A0A0C;
            p.navTextInactive = 0xFF9A9AA2;
            p.textPrimary = 0xFFF5F5F7;
            p.textSecondary = 0xFF9A9AA2;
            p.accent = 0xFFF5F5F7;
            p.switchTrackOn = 0xFFF5F5F7;
            p.switchTrackOff = 0xFF35353C;
            p.switchThumbOn = 0xFF0A0A0C;
            p.switchThumbOff = 0xFFB8B8C0;
            p.radioRingOff = 0xFF5A5A64;
            p.btnBg = isAmoled ? 0xFF16161A : 0xFF25252B;
            p.ripple = 0x20FFFFFF;
        } else {
            p.bg = 0xFFF4F4F6;
            p.cardBg = 0xFFFFFFFF;
            p.cardBorder = 0x16000000;
            p.navBg = 0xFFFFFFFF;
            p.navPillActive = 0xFF111114;
            p.navTextActive = 0xFFFFFFFF;
            p.navTextInactive = 0xFF64646E;
            p.textPrimary = 0xFF111114;
            p.textSecondary = 0xFF64646E;
            p.accent = 0xFF111114;
            p.switchTrackOn = 0xFF111114;
            p.switchTrackOff = 0xFFCFCFD6;
            p.switchThumbOn = 0xFFFFFFFF;
            p.switchThumbOff = 0xFFFFFFFF;
            p.radioRingOff = 0xFF9E9EA8;
            p.btnBg = 0xFFE8E8EE;
            p.ripple = 0x14000000;
        }
        return p;
    }

    private static int blend(int c1, int c2, float ratio) {
        float inv = 1f - ratio;
        int r = Math.round(Color.red(c1) * inv + Color.red(c2) * ratio);
        int g = Math.round(Color.green(c1) * inv + Color.green(c2) * ratio);
        int b = Math.round(Color.blue(c1) * inv + Color.blue(c2) * ratio);
        return Color.rgb(r, g, b);
    }

    @SuppressWarnings("deprecation")
    private void setupWindowColors() {
        Window w = getWindow();
        w.setStatusBarColor(mPal.bg);
        w.setNavigationBarColor(mPal.navBg);
        if (Build.VERSION.SDK_INT >= 30) {
            WindowInsetsController ctrl = w.getInsetsController();
            if (ctrl != null) {
                int mask = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS
                        | WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS;
                ctrl.setSystemBarsAppearance(mPal.isDark ? 0 : mask, mask);
            }
        } else {
            View decor = w.getDecorView();
            if (decor != null) {
                int flags = decor.getSystemUiVisibility();
                int lightFlags = View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
                decor.setSystemUiVisibility(mPal.isDark ? (flags & ~lightFlags) : (flags | lightFlags));
            }
        }
    }

    private View buildRootView() {
        LinearLayout outer = new LinearLayout(this);
        outer.setOrientation(LinearLayout.VERTICAL);
        outer.setBackgroundColor(mPal.bg);

        final FrameLayout tabContainer = new FrameLayout(this);

        // Pre-build all 3 pages so switching tabs animates smoothly without rebuilding or losing scroll position
        mBlurPage = createTabScrollPage();
        buildBlurTab((LinearLayout) mBlurPage.getChildAt(0));
        mBlurPage.setVisibility(mCurrentTab == TAB_BLUR ? View.VISIBLE : View.GONE);
        tabContainer.addView(mBlurPage, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        mIconsPage = createTabScrollPage();
        buildIconsTab((LinearLayout) mIconsPage.getChildAt(0));
        mIconsPage.setVisibility(mCurrentTab == TAB_ICONS ? View.VISIBLE : View.GONE);
        tabContainer.addView(mIconsPage, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        mSettingsPage = createTabScrollPage();
        buildSettingsTab((LinearLayout) mSettingsPage.getChildAt(0));
        mSettingsPage.setVisibility(mCurrentTab == TAB_SETTINGS ? View.VISIBLE : View.GONE);
        tabContainer.addView(mSettingsPage, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        outer.addView(tabContainer, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        // Bottom Navigation Bar with sliding pill indicator (extends cleanly into bottom gesture inset)
        final View bottomNav = buildBottomNav();
        outer.addView(bottomNav, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        outer.setOnApplyWindowInsetsListener(new View.OnApplyWindowInsetsListener() {
            @Override
            public WindowInsets onApplyWindowInsets(View v, WindowInsets insets) {
                int left, top, right, bottom;
                if (Build.VERSION.SDK_INT >= 30) {
                    android.graphics.Insets sys = insets.getInsets(WindowInsets.Type.systemBars());
                    left = sys.left;
                    top = sys.top;
                    right = sys.right;
                    bottom = sys.bottom;
                } else {
                    left = insets.getSystemWindowInsetLeft();
                    top = insets.getSystemWindowInsetTop();
                    right = insets.getSystemWindowInsetRight();
                    bottom = insets.getSystemWindowInsetBottom();
                }
                tabContainer.setPadding(left, top, right, 0);
                bottomNav.setPadding(left, 0, right, bottom);
                return insets;
            }
        });

        return outer;
    }

    private ScrollView createTabScrollPage() {
        ScrollView scroll = new ScrollView(this);
        scroll.setVerticalScrollBarEnabled(false);
        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(18), dp(20), dp(18), dp(28));
        scroll.addView(content, new ScrollView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        return scroll;
    }

    private View buildBottomNav() {
        LinearLayout navContainer = new LinearLayout(this);
        navContainer.setOrientation(LinearLayout.VERTICAL);
        navContainer.setBackgroundColor(mPal.navBg);

        View topBorder = new View(this);
        topBorder.setBackgroundColor(mPal.cardBorder);
        navContainer.addView(topBorder, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, dp(0.75f))));

        mNavPillHost = new FrameLayout(this);
        LinearLayout.LayoutParams hostLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(44));
        hostLp.setMargins(dp(18), dp(10), dp(18), dp(12));

        // Sliding pill background indicator
        mNavIndicator = new View(this);
        mNavIndicator.setBackground(makeRoundedBg(mPal.navPillActive, 0, dp(999)));
        mNavPillHost.addView(mNavIndicator, new FrameLayout.LayoutParams(
                0, ViewGroup.LayoutParams.MATCH_PARENT));

        // Tab labels row on top of the sliding pill
        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.CENTER);

        mTabBlurTv = createNavTab(TAB_BLUR, s("tab_blur"));
        mTabIconsTv = createNavTab(TAB_ICONS, s("tab_icons"));
        mTabSettingsTv = createNavTab(TAB_SETTINGS, s("tab_settings"));
        bar.addView(mTabBlurTv, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f));
        bar.addView(mTabIconsTv, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f));

        FrameLayout settingsTabWrap = new FrameLayout(this);
        settingsTabWrap.addView(mTabSettingsTv, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        mSettingsBadgeDot = createRedDot(dp(6));
        FrameLayout.LayoutParams dotLp = new FrameLayout.LayoutParams(dp(6), dp(6));
        dotLp.gravity = Gravity.TOP | Gravity.END;
        dotLp.topMargin = dp(8);
        dotLp.setMarginEnd(dp(12));
        settingsTabWrap.addView(mSettingsBadgeDot, dotLp);
        bar.addView(settingsTabWrap, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f));
        mNavPillHost.addView(bar, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        mNavPillHost.addOnLayoutChangeListener(new View.OnLayoutChangeListener() {
            @Override
            public void onLayoutChange(View v, int l, int t, int r, int b, int ol, int ot, int or, int ob) {
                int w = r - l;
                if (w <= 0 || mNavIndicator == null) return;
                int tabW = w / 3;
                ViewGroup.LayoutParams ilp = mNavIndicator.getLayoutParams();
                if (ilp.width != tabW) {
                    ilp.width = tabW;
                    mNavIndicator.setLayoutParams(ilp);
                    boolean isRtl = (v.getLayoutDirection() == View.LAYOUT_DIRECTION_RTL);
                    int visualIdx = isRtl ? (2 - mCurrentTab) : mCurrentTab;
                    mNavIndicator.setTranslationX(visualIdx * (float) tabW);
                }
            }
        });

        navContainer.addView(mNavPillHost, hostLp);
        return navContainer;
    }

    private TextView createNavTab(final int tabIndex, String label) {
        boolean active = (mCurrentTab == tabIndex);
        TextView tv = new TextView(this);
        tv.setText(label);
        tv.setGravity(Gravity.CENTER);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        tv.setTypeface(active ? Typeface.create("sans-serif-medium", Typeface.BOLD)
                : Typeface.create("sans-serif-medium", Typeface.NORMAL));
        tv.setTextColor(active ? mPal.navTextActive : mPal.navTextInactive);
        GradientDrawable mask = makeRoundedBg(Color.WHITE, 0, dp(999));
        tv.setBackground(new RippleDrawable(ColorStateList.valueOf(mPal.ripple), null, mask));
        tv.setClickable(true);
        tv.setFocusable(true);
        tv.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                switchTab(tabIndex);
            }
        });
        return tv;
    }

    private View pageForTab(int tab) {
        if (tab == TAB_BLUR) return mBlurPage;
        if (tab == TAB_ICONS) return mIconsPage;
        return mSettingsPage;
    }

    private void switchTab(int newTab) {
        if (newTab == mCurrentTab) return;
        int oldTab = mCurrentTab;
        mCurrentTab = newTab;

        final View outView = pageForTab(oldTab);
        final View inView = pageForTab(newTab);
        float dir = (newTab > oldTab) ? 1f : -1f;
        DecelerateInterpolator outInterp = new DecelerateInterpolator(1.8f);
        DecelerateInterpolator inInterp = new DecelerateInterpolator(2.2f);

        if (outView != null) {
            outView.animate().cancel();
            outView.animate()
                    .translationX(-dir * dp(32))
                    .alpha(0f)
                    .setDuration(170)
                    .setInterpolator(outInterp)
                    .withEndAction(new Runnable() {
                        @Override
                        public void run() {
                            if (pageForTab(mCurrentTab) != outView) {
                                outView.setVisibility(View.GONE);
                                outView.setTranslationX(0f);
                                outView.setAlpha(1f);
                            }
                        }
                    })
                    .start();
        }

        if (inView != null) {
            inView.animate().cancel();
            inView.setVisibility(View.VISIBLE);
            inView.setAlpha(0f);
            inView.setTranslationX(dir * dp(44));
            inView.animate()
                    .translationX(0f)
                    .alpha(1f)
                    .setDuration(240)
                    .setInterpolator(inInterp)
                    .start();
        }

        // Slide the bottom nav pill indicator smoothly (RTL-aware, 3 tabs)
        if (mNavIndicator != null && mNavPillHost != null && mNavPillHost.getWidth() > 0) {
            boolean isRtl = (mNavPillHost.getLayoutDirection() == View.LAYOUT_DIRECTION_RTL);
            float tabW = mNavPillHost.getWidth() / 3f;
            int visualIdx = isRtl ? (2 - newTab) : newTab;
            mNavIndicator.animate().cancel();
            mNavIndicator.animate()
                    .translationX(visualIdx * tabW)
                    .setDuration(240)
                    .setInterpolator(inInterp)
                    .start();
        }

        // Update active/inactive tab text styling
        TextView[] tabs = {mTabBlurTv, mTabIconsTv, mTabSettingsTv};
        for (int i = 0; i < tabs.length; i++) {
            if (tabs[i] == null) continue;
            boolean active = (newTab == i);
            tabs[i].setTextColor(active ? mPal.navTextActive : mPal.navTextInactive);
            tabs[i].setTypeface(active ? Typeface.create("sans-serif-medium", Typeface.BOLD)
                    : Typeface.create("sans-serif-medium", Typeface.NORMAL));
        }
    }

    // ==================== TAB 0: BLUR CONTROLS ====================

    private static final class ToggleItem {
        final String key;
        final String title;
        final String summary;

        ToggleItem(String key, String title, String summary) {
            this.key = key;
            this.title = title;
            this.summary = summary;
        }
    }

    private void buildBlurTab(LinearLayout root) {
        mCategorySummaryRefreshers.clear();
        root.addView(buildHeaderCard(), new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        LinearLayout glassCustCard = createCard();
        LinearLayout.LayoutParams gclp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        gclp.topMargin = dp(14);
        addClickableRow(glassCustCard, s("glass_cust_t"), s("glass_cust_s"), "›", new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                openGlassCustomizerSheet();
            }
        });
        root.addView(glassCustCard, gclp);

        addSectionTitle(root, s("sec_categories"));
        LinearLayout catsCard = createCard();

        // 1. Lockscreen & AOD (11 items)
        final ToggleItem[] lsItems = new ToggleItem[]{
                new ToggleItem(BlurPrefs.KEY_LOCKSCREEN_SHORTCUTS, s("ls_shortcuts_t"), s("ls_shortcuts_s")),
                new ToggleItem(BlurPrefs.KEY_LOCKSCREEN_NOTIFICATIONS, s("ls_notifs_t"), s("ls_notifs_s")),
                new ToggleItem(BlurPrefs.KEY_LS_SHORTCUT_SPACING, s("ls_shortcut_sp_t"), s("ls_shortcut_sp_s")),
                new ToggleItem(BlurPrefs.KEY_LS_HIDE_NAV_HANDLE, s("ls_hide_handle_t"), s("ls_hide_handle_s")),
                new ToggleItem(BlurPrefs.KEY_LS_UNLOCK_SOUND_ONCE, s("ls_sound_once_t"), s("ls_sound_once_s")),
                new ToggleItem(BlurPrefs.KEY_LS_KEEP_WALLPAPER, s("ls_keep_wp_t"), s("ls_keep_wp_s")),
                new ToggleItem(BlurPrefs.KEY_LS_MEDIA_SPACING, s("ls_media_sp_t"), s("ls_media_sp_s")),
                new ToggleItem(BlurPrefs.KEY_LS_WIDGET_AOD_CROSSFADE, s("ls_aod_xfade_t"), s("ls_aod_xfade_s")),
                new ToggleItem(BlurPrefs.KEY_LS_UNLOCK_ZOOM, s("ls_unlock_zoom_t"), s("ls_unlock_zoom_s")),
                new ToggleItem(BlurPrefs.KEY_LS_WAKE_ANIM, s("ls_wake_anim_t"), s("ls_wake_anim_s")),
                new ToggleItem(BlurPrefs.KEY_AOD_WAKE_LEAN, s("bnc_aod_lean_t"), s("bnc_aod_lean_s"))
        };
        addCategoryFolderRow(catsCard, formatCategoryTitle(s("sec_lockscreen")), lsItems);
        addDivider(catsCard);

        // 2. PIN Screen (5 items)
        final ToggleItem[] bouncerItems = new ToggleItem[]{
                new ToggleItem(BlurPrefs.KEY_BOUNCER_MSG_SIZE, s("bnc_msg_t"), s("bnc_msg_s")),
                new ToggleItem(BlurPrefs.KEY_BOUNCER_PIN_PAD, s("bnc_pad_t"), s("bnc_pad_s")),
                new ToggleItem(BlurPrefs.KEY_BOUNCER_PIN_DOTS, s("bnc_dots_t"), s("bnc_dots_s")),
                new ToggleItem(BlurPrefs.KEY_BOUNCER_EMERGENCY, s("bnc_emerg_t"), s("bnc_emerg_s")),
                new ToggleItem(BlurPrefs.KEY_BOUNCER_SWIPE, s("bnc_swipe_t"), s("bnc_swipe_s"))
        };
        addCategoryFolderRow(catsCard, s("sec_bouncer"), bouncerItems);
        addDivider(catsCard);

        // 3. Notifications & Shade (7 items)
        final ToggleItem[] notifItems = new ToggleItem[]{
                new ToggleItem(BlurPrefs.KEY_HUN_BLUR, s("hun_t"), s("hun_s")),
                new ToggleItem(BlurPrefs.KEY_HUN_FLY, s("hun_fly_t"), s("hun_fly_s")),
                new ToggleItem(BlurPrefs.KEY_NOTIF_POPUP_EXPO, s("notif_popup_t"), s("notif_popup_s")),
                new ToggleItem(BlurPrefs.KEY_SHADE_QS_EXPO, s("shade_qs_expo_t"), s("shade_qs_expo_s")),
                new ToggleItem(BlurPrefs.KEY_TOAST_BLUR, s("toast_blur_t"), s("toast_blur_s")),
                new ToggleItem(BlurPrefs.KEY_OVERLAY_BLUR, s("overlay_blur_t"), s("overlay_blur_s")),
                new ToggleItem(BlurPrefs.KEY_POWER_MENU_BLUR, s("power_menu_blur_t"), s("power_menu_blur_s"))
        };
        addCategoryFolderRow(catsCard, s("sec_notif_shade"), notifItems);
        addDivider(catsCard);

        // 4. Icons & Folders (4 items)
        final ToggleItem[] iconItems = new ToggleItem[]{
                new ToggleItem(BlurPrefs.KEY_ICONS_WORKSPACE_BLUR, s("ic_ws_t"), s("ic_ws_s")),
                new ToggleItem(BlurPrefs.KEY_ICONS_FOLDER_BLUR, s("ic_folder_t"), s("ic_folder_s")),
                new ToggleItem(BlurPrefs.KEY_ICONS_DRAG_BLUR, s("ic_drag_t"), s("ic_drag_s")),
                new ToggleItem(BlurPrefs.KEY_ICONS_ALL_APPS_MONO, s("ic_allapps_t"), s("ic_allapps_s"))
        };
        addCategoryFolderRow(catsCard, s("sec_icons_short"), iconItems);
        addDivider(catsCard);

        // 5. Launcher & Recents (9 items)
        final ToggleItem[] launcherRecItems = new ToggleItem[]{
                new ToggleItem(BlurPrefs.KEY_RECENTS_PILL, s("rec_pill_t"), s("rec_pill_s")),
                new ToggleItem(BlurPrefs.KEY_RECENTS_MENU, s("rec_menu_t"), s("rec_menu_s")),
                new ToggleItem(BlurPrefs.KEY_RECENTS_CLEAR_ALL, s("rec_clear_t"), s("rec_clear_s")),
                new ToggleItem(BlurPrefs.KEY_RECENTS_NO_MENU_DIM, s("rec_nodim_t"), s("rec_nodim_s")),
                new ToggleItem(BlurPrefs.KEY_APP_TRANSITION_BLUR, s("app_trans_blur_t"), s("app_trans_blur_s")),
                new ToggleItem(BlurPrefs.KEY_LAUNCHER_ANIM_EXPO, s("launcher_anim_t"), s("launcher_anim_s")),
                new ToggleItem(BlurPrefs.KEY_DRAWER_BACK, s("drawer_back_t"), s("drawer_back_s")),
                new ToggleItem(BlurPrefs.KEY_THUMB_REACH, s("thumb_reach_t"), s("thumb_reach_s")),
                new ToggleItem(BlurPrefs.KEY_LAUNCHER_GESTURE_LEAN, s("launcher_lean_t"), s("launcher_lean_s"))
        };
        addCategoryFolderRow(catsCard, s("sec_launcher_recents"), launcherRecItems);
        addDivider(catsCard);

        // 6. Navigation (4 items)
        final ToggleItem[] navItems = new ToggleItem[]{
                new ToggleItem(BlurPrefs.KEY_NAV_HANDLE_WIDTH, s("nav_width_t"), s("nav_width_s")),
                new ToggleItem(BlurPrefs.KEY_NAV_HANDLE_FOLLOW, s("nav_follow_t"), s("nav_follow_s")),
                new ToggleItem(BlurPrefs.KEY_BACK_GESTURE_AOSP, s("back_aosp_t"), s("back_aosp_s")),
                new ToggleItem(BlurPrefs.KEY_IME_HIDE_BUTTON, s("ime_hide_t"), s("ime_hide_s"))
        };
        addCategoryFolderRow(catsCard, s("sec_navigation"), navItems);
        addDivider(catsCard);

        // 7. Sound, Haptics & Display (4 items)
        final ToggleItem[] displayItems = new ToggleItem[]{
                new ToggleItem(BlurPrefs.KEY_VOLUME_BLUR, s("vol_t"), s("vol_s")),
                new ToggleItem(BlurPrefs.KEY_VOLUME_MOTION, s("vol_motion_t"), s("vol_motion_s")),
                new ToggleItem(BlurPrefs.KEY_HAPTIC_NO_THROTTLE, s("haptic_no_thr_t"), s("haptic_no_thr_s")),
                new ToggleItem(BlurPrefs.KEY_GLASS_CORNER_RADIUS, s("glass_corner_t"), s("glass_corner_s"))
        };
        addCategoryFolderRow(catsCard, s("sec_display"), displayItems);

        root.addView(catsCard);

        // Enable All / Disable All
        LinearLayout btnRow = new LinearLayout(this);
        btnRow.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams btnRowLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        btnRowLp.topMargin = dp(18);

        TextView enableAllBtn = createPillButton(s("btn_enable_all"), new View.OnClickListener() {
            @Override
            public void onClick(View v) { setAllEnabled(true); }
        });
        LinearLayout.LayoutParams b1Lp = new LinearLayout.LayoutParams(0, dp(46), 1f);
        b1Lp.setMarginEnd(dp(8));
        btnRow.addView(enableAllBtn, b1Lp);

        TextView disableAllBtn = createPillButton(s("btn_disable_all"), new View.OnClickListener() {
            @Override
            public void onClick(View v) { setAllEnabled(false); }
        });
        LinearLayout.LayoutParams b2Lp = new LinearLayout.LayoutParams(0, dp(46), 1f);
        b2Lp.setMarginStart(dp(8));
        btnRow.addView(disableAllBtn, b2Lp);

        root.addView(btnRow, btnRowLp);

        TextView restartBtn = createPillButton(s("btn_restart_ui"), new View.OnClickListener() {
            @Override
            public void onClick(View v) { restartSystemUiAndLauncher(); }
        });
        LinearLayout.LayoutParams restartLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(46));
        restartLp.topMargin = dp(10);
        root.addView(restartBtn, restartLp);

        TextView hint = new TextView(this);
        hint.setText(s("hint_live"));
        hint.setTextColor(mPal.textSecondary);
        hint.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        hint.setLineSpacing(dp(3), 1f);
        hint.setPadding(dp(6), dp(14), dp(6), dp(4));
        root.addView(hint);
    }

    private View buildHeaderCard() {
        int accentRed = 0xFFD71921;
        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setPadding(dp(18), dp(18), dp(18), dp(18));
        header.setBackground(makeRoundedBg(mPal.cardBg, mPal.cardBorder, dp(24)));

        ImageView icon = new ImageView(this);
        int iconRes = getResources().getIdentifier("ic_launcher", "mipmap", getPackageName());
        if (iconRes == 0) iconRes = getResources().getIdentifier("ic_launcher", "drawable", getPackageName());
        if (iconRes != 0) icon.setImageResource(iconRes);
        icon.setScaleType(ImageView.ScaleType.CENTER_CROP);
        icon.setOutlineProvider(new android.view.ViewOutlineProvider() {
            @Override
            public void getOutline(View v, android.graphics.Outline outline) {
                outline.setRoundRect(0, 0, v.getWidth(), v.getHeight(), dp(14));
            }
        });
        icon.setClipToOutline(true);
        LinearLayout.LayoutParams iconLp = new LinearLayout.LayoutParams(dp(50), dp(50));
        iconLp.setMarginEnd(dp(14));
        header.addView(icon, iconLp);

        LinearLayout titleCol = new LinearLayout(this);
        titleCol.setOrientation(LinearLayout.VERTICAL);

        TextView appTitle = new TextView(this);
        appTitle.setText("NothingLayer");
        appTitle.setTextColor(mPal.textPrimary);
        appTitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 18.5f);
        appTitle.setTypeface(Typeface.DEFAULT_BOLD);
        titleCol.addView(appTitle);

        LinearLayout badgeRow = new LinearLayout(this);
        badgeRow.setOrientation(LinearLayout.HORIZONTAL);
        badgeRow.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams badgeRowLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        badgeRowLp.topMargin = dp(6);

        TextView statusBadge = new TextView(this);
        statusBadge.setText(mWorldReadable ? s("status_active") : s("status_inactive"));
        statusBadge.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f);
        statusBadge.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        statusBadge.setTextColor(mWorldReadable ? (mPal.isDark ? 0xFF6CE59A : 0xFF15803D) : accentRed);
        statusBadge.setPadding(dp(10), dp(4), dp(10), dp(4));
        statusBadge.setBackground(makeRoundedBg(
                mWorldReadable ? (mPal.isDark ? 0x2234D399 : 0x1A16A34A) : 0x22D71921,
                0, dp(999)));
        badgeRow.addView(statusBadge);

        TextView verBadge = new TextView(this);
        verBadge.setText("v" + getVersionName());
        verBadge.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f);
        verBadge.setTypeface(Typeface.MONOSPACE);
        verBadge.setTextColor(mPal.textSecondary);
        verBadge.setPadding(dp(8), dp(4), dp(8), dp(4));
        LinearLayout.LayoutParams verLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        verLp.setMarginStart(dp(6));
        badgeRow.addView(verBadge, verLp);

        titleCol.addView(badgeRow, badgeRowLp);
        header.addView(titleCol, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        return header;
    }

    // ==================== TAB 1: BUILT-IN LIVE ICON GENERATOR ====================

    private void buildIconsTab(LinearLayout root) {
        // 1. Live Frosted Preview Card
        addSectionTitle(root, s("ic_preview_title"));
        LinearLayout previewCard = new LinearLayout(this);
        previewCard.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable previewBg = new GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                mPal.isDark
                        ? new int[]{0xFF1A2232, 0xFF2B1E2E, 0xFF19272B}
                        : new int[]{0xFFD7E2F0, 0xFFE9DCE8, 0xFFD2E5E2}
        );
        previewBg.setCornerRadius(dp(24));
        previewBg.setStroke(Math.max(1, dp(1)), mPal.cardBorder);
        previewCard.setBackground(previewBg);
        previewCard.setPadding(dp(16), dp(20), dp(16), dp(20));

        mPreviewIconsRow = new LinearLayout(this);
        mPreviewIconsRow.setOrientation(LinearLayout.HORIZONTAL);
        mPreviewIconsRow.setGravity(Gravity.CENTER);
        previewCard.addView(mPreviewIconsRow, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        root.addView(previewCard);

        loadPreviewAppsAndRender();

        // 2. Built-in Icon Generator Master Switch
        addSectionTitle(root, s("ic_gen_sec"));
        LinearLayout masterCard = createCard();
        addCustomSwitchRow(masterCard, s("ic_gen_enable_t"), s("ic_gen_enable_s"),
                mPrefs.getBoolean(BlurPrefs.KEY_ICON_GEN_ENABLED, true),
                new CompoundButton.OnCheckedChangeListener() {
                    @Override
                    public void onCheckedChanged(CompoundButton buttonView, boolean isChecked) {
                        mPrefs.edit().putBoolean(BlurPrefs.KEY_ICON_GEN_ENABLED, isChecked).commit();
                        BlurPrefs.broadcastAll(SettingsActivity.this, mPrefs);
                        refreshLivePreviewIcons();
                    }
                });
        root.addView(masterCard);

        // 3. Icon Style Selector (Monochrome Glass vs Color Glass)
        addSectionTitle(root, s("ic_style_sec"));
        String curStyle = mPrefs.getString(BlurPrefs.KEY_ICON_GEN_STYLE, BlurPrefs.ICON_STYLE_MONOCHROME);
        LinearLayout styleCard = createCard();
        addIconStyleRadioRow(styleCard, BlurPrefs.ICON_STYLE_MONOCHROME,
                s("ic_style_mono_t"), s("ic_style_mono_s"), curStyle);
        addDivider(styleCard);
        addIconStyleRadioRow(styleCard, BlurPrefs.ICON_STYLE_COLOR_GLASS,
                s("ic_style_color_t"), s("ic_style_color_s"), curStyle);
        root.addView(styleCard);

        // 4. Fine Tuning Sliders (Glyph Size & Detail Contrast)
        addSectionTitle(root, s("ic_tune_sec"));
        LinearLayout tuneCard = createCard();

        int curScale = mPrefs.getInt(BlurPrefs.KEY_ICON_GEN_SCALE, BlurPrefs.DEFAULT_ICON_GEN_SCALE);
        addSliderRow(tuneCard, s("ic_scale_t"), null, 70, 130, curScale, "%",
                new SliderCallback() {
                    @Override
                    public void onChanged(int value, boolean fromUserDone) {
                        if (fromUserDone) {
                            mPrefs.edit().putInt(BlurPrefs.KEY_ICON_GEN_SCALE, value).commit();
                            BlurPrefs.broadcastAll(SettingsActivity.this, mPrefs);
                        } else {
                            mPrefs.edit().putInt(BlurPrefs.KEY_ICON_GEN_SCALE, value).apply();
                        }
                        refreshLivePreviewIcons();
                    }
                });

        addDivider(tuneCard);

        int curContrast = mPrefs.getInt(BlurPrefs.KEY_ICON_GEN_CONTRAST, BlurPrefs.DEFAULT_ICON_GEN_CONTRAST);
        addSliderRow(tuneCard, s("ic_contrast_t"), s("ic_contrast_s"), 0, 100, curContrast, "%",
                new SliderCallback() {
                    @Override
                    public void onChanged(int value, boolean fromUserDone) {
                        if (fromUserDone) {
                            mPrefs.edit().putInt(BlurPrefs.KEY_ICON_GEN_CONTRAST, value).commit();
                            BlurPrefs.broadcastAll(SettingsActivity.this, mPrefs);
                        } else {
                            mPrefs.edit().putInt(BlurPrefs.KEY_ICON_GEN_CONTRAST, value).apply();
                        }
                        refreshLivePreviewIcons();
                    }
                });
        root.addView(tuneCard);

        // 5. Per-App Customization Card
        addSectionTitle(root, s("ic_perapp_sec"));
        LinearLayout perAppCard = createCard();

        LinearLayout perAppRow = new LinearLayout(this);
        perAppRow.setOrientation(LinearLayout.HORIZONTAL);
        perAppRow.setGravity(Gravity.CENTER_VERTICAL);
        perAppRow.setPadding(dp(18), dp(15), dp(18), dp(15));
        perAppRow.setClickable(true);
        perAppRow.setFocusable(true);
        perAppRow.setBackground(new RippleDrawable(ColorStateList.valueOf(mPal.ripple), null,
                makeRoundedBg(Color.WHITE, 0, dp(20))));

        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);

        TextView t = new TextView(this);
        t.setText(s("ic_perapp_btn"));
        t.setTextColor(mPal.textPrimary);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15.5f);
        t.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        col.addView(t);

        TextView sub = new TextView(this);
        sub.setText(s("ic_perapp_sub"));
        sub.setTextColor(mPal.textSecondary);
        sub.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        sub.setPadding(0, dp(2), 0, 0);
        col.addView(sub);

        perAppRow.addView(col, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        mPerAppCountTv = new TextView(this);
        updatePerAppCountLabel();
        mPerAppCountTv.setTextColor(mPal.accent);
        mPerAppCountTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        mPerAppCountTv.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        perAppRow.addView(mPerAppCountTv);

        perAppRow.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                showPerAppCustomizerDialog();
            }
        });
        perAppCard.addView(perAppRow, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        root.addView(perAppCard);

        // 6. Action Buttons: Refresh Icons & Reset Icon Settings
        LinearLayout actionRow = new LinearLayout(this);
        actionRow.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams actionLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        actionLp.topMargin = dp(18);

        TextView refreshBtn = createPillButton(s("ic_refresh_btn"), new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                LiveIconGenerator.clearCache();
                BlurPrefs.broadcastAll(SettingsActivity.this, mPrefs);
                refreshLivePreviewIcons();
                Toast.makeText(SettingsActivity.this, s("toast_icons_refreshed"), Toast.LENGTH_SHORT).show();
            }
        });
        LinearLayout.LayoutParams r1 = new LinearLayout.LayoutParams(0, dp(46), 1f);
        r1.setMarginEnd(dp(8));
        actionRow.addView(refreshBtn, r1);

        TextView resetBtn = createPillButton(s("ic_reset_btn"), new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                mPrefs.edit()
                        .putBoolean(BlurPrefs.KEY_ICON_GEN_ENABLED, true)
                        .putString(BlurPrefs.KEY_ICON_GEN_STYLE, BlurPrefs.ICON_STYLE_MONOCHROME)
                        .putInt(BlurPrefs.KEY_ICON_GEN_SCALE, BlurPrefs.DEFAULT_ICON_GEN_SCALE)
                        .putInt(BlurPrefs.KEY_ICON_GEN_CONTRAST, BlurPrefs.DEFAULT_ICON_GEN_CONTRAST)
                        .putString(BlurPrefs.KEY_ICON_GEN_OVERRIDES, "")
                        .commit();
                LiveIconGenerator.clearCache();
                BlurPrefs.broadcastAll(SettingsActivity.this, mPrefs);
                Toast.makeText(SettingsActivity.this, s("toast_icons_reset"), Toast.LENGTH_SHORT).show();
                rebuildUi();
            }
        });
        LinearLayout.LayoutParams r2 = new LinearLayout.LayoutParams(0, dp(46), 1f);
        r2.setMarginStart(dp(8));
        actionRow.addView(resetBtn, r2);

        root.addView(actionRow, actionLp);
    }

    private interface SliderCallback {
        void onChanged(int value, boolean fromUserDone);
    }

    private void addIconStyleRadioRow(LinearLayout card, final String styleKey, String title, String subtitle, String currentStyle) {
        boolean selected = styleKey.equals(currentStyle);
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(18), dp(14), dp(18), dp(14));
        row.setClickable(true);
        row.setFocusable(true);
        row.setBackground(new RippleDrawable(ColorStateList.valueOf(mPal.ripple), null,
                makeRoundedBg(Color.WHITE, 0, dp(20))));

        LinearLayout textCol = new LinearLayout(this);
        textCol.setOrientation(LinearLayout.VERTICAL);

        TextView titleTv = new TextView(this);
        titleTv.setText(title);
        titleTv.setTextColor(mPal.textPrimary);
        titleTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15.5f);
        titleTv.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        textCol.addView(titleTv);

        TextView subTv = new TextView(this);
        subTv.setText(subtitle);
        subTv.setTextColor(mPal.textSecondary);
        subTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        subTv.setPadding(0, dp(2), 0, 0);
        textCol.addView(subTv);

        LinearLayout.LayoutParams colLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        colLp.setMarginEnd(dp(12));
        row.addView(textCol, colLp);

        FrameLayout radio = new FrameLayout(this);
        GradientDrawable ring = new GradientDrawable();
        ring.setShape(GradientDrawable.OVAL);
        ring.setColor(Color.TRANSPARENT);
        ring.setStroke(dp(2), selected ? mPal.accent : mPal.radioRingOff);
        radio.setBackground(ring);
        if (selected) {
            View dot = new View(this);
            GradientDrawable dotBg = new GradientDrawable();
            dotBg.setShape(GradientDrawable.OVAL);
            dotBg.setColor(mPal.accent);
            dot.setBackground(dotBg);
            FrameLayout.LayoutParams dotLp = new FrameLayout.LayoutParams(dp(10), dp(10));
            dotLp.gravity = Gravity.CENTER;
            radio.addView(dot, dotLp);
        }
        row.addView(radio, new LinearLayout.LayoutParams(dp(22), dp(22)));

        row.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (!styleKey.equals(mPrefs.getString(BlurPrefs.KEY_ICON_GEN_STYLE, BlurPrefs.ICON_STYLE_MONOCHROME))) {
                    mPrefs.edit().putString(BlurPrefs.KEY_ICON_GEN_STYLE, styleKey).commit();
                    LiveIconGenerator.clearCache();
                    BlurPrefs.broadcastAll(SettingsActivity.this, mPrefs);
                    rebuildUi();
                }
            }
        });
        card.addView(row, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
    }

    private void addSliderRow(LinearLayout card, String title, String subtitle,
                              final int minVal, int maxVal, int curVal, final String suffix,
                              final SliderCallback cb) {
        LinearLayout wrap = new LinearLayout(this);
        wrap.setOrientation(LinearLayout.VERTICAL);
        wrap.setPadding(dp(18), dp(14), dp(18), dp(14));

        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);

        TextView titleTv = new TextView(this);
        titleTv.setText(title);
        titleTv.setTextColor(mPal.textPrimary);
        titleTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15.5f);
        titleTv.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        header.addView(titleTv, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        final TextView valTv = new TextView(this);
        valTv.setText(curVal + suffix);
        valTv.setTextColor(mPal.accent);
        valTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f);
        valTv.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        header.addView(valTv);
        wrap.addView(header);

        if (subtitle != null && !subtitle.isEmpty()) {
            TextView subTv = new TextView(this);
            subTv.setText(subtitle);
            subTv.setTextColor(mPal.textSecondary);
            subTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.2f);
            subTv.setPadding(0, dp(2), 0, 0);
            wrap.addView(subTv);
        }

        SeekBar sb = new SeekBar(this);
        sb.setMax(maxVal - minVal);
        sb.setProgress(Math.max(0, Math.min(maxVal - minVal, curVal - minVal)));
        sb.setProgressTintList(ColorStateList.valueOf(mPal.accent));
        sb.setThumbTintList(ColorStateList.valueOf(mPal.accent));
        sb.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                int v = minVal + progress;
                valTv.setText(v + suffix);
                if (fromUser && cb != null) {
                    cb.onChanged(v, false);
                }
            }

            @Override
            public void onStartTrackingTouch(SeekBar seekBar) {}

            @Override
            public void onStopTrackingTouch(SeekBar seekBar) {
                if (cb != null) {
                    cb.onChanged(minVal + seekBar.getProgress(), true);
                }
            }
        });
        LinearLayout.LayoutParams sbLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        sbLp.topMargin = dp(8);
        wrap.addView(sb, sbLp);

        card.addView(wrap, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
    }

    private void addCustomSwitchRow(LinearLayout card, String title, String subtitle,
                                    boolean checked, final CompoundButton.OnCheckedChangeListener listener) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(18), dp(14), dp(18), dp(14));
        row.setClickable(true);
        row.setFocusable(true);
        row.setBackground(new RippleDrawable(ColorStateList.valueOf(mPal.ripple), null,
                makeRoundedBg(Color.WHITE, 0, dp(20))));

        LinearLayout textCol = new LinearLayout(this);
        textCol.setOrientation(LinearLayout.VERTICAL);

        TextView titleTv = new TextView(this);
        titleTv.setText(title);
        titleTv.setTextColor(mPal.textPrimary);
        titleTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15.5f);
        titleTv.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        textCol.addView(titleTv);

        if (subtitle != null && !subtitle.isEmpty()) {
            TextView subTv = new TextView(this);
            subTv.setText(subtitle);
            subTv.setTextColor(mPal.textSecondary);
            subTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
            subTv.setPadding(0, dp(2), 0, 0);
            textCol.addView(subTv);
        }

        LinearLayout.LayoutParams colLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        colLp.setMarginEnd(dp(12));
        row.addView(textCol, colLp);

        final Switch sw = new Switch(this);
        sw.setChecked(checked);
        styleSwitch(sw);
        sw.setOnCheckedChangeListener(listener);
        row.addView(sw);

        row.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) { sw.toggle(); }
        });

        card.addView(row, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
    }

    private void updatePerAppCountLabel() {
        if (mPerAppCountTv == null) return;
        Map<String, String> ov = LiveIconGenerator.parseOverrides(
                mPrefs.getString(BlurPrefs.KEY_ICON_GEN_OVERRIDES, ""));
        mPerAppCountTv.setText(ov.isEmpty() ? "›" : (ov.size() + " " + s("ic_perapp_count") + " ›"));
    }

    private void loadPreviewAppsAndRender() {
        if (mPreviewApps.isEmpty()) {
            try {
                PackageManager pm = getPackageManager();
                Intent main = new Intent(Intent.ACTION_MAIN, null);
                main.addCategory(Intent.CATEGORY_LAUNCHER);
                List<ResolveInfo> infos = pm.queryIntentActivities(main, 0);
                // Prefer recognizable everyday apps for the 4-icon live preview strip
                String[] preferred = {
                        "com.android.settings",
                        "com.google.android.dialer",
                        "com.android.chrome",
                        "com.google.android.youtube",
                        "com.nothing.camera",
                        "org.telegram.messenger",
                        "com.whatsapp",
                        "com.spotify.music"
                };
                for (String prefPkg : preferred) {
                    if (mPreviewApps.size() >= 4) break;
                    for (ResolveInfo ri : infos) {
                        if (ri.activityInfo != null && prefPkg.equals(ri.activityInfo.packageName)) {
                            ComponentName cn = new ComponentName(ri.activityInfo.packageName, ri.activityInfo.name);
                            mPreviewApps.add(new AppEntry(ri.loadLabel(pm).toString(), ri.activityInfo.packageName, cn));
                            break;
                        }
                    }
                }
                for (ResolveInfo ri : infos) {
                    if (mPreviewApps.size() >= 4) break;
                    if (ri.activityInfo == null) continue;
                    String pkg = ri.activityInfo.packageName;
                    boolean dup = false;
                    for (AppEntry e : mPreviewApps) {
                        if (e.packageName.equals(pkg)) { dup = true; break; }
                    }
                    if (!dup) {
                        ComponentName cn = new ComponentName(pkg, ri.activityInfo.name);
                        mPreviewApps.add(new AppEntry(ri.loadLabel(pm).toString(), pkg, cn));
                    }
                }
            } catch (Throwable ignored) {}
        }
        refreshLivePreviewIcons();
    }

    private void refreshLivePreviewIcons() {
        if (mPreviewIconsRow == null) return;
        mPreviewIconsRow.removeAllViews();

        boolean genEnabled = mPrefs.getBoolean(BlurPrefs.KEY_ICON_GEN_ENABLED, true);
        String globalStyle = mPrefs.getString(BlurPrefs.KEY_ICON_GEN_STYLE, BlurPrefs.ICON_STYLE_MONOCHROME);
        int scale = mPrefs.getInt(BlurPrefs.KEY_ICON_GEN_SCALE, BlurPrefs.DEFAULT_ICON_GEN_SCALE);
        int contrast = mPrefs.getInt(BlurPrefs.KEY_ICON_GEN_CONTRAST, BlurPrefs.DEFAULT_ICON_GEN_CONTRAST);
        Map<String, String> overrides = LiveIconGenerator.parseOverrides(
                mPrefs.getString(BlurPrefs.KEY_ICON_GEN_OVERRIDES, ""));

        for (AppEntry app : mPreviewApps) {
            LinearLayout slot = new LinearLayout(this);
            slot.setOrientation(LinearLayout.VERTICAL);
            slot.setGravity(Gravity.CENTER_HORIZONTAL);

            FrameLayout plate = new FrameLayout(this);
            GradientDrawable glassCircle = new GradientDrawable();
            glassCircle.setShape(GradientDrawable.OVAL);
            glassCircle.setColor(mPal.isDark ? 0x521C1E22 : 0x68FFFFFF);
            glassCircle.setStroke(Math.max(1, dp(1)), mPal.isDark ? 0x33FFFFFF : 0x55FFFFFF);
            plate.setBackground(glassCircle);

            ImageView iv = new ImageView(this);
            iv.setScaleType(ImageView.ScaleType.FIT_CENTER);
            String effStyle = genEnabled
                    ? LiveIconGenerator.resolveEffectiveStyle(app.packageName, globalStyle, overrides)
                    : BlurPrefs.ICON_STYLE_SYSTEM;
            Bitmap bmp = LiveIconGenerator.generatePreviewBitmap(
                    this, app.component, app.packageName, effStyle, scale, contrast, mPal.isDark);
            if (bmp != null) {
                iv.setImageBitmap(bmp);
            }
            plate.addView(iv, new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

            slot.addView(plate, new LinearLayout.LayoutParams(dp(58), dp(58)));

            TextView lbl = new TextView(this);
            lbl.setText(app.label);
            lbl.setMaxLines(1);
            lbl.setEllipsize(android.text.TextUtils.TruncateAt.END);
            lbl.setGravity(Gravity.CENTER);
            lbl.setTextColor(mPal.isDark ? 0xFFE8E8ED : 0xFF1F2329);
            lbl.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
            lbl.setPadding(dp(4), dp(6), dp(4), 0);
            slot.addView(lbl, new LinearLayout.LayoutParams(dp(72), ViewGroup.LayoutParams.WRAP_CONTENT));

            mPreviewIconsRow.addView(slot, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        }
    }

    private String labelForIconMode(String mode) {
        if (BlurPrefs.ICON_STYLE_MONOCHROME.equals(mode)) return s("ic_mode_mono");
        if (BlurPrefs.ICON_STYLE_COLOR_GLASS.equals(mode)) return s("ic_mode_color");
        if (BlurPrefs.ICON_STYLE_SYSTEM.equals(mode)) return s("ic_mode_system");
        return s("ic_mode_default");
    }

    private String nextIconMode(String current) {
        if (current == null || BlurPrefs.ICON_STYLE_DEFAULT.equals(current)) return BlurPrefs.ICON_STYLE_MONOCHROME;
        if (BlurPrefs.ICON_STYLE_MONOCHROME.equals(current)) return BlurPrefs.ICON_STYLE_COLOR_GLASS;
        if (BlurPrefs.ICON_STYLE_COLOR_GLASS.equals(current)) return BlurPrefs.ICON_STYLE_SYSTEM;
        return BlurPrefs.ICON_STYLE_DEFAULT;
    }

    private void showPerAppCustomizerDialog() {
        if (mPerAppDialog != null && mPerAppDialog.isShowing()) {
            mPerAppDialog.dismiss();
        }

        LinearLayout container = new LinearLayout(this);
        container.setOrientation(LinearLayout.VERTICAL);
        container.setBackgroundColor(mPal.cardBg);
        container.setPadding(dp(16), dp(14), dp(16), dp(12));

        final EditText search = new EditText(this);
        search.setHint(s("ic_perapp_search"));
        search.setHintTextColor(mPal.textSecondary);
        search.setTextColor(mPal.textPrimary);
        search.setSingleLine(true);
        search.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14.5f);
        search.setPadding(dp(14), dp(10), dp(14), dp(10));
        search.setBackground(makeRoundedBg(mPal.btnBg, mPal.cardBorder, dp(14)));
        LinearLayout.LayoutParams searchLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        searchLp.bottomMargin = dp(10);
        container.addView(search, searchLp);

        ScrollView scroll = new ScrollView(this);
        final LinearLayout listLayout = new LinearLayout(this);
        listLayout.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(listLayout, new ScrollView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        container.addView(scroll, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(420)));

        TextView loadingTv = new TextView(this);
        loadingTv.setText(s("ic_perapp_loading"));
        loadingTv.setTextColor(mPal.textSecondary);
        loadingTv.setGravity(Gravity.CENTER);
        loadingTv.setPadding(0, dp(32), 0, dp(32));
        listLayout.addView(loadingTv);

        AlertDialog.Builder b = new AlertDialog.Builder(this,
                mPal.isDark ? android.R.style.Theme_DeviceDefault_Dialog_Alert
                        : android.R.style.Theme_DeviceDefault_Light_Dialog_Alert);
        b.setTitle(s("ic_perapp_btn"));
        b.setView(container);
        b.setPositiveButton(android.R.string.ok, null);
        mPerAppDialog = b.create();
        mPerAppDialog.show();

        final Map<String, String> overrides = LiveIconGenerator.parseOverrides(
                mPrefs.getString(BlurPrefs.KEY_ICON_GEN_OVERRIDES, ""));
        final String globalStyle = mPrefs.getString(BlurPrefs.KEY_ICON_GEN_STYLE, BlurPrefs.ICON_STYLE_MONOCHROME);
        final int scale = mPrefs.getInt(BlurPrefs.KEY_ICON_GEN_SCALE, BlurPrefs.DEFAULT_ICON_GEN_SCALE);
        final int contrast = mPrefs.getInt(BlurPrefs.KEY_ICON_GEN_CONTRAST, BlurPrefs.DEFAULT_ICON_GEN_CONTRAST);
        final List<AppEntry> allApps = new ArrayList<>();

        new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    PackageManager pm = getPackageManager();
                    Intent main = new Intent(Intent.ACTION_MAIN, null);
                    main.addCategory(Intent.CATEGORY_LAUNCHER);
                    List<ResolveInfo> infos = pm.queryIntentActivities(main, 0);
                    Map<String, AppEntry> dedup = new LinkedHashMap<>();
                    for (ResolveInfo ri : infos) {
                        if (ri.activityInfo == null) continue;
                        String pkg = ri.activityInfo.packageName;
                        if (dedup.containsKey(pkg)) continue;
                        String lbl = ri.loadLabel(pm).toString();
                        ComponentName cn = new ComponentName(pkg, ri.activityInfo.name);
                        dedup.put(pkg, new AppEntry(lbl, pkg, cn));
                    }
                    allApps.addAll(dedup.values());
                    Collections.sort(allApps, new Comparator<AppEntry>() {
                        @Override
                        public int compare(AppEntry a, AppEntry b) {
                            return a.label.compareToIgnoreCase(b.label);
                        }
                    });
                } catch (Throwable ignored) {}

                new Handler(Looper.getMainLooper()).post(new Runnable() {
                    @Override
                    public void run() {
                        if (mPerAppDialog == null || !mPerAppDialog.isShowing()) return;
                        populatePerAppList(listLayout, allApps, "", overrides, globalStyle, scale, contrast);
                        search.addTextChangedListener(new TextWatcher() {
                            @Override
                            public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
                            @Override
                            public void onTextChanged(CharSequence s, int start, int before, int count) {
                                populatePerAppList(listLayout, allApps, s.toString(), overrides, globalStyle, scale, contrast);
                            }
                            @Override
                            public void afterTextChanged(Editable s) {}
                        });
                    }
                });
            }
        }).start();
    }

    private void populatePerAppList(
            LinearLayout listLayout,
            List<AppEntry> allApps,
            String query,
            final Map<String, String> overrides,
            final String globalStyle,
            final int scale,
            final int contrast
    ) {
        listLayout.removeAllViews();
        String q = (query == null) ? "" : query.trim().toLowerCase(Locale.US);
        int shown = 0;

        for (final AppEntry app : allApps) {
            if (!q.isEmpty()
                    && !app.label.toLowerCase(Locale.US).contains(q)
                    && !app.packageName.toLowerCase(Locale.US).contains(q)) {
                continue;
            }
            if (shown >= 80 && q.isEmpty()) {
                // Keep dialog snappy when unfiltered; typing in search finds any app immediately
                break;
            }
            shown++;

            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(dp(8), dp(10), dp(8), dp(10));
            row.setClickable(true);
            row.setFocusable(true);
            row.setBackground(new RippleDrawable(ColorStateList.valueOf(mPal.ripple), null,
                    makeRoundedBg(Color.WHITE, 0, dp(14))));

            FrameLayout iconFrame = new FrameLayout(this);
            GradientDrawable circle = new GradientDrawable();
            circle.setShape(GradientDrawable.OVAL);
            circle.setColor(mPal.isDark ? 0x4422252A : 0x55DCE2EC);
            iconFrame.setBackground(circle);

            final ImageView iv = new ImageView(this);
            iv.setScaleType(ImageView.ScaleType.FIT_CENTER);
            String curOverride = overrides.get(app.packageName);
            String eff = LiveIconGenerator.resolveEffectiveStyle(app.packageName, globalStyle, overrides);
            Bitmap bmp = LiveIconGenerator.generatePreviewBitmap(
                    this, app.component, app.packageName, eff, scale, contrast, mPal.isDark);
            if (bmp != null) iv.setImageBitmap(bmp);
            iconFrame.addView(iv, new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
            LinearLayout.LayoutParams iLp = new LinearLayout.LayoutParams(dp(40), dp(40));
            iLp.setMarginEnd(dp(12));
            row.addView(iconFrame, iLp);

            LinearLayout txt = new LinearLayout(this);
            txt.setOrientation(LinearLayout.VERTICAL);

            TextView nameTv = new TextView(this);
            nameTv.setText(app.label);
            nameTv.setTextColor(mPal.textPrimary);
            nameTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
            nameTv.setMaxLines(1);
            nameTv.setEllipsize(android.text.TextUtils.TruncateAt.END);
            txt.addView(nameTv);

            TextView pkgTv = new TextView(this);
            pkgTv.setText(app.packageName);
            pkgTv.setTextColor(mPal.textSecondary);
            pkgTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
            pkgTv.setMaxLines(1);
            pkgTv.setEllipsize(android.text.TextUtils.TruncateAt.END);
            txt.addView(pkgTv);

            row.addView(txt, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

            final TextView modePill = new TextView(this);
            String modeKey = (curOverride != null) ? curOverride : BlurPrefs.ICON_STYLE_DEFAULT;
            modePill.setText(labelForIconMode(modeKey));
            modePill.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
            modePill.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
            modePill.setTextColor(BlurPrefs.ICON_STYLE_DEFAULT.equals(modeKey) ? mPal.textSecondary : mPal.accent);
            modePill.setPadding(dp(10), dp(5), dp(10), dp(5));
            modePill.setBackground(makeRoundedBg(mPal.btnBg, 0, dp(999)));
            LinearLayout.LayoutParams pLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            pLp.setMarginStart(dp(8));
            row.addView(modePill, pLp);

            row.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    String prev = overrides.get(app.packageName);
                    String next = nextIconMode(prev);
                    if (BlurPrefs.ICON_STYLE_DEFAULT.equals(next)) {
                        overrides.remove(app.packageName);
                    } else {
                        overrides.put(app.packageName, next);
                    }
                    String serialized = LiveIconGenerator.serializeOverrides(overrides);
                    mPrefs.edit().putString(BlurPrefs.KEY_ICON_GEN_OVERRIDES, serialized).commit();
                    BlurPrefs.broadcastAll(SettingsActivity.this, mPrefs);

                    modePill.setText(labelForIconMode(next));
                    modePill.setTextColor(BlurPrefs.ICON_STYLE_DEFAULT.equals(next) ? mPal.textSecondary : mPal.accent);

                    String newEff = LiveIconGenerator.resolveEffectiveStyle(app.packageName, globalStyle, overrides);
                    Bitmap nb = LiveIconGenerator.generatePreviewBitmap(
                            SettingsActivity.this, app.component, app.packageName, newEff, scale, contrast, mPal.isDark);
                    if (nb != null) iv.setImageBitmap(nb);
                    updatePerAppCountLabel();
                    refreshLivePreviewIcons();
                }
            });

            listLayout.addView(row, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        }
    }

    // ==================== TAB 2: APP SETTINGS (THEME & LANGUAGE) ====================

    private void buildSettingsTab(LinearLayout root) {
        String curTheme = mPrefs.getString(BlurPrefs.KEY_APP_THEME, BlurPrefs.THEME_SYSTEM);

        // 1. Theme section
        addSectionTitle(root, s("sec_theme"));
        LinearLayout themeCard = createCard();

        addThemeRadioRow(themeCard, BlurPrefs.THEME_SYSTEM, s("theme_system"), s("theme_system_s"), curTheme);
        addDivider(themeCard);
        addThemeRadioRow(themeCard, BlurPrefs.THEME_LIGHT, s("theme_light"), s("theme_light_s"), curTheme);
        addDivider(themeCard);
        addThemeRadioRow(themeCard, BlurPrefs.THEME_DARK, s("theme_dark"), s("theme_dark_s"), curTheme);
        if (BlurPrefs.THEME_DARK.equals(curTheme)) {
            addDivider(themeCard);
            addAppSwitchRow(themeCard, BlurPrefs.KEY_DARK_AMOLED, false, s("amoled_mode_t"), s("amoled_mode_s"));
        }
        addDivider(themeCard);
        addThemeRadioRow(themeCard, BlurPrefs.THEME_MATERIAL, s("theme_material"), s("theme_material_s"), curTheme);
        if (BlurPrefs.THEME_MATERIAL.equals(curTheme)) {
            addDivider(themeCard);
            addAppSwitchRow(themeCard, BlurPrefs.KEY_MATERIAL_AMOLED, false, s("mat_amoled_t"), s("mat_amoled_s"));
        }
        root.addView(themeCard);

        // 2. Language section
        addSectionTitle(root, s("sec_language"));
        LinearLayout langCard = createCard();
        String curLangPref = mPrefs.getString(BlurPrefs.KEY_APP_LANGUAGE, BlurPrefs.LANG_SYSTEM);
        String curLangLabel = AppStrings.displayNameForCode(mLang, curLangPref);
        addClickableRow(langCard, s("lang_row_t"), curLangLabel, "›", new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                showLanguageDialog();
            }
        });
        root.addView(langCard);

        // 2b. Backup & Restore section
        addSectionTitle(root, s("sec_backup"));
        LinearLayout backupCard = createCard();
        addClickableRow(backupCard, s("backup_export_t"), s("backup_export_s"), "›", new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                startExportBackup();
            }
        });
        addDivider(backupCard);
        addClickableRow(backupCard, s("backup_import_t"), s("backup_import_s"), "›", new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                startImportBackup();
            }
        });
        root.addView(backupCard);

        // 3. About section
        addSectionTitle(root, s("sec_about"));
        LinearLayout aboutCard = createCard();
        LinearLayout aboutRow = new LinearLayout(this);
        aboutRow.setOrientation(LinearLayout.VERTICAL);
        aboutRow.setPadding(dp(18), dp(16), dp(18), dp(16));

        TextView nameTv = new TextView(this);
        nameTv.setText("NothingLayer  v" + getVersionName());
        nameTv.setTextColor(mPal.textPrimary);
        nameTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        nameTv.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        aboutRow.addView(nameTv);

        TextView descTv = new TextView(this);
        descTv.setText(s("about_desc"));
        descTv.setTextColor(mPal.textSecondary);
        descTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        dlp.topMargin = dp(4);
        aboutRow.addView(descTv, dlp);

        aboutCard.addView(aboutRow);

        addDivider(aboutCard);
        LinearLayout updRow = new LinearLayout(this);
        updRow.setOrientation(LinearLayout.HORIZONTAL);
        updRow.setGravity(Gravity.CENTER_VERTICAL);
        updRow.setPadding(dp(18), dp(15), dp(18), dp(15));
        updRow.setClickable(true);
        updRow.setFocusable(true);
        updRow.setBackground(new RippleDrawable(ColorStateList.valueOf(mPal.ripple), null, null));

        LinearLayout updTextCol = new LinearLayout(this);
        updTextCol.setOrientation(LinearLayout.VERTICAL);

        TextView updTitle = new TextView(this);
        updTitle.setText(s("upd_row_t"));
        updTitle.setTextColor(mPal.textPrimary);
        updTitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15.5f);
        updTitle.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        updTextCol.addView(updTitle);

        mUpdateSubTv = new TextView(this);
        mUpdateSubTv.setText(s("upd_row_s"));
        mUpdateSubTv.setTextColor(mPal.textSecondary);
        mUpdateSubTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f);
        LinearLayout.LayoutParams uSubLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        uSubLp.topMargin = dp(2);
        updTextCol.addView(mUpdateSubTv, uSubLp);

        updRow.addView(updTextCol, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        mUpdateRowDot = createRedDot(dp(7));
        LinearLayout.LayoutParams uDotLp = new LinearLayout.LayoutParams(dp(7), dp(7));
        uDotLp.setMarginEnd(dp(10));
        updRow.addView(mUpdateRowDot, uDotLp);

        TextView updArrow = new TextView(this);
        updArrow.setText("›");
        updArrow.setTextColor(mPal.textSecondary);
        updArrow.setTextSize(TypedValue.COMPLEX_UNIT_SP, 22);
        updRow.addView(updArrow);

        updRow.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                openUpdateSheet();
            }
        });
        aboutCard.addView(updRow, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        root.addView(aboutCard);
        updateBadgeVisuals();
    }

    private void openUpdateSheet() {
        if (isFinishing() || isDestroyed()) return;
        if (mUpdateDialog != null && mUpdateDialog.isShowing()) {
            try { mUpdateDialog.dismiss(); } catch (Throwable ignored) {}
            mUpdateDialog = null;
        }

        final Dialog dialog = new Dialog(this, android.R.style.Theme_Translucent_NoTitleBar);
        mUpdateDialog = dialog;
        dialog.setOnDismissListener(new DialogInterface.OnDismissListener() {
            @Override
            public void onDismiss(DialogInterface d) {
                if (mUpdateDialog == dialog) mUpdateDialog = null;
            }
        });
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);

        final FrameLayout rootContainer = new FrameLayout(this);

        final View scrim = new View(this);
        scrim.setBackgroundColor(0x99000000);
        scrim.setAlpha(0f);
        rootContainer.addView(scrim, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        final LinearLayout sheet = new LinearLayout(this);
        sheet.setOrientation(LinearLayout.VERTICAL);
        sheet.setPadding(dp(18), dp(12), dp(18), dp(18));
        sheet.setClickable(true);
        sheet.setFocusable(true);
        GradientDrawable sheetBg = new GradientDrawable();
        sheetBg.setShape(GradientDrawable.RECTANGLE);
        float rTop = dp(28);
        sheetBg.setCornerRadii(new float[]{rTop, rTop, rTop, rTop, 0f, 0f, 0f, 0f});
        sheetBg.setColor(mPal.bg);
        sheet.setBackground(sheetBg);
        rootContainer.addView(sheet, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM));

        rootContainer.setOnApplyWindowInsetsListener(new View.OnApplyWindowInsetsListener() {
            @Override
            public WindowInsets onApplyWindowInsets(View v, WindowInsets insets) {
                int bottom = (Build.VERSION.SDK_INT >= 30)
                        ? insets.getInsets(WindowInsets.Type.systemBars()).bottom
                        : insets.getSystemWindowInsetBottom();
                sheet.setPadding(dp(18), dp(12), dp(18), dp(18) + bottom);
                return insets;
            }
        });

        final boolean[] isDismissing = new boolean[]{false};
        final boolean[] isDownloading = new boolean[]{false};
        final Runnable dismissAnimated = new Runnable() {
            @Override
            public void run() {
                if (isDismissing[0] || isDownloading[0]) return;
                isDismissing[0] = true;
                float h = (sheet.getHeight() > 0) ? sheet.getHeight() : dp(420);
                PathInterpolator outInterp = new PathInterpolator(0.4f, 0f, 1f, 1f);
                scrim.animate().alpha(0f).setDuration(200L).setInterpolator(outInterp).start();
                sheet.animate().translationY(h).withLayer().setDuration(200L).setInterpolator(outInterp)
                        .withEndAction(new Runnable() {
                            @Override
                            public void run() {
                                if (!isFinishing() && !isDestroyed() && dialog.isShowing()) {
                                    try { dialog.dismiss(); } catch (Throwable ignored) {}
                                }
                            }
                        }).start();
            }
        };

        scrim.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) { dismissAnimated.run(); }
        });
        dialog.setOnKeyListener(new DialogInterface.OnKeyListener() {
            @Override
            public boolean onKey(DialogInterface d, int keyCode, KeyEvent event) {
                if (keyCode == KeyEvent.KEYCODE_BACK && event.getAction() == KeyEvent.ACTION_UP) {
                    dismissAnimated.run();
                    return true;
                }
                return false;
            }
        });

        // Drag zone (pill handle + title + current version badge)
        LinearLayout dragZone = new LinearLayout(this);
        dragZone.setOrientation(LinearLayout.VERTICAL);

        View handle = new View(this);
        GradientDrawable handleBg = new GradientDrawable();
        handleBg.setShape(GradientDrawable.RECTANGLE);
        handleBg.setCornerRadius(dp(99));
        handleBg.setColor(mPal.cardBorder);
        handle.setBackground(handleBg);
        LinearLayout.LayoutParams handleLp = new LinearLayout.LayoutParams(dp(40), dp(4));
        handleLp.gravity = Gravity.CENTER_HORIZONTAL;
        handleLp.bottomMargin = dp(14);
        dragZone.addView(handle, handleLp);

        LinearLayout headerRow = new LinearLayout(this);
        headerRow.setOrientation(LinearLayout.HORIZONTAL);
        headerRow.setGravity(Gravity.CENTER_VERTICAL);
        headerRow.setPadding(dp(4), dp(2), dp(4), dp(14));

        TextView titleTv = new TextView(this);
        titleTv.setText(s("upd_row_t"));
        titleTv.setTextColor(mPal.textPrimary);
        titleTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 20f);
        titleTv.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        headerRow.addView(titleTv, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        final String curVer = getVersionName();
        TextView verBadge = new TextView(this);
        verBadge.setText("v" + curVer);
        verBadge.setTextColor(mPal.textSecondary);
        verBadge.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        verBadge.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        verBadge.setPadding(dp(10), dp(4), dp(10), dp(4));
        verBadge.setBackground(makeRoundedBg(mPal.btnBg, mPal.cardBorder, dp(99)));
        headerRow.addView(verBadge);

        dragZone.addView(headerRow, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        sheet.addView(dragZone, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        // Interactive drag-to-dismiss on dragZone
        final float[] dragState = new float[2];
        final android.view.VelocityTracker[] vtHolder = new android.view.VelocityTracker[1];
        dragZone.setOnTouchListener(new View.OnTouchListener() {
            @Override
            public boolean onTouch(View v, MotionEvent ev) {
                if (isDownloading[0]) return false;
                switch (ev.getActionMasked()) {
                    case MotionEvent.ACTION_DOWN:
                        dragState[0] = ev.getRawY();
                        dragState[1] = sheet.getTranslationY();
                        if (vtHolder[0] != null) vtHolder[0].recycle();
                        vtHolder[0] = android.view.VelocityTracker.obtain();
                        vtHolder[0].addMovement(ev);
                        return true;
                    case MotionEvent.ACTION_MOVE:
                        if (vtHolder[0] != null) vtHolder[0].addMovement(ev);
                        float nextY = Math.max(0f, dragState[1] + (ev.getRawY() - dragState[0]));
                        sheet.setTranslationY(nextY);
                        float h = Math.max(1f, sheet.getHeight());
                        scrim.setAlpha(Math.max(0f, Math.min(1f, 1f - nextY / h)));
                        return true;
                    case MotionEvent.ACTION_UP:
                    case MotionEvent.ACTION_CANCEL:
                        float vy = 0f;
                        if (vtHolder[0] != null) {
                            vtHolder[0].addMovement(ev);
                            vtHolder[0].computeCurrentVelocity(1000);
                            vy = vtHolder[0].getYVelocity();
                            vtHolder[0].recycle();
                            vtHolder[0] = null;
                        }
                        float sh = Math.max(dp(300), sheet.getHeight());
                        if (sheet.getTranslationY() > sh * 0.25f || vy > 1100f) {
                            dismissAnimated.run();
                        } else {
                            scrim.animate().alpha(1f).setDuration(200L).start();
                            sheet.animate().translationY(0f).withLayer().setDuration(220L)
                                    .setInterpolator(new PathInterpolator(0f, 0f, 0.2f, 1f)).start();
                        }
                        return true;
                }
                return false;
            }
        });

        // Status card inside the sheet
        LinearLayout statusCard = createCard();
        LinearLayout statusInner = new LinearLayout(this);
        statusInner.setOrientation(LinearLayout.VERTICAL);
        statusInner.setPadding(dp(18), dp(16), dp(18), dp(16));

        final TextView statusTitleTv = new TextView(this);
        statusTitleTv.setText("NothingLayer  v" + curVer);
        statusTitleTv.setTextColor(mPal.textPrimary);
        statusTitleTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15.5f);
        statusTitleTv.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        statusInner.addView(statusTitleTv);

        final TextView statusSubTv = new TextView(this);
        statusSubTv.setText(s("upd_row_s"));
        statusSubTv.setTextColor(mPal.textSecondary);
        statusSubTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f);
        LinearLayout.LayoutParams sSubLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        sSubLp.topMargin = dp(4);
        statusInner.addView(statusSubTv, sSubLp);

        final android.widget.ProgressBar pb = new android.widget.ProgressBar(
                this, null, android.R.attr.progressBarStyleHorizontal);
        pb.setMax(100);
        pb.setProgress(0);
        pb.setVisibility(View.GONE);
        LinearLayout.LayoutParams pbLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        pbLp.topMargin = dp(12);
        statusInner.addView(pb, pbLp);

        statusCard.addView(statusInner);
        sheet.addView(statusCard, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        // Changelog card (revealed smoothly when an update is found)
        final LinearLayout notesCard = createCard();
        notesCard.setVisibility(View.GONE);
        ScrollView notesScroll = new ScrollView(this);
        notesScroll.setVerticalScrollBarEnabled(true);
        final TextView notesTv = new TextView(this);
        notesTv.setTextColor(mPal.textPrimary);
        notesTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f);
        notesTv.setLineSpacing(dp(3), 1f);
        notesTv.setPadding(dp(18), dp(14), dp(18), dp(14));
        notesScroll.addView(notesTv, new ScrollView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        notesCard.addView(notesScroll, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        LinearLayout.LayoutParams notesCardLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        notesCardLp.topMargin = dp(12);
        sheet.addView(notesCard, notesCardLp);

        // Action buttons
        final UpdateChecker.ReleaseInfo[] foundRelease = new UpdateChecker.ReleaseInfo[1];

        final TextView installBtn = new TextView(this);
        installBtn.setText(s("upd_btn_install"));
        installBtn.setGravity(Gravity.CENTER);
        installBtn.setTextColor(mPal.navTextActive);
        installBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14.5f);
        installBtn.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        installBtn.setPadding(dp(16), dp(14), dp(16), dp(14));
        installBtn.setClickable(true);
        installBtn.setFocusable(true);
        installBtn.setBackground(new RippleDrawable(
                ColorStateList.valueOf(mPal.ripple),
                makeRoundedBg(mPal.accent, 0, dp(16)), null));
        installBtn.setVisibility(View.GONE);
        LinearLayout.LayoutParams instLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        instLp.topMargin = dp(14);
        sheet.addView(installBtn, instLp);

        final TextView checkBtn = new TextView(this);
        checkBtn.setText(s("upd_row_t"));
        checkBtn.setGravity(Gravity.CENTER);
        checkBtn.setTextColor(mPal.textPrimary);
        checkBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14.5f);
        checkBtn.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        checkBtn.setPadding(dp(16), dp(14), dp(16), dp(14));
        checkBtn.setClickable(true);
        checkBtn.setFocusable(true);
        checkBtn.setBackground(new RippleDrawable(
                ColorStateList.valueOf(mPal.ripple),
                makeRoundedBg(mPal.btnBg, mPal.cardBorder, dp(16)), null));
        LinearLayout.LayoutParams chkLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        chkLp.topMargin = dp(10);
        sheet.addView(checkBtn, chkLp);

        checkBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (mUpdateBusy) return;
                mUpdateBusy = true;
                checkBtn.setEnabled(false);
                checkBtn.setAlpha(0.55f);
                installBtn.setVisibility(View.GONE);
                notesCard.setVisibility(View.GONE);
                pb.setVisibility(View.VISIBLE);
                pb.setIndeterminate(true);
                statusSubTv.setText(s("upd_checking"));
                if (mUpdateSubTv != null) mUpdateSubTv.setText(s("upd_checking"));

                UpdateChecker.checkLatest(curVer, new UpdateChecker.CheckCallback() {
                    @Override
                    public void onUpToDate(final String latestTag) {
                        runOnUiThread(new Runnable() {
                            @Override
                            public void run() {
                                mUpdateBusy = false;
                                if (isFinishing() || isDestroyed()) return;
                                checkBtn.setEnabled(true);
                                checkBtn.setAlpha(1f);
                                pb.setVisibility(View.GONE);
                                String msg = s("upd_up_to_date") + " (v" + curVer + ")";
                                statusTitleTv.setText("NothingLayer  v" + curVer);
                                statusSubTv.setText(msg);
                                if (mUpdateSubTv != null) mUpdateSubTv.setText(msg);
                                mPrefs.edit()
                                        .putLong(PREF_LAST_UPD_CHECK, System.currentTimeMillis())
                                        .remove(PREF_AVAIL_UPD_TAG)
                                        .apply();
                                updateBadgeVisuals();
                            }
                        });
                    }

                    @Override
                    public void onUpdateAvailable(final UpdateChecker.ReleaseInfo info) {
                        runOnUiThread(new Runnable() {
                            @Override
                            public void run() {
                                mUpdateBusy = false;
                                if (isFinishing() || isDestroyed()) return;
                                foundRelease[0] = info;
                                checkBtn.setEnabled(true);
                                checkBtn.setAlpha(1f);
                                pb.setVisibility(View.GONE);
                                String avail = s("upd_avail_title") + info.tagName;
                                statusTitleTv.setText(avail);
                                statusSubTv.setText("v" + curVer + "  →  " + info.tagName);
                                if (mUpdateSubTv != null) mUpdateSubTv.setText(avail);
                                mPrefs.edit()
                                        .putLong(PREF_LAST_UPD_CHECK, System.currentTimeMillis())
                                        .putString(PREF_AVAIL_UPD_TAG, info.tagName)
                                        .apply();
                                updateBadgeVisuals();

                                String localizedNotes = UpdateChecker.extractLocalizedNotes(info.notes, mLang);
                                notesTv.setText((localizedNotes != null && !localizedNotes.isEmpty())
                                        ? localizedNotes : s("upd_no_notes"));
                                int maxNotesH = Math.round(getResources().getDisplayMetrics().heightPixels * 0.34f);
                                notesCard.getLayoutParams().height = ViewGroup.LayoutParams.WRAP_CONTENT;
                                notesCard.setAlpha(0f);
                                notesCard.setTranslationY(dp(10));
                                notesCard.setVisibility(View.VISIBLE);
                                notesCard.animate().alpha(1f).translationY(0f).setDuration(220L)
                                        .setInterpolator(new PathInterpolator(0f, 0f, 0.2f, 1f)).start();
                                notesCard.post(new Runnable() {
                                    @Override
                                    public void run() {
                                        if (notesCard.getHeight() > maxNotesH) {
                                            notesCard.getLayoutParams().height = maxNotesH;
                                            notesCard.requestLayout();
                                        }
                                    }
                                });

                                installBtn.setAlpha(0f);
                                installBtn.setTranslationY(dp(10));
                                installBtn.setVisibility(View.VISIBLE);
                                installBtn.animate().alpha(1f).translationY(0f).setDuration(240L)
                                        .setInterpolator(new PathInterpolator(0f, 0f, 0.2f, 1f)).start();
                            }
                        });
                    }

                    @Override
                    public void onError(final String message) {
                        runOnUiThread(new Runnable() {
                            @Override
                            public void run() {
                                mUpdateBusy = false;
                                if (isFinishing() || isDestroyed()) return;
                                checkBtn.setEnabled(true);
                                checkBtn.setAlpha(1f);
                                pb.setVisibility(View.GONE);
                                String msg = s("upd_err_net") + message;
                                statusSubTv.setText(msg);
                                if (mUpdateSubTv != null) mUpdateSubTv.setText(msg);
                            }
                        });
                    }
                });
            }
        });

        installBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                final UpdateChecker.ReleaseInfo info = foundRelease[0];
                if (mUpdateBusy || info == null) return;
                if (info.apkUrl == null || info.apkUrl.isEmpty()) {
                    Toast.makeText(SettingsActivity.this, s("upd_no_apk"), Toast.LENGTH_LONG).show();
                    return;
                }
                mUpdateBusy = true;
                isDownloading[0] = true;
                installBtn.setEnabled(false);
                installBtn.setAlpha(0.55f);
                checkBtn.setEnabled(false);
                checkBtn.setAlpha(0.55f);
                pb.setVisibility(View.VISIBLE);
                pb.setIndeterminate(false);
                pb.setProgress(0);
                statusSubTv.setText(s("upd_downloading") + " 0%");

                UpdateChecker.downloadAndInstall(getApplicationContext(), info, new UpdateChecker.DownloadCallback() {
                    @Override
                    public void onProgress(final int percent, final long downloaded, final long total) {
                        runOnUiThread(new Runnable() {
                            @Override
                            public void run() {
                                if (isFinishing() || isDestroyed()) return;
                                if (percent >= 0) {
                                    pb.setIndeterminate(false);
                                    pb.setProgress(percent);
                                    String txt = s("upd_downloading") + " " + percent + "%";
                                    statusSubTv.setText(txt);
                                    if (mUpdateSubTv != null) mUpdateSubTv.setText(txt);
                                } else {
                                    pb.setIndeterminate(true);
                                    String txt = s("upd_downloading") + " " + (downloaded / 1024L) + " KB";
                                    statusSubTv.setText(txt);
                                    if (mUpdateSubTv != null) mUpdateSubTv.setText(txt);
                                }
                            }
                        });
                    }

                    @Override
                    public void onInstalling() {
                        runOnUiThread(new Runnable() {
                            @Override
                            public void run() {
                                if (isFinishing() || isDestroyed()) return;
                                pb.setIndeterminate(true);
                                statusSubTv.setText(s("upd_installing"));
                                if (mUpdateSubTv != null) mUpdateSubTv.setText(s("upd_installing"));
                            }
                        });
                    }

                    @Override
                    public void onFallbackInstaller() {
                        runOnUiThread(new Runnable() {
                            @Override
                            public void run() {
                                mUpdateBusy = false;
                                isDownloading[0] = false;
                                if (isFinishing() || isDestroyed()) return;
                                pb.setVisibility(View.GONE);
                                installBtn.setEnabled(true);
                                installBtn.setAlpha(1f);
                                checkBtn.setEnabled(true);
                                checkBtn.setAlpha(1f);
                                statusSubTv.setText(s("upd_fallback_installer"));
                                if (mUpdateSubTv != null) mUpdateSubTv.setText(s("upd_fallback_installer"));
                                Toast.makeText(SettingsActivity.this, s("upd_fallback_installer"), Toast.LENGTH_SHORT).show();
                            }
                        });
                    }

                    @Override
                    public void onInstalled() {
                        runOnUiThread(new Runnable() {
                            @Override
                            public void run() {
                                mUpdateBusy = false;
                                isDownloading[0] = false;
                                if (isFinishing() || isDestroyed()) return;
                                pb.setVisibility(View.GONE);
                                statusSubTv.setText(s("upd_installed"));
                                if (mUpdateSubTv != null) mUpdateSubTv.setText(s("upd_installed"));
                                Toast.makeText(SettingsActivity.this, s("upd_installed"), Toast.LENGTH_LONG).show();
                                dismissAnimated.run();
                            }
                        });
                    }

                    @Override
                    public void onError(final String message) {
                        runOnUiThread(new Runnable() {
                            @Override
                            public void run() {
                                mUpdateBusy = false;
                                isDownloading[0] = false;
                                if (isFinishing() || isDestroyed()) return;
                                pb.setVisibility(View.GONE);
                                installBtn.setEnabled(true);
                                installBtn.setAlpha(1f);
                                checkBtn.setEnabled(true);
                                checkBtn.setAlpha(1f);
                                String msg = s("upd_err_install") + message;
                                statusSubTv.setText(msg);
                                if (mUpdateSubTv != null) mUpdateSubTv.setText(msg);
                                Toast.makeText(SettingsActivity.this, msg, Toast.LENGTH_LONG).show();
                            }
                        });
                    }
                });
            }
        });

        sheet.setVisibility(View.INVISIBLE);
        dialog.setContentView(rootContainer);
        Window w = dialog.getWindow();
        if (w != null) {
            w.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
            w.setDimAmount(0f);
            w.addFlags(WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS);
            w.setStatusBarColor(Color.TRANSPARENT);
            w.setNavigationBarColor(Color.TRANSPARENT);
        }
        dialog.show();

        sheet.post(new Runnable() {
            @Override
            public void run() {
                float h = (sheet.getHeight() > 0) ? sheet.getHeight() : dp(360);
                sheet.setTranslationY(h);
                sheet.setVisibility(View.VISIBLE);
                PathInterpolator inInterp = new PathInterpolator(0f, 0f, 0.2f, 1f);
                scrim.animate().alpha(1f).setDuration(250L).setInterpolator(inInterp).start();
                sheet.animate().translationY(0f).withLayer().setDuration(250L).setInterpolator(inInterp).start();
            }
        });
    }

    private void addThemeRadioRow(LinearLayout card, final String themeKey, String title, String subtitle, String curTheme) {
        boolean selected = themeKey.equals(curTheme);
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(18), dp(14), dp(18), dp(14));
        row.setClickable(true);
        row.setFocusable(true);
        row.setBackground(new RippleDrawable(ColorStateList.valueOf(mPal.ripple), null, null));

        LinearLayout textCol = new LinearLayout(this);
        textCol.setOrientation(LinearLayout.VERTICAL);

        TextView titleView = new TextView(this);
        titleView.setText(title);
        titleView.setTextColor(mPal.textPrimary);
        titleView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15.5f);
        titleView.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        textCol.addView(titleView);

        TextView subView = new TextView(this);
        subView.setText(subtitle);
        subView.setTextColor(mPal.textSecondary);
        subView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        LinearLayout.LayoutParams subLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        subLp.topMargin = dp(2);
        textCol.addView(subView, subLp);

        LinearLayout.LayoutParams colLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        colLp.setMarginEnd(dp(12));
        row.addView(textCol, colLp);

        // Custom crisp radio indicator
        LinearLayout radioOuter = new LinearLayout(this);
        radioOuter.setGravity(Gravity.CENTER);
        GradientDrawable ring = new GradientDrawable();
        ring.setShape(GradientDrawable.OVAL);
        ring.setColor(Color.TRANSPARENT);
        ring.setStroke(dp(2), selected ? mPal.accent : mPal.radioRingOff);
        radioOuter.setBackground(ring);

        if (selected) {
            View dot = new View(this);
            GradientDrawable dotBg = new GradientDrawable();
            dotBg.setShape(GradientDrawable.OVAL);
            dotBg.setColor(mPal.accent);
            dot.setBackground(dotBg);
            radioOuter.addView(dot, new LinearLayout.LayoutParams(dp(10), dp(10)));
        }
        row.addView(radioOuter, new LinearLayout.LayoutParams(dp(22), dp(22)));

        row.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                mPrefs.edit().putString(BlurPrefs.KEY_APP_THEME, themeKey).commit();
                rebuildUi();
            }
        });
        card.addView(row, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
    }

    private void addAppSwitchRow(LinearLayout card, final String key, boolean defVal, String title, String subtitle) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPaddingRelative(dp(30), dp(13), dp(16), dp(13));
        row.setClickable(true);
        row.setFocusable(true);
        row.setBackground(new RippleDrawable(ColorStateList.valueOf(mPal.ripple), null, null));

        LinearLayout textCol = new LinearLayout(this);
        textCol.setOrientation(LinearLayout.VERTICAL);

        TextView titleView = new TextView(this);
        titleView.setText(title);
        titleView.setTextColor(mPal.textPrimary);
        titleView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14.5f);
        titleView.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        textCol.addView(titleView);

        TextView subView = new TextView(this);
        subView.setText(subtitle);
        subView.setTextColor(mPal.textSecondary);
        subView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
        LinearLayout.LayoutParams subLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        subLp.topMargin = dp(2);
        textCol.addView(subView, subLp);

        LinearLayout.LayoutParams colLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        colLp.setMarginEnd(dp(12));
        row.addView(textCol, colLp);

        final Switch sw = new Switch(this);
        sw.setChecked(mPrefs.getBoolean(key, defVal));
        styleSwitch(sw);
        sw.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
            @Override
            public void onCheckedChanged(CompoundButton buttonView, boolean isChecked) {
                mPrefs.edit().putBoolean(key, isChecked).commit();
                rebuildUi();
            }
        });
        row.addView(sw);

        row.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) { sw.toggle(); }
        });
        card.addView(row, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
    }

    private void addClickableRow(LinearLayout card, String title, String subtitle, String chevron, View.OnClickListener click) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(18), dp(15), dp(18), dp(15));
        row.setClickable(true);
        row.setFocusable(true);
        row.setBackground(new RippleDrawable(ColorStateList.valueOf(mPal.ripple), null, null));

        LinearLayout textCol = new LinearLayout(this);
        textCol.setOrientation(LinearLayout.VERTICAL);

        TextView titleView = new TextView(this);
        titleView.setText(title);
        titleView.setTextColor(mPal.textPrimary);
        titleView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15.5f);
        titleView.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        textCol.addView(titleView);

        TextView subView = new TextView(this);
        subView.setText(subtitle);
        subView.setTextColor(mPal.textSecondary);
        subView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f);
        LinearLayout.LayoutParams subLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        subLp.topMargin = dp(2);
        textCol.addView(subView, subLp);

        row.addView(textCol, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView arrow = new TextView(this);
        arrow.setText(chevron);
        arrow.setTextColor(mPal.textSecondary);
        arrow.setTextSize(TypedValue.COMPLEX_UNIT_SP, 22);
        row.addView(arrow);

        row.setOnClickListener(click);
        card.addView(row, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
    }

    private void showLanguageDialog() {
        String curCode = mPrefs.getString(BlurPrefs.KEY_APP_LANGUAGE, BlurPrefs.LANG_SYSTEM);
        int checkedIndex = 0;
        String[] labels = new String[AppStrings.LANG_CODES.length];
        for (int i = 0; i < AppStrings.LANG_CODES.length; i++) {
            String code = AppStrings.LANG_CODES[i];
            labels[i] = AppStrings.displayNameForCode(mLang, code);
            if (code.equals(curCode)) checkedIndex = i;
        }
        int dialogTheme = mPal.isDark
                ? android.R.style.Theme_DeviceDefault_Dialog_Alert
                : android.R.style.Theme_DeviceDefault_Light_Dialog_Alert;
        if (mLangDialog != null && mLangDialog.isShowing()) {
            mLangDialog.dismiss();
        }
        mLangDialog = new AlertDialog.Builder(this, dialogTheme)
                .setTitle(s("lang_dialog_title"))
                .setSingleChoiceItems(labels, checkedIndex, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        if (which >= 0 && which < AppStrings.LANG_CODES.length) {
                            mPrefs.edit().putString(BlurPrefs.KEY_APP_LANGUAGE, AppStrings.LANG_CODES[which]).commit();
                            dialog.dismiss();
                            rebuildUi();
                        }
                    }
                })
                .show();
    }

    // ==================== SHARED UI HELPERS ====================

    private String getVersionName() {
        try {
            PackageInfo pi = getPackageManager().getPackageInfo(getPackageName(), 0);
            if (pi != null && pi.versionName != null) return pi.versionName;
        } catch (Throwable ignored) {}
        return "2.0.1";
    }

    private void addSectionTitle(LinearLayout parent, String title) {
        TextView tv = new TextView(this);
        tv.setText(title);
        tv.setTextColor(mPal.textSecondary);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
        tv.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        tv.setLetterSpacing(0.08f);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(18);
        lp.bottomMargin = dp(8);
        lp.setMarginStart(dp(8));
        parent.addView(tv, lp);
    }

    private LinearLayout createCard() {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(makeRoundedBg(mPal.cardBg, mPal.cardBorder, dp(22)));
        card.setClipToOutline(true);
        return card;
    }

    private void addDivider(LinearLayout card) {
        View div = new View(this);
        div.setBackgroundColor(mPal.cardBorder);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, dp(0.75f)));
        lp.leftMargin = dp(18);
        lp.rightMargin = dp(18);
        card.addView(div, lp);
    }

    private void addBlurToggleRow(LinearLayout card, final String key, String title, String subtitle) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(18), dp(15), dp(16), dp(15));
        row.setClickable(true);
        row.setFocusable(true);
        row.setBackground(new RippleDrawable(ColorStateList.valueOf(mPal.ripple), null, null));

        LinearLayout textCol = new LinearLayout(this);
        textCol.setOrientation(LinearLayout.VERTICAL);

        TextView titleView = new TextView(this);
        titleView.setText(title);
        titleView.setTextColor(mPal.textPrimary);
        titleView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15.5f);
        titleView.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        textCol.addView(titleView);

        TextView subView = new TextView(this);
        subView.setText(subtitle);
        subView.setTextColor(mPal.textSecondary);
        subView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        LinearLayout.LayoutParams subLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        subLp.topMargin = dp(2);
        textCol.addView(subView, subLp);

        LinearLayout.LayoutParams colLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        colLp.setMarginEnd(dp(12));
        row.addView(textCol, colLp);

        final Switch sw = new Switch(this);
        sw.setChecked(mPrefs.getBoolean(key, true));
        styleSwitch(sw);
        sw.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
            @Override
            public void onCheckedChanged(CompoundButton buttonView, boolean isChecked) {
                if (mSuppressListeners) return;
                mPrefs.edit().putBoolean(key, isChecked).commit();
                BlurPrefs.broadcastAll(SettingsActivity.this, mPrefs);
            }
        });
        row.addView(sw);
        mSwitches.put(key, sw);

        row.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) { sw.toggle(); }
        });

        card.addView(row, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
    }

    private void styleSwitch(Switch sw) {
        GradientDrawable onTrack = new GradientDrawable();
        onTrack.setShape(GradientDrawable.RECTANGLE);
        onTrack.setCornerRadius(dp(999));
        onTrack.setColor(mPal.switchTrackOn);
        onTrack.setSize(dp(48), dp(28));

        GradientDrawable offTrack = new GradientDrawable();
        offTrack.setShape(GradientDrawable.RECTANGLE);
        offTrack.setCornerRadius(dp(999));
        offTrack.setColor(mPal.switchTrackOff);
        offTrack.setSize(dp(48), dp(28));

        StateListDrawable track = new StateListDrawable();
        track.addState(new int[]{android.R.attr.state_checked}, onTrack);
        track.addState(new int[]{}, offTrack);
        sw.setTrackDrawable(track);

        GradientDrawable onThumb = new GradientDrawable();
        onThumb.setShape(GradientDrawable.OVAL);
        onThumb.setColor(mPal.switchThumbOn);
        onThumb.setStroke(dp(3), Color.TRANSPARENT);
        onThumb.setSize(dp(26), dp(26));

        GradientDrawable offThumb = new GradientDrawable();
        offThumb.setShape(GradientDrawable.OVAL);
        offThumb.setColor(mPal.switchThumbOff);
        offThumb.setStroke(dp(3), Color.TRANSPARENT);
        offThumb.setSize(dp(26), dp(26));

        StateListDrawable thumb = new StateListDrawable();
        thumb.addState(new int[]{android.R.attr.state_checked}, onThumb);
        thumb.addState(new int[]{}, offThumb);
        sw.setThumbDrawable(thumb);
        sw.setShowText(false);
    }

    private TextView createPillButton(String label, View.OnClickListener click) {
        TextView btn = new TextView(this);
        btn.setText(label);
        btn.setTextColor(mPal.textPrimary);
        btn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        btn.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        btn.setGravity(Gravity.CENTER);
        btn.setClickable(true);
        btn.setFocusable(true);
        GradientDrawable bg = makeRoundedBg(mPal.btnBg, 0, dp(999));
        btn.setBackground(new RippleDrawable(ColorStateList.valueOf(mPal.ripple), bg, null));
        btn.setOnClickListener(click);
        return btn;
    }

    private String formatCategoryTitle(String raw) {
        if (raw == null || raw.isEmpty()) return "";
        String lower = raw.toLowerCase(Locale.getDefault());
        return Character.toUpperCase(lower.charAt(0)) + lower.substring(1);
    }

    private void refreshAllCategorySummaries() {
        for (Runnable r : mCategorySummaryRefreshers) {
            try { r.run(); } catch (Throwable ignored) {}
        }
    }

    private void addCategoryFolderRow(LinearLayout parent, final String title, final ToggleItem[] items) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(18), dp(16), dp(18), dp(16));
        row.setClickable(true);
        row.setFocusable(true);
        row.setBackground(new RippleDrawable(ColorStateList.valueOf(mPal.ripple), null,
                new GradientDrawable()));

        LinearLayout textCol = new LinearLayout(this);
        textCol.setOrientation(LinearLayout.VERTICAL);

        TextView titleTv = new TextView(this);
        titleTv.setText(title);
        titleTv.setTextColor(mPal.textPrimary);
        titleTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15.5f);
        titleTv.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        textCol.addView(titleTv);

        final TextView subTv = new TextView(this);
        subTv.setTextColor(mPal.textSecondary);
        subTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        LinearLayout.LayoutParams subLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        subLp.topMargin = dp(3);
        textCol.addView(subTv, subLp);

        final Runnable updateCount = new Runnable() {
            @Override
            public void run() {
                int on = 0;
                for (ToggleItem it : items) {
                    if (mPrefs.getBoolean(it.key, true)) on++;
                }
                subTv.setText(on + " / " + items.length + " " + s("cat_count_suffix"));
            }
        };
        updateCount.run();
        mCategorySummaryRefreshers.add(updateCount);

        row.addView(textCol, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView chevron = new TextView(this);
        chevron.setText("›");
        chevron.setTextColor(mPal.textSecondary);
        chevron.setTextSize(TypedValue.COMPLEX_UNIT_SP, 22f);
        chevron.setPadding(dp(12), 0, dp(2), 0);
        row.addView(chevron);

        row.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                openCategorySheet(title, items);
            }
        });

        parent.addView(row, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
    }

    /**
     * Animated bottom-sheet category window modeled after NothingEssentialRemapper's DiagnosticsSheet:
     * translucent scrim fade, 250ms PathInterpolator slide-up, interactive drag-to-dismiss,
     * category master switch, and staggered fade + slide-up reveal for every toggle row.
     */
    private void openCategorySheet(final String title, final ToggleItem[] items) {
        if (isFinishing() || isDestroyed()) return;
        if (mCategoryDialog != null && mCategoryDialog.isShowing()) {
            try { mCategoryDialog.dismiss(); } catch (Throwable ignored) {}
            mCategoryDialog = null;
        }
        final Dialog dialog = new Dialog(this, android.R.style.Theme_Translucent_NoTitleBar);
        mCategoryDialog = dialog;
        dialog.setOnDismissListener(new DialogInterface.OnDismissListener() {
            @Override
            public void onDismiss(DialogInterface d) {
                if (mCategoryDialog == dialog) mCategoryDialog = null;
            }
        });
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);

        final FrameLayout rootContainer = new FrameLayout(this);

        final View scrim = new View(this);
        scrim.setBackgroundColor(0x99000000);
        scrim.setAlpha(0f);
        rootContainer.addView(scrim, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        final LinearLayout sheet = new LinearLayout(this);
        sheet.setOrientation(LinearLayout.VERTICAL);
        sheet.setPadding(dp(18), dp(12), dp(18), dp(18));
        sheet.setClickable(true);
        sheet.setFocusable(true);
        GradientDrawable sheetBg = new GradientDrawable();
        sheetBg.setShape(GradientDrawable.RECTANGLE);
        float rTop = dp(28);
        sheetBg.setCornerRadii(new float[]{rTop, rTop, rTop, rTop, 0f, 0f, 0f, 0f});
        sheetBg.setColor(mPal.bg);
        sheet.setBackground(sheetBg);
        FrameLayout.LayoutParams sheetLp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM);
        rootContainer.addView(sheet, sheetLp);

        rootContainer.setOnApplyWindowInsetsListener(new View.OnApplyWindowInsetsListener() {
            @Override
            public WindowInsets onApplyWindowInsets(View v, WindowInsets insets) {
                int bottom = (Build.VERSION.SDK_INT >= 30)
                        ? insets.getInsets(WindowInsets.Type.systemBars()).bottom
                        : insets.getSystemWindowInsetBottom();
                sheet.setPadding(dp(18), dp(12), dp(18), dp(18) + bottom);
                return insets;
            }
        });

        final boolean[] isDismissing = new boolean[]{false};
        final Runnable dismissAnimated = new Runnable() {
            @Override
            public void run() {
                if (isDismissing[0]) return;
                isDismissing[0] = true;
                float h = (sheet.getHeight() > 0) ? sheet.getHeight() : dp(500);
                PathInterpolator outInterp = new PathInterpolator(0.4f, 0f, 1f, 1f);
                scrim.animate().alpha(0f).setDuration(200L).setInterpolator(outInterp).start();
                sheet.animate().translationY(h).withLayer().setDuration(200L).setInterpolator(outInterp)
                        .withEndAction(new Runnable() {
                            @Override
                            public void run() {
                                if (!isFinishing() && !isDestroyed() && dialog.isShowing()) {
                                    try { dialog.dismiss(); } catch (Throwable ignored) {}
                                }
                            }
                        }).start();
            }
        };

        scrim.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) { dismissAnimated.run(); }
        });
        dialog.setOnKeyListener(new DialogInterface.OnKeyListener() {
            @Override
            public boolean onKey(DialogInterface d, int keyCode, KeyEvent event) {
                if (keyCode == KeyEvent.KEYCODE_BACK && event.getAction() == KeyEvent.ACTION_UP) {
                    dismissAnimated.run();
                    return true;
                }
                return false;
            }
        });

        // Drag zone (pill handle + title + master switch)
        LinearLayout dragZone = new LinearLayout(this);
        dragZone.setOrientation(LinearLayout.VERTICAL);

        View handle = new View(this);
        GradientDrawable handleBg = new GradientDrawable();
        handleBg.setShape(GradientDrawable.RECTANGLE);
        handleBg.setCornerRadius(dp(99));
        handleBg.setColor(mPal.cardBorder);
        handle.setBackground(handleBg);
        LinearLayout.LayoutParams handleLp = new LinearLayout.LayoutParams(dp(40), dp(4));
        handleLp.gravity = Gravity.CENTER_HORIZONTAL;
        handleLp.bottomMargin = dp(14);
        dragZone.addView(handle, handleLp);

        LinearLayout headerRow = new LinearLayout(this);
        headerRow.setOrientation(LinearLayout.HORIZONTAL);
        headerRow.setGravity(Gravity.CENTER_VERTICAL);
        headerRow.setPadding(dp(4), 0, dp(4), dp(14));

        TextView titleTv = new TextView(this);
        titleTv.setText(title);
        titleTv.setTextColor(mPal.textPrimary);
        titleTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 19f);
        titleTv.setTypeface(Typeface.DEFAULT_BOLD);
        headerRow.addView(titleTv, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        final Switch masterSw = new Switch(this);
        styleSwitch(masterSw);
        boolean anyOn = false;
        for (ToggleItem it : items) {
            if (mPrefs.getBoolean(it.key, true)) { anyOn = true; break; }
        }
        masterSw.setChecked(anyOn);
        headerRow.addView(masterSw);
        dragZone.addView(headerRow);
        sheet.addView(dragZone);

        // Scrollable card of toggles with staggered entrance animation
        ScrollView scroll = new ScrollView(this);
        scroll.setVerticalScrollBarEnabled(false);
        LinearLayout card = createCard();
        final List<Switch> itemSwitches = new ArrayList<>();
        final List<View> animatedRows = new ArrayList<>();
        final boolean[] suppressSheet = new boolean[]{false};

        for (int i = 0; i < items.length; i++) {
            if (i > 0) addDivider(card);
            final ToggleItem it = items[i];
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(dp(18), dp(15), dp(18), dp(15));
            row.setClickable(true);
            row.setFocusable(true);
            row.setBackground(new RippleDrawable(ColorStateList.valueOf(mPal.ripple), null, new GradientDrawable()));

            LinearLayout col = new LinearLayout(this);
            col.setOrientation(LinearLayout.VERTICAL);

            TextView tTv = new TextView(this);
            tTv.setText(it.title);
            tTv.setTextColor(mPal.textPrimary);
            tTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f);
            tTv.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
            col.addView(tTv);

            TextView sTv = new TextView(this);
            sTv.setText(it.summary);
            sTv.setTextColor(mPal.textSecondary);
            sTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
            sTv.setLineSpacing(dp(2), 1f);
            LinearLayout.LayoutParams sLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            sLp.topMargin = dp(2);
            col.addView(sTv, sLp);

            LinearLayout.LayoutParams colLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            colLp.setMarginEnd(dp(12));
            row.addView(col, colLp);

            final Switch sw = new Switch(this);
            styleSwitch(sw);
            sw.setChecked(mPrefs.getBoolean(it.key, true));
            itemSwitches.add(sw);
            row.addView(sw);

            sw.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
                @Override
                public void onCheckedChanged(CompoundButton buttonView, boolean isChecked) {
                    if (suppressSheet[0]) return;
                    mPrefs.edit().putBoolean(it.key, isChecked).commit();
                    BlurPrefs.broadcastAll(SettingsActivity.this, mPrefs);
                    refreshAllCategorySummaries();
                    suppressSheet[0] = true;
                    boolean hasAny = false;
                    for (Switch sItem : itemSwitches) {
                        if (sItem.isChecked()) { hasAny = true; break; }
                    }
                    masterSw.setChecked(hasAny);
                    suppressSheet[0] = false;
                }
            });

            row.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) { sw.toggle(); }
            });

            row.setAlpha(0f);
            row.setTranslationY(dp(14));
            animatedRows.add(row);
            card.addView(row, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        }

        masterSw.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
            @Override
            public void onCheckedChanged(CompoundButton buttonView, boolean isChecked) {
                if (suppressSheet[0]) return;
                suppressSheet[0] = true;
                SharedPreferences.Editor ed = mPrefs.edit();
                for (int i = 0; i < items.length; i++) {
                    ed.putBoolean(items[i].key, isChecked);
                    itemSwitches.get(i).setChecked(isChecked);
                }
                ed.commit();
                suppressSheet[0] = false;
                BlurPrefs.broadcastAll(SettingsActivity.this, mPrefs);
                refreshAllCategorySummaries();
            }
        });

        scroll.addView(card);
        int maxScrollH = Math.round(getResources().getDisplayMetrics().heightPixels * 0.62f);
        LinearLayout.LayoutParams scrollLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        sheet.addView(scroll, scrollLp);
        scroll.post(new Runnable() {
            @Override
            public void run() {
                if (scroll.getHeight() > maxScrollH) {
                    ViewGroup.LayoutParams lp = scroll.getLayoutParams();
                    lp.height = maxScrollH;
                    scroll.setLayoutParams(lp);
                }
            }
        });

        // Drag-to-dismiss on header (matching NothingEssentialRemapper DiagnosticsSheet)
        final float[] dragState = new float[2]; // [0]=startY, [1]=startTransY
        final VelocityTracker[] vtHolder = new VelocityTracker[1];
        dragZone.setOnTouchListener(new View.OnTouchListener() {
            @Override
            public boolean onTouch(View v, MotionEvent ev) {
                if (isDismissing[0]) return true;
                switch (ev.getActionMasked()) {
                    case MotionEvent.ACTION_DOWN:
                        sheet.animate().cancel();
                        scrim.animate().cancel();
                        dragState[0] = ev.getRawY();
                        dragState[1] = sheet.getTranslationY();
                        if (vtHolder[0] != null) vtHolder[0].recycle();
                        vtHolder[0] = VelocityTracker.obtain();
                        vtHolder[0].addMovement(ev);
                        return true;
                    case MotionEvent.ACTION_MOVE:
                        if (vtHolder[0] != null) vtHolder[0].addMovement(ev);
                        float nextY = Math.max(0f, dragState[1] + (ev.getRawY() - dragState[0]));
                        sheet.setTranslationY(nextY);
                        float h = Math.max(1f, sheet.getHeight());
                        scrim.setAlpha(Math.max(0f, Math.min(1f, 1f - nextY / h)));
                        return true;
                    case MotionEvent.ACTION_UP:
                    case MotionEvent.ACTION_CANCEL:
                        float vy = 0f;
                        if (vtHolder[0] != null) {
                            vtHolder[0].addMovement(ev);
                            vtHolder[0].computeCurrentVelocity(1000);
                            vy = vtHolder[0].getYVelocity();
                            vtHolder[0].recycle();
                            vtHolder[0] = null;
                        }
                        float sh = Math.max(dp(360), sheet.getHeight());
                        if (sheet.getTranslationY() > sh * 0.25f || vy > 1100f) {
                            dismissAnimated.run();
                        } else {
                            scrim.animate().alpha(1f).setDuration(200L).start();
                            sheet.animate().translationY(0f).withLayer().setDuration(220L)
                                    .setInterpolator(new PathInterpolator(0f, 0f, 0.2f, 1f)).start();
                        }
                        return true;
                }
                return false;
            }
        });

        sheet.setVisibility(View.INVISIBLE);
        dialog.setContentView(rootContainer);
        Window w = dialog.getWindow();
        if (w != null) {
            w.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
            w.setDimAmount(0f);
            w.addFlags(WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS);
            w.setStatusBarColor(Color.TRANSPARENT);
            w.setNavigationBarColor(Color.TRANSPARENT);
        }
        dialog.show();

        sheet.post(new Runnable() {
            @Override
            public void run() {
                float h = (sheet.getHeight() > 0) ? sheet.getHeight() : dp(460);
                sheet.setTranslationY(h);
                sheet.setVisibility(View.VISIBLE);
                PathInterpolator inInterp = new PathInterpolator(0f, 0f, 0.2f, 1f);
                scrim.animate().alpha(1f).setDuration(250L).setInterpolator(inInterp).start();
                sheet.animate().translationY(0f).withLayer().setDuration(250L).setInterpolator(inInterp).start();

                // Staggered smooth reveal for each toggle row inside the sheet
                for (int i = 0; i < animatedRows.size(); i++) {
                    View r = animatedRows.get(i);
                    r.animate()
                            .alpha(1f)
                            .translationY(0f)
                            .setStartDelay(Math.min(i * 28L, 220L))
                            .setDuration(240L)
                            .setInterpolator(inInterp)
                            .start();
                }
            }
        });
    }

    private void setAllEnabled(boolean enabled) {
        SharedPreferences.Editor ed = mPrefs.edit();
        mSuppressListeners = true;
        for (String key : BlurPrefs.ALL_KEYS) {
            ed.putBoolean(key, enabled);
        }
        for (Map.Entry<String, Switch> e : mSwitches.entrySet()) {
            ed.putBoolean(e.getKey(), enabled);
            e.getValue().setChecked(enabled);
        }
        ed.commit();
        mSuppressListeners = false;
        refreshAllCategorySummaries();
        BlurPrefs.broadcastAll(this, mPrefs);
        Toast.makeText(this, enabled ? s("toast_all_on") : s("toast_all_off"), Toast.LENGTH_SHORT).show();
    }

    private void restartSystemUiAndLauncher() {
        Toast.makeText(this, s("toast_restarting"), Toast.LENGTH_SHORT).show();
        new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    Process p = Runtime.getRuntime().exec(new String[]{
                            "su", "-c", "killall com.android.systemui com.android.systemui:screenshot; am force-stop com.nothing.launcher"
                    });
                    final int code = p.waitFor();
                    if (code != 0) {
                        runOnUiThread(new Runnable() {
                            @Override
                            public void run() {
                                Toast.makeText(SettingsActivity.this, s("toast_restart_fail"), Toast.LENGTH_SHORT).show();
                            }
                        });
                    }
                } catch (Throwable t) {
                    runOnUiThread(new Runnable() {
                        @Override
                        public void run() {
                            Toast.makeText(SettingsActivity.this, s("toast_restart_fail"), Toast.LENGTH_SHORT).show();
                        }
                    });
                }
            }
        }).start();
    }

    private void openGlassCustomizerSheet() {
        if (isFinishing() || isDestroyed()) return;
        if (mGlassDialog != null && mGlassDialog.isShowing()) {
            try { mGlassDialog.dismiss(); } catch (Throwable ignored) {}
            mGlassDialog = null;
        }

        final Dialog dialog = new Dialog(this, android.R.style.Theme_Translucent_NoTitleBar);
        mGlassDialog = dialog;
        dialog.setOnDismissListener(new DialogInterface.OnDismissListener() {
            @Override
            public void onDismiss(DialogInterface d) {
                if (mGlassDialog == dialog) mGlassDialog = null;
            }
        });

        Window dw = dialog.getWindow();
        if (dw != null) {
            dw.addFlags(WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS);
            dw.setStatusBarColor(Color.TRANSPARENT);
            dw.setNavigationBarColor(Color.TRANSPARENT);
            dw.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
            if (Build.VERSION.SDK_INT >= 30) dw.setDecorFitsSystemWindows(false);
        }

        final FrameLayout scrim = new FrameLayout(this);
        scrim.setBackgroundColor(mPal.isDark ? 0xB3000000 : 0x66000000);
        scrim.setAlpha(0f);

        final LinearLayout sheet = new LinearLayout(this);
        sheet.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable sheetBg = new GradientDrawable();
        sheetBg.setShape(GradientDrawable.RECTANGLE);
        sheetBg.setColor(mPal.bg);
        float cr = dp(28);
        sheetBg.setCornerRadii(new float[]{cr, cr, cr, cr, 0, 0, 0, 0});
        sheetBg.setStroke(Math.max(1, dp(0.75f)), mPal.cardBorder);
        sheet.setBackground(sheetBg);
        sheet.setClickable(true);
        sheet.setPadding(dp(20), dp(12), dp(20), dp(24));
        scrim.setOnApplyWindowInsetsListener(new View.OnApplyWindowInsetsListener() {
            @Override
            public WindowInsets onApplyWindowInsets(View v, WindowInsets insets) {
                int bottom = 0;
                if (Build.VERSION.SDK_INT >= 30) {
                    bottom = insets.getInsets(WindowInsets.Type.systemBars()).bottom;
                } else {
                    bottom = insets.getSystemWindowInsetBottom();
                }
                sheet.setPadding(dp(20), dp(12), dp(20), dp(24) + bottom);
                return insets;
            }
        });

        final boolean[] dismissing = {false};
        final Runnable dismissAnimated = new Runnable() {
            @Override
            public void run() {
                if (dismissing[0]) return;
                dismissing[0] = true;
                scrim.animate().alpha(0f).setDuration(180L).start();
                sheet.animate().translationY(Math.max(sheet.getHeight(), dp(420)))
                        .setDuration(200L)
                        .setInterpolator(new PathInterpolator(0.3f, 0f, 1f, 1f))
                        .withEndAction(new Runnable() {
                            @Override
                            public void run() {
                                try { dialog.dismiss(); } catch (Throwable ignored) {}
                            }
                        }).start();
            }
        };

        scrim.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                dismissAnimated.run();
            }
        });
        dialog.setOnKeyListener(new DialogInterface.OnKeyListener() {
            @Override
            public boolean onKey(DialogInterface d, int keyCode, KeyEvent event) {
                if (keyCode == KeyEvent.KEYCODE_BACK && event.getAction() == KeyEvent.ACTION_UP) {
                    dismissAnimated.run();
                    return true;
                }
                return false;
            }
        });

        // Drag handle
        View handle = new View(this);
        GradientDrawable hBg = new GradientDrawable();
        hBg.setShape(GradientDrawable.RECTANGLE);
        hBg.setCornerRadius(dp(99));
        hBg.setColor(mPal.isDark ? 0x44FFFFFF : 0x33000000);
        handle.setBackground(hBg);
        LinearLayout.LayoutParams hlp = new LinearLayout.LayoutParams(dp(40), dp(4));
        hlp.gravity = Gravity.CENTER_HORIZONTAL;
        hlp.bottomMargin = dp(14);
        sheet.addView(handle, hlp);

        TextView titleTv = new TextView(this);
        titleTv.setText(s("glass_cust_t"));
        titleTv.setTextColor(mPal.textPrimary);
        titleTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 20);
        titleTv.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        sheet.addView(titleTv);

        TextView subTv = new TextView(this);
        subTv.setText(s("glass_cust_s"));
        subTv.setTextColor(mPal.textSecondary);
        subTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        slp.topMargin = dp(3);
        slp.bottomMargin = dp(12);
        sheet.addView(subTv, slp);

        ScrollView sv = new ScrollView(this);
        sv.setOverScrollMode(View.OVER_SCROLL_NEVER);
        LinearLayout body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);

        final List<Runnable> uiRefreshers = new ArrayList<>();

        // 1. Tint mode selector (Nothing Neutral / Material You)
        LinearLayout tintCard = createCard();
        tintCard.setPadding(dp(16), dp(14), dp(16), dp(14));
        TextView tintLbl = new TextView(this);
        tintLbl.setText(s("glass_tint_t"));
        tintLbl.setTextColor(mPal.textPrimary);
        tintLbl.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14.5f);
        tintLbl.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        tintCard.addView(tintLbl);

        LinearLayout tintRow = new LinearLayout(this);
        tintRow.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams trLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        trLp.topMargin = dp(10);

        final TextView btnNothing = new TextView(this);
        final TextView btnMaterial = new TextView(this);
        final Runnable refreshTintButtons = new Runnable() {
            @Override
            public void run() {
                String cur = mPrefs.getString(BlurPrefs.KEY_GLASS_TINT_MODE, BlurPrefs.GLASS_TINT_NOTHING);
                boolean isMat = BlurPrefs.GLASS_TINT_MATERIAL.equals(cur);
                styleGlassPill(btnNothing, !isMat);
                styleGlassPill(btnMaterial, isMat);
            }
        };
        btnNothing.setText(s("glass_tint_nothing"));
        btnMaterial.setText(s("glass_tint_material"));
        btnNothing.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                mPrefs.edit().putString(BlurPrefs.KEY_GLASS_TINT_MODE, BlurPrefs.GLASS_TINT_NOTHING).commit();
                refreshTintButtons.run();
                BlurPrefs.broadcastAll(SettingsActivity.this, mPrefs);
            }
        });
        btnMaterial.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                mPrefs.edit().putString(BlurPrefs.KEY_GLASS_TINT_MODE, BlurPrefs.GLASS_TINT_MATERIAL).commit();
                refreshTintButtons.run();
                BlurPrefs.broadcastAll(SettingsActivity.this, mPrefs);
            }
        });
        LinearLayout.LayoutParams pill1 = new LinearLayout.LayoutParams(0, dp(38), 1f);
        pill1.setMarginEnd(dp(8));
        tintRow.addView(btnNothing, pill1);
        tintRow.addView(btnMaterial, new LinearLayout.LayoutParams(0, dp(38), 1f));
        tintCard.addView(tintRow, trLp);
        refreshTintButtons.run();
        uiRefreshers.add(refreshTintButtons);
        body.addView(tintCard);

        // 2. Per-surface blur & density cards (each with a live preview trigger button)
        addGlassZoneCard(body, s("glass_zone_hun"),
                BlurPrefs.KEY_GLASS_HUN_BLUR, BlurPrefs.DEFAULT_GLASS_HUN_BLUR, 64, "dp",
                BlurPrefs.KEY_GLASS_HUN_OPACITY, BlurPrefs.DEFAULT_GLASS_OPACITY, uiRefreshers,
                new Runnable() { @Override public void run() { previewHunNotification(); } });
        addGlassZoneCard(body, s("glass_zone_vol"),
                BlurPrefs.KEY_GLASS_VOL_BLUR, BlurPrefs.DEFAULT_GLASS_VOL_BLUR, 64, "dp",
                BlurPrefs.KEY_GLASS_VOL_OPACITY, BlurPrefs.DEFAULT_GLASS_OPACITY, uiRefreshers,
                new Runnable() { @Override public void run() { previewVolumePanel(); } });
        addGlassZoneCard(body, s("glass_zone_rec"),
                BlurPrefs.KEY_GLASS_RECENTS_BLUR, BlurPrefs.DEFAULT_GLASS_RECENTS_BLUR, 64, "dp",
                BlurPrefs.KEY_GLASS_RECENTS_OPACITY, BlurPrefs.DEFAULT_GLASS_OPACITY, uiRefreshers,
                new Runnable() { @Override public void run() { runRootKeyevent("KEYCODE_APP_SWITCH"); } });
        addGlassZoneCard(body, s("glass_zone_wid"),
                BlurPrefs.KEY_GLASS_WIDGET_BLUR, BlurPrefs.DEFAULT_GLASS_WIDGET_BLUR, 35, "",
                BlurPrefs.KEY_GLASS_WIDGET_OPACITY, BlurPrefs.DEFAULT_GLASS_OPACITY, uiRefreshers,
                new Runnable() { @Override public void run() { previewHomeScreen(); } });
        addGlassZoneCard(body, s("glass_zone_toast"),
                BlurPrefs.KEY_GLASS_TOAST_BLUR, BlurPrefs.DEFAULT_GLASS_TOAST_BLUR, 64, "dp",
                BlurPrefs.KEY_GLASS_TOAST_OPACITY, BlurPrefs.DEFAULT_GLASS_OPACITY, uiRefreshers,
                new Runnable() { @Override public void run() { previewToast(); } });
        addGlassZoneCard(body, s("glass_zone_power"),
                BlurPrefs.KEY_GLASS_POWER_BLUR, BlurPrefs.DEFAULT_GLASS_POWER_BLUR, 64, "dp",
                BlurPrefs.KEY_GLASS_POWER_OPACITY, BlurPrefs.DEFAULT_GLASS_OPACITY, uiRefreshers,
                new Runnable() { @Override public void run() { runRootKeyevent("--longpress 26"); } });
        addGlassZoneCard(body, s("glass_zone_overlay"),
                BlurPrefs.KEY_GLASS_OVERLAY_BLUR, BlurPrefs.DEFAULT_GLASS_OVERLAY_BLUR, 64, "dp",
                BlurPrefs.KEY_GLASS_OVERLAY_OPACITY, BlurPrefs.DEFAULT_GLASS_OPACITY, uiRefreshers,
                new Runnable() { @Override public void run() { runRootKeyevent("120"); } });

        sv.addView(body, new ScrollView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        int maxScrollH = Math.round(getResources().getDisplayMetrics().heightPixels * 0.56f);
        sheet.addView(sv, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, maxScrollH));

        // Reset defaults button
        TextView resetBtn = new TextView(this);
        resetBtn.setText(s("glass_reset_btn"));
        resetBtn.setGravity(Gravity.CENTER);
        resetBtn.setTextColor(mPal.textPrimary);
        resetBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f);
        resetBtn.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        GradientDrawable rMask = makeRoundedBg(Color.WHITE, 0, dp(999));
        resetBtn.setBackground(new RippleDrawable(ColorStateList.valueOf(mPal.ripple),
                makeRoundedBg(mPal.btnBg, mPal.cardBorder, dp(999)), rMask));
        resetBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                mPrefs.edit()
                        .putString(BlurPrefs.KEY_GLASS_TINT_MODE, BlurPrefs.GLASS_TINT_NOTHING)
                        .putInt(BlurPrefs.KEY_GLASS_HUN_BLUR, BlurPrefs.DEFAULT_GLASS_HUN_BLUR)
                        .putInt(BlurPrefs.KEY_GLASS_HUN_OPACITY, BlurPrefs.DEFAULT_GLASS_OPACITY)
                        .putInt(BlurPrefs.KEY_GLASS_VOL_BLUR, BlurPrefs.DEFAULT_GLASS_VOL_BLUR)
                        .putInt(BlurPrefs.KEY_GLASS_VOL_OPACITY, BlurPrefs.DEFAULT_GLASS_OPACITY)
                        .putInt(BlurPrefs.KEY_GLASS_RECENTS_BLUR, BlurPrefs.DEFAULT_GLASS_RECENTS_BLUR)
                        .putInt(BlurPrefs.KEY_GLASS_RECENTS_OPACITY, BlurPrefs.DEFAULT_GLASS_OPACITY)
                        .putInt(BlurPrefs.KEY_GLASS_WIDGET_BLUR, BlurPrefs.DEFAULT_GLASS_WIDGET_BLUR)
                        .putInt(BlurPrefs.KEY_GLASS_WIDGET_OPACITY, BlurPrefs.DEFAULT_GLASS_OPACITY)
                        .putInt(BlurPrefs.KEY_GLASS_TOAST_BLUR, BlurPrefs.DEFAULT_GLASS_TOAST_BLUR)
                        .putInt(BlurPrefs.KEY_GLASS_TOAST_OPACITY, BlurPrefs.DEFAULT_GLASS_OPACITY)
                        .putInt(BlurPrefs.KEY_GLASS_POWER_BLUR, BlurPrefs.DEFAULT_GLASS_POWER_BLUR)
                        .putInt(BlurPrefs.KEY_GLASS_POWER_OPACITY, BlurPrefs.DEFAULT_GLASS_OPACITY)
                        .putInt(BlurPrefs.KEY_GLASS_OVERLAY_BLUR, BlurPrefs.DEFAULT_GLASS_OVERLAY_BLUR)
                        .putInt(BlurPrefs.KEY_GLASS_OVERLAY_OPACITY, BlurPrefs.DEFAULT_GLASS_OPACITY)
                        .commit();
                for (Runnable r : uiRefreshers) r.run();
                BlurPrefs.broadcastAll(SettingsActivity.this, mPrefs);
                Toast.makeText(SettingsActivity.this, s("glass_reset_ok"), Toast.LENGTH_SHORT).show();
            }
        });
        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(44));
        rlp.topMargin = dp(12);
        sheet.addView(resetBtn, rlp);

        FrameLayout.LayoutParams sheetLp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM);
        scrim.addView(sheet, sheetLp);
        dialog.setContentView(scrim);
        dialog.show();

        sheet.setTranslationY(dp(420));
        sheet.post(new Runnable() {
            @Override
            public void run() {
                scrim.animate().alpha(1f).setDuration(200L).start();
                sheet.animate().translationY(0f).setDuration(260L)
                        .setInterpolator(new PathInterpolator(0.05f, 0.7f, 0.1f, 1f)).start();
            }
        });
    }

    private void styleGlassPill(TextView btn, boolean active) {
        btn.setGravity(Gravity.CENTER);
        btn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f);
        btn.setTypeface(Typeface.create("sans-serif-medium", active ? Typeface.BOLD : Typeface.NORMAL));
        btn.setTextColor(active ? mPal.navTextActive : mPal.textPrimary);
        int bg = active ? mPal.navPillActive : mPal.btnBg;
        int stroke = active ? 0 : mPal.cardBorder;
        btn.setBackground(new RippleDrawable(ColorStateList.valueOf(mPal.ripple),
                makeRoundedBg(bg, stroke, dp(999)), makeRoundedBg(Color.WHITE, 0, dp(999))));
    }

    private void addGlassZoneCard(
            LinearLayout parent,
            String zoneTitle,
            final String blurKey, final int blurDef, final int blurMax, final String blurUnit,
            final String opKey, final int opDef,
            List<Runnable> refreshers,
            final Runnable previewAction
    ) {
        LinearLayout card = createCard();
        card.setPadding(dp(16), dp(14), dp(16), dp(12));
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        clp.topMargin = dp(10);

        LinearLayout hdrRow = new LinearLayout(this);
        hdrRow.setOrientation(LinearLayout.HORIZONTAL);
        hdrRow.setGravity(Gravity.CENTER_VERTICAL);

        TextView hdr = new TextView(this);
        hdr.setText(zoneTitle);
        hdr.setTextColor(mPal.textPrimary);
        hdr.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14.5f);
        hdr.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        hdrRow.addView(hdr, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        if (previewAction != null) {
            TextView prevBtn = new TextView(this);
            prevBtn.setText("\u25B6 " + s("glass_preview_btn"));
            prevBtn.setGravity(Gravity.CENTER);
            prevBtn.setTextColor(mPal.textPrimary);
            prevBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
            prevBtn.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
            prevBtn.setPadding(dp(11), dp(5), dp(11), dp(5));
            prevBtn.setBackground(new RippleDrawable(ColorStateList.valueOf(mPal.ripple),
                    makeRoundedBg(mPal.btnBg, mPal.cardBorder, dp(999)),
                    makeRoundedBg(Color.WHITE, 0, dp(999))));
            prevBtn.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    previewAction.run();
                }
            });
            LinearLayout.LayoutParams plp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            plp.leftMargin = dp(8);
            hdrRow.addView(prevBtn, plp);
        }
        card.addView(hdrRow);

        addGlassSliderRow(card, s("glass_blur_lbl"), blurKey, blurDef, blurMax, blurUnit, refreshers);
        addGlassSliderRow(card, s("glass_opacity_lbl"), opKey, opDef, 100, "%", refreshers);

        parent.addView(card, clp);
    }

    private void previewHunNotification() {
        try {
            if (Build.VERSION.SDK_INT >= 33
                    && checkSelfPermission("android.permission.POST_NOTIFICATIONS")
                    != PackageManager.PERMISSION_GRANTED) {
                requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"}, 7001);
                return;
            }
            android.app.NotificationManager nm = (android.app.NotificationManager)
                    getSystemService(android.content.Context.NOTIFICATION_SERVICE);
            if (nm == null) return;
            final String chId = "nothinglayer_hun_preview";
            if (Build.VERSION.SDK_INT >= 26) {
                android.app.NotificationChannel ch = new android.app.NotificationChannel(
                        chId, "NothingLayer Preview", android.app.NotificationManager.IMPORTANCE_HIGH);
                ch.enableVibration(false);
                ch.setSound(null, null);
                nm.createNotificationChannel(ch);
            }
            android.app.Notification.Builder nb = (Build.VERSION.SDK_INT >= 26)
                    ? new android.app.Notification.Builder(this, chId)
                    : new android.app.Notification.Builder(this);
            int iconRes = getApplicationInfo().icon;
            if (iconRes == 0) iconRes = android.R.drawable.ic_dialog_info;
            nb.setSmallIcon(iconRes)
                    .setContentTitle(s("glass_preview_hun_title"))
                    .setContentText(s("glass_preview_hun_text"))
                    .setAutoCancel(true)
                    .setDefaults(0);
            if (Build.VERSION.SDK_INT >= 26) {
                nb.setTimeoutAfter(4000L);
            }
            nm.cancel(7701);
            nm.notify(7701, nb.build());
        } catch (Throwable ignored) {}
    }

    private void previewVolumePanel() {
        try {
            android.media.AudioManager am = (android.media.AudioManager)
                    getSystemService(android.content.Context.AUDIO_SERVICE);
            if (am != null) {
                am.adjustStreamVolume(android.media.AudioManager.STREAM_MUSIC,
                        android.media.AudioManager.ADJUST_SAME,
                        android.media.AudioManager.FLAG_SHOW_UI);
            }
        } catch (Throwable ignored) {}
    }

    private void previewHomeScreen() {
        try {
            Intent home = new Intent(Intent.ACTION_MAIN);
            home.addCategory(Intent.CATEGORY_HOME);
            home.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(home);
        } catch (Throwable ignored) {}
    }

    private void previewToast() {
        Toast.makeText(this, s("glass_preview_toast_text"), Toast.LENGTH_SHORT).show();
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == 7001 && grantResults != null && grantResults.length > 0
                && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
            previewHunNotification();
        }
    }

    private void runRootKeyevent(final String keyArg) {
        new Thread(new Runnable() {
            @Override
            public void run() {
                boolean ok = false;
                try {
                    Process p = Runtime.getRuntime().exec(new String[]{"su", "-c", "input keyevent " + keyArg});
                    ok = (p.waitFor() == 0);
                } catch (Throwable ignored) {}
                if (!ok) {
                    runOnUiThread(new Runnable() {
                        @Override
                        public void run() {
                            Toast.makeText(SettingsActivity.this, "Root (su) required", Toast.LENGTH_SHORT).show();
                        }
                    });
                }
            }
        }).start();
    }

    private void addGlassSliderRow(
            LinearLayout card,
            String label,
            final String key,
            final int defVal,
            int maxVal,
            final String unit,
            List<Runnable> refreshers
    ) {
        LinearLayout top = new LinearLayout(this);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        tlp.topMargin = dp(10);

        TextView lblTv = new TextView(this);
        lblTv.setText(label);
        lblTv.setTextColor(mPal.textSecondary);
        lblTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        top.addView(lblTv, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        final TextView valTv = new TextView(this);
        valTv.setTextColor(mPal.textPrimary);
        valTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        valTv.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        top.addView(valTv);
        card.addView(top, tlp);

        final SeekBar sb = new SeekBar(this);
        sb.setMax(maxVal);
        sb.setProgressTintList(ColorStateList.valueOf(mPal.accent));
        sb.setThumbTintList(ColorStateList.valueOf(mPal.accent));
        final Runnable sync = new Runnable() {
            @Override
            public void run() {
                int v = mPrefs.getInt(key, defVal);
                sb.setProgress(v);
                valTv.setText(unit.isEmpty() ? String.valueOf(v) : (v + " " + unit));
            }
        };
        sync.run();
        refreshers.add(sync);

        sb.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                valTv.setText(unit.isEmpty() ? String.valueOf(progress) : (progress + " " + unit));
            }

            @Override
            public void onStartTrackingTouch(SeekBar seekBar) {}

            @Override
            public void onStopTrackingTouch(SeekBar seekBar) {
                mPrefs.edit().putInt(key, seekBar.getProgress()).commit();
                BlurPrefs.broadcastAll(SettingsActivity.this, mPrefs);
            }
        });
        card.addView(sb, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
    }

    private View createRedDot(int sizePx) {
        View dot = new View(this);
        GradientDrawable gd = new GradientDrawable();
        gd.setShape(GradientDrawable.OVAL);
        gd.setColor(NOTHING_RED_DOT);
        dot.setBackground(gd);
        dot.setVisibility(View.GONE);
        return dot;
    }

    private void updateBadgeVisuals() {
        String tag = (mPrefs != null) ? mPrefs.getString(PREF_AVAIL_UPD_TAG, "") : "";
        boolean hasUpdate = tag != null && !tag.isEmpty()
                && UpdateChecker.compareVersions(tag, getVersionName()) > 0;
        if (mSettingsBadgeDot != null) {
            mSettingsBadgeDot.setVisibility(hasUpdate ? View.VISIBLE : View.GONE);
        }
        if (mUpdateRowDot != null) {
            mUpdateRowDot.setVisibility(hasUpdate ? View.VISIBLE : View.GONE);
        }
        if (mUpdateSubTv != null && hasUpdate) {
            try {
                mUpdateSubTv.setText(String.format(Locale.US, s("upd_badge_s"), tag));
            } catch (Throwable ignored) {
                mUpdateSubTv.setText(s("upd_avail_title") + tag);
            }
        }
    }

    private void maybeRunSilentUpdateCheck() {
        if (mPrefs == null) return;
        updateBadgeVisuals();
        long now = System.currentTimeMillis();
        long last = mPrefs.getLong(PREF_LAST_UPD_CHECK, 0L);
        if (now - last < UPDATE_CHECK_INTERVAL_MS) return;

        final String curVer = getVersionName();
        UpdateChecker.checkLatest(curVer, new UpdateChecker.CheckCallback() {
            @Override
            public void onUpToDate(String latestTag) {
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        if (isFinishing() || isDestroyed() || mPrefs == null) return;
                        mPrefs.edit()
                                .putLong(PREF_LAST_UPD_CHECK, System.currentTimeMillis())
                                .remove(PREF_AVAIL_UPD_TAG)
                                .apply();
                        updateBadgeVisuals();
                    }
                });
            }

            @Override
            public void onUpdateAvailable(final UpdateChecker.ReleaseInfo info) {
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        if (isFinishing() || isDestroyed() || mPrefs == null) return;
                        mPrefs.edit()
                                .putLong(PREF_LAST_UPD_CHECK, System.currentTimeMillis())
                                .putString(PREF_AVAIL_UPD_TAG, info.tagName)
                                .apply();
                        updateBadgeVisuals();
                    }
                });
            }

            @Override
            public void onError(String message) {
                // Silent check: ignore offline/network errors without bothering the user
            }
        });
    }

    private void startExportBackup() {
        try {
            Intent intent = new Intent(Intent.ACTION_CREATE_DOCUMENT);
            intent.addCategory(Intent.CATEGORY_OPENABLE);
            intent.setType("application/json");
            intent.putExtra(Intent.EXTRA_TITLE, "NothingLayer_backup.json");
            startActivityForResult(intent, REQ_EXPORT_BACKUP);
        } catch (Throwable t) {
            Toast.makeText(this, s("backup_error"), Toast.LENGTH_SHORT).show();
        }
    }

    private void startImportBackup() {
        try {
            Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
            intent.addCategory(Intent.CATEGORY_OPENABLE);
            intent.setType("*/*");
            intent.putExtra(Intent.EXTRA_MIME_TYPES, new String[]{"application/json", "text/plain", "application/octet-stream"});
            startActivityForResult(intent, REQ_IMPORT_BACKUP);
        } catch (Throwable t) {
            Toast.makeText(this, s("backup_error"), Toast.LENGTH_SHORT).show();
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (resultCode != RESULT_OK || data == null || data.getData() == null) return;
        Uri uri = data.getData();
        if (requestCode == REQ_EXPORT_BACKUP) {
            exportBackupToUri(uri);
        } else if (requestCode == REQ_IMPORT_BACKUP) {
            importBackupFromUri(uri);
        }
    }

    private void exportBackupToUri(Uri uri) {
        try {
            JSONObject root = new JSONObject();
            root.put("app", "NothingLayer");
            root.put("version", getVersionName());
            root.put("exported_at", System.currentTimeMillis());

            JSONObject prefsJson = new JSONObject();
            Map<String, ?> all = mPrefs.getAll();
            for (Map.Entry<String, ?> e : all.entrySet()) {
                String k = e.getKey();
                Object v = e.getValue();
                if (k == null || v == null || k.startsWith("_internal_")) continue;
                JSONObject item = new JSONObject();
                if (v instanceof Boolean) {
                    item.put("t", "b");
                    item.put("v", v);
                } else if (v instanceof Integer) {
                    item.put("t", "i");
                    item.put("v", v);
                } else if (v instanceof Long) {
                    item.put("t", "l");
                    item.put("v", v);
                } else if (v instanceof Float) {
                    item.put("t", "f");
                    item.put("v", ((Float) v).doubleValue());
                } else if (v instanceof String) {
                    item.put("t", "s");
                    item.put("v", v);
                } else {
                    continue;
                }
                prefsJson.put(k, item);
            }
            root.put("prefs", prefsJson);

            final byte[] bytes = root.toString(2).getBytes(StandardCharsets.UTF_8);
            new Thread(new Runnable() {
                @Override
                public void run() {
                    boolean ok = false;
                    try (OutputStream os = getContentResolver().openOutputStream(uri, "wt")) {
                        if (os == null) throw new IllegalStateException("null stream");
                        os.write(bytes);
                        os.flush();
                        ok = true;
                    } catch (Throwable ignored) {}
                    final boolean success = ok;
                    runOnUiThread(new Runnable() {
                        @Override
                        public void run() {
                            Toast.makeText(SettingsActivity.this,
                                    s(success ? "backup_export_ok" : "backup_error"),
                                    Toast.LENGTH_SHORT).show();
                        }
                    });
                }
            }).start();
        } catch (Throwable t) {
            Toast.makeText(this, s("backup_error"), Toast.LENGTH_SHORT).show();
        }
    }

    private void importBackupFromUri(final Uri uri) {
        new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    final int maxBytes = 256 * 1024;
                    java.io.ByteArrayOutputStream baos = new java.io.ByteArrayOutputStream();
                    try (InputStream is = getContentResolver().openInputStream(uri)) {
                        if (is == null) throw new IllegalStateException("null stream");
                        byte[] buf = new byte[4096];
                        int n;
                        int total = 0;
                        while ((n = is.read(buf)) != -1) {
                            total += n;
                            if (total > maxBytes) throw new IllegalStateException("backup too large");
                            baos.write(buf, 0, n);
                        }
                    }
                    final JSONObject root = new JSONObject(baos.toString("UTF-8"));
                    if (!"NothingLayer".equals(root.optString("app"))) {
                        throw new IllegalStateException("wrong app");
                    }
                    final JSONObject prefsJson = root.getJSONObject("prefs");
                    runOnUiThread(new Runnable() {
                        @Override
                        public void run() {
                            try {
                                SharedPreferences.Editor ed = mPrefs.edit();
                                // Remove existing user keys first so settings that were at default during export reset cleanly
                                for (String existingKey : mPrefs.getAll().keySet()) {
                                    if (existingKey != null && !existingKey.startsWith("_internal_")) {
                                        ed.remove(existingKey);
                                    }
                                }
                                Iterator<String> keys = prefsJson.keys();
                                while (keys.hasNext()) {
                                    String k = keys.next();
                                    if (k == null || k.startsWith("_internal_")) continue;
                                    JSONObject item = prefsJson.optJSONObject(k);
                                    if (item == null) continue;
                                    String t = item.optString("t");
                                    if ("b".equals(t)) {
                                        ed.putBoolean(k, item.optBoolean("v"));
                                    } else if ("i".equals(t)) {
                                        ed.putInt(k, item.optInt("v"));
                                    } else if ("l".equals(t)) {
                                        ed.putLong(k, item.optLong("v"));
                                    } else if ("f".equals(t)) {
                                        ed.putFloat(k, (float) item.optDouble("v"));
                                    } else if ("s".equals(t)) {
                                        ed.putString(k, item.optString("v", ""));
                                    }
                                }
                                ed.apply();
                                LiveIconGenerator.clearCache();
                                BlurPrefs.broadcastAll(SettingsActivity.this, mPrefs);
                                rebuildUi();
                                Toast.makeText(SettingsActivity.this, s("backup_import_ok"), Toast.LENGTH_SHORT).show();
                            } catch (Throwable t) {
                                Toast.makeText(SettingsActivity.this, s("backup_error"), Toast.LENGTH_SHORT).show();
                            }
                        }
                    });
                } catch (Throwable t) {
                    runOnUiThread(new Runnable() {
                        @Override
                        public void run() {
                            Toast.makeText(SettingsActivity.this, s("backup_error"), Toast.LENGTH_SHORT).show();
                        }
                    });
                }
            }
        }).start();
    }

    private GradientDrawable makeRoundedBg(int fillColor, int strokeColor, int radiusPx) {
        GradientDrawable gd = new GradientDrawable();
        gd.setShape(GradientDrawable.RECTANGLE);
        gd.setColor(fillColor);
        gd.setCornerRadius(radiusPx);
        if (strokeColor != 0) {
            gd.setStroke(Math.max(1, dp(1)), strokeColor);
        }
        return gd;
    }
}
