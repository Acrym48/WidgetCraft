# WidgetCraft

**WidgetCraft** — Android-приложение с интерфейсом Material You для создания, редактирования, предпросмотра и добавления на главный экран интерактивных виджетов на **HTML, CSS, JavaScript и PHP**.

Приложение полностью работает локально на устройстве (без аккаунтов и облачных привязок) и поддерживает подключение **любого ИИ-провайдера** (OpenAI-совместимые API, Ollama, LM Studio, OpenRouter, Gemini, Anthropic Claude).

---

## Возможности

- **Студия кода (HTML / CSS / JS / PHP)**
  - Живой предпросмотр в `WebView` с автозапуском или ручным обновлением.
  - Встроенный локальный интерпретатор **PHP** (`<?php ... ?>`, `<?= ... ?>`, отдельная вкладка **PHP**, функции даты/времени, массивов, строк, JSON, математики, `error_log()`, суперглобальный массив `$_WIDGET`).
  - Встроенная консоль логов и ошибок JS и PHP.
  - Быстрые сниппеты и справочник системных CSS-токенов Material You (`--md-primary`, `--md-primary-container`, `--md-surface`, и др.).
  - Экспорт и импорт виджетов в архиве `.wcr` (ZIP с файлами `index.html`, `style.css`, `script.js`, при наличии PHP — `index.php`, и `manifest.json`) и отправка кода.
- **Интерактивные виджеты на главном экране**
  - Поддержка размеров `1×1`, `2×2`, `4×2`, `4×4` и свободного размера.
  - Нажатия на виджет на рабочем столе передаются прямо в содержимое виджета (кнопки, счётчики, трекеры, калькулятор).
  - Настраиваемое фоновое обновление (`0.5 сек`, `1 сек`, `5 сек`, `10 сек`, `30 сек`, произвольное значение от `0.5` до `3600` сек, а также `1 мин`, `15 мин`, `30 мин`, `1 час`) с поддержкой `window.onWidgetUpdate` для плавного обновления JS-состояния без перезагрузки.
  - Удержание виджета → системная кнопка редактирования открывает смену виджета или переход к его коду в студии.
- **Встроенные шаблоны**
  - *Material Часы* (`2×2`), *Трекер воды* (`2×2`), *Фокус-таймер* (`2×2`), *Дыхание 4-4-4* (`2×2`), *Счётчик* (`1×1`), *Привычки дня* (`4×2`), *Список дел* (`4×2`), *Калькулятор* (`4×4`), *PHP Сводка дня* (`4×2`).
- **Универсальный ИИ-ассистент**
  - Генерация новых виджетов и доработка существующего кода (HTML/CSS/JS/PHP) по текстовому запросу.
  - Работает с локальными моделями (например, Ollama) и облачными API через настраиваемый Base URL, модель и ключ.
- **Темы оформления**
  - Динамическая палитра Material You (Android 12+) и встроенные цветовые акценты, светлая/тёмная/системная тема.
- **Проверка обновлений с GitHub**
  - Автоматическая проверка новых релизов официального репозитория в GitHub Releases при запуске и вручную в окне обновлений.
  - Всплывающее окно при появлении новой версии с описанием изменений, размером APK, кнопкой скачивания и возможностью пропустить версию.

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
