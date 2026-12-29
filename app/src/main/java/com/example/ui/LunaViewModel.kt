package com.example.ui

import android.content.Context
import android.os.SystemClock
import android.content.Intent
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.AppContainer
import com.example.BuildConfig
import com.example.data.local.PartnerSnapshotEntity
import com.example.data.local.UserPreferences
import com.example.data.remote.ApkCacheManager
import com.example.data.remote.PartnerStatusPayload
import com.example.data.remote.ReleaseCheckOutcome
import com.example.data.remote.SyncResult
import com.example.data.remote.UpdateIntervalGuard
import com.example.domain.calculator.CycleCalculator
import com.example.domain.calculator.DayLogSnapshot
import com.example.domain.calculator.PeriodInterval
import com.example.domain.model.AppThemeMode
import com.example.domain.model.CalendarDayInfo
import com.example.domain.model.CycleAnalytics
import com.example.domain.model.CycleDate
import com.example.domain.model.CycleSummary
import com.example.domain.model.FlowIntensity
import com.example.domain.model.MoodOption
import com.example.domain.model.SymptomOption
import com.example.domain.model.UserRole
import com.example.domain.model.formatDaysCountRu
import com.example.notifications.LunaNotificationHelper
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File

data class TransientUiState(
    val calendarYear: Int = CycleDate.today().year,
    val calendarMonth: Int = CycleDate.today().month,
    val selectedCalendarDate: CycleDate = CycleDate.today(),
    val isDayLogSheetOpen: Boolean = false,
    val isPetCareSheetOpen: Boolean = false,
    val dayLogTargetDate: CycleDate = CycleDate.today(),
    val isPeriodStartPromptVisible: Boolean = false,
    val showPartnerPreviewInOwnerMode: Boolean = false,
    val isSyncingServer: Boolean = false,
    val syncStatusMessage: String = "",
    val syncStatusIsError: Boolean = false,
    val isCheckingUpdates: Boolean = false,
    val updateStatusMessage: String = "",
    val isDownloadingUpdate: Boolean = false,
    val updateDownloadProgress: Int = 0,
)

data class LunaUiState(
    val isLoaded: Boolean = false,
    val preferences: UserPreferences = UserPreferences(),
    val summary: CycleSummary = CycleCalculator.calculateSummary(UserPreferences().cycleSettings),
    val periods: List<PeriodInterval> = emptyList(),
    val logsByEpochDay: Map<Long, DayLogSnapshot> = emptyMap(),
    val todayLog: DayLogSnapshot? = null,
    val selectedDayLog: DayLogSnapshot? = null,
    val calendarDays: List<CalendarDayInfo> = emptyList(),
    val analytics: CycleAnalytics = CycleCalculator.calculateAnalytics(
        UserPreferences().cycleSettings,
        emptyList(),
        emptyList(),
    ),
    val partnerSnapshot: PartnerSnapshotEntity? = null,
    val transient: TransientUiState = TransientUiState(),
) {
    val hasAvailableUpdate: Boolean
        get() = preferences.availableVersionTag.isNotBlank() &&
            preferences.availableVersionTag != preferences.dismissedReleaseTag
}

class LunaViewModel(
    private val appContext: Context,
    private val container: AppContainer,
) : ViewModel() {

    private val transientState = MutableStateFlow(TransientUiState())

    val uiState: StateFlow<LunaUiState> = combine(
        container.preferencesRepository.preferencesFlow,
        container.cycleRepository.periodsFlow,
        container.cycleRepository.logsFlow,
        container.cycleRepository.partnerSnapshotFlow,
        transientState,
    ) { prefs, periods, logs, partnerSnapshot, transient ->
        val today = CycleDate.today()
        val summary = CycleCalculator.calculateSummary(prefs.cycleSettings, periods, today)
        val calendarDays = CycleCalculator.buildMonthGrid(
            year = transient.calendarYear,
            month = transient.calendarMonth,
            settings = prefs.cycleSettings,
            confirmedIntervals = periods,
            logsByEpochDay = logs,
            today = today,
        )
        val analytics = CycleCalculator.calculateAnalytics(
            settings = prefs.cycleSettings,
            confirmedIntervals = periods,
            logs = logs.values.toList(),
        )
        LunaUiState(
            isLoaded = true,
            preferences = prefs,
            summary = summary,
            periods = periods,
            logsByEpochDay = logs,
            todayLog = logs[today.toEpochDay()],
            selectedDayLog = logs[transient.selectedCalendarDate.toEpochDay()],
            calendarDays = calendarDays,
            analytics = analytics,
            partnerSnapshot = partnerSnapshot,
            transient = transient,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = LunaUiState(),
    )

    init {
        runStartupBackgroundChecks()
        startAutoSyncLoop()
    }

    private fun startAutoSyncLoop() {
        viewModelScope.launch {
            while (true) {
                kotlinx.coroutines.delay(20_000L)
                val prefs = container.preferencesRepository.getSnapshot()
                if (prefs.serverBaseUrl.isBlank() || prefs.pairCode.isBlank()) continue
                if (transientState.value.isSyncingServer) continue
                when (prefs.userRole) {
                    UserRole.PARTNER -> fetchPartnerStatusFromServer(showUiFeedback = false)
                    UserRole.OWNER -> pushOwnerStatusIfConfigured(showUiFeedback = false)
                }
            }
        }
    }

    private fun runStartupBackgroundChecks() {
        viewModelScope.launch {
            val prefs = container.preferencesRepository.getSnapshot()
            if (prefs.silentUpdatesEnabled) {
                val nowElapsed = SystemClock.elapsedRealtime()
                val nowWall = System.currentTimeMillis()
                if (UpdateIntervalGuard.shouldCheckNow(
                        lastElapsedMs = prefs.lastUpdateCheckElapsedMs,
                        currentElapsedMs = nowElapsed,
                        lastWallMs = prefs.lastUpdateCheckWallMs,
                        currentWallMs = nowWall,
                    )
                ) {
                    performGitHubCheck(prefs, showFeedback = false)
                }
            }
            if (prefs.isOnboarded &&
                prefs.userRole == UserRole.PARTNER &&
                prefs.serverBaseUrl.isNotBlank() &&
                prefs.pairCode.isNotBlank()
            ) {
                fetchPartnerStatusFromServer()
            }
        }
    }

    fun completeOnboarding(
        role: UserRole,
        cycleLength: Int,
        periodLength: Int,
        lastPeriodStartEpochDay: Long,
        ownerName: String,
    ) {
        viewModelScope.launch {
            container.preferencesRepository.completeOnboarding(
                role = role,
                cycleLength = cycleLength,
                periodLength = periodLength,
                lastPeriodStartEpochDay = lastPeriodStartEpochDay,
                ownerName = ownerName,
            )
            if (role == UserRole.OWNER) {
                container.cycleRepository.seedInitialPeriodIfNeeded(lastPeriodStartEpochDay, periodLength)
            }
        }
    }

    fun onPeriodMainButtonClicked() {
        val state = uiState.value
        if (state.summary.isPeriodActiveToday) {
            viewModelScope.launch {
                container.cycleRepository.endPeriodToday()
                container.preferencesRepository.updateLastSentPeriodAlertAt(0L)
                pushOwnerStatusIfConfigured(overridePeriodAlertAtMillis = 0L)
            }
        } else {
            val prefs = state.preferences
            val hasPartner = prefs.pairCode.isNotBlank() && prefs.serverBaseUrl.isNotBlank()
            if (hasPartner && prefs.notifyPartnerOnStart) {
                transientState.update { it.copy(isPeriodStartPromptVisible = true) }
            } else {
                confirmPeriodStarted(sendPartnerAlert = false)
            }
        }
    }

    fun dismissPeriodStartPrompt() {
        transientState.update { it.copy(isPeriodStartPromptVisible = false) }
    }

    fun confirmPeriodStarted(sendPartnerAlert: Boolean) {
        transientState.update { it.copy(isPeriodStartPromptVisible = false) }
        viewModelScope.launch {
            container.cycleRepository.startPeriodToday()
            val alertAt = if (sendPartnerAlert) System.currentTimeMillis() else null
            if (alertAt != null) {
                container.preferencesRepository.updateLastSentPeriodAlertAt(alertAt)
            }
            pushOwnerStatusIfConfigured(overridePeriodAlertAtMillis = alertAt)
        }
    }

    fun openDayLogSheet(date: CycleDate = CycleDate.today()) {
        transientState.update {
            it.copy(
                isDayLogSheetOpen = true,
                dayLogTargetDate = date,
            )
        }
    }

    fun closeDayLogSheet() {
        transientState.update { it.copy(isDayLogSheetOpen = false) }
    }

    fun openPetCareSheet() {
        transientState.update { it.copy(isPetCareSheetOpen = true) }
    }

    fun closePetCareSheet() {
        transientState.update { it.copy(isPetCareSheetOpen = false) }
    }

    fun updatePetPreferences(name: String, accessoryCode: String) {
        viewModelScope.launch {
            container.preferencesRepository.updatePetPreferences(name, accessoryCode)
        }
    }

    fun saveDayLog(
        date: CycleDate,
        moods: List<MoodOption>,
        symptoms: List<SymptomOption>,
        note: String,
        isPeriodDay: Boolean,
        flowIntensity: FlowIntensity = FlowIntensity.NONE,
        waterGlasses: Int = 0,
        sleepHours: Int = 0,
        basalTempCelsius: Float? = null,
    ) {
        viewModelScope.launch {
            val currentLog = uiState.value.logsByEpochDay[date.toEpochDay()]
            val wasPeriod = currentLog?.isPeriodDay == true ||
                uiState.value.periods.any { date.toEpochDay() in it.startEpochDay..it.endEpochDay }
            if (isPeriodDay != wasPeriod) {
                container.cycleRepository.togglePeriodDay(date)
            }
            container.cycleRepository.saveDayMoodAndSymptoms(
                date = date,
                moods = moods,
                symptoms = symptoms,
                note = note,
                flowIntensity = flowIntensity,
                waterGlasses = waterGlasses,
                sleepHours = sleepHours,
                basalTempCelsius = basalTempCelsius,
            )
            transientState.update { it.copy(isDayLogSheetOpen = false) }
            pushOwnerStatusIfConfigured()
        }
    }

    fun adjustTodayWater(delta: Int) {
        viewModelScope.launch {
            container.cycleRepository.incrementTodayWater(delta)
        }
    }

    fun markPeriodStartOnSelectedDay() {
        val target = transientState.value.selectedCalendarDate
        viewModelScope.launch {
            container.cycleRepository.markPeriodStartOnDate(target)
            pushOwnerStatusIfConfigured()
        }
    }

    fun buildShareableCycleReport(): String {
        val state = uiState.value
        val analytics = state.analytics
        val summary = state.summary
        return buildString {
            appendLine("Отчёт цикла — приложение «Луна»")
            appendLine("Дата формирования: ${summary.today.formatShortRu()}")
            appendLine("Текущий день цикла: ${summary.cycleDay} из ${summary.cycleLength} (${summary.currentPhase.titleRu})")
            appendLine("Средняя длина цикла: ${formatDaysCountRu(analytics.averageCycleLength)}")
            appendLine("Средняя длительность менструации: ${formatDaysCountRu(analytics.averagePeriodLength)}")
            appendLine("Регулярность: ${analytics.regularity.titleRu}")
            if (analytics.minCycleLength != null && analytics.maxCycleLength != null) {
                appendLine("Диапазон циклов: ${analytics.minCycleLength}–${analytics.maxCycleLength} дн.")
            }
            if (analytics.history.isNotEmpty()) {
                appendLine()
                appendLine("Последние циклы:")
                analytics.history.forEach { item ->
                    val cycleLen = item.cycleLengthDays?.let { ", цикл $it дн." } ?: ""
                    appendLine("• ${item.startDate.formatShortRu()} — ${item.endDate.formatShortRu()} (${item.periodLengthDays} дн.$cycleLen)")
                }
            }
            if (analytics.topSymptoms.isNotEmpty()) {
                appendLine()
                appendLine("Частые ощущения: ${analytics.topSymptoms.joinToString(", ") { "${it.first.titleRu} (${it.second})" }}")
            }
        }.trim()
    }

    fun selectCalendarDay(date: CycleDate) {
        transientState.update {
            it.copy(
                selectedCalendarDate = date,
                calendarYear = date.year,
                calendarMonth = date.month,
            )
        }
    }

    fun changeCalendarMonth(delta: Int) {
        transientState.update { state ->
            var year = state.calendarYear
            var month = state.calendarMonth + delta
            while (month > 12) {
                month -= 12
                year += 1
            }
            while (month < 1) {
                month += 12
                year -= 1
            }
            state.copy(calendarYear = year, calendarMonth = month)
        }
    }

    fun jumpCalendarToToday() {
        val today = CycleDate.today()
        transientState.update {
            it.copy(
                calendarYear = today.year,
                calendarMonth = today.month,
                selectedCalendarDate = today,
            )
        }
    }

    fun togglePeriodOnSelectedDay() {
        val target = transientState.value.selectedCalendarDate
        viewModelScope.launch {
            container.cycleRepository.togglePeriodDay(target)
            pushOwnerStatusIfConfigured()
        }
    }

    fun updateCycleSettings(cycleLength: Int, periodLength: Int, lastPeriodStartEpochDay: Long) {
        viewModelScope.launch {
            container.preferencesRepository.updateCycleSettings(
                cycleLength = cycleLength,
                periodLength = periodLength,
                lastPeriodStartEpochDay = lastPeriodStartEpochDay,
            )
            pushOwnerStatusIfConfigured()
        }
    }

    fun updateThemeMode(mode: AppThemeMode) {
        viewModelScope.launch {
            container.preferencesRepository.updateThemeMode(mode)
        }
    }

    fun updateUserRole(role: UserRole) {
        viewModelScope.launch {
            container.preferencesRepository.updateUserRole(role)
        }
    }

    fun togglePartnerPreviewInOwnerMode(show: Boolean) {
        transientState.update { it.copy(showPartnerPreviewInOwnerMode = show) }
    }

    fun updateNotificationSettings(
        notifyBeforePeriod: Boolean,
        notifyBeforeDays: Int,
        notifyOnPeriodDay: Boolean,
        notifyOnOvulation: Boolean,
        notifyPartnerAlerts: Boolean,
        hour: Int,
        minute: Int,
    ) {
        viewModelScope.launch {
            container.preferencesRepository.updateNotificationSettings(
                notifyBeforePeriod = notifyBeforePeriod,
                notifyBeforeDays = notifyBeforeDays,
                notifyOnPeriodDay = notifyOnPeriodDay,
                notifyOnOvulation = notifyOnOvulation,
                notifyPartnerAlerts = notifyPartnerAlerts,
                hour = hour,
                minute = minute,
            )
        }
    }

    fun sendTestNotification() {
        val summary = uiState.value.summary
        val title = if (summary.daysUntilNextPeriod <= 1) {
            "По графику завтра начнётся менструация"
        } else {
            "Напоминание «Луна»: день цикла ${summary.cycleDay}"
        }
        LunaNotificationHelper.showCycleReminder(
            appContext,
            title,
            "До следующей менструации ${summary.daysUntilNextPeriod} дн. (${summary.nextPeriodDate.formatDayMonthRu()}).",
        )
    }

    fun saveOwnerName(ownerName: String) {
        val clean = ownerName.trim().take(30)
        if (clean.isEmpty()) {
            transientState.update {
                it.copy(syncStatusMessage = "Имя не может быть пустым.", syncStatusIsError = true)
            }
            return
        }
        viewModelScope.launch {
            container.preferencesRepository.updateOwnerName(clean)
            pushOwnerStatusIfConfigured()
            transientState.update {
                it.copy(syncStatusMessage = "Имя сохранено: $clean", syncStatusIsError = false)
            }
        }
    }

    fun updatePartnerSharingSettings(
        ownerName: String,
        sharePhase: Boolean,
        shareMoods: Boolean,
        notifyPartnerOnStart: Boolean,
    ) {
        viewModelScope.launch {
            container.preferencesRepository.updatePartnerSharingSettings(
                ownerName = ownerName,
                sharePhase = sharePhase,
                shareMoods = shareMoods,
                notifyPartnerOnStart = notifyPartnerOnStart,
            )
            pushOwnerStatusIfConfigured()
        }
    }

    fun checkServerHealth(serverUrl: String) {
        viewModelScope.launch {
            transientState.update {
                it.copy(isSyncingServer = true, syncStatusMessage = "", syncStatusIsError = false)
            }
            when (val res = container.partnerSyncClient.checkHealth(serverUrl)) {
                is SyncResult.Success -> {
                    val existing = container.preferencesRepository.getSnapshot()
                    container.preferencesRepository.updateServerConnection(
                        serverBaseUrl = serverUrl,
                        pairCode = existing.pairCode,
                        ownerPairToken = existing.ownerPairToken,
                        partnerPairToken = existing.partnerPairToken,
                    )
                    transientState.update {
                        it.copy(
                            isSyncingServer = false,
                            syncStatusMessage = "Сервер на ПК успешно отвечает.",
                            syncStatusIsError = false,
                        )
                    }
                }
                is SyncResult.Error -> {
                    transientState.update {
                        it.copy(
                            isSyncingServer = false,
                            syncStatusMessage = res.messageRu,
                            syncStatusIsError = true,
                        )
                    }
                }
            }
        }
    }

    fun createPairOnServer(serverUrl: String, ownerName: String) {
        val cleanOwnerName = ownerName.trim().ifBlank { "Любимая" }
        viewModelScope.launch {
            transientState.update {
                it.copy(isSyncingServer = true, syncStatusMessage = "", syncStatusIsError = false)
            }
            when (val res = container.partnerSyncClient.createPair(serverUrl, cleanOwnerName)) {
                is SyncResult.Success -> {
                    container.preferencesRepository.updateOwnerName(cleanOwnerName)
                    container.preferencesRepository.updateServerConnection(
                        serverBaseUrl = serverUrl,
                        pairCode = res.data.pairCode,
                        ownerPairToken = res.data.ownerToken,
                        partnerPairToken = container.preferencesRepository.getSnapshot().partnerPairToken,
                    )
                    container.preferencesRepository.updateLastSentPeriodAlertAt(0L)
                    pushOwnerStatusIfConfigured(overridePeriodAlertAtMillis = 0L)
                    transientState.update {
                        it.copy(
                            isSyncingServer = false,
                            syncStatusMessage = "Код пары создан: ${res.data.pairCode}",
                            syncStatusIsError = false,
                        )
                    }
                }
                is SyncResult.Error -> {
                    transientState.update {
                        it.copy(
                            isSyncingServer = false,
                            syncStatusMessage = res.messageRu,
                            syncStatusIsError = true,
                        )
                    }
                }
            }
        }
    }

    fun joinPairOnServer(serverUrl: String, pairCode: String) {
        viewModelScope.launch {
            transientState.update {
                it.copy(isSyncingServer = true, syncStatusMessage = "", syncStatusIsError = false)
            }
            when (val res = container.partnerSyncClient.joinPair(serverUrl, pairCode)) {
                is SyncResult.Success -> {
                    container.preferencesRepository.updateServerConnection(
                        serverBaseUrl = serverUrl,
                        pairCode = res.data.pairCode,
                        ownerPairToken = container.preferencesRepository.getSnapshot().ownerPairToken,
                        partnerPairToken = res.data.partnerToken,
                    )
                    res.data.status?.let { payload ->
                        saveSyncedPartnerSnapshot(res.data.pairCode, payload, fireAlert = false)
                    }
                    transientState.update {
                        it.copy(
                            isSyncingServer = false,
                            syncStatusMessage = "Подключено к паре ${res.data.pairCode}.",
                            syncStatusIsError = false,
                        )
                    }
                }
                is SyncResult.Error -> {
                    transientState.update {
                        it.copy(
                            isSyncingServer = false,
                            syncStatusMessage = res.messageRu,
                            syncStatusIsError = true,
                        )
                    }
                }
            }
        }
    }

    fun syncPartnerManually() {
        viewModelScope.launch {
            val prefs = container.preferencesRepository.getSnapshot()
            if (prefs.userRole == UserRole.OWNER) {
                pushOwnerStatusIfConfigured(showUiFeedback = true)
            } else {
                fetchPartnerStatusFromServer(showUiFeedback = true)
            }
        }
    }

    fun disconnectPair() {
        viewModelScope.launch {
            val prefs = container.preferencesRepository.getSnapshot()
            container.preferencesRepository.updateServerConnection(
                serverBaseUrl = prefs.serverBaseUrl,
                pairCode = "",
                ownerPairToken = "",
                partnerPairToken = "",
            )
            container.preferencesRepository.updateLastSentPeriodAlertAt(0L)
            container.cycleRepository.clearPartnerSnapshot()
            transientState.update {
                it.copy(syncStatusMessage = "Связь с парой отключена.", syncStatusIsError = false)
            }
        }
    }

    fun buildCurrentPartnerPayload(periodAlertAtMillis: Long = 0L): PartnerStatusPayload {
        val state = uiState.value
        val prefs = state.preferences
        val summary = state.summary
        val todayLog = state.todayLog
        return PartnerStatusPayload(
            ownerName = prefs.ownerName.ifBlank { "Любимая" },
            cycleDay = if (prefs.sharePhaseWithPartner) summary.cycleDay else 0,
            cycleLength = summary.cycleLength,
            periodLength = summary.periodLength,
            phaseName = if (prefs.sharePhaseWithPartner) summary.currentPhase.titleRu else "Личный статус",
            daysUntilNextPeriod = if (prefs.sharePhaseWithPartner) summary.daysUntilNextPeriod else -1,
            daysUntilOvulation = if (prefs.sharePhaseWithPartner) summary.daysUntilOvulation else -1,
            nextPeriodDateLabel = if (prefs.sharePhaseWithPartner) summary.nextPeriodDate.formatShortRu() else "",
            moods = if (prefs.shareMoodsWithPartner) todayLog?.moods?.map { it.code }.orEmpty() else emptyList(),
            symptoms = if (prefs.shareMoodsWithPartner) todayLog?.symptoms?.map { it.code }.orEmpty() else emptyList(),
            note = if (prefs.shareMoodsWithPartner) todayLog?.note.orEmpty() else "",
            lastPeriodAlertAtMillis = periodAlertAtMillis,
            updatedAtMillis = System.currentTimeMillis(),
        )
    }

    private suspend fun buildFreshPartnerPayload(
        prefs: UserPreferences,
        periodAlertAtMillis: Long,
    ): PartnerStatusPayload {
        val today = CycleDate.today()
        val periods = container.cycleRepository.periodsFlow.first()
        val logs = container.cycleRepository.logsFlow.first()
        val summary = CycleCalculator.calculateSummary(prefs.cycleSettings, periods, today)
        val todayLog = logs[today.toEpochDay()]
        return PartnerStatusPayload(
            ownerName = prefs.ownerName.ifBlank { "Любимая" },
            cycleDay = if (prefs.sharePhaseWithPartner) summary.cycleDay else 0,
            cycleLength = summary.cycleLength,
            periodLength = summary.periodLength,
            phaseName = if (prefs.sharePhaseWithPartner) summary.currentPhase.titleRu else "Личный статус",
            daysUntilNextPeriod = if (prefs.sharePhaseWithPartner) summary.daysUntilNextPeriod else -1,
            daysUntilOvulation = if (prefs.sharePhaseWithPartner) summary.daysUntilOvulation else -1,
            nextPeriodDateLabel = if (prefs.sharePhaseWithPartner) summary.nextPeriodDate.formatShortRu() else "",
            moods = if (prefs.shareMoodsWithPartner) todayLog?.moods?.map { it.code }.orEmpty() else emptyList(),
            symptoms = if (prefs.shareMoodsWithPartner) todayLog?.symptoms?.map { it.code }.orEmpty() else emptyList(),
            note = if (prefs.shareMoodsWithPartner) todayLog?.note.orEmpty() else "",
            lastPeriodAlertAtMillis = periodAlertAtMillis,
            updatedAtMillis = System.currentTimeMillis(),
        )
    }

    private suspend fun pushOwnerStatusIfConfigured(
        overridePeriodAlertAtMillis: Long? = null,
        showUiFeedback: Boolean = false,
    ) {
        val prefs = container.preferencesRepository.getSnapshot()
        if (prefs.userRole != UserRole.OWNER ||
            prefs.serverBaseUrl.isBlank() ||
            prefs.pairCode.isBlank()
        ) {
            if (showUiFeedback) {
                transientState.update {
                    it.copy(
                        syncStatusMessage = "Укажите адрес сервера на ПК и создайте код пары.",
                        syncStatusIsError = true,
                    )
                }
            }
            return
        }
        if (prefs.ownerPairToken.isBlank()) {
            if (showUiFeedback) {
                transientState.update {
                    it.copy(
                        syncStatusMessage = "Токен владельца потерян. Нажмите «Отключить», затем создайте новый код пары.",
                        syncStatusIsError = true,
                    )
                }
            }
            return
        }
        if (showUiFeedback) {
            transientState.update { it.copy(isSyncingServer = true, syncStatusMessage = "") }
        }
        val effectiveAlertAt = overridePeriodAlertAtMillis ?: prefs.lastSentPeriodAlertAtMillis
        val payload = buildFreshPartnerPayload(prefs, effectiveAlertAt)
        when (val res = container.partnerSyncClient.pushStatus(
            prefs.serverBaseUrl,
            prefs.pairCode,
            prefs.ownerPairToken,
            payload,
        )) {
            is SyncResult.Success -> {
                container.preferencesRepository.markPartnerAlertHandled(0L, System.currentTimeMillis())
                if (showUiFeedback) {
                    transientState.update {
                        it.copy(
                            isSyncingServer = false,
                            syncStatusMessage = "Статус передан на сервер ПК.",
                            syncStatusIsError = false,
                        )
                    }
                }
            }
            is SyncResult.Error -> {
                if (showUiFeedback) {
                    transientState.update {
                        it.copy(
                            isSyncingServer = false,
                            syncStatusMessage = res.messageRu,
                            syncStatusIsError = true,
                        )
                    }
                }
            }
        }
    }

    private suspend fun fetchPartnerStatusFromServer(showUiFeedback: Boolean = false) {
        val prefs = container.preferencesRepository.getSnapshot()
        if (prefs.serverBaseUrl.isBlank() || prefs.pairCode.isBlank()) {
            if (showUiFeedback) {
                transientState.update {
                    it.copy(
                        syncStatusMessage = "Введите адрес сервера и код пары.",
                        syncStatusIsError = true,
                    )
                }
            }
            return
        }
        if (showUiFeedback) {
            transientState.update { it.copy(isSyncingServer = true, syncStatusMessage = "") }
        }
        val token = if (prefs.userRole == UserRole.PARTNER) prefs.partnerPairToken else prefs.ownerPairToken
        when (val res = container.partnerSyncClient.fetchStatus(
            prefs.serverBaseUrl,
            prefs.pairCode,
            token,
        )) {
            is SyncResult.Success -> {
                saveSyncedPartnerSnapshot(prefs.pairCode, res.data, fireAlert = prefs.notifyPartnerAlerts)
                if (showUiFeedback) {
                    transientState.update {
                        it.copy(
                            isSyncingServer = false,
                            syncStatusMessage = "Состояние партнёрши обновлено.",
                            syncStatusIsError = false,
                        )
                    }
                }
            }
            is SyncResult.Error -> {
                if (showUiFeedback) {
                    transientState.update {
                        it.copy(
                            isSyncingServer = false,
                            syncStatusMessage = res.messageRu,
                            syncStatusIsError = true,
                        )
                    }
                }
            }
        }
    }

    private suspend fun saveSyncedPartnerSnapshot(
        pairCode: String,
        payload: PartnerStatusPayload,
        fireAlert: Boolean,
    ) {
        val prefs = container.preferencesRepository.getSnapshot()
        container.cycleRepository.savePartnerSnapshot(
            PartnerSnapshotEntity(
                pairCode = pairCode,
                ownerName = payload.ownerName,
                cycleDay = payload.cycleDay,
                cycleLength = payload.cycleLength,
                periodLength = payload.periodLength,
                phaseName = payload.phaseName,
                daysUntilNextPeriod = payload.daysUntilNextPeriod,
                daysUntilOvulation = payload.daysUntilOvulation,
                nextPeriodDateLabel = payload.nextPeriodDateLabel,
                moodCodesCsv = payload.moods.joinToString(","),
                symptomCodesCsv = payload.symptoms.joinToString(","),
                note = payload.note,
                lastPeriodAlertAtMillis = payload.lastPeriodAlertAtMillis,
                syncedAtMillis = System.currentTimeMillis(),
            )
        )
        if (fireAlert &&
            payload.lastPeriodAlertAtMillis > prefs.lastHandledPartnerAlertAt &&
            payload.lastPeriodAlertAtMillis > 0L
        ) {
            LunaNotificationHelper.showPartnerPeriodAlert(appContext, payload.ownerName)
        }
        container.preferencesRepository.markPartnerAlertHandled(
            alertAtMillis = payload.lastPeriodAlertAtMillis,
            syncedAtMillis = System.currentTimeMillis(),
        )
    }

    fun setSilentUpdatesEnabled(enabled: Boolean) {
        viewModelScope.launch {
            container.preferencesRepository.setSilentUpdatesEnabled(enabled)
        }
    }

    fun checkUpdatesManually() {
        viewModelScope.launch {
            val prefs = container.preferencesRepository.getSnapshot()
            performGitHubCheck(prefs, showFeedback = true)
        }
    }

    fun dismissAvailableUpdate() {
        viewModelScope.launch {
            val tag = uiState.value.preferences.availableVersionTag
            if (tag.isNotBlank()) {
                container.preferencesRepository.dismissReleaseTag(tag)
            }
            ApkCacheManager.clearCachedApks(File(appContext.cacheDir, "updates"))
            transientState.update { it.copy(updateStatusMessage = "Уведомление об обновлении скрыто.") }
        }
    }

    private suspend fun performGitHubCheck(prefs: UserPreferences, showFeedback: Boolean) {
        if (showFeedback) {
            transientState.update { it.copy(isCheckingUpdates = true, updateStatusMessage = "") }
        }
        val outcome = container.gitHubReleaseChecker.checkLatestRelease(
            repo = BuildConfig.GITHUB_UPDATE_REPO,
            currentVersion = BuildConfig.VERSION_NAME,
            dismissedTag = if (showFeedback) "" else prefs.dismissedReleaseTag,
            previousEtag = if (showFeedback) "" else prefs.updateEtag,
        )
        val nowElapsed = SystemClock.elapsedRealtime()
        val nowWall = System.currentTimeMillis()
        when (outcome) {
            is ReleaseCheckOutcome.UpdateAvailable -> {
                container.preferencesRepository.saveUpdateCheckResult(
                    elapsedMs = nowElapsed,
                    wallMs = nowWall,
                    etag = outcome.etag,
                    availableTag = outcome.tagName,
                    releaseUrl = outcome.htmlUrl,
                    assetUrl = outcome.apkAssetUrl,
                    assetSize = outcome.apkSizeBytes,
                    releaseNotes = outcome.releaseNotes,
                )
                if (showFeedback) {
                    transientState.update {
                        it.copy(
                            isCheckingUpdates = false,
                            updateStatusMessage = "Найдена новая версия ${outcome.tagName}.",
                        )
                    }
                }
            }
            is ReleaseCheckOutcome.UpToDate -> {
                container.preferencesRepository.saveUpdateCheckResult(
                    elapsedMs = nowElapsed,
                    wallMs = nowWall,
                    etag = outcome.etag,
                    availableTag = "",
                    releaseUrl = "",
                    assetUrl = "",
                    assetSize = 0L,
                    releaseNotes = "",
                )
                if (showFeedback) {
                    transientState.update {
                        it.copy(
                            isCheckingUpdates = false,
                            updateStatusMessage = "Установлена актуальная версия.",
                        )
                    }
                }
            }
            is ReleaseCheckOutcome.NotModified -> {
                container.preferencesRepository.saveUpdateCheckResult(
                    elapsedMs = nowElapsed,
                    wallMs = nowWall,
                    etag = prefs.updateEtag,
                    availableTag = prefs.availableVersionTag,
                    releaseUrl = prefs.availableReleaseUrl,
                    assetUrl = prefs.availableAssetUrl,
                    assetSize = prefs.availableAssetSize,
                    releaseNotes = prefs.availableReleaseNotes,
                )
                if (showFeedback) {
                    transientState.update {
                        it.copy(isCheckingUpdates = false, updateStatusMessage = "Изменений нет.")
                    }
                }
            }
            is ReleaseCheckOutcome.Dismissed -> {
                if (showFeedback) {
                    transientState.update {
                        it.copy(isCheckingUpdates = false, updateStatusMessage = "Версия скрыта пользователем.")
                    }
                }
            }
            is ReleaseCheckOutcome.InvalidOrError -> {
                if (showFeedback) {
                    transientState.update {
                        it.copy(isCheckingUpdates = false, updateStatusMessage = outcome.messageRu)
                    }
                }
            }
        }
    }

    fun downloadAndInstallUpdate() {
        val prefs = uiState.value.preferences
        val assetUrl = prefs.availableAssetUrl
        val versionTag = prefs.availableVersionTag.ifBlank { "update" }
        if (assetUrl.isBlank() || !com.example.data.remote.GitHubDomainPolicy.isAllowedHttpsUrl(assetUrl)) {
            transientState.update { it.copy(updateStatusMessage = "Нет ссылки на APK для скачивания.") }
            return
        }
        if (transientState.value.isDownloadingUpdate) return
        viewModelScope.launch {
            transientState.update { it.copy(isDownloadingUpdate = true, updateDownloadProgress = 0, updateStatusMessage = "Скачивание обновления...") }
            val updatesDir = File(appContext.cacheDir, "updates")
            val safeName = "luna-${versionTag.replace(Regex("[^A-Za-z0-9._-]"), "_")}.apk"
            val target = File(updatesDir, safeName)
            try {
                if (!updatesDir.exists()) updatesDir.mkdirs()
                // remove old apks
                updatesDir.listFiles()?.forEach { if (it.isFile && it.name.endsWith(".apk") && it.name != safeName) it.delete() }
                val ok = ApkCacheManager.writeValidatedTempAndRename(updatesDir, safeName, prefs.availableAssetSize) { tmp ->
                    val client = com.example.data.remote.PartnerSyncClient.defaultHttpClient()
                    val req = okhttp3.Request.Builder()
                        .url(assetUrl)
                        .header("Accept", "application/octet-stream")
                        .header("User-Agent", "LunaCycleApp/${BuildConfig.VERSION_NAME}")
                        .build()
                    client.newCall(req).execute().use { resp ->
                        if (!resp.isSuccessful) throw java.io.IOException("HTTP ${resp.code}")
                        val body = resp.body ?: throw java.io.IOException("empty body")
                        val total = body.contentLength()
                        tmp.outputStream().use { out ->
                            val buf = ByteArray(8 * 1024)
                            var readTotal = 0L
                            var n: Int
                            val src = body.byteStream()
                            while (src.read(buf).also { n = it } != -1) {
                                out.write(buf, 0, n)
                                readTotal += n
                                if (total > 0L) {
                                    val pct = ((readTotal * 100) / total).toInt().coerceIn(0, 100)
                                    transientState.update { it.copy(updateDownloadProgress = pct) }
                                }
                            }
                            out.flush()
                        }
                    }
                }
                if (!ok || !target.exists()) {
                    transientState.update { it.copy(isDownloadingUpdate = false, updateStatusMessage = "Не удалось скачать APK. Попробуйте ещё раз.") }
                    return@launch
                }
                transientState.update { it.copy(isDownloadingUpdate = false, updateDownloadProgress = 100, updateStatusMessage = "APK скачан, открываю установку...") }
                launchInstall(target)
            } catch (e: Exception) {
                transientState.update { it.copy(isDownloadingUpdate = false, updateStatusMessage = "Ошибка скачивания: ${e.message ?: \"неизвестно\"}") }
            }
        }
    }

    private fun launchInstall(apkFile: File) {
        try {
            val uri = androidx.core.content.FileProvider.getUriForFile(
                appContext,
                "${appContext.packageName}.fileprovider",
                apkFile,
            )
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            // On Android O+ ensure unknown sources allowed for this app
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
                val canInstall = appContext.packageManager.canRequestPackageInstalls()
                if (!canInstall) {
                    val settingsIntent = Intent(
                        android.provider.Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                        Uri.parse("package:${appContext.packageName}")
                    ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    appContext.startActivity(settingsIntent)
                    transientState.update { it.copy(updateStatusMessage = "Разрешите установку из этого источника, затем нажмите «Установить» ещё раз.") }
                    return
                }
            }
            appContext.startActivity(intent)
        } catch (e: Exception) {
            transientState.update { it.copy(updateStatusMessage = "Не удалось открыть установщик: ${e.message ?: \"ошибка\"}") }
        }
    }

    class Factory(
        private val appContext: Context,
        private val container: AppContainer,
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return LunaViewModel(appContext, container) as T
        }
    }
}
