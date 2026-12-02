package com.example.data

import com.example.model.WidgetProject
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
    val title: String = "",
    val description: String = "",
    val sizePreset: String = WidgetSizePreset.TWO_BY_TWO.rawValue,
    val useMaterialTokens: Boolean = true,
    val refreshIntervalMinutes: Int = 0,
    val refreshIntervalSeconds: Int = 0,
    val refreshIntervalMillis: Long = 0L,
    val createdAtMillis: Long = 0L,
    val createdAtIso: String = "",
    val files: List<String> = listOf("index.html", "style.css", "script.js"),
    val paletteOverride: String = "",
    val backgroundAlpha: Float = 1.0f,
    val backgroundColorHex: String = "",
    val shadowElevationDp: Float = 0.0f,
    val phpAutoescape: Boolean = true
)

data class WidgetCollectionEntryManifest(
    val folder: String,
    val title: String,
    val description: String = "",
    val sizePreset: String = WidgetSizePreset.TWO_BY_TWO.rawValue,
    val useMaterialTokens: Boolean = true,
    val refreshIntervalMillis: Long = 0L,
    val createdAtMillis: Long = 0L,
    val files: List<String> = listOf("index.html", "style.css", "script.js"),
    val paletteOverride: String = "",
    val backgroundAlpha: Float = 1.0f,
    val backgroundColorHex: String = "",
    val shadowElevationDp: Float = 0.0f,
    val phpAutoescape: Boolean = true
)

data class WidgetCollectionManifest(
    val formatVersion: Int = 2,
    val kind: String = "",
    val exportedAtMillis: Long = 0L,
    val exportedAtIso: String = "",
    val widgetCount: Int = 0,
    val widgets: List<WidgetCollectionEntryManifest> = emptyList()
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
    val createdAtMillis: Long,
    val paletteOverride: String = "",
    val backgroundAlpha: Float = 1.0f,
    val backgroundColorHex: String = "",
    val shadowElevationDp: Float = 0.0f,
    val phpAutoescape: Boolean = true,
    val formatVersion: Int = 1,
    val warningMessage: String? = null
)

data class ImportedCollectionResult(
    val formatVersion: Int,
    val widgets: List<ImportedWidgetArchive>,
    val warningMessage: String? = null
)

object WidgetArchiveExporter {

    const val SINGLE_FORMAT_VERSION = 1
    const val COLLECTION_FORMAT_VERSION = 2

    private const val MAX_TOTAL_UNCOMPRESSED_BYTES = 4 * 1024 * 1024
    private val ALLOWED_WIDGET_FILES = setOf("index.html", "style.css", "script.js", "index.php")

    private val moshi = Moshi.Builder()
        .addLast(KotlinJsonAdapterFactory())
        .build()

    private val manifestAdapter = moshi.adapter(WidgetArchiveManifest::class.java).indent("  ")
    private val collectionManifestAdapter = moshi.adapter(WidgetCollectionManifest::class.java).indent("  ")

    fun buildManifestJson(
        title: String,
        description: String,
        sizePreset: WidgetSizePreset,
        useMaterialTokens: Boolean,
        createdAtMillis: Long,
        refreshInterval: WidgetRefreshInterval = WidgetRefreshInterval.OFF,
        refreshIntervalSeconds: Int = refreshInterval.seconds,
        refreshIntervalMillis: Long = refreshInterval.millis,
        includePhp: Boolean = false,
        paletteOverride: String = "",
        backgroundAlpha: Float = 1.0f,
        backgroundColorHex: String = "",
        shadowElevationDp: Float = 0.0f,
        phpAutoescape: Boolean = true
    ): String {
        val safeTimestamp = if (createdAtMillis > 0L) createdAtMillis else System.currentTimeMillis()
        val safeRefreshMillis = WidgetRefreshInterval.resolveMillis(
            millis = refreshIntervalMillis,
            legacySeconds = refreshIntervalSeconds
        )
        val fileList = if (includePhp) {
            listOf("index.html", "style.css", "script.js", "index.php")
        } else {
            listOf("index.html", "style.css", "script.js")
        }
        val manifest = WidgetArchiveManifest(
            formatVersion = SINGLE_FORMAT_VERSION,
            title = title.ifBlank { "Без названия" },
            description = description,
            sizePreset = sizePreset.rawValue,
            useMaterialTokens = useMaterialTokens,
            refreshIntervalMinutes = (safeRefreshMillis / 60_000L).toInt(),
            refreshIntervalSeconds = (safeRefreshMillis / 1000L).toInt(),
            refreshIntervalMillis = safeRefreshMillis,
            createdAtMillis = safeTimestamp,
            createdAtIso = formatIsoUtc(safeTimestamp),
            files = fileList,
            paletteOverride = paletteOverride,
            backgroundAlpha = backgroundAlpha.coerceIn(0f, 1f),
            backgroundColorHex = backgroundColorHex,
            shadowElevationDp = shadowElevationDp.coerceIn(0f, 24f),
            phpAutoescape = phpAutoescape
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
        phpCode: String = "",
        paletteOverride: String = "",
        backgroundAlpha: Float = 1.0f,
        backgroundColorHex: String = "",
        shadowElevationDp: Float = 0.0f,
        phpAutoescape: Boolean = true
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
            phpCode = phpCode,
            paletteOverride = paletteOverride,
            backgroundAlpha = backgroundAlpha,
            backgroundColorHex = backgroundColorHex,
            shadowElevationDp = shadowElevationDp,
            phpAutoescape = phpAutoescape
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
        phpCode: String = "",
        paletteOverride: String = "",
        backgroundAlpha: Float = 1.0f,
        backgroundColorHex: String = "",
        shadowElevationDp: Float = 0.0f,
        phpAutoescape: Boolean = true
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
            includePhp = hasPhp,
            paletteOverride = paletteOverride,
            backgroundAlpha = backgroundAlpha,
            backgroundColorHex = backgroundColorHex,
            shadowElevationDp = shadowElevationDp,
            phpAutoescape = phpAutoescape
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

    fun buildCollectionWcrBytes(
        widgets: List<WidgetProject>,
        exportedAtMillis: Long = System.currentTimeMillis()
    ): ByteArray {
        val baos = ByteArrayOutputStream()
        writeCollectionWcrZip(baos, widgets, exportedAtMillis)
        return baos.toByteArray()
    }

    fun writeCollectionWcrZip(
        outputStream: OutputStream,
        widgets: List<WidgetProject>,
        exportedAtMillis: Long = System.currentTimeMillis()
    ) {
        require(widgets.isNotEmpty()) { "Коллекция пуста — нечего экспортировать" }
        val safeTimestamp = if (exportedAtMillis > 0L) exportedAtMillis else System.currentTimeMillis()
        val entriesManifest = mutableListOf<WidgetCollectionEntryManifest>()
        val fileWrites = mutableListOf<Pair<String, String>>()

        widgets.forEachIndexed { index, widget ->
            val slug = slugify(widget.title.ifBlank { "widget_${index + 1}" })
            val folder = "widgets/${(index + 1).toString().padStart(2, '0')}_$slug"
            val hasPhp = widget.phpCode.isNotBlank()
            val files = buildList {
                add("index.html")
                add("style.css")
                add("script.js")
                if (hasPhp) add("index.php")
            }
            entriesManifest += WidgetCollectionEntryManifest(
                folder = folder,
                title = widget.title.ifBlank { "Виджет ${index + 1}" },
                description = widget.description,
                sizePreset = widget.sizePreset,
                useMaterialTokens = widget.useMaterialTokens,
                refreshIntervalMillis = widget.refreshIntervalMillis,
                createdAtMillis = widget.createdAtMillis,
                files = files,
                paletteOverride = widget.paletteOverride,
                backgroundAlpha = widget.backgroundAlpha.coerceIn(0f, 1f),
                backgroundColorHex = widget.backgroundColorHex,
                shadowElevationDp = widget.shadowElevationDp.coerceIn(0f, 24f),
                phpAutoescape = widget.phpAutoescape
            )
            fileWrites += "$folder/index.html" to widget.htmlCode
            fileWrites += "$folder/style.css" to widget.cssCode
            fileWrites += "$folder/script.js" to widget.jsCode
            if (hasPhp) {
                fileWrites += "$folder/index.php" to widget.phpCode
            }
        }

        val collectionManifest = WidgetCollectionManifest(
            formatVersion = COLLECTION_FORMAT_VERSION,
            kind = "collection",
            exportedAtMillis = safeTimestamp,
            exportedAtIso = formatIsoUtc(safeTimestamp),
            widgetCount = entriesManifest.size,
            widgets = entriesManifest
        )
        val manifestJson = collectionManifestAdapter.toJson(collectionManifest)

        ZipOutputStream(outputStream).use { zip ->
            writeUtf8Entry(zip, "manifest.json", manifestJson)
            for ((path, content) in fileWrites) {
                writeUtf8Entry(zip, path, content)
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
    ): Result<ImportedWidgetArchive> =
        readWcrArchiveOrCollection(inputStream, fallbackTitle).mapCatching { collection ->
            collection.widgets.firstOrNull()
                ?: throw IllegalArgumentException("В архиве .wcr отсутствуют виджеты")
        }

    fun parseWcrCollectionBytes(
        bytes: ByteArray,
        fallbackTitle: String = "Импортированный виджет"
    ): Result<ImportedCollectionResult> =
        readWcrArchiveOrCollection(ByteArrayInputStream(bytes), fallbackTitle)

    fun readWcrArchiveOrCollection(
        inputStream: InputStream,
        fallbackTitle: String = "Импортированный виджет"
    ): Result<ImportedCollectionResult> = runCatching {
        val allEntries = readZipEntriesSafely(inputStream)
        val manifestRaw = allEntries["manifest.json"]

        val collectionManifest = manifestRaw?.let {
            runCatching { collectionManifestAdapter.fromJson(it) }.getOrNull()
        }
        val isCollection = collectionManifest != null &&
            collectionManifest.widgets.isNotEmpty() &&
            collectionManifest.kind.equals("collection", ignoreCase = true)

        if (isCollection && collectionManifest != null) {
            val warning = validateFormatVersion(collectionManifest.formatVersion)
            val imported = mutableListOf<ImportedWidgetArchive>()
            collectionManifest.widgets.forEachIndexed { idx, entry ->
                val folderPrefix = entry.folder.trim().trimEnd('/')
                val html = allEntries["$folderPrefix/index.html"].orEmpty().take(WidgetRepository.MAX_CODE_LEN)
                val css = allEntries["$folderPrefix/style.css"].orEmpty().take(WidgetRepository.MAX_CODE_LEN)
                val js = allEntries["$folderPrefix/script.js"].orEmpty().take(WidgetRepository.MAX_CODE_LEN)
                val php = allEntries["$folderPrefix/index.php"].orEmpty().take(WidgetRepository.MAX_CODE_LEN)
                if (html.isNotEmpty() || css.isNotEmpty() || js.isNotEmpty() || php.isNotEmpty()) {
                    val safeMillis = WidgetRefreshInterval.resolveMillis(millis = entry.refreshIntervalMillis)
                    val title = entry.title.trim()
                        .ifBlank { "${fallbackTitle.ifBlank { "Виджет" }} ${idx + 1}" }
                        .take(WidgetRepository.MAX_TITLE_LEN)
                    imported += ImportedWidgetArchive(
                        title = title,
                        description = entry.description.trim().take(WidgetRepository.MAX_DESC_LEN),
                        htmlCode = html,
                        cssCode = css,
                        jsCode = js,
                        phpCode = php,
                        sizePreset = WidgetSizePreset.fromRaw(entry.sizePreset),
                        useMaterialTokens = entry.useMaterialTokens,
                        refreshInterval = WidgetRefreshInterval.fromMillis(safeMillis),
                        refreshIntervalSeconds = (safeMillis / 1000L).toInt(),
                        refreshIntervalMillis = safeMillis,
                        createdAtMillis = entry.createdAtMillis.takeIf { it > 0L } ?: System.currentTimeMillis(),
                        paletteOverride = entry.paletteOverride,
                        backgroundAlpha = entry.backgroundAlpha.coerceIn(0f, 1f),
                        backgroundColorHex = entry.backgroundColorHex,
                        shadowElevationDp = entry.shadowElevationDp.coerceIn(0f, 24f),
                        phpAutoescape = entry.phpAutoescape,
                        formatVersion = collectionManifest.formatVersion,
                        warningMessage = warning
                    )
                }
            }
            require(imported.isNotEmpty()) {
                "Коллекция .wcr не содержит корректных файлов виджетов"
            }
            return@runCatching ImportedCollectionResult(
                formatVersion = collectionManifest.formatVersion,
                widgets = imported,
                warningMessage = warning
            )
        }

        // Fallback to single-widget .wcr (v1 or bare files)
        val rootEntries = linkedMapOf<String, String>()
        for ((path, content) in allEntries) {
            val fileName = path.substringAfterLast('/')
            if (fileName in ALLOWED_WIDGET_FILES && !rootEntries.containsKey(fileName)) {
                rootEntries[fileName] = content
            }
        }

        val hasWidgetCode = rootEntries.containsKey("index.html") ||
            rootEntries.containsKey("style.css") ||
            rootEntries.containsKey("script.js") ||
            rootEntries.containsKey("index.php")
        require(manifestRaw != null || rootEntries.containsKey("index.html") || rootEntries.containsKey("index.php")) {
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

        val rawVersion = manifest?.formatVersion ?: SINGLE_FORMAT_VERSION
        val warning = validateFormatVersion(rawVersion)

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

        val single = ImportedWidgetArchive(
            title = resolvedTitle,
            description = resolvedDescription,
            htmlCode = (rootEntries["index.html"] ?: "").take(WidgetRepository.MAX_CODE_LEN),
            cssCode = (rootEntries["style.css"] ?: "").take(WidgetRepository.MAX_CODE_LEN),
            jsCode = (rootEntries["script.js"] ?: "").take(WidgetRepository.MAX_CODE_LEN),
            phpCode = (rootEntries["index.php"] ?: "").take(WidgetRepository.MAX_CODE_LEN),
            sizePreset = WidgetSizePreset.fromRaw(manifest?.sizePreset),
            useMaterialTokens = manifest?.useMaterialTokens ?: true,
            refreshInterval = WidgetRefreshInterval.fromMillis(resolvedMillis),
            refreshIntervalSeconds = (resolvedMillis / 1000L).toInt(),
            refreshIntervalMillis = resolvedMillis,
            createdAtMillis = manifest?.createdAtMillis?.takeIf { it > 0L } ?: System.currentTimeMillis(),
            paletteOverride = manifest?.paletteOverride.orEmpty(),
            backgroundAlpha = (manifest?.backgroundAlpha ?: 1.0f).coerceIn(0f, 1f),
            backgroundColorHex = manifest?.backgroundColorHex.orEmpty(),
            shadowElevationDp = (manifest?.shadowElevationDp ?: 0.0f).coerceIn(0f, 24f),
            phpAutoescape = manifest?.phpAutoescape ?: true,
            formatVersion = rawVersion,
            warningMessage = warning
        )
        ImportedCollectionResult(
            formatVersion = rawVersion,
            widgets = listOf(single),
            warningMessage = warning
        )
    }

    fun validateFormatVersion(version: Int): String? = when {
        version in SINGLE_FORMAT_VERSION..COLLECTION_FORMAT_VERSION -> null
        version < SINGLE_FORMAT_VERSION ->
            "Неизвестная версия формата архива (v$version); применена совместимость с v$SINGLE_FORMAT_VERSION."
        else ->
            "Архив создан в более новой версии формата (v$version); импорт выполнен в режиме совместимости."
    }

    private fun readZipEntriesSafely(inputStream: InputStream): Map<String, String> {
        val entries = linkedMapOf<String, String>()
        var totalBytesRead = 0
        var sawAnyZipEntry = false

        ZipInputStream(inputStream).use { zip ->
            val buffer = ByteArray(4096)
            var entry = zip.nextEntry
            while (entry != null) {
                sawAnyZipEntry = true
                val rawName = entry.name.replace('\\', '/').trimStart('/')
                if (!entry.isDirectory &&
                    !rawName.startsWith("__MACOSX/") &&
                    !rawName.contains("..")
                ) {
                    val fileName = rawName.substringAfterLast('/')
                    if (fileName.isNotEmpty() && !fileName.startsWith("._")) {
                        if (rawName == "manifest.json" || fileName in ALLOWED_WIDGET_FILES) {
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
                            entries[rawName] = out.toByteArray().toString(Charsets.UTF_8)
                        }
                    }
                }
                zip.closeEntry()
                entry = zip.nextEntry
            }
        }

        require(sawAnyZipEntry) { "Файл не является корректным архивом .wcr" }
        return entries
    }

    private fun formatIsoUtc(millis: Long): String {
        val formatter = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }
        return formatter.format(Date(millis))
    }

    private fun slugify(raw: String): String {
        val ascii = raw.lowercase(Locale.US)
            .replace(Regex("[^a-z0-9_-]+"), "_")
            .trim('_')
        return ascii.take(24).ifEmpty { "widget" }
    }

    private fun writeUtf8Entry(zip: ZipOutputStream, name: String, content: String) {
        val entry = ZipEntry(name)
        zip.putNextEntry(entry)
        zip.write(content.toByteArray(Charsets.UTF_8))
        zip.closeEntry()
    }
}
