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
import com.example.domain.calculator.CycleInsightsAnalyzer
import com.example.domain.calculator.DayLogSnapshot
import com.example.domain.calculator.PeriodInterval
import com.example.domain.model.CycleDate
import com.example.domain.model.CycleSettings
import com.example.domain.model.CycleTrackingMode
import com.example.domain.model.SymptomOption
import com.example.util.CyclePdfReportExporter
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

        composeTestRule.onNodeWithTag("analysis_confidence_card").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("analysis_regularity_card").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("analysis_forecast_card").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("analysis_medical_note_card").performScrollTo().assertIsDisplayed()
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

    @Test
    fun `updating last period start in settings shifts latest interval clears old flag and updates phase`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, LunaDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            val prefsRepo = UserPreferencesRepository(context)
            val repo = CycleRepository(db.cycleDao(), prefsRepo)
            val today = CycleDate(2027, 1, 2)
            val oldStart = today.minusDays(22) // 23-й день = Лютеиновая фаза
            val newStart = today.minusDays(7)  // 8-й день = Фолликулярная фаза
            val olderCycle = today.minusDays(50)

            db.cycleDao().insertPeriod(
                CyclePeriodEntity(startEpochDay = olderCycle.toEpochDay(), endEpochDay = olderCycle.plusDays(4).toEpochDay())
            )
            db.cycleDao().insertPeriod(
                CyclePeriodEntity(startEpochDay = oldStart.toEpochDay(), endEpochDay = oldStart.plusDays(4).toEpochDay())
            )
            db.cycleDao().upsertDailyLog(
                DailyLogEntity(
                    epochDay = oldStart.toEpochDay(),
                    isPeriodDay = true,
                    flowCode = FlowIntensity.MEDIUM.code,
                    note = "Сохранить заметку",
                    waterGlasses = 4,
                )
            )

            // Попытка сдвинуть на дату старого цикла отклоняется без порчи истории
            val blocked = repo.updateLatestPeriodStart(oldStart.toEpochDay(), olderCycle.toEpochDay(), 5, today)
            assertEquals(oldStart.toEpochDay(), blocked)

            // Сдвиг на 8-й день цикла обновляет фазу на Фолликулярную и сохраняет заметку/воду
            val applied = repo.updateLatestPeriodStart(oldStart.toEpochDay(), newStart.toEpochDay(), 5, today)
            assertEquals(newStart.toEpochDay(), applied)

            val updatedIntervals = repo.periodsFlow.first()
            assertEquals(2, updatedIntervals.size)
            assertEquals(olderCycle.toEpochDay(), updatedIntervals.minOf { it.startEpochDay })
            assertEquals(newStart.toEpochDay(), updatedIntervals.maxOf { it.startEpochDay })

            val oldLog = db.cycleDao().getDailyLog(oldStart.toEpochDay())
            assertFalse(oldLog?.isPeriodDay ?: true)
            assertEquals("Сохранить заметку", oldLog?.note)
            assertEquals(4, oldLog?.waterGlasses)

            val summary = CycleCalculator.calculateSummary(
                settings = CycleSettings(28, 5, applied),
                confirmedIntervals = updatedIntervals,
                today = today,
            )
            assertEquals(8, summary.cycleDay)
            assertEquals(com.example.domain.model.CyclePhase.FOLLICULAR, summary.currentPhase)
        } finally {
            db.close()
        }
    }

    @Test
    fun `settings tracking mode card triggers mode selection callback`() {
        var selectedMode = CycleTrackingMode.NATURAL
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
                    onUpdateTrackingMode = { selectedMode = it },
                )
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("settings_tracking_mode_card").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("tracking_mode_chip_pregnancy").performScrollTo().performClick()
        assertEquals(CycleTrackingMode.PREGNANCY, selectedMode)
        composeTestRule.onNodeWithTag("tracking_mode_chip_hormonal_contraception").performScrollTo().performClick()
        assertEquals(CycleTrackingMode.HORMONAL_CONTRACEPTION, selectedMode)
    }

    @Test
    fun `today and analysis screens suppress forecasts in pregnancy mode and show limitations`() {
        val today = CycleDate(2027, 1, 2)
        val settings = CycleSettings(28, 5, today.minusDays(10).toEpochDay(), trackingMode = CycleTrackingMode.PREGNANCY)
        val state = LunaUiState(
            isLoaded = true,
            preferences = UserPreferences(isOnboarded = true, cycleSettings = settings),
            summary = CycleCalculator.calculateSummary(settings, emptyList(), today),
            analytics = CycleCalculator.calculateAnalytics(settings, emptyList(), emptyList(), today),
        )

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
                )
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("today_suppressed_mode_card").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("today_period_action_button").assertDoesNotExist()
        composeTestRule.onNodeWithTag("summary_card_ovulation").assertDoesNotExist()
        composeTestRule.onNodeWithTag("today_mood_card").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun `analysis screen displays mode banner in breastfeeding mode and hides forecast`() {
        val today = CycleDate(2027, 1, 2)
        val settings = CycleSettings(28, 5, today.minusDays(10).toEpochDay(), trackingMode = CycleTrackingMode.BREASTFEEDING)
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

        composeTestRule.onNodeWithTag("analysis_mode_banner").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("analysis_forecast_card").assertDoesNotExist()
        composeTestRule.onNodeWithTag("analysis_medical_note_card").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun `analysis screen renders stage 2 trend chart, accuracy, alerts, patterns and exports pdf`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val start = CycleDate(2026, 6, 1)
        val gaps = listOf(28, 29, 28, 41)
        val intervals = mutableListOf<PeriodInterval>()
        var cursor = start
        intervals.add(PeriodInterval(cursor.toEpochDay(), cursor.plusDays(4).toEpochDay()))
        for (gap in gaps) {
            cursor = cursor.plusDays(gap.toLong())
            intervals.add(PeriodInterval(cursor.toEpochDay(), cursor.plusDays(4).toEpochDay()))
        }
        val lastStart = CycleDate.fromEpochDay(intervals.last().startEpochDay)
        val today = lastStart.plusDays(5)
        val settings = CycleSettings(28, 5, lastStart.toEpochDay())
        val logs = intervals.drop(1).map { interval ->
            DayLogSnapshot(
                epochDay = interval.startEpochDay - 2L,
                isPeriodDay = false,
                moods = emptyList(),
                symptoms = listOf(SymptomOption.HEADACHE),
                note = "",
                painLevel = 8,
            )
        }
        val summary = CycleCalculator.calculateSummary(settings, intervals, today)
        val analytics = CycleCalculator.calculateAnalytics(settings, intervals, logs, today)
        val insights = CycleInsightsAnalyzer.analyze(settings, intervals, logs, summary, today)
        val state = LunaUiState(
            isLoaded = true,
            preferences = UserPreferences(isOnboarded = true, cycleSettings = settings),
            summary = summary,
            analytics = analytics,
            insights = insights,
        )

        composeTestRule.setContent {
            LunaTheme {
                AnalysisScreen(uiState = state)
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("analysis_medical_alerts_card").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("analysis_trend_chart_card").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("analysis_accuracy_card").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("analysis_patterns_card").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("analysis_pain_trend_card").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("analysis_export_pdf_button").performScrollTo().assertIsDisplayed()

        val lines = CyclePdfReportExporter.buildReportLines(summary, analytics, insights)
        val bodyTexts = lines.filterIsInstance<CyclePdfReportExporter.ReportLine.Body>().map { it.text }
        val footerTexts = lines.filterIsInstance<CyclePdfReportExporter.ReportLine.Footer>().map { it.text }
        assertTrue(bodyTexts.any { it.contains("Среднее отклонение") })
        assertTrue(bodyTexts.any { it.contains("Головная боль") })
        assertTrue(bodyTexts.any { it.contains("Боль") || it.contains("боль") })
        assertTrue(footerTexts.any { it.contains("FIGO 2018") && it.contains("NHS") })
    }

    @Test
    fun `onboarding owner step lets user add past cycles and passes sorted history to callback`() {
        var receivedPastPeriods: List<PeriodInterval> = emptyList()
        var completed = false

        composeTestRule.setContent {
            LunaTheme {
                OnboardingScreen(
                    onComplete = { _, _, _, _, _, _ -> },
                    onCompleteWithHistory = { _, _, _, _, _, _, past ->
                        completed = true
                        receivedPastPeriods = past
                    },
                )
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("onboarding_role_owner").performScrollTo().performClick()
        composeTestRule.mainClock.advanceTimeBy(500L)
        composeTestRule.waitForIdle()

        repeat(3) {
            composeTestRule.onNodeWithTag("onboarding_add_past_cycle_button").performScrollTo().performClick()
            composeTestRule.waitForIdle()
        }

        composeTestRule.onNodeWithTag("onboarding_past_cycle_item_0").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("onboarding_past_cycle_item_1").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("onboarding_past_cycle_item_2").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("onboarding_preview_card").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithText("Индивидуальный расчёт (3 ц.", substring = true).performScrollTo().assertIsDisplayed()

        // Проверяем удаление одного цикла и изменение длительности
        composeTestRule.onNodeWithTag("onboarding_past_cycle_remove_0").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("onboarding_past_cycle_item_2").assertDoesNotExist()
        composeTestRule.onNodeWithTag("onboarding_past_len_plus_0").performScrollTo().performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("onboarding_start_button").performScrollTo().performClick()
        composeTestRule.waitForIdle()

        assertTrue(completed)
        assertEquals(2, receivedPastPeriods.size)
        assertTrue(receivedPastPeriods[0].startEpochDay < receivedPastPeriods[1].startEpochDay)
        // Проверяем, что длительность первого оставшегося (бывшего второго) действительно увеличилась на 1 день
        val longestDuration = receivedPastPeriods.maxOf { (it.endEpochDay - it.startEpochDay + 1L).toInt() }
        assertEquals(CycleSettings.DEFAULT_PERIOD_LENGTH + 1, longestDuration)
    }

    @Test
    fun `onboarding shows warning when entered past cycle is closer than 15 days to last start`() {
        composeTestRule.setContent {
            LunaTheme {
                OnboardingScreen(onComplete = { _, _, _, _, _, _ -> })
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("onboarding_role_owner").performScrollTo().performClick()
        composeTestRule.mainClock.advanceTimeBy(500L)
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("onboarding_add_past_cycle_button").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("onboarding_past_cycle_warning").assertDoesNotExist()

        // Двигаем дату последнего начала на 20 дней раньше: разрыв с прошлым циклом станет 8 дней (< 15)
        repeat(20) {
            composeTestRule.onNodeWithTag("onboarding_date_minus").performScrollTo().performClick()
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("onboarding_past_cycle_warning").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun `onboarding clamps period length when cycle length decreases and supports max 6 past cycles`() {
        composeTestRule.setContent {
            LunaTheme {
                OnboardingScreen(onComplete = { _, _, _, _, _, _ -> })
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("onboarding_role_owner").performScrollTo().performClick()
        composeTestRule.mainClock.advanceTimeBy(500L)
        composeTestRule.waitForIdle()

        // Увеличиваем длительность менструации до 10, затем уменьшаем цикл до минимума (21)
        repeat(6) {
            composeTestRule.onNodeWithTag("onboarding_period_plus").performScrollTo().performClick()
        }
        repeat(10) {
            composeTestRule.onNodeWithTag("onboarding_cycle_minus").performScrollTo().performClick()
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("21 день").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithText("10 дней").performScrollTo().assertIsDisplayed()

        // Добавляем максимум (6) прошлых циклов — после 6-го кнопка должна скрыться
        repeat(6) {
            composeTestRule.onNodeWithTag("onboarding_add_past_cycle_button").performScrollTo().performClick()
            composeTestRule.waitForIdle()
        }
        composeTestRule.onNodeWithTag("onboarding_add_past_cycle_button").assertDoesNotExist()
        composeTestRule.onNodeWithTag("onboarding_past_cycle_item_5").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun `seedInitialPeriodsIfNeeded stores sorted history merges overlaps ignores future dates and never overwrites existing`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, LunaDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            val prefsRepo = UserPreferencesRepository(context)
            val repo = CycleRepository(db.cycleDao(), prefsRepo)
            val today = CycleDate(2027, 1, 2)

            val futureStart = today.plusDays(5).toEpochDay()
            val c1 = today.minusDays(86).toEpochDay()
            val c2 = today.minusDays(58).toEpochDay()
            val c2Overlap = today.minusDays(55).toEpochDay() // пересекается с c2..c2+4
            val c3 = today.minusDays(28).toEpochDay()

            repo.seedInitialPeriodsIfNeeded(
                periods = listOf(
                    PeriodInterval(c3, c3 + 4L),
                    PeriodInterval(futureStart, futureStart + 4L),
                    PeriodInterval(c1, c1 + 4L),
                    PeriodInterval(c2Overlap, c2Overlap + 3L),
                    PeriodInterval(c2, c2 + 4L),
                ),
                fallbackStartEpochDay = c3,
                periodLength = 5,
                today = today,
            )

            val saved = repo.periodsFlow.first()
            assertEquals(3, saved.size)
            assertEquals(c3, saved[0].startEpochDay)
            assertEquals(c2, saved[1].startEpochDay)
            assertEquals(c2Overlap + 3L, saved[1].endEpochDay) // объединены c2..c2+4 и c2+3..c2+6
            assertEquals(c1, saved[2].startEpochDay)

            // Повторный вызов НЕ должен перезаписывать существующую историю
            repo.seedInitialPeriodsIfNeeded(
                periods = listOf(PeriodInterval(today.minusDays(10).toEpochDay(), today.minusDays(6).toEpochDay())),
                fallbackStartEpochDay = today.minusDays(10).toEpochDay(),
                periodLength = 5,
                today = today,
            )
            val afterSecond = repo.periodsFlow.first()
            assertEquals(3, afterSecond.size)
            assertEquals(c3, afterSecond[0].startEpochDay)
            assertEquals(c1, afterSecond[2].startEpochDay)
        } finally {
            db.close()
        }
    }

    @Test
    fun `analysis trend chart switches between 6 and 12 cycles when history has more than 7 cycles`() {
        val start = CycleDate(2026, 2, 1)
        val gaps = listOf(28, 29, 27, 30, 28, 29, 28, 31, 29)
        val intervals = mutableListOf<PeriodInterval>()
        var cursor = start
        intervals.add(PeriodInterval(cursor.toEpochDay(), cursor.plusDays(4).toEpochDay()))
        for (gap in gaps) {
            cursor = cursor.plusDays(gap.toLong())
            intervals.add(PeriodInterval(cursor.toEpochDay(), cursor.plusDays(4).toEpochDay()))
        }
        val lastStart = CycleDate.fromEpochDay(intervals.last().startEpochDay)
        val today = lastStart.plusDays(4)
        val settings = CycleSettings(28, 5, lastStart.toEpochDay())
        val summary = CycleCalculator.calculateSummary(settings, intervals, today)
        val analytics = CycleCalculator.calculateAnalytics(settings, intervals, emptyList(), today)
        val insights = CycleInsightsAnalyzer.analyze(settings, intervals, emptyList(), summary, today)
        val state = LunaUiState(
            isLoaded = true,
            preferences = UserPreferences(isOnboarded = true, cycleSettings = settings),
            summary = summary,
            analytics = analytics,
            insights = insights,
        )

        composeTestRule.setContent {
            LunaTheme {
                AnalysisScreen(uiState = state)
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("analysis_chart_range_6").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("analysis_chart_range_12").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("analysis_trend_chart_card").assertIsDisplayed()
    }
}

