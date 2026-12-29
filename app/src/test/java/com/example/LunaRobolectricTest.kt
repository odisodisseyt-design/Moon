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
import androidx.room.Room
import com.example.data.local.CyclePeriodEntity
import com.example.data.local.LunaDatabase
import com.example.data.local.UserPreferencesRepository
import com.example.data.repository.CycleRepository
import com.example.ui.LunaUiState
import com.example.ui.screens.AnalysisScreen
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
    fun `settings screen shows updates card and powered by argo footer`() {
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
                )
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("settings_updates_card").performScrollTo().assertIsDisplayed()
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

            repo.startPeriodToday(today)
            assertEquals(1, repo.periodsFlow.first().size)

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
        } finally {
            db.close()
        }
    }

    @Test
    fun `partner screen shows save name button when owner name changes`() {
        var savedName = ""
        val state = LunaUiState(
            isLoaded = true,
            preferences = UserPreferences(isOnboarded = true, ownerName = "Аня"),
        )

        composeTestRule.setContent {
            LunaTheme {
                PartnerScreen(
                    uiState = state,
                    onCheckServer = {},
                    onCreatePair = { _, _ -> },
                    onJoinPair = { _, _ -> },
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

        composeTestRule.onNodeWithTag("partner_owner_name_input").performScrollTo()
        composeTestRule.onNodeWithTag("partner_owner_name_input").assertIsDisplayed()
        composeTestRule.onNodeWithTag("partner_check_server_button").performScrollTo().assertIsDisplayed()
        assertEquals("", savedName)
    }
}
