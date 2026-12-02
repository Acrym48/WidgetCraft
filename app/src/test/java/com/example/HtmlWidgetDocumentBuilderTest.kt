package com.example

import com.example.data.WidgetArchiveExporter
import com.example.data.WidgetArchiveManifest
import com.example.model.WidgetSizePreset
import com.example.model.WidgetTemplates
import com.example.ui.theme.SageLightColorScheme
import com.example.ui.webview.HtmlWidgetDocumentBuilder
import com.example.widget.HeadlessWidgetRuntimePool
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.zip.ZipInputStream
import kotlin.math.abs

class HtmlWidgetDocumentBuilderTest {

    @Test
    fun `preview document injects Material You CSS tokens when enabled`() {
        val doc = HtmlWidgetDocumentBuilder.buildPreviewDocument(
            htmlCode = "<div class='card'>Hi</div>",
            cssCode = ".card { color: var(--md-primary); }",
            jsCode = "console.log('ok');",
            useMaterialTokens = true,
            colorScheme = SageLightColorScheme
        )

        assertTrue(doc.contains("--md-primary: #006A60;"))
        assertTrue(doc.contains("--md-primary-container: #9EF2E4;"))
        assertTrue(doc.contains("<div class='card'>Hi</div>"))
        assertTrue(doc.contains("console.log('ok');"))
    }

    @Test
    fun `preview document omits tokens when disabled and escapes closing script tags`() {
        val doc = HtmlWidgetDocumentBuilder.buildPreviewDocument(
            htmlCode = "<p>Test</p>",
            cssCode = "p { color: red; }</style>",
            jsCode = "const s = '</script>';",
            useMaterialTokens = false,
            colorScheme = SageLightColorScheme
        )

        assertFalse(doc.contains("--md-primary:"))
        assertTrue(doc.contains("<\\/style>"))
        assertTrue(doc.contains("<\\/script>"))
    }

    @Test
    fun `preview document executes phpCode and inline php before rendering html`() {
        val doc = HtmlWidgetDocumentBuilder.buildPreviewDocument(
            htmlCode = "<section><?= \$greeting ?></section>",
            cssCode = "section { color: var(--md-primary); }",
            jsCode = "",
            phpCode = "\$greeting = 'PHP Работает'; error_log('php-ok');",
            useMaterialTokens = true,
            colorScheme = SageLightColorScheme,
            widgetTitle = "PHP Тест",
            widgetSize = "2x2"
        )

        assertTrue(doc.contains("<section>PHP Работает</section>"))
        assertTrue(doc.contains("php-ok"))
    }

    @Test
    fun `size presets and templates resolve safely`() {
        assertEquals(WidgetSizePreset.FOUR_BY_TWO, WidgetSizePreset.fromRaw("4x2"))
        assertEquals(WidgetSizePreset.TWO_BY_TWO, WidgetSizePreset.fromRaw("unknown"))
        assertTrue(WidgetTemplates.all.size >= 8)
        val coveredPresets = WidgetTemplates.all.map { it.sizePreset }.toSet()
        assertTrue(WidgetSizePreset.ONE_BY_ONE in coveredPresets)
        assertTrue(WidgetSizePreset.TWO_BY_TWO in coveredPresets)
        assertTrue(WidgetSizePreset.FOUR_BY_TWO in coveredPresets)
        assertTrue(WidgetSizePreset.FOUR_BY_FOUR in coveredPresets)
    }

    @Test
    fun `2x2 widget pixel size preserves cell aspect ratio and binder limit`() {
        val (w, h) = HeadlessWidgetRuntimePool.resolvePixelSize(
            sizePreset = WidgetSizePreset.TWO_BY_TWO,
            cellWidthDp = 160,
            cellHeightDp = 175,
            density = 3.0f
        )
        val expectedRatio = 160f / 175f
        val actualRatio = w.toFloat() / h.toFloat()
        assertTrue(abs(expectedRatio - actualRatio) < 0.02f)
        assertTrue(w * h * 4 <= 905_000)

        val (sqW, sqH) = HeadlessWidgetRuntimePool.resolvePixelSize(
            sizePreset = WidgetSizePreset.TWO_BY_TWO,
            cellWidthDp = 160,
            cellHeightDp = 160,
            density = 3.5f
        )
        assertEquals(sqW, sqH)
        assertTrue(sqW * sqH * 4 <= 905_000)
    }

    @Test
    fun `wcr zip export contains manifest with title and timestamp plus widget files`() {
        val baos = ByteArrayOutputStream()
        val createdAt = 1_764_576_000_000L
        WidgetArchiveExporter.writeWcrZip(
            outputStream = baos,
            title = "Часы Material",
            description = "Минималистичные часы",
            htmlCode = "<div class='clock'>12:00</div>",
            cssCode = ".clock { font-size: 24px; }",
            jsCode = "console.log('tick');",
            sizePreset = WidgetSizePreset.TWO_BY_TWO,
            useMaterialTokens = true,
            createdAtMillis = createdAt
        )

        val entries = mutableMapOf<String, String>()
        ZipInputStream(ByteArrayInputStream(baos.toByteArray())).use { zip ->
            var entry = zip.nextEntry
            while (entry != null) {
                entries[entry.name] = zip.readBytes().toString(Charsets.UTF_8)
                zip.closeEntry()
                entry = zip.nextEntry
            }
        }

        assertEquals(setOf("manifest.json", "index.html", "style.css", "script.js"), entries.keys)
        assertEquals("<div class='clock'>12:00</div>", entries["index.html"])
        assertEquals(".clock { font-size: 24px; }", entries["style.css"])
        assertEquals("console.log('tick');", entries["script.js"])

        val moshi = Moshi.Builder().addLast(KotlinJsonAdapterFactory()).build()
        val manifest = moshi.adapter(WidgetArchiveManifest::class.java).fromJson(entries["manifest.json"]!!)
        assertNotNull(manifest)
        assertEquals("Часы Material", manifest!!.title)
        assertEquals("Минималистичные часы", manifest.description)
        assertEquals(createdAt, manifest.createdAtMillis)
        assertTrue(manifest.createdAtIso.endsWith("Z"))
        assertEquals(WidgetSizePreset.TWO_BY_TWO.rawValue, manifest.sizePreset)
    }
}
