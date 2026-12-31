package com.example.domain.calculator

import com.example.domain.model.CalendarDayInfo
import com.example.domain.model.ConceptionChance
import com.example.domain.model.CycleAnalytics
import com.example.domain.model.CycleDate
import com.example.domain.model.CycleForecastEntry
import com.example.domain.model.CycleHistoryEntry
import com.example.domain.model.CyclePhase
import com.example.domain.model.CycleRegularity
import com.example.domain.model.CycleSettings
import com.example.domain.model.CycleSummary
import com.example.domain.model.FlowIntensity
import com.example.domain.model.MoodOption
import com.example.domain.model.SymptomOption
import kotlin.math.roundToInt

data class PeriodInterval(
    val startEpochDay: Long,
    val endEpochDay: Long,
)

data class DayLogSnapshot(
    val epochDay: Long,
    val isPeriodDay: Boolean,
    val moods: List<MoodOption>,
    val symptoms: List<SymptomOption>,
    val note: String,
    val flowIntensity: FlowIntensity = FlowIntensity.NONE,
    val waterGlasses: Int = 0,
    val sleepHours: Int = 0,
    val basalTempCelsius: Float? = null,
    val painLevel: Int = 0,
)

object CycleCalculator {

    fun normalizeCycleLength(length: Int): Int =
        length.coerceIn(CycleSettings.MIN_CYCLE_LENGTH, CycleSettings.MAX_CYCLE_LENGTH)

    fun normalizePeriodLength(length: Int, cycleLength: Int): Int {
        val safeCycle = normalizeCycleLength(cycleLength)
        return length.coerceIn(CycleSettings.MIN_PERIOD_LENGTH, minOf(CycleSettings.MAX_PERIOD_LENGTH, safeCycle - 7))
    }

    /**
     * День овуляции в цикле (от 1): стандартная лютеиновая фаза ~14 дней до следующих месячных.
     */
    fun calculateOvulationDayInCycle(cycleLength: Int, periodLength: Int): Int {
        val safeCycle = normalizeCycleLength(cycleLength)
        val safePeriod = normalizePeriodLength(periodLength, safeCycle)
        val rawOvulation = safeCycle - 14
        return rawOvulation.coerceIn(safePeriod + 2, safeCycle - 4)
    }

    fun calculateSummary(
        settings: CycleSettings,
        confirmedIntervals: List<PeriodInterval> = emptyList(),
        today: CycleDate = CycleDate.today(),
    ): CycleSummary {
        val safeCycleLength = normalizeCycleLength(settings.cycleLength)
        val safePeriodLength = normalizePeriodLength(settings.periodLength, safeCycleLength)

        val todayEpoch = today.toEpochDay()
        val latestConfirmedStart = confirmedIntervals
            .filter { it.startEpochDay <= todayEpoch }
            .maxByOrNull { it.startEpochDay }
            ?.startEpochDay

        val baseStartEpoch = latestConfirmedStart ?: minOf(settings.lastPeriodStartEpochDay, todayEpoch)
        val daysSinceBase = (todayEpoch - baseStartEpoch).coerceAtLeast(0L)

        // Если текущий день уже далеко за пределами заданного цикла, проецируем на текущий расчётный цикл
        val activeCycleStartEpoch = if (daysSinceBase >= safeCycleLength) {
            val completedCycles = daysSinceBase / safeCycleLength
            baseStartEpoch + completedCycles * safeCycleLength
        } else {
            baseStartEpoch
        }

        val cycleDay = (todayEpoch - activeCycleStartEpoch).toInt() + 1
        val ovulationDay = calculateOvulationDayInCycle(safeCycleLength, safePeriodLength)
        val fertileStart = (ovulationDay - 4).coerceAtLeast(safePeriodLength + 1)
        val fertileEnd = (ovulationDay + 1).coerceAtMost(safeCycleLength - 2)

        val confirmedTodayInterval = confirmedIntervals.firstOrNull {
            todayEpoch in it.startEpochDay..it.endEpochDay
        }
        val isPeriodByInterval = confirmedTodayInterval != null
        val isPeriodBySchedule = confirmedTodayInterval == null && cycleDay in 1..safePeriodLength
        val isPeriodActive = isPeriodByInterval || (latestConfirmedStart == null && isPeriodBySchedule)

        val currentPhase = when {
            isPeriodActive -> CyclePhase.MENSTRUATION
            latestConfirmedStart == null && cycleDay <= safePeriodLength -> CyclePhase.MENSTRUATION
            cycleDay in (ovulationDay - 1)..(ovulationDay + 1) -> CyclePhase.OVULATION
            cycleDay < ovulationDay -> CyclePhase.FOLLICULAR
            else -> CyclePhase.LUTEAL
        }

        val conceptionChance = when {
            cycleDay in (ovulationDay - 2)..(ovulationDay + 1) -> ConceptionChance.HIGH
            cycleDay in fertileStart..fertileEnd -> ConceptionChance.MEDIUM
            else -> ConceptionChance.LOW
        }

        val nextPeriodEpoch = activeCycleStartEpoch + safeCycleLength
        val nextPeriodDate = CycleDate.fromEpochDay(nextPeriodEpoch)
        val daysUntilNextPeriod = (nextPeriodEpoch - todayEpoch).toInt().coerceAtLeast(0)

        val currentCycleOvulationEpoch = activeCycleStartEpoch + (ovulationDay - 1)
        val nextOvulationEpoch = if (todayEpoch <= currentCycleOvulationEpoch) {
            currentCycleOvulationEpoch
        } else {
            nextPeriodEpoch + (ovulationDay - 1)
        }
        val nextOvulationDate = CycleDate.fromEpochDay(nextOvulationEpoch)
        val daysUntilOvulation = (nextOvulationEpoch - todayEpoch).toInt().coerceAtLeast(0)

        val currentPeriodDayNumber = when {
            confirmedTodayInterval != null -> (todayEpoch - confirmedTodayInterval.startEpochDay).toInt() + 1
            isPeriodActive -> cycleDay
            else -> 0
        }

        return CycleSummary(
            today = today,
            cycleDay = cycleDay,
            cycleLength = safeCycleLength,
            periodLength = safePeriodLength,
            currentPhase = currentPhase,
            conceptionChance = conceptionChance,
            daysUntilNextPeriod = daysUntilNextPeriod,
            nextPeriodDate = nextPeriodDate,
            ovulationDayInCycle = ovulationDay,
            nextOvulationDate = nextOvulationDate,
            daysUntilOvulation = daysUntilOvulation,
            fertileStartDayInCycle = fertileStart,
            fertileEndDayInCycle = fertileEnd,
            isPeriodActiveToday = isPeriodActive,
            currentPeriodDayNumber = currentPeriodDayNumber,
            currentPeriodStartDate = CycleDate.fromEpochDay(activeCycleStartEpoch),
        )
    }

    fun buildMonthGrid(
        year: Int,
        month: Int,
        settings: CycleSettings,
        confirmedIntervals: List<PeriodInterval>,
        logsByEpochDay: Map<Long, DayLogSnapshot>,
        today: CycleDate = CycleDate.today(),
    ): List<CalendarDayInfo> {
        val summary = calculateSummary(settings, confirmedIntervals, today)
        val safeCycleLength = summary.cycleLength
        val safePeriodLength = summary.periodLength
        val ovulationDay = summary.ovulationDayInCycle
        val fertileStart = summary.fertileStartDayInCycle
        val fertileEnd = summary.fertileEndDayInCycle

        val firstOfMonth = CycleDate(year, month, 1)
        val leadingEmptyDays = firstOfMonth.dayOfWeekIso() - 1 // Пн = 0
        val daysInMonth = CycleDate.daysInMonth(year, month)
        val totalCells = if (leadingEmptyDays + daysInMonth > 35) 42 else 35

        val anchorStartEpoch = summary.currentPeriodStartDate.toEpochDay()
        val hasConfirmedForAnchorCycle = confirmedIntervals.any {
            it.startEpochDay == anchorStartEpoch
        }
        val result = ArrayList<CalendarDayInfo>(totalCells)

        for (index in 0 until totalCells) {
            val offsetFromFirst = index - leadingEmptyDays
            val date = firstOfMonth.plusDays(offsetFromFirst.toLong())
            val epoch = date.toEpochDay()
            val isCurrentMonth = date.year == year && date.month == month

            val log = logsByEpochDay[epoch]
            val isConfirmed = confirmedIntervals.any { epoch in it.startEpochDay..it.endEpochDay } ||
                log?.isPeriodDay == true

            val diff = epoch - anchorStartEpoch
            val cycleOffset = ((diff % safeCycleLength) + safeCycleLength) % safeCycleLength
            val dayInCycle = cycleOffset.toInt() + 1

            val isInAnchorCycle = epoch in anchorStartEpoch until (anchorStartEpoch + safeCycleLength)
            val isFutureOrCurrentCycle = epoch >= anchorStartEpoch
            val isPredictedPeriod = !isConfirmed &&
                isFutureOrCurrentCycle &&
                !(isInAnchorCycle && hasConfirmedForAnchorCycle) &&
                dayInCycle in 1..safePeriodLength
            val isOvulation = dayInCycle == ovulationDay
            val isFertile = dayInCycle in fertileStart..fertileEnd

            val dayPhase = when {
                isConfirmed || (isPredictedPeriod && dayInCycle <= safePeriodLength) -> CyclePhase.MENSTRUATION
                dayInCycle in (ovulationDay - 1)..(ovulationDay + 1) -> CyclePhase.OVULATION
                dayInCycle < ovulationDay -> CyclePhase.FOLLICULAR
                else -> CyclePhase.LUTEAL
            }

            val hasLog = log != null && (
                log.moods.isNotEmpty() ||
                    log.symptoms.isNotEmpty() ||
                    log.note.isNotBlank() ||
                    log.waterGlasses > 0 ||
                    log.sleepHours > 0 ||
                    log.basalTempCelsius != null ||
                    log.painLevel > 0 ||
                    log.flowIntensity != FlowIntensity.NONE
                )

            result.add(
                CalendarDayInfo(
                    date = date,
                    isCurrentMonth = isCurrentMonth,
                    isToday = epoch == today.toEpochDay(),
                    dayInCycle = dayInCycle,
                    phase = dayPhase,
                    isConfirmedPeriod = isConfirmed,
                    isPredictedPeriod = isPredictedPeriod,
                    isOvulation = isOvulation,
                    isFertileWindow = isFertile,
                    hasMoodOrSymptomLog = hasLog,
                    flowIntensity = log?.flowIntensity ?: FlowIntensity.NONE,
                    waterGlasses = log?.waterGlasses ?: 0,
                )
            )
        }
        return result
    }

    fun calculateAnalytics(
        settings: CycleSettings,
        confirmedIntervals: List<PeriodInterval>,
        logs: List<DayLogSnapshot>,
        today: CycleDate = CycleDate.today(),
    ): CycleAnalytics {
        val sortedAsc = confirmedIntervals.sortedBy { it.startEpochDay }
        val cycleDiffs = sortedAsc.zipWithNext { a, b -> (b.startEpochDay - a.startEpochDay).toInt() }
            .filter { it in 15..60 }

        val avgCycle = if (cycleDiffs.isNotEmpty()) {
            cycleDiffs.average().roundToInt()
        } else {
            normalizeCycleLength(settings.cycleLength)
        }

        val periodLengths = sortedAsc.map { (it.endEpochDay - it.startEpochDay + 1).toInt() }
            .filter { it in 1..14 }
        val avgPeriod = if (periodLengths.isNotEmpty()) {
            periodLengths.average().roundToInt()
        } else {
            normalizePeriodLength(settings.periodLength, avgCycle)
        }

        val minCycle = cycleDiffs.minOrNull()
        val maxCycle = cycleDiffs.maxOrNull()
        val regularity = when {
            cycleDiffs.size < 2 || minCycle == null || maxCycle == null -> CycleRegularity.INSUFFICIENT
            (maxCycle - minCycle) <= 4 -> CycleRegularity.REGULAR
            (maxCycle - minCycle) <= 7 -> CycleRegularity.MODERATE
            else -> CycleRegularity.IRREGULAR
        }

        val historyEntries = sortedAsc.mapIndexed { index, interval ->
            val nextStart = sortedAsc.getOrNull(index + 1)?.startEpochDay
            val gap = nextStart?.let { (it - interval.startEpochDay).toInt() }?.takeIf { it in 15..60 }
            CycleHistoryEntry(
                startDate = CycleDate.fromEpochDay(interval.startEpochDay),
                endDate = CycleDate.fromEpochDay(interval.endEpochDay),
                periodLengthDays = (interval.endEpochDay - interval.startEpochDay + 1).toInt().coerceAtLeast(1),
                cycleLengthDays = gap,
            )
        }.reversed().take(6)

        val summary = calculateSummary(settings, confirmedIntervals, today)
        val ovulationDay = calculateOvulationDayInCycle(summary.cycleLength, summary.periodLength)
        val forecast = (0 until 3).map { idx ->
            val start = summary.nextPeriodDate.plusDays((idx * summary.cycleLength).toLong())
            val end = start.plusDays((summary.periodLength - 1).toLong())
            val ovulation = start.plusDays((ovulationDay - 1).toLong())
            CycleForecastEntry(
                cycleIndex = idx + 1,
                periodStartDate = start,
                periodEndDate = end,
                ovulationDate = ovulation,
            )
        }

        val moodCounts = mutableMapOf<MoodOption, Int>()
        val symptomCounts = mutableMapOf<SymptomOption, Int>()
        var loggedDays = 0
        val waterValues = mutableListOf<Int>()
        val sleepValues = mutableListOf<Int>()

        for (log in logs) {
            if (log.moods.isNotEmpty() || log.symptoms.isNotEmpty() || log.note.isNotBlank() ||
                log.waterGlasses > 0 || log.sleepHours > 0 || log.basalTempCelsius != null || log.painLevel > 0
            ) {
                loggedDays++
            }
            if (log.waterGlasses > 0) waterValues.add(log.waterGlasses)
            if (log.sleepHours > 0) sleepValues.add(log.sleepHours)
            for (mood in log.moods) {
                moodCounts[mood] = (moodCounts[mood] ?: 0) + 1
            }
            for (symptom in log.symptoms) {
                symptomCounts[symptom] = (symptomCounts[symptom] ?: 0) + 1
            }
        }

        val avgWater = if (waterValues.isNotEmpty()) waterValues.average().toFloat() else null
        val avgSleep = if (sleepValues.isNotEmpty()) sleepValues.average().toFloat() else null

        return CycleAnalytics(
            recordedCyclesCount = sortedAsc.size,
            averageCycleLength = avgCycle,
            averagePeriodLength = avgPeriod,
            minCycleLength = minCycle,
            maxCycleLength = maxCycle,
            regularity = regularity,
            history = historyEntries,
            upcomingForecast = forecast,
            topMoods = moodCounts.entries.sortedByDescending { it.value }.take(4).map { it.key to it.value },
            topSymptoms = symptomCounts.entries.sortedByDescending { it.value }.take(4).map { it.key to it.value },
            totalLoggedDays = loggedDays,
            averageWaterGlasses = avgWater,
            averageSleepHours = avgSleep,
        )
    }
}
