package com.example.ui.webview

import androidx.compose.material3.ColorScheme
import com.example.php.PhpWidgetEngine
import com.example.ui.theme.colorSchemeToCssTokens
import java.util.Locale

object HtmlWidgetDocumentBuilder {

    const val CONTENT_SECURITY_POLICY =
        "default-src 'none'; script-src 'unsafe-inline'; style-src 'unsafe-inline'; " +
            "img-src data: blob:; font-src data:; connect-src 'none'; object-src 'none'; " +
            "base-uri 'none'; form-action 'none';"

    private val HEX_COLOR_REGEX = Regex("^#([0-9a-fA-F]{6}|[0-9a-fA-F]{8})$")

    fun buildPreviewDocument(
        htmlCode: String,
        cssCode: String,
        jsCode: String,
        useMaterialTokens: Boolean,
        colorScheme: ColorScheme,
        phpCode: String = "",
        widgetTitle: String = "",
        widgetSize: String = "",
        textScale: Float = 1.0f,
        backgroundAlpha: Float = 1.0f,
        backgroundColorHex: String = "",
        shadowElevationDp: Float = 0.0f,
        phpAutoescape: Boolean = true,
        widgetState: Map<String, String> = emptyMap(),
        onPhpStateUpdated: ((Map<String, String>) -> Unit)? = null,
        enableBridge: Boolean = true,
        enableMutationObserver: Boolean = true,
        paletteName: String = "dynamic",
        isDarkTheme: Boolean = false
    ): String {
        val safeTextScale = textScale.coerceIn(0.6f, 2.5f)
        val safeBgAlpha = backgroundAlpha.coerceIn(0.0f, 1.0f)
        val safeShadowDp = shadowElevationDp.coerceIn(0.0f, 24.0f)

        val tokensCss = if (useMaterialTokens) {
            val vars = colorSchemeToCssTokens(colorScheme, safeTextScale).entries
                .joinToString("\n  ") { (k, v) -> "$k: $v;" }
            ":root {\n  $vars\n}\n"
        } else {
            ""
        }

        val phpResult = PhpWidgetEngine.execute(
            phpCode = phpCode,
            htmlCode = htmlCode,
            widgetTitle = widgetTitle,
            widgetSize = widgetSize,
            initialState = widgetState,
            autoescape = phpAutoescape
        )
        if (phpResult.error == null && phpResult.updatedState != widgetState) {
            onPhpStateUpdated?.invoke(phpResult.updatedState)
        }

        val bodyHtml = if (phpResult.error != null && phpResult.renderedHtml.isBlank()) {
            "<div style=\"padding:12px;border-radius:16px;background:rgba(179,38,30,0.14);color:#b3261e;font-size:12px;font-family:monospace;\">${escapeHtmlText(phpResult.error)}</div>"
        } else {
            phpResult.renderedHtml
        }

        val phpConsoleCalls = buildString {
            for (logLine in phpResult.logs) {
                append("console.log(").append(quoteJsString("[PHP] $logLine")).append(");\n")
            }
            if (phpResult.error != null) {
                append("console.error(").append(quoteJsString(phpResult.error)).append(");\n")
            }
        }

        val widgetSurfaceCss = buildWidgetSurfaceCss(
            backgroundColorHex = backgroundColorHex,
            backgroundAlpha = safeBgAlpha,
            shadowElevationDp = safeShadowDp
        )

        val effectiveState = phpResult.updatedState.ifEmpty { widgetState }
        val stateJson = buildStateJson(effectiveState)
        val themeFallbackJson = WidgetCraftBridge.buildThemeJson(
            colorScheme = colorScheme,
            paletteName = paletteName,
            isDark = isDarkTheme,
            textScale = safeTextScale
        )
        val deviceFallbackJson = WidgetCraftBridge.buildDeviceJson(
            fontScale = safeTextScale,
            widgetSize = widgetSize,
            isDark = isDarkTheme
        )

        val bridgeBootstrapJs = if (enableBridge) {
            buildBridgeBootstrapScript(
                stateJson = stateJson,
                themeFallbackJson = themeFallbackJson,
                deviceFallbackJson = deviceFallbackJson,
                enableMutationObserver = enableMutationObserver
            )
        } else {
            ""
        }

        val safeCss = cssCode.replace("</style>", "<\\/style>", ignoreCase = true)
        val safeJs = jsCode.replace("</script>", "<\\/script>", ignoreCase = true)

        return """
<!DOCTYPE html>
<html lang="ru">
<head>
<meta charset="utf-8" />
<meta http-equiv="Content-Security-Policy" content="$CONTENT_SECURITY_POLICY" />
<meta name="viewport" content="width=device-width, initial-scale=1.0, maximum-scale=1.0, user-scalable=no" />
<style>
$tokensCss*, *::before, *::after {
  box-sizing: border-box;
  -webkit-tap-highlight-color: transparent;
}
html, body {
  margin: 0;
  padding: 0;
  width: 100%;
  height: 100%;
  background: transparent;
  overflow: hidden;
  user-select: none;
  font-family: system-ui, -apple-system, sans-serif;
}
$widgetSurfaceCss
svg {
  display: block;
}
$safeCss
</style>
</head>
<body>
$bodyHtml
<script>
(function() {
  window.addEventListener('error', function(event) {
    console.error('JS Error: ' + (event.message || 'Unknown error') + (event.lineno ? ' (line ' + event.lineno + ')' : ''));
  });
  window.addEventListener('unhandledrejection', function(event) {
    console.error('Promise Error: ' + (event.reason && event.reason.message ? event.reason.message : String(event.reason)));
  });
  $bridgeBootstrapJs
  $phpConsoleCalls
  try {
$safeJs
  } catch (err) {
    console.error((err && err.name ? err.name : 'Error') + ': ' + (err && err.message ? err.message : String(err)));
  }
})();
</script>
</body>
</html>
        """.trimIndent()
    }

    private fun buildWidgetSurfaceCss(
        backgroundColorHex: String,
        backgroundAlpha: Float,
        shadowElevationDp: Float
    ): String {
        val cleanHex = backgroundColorHex.trim()
        val hasCustomColor = HEX_COLOR_REGEX.matches(cleanHex)
        val hasCustomAlpha = backgroundAlpha < 0.995f
        val hasShadow = shadowElevationDp > 0.1f
        if (!hasCustomColor && !hasCustomAlpha && !hasShadow) return ""

        val bgRule = if (hasCustomColor) {
            val rgba = hexToRgbaCss(cleanHex, backgroundAlpha)
            "background-color: $rgba;"
        } else {
            ""
        }
        val alphaRule = if (!hasCustomColor && hasCustomAlpha) {
            String.format(Locale.US, "opacity: %.2f;", backgroundAlpha)
        } else {
            ""
        }
        val shadowRule = if (hasShadow) {
            val offsetY = String.format(Locale.US, "%.1fpx", shadowElevationDp * 0.55f)
            val blur = String.format(Locale.US, "%.1fpx", shadowElevationDp * 1.75f)
            val shadowAlpha = String.format(Locale.US, "%.2f", (0.10f + shadowElevationDp * 0.012f).coerceAtMost(0.42f))
            "box-shadow: 0 $offsetY $blur rgba(0, 0, 0, $shadowAlpha);"
        } else {
            ""
        }
        return buildString {
            append("body {\n")
            if (bgRule.isNotEmpty()) append("  ").append(bgRule).append('\n')
            if (alphaRule.isNotEmpty()) append("  ").append(alphaRule).append('\n')
            if (shadowRule.isNotEmpty()) append("  ").append(shadowRule).append('\n')
            append("}\n")
        }
    }

    private fun hexToRgbaCss(hex: String, extraAlpha: Float): String {
        val raw = hex.removePrefix("#")
        val (a, r, g, b) = if (raw.length == 8) {
            listOf(
                raw.substring(0, 2).toInt(16) / 255f,
                raw.substring(2, 4).toInt(16),
                raw.substring(4, 6).toInt(16),
                raw.substring(6, 8).toInt(16)
            )
        } else {
            listOf(
                1f,
                raw.substring(0, 2).toInt(16),
                raw.substring(2, 4).toInt(16),
                raw.substring(4, 6).toInt(16)
            )
        }
        val finalAlpha = ((a as Float) * extraAlpha).coerceIn(0f, 1f)
        return String.format(Locale.US, "rgba(%d, %d, %d, %.2f)", r, g, b, finalAlpha)
    }

    private fun buildBridgeBootstrapScript(
        stateJson: String,
        themeFallbackJson: String,
        deviceFallbackJson: String,
        enableMutationObserver: Boolean
    ): String {
        val nativeName = WidgetCraftBridge.NATIVE_INTERFACE_NAME
        val mutationKey = WidgetCraftBridge.INTERNAL_MUTATION_KEY
        val observerSnippet = if (enableMutationObserver) {
            """
            (function() {
              if (typeof MutationObserver !== 'function') return;
              var bootReady = false;
              var timer = null;
              setTimeout(function() { bootReady = true; }, 450);
              var observer = new MutationObserver(function() {
                if (!bootReady) return;
                if (timer) clearTimeout(timer);
                timer = setTimeout(function() {
                  try {
                    if (window.$nativeName && typeof window.$nativeName.postMessage === 'function') {
                      window.$nativeName.postMessage('$mutationKey', String(Date.now()));
                    }
                  } catch (e) {}
                }, 260);
              });
              if (document.body) {
                observer.observe(document.body, { childList: true, subtree: true, characterData: true, attributes: true });
              }
            })();
            """.trimIndent()
        } else {
            ""
        }

        return """
        var __wcThemeFallback = $themeFallbackJson;
        var __wcDeviceFallback = $deviceFallbackJson;
        window.__WIDGET_STATE__ = $stateJson;
        try {
          if (window.localStorage) {
            Object.keys(window.__WIDGET_STATE__).forEach(function(k) {
              window.localStorage.setItem('wc_state_' + k, String(window.__WIDGET_STATE__[k]));
            });
          }
        } catch (e) {}
        if (!window.WidgetCraft) {
          window.WidgetCraft = Object.freeze({
            refresh: function() {
              try { if (window.$nativeName && typeof window.$nativeName.refresh === 'function') window.$nativeName.refresh(); } catch (e) {}
            },
            openApp: function(screen) {
              try { if (window.$nativeName && typeof window.$nativeName.openApp === 'function') window.$nativeName.openApp(screen == null ? 'widgets' : String(screen)); } catch (e) {}
            },
            getTheme: function() {
              try {
                if (window.$nativeName && typeof window.$nativeName.getTheme === 'function') {
                  return JSON.parse(window.$nativeName.getTheme());
                }
              } catch (e) {}
              return Object.assign({}, __wcThemeFallback);
            },
            getDevice: function() {
              try {
                if (window.$nativeName && typeof window.$nativeName.getDevice === 'function') {
                  return JSON.parse(window.$nativeName.getDevice());
                }
              } catch (e) {}
              return Object.assign({}, __wcDeviceFallback);
            },
            postMessage: function(key, value) {
              var k = key == null ? '' : String(key);
              var v = value == null ? '' : (typeof value === 'string' ? value : JSON.stringify(value));
              try {
                if (k && k !== '$mutationKey') {
                  window.__WIDGET_STATE__[k] = v;
                  if (window.localStorage) window.localStorage.setItem('wc_state_' + k, v);
                }
              } catch (e) {}
              try {
                if (window.$nativeName && typeof window.$nativeName.postMessage === 'function') {
                  window.$nativeName.postMessage(k, v);
                }
              } catch (e) {}
            }
          });
        }
        window.__wcDispatchGesture = function(nx, ny, gestureType, fallbackW, fallbackH) {
          var w = window.innerWidth || document.documentElement.clientWidth || fallbackW || 320;
          var h = window.innerHeight || document.documentElement.clientHeight || fallbackH || 320;
          var px = nx * w;
          var py = ny * h;
          var el = document.elementFromPoint(px, py);
          var selector = 'button, a, input, select, textarea, label, [role="button"], [onclick], [data-wc-action], [data-wc-tap], .btn, .k, .key, .chip, .card';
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
              if (d < bestDist && d <= Math.min(w, h) * 0.10) {
                bestDist = d;
                best = all[i];
              }
            }
            target = best || el;
          }
          var detail = { type: gestureType || 'tap', x: px, y: py, normX: nx, normY: ny, target: target };
          var evtTarget = target || document.body || window;
          var gesturePrevented = false;
          try {
            gesturePrevented = !evtTarget.dispatchEvent(new CustomEvent('widgetcraft:gesture', { detail: detail, bubbles: true, cancelable: true }));
          } catch (e) {}
          try {
            if (typeof window.onWidgetGesture === 'function') {
              if (window.onWidgetGesture(gestureType || 'tap', detail) === true) {
                gesturePrevented = true;
              }
            }
          } catch (e) {}
          if (gestureType === 'double_tap') {
            var dblPrevented = false;
            var hasExplicitDblHandler = !!(target && typeof target.ondblclick === 'function');
            if (target) {
              dblPrevented = !target.dispatchEvent(new MouseEvent('dblclick', { bubbles: true, cancelable: true, clientX: px, clientY: py }));
            }
            if (gesturePrevented || dblPrevented || hasExplicitDblHandler) {
              return !!target;
            }
          }
          if (gestureType === 'long_press') {
            if (target) {
              target.dispatchEvent(new MouseEvent('contextmenu', { bubbles: true, cancelable: true, clientX: px, clientY: py }));
              target.dispatchEvent(new CustomEvent('longpress', { detail: detail, bubbles: true }));
            }
            return !!target;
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
        };
        window.__wcExtractTouchTargets = function(fallbackW, fallbackH) {
          try {
            var w = window.innerWidth || document.documentElement.clientWidth || fallbackW || 320;
            var h = window.innerHeight || document.documentElement.clientHeight || fallbackH || 320;
            if (w <= 0 || h <= 0) return '[]';
            var primarySel = 'button, a[href], input, select, textarea, label, [role="button"], [onclick], [data-wc-action], [data-wc-tap], .btn, .k, .key, .chip';
            var candidates = Array.from(document.querySelectorAll(primarySel));
            if (candidates.length === 0) {
              candidates = Array.from(document.querySelectorAll('.card'));
            }
            var visible = [];
            for (var i = 0; i < candidates.length; i++) {
              var el = candidates[i];
              if (!el || el.disabled) continue;
              var cs = window.getComputedStyle(el);
              if (!cs || cs.display === 'none' || cs.visibility === 'hidden' || cs.pointerEvents === 'none' || parseFloat(cs.opacity) <= 0.02) continue;
              var r = el.getBoundingClientRect();
              if (!r || r.width < 4 || r.height < 4) continue;
              if (r.right <= 0 || r.bottom <= 0 || r.left >= w || r.top >= h) continue;
              visible.push({ el: el, r: r });
            }
            var leafTargets = visible.filter(function(item, idx) {
              for (var j = 0; j < visible.length; j++) {
                if (idx === j) continue;
                var other = visible[j];
                if (item.el.contains(other.el) && other.el !== item.el) {
                  return false;
                }
              }
              return true;
            });
            leafTargets.sort(function(a, b) {
              var dy = a.r.top - b.r.top;
              return Math.abs(dy) > 6 ? dy : (a.r.left - b.r.left);
            });
            var out = [];
            for (var k = 0; k < leafTargets.length && out.length < 32; k++) {
              var r = leafTargets[k].r;
              var el = leafTargets[k].el;
              var l = Math.max(0, Math.min(1, r.left / w));
              var t = Math.max(0, Math.min(1, r.top / h));
              var rn = Math.max(0, Math.min(1, r.right / w));
              var bn = Math.max(0, Math.min(1, r.bottom / h));
              if (rn - l <= 0.005 || bn - t <= 0.005) continue;
              var rawLabel = (el.getAttribute('aria-label') || el.getAttribute('title') || el.innerText || el.value || '').replace(/\s+/g, ' ').trim();
              out.push({
                l: Number(l.toFixed(4)),
                t: Number(t.toFixed(4)),
                r: Number(rn.toFixed(4)),
                b: Number(bn.toFixed(4)),
                cx: Number(((l + rn) * 0.5).toFixed(4)),
                cy: Number(((t + bn) * 0.5).toFixed(4)),
                label: rawLabel.slice(0, 64)
              });
            }
            return JSON.stringify(out);
          } catch (e) {
            return '[]';
          }
        };
        $observerSnippet
        """.trimIndent()
    }

    private fun buildStateJson(state: Map<String, String>): String {
        if (state.isEmpty()) return "{}"
        return state.entries.joinToString(prefix = "{", postfix = "}", separator = ",") { (k, v) ->
            "${quoteJsString(k)}:${quoteJsString(v)}"
        }
    }

    private fun escapeHtmlText(text: String): String =
        text.replace("&", "&amp;")
            .replace("<", "&lt;")
            .replace(">", "&gt;")

    private fun quoteJsString(text: String): String = buildString(text.length + 4) {
        append('"')
        for (ch in text) {
            when (ch) {
                '"' -> append("\\\"")
                '\\' -> append("\\\\")
                '\n' -> append("\\n")
                '\r' -> append("\\r")
                '\t' -> append("\\t")
                '<' -> append("\\u003C")
                '>' -> append("\\u003E")
                else -> if (ch.code < 0x20) {
                    append("\\u").append(ch.code.toString(16).padStart(4, '0'))
                } else {
                    append(ch)
                }
            }
        }
        append('"')
    }
}
