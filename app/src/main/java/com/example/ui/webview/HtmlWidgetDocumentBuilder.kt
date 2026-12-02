package com.example.ui.webview

import androidx.compose.material3.ColorScheme
import com.example.php.PhpWidgetEngine
import com.example.ui.theme.colorSchemeToCssTokens

object HtmlWidgetDocumentBuilder {

    fun buildPreviewDocument(
        htmlCode: String,
        cssCode: String,
        jsCode: String,
        useMaterialTokens: Boolean,
        colorScheme: ColorScheme,
        phpCode: String = "",
        widgetTitle: String = "",
        widgetSize: String = ""
    ): String {
        val tokensCss = if (useMaterialTokens) {
            val vars = colorSchemeToCssTokens(colorScheme).entries
                .joinToString("\n  ") { (k, v) -> "$k: $v;" }
            ":root {\n  $vars\n}\n"
        } else {
            ""
        }

        val phpResult = PhpWidgetEngine.execute(
            phpCode = phpCode,
            htmlCode = htmlCode,
            widgetTitle = widgetTitle,
            widgetSize = widgetSize
        )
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

        val safeCss = cssCode.replace("</style>", "<\\/style>", ignoreCase = true)
        val safeJs = jsCode.replace("</script>", "<\\/script>", ignoreCase = true)

        return """
<!DOCTYPE html>
<html lang="ru">
<head>
<meta charset="utf-8" />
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
