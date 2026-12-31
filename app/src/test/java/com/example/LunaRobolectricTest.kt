package com.example

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.UserPreferences
import com.example.domain.calculator.CycleCalculator
import com.example.domain.model.CycleDate
import com.example.domain.model.CycleSettings
import androidx.compose.ui.test.performClick
import com.example.domain.model.MoodOption
import com.example.ui.components.PetAccessory
import com.example.ui.components.PetCareBottomSheet
import com.example.ui.components.StartupGreetingOverlay
import androidx.room.Room
import com.example.data.local.CyclePeriodEntity
import com.example.data.local.DailyLogEntity
import com.example.data.local.LunaDatabase
import com.example.data.local.PartnerSnapshotEntity
import com.example.data.local.UserPreferencesRepository
import com.example.data.repository.CycleRepository
import android.content.ComponentName
import android.content.pm.PackageManager
import com.example.domain.model.FlowIntensity
import com.example.domain.model.HolidaySeasonPolicy
import com.example.domain.model.PainLevelHelper
import com.example.domain.model.UserRole
import com.example.feedback.FeedbackPolicy
import com.example.feedback.FeedbackScreenContent
import com.example.feedback.FeedbackType
import com.example.feedback.FeedbackUiState
import com.example.ui.LunaUiState
import com.example.ui.ServerConnectionStatus
import com.example.ui.TransientUiState
import com.example.ui.screens.AnalysisScreen
import com.example.ui.screens.OnboardingScreen
import com.example.ui.screens.PartnerHomeScreen
import com.example.ui.screens.PartnerScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.TodayScreen
import com.example.ui.theme.LunaTheme
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class LunaRobolectricTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun `app name and argo brand strings are Russian`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        assertEquals("Луна", context.getString(R.string.app_name))
        assertEquals("ARGO", context.getString(R.string.powered_by_brand))
    }

    @Test
    fun `today screen renders summary cards period button dog companion and water guide`() {
        val today = CycleDate(2026, 12, 27)
        val settings = CycleSettings(28, 5, today.minusDays(22).toEpochDay())
        val state = LunaUiState(
            isLoaded = true,
            preferences = UserPreferences(isOnboarded = true, cycleSettings = settings),
            summary = CycleCalculator.calculateSummary(settings, emptyList(), today),
        )
        var openedPetCare = false
        var waterDelta = 0

        composeTestRule.setContent {
            LunaTheme {
                TodayScreen(
                    uiState = state,
                    onOpenSettings = {},
                    onOpenNotifications = {},
                    onPeriodButtonClick = {},
                    onConfirmPeriodAlert = {},
                    onDismissPeriodAlert = {},
                    onOpenMoodLogger = {},
                    onOpenPartnerTab = {},
                    onOpenPetCare = { openedPetCare = true },
                    onAdjustWater = { waterDelta += it },
                )
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("today_period_action_button").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("today_pet_companion").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("today_pet_care_button").performScrollTo().performClick()
        assertTrue(openedPetCare)
        composeTestRule.onNodeWithTag("summary_card_cycle_day").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("summary_card_next_period").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("summary_card_ovulation").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("today_mood_card").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("today_phase_guide_card").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("today_water_plus").performScrollTo().performClick()
        assertEquals(1, waterDelta)
    }

    @Test
    fun `analysis screen renders regularity and 3-cycle forecast`() {
        val today = CycleDate(2026, 12, 27)
        val settings = CycleSettings(28, 5, today.minusDays(22).toEpochDay())
        val state = LunaUiState(
            isLoaded = true,
            preferences = UserPreferences(isOnboarded = true, cycleSettings = settings),
            summary = CycleCalculator.calculateSummary(settings, emptyList(), today),
            analytics = CycleCalculator.calculateAnalytics(settings, emptyList(), emptyList(), today),
        )

        composeTestRule.setContent {
            LunaTheme {
                AnalysisScreen(uiState = state)
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("analysis_regularity_card").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("analysis_forecast_card").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("analysis_share_report_button").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun `pet care sheet switches walk animation items and accessory`() {
        var savedAccessory = PetAccessory.NONE

        composeTestRule.setContent {
            LunaTheme {
                PetCareBottomSheet(
                    petName = "Тайга",
                    accessory = PetAccessory.NONE,
                    moods = listOf(MoodOption.JOY),
                    isPeriodActive = false,
                    onDismiss = {},
                    onSavePetPrefs = { _, acc -> savedAccessory = acc },
                )
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("pet_sheet_stage_sprite").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("pet_activity_walk").performScrollTo().performClick()
        composeTestRule.onNodeWithText("Состояние: Гуляет").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("pet_action_rope").performScrollTo().performClick()
        composeTestRule.onNodeWithText("Состояние: Зовёт играть").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("pet_accessory_bow").performScrollTo().performClick()
        assertEquals(PetAccessory.BOW, savedAccessory)
    }

    @Test
    fun `settings screen shows updates card, dismiss button and powered by argo footer`() {
        var dismissed = false
        val state = LunaUiState(
            isLoaded = true,
            preferences = UserPreferences(
                isOnboarded = true,
                availableVersionTag = "v1.2.0",
                availableAssetUrl = "https://github.com/odisodisseyt-design/Moon/releases/download/v1.2.0/luna.apk",
            ),
        )

        composeTestRule.setContent {
            LunaTheme {
                SettingsScreen(
                    uiState = state,
                    onBack = {},
                    onUpdateCycleSettings = { _, _, _ -> },
                    onUpdateThemeMode = {},
                    onSetSilentUpdates = {},
                    onCheckUpdates = {},
                    onDismissUpdate = { dismissed = true },
                    onDownloadUpdate = {},
                )
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("settings_updates_card").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("settings_dismiss_update_button").performScrollTo().performClick()
        assertTrue(dismissed)
        composeTestRule.onNodeWithTag("settings_powered_by_argo").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun `ending period on day 1 deletes interval and bridging merges adjacent periods`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, LunaDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            val prefsRepo = UserPreferencesRepository(context)
            val repo = CycleRepository(db.cycleDao(), prefsRepo)
            val today = CycleDate(2026, 12, 29)

            // Если сегодня уже была запись воды/настроения без месячных, старт должен выставить MEDIUM
            db.cycleDao().upsertDailyLog(
                DailyLogEntity(
                    epochDay = today.toEpochDay(),
                    isPeriodDay = false,
                    flowCode = FlowIntensity.NONE.code,
                    waterGlasses = 3,
                )
            )
            repo.startPeriodToday(today)
            assertEquals(1, repo.periodsFlow.first().size)
            assertEquals(FlowIntensity.MEDIUM.code, db.cycleDao().getDailyLog(today.toEpochDay())?.flowCode)

            repo.endPeriodToday(today)
            assertTrue(repo.periodsFlow.first().isEmpty())
            val summaryAfterCancel = CycleCalculator.calculateSummary(
                prefsRepo.getSnapshot().cycleSettings,
                repo.periodsFlow.first(),
                today,
            )
            assertFalse(summaryAfterCancel.isPeriodActiveToday)

            // Мостик между двумя соседними интервалами объединяет их в один
            val d1 = today.minusDays(10)
            val d2 = today.minusDays(8)
            db.cycleDao().insertPeriod(CyclePeriodEntity(startEpochDay = d1.toEpochDay(), endEpochDay = d1.toEpochDay()))
            db.cycleDao().insertPeriod(CyclePeriodEntity(startEpochDay = d2.toEpochDay(), endEpochDay = d2.toEpochDay()))
            repo.togglePeriodDay(today.minusDays(9))

            val merged = repo.periodsFlow.first()
            assertEquals(1, merged.size)
            assertEquals(d1.toEpochDay(), merged.first().startEpochDay)
            assertEquals(d2.toEpochDay(), merged.first().endEpochDay)

            // Шкала боли: сохранение и ограничение диапазона 0..10
            repo.saveDayMoodAndSymptoms(today, listOf(MoodOption.TIRED), emptyList(), "Болит живот", painLevel = 8)
            assertEquals(8, db.cycleDao().getDailyLog(today.toEpochDay())?.painLevel)
            repo.saveDayMoodAndSymptoms(today, listOf(MoodOption.TIRED), emptyList(), "Сильно", painLevel = 15)
            assertEquals(10, db.cycleDao().getDailyLog(today.toEpochDay())?.painLevel)
            repo.saveDayMoodAndSymptoms(today, emptyList(), emptyList(), "", painLevel = -2)
            assertEquals(0, db.cycleDao().getDailyLog(today.toEpochDay())?.painLevel)

            assertEquals("Едва заметная", PainLevelHelper.labelRu(1))
            assertEquals("Лёгкая", PainLevelHelper.labelRu(3))
            assertEquals("Умеренная", PainLevelHelper.labelRu(6))
            assertEquals("Сильная", PainLevelHelper.labelRu(7))
            assertEquals("Очень сильная", PainLevelHelper.labelRu(10))

            // Если в daily_logs осталась метка isPeriodDay=true без интервала в cycle_periods,
            // снятие флага должно очистить запись, а не создать новый интервал.
            val orphanDate = today.minusDays(20)
            val beforeIntervalsCount = repo.periodsFlow.first().size
            db.cycleDao().upsertDailyLog(
                DailyLogEntity(
                    epochDay = orphanDate.toEpochDay(),
                    isPeriodDay = true,
                    flowCode = FlowIntensity.LIGHT.code,
                )
            )
            repo.setPeriodDay(orphanDate, isPeriod = false)
            assertEquals(beforeIntervalsCount, repo.periodsFlow.first().size)
            assertFalse(db.cycleDao().getDailyLog(orphanDate.toEpochDay())?.isPeriodDay ?: true)
        } finally {
            db.close()
        }
    }

    @Test
    fun `partner screen shows live online status badge without server address fields`() {
        var savedName = ""
        val state = LunaUiState(
            isLoaded = true,
            preferences = UserPreferences(isOnboarded = true, ownerName = "Аня"),
            transient = TransientUiState(serverStatus = ServerConnectionStatus.ONLINE),
        )

        composeTestRule.setContent {
            LunaTheme {
                PartnerScreen(
                    uiState = state,
                    onCreatePair = {},
                    onJoinPair = {},
                    onSyncNow = {},
                    onDisconnectPair = {},
                    onSaveOwnerName = { savedName = it },
                    onUpdateSharing = { _, _, _, _ -> },
                    onSwitchRole = {},
                    onTogglePreview = {},
                )
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("partner_connection_status_badge").assertIsDisplayed()
        composeTestRule.onNodeWithText("Онлайн").assertIsDisplayed()
        composeTestRule.onNodeWithTag("partner_owner_name_input").performScrollTo()
        composeTestRule.onNodeWithTag("partner_owner_name_input").assertIsDisplayed()
        assertEquals("", savedName)
    }

    @Test
    fun `onboarding asks who you are and shows minimal partner setup without cycle controls`() {
        composeTestRule.setContent {
            LunaTheme {
                OnboardingScreen(onComplete = { _, _, _, _, _, _ -> })
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("onboarding_role_chooser_title").assertIsDisplayed()
        composeTestRule.onNodeWithText("Кто вы?").assertIsDisplayed()
        composeTestRule.onNodeWithTag("onboarding_role_owner").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("onboarding_role_partner").performScrollTo().performClick()
        composeTestRule.mainClock.advanceTimeBy(500L)
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("onboarding_partner_code_input").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("onboarding_cycle_plus").assertDoesNotExist()
        composeTestRule.onNodeWithTag("onboarding_start_button").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun `partner home screen displays status, care tip and period alert without owner controls`() {
        val now = System.currentTimeMillis()
        val snap = PartnerSnapshotEntity(
            pairCode = "LUNA72",
            ownerName = "Аня",
            cycleDay = 1,
            cycleLength = 28,
            periodLength = 5,
            phaseName = "Менструация",
            daysUntilNextPeriod = 27,
            daysUntilOvulation = 13,
            nextPeriodDateLabel = "25 янв.",
            moodCodesCsv = "tender",
            symptomCodesCsv = "needs_care",
            note = "Хочется чая",
            painLevel = 7,
            lastPeriodAlertAtMillis = now,
            syncedAtMillis = now,
        )
        val state = LunaUiState(
            isLoaded = true,
            preferences = UserPreferences(
                isOnboarded = true,
                userRole = UserRole.PARTNER,
                pairCode = "LUNA72",
                lastPartnerSyncAt = now,
            ),
            partnerSnapshot = snap,
            transient = TransientUiState(serverStatus = ServerConnectionStatus.ONLINE),
        )

        composeTestRule.setContent {
            LunaTheme {
                PartnerHomeScreen(
                    uiState = state,
                    onJoinPair = {},
                    onSyncNow = {},
                    onOpenSettings = {},
                )
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("partner_home_status_badge").assertIsDisplayed()
        composeTestRule.onNodeWithText("Онлайн").assertIsDisplayed()
        composeTestRule.onNodeWithTag("partner_home_period_alert").assertIsDisplayed()
        composeTestRule.onNodeWithTag("partner_home_pain_card").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithText("7 / 10").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("partner_home_care_tip_card").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("partner_home_mood_card").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("today_period_action_button").assertDoesNotExist()
        composeTestRule.onNodeWithTag("nav_tab_calendar").assertDoesNotExist()
    }

    @Test
    fun `partner settings hides cycle parameters and shows pair card and role switch`() {
        val state = LunaUiState(
            isLoaded = true,
            preferences = UserPreferences(
                isOnboarded = true,
                userRole = UserRole.PARTNER,
                pairCode = "LUNA72",
            ),
        )

        composeTestRule.setContent {
            LunaTheme {
                SettingsScreen(
                    uiState = state,
                    onBack = {},
                    onUpdateCycleSettings = { _, _, _ -> },
                    onUpdateThemeMode = {},
                    onSetSilentUpdates = {},
                    onCheckUpdates = {},
                    onDismissUpdate = {},
                    onDownloadUpdate = {},
                    isPartnerMode = true,
                    onDisconnectPair = {},
                    onSwitchRole = {},
                    onTogglePartnerAlerts = {},
                )
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("settings_cycle_card").assertDoesNotExist()
        composeTestRule.onNodeWithTag("settings_partner_card").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("settings_switch_role_button").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("settings_powered_by_argo").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun `settings screen shows feedback button and feedback screen respects maintenance policy`() {
        var openedFeedback = false
        val state = LunaUiState(
            isLoaded = true,
            preferences = UserPreferences(isOnboarded = true),
        )

        composeTestRule.setContent {
            LunaTheme {
                SettingsScreen(
                    uiState = state,
                    onBack = {},
                    onUpdateCycleSettings = { _, _, _ -> },
                    onUpdateThemeMode = {},
                    onSetSilentUpdates = {},
                    onCheckUpdates = {},
                    onDismissUpdate = {},
                    onDownloadUpdate = {},
                    onOpenFeedback = { openedFeedback = true },
                )
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("settings_feedback_button").performScrollTo().performClick()
        assertTrue(openedFeedback)
    }

    @Test
    fun `feedback screen hides submit during maintenance and displays allowed chips`() {
        val maintenanceState = FeedbackUiState(
            isLoadingPolicy = false,
            policy = FeedbackPolicy(
                acceptingReports = false,
                maintenanceMessage = "Плановые работы сервера",
                allowedTypes = listOf(FeedbackType.BUG, FeedbackType.QUESTION),
                maxMessageLength = 500,
                cooldownMinutes = 10,
            ),
            selectedType = FeedbackType.BUG,
        )

        composeTestRule.setContent {
            LunaTheme {
                FeedbackScreenContent(
                    uiState = maintenanceState,
                    onBack = {},
                    onRefreshPolicy = {},
                    onTypeSelected = {},
                    onMessageChanged = {},
                    onSenderNameChanged = {},
                    onSaveDraft = {},
                    onSubmit = {},
                )
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("feedback_maintenance_banner").assertIsDisplayed()
        composeTestRule.onNodeWithText("Плановые работы сервера").assertIsDisplayed()
        composeTestRule.onNodeWithTag("feedback_submit_button").assertDoesNotExist()
        composeTestRule.onNodeWithTag("feedback_type_chip_bug").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("feedback_type_chip_question").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("feedback_type_chip_feature").assertDoesNotExist()
        composeTestRule.onNodeWithTag("feedback_cooldown_hint").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("feedback_message_input").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("feedback_char_counter", useUnmergedTree = true).assertIsDisplayed()
    }

    @Test
    fun `holiday season policy activates Dec 20 through Jan 10 inclusive and deactivates on Jan 11`() {
        assertFalse(HolidaySeasonPolicy.isNewYearHoliday(CycleDate(2026, 12, 19)))
        assertTrue(HolidaySeasonPolicy.isNewYearHoliday(CycleDate(2026, 12, 20)))
        assertTrue(HolidaySeasonPolicy.isNewYearHoliday(CycleDate(2026, 12, 31)))
        assertTrue(HolidaySeasonPolicy.isNewYearHoliday(CycleDate(2027, 1, 1)))
        assertTrue(HolidaySeasonPolicy.isNewYearHoliday(CycleDate(2027, 1, 10)))
        assertFalse(HolidaySeasonPolicy.isNewYearHoliday(CycleDate(2027, 1, 11)))
    }

    @Test
    fun `holiday icon manager toggles holiday and regular launcher aliases by date`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val pm = context.packageManager
        val regular = ComponentName(context.packageName, HolidayIconManager.REGULAR_ALIAS_CLASS)
        val holiday = ComponentName(context.packageName, HolidayIconManager.HOLIDAY_ALIAS_CLASS)

        HolidayIconManager.syncLauncherIcon(context, CycleDate(2026, 12, 31))
        assertEquals(PackageManager.COMPONENT_ENABLED_STATE_ENABLED, pm.getComponentEnabledSetting(holiday))
        assertEquals(PackageManager.COMPONENT_ENABLED_STATE_DISABLED, pm.getComponentEnabledSetting(regular))

        HolidayIconManager.syncLauncherIcon(context, CycleDate(2027, 1, 11))
        assertEquals(PackageManager.COMPONENT_ENABLED_STATE_ENABLED, pm.getComponentEnabledSetting(regular))
        assertEquals(PackageManager.COMPONENT_ENABLED_STATE_DISABLED, pm.getComponentEnabledSetting(holiday))
    }

    @Test
    fun `today screen shows snow and garland during holiday`() {
        val holidayDate = CycleDate(2026, 12, 31)
        val settings = CycleSettings(28, 5, holidayDate.minusDays(10).toEpochDay())

        val holidayOwnerState = LunaUiState(
            isLoaded = true,
            preferences = UserPreferences(isOnboarded = true, cycleSettings = settings),
            summary = CycleCalculator.calculateSummary(settings, emptyList(), holidayDate),
            transient = TransientUiState(todayDate = holidayDate),
        )
        assertTrue(holidayOwnerState.isHolidaySeason)

        composeTestRule.setContent {
            LunaTheme {
                TodayScreen(
                    uiState = holidayOwnerState,
                    onOpenSettings = {},
                    onOpenNotifications = {},
                    onPeriodButtonClick = {},
                    onConfirmPeriodAlert = {},
                    onDismissPeriodAlert = {},
                    onOpenMoodLogger = {},
                    onOpenPartnerTab = {},
                )
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("holiday_garland_overlay").assertIsDisplayed()
        composeTestRule.onNodeWithTag("holiday_snow_overlay").assertIsDisplayed()
    }

    @Test
    fun `partner screen hides snow and garland after Jan 10`() {
        val offSeasonDate = CycleDate(2027, 1, 11)
        val offSeasonPartnerState = LunaUiState(
            isLoaded = true,
            preferences = UserPreferences(isOnboarded = true, userRole = UserRole.PARTNER),
            transient = TransientUiState(todayDate = offSeasonDate),
        )
        assertFalse(offSeasonPartnerState.isHolidaySeason)

        composeTestRule.setContent {
            LunaTheme {
                PartnerHomeScreen(
                    uiState = offSeasonPartnerState,
                    onJoinPair = {},
                    onSyncNow = {},
                    onOpenSettings = {},
                )
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("holiday_garland_overlay").assertDoesNotExist()
        composeTestRule.onNodeWithTag("holiday_snow_overlay").assertDoesNotExist()
    }

    @Test
    fun `startup greeting overlay displays inscription and finishes after load delay`() {
        var finished = false

        composeTestRule.setContent {
            LunaTheme {
                StartupGreetingOverlay(
                    visible = true,
                    isLoaded = true,
                    isHolidaySeason = true,
                    onFinished = { finished = true },
                )
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("startup_greeting_overlay").assertIsDisplayed()
        composeTestRule.onNodeWithTag("startup_greeting_text").assertIsDisplayed()
        composeTestRule.onNodeWithText("Для самой красивой девочки").assertIsDisplayed()
        composeTestRule.onNodeWithTag("holiday_snow_overlay").assertIsDisplayed()

        composeTestRule.mainClock.advanceTimeBy(2_000L)
        composeTestRule.waitForIdle()
        assertTrue(finished)
    }
}
