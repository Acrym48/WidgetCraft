package com.example.ui.webview

import android.annotation.SuppressLint
import android.graphics.Color
import android.view.ViewGroup
import android.webkit.ConsoleMessage
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.model.ConsoleLevel
import com.example.model.WidgetSizePreset

@SuppressLint("SetJavaScriptEnabled", "ClickableViewAccessibility")
@Composable
fun WidgetWebView(
    htmlDocument: String,
    runRevision: Int,
    modifier: Modifier = Modifier,
    interactive: Boolean = true,
    onConsoleMessage: ((ConsoleLevel, String, Int) -> Unit)? = null
) {
    val currentConsoleCallback by rememberUpdatedState(onConsoleMessage)
    var webViewRef by remember { mutableStateOf<WebView?>(null) }
    var lastLoadedKey by remember { mutableStateOf<Pair<String, Int>?>(null) }

    DisposableEffect(Unit) {
        onDispose {
            webViewRef?.let { wv ->
                wv.stopLoading()
                wv.loadUrl("about:blank")
                wv.clearHistory()
                wv.removeAllViews()
                wv.destroy()
            }
            webViewRef = null
        }
    }

    AndroidView(
        modifier = modifier,
        factory = { context ->
            WebView(context).apply {
                layoutParams = ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT
                )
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
                    setSupportZoom(false)
                    builtInZoomControls = false
                }

                if (!interactive) {
                    isClickable = false
                    isFocusable = false
                    setOnTouchListener { _, _ -> true }
                }

                webViewClient = object : WebViewClient() {
                    override fun shouldOverrideUrlLoading(
                        view: WebView?,
                        request: WebResourceRequest?
                    ): Boolean = true
                }

                webChromeClient = object : WebChromeClient() {
                    override fun onConsoleMessage(consoleMessage: ConsoleMessage?): Boolean {
                        if (consoleMessage != null) {
                            val level = when (consoleMessage.messageLevel()) {
                                ConsoleMessage.MessageLevel.ERROR -> ConsoleLevel.ERROR
                                ConsoleMessage.MessageLevel.WARNING -> ConsoleLevel.WARN
                                ConsoleMessage.MessageLevel.TIP -> ConsoleLevel.INFO
                                else -> ConsoleLevel.LOG
                            }
                            currentConsoleCallback?.invoke(
                                level,
                                consoleMessage.message() ?: "",
                                consoleMessage.lineNumber()
                            )
                        }
                        return true
                    }
                }

                webViewRef = this
            }
        },
        update = { webView ->
            val targetKey = htmlDocument to runRevision
            if (lastLoadedKey != targetKey) {
                lastLoadedKey = targetKey
                webView.loadDataWithBaseURL(
                    "https://widgetcraft.local/",
                    htmlDocument,
                    "text/html",
                    "UTF-8",
                    null
                )
            }
        }
    )
}

@Composable
fun WidgetAspectStage(
    htmlDocument: String,
    runRevision: Int,
    aspectRatio: Float?,
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 22.dp,
    interactive: Boolean = true,
    onConsoleMessage: ((ConsoleLevel, String, Int) -> Unit)? = null
) {
    BoxWithConstraints(
        contentAlignment = Alignment.Center,
        modifier = modifier
    ) {
        val frameModifier = if (aspectRatio != null && maxWidth > 0.dp && maxHeight > 0.dp) {
            val containerRatio = maxWidth / maxHeight
            if (containerRatio >= aspectRatio) {
                Modifier
                    .fillMaxHeight()
                    .aspectRatio(aspectRatio, matchHeightConstraintsFirst = true)
            } else {
                Modifier
                    .fillMaxWidth()
                    .aspectRatio(aspectRatio, matchHeightConstraintsFirst = false)
            }
        } else {
            Modifier.fillMaxSize()
        }
        WidgetWebView(
            htmlDocument = htmlDocument,
            runRevision = runRevision,
            interactive = interactive,
            onConsoleMessage = onConsoleMessage,
            modifier = frameModifier.clip(RoundedCornerShape(cornerRadius))
        )
    }
}

@Composable
fun WidgetAspectStage(
    htmlDocument: String,
    runRevision: Int,
    sizePreset: WidgetSizePreset,
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 22.dp,
    interactive: Boolean = true,
    onConsoleMessage: ((ConsoleLevel, String, Int) -> Unit)? = null
) {
    WidgetAspectStage(
        htmlDocument = htmlDocument,
        runRevision = runRevision,
        aspectRatio = sizePreset.aspectRatio,
        modifier = modifier,
        cornerRadius = cornerRadius,
        interactive = interactive,
        onConsoleMessage = onConsoleMessage
    )
}
