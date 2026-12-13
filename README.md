# NothingBlurShortcuts 🪟🔒✨

[![Release](https://img.shields.io/github/v/release/Ak1o-T/NothingBlurShortcuts?style=for-the-badge&color=D71921)](https://github.com/Ak1o-T/NothingBlurShortcuts/releases/latest)
[![Nothing OS](https://img.shields.io/badge/Nothing%20OS-5.0-black?style=for-the-badge&logo=android)](https://nothing.tech)
[![Android](https://img.shields.io/badge/Android-17-green?style=for-the-badge&logo=android)](https://nothing.tech)
[![LSPosed](https://img.shields.io/badge/LSPosed-Supported-5C6BC0?style=for-the-badge)](https://github.com/LSPosed/LSPosed)
[![GitHub Downloads](https://img.shields.io/github/downloads/Ak1o-T/NothingBlurShortcuts/total?style=for-the-badge)](https://github.com/Ak1o-T/NothingBlurShortcuts/releases/latest)
[![License](https://img.shields.io/badge/License-Apache%202.0-blue?style=for-the-badge)](LICENSE)

An all-in-one **Xposed / LSPosed** visual, motion, and usability module for **Nothing OS 5.0 (Android 17)** featuring authentic **Frosted Glass Wallpaper Blur**, a **built-in Live Icon Generator** (monochrome & color glass icons with per-app overrides), **41 individually toggleable tweaks** organized into 7 categories, an in-app **GitHub Releases updater**, and full **10-language localization**.

[English](#english) | [Русский](#русский)

---

# English

## 📸 Screenshots

### 🎛️ Companion App & Live Icon Generator
| Module Categories (7 Sheets) | Built-in Live Icon Generator |
|:---:|:---:|
| <img src="screenshots/app_tweaks_en.png" width="300" alt="Companion App Categories"/> | <img src="screenshots/app_icons_en.png" width="300" alt="Built-in Live Icon Generator"/> |

### 🖼️ Home Screen Frosted Icons & Recents
| Home Screen Frosted Icons | Recents Blur & Frosted Pill |
|:---:|:---:|
| <img src="screenshots/homescreen_icons.png" width="300" alt="Home Screen Frosted Icons"/> | <img src="screenshots/recents_blur.png" width="300" alt="Recents Frosted Glass"/> |

### 🔒 Lockscreen (Dark vs Light)
| Lockscreen (Dark Mode) | Lockscreen (Light Mode) |
|:---:|:---:|
| <img src="screenshots/lockscreen_dark.png" width="300" alt="Lockscreen Dark Mode"/> | <img src="screenshots/lockscreen_light.png" width="300" alt="Lockscreen Light Mode"/> |

### 🚀 Floating Heads-Up Alerts (Dark vs Light)
| Floating Heads-Up (Dark Mode) | Floating Heads-Up (Light Mode) |
|:---:|:---:|
| <img src="screenshots/heads_up_dark.png" width="300" alt="Floating Heads-Up Dark Mode"/> | <img src="screenshots/heads_up_light.png" width="300" alt="Floating Heads-Up Light Mode"/> |

### 🔊 Volume Dialog Menu (Dark vs Light)
| Volume Dialog (Dark Mode) | Volume Dialog (Light Mode) |
|:---:|:---:|
| <img src="screenshots/volume_dialog_dark.png" width="300" alt="Volume Dialog Dark Mode"/> | <img src="screenshots/volume_dialog_light.png" width="300" alt="Volume Dialog Light Mode"/> |

### 🛡️ Notification Shade Menu (Stock System Background, Zero Blur)
| Notification Shade (Dark Mode) | Notification Shade (Light Mode) |
|:---:|:---:|
| <img src="screenshots/shade_dark.png" width="300" alt="Notification Shade Dark Mode"/> | <img src="screenshots/shade_light.png" width="300" alt="Notification Shade Light Mode"/> |

---

## ✨ What's Included (41 Tweaks in 7 Categories)

1. **Lockscreen & AOD (10 tweaks):**
   - Frosted glass blur for bottom shortcuts, lockscreen notifications (including grouped summaries & shelf pill), even shortcut margins, hidden lockscreen gesture bar, double unlock sound fix, no black flash on unlock, balanced media player spacing, smooth AOD widget crossfade, gentle unlock zoom animation, and soft wake/sleep motion.
2. **PIN Screen / Bouncer (6 tweaks):**
   - Larger "Enter PIN" prompt, round translucent PIN keypad buttons, PIN dots directly under the title, Emergency Call button aligned with the fingerprint sensor, finger-following PIN swipe-up, and lighter/faster wake from AOD.
3. **Notifications & Shade (4 tweaks):**
   - 120 FPS frosted glass floating Heads-Up notifications (while keeping the pulled-down notification shade 100% stock), smooth top drop-in/fly-out motion, smooth drag-to-floating-window transition, and smoother Quick Settings expand/collapse curves.
4. **Icons & Folders (4 tweaks + Built-in Live Icon Generator):**
   - Unified frosted glass icons on home screen, dock, folders, and 120 FPS drag-and-drop.
   - Built-in **Live Icon Generator** with Monochrome Glass / Color Glass / System modes, glyph scale slider, detail/cutout contrast, live preview, and per-app customization.
5. **Launcher & Recents (9 tweaks):**
   - Frosted glass Recents app pill, dropdown menu (with clean reveal outline), and "Clear All" pill; no card dimming when opening the menu; wallpaper depth blur behind Recents & app transitions (powered by DexKit); fast App Drawer back gesture; one-handed edge thumb reach; lighter launcher main thread; and smoother `easeOutExpo` launcher animations.
6. **Navigation (4 tweaks):**
   - Wider stock-Android gesture bar, elastic finger-following gesture bar, Android-style back gesture pill synced live with Material You system accent colors, and classic hide-keyboard arrow replacing Essential Voice in Gboard.
7. **Sound, Haptics & Display (4 tweaks):**
   - Frosted glass Volume panel with smooth slide animation, no missed vibrations when fast-typing (removes haptic throttling), and system window corner radius matched to Nothing Phone (3) physical glass (`127 px`).

### Companion App Highlights
- **7 animated category sheets** with per-category master switches and live counters.
- **Built-in GitHub Releases Updater** (*Settings → About → Check for updates*): checks `Ak1o-T/NothingBlurShortcuts`, displays release notes, downloads with progress, and installs via root (`su -c pm install -r`) without wiping settings.
- **4 themes** (System, Light, Dark / AMOLED, Material You / AMOLED) and **10 full languages** (`en`, `ru`, `uk`, `zh`, `de`, `es`, `fr`, `pt`, `ja`, `ko`).

---

## 📱 Compatibility

Requires a Nothing smartphone running **Nothing OS 5.0 (Android 17)**:
- **Nothing Phone (3)** (`A024`) — Tested and confirmed working ✅

> [!WARNING]
> This module relies on Nothing OS proprietary system classes and was tested exclusively on **Nothing Phone (3)**. Use on other devices at your own risk.
> Do **not** enable duplicate tweaks simultaneously with other Nothing OS Xposed modules (such as NothingKit) to avoid hook conflicts.

---

## 🛠️ Installation

1. Download `NothingBlurShortcuts.apk` from [GitHub Releases](https://github.com/Ak1o-T/NothingBlurShortcuts/releases/latest) (or build with `./build.sh`).
2. Install the APK on your device.
3. Open **LSPosed / Vector Manager** → **Modules** → Enable **NothingBlurShortcuts**.
4. Verify the recommended module scope is checked:
   - `System Framework` (`android`) — for glass corners, no black flash, and zero-throttle haptics
   - `System UI` (`com.android.systemui`)
   - `Nothing Launcher` (`com.nothing.launcher`)
   - `Gboard` (`com.google.android.inputmethod.latin`) — for hide-keyboard button
5. Reboot once so `system_server` hooks activate (after that, most UI toggles apply live without rebooting).

---

## 🏗️ Building from Source

```bash
./build.sh
```
Output signed APK: `bin/NothingBlurShortcuts.apk`.

---

## 🙏 Credits & Licenses

- Licensed under the **Apache License 2.0** ([LICENSE](LICENSE)).
- Uses [**DexKit**](https://github.com/LuckyPray/DexKit) (licensed under **Apache-2.0**) for resilient runtime bytecode discovery in obfuscated launcher builds.
- Some system tweaks and motion ideas are inspired by **NothingKit** and **AOSP**.
- Built-in Live Icon Generator is inspired by **IconGen** (by linuxct).

---

# Русский

Универсальный **Xposed / LSPosed** модуль для **Nothing OS 5.0 (Android 17)**, объединяющий фирменный **блюр матового стекла (Frosted Glass)**, **встроенный генератор иконок на лету**, **41 настраиваемую функцию** в 7 удобных категориях, **автообновление с GitHub** прямо в приложении и полную поддержку **10 языков**.

## 📸 Скриншоты

### 🎛️ Приложение настроек и генератор иконок
| Разделы модуля (7 категорий) | Встроенный генератор иконок |
|:---:|:---:|
| <img src="screenshots/app_tweaks_ru.png" width="300" alt="Разделы модуля"/> | <img src="screenshots/app_icons_ru.png" width="300" alt="Встроенный генератор иконок"/> |

### 🖼️ Иконки рабочего стола и «Недавние»
| Иконки с матовым стеклом | Блюр и таблетка в «Недавних» |
|:---:|:---:|
| <img src="screenshots/homescreen_icons.png" width="300" alt="Иконки рабочего стола"/> | <img src="screenshots/recents_blur.png" width="300" alt="Блюр в Недавних"/> |

### 🔒 Экран блокировки (Тёмная vs Светлая тема)
| Экран блокировки (Тёмная тема) | Экран блокировки (Светлая тема) |
|:---:|:---:|
| <img src="screenshots/lockscreen_dark.png" width="300" alt="Экран блокировки — Тёмная тема"/> | <img src="screenshots/lockscreen_light.png" width="300" alt="Экран блокировки — Светлая тема"/> |

### 🚀 Всплывающие уведомления Heads-Up (Тёмная vs Светлая тема)
| Всплывающее уведомление (Тёмная тема) | Всплывающее уведомление (Светлая тема) |
|:---:|:---:|
| <img src="screenshots/heads_up_dark.png" width="300" alt="Всплывающее уведомление — Тёмная тема"/> | <img src="screenshots/heads_up_light.png" width="300" alt="Всплывающее уведомление — Светлая тема"/> |

### 🔊 Меню громкости Volume Dialog (Тёмная vs Светлая тема)
| Меню громкости (Тёмная тема) | Меню громкости (Светлая тема) |
|:---:|:---:|
| <img src="screenshots/volume_dialog_dark.png" width="300" alt="Меню громкости — Тёмная тема"/> | <img src="screenshots/volume_dialog_light.png" width="300" alt="Меню громкости — Светлая тема"/> |

### 🛡️ Меню шторки уведомлений (Стоковый системный фон, без блюра)
| Меню шторки (Тёмная тема) | Меню шторки (Светлая тема) |
|:---:|:---:|
| <img src="screenshots/shade_dark.png" width="300" alt="Меню уведомлений — Тёмная тема"/> | <img src="screenshots/shade_light.png" width="300" alt="Меню уведомлений — Светлая тема"/> |

---

## ✨ Возможности (41 функция в 7 разделах)

1. **Экран блокировки (10 функций):**
   - Матовое стекло на нижних кнопках и уведомлениях локскрина (включая группы и полочку `NotificationShelf`), ровные отступы кнопок и плеера, скрытие полосы жестов, исправление двойного звука разблокировки, отсутствие чёрной вспышки, плавный переход виджетов AOD, анимация приближения при разблокировке и мягкое пробуждение/затухание.
2. **Экран PIN-кода (6 функций):**
   - Крупная подсказка «Введите PIN», круглые полупрозрачные кнопки клавиатуры, точки PIN под заголовком, выравнивание «Экстренного вызова» по сканеру отпечатка, плавное вытягивание экрана PIN за пальцем и быстрый выход из AOD.
3. **Уведомления и шторка (4 функции):**
   - Всплывающие уведомления (HUN) с блюром 120 FPS (при этом сама шторка уведомлений остаётся полностью стоковой), плавный вылет сверху, плавное перетаскивание в плавающее окно и более мягкое раскрытие быстрых настроек.
4. **Иконки и папки (4 функции + встроенный генератор иконок):**
   - Живой блюр обоев под иконками рабочего стола, дока, папок и при перетаскивании 120 FPS.
   - Встроенный **генератор иконок** (монохромное стекло, цветное стекло, системная), размер глифа, детализация и вырезы, живой предпросмотр и индивидуальные настройки для каждого приложения.
5. **Лаунчер и Недавние (9 функций):**
   - Матовое стекло для таблетки приложения, выпадающего меню и кнопки «Очистить всё», отключение затемнения карточки при открытии меню, блюр фона в Недавних и переходах (через DexKit), быстрый жест «Назад» в меню приложений, дотягивание иконок одной рукой, разгрузка главного потока и плавные анимации лаунчера.
6. **Навигация (4 функции):**
   - Широкая полоса жестов как в чистом Android, упругая полоса, жест «Назад» с динамическими цветами темы Material You и замена Essential Voice на классическую стрелку скрытия клавиатуры в Gboard.
7. **Звук, вибро и экран (4 функции):**
   - Панель громкости с блюром и плавной анимацией, вибро без пропусков при быстром наборе текста и скругление углов окон под физическое стекло экрана Nothing Phone (3) (`127 px`).

### Приложение настроек
- **7 анимированных окон категорий** с общим тумблером на каждую категорию.
- **Встроенная проверка обновлений с GitHub** (*Настройки → О модуле → Проверить обновления*) — скачивает и устанавливает свежий APK поверх текущего без сброса настроек.
- **4 темы** (Системная, Светлая, Тёмная / AMOLED, Material You / AMOLED) и **10 полностью переведённых языков**.

---

## 📱 Совместимость

Требуется смартфон Nothing с **Nothing OS 5.0 (Android 17)**:
- **Nothing Phone (3)** (`A024`) — Протестировано и подтверждено ✅

> [!WARNING]
> Модуль использует системные классы Nothing OS и тестировался исключительно на **Nothing Phone (3)**.
> Не включайте дублирующие твики одновременно с другими Xposed-модулями для Nothing OS (например, NothingKit), чтобы избежать конфликтов хуков.

---

## 🛠️ Установка

1. Скачайте `NothingBlurShortcuts.apk` из [GitHub Releases](https://github.com/Ak1o-T/NothingBlurShortcuts/releases/latest) или соберите через `./build.sh`.
2. Установите APK на телефон.
3. Откройте **LSPosed / Vector Manager** → **Модули** → Включите **NothingBlurShortcuts**.
4. Проверьте галочки в области действия (Scope):
   - `Система Android` (`android`)
   - `Интерфейс системы` (`com.android.systemui`)
   - `Nothing Launcher` (`com.nothing.launcher`)
   - `Gboard` (`com.google.android.inputmethod.latin`)
5. Один раз перезагрузите устройство для активации системных хуков (далее большинство переключателей применяются мгновенно).

---

## 🏗️ Сборка из исходников

```bash
./build.sh
```
Готовый подписанный APK формируется по пути: `bin/NothingBlurShortcuts.apk`.

---

## 🙏 Благодарности и лицензии

- Распространяется под лицензией **Apache License 2.0** ([LICENSE](LICENSE)).
- Использует библиотеку [**DexKit**](https://github.com/LuckyPray/DexKit) (**Apache-2.0**) для надёжного поиска обфусцированных методов лаунчера.
- Часть системных твиков и анимаций вдохновлена идеями из **NothingKit** и **AOSP**.
- Встроенный генератор иконок вдохновлён проектом **IconGen** (от linuxct).
