package com.example.ui.webview

import androidx.compose.material3.ColorScheme
import com.example.ui.theme.colorSchemeToCssTokens

object HtmlWidgetDocumentBuilder {

    fun buildPreviewDocument(
        htmlCode: String,
        cssCode: String,
        jsCode: String,
        useMaterialTokens: Boolean,
        colorScheme: ColorScheme
    ): String {
        val tokensCss = if (useMaterialTokens) {
            val vars = colorSchemeToCssTokens(colorScheme).entries
                .joinToString("\n  ") { (k, v) -> "$k: $v;" }
            ":root {\n  $vars\n}\n"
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
$htmlCode
<script>
(function() {
  window.addEventListener('error', function(event) {
    console.error('JS Error: ' + (event.message || 'Unknown error') + (event.lineno ? ' (line ' + event.lineno + ')' : ''));
  });
  window.addEventListener('unhandledrejection', function(event) {
    console.error('Promise Error: ' + (event.reason && event.reason.message ? event.reason.message : String(event.reason)));
  });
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
}
