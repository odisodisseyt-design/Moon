package com.example

import com.example.domain.calculator.CycleCalculator
import com.example.domain.calculator.DayLogSnapshot
import com.example.domain.calculator.PeriodInterval
import com.example.domain.model.ConceptionChance
import com.example.domain.model.CycleDate
import com.example.domain.model.CyclePhase
import com.example.domain.model.CycleSettings
import com.example.domain.model.CycleRegularity
import com.example.domain.model.CycleTrackingMode
import com.example.domain.model.FlowIntensity
import com.example.domain.model.MoodOption
import com.example.domain.model.PredictionConfidence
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

    @Test
    fun `28-day cycle transitions across all four phases and hits zero days on expected start`() {
        val start = CycleDate(2026, 12, 1)
        val settings = CycleSettings(cycleLength = 28, periodLength = 5, lastPeriodStartEpochDay = start.toEpochDay())
        val confirmed = listOf(PeriodInterval(start.toEpochDay(), start.plusDays(4).toEpochDay()))

        fun phaseAtOffset(offset: Long): CyclePhase =
            CycleCalculator.calculateSummary(settings, confirmed, start.plusDays(offset)).currentPhase

        // Дни 1..5 — Менструация
        assertEquals(CyclePhase.MENSTRUATION, phaseAtOffset(0))
        assertEquals(CyclePhase.MENSTRUATION, phaseAtOffset(4))
        // Дни 6..12 — Фолликулярная фаза
        assertEquals(CyclePhase.FOLLICULAR, phaseAtOffset(5))
        assertEquals(CyclePhase.FOLLICULAR, phaseAtOffset(11))
        // Дни 13..15 — Овуляция (14 ± 1)
        assertEquals(CyclePhase.OVULATION, phaseAtOffset(12))
        assertEquals(CyclePhase.OVULATION, phaseAtOffset(13))
        assertEquals(CyclePhase.OVULATION, phaseAtOffset(14))
        // Дни 16..28 — Лютеиновая фаза
        assertEquals(CyclePhase.LUTEAL, phaseAtOffset(15))
        assertEquals(CyclePhase.LUTEAL, phaseAtOffset(27))

        // В день ожидаемого начала (offset == 28) остаёмся в текущем цикле с 0 днями ожидания
        val expectedDaySummary = CycleCalculator.calculateSummary(settings, confirmed, start.plusDays(28))
        assertEquals(0, expectedDaySummary.daysUntilNextPeriod)
        assertEquals(0, expectedDaySummary.lateDays)
        assertEquals(CyclePhase.LUTEAL, expectedDaySummary.currentPhase)

        // На следующий день (offset == 29) при неподтверждённом начале фиксируется задержка 1 день
        val dayAfterExpected = CycleCalculator.calculateSummary(settings, confirmed, start.plusDays(29))
        assertEquals(30, dayAfterExpected.cycleDay)
        assertEquals(1, dayAfterExpected.lateDays)
        assertEquals(0, dayAfterExpected.daysUntilNextPeriod)
        assertEquals(CyclePhase.LUTEAL, dayAfterExpected.currentPhase)
        assertEquals(ConceptionChance.LOW, dayAfterExpected.conceptionChance)
    }

    @Test
    fun `fertile window is 6 days ending on ovulation day and peak excludes day after ovulation`() {
        val start = CycleDate(2026, 12, 1)
        val settings = CycleSettings(cycleLength = 28, periodLength = 5, lastPeriodStartEpochDay = start.toEpochDay())
        val confirmed = listOf(PeriodInterval(start.toEpochDay(), start.plusDays(4).toEpochDay()))

        val base = CycleCalculator.calculateSummary(settings, confirmed, start.plusDays(9)) // 10-й день
        assertEquals(14, base.ovulationDayInCycle)
        assertEquals(9, base.fertileStartDayInCycle)
        assertEquals(14, base.fertileEndDayInCycle)

        // 9..11 дни — средние (фертильное окно до пика)
        assertEquals(ConceptionChance.MEDIUM, CycleCalculator.calculateSummary(settings, confirmed, start.plusDays(8)).conceptionChance)
        assertEquals(ConceptionChance.MEDIUM, CycleCalculator.calculateSummary(settings, confirmed, start.plusDays(10)).conceptionChance)
        // 12..14 дни (2 дня до овуляции + день овуляции) — высокий шанс (оценка)
        assertEquals(ConceptionChance.HIGH, CycleCalculator.calculateSummary(settings, confirmed, start.plusDays(11)).conceptionChance)
        assertEquals(ConceptionChance.HIGH, CycleCalculator.calculateSummary(settings, confirmed, start.plusDays(13)).conceptionChance)
        // 15-й день (после расчётной овуляции, но ещё внутри окна неопределённости при 0 истории) — не HIGH
        val day15 = CycleCalculator.calculateSummary(settings, confirmed, start.plusDays(14))
        assertEquals(ConceptionChance.MEDIUM, day15.conceptionChance)
        assertTrue(day15.fertileLatestDayInCycle >= 15)
        // За пределами окна неопределённости (19-й день) — низкая оценка
        assertEquals(ConceptionChance.LOW, CycleCalculator.calculateSummary(settings, confirmed, start.plusDays(18)).conceptionChance)
    }

    @Test
    fun `summary and forecast use rolling average from confirmed cycle history`() {
        val c1 = CycleDate(2026, 9, 1)
        val c2 = c1.plusDays(32)
        val c3 = c2.plusDays(32)
        val today = c3.plusDays(5)
        // В настройках осталась старая цифра 28, но по факту циклы по 32 дня
        val settings = CycleSettings(cycleLength = 28, periodLength = 5, lastPeriodStartEpochDay = c3.toEpochDay())
        val confirmed = listOf(
            PeriodInterval(c1.toEpochDay(), c1.plusDays(4).toEpochDay()),
            PeriodInterval(c2.toEpochDay(), c2.plusDays(4).toEpochDay()),
            PeriodInterval(c3.toEpochDay(), c3.plusDays(4).toEpochDay()),
        )

        val summary = CycleCalculator.calculateSummary(settings, confirmed, today)
        assertEquals(32, summary.cycleLength)
        assertEquals(18, summary.ovulationDayInCycle)
        assertEquals(c3.plusDays(32), summary.nextPeriodDate)

        val analytics = CycleCalculator.calculateAnalytics(settings, confirmed, emptyList(), today)
        assertEquals(32, analytics.averageCycleLength)
        assertEquals(c3.plusDays(32), analytics.upcomingForecast.first().periodStartDate)
    }

    private fun buildIntervalsFromGaps(firstStart: CycleDate, gaps: List<Int>, periodLength: Int = 5): List<PeriodInterval> {
        val result = mutableListOf<PeriodInterval>()
        var cursor = firstStart
        result.add(PeriodInterval(cursor.toEpochDay(), cursor.plusDays((periodLength - 1).toLong()).toEpochDay()))
        for (gap in gaps) {
            cursor = cursor.plusDays(gap.toLong())
            result.add(PeriodInterval(cursor.toEpochDay(), cursor.plusDays((periodLength - 1).toLong()).toEpochDay()))
        }
        return result
    }

    @Test
    fun `regular 6 cycles of 29-30 days yield HIGH confidence and individual forecast not 28-14`() {
        val gaps = listOf(29, 30, 29, 30, 29, 30)
        val intervals = buildIntervalsFromGaps(CycleDate(2026, 6, 1), gaps)
        val lastStart = CycleDate.fromEpochDay(intervals.last().startEpochDay)
        val today = lastStart.plusDays(5)
        val settings = CycleSettings(cycleLength = 28, periodLength = 5, lastPeriodStartEpochDay = lastStart.toEpochDay())

        val summary = CycleCalculator.calculateSummary(settings, intervals, today)
        assertEquals(30, summary.cycleLength)
        assertEquals(16, summary.ovulationDayInCycle)
        assertEquals(PredictionConfidence.HIGH, summary.confidence)
        assertEquals(6, summary.analyzedCyclesCount)
        assertEquals(29, summary.minObservedCycleLength)
        assertEquals(30, summary.maxObservedCycleLength)
        assertEquals(1, summary.cycleVariationDays)
        assertFalse(summary.isIrregular)
        assertFalse(summary.hasTrendShift)
        assertEquals(1, summary.periodUncertaintyDays)
        assertTrue(summary.limitationNoteRu.contains("не подтверждает овуляцию"))
        assertTrue(summary.limitationNoteRu.contains("предотвращения беременности"))
    }

    @Test
    fun `short cycle 22 days adapts ovulation window and does not use fixed day 14`() {
        val gaps = listOf(22, 22, 23, 22)
        val intervals = buildIntervalsFromGaps(CycleDate(2026, 9, 1), gaps)
        val lastStart = CycleDate.fromEpochDay(intervals.last().startEpochDay)
        val settings = CycleSettings(cycleLength = 28, periodLength = 4, lastPeriodStartEpochDay = lastStart.toEpochDay())

        val summary = CycleCalculator.calculateSummary(settings, intervals, lastStart.plusDays(2))
        assertEquals(22, summary.cycleLength)
        assertEquals(8, summary.ovulationDayInCycle)
        assertEquals(lastStart.plusDays(22), summary.nextPeriodDate)
        assertEquals(22, summary.minObservedCycleLength)
        assertEquals(23, summary.maxObservedCycleLength)
        assertEquals(PredictionConfidence.MEDIUM, summary.confidence)
    }

    @Test
    fun `long cycle 36 days adapts forecast and stays within FIGO 2018 normal range`() {
        val gaps = listOf(35, 36, 37, 36, 36)
        val intervals = buildIntervalsFromGaps(CycleDate(2026, 6, 1), gaps)
        val lastStart = CycleDate.fromEpochDay(intervals.last().startEpochDay)
        val settings = CycleSettings(cycleLength = 28, periodLength = 5, lastPeriodStartEpochDay = lastStart.toEpochDay())

        val summary = CycleCalculator.calculateSummary(settings, intervals, lastStart.plusDays(10))
        assertEquals(36, summary.cycleLength)
        assertEquals(22, summary.ovulationDayInCycle)
        assertEquals(lastStart.plusDays(36), summary.nextPeriodDate)
        assertEquals(PredictionConfidence.HIGH, summary.confidence)
        assertFalse(summary.isIrregular)
    }

    @Test
    fun `irregular cycles produce LOW confidence wide uncertainty window and clinical warning`() {
        val gaps = listOf(23, 36, 25, 40, 27)
        val intervals = buildIntervalsFromGaps(CycleDate(2026, 7, 1), gaps)
        val lastStart = CycleDate.fromEpochDay(intervals.last().startEpochDay)
        val settings = CycleSettings(cycleLength = 28, periodLength = 5, lastPeriodStartEpochDay = lastStart.toEpochDay())

        val summary = CycleCalculator.calculateSummary(settings, intervals, lastStart.plusDays(3))
        assertTrue(summary.isIrregular)
        assertEquals(PredictionConfidence.LOW, summary.confidence)
        assertEquals(23, summary.minObservedCycleLength)
        assertEquals(40, summary.maxObservedCycleLength)
        assertEquals(17, summary.cycleVariationDays)
        assertEquals(lastStart.plusDays(23), summary.nextPeriodEarliestDate)
        assertEquals(lastStart.plusDays(40), summary.nextPeriodLatestDate)
        assertTrue(summary.periodUncertaintyDays >= 8)
        assertTrue(summary.ovulationLatestDayInCycle - summary.ovulationEarliestDayInCycle >= 15)
    }

    @Test
    fun `changing drifting cycles trigger trend shift and weight recent cycles higher`() {
        val gaps = listOf(26, 26, 27, 30, 31, 32)
        val intervals = buildIntervalsFromGaps(CycleDate(2026, 6, 1), gaps)
        val lastStart = CycleDate.fromEpochDay(intervals.last().startEpochDay)
        val settings = CycleSettings(cycleLength = 28, periodLength = 5, lastPeriodStartEpochDay = lastStart.toEpochDay())

        val analytics = CycleCalculator.calculateAnalytics(settings, intervals, emptyList(), lastStart.plusDays(4))
        assertTrue(analytics.hasTrendShift)
        assertTrue(analytics.trendDescriptionRu.contains("удлиняется"))
        assertTrue(analytics.weightedCycleLength >= analytics.averageCycleLength)
        assertEquals(PredictionConfidence.MEDIUM, analytics.confidence)
        assertTrue(analytics.weightedCycleLength >= 30)
    }

    @Test
    fun `insufficient history returns LOW confidence for 0 and 1 cycles`() {
        val start = CycleDate(2026, 12, 1)
        val settings = CycleSettings(cycleLength = 28, periodLength = 5, lastPeriodStartEpochDay = start.toEpochDay())

        val zeroSummary = CycleCalculator.calculateSummary(settings, emptyList(), start.plusDays(5))
        assertEquals(0, zeroSummary.analyzedCyclesCount)
        assertEquals(PredictionConfidence.LOW, zeroSummary.confidence)

        val oneGap = buildIntervalsFromGaps(CycleDate(2026, 11, 1), listOf(31))
        val oneSummary = CycleCalculator.calculateSummary(settings, oneGap, CycleDate(2026, 12, 5))
        assertEquals(1, oneSummary.analyzedCyclesCount)
        assertEquals(31, oneSummary.cycleLength)
        assertEquals(PredictionConfidence.LOW, oneSummary.confidence)
    }

    @Test
    fun `adding a new period automatically recalculates forecast and cycle day`() {
        val initialIntervals = buildIntervalsFromGaps(CycleDate(2026, 8, 1), listOf(28, 28, 28))
        val settings = CycleSettings(28, 5, initialIntervals.last().startEpochDay)
        val beforeLast = CycleDate.fromEpochDay(initialIntervals.last().startEpochDay)
        val newStart = beforeLast.plusDays(34)

        val beforeSummary = CycleCalculator.calculateSummary(settings, initialIntervals, newStart)
        assertEquals(6, beforeSummary.lateDays)

        val updatedIntervals = initialIntervals + PeriodInterval(newStart.toEpochDay(), newStart.plusDays(4).toEpochDay())
        val afterSummary = CycleCalculator.calculateSummary(settings, updatedIntervals, newStart)
        assertEquals(1, afterSummary.cycleDay)
        assertEquals(0, afterSummary.lateDays)
        assertTrue(afterSummary.isPeriodActiveToday)
        assertTrue(afterSummary.cycleLength > beforeSummary.cycleLength)
        assertEquals(newStart.plusDays(afterSummary.cycleLength.toLong()), afterSummary.nextPeriodDate)
    }

    @Test
    fun `special modes suppress ovulation fertile window and cycle forecast completely`() {
        val intervals = buildIntervalsFromGaps(CycleDate(2026, 8, 1), listOf(28, 29, 28, 29))
        val lastStart = CycleDate.fromEpochDay(intervals.last().startEpochDay)
        val today = lastStart.plusDays(14)

        val suppressedModes = listOf(
            CycleTrackingMode.PREGNANCY,
            CycleTrackingMode.POSTPARTUM,
            CycleTrackingMode.BREASTFEEDING,
            CycleTrackingMode.HORMONAL_CONTRACEPTION,
        )

        for (mode in suppressedModes) {
            val settings = CycleSettings(28, 5, lastStart.toEpochDay(), trackingMode = mode)
            val summary = CycleCalculator.calculateSummary(settings, intervals, today)
            assertFalse(summary.isOvulationPredictionAvailable)
            assertEquals(PredictionConfidence.NOT_APPLICABLE, summary.confidence)
            assertEquals(ConceptionChance.NOT_APPLICABLE, summary.conceptionChance)
            assertEquals(0, summary.daysUntilNextPeriod)
            assertEquals(0, summary.daysUntilOvulation)
            assertEquals(mode.limitationRu, summary.limitationNoteRu)

            val analytics = CycleCalculator.calculateAnalytics(settings, intervals, emptyList(), today)
            assertTrue(analytics.upcomingForecast.isEmpty())
            assertFalse(analytics.isOvulationPredictionAvailable)
            assertEquals(PredictionConfidence.NOT_APPLICABLE, analytics.confidence)

            val grid = CycleCalculator.buildMonthGrid(today.year, today.month, settings, intervals, emptyMap(), today)
            assertTrue(grid.none { it.isOvulation })
            assertTrue(grid.none { it.isFertileWindow })
            assertTrue(grid.none { it.isPredictedPeriod })
        }
    }
}
