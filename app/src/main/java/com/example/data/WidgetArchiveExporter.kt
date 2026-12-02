package com.example.data

import com.example.model.WidgetRefreshInterval
import com.example.model.WidgetSizePreset
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

data class WidgetArchiveManifest(
    val formatVersion: Int = 1,
    val title: String,
    val description: String = "",
    val sizePreset: String = WidgetSizePreset.TWO_BY_TWO.rawValue,
    val useMaterialTokens: Boolean = true,
    val refreshIntervalMinutes: Int = 0,
    val refreshIntervalSeconds: Int = 0,
    val refreshIntervalMillis: Long = 0L,
    val createdAtMillis: Long,
    val createdAtIso: String,
    val files: List<String> = listOf("index.html", "style.css", "script.js")
)

data class ImportedWidgetArchive(
    val title: String,
    val description: String,
    val htmlCode: String,
    val cssCode: String,
    val jsCode: String,
    val phpCode: String = "",
    val sizePreset: WidgetSizePreset,
    val useMaterialTokens: Boolean,
    val refreshInterval: WidgetRefreshInterval,
    val refreshIntervalSeconds: Int,
    val refreshIntervalMillis: Long,
    val createdAtMillis: Long
)

object WidgetArchiveExporter {

    private const val MAX_TOTAL_UNCOMPRESSED_BYTES = 512 * 1024

    private val moshi = Moshi.Builder()
        .addLast(KotlinJsonAdapterFactory())
        .build()

    private val manifestAdapter = moshi.adapter(WidgetArchiveManifest::class.java).indent("  ")

    fun buildManifestJson(
        title: String,
        description: String,
        sizePreset: WidgetSizePreset,
        useMaterialTokens: Boolean,
        createdAtMillis: Long,
        refreshInterval: WidgetRefreshInterval = WidgetRefreshInterval.OFF,
        refreshIntervalSeconds: Int = refreshInterval.seconds,
        refreshIntervalMillis: Long = refreshInterval.millis,
        includePhp: Boolean = false
    ): String {
        val safeTimestamp = if (createdAtMillis > 0L) createdAtMillis else System.currentTimeMillis()
        val safeRefreshMillis = WidgetRefreshInterval.resolveMillis(
            millis = refreshIntervalMillis,
            legacySeconds = refreshIntervalSeconds
        )
        val formatter = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }
        val fileList = if (includePhp) {
            listOf("index.html", "style.css", "script.js", "index.php")
        } else {
            listOf("index.html", "style.css", "script.js")
        }
        val manifest = WidgetArchiveManifest(
            title = title.ifBlank { "Без названия" },
            description = description,
            sizePreset = sizePreset.rawValue,
            useMaterialTokens = useMaterialTokens,
            refreshIntervalMinutes = (safeRefreshMillis / 60_000L).toInt(),
            refreshIntervalSeconds = (safeRefreshMillis / 1000L).toInt(),
            refreshIntervalMillis = safeRefreshMillis,
            createdAtMillis = safeTimestamp,
            createdAtIso = formatter.format(Date(safeTimestamp)),
            files = fileList
        )
        return manifestAdapter.toJson(manifest)
    }

    fun buildWcrBytes(
        title: String,
        description: String,
        htmlCode: String,
        cssCode: String,
        jsCode: String,
        sizePreset: WidgetSizePreset,
        useMaterialTokens: Boolean,
        createdAtMillis: Long,
        refreshInterval: WidgetRefreshInterval = WidgetRefreshInterval.OFF,
        refreshIntervalSeconds: Int = refreshInterval.seconds,
        refreshIntervalMillis: Long = refreshInterval.millis,
        phpCode: String = ""
    ): ByteArray {
        val baos = ByteArrayOutputStream()
        writeWcrZip(
            outputStream = baos,
            title = title,
            description = description,
            htmlCode = htmlCode,
            cssCode = cssCode,
            jsCode = jsCode,
            sizePreset = sizePreset,
            useMaterialTokens = useMaterialTokens,
            createdAtMillis = createdAtMillis,
            refreshInterval = refreshInterval,
            refreshIntervalSeconds = refreshIntervalSeconds,
            refreshIntervalMillis = refreshIntervalMillis,
            phpCode = phpCode
        )
        return baos.toByteArray()
    }

    fun writeWcrZip(
        outputStream: OutputStream,
        title: String,
        description: String,
        htmlCode: String,
        cssCode: String,
        jsCode: String,
        sizePreset: WidgetSizePreset,
        useMaterialTokens: Boolean,
        createdAtMillis: Long,
        refreshInterval: WidgetRefreshInterval = WidgetRefreshInterval.OFF,
        refreshIntervalSeconds: Int = refreshInterval.seconds,
        refreshIntervalMillis: Long = refreshInterval.millis,
        phpCode: String = ""
    ) {
        val hasPhp = phpCode.isNotBlank()
        val manifestJson = buildManifestJson(
            title = title,
            description = description,
            sizePreset = sizePreset,
            useMaterialTokens = useMaterialTokens,
            createdAtMillis = createdAtMillis,
            refreshInterval = refreshInterval,
            refreshIntervalSeconds = refreshIntervalSeconds,
            refreshIntervalMillis = refreshIntervalMillis,
            includePhp = hasPhp
        )
        ZipOutputStream(outputStream).use { zip ->
            writeUtf8Entry(zip, "manifest.json", manifestJson)
            writeUtf8Entry(zip, "index.html", htmlCode)
            writeUtf8Entry(zip, "style.css", cssCode)
            writeUtf8Entry(zip, "script.js", jsCode)
            if (hasPhp) {
                writeUtf8Entry(zip, "index.php", phpCode)
            }
        }
    }

    fun parseWcrBytes(
        bytes: ByteArray,
        fallbackTitle: String = "Импортированный виджет"
    ): Result<ImportedWidgetArchive> =
        readWcrZip(ByteArrayInputStream(bytes), fallbackTitle)

    fun readWcrZip(
        inputStream: InputStream,
        fallbackTitle: String = "Импортированный виджет"
    ): Result<ImportedWidgetArchive> = runCatching {
        val entries = linkedMapOf<String, String>()
        var totalBytesRead = 0
        var sawAnyZipEntry = false

        ZipInputStream(inputStream).use { zip ->
            val buffer = ByteArray(4096)
            var entry = zip.nextEntry
            while (entry != null) {
                sawAnyZipEntry = true
                val rawName = entry.name.replace('\\', '/')
                if (!entry.isDirectory && !rawName.startsWith("__MACOSX/")) {
                    val fileName = rawName.substringAfterLast('/')
                    if (fileName.isNotEmpty() && !fileName.startsWith("._")) {
                        val out = ByteArrayOutputStream()
                        while (true) {
                            val read = zip.read(buffer)
                            if (read <= 0) break
                            totalBytesRead += read
                            require(totalBytesRead <= MAX_TOTAL_UNCOMPRESSED_BYTES) {
                                "Архив .wcr слишком большой"
                            }
                            out.write(buffer, 0, read)
                        }
                        if (fileName in setOf("manifest.json", "index.html", "style.css", "script.js", "index.php")) {
                            entries[fileName] = out.toByteArray().toString(Charsets.UTF_8)
                        }
                    }
                }
                zip.closeEntry()
                entry = zip.nextEntry
            }
        }

        require(sawAnyZipEntry) { "Файл не является корректным архивом .wcr" }

        val manifestRaw = entries["manifest.json"]
        val hasWidgetCode = entries.containsKey("index.html") ||
            entries.containsKey("style.css") ||
            entries.containsKey("script.js") ||
            entries.containsKey("index.php")
        require(manifestRaw != null || entries.containsKey("index.html") || entries.containsKey("index.php")) {
            "В архиве .wcr отсутствуют manifest.json и файлы разметки"
        }
        require(hasWidgetCode) {
            "В архиве .wcr отсутствуют файлы виджета (index.html, index.php, style.css или script.js)"
        }

        val manifest = if (manifestRaw != null) {
            runCatching { manifestAdapter.fromJson(manifestRaw) }.getOrElse {
                throw IllegalArgumentException("Повреждён файл manifest.json")
            } ?: throw IllegalArgumentException("Пустой файл manifest.json")
        } else {
            null
        }

        val resolvedTitle = manifest?.title?.trim().orEmpty()
            .ifBlank { fallbackTitle.trim() }
            .ifBlank { "Импортированный виджет" }
            .take(WidgetRepository.MAX_TITLE_LEN)
        val resolvedDescription = manifest?.description?.trim().orEmpty()
            .take(WidgetRepository.MAX_DESC_LEN)

        val resolvedMillis = WidgetRefreshInterval.resolveMillis(
            millis = manifest?.refreshIntervalMillis,
            legacySeconds = manifest?.refreshIntervalSeconds,
            legacyMinutes = manifest?.refreshIntervalMinutes
        )

        ImportedWidgetArchive(
            title = resolvedTitle,
            description = resolvedDescription,
            htmlCode = (entries["index.html"] ?: "").take(WidgetRepository.MAX_CODE_LEN),
            cssCode = (entries["style.css"] ?: "").take(WidgetRepository.MAX_CODE_LEN),
            jsCode = (entries["script.js"] ?: "").take(WidgetRepository.MAX_CODE_LEN),
            phpCode = (entries["index.php"] ?: "").take(WidgetRepository.MAX_CODE_LEN),
            sizePreset = WidgetSizePreset.fromRaw(manifest?.sizePreset),
            useMaterialTokens = manifest?.useMaterialTokens ?: true,
            refreshInterval = WidgetRefreshInterval.fromMillis(resolvedMillis),
            refreshIntervalSeconds = (resolvedMillis / 1000L).toInt(),
            refreshIntervalMillis = resolvedMillis,
            createdAtMillis = manifest?.createdAtMillis?.takeIf { it > 0L } ?: System.currentTimeMillis()
        )
    }

    private fun writeUtf8Entry(zip: ZipOutputStream, name: String, content: String) {
        val entry = ZipEntry(name)
        zip.putNextEntry(entry)
        zip.write(content.toByteArray(Charsets.UTF_8))
        zip.closeEntry()
    }
}
