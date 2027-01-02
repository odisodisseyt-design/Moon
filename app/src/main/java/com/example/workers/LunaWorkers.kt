package com.example.workers

import android.content.Context
import android.os.SystemClock
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.BuildConfig
import com.example.LunaApplication
import com.example.data.local.PartnerSnapshotEntity
import com.example.data.remote.PartnerStatusPayload
import com.example.data.remote.ReleaseCheckOutcome
import com.example.data.remote.SyncResult
import com.example.data.remote.UpdateIntervalGuard
import com.example.domain.calculator.CycleCalculator
import com.example.domain.model.CycleDate
import com.example.domain.model.UserRole
import com.example.notifications.LunaNotificationHelper
import kotlinx.coroutines.flow.first
import java.util.concurrent.TimeUnit

class CycleAndPartnerWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val today = CycleDate.today()
        com.example.HolidayIconManager.syncLauncherIcon(applicationContext, today)

        val app = applicationContext as? LunaApplication ?: return Result.success()
        val container = app.container
        val prefs = container.preferencesRepository.getSnapshot()
        if (!prefs.isOnboarded) return Result.success()

        if (prefs.userRole == UserRole.OWNER) {
            if (prefs.cycleSettings.trackingMode.predictionsSuppressed) {
                return Result.success()
            }
            val intervals = container.cycleRepository.periodsFlow.first()
            val summary = CycleCalculator.calculateSummary(prefs.cycleSettings, intervals, today)

            when {
                prefs.notifyBeforePeriod &&
                    summary.daysUntilNextPeriod == prefs.notifyBeforeDays &&
                    !summary.isPeriodActiveToday -> {
                    val key = "before:${summary.nextPeriodDate.toIsoKey()}:${prefs.notifyBeforeDays}"
                    if (prefs.lastCycleNotificationKey != key) {
                        val title = if (prefs.notifyBeforeDays == 1) {
                            "По графику завтра начнётся менструация"
                        } else {
                            "До менструации осталось ${prefs.notifyBeforeDays} дн."
                        }
                        LunaNotificationHelper.showCycleReminder(
                            applicationContext,
                            title,
                            "Ожидаемая дата: ${summary.nextPeriodDate.formatDayMonthRu()}. Подготовьте всё необходимое.",
                        )
                        container.preferencesRepository.markCycleNotificationSent(key)
                    }
                }

                prefs.notifyOnPeriodDay &&
                    summary.daysUntilNextPeriod == 0 &&
                    summary.lateDays == 0 &&
                    !summary.isPeriodActiveToday -> {
                    val key = "day0:${today.toIsoKey()}"
                    if (prefs.lastCycleNotificationKey != key) {
                        LunaNotificationHelper.showCycleReminder(
                            applicationContext,
                            "Сегодня по графику начало менструации",
                            "Откройте приложение, чтобы отметить начало и при желании уведомить партнёра.",
                        )
                        container.preferencesRepository.markCycleNotificationSent(key)
                    }
                }

                prefs.notifyOnOvulation && summary.daysUntilOvulation == 0 -> {
                    val key = "ovulation:${today.toIsoKey()}"
                    if (prefs.lastCycleNotificationKey != key) {
                        LunaNotificationHelper.showCycleReminder(
                            applicationContext,
                            "Сегодня расчётный день овуляции",
                            "День ${summary.cycleDay} из ${summary.cycleLength}. Высокая вероятность зачатия.",
                        )
                        container.preferencesRepository.markCycleNotificationSent(key)
                    }
                }
            }
        } else {
            // Режим партнёра: опрашиваем сервис на наличие нового статуса и уведомлений
            val token = prefs.partnerPairToken
            if (prefs.serverBaseUrl.isNotBlank() && prefs.pairCode.isNotBlank() && token.isNotBlank()) {
                val res = container.partnerSyncClient.fetchStatus(
                    prefs.serverBaseUrl,
                    prefs.pairCode,
                    token,
                )
                if (res is SyncResult.Success) {
                    val payload = res.data
                    container.cycleRepository.savePartnerSnapshot(
                        PartnerSnapshotEntity(
                            pairCode = prefs.pairCode,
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
                    if (prefs.notifyPartnerAlerts &&
                        payload.lastPeriodAlertAtMillis > prefs.lastHandledPartnerAlertAt &&
                        payload.lastPeriodAlertAtMillis > 0L
                    ) {
                        LunaNotificationHelper.showPartnerPeriodAlert(applicationContext, payload.ownerName)
                    }
                    container.preferencesRepository.markPartnerAlertHandled(
                        alertAtMillis = payload.lastPeriodAlertAtMillis,
                        syncedAtMillis = System.currentTimeMillis(),
                    )
                }
            }
        }

        return Result.success()
    }
}

class GitHubUpdateWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val app = applicationContext as? LunaApplication ?: return Result.success()
        val container = app.container
        val prefs = container.preferencesRepository.getSnapshot()
        if (!prefs.silentUpdatesEnabled) return Result.success()

        val outcome = container.gitHubReleaseChecker.checkLatestRelease(
            repo = BuildConfig.GITHUB_UPDATE_REPO,
            currentVersion = BuildConfig.VERSION_NAME,
            dismissedTag = prefs.dismissedReleaseTag,
            previousEtag = prefs.updateEtag,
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
                LunaNotificationHelper.showUpdateNotification(applicationContext, outcome.tagName)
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
            }

            is ReleaseCheckOutcome.NotModified -> {
                val stillNewer = prefs.availableVersionTag.isNotBlank() &&
                    com.example.data.remote.GitHubReleaseChecker.isNewerVersionTag(
                        prefs.availableVersionTag,
                        BuildConfig.VERSION_NAME,
                    )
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
            }

            else -> Unit
        }
        return Result.success()
    }
}

class PushOwnerStatusWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val app = applicationContext as? LunaApplication ?: return Result.success()
        val container = app.container
        val prefs = container.preferencesRepository.getSnapshot()
        if (prefs.userRole != UserRole.OWNER ||
            prefs.pairCode.isBlank() ||
            prefs.ownerPairToken.isBlank()
        ) {
            return Result.success()
        }

        val today = CycleDate.today()
        val periods = container.cycleRepository.periodsFlow.first()
        val logs = container.cycleRepository.logsFlow.first()
        val summary = CycleCalculator.calculateSummary(prefs.cycleSettings, periods, today)
        val todayLog = logs[today.toEpochDay()]
        val payload = PartnerStatusPayload(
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
            lastPeriodAlertAtMillis = prefs.lastSentPeriodAlertAtMillis,
            updatedAtMillis = System.currentTimeMillis(),
            painLevel = if (prefs.shareMoodsWithPartner) (todayLog?.painLevel ?: 0).coerceIn(0, 10) else 0,
        )
        val url = prefs.serverBaseUrl.ifBlank { BuildConfig.DEFAULT_SERVER_URL }
        return when (val res = container.partnerSyncClient.pushStatus(url, prefs.pairCode, prefs.ownerPairToken, payload)) {
            is SyncResult.Success -> {
                container.preferencesRepository.markPartnerAlertHandled(0L, System.currentTimeMillis())
                Result.success()
            }
            is SyncResult.Error -> {
                if (res.isServerOffline && runAttemptCount < 5) Result.retry() else Result.success()
            }
        }
    }
}

object WorkScheduler {
    private const val WORK_CYCLE_REMINDERS = "luna_cycle_and_partner_periodic"
    private const val WORK_GITHUB_UPDATES = "luna_github_updates_periodic"
    private const val WORK_OWNER_STATUS_PUSH = "luna_owner_status_push_once"

    fun scheduleAll(context: Context) {
        val manager = WorkManager.getInstance(context)

        val cycleRequest = PeriodicWorkRequestBuilder<CycleAndPartnerWorker>(
            6, TimeUnit.HOURS,
        ).build()
        manager.enqueueUniquePeriodicWork(
            WORK_CYCLE_REMINDERS,
            ExistingPeriodicWorkPolicy.KEEP,
            cycleRequest,
        )

        val updateConstraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()
        val updateRequest = PeriodicWorkRequestBuilder<GitHubUpdateWorker>(
            UpdateIntervalGuard.WORKER_PERIOD_HOURS, TimeUnit.HOURS,
        )
            .setConstraints(updateConstraints)
            .build()
        manager.enqueueUniquePeriodicWork(
            WORK_GITHUB_UPDATES,
            ExistingPeriodicWorkPolicy.KEEP,
            updateRequest,
        )
    }

    fun enqueueOwnerStatusPush(context: Context) {
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()
        val request = OneTimeWorkRequestBuilder<PushOwnerStatusWorker>()
            .setConstraints(constraints)
            .build()
        WorkManager.getInstance(context).enqueueUniqueWork(
            WORK_OWNER_STATUS_PUSH,
            ExistingWorkPolicy.REPLACE,
            request,
        )
    }
}
