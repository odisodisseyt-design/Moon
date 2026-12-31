package com.example.data.remote

import com.example.BuildConfig
import com.squareup.moshi.JsonClass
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
import java.net.UnknownHostException
import java.util.concurrent.TimeUnit
import javax.net.ssl.SSLException

@JsonClass(generateAdapter = true)
data class HealthResponse(
    val status: String = "",
)

@JsonClass(generateAdapter = true)
data class CreatePairRequest(
    val ownerName: String,
)

@JsonClass(generateAdapter = true)
data class CreatePairResponse(
    val pairCode: String = "",
    val ownerToken: String = "",
)

@JsonClass(generateAdapter = true)
data class JoinPairRequest(
    val pairCode: String,
)

@JsonClass(generateAdapter = true)
data class PartnerStatusPayload(
    val ownerName: String = "Любимая",
    val cycleDay: Int = 1,
    val cycleLength: Int = 28,
    val periodLength: Int = 5,
    val phaseName: String = "",
    val daysUntilNextPeriod: Int = 0,
    val daysUntilOvulation: Int = 0,
    val nextPeriodDateLabel: String = "",
    val moods: List<String> = emptyList(),
    val symptoms: List<String> = emptyList(),
    val note: String = "",
    val lastPeriodAlertAtMillis: Long = 0L,
    val updatedAtMillis: Long = 0L,
    val painLevel: Int = 0,
)

@JsonClass(generateAdapter = true)
data class JoinPairResponse(
    val pairCode: String = "",
    val partnerToken: String = "",
    val status: PartnerStatusPayload? = null,
)

sealed class SyncResult<out T> {
    data class Success<T>(val data: T) : SyncResult<T>()
    data class Error(val messageRu: String, val isServerOffline: Boolean = true) : SyncResult<Nothing>()
}

class PartnerSyncClient(
    private val httpClient: OkHttpClient = defaultHttpClient(),
    private val moshi: Moshi = Moshi.Builder().addLast(KotlinJsonAdapterFactory()).build(),
) {
    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()
    private val pairCodeRegex = Regex("^[A-Z0-9_-]{4,16}$")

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

    fun isValidPairCode(rawCode: String): Boolean =
        pairCodeRegex.matches(rawCode.trim().uppercase())

    fun normalizeBaseUrl(rawUrl: String): String =
        rawUrl.trim().trimEnd('/').removeSuffix("/api").trimEnd('/')

    private fun baseRequestBuilder(url: String, token: String = ""): Request.Builder {
        val builder = Request.Builder()
            .url(url)
            .header("Accept", "application/json")
            .header("Cache-Control", "no-cache, no-store")
            .header("Pragma", "no-cache")
            .header("User-Agent", "LunaCycleApp/${BuildConfig.VERSION_NAME}")
        if (token.isNotBlank()) {
            builder.header("X-Pair-Token", token.trim())
        }
        return builder
    }

    private fun mapIoError(e: IOException, defaultMessage: String): String = when (e) {
        is UnknownHostException -> "Нет связи. Проверьте интернет."
        is ConnectException -> "Сервис сейчас офлайн. Попробуйте позже."
        is SocketTimeoutException -> "Превышено время ожидания. Попробуйте позже."
        is SSLException -> "Не удалось установить защищённое соединение."
        else -> defaultMessage
    }

    private fun isOfflineHttpCode(code: Int): Boolean = code >= 500

    private fun mapHttpError(code: Int, context: String): String = when (code) {
        400 -> "Не удалось выполнить запрос. Проверьте данные."
        401, 403 -> "Доступ отклонён. Попробуйте переподключить пару."
        404 -> when (context) {
            "join", "fetch" -> "Код пары не найден."
            else -> "Сервис временно недоступен."
        }
        409 -> "Конфликт данных. Попробуйте ещё раз."
        429 -> "Слишком много запросов. Попробуйте через минуту."
        in 500..599 -> "Сервис временно недоступен."
        else -> "Не удалось выполнить синхронизацию."
    }

    suspend fun checkHealth(rawBaseUrl: String): SyncResult<Boolean> = withContext(Dispatchers.IO) {
        if (!isValidServerUrl(rawBaseUrl)) {
            return@withContext SyncResult.Error("Сервис временно недоступен.")
        }
        val baseUrl = normalizeBaseUrl(rawBaseUrl)
        val request = baseRequestBuilder("$baseUrl/api/health").get().build()
        try {
            httpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    return@withContext SyncResult.Error(
                        mapHttpError(response.code, "health"),
                        isServerOffline = isOfflineHttpCode(response.code),
                    )
                }
                val body = response.body?.string().orEmpty()
                val parsed = moshi.adapter(HealthResponse::class.java).fromJson(body)
                if (parsed?.status.equals("ok", ignoreCase = true)) {
                    SyncResult.Success(true)
                } else {
                    SyncResult.Error("Сервис временно недоступен.")
                }
            }
        } catch (_: JsonDataException) {
            SyncResult.Error("Сервис временно недоступен.")
        } catch (_: EOFException) {
            SyncResult.Error("Сервис временно недоступен.")
        } catch (e: IOException) {
            SyncResult.Error(mapIoError(e, "Нет связи. Попробуйте позже."))
        } catch (_: Exception) {
            SyncResult.Error("Нет связи. Попробуйте позже.")
        }
    }

    suspend fun createPair(rawBaseUrl: String, ownerName: String): SyncResult<CreatePairResponse> =
        withContext(Dispatchers.IO) {
            if (!isValidServerUrl(rawBaseUrl)) {
                return@withContext SyncResult.Error("Сервис временно недоступен.")
            }
            val baseUrl = normalizeBaseUrl(rawBaseUrl)
            val json = moshi.adapter(CreatePairRequest::class.java)
                .toJson(CreatePairRequest(ownerName = ownerName.trim().ifBlank { "Любимая" }))
            val request = baseRequestBuilder("$baseUrl/api/pair/create")
                .post(json.toRequestBody(jsonMediaType))
                .build()
            try {
                httpClient.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) {
                        return@withContext SyncResult.Error(
                            mapHttpError(response.code, "create"),
                            isServerOffline = isOfflineHttpCode(response.code),
                        )
                    }
                    val body = response.body?.string().orEmpty()
                    val parsed = moshi.adapter(CreatePairResponse::class.java).fromJson(body)
                    if (parsed != null && isValidPairCode(parsed.pairCode) && parsed.ownerToken.isNotBlank()) {
                        SyncResult.Success(parsed.copy(pairCode = parsed.pairCode.trim().uppercase()))
                    } else {
                        SyncResult.Error("Не удалось создать код пары. Попробуйте позже.")
                    }
                }
            } catch (_: JsonDataException) {
                SyncResult.Error("Не удалось создать код пары. Попробуйте позже.")
            } catch (_: EOFException) {
                SyncResult.Error("Не удалось создать код пары. Попробуйте позже.")
            } catch (e: IOException) {
                SyncResult.Error(mapIoError(e, "Нет связи. Попробуйте позже."))
            } catch (_: Exception) {
                SyncResult.Error("Не удалось создать код пары. Попробуйте позже.")
            }
        }

    suspend fun joinPair(rawBaseUrl: String, pairCode: String): SyncResult<JoinPairResponse> =
        withContext(Dispatchers.IO) {
            if (!isValidServerUrl(rawBaseUrl)) {
                return@withContext SyncResult.Error("Сервис временно недоступен.")
            }
            val cleanCode = pairCode.trim().uppercase()
            if (!isValidPairCode(cleanCode)) {
                return@withContext SyncResult.Error(
                    "Код пары должен содержать от 4 до 16 латинских букв или цифр.",
                    isServerOffline = false,
                )
            }
            val baseUrl = normalizeBaseUrl(rawBaseUrl)
            val json = moshi.adapter(JoinPairRequest::class.java).toJson(JoinPairRequest(cleanCode))
            val request = baseRequestBuilder("$baseUrl/api/pair/join")
                .post(json.toRequestBody(jsonMediaType))
                .build()
            try {
                httpClient.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) {
                        return@withContext SyncResult.Error(
                            mapHttpError(response.code, "join"),
                            isServerOffline = isOfflineHttpCode(response.code),
                        )
                    }
                    val body = response.body?.string().orEmpty()
                    val parsed = moshi.adapter(JoinPairResponse::class.java).fromJson(body)
                    if (parsed != null && isValidPairCode(parsed.pairCode) && parsed.partnerToken.isNotBlank()) {
                        SyncResult.Success(parsed.copy(pairCode = parsed.pairCode.trim().uppercase()))
                    } else {
                        SyncResult.Error("Не удалось подключиться к паре. Попробуйте позже.")
                    }
                }
            } catch (_: JsonDataException) {
                SyncResult.Error("Не удалось подключиться к паре. Попробуйте позже.")
            } catch (_: EOFException) {
                SyncResult.Error("Не удалось подключиться к паре. Попробуйте позже.")
            } catch (e: IOException) {
                SyncResult.Error(mapIoError(e, "Нет связи. Попробуйте позже."))
            } catch (_: Exception) {
                SyncResult.Error("Не удалось подключиться к паре. Попробуйте позже.")
            }
        }

    suspend fun pushStatus(
        rawBaseUrl: String,
        pairCode: String,
        token: String,
        payload: PartnerStatusPayload,
    ): SyncResult<Unit> = withContext(Dispatchers.IO) {
        val cleanCode = pairCode.trim().uppercase()
        if (!isValidServerUrl(rawBaseUrl) || !isValidPairCode(cleanCode) || token.isBlank()) {
            return@withContext SyncResult.Error(
                "Пара не подключена.",
                isServerOffline = false,
            )
        }
        val baseUrl = normalizeBaseUrl(rawBaseUrl)
        val json = moshi.adapter(PartnerStatusPayload::class.java).toJson(payload)
        val request = baseRequestBuilder("$baseUrl/api/pair/$cleanCode/status", token)
            .put(json.toRequestBody(jsonMediaType))
            .build()
        try {
            httpClient.newCall(request).execute().use { response ->
                if (response.isSuccessful) {
                    SyncResult.Success(Unit)
                } else {
                    SyncResult.Error(
                        mapHttpError(response.code, "push"),
                        isServerOffline = isOfflineHttpCode(response.code),
                    )
                }
            }
        } catch (e: IOException) {
            SyncResult.Error(mapIoError(e, "Не удалось обновить данные. Попробуйте позже."))
        } catch (_: Exception) {
            SyncResult.Error("Не удалось обновить данные. Попробуйте позже.")
        }
    }

    suspend fun fetchStatus(
        rawBaseUrl: String,
        pairCode: String,
        token: String,
    ): SyncResult<PartnerStatusPayload> = withContext(Dispatchers.IO) {
        val cleanCode = pairCode.trim().uppercase()
        if (!isValidServerUrl(rawBaseUrl) || !isValidPairCode(cleanCode) || token.isBlank()) {
            return@withContext SyncResult.Error(
                "Введите корректный код пары.",
                isServerOffline = false,
            )
        }
        val baseUrl = normalizeBaseUrl(rawBaseUrl)
        val request = baseRequestBuilder("$baseUrl/api/pair/$cleanCode/status", token)
            .get()
            .build()
        try {
            httpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    return@withContext SyncResult.Error(
                        mapHttpError(response.code, "fetch"),
                        isServerOffline = isOfflineHttpCode(response.code),
                    )
                }
                val body = response.body?.string().orEmpty()
                val parsed = moshi.adapter(PartnerStatusPayload::class.java).fromJson(body)
                if (parsed != null) {
                    SyncResult.Success(parsed)
                } else {
                    SyncResult.Error("Не удалось получить данные. Попробуйте позже.")
                }
            }
        } catch (_: JsonDataException) {
            SyncResult.Error("Не удалось получить данные. Попробуйте позже.")
        } catch (_: EOFException) {
            SyncResult.Error("Не удалось получить данные. Попробуйте позже.")
        } catch (e: IOException) {
            SyncResult.Error(mapIoError(e, "Нет связи. Попробуйте позже."))
        } catch (_: Exception) {
            SyncResult.Error("Не удалось получить данные. Попробуйте позже.")
        }
    }

    fun encodeStatusPayload(payload: PartnerStatusPayload): String =
        moshi.adapter(PartnerStatusPayload::class.java).toJson(payload)

    fun decodeStatusPayload(json: String): PartnerStatusPayload? =
        try {
            moshi.adapter(PartnerStatusPayload::class.java).fromJson(json)
        } catch (_: Exception) {
            null
        }

    companion object {
        fun defaultHttpClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(8, TimeUnit.SECONDS)
            .readTimeout(12, TimeUnit.SECONDS)
            .writeTimeout(12, TimeUnit.SECONDS)
            .callTimeout(18, TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
            .build()
    }
}
