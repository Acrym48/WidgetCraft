package com.example.widget

import android.annotation.SuppressLint
import android.content.Context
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
import com.example.data.ThemePreferencesRepository
import com.example.data.local.WidgetEntity
import com.example.model.WidgetSizePreset
import com.example.ui.theme.MaterialYouPalette
import com.example.ui.theme.ThemeMode
import com.example.ui.theme.resolveWidgetCraftColorScheme
import com.example.ui.webview.HtmlWidgetDocumentBuilder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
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
        var heightPx: Int
    )

    private val entries = ConcurrentHashMap<Int, RuntimeEntry>()
    private val runtimeMutex = Mutex()
    private val visualRequestSeq = AtomicLong(1L)

    fun resolvePixelSize(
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
                WidgetSizePreset.ONE_BY_ONE -> 320f to 320f
                WidgetSizePreset.TWO_BY_TWO -> 460f to 460f
                WidgetSizePreset.FOUR_BY_TWO -> 560f to 300f
                WidgetSizePreset.FOUR_BY_FOUR -> 460f to 460f
                WidgetSizePreset.FREE -> 520f to 340f
            }
        }
        val maxDim = 480f
        val longest = maxOf(rawW, rawH).coerceAtLeast(1f)
        val scaleDown = if (longest > maxDim) maxDim / longest else 1f
        var w = kotlin.math.round(rawW * scaleDown).toInt().coerceAtLeast(140)
        var h = kotlin.math.round(rawH * scaleDown).toInt().coerceAtLeast(140)

        val maxBytes = 900_000f
        val currentBytes = w.toFloat() * h.toFloat() * 4f
        if (currentBytes > maxBytes) {
            val memScale = kotlin.math.sqrt(maxBytes / currentBytes)
            w = kotlin.math.round(w * memScale).toInt().coerceAtLeast(120)
            h = kotlin.math.round(h * memScale).toInt().coerceAtLeast(120)
        }
        return w to h
    }

    private fun resolveWebViewRenderSize(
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
                WidgetSizePreset.ONE_BY_ONE -> (100f * safeDensity) to (100f * safeDensity)
                WidgetSizePreset.TWO_BY_TWO -> (180f * safeDensity) to (180f * safeDensity)
                WidgetSizePreset.FOUR_BY_TWO -> (330f * safeDensity) to (170f * safeDensity)
                WidgetSizePreset.FOUR_BY_FOUR -> (330f * safeDensity) to (330f * safeDensity)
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
        val colorScheme = resolveWidgetCraftColorScheme(
            context = appContext,
            themeMode = themePrefs?.themeMode ?: ThemeMode.SYSTEM,
            palette = themePrefs?.palette ?: MaterialYouPalette.DYNAMIC
        )
        val preset = WidgetSizePreset.fromRaw(widget.sizePreset)
        val density = appContext.resources.displayMetrics.density
        val (widthPx, heightPx) = resolveWebViewRenderSize(preset, minWidthDp, minHeightDp, density)
        val htmlDoc = HtmlWidgetDocumentBuilder.buildPreviewDocument(
            htmlCode = widget.htmlCode,
            cssCode = widget.cssCode,
            jsCode = widget.jsCode,
            useMaterialTokens = widget.useMaterialTokens,
            colorScheme = colorScheme,
            phpCode = widget.phpCode,
            widgetTitle = widget.title,
            widgetSize = widget.sizePreset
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
            forceReload = false
        ) ?: return Result.failure(IllegalStateException("Не удалось инициализировать WebView"))

        var entry = initialLoad.first
        val wasReused = initialLoad.second

        if (forceTickOrReload && wasReused) {
            val tickOutcome = withContext(Dispatchers.Main.immediate) {
                evaluateWidgetUpdateHookOnMain(entry.webView)
            }
            if (tickOutcome == "hook") {
                delay(35L)
            } else {
                val reloaded = ensureLoadedEntry(
                    appContext = appContext,
                    appWidgetId = appWidgetId,
                    localWidgetId = widget.id,
                    htmlDocument = htmlDoc,
                    signature = signature,
                    widthPx = widthPx,
                    heightPx = heightPx,
                    forceReload = true
                ) ?: return Result.failure(IllegalStateException("Не удалось обновить WebView"))
                entry = reloaded.first
            }
        }

        val bitmap = withContext(Dispatchers.Main.immediate) {
            captureBitmapOnMain(entry.webView, widthPx, heightPx)
        } ?: return Result.failure(IllegalStateException("Не удалось отрисовать виджет"))

        return saveInstanceBitmap(appContext, appWidgetId, bitmap)
    }

    suspend fun dispatchTapAndRender(
        context: Context,
        appWidgetId: Int,
        widget: WidgetEntity,
        normX: Float,
        normY: Float,
        minWidthDp: Int = 0,
        minHeightDp: Int = 0
    ): Result<Unit> = runtimeMutex.withLock {
        val appContext = context.applicationContext
        val themePrefs = runCatching {
            ThemePreferencesRepository(appContext).preferencesFlow.first()
        }.getOrNull()
        val colorScheme = resolveWidgetCraftColorScheme(
            context = appContext,
            themeMode = themePrefs?.themeMode ?: ThemeMode.SYSTEM,
            palette = themePrefs?.palette ?: MaterialYouPalette.DYNAMIC
        )
        val preset = WidgetSizePreset.fromRaw(widget.sizePreset)
        val density = appContext.resources.displayMetrics.density
        val (widthPx, heightPx) = resolveWebViewRenderSize(preset, minWidthDp, minHeightDp, density)
        val htmlDoc = HtmlWidgetDocumentBuilder.buildPreviewDocument(
            htmlCode = widget.htmlCode,
            cssCode = widget.cssCode,
            jsCode = widget.jsCode,
            useMaterialTokens = widget.useMaterialTokens,
            colorScheme = colorScheme,
            phpCode = widget.phpCode,
            widgetTitle = widget.title,
            widgetSize = widget.sizePreset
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
            forceReload = false
        )?.first ?: return Result.failure(IllegalStateException("Не удалось инициализировать WebView"))

        val bitmap = withContext(Dispatchers.Main.immediate) {
            executeTapAndCaptureOnMain(
                webView = entry.webView,
                widthPx = widthPx,
                heightPx = heightPx,
                normX = normX.coerceIn(0.02f, 0.98f),
                normY = normY.coerceIn(0.02f, 0.98f)
            )
        } ?: return Result.failure(IllegalStateException("Не удалось отрисовать обновление виджета"))

        return saveInstanceBitmap(appContext, appWidgetId, bitmap)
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

    @SuppressLint("SetJavaScriptEnabled")
    private suspend fun ensureLoadedEntry(
        appContext: Context,
        appWidgetId: Int,
        localWidgetId: Long,
        htmlDocument: String,
        signature: Int,
        widthPx: Int,
        heightPx: Int,
        forceReload: Boolean
    ): Pair<RuntimeEntry, Boolean>? = withContext(Dispatchers.Main.immediate) {
        val existing = entries[appWidgetId]
        if (!forceReload &&
            existing != null &&
            existing.localWidgetId == localWidgetId &&
            existing.contentSignature == signature
        ) {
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
                webView.stopLoading()
                webView.destroy()
            }
            return@withContext null
        }

        RuntimeEntry(
            webView = webView,
            localWidgetId = localWidgetId,
            contentSignature = signature,
            widthPx = widthPx,
            heightPx = heightPx
        ).also { entries[appWidgetId] = it } to false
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
        val raw = withTimeoutOrNull(800L) {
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
        heightPx: Int
    ): Bitmap? {
        val wSpec = View.MeasureSpec.makeMeasureSpec(widthPx, View.MeasureSpec.EXACTLY)
        val hSpec = View.MeasureSpec.makeMeasureSpec(heightPx, View.MeasureSpec.EXACTLY)
        withTimeoutOrNull(400L) {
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

            val maxDim = 480f
            val maxBytes = 900_000f
            val longest = maxOf(widthPx, heightPx).toFloat()
            var outW = widthPx
            var outH = heightPx
            if (longest > maxDim) {
                val s = maxDim / longest
                outW = kotlin.math.round(outW * s).toInt().coerceAtLeast(120)
                outH = kotlin.math.round(outH * s).toInt().coerceAtLeast(120)
            }
            val estBytes = outW.toFloat() * outH.toFloat() * 4f
            if (estBytes > maxBytes) {
                val memScale = kotlin.math.sqrt(maxBytes / estBytes)
                outW = kotlin.math.round(outW * memScale).toInt().coerceAtLeast(120)
                outH = kotlin.math.round(outH * memScale).toInt().coerceAtLeast(120)
            }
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
        normY: Float
    ): Bitmap? {
        val wSpec = View.MeasureSpec.makeMeasureSpec(widthPx, View.MeasureSpec.EXACTLY)
        val hSpec = View.MeasureSpec.makeMeasureSpec(heightPx, View.MeasureSpec.EXACTLY)
        webView.measure(wSpec, hSpec)
        webView.layout(0, 0, widthPx, heightPx)

        val jsTapScript = """
            (function(nx, ny) {
              var w = window.innerWidth || document.documentElement.clientWidth || $widthPx;
              var h = window.innerHeight || document.documentElement.clientHeight || $heightPx;
              var px = nx * w;
              var py = ny * h;
              var el = document.elementFromPoint(px, py);
              var selector = 'button, a, input, select, textarea, label, [role="button"], [onclick], .btn, .k, .key, .chip, .card';
              var target = el ? el.closest(selector) : null;
              if (!target) {
                var all = Array.from(document.querySelectorAll(selector));
                var best = null;
                var bestDist = 1e9;
                for (var i = 0; i < all.length; i++) {
                  var r = all[i].getBoundingClientRect();
                  if (r.width <= 0 || r.height <= 0) continue;
                  var cx = Math.max(r.left, Math.min(px, r.right));
                  var cy = Math.max(r.top, Math.min(py, r.bottom));
                  var d = Math.hypot(px - cx, py - cy);
                  if (d < bestDist && d <= Math.min(w, h) * 0.08) {
                    bestDist = d;
                    best = all[i];
                  }
                }
                target = best || el;
              }
              if (target) {
                if (target.tagName === 'INPUT' && (target.type === 'checkbox' || target.type === 'radio')) {
                  target.click();
                } else {
                  target.dispatchEvent(new MouseEvent('pointerdown', { bubbles: true, cancelable: true, clientX: px, clientY: py }));
                  target.dispatchEvent(new MouseEvent('mousedown', { bubbles: true, cancelable: true, clientX: px, clientY: py }));
                  target.dispatchEvent(new MouseEvent('pointerup', { bubbles: true, cancelable: true, clientX: px, clientY: py }));
                  target.dispatchEvent(new MouseEvent('mouseup', { bubbles: true, cancelable: true, clientX: px, clientY: py }));
                  target.click();
                }
              }
              return !!target;
            })($normX, $normY);
        """.trimIndent()

        withTimeoutOrNull(800L) {
            suspendCancellableCoroutine<Unit> { cont ->
                webView.evaluateJavascript(jsTapScript) {
                    if (cont.isActive) cont.resume(Unit)
                }
            }
        }

        delay(90L)
        return captureBitmapOnMain(webView, widthPx, heightPx)
    }
}
