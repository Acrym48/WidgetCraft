package com.example.widget

import android.annotation.SuppressLint
import android.app.Activity
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import androidx.compose.material3.ColorScheme
import com.example.data.WidgetStateStore
import com.example.model.WidgetSizePreset
import com.example.ui.webview.HtmlWidgetDocumentBuilder
import com.example.ui.webview.WidgetCraftBridge
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.FileOutputStream
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.coroutines.resume

sealed interface PinWidgetResult {
    data object PinnedRequested : PinWidgetResult
    data object UnsupportedLauncher : PinWidgetResult
    data class Failed(val message: String) : PinWidgetResult
}

object HtmlWidgetSnapshotRenderer {

    private tailrec fun Context.findActivity(): Activity? = when (this) {
        is Activity -> this
        is ContextWrapper -> baseContext.findActivity()
        else -> null
    }

    suspend fun renderAndSaveSnapshot(
        context: Context,
        localWidgetId: Long,
        htmlCode: String,
        cssCode: String,
        jsCode: String,
        sizePreset: WidgetSizePreset,
        useMaterialTokens: Boolean,
        colorScheme: ColorScheme,
        phpCode: String = "",
        widgetTitle: String = "",
        backgroundAlpha: Float = 1.0f,
        backgroundColorHex: String = "",
        shadowElevationDp: Float = 0.0f,
        phpAutoescape: Boolean = true,
        paletteName: String = "dynamic",
        isDarkTheme: Boolean = false
    ): Result<Unit> {
        if (localWidgetId <= 0L) {
            return Result.failure(IllegalArgumentException("Некорректный ID виджета"))
        }
        val textScale = context.resources.configuration.fontScale.coerceIn(0.6f, 2.5f)
        val initialState = WidgetStateStore.loadState(context, localWidgetId)
        val htmlDoc = HtmlWidgetDocumentBuilder.buildPreviewDocument(
            htmlCode = htmlCode,
            cssCode = cssCode,
            jsCode = jsCode,
            useMaterialTokens = useMaterialTokens,
            colorScheme = colorScheme,
            phpCode = phpCode,
            widgetTitle = widgetTitle,
            widgetSize = sizePreset.rawValue,
            textScale = textScale,
            backgroundAlpha = backgroundAlpha,
            backgroundColorHex = backgroundColorHex,
            shadowElevationDp = shadowElevationDp,
            phpAutoescape = phpAutoescape,
            widgetState = initialState,
            onPhpStateUpdated = { newState -> WidgetStateStore.saveState(context, newState, localWidgetId = localWidgetId) },
            enableBridge = true,
            enableMutationObserver = false,
            paletteName = paletteName,
            isDarkTheme = isDarkTheme
        )
        val density = context.resources.displayMetrics.density
        val (renderWidthPx, renderHeightPx) = HeadlessWidgetRuntimePool.resolveWebViewRenderSize(
            sizePreset = sizePreset,
            cellWidthDp = 0,
            cellHeightDp = 0,
            density = density
        )
        val (widthPx, heightPx) = HeadlessWidgetRuntimePool.clampBitmapDimensions(
            rawWidth = renderWidthPx.toFloat(),
            rawHeight = renderHeightPx.toFloat()
        )

        val bridge = WidgetCraftBridge(
            context = context.applicationContext,
            localWidgetId = localWidgetId,
            themeJsonProvider = {
                WidgetCraftBridge.buildThemeJson(
                    colorScheme = colorScheme,
                    paletteName = paletteName,
                    isDark = isDarkTheme,
                    textScale = textScale
                )
            },
            deviceJsonProvider = {
                WidgetCraftBridge.buildDeviceJson(
                    widthPx = renderWidthPx,
                    heightPx = renderHeightPx,
                    density = density,
                    fontScale = textScale,
                    widgetSize = sizePreset.rawValue,
                    isDark = isDarkTheme
                )
            }
        )

        val rawBitmap = withTimeoutOrNull(4500L) {
            renderHtmlToBitmapOnMain(context, htmlDoc, renderWidthPx, renderHeightPx, bridge)
        } ?: return Result.failure(IllegalStateException("Не удалось отрендерить превью виджета"))

        val bitmap = if (widthPx != renderWidthPx || heightPx != renderHeightPx) {
            val scaled = Bitmap.createScaledBitmap(rawBitmap, widthPx, heightPx, true)
            if (scaled !== rawBitmap) {
                rawBitmap.recycle()
            }
            scaled
        } else {
            rawBitmap
        }

        return withContext(Dispatchers.IO) {
            runCatching {
                val outFile = WidgetBindingStore.snapshotFile(context, localWidgetId)
                outFile.parentFile?.mkdirs()
                FileOutputStream(outFile).use { stream ->
                    bitmap.compress(Bitmap.CompressFormat.PNG, 100, stream)
                }
                bitmap.recycle()
            }
        }
    }

    @SuppressLint("SetJavaScriptEnabled", "JavascriptInterface")
    private suspend fun renderHtmlToBitmapOnMain(
        context: Context,
        htmlDocument: String,
        widthPx: Int,
        heightPx: Int,
        bridge: WidgetCraftBridge? = null
    ): Bitmap? = withContext(Dispatchers.Main.immediate) {
        val activity = context.findActivity()
        val decorGroup = activity?.window?.decorView as? ViewGroup
        val hostOverlay = if (decorGroup != null) {
            FrameLayout(activity).apply {
                alpha = 0f
                isClickable = false
                isFocusable = false
                layoutParams = ViewGroup.LayoutParams(widthPx, heightPx)
            }.also { decorGroup.addView(it) }
        } else {
            null
        }

        val webView = WebView(activity ?: context.applicationContext).apply {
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
            if (bridge != null) {
                addJavascriptInterface(bridge, WidgetCraftBridge.NATIVE_INTERFACE_NAME)
            }
        }
        hostOverlay?.addView(webView)

        try {
            val widthSpec = View.MeasureSpec.makeMeasureSpec(widthPx, View.MeasureSpec.EXACTLY)
            val heightSpec = View.MeasureSpec.makeMeasureSpec(heightPx, View.MeasureSpec.EXACTLY)
            webView.measure(widthSpec, heightSpec)
            webView.layout(0, 0, widthPx, heightPx)

            suspendCancellableCoroutine { continuation ->
                val finished = AtomicBoolean(false)
                val handler = Handler(Looper.getMainLooper())

                fun captureAndResume() {
                    if (!finished.compareAndSet(false, true)) return
                    val captured = runCatching {
                        webView.measure(widthSpec, heightSpec)
                        webView.layout(0, 0, widthPx, heightPx)
                        val bmp = Bitmap.createBitmap(widthPx, heightPx, Bitmap.Config.ARGB_8888)
                        val canvas = Canvas(bmp)
                        webView.draw(canvas)
                        bmp
                    }.getOrNull()
                    if (continuation.isActive) {
                        continuation.resume(captured)
                    } else {
                        captured?.recycle()
                    }
                }

                webView.webViewClient = object : WebViewClient() {
                    override fun onPageFinished(view: WebView?, url: String?) {
                        handler.postDelayed({ captureAndResume() }, 240L)
                    }
                }

                continuation.invokeOnCancellation {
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
        } finally {
            hostOverlay?.let { overlay ->
                overlay.removeView(webView)
                decorGroup?.removeView(overlay)
            }
            runCatching { webView.removeJavascriptInterface(WidgetCraftBridge.NATIVE_INTERFACE_NAME) }
            webView.stopLoading()
            webView.destroy()
        }
    }

    fun requestPinToHomeScreen(
        context: Context,
        localWidgetId: Long,
        sizePreset: WidgetSizePreset
    ): PinWidgetResult {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
            return PinWidgetResult.UnsupportedLauncher
        }
        val appWidgetManager = AppWidgetManager.getInstance(context)
        if (!appWidgetManager.isRequestPinAppWidgetSupported) {
            return PinWidgetResult.UnsupportedLauncher
        }

        WidgetBindingStore.setPendingPinWidgetId(context, localWidgetId)
        val providerClass = WidgetCraftAppWidgetProvider.providerClassForPreset(sizePreset)
        val provider = ComponentName(context, providerClass)
        val callbackIntent = Intent(context, providerClass).apply {
            action = WidgetCraftAppWidgetProvider.ACTION_PIN_SUCCESS
            putExtra(WidgetCraftAppWidgetProvider.EXTRA_LOCAL_WIDGET_ID, localWidgetId)
        }
        val pendingFlags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
        } else {
            PendingIntent.FLAG_UPDATE_CURRENT
        }
        val successCallback = PendingIntent.getBroadcast(
            context,
            localWidgetId.toInt(),
            callbackIntent,
            pendingFlags
        )

        val accepted = runCatching {
            appWidgetManager.requestPinAppWidget(provider, null, successCallback)
        }.getOrElse { err ->
            return PinWidgetResult.Failed(err.localizedMessage ?: "Не удалось запросить закрепление виджета")
        }

        return if (accepted) PinWidgetResult.PinnedRequested else PinWidgetResult.UnsupportedLauncher
    }
}
