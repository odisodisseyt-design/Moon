package com.example.feedback

import com.squareup.moshi.JsonDataException
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.EOFException
import java.io.IOException
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.URI
import java.net.URLEncoder
import java.net.UnknownHostException
import java.util.concurrent.TimeUnit
import javax.net.ssl.SSLException

class FeedbackApiClient(
    private val httpClient: OkHttpClient = defaultHttpClient(),
    private val moshi: Moshi = Moshi.Builder().addLast(KotlinJsonAdapterFactory()).build(),
) {
    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    private val policyAdapter by lazy { moshi.adapter(FeedbackPolicyDto::class.java) }
    private val submitAdapter by lazy { moshi.adapter(FeedbackSubmitRequest::class.java) }
    private val errorAdapter by lazy { moshi.adapter(FeedbackErrorDto::class.java) }

    fun normalizeBaseUrl(rawUrl: String): String =
        rawUrl.trim().trimEnd('/').removeSuffix("/api").trimEnd('/')

    fun isValidServerUrl(rawUrl: String): Boolean {
        val trimmed = rawUrl.trim()
        if (trimmed.isEmpty() || trimmed.any { it.isWhitespace() }) return false
        return try {
            val uri = URI(trimmed)
            val scheme = uri.scheme?.lowercase()
            val validPort = uri.port == -1 || uri.port in 1..65535
            (scheme == "http" || scheme == "https") && !uri.host.isNullOrBlank() && validPort
        } catch (_: Exception) {
            false
        }
    }

    suspend fun fetchPolicy(baseUrl: String, appId: String): PolicyLoadResult =
        withContext(Dispatchers.IO) {
            if (!isValidServerUrl(baseUrl) || appId.isBlank()) {
                return@withContext PolicyLoadResult.Unavailable(
                    "Не удалось загрузить правила приёма обращений. Вы можете сохранить черновик или попробовать отправить сейчас."
                )
            }
            val cleanBase = normalizeBaseUrl(baseUrl)
            val encodedAppId = URLEncoder.encode(appId.trim(), Charsets.UTF_8.name())
            val request = Request.Builder()
                .url("$cleanBase/api/public/policy/$encodedAppId")
                .header("Accept", "application/json")
                .header("Cache-Control", "no-cache")
                .get()
                .build()

            try {
                httpClient.newCall(request).execute().use { response ->
                    val body = response.body?.string().orEmpty()
                    if (!response.isSuccessful) {
                        val errorDto = parseErrorDto(body)
                        val serverMaintenance = errorDto?.maintenanceMessage?.trim().orEmpty()
                        if (response.code == 503) {
                            val msg = serverMaintenance.ifBlank {
                                errorDto?.message?.trim().orEmpty()
                                    .ifBlank { "Приём обращений временно приостановлен." }
                            }
                            return@withContext PolicyLoadResult.Success(
                                FeedbackPolicy(
                                    acceptingReports = false,
                                    maintenanceMessage = msg,
                                )
                            )
                        }
                        return@withContext PolicyLoadResult.Unavailable(
                            "Сервер правил временно не отвечает (код ${response.code}). Можно сохранить черновик или попробовать отправить обращение."
                        )
                    }

                    val dto = try {
                        if (body.isBlank()) null else policyAdapter.fromJson(body)
                    } catch (_: JsonDataException) {
                        null
                    } catch (_: EOFException) {
                        null
                    } catch (_: Exception) {
                        null
                    }

                    if (dto == null) {
                        return@withContext PolicyLoadResult.Unavailable(
                            "Не удалось прочитать правила сервера. Вы всё равно можете заполнить форму или сохранить черновик."
                        )
                    }

                    val mappedTypes = dto.allowedTypes
                        .orEmpty()
                        .mapNotNull { FeedbackType.fromCode(it) }
                        .distinct()
                        .ifEmpty { FeedbackType.entries }

                    val maxLength = (dto.maxMessageLength ?: FeedbackPolicy.DEFAULT_MAX_MESSAGE_LENGTH)
                        .coerceIn(50, 10_000)

                    val policy = FeedbackPolicy(
                        acceptingReports = dto.acceptingReports ?: true,
                        maintenanceMessage = dto.maintenanceMessage?.trim().orEmpty()
                            .ifBlank {
                                if (dto.acceptingReports == false) {
                                    "Приём обращений временно приостановлен."
                                } else {
                                    ""
                                }
                            },
                        allowedTypes = mappedTypes,
                        maxMessageLength = maxLength,
                        cooldownMinutes = (dto.cooldownMinutes ?: 0).coerceAtLeast(0),
                    )
                    PolicyLoadResult.Success(policy)
                }
            } catch (e: IOException) {
                PolicyLoadResult.Unavailable(
                    "${mapIoMessage(e)} Вы можете сохранить черновик или попробовать отправить позже."
                )
            } catch (_: Exception) {
                PolicyLoadResult.Unavailable(
                    "Не удалось получить правила сервера. Можно сохранить черновик или попробовать отправить обращение."
                )
            }
        }

    suspend fun submitFeedback(
        baseUrl: String,
        payload: FeedbackSubmitRequest,
    ): FeedbackSubmitResult = withContext(Dispatchers.IO) {
        if (!isValidServerUrl(baseUrl) || payload.appId.isBlank()) {
            return@withContext FeedbackSubmitResult.Rejected(
                httpCode = 400,
                messageRu = "Некорректные параметры подключения к серверу обратной связи.",
            )
        }
        val cleanBase = normalizeBaseUrl(baseUrl)
        val json = submitAdapter.toJson(payload)
        val request = Request.Builder()
            .url("$cleanBase/api/public/feedback")
            .header("Accept", "application/json")
            .post(json.toRequestBody(jsonMediaType))
            .build()

        try {
            httpClient.newCall(request).execute().use { response ->
                val code = response.code
                val body = response.body?.string().orEmpty()
                val errorDto = if (code in 200..299) null else parseErrorDto(body)

                when (code) {
                    in 200..299 -> FeedbackSubmitResult.Success("Спасибо! Обращение отправлено")

                    429 -> {
                        val headerRetry = response.header("Retry-After")?.trim()?.toLongOrNull()
                        val retrySeconds = (errorDto?.retryAfterSeconds ?: headerRetry ?: 60L)
                            .coerceAtLeast(1L)
                        val rawServerError = sanitizeServerMessage(errorDto?.error ?: errorDto?.message)
                        val messageRu = if (rawServerError.isNotBlank()) {
                            rawServerError
                        } else {
                            "Слишком частая отправка. Повторная попытка возможна через $retrySeconds сек."
                        }
                        FeedbackSubmitResult.RateLimited(
                            messageRu = messageRu,
                            retryAfterSeconds = retrySeconds,
                        )
                    }

                    503 -> {
                        val maintenance = sanitizeServerMessage(
                            errorDto?.maintenanceMessage ?: errorDto?.message ?: errorDto?.error
                        ).ifBlank {
                            "Приём обращений временно приостановлен. Попробуйте позже."
                        }
                        FeedbackSubmitResult.Maintenance(maintenanceMessageRu = maintenance)
                    }

                    400 -> {
                        val msg = sanitizeServerMessage(errorDto?.error ?: errorDto?.message)
                            .ifBlank { "Проверьте заполнение полей обращения и попробуйте снова." }
                        FeedbackSubmitResult.Rejected(httpCode = 400, messageRu = msg)
                    }

                    403 -> {
                        val msg = sanitizeServerMessage(errorDto?.error ?: errorDto?.message)
                            .ifBlank { "Отправка обращений сейчас недоступна." }
                        FeedbackSubmitResult.Rejected(httpCode = 403, messageRu = msg)
                    }

                    in 500..599 -> {
                        FeedbackSubmitResult.NetworkError(
                            "Сервер временно недоступен (код $code). Черновик сохранён — попробуйте позже."
                        )
                    }

                    else -> {
                        val msg = sanitizeServerMessage(errorDto?.error ?: errorDto?.message)
                            .ifBlank { "Не удалось отправить обращение (код $code)." }
                        FeedbackSubmitResult.Rejected(httpCode = code, messageRu = msg)
                    }
                }
            }
        } catch (e: IOException) {
            FeedbackSubmitResult.NetworkError(
                "${mapIoMessage(e)} Черновик сохранён, попробуйте отправить позже."
            )
        } catch (_: Exception) {
            FeedbackSubmitResult.NetworkError(
                "Не удалось связаться с сервером. Черновик сохранён, попробуйте позже."
            )
        }
    }

    private fun parseErrorDto(body: String): FeedbackErrorDto? {
        if (body.isBlank()) return null
        return try {
            errorAdapter.fromJson(body)
        } catch (_: Exception) {
            null
        }
    }

    private fun sanitizeServerMessage(raw: String?): String {
        val text = raw?.trim().orEmpty()
        if (text.isBlank()) return ""
        val looksLikeHtmlOrTrace = text.startsWith("<") ||
            text.contains("Exception") ||
            text.contains("\n\tat ")
        return if (looksLikeHtmlOrTrace) "" else text.take(280)
    }

    private fun mapIoMessage(e: IOException): String = when (e) {
        is UnknownHostException -> "Нет подключения к интернету."
        is ConnectException -> "Сервер обратной связи сейчас недоступен."
        is SocketTimeoutException -> "Превышено время ожидания ответа от сервера."
        is SSLException -> "Ошибка защищённого соединения с сервером."
        else -> "Ошибка сети при обращении к серверу."
    }

    companion object {
        fun defaultHttpClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .writeTimeout(15, TimeUnit.SECONDS)
            .callTimeout(20, TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
            .build()
    }
}
