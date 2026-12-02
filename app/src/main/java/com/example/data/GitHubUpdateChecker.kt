package com.example.data

import com.example.BuildConfig
import com.squareup.moshi.Json
import com.squareup.moshi.Moshi
import com.squareup.moshi.Types
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.Locale
import java.util.concurrent.TimeUnit

data class GitHubReleaseInfo(
    val tagName: String,
    val versionName: String,
    val releaseTitle: String,
    val releaseNotes: String,
    val publishedAtIso: String,
    val htmlUrl: String,
    val apkDownloadUrl: String?,
    val apkFileName: String?,
    val apkSizeBytes: Long?
)

sealed interface UpdateCheckResult {
    data class UpdateAvailable(
        val release: GitHubReleaseInfo,
        val currentVersion: String
    ) : UpdateCheckResult

    data class UpToDate(
        val currentVersion: String,
        val latestTag: String?
    ) : UpdateCheckResult

    data object RepoNotConfigured : UpdateCheckResult

    data class Error(val message: String) : UpdateCheckResult
}

internal data class GitHubReleaseDto(
    @Json(name = "tag_name") val tagName: String? = null,
    val name: String? = null,
    val body: String? = null,
    val draft: Boolean = false,
    val prerelease: Boolean = false,
    @Json(name = "published_at") val publishedAt: String? = null,
    @Json(name = "html_url") val htmlUrl: String? = null,
    val assets: List<GitHubAssetDto>? = null
)

internal data class GitHubAssetDto(
    val name: String? = null,
    val size: Long? = null,
    @Json(name = "browser_download_url") val browserDownloadUrl: String? = null
)

object GitHubUpdateChecker {

    private val client = OkHttpClient.Builder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(10, TimeUnit.SECONDS)
        .build()

    private val moshi = Moshi.Builder()
        .addLast(KotlinJsonAdapterFactory())
        .build()

    private val releaseAdapter = moshi.adapter(GitHubReleaseDto::class.java)
    private val releaseListAdapter = moshi.adapter<List<GitHubReleaseDto>>(
        Types.newParameterizedType(List::class.java, GitHubReleaseDto::class.java)
    )

    private val repoSlugRegex = Regex("^[A-Za-z0-9_.-]+/[A-Za-z0-9_.-]+$")

    fun normalizeRepoSlug(raw: String?): String? {
        val trimmed = raw?.trim().orEmpty()
        if (trimmed.isEmpty()) return null
        val cleaned = trimmed
            .removePrefix("https://github.com/")
            .removePrefix("http://github.com/")
            .removePrefix("github.com/")
            .trim('/')
            .removeSuffix(".git")
        val segments = cleaned.split('/').filter { it.isNotBlank() }
        if (segments.size < 2) return null
        val slug = "${segments[0]}/${segments[1]}"
        return slug.takeIf { repoSlugRegex.matches(it) }
    }

    fun normalizeVersionString(raw: String?): String {
        val cleaned = raw.orEmpty()
            .trim()
            .removePrefix("v")
            .removePrefix("V")
            .substringBefore('+')
            .trim()
        return cleaned
    }

    fun isNewerVersion(remoteTagOrVersion: String, currentVersion: String): Boolean {
        val remoteNormalized = normalizeVersionString(remoteTagOrVersion)
        val currentNormalized = normalizeVersionString(currentVersion)
        if (remoteNormalized.isBlank()) return false
        if (currentNormalized.isBlank()) return true
        if (remoteNormalized.equals(currentNormalized, ignoreCase = true)) return false

        val remoteParts = splitVersionAndPreRelease(remoteNormalized)
        val currentParts = splitVersionAndPreRelease(currentNormalized)
        val maxCoreLen = maxOf(remoteParts.core.size, currentParts.core.size)
        if (maxCoreLen == 0) {
            return remoteNormalized != currentNormalized
        }

        for (i in 0 until maxCoreLen) {
            val r = remoteParts.core.getOrElse(i) { 0 }
            val c = currentParts.core.getOrElse(i) { 0 }
            if (r != c) return r > c
        }

        // Core numeric parts are equal: stable release > pre-release
        return when {
            remoteParts.preRelease == null && currentParts.preRelease != null -> true
            remoteParts.preRelease != null && currentParts.preRelease == null -> false
            remoteParts.preRelease != null && currentParts.preRelease != null ->
                comparePreRelease(remoteParts.preRelease, currentParts.preRelease) > 0
            else -> false
        }
    }

    private data class ParsedVersion(
        val core: List<Int>,
        val preRelease: String?
    )

    private fun splitVersionAndPreRelease(version: String): ParsedVersion {
        val dashIdx = version.indexOf('-')
        val coreStr = if (dashIdx >= 0) version.substring(0, dashIdx) else version
        val preStr = if (dashIdx >= 0 && dashIdx + 1 < version.length) {
            version.substring(dashIdx + 1).trim().takeIf { it.isNotEmpty() }
        } else {
            null
        }
        val core = coreStr.split('.')
            .mapNotNull { seg ->
                seg.takeWhile { it.isDigit() }.toIntOrNull()
            }
        return ParsedVersion(core = core, preRelease = preStr)
    }

    private fun comparePreRelease(a: String, b: String): Int {
        val aParts = a.split('.', '-')
        val bParts = b.split('.', '-')
        val max = maxOf(aParts.size, bParts.size)
        for (i in 0 until max) {
            val ap = aParts.getOrNull(i) ?: return -1
            val bp = bParts.getOrNull(i) ?: return 1
            val aInt = ap.toIntOrNull()
            val bInt = bp.toIntOrNull()
            val cmp = when {
                aInt != null && bInt != null -> aInt.compareTo(bInt)
                aInt != null -> -1
                bInt != null -> 1
                else -> ap.lowercase(Locale.US).compareTo(bp.lowercase(Locale.US))
            }
            if (cmp != 0) return cmp
        }
        return 0
    }

    internal fun parseLatestReleaseJson(json: String): GitHubReleaseInfo? {
        val dto = runCatching { releaseAdapter.fromJson(json) }.getOrNull() ?: return null
        if (dto.draft) return null
        return dto.toDomainOrNull()
    }

    internal fun parseReleaseListJson(json: String): GitHubReleaseInfo? {
        val list = runCatching { releaseListAdapter.fromJson(json) }.getOrNull().orEmpty()
        val candidate = list.firstOrNull { !it.draft } ?: return null
        return candidate.toDomainOrNull()
    }

    private fun GitHubReleaseDto.toDomainOrNull(): GitHubReleaseInfo? {
        val tag = tagName?.trim().orEmpty()
        val safeHtmlUrl = htmlUrl?.trim().orEmpty()
        if (tag.isEmpty() || !isAllowedGitHubHttpsUrl(safeHtmlUrl)) return null

        val apkAssets = assets.orEmpty()
            .filter { asset ->
                val fileName = asset.name.orEmpty().lowercase(Locale.US)
                fileName.endsWith(".apk") && isAllowedGitHubHttpsUrl(asset.browserDownloadUrl)
            }
        val preferredApk = apkAssets.firstOrNull {
            it.name.orEmpty().contains("release", ignoreCase = true)
        } ?: apkAssets.firstOrNull()

        val normalizedVersion = normalizeVersionString(tag).ifBlank { tag }
        return GitHubReleaseInfo(
            tagName = tag,
            versionName = normalizedVersion,
            releaseTitle = name?.trim().orEmpty().ifBlank { "Релиз $tag" },
            releaseNotes = body?.trim().orEmpty(),
            publishedAtIso = publishedAt?.trim().orEmpty(),
            htmlUrl = safeHtmlUrl,
            apkDownloadUrl = preferredApk?.browserDownloadUrl?.trim(),
            apkFileName = preferredApk?.name?.trim(),
            apkSizeBytes = preferredApk?.size?.takeIf { it > 0L }
        )
    }

    internal fun isAllowedGitHubHttpsUrl(url: String?): Boolean {
        val raw = url?.trim().orEmpty()
        if (!raw.startsWith("https://", ignoreCase = true)) return false
        val host = raw.substringAfter("://").substringBefore('/').substringBefore(':').lowercase(Locale.US)
        return host == "github.com" ||
            host.endsWith(".github.com") ||
            host == "githubusercontent.com" ||
            host.endsWith(".githubusercontent.com")
    }

    suspend fun checkForUpdates(
        repoInput: String,
        currentVersion: String = BuildConfig.VERSION_NAME
    ): UpdateCheckResult = withContext(Dispatchers.IO) {
        val slug = normalizeRepoSlug(repoInput) ?: return@withContext UpdateCheckResult.RepoNotConfigured
        val normalizedCurrent = normalizeVersionString(currentVersion).ifBlank { currentVersion }

        val latestReq = Request.Builder()
            .url("https://api.github.com/repos/$slug/releases/latest")
            .header("Accept", "application/vnd.github+json")
            .header("User-Agent", "WidgetCraft-Android")
            .get()
            .build()

        runCatching {
            client.newCall(latestReq).execute().use { response ->
                when {
                    response.isSuccessful -> {
                        val body = response.body?.string().orEmpty()
                        val release = parseLatestReleaseJson(body)
                            ?: return@withContext UpdateCheckResult.Error("Не удалось разобрать ответ GitHub Releases")
                        evaluateRelease(release, normalizedCurrent)
                    }

                    response.code == 404 -> {
                        // Either no published latest release (maybe prerelease only) or repo has no releases yet
                        fetchFallbackRelease(slug, normalizedCurrent)
                    }

                    response.code == 403 || response.code == 429 -> {
                        UpdateCheckResult.Error("Превышен лимит запросов GitHub API. Попробуйте позже.")
                    }

                    else -> {
                        UpdateCheckResult.Error("GitHub ответил с кодом ${response.code}")
                    }
                }
            }
        }.getOrElse { err ->
            UpdateCheckResult.Error(
                err.localizedMessage ?: "Не удалось подключиться к GitHub"
            )
        }
    }

    private fun fetchFallbackRelease(slug: String, currentVersion: String): UpdateCheckResult {
        val listReq = Request.Builder()
            .url("https://api.github.com/repos/$slug/releases?per_page=5")
            .header("Accept", "application/vnd.github+json")
            .header("User-Agent", "WidgetCraft-Android")
            .get()
            .build()

        return runCatching {
            client.newCall(listReq).execute().use { response ->
                when {
                    response.isSuccessful -> {
                        val body = response.body?.string().orEmpty()
                        val release = parseReleaseListJson(body)
                            ?: return UpdateCheckResult.UpToDate(
                                currentVersion = currentVersion,
                                latestTag = null
                            )
                        evaluateRelease(release, currentVersion)
                    }

                    response.code == 404 -> {
                        UpdateCheckResult.Error("Репозиторий $slug не найден на GitHub")
                    }

                    response.code == 403 || response.code == 429 -> {
                        UpdateCheckResult.Error("Превышен лимит запросов GitHub API. Попробуйте позже.")
                    }

                    else -> {
                        UpdateCheckResult.Error("GitHub ответил с кодом ${response.code}")
                    }
                }
            }
        }.getOrElse { err ->
            UpdateCheckResult.Error(err.localizedMessage ?: "Ошибка проверки релизов")
        }
    }

    private fun evaluateRelease(release: GitHubReleaseInfo, currentVersion: String): UpdateCheckResult =
        if (isNewerVersion(release.tagName, currentVersion)) {
            UpdateCheckResult.UpdateAvailable(
                release = release,
                currentVersion = currentVersion
            )
        } else {
            UpdateCheckResult.UpToDate(
                currentVersion = currentVersion,
                latestTag = release.tagName
            )
        }

    fun formatBytesLabel(bytes: Long?): String? {
        val safe = bytes ?: return null
        if (safe <= 0L) return null
        val mb = safe.toDouble() / (1024.0 * 1024.0)
        return if (mb >= 1.0) {
            String.format(Locale.US, "%.1f МБ", mb)
        } else {
            val kb = (safe / 1024L).coerceAtLeast(1L)
            "$kb КБ"
        }
    }
}
