package com.example.feedback

import android.os.Build
import com.squareup.moshi.JsonClass

enum class FeedbackType(
    val code: String,
    val titleRu: String,
) {
    BUG(code = "bug", titleRu = "Баг"),
    FEATURE(code = "feature", titleRu = "Пожелание"),
    QUESTION(code = "question", titleRu = "Вопрос"),
    OTHER(code = "other", titleRu = "Прочее");

    companion object {
        fun fromCode(code: String?): FeedbackType? {
            val normalized = code?.trim()?.lowercase() ?: return null
            return entries.firstOrNull { it.code == normalized }
        }
    }
}

data class FeedbackConfig(
    val baseUrl: String,
    val appId: String,
    val appVersion: String,
)

@JsonClass(generateAdapter = true)
data class FeedbackPolicyDto(
    val acceptingReports: Boolean? = null,
    val maintenanceMessage: String? = null,
    val allowedTypes: List<String>? = null,
    val maxMessageLength: Int? = null,
    val cooldownMinutes: Int? = null,
)

@JsonClass(generateAdapter = true)
data class FeedbackSubmitRequest(
    val appId: String,
    val type: String,
    val message: String,
    val senderName: String,
    val senderId: String,
    val appVersion: String,
    val deviceInfo: String,
    val attachmentCount: Int = 0,
)

@JsonClass(generateAdapter = true)
data class FeedbackErrorDto(
    val error: String? = null,
    val message: String? = null,
    val maintenanceMessage: String? = null,
    val retryAfterSeconds: Long? = null,
)

data class FeedbackPolicy(
    val acceptingReports: Boolean = true,
    val maintenanceMessage: String = "",
    val allowedTypes: List<FeedbackType> = FeedbackType.entries,
    val maxMessageLength: Int = DEFAULT_MAX_MESSAGE_LENGTH,
    val cooldownMinutes: Int = 0,
) {
    companion object {
        const val DEFAULT_MAX_MESSAGE_LENGTH = 2000
    }
}

data class FeedbackDraft(
    val typeCode: String = FeedbackType.BUG.code,
    val message: String = "",
    val senderName: String = "",
)

sealed class PolicyLoadResult {
    data class Success(val policy: FeedbackPolicy) : PolicyLoadResult()
    data class Unavailable(val warningMessageRu: String) : PolicyLoadResult()
}

sealed class FeedbackSubmitResult {
    data class Success(
        val messageRu: String = "Спасибо! Обращение отправлено",
    ) : FeedbackSubmitResult()

    data class RateLimited(
        val messageRu: String,
        val retryAfterSeconds: Long,
    ) : FeedbackSubmitResult()

    data class Maintenance(
        val maintenanceMessageRu: String,
    ) : FeedbackSubmitResult()

    data class Rejected(
        val httpCode: Int,
        val messageRu: String,
    ) : FeedbackSubmitResult()

    data class NetworkError(
        val messageRu: String,
    ) : FeedbackSubmitResult()
}

object FeedbackValidator {
    fun validateMessage(message: String, maxLength: Int): String? {
        if (message.trim().isEmpty()) {
            return "Опишите ваш вопрос или проблему перед отправкой."
        }
        val effectiveMax = maxLength.coerceAtLeast(1)
        if (message.length > effectiveMax) {
            return "Сообщение слишком длинное: максимум $effectiveMax симв."
        }
        return null
    }

    fun clampMessage(input: String, maxLength: Int): String {
        val effectiveMax = maxLength.coerceAtLeast(1)
        return if (input.length > effectiveMax) input.take(effectiveMax) else input
    }

    fun buildDeviceInfo(
        manufacturer: String = Build.MANUFACTURER.orEmpty(),
        model: String = Build.MODEL.orEmpty(),
        androidRelease: String = Build.VERSION.RELEASE.orEmpty(),
    ): String {
        val devicePart = listOf(manufacturer.trim(), model.trim())
            .filter { it.isNotEmpty() }
            .joinToString(" ")
            .ifBlank { "Android" }
        val osPart = androidRelease.trim().ifBlank { "?" }
        return "$devicePart, Android $osPart"
    }
}
