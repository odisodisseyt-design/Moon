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
)

@JsonClass(generateAdapter = true)
data class JoinPairResponse(
    val pairCode: String = "",
    val partnerToken: String = "",
    val status: PartnerStatusPayload? = null,
)

sealed class SyncResult<out T> {
    data class Success<T>(val data: T) : SyncResult<T>()
    data class Error(val messageRu: String) : SyncResult<Nothing>()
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
            .header("User-Agent", "LunaCycleApp/${BuildConfig.VERSION_NAME}")
        if (token.isNotBlank()) {
            builder.header("X-Pair-Token", token.trim())
        }
        return builder
    }

    private fun mapIoError(e: IOException, defaultMessage: String): String = when (e) {
        is UnknownHostException -> "Не удалось найти адрес сервера. Проверьте IP-адрес или домен."
        is ConnectException -> "Соединение отклонено. Проверьте, запущен ли сервер на ПК и открыт ли порт в брандмауэре."
        is SocketTimeoutException -> "Сервер не ответил вовремя. Убедитесь, что телефон и ПК в одной сети Wi-Fi."
        is SSLException -> "Ошибка защищённого соединения (HTTPS). Проверьте сертификат или используйте http:// в локальной сети."
        else -> defaultMessage
    }

    private fun mapHttpError(code: Int, context: String): String = when (code) {
        400 -> "Некорректный запрос к серверу ($context, код 400)."
        401, 403 -> "Доступ отклонён: неверный или устаревший токен пары (код $code). Переподключите пару."
        404 -> when (context) {
            "health" -> "Сервер отвечает, но маршрут /api/health не найден (код 404)."
            "join", "fetch" -> "Код пары не найден на сервере."
            else -> "Маршрут API не найден на сервере ($context, код 404)."
        }
        409 -> "Конфликт данных на сервере ($context, код 409)."
        429 -> "Слишком много запросов к серверу. Попробуйте чуть позже."
        in 500..599 -> "Внутренняя ошибка сервера на ПК (код $code). Проверьте логи сервера."
        else -> "Сервер ответил неожиданным кодом $code ($context)."
    }

    suspend fun checkHealth(rawBaseUrl: String): SyncResult<Boolean> = withContext(Dispatchers.IO) {
        if (!isValidServerUrl(rawBaseUrl)) {
            return@withContext SyncResult.Error("Укажите корректный адрес с http:// или https:// (например, http://192.168.1.50:8080).")
        }
        val baseUrl = normalizeBaseUrl(rawBaseUrl)
        val request = baseRequestBuilder("$baseUrl/api/health").get().build()
        try {
            httpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    return@withContext SyncResult.Error(mapHttpError(response.code, "health"))
                }
                val body = response.body?.string().orEmpty()
                val parsed = moshi.adapter(HealthResponse::class.java).fromJson(body)
                if (parsed?.status.equals("ok", ignoreCase = true)) {
                    SyncResult.Success(true)
                } else {
                    SyncResult.Error("Сервер доступен, но вернул неожиданный ответ вместо {\"status\":\"ok\"}.")
                }
            }
        } catch (e: JsonDataException) {
            SyncResult.Error("По этому адресу отвечает не сервер «Луны» (неверный формат JSON).")
        } catch (_: EOFException) {
            SyncResult.Error("Сервер вернул пустой ответ на /api/health.")
        } catch (e: IOException) {
            SyncResult.Error(mapIoError(e, "Нет связи с сервером на ПК. Проверьте, запущен ли он и включён ли Wi-Fi."))
        } catch (e: Exception) {
            SyncResult.Error("Ошибка проверки сервера: ${e.message ?: "неизвестная ошибка"}")
        }
    }

    suspend fun createPair(rawBaseUrl: String, ownerName: String): SyncResult<CreatePairResponse> =
        withContext(Dispatchers.IO) {
            if (!isValidServerUrl(rawBaseUrl)) {
                return@withContext SyncResult.Error("Сначала укажите корректный адрес сервера на ПК (с http:// или https://).")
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
                        return@withContext SyncResult.Error(mapHttpError(response.code, "create"))
                    }
                    val body = response.body?.string().orEmpty()
                    val parsed = moshi.adapter(CreatePairResponse::class.java).fromJson(body)
                    if (parsed != null && isValidPairCode(parsed.pairCode) && parsed.ownerToken.isNotBlank()) {
                        SyncResult.Success(parsed.copy(pairCode = parsed.pairCode.trim().uppercase()))
                    } else if (parsed != null && parsed.pairCode.isNotBlank() && parsed.ownerToken.isBlank()) {
                        SyncResult.Error("Сервер не вернул ownerToken для пары.")
                    } else {
                        SyncResult.Error("Сервер не вернул корректный код пары.")
                    }
                }
            } catch (_: JsonDataException) {
                SyncResult.Error("Неверный формат ответа сервера при создании пары.")
            } catch (_: EOFException) {
                SyncResult.Error("Сервер вернул пустой ответ при создании пары.")
            } catch (e: IOException) {
                SyncResult.Error(mapIoError(e, "Сервер на ПК недоступен. Проверьте подключение."))
            } catch (e: Exception) {
                SyncResult.Error("Ошибка создания пары: ${e.message ?: "неизвестная ошибка"}")
            }
        }

    suspend fun joinPair(rawBaseUrl: String, pairCode: String): SyncResult<JoinPairResponse> =
        withContext(Dispatchers.IO) {
            if (!isValidServerUrl(rawBaseUrl)) {
                return@withContext SyncResult.Error("Укажите корректный адрес сервера на ПК.")
            }
            val cleanCode = pairCode.trim().uppercase()
            if (!isValidPairCode(cleanCode)) {
                return@withContext SyncResult.Error("Код пары должен содержать от 4 до 16 латинских букв или цифр.")
            }
            val baseUrl = normalizeBaseUrl(rawBaseUrl)
            val json = moshi.adapter(JoinPairRequest::class.java).toJson(JoinPairRequest(cleanCode))
            val request = baseRequestBuilder("$baseUrl/api/pair/join")
                .post(json.toRequestBody(jsonMediaType))
                .build()
            try {
                httpClient.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) {
                        return@withContext SyncResult.Error(mapHttpError(response.code, "join"))
                    }
                    val body = response.body?.string().orEmpty()
                    val parsed = moshi.adapter(JoinPairResponse::class.java).fromJson(body)
                    if (parsed != null && isValidPairCode(parsed.pairCode) && parsed.partnerToken.isNotBlank()) {
                        SyncResult.Success(parsed.copy(pairCode = parsed.pairCode.trim().uppercase()))
                    } else if (parsed != null && parsed.pairCode.isNotBlank() && parsed.partnerToken.isBlank()) {
                        SyncResult.Error("Сервер не вернул partnerToken для чтения статуса.")
                    } else {
                        SyncResult.Error("Некорректный ответ сервера при входе в пару.")
                    }
                }
            } catch (_: JsonDataException) {
                SyncResult.Error("Неверный формат ответа сервера при входе в пару.")
            } catch (_: EOFException) {
                SyncResult.Error("Сервер вернул пустой ответ при входе в пару.")
            } catch (e: IOException) {
                SyncResult.Error(mapIoError(e, "Нет связи с сервером на ПК."))
            } catch (e: Exception) {
                SyncResult.Error("Ошибка подключения к паре: ${e.message ?: "неизвестная ошибка"}")
            }
        }

    suspend fun pushStatus(
        rawBaseUrl: String,
        pairCode: String,
        token: String,
        payload: PartnerStatusPayload,
    ): SyncResult<Unit> = withContext(Dispatchers.IO) {
        val cleanCode = pairCode.trim().uppercase()
        if (!isValidServerUrl(rawBaseUrl) || !isValidPairCode(cleanCode)) {
            return@withContext SyncResult.Error("Сервер или код пары не настроены.")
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
                    SyncResult.Error(mapHttpError(response.code, "push"))
                }
            }
        } catch (e: IOException) {
            SyncResult.Error(mapIoError(e, "Не удалось отправить статус на сервер ПК."))
        } catch (e: Exception) {
            SyncResult.Error("Ошибка синхронизации: ${e.message ?: "неизвестная ошибка"}")
        }
    }

    suspend fun fetchStatus(
        rawBaseUrl: String,
        pairCode: String,
        token: String,
    ): SyncResult<PartnerStatusPayload> = withContext(Dispatchers.IO) {
        val cleanCode = pairCode.trim().uppercase()
        if (!isValidServerUrl(rawBaseUrl) || !isValidPairCode(cleanCode)) {
            return@withContext SyncResult.Error("Укажите адрес сервера и корректный код пары.")
        }
        val baseUrl = normalizeBaseUrl(rawBaseUrl)
        val request = baseRequestBuilder("$baseUrl/api/pair/$cleanCode/status", token)
            .get()
            .build()
        try {
            httpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    return@withContext SyncResult.Error(mapHttpError(response.code, "fetch"))
                }
                val body = response.body?.string().orEmpty()
                val parsed = moshi.adapter(PartnerStatusPayload::class.java).fromJson(body)
                if (parsed != null) {
                    SyncResult.Success(parsed)
                } else {
                    SyncResult.Error("Не удалось прочитать ответ сервера.")
                }
            }
        } catch (_: JsonDataException) {
            SyncResult.Error("Неверный формат статуса, полученного от сервера.")
        } catch (_: EOFException) {
            SyncResult.Error("Сервер вернул пустой ответ статуса.")
        } catch (e: IOException) {
            SyncResult.Error(mapIoError(e, "Сервер на ПК сейчас недоступен."))
        } catch (e: Exception) {
            SyncResult.Error("Ошибка загрузки статуса: ${e.message ?: "неизвестная ошибка"}")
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
            .connectTimeout(6, TimeUnit.SECONDS)
            .readTimeout(8, TimeUnit.SECONDS)
            .writeTimeout(8, TimeUnit.SECONDS)
            .build()
    }
}
