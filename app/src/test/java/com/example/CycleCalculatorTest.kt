package com.example

import com.example.domain.calculator.CycleCalculator
import com.example.domain.calculator.DayLogSnapshot
import com.example.domain.calculator.PeriodInterval
import com.example.domain.model.ConceptionChance
import com.example.domain.model.CycleDate
import com.example.domain.model.CyclePhase
import com.example.domain.model.CycleSettings
import com.example.domain.model.CycleRegularity
import com.example.domain.model.FlowIntensity
import com.example.domain.model.MoodOption
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CycleCalculatorTest {

    @Test
    fun `cycle date epoch roundtrip and leap year check`() {
        val dates = listOf(
            CycleDate(2024, 2, 29),
            CycleDate(2026, 12, 27),
            CycleDate(2027, 1, 5),
        )
        for (date in dates) {
            assertEquals(date, CycleDate.fromEpochDay(date.toEpochDay()))
        }
        assertTrue(CycleDate.isLeapYear(2024))
        assertFalse(CycleDate.isLeapYear(2026))
        assertEquals(29, CycleDate.daysInMonth(2024, 2))
        assertEquals(28, CycleDate.daysInMonth(2026, 2))
    }

    @Test
    fun `calculate summary computes cycle day, next period and ovulation automatically`() {
        val start = CycleDate(2026, 12, 5)
        val today = CycleDate(2026, 12, 27) // 23-й день 28-дневного цикла
        val settings = CycleSettings(
            cycleLength = 28,
            periodLength = 5,
            lastPeriodStartEpochDay = start.toEpochDay(),
        )

        val summary = CycleCalculator.calculateSummary(
            settings = settings,
            confirmedIntervals = listOf(PeriodInterval(start.toEpochDay(), start.plusDays(4).toEpochDay())),
            today = today,
        )

        assertEquals(23, summary.cycleDay)
        assertEquals(CyclePhase.LUTEAL, summary.currentPhase)
        assertEquals(ConceptionChance.LOW, summary.conceptionChance)
        assertEquals(6, summary.daysUntilNextPeriod)
        assertEquals(CycleDate(2027, 1, 2), summary.nextPeriodDate)
        assertEquals(14, summary.ovulationDayInCycle)
        assertFalse(summary.isPeriodActiveToday)
    }

    @Test
    fun `calculate summary handles active period and ovulation day boundaries`() {
        val start = CycleDate(2026, 12, 10)
        val settings = CycleSettings(
            cycleLength = 21, // Короткий цикл (пограничный случай)
            periodLength = 5,
            lastPeriodStartEpochDay = start.toEpochDay(),
        )

        val day2Summary = CycleCalculator.calculateSummary(
            settings = settings,
            confirmedIntervals = listOf(PeriodInterval(start.toEpochDay(), start.plusDays(4).toEpochDay())),
            today = start.plusDays(1),
        )
        assertTrue(day2Summary.isPeriodActiveToday)
        assertEquals(2, day2Summary.currentPeriodDayNumber)
        assertEquals(CyclePhase.MENSTRUATION, day2Summary.currentPhase)
        // Для 21-дневного цикла овуляция ограничена безопасным диапазоном
        assertEquals(7, day2Summary.ovulationDayInCycle)

        val ovulationSummary = CycleCalculator.calculateSummary(
            settings = settings,
            confirmedIntervals = listOf(PeriodInterval(start.toEpochDay(), start.plusDays(4).toEpochDay())),
            today = start.plusDays(6), // 7-й день
        )
        assertEquals(CyclePhase.OVULATION, ovulationSummary.currentPhase)
        assertEquals(ConceptionChance.HIGH, ovulationSummary.conceptionChance)
        assertEquals(0, ovulationSummary.daysUntilOvulation)
    }

    @Test
    fun `build month grid marks confirmed period days and analytics guards empty data`() {
        val start = CycleDate(2026, 12, 10)
        val settings = CycleSettings(28, 5, start.toEpochDay())
        val interval = PeriodInterval(start.toEpochDay(), start.plusDays(4).toEpochDay())
        val log = DayLogSnapshot(
            epochDay = start.toEpochDay(),
            isPeriodDay = true,
            moods = listOf(MoodOption.CALM),
            symptoms = emptyList(),
            note = "Тепло",
            flowIntensity = FlowIntensity.MEDIUM,
            waterGlasses = 5,
        )

        val grid = CycleCalculator.buildMonthGrid(
            year = 2026,
            month = 12,
            settings = settings,
            confirmedIntervals = listOf(interval),
            logsByEpochDay = mapOf(start.toEpochDay() to log),
            today = CycleDate(2026, 12, 12),
        )

        val dec10 = grid.first { it.date == CycleDate(2026, 12, 10) }
        assertTrue(dec10.isConfirmedPeriod)
        assertTrue(dec10.hasMoodOrSymptomLog)
        assertEquals(FlowIntensity.MEDIUM, dec10.flowIntensity)
        assertEquals(5, dec10.waterGlasses)

        val emptyAnalytics = CycleCalculator.calculateAnalytics(settings, emptyList(), emptyList())
        assertEquals(28, emptyAnalytics.averageCycleLength)
        assertEquals(5, emptyAnalytics.averagePeriodLength)
        assertEquals(0, emptyAnalytics.totalLoggedDays)
        assertEquals(CycleRegularity.INSUFFICIENT, emptyAnalytics.regularity)
        assertEquals(3, emptyAnalytics.upcomingForecast.size)
    }

    @Test
    fun `calculate analytics computes regularity history and hydration averages`() {
        val c1 = CycleDate(2026, 10, 1)
        val c2 = c1.plusDays(28)
        val c3 = c2.plusDays(29)
        val today = c3.plusDays(10)
        val settings = CycleSettings(28, 5, c3.toEpochDay())

        val intervals = listOf(
            PeriodInterval(c1.toEpochDay(), c1.plusDays(4).toEpochDay()),
            PeriodInterval(c2.toEpochDay(), c2.plusDays(4).toEpochDay()),
            PeriodInterval(c3.toEpochDay(), c3.plusDays(4).toEpochDay()),
        )
        val logs = listOf(
            DayLogSnapshot(today.toEpochDay(), false, listOf(MoodOption.JOY), emptyList(), "", waterGlasses = 6, sleepHours = 8),
            DayLogSnapshot(today.minusDays(1).toEpochDay(), false, emptyList(), emptyList(), "", waterGlasses = 4, sleepHours = 7),
        )

        val analytics = CycleCalculator.calculateAnalytics(settings, intervals, logs, today)
        assertEquals(CycleRegularity.REGULAR, analytics.regularity)
        assertEquals(28, analytics.minCycleLength)
        assertEquals(29, analytics.maxCycleLength)
        assertEquals(3, analytics.history.size)
        assertEquals(3, analytics.upcomingForecast.size)
        assertEquals(5.0f, analytics.averageWaterGlasses ?: 0f, 0.01f)
        assertEquals(7.5f, analytics.averageSleepHours ?: 0f, 0.01f)
    }

    @Test
    fun `ended period stops showing menstruation phase and predicted tail days`() {
        val start = CycleDate(2026, 12, 10)
        val settings = CycleSettings(cycleLength = 28, periodLength = 5, lastPeriodStartEpochDay = start.toEpochDay())
        // Девушка завершила месячные на 3-й день (10..12 дек.)
        val shortConfirmed = listOf(PeriodInterval(start.toEpochDay(), start.plusDays(2).toEpochDay()))
        val day4 = start.plusDays(3)

        val summary = CycleCalculator.calculateSummary(settings, shortConfirmed, today = day4)
        assertFalse(summary.isPeriodActiveToday)
        assertEquals(CyclePhase.FOLLICULAR, summary.currentPhase)

        val grid = CycleCalculator.buildMonthGrid(
            year = 2026,
            month = 12,
            settings = settings,
            confirmedIntervals = shortConfirmed,
            logsByEpochDay = emptyMap(),
            today = day4,
        )
        val dec13 = grid.first { it.date == day4 }
        assertFalse(dec13.isConfirmedPeriod)
        assertFalse(dec13.isPredictedPeriod)
        assertEquals(CyclePhase.FOLLICULAR, dec13.phase)
    }
}
