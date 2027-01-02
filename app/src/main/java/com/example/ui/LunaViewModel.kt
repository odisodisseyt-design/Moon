package com.example.ui

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.Network
import android.net.Uri
import android.os.SystemClock
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.AppContainer
import com.example.BuildConfig
import com.example.data.local.PartnerSnapshotEntity
import com.example.data.local.UserPreferences
import com.example.data.remote.ApkCacheManager
import com.example.data.remote.GitHubDomainPolicy
import com.example.data.remote.GitHubReleaseChecker
import com.example.data.remote.PartnerStatusPayload
import com.example.data.remote.ReleaseCheckOutcome
import com.example.data.remote.SyncResult
import com.example.data.remote.UpdateIntervalGuard
import com.example.domain.calculator.CycleCalculator
import com.example.domain.calculator.CycleInsights
import com.example.domain.calculator.CycleInsightsAnalyzer
import com.example.domain.calculator.DayLogSnapshot
import com.example.domain.calculator.PeriodInterval
import com.example.domain.model.AppThemeMode
import com.example.domain.model.CalendarDayInfo
import com.example.domain.model.CycleAnalytics
import com.example.domain.model.CycleDate
import com.example.domain.model.CycleSummary
import com.example.domain.model.CycleTrackingMode
import com.example.domain.model.FlowIntensity
import com.example.domain.model.HolidaySeasonPolicy
import com.example.domain.model.MoodOption
import com.example.domain.model.SymptomOption
import com.example.domain.model.UserRole
import com.example.domain.model.formatDaysCountRu
import com.example.notifications.LunaNotificationHelper
import com.example.workers.WorkScheduler
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.net.URI
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicLong

enum class ServerConnectionStatus {
    CHECKING,
    ONLINE,
    OFFLINE,
}

data class TransientUiState(
    val todayDate: CycleDate = CycleDate.today(),
    val calendarYear: Int = CycleDate.today().year,
    val calendarMonth: Int = CycleDate.today().month,
    val selectedCalendarDate: CycleDate = CycleDate.today(),
    val isDayLogSheetOpen: Boolean = false,
    val isPetCareSheetOpen: Boolean = false,
    val dayLogTargetDate: CycleDate = CycleDate.today(),
    val isPeriodStartPromptVisible: Boolean = false,
    val showPartnerPreviewInOwnerMode: Boolean = false,
    val serverStatus: ServerConnectionStatus = ServerConnectionStatus.CHECKING,
    val isSyncingServer: Boolean = false,
    val isAutoSyncing: Boolean = false,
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
    val insights: CycleInsights = CycleInsightsAnalyzer.analyze(
        settings = UserPreferences().cycleSettings,
        confirmedIntervals = emptyList(),
        logs = emptyList(),
        summary = CycleCalculator.calculateSummary(UserPreferences().cycleSettings),
    ),
    val partnerSnapshot: PartnerSnapshotEntity? = null,
    val transient: TransientUiState = TransientUiState(),
) {
    val hasAvailableUpdate: Boolean
        get() = preferences.availableVersionTag.isNotBlank() &&
            !preferences.availableVersionTag.equals(preferences.dismissedReleaseTag, ignoreCase = true) &&
            GitHubReleaseChecker.isNewerVersionTag(preferences.availableVersionTag, BuildConfig.VERSION_NAME)

    val isHolidaySeason: Boolean
        get() = HolidaySeasonPolicy.isNewYearHoliday(transient.todayDate)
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
        val logList = logs.values.toList()
        val analytics = CycleCalculator.calculateAnalytics(
            settings = prefs.cycleSettings,
            confirmedIntervals = periods,
            logs = logList,
            today = today,
        )
        val insights = CycleInsightsAnalyzer.analyze(
            settings = prefs.cycleSettings,
            confirmedIntervals = periods,
            logs = logList,
            summary = summary,
            today = today,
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
            insights = insights,
            partnerSnapshot = partnerSnapshot,
            transient = transient,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = LunaUiState(),
    )

    private data class OwnerSyncFingerprint(
        val pairCode: String,
        val ownerName: String,
        val sharePhase: Boolean,
        val shareMoods: Boolean,
        val cycleLength: Int,
        val periodLength: Int,
        val lastPeriodStartEpochDay: Long,
        val trackingMode: CycleTrackingMode,
        val lastSentPeriodAlertAtMillis: Long,
        val periods: List<PeriodInterval>,
        val todayEpochDay: Long,
        val todayMoods: List<MoodOption>,
        val todaySymptoms: List<SymptomOption>,
        val todayNote: String,
        val todayPainLevel: Int,
    )

    private val isAppInForeground = MutableStateFlow(true)
    private val syncMutex = Mutex()
    private val ownerDataRevision = AtomicLong(0L)
    private val pushedOwnerRevision = AtomicLong(0L)
    @Volatile
    private var lastPushedFingerprint: OwnerSyncFingerprint? = null
    private var networkCallbackRegistered = false
    private val connectivityManager: ConnectivityManager? =
        appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager

    private val networkCallback = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) {
            if (isAppInForeground.value) {
                viewModelScope.launch { triggerImmediateSync() }
            }
        }

        override fun onLost(network: Network) {
            updateServerStatus(ServerConnectionStatus.OFFLINE)
        }
    }

    init {
        registerNetworkCallback()
        runStartupBackgroundChecks()
        observeOwnerDataChangesForAutoPush()
        startRealtimeStatusAndSyncLoop()
    }

    fun setAppInForeground(inForeground: Boolean) {
        val wasForeground = isAppInForeground.value
        isAppInForeground.value = inForeground
        if (inForeground) {
            refreshTodayDateIfNeeded()
        }
        if (inForeground && !wasForeground) {
            viewModelScope.launch { triggerImmediateSync() }
        }
    }

    private fun refreshTodayDateIfNeeded() {
        val now = CycleDate.today()
        if (transientState.value.todayDate != now) {
            transientState.update { it.copy(todayDate = now) }
        }
    }

    fun onPartnerScreenVisible() {
        viewModelScope.launch { triggerImmediateSync() }
    }

    private fun hasPendingOwnerPush(): Boolean =
        ownerDataRevision.get() > pushedOwnerRevision.get()

    private fun buildOwnerFingerprint(
        prefs: UserPreferences,
        periods: List<PeriodInterval>,
        todayLog: DayLogSnapshot?,
        todayEpochDay: Long,
    ): OwnerSyncFingerprint = OwnerSyncFingerprint(
        pairCode = prefs.pairCode,
        ownerName = prefs.ownerName,
        sharePhase = prefs.sharePhaseWithPartner,
        shareMoods = prefs.shareMoodsWithPartner,
        cycleLength = prefs.cycleSettings.cycleLength,
        periodLength = prefs.cycleSettings.periodLength,
        lastPeriodStartEpochDay = prefs.cycleSettings.lastPeriodStartEpochDay,
        trackingMode = prefs.cycleSettings.trackingMode,
        lastSentPeriodAlertAtMillis = prefs.lastSentPeriodAlertAtMillis,
        periods = periods,
        todayEpochDay = todayEpochDay,
        todayMoods = todayLog?.moods.orEmpty(),
        todaySymptoms = todayLog?.symptoms.orEmpty(),
        todayNote = todayLog?.note.orEmpty(),
        todayPainLevel = (todayLog?.painLevel ?: 0).coerceIn(0, 10),
    )

    @OptIn(FlowPreview::class)
    private fun observeOwnerDataChangesForAutoPush() {
        viewModelScope.launch {
            combine(
                container.preferencesRepository.preferencesFlow,
                container.cycleRepository.periodsFlow,
                container.cycleRepository.logsFlow,
            ) { prefs, periods, logs ->
                if (!prefs.isOnboarded ||
                    prefs.userRole != UserRole.OWNER ||
                    prefs.pairCode.isBlank() ||
                    prefs.ownerPairToken.isBlank()
                ) {
                    null
                } else {
                    val todayEpoch = CycleDate.today().toEpochDay()
                    buildOwnerFingerprint(prefs, periods, logs[todayEpoch], todayEpoch)
                }
            }
                .distinctUntilChanged()
                .drop(1)
                .debounce(250L)
                .collect { fingerprint ->
                    if (fingerprint != null && fingerprint != lastPushedFingerprint) {
                        ownerDataRevision.incrementAndGet()
                        pushOwnerStatusIfConfigured(showUiFeedback = false)
                    }
                }
        }
    }

    private suspend fun triggerImmediateSync() {
        val prefs = container.preferencesRepository.getSnapshot()
        if (prefs.pairCode.isBlank()) {
            probeServerStatus()
            return
        }
        when (prefs.userRole) {
            UserRole.PARTNER -> fetchPartnerStatusFromServer(showUiFeedback = false)
            UserRole.OWNER -> pushOwnerStatusIfConfigured(showUiFeedback = false)
        }
    }

    private fun registerNetworkCallback() {
        try {
            connectivityManager?.registerDefaultNetworkCallback(networkCallback)
            networkCallbackRegistered = true
        } catch (_: Exception) {
            networkCallbackRegistered = false
        }
    }

    override fun onCleared() {
        if (networkCallbackRegistered) {
            try {
                connectivityManager?.unregisterNetworkCallback(networkCallback)
            } catch (_: Exception) {
                // Игнорируем ошибку, если коллбэк уже снят системой
            }
            networkCallbackRegistered = false
        }
        super.onCleared()
    }

    private fun updateServerStatus(status: ServerConnectionStatus) {
        if (transientState.value.serverStatus != status) {
            transientState.update { it.copy(serverStatus = status) }
        }
    }

    private suspend fun probeServerStatus() {
        val prefs = container.preferencesRepository.getSnapshot()
        val url = prefs.serverBaseUrl.ifBlank { BuildConfig.DEFAULT_SERVER_URL }
        when (val res = container.partnerSyncClient.checkHealth(url)) {
            is SyncResult.Success -> updateServerStatus(ServerConnectionStatus.ONLINE)
            is SyncResult.Error -> updateServerStatus(
                if (res.isServerOffline) ServerConnectionStatus.OFFLINE else ServerConnectionStatus.ONLINE
            )
        }
    }

    private fun startRealtimeStatusAndSyncLoop() {
        viewModelScope.launch {
            var tick = 0
            while (true) {
                if (isAppInForeground.value && !transientState.value.isSyncingServer) {
                    refreshTodayDateIfNeeded()
                    val prefs = container.preferencesRepository.getSnapshot()
                    if (prefs.pairCode.isBlank()) {
                        if (tick % 2 == 0) probeServerStatus()
                    } else if (prefs.userRole == UserRole.PARTNER) {
                        fetchPartnerStatusFromServer(showUiFeedback = false)
                    } else {
                        if (hasPendingOwnerPush() || tick % 4 == 0) {
                            pushOwnerStatusIfConfigured(showUiFeedback = false)
                        } else if (tick % 2 == 0) {
                            probeServerStatus()
                        }
                    }
                    tick++
                }
                delay(5_000L)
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
        }
        viewModelScope.launch {
            val prefs = container.preferencesRepository.getSnapshot()
            if (prefs.isOnboarded && prefs.pairCode.isNotBlank()) {
                if (prefs.userRole == UserRole.PARTNER) {
                    fetchPartnerStatusFromServer()
                } else {
                    pushOwnerStatusIfConfigured(showUiFeedback = false)
                }
            }
        }
    }

    fun completeOnboarding(
        role: UserRole,
        cycleLength: Int,
        periodLength: Int,
        lastPeriodStartEpochDay: Long,
        ownerName: String,
        initialPairCode: String = "",
        initialPastPeriods: List<PeriodInterval> = emptyList(),
    ) {
        viewModelScope.launch {
            val todayEpoch = CycleDate.today().toEpochDay()
            val safePeriodLen = periodLength.coerceIn(2, 10)
            val allInitialPeriods = if (role == UserRole.OWNER) {
                val latestInterval = PeriodInterval(
                    startEpochDay = minOf(lastPeriodStartEpochDay, todayEpoch),
                    endEpochDay = minOf(lastPeriodStartEpochDay, todayEpoch) + (safePeriodLen - 1),
                )
                (initialPastPeriods + latestInterval)
                    .filter { it.startEpochDay <= todayEpoch }
                    .distinctBy { it.startEpochDay }
                    .sortedBy { it.startEpochDay }
            } else {
                emptyList()
            }

            val effectiveStart = allInitialPeriods.maxOfOrNull { it.startEpochDay } ?: lastPeriodStartEpochDay
            val effectiveCycleLen = if (allInitialPeriods.size >= 2) {
                CycleCalculator.analyzeCycleLengths(
                    settings = com.example.domain.model.CycleSettings(cycleLength, safePeriodLen, effectiveStart),
                    confirmedIntervals = allInitialPeriods,
                ).effectiveCycleLength
            } else {
                cycleLength
            }

            container.preferencesRepository.completeOnboarding(
                role = role,
                cycleLength = effectiveCycleLen,
                periodLength = safePeriodLen,
                lastPeriodStartEpochDay = effectiveStart,
                ownerName = ownerName,
            )
            if (role == UserRole.OWNER) {
                container.cycleRepository.seedInitialPeriodsIfNeeded(
                    periods = allInitialPeriods,
                    fallbackStartEpochDay = effectiveStart,
                    periodLength = safePeriodLen,
                )
            } else {
                val cleanCode = initialPairCode.trim().uppercase()
                if (cleanCode.isNotBlank()) {
                    joinPairOnServer(cleanCode)
                }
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
            val hasPartner = prefs.pairCode.isNotBlank()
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
        painLevel: Int = 0,
    ) {
        viewModelScope.launch {
            container.cycleRepository.setPeriodDay(date, isPeriodDay)
            container.cycleRepository.saveDayMoodAndSymptoms(
                date = date,
                moods = moods,
                symptoms = symptoms,
                note = note,
                flowIntensity = flowIntensity,
                waterGlasses = waterGlasses,
                sleepHours = sleepHours,
                basalTempCelsius = basalTempCelsius,
                painLevel = painLevel,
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
            appendLine("Режим наблюдения: ${summary.trackingMode.titleRu}")
            if (summary.isOvulationPredictionAvailable) {
                appendLine("Текущий день цикла: ${summary.cycleDay} из ${summary.cycleLength} (${summary.currentPhase.titleRu})")
                appendLine("Индивидуальная средняя длина: ${formatDaysCountRu(analytics.averageCycleLength)} (взвешенная: ${formatDaysCountRu(analytics.weightedCycleLength)})")
                appendLine("Средняя длительность менструации: ${formatDaysCountRu(analytics.averagePeriodLength)}")
                appendLine("Прогноз следующей менструации: ${summary.nextPeriodEarliestDate.formatShortRu()} — ${summary.nextPeriodLatestDate.formatShortRu()} (±${summary.periodUncertaintyDays} дн.)")
                appendLine("Окно овуляции (оценка): ${summary.ovulationEarliestDayInCycle}–${summary.ovulationLatestDayInCycle} дн.")
                appendLine("Фертильное окно (с неопределённостью): ${summary.fertileEarliestDayInCycle}–${summary.fertileLatestDayInCycle} дн.")
                appendLine("Достоверность прогноза: ${summary.confidence.titleRu} (${summary.confidenceReasonRu})")
                if (summary.hasTrendShift && summary.trendDescriptionRu.isNotBlank()) {
                    appendLine("Тенденция: ${summary.trendDescriptionRu}")
                }
            } else {
                appendLine(summary.limitationNoteRu)
            }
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
            if (state.insights.medicalAlerts.isNotEmpty()) {
                appendLine()
                appendLine("На что обратить внимание:")
                state.insights.medicalAlerts.forEach { alert ->
                    appendLine("• ${alert.titleRu}: ${alert.descriptionRu}")
                }
            }
            if (state.insights.symptomPatterns.isNotEmpty()) {
                appendLine()
                appendLine("Закономерности по записям:")
                state.insights.symptomPatterns.forEach { pattern ->
                    appendLine("• ${pattern.summaryRu}")
                }
            }
            if (analytics.topSymptoms.isNotEmpty()) {
                appendLine()
                appendLine("Частые ощущения: ${analytics.topSymptoms.joinToString(", ") { "${it.first.titleRu} (${it.second})" }}")
            }
            appendLine()
            appendLine("Важно: ${summary.limitationNoteRu}")
            appendLine(state.insights.disclaimerRu)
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
            val previousStart = container.preferencesRepository.getSnapshot().cycleSettings.lastPeriodStartEpochDay
            val appliedStart = container.cycleRepository.updateLatestPeriodStart(
                oldStartEpochDay = previousStart,
                newStartEpochDay = lastPeriodStartEpochDay,
                periodLength = periodLength,
            )
            container.preferencesRepository.updateCycleSettings(
                cycleLength = cycleLength,
                periodLength = periodLength,
                lastPeriodStartEpochDay = appliedStart,
            )
            pushOwnerStatusIfConfigured()
        }
    }

    fun updateTrackingMode(mode: CycleTrackingMode) {
        viewModelScope.launch {
            container.preferencesRepository.updateTrackingMode(mode)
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
            transientState.update {
                it.copy(
                    syncStatusMessage = "",
                    syncStatusIsError = false,
                    showPartnerPreviewInOwnerMode = false,
                )
            }
            triggerImmediateSync()
        }
    }

    fun updatePartnerAlertsEnabled(enabled: Boolean) {
        viewModelScope.launch {
            val prefs = container.preferencesRepository.getSnapshot()
            container.preferencesRepository.updateNotificationSettings(
                notifyBeforePeriod = prefs.notifyBeforePeriod,
                notifyBeforeDays = prefs.notifyBeforeDays,
                notifyOnPeriodDay = prefs.notifyOnPeriodDay,
                notifyOnOvulation = prefs.notifyOnOvulation,
                notifyPartnerAlerts = enabled,
                hour = prefs.notificationHour,
                minute = prefs.notificationMinute,
            )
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

    fun checkServerHealth() {
        viewModelScope.launch {
            transientState.update {
                it.copy(
                    isSyncingServer = true,
                    serverStatus = ServerConnectionStatus.CHECKING,
                    syncStatusMessage = "",
                    syncStatusIsError = false,
                )
            }
            val existing = container.preferencesRepository.getSnapshot()
            val serverUrl = existing.serverBaseUrl.ifBlank { BuildConfig.DEFAULT_SERVER_URL }
            when (val res = container.partnerSyncClient.checkHealth(serverUrl)) {
                is SyncResult.Success -> {
                    transientState.update {
                        it.copy(
                            isSyncingServer = false,
                            serverStatus = ServerConnectionStatus.ONLINE,
                            syncStatusMessage = "",
                            syncStatusIsError = false,
                        )
                    }
                }
                is SyncResult.Error -> {
                    transientState.update {
                        it.copy(
                            isSyncingServer = false,
                            serverStatus = if (res.isServerOffline) ServerConnectionStatus.OFFLINE else ServerConnectionStatus.ONLINE,
                            syncStatusMessage = res.messageRu,
                            syncStatusIsError = true,
                        )
                    }
                }
            }
        }
    }

    fun createPairOnServer(ownerName: String) {
        val cleanOwnerName = ownerName.trim().ifBlank { "Любимая" }
        viewModelScope.launch {
            transientState.update {
                it.copy(isSyncingServer = true, syncStatusMessage = "", syncStatusIsError = false)
            }
            val existing = container.preferencesRepository.getSnapshot()
            val serverUrl = existing.serverBaseUrl.ifBlank { BuildConfig.DEFAULT_SERVER_URL }
            when (val res = container.partnerSyncClient.createPair(serverUrl, cleanOwnerName)) {
                is SyncResult.Success -> {
                    container.preferencesRepository.updateOwnerName(cleanOwnerName)
                    container.preferencesRepository.updateServerConnection(
                        serverBaseUrl = serverUrl,
                        pairCode = res.data.pairCode,
                        ownerPairToken = res.data.ownerToken,
                        partnerPairToken = "",
                    )
                    container.cycleRepository.clearPartnerSnapshot()
                    container.preferencesRepository.updateLastSentPeriodAlertAt(0L)
                    updateServerStatus(ServerConnectionStatus.ONLINE)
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
                    updateServerStatus(
                        if (res.isServerOffline) ServerConnectionStatus.OFFLINE else ServerConnectionStatus.ONLINE
                    )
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

    fun joinPairOnServer(pairCode: String) {
        viewModelScope.launch {
            transientState.update {
                it.copy(isSyncingServer = true, syncStatusMessage = "", syncStatusIsError = false)
            }
            val existing = container.preferencesRepository.getSnapshot()
            val serverUrl = existing.serverBaseUrl.ifBlank { BuildConfig.DEFAULT_SERVER_URL }
            when (val res = container.partnerSyncClient.joinPair(serverUrl, pairCode)) {
                is SyncResult.Success -> {
                    container.preferencesRepository.updateServerConnection(
                        serverBaseUrl = serverUrl,
                        pairCode = res.data.pairCode,
                        ownerPairToken = "",
                        partnerPairToken = res.data.partnerToken,
                    )
                    if (res.data.pairCode != existing.pairCode) {
                        container.cycleRepository.clearPartnerSnapshot()
                    }
                    updateServerStatus(ServerConnectionStatus.ONLINE)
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
                    updateServerStatus(
                        if (res.isServerOffline) ServerConnectionStatus.OFFLINE else ServerConnectionStatus.ONLINE
                    )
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

    private suspend fun buildFreshPartnerPayload(
        prefs: UserPreferences,
        periodAlertAtMillis: Long,
    ): Pair<PartnerStatusPayload, OwnerSyncFingerprint> {
        val today = CycleDate.today()
        val todayEpoch = today.toEpochDay()
        val periods = container.cycleRepository.periodsFlow.first()
        val logs = container.cycleRepository.logsFlow.first()
        val summary = CycleCalculator.calculateSummary(prefs.cycleSettings, periods, today)
        val todayLog = logs[todayEpoch]
        val suppressed = summary.trackingMode.predictionsSuppressed
        val payload = PartnerStatusPayload(
            ownerName = prefs.ownerName.ifBlank { "Любимая" },
            cycleDay = if (prefs.sharePhaseWithPartner && !suppressed) summary.cycleDay else 0,
            cycleLength = summary.cycleLength,
            periodLength = summary.periodLength,
            phaseName = when {
                !prefs.sharePhaseWithPartner -> "Личный статус"
                suppressed -> summary.trackingMode.titleRu
                else -> summary.currentPhase.titleRu
            },
            daysUntilNextPeriod = if (prefs.sharePhaseWithPartner && !suppressed) summary.daysUntilNextPeriod else -1,
            daysUntilOvulation = if (prefs.sharePhaseWithPartner && !suppressed) summary.daysUntilOvulation else -1,
            nextPeriodDateLabel = if (prefs.sharePhaseWithPartner && !suppressed) summary.nextPeriodDate.formatShortRu() else "",
            moods = if (prefs.shareMoodsWithPartner) todayLog?.moods?.map { it.code }.orEmpty() else emptyList(),
            symptoms = if (prefs.shareMoodsWithPartner) todayLog?.symptoms?.map { it.code }.orEmpty() else emptyList(),
            note = if (prefs.shareMoodsWithPartner) todayLog?.note.orEmpty() else "",
            lastPeriodAlertAtMillis = periodAlertAtMillis,
            updatedAtMillis = System.currentTimeMillis(),
            painLevel = if (prefs.shareMoodsWithPartner) (todayLog?.painLevel ?: 0).coerceIn(0, 10) else 0,
        )
        val fingerprint = buildOwnerFingerprint(
            prefs = prefs.copy(lastSentPeriodAlertAtMillis = periodAlertAtMillis),
            periods = periods,
            todayLog = todayLog,
            todayEpochDay = todayEpoch,
        )
        return payload to fingerprint
    }

    private suspend fun pushOwnerStatusIfConfigured(
        overridePeriodAlertAtMillis: Long? = null,
        showUiFeedback: Boolean = false,
    ) {
        val revisionToPush = ownerDataRevision.incrementAndGet()
        syncMutex.withLock {
            val prefs = container.preferencesRepository.getSnapshot()
            val serverUrl = prefs.serverBaseUrl.ifBlank { BuildConfig.DEFAULT_SERVER_URL }
            if (prefs.userRole != UserRole.OWNER || prefs.pairCode.isBlank()) {
                pushedOwnerRevision.set(revisionToPush)
                if (showUiFeedback) {
                    transientState.update {
                        it.copy(
                            syncStatusMessage = "Сначала создайте код пары.",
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
                            syncStatusMessage = "Нажмите «Отвязать» и создайте новый код пары.",
                            syncStatusIsError = true,
                        )
                    }
                }
                return
            }
            transientState.update {
                if (showUiFeedback) {
                    it.copy(isSyncingServer = true, isAutoSyncing = false, syncStatusMessage = "")
                } else {
                    it.copy(isAutoSyncing = true)
                }
            }
            try {
                val effectiveAlertAt = overridePeriodAlertAtMillis ?: prefs.lastSentPeriodAlertAtMillis
                val (payload, fingerprint) = buildFreshPartnerPayload(prefs, effectiveAlertAt)
                var result = container.partnerSyncClient.pushStatus(
                    serverUrl,
                    prefs.pairCode,
                    prefs.ownerPairToken,
                    payload,
                )
                // Быстрый повтор при разовом обрыве связи или "проснувшемся" туннеле
                if (result is SyncResult.Error && result.isServerOffline) {
                    delay(1_500L)
                    result = container.partnerSyncClient.pushStatus(
                        serverUrl,
                        prefs.pairCode,
                        prefs.ownerPairToken,
                        payload,
                    )
                }
                when (val res = result) {
                    is SyncResult.Success -> {
                        if (revisionToPush > pushedOwnerRevision.get()) {
                            pushedOwnerRevision.set(revisionToPush)
                        }
                        lastPushedFingerprint = fingerprint
                        updateServerStatus(ServerConnectionStatus.ONLINE)
                        container.preferencesRepository.markPartnerAlertHandled(0L, System.currentTimeMillis())
                        if (showUiFeedback) {
                            transientState.update {
                                it.copy(
                                    syncStatusMessage = "Данные обновлены.",
                                    syncStatusIsError = false,
                                )
                            }
                        } else if (transientState.value.syncStatusIsError) {
                            transientState.update {
                                it.copy(syncStatusMessage = "", syncStatusIsError = false)
                            }
                        }
                    }
                    is SyncResult.Error -> {
                        updateServerStatus(
                            if (res.isServerOffline) ServerConnectionStatus.OFFLINE else ServerConnectionStatus.ONLINE
                        )
                        if (res.isServerOffline) {
                            WorkScheduler.enqueueOwnerStatusPush(appContext)
                        }
                        if (showUiFeedback) {
                            transientState.update {
                                it.copy(
                                    syncStatusMessage = res.messageRu,
                                    syncStatusIsError = true,
                                )
                            }
                        }
                    }
                }
            } finally {
                transientState.update {
                    it.copy(
                        isSyncingServer = if (showUiFeedback) false else it.isSyncingServer,
                        isAutoSyncing = false,
                    )
                }
            }
        }
    }

    private suspend fun fetchPartnerStatusFromServer(showUiFeedback: Boolean = false) {
        syncMutex.withLock {
            val prefs = container.preferencesRepository.getSnapshot()
            val serverUrl = prefs.serverBaseUrl.ifBlank { BuildConfig.DEFAULT_SERVER_URL }
            if (prefs.pairCode.isBlank()) {
                if (showUiFeedback) {
                    transientState.update {
                        it.copy(
                            syncStatusMessage = "Введите код пары.",
                            syncStatusIsError = true,
                        )
                    }
                }
                return
            }
            val token = if (prefs.userRole == UserRole.PARTNER) prefs.partnerPairToken else prefs.ownerPairToken
            if (token.isBlank()) {
                if (showUiFeedback) {
                    transientState.update {
                        it.copy(
                            syncStatusMessage = "Подключитесь по коду пары ещё раз.",
                            syncStatusIsError = true,
                        )
                    }
                }
                return
            }
            transientState.update {
                if (showUiFeedback) {
                    it.copy(isSyncingServer = true, isAutoSyncing = false, syncStatusMessage = "")
                } else {
                    it.copy(isAutoSyncing = true)
                }
            }
            try {
                when (val res = container.partnerSyncClient.fetchStatus(
                    serverUrl,
                    prefs.pairCode,
                    token,
                )) {
                    is SyncResult.Success -> {
                        updateServerStatus(ServerConnectionStatus.ONLINE)
                        saveSyncedPartnerSnapshot(prefs.pairCode, res.data, fireAlert = prefs.notifyPartnerAlerts)
                        if (showUiFeedback) {
                            transientState.update {
                                it.copy(
                                    syncStatusMessage = "Состояние партнёрши обновлено.",
                                    syncStatusIsError = false,
                                )
                            }
                        } else if (transientState.value.syncStatusIsError) {
                            transientState.update {
                                it.copy(syncStatusMessage = "", syncStatusIsError = false)
                            }
                        }
                    }
                    is SyncResult.Error -> {
                        updateServerStatus(
                            if (res.isServerOffline) ServerConnectionStatus.OFFLINE else ServerConnectionStatus.ONLINE
                        )
                        if (showUiFeedback) {
                            transientState.update {
                                it.copy(
                                    syncStatusMessage = res.messageRu,
                                    syncStatusIsError = true,
                                )
                            }
                        }
                    }
                }
            } finally {
                transientState.update {
                    it.copy(
                        isSyncingServer = if (showUiFeedback) false else it.isSyncingServer,
                        isAutoSyncing = false,
                    )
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
                painLevel = payload.painLevel.coerceIn(0, 10),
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
        if (transientState.value.isCheckingUpdates) return
        if (showFeedback) {
            transientState.update { it.copy(isCheckingUpdates = true, updateStatusMessage = "") }
        }
        try {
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
                            it.copy(updateStatusMessage = "Найдена новая версия ${outcome.tagName}.")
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
                            it.copy(updateStatusMessage = "Установлена актуальная версия.")
                        }
                    }
                }
                is ReleaseCheckOutcome.NotModified -> {
                    val stillNewer = prefs.availableVersionTag.isNotBlank() &&
                        GitHubReleaseChecker.isNewerVersionTag(prefs.availableVersionTag, BuildConfig.VERSION_NAME)
                    container.preferencesRepository.saveUpdateCheckResult(
                        elapsedMs = nowElapsed,
                        wallMs = nowWall,
                        etag = prefs.updateEtag,
                        availableTag = if (stillNewer) prefs.availableVersionTag else "",
                        releaseUrl = if (stillNewer) prefs.availableReleaseUrl else "",
                        assetUrl = if (stillNewer) prefs.availableAssetUrl else "",
                        assetSize = if (stillNewer) prefs.availableAssetSize else 0L,
                        releaseNotes = if (stillNewer) prefs.availableReleaseNotes else "",
                    )
                    if (showFeedback) {
                        transientState.update {
                            it.copy(updateStatusMessage = "Изменений нет.")
                        }
                    }
                }
                is ReleaseCheckOutcome.Dismissed -> {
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
                            it.copy(updateStatusMessage = "Версия скрыта пользователем.")
                        }
                    }
                }
                is ReleaseCheckOutcome.InvalidOrError -> {
                    if (showFeedback) {
                        transientState.update {
                            it.copy(updateStatusMessage = outcome.messageRu)
                        }
                    }
                }
            }
        } finally {
            if (showFeedback) {
                transientState.update { it.copy(isCheckingUpdates = false) }
            }
        }
    }

    fun downloadAndInstallUpdate() {
        val prefs = uiState.value.preferences
        val assetUrl = prefs.availableAssetUrl
        val releaseUrl = prefs.availableReleaseUrl
        val versionTag = prefs.availableVersionTag.ifBlank { "update" }
        if (assetUrl.isBlank() || !GitHubDomainPolicy.isAllowedHttpsUrl(assetUrl)) {
            if (releaseUrl.isNotBlank() && GitHubDomainPolicy.isAllowedHttpsUrl(releaseUrl)) {
                try {
                    val intent = Intent(Intent.ACTION_VIEW, Uri.parse(releaseUrl))
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    appContext.startActivity(intent)
                } catch (_: ActivityNotFoundException) {
                    transientState.update { it.copy(updateStatusMessage = "Не удалось открыть ссылку на обновление.") }
                }
            } else {
                transientState.update { it.copy(updateStatusMessage = "Файл обновления пока недоступен.") }
            }
            return
        }
        if (transientState.value.isDownloadingUpdate) return
        viewModelScope.launch {
            transientState.update {
                it.copy(
                    isDownloadingUpdate = true,
                    updateDownloadProgress = 0,
                    updateStatusMessage = "Скачивание обновления...",
                )
            }
            val updatesDir = File(appContext.cacheDir, "updates")
            val safeName = "luna-${versionTag.replace(Regex("[^A-Za-z0-9._-]"), "_")}.apk"
            val target = File(updatesDir, safeName)
            val alreadyCached = withContext(Dispatchers.IO) {
                ApkCacheManager.validateApkFile(target, prefs.availableAssetSize)
            }
            if (alreadyCached) {
                transientState.update {
                    it.copy(
                        isDownloadingUpdate = false,
                        updateDownloadProgress = 100,
                        updateStatusMessage = "Обновление готово, открываю установку...",
                    )
                }
                launchInstall(target)
                return@launch
            }
            var failureReason: String? = null
            try {
                val ok = withContext(Dispatchers.IO) {
                    if (!updatesDir.exists()) updatesDir.mkdirs()
                    updatesDir.listFiles()?.forEach {
                        if (it.isFile && it.name.endsWith(".apk") && it.name != safeName) it.delete()
                    }
                    ApkCacheManager.writeValidatedTempAndRename(updatesDir, safeName, prefs.availableAssetSize) { tmp ->
                        val client = okhttp3.OkHttpClient.Builder()
                            .followRedirects(false)
                            .followSslRedirects(false)
                            .connectTimeout(10, TimeUnit.SECONDS)
                            .readTimeout(30, TimeUnit.SECONDS)
                            .build()
                        var currentUrl = assetUrl
                        var downloaded = false
                        var lastReportedPct = -1
                        for (hop in 0..3) {
                            if (!GitHubDomainPolicy.isAllowedHttpsUrl(currentUrl)) {
                                failureReason = "Небезопасный адрес загрузки."
                                throw IOException(failureReason)
                            }
                            val req = okhttp3.Request.Builder()
                                .url(currentUrl)
                                .header("Accept", "application/octet-stream")
                                .header("User-Agent", "LunaCycleApp/${BuildConfig.VERSION_NAME}")
                                .build()
                            var nextRedirect: String? = null
                            client.newCall(req).execute().use { resp ->
                                if (resp.code in listOf(301, 302, 303, 307, 308)) {
                                    val location = resp.header("Location").orEmpty()
                                    if (hop == 3 || location.isBlank()) {
                                        failureReason = "Слишком много перенаправлений при загрузке."
                                        throw IOException(failureReason)
                                    }
                                    val resolved = try {
                                        URI(currentUrl).resolve(location).toString()
                                    } catch (_: Exception) {
                                        ""
                                    }
                                    if (!GitHubDomainPolicy.isAllowedHttpsUrl(resolved)) {
                                        failureReason = "Запрещённый адрес перенаправления."
                                        throw IOException(failureReason)
                                    }
                                    nextRedirect = resolved
                                    return@use
                                }
                                if (!resp.isSuccessful) {
                                    failureReason = "Не удалось скачать файл обновления."
                                    throw IOException("HTTP ${resp.code}")
                                }
                                val body = resp.body ?: run {
                                    failureReason = "Пустой файл обновления."
                                    throw IOException(failureReason)
                                }
                                val total = body.contentLength()
                                if (total > ApkCacheManager.MAX_APK_SIZE_BYTES) {
                                    failureReason = "Размер файла превышает допустимый лимит."
                                    throw IOException(failureReason)
                                }
                                tmp.outputStream().use { out ->
                                    val buf = ByteArray(8 * 1024)
                                    var readTotal = 0L
                                    var n: Int
                                    val src = body.byteStream()
                                    while (src.read(buf).also { n = it } != -1) {
                                        readTotal += n
                                        if (readTotal > ApkCacheManager.MAX_APK_SIZE_BYTES) {
                                            failureReason = "Превышен максимальный размер файла."
                                            throw IOException(failureReason)
                                        }
                                        out.write(buf, 0, n)
                                        if (total > 0L) {
                                            val pct = ((readTotal * 100) / total).toInt().coerceIn(0, 100)
                                            if (pct != lastReportedPct) {
                                                lastReportedPct = pct
                                                transientState.update { it.copy(updateDownloadProgress = pct) }
                                            }
                                        }
                                    }
                                    out.flush()
                                }
                                downloaded = true
                            }
                            if (downloaded) break
                            if (nextRedirect != null) currentUrl = nextRedirect
                        }
                        if (!downloaded) {
                            failureReason = "Не удалось завершить загрузку обновления."
                            throw IOException(failureReason)
                        }
                    }
                }
                if (!ok || !target.exists()) {
                    transientState.update {
                        it.copy(
                            isDownloadingUpdate = false,
                            updateStatusMessage = failureReason ?: "Файл обновления повреждён. Попробуйте ещё раз.",
                        )
                    }
                    return@launch
                }
                transientState.update {
                    it.copy(
                        isDownloadingUpdate = false,
                        updateDownloadProgress = 100,
                        updateStatusMessage = "Обновление готово, открываю установку...",
                    )
                }
                launchInstall(target)
            } catch (_: Exception) {
                transientState.update {
                    it.copy(
                        isDownloadingUpdate = false,
                        updateStatusMessage = failureReason ?: "Не удалось скачать обновление. Проверьте интернет.",
                    )
                }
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
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
                val canInstall = appContext.packageManager.canRequestPackageInstalls()
                if (!canInstall) {
                    val settingsIntent = Intent(
                        android.provider.Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                        Uri.parse("package:${appContext.packageName}")
                    ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    appContext.startActivity(settingsIntent)
                    transientState.update {
                        it.copy(updateStatusMessage = "Разрешите установку из этого источника, затем нажмите «Установить» ещё раз.")
                    }
                    return
                }
            }
            appContext.startActivity(intent)
        } catch (e: Exception) {
            transientState.update {
                it.copy(updateStatusMessage = "Не удалось открыть установщик: ${e.message ?: "ошибка"}")
            }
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
