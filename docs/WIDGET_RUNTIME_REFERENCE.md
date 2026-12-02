# Справочник среды исполнения WidgetCraft

## 1. Архитектура предпросмотра и рендера на главном экране

- Внутри студии виджет отображается в живом `WidgetWebView`.
- На рабочем столе Android (`AppWidgetProvider` + `RemoteViews`) виджет отрисовывается в `HeadlessWidgetRuntimePool` в виде растрового снимка (PNG) с размером, адаптированным под реальные `AppWidgetOptions` сетки лаунчера.
- При наличии `window.onWidgetUpdate` фоновое обновление вызывает эту функцию напрямую внутри уже загруженного `WebView` без пересоздания страницы.

## 2. Поток жестов с главного экрана

Наложенная сетка касаний `4×6` вычисляет нормализованные координаты `(normX, normY)` с учётом `fitCenter`-пропорций снимка и передаёт их в `window.__wcDispatchGesture(nx, ny, gestureType)`.

Поддерживаемые типы жестов (`gestureType`):
- `tap` — одиночное нажатие (генерирует `widgetcraft:gesture`, `pointerdown`/`mousedown`/`pointerup`/`mouseup`, `click`).
- `double_tap` — двойное нажатие в пределах 420 мс и 0.20 нормализованной дистанции (генерирует `widgetcraft:gesture` и `dblclick`).
- `long_press` — долгое нажатие (генерирует `widgetcraft:gesture`, `contextmenu` и `longpress`).

## 3. Кэш выполнения PHP и `$_WIDGET_STATE`

- PHP-движок (`PhpWidgetEngine`) кэширует чистый вывод по SHA-256 от кода PHP, HTML, заголовка, размера и режима экранирования (динамические функции времени и случайных чисел `time`, `date`, `microtime`, `rand`, `mt_rand` автоматически исключают кэширование).
- Изменения в `$_WIDGET_STATE` синхронизируются между `WidgetStateStore` (SharedPreferences) и `window.__WIDGET_STATE__` / `localStorage`.

## 4. Формат архивов `.wcr`

- **Версия 1 (`formatVersion: 1`)**: одиночный виджет с `manifest.json`, `index.html`, `style.css`, `script.js` и опционально `index.php`.
- **Версия 2 (`formatVersion: 2`)**: коллекция виджетов (`kind: "collection"`) со списком записей `widgets` и отдельными подкаталогами. При импорте поддерживается обратная совместимость с версией 1 и корректный разбор неизвестных/более новых полей.

## 5. Встроенная документация для ИИ

Для генерации новых виджетов с помощью внешних или локальных LLM передайте им файл [`AI_WIDGET_GUIDE.txt`](AI_WIDGET_GUIDE.txt).
