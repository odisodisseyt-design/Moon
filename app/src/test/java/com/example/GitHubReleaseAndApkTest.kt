package com.example

import com.example.data.remote.ApkCacheManager
import com.example.data.remote.GitHubDomainPolicy
import com.example.data.remote.GitHubReleaseChecker
import com.example.data.remote.ReleaseCheckOutcome
import com.example.data.remote.UpdateIntervalGuard
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class GitHubReleaseAndApkTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private val checker = GitHubReleaseChecker()

    @Test
    fun `parse release json handles available, dismissed, up-to-date, bad url and broken json`() {
        val validJson = """
            {
              "tag_name": "v1.2.0",
              "name": "Луна 1.2.0",
              "body": "Улучшен календарь",
              "draft": false,
              "prerelease": false,
              "html_url": "https://github.com/argo-apps/luna-cycle/releases/tag/v1.2.0",
              "assets": [
                {
                  "name": "luna-v1.2.0.apk",
                  "browser_download_url": "https://objects.githubusercontent.com/files/luna-v1.2.0.apk",
                  "size": 123456
                }
              ]
            }
        """.trimIndent()

        // Доступен
        val available = checker.parseReleaseJson(validJson, currentVersion = "1.0.0", dismissedTag = "")
        assertTrue(available is ReleaseCheckOutcome.UpdateAvailable)
        val availData = available as ReleaseCheckOutcome.UpdateAvailable
        assertEquals("v1.2.0", availData.tagName)
        assertEquals(123456L, availData.apkSizeBytes)

        // Скрыт пользователем
        val dismissed = checker.parseReleaseJson(validJson, currentVersion = "1.0.0", dismissedTag = "v1.2.0")
        assertTrue(dismissed is ReleaseCheckOutcome.Dismissed)

        // Актуален
        val upToDate = checker.parseReleaseJson(validJson, currentVersion = "1.2.0", dismissedTag = "")
        assertTrue(upToDate is ReleaseCheckOutcome.UpToDate)

        // Плохой URL (не из белого списка или http)
        val badUrlJson = """
            {
              "tag_name": "v1.3.0",
              "html_url": "http://evil.example.com/release",
              "assets": []
            }
        """.trimIndent()
        val badUrl = checker.parseReleaseJson(badUrlJson, currentVersion = "1.0.0", dismissedTag = "")
        assertTrue(badUrl is ReleaseCheckOutcome.InvalidOrError)

        // Битый JSON
        val broken = checker.parseReleaseJson("{broken-json", currentVersion = "1.0.0", dismissedTag = "")
        assertTrue(broken is ReleaseCheckOutcome.InvalidOrError)

        // Предрелизный суффикс не должен выглядеть новее основной версии
        assertFalse(checker.isNewerVersion("v1.2.0-beta.1", "1.2.0"))
        assertTrue(checker.isNewerVersion("v1.2.1", "1.2.0-beta.1"))

        // GitHub API может вернуть null в body/name/content_type — не должно падать
        val nullFieldsJson = """
            {
              "tag_name": "v1.4.0",
              "name": null,
              "body": null,
              "draft": false,
              "prerelease": false,
              "html_url": "https://github.com/odisodisseyt-design/Moon/releases/tag/v1.4.0",
              "assets": [
                {
                  "name": "luna-v1.4.0.apk",
                  "browser_download_url": "https://objects.githubusercontent.com/files/luna-v1.4.0.apk",
                  "size": 55555,
                  "content_type": null
                }
              ]
            }
        """.trimIndent()
        val parsedNulls = checker.parseReleaseJson(nullFieldsJson, currentVersion = "1.0.7", dismissedTag = "")
        assertTrue(parsedNulls is ReleaseCheckOutcome.UpdateAvailable)
        assertEquals("", (parsedNulls as ReleaseCheckOutcome.UpdateAvailable).releaseNotes)
    }

    @Test
    fun `domain allowlist enforces https and github domains`() {
        assertTrue(GitHubDomainPolicy.isAllowedHttpsUrl("https://github.com/owner/repo"))
        assertTrue(GitHubDomainPolicy.isAllowedHttpsUrl("https://release-assets.githubusercontent.com/app.apk"))
        assertFalse(GitHubDomainPolicy.isAllowedHttpsUrl("http://github.com/owner/repo"))
        assertFalse(GitHubDomainPolicy.isAllowedHttpsUrl("https://notgithub.com/app.apk"))
    }

    @Test
    fun `update interval guard blocks frequent checks and handles clock rollback`() {
        val sixHours = UpdateIntervalGuard.STARTUP_THROTTLE_MS
        // Первая проверка разрешена
        assertTrue(UpdateIntervalGuard.shouldCheckNow(0L, 1000L, 0L, 1000L))

        // Через 1 час — запрещено
        assertFalse(
            UpdateIntervalGuard.shouldCheckNow(
                lastElapsedMs = 1_000L,
                currentElapsedMs = 1_000L + 3_600_000L,
                lastWallMs = 1_700_000_000_000L,
                currentWallMs = 1_700_000_000_000L + 3_600_000L,
            )
        )

        // Откат системных часов назад при elapsed < 6ч — всё равно запрещено
        assertFalse(
            UpdateIntervalGuard.shouldCheckNow(
                lastElapsedMs = 1_000L,
                currentElapsedMs = 1_000L + 60_000L,
                lastWallMs = 1_700_000_000_000L,
                currentWallMs = 1_600_000_000_000L,
            )
        )

        // Откат системных часов назад при elapsed >= 6ч — разрешено благодаря монотонному счётчику
        assertTrue(
            UpdateIntervalGuard.shouldCheckNow(
                lastElapsedMs = 1_000L,
                currentElapsedMs = 1_000L + sixHours + 1L,
                lastWallMs = 1_700_000_000_000L,
                currentWallMs = 1_600_000_000_000L,
            )
        )
    }

    @Test
    fun `apk validation checks PK header, exact size, and clears cache on dismiss`() = runTest {
        val cacheDir = tempFolder.newFolder("updates")
        val validBytes = byteArrayOf(0x50, 0x4B, 0x03, 0x04, 0x01, 0x02, 0x03, 0x04)

        val savedOk = ApkCacheManager.writeValidatedTempAndRename(
            cacheDir = cacheDir,
            targetFileName = "luna_v1.2.0.apk",
            expectedSize = validBytes.size.toLong(),
        ) { tempFile ->
            tempFile.writeBytes(validBytes)
        }
        assertTrue(savedOk)
        assertTrue(File(cacheDir, "luna_v1.2.0.apk").exists())

        // Неверный размер должен отклоняться и удалять временный файл
        val wrongSizeOk = ApkCacheManager.writeValidatedTempAndRename(
            cacheDir = cacheDir,
            targetFileName = "luna_bad_size.apk",
            expectedSize = 999L,
        ) { tempFile ->
            tempFile.writeBytes(validBytes)
        }
        assertFalse(wrongSizeOk)
        assertFalse(File(cacheDir, "luna_bad_size.apk").exists())

        // Неверный заголовок (не PK..) должен отклоняться
        val badHeaderBytes = byteArrayOf(0x00, 0x01, 0x02, 0x03, 0x04)
        val badHeaderOk = ApkCacheManager.writeValidatedTempAndRename(
            cacheDir = cacheDir,
            targetFileName = "luna_bad_header.apk",
            expectedSize = badHeaderBytes.size.toLong(),
        ) { tempFile ->
            tempFile.writeBytes(badHeaderBytes)
        }
        assertFalse(badHeaderOk)

        // Очистка кэша при нажатии "Скрыть"
        ApkCacheManager.clearCachedApks(cacheDir)
        assertTrue(cacheDir.listFiles().isNullOrEmpty())
    }
}
