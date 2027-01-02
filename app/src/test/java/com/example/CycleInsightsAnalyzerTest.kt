package com.example

import com.example.domain.calculator.CycleAlertSeverity
import com.example.domain.calculator.CycleCalculator
import com.example.domain.calculator.CycleInsightsAnalyzer
import com.example.domain.calculator.DayLogSnapshot
import com.example.domain.calculator.PeriodInterval
import com.example.domain.model.CycleDate
import com.example.domain.model.CycleSettings
import com.example.domain.model.CycleTrackingMode
import com.example.domain.model.SymptomOption
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CycleInsightsAnalyzerTest {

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
    fun `detects headache pattern before menstruation across multiple cycles`() {
        val gaps = listOf(28, 29, 28, 29)
        val intervals = buildIntervalsFromGaps(CycleDate(2026, 7, 1), gaps)
        val lastStart = CycleDate.fromEpochDay(intervals.last().startEpochDay)
        val today = lastStart.plusDays(5)
        val settings = CycleSettings(28, 5, lastStart.toEpochDay())

        // Отмечаем головную боль за 2 дня до каждого из 4 последних начал
        val logs = intervals.drop(1).map { interval ->
            DayLogSnapshot(
                epochDay = interval.startEpochDay - 2L,
                isPeriodDay = false,
                moods = emptyList(),
                symptoms = listOf(SymptomOption.HEADACHE),
                note = "",
            )
        }

        val summary = CycleCalculator.calculateSummary(settings, intervals, today)
        val insights = CycleInsightsAnalyzer.analyze(settings, intervals, logs, summary, today)

        val headachePattern = insights.symptomPatterns.firstOrNull { it.symptom == SymptomOption.HEADACHE }
        assertNotNull(headachePattern)
        assertEquals(4, headachePattern?.matchedCycles)
        assertTrue(headachePattern?.summaryRu?.contains("до начала менструации") == true)
        assertTrue(insights.disclaimerRu.contains("не ставят медицинский диагноз"))
    }

    @Test
    fun `walk-forward forecast accuracy is high for regular cycles and counts delays on irregular cycles`() {
        val regularIntervals = buildIntervalsFromGaps(CycleDate(2026, 6, 1), listOf(29, 29, 29, 29, 29))
        val regSettings = CycleSettings(29, 5, regularIntervals.last().startEpochDay)
        val regToday = CycleDate.fromEpochDay(regularIntervals.last().startEpochDay).plusDays(3)
        val regSummary = CycleCalculator.calculateSummary(regSettings, regularIntervals, regToday)
        val regInsights = CycleInsightsAnalyzer.analyze(regSettings, regularIntervals, emptyList(), regSummary, regToday)

        assertEquals(0.0f, regInsights.forecastAccuracy.meanAbsErrorDays ?: -1f, 0.01f)
        assertEquals(100, regInsights.forecastAccuracy.withinTwoDaysPercent)
        assertEquals(0, regInsights.forecastAccuracy.delayedCyclesCount)

        val irregularIntervals = buildIntervalsFromGaps(CycleDate(2026, 6, 1), listOf(26, 36, 27, 39, 28))
        val irrSettings = CycleSettings(28, 5, irregularIntervals.last().startEpochDay)
        val irrToday = CycleDate.fromEpochDay(irregularIntervals.last().startEpochDay).plusDays(3)
        val irrSummary = CycleCalculator.calculateSummary(irrSettings, irregularIntervals, irrToday)
        val irrInsights = CycleInsightsAnalyzer.analyze(irrSettings, irregularIntervals, emptyList(), irrSummary, irrToday)

        assertTrue((irrInsights.forecastAccuracy.meanAbsErrorDays ?: 0f) > 3f)
        assertTrue(irrInsights.forecastAccuracy.delayedCyclesCount >= 1)
    }

    @Test
    fun `triggers non-diagnostic medical alerts for prolonged bleeding, out-of-range cycles, spotting, pain, and 90-day absence`() {
        val start = CycleDate(2026, 1, 1)
        val intervals = buildIntervalsFromGaps(start, listOf(19, 20, 41, 42), periodLength = 9)
        val lastStart = CycleDate.fromEpochDay(intervals.last().startEpochDay)
        val today = lastStart.plusDays(140) // > 90 дней задержки
        val settings = CycleSettings(28, 9, lastStart.toEpochDay())

        val logs = listOf(
            DayLogSnapshot(lastStart.toEpochDay(), true, emptyList(), emptyList(), "", painLevel = 8),
            DayLogSnapshot(intervals[intervals.size - 2].startEpochDay, true, emptyList(), emptyList(), "", painLevel = 9),
            DayLogSnapshot(today.minusDays(10).toEpochDay(), false, emptyList(), listOf(SymptomOption.SPOT_BLEEDING), ""),
            DayLogSnapshot(today.minusDays(25).toEpochDay(), false, emptyList(), listOf(SymptomOption.SPOT_BLEEDING), ""),
        )

        val summary = CycleCalculator.calculateSummary(settings, intervals, today)
        val insights = CycleInsightsAnalyzer.analyze(settings, intervals, logs, summary, today)
        val ids = insights.medicalAlerts.map { it.id }.toSet()

        assertTrue("long_absence" in ids)
        assertTrue("prolonged_bleeding" in ids)
        assertTrue("repeated_out_of_range" in ids)
        assertTrue("intermenstrual_spotting" in ids)
        assertTrue("strong_or_rising_pain" in ids)
        assertEquals(CycleAlertSeverity.URGENT, insights.medicalAlerts.first().severity)

        // Никаких самостоятельных диагнозов (СПКЯ / эндометриоз)
        val combinedText = insights.medicalAlerts.joinToString(" ") { "${it.titleRu} ${it.descriptionRu} ${it.actionAdviceRu}" }.lowercase()
        assertFalse(combinedText.contains("спкя"))
        assertFalse(combinedText.contains("эндометриоз"))
    }

    @Test
    fun `pain trend detects rising discomfort between older and recent cycles`() {
        val intervals = buildIntervalsFromGaps(CycleDate(2026, 6, 1), listOf(28, 28, 28, 28, 28))
        val pains = listOf(2, 3, 2, 6, 7, 8)
        val logs = intervals.mapIndexed { idx, interval ->
            DayLogSnapshot(interval.startEpochDay, true, emptyList(), emptyList(), "", painLevel = pains[idx])
        }
        val lastStart = CycleDate.fromEpochDay(intervals.last().startEpochDay)
        val settings = CycleSettings(28, 5, lastStart.toEpochDay())
        val summary = CycleCalculator.calculateSummary(settings, intervals, lastStart.plusDays(2))
        val insights = CycleInsightsAnalyzer.analyze(settings, intervals, logs, summary, lastStart.plusDays(2))

        val trend = insights.painTrend
        assertNotNull(trend)
        assertTrue(trend?.isRising == true)
        assertTrue(insights.medicalAlerts.any { it.id == "strong_or_rising_pain" })
    }

    @Test
    fun `suppressed mode disables cycle accuracy and symptom patterns`() {
        val intervals = buildIntervalsFromGaps(CycleDate(2026, 7, 1), listOf(28, 28, 28))
        val lastStart = CycleDate.fromEpochDay(intervals.last().startEpochDay)
        val settings = CycleSettings(28, 5, lastStart.toEpochDay(), trackingMode = CycleTrackingMode.PREGNANCY)
        val today = lastStart.plusDays(10)
        val summary = CycleCalculator.calculateSummary(settings, intervals, today)
        val insights = CycleInsightsAnalyzer.analyze(settings, intervals, emptyList(), summary, today)

        assertTrue(insights.symptomPatterns.isEmpty())
        assertTrue(insights.forecastAccuracy.entries.isEmpty())
    }

    @Test
    fun `walk-forward backtest requires 3 intervals and does not leak future cycle settings`() {
        val twoIntervals = buildIntervalsFromGaps(CycleDate(2026, 9, 1), listOf(33))
        val settings2 = CycleSettings(33, 5, twoIntervals.last().startEpochDay)
        val today2 = CycleDate.fromEpochDay(twoIntervals.last().startEpochDay).plusDays(2)
        val summary2 = CycleCalculator.calculateSummary(settings2, twoIntervals, today2)
        val insights2 = CycleInsightsAnalyzer.analyze(settings2, twoIntervals, emptyList(), summary2, today2)
        assertTrue(insights2.forecastAccuracy.entries.isEmpty())

        // 3 интервала: первый разрыв 28 дн., второй 35 дн. Даже если settings=35, прогноз для 2-го разрыва должен строиться по первому (28 дн.) → ошибка +7
        val threeIntervals = buildIntervalsFromGaps(CycleDate(2026, 8, 1), listOf(28, 35))
        val settings3 = CycleSettings(35, 5, threeIntervals.last().startEpochDay)
        val today3 = CycleDate.fromEpochDay(threeIntervals.last().startEpochDay).plusDays(2)
        val summary3 = CycleCalculator.calculateSummary(settings3, threeIntervals, today3)
        val insights3 = CycleInsightsAnalyzer.analyze(settings3, threeIntervals, emptyList(), summary3, today3)
        assertEquals(1, insights3.forecastAccuracy.entries.size)
        assertEquals(7, insights3.forecastAccuracy.entries.first().errorDays)
        assertEquals(1, insights3.forecastAccuracy.delayedCyclesCount)
    }

    @Test
    fun `ovulation symptom window excludes period days on short cycles`() {
        val intervals = buildIntervalsFromGaps(CycleDate(2026, 8, 1), listOf(16, 16, 16), periodLength = 5)
        // Симптом только в 5-й день менструации (endEpochDay) — НЕ должен попасть в окно овуляции
        val logs = intervals.dropLast(1).map { interval ->
            DayLogSnapshot(
                epochDay = interval.endEpochDay,
                isPeriodDay = true,
                moods = emptyList(),
                symptoms = listOf(SymptomOption.CRAMPS),
                note = "",
            )
        }
        val lastStart = CycleDate.fromEpochDay(intervals.last().startEpochDay)
        val settings = CycleSettings(16, 5, lastStart.toEpochDay())
        val today = lastStart.plusDays(3)
        val summary = CycleCalculator.calculateSummary(settings, intervals, today)
        val insights = CycleInsightsAnalyzer.analyze(settings, intervals, logs, summary, today)

        assertTrue(insights.symptomPatterns.none { it.phaseLabelRu.contains("овуляции") })
        assertTrue(insights.symptomPatterns.any { it.symptom == SymptomOption.CRAMPS && it.phaseLabelRu.contains("менструации") })
    }

    @Test
    fun `prolonged bleeding alert uses proper Russian pluralization for 1 2 and 5 episodes`() {
        fun descriptionFor(episodes: Int): String {
            val gaps = List(episodes) { 28 }
            val intervals = buildIntervalsFromGaps(CycleDate(2026, 1, 1), gaps, periodLength = 9).take(episodes)
            val lastStart = CycleDate.fromEpochDay(intervals.last().startEpochDay)
            val settings = CycleSettings(28, 9, lastStart.toEpochDay())
            val today = lastStart.plusDays(12)
            val summary = CycleCalculator.calculateSummary(settings, intervals, today)
            val insights = CycleInsightsAnalyzer.analyze(settings, intervals, emptyList(), summary, today)
            return insights.medicalAlerts.first { it.id == "prolonged_bleeding" }.descriptionRu
        }

        assertTrue(descriptionFor(1).contains("1 эпизод "))
        assertTrue(descriptionFor(2).contains("2 эпизода "))
        assertTrue(descriptionFor(5).contains("5 эпизодов "))
    }

    @Test
    fun `single mild pain log does not trigger false rising pain alert`() {
        val intervals = buildIntervalsFromGaps(CycleDate(2026, 10, 1), listOf(28, 28))
        val lastStart = CycleDate.fromEpochDay(intervals.last().startEpochDay)
        val logs = listOf(DayLogSnapshot(lastStart.toEpochDay(), true, emptyList(), emptyList(), "", painLevel = 3))
        val settings = CycleSettings(28, 5, lastStart.toEpochDay())
        val today = lastStart.plusDays(2)
        val summary = CycleCalculator.calculateSummary(settings, intervals, today)
        val insights = CycleInsightsAnalyzer.analyze(settings, intervals, logs, summary, today)

        assertNotNull(insights.painTrend)
        assertFalse(insights.painTrend?.isRising == true)
        assertTrue(insights.medicalAlerts.none { it.id == "strong_or_rising_pain" })
    }
}

