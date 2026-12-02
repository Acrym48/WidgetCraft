package com.example.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import java.io.File
import java.io.FileOutputStream
import java.util.Locale
import java.util.concurrent.TimeUnit

sealed interface ApkDownloadState {
    data object Idle : ApkDownloadState

    data class Downloading(
        val tagName: String,
        val fileName: String,
        val downloadedBytes: Long,
        val totalBytes: Long?
    ) : ApkDownloadState

    data class ReadyToInstall(
        val tagName: String,
        val fileName: String,
        val apkFilePath: String,
        val fileSizeBytes: Long
    ) : ApkDownloadState

    data class Error(
        val tagName: String,
        val message: String
    ) : ApkDownloadState
}

object ApkUpdateDownloader {

    private const val UPDATES_DIR = "updates"
    private const val MAX_REDIRECTS = 5
    private const val BUFFER_SIZE = 16 * 1024
    private const val PROGRESS_STEP_BYTES = 48 * 1024L

    private val downloadClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .followRedirects(false)
        .followSslRedirects(false)
        .build()

    internal fun sanitizeApkFileName(rawFileName: String?, fallbackTag: String): String {
        val raw = rawFileName?.trim().orEmpty().substringAfterLast('/').substringAfterLast('\\')
        val candidate = raw.replace(Regex("[^A-Za-z0-9._-]"), "_")
            .trim('.', '_')
        if (candidate.isNotBlank()) {
            return if (candidate.lowercase(Locale.US).endsWith(".apk")) {
                candidate
            } else {
                "$candidate.apk"
            }
        }
        val cleanTag = fallbackTag.trim().replace(Regex("[^A-Za-z0-9._-]"), "_").ifBlank { "update" }
        return "WidgetCraft-$cleanTag.apk"
    }

    internal fun hasZipApkMagicHeader(headerBytes: ByteArray, length: Int): Boolean {
        if (length < 4) return false
        return headerBytes[0] == 0x50.toByte() &&
            headerBytes[1] == 0x4B.toByte() &&
            headerBytes[2] == 0x03.toByte() &&
            headerBytes[3] == 0x04.toByte()
    }

    internal fun isSafeRedirectUrl(url: String?): Boolean {
        val raw = url?.trim().orEmpty()
        return raw.startsWith("https://", ignoreCase = true)
    }

    fun getUpdatesDirectory(context: Context): File {
        val dir = File(context.applicationContext.cacheDir, UPDATES_DIR)
        if (!dir.exists()) {
            dir.mkdirs()
        }
        return dir
    }

    fun clearCachedApkFiles(context: Context) {
        val dir = File(context.applicationContext.cacheDir, UPDATES_DIR)
        if (!dir.exists()) return
        dir.listFiles()?.forEach { file ->
            if (file.isFile) {
                runCatching { file.delete() }
            }
        }
    }

    suspend fun downloadReleaseApk(
        context: Context,
        release: GitHubReleaseInfo,
        onProgress: (downloadedBytes: Long, totalBytes: Long?) -> Unit
    ): Result<File> = withContext(Dispatchers.IO) {
        val downloadUrl = release.apkDownloadUrl?.trim().orEmpty()
        if (!GitHubUpdateChecker.isAllowedGitHubHttpsUrl(downloadUrl)) {
            return@withContext Result.failure(IllegalArgumentException("Небезопасная или отсутствующая ссылка на APK"))
        }

        val updatesDir = getUpdatesDirectory(context)
        val safeFileName = sanitizeApkFileName(release.apkFileName, release.tagName)
        val targetFile = File(updatesDir, safeFileName)
        val tempFile = File(updatesDir, "$safeFileName.tmp")

        // Remove stale APKs/temp files so cache stays minimal.
        updatesDir.listFiles()?.forEach { existing ->
            if (existing.isFile && existing.absolutePath != targetFile.absolutePath) {
                runCatching { existing.delete() }
            }
        }
        if (targetFile.exists() && targetFile.length() > 1024L && isValidApkFile(targetFile)) {
            if (release.apkSizeBytes == null || targetFile.length() == release.apkSizeBytes) {
                onProgress(targetFile.length(), targetFile.length())
                return@withContext Result.success(targetFile)
            }
        }
        runCatching { tempFile.delete() }

        var response: Response? = null
        try {
            response = executeWithHttpsRedirects(downloadUrl)
            if (!response.isSuccessful) {
                return@withContext Result.failure(
                    IllegalStateException("Сервер загрузки ответил с кодом ${response.code}")
                )
            }
            val body = response.body
                ?: return@withContext Result.failure(IllegalStateException("Пустой ответ от сервера"))

            val reportedLength = body.contentLength().takeIf { it > 0L } ?: release.apkSizeBytes
            onProgress(0L, reportedLength)

            var downloaded = 0L
            var lastReportedBytes = 0L
            val headerProbe = ByteArray(4)
            var headerBytesRead = 0

            body.byteStream().use { input ->
                FileOutputStream(tempFile).use { output ->
                    val buffer = ByteArray(BUFFER_SIZE)
                    while (true) {
                        currentCoroutineContext().ensureActive()
                        val read = input.read(buffer)
                        if (read <= 0) break

                        if (headerBytesRead < 4) {
                            val needed = minOf(4 - headerBytesRead, read)
                            System.arraycopy(buffer, 0, headerProbe, headerBytesRead, needed)
                            headerBytesRead += needed
                        }

                        output.write(buffer, 0, read)
                        downloaded += read

                        if (downloaded - lastReportedBytes >= PROGRESS_STEP_BYTES) {
                            lastReportedBytes = downloaded
                            onProgress(downloaded, reportedLength)
                        }
                    }
                    output.flush()
                }
            }

            currentCoroutineContext().ensureActive()

            if (!hasZipApkMagicHeader(headerProbe, headerBytesRead) || downloaded <= 0L) {
                runCatching { tempFile.delete() }
                return@withContext Result.failure(
                    IllegalStateException("Загруженный файл не является корректным APK")
                )
            }

            if (targetFile.exists()) {
                targetFile.delete()
            }
            if (!tempFile.renameTo(targetFile)) {
                tempFile.copyTo(targetFile, overwrite = true)
                tempFile.delete()
            }

            onProgress(downloaded, reportedLength ?: downloaded)
            Result.success(targetFile)
        } catch (err: Throwable) {
            runCatching { tempFile.delete() }
            if (err is kotlinx.coroutines.CancellationException) throw err
            Result.failure(err)
        } finally {
            runCatching { response?.close() }
        }
    }

    private fun executeWithHttpsRedirects(initialUrl: String): Response {
        var currentUrl = initialUrl
        var redirects = 0
        while (true) {
            val request = Request.Builder()
                .url(currentUrl)
                .header("User-Agent", "WidgetCraft-Android")
                .header("Accept", "application/vnd.android.package-archive, application/octet-stream, */*")
                .get()
                .build()

            val response = downloadClient.newCall(request).execute()
            val code = response.code
            if (code in 300..399) {
                val location = response.header("Location")?.trim()
                response.close()
                if (location.isNullOrBlank()) {
                    throw IllegalStateException("Некорректный редирект при скачивании APK")
                }
                val resolvedUrl = resolveRedirectUrl(currentUrl, location)
                if (!isSafeRedirectUrl(resolvedUrl)) {
                    throw SecurityException("Заблокирован небезопасный редирект: $resolvedUrl")
                }
                redirects += 1
                if (redirects > MAX_REDIRECTS) {
                    throw IllegalStateException("Слишком много перенаправлений при скачивании APK")
                }
                currentUrl = resolvedUrl
                continue
            }
            return response
        }
    }

    private fun resolveRedirectUrl(baseUrl: String, location: String): String {
        return runCatching {
            java.net.URI(baseUrl).resolve(location).toString()
        }.getOrDefault(location)
    }

    private fun isValidApkFile(file: File): Boolean {
        if (!file.exists() || file.length() < 4L) return false
        return runCatching {
            file.inputStream().use { input ->
                val header = ByteArray(4)
                val count = input.read(header)
                hasZipApkMagicHeader(header, count)
            }
        }.getOrDefault(false)
    }

    fun canRequestPackageInstalls(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            context.packageManager.canRequestPackageInstalls()
        } else {
            true
        }
    }

    fun createUnknownSourcesSettingsIntent(context: Context): Intent {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:${context.packageName}")
            )
        } else {
            Intent(Settings.ACTION_SECURITY_SETTINGS)
        }
    }

    fun launchApkInstaller(context: Context, apkFilePath: String): Result<Unit> {
        val file = File(apkFilePath)
        val updatesRoot = getUpdatesDirectory(context).canonicalPath
        val fileCanonical = runCatching { file.canonicalPath }.getOrNull()
        if (fileCanonical == null || !fileCanonical.startsWith(updatesRoot) || !file.exists()) {
            return Result.failure(IllegalStateException("Файл обновления не найден"))
        }

        return runCatching {
            val contentUri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                file
            )
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(contentUri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(intent)
        }
    }
}
