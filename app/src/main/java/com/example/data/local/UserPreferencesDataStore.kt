package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.BuildConfig
import com.example.domain.calculator.CycleCalculator
import com.example.domain.model.AppThemeMode
import com.example.domain.model.CycleDate
import com.example.domain.model.CycleSettings
import com.example.domain.model.CycleTrackingMode
import com.example.domain.model.UserRole
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.lunaDataStore: DataStore<Preferences> by preferencesDataStore(name = "luna_preferences")

data class UserPreferences(
    val isOnboarded: Boolean = false,
    val userRole: UserRole = UserRole.OWNER,
    val ownerName: String = "Любимая",
    val cycleSettings: CycleSettings = CycleSettings(),
    val themeMode: AppThemeMode = AppThemeMode.LIGHT,
    // Уведомления
    val notifyBeforePeriod: Boolean = true,
    val notifyBeforeDays: Int = 1,
    val notifyOnPeriodDay: Boolean = true,
    val notifyOnOvulation: Boolean = false,
    val notifyPartnerAlerts: Boolean = true,
    val notificationHour: Int = 9,
    val notificationMinute: Int = 0,
    val lastCycleNotificationKey: String = "",
    // Синхронизация с сервером на ПК (по умолчанию — публичный сервер приложения)
    val serverBaseUrl: String = BuildConfig.DEFAULT_SERVER_URL,
    val pairCode: String = "",
    val ownerPairToken: String = "",
    val partnerPairToken: String = "",
    val sharePhaseWithPartner: Boolean = true,
    val shareMoodsWithPartner: Boolean = true,
    val notifyPartnerOnStart: Boolean = true,
    val lastSentPeriodAlertAtMillis: Long = 0L,
    val lastHandledPartnerAlertAt: Long = 0L,
    val lastPartnerSyncAt: Long = 0L,
    // Обновления GitHub
    val silentUpdatesEnabled: Boolean = true,
    val lastUpdateCheckElapsedMs: Long = 0L,
    val lastUpdateCheckWallMs: Long = 0L,
    val updateEtag: String = "",
    val dismissedReleaseTag: String = "",
    val availableVersionTag: String = "",
    val availableReleaseUrl: String = "",
    val availableAssetUrl: String = "",
    val availableAssetSize: Long = 0L,
    val availableReleaseNotes: String = "",
    // Питомец-компаньон
    val petName: String = "Тайга",
    val petAccessory: String = "NONE",
)

class UserPreferencesRepository(private val context: Context) {

    private object Keys {
        val IS_ONBOARDED = booleanPreferencesKey("is_onboarded")
        val USER_ROLE = stringPreferencesKey("user_role")
        val OWNER_NAME = stringPreferencesKey("owner_name")
        val CYCLE_LENGTH = intPreferencesKey("cycle_length")
        val PERIOD_LENGTH = intPreferencesKey("period_length")
        val LAST_PERIOD_START_EPOCH_DAY = longPreferencesKey("last_period_start_epoch_day")
        val TRACKING_MODE = stringPreferencesKey("cycle_tracking_mode")
        val THEME_MODE = stringPreferencesKey("theme_mode")

        val NOTIFY_BEFORE_PERIOD = booleanPreferencesKey("notify_before_period")
        val NOTIFY_BEFORE_DAYS = intPreferencesKey("notify_before_days")
        val NOTIFY_ON_PERIOD_DAY = booleanPreferencesKey("notify_on_period_day")
        val NOTIFY_ON_OVULATION = booleanPreferencesKey("notify_on_ovulation")
        val NOTIFY_PARTNER_ALERTS = booleanPreferencesKey("notify_partner_alerts")
        val NOTIFICATION_HOUR = intPreferencesKey("notification_hour")
        val NOTIFICATION_MINUTE = intPreferencesKey("notification_minute")
        val LAST_CYCLE_NOTIFICATION_KEY = stringPreferencesKey("last_cycle_notification_key")

        val SERVER_BASE_URL = stringPreferencesKey("server_base_url")
        val PAIR_CODE = stringPreferencesKey("pair_code")
        val PAIR_TOKEN = stringPreferencesKey("pair_token") // legacy
        val OWNER_PAIR_TOKEN = stringPreferencesKey("owner_pair_token")
        val PARTNER_PAIR_TOKEN = stringPreferencesKey("partner_pair_token")
        val SHARE_PHASE = booleanPreferencesKey("share_phase")
        val SHARE_MOODS = booleanPreferencesKey("share_moods")
        val NOTIFY_PARTNER_ON_START = booleanPreferencesKey("notify_partner_on_start")
        val LAST_SENT_PERIOD_ALERT_AT = longPreferencesKey("last_sent_period_alert_at")
        val LAST_HANDLED_PARTNER_ALERT_AT = longPreferencesKey("last_handled_partner_alert_at")
        val LAST_PARTNER_SYNC_AT = longPreferencesKey("last_partner_sync_at")

        val SILENT_UPDATES_ENABLED = booleanPreferencesKey("silent_updates_enabled")
        val LAST_UPDATE_CHECK_ELAPSED_MS = longPreferencesKey("last_update_check_elapsed_ms")
        val LAST_UPDATE_CHECK_WALL_MS = longPreferencesKey("last_update_check_wall_ms")
        val UPDATE_ETAG = stringPreferencesKey("update_etag")
        val DISMISSED_RELEASE_TAG = stringPreferencesKey("dismissed_release_tag")
        val AVAILABLE_VERSION_TAG = stringPreferencesKey("available_version_tag")
        val AVAILABLE_RELEASE_URL = stringPreferencesKey("available_release_url")
        val AVAILABLE_ASSET_URL = stringPreferencesKey("available_asset_url")
        val AVAILABLE_ASSET_SIZE = longPreferencesKey("available_asset_size")
        val AVAILABLE_RELEASE_NOTES = stringPreferencesKey("available_release_notes")
        val PET_NAME = stringPreferencesKey("pet_name")
        val PET_ACCESSORY = stringPreferencesKey("pet_accessory")
    }

    val preferencesFlow: Flow<UserPreferences> = context.lunaDataStore.data.map { prefs ->
        val defaultStart = CycleDate.today().minusDays(22).toEpochDay()
        UserPreferences(
            isOnboarded = prefs[Keys.IS_ONBOARDED] ?: false,
            userRole = prefs[Keys.USER_ROLE]?.let { raw ->
                UserRole.entries.firstOrNull { it.name == raw }
            } ?: UserRole.OWNER,
            ownerName = prefs[Keys.OWNER_NAME] ?: "Любимая",
            cycleSettings = CycleSettings(
                cycleLength = prefs[Keys.CYCLE_LENGTH] ?: CycleSettings.DEFAULT_CYCLE_LENGTH,
                periodLength = prefs[Keys.PERIOD_LENGTH] ?: CycleSettings.DEFAULT_PERIOD_LENGTH,
                lastPeriodStartEpochDay = prefs[Keys.LAST_PERIOD_START_EPOCH_DAY] ?: defaultStart,
                trackingMode = CycleTrackingMode.fromCode(prefs[Keys.TRACKING_MODE]),
            ),
            themeMode = prefs[Keys.THEME_MODE]?.let { raw ->
                AppThemeMode.entries.firstOrNull { it.name == raw }
            } ?: AppThemeMode.LIGHT,
            notifyBeforePeriod = prefs[Keys.NOTIFY_BEFORE_PERIOD] ?: true,
            notifyBeforeDays = (prefs[Keys.NOTIFY_BEFORE_DAYS] ?: 1).coerceIn(1, 5),
            notifyOnPeriodDay = prefs[Keys.NOTIFY_ON_PERIOD_DAY] ?: true,
            notifyOnOvulation = prefs[Keys.NOTIFY_ON_OVULATION] ?: false,
            notifyPartnerAlerts = prefs[Keys.NOTIFY_PARTNER_ALERTS] ?: true,
            notificationHour = (prefs[Keys.NOTIFICATION_HOUR] ?: 9).coerceIn(0, 23),
            notificationMinute = (prefs[Keys.NOTIFICATION_MINUTE] ?: 0).coerceIn(0, 59),
            lastCycleNotificationKey = prefs[Keys.LAST_CYCLE_NOTIFICATION_KEY] ?: "",
            serverBaseUrl = run {
                val stored = (prefs[Keys.SERVER_BASE_URL] ?: "").trim().trimEnd('/')
                val legacy = stored.contains("tail7674fb.ts.net") || stored.contains(".lhr.life") || stored.contains("trycloudflare.com")
                if (stored.isBlank() || legacy) BuildConfig.DEFAULT_SERVER_URL else stored
            },
            pairCode = prefs[Keys.PAIR_CODE] ?: "",
            ownerPairToken = (prefs[Keys.OWNER_PAIR_TOKEN] ?: "").ifBlank {
                val legacy = prefs[Keys.PAIR_TOKEN] ?: ""
                val roleName = prefs[Keys.USER_ROLE]
                if (roleName == UserRole.OWNER.name) legacy else ""
            },
            partnerPairToken = (prefs[Keys.PARTNER_PAIR_TOKEN] ?: "").ifBlank {
                val legacy = prefs[Keys.PAIR_TOKEN] ?: ""
                val roleName = prefs[Keys.USER_ROLE]
                if (roleName == UserRole.PARTNER.name) legacy else ""
            },
            sharePhaseWithPartner = prefs[Keys.SHARE_PHASE] ?: true,
            shareMoodsWithPartner = prefs[Keys.SHARE_MOODS] ?: true,
            notifyPartnerOnStart = prefs[Keys.NOTIFY_PARTNER_ON_START] ?: true,
            lastSentPeriodAlertAtMillis = prefs[Keys.LAST_SENT_PERIOD_ALERT_AT] ?: 0L,
            lastHandledPartnerAlertAt = prefs[Keys.LAST_HANDLED_PARTNER_ALERT_AT] ?: 0L,
            lastPartnerSyncAt = prefs[Keys.LAST_PARTNER_SYNC_AT] ?: 0L,
            silentUpdatesEnabled = prefs[Keys.SILENT_UPDATES_ENABLED] ?: true,
            lastUpdateCheckElapsedMs = prefs[Keys.LAST_UPDATE_CHECK_ELAPSED_MS] ?: 0L,
            lastUpdateCheckWallMs = prefs[Keys.LAST_UPDATE_CHECK_WALL_MS] ?: 0L,
            updateEtag = prefs[Keys.UPDATE_ETAG] ?: "",
            dismissedReleaseTag = prefs[Keys.DISMISSED_RELEASE_TAG] ?: "",
            availableVersionTag = prefs[Keys.AVAILABLE_VERSION_TAG] ?: "",
            availableReleaseUrl = prefs[Keys.AVAILABLE_RELEASE_URL] ?: "",
            availableAssetUrl = prefs[Keys.AVAILABLE_ASSET_URL] ?: "",
            availableAssetSize = prefs[Keys.AVAILABLE_ASSET_SIZE] ?: 0L,
            availableReleaseNotes = prefs[Keys.AVAILABLE_RELEASE_NOTES] ?: "",
            petName = prefs[Keys.PET_NAME] ?: "Тайга",
            petAccessory = prefs[Keys.PET_ACCESSORY] ?: "NONE",
        )
    }

    suspend fun getSnapshot(): UserPreferences = preferencesFlow.first()

    suspend fun completeOnboarding(
        role: UserRole,
        cycleLength: Int,
        periodLength: Int,
        lastPeriodStartEpochDay: Long,
        ownerName: String,
    ) {
        val safeCycle = CycleCalculator.normalizeCycleLength(cycleLength)
        val safePeriod = CycleCalculator.normalizePeriodLength(periodLength, safeCycle)
        context.lunaDataStore.edit { prefs ->
            prefs[Keys.IS_ONBOARDED] = true
            prefs[Keys.USER_ROLE] = role.name
            prefs[Keys.CYCLE_LENGTH] = safeCycle
            prefs[Keys.PERIOD_LENGTH] = safePeriod
            prefs[Keys.LAST_PERIOD_START_EPOCH_DAY] = lastPeriodStartEpochDay
            if (ownerName.isNotBlank()) {
                prefs[Keys.OWNER_NAME] = ownerName.trim().take(30)
            }
        }
    }

    suspend fun updateCycleSettings(cycleLength: Int, periodLength: Int, lastPeriodStartEpochDay: Long) {
        val safeCycle = CycleCalculator.normalizeCycleLength(cycleLength)
        val safePeriod = CycleCalculator.normalizePeriodLength(periodLength, safeCycle)
        context.lunaDataStore.edit { prefs ->
            prefs[Keys.CYCLE_LENGTH] = safeCycle
            prefs[Keys.PERIOD_LENGTH] = safePeriod
            prefs[Keys.LAST_PERIOD_START_EPOCH_DAY] = lastPeriodStartEpochDay
        }
    }

    suspend fun updateTrackingMode(mode: CycleTrackingMode) {
        context.lunaDataStore.edit { prefs ->
            prefs[Keys.TRACKING_MODE] = mode.code
        }
    }

    suspend fun updateThemeMode(mode: AppThemeMode) {
        context.lunaDataStore.edit { prefs ->
            prefs[Keys.THEME_MODE] = mode.name
        }
    }

    suspend fun updateUserRole(role: UserRole) {
        context.lunaDataStore.edit { prefs ->
            prefs[Keys.USER_ROLE] = role.name
        }
    }

    suspend fun updateNotificationSettings(
        notifyBeforePeriod: Boolean,
        notifyBeforeDays: Int,
        notifyOnPeriodDay: Boolean,
        notifyOnOvulation: Boolean,
        notifyPartnerAlerts: Boolean,
        hour: Int,
        minute: Int,
    ) {
        context.lunaDataStore.edit { prefs ->
            prefs[Keys.NOTIFY_BEFORE_PERIOD] = notifyBeforePeriod
            prefs[Keys.NOTIFY_BEFORE_DAYS] = notifyBeforeDays.coerceIn(1, 5)
            prefs[Keys.NOTIFY_ON_PERIOD_DAY] = notifyOnPeriodDay
            prefs[Keys.NOTIFY_ON_OVULATION] = notifyOnOvulation
            prefs[Keys.NOTIFY_PARTNER_ALERTS] = notifyPartnerAlerts
            prefs[Keys.NOTIFICATION_HOUR] = hour.coerceIn(0, 23)
            prefs[Keys.NOTIFICATION_MINUTE] = minute.coerceIn(0, 59)
        }
    }

    suspend fun markCycleNotificationSent(key: String) {
        context.lunaDataStore.edit { prefs ->
            prefs[Keys.LAST_CYCLE_NOTIFICATION_KEY] = key
        }
    }

    suspend fun updateServerConnection(serverBaseUrl: String, pairCode: String, ownerPairToken: String, partnerPairToken: String) {
        val cleanCode = pairCode.trim().uppercase()
        context.lunaDataStore.edit { prefs ->
            val previousCode = (prefs[Keys.PAIR_CODE] ?: "").trim().uppercase()
            prefs[Keys.SERVER_BASE_URL] = serverBaseUrl.trim().trimEnd('/')
            prefs[Keys.PAIR_CODE] = cleanCode
            prefs[Keys.OWNER_PAIR_TOKEN] = ownerPairToken.trim()
            prefs[Keys.PARTNER_PAIR_TOKEN] = partnerPairToken.trim()
            val legacy = ownerPairToken.trim().ifBlank { partnerPairToken.trim() }
            if (legacy.isBlank()) prefs.remove(Keys.PAIR_TOKEN) else prefs[Keys.PAIR_TOKEN] = legacy
            if (cleanCode.isBlank() || cleanCode != previousCode) {
                prefs[Keys.LAST_HANDLED_PARTNER_ALERT_AT] = 0L
                prefs[Keys.LAST_PARTNER_SYNC_AT] = 0L
            }
        }
    }

    suspend fun updateOwnerPairToken(pairCode: String, token: String) {
        context.lunaDataStore.edit { prefs ->
            prefs[Keys.PAIR_CODE] = pairCode.trim().uppercase()
            prefs[Keys.OWNER_PAIR_TOKEN] = token.trim()
            if (token.isNotBlank()) prefs[Keys.PAIR_TOKEN] = token.trim()
        }
    }

    suspend fun updatePartnerPairToken(pairCode: String, token: String) {
        context.lunaDataStore.edit { prefs ->
            prefs[Keys.PAIR_CODE] = pairCode.trim().uppercase()
            prefs[Keys.PARTNER_PAIR_TOKEN] = token.trim()
            if (token.isNotBlank()) prefs[Keys.PAIR_TOKEN] = token.trim()
        }
    }

    suspend fun updatePartnerSharingSettings(
        ownerName: String,
        sharePhase: Boolean,
        shareMoods: Boolean,
        notifyPartnerOnStart: Boolean,
    ) {
        context.lunaDataStore.edit { prefs ->
            if (ownerName.isNotBlank()) {
                prefs[Keys.OWNER_NAME] = ownerName.trim().take(30)
            }
            prefs[Keys.SHARE_PHASE] = sharePhase
            prefs[Keys.SHARE_MOODS] = shareMoods
            prefs[Keys.NOTIFY_PARTNER_ON_START] = notifyPartnerOnStart
        }
    }

    suspend fun updateOwnerName(ownerName: String) {
        val clean = ownerName.trim().take(30)
        if (clean.isEmpty()) return
        context.lunaDataStore.edit { prefs ->
            prefs[Keys.OWNER_NAME] = clean
        }
    }

    suspend fun updateLastSentPeriodAlertAt(alertAtMillis: Long) {
        context.lunaDataStore.edit { prefs ->
            prefs[Keys.LAST_SENT_PERIOD_ALERT_AT] = alertAtMillis.coerceAtLeast(0L)
        }
    }

    suspend fun markPartnerAlertHandled(alertAtMillis: Long, syncedAtMillis: Long) {
        context.lunaDataStore.edit { prefs ->
            if (alertAtMillis > (prefs[Keys.LAST_HANDLED_PARTNER_ALERT_AT] ?: 0L)) {
                prefs[Keys.LAST_HANDLED_PARTNER_ALERT_AT] = alertAtMillis
            }
            prefs[Keys.LAST_PARTNER_SYNC_AT] = syncedAtMillis
        }
    }

    suspend fun setSilentUpdatesEnabled(enabled: Boolean) {
        context.lunaDataStore.edit { prefs ->
            prefs[Keys.SILENT_UPDATES_ENABLED] = enabled
        }
    }

    suspend fun saveUpdateCheckResult(
        elapsedMs: Long,
        wallMs: Long,
        etag: String,
        availableTag: String,
        releaseUrl: String,
        assetUrl: String,
        assetSize: Long,
        releaseNotes: String,
    ) {
        context.lunaDataStore.edit { prefs ->
            prefs[Keys.LAST_UPDATE_CHECK_ELAPSED_MS] = elapsedMs
            prefs[Keys.LAST_UPDATE_CHECK_WALL_MS] = wallMs
            if (etag.isNotBlank()) prefs[Keys.UPDATE_ETAG] = etag
            prefs[Keys.AVAILABLE_VERSION_TAG] = availableTag
            prefs[Keys.AVAILABLE_RELEASE_URL] = releaseUrl
            prefs[Keys.AVAILABLE_ASSET_URL] = assetUrl
            prefs[Keys.AVAILABLE_ASSET_SIZE] = assetSize
            prefs[Keys.AVAILABLE_RELEASE_NOTES] = releaseNotes
        }
    }

    suspend fun dismissReleaseTag(tag: String) {
        context.lunaDataStore.edit { prefs ->
            prefs[Keys.DISMISSED_RELEASE_TAG] = tag
            prefs[Keys.AVAILABLE_VERSION_TAG] = ""
            prefs[Keys.AVAILABLE_RELEASE_URL] = ""
            prefs[Keys.AVAILABLE_ASSET_URL] = ""
            prefs[Keys.AVAILABLE_ASSET_SIZE] = 0L
            prefs[Keys.AVAILABLE_RELEASE_NOTES] = ""
        }
    }

    suspend fun updatePetPreferences(name: String, accessoryCode: String) {
        context.lunaDataStore.edit { prefs ->
            if (name.isNotBlank()) {
                prefs[Keys.PET_NAME] = name.trim().take(20)
            }
            prefs[Keys.PET_ACCESSORY] = accessoryCode
        }
    }
}
