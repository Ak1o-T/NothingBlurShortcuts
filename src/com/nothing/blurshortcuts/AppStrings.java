package com.nothing.blurshortcuts;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/**
 * Lightweight built-in localization for NothingBlurShortcuts Settings UI.
 * Supports System auto-detection + 10 popular languages.
 */
public final class AppStrings {

    public static final String[] LANG_CODES = {
            BlurPrefs.LANG_SYSTEM,
            "ru", "en", "zh", "es", "de", "fr", "pt", "ja", "ko", "uk"
    };

    public static final String[] LANG_NATIVE_NAMES = {
            null, // resolved dynamically as localized "System"
            "Русский",
            "English",
            "中文 (简体)",
            "Español",
            "Deutsch",
            "Français",
            "Português",
            "日本語",
            "한국어",
            "Українська"
    };

    private static final Map<String, Map<String, String>> DICT = new HashMap<>();

    static {
        // English (base fallback)
        Map<String, String> en = new HashMap<>();
        en.put("tab_blur", "Blur");
        en.put("tab_settings", "Settings");
        en.put("status_active", "● LSPOSED ACTIVE");
        en.put("status_inactive", "● INACTIVE IN LSPOSED");
        en.put("sec_lockscreen", "LOCKSCREEN");
        en.put("ls_shortcuts_t", "Lockscreen shortcuts");
        en.put("ls_shortcuts_s", "Bottom-left and bottom-right lockscreen buttons");
        en.put("ls_notifs_t", "Lockscreen notifications");
        en.put("ls_notifs_s", "Dynamic wallpaper blur on lockscreen cards (shade stays stock)");
        en.put("sec_floating", "FLOATING OVERLAYS");
        en.put("hun_t", "Heads-Up notifications (HUN)");
        en.put("hun_s", "Live frosted blur with 1:1 expand/shrink animation");
        en.put("vol_t", "Volume panel");
        en.put("vol_s", "Live frosted blur on the volume slider panel");
        en.put("sec_recents", "RECENTS (NOTHING LAUNCHER)");
        en.put("rec_pill_t", "Top app pill");
        en.put("rec_pill_s", "Live blur of the app preview behind the top pill");
        en.put("rec_menu_t", "App dropdown menu");
        en.put("rec_menu_s", "Live blur for the dropdown action menu");
        en.put("rec_clear_t", "«Clear all» button");
        en.put("rec_clear_s", "Live wallpaper blur on the Clear All pill");
        en.put("rec_nodim_t", "No dimming when menu opens");
        en.put("rec_nodim_s", "Keep the app card bright when opening the dropdown menu");
        en.put("btn_enable_all", "Enable all");
        en.put("btn_disable_all", "Disable all");
        en.put("toast_all_on", "All blur enabled");
        en.put("toast_all_off", "All blur disabled");
        en.put("hint_live", "Changes apply immediately without rebooting. For already-cached Recents cards, simply close and reopen Recents.");
        en.put("sec_theme", "APPEARANCE");
        en.put("theme_system", "System");
        en.put("theme_system_s", "Follow device light/dark mode");
        en.put("theme_light", "Light");
        en.put("theme_light_s", "Clean light Nothing OS palette");
        en.put("theme_dark", "Dark");
        en.put("theme_dark_s", "Standard dark or pitch-black AMOLED");
        en.put("theme_material", "Material You");
        en.put("theme_material_s", "Dynamic wallpaper colors (Android 12+)");
        en.put("amoled_mode_t", "AMOLED pure black");
        en.put("amoled_mode_s", "Switch between standard dark surface and #000000 black");
        en.put("mat_amoled_t", "Material AMOLED");
        en.put("mat_amoled_s", "Switch between standard Material surface and #000000 black");
        en.put("sec_language", "LANGUAGE");
        en.put("lang_row_t", "App language");
        en.put("lang_system", "System default");
        en.put("lang_dialog_title", "Select language");
        en.put("sec_about", "ABOUT");
        en.put("about_desc", "Real-time frosted glass blur module for Nothing OS.");
        DICT.put("en", en);

        // Russian
        Map<String, String> ru = new HashMap<>();
        ru.put("tab_blur", "Блюр");
        ru.put("tab_settings", "Настройки");
        ru.put("status_active", "● LSPOSED АКТИВЕН");
        ru.put("status_inactive", "● НЕ АКТИВИРОВАН В LSPOSED");
        ru.put("sec_lockscreen", "ЭКРАН БЛОКИРОВКИ");
        ru.put("ls_shortcuts_t", "Ярлыки экрана блокировки");
        ru.put("ls_shortcuts_s", "Левая и правая кнопки внизу экрана блокировки");
        ru.put("ls_notifs_t", "Уведомления на экране блокировки");
        ru.put("ls_notifs_s", "Динамический блюр обоев на карточках (шторка остаётся стоковой)");
        ru.put("sec_floating", "ВСПЛЫВАЮЩИЕ ЭЛЕМЕНТЫ");
        ru.put("hun_t", "Всплывающие уведомления (HUN)");
        ru.put("hun_s", "Живой блюр и 1:1 анимация раскрытия/скрытия");
        ru.put("vol_t", "Панель громкости");
        ru.put("vol_s", "Живой блюр на регуляторе громкости по кнопкам");
        ru.put("sec_recents", "НЕДАВНИЕ ПРИЛОЖЕНИЯ (LAUNCHER)");
        ru.put("rec_pill_t", "Верхняя таблетка приложения");
        ru.put("rec_pill_s", "Живой блюр контента карточки под названием приложения");
        ru.put("rec_menu_t", "Выпадающее меню приложения");
        ru.put("rec_menu_s", "Живой блюр меню (О приложении, Разделить экран и т.д.)");
        ru.put("rec_clear_t", "Кнопка «Очистить все»");
        ru.put("rec_clear_s", "Живой блюр обоев на таблетке «Очистить все»");
        ru.put("rec_nodim_t", "Без затемнения при открытии меню");
        ru.put("rec_nodim_s", "Оставлять карточку яркой при открытии меню из таблетки");
        ru.put("btn_enable_all", "Включить всё");
        ru.put("btn_disable_all", "Выключить всё");
        ru.put("toast_all_on", "Весь блюр включён");
        ru.put("toast_all_off", "Весь блюр выключен");
        ru.put("hint_live", "Изменения применяются мгновенно без перезагрузки. Для обновления уже открытых карточек недавних просто закройте и снова откройте их.");
        ru.put("sec_theme", "ОФОРМЛЕНИЕ");
        ru.put("theme_system", "Системная");
        ru.put("theme_system_s", "Следовать светлой или тёмной теме системы");
        ru.put("theme_light", "Светлая");
        ru.put("theme_light_s", "Светлая палитра в стиле Nothing OS");
        ru.put("theme_dark", "Тёмная");
        ru.put("theme_dark_s", "Обычный тёмный или чисто чёрный AMOLED");
        ru.put("theme_material", "Material You");
        ru.put("theme_material_s", "Динамические цвета обоев (Android 12+)");
        ru.put("amoled_mode_t", "AMOLED (чисто чёрный)");
        ru.put("amoled_mode_s", "Переключение между обычным тёмным и чёрным #000000");
        ru.put("mat_amoled_t", "Material AMOLED");
        ru.put("mat_amoled_s", "Переключение между обычным Material и чёрным #000000");
        ru.put("sec_language", "ЯЗЫК");
        ru.put("lang_row_t", "Язык интерфейса");
        ru.put("lang_system", "Системный");
        ru.put("lang_dialog_title", "Выберите язык");
        ru.put("sec_about", "О МОДУЛЕ");
        ru.put("about_desc", "Живой блюр матового стекла в стиле Nothing OS.");
        DICT.put("ru", ru);

        // Simplified Chinese
        Map<String, String> zh = new HashMap<>();
        zh.put("tab_blur", "模糊");
        zh.put("tab_settings", "设置");
        zh.put("status_active", "● LSPOSED 已激活");
        zh.put("status_inactive", "● LSPOSED 未激活");
        zh.put("sec_lockscreen", "锁屏");
        zh.put("ls_shortcuts_t", "锁屏快捷方式");
        zh.put("ls_shortcuts_s", "锁屏左下角和右下角快捷按钮");
        zh.put("ls_notifs_t", "锁屏通知");
        zh.put("ls_notifs_s", "锁屏通知卡片动态壁纸模糊（通知栏保持原生）");
        zh.put("sec_floating", "悬浮组件");
        zh.put("hun_t", "悬浮通知 (HUN)");
        zh.put("hun_s", "实时磨砂模糊与 1:1 展开/收起动画");
        zh.put("vol_t", "音量面板");
        zh.put("vol_s", "按键音量调节面板实时模糊");
        zh.put("sec_recents", "最近任务 (NOTHING 启动器)");
        zh.put("rec_pill_t", "顶部应用胶囊");
        zh.put("rec_pill_s", "实时模糊应用名称下方的卡片内容");
        zh.put("rec_menu_t", "应用下拉菜单");
        zh.put("rec_menu_s", "应用信息、分屏等下拉菜单实时模糊");
        zh.put("rec_clear_t", "「全部清除」按钮");
        zh.put("rec_clear_s", "全部清除胶囊按钮的实时壁纸模糊");
        zh.put("rec_nodim_t", "打开菜单时不压暗卡片");
        zh.put("rec_nodim_s", "展开下拉菜单时保持应用卡片明亮");
        zh.put("btn_enable_all", "全部开启");
        zh.put("btn_disable_all", "全部关闭");
        zh.put("toast_all_on", "已开启全部模糊");
        zh.put("toast_all_off", "已关闭全部模糊");
        zh.put("hint_live", "更改会立即生效，无需重启。对于已缓存的最近任务卡片，重新打开即可刷新。");
        zh.put("sec_theme", "外观主题");
        zh.put("theme_system", "跟随系统");
        zh.put("theme_system_s", "自动切换浅色或深色模式");
        zh.put("theme_light", "浅色");
        zh.put("theme_light_s", "Nothing OS 浅色风格");
        zh.put("theme_dark", "深色");
        zh.put("theme_dark_s", "标准深色或纯黑 AMOLED");
        zh.put("theme_material", "Material You");
        zh.put("theme_material_s", "跟随壁纸动态取色 (Android 12+)");
        zh.put("amoled_mode_t", "AMOLED 纯黑");
        zh.put("amoled_mode_s", "在标准深色与 #000000 纯黑之间切换");
        zh.put("mat_amoled_t", "Material AMOLED");
        zh.put("mat_amoled_s", "在标准 Material 与 #000000 纯黑之间切换");
        zh.put("sec_language", "语言");
        zh.put("lang_row_t", "界面语言");
        zh.put("lang_system", "跟随系统");
        zh.put("lang_dialog_title", "选择语言");
        zh.put("sec_about", "关于");
        zh.put("about_desc", "Nothing OS 实时磨砂玻璃模糊模块。");
        DICT.put("zh", zh);

        // Spanish
        Map<String, String> es = new HashMap<>();
        es.put("tab_blur", "Desenfoque");
        es.put("tab_settings", "Ajustes");
        es.put("status_active", "● LSPOSED ACTIVO");
        es.put("status_inactive", "● INACTIVO EN LSPOSED");
        es.put("sec_lockscreen", "PANTALLA DE BLOQUEO");
        es.put("ls_shortcuts_t", "Accesos directos");
        es.put("ls_shortcuts_s", "Botones inferiores izquierdo y derecho");
        es.put("ls_notifs_t", "Notificaciones en bloqueo");
        es.put("ls_notifs_s", "Desenfoque dinámico del fondo (el panel sigue nativo)");
        es.put("sec_floating", "ELEMENTOS FLOTANTES");
        es.put("hun_t", "Notificaciones emergentes (HUN)");
        es.put("hun_s", "Desenfoque en vivo con animación 1:1");
        es.put("vol_t", "Panel de volumen");
        es.put("vol_s", "Desenfoque en vivo en el control de volumen");
        es.put("sec_recents", "RECIENTES (NOTHING LAUNCHER)");
        es.put("rec_pill_t", "Cápsula superior de app");
        es.put("rec_pill_s", "Desenfoque en vivo del contenido bajo el título");
        es.put("rec_menu_t", "Menú desplegable de app");
        es.put("rec_menu_s", "Desenfoque en vivo para el menú de acciones");
        es.put("rec_clear_t", "Botón «Borrar todo»");
        es.put("rec_clear_s", "Desenfoque del fondo en el botón Borrar todo");
        es.put("rec_nodim_t", "Sin oscurecimiento al abrir menú");
        es.put("rec_nodim_s", "Mantener la tarjeta brillante al abrir el menú");
        es.put("btn_enable_all", "Activar todo");
        es.put("btn_disable_all", "Desactivar todo");
        es.put("toast_all_on", "Todo el desenfoque activado");
        es.put("toast_all_off", "Todo el desenfoque desactivado");
        es.put("hint_live", "Los cambios se aplican al instante sin reiniciar.");
        es.put("sec_theme", "APARIENCIA");
        es.put("theme_system", "Sistema");
        es.put("theme_system_s", "Seguir el tema claro u oscuro del sistema");
        es.put("theme_light", "Claro");
        es.put("theme_light_s", "Paleta clara estilo Nothing OS");
        es.put("theme_dark", "Oscuro");
        es.put("theme_dark_s", "Oscuro estándar o AMOLED negro puro");
        es.put("theme_material", "Material You");
        es.put("theme_material_s", "Colores dinámicos del fondo (Android 12+)");
        es.put("amoled_mode_t", "AMOLED negro puro");
        es.put("amoled_mode_s", "Alternar entre oscuro estándar y #000000");
        es.put("mat_amoled_t", "Material AMOLED");
        es.put("mat_amoled_s", "Alternar entre Material estándar y #000000");
        es.put("sec_language", "IDIOMA");
        es.put("lang_row_t", "Idioma de la app");
        es.put("lang_system", "Predeterminado del sistema");
        es.put("lang_dialog_title", "Seleccionar idioma");
        es.put("sec_about", "ACERCA DE");
        es.put("about_desc", "Módulo de desenfoque cristalino en vivo para Nothing OS.");
        DICT.put("es", es);

        // German
        Map<String, String> de = new HashMap<>();
        de.put("tab_blur", "Unschärfe");
        de.put("tab_settings", "Einstellungen");
        de.put("status_active", "● LSPOSED AKTIV");
        de.put("status_inactive", "● IN LSPOSED INAKTIV");
        de.put("sec_lockscreen", "SPERRBILDSCHIRM");
        de.put("ls_shortcuts_t", "Sperrbildschirm-Shortcuts");
        de.put("ls_shortcuts_s", "Untere linke und rechte Schnellzugriffe");
        de.put("ls_notifs_t", "Sperrbildschirm-Benachrichtigungen");
        de.put("ls_notifs_s", "Dynamische Hintergrundunschärfe auf Karten");
        de.put("sec_floating", "SCHWEBENDE OVERLAYS");
        de.put("hun_t", "Pop-up-Benachrichtigungen (HUN)");
        de.put("hun_s", "Live-Unschärfe mit 1:1 Animation");
        de.put("vol_t", "Lautstärkeregler");
        de.put("vol_s", "Live-Unschärfe für das Lautstärkemenü");
        de.put("sec_recents", "LETZTE APPS (NOTHING LAUNCHER)");
        de.put("rec_pill_t", "Obere App-Leiste");
        de.put("rec_pill_s", "Live-Unschärfe der App-Vorschau darunter");
        de.put("rec_menu_t", "App-Dropdown-Menü");
        de.put("rec_menu_s", "Live-Unschärfe für das Aktionsmenü");
        de.put("rec_clear_t", "«Alle schließen»-Button");
        de.put("rec_clear_s", "Live-Hintergrundunschärfe für Alle schließen");
        de.put("rec_nodim_t", "Kein Abdunkeln bei offenem Menü");
        de.put("rec_nodim_s", "App-Karte beim Öffnen des Menüs hell halten");
        de.put("btn_enable_all", "Alle aktivieren");
        de.put("btn_disable_all", "Alle deaktivieren");
        de.put("toast_all_on", "Alle Effekte aktiviert");
        de.put("toast_all_off", "Alle Effekte deaktiviert");
        de.put("hint_live", "Änderungen werden sofort ohne Neustart übernommen.");
        de.put("sec_theme", "DESIGN");
        de.put("theme_system", "System");
        de.put("theme_system_s", "Systemdesign (Hell/Dunkel) folgen");
        de.put("theme_light", "Hell");
        de.put("theme_light_s", "Helles Nothing OS Design");
        de.put("theme_dark", "Dunkel");
        de.put("theme_dark_s", "Standard-Dunkel oder echtes AMOLED-Schwarz");
        de.put("theme_material", "Material You");
        de.put("theme_material_s", "Dynamische Hintergrundfarben (Android 12+)");
        de.put("amoled_mode_t", "AMOLED Tiefschwarz");
        de.put("amoled_mode_s", "Zwischen Standard-Dunkel und #000000 wechseln");
        de.put("mat_amoled_t", "Material AMOLED");
        de.put("mat_amoled_s", "Zwischen Standard-Material und #000000 wechseln");
        de.put("sec_language", "SPRACHE");
        de.put("lang_row_t", "App-Sprache");
        de.put("lang_system", "Systemsprache");
        de.put("lang_dialog_title", "Sprache wählen");
        de.put("sec_about", "INFO");
        de.put("about_desc", "Echtzeit-Milchglas-Unschärfemodul für Nothing OS.");
        DICT.put("de", de);

        // French
        Map<String, String> fr = new HashMap<>();
        fr.put("tab_blur", "Flou");
        fr.put("tab_settings", "Paramètres");
        fr.put("status_active", "● LSPOSED ACTIF");
        fr.put("status_inactive", "● INACTIF DANS LSPOSED");
        fr.put("sec_lockscreen", "ÉCRAN DE VERROUILLAGE");
        fr.put("ls_shortcuts_t", "Raccourcis d'écran verrouillé");
        fr.put("ls_shortcuts_s", "Boutons en bas à gauche et à droite");
        fr.put("ls_notifs_t", "Notifications sur écran verrouillé");
        fr.put("ls_notifs_s", "Flou dynamique du fond d'écran sur les cartes");
        fr.put("sec_floating", "SUPERPOSITIONS FLOTTANTES");
        fr.put("hun_t", "Notifications flottantes (HUN)");
        fr.put("hun_s", "Flou en direct avec animation 1:1");
        fr.put("vol_t", "Panneau de volume");
        fr.put("vol_s", "Flou en direct sur le curseur de volume");
        fr.put("sec_recents", "RÉCENTS (NOTHING LAUNCHER)");
        fr.put("rec_pill_t", "Pilule supérieure d'app");
        fr.put("rec_pill_s", "Flou en direct de l'aperçu sous le titre");
        fr.put("rec_menu_t", "Menu déroulant d'app");
        fr.put("rec_menu_s", "Flou en direct pour le menu d'actions");
        fr.put("rec_clear_t", "Bouton «Tout effacer»");
        fr.put("rec_clear_s", "Flou du fond d'écran sur Tout effacer");
        fr.put("rec_nodim_t", "Sans assombrissement du menu");
        fr.put("rec_nodim_s", "Garder la carte lumineuse à l'ouverture du menu");
        fr.put("btn_enable_all", "Tout activer");
        fr.put("btn_disable_all", "Tout désactiver");
        fr.put("toast_all_on", "Tous les flous activés");
        fr.put("toast_all_off", "Tous les flous désactivés");
        fr.put("hint_live", "Les modifications s'appliquent immédiatement sans redémarrage.");
        fr.put("sec_theme", "APPARENCE");
        fr.put("theme_system", "Système");
        fr.put("theme_system_s", "Suivre le thème clair/sombre du système");
        fr.put("theme_light", "Clair");
        fr.put("theme_light_s", "Palette claire style Nothing OS");
        fr.put("theme_dark", "Sombre");
        fr.put("theme_dark_s", "Sombre standard ou AMOLED noir pur");
        fr.put("theme_material", "Material You");
        fr.put("theme_material_s", "Couleurs dynamiques du fond (Android 12+)");
        fr.put("amoled_mode_t", "AMOLED noir pur");
        fr.put("amoled_mode_s", "Basculer entre sombre standard et #000000");
        fr.put("mat_amoled_t", "Material AMOLED");
        fr.put("mat_amoled_s", "Basculer entre Material standard et #000000");
        fr.put("sec_language", "LANGUE");
        fr.put("lang_row_t", "Langue de l'application");
        fr.put("lang_system", "Système par défaut");
        fr.put("lang_dialog_title", "Choisir la langue");
        fr.put("sec_about", "À PROPOS");
        fr.put("about_desc", "Module de flou verre dépoli en direct pour Nothing OS.");
        DICT.put("fr", fr);

        // Portuguese
        Map<String, String> pt = new HashMap<>();
        pt.put("tab_blur", "Desfoque");
        pt.put("tab_settings", "Ajustes");
        pt.put("status_active", "● LSPOSED ATIVO");
        pt.put("status_inactive", "● INATIVO NO LSPOSED");
        pt.put("sec_lockscreen", "TELA DE BLOQUEIO");
        pt.put("ls_shortcuts_t", "Atalhos da tela de bloqueio");
        pt.put("ls_shortcuts_s", "Botões inferiores esquerdo e direito");
        pt.put("ls_notifs_t", "Notificações na tela de bloqueio");
        pt.put("ls_notifs_s", "Desfoque dinâmico do papel de parede nos cartões");
        pt.put("sec_floating", "SOBREPOSIÇÕES FLUTUANTES");
        pt.put("hun_t", "Notificações flutuantes (HUN)");
        pt.put("hun_s", "Desfoque ao vivo com animação 1:1");
        pt.put("vol_t", "Painel de volume");
        pt.put("vol_s", "Desfoque ao vivo no controle de volume");
        pt.put("sec_recents", "RECENTES (NOTHING LAUNCHER)");
        pt.put("rec_pill_t", "Pílula superior do app");
        pt.put("rec_pill_s", "Desfoque ao vivo do conteúdo sob o título");
        pt.put("rec_menu_t", "Menu suspenso do app");
        pt.put("rec_menu_s", "Desfoque ao vivo para o menu de ações");
        pt.put("rec_clear_t", "Botão «Limpar tudo»");
        pt.put("rec_clear_s", "Desfoque do papel de parede em Limpar tudo");
        pt.put("rec_nodim_t", "Sem escurecimento ao abrir menu");
        pt.put("rec_nodim_s", "Manter o cartão brilhante ao abrir o menu");
        pt.put("btn_enable_all", "Ativar tudo");
        pt.put("btn_disable_all", "Desativar tudo");
        pt.put("toast_all_on", "Todo desfoque ativado");
        pt.put("toast_all_off", "Todo desfoque desativado");
        pt.put("hint_live", "As alterações são aplicadas imediatamente sem reiniciar.");
        pt.put("sec_theme", "APARÊNCIA");
        pt.put("theme_system", "Sistema");
        pt.put("theme_system_s", "Seguir o modo claro/escuro do sistema");
        pt.put("theme_light", "Claro");
        pt.put("theme_light_s", "Paleta clara estilo Nothing OS");
        pt.put("theme_dark", "Escuro");
        pt.put("theme_dark_s", "Escuro padrão ou AMOLED preto puro");
        pt.put("theme_material", "Material You");
        pt.put("theme_material_s", "Cores dinâmicas do papel de parede (Android 12+)");
        pt.put("amoled_mode_t", "AMOLED preto puro");
        pt.put("amoled_mode_s", "Alternar entre escuro padrão e #000000");
        pt.put("mat_amoled_t", "Material AMOLED");
        pt.put("mat_amoled_s", "Alternar entre Material padrão e #000000");
        pt.put("sec_language", "IDIOMA");
        pt.put("lang_row_t", "Idioma do aplicativo");
        pt.put("lang_system", "Padrão do sistema");
        pt.put("lang_dialog_title", "Escolher idioma");
        pt.put("sec_about", "SOBRE");
        pt.put("about_desc", "Módulo de desfoque vidro fosco em tempo real para Nothing OS.");
        DICT.put("pt", pt);

        // Japanese
        Map<String, String> ja = new HashMap<>();
        ja.put("tab_blur", "ブラー");
        ja.put("tab_settings", "設定");
        ja.put("status_active", "● LSPOSED 有効");
        ja.put("status_inactive", "● LSPOSED 未有効");
        ja.put("sec_lockscreen", "ロック画面");
        ja.put("ls_shortcuts_t", "ロック画面ショートカット");
        ja.put("ls_shortcuts_s", "ロック画面下部の左右ボタン");
        ja.put("ls_notifs_t", "ロック画面の通知");
        ja.put("ls_notifs_s", "通知カードの動的壁紙ブラー（シェードは標準）");
        ja.put("sec_floating", "フローティング表示");
        ja.put("hun_t", "ヘッドアップ通知 (HUN)");
        ja.put("hun_s", "1:1開閉アニメーション付きライブブラー");
        ja.put("vol_t", "音量パネル");
        ja.put("vol_s", "音量スライダーのライブブラー");
        ja.put("sec_recents", "最近のアプリ (NOTHING LAUNCHER)");
        ja.put("rec_pill_t", "上部アプリピル");
        ja.put("rec_pill_s", "アプリ名の下のプレビューをリアルタイムぼかし");
        ja.put("rec_menu_t", "アプリドロップダウンメニュー");
        ja.put("rec_menu_s", "アクションメニューのライブブラー");
        ja.put("rec_clear_t", "「すべてクリア」ボタン");
        ja.put("rec_clear_s", "すべてクリアボタンのライブ壁紙ブラー");
        ja.put("rec_nodim_t", "メニュー表示時に暗くしない");
        ja.put("rec_nodim_s", "メニューを開いてもカードを明るく保つ");
        ja.put("btn_enable_all", "すべてオン");
        ja.put("btn_disable_all", "すべてオフ");
        ja.put("toast_all_on", "すべてのブラーを有効にしました");
        ja.put("toast_all_off", "すべてのブラーを無効にしました");
        ja.put("hint_live", "変更は再起動なしで即座に反映されます。");
        ja.put("sec_theme", "外観テーマ");
        ja.put("theme_system", "システム");
        ja.put("theme_system_s", "端末のライト/ダーク設定に従う");
        ja.put("theme_light", "ライト");
        ja.put("theme_light_s", "Nothing OS ライトパレット");
        ja.put("theme_dark", "ダーク");
        ja.put("theme_dark_s", "標準ダークまたは純黒 AMOLED");
        ja.put("theme_material", "Material You");
        ja.put("theme_material_s", "壁紙のダイナミックカラー (Android 12+)");
        ja.put("amoled_mode_t", "AMOLED ピュアブラック");
        ja.put("amoled_mode_s", "標準ダークと #000000 純黒を切り替え");
        ja.put("mat_amoled_t", "Material AMOLED");
        ja.put("mat_amoled_s", "標準 Material と #000000 純黒を切り替え");
        ja.put("sec_language", "言語");
        ja.put("lang_row_t", "アプリの言語");
        ja.put("lang_system", "システムデフォルト");
        ja.put("lang_dialog_title", "言語を選択");
        ja.put("sec_about", "情報");
        ja.put("about_desc", "Nothing OS 向けリアルタイムすりガラスブラーモジュール。");
        DICT.put("ja", ja);

        // Korean
        Map<String, String> ko = new HashMap<>();
        ko.put("tab_blur", "블러");
        ko.put("tab_settings", "설정");
        ko.put("status_active", "● LSPOSED 활성");
        ko.put("status_inactive", "● LSPOSED 비활성");
        ko.put("sec_lockscreen", "잠금 화면");
        ko.put("ls_shortcuts_t", "잠금 화면 바로가기");
        ko.put("ls_shortcuts_s", "잠금 화면 하단 좌/우 버튼");
        ko.put("ls_notifs_t", "잠금 화면 알림");
        ko.put("ls_notifs_s", "잠금 화면 알림 카드의 동적 배경 블러");
        ko.put("sec_floating", "플로팅 오버레이");
        ko.put("hun_t", "헤드업 알림 (HUN)");
        ko.put("hun_s", "1:1 애니메이션이 적용된 실시간 블러");
        ko.put("vol_t", "볼륨 패널");
        ko.put("vol_s", "볼륨 슬라이더 실시간 블러");
        ko.put("sec_recents", "최근 앱 (NOTHING LAUNCHER)");
        ko.put("rec_pill_t", "상단 앱 캡슐");
        ko.put("rec_pill_s", "앱 이름 아래 카드 콘텐츠 실시간 블러");
        ko.put("rec_menu_t", "앱 드롭다운 메뉴");
        ko.put("rec_menu_s", "작업 메뉴 실시간 블러");
        ko.put("rec_clear_t", "«모두 지우기» 버튼");
        ko.put("rec_clear_s", "모두 지우기 버튼 실시간 배경화면 블러");
        ko.put("rec_nodim_t", "메뉴 열 때 어둡게 하지 않기");
        ko.put("rec_nodim_s", "드롭다운 메뉴를 열어도 카드를 밝게 유지");
        ko.put("btn_enable_all", "모두 켜기");
        ko.put("btn_disable_all", "모두 끄기");
        ko.put("toast_all_on", "모든 블러 켜짐");
        ko.put("toast_all_off", "모든 블러 꺼짐");
        ko.put("hint_live", "변경 사항은 재부팅 없이 즉시 적용됩니다.");
        ko.put("sec_theme", "테마");
        ko.put("theme_system", "시스템");
        ko.put("theme_system_s", "기기 라이트/다크 모드 따르기");
        ko.put("theme_light", "라이트");
        ko.put("theme_light_s", "Nothing OS 라이트 팔레트");
        ko.put("theme_dark", "다크");
        ko.put("theme_dark_s", "일반 다크 또는 순수 블랙 AMOLED");
        ko.put("theme_material", "Material You");
        ko.put("theme_material_s", "배경화면 동적 색상 (Android 12+)");
        ko.put("amoled_mode_t", "AMOLED 순수 블랙");
        ko.put("amoled_mode_s", "일반 다크와 #000000 블랙 전환");
        ko.put("mat_amoled_t", "Material AMOLED");
        ko.put("mat_amoled_s", "일반 Material과 #000000 블랙 전환");
        ko.put("sec_language", "언어");
        ko.put("lang_row_t", "앱 언어");
        ko.put("lang_system", "시스템 기본값");
        ko.put("lang_dialog_title", "언어 선택");
        ko.put("sec_about", "정보");
        ko.put("about_desc", "Nothing OS용 실시간 프로스트 글래스 블러 모듈.");
        DICT.put("ko", ko);

        // Ukrainian
        Map<String, String> uk = new HashMap<>();
        uk.put("tab_blur", "Блюр");
        uk.put("tab_settings", "Налаштування");
        uk.put("status_active", "● LSPOSED АКТИВНИЙ");
        uk.put("status_inactive", "● НЕ АКТИВОВАНО В LSPOSED");
        uk.put("sec_lockscreen", "ЕКРАН БЛОКУВАННЯ");
        uk.put("ls_shortcuts_t", "Ярлики екрана блокування");
        uk.put("ls_shortcuts_s", "Ліва та права кнопки внизу екрана блокування");
        uk.put("ls_notifs_t", "Сповіщення на екрані блокування");
        uk.put("ls_notifs_s", "Динамічний блюр шпалер на картках (шторка стокова)");
        uk.put("sec_floating", "СПЛИВАЮЧІ ЕЛЕМЕНТИ");
        uk.put("hun_t", "Спливаючі сповіщення (HUN)");
        uk.put("hun_s", "Живий блюр та 1:1 анімація розкриття/приховування");
        uk.put("vol_t", "Панель гучності");
        uk.put("vol_s", "Живий блюр на регуляторі гучності");
        uk.put("sec_recents", "НЕЩОДАВНІ ДОДАТКИ (LAUNCHER)");
        uk.put("rec_pill_t", "Верхня пігулка додатка");
        uk.put("rec_pill_s", "Живий блюр контенту картки під назвою додатка");
        uk.put("rec_menu_t", "Випадаюче меню додатка");
        uk.put("rec_menu_s", "Живий блюр меню дій додатка");
        uk.put("rec_clear_t", "Кнопка «Очистити все»");
        uk.put("rec_clear_s", "Живий блюр шпалер на кнопці «Очистити все»");
        uk.put("rec_nodim_t", "Без затемнення при відкритті меню");
        uk.put("rec_nodim_s", "Залишати картку яскравою при відкритті меню");
        uk.put("btn_enable_all", "Увімкнути все");
        uk.put("btn_disable_all", "Вимкнути все");
        uk.put("toast_all_on", "Увесь блюр увімкнено");
        uk.put("toast_all_off", "Увесь блюр вимкнено");
        uk.put("hint_live", "Зміни застосовуються миттєво без перезавантаження.");
        uk.put("sec_theme", "ОФОРМЛЕННЯ");
        uk.put("theme_system", "Системна");
        uk.put("theme_system_s", "Слідувати світлій або темній темі системи");
        uk.put("theme_light", "Світла");
        uk.put("theme_light_s", "Світла палітра в стилі Nothing OS");
        uk.put("theme_dark", "Темна");
        uk.put("theme_dark_s", "Звичайна темна або чисто чорна AMOLED");
        uk.put("theme_material", "Material You");
        uk.put("theme_material_s", "Динамічні кольори шпалер (Android 12+)");
        uk.put("amoled_mode_t", "AMOLED (чисто чорний)");
        uk.put("amoled_mode_s", "Перемикання між звичайним темним і чорним #000000");
        uk.put("mat_amoled_t", "Material AMOLED");
        uk.put("mat_amoled_s", "Перемикання між звичайним Material і чорним #000000");
        uk.put("sec_language", "МОВА");
        uk.put("lang_row_t", "Мова інтерфейсу");
        uk.put("lang_system", "Системна");
        uk.put("lang_dialog_title", "Оберіть мову");
        uk.put("sec_about", "ПРО МОДУЛЬ");
        uk.put("about_desc", "Живий блюр матового скла в стилі Nothing OS.");
        DICT.put("uk", uk);
    }

    private AppStrings() {}

    public static String resolveLang(String prefLang) {
        if (prefLang != null && !BlurPrefs.LANG_SYSTEM.equals(prefLang) && DICT.containsKey(prefLang)) {
            return prefLang;
        }
        String sys = Locale.getDefault().getLanguage();
        if (sys != null) {
            sys = sys.toLowerCase(Locale.US);
            if (DICT.containsKey(sys)) return sys;
            if ("be".equals(sys)) return "ru";
        }
        return "en";
    }

    public static String get(String resolvedLang, String key) {
        Map<String, String> m = DICT.get(resolvedLang);
        if (m != null) {
            String val = m.get(key);
            if (val != null) return val;
        }
        Map<String, String> fallback = DICT.get("en");
        String val = (fallback != null) ? fallback.get(key) : null;
        return (val != null) ? val : key;
    }

    public static String displayNameForCode(String resolvedUiLang, String code) {
        if (BlurPrefs.LANG_SYSTEM.equals(code)) {
            return get(resolvedUiLang, "lang_system");
        }
        for (int i = 0; i < LANG_CODES.length; i++) {
            if (LANG_CODES[i].equals(code) && LANG_NATIVE_NAMES[i] != null) {
                return LANG_NATIVE_NAMES[i];
            }
        }
        return code;
    }
}
