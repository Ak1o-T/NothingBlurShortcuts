package com.nothing.blurshortcuts;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.content.SharedPreferences;
import android.content.pm.PackageInfo;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.graphics.drawable.StateListDrawable;
import android.os.Build;
import android.os.Bundle;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.view.animation.DecelerateInterpolator;
import android.widget.CompoundButton;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Nothing OS–styled settings app with 2 bottom navigation tabs (Blur / Settings),
 * full theme engine (System, Light, Dark [Standard/AMOLED], Material You [Standard/AMOLED]),
 * and built-in localization for 10 popular languages.
 */
public class SettingsActivity extends Activity {

    private static final int TAB_BLUR = 0;
    private static final int TAB_SETTINGS = 1;

    private SharedPreferences mPrefs;
    private boolean mWorldReadable = false;
    private float mDensity = 1f;
    private int mCurrentTab = TAB_BLUR;
    private String mLang = "en";
    private ThemePalette mPal;
    private final Map<String, Switch> mSwitches = new LinkedHashMap<>();
    private boolean mSuppressListeners = false;
    private ScrollView mBlurPage;
    private ScrollView mSettingsPage;
    private View mNavIndicator;
    private FrameLayout mNavPillHost;
    private TextView mTabBlurTv;
    private TextView mTabSettingsTv;
    private AlertDialog mLangDialog;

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
        super.onDestroy();
    }

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putInt("tab", mCurrentTab);
    }

    private void rebuildUi() {
        mLang = AppStrings.resolveLang(mPrefs.getString(BlurPrefs.KEY_APP_LANGUAGE, BlurPrefs.LANG_SYSTEM));
        mPal = computePalette();
        mSwitches.clear();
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

        // Pre-build both pages so switching tabs animates smoothly without rebuilding or losing scroll position
        mBlurPage = createTabScrollPage();
        buildBlurTab((LinearLayout) mBlurPage.getChildAt(0));
        mBlurPage.setVisibility(mCurrentTab == TAB_BLUR ? View.VISIBLE : View.GONE);
        tabContainer.addView(mBlurPage, new FrameLayout.LayoutParams(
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
        mTabSettingsTv = createNavTab(TAB_SETTINGS, s("tab_settings"));
        bar.addView(mTabBlurTv, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f));
        bar.addView(mTabSettingsTv, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f));
        mNavPillHost.addView(bar, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        mNavPillHost.addOnLayoutChangeListener(new View.OnLayoutChangeListener() {
            @Override
            public void onLayoutChange(View v, int l, int t, int r, int b, int ol, int ot, int or, int ob) {
                int w = r - l;
                if (w <= 0 || mNavIndicator == null) return;
                int halfW = w / 2;
                ViewGroup.LayoutParams ilp = mNavIndicator.getLayoutParams();
                if (ilp.width != halfW) {
                    ilp.width = halfW;
                    mNavIndicator.setLayoutParams(ilp);
                    boolean isRtl = (v.getLayoutDirection() == View.LAYOUT_DIRECTION_RTL);
                    float targetX = (mCurrentTab == TAB_BLUR) ? (isRtl ? (float) halfW : 0f) : (isRtl ? 0f : (float) halfW);
                    mNavIndicator.setTranslationX(targetX);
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

    private void switchTab(int newTab) {
        if (newTab == mCurrentTab) return;
        int oldTab = mCurrentTab;
        mCurrentTab = newTab;

        final View outView = (oldTab == TAB_BLUR) ? mBlurPage : mSettingsPage;
        final View inView = (newTab == TAB_BLUR) ? mBlurPage : mSettingsPage;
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
                            if ((mCurrentTab == TAB_BLUR && outView == mSettingsPage)
                                    || (mCurrentTab == TAB_SETTINGS && outView == mBlurPage)) {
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

        // Slide the bottom nav pill indicator smoothly (RTL-aware)
        if (mNavIndicator != null && mNavPillHost != null && mNavPillHost.getWidth() > 0) {
            boolean isRtl = (mNavPillHost.getLayoutDirection() == View.LAYOUT_DIRECTION_RTL);
            float halfW = mNavPillHost.getWidth() / 2f;
            float targetX = (newTab == TAB_BLUR) ? (isRtl ? halfW : 0f) : (isRtl ? 0f : halfW);
            mNavIndicator.animate().cancel();
            mNavIndicator.animate()
                    .translationX(targetX)
                    .setDuration(240)
                    .setInterpolator(inInterp)
                    .start();
        }

        // Update active/inactive tab text styling
        if (mTabBlurTv != null && mTabSettingsTv != null) {
            boolean blurActive = (newTab == TAB_BLUR);
            mTabBlurTv.setTextColor(blurActive ? mPal.navTextActive : mPal.navTextInactive);
            mTabBlurTv.setTypeface(blurActive ? Typeface.create("sans-serif-medium", Typeface.BOLD)
                    : Typeface.create("sans-serif-medium", Typeface.NORMAL));
            mTabSettingsTv.setTextColor(!blurActive ? mPal.navTextActive : mPal.navTextInactive);
            mTabSettingsTv.setTypeface(!blurActive ? Typeface.create("sans-serif-medium", Typeface.BOLD)
                    : Typeface.create("sans-serif-medium", Typeface.NORMAL));
        }
    }

    // ==================== TAB 0: BLUR CONTROLS ====================

    private void buildBlurTab(LinearLayout root) {
        root.addView(buildHeaderCard(), new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        // Lockscreen
        addSectionTitle(root, s("sec_lockscreen"));
        LinearLayout lsCard = createCard();
        addBlurToggleRow(lsCard, BlurPrefs.KEY_LOCKSCREEN_SHORTCUTS, s("ls_shortcuts_t"), s("ls_shortcuts_s"));
        addDivider(lsCard);
        addBlurToggleRow(lsCard, BlurPrefs.KEY_LOCKSCREEN_NOTIFICATIONS, s("ls_notifs_t"), s("ls_notifs_s"));
        root.addView(lsCard);

        // Floating Overlays
        addSectionTitle(root, s("sec_floating"));
        LinearLayout sysCard = createCard();
        addBlurToggleRow(sysCard, BlurPrefs.KEY_HUN_BLUR, s("hun_t"), s("hun_s"));
        addDivider(sysCard);
        addBlurToggleRow(sysCard, BlurPrefs.KEY_VOLUME_BLUR, s("vol_t"), s("vol_s"));
        root.addView(sysCard);

        // Recents
        addSectionTitle(root, s("sec_recents"));
        LinearLayout recCard = createCard();
        addBlurToggleRow(recCard, BlurPrefs.KEY_RECENTS_PILL, s("rec_pill_t"), s("rec_pill_s"));
        addDivider(recCard);
        addBlurToggleRow(recCard, BlurPrefs.KEY_RECENTS_MENU, s("rec_menu_t"), s("rec_menu_s"));
        addDivider(recCard);
        addBlurToggleRow(recCard, BlurPrefs.KEY_RECENTS_CLEAR_ALL, s("rec_clear_t"), s("rec_clear_s"));
        addDivider(recCard);
        addBlurToggleRow(recCard, BlurPrefs.KEY_RECENTS_NO_MENU_DIM, s("rec_nodim_t"), s("rec_nodim_s"));
        root.addView(recCard);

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
        int iconRes = getResources().getIdentifier("ic_launcher", "drawable", getPackageName());
        if (iconRes != 0) icon.setImageResource(iconRes);
        LinearLayout.LayoutParams iconLp = new LinearLayout.LayoutParams(dp(50), dp(50));
        iconLp.setMarginEnd(dp(14));
        header.addView(icon, iconLp);

        LinearLayout titleCol = new LinearLayout(this);
        titleCol.setOrientation(LinearLayout.VERTICAL);

        TextView appTitle = new TextView(this);
        appTitle.setText("NothingBlurShortcuts");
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

    // ==================== TAB 1: APP SETTINGS (THEME & LANGUAGE) ====================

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

        // 3. About section
        addSectionTitle(root, s("sec_about"));
        LinearLayout aboutCard = createCard();
        LinearLayout aboutRow = new LinearLayout(this);
        aboutRow.setOrientation(LinearLayout.VERTICAL);
        aboutRow.setPadding(dp(18), dp(16), dp(18), dp(16));

        TextView nameTv = new TextView(this);
        nameTv.setText("NothingBlurShortcuts  v" + getVersionName());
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
        root.addView(aboutCard);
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
                mPrefs.edit().putString(BlurPrefs.KEY_APP_THEME, themeKey).apply();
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
                mPrefs.edit().putBoolean(key, isChecked).apply();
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
                            mPrefs.edit().putString(BlurPrefs.KEY_APP_LANGUAGE, AppStrings.LANG_CODES[which]).apply();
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
        return "1.3.0";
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
                mPrefs.edit().putBoolean(key, isChecked).apply();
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

    private void setAllEnabled(boolean enabled) {
        SharedPreferences.Editor ed = mPrefs.edit();
        mSuppressListeners = true;
        for (Map.Entry<String, Switch> e : mSwitches.entrySet()) {
            ed.putBoolean(e.getKey(), enabled);
            e.getValue().setChecked(enabled);
        }
        ed.apply();
        mSuppressListeners = false;
        BlurPrefs.broadcastAll(this, mPrefs);
        Toast.makeText(this, enabled ? s("toast_all_on") : s("toast_all_off"), Toast.LENGTH_SHORT).show();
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
