package com.example.workers

import android.content.Context
import android.os.SystemClock
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.BuildConfig
import com.example.LunaApplication
import com.example.data.local.PartnerSnapshotEntity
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
        val app = applicationContext as? LunaApplication ?: return Result.success()
        val container = app.container
        val prefs = container.preferencesRepository.getSnapshot()
        if (!prefs.isOnboarded) return Result.success()

        val today = CycleDate.today()

        if (prefs.userRole == UserRole.OWNER) {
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
            // Режим партнёра: опрашиваем сервер на ПК на наличие нового статуса и уведомлений
            if (prefs.serverBaseUrl.isNotBlank() && prefs.pairCode.isNotBlank()) {
                val token = if (prefs.userRole == com.example.domain.model.UserRole.PARTNER) prefs.partnerPairToken else prefs.ownerPairToken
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
            }

            else -> Unit
        }
        return Result.success()
    }
}

object WorkScheduler {
    private const val WORK_CYCLE_REMINDERS = "luna_cycle_and_partner_periodic"
    private const val WORK_GITHUB_UPDATES = "luna_github_updates_periodic"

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
}
