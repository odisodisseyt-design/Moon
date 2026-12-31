package com.example.feedback

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class FeedbackBanner(
    val message: String,
    val isError: Boolean,
)

data class FeedbackUiState(
    val policy: FeedbackPolicy = FeedbackPolicy(),
    val isLoadingPolicy: Boolean = true,
    val policyWarning: String? = null,
    val selectedType: FeedbackType = FeedbackType.BUG,
    val message: String = "",
    val senderName: String = "",
    val validationError: String? = null,
    val isSubmitting: Boolean = false,
    val retryAfterRemainingSeconds: Long = 0L,
    val statusBanner: FeedbackBanner? = null,
    val lastSubmittedAtMillis: Long = 0L,
    val hasDraftSaved: Boolean = false,
)

class FeedbackViewModel(
    private val repository: FeedbackRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(FeedbackUiState())
    val uiState: StateFlow<FeedbackUiState> = _uiState.asStateFlow()

    private var userModifiedForm = false
    private var countdownJob: Job? = null

    init {
        loadInitialData()
    }

    private fun loadInitialData() {
        viewModelScope.launch {
            val draft = repository.loadDraft()
            val lastSubmitted = repository.getLastSubmittedAtMillis()
            _uiState.update { current ->
                val applyDraft = !userModifiedForm &&
                    current.message.isEmpty() &&
                    current.senderName.isEmpty() &&
                    (draft.message.isNotBlank() || draft.senderName.isNotBlank())
                val resolvedType = if (applyDraft) {
                    FeedbackType.fromCode(draft.typeCode)
                        ?.takeIf { it in current.policy.allowedTypes }
                        ?: current.policy.allowedTypes.firstOrNull()
                        ?: FeedbackType.BUG
                } else {
                    current.selectedType
                }
                current.copy(
                    selectedType = resolvedType,
                    message = if (applyDraft) draft.message else current.message,
                    senderName = if (applyDraft) draft.senderName else current.senderName,
                    lastSubmittedAtMillis = lastSubmitted,
                    hasDraftSaved = draft.message.isNotBlank() || draft.senderName.isNotBlank(),
                )
            }
        }
        refreshPolicy()
    }

    fun refreshPolicy() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoadingPolicy = true, policyWarning = null) }
            when (val result = repository.loadPolicy()) {
                is PolicyLoadResult.Success -> {
                    val policy = result.policy
                    _uiState.update { current ->
                        val validType = if (current.selectedType in policy.allowedTypes) {
                            current.selectedType
                        } else {
                            policy.allowedTypes.firstOrNull() ?: FeedbackType.BUG
                        }
                        val clampedMessage = FeedbackValidator.clampMessage(
                            current.message,
                            policy.maxMessageLength,
                        )
                        current.copy(
                            policy = policy,
                            isLoadingPolicy = false,
                            policyWarning = null,
                            selectedType = validType,
                            message = clampedMessage,
                        )
                    }
                }
                is PolicyLoadResult.Unavailable -> {
                    _uiState.update { current ->
                        current.copy(
                            isLoadingPolicy = false,
                            policyWarning = result.warningMessageRu,
                        )
                    }
                }
            }
        }
    }

    fun onTypeSelected(type: FeedbackType) {
        if (type !in _uiState.value.policy.allowedTypes) return
        userModifiedForm = true
        _uiState.update { it.copy(selectedType = type, statusBanner = null) }
    }

    fun onMessageChanged(newValue: String) {
        userModifiedForm = true
        val maxLen = _uiState.value.policy.maxMessageLength
        val clamped = FeedbackValidator.clampMessage(newValue, maxLen)
        _uiState.update {
            it.copy(
                message = clamped,
                validationError = null,
                statusBanner = null,
            )
        }
    }

    fun onSenderNameChanged(newValue: String) {
        userModifiedForm = true
        val clamped = if (newValue.length > 120) newValue.take(120) else newValue
        _uiState.update { it.copy(senderName = clamped, statusBanner = null) }
    }

    fun saveDraftManually() {
        val current = _uiState.value
        if (current.message.isBlank() && current.senderName.isBlank()) {
            _uiState.update {
                it.copy(
                    statusBanner = FeedbackBanner(
                        message = "Сначала введите текст обращения, чтобы сохранить черновик.",
                        isError = true,
                    )
                )
            }
            return
        }
        viewModelScope.launch {
            repository.saveDraft(
                FeedbackDraft(
                    typeCode = current.selectedType.code,
                    message = current.message,
                    senderName = current.senderName,
                )
            )
            _uiState.update {
                it.copy(
                    hasDraftSaved = true,
                    statusBanner = FeedbackBanner(
                        message = "Черновик сохранён на устройстве.",
                        isError = false,
                    ),
                )
            }
        }
    }

    fun submit() {
        val current = _uiState.value
        if (current.isSubmitting || current.retryAfterRemainingSeconds > 0L) return
        if (!current.policy.acceptingReports) return

        val validationError = FeedbackValidator.validateMessage(
            current.message,
            current.policy.maxMessageLength,
        )
        if (validationError != null) {
            _uiState.update { it.copy(validationError = validationError) }
            return
        }

        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isSubmitting = true,
                    validationError = null,
                    statusBanner = null,
                )
            }

            when (
                val result = repository.submitFeedback(
                    type = current.selectedType,
                    message = current.message,
                    senderName = current.senderName,
                    maxMessageLength = current.policy.maxMessageLength,
                )
            ) {
                is FeedbackSubmitResult.Success -> {
                    val lastSubmitted = repository.getLastSubmittedAtMillis()
                    _uiState.update {
                        it.copy(
                            isSubmitting = false,
                            message = "",
                            hasDraftSaved = false,
                            lastSubmittedAtMillis = lastSubmitted,
                            statusBanner = FeedbackBanner(
                                message = result.messageRu,
                                isError = false,
                            ),
                        )
                    }
                }

                is FeedbackSubmitResult.RateLimited -> {
                    repository.saveDraft(
                        FeedbackDraft(
                            typeCode = current.selectedType.code,
                            message = current.message,
                            senderName = current.senderName,
                        )
                    )
                    _uiState.update {
                        it.copy(
                            isSubmitting = false,
                            hasDraftSaved = true,
                            retryAfterRemainingSeconds = result.retryAfterSeconds,
                            statusBanner = FeedbackBanner(
                                message = result.messageRu,
                                isError = true,
                            ),
                        )
                    }
                    startRetryCountdown(result.retryAfterSeconds)
                }

                is FeedbackSubmitResult.Maintenance -> {
                    repository.saveDraft(
                        FeedbackDraft(
                            typeCode = current.selectedType.code,
                            message = current.message,
                            senderName = current.senderName,
                        )
                    )
                    _uiState.update {
                        it.copy(
                            isSubmitting = false,
                            hasDraftSaved = true,
                            policy = it.policy.copy(
                                acceptingReports = false,
                                maintenanceMessage = result.maintenanceMessageRu,
                            ),
                            statusBanner = FeedbackBanner(
                                message = result.maintenanceMessageRu,
                                isError = true,
                            ),
                        )
                    }
                }

                is FeedbackSubmitResult.Rejected -> {
                    _uiState.update {
                        it.copy(
                            isSubmitting = false,
                            statusBanner = FeedbackBanner(
                                message = result.messageRu,
                                isError = true,
                            ),
                        )
                    }
                }

                is FeedbackSubmitResult.NetworkError -> {
                    _uiState.update {
                        it.copy(
                            isSubmitting = false,
                            hasDraftSaved = true,
                            statusBanner = FeedbackBanner(
                                message = result.messageRu,
                                isError = true,
                            ),
                        )
                    }
                }
            }
        }
    }

    private fun startRetryCountdown(initialSeconds: Long) {
        countdownJob?.cancel()
        if (initialSeconds <= 0L) return
        countdownJob = viewModelScope.launch {
            var remaining = initialSeconds
            while (remaining > 0L) {
                delay(1000L)
                remaining--
                _uiState.update { it.copy(retryAfterRemainingSeconds = remaining) }
            }
        }
    }

    override fun onCleared() {
        countdownJob?.cancel()
        super.onCleared()
    }

    class Factory(
        context: Context,
        private val config: FeedbackConfig,
        private val apiClient: FeedbackApiClient = FeedbackApiClient(),
    ) : ViewModelProvider.Factory {
        private val appContext = context.applicationContext

        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            val storage = DataStoreFeedbackStorage(appContext)
            val repository = FeedbackRepository(
                config = config,
                apiClient = apiClient,
                storage = storage,
            )
            return FeedbackViewModel(repository) as T
        }
    }
}
