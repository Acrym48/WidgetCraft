package com.example

import com.example.data.GitHubUpdateChecker
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GitHubUpdateCheckerTest {

    @Test
    fun normalizeRepoSlug_acceptsSlugAndGithubUrls() {
        assertEquals("octocat/WidgetCraft", GitHubUpdateChecker.normalizeRepoSlug("octocat/WidgetCraft"))
        assertEquals(
            "octocat/WidgetCraft",
            GitHubUpdateChecker.normalizeRepoSlug("https://github.com/octocat/WidgetCraft")
        )
        assertEquals(
            "octocat/WidgetCraft",
            GitHubUpdateChecker.normalizeRepoSlug("https://github.com/octocat/WidgetCraft.git/")
        )
        assertEquals(
            "octocat/WidgetCraft",
            GitHubUpdateChecker.normalizeRepoSlug("github.com/octocat/WidgetCraft/releases")
        )
        assertNull(GitHubUpdateChecker.normalizeRepoSlug(""))
        assertNull(GitHubUpdateChecker.normalizeRepoSlug("only-owner"))
        assertNull(GitHubUpdateChecker.normalizeRepoSlug("invalid owner/repo"))
    }

    @Test
    fun isNewerVersion_comparesDottedAndSemVerTagsCorrectly() {
        assertTrue(GitHubUpdateChecker.isNewerVersion("v1.0.14", "1.0.13"))
        assertTrue(GitHubUpdateChecker.isNewerVersion("v1.0.14", "1.0"))
        assertFalse(GitHubUpdateChecker.isNewerVersion("v1.0.14", "1.0.14"))
        assertFalse(GitHubUpdateChecker.isNewerVersion("v1.0.12", "1.0.13"))
        assertTrue(GitHubUpdateChecker.isNewerVersion("v1.1.0", "1.0.99"))
        assertTrue(GitHubUpdateChecker.isNewerVersion("v1.2.0", "1.2.0-beta.1"))
        assertFalse(GitHubUpdateChecker.isNewerVersion("v1.2.0-beta.1", "1.2.0"))
        assertTrue(GitHubUpdateChecker.isNewerVersion("v1.2.0-beta.2", "1.2.0-beta.1"))
    }

    @Test
    fun parseLatestReleaseJson_prefersReleaseApkAndExtractsMetadata() {
        val json = """
            {
              "tag_name": "v1.0.15",
              "name": "WidgetCraft v1.0.15",
              "body": "Добавлена проверка обновлений.",
              "draft": false,
              "prerelease": false,
              "published_at": "2026-12-02T10:15:00Z",
              "html_url": "https://github.com/user/WidgetCraft/releases/tag/v1.0.15",
              "assets": [
                {
                  "name": "WidgetCraft-v1.0.15-debug.apk",
                  "size": 8192000,
                  "browser_download_url": "https://github.com/user/WidgetCraft/releases/download/v1.0.15/WidgetCraft-v1.0.15-debug.apk"
                },
                {
                  "name": "WidgetCraft-v1.0.15-release.apk",
                  "size": 7340032,
                  "browser_download_url": "https://github.com/user/WidgetCraft/releases/download/v1.0.15/WidgetCraft-v1.0.15-release.apk"
                }
              ]
            }
        """.trimIndent()

        val parsed = GitHubUpdateChecker.parseLatestReleaseJson(json)
        assertNotNull(parsed)
        assertEquals("v1.0.15", parsed?.tagName)
        assertEquals("1.0.15", parsed?.versionName)
        assertEquals("WidgetCraft v1.0.15", parsed?.releaseTitle)
        assertEquals("Добавлена проверка обновлений.", parsed?.releaseNotes)
        assertEquals("WidgetCraft-v1.0.15-release.apk", parsed?.apkFileName)
        assertEquals(
            "https://github.com/user/WidgetCraft/releases/download/v1.0.15/WidgetCraft-v1.0.15-release.apk",
            parsed?.apkDownloadUrl
        )
        assertEquals(7340032L, parsed?.apkSizeBytes)
    }

    @Test
    fun parseReleaseListJson_skipsDraftAndUnsafeAssetUrls() {
        val json = """
            [
              {
                "tag_name": "v1.0.16-draft",
                "draft": true,
                "html_url": "https://github.com/user/WidgetCraft/releases/tag/v1.0.16-draft"
              },
              {
                "tag_name": "v1.0.15",
                "name": "Release 1.0.15",
                "draft": false,
                "html_url": "https://github.com/user/WidgetCraft/releases/tag/v1.0.15",
                "assets": [
                  {
                    "name": "malicious.apk",
                    "size": 1000,
                    "browser_download_url": "http://evil.example.com/malicious.apk"
                  }
                ]
              }
            ]
        """.trimIndent()

        val parsed = GitHubUpdateChecker.parseReleaseListJson(json)
        assertNotNull(parsed)
        assertEquals("v1.0.15", parsed?.tagName)
        assertNull(parsed?.apkDownloadUrl)
    }

    @Test
    fun isAllowedGitHubHttpsUrl_onlyAllowsHttpsGithubDomains() {
        assertTrue(GitHubUpdateChecker.isAllowedGitHubHttpsUrl("https://github.com/a/b"))
        assertTrue(
            GitHubUpdateChecker.isAllowedGitHubHttpsUrl("https://objects.githubusercontent.com/github-production-release-asset/123")
        )
        assertFalse(GitHubUpdateChecker.isAllowedGitHubHttpsUrl("http://github.com/a/b"))
        assertFalse(GitHubUpdateChecker.isAllowedGitHubHttpsUrl("https://notgithub.com/a/b"))
        assertFalse(GitHubUpdateChecker.isAllowedGitHubHttpsUrl("javascript:alert(1)"))
    }

    @Test
    fun apkDownloaderHelpers_sanitizeNamesAndVerifyZipMagicAndHttpsRedirects() {
        assertEquals(
            "WidgetCraft-v1.0.15-release.apk",
            com.example.data.ApkUpdateDownloader.sanitizeApkFileName(
                "../../evil/WidgetCraft-v1.0.15-release.apk",
                "v1.0.15"
            )
        )
        assertEquals(
            "WidgetCraft-v1.0.15.apk",
            com.example.data.ApkUpdateDownloader.sanitizeApkFileName(null, "v1.0.15")
        )

        val validApkHeader = byteArrayOf(0x50, 0x4B, 0x03, 0x04)
        val htmlErrorHeader = "<!DO".toByteArray()
        assertTrue(com.example.data.ApkUpdateDownloader.hasZipApkMagicHeader(validApkHeader, 4))
        assertFalse(com.example.data.ApkUpdateDownloader.hasZipApkMagicHeader(htmlErrorHeader, 4))

        assertTrue(com.example.data.ApkUpdateDownloader.isSafeRedirectUrl("https://objects.githubusercontent.com/file.apk"))
        assertFalse(com.example.data.ApkUpdateDownloader.isSafeRedirectUrl("http://objects.githubusercontent.com/file.apk"))
    }
}
