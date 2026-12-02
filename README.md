# WidgetCraft

**WidgetCraft** — Android-приложение с интерфейсом Material You для создания, редактирования, предпросмотра и добавления на главный экран интерактивных виджетов на **HTML, CSS, JavaScript и PHP**.

Приложение полностью работает локально на устройстве (без аккаунтов и облачных привязок) и поддерживает подключение **любого ИИ-провайдера** (OpenAI-совместимые API, Ollama, LM Studio, OpenRouter, Gemini, Anthropic Claude).

---

## Возможности

- **Студия кода (HTML / CSS / JS / PHP)**
  - Живой предпросмотр в `WebView` с автозапуском или ручным обновлением и авто-перерисовкой снимка через `MutationObserver`.
  - Подсветка синтаксиса HTML/CSS/JS/PHP, контекстное автодополнение (`--md-*`, функции PHP, методы `WidgetCraft.*`), линтер кода, стек Undo/Redo, история версий и кнопка копирования полного HTML-документа.
  - Встроенный локальный песочный интерпретатор **PHP** (`<?php ... ?>`, `<?= ... ?>`, отдельная вкладка **PHP**, сохраняемое состояние `$_WIDGET_STATE`, суперглобальный массив `$_WIDGET`, функции массивов `array_search`/`unique`/`flip`/`diff`/`intersect`, `preg_split`, флаги `json_encode`, конструкции `try`/`catch`/`finally`/`throw` и `match`, безопасная заглушка `include`/`require`, кэширование по SHA-256 и режим `autoescape` для `<?= ?>`).
  - JS-мост **`window.WidgetCraft`** (`refresh()`, `openApp(screen)`, `getTheme()`, `getDevice()`, `postMessage(key, value)`) со строгой изоляцией `@JavascriptInterface` и `Content-Security-Policy` в документе виджета.
  - Быстрые сниппеты (включая `window.onWidgetUpdate` и `$_WIDGET_STATE`), встроенная консоль логов и справочник системных CSS-токенов Material You (`--md-primary`, `--md-surface`, `--md-text-scale` и др.).
- **Интерактивные виджеты на главном экране**
  - Поддержка размеров `1×1`, `2×2`, `4×2`, `4×4` и свободного размера; точный расчёт нормализованных координат нажатия по реальным `AppWidgetOptions`.
  - Типы жестов (`tap`, `double_tap`, `long_press`) передаются в DOM-события `widgetcraft:gesture` / `dblclick` / `contextmenu`.
  - Настраиваемое фоновое обновление (`0.5 сек` – `3600 сек`, включая `1 мин`, `15 мин`, `30 мин`, `1 час`) и восстановление расписания по `ACTION_LOCKED_BOOT_COMPLETED` / `ACTION_USER_UNLOCKED`.
  - **Ограничения Android для фонового обновления:** точное планирование зависит от `AlarmManager.RTC` (`USE_EXACT_ALARM` / `SCHEDULE_EXACT_ALARM`) и энергосбережения **Doze mode** — при заблокированном экране или жёстких лимитах OEM-лаунчера интервалы `< 1 мин` могут откладываться системой, поэтому виджеты повторно синхронизируются при разблокировке.
  - Индивидуальное оформление виджета (переопределение палитры, цвет и прозрачность фона, тень) и дублирование в другой размер с авто-адаптацией CSS.
- **Коллекции `.wcr` и поиск**
  - Массовый экспорт и импорт целой коллекции виджетов в формате `.wcr` (`formatVersion = 2`) с обратной совместимостью для одиночных архивов `formatVersion = 1` и проверкой версии формата.
  - Поиск виджетов как по названию/описанию, так и по исходному коду HTML/CSS/JS/PHP.
- **Встроенные шаблоны и ИИ-ассистент**
  - Готовые интерактивные шаблоны (*Material Часы*, *Трекер воды*, *Фокус-таймер*, *Дыхание 4-4-4*, *Счётчик*, *Привычки дня*, *Список дел*, *Калькулятор*, *PHP Сводка дня*).
  - Генерация и доработка кода виджетов через OpenAI-совместимые API, Ollama, LM Studio, OpenRouter, Gemini и Anthropic Claude.
- **Темы оформления и обновления с GitHub**
  - Динамическая палитра Material You (Android 12+), системное масштабирование шрифта `--md-text-scale`, доступные описания превью, встроенная загрузка APK с прогрессом и отображением Markdown-описания релизов GitHub Releases.

---

## Документация

Подробная техническая документация и инструкции для генерации виджетов вынесены в папку [`docs/`](docs/):

- [**`docs/AI_WIDGET_GUIDE.txt`**](docs/AI_WIDGET_GUIDE.txt) — готовое текстовое руководство для ИИ (HTML/CSS/JS/PHP, все токены `--md-*`, JS-мост `window.WidgetCraft`, `window.onWidgetUpdate`, жесты, CSP и промпт для LLM).
- [**`docs/WIDGET_RUNTIME_REFERENCE.md`**](docs/WIDGET_RUNTIME_REFERENCE.md) — справочник по среде исполнения виджетов, PHP-кэшированию и формату `.wcr`.

---

## Стек технологий

- **Язык:** Kotlin
- **UI:** Jetpack Compose, Material Design 3
- **Локальное хранение:** Room, DataStore Preferences
- **Сеть и JSON:** OkHttp, Moshi
- **Движок виджетов:** Android `WebView` + `AppWidgetProvider` (`RemoteViews`)
- **Сборка:** Gradle `9.3.1` (Kotlin DSL), AGP `9.1.1`, `compileSdk 36`, `minSdk 24`, `targetSdk 36`, JDK 21

---

## Локальная сборка

### Требования

- **JDK 21** (например, Eclipse Temurin 21)
- **Android SDK** (API 36, Build-Tools)
- **Gradle 9.3.1** (см. `gradle/wrapper/gradle-wrapper.properties`)

### 1. Подготовка `debug.keystore`

Если файла `debug.keystore` нет в корне репозитория, декодируйте его из `debug.keystore.base64` или создайте новый:

```bash
base64 -d debug.keystore.base64 > debug.keystore
```

Если `debug.keystore.base64` отсутствует в репозитории:

```bash
keytool -genkeypair -v \
  -keystore debug.keystore \
  -storepass android \
  -alias androiddebugkey \
  -keypass android \
  -keyalg RSA -keysize 2048 -validity 10000 \
  -dname "CN=Android Debug,O=Android,C=US"
```

### 2. Сборка Debug APK и запуск тестов

```bash
gradle :app:testDebugUnitTest
gradle :app:assembleDebug
```

Готовый APK появится по пути:
`app/build/outputs/apk/debug/app-debug.apk`

### 3. Сборка Release APK

Для подписанной release-сборки задайте переменные окружения:

```bash
export KEYSTORE_PATH=/path/to/my-upload-key.jks
export STORE_PASSWORD=your_store_password
export KEY_PASSWORD=your_key_password

gradle :app:assembleRelease
```

Создать новый ключ подписи с псевдонимом `upload` (именно этот `keyAlias` используется в `app/build.gradle.kts`) можно командой:

```bash
keytool -genkeypair -v \
  -keystore my-upload-key.jks \
  -alias upload \
  -keyalg RSA -keysize 2048 -validity 10000
```

---

## GitHub Actions CI/CD

В репозитории настроен workflow [`.github/workflows/android.yml`](.github/workflows/android.yml), который запускается при `push` в `main`/`master` или тегах `v*`, при `pull_request` и вручную (`workflow_dispatch`):

1. Устанавливает **JDK 21**, **Android SDK** и **Gradle 9.3.1**.
2. Восстанавливает `debug.keystore` в приоритете: секрет `DEBUG_KEYSTORE_BASE64` → кеш `actions/cache` (`debug-keystore-v1`) → файл `debug.keystore.base64` из репозитория (или генерирует один раз и сохраняет в кеш, чтобы debug APK всегда обновлялся поверх предыдущей сборки без переустановки).
3. Запускает unit-тесты (`:app:testDebugUnitTest`).
4. Собирает **Debug APK** (`:app:assembleDebug`) и загружает его в Artifacts (`WidgetCraft-debug-apk`).
5. Если в **Settings → Secrets and variables → Actions** добавлены секреты `KEYSTORE_BASE64`, `STORE_PASSWORD` и `KEY_PASSWORD`, дополнительно собирает подписанный **Release APK** (`WidgetCraft-release-apk`).
6. При `push`, теге `v*` и ручном запуске автоматически публикует **GitHub Release** с прикреплённым APK-файлом и списком изменений (использует подписанный release APK при наличии секретов или debug APK по умолчанию).

При необходимости закрепить debug-ключ навсегда (независимо от TTL кеша Actions) добавьте секрет `DEBUG_KEYSTORE_BASE64` (`base64 -w 0 debug.keystore`). Чтобы подготовить `KEYSTORE_BASE64` из release-ключа `.jks`:

```bash
base64 -w 0 my-upload-key.jks
```

---

## Лицензия

Проект распространяется под лицензией **GNU General Public License v3.0 (GPLv3)**.
Полный текст лицензии доступен в файле [`LICENSE`](LICENSE) и внутри приложения в разделе **«О программе и лицензия GPLv3»**.
