package com.example.data.remote

import com.example.BuildConfig
import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.IOException
import java.net.URI
import java.util.concurrent.TimeUnit

@JsonClass(generateAdapter = true)
data class GitHubAssetDto(
    val name: String? = null,
    @Json(name = "browser_download_url") val browserDownloadUrl: String? = null,
    val size: Long? = null,
    @Json(name = "content_type") val contentType: String? = null,
)

@JsonClass(generateAdapter = true)
data class GitHubReleaseDto(
    @Json(name = "tag_name") val tagName: String? = null,
    val name: String? = null,
    val body: String? = null,
    val draft: Boolean? = null,
    val prerelease: Boolean? = null,
    @Json(name = "html_url") val htmlUrl: String? = null,
    val assets: List<GitHubAssetDto>? = null,
)

sealed class ReleaseCheckOutcome {
    data class UpdateAvailable(
        val tagName: String,
        val htmlUrl: String,
        val apkAssetUrl: String,
        val apkSizeBytes: Long,
        val releaseNotes: String,
        val etag: String,
    ) : ReleaseCheckOutcome()

    data class UpToDate(val etag: String) : ReleaseCheckOutcome()
    data class Dismissed(val tagName: String, val etag: String) : ReleaseCheckOutcome()
    data object NotModified : ReleaseCheckOutcome()
    data class InvalidOrError(val messageRu: String) : ReleaseCheckOutcome()
}

object GitHubDomainPolicy {
    private val ALLOWED_HOSTS = setOf(
        "github.com",
        "api.github.com",
        "raw.githubusercontent.com",
        "release-assets.githubusercontent.com",
        "objects.githubusercontent.com",
        "codeload.github.com",
    )

    fun isAllowedHttpsUrl(rawUrl: String): Boolean {
        val trimmed = rawUrl.trim()
        if (!trimmed.startsWith("https://", ignoreCase = true)) return false
        return try {
            val uri = URI(trimmed)
            val host = uri.host?.lowercase() ?: return false
            host in ALLOWED_HOSTS
        } catch (_: Exception) {
            false
        }
    }
}

object UpdateIntervalGuard {
    const val STARTUP_THROTTLE_MS: Long = 6L * 60L * 60L * 1000L // 6 часов
    const val WORKER_PERIOD_HOURS: Long = 12L

    /**
     * Защита от слишком частых проверок и от перевода системных часов назад.
     */
    fun shouldCheckNow(
        lastElapsedMs: Long,
        currentElapsedMs: Long,
        lastWallMs: Long,
        currentWallMs: Long,
        minIntervalMs: Long = STARTUP_THROTTLE_MS,
    ): Boolean {
        if (lastElapsedMs <= 0L && lastWallMs <= 0L) return true
        // Защита от отката системных часов: если текущее время меньше сохранённого,
        // опираемся на монотонный счётчик elapsedRealtime.
        val wallDelta = if (currentWallMs >= lastWallMs) currentWallMs - lastWallMs else -1L
        val elapsedDelta = if (currentElapsedMs >= lastElapsedMs) currentElapsedMs - lastElapsedMs else -1L

        if (elapsedDelta >= 0L) {
            return elapsedDelta >= minIntervalMs
        }
        if (wallDelta >= 0L) {
            return wallDelta >= minIntervalMs
        }
        // Если оба счётчика сброшены/откачены (например, перезагрузка + перевод часов назад),
        // не позволяем обходить лимит мгновенно при первом старте после отката.
        return false
    }
}

object ApkCacheManager {
    const val MAX_APK_SIZE_BYTES: Long = 150L * 1024L * 1024L // 150 МБ
    private val downloadMutex = Mutex()

    fun isValidZipHeader(bytes: ByteArray): Boolean {
        return bytes.size >= 4 &&
            bytes[0] == 0x50.toByte() && // 'P'
            bytes[1] == 0x4B.toByte() && // 'K'
            bytes[2] == 0x03.toByte() &&
            bytes[3] == 0x04.toByte()
    }

    fun validateApkFile(file: File, expectedSize: Long): Boolean {
        if (!file.exists() || !file.isFile) return false
        val actualSize = file.length()
        if (actualSize <= 4L || actualSize > MAX_APK_SIZE_BYTES) return false
        if (expectedSize > 0L && actualSize != expectedSize) return false
        return try {
            file.inputStream().use { stream ->
                val header = ByteArray(4)
                val read = stream.read(header)
                read == 4 && isValidZipHeader(header)
            }
        } catch (_: IOException) {
            false
        }
    }

    suspend fun writeValidatedTempAndRename(
        cacheDir: File,
        targetFileName: String,
        expectedSize: Long,
        writer: suspend (File) -> Unit,
    ): Boolean = downloadMutex.withLock {
        if (!cacheDir.exists()) cacheDir.mkdirs()
        val tempFile = File(cacheDir, "$targetFileName.tmp")
        val finalFile = File(cacheDir, targetFileName)
        return@withLock try {
            if (tempFile.exists()) tempFile.delete()
            writer(tempFile)
            if (!validateApkFile(tempFile, expectedSize)) {
                tempFile.delete()
                false
            } else {
                if (finalFile.exists()) finalFile.delete()
                tempFile.renameTo(finalFile)
            }
        } catch (_: Exception) {
            tempFile.delete()
            false
        }
    }

    fun clearCachedApks(cacheDir: File) {
        if (!cacheDir.exists() || !cacheDir.isDirectory) return
        cacheDir.listFiles()?.forEach { file ->
            if (file.isFile && (file.name.endsWith(".apk") || file.name.endsWith(".apk.tmp"))) {
                file.delete()
            }
        }
    }
}

class GitHubReleaseChecker(
    private val httpClient: OkHttpClient = defaultClient(),
    private val moshi: Moshi = Moshi.Builder().addLast(KotlinJsonAdapterFactory()).build(),
) {
    fun parseReleaseJson(
        rawJson: String,
        currentVersion: String,
        dismissedTag: String,
        etag: String = "",
    ): ReleaseCheckOutcome {
        if (rawJson.isBlank()) {
            return ReleaseCheckOutcome.InvalidOrError("Пустой ответ от сервера обновлений.")
        }
        val dto = try {
            moshi.adapter(GitHubReleaseDto::class.java).fromJson(rawJson)
        } catch (_: Exception) {
            null
        } ?: return ReleaseCheckOutcome.InvalidOrError("Повреждённый формат данных релиза.")

        if (dto.draft == true || dto.prerelease == true) {
            return ReleaseCheckOutcome.UpToDate(etag)
        }

        val cleanTag = dto.tagName.orEmpty().trim()
        val htmlUrl = dto.htmlUrl.orEmpty()
        if (cleanTag.isBlank() || !GitHubDomainPolicy.isAllowedHttpsUrl(htmlUrl)) {
            return ReleaseCheckOutcome.InvalidOrError("Некорректная или небезопасная ссылка релиза.")
        }

        if (!isNewerVersion(cleanTag, currentVersion)) {
            return ReleaseCheckOutcome.UpToDate(etag)
        }

        if (dismissedTag.isNotBlank() && cleanTag.equals(dismissedTag.trim(), ignoreCase = true)) {
            return ReleaseCheckOutcome.Dismissed(cleanTag, etag)
        }

        val apkAsset = dto.assets.orEmpty().firstOrNull { asset ->
            val assetName = asset.name.orEmpty()
            val assetUrl = asset.browserDownloadUrl.orEmpty()
            val assetSize = asset.size ?: 0L
            assetName.endsWith(".apk", ignoreCase = true) &&
                GitHubDomainPolicy.isAllowedHttpsUrl(assetUrl) &&
                assetSize in 1L..ApkCacheManager.MAX_APK_SIZE_BYTES
        }

        return ReleaseCheckOutcome.UpdateAvailable(
            tagName = cleanTag,
            htmlUrl = htmlUrl,
            apkAssetUrl = apkAsset?.browserDownloadUrl.orEmpty(),
            apkSizeBytes = apkAsset?.size ?: 0L,
            releaseNotes = dto.body.orEmpty().take(400),
            etag = etag,
        )
    }

    suspend fun checkLatestRelease(
        repo: String = BuildConfig.GITHUB_UPDATE_REPO,
        currentVersion: String = BuildConfig.VERSION_NAME,
        dismissedTag: String = "",
        previousEtag: String = "",
    ): ReleaseCheckOutcome = withContext(Dispatchers.IO) {
        val cleanRepo = repo.trim()
        if (!cleanRepo.contains("/") || cleanRepo.startsWith("<")) {
            return@withContext ReleaseCheckOutcome.InvalidOrError("Репозиторий обновлений не настроен.")
        }
        val apiUrl = "https://api.github.com/repos/$cleanRepo/releases/latest"
        if (!GitHubDomainPolicy.isAllowedHttpsUrl(apiUrl)) {
            return@withContext ReleaseCheckOutcome.InvalidOrError("Запрещённый адрес проверки обновлений.")
        }

        var currentUrl = apiUrl
        try {
            repeat(4) { hop ->
                if (!GitHubDomainPolicy.isAllowedHttpsUrl(currentUrl)) {
                    return@withContext ReleaseCheckOutcome.InvalidOrError("Небезопасный редирект при проверке обновлений.")
                }
                val reqBuilder = Request.Builder()
                    .url(currentUrl)
                    .header("Accept", "application/vnd.github+json")
                    .header("User-Agent", "LunaCycleApp/${BuildConfig.VERSION_NAME}")
                if (previousEtag.isNotBlank()) {
                    reqBuilder.header("If-None-Match", previousEtag)
                }

                httpClient.newCall(reqBuilder.build()).execute().use { response ->
                    if (response.code in listOf(301, 302, 303, 307, 308)) {
                        val location = response.header("Location").orEmpty()
                        if (hop == 3 || location.isBlank()) {
                            return@withContext ReleaseCheckOutcome.InvalidOrError("Слишком много редиректов при проверке обновлений.")
                        }
                        val resolved = try {
                            URI(currentUrl).resolve(location).toString()
                        } catch (_: Exception) {
                            ""
                        }
                        if (!GitHubDomainPolicy.isAllowedHttpsUrl(resolved)) {
                            return@withContext ReleaseCheckOutcome.InvalidOrError("Небезопасный редирект при проверке обновлений.")
                        }
                        currentUrl = resolved
                        return@use
                    }

                    val newEtag = response.header("ETag") ?: previousEtag
                    if (response.code == 304) {
                        return@withContext ReleaseCheckOutcome.NotModified
                    }
                    if (response.code == 404) {
                        return@withContext ReleaseCheckOutcome.UpToDate(newEtag)
                    }
                    if (!response.isSuccessful) {
                        return@withContext ReleaseCheckOutcome.InvalidOrError("GitHub ответил кодом ${response.code}.")
                    }
                    val finalUrl = response.request.url.toString()
                    if (!GitHubDomainPolicy.isAllowedHttpsUrl(finalUrl)) {
                        return@withContext ReleaseCheckOutcome.InvalidOrError("Небезопасный редирект при проверке обновлений.")
                    }
                    val body = response.body?.string().orEmpty()
                    return@withContext parseReleaseJson(body, currentVersion, dismissedTag, newEtag)
                }
            }
            ReleaseCheckOutcome.InvalidOrError("Не удалось завершить проверку обновлений.")
        } catch (_: IOException) {
            ReleaseCheckOutcome.InvalidOrError("Нет соединения для проверки обновлений.")
        } catch (e: Exception) {
            ReleaseCheckOutcome.InvalidOrError("Ошибка проверки обновлений: ${e.message ?: "неизвестно"}")
        }
    }

    fun isNewerVersion(candidateTag: String, currentVersion: String): Boolean =
        isNewerVersionTag(candidateTag, currentVersion)

    companion object {
        fun isNewerVersionTag(candidateTag: String, currentVersion: String): Boolean {
            val a = parseVersionParts(candidateTag)
            val b = parseVersionParts(currentVersion)
            val maxLen = maxOf(a.size, b.size)
            for (i in 0 until maxLen) {
                val av = a.getOrElse(i) { 0 }
                val bv = b.getOrElse(i) { 0 }
                if (av != bv) return av > bv
            }
            return false
        }

        private fun parseVersionParts(raw: String): List<Int> {
            return raw.trim()
                .removePrefix("v")
                .removePrefix("V")
                .substringBefore("-")
                .substringBefore("+")
                .split(".")
                .mapNotNull { it.toIntOrNull() }
                .ifEmpty { listOf(0) }
        }

        fun defaultClient(): OkHttpClient = OkHttpClient.Builder()
            .followRedirects(false)
            .followSslRedirects(false)
            .connectTimeout(6, TimeUnit.SECONDS)
            .readTimeout(8, TimeUnit.SECONDS)
            .build()
    }
}
