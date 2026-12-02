package com.example.widget

import android.annotation.SuppressLint
import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.os.Handler
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.material3.ColorScheme
import com.example.MainActivity
import com.example.data.ThemePreferencesRepository
import com.example.data.WidgetStateStore
import com.example.data.local.WidgetEntity
import com.example.model.WidgetGestureType
import com.example.model.WidgetSizePreset
import com.example.ui.theme.MaterialYouPalette
import com.example.ui.theme.ThemeMode
import com.example.ui.theme.resolveEffectivePalette
import com.example.ui.theme.resolveWidgetCraftColorScheme
import com.example.ui.webview.HtmlWidgetDocumentBuilder
import com.example.ui.webview.WidgetCraftBridge
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.FileOutputStream
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import kotlin.coroutines.resume

object HeadlessWidgetRuntimePool {

    private data class RuntimeEntry(
        val webView: WebView,
        var localWidgetId: Long,
        var contentSignature: Int,
        var widthPx: Int,
        var heightPx: Int,
        var themeJson: String = "{}",
        var deviceJson: String = "{}",
        @Volatile var lastCaptureAtMs: Long = 0L,
        @Volatile var isRendering: Boolean = false
    )

    private val entries = ConcurrentHashMap<Int, RuntimeEntry>()
    private val runtimeMutex = Mutex()
    private val poolScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val visualRequestSeq = AtomicLong(1L)

    internal fun resolvePixelSize(
        sizePreset: WidgetSizePreset,
        cellWidthDp: Int = 0,
        cellHeightDp: Int = 0,
        density: Float = 2.75f
    ): Pair<Int, Int> {
        val safeDensity = density.coerceIn(1.5f, 4.0f)
        val (rawW, rawH) = if (cellWidthDp > 0 && cellHeightDp > 0) {
            (cellWidthDp * safeDensity) to (cellHeightDp * safeDensity)
        } else {
            when (sizePreset) {
                WidgetSizePreset.ONE_BY_ONE -> (110f * safeDensity) to (110f * safeDensity)
                WidgetSizePreset.TWO_BY_TWO -> (190f * safeDensity) to (190f * safeDensity)
                WidgetSizePreset.FOUR_BY_TWO -> (336f * safeDensity) to (172f * safeDensity)
                WidgetSizePreset.FOUR_BY_FOUR -> (336f * safeDensity) to (336f * safeDensity)
                WidgetSizePreset.FREE -> (260f * safeDensity) to (180f * safeDensity)
            }
        }
        return clampBitmapDimensions(rawW, rawH)
    }

    internal fun clampBitmapDimensions(
        rawWidth: Float,
        rawHeight: Float,
        maxDim: Float = 1080f,
        maxBytes: Float = 900_000f
    ): Pair<Int, Int> {
        val longest = maxOf(rawWidth, rawHeight).coerceAtLeast(1f)
        val scaleDown = if (longest > maxDim) maxDim / longest else 1f
        var w = kotlin.math.round(rawWidth * scaleDown).toInt().coerceAtLeast(140)
        var h = kotlin.math.round(rawHeight * scaleDown).toInt().coerceAtLeast(140)

        val currentBytes = w.toFloat() * h.toFloat() * 4f
        if (currentBytes > maxBytes) {
            val memScale = kotlin.math.sqrt(maxBytes / currentBytes)
            w = kotlin.math.round(w * memScale).toInt().coerceAtLeast(120)
            h = kotlin.math.round(h * memScale).toInt().coerceAtLeast(120)
        }
        return w to h
    }

    internal fun resolveWebViewRenderSize(
        sizePreset: WidgetSizePreset,
        cellWidthDp: Int,
        cellHeightDp: Int,
        density: Float
    ): Pair<Int, Int> {
        val safeDensity = density.coerceIn(1.5f, 4.0f)
        val (rawW, rawH) = if (cellWidthDp > 0 && cellHeightDp > 0) {
            (cellWidthDp * safeDensity) to (cellHeightDp * safeDensity)
        } else {
            when (sizePreset) {
                WidgetSizePreset.ONE_BY_ONE -> (110f * safeDensity) to (110f * safeDensity)
                WidgetSizePreset.TWO_BY_TWO -> (190f * safeDensity) to (190f * safeDensity)
                WidgetSizePreset.FOUR_BY_TWO -> (336f * safeDensity) to (172f * safeDensity)
                WidgetSizePreset.FOUR_BY_FOUR -> (336f * safeDensity) to (336f * safeDensity)
                WidgetSizePreset.FREE -> (260f * safeDensity) to (180f * safeDensity)
            }
        }
        val maxRenderDim = 1080f
        val longest = maxOf(rawW, rawH).coerceAtLeast(1f)
        val scale = if (longest > maxRenderDim) maxRenderDim / longest else 1f
        val w = kotlin.math.round(rawW * scale).toInt().coerceAtLeast(180)
        val h = kotlin.math.round(rawH * scale).toInt().coerceAtLeast(180)
        return w to h
    }

    private fun resolveDarkFlag(context: Context, themeMode: ThemeMode): Boolean = when (themeMode) {
        ThemeMode.DARK -> true
        ThemeMode.LIGHT -> false
        ThemeMode.SYSTEM -> {
            (context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
                Configuration.UI_MODE_NIGHT_YES
        }
    }

    private fun buildWidgetHtmlDocument(
        appContext: Context,
        widget: WidgetEntity,
        colorScheme: ColorScheme,
        paletteName: String,
        isDark: Boolean,
        textScale: Float
    ): String {
        val state = WidgetStateStore.loadState(appContext, widget.id)
        return HtmlWidgetDocumentBuilder.buildPreviewDocument(
            htmlCode = widget.htmlCode,
            cssCode = widget.cssCode,
            jsCode = widget.jsCode,
            useMaterialTokens = widget.useMaterialTokens,
            colorScheme = colorScheme,
            phpCode = widget.phpCode,
            widgetTitle = widget.title,
            widgetSize = widget.sizePreset,
            textScale = textScale,
            backgroundAlpha = widget.backgroundAlpha,
            backgroundColorHex = widget.backgroundColorHex,
            shadowElevationDp = widget.shadowElevationDp,
            phpAutoescape = widget.phpAutoescape,
            widgetState = state,
            onPhpStateUpdated = { updated -> WidgetStateStore.saveState(appContext, updated, localWidgetId = widget.id) },
            enableBridge = true,
            enableMutationObserver = true,
            paletteName = paletteName,
            isDarkTheme = isDark
        )
    }

    suspend fun renderSnapshotForAppWidget(
        context: Context,
        appWidgetId: Int,
        widget: WidgetEntity,
        minWidthDp: Int = 0,
        minHeightDp: Int = 0,
        forceTickOrReload: Boolean = false
    ): Result<Unit> = runtimeMutex.withLock {
        val appContext = context.applicationContext
        val themePrefs = runCatching {
            ThemePreferencesRepository(appContext).preferencesFlow.first()
        }.getOrNull()
        val themeMode = themePrefs?.themeMode ?: ThemeMode.SYSTEM
        val effectivePalette = resolveEffectivePalette(
            appPalette = themePrefs?.palette ?: MaterialYouPalette.DYNAMIC,
            paletteOverride = widget.paletteOverride
        )
        val colorScheme = resolveWidgetCraftColorScheme(
            context = appContext,
            themeMode = themeMode,
            palette = effectivePalette
        )
        val isDark = resolveDarkFlag(appContext, themeMode)
        val textScale = appContext.resources.configuration.fontScale.coerceIn(0.6f, 2.5f)
        val preset = WidgetSizePreset.fromRaw(widget.sizePreset)
        val density = appContext.resources.displayMetrics.density
        val (widthPx, heightPx) = resolveWebViewRenderSize(preset, minWidthDp, minHeightDp, density)
        val htmlDoc = buildWidgetHtmlDocument(
            appContext = appContext,
            widget = widget,
            colorScheme = colorScheme,
            paletteName = effectivePalette.name.lowercase(),
            isDark = isDark,
            textScale = textScale
        )
        val themeJson = WidgetCraftBridge.buildThemeJson(
            colorScheme = colorScheme,
            paletteName = effectivePalette.name.lowercase(),
            isDark = isDark,
            textScale = textScale
        )
        val deviceJson = WidgetCraftBridge.buildDeviceJson(
            widthPx = widthPx,
            heightPx = heightPx,
            density = density,
            fontScale = textScale,
            widgetSize = widget.sizePreset,
            isDark = isDark
        )
        val signature = htmlDoc.hashCode()

        val initialLoad = ensureLoadedEntry(
            appContext = appContext,
            appWidgetId = appWidgetId,
            localWidgetId = widget.id,
            htmlDocument = htmlDoc,
            signature = signature,
            widthPx = widthPx,
            heightPx = heightPx,
            themeJson = themeJson,
            deviceJson = deviceJson,
            forceReload = false
        ) ?: return Result.failure(IllegalStateException("Не удалось инициализировать WebView"))

        var entry = initialLoad.first
        val wasReused = initialLoad.second
        entry.isRendering = true

        try {
            var waitForVisualState = !wasReused
            if (forceTickOrReload && wasReused) {
                val tickOutcome = withContext(Dispatchers.Main.immediate) {
                    evaluateWidgetUpdateHookOnMain(entry.webView)
                }
                if (tickOutcome == "hook") {
                    delay(24L)
                    waitForVisualState = false
                } else {
                    val reloaded = reloadEntryDocumentOnMain(
                        entry = entry,
                        htmlDocument = htmlDoc,
                        signature = signature,
                        widthPx = widthPx,
                        heightPx = heightPx,
                        themeJson = themeJson,
                        deviceJson = deviceJson
                    )
                    if (!reloaded) {
                        val recreated = ensureLoadedEntry(
                            appContext = appContext,
                            appWidgetId = appWidgetId,
                            localWidgetId = widget.id,
                            htmlDocument = htmlDoc,
                            signature = signature,
                            widthPx = widthPx,
                            heightPx = heightPx,
                            themeJson = themeJson,
                            deviceJson = deviceJson,
                            forceReload = true
                        ) ?: return Result.failure(IllegalStateException("Не удалось обновить WebView"))
                        entry = recreated.first
                        entry.isRendering = true
                    }
                    waitForVisualState = true
                }
            }

            val (bitmap, targets) = withContext(Dispatchers.Main.immediate) {
                val bmp = captureBitmapOnMain(
                    webView = entry.webView,
                    widthPx = widthPx,
                    heightPx = heightPx,
                    waitForVisualState = waitForVisualState
                )
                val extracted = if (bmp != null) {
                    extractTouchTargetsOnMain(entry.webView, widthPx, heightPx)
                } else {
                    emptyList()
                }
                bmp to extracted
            }
            if (bitmap == null) {
                return Result.failure(IllegalStateException("Не удалось отрисовать виджет"))
            }

            entry.lastCaptureAtMs = System.currentTimeMillis()
            WidgetBindingStore.saveTouchTargets(appContext, appWidgetId, widget.id, targets)
            return saveInstanceBitmap(appContext, appWidgetId, bitmap)
        } finally {
            entry.isRendering = false
        }
    }

    suspend fun dispatchTapAndRender(
        context: Context,
        appWidgetId: Int,
        widget: WidgetEntity,
        normX: Float,
        normY: Float,
        minWidthDp: Int = 0,
        minHeightDp: Int = 0,
        gestureType: WidgetGestureType = WidgetGestureType.TAP
    ): Result<Unit> = runtimeMutex.withLock {
        val appContext = context.applicationContext
        val themePrefs = runCatching {
            ThemePreferencesRepository(appContext).preferencesFlow.first()
        }.getOrNull()
        val themeMode = themePrefs?.themeMode ?: ThemeMode.SYSTEM
        val effectivePalette = resolveEffectivePalette(
            appPalette = themePrefs?.palette ?: MaterialYouPalette.DYNAMIC,
            paletteOverride = widget.paletteOverride
        )
        val colorScheme = resolveWidgetCraftColorScheme(
            context = appContext,
            themeMode = themeMode,
            palette = effectivePalette
        )
        val isDark = resolveDarkFlag(appContext, themeMode)
        val textScale = appContext.resources.configuration.fontScale.coerceIn(0.6f, 2.5f)
        val preset = WidgetSizePreset.fromRaw(widget.sizePreset)
        val density = appContext.resources.displayMetrics.density
        val (widthPx, heightPx) = resolveWebViewRenderSize(preset, minWidthDp, minHeightDp, density)
        val htmlDoc = buildWidgetHtmlDocument(
            appContext = appContext,
            widget = widget,
            colorScheme = colorScheme,
            paletteName = effectivePalette.name.lowercase(),
            isDark = isDark,
            textScale = textScale
        )
        val themeJson = WidgetCraftBridge.buildThemeJson(
            colorScheme = colorScheme,
            paletteName = effectivePalette.name.lowercase(),
            isDark = isDark,
            textScale = textScale
        )
        val deviceJson = WidgetCraftBridge.buildDeviceJson(
            widthPx = widthPx,
            heightPx = heightPx,
            density = density,
            fontScale = textScale,
            widgetSize = widget.sizePreset,
            isDark = isDark
        )
        val signature = htmlDoc.hashCode()

        val entry = ensureLoadedEntry(
            appContext = appContext,
            appWidgetId = appWidgetId,
            localWidgetId = widget.id,
            htmlDocument = htmlDoc,
            signature = signature,
            widthPx = widthPx,
            heightPx = heightPx,
            themeJson = themeJson,
            deviceJson = deviceJson,
            forceReload = false
        )?.first ?: return Result.failure(IllegalStateException("Не удалось инициализировать WebView"))

        entry.isRendering = true
        try {
            val (bitmap, targets) = withContext(Dispatchers.Main.immediate) {
                val bmp = executeTapAndCaptureOnMain(
                    webView = entry.webView,
                    widthPx = widthPx,
                    heightPx = heightPx,
                    normX = normX.coerceIn(0.01f, 0.99f),
                    normY = normY.coerceIn(0.01f, 0.99f),
                    gestureType = gestureType
                )
                val extracted = if (bmp != null) {
                    extractTouchTargetsOnMain(entry.webView, widthPx, heightPx)
                } else {
                    emptyList()
                }
                bmp to extracted
            }
            if (bitmap == null) {
                return Result.failure(IllegalStateException("Не удалось отрисовать обновление виджета"))
            }

            entry.lastCaptureAtMs = System.currentTimeMillis()
            WidgetBindingStore.saveTouchTargets(appContext, appWidgetId, widget.id, targets)
            return saveInstanceBitmap(appContext, appWidgetId, bitmap)
        } finally {
            entry.isRendering = false
        }
    }

    private fun handleMutationAutoRedraw(appContext: Context, appWidgetId: Int) {
        val currentEntry = entries[appWidgetId] ?: return
        val now = System.currentTimeMillis()
        if (currentEntry.isRendering || (now - currentEntry.lastCaptureAtMs) < 650L) {
            return
        }
        poolScope.launch {
            var didSave = false
            runtimeMutex.withLock {
                val entry = entries[appWidgetId] ?: return@withLock
                val nowInner = System.currentTimeMillis()
                if (entry.isRendering || (nowInner - entry.lastCaptureAtMs) < 650L) {
                    return@withLock
                }
                entry.isRendering = true
                try {
                    val (bitmap, targets) = withContext(Dispatchers.Main.immediate) {
                        val bmp = captureBitmapOnMain(
                            webView = entry.webView,
                            widthPx = entry.widthPx,
                            heightPx = entry.heightPx,
                            waitForVisualState = false
                        )
                        val extracted = if (bmp != null) {
                            extractTouchTargetsOnMain(entry.webView, entry.widthPx, entry.heightPx)
                        } else {
                            emptyList()
                        }
                        bmp to extracted
                    }
                    if (bitmap == null) return@withLock
                    entry.lastCaptureAtMs = System.currentTimeMillis()
                    WidgetBindingStore.saveTouchTargets(appContext, appWidgetId, entry.localWidgetId, targets)
                    didSave = saveInstanceBitmap(appContext, appWidgetId, bitmap).isSuccess
                } finally {
                    entry.isRendering = false
                }
            }
            if (didSave) {
                WidgetBindingStore.markRenderedNow(appContext, appWidgetId)
                WidgetCraftAppWidgetProvider.updateAppWidgetSuspend(
                    context = appContext,
                    appWidgetManager = AppWidgetManager.getInstance(appContext),
                    appWidgetId = appWidgetId,
                    forceRerender = false
                )
            }
        }
    }

    private suspend fun saveInstanceBitmap(
        appContext: Context,
        appWidgetId: Int,
        bitmap: Bitmap
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val outFile = WidgetBindingStore.instanceSnapshotFile(appContext, appWidgetId)
            outFile.parentFile?.mkdirs()
            FileOutputStream(outFile).use { stream ->
                bitmap.compress(Bitmap.CompressFormat.PNG, 100, stream)
            }
            bitmap.recycle()
        }
    }

    suspend fun invalidateForLocalWidget(context: Context, localWidgetId: Long) {
        withContext(Dispatchers.Main.immediate) {
            entries.entries.removeAll { (appWidgetId, entry) ->
                val matches = entry.localWidgetId == localWidgetId
                if (matches) {
                    runCatching {
                        entry.webView.stopLoading()
                        entry.webView.destroy()
                        WidgetBindingStore.instanceSnapshotFile(context, appWidgetId).delete()
                    }
                }
                matches
            }
        }
    }

    suspend fun invalidateAppWidget(context: Context, appWidgetId: Int) {
        withContext(Dispatchers.Main.immediate) {
            entries.remove(appWidgetId)?.let { entry ->
                runCatching {
                    entry.webView.stopLoading()
                    entry.webView.destroy()
                }
            }
            runCatching {
                WidgetBindingStore.instanceSnapshotFile(context, appWidgetId).delete()
            }
        }
    }

    suspend fun release(appWidgetIds: IntArray) {
        withContext(Dispatchers.Main.immediate) {
            appWidgetIds.forEach { appWidgetId ->
                entries.remove(appWidgetId)?.let { entry ->
                    runCatching {
                        entry.webView.stopLoading()
                        entry.webView.destroy()
                    }
                }
            }
        }
    }

    @SuppressLint("SetJavaScriptEnabled", "JavascriptInterface")
    private suspend fun ensureLoadedEntry(
        appContext: Context,
        appWidgetId: Int,
        localWidgetId: Long,
        htmlDocument: String,
        signature: Int,
        widthPx: Int,
        heightPx: Int,
        themeJson: String,
        deviceJson: String,
        forceReload: Boolean
    ): Pair<RuntimeEntry, Boolean>? = withContext(Dispatchers.Main.immediate) {
        val existing = entries[appWidgetId]
        if (!forceReload &&
            existing != null &&
            existing.localWidgetId == localWidgetId &&
            existing.contentSignature == signature
        ) {
            existing.themeJson = themeJson
            existing.deviceJson = deviceJson
            if (existing.widthPx != widthPx || existing.heightPx != heightPx) {
                existing.widthPx = widthPx
                existing.heightPx = heightPx
                existing.webView.layoutParams = ViewGroup.LayoutParams(widthPx, heightPx)
                val wSpec = View.MeasureSpec.makeMeasureSpec(widthPx, View.MeasureSpec.EXACTLY)
                val hSpec = View.MeasureSpec.makeMeasureSpec(heightPx, View.MeasureSpec.EXACTLY)
                existing.webView.measure(wSpec, hSpec)
                existing.webView.layout(0, 0, widthPx, heightPx)
                delay(60L)
            }
            return@withContext existing to true
        }

        existing?.let { old ->
            runCatching {
                old.webView.removeJavascriptInterface(WidgetCraftBridge.NATIVE_INTERFACE_NAME)
                old.webView.stopLoading()
                old.webView.destroy()
            }
            entries.remove(appWidgetId)
        }

        val webView = WebView(appContext).apply {
            layoutParams = ViewGroup.LayoutParams(widthPx, heightPx)
            setBackgroundColor(Color.TRANSPARENT)
            overScrollMode = WebView.OVER_SCROLL_NEVER
            isVerticalScrollBarEnabled = false
            isHorizontalScrollBarEnabled = false
            settings.apply {
                javaScriptEnabled = true
                domStorageEnabled = true
                allowFileAccess = false
                allowContentAccess = false
                databaseEnabled = false
                mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                loadWithOverviewMode = true
                useWideViewPort = true
            }
        }

        val entry = RuntimeEntry(
            webView = webView,
            localWidgetId = localWidgetId,
            contentSignature = signature,
            widthPx = widthPx,
            heightPx = heightPx,
            themeJson = themeJson,
            deviceJson = deviceJson,
            lastCaptureAtMs = System.currentTimeMillis()
        )

        val bridge = WidgetCraftBridge(
            context = appContext,
            localWidgetId = localWidgetId,
            themeJsonProvider = { entry.themeJson },
            deviceJsonProvider = { entry.deviceJson },
            onRefreshRequested = {
                poolScope.launch {
                    WidgetCraftAppWidgetProvider.updateAppWidgetSuspend(
                        context = appContext,
                        appWidgetManager = AppWidgetManager.getInstance(appContext),
                        appWidgetId = appWidgetId,
                        forceRerender = true
                    )
                }
            },
            onOpenAppScreen = { screen ->
                val intent = Intent(appContext, MainActivity::class.java).apply {
                    putExtra(WidgetCraftAppWidgetProvider.EXTRA_EDIT_WIDGET_ID, localWidgetId)
                    putExtra(WidgetCraftAppWidgetProvider.EXTRA_OPEN_SCREEN, screen)
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                }
                runCatching { appContext.startActivity(intent) }
            },
            onDomMutated = {
                handleMutationAutoRedraw(appContext, appWidgetId)
            }
        )
        webView.addJavascriptInterface(bridge, WidgetCraftBridge.NATIVE_INTERFACE_NAME)

        val wSpec = View.MeasureSpec.makeMeasureSpec(widthPx, View.MeasureSpec.EXACTLY)
        val hSpec = View.MeasureSpec.makeMeasureSpec(heightPx, View.MeasureSpec.EXACTLY)
        webView.measure(wSpec, hSpec)
        webView.layout(0, 0, widthPx, heightPx)

        val loaded = withTimeoutOrNull(3500L) {
            suspendCancellableCoroutine<Boolean> { cont ->
                val done = AtomicBoolean(false)
                val handler = Handler(Looper.getMainLooper())
                webView.webViewClient = object : WebViewClient() {
                    override fun onPageFinished(view: WebView?, url: String?) {
                        handler.postDelayed({
                            if (done.compareAndSet(false, true) && cont.isActive) {
                                cont.resume(true)
                            }
                        }, 180L)
                    }
                }
                cont.invokeOnCancellation {
                    handler.removeCallbacksAndMessages(null)
                }
                webView.loadDataWithBaseURL(
                    "https://widgetcraft.local/",
                    htmlDocument,
                    "text/html",
                    "UTF-8",
                    null
                )
            }
        } ?: false

        if (!loaded) {
            runCatching {
                webView.removeJavascriptInterface(WidgetCraftBridge.NATIVE_INTERFACE_NAME)
                webView.stopLoading()
                webView.destroy()
            }
            return@withContext null
        }

        entries[appWidgetId] = entry
        return@withContext entry to false
    }

    private suspend fun reloadEntryDocumentOnMain(
        entry: RuntimeEntry,
        htmlDocument: String,
        signature: Int,
        widthPx: Int,
        heightPx: Int,
        themeJson: String,
        deviceJson: String
    ): Boolean = withContext(Dispatchers.Main.immediate) {
        entry.contentSignature = signature
        entry.themeJson = themeJson
        entry.deviceJson = deviceJson
        if (entry.widthPx != widthPx || entry.heightPx != heightPx) {
            entry.widthPx = widthPx
            entry.heightPx = heightPx
            entry.webView.layoutParams = ViewGroup.LayoutParams(widthPx, heightPx)
        }
        val wSpec = View.MeasureSpec.makeMeasureSpec(widthPx, View.MeasureSpec.EXACTLY)
        val hSpec = View.MeasureSpec.makeMeasureSpec(heightPx, View.MeasureSpec.EXACTLY)
        entry.webView.measure(wSpec, hSpec)
        entry.webView.layout(0, 0, widthPx, heightPx)

        withTimeoutOrNull(2500L) {
            suspendCancellableCoroutine<Boolean> { cont ->
                val done = AtomicBoolean(false)
                val handler = Handler(Looper.getMainLooper())
                entry.webView.webViewClient = object : WebViewClient() {
                    override fun onPageFinished(view: WebView?, url: String?) {
                        handler.postDelayed({
                            if (done.compareAndSet(false, true) && cont.isActive) {
                                cont.resume(true)
                            }
                        }, 110L)
                    }
                }
                cont.invokeOnCancellation {
                    handler.removeCallbacksAndMessages(null)
                }
                entry.webView.loadDataWithBaseURL(
                    "https://widgetcraft.local/",
                    htmlDocument,
                    "text/html",
                    "UTF-8",
                    null
                )
            }
        } ?: false
    }

    private suspend fun evaluateWidgetUpdateHookOnMain(webView: WebView): String? {
        val script = """
            (function() {
              try {
                if (typeof window.onWidgetUpdate === 'function') {
                  window.onWidgetUpdate();
                  return 'hook';
                }
              } catch (e) {}
              return 'reload';
            })();
        """.trimIndent()
        val raw = withTimeoutOrNull(650L) {
            suspendCancellableCoroutine<String?> { cont ->
                webView.evaluateJavascript(script) { value ->
                    if (cont.isActive) cont.resume(value)
                }
            }
        }
        return raw?.trim()?.trim('"')
    }

    private suspend fun captureBitmapOnMain(
        webView: WebView,
        widthPx: Int,
        heightPx: Int,
        waitForVisualState: Boolean = true
    ): Bitmap? {
        val wSpec = View.MeasureSpec.makeMeasureSpec(widthPx, View.MeasureSpec.EXACTLY)
        val hSpec = View.MeasureSpec.makeMeasureSpec(heightPx, View.MeasureSpec.EXACTLY)
        val visualTimeoutMs = if (waitForVisualState) 180L else 45L
        withTimeoutOrNull(visualTimeoutMs) {
            suspendCancellableCoroutine<Unit> { cont ->
                val done = AtomicBoolean(false)
                webView.postVisualStateCallback(
                    visualRequestSeq.getAndIncrement(),
                    object : WebView.VisualStateCallback() {
                        override fun onComplete(requestId: Long) {
                            if (done.compareAndSet(false, true) && cont.isActive) {
                                cont.resume(Unit)
                            }
                        }
                    }
                )
            }
        }
        return runCatching {
            webView.measure(wSpec, hSpec)
            webView.layout(0, 0, widthPx, heightPx)
            val rawBitmap = Bitmap.createBitmap(widthPx, heightPx, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(rawBitmap)
            webView.draw(canvas)

            val (outW, outH) = clampBitmapDimensions(widthPx.toFloat(), heightPx.toFloat())
            if (outW != widthPx || outH != heightPx) {
                val scaled = Bitmap.createScaledBitmap(rawBitmap, outW, outH, true)
                if (scaled !== rawBitmap) {
                    rawBitmap.recycle()
                }
                scaled
            } else {
                rawBitmap
            }
        }.getOrNull()
    }

    private suspend fun executeTapAndCaptureOnMain(
        webView: WebView,
        widthPx: Int,
        heightPx: Int,
        normX: Float,
        normY: Float,
        gestureType: WidgetGestureType = WidgetGestureType.TAP
    ): Bitmap? {
        val wSpec = View.MeasureSpec.makeMeasureSpec(widthPx, View.MeasureSpec.EXACTLY)
        val hSpec = View.MeasureSpec.makeMeasureSpec(heightPx, View.MeasureSpec.EXACTLY)
        webView.measure(wSpec, hSpec)
        webView.layout(0, 0, widthPx, heightPx)

        val gestureWire = gestureType.wireValue
        val jsTapScript = """
            (function(nx, ny, gesture) {
              if (typeof window.__wcDispatchGesture === 'function') {
                return window.__wcDispatchGesture(nx, ny, gesture, $widthPx, $heightPx);
              }
              var w = window.innerWidth || document.documentElement.clientWidth || $widthPx;
              var h = window.innerHeight || document.documentElement.clientHeight || $heightPx;
              var px = nx * w;
              var py = ny * h;
              var target = document.elementFromPoint(px, py);
              if (target) {
                target.click();
              }
              return !!target;
            })($normX, $normY, '$gestureWire');
        """.trimIndent()

        withTimeoutOrNull(800L) {
            suspendCancellableCoroutine<Unit> { cont ->
                webView.evaluateJavascript(jsTapScript) {
                    if (cont.isActive) cont.resume(Unit)
                }
            }
        }

        delay(75L)
        return captureBitmapOnMain(
            webView = webView,
            widthPx = widthPx,
            heightPx = heightPx,
            waitForVisualState = false
        )
    }

    private suspend fun extractTouchTargetsOnMain(
        webView: WebView,
        widthPx: Int,
        heightPx: Int
    ): List<WidgetTouchTarget> {
        val raw = withTimeoutOrNull(450L) {
            suspendCancellableCoroutine<String?> { cont ->
                webView.evaluateJavascript(
                    "typeof window.__wcExtractTouchTargets === 'function' ? window.__wcExtractTouchTargets($widthPx, $heightPx) : '[]';"
                ) { result ->
                    if (cont.isActive) cont.resume(result)
                }
            }
        }
        return WidgetTouchLayoutPlanner.parseTouchTargetsJson(raw)
    }
}
