package com.nothing.blurshortcuts;

import android.app.Activity;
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
import android.view.WindowInsetsController;
import android.widget.CompoundButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

/**
 * Nothing OS–styled settings UI for toggling blur per system component.
 * Accessible both from the app launcher and from LSPosed Manager (MODULE_SETTINGS).
 */
public class SettingsActivity extends Activity {

    private SharedPreferences mPrefs;
    private boolean mWorldReadable = false;
    private boolean mIsDark = false;
    private boolean mIsRu = false;
    private float mDensity = 1f;
    private final Map<String, Switch> mSwitches = new LinkedHashMap<>();
    private boolean mSuppressListeners = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        mDensity = getResources().getDisplayMetrics().density;
        int uiMode = getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK;
        mIsDark = (uiMode == Configuration.UI_MODE_NIGHT_YES);
        String lang = Locale.getDefault().getLanguage();
        mIsRu = "ru".equalsIgnoreCase(lang) || "uk".equalsIgnoreCase(lang) || "be".equalsIgnoreCase(lang);

        boolean[] wr = new boolean[1];
        mPrefs = BlurPrefs.openPrefs(this, wr);
        mWorldReadable = wr[0];

        setContentView(buildContentView());
        setupWindowColors();
    }

    private int dp(float v) {
        return Math.round(v * mDensity);
    }

    private String t(String ru, String en) {
        return mIsRu ? ru : en;
    }

    private void setupWindowColors() {
        Window w = getWindow();
        int bgColor = mIsDark ? 0xFF0A0A0A : 0xFFF4F4F6;
        w.setStatusBarColor(bgColor);
        w.setNavigationBarColor(bgColor);
        if (Build.VERSION.SDK_INT >= 30) {
            WindowInsetsController ctrl = w.getInsetsController();
            if (ctrl != null) {
                int mask = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS
                        | WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS;
                ctrl.setSystemBarsAppearance(mIsDark ? 0 : mask, mask);
            }
        }
    }

    private View buildContentView() {
        int bgColor = mIsDark ? 0xFF0A0A0A : 0xFFF4F4F6;
        int cardBg = mIsDark ? 0xFF161618 : 0xFFFFFFFF;
        int cardBorder = mIsDark ? 0x22FFFFFF : 0x16000000;
        int textPrimary = mIsDark ? 0xFFF5F5F7 : 0xFF111114;
        int textSecondary = mIsDark ? 0xFF9A9AA2 : 0xFF64646E;
        int accentRed = 0xFFD71921; // Signature Nothing OS Red

        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(bgColor);
        scroll.setFitsSystemWindows(true);
        scroll.setVerticalScrollBarEnabled(false);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(18), dp(22), dp(18), dp(36));
        scroll.addView(root, new ScrollView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        // 1. Header Card
        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setPadding(dp(18), dp(18), dp(18), dp(18));
        header.setBackground(makeRoundedBg(cardBg, cardBorder, dp(24)));

        ImageView icon = new ImageView(this);
        int iconRes = getResources().getIdentifier("ic_launcher", "drawable", getPackageName());
        if (iconRes != 0) icon.setImageResource(iconRes);
        LinearLayout.LayoutParams iconLp = new LinearLayout.LayoutParams(dp(52), dp(52));
        iconLp.setMarginEnd(dp(14));
        header.addView(icon, iconLp);

        LinearLayout titleCol = new LinearLayout(this);
        titleCol.setOrientation(LinearLayout.VERTICAL);

        TextView appTitle = new TextView(this);
        appTitle.setText("NothingBlurShortcuts");
        appTitle.setTextColor(textPrimary);
        appTitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 19);
        appTitle.setTypeface(Typeface.DEFAULT_BOLD);
        titleCol.addView(appTitle);

        String verName = "1.3.0";
        try {
            PackageInfo pi = getPackageManager().getPackageInfo(getPackageName(), 0);
            if (pi != null && pi.versionName != null) verName = pi.versionName;
        } catch (Throwable ignored) {}

        LinearLayout badgeRow = new LinearLayout(this);
        badgeRow.setOrientation(LinearLayout.HORIZONTAL);
        badgeRow.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams badgeRowLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        badgeRowLp.topMargin = dp(6);

        TextView statusBadge = new TextView(this);
        statusBadge.setText(mWorldReadable
                ? t("● LSPOSED АКТИВЕН", "● LSPOSED ACTIVE")
                : t("● НЕ АКТИВИРОВАН В LSPOSED", "● INACTIVE IN LSPOSED"));
        statusBadge.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f);
        statusBadge.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        statusBadge.setTextColor(mWorldReadable ? (mIsDark ? 0xFF6CE59A : 0xFF15803D) : accentRed);
        statusBadge.setPadding(dp(10), dp(4), dp(10), dp(4));
        statusBadge.setBackground(makeRoundedBg(
                mWorldReadable ? (mIsDark ? 0x2234D399 : 0x1A16A34A) : 0x22D71921,
                0, dp(999)));
        badgeRow.addView(statusBadge);

        TextView verBadge = new TextView(this);
        verBadge.setText("v" + verName);
        verBadge.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f);
        verBadge.setTypeface(Typeface.MONOSPACE);
        verBadge.setTextColor(textSecondary);
        verBadge.setPadding(dp(8), dp(4), dp(8), dp(4));
        LinearLayout.LayoutParams verLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        verLp.setMarginStart(dp(6));
        badgeRow.addView(verBadge, verLp);

        titleCol.addView(badgeRow, badgeRowLp);
        header.addView(titleCol, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        root.addView(header, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        // 2. Lockscreen Section
        addSectionTitle(root, t("ЭКРАН БЛОКИРОВКИ", "LOCKSCREEN"), textSecondary);
        LinearLayout lsCard = createCard(cardBg, cardBorder);
        addToggleRow(lsCard, BlurPrefs.KEY_LOCKSCREEN_SHORTCUTS,
                t("Ярлыки экрана блокировки", "Lockscreen shortcuts"),
                t("Левая и правая кнопки внизу экрана блокировки", "Bottom-left and bottom-right lockscreen buttons"),
                textPrimary, textSecondary, false);
        addDivider(lsCard, cardBorder);
        addToggleRow(lsCard, BlurPrefs.KEY_LOCKSCREEN_NOTIFICATIONS,
                t("Уведомления на экране блокировки", "Lockscreen notifications"),
                t("Динамический блюр обоев на карточках (шторка остаётся стоковой)", "Dynamic wallpaper blur on lockscreen cards (shade stays stock)"),
                textPrimary, textSecondary, true);
        root.addView(lsCard);

        // 3. SystemUI Popups Section
        addSectionTitle(root, t("ВСПЛЫВАЮЩИЕ ЭЛЕМЕНТЫ", "FLOATING OVERLAYS"), textSecondary);
        LinearLayout sysCard = createCard(cardBg, cardBorder);
        addToggleRow(sysCard, BlurPrefs.KEY_HUN_BLUR,
                t("Всплывающие уведомления (HUN)", "Heads-Up notifications (HUN)"),
                t("Живой блюр и 1:1 анимация раскрытия/скрытия", "Live frosted blur with 1:1 expand/shrink animation"),
                textPrimary, textSecondary, false);
        addDivider(sysCard, cardBorder);
        addToggleRow(sysCard, BlurPrefs.KEY_VOLUME_BLUR,
                t("Панель громкости", "Volume panel"),
                t("Живой блюр на регуляторе громкости по кнопкам", "Live frosted blur on the volume slider panel"),
                textPrimary, textSecondary, true);
        root.addView(sysCard);

        // 4. Recents / Nothing Launcher Section
        addSectionTitle(root, t("НЕДАВНИЕ ПРИЛОЖЕНИЯ (LAUNCHER)", "RECENTS (NOTHING LAUNCHER)"), textSecondary);
        LinearLayout recCard = createCard(cardBg, cardBorder);
        addToggleRow(recCard, BlurPrefs.KEY_RECENTS_PILL,
                t("Верхняя таблетка приложения", "Top app pill"),
                t("Живой блюр контента карточки под названием приложения", "Live blur of the app preview behind the top pill"),
                textPrimary, textSecondary, false);
        addDivider(recCard, cardBorder);
        addToggleRow(recCard, BlurPrefs.KEY_RECENTS_MENU,
                t("Выпадающее меню приложения", "App dropdown menu"),
                t("Живой блюр меню (О приложении, Разделить экран и т.д.)", "Live blur for the dropdown action menu"),
                textPrimary, textSecondary, false);
        addDivider(recCard, cardBorder);
        addToggleRow(recCard, BlurPrefs.KEY_RECENTS_CLEAR_ALL,
                t("Кнопка «Очистить все»", "«Clear all» button"),
                t("Живой блюр обоев на таблетке «Очистить все»", "Live wallpaper blur on the Clear All pill"),
                textPrimary, textSecondary, false);
        addDivider(recCard, cardBorder);
        addToggleRow(recCard, BlurPrefs.KEY_RECENTS_NO_MENU_DIM,
                t("Без затемнения при открытии меню", "No dimming when menu opens"),
                t("Оставлять карточку яркой при открытии меню из таблетки", "Keep the app card bright when opening the dropdown menu"),
                textPrimary, textSecondary, true);
        root.addView(recCard);

        // 5. Actions Row (Enable All / Disable All)
        LinearLayout btnRow = new LinearLayout(this);
        btnRow.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams btnRowLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        btnRowLp.topMargin = dp(20);

        TextView enableAllBtn = createPillButton(
                t("Включить всё", "Enable all"),
                mIsDark ? 0xFF1F1F23 : 0xFFE8E8EE,
                textPrimary,
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        setAllEnabled(true);
                    }
                });
        LinearLayout.LayoutParams b1Lp = new LinearLayout.LayoutParams(0, dp(46), 1f);
        b1Lp.setMarginEnd(dp(8));
        btnRow.addView(enableAllBtn, b1Lp);

        TextView disableAllBtn = createPillButton(
                t("Выключить всё", "Disable all"),
                mIsDark ? 0xFF1F1F23 : 0xFFE8E8EE,
                textPrimary,
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        setAllEnabled(false);
                    }
                });
        LinearLayout.LayoutParams b2Lp = new LinearLayout.LayoutParams(0, dp(46), 1f);
        b2Lp.setMarginStart(dp(8));
        btnRow.addView(disableAllBtn, b2Lp);

        root.addView(btnRow, btnRowLp);

        // 6. Footer Hint
        TextView hint = new TextView(this);
        hint.setText(t(
                "Изменения применяются мгновенно без перезагрузки. Для обновления уже открытых карточек недавних приложений просто закройте и снова откройте экран недавних.",
                "Changes apply immediately without rebooting. For already-cached Recents cards, simply close and reopen Recents."));
        hint.setTextColor(textSecondary);
        hint.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        hint.setLineSpacing(dp(3), 1f);
        hint.setPadding(dp(6), dp(16), dp(6), dp(8));
        root.addView(hint);

        return scroll;
    }

    private void addSectionTitle(LinearLayout parent, String title, int color) {
        TextView tv = new TextView(this);
        tv.setText(title);
        tv.setTextColor(color);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
        tv.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        tv.setLetterSpacing(0.08f);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(20);
        lp.bottomMargin = dp(8);
        lp.leftMargin = dp(8);
        parent.addView(tv, lp);
    }

    private LinearLayout createCard(int bgColor, int borderColor) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(makeRoundedBg(bgColor, borderColor, dp(22)));
        card.setClipToOutline(true);
        return card;
    }

    private void addDivider(LinearLayout card, int color) {
        View div = new View(this);
        div.setBackgroundColor(color);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, dp(0.75f)));
        lp.leftMargin = dp(18);
        lp.rightMargin = dp(18);
        card.addView(div, lp);
    }

    private void addToggleRow(LinearLayout card, final String key, String title, String subtitle,
                              int textPrimary, int textSecondary, boolean isLast) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(18), dp(15), dp(16), dp(15));
        row.setClickable(true);
        row.setFocusable(true);
        row.setBackground(new RippleDrawable(
                ColorStateList.valueOf(mIsDark ? 0x1AFFFFFF : 0x12000000), null, null));

        LinearLayout textCol = new LinearLayout(this);
        textCol.setOrientation(LinearLayout.VERTICAL);

        TextView titleView = new TextView(this);
        titleView.setText(title);
        titleView.setTextColor(textPrimary);
        titleView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15.5f);
        titleView.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        textCol.addView(titleView);

        TextView subView = new TextView(this);
        subView.setText(subtitle);
        subView.setTextColor(textSecondary);
        subView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        LinearLayout.LayoutParams subLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        subLp.topMargin = dp(2);
        textCol.addView(subView, subLp);

        LinearLayout.LayoutParams colLp = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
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
            public void onClick(View v) {
                sw.toggle();
            }
        });

        card.addView(row, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
    }

    private void styleSwitch(Switch sw) {
        int thumbOn = mIsDark ? 0xFF0A0A0A : 0xFFFFFFFF;
        int thumbOff = mIsDark ? 0xFFB0B0B8 : 0xFFFFFFFF;
        int trackOn = mIsDark ? 0xFFF5F5F7 : 0xFF111114;
        int trackOff = mIsDark ? 0xFF333338 : 0xFFCFCFD6;

        GradientDrawable onTrack = new GradientDrawable();
        onTrack.setShape(GradientDrawable.RECTANGLE);
        onTrack.setCornerRadius(dp(999));
        onTrack.setColor(trackOn);
        onTrack.setSize(dp(48), dp(28));

        GradientDrawable offTrack = new GradientDrawable();
        offTrack.setShape(GradientDrawable.RECTANGLE);
        offTrack.setCornerRadius(dp(999));
        offTrack.setColor(trackOff);
        offTrack.setSize(dp(48), dp(28));

        StateListDrawable track = new StateListDrawable();
        track.addState(new int[]{android.R.attr.state_checked}, onTrack);
        track.addState(new int[]{}, offTrack);
        sw.setTrackDrawable(track);

        GradientDrawable onThumb = new GradientDrawable();
        onThumb.setShape(GradientDrawable.OVAL);
        onThumb.setColor(thumbOn);
        onThumb.setStroke(dp(3), Color.TRANSPARENT);
        onThumb.setSize(dp(26), dp(26));

        GradientDrawable offThumb = new GradientDrawable();
        offThumb.setShape(GradientDrawable.OVAL);
        offThumb.setColor(thumbOff);
        offThumb.setStroke(dp(3), Color.TRANSPARENT);
        offThumb.setSize(dp(26), dp(26));

        StateListDrawable thumb = new StateListDrawable();
        thumb.addState(new int[]{android.R.attr.state_checked}, onThumb);
        thumb.addState(new int[]{}, offThumb);
        sw.setThumbDrawable(thumb);
        sw.setShowText(false);
    }

    private TextView createPillButton(String label, int bgColor, int textColor, View.OnClickListener click) {
        TextView btn = new TextView(this);
        btn.setText(label);
        btn.setTextColor(textColor);
        btn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        btn.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        btn.setGravity(Gravity.CENTER);
        btn.setClickable(true);
        btn.setFocusable(true);
        GradientDrawable bg = makeRoundedBg(bgColor, 0, dp(999));
        btn.setBackground(new RippleDrawable(
                ColorStateList.valueOf(mIsDark ? 0x26FFFFFF : 0x1A000000), bg, null));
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
        ed.commit();
        mSuppressListeners = false;
        BlurPrefs.broadcastAll(this, mPrefs);
        Toast.makeText(this,
                enabled ? t("Весь блюр включён", "All blur enabled")
                        : t("Весь блюр выключен", "All blur disabled"),
                Toast.LENGTH_SHORT).show();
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
