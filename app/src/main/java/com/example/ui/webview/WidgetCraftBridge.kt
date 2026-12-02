package com.example.ui.webview

import android.content.Context
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.webkit.JavascriptInterface
import androidx.compose.material3.ColorScheme
import com.example.data.WidgetStateStore
import com.example.ui.theme.toCssHex
import java.util.Locale

/**
 * Sandboxed JS-to-Native bridge exposed as `_WidgetCraftNative` and wrapped
 * by `window.WidgetCraft` inside widget HTML documents.
 *
 * Strictly exposes ONLY the five @JavascriptInterface methods:
 * refresh(), openApp(screen), getTheme(), getDevice(), postMessage(key, value).
 */
class WidgetCraftBridge(
    private val context: Context? = null,
    private val localWidgetId: Long = 0L,
    private val themeJsonProvider: () -> String = { "{}" },
    private val deviceJsonProvider: () -> String = { "{}" },
    private val onRefreshRequested: (() -> Unit)? = null,
    private val onOpenAppScreen: ((String) -> Unit)? = null,
    private val onPostMessage: ((String, String) -> Unit)? = null,
    private val onDomMutated: (() -> Unit)? = null
) {
    private val mainHandler = Handler(Looper.getMainLooper())

    @JavascriptInterface
    fun refresh() {
        val callback = onRefreshRequested ?: return
        if (Looper.myLooper() == Looper.getMainLooper()) {
            runCatching { callback() }
        } else {
            mainHandler.post { runCatching { callback() } }
        }
    }

    @JavascriptInterface
    fun openApp(screen: String?) {
        val sanitized = sanitizeScreenRoute(screen)
        val callback = onOpenAppScreen ?: return
        if (Looper.myLooper() == Looper.getMainLooper()) {
            runCatching { callback(sanitized) }
        } else {
            mainHandler.post { runCatching { callback(sanitized) } }
        }
    }

    @JavascriptInterface
    fun getTheme(): String = runCatching { themeJsonProvider() }.getOrDefault("{}")

    @JavascriptInterface
    fun getDevice(): String = runCatching { deviceJsonProvider() }.getOrDefault("{}")

    @JavascriptInterface
    fun postMessage(key: String?, value: String?) {
        val rawKey = key?.trim().orEmpty()
        if (rawKey.isEmpty()) return

        if (rawKey == INTERNAL_MUTATION_KEY) {
            val cb = onDomMutated ?: return
            if (Looper.myLooper() == Looper.getMainLooper()) {
                runCatching { cb() }
            } else {
                mainHandler.post { runCatching { cb() } }
            }
            return
        }

        val safeKey = sanitizeMessageKey(rawKey) ?: return
        val safeValue = (value ?: "").take(MAX_VALUE_LENGTH)

        val appContext = context?.applicationContext
        if (appContext != null && localWidgetId > 0L) {
            WidgetStateStore.putEntry(appContext, safeKey, safeValue, localWidgetId = localWidgetId)
        }

        val callback = onPostMessage ?: return
        if (Looper.myLooper() == Looper.getMainLooper()) {
            runCatching { callback(safeKey, safeValue) }
        } else {
            mainHandler.post { runCatching { callback(safeKey, safeValue) } }
        }
    }

    companion object {
        const val NATIVE_INTERFACE_NAME = "_WidgetCraftNative"
        const val INTERNAL_MUTATION_KEY = "__widgetcraft_mutation"
        private const val MAX_KEY_LENGTH = 64
        private const val MAX_VALUE_LENGTH = 4096

        val ALLOWED_SCREENS = setOf("widgets", "studio", "templates")

        fun sanitizeScreenRoute(raw: String?): String {
            val normalized = raw?.trim()?.lowercase(Locale.US).orEmpty()
            return when (normalized) {
                "widgets", "home", "collection" -> "widgets"
                "studio", "editor" -> "studio"
                "templates", "gallery" -> "templates"
                else -> "widgets"
            }
        }

        fun sanitizeMessageKey(raw: String): String? {
            val trimmed = raw.trim()
            if (trimmed.isEmpty() || trimmed.length > MAX_KEY_LENGTH) return null
            if (trimmed.startsWith("__widgetcraft_")) return null
            val cleaned = trimmed.replace(Regex("[^a-zA-Z0-9_.-]"), "_")
            return cleaned.takeIf { it.isNotEmpty() }
        }

        fun buildThemeJson(
            colorScheme: ColorScheme,
            paletteName: String = "dynamic",
            isDark: Boolean = false,
            textScale: Float = 1.0f
        ): String {
            val safeScale = String.format(Locale.US, "%.2f", textScale.coerceIn(0.5f, 3.0f))
            return buildString {
                append('{')
                append("\"palette\":").append(quoteJson(paletteName.ifBlank { "dynamic" })).append(',')
                append("\"isDark\":").append(isDark).append(',')
                append("\"textScale\":").append(safeScale).append(',')
                append("\"primary\":").append(quoteJson(colorScheme.primary.toCssHex())).append(',')
                append("\"onPrimary\":").append(quoteJson(colorScheme.onPrimary.toCssHex())).append(',')
                append("\"primaryContainer\":").append(quoteJson(colorScheme.primaryContainer.toCssHex())).append(',')
                append("\"secondary\":").append(quoteJson(colorScheme.secondary.toCssHex())).append(',')
                append("\"tertiary\":").append(quoteJson(colorScheme.tertiary.toCssHex())).append(',')
                append("\"surface\":").append(quoteJson(colorScheme.surface.toCssHex())).append(',')
                append("\"surfaceContainer\":").append(quoteJson(colorScheme.surfaceContainer.toCssHex())).append(',')
                append("\"onSurface\":").append(quoteJson(colorScheme.onSurface.toCssHex())).append(',')
                append("\"outline\":").append(quoteJson(colorScheme.outline.toCssHex()))
                append('}')
            }
        }

        fun buildDeviceJson(
            widthPx: Int = 0,
            heightPx: Int = 0,
            density: Float = 1.0f,
            fontScale: Float = 1.0f,
            widgetSize: String = "",
            isDark: Boolean = false,
            sdkInt: Int = Build.VERSION.SDK_INT
        ): String {
            val safeDensity = String.format(Locale.US, "%.2f", density.coerceIn(0.5f, 6.0f))
            val safeFontScale = String.format(Locale.US, "%.2f", fontScale.coerceIn(0.5f, 3.0f))
            return buildString {
                append('{')
                append("\"platform\":\"android\",")
                append("\"sdkInt\":").append(sdkInt).append(',')
                append("\"width\":").append(widthPx.coerceAtLeast(0)).append(',')
                append("\"height\":").append(heightPx.coerceAtLeast(0)).append(',')
                append("\"density\":").append(safeDensity).append(',')
                append("\"fontScale\":").append(safeFontScale).append(',')
                append("\"widgetSize\":").append(quoteJson(widgetSize)).append(',')
                append("\"isDark\":").append(isDark)
                append('}')
            }
        }

        private fun quoteJson(value: String): String = buildString(value.length + 4) {
            append('"')
            for (c in value) {
                when (c) {
                    '"' -> append("\\\"")
                    '\\' -> append("\\\\")
                    '\n' -> append("\\n")
                    '\r' -> append("\\r")
                    '\t' -> append("\\t")
                    '<' -> append("\\u003C")
                    '>' -> append("\\u003E")
                    else -> if (c.code < 0x20) {
                        append("\\u").append(c.code.toString(16).padStart(4, '0'))
                    } else {
                        append(c)
                    }
                }
            }
            append('"')
        }
    }
}
