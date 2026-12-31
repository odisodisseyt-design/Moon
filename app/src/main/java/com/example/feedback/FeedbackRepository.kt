package com.example.feedback

class FeedbackRepository(
    private val config: FeedbackConfig,
    private val apiClient: FeedbackApiClient,
    private val storage: FeedbackStorage,
    private val deviceInfoProvider: () -> String = { FeedbackValidator.buildDeviceInfo() },
    private val clockMillis: () -> Long = { System.currentTimeMillis() },
) {

    suspend fun loadPolicy(): PolicyLoadResult =
        apiClient.fetchPolicy(config.baseUrl, config.appId)

    suspend fun loadDraft(): FeedbackDraft = storage.loadDraft()

    suspend fun saveDraft(draft: FeedbackDraft) {
        storage.saveDraft(draft)
    }

    suspend fun clearDraft() {
        storage.clearDraft()
    }

    suspend fun getLastSubmittedAtMillis(): Long = storage.getLastSubmittedAtMillis()

    suspend fun submitFeedback(
        type: FeedbackType,
        message: String,
        senderName: String,
        maxMessageLength: Int,
    ): FeedbackSubmitResult {
        val validationError = FeedbackValidator.validateMessage(message, maxMessageLength)
        if (validationError != null) {
            return FeedbackSubmitResult.Rejected(httpCode = 400, messageRu = validationError)
        }

        val senderId = storage.getOrCreateSenderId()
        val request = FeedbackSubmitRequest(
            appId = config.appId,
            type = type.code,
            message = message.trim(),
            senderName = senderName.trim().take(120),
            senderId = senderId,
            appVersion = config.appVersion,
            deviceInfo = deviceInfoProvider(),
            attachmentCount = 0,
        )

        val result = apiClient.submitFeedback(config.baseUrl, request)
        when (result) {
            is FeedbackSubmitResult.Success -> {
                storage.clearDraft()
                storage.setLastSubmittedAtMillis(clockMillis())
            }
            is FeedbackSubmitResult.NetworkError -> {
                storage.saveDraft(
                    FeedbackDraft(
                        typeCode = type.code,
                        message = message,
                        senderName = senderName,
                    )
                )
            }
            is FeedbackSubmitResult.RateLimited,
            is FeedbackSubmitResult.Maintenance,
            is FeedbackSubmitResult.Rejected -> Unit
        }
        return result
    }
}
