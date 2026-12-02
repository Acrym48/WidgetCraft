package com.example

import com.example.data.WidgetArchiveExporter
import com.example.data.WidgetArchiveManifest
import com.example.model.WidgetRefreshInterval
import com.example.model.WidgetSizePreset
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.util.zip.ZipInputStream

class WidgetArchiveExporterTest {

    private val moshi = Moshi.Builder()
        .addLast(KotlinJsonAdapterFactory())
        .build()

    @Test
    fun `writeWcrZip packages widget source files and manifest with title and creation time`() {
        val createdAt = 1_735_689_600_000L // 2025-01-01T00:00:00Z
        val bytes = WidgetArchiveExporter.buildWcrBytes(
            title = "Часы Material",
            description = "Минималистичные часы",
            htmlCode = "<div class=\"clock\">12:00</div>",
            cssCode = ".clock { color: var(--md-primary); }",
            jsCode = "console.log('tick');",
            sizePreset = WidgetSizePreset.TWO_BY_TWO,
            useMaterialTokens = true,
            createdAtMillis = createdAt,
            refreshInterval = WidgetRefreshInterval.EVERY_MINUTE
        )

        val entries = linkedMapOf<String, String>()
        ZipInputStream(ByteArrayInputStream(bytes)).use { zis ->
            var entry = zis.nextEntry
            while (entry != null) {
                entries[entry.name] = zis.readBytes().toString(Charsets.UTF_8)
                zis.closeEntry()
                entry = zis.nextEntry
            }
        }

        assertEquals(
            setOf("manifest.json", "index.html", "style.css", "script.js"),
            entries.keys
        )
        assertEquals("<div class=\"clock\">12:00</div>", entries["index.html"])
        assertEquals(".clock { color: var(--md-primary); }", entries["style.css"])
        assertEquals("console.log('tick');", entries["script.js"])

        val manifestJson = entries["manifest.json"]
        assertNotNull(manifestJson)
        val manifest = moshi.adapter(WidgetArchiveManifest::class.java).fromJson(manifestJson!!)
        assertNotNull(manifest)
        assertEquals(1, manifest!!.formatVersion)
        assertEquals("Часы Material", manifest.title)
        assertEquals("Минималистичные часы", manifest.description)
        assertEquals("2x2", manifest.sizePreset)
        assertTrue(manifest.useMaterialTokens)
        assertEquals(1, manifest.refreshIntervalMinutes)
        assertEquals(60, manifest.refreshIntervalSeconds)
        assertEquals(createdAt, manifest.createdAtMillis)
        assertEquals("2025-01-01T00:00:00Z", manifest.createdAtIso)
        assertEquals(listOf("index.html", "style.css", "script.js"), manifest.files)
    }

    @Test
    fun `buildManifestJson uses fallback title and current timestamp when blank or zero`() {
        val before = System.currentTimeMillis()
        val json = WidgetArchiveExporter.buildManifestJson(
            title = "   ",
            description = "",
            sizePreset = WidgetSizePreset.FOUR_BY_TWO,
            useMaterialTokens = false,
            createdAtMillis = 0L
        )
        val after = System.currentTimeMillis()

        val manifest = moshi.adapter(WidgetArchiveManifest::class.java).fromJson(json)
        assertNotNull(manifest)
        assertEquals("Без названия", manifest!!.title)
        assertEquals("4x2", manifest.sizePreset)
        assertFalse(manifest.useMaterialTokens)
        assertTrue(manifest.createdAtMillis in before..after)
        assertTrue(manifest.createdAtIso.endsWith("Z"))
    }

    @Test
    fun `parseWcrBytes round-trips exported archive including createdAtMillis and code`() {
        val createdAt = 1_735_689_600_000L
        val bytes = WidgetArchiveExporter.buildWcrBytes(
            title = "Трекер воды",
            description = "2000 мл в день",
            htmlCode = "<div id='cups'>4</div>",
            cssCode = "#cups { font-weight: 700; }",
            jsCode = "console.log(4);",
            sizePreset = WidgetSizePreset.TWO_BY_TWO,
            useMaterialTokens = false,
            createdAtMillis = createdAt,
            refreshIntervalMillis = 1500L
        )

        val imported = WidgetArchiveExporter.parseWcrBytes(bytes).getOrThrow()
        assertEquals("Трекер воды", imported.title)
        assertEquals("2000 мл в день", imported.description)
        assertEquals("<div id='cups'>4</div>", imported.htmlCode)
        assertEquals("#cups { font-weight: 700; }", imported.cssCode)
        assertEquals("console.log(4);", imported.jsCode)
        assertEquals(WidgetSizePreset.TWO_BY_TWO, imported.sizePreset)
        assertFalse(imported.useMaterialTokens)
        assertEquals(1500L, imported.refreshIntervalMillis)
        assertEquals(1, imported.refreshIntervalSeconds)
        assertEquals(createdAt, imported.createdAtMillis)
    }

    @Test
    fun `parseWcrBytes fails cleanly on non-zip payload`() {
        val result = WidgetArchiveExporter.parseWcrBytes("not a zip".toByteArray())
        assertTrue(result.isFailure)
    }

    @Test
    fun `buildWcrBytes includes index_php when phpCode is provided and round-trips it`() {
        val bytes = WidgetArchiveExporter.buildWcrBytes(
            title = "PHP Информер",
            description = "Скрипт на PHP",
            htmlCode = "<div><?= \$msg ?></div>",
            cssCode = "div { padding: 8px; }",
            jsCode = "",
            phpCode = "\$msg = 'Привет из PHP';",
            sizePreset = WidgetSizePreset.FOUR_BY_TWO,
            useMaterialTokens = true,
            createdAtMillis = 1_735_689_600_000L
        )

        val entries = linkedMapOf<String, String>()
        ZipInputStream(ByteArrayInputStream(bytes)).use { zis ->
            var entry = zis.nextEntry
            while (entry != null) {
                entries[entry.name] = zis.readBytes().toString(Charsets.UTF_8)
                zis.closeEntry()
                entry = zis.nextEntry
            }
        }

        assertEquals(
            setOf("manifest.json", "index.html", "style.css", "script.js", "index.php"),
            entries.keys
        )
        assertEquals("\$msg = 'Привет из PHP';", entries["index.php"])

        val imported = WidgetArchiveExporter.parseWcrBytes(bytes).getOrThrow()
        assertEquals("\$msg = 'Привет из PHP';", imported.phpCode)
        assertEquals("PHP Информер", imported.title)
    }
}
