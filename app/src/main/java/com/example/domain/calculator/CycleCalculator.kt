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
import com.example.domain.model.CycleTrackingMode
import com.example.domain.model.FlowIntensity
import com.example.domain.model.MoodOption
import com.example.domain.model.PredictionConfidence
import com.example.domain.model.SymptomOption
import kotlin.math.abs
import kotlin.math.ceil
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

/**
 * Детерминированная статистика по последним 3–6 подтверждённым циклам.
 * Основано на критериях FIGO 2018 (норма 24–38 дн., разброс ≤ 7–9 дн.),
 * NCBI Endotext (лютеиновая фаза ~11–16 дн., вариабельность фолликулярной фазы),
 * Office on Women's Health, Mayo Clinic и NHS.
 */
data class CycleLengthStats(
    val effectiveCycleLength: Int,
    val effectivePeriodLength: Int,
    val simpleAverageCycleLength: Int,
    val weightedAverageCycleLength: Int,
    val minCycleLength: Int?,
    val maxCycleLength: Int?,
    val variationDays: Int?,
    val analyzedCyclesCount: Int,
    val regularity: CycleRegularity,
    val isIrregular: Boolean,
    val hasTrendShift: Boolean,
    val trendDescriptionRu: String,
    val periodUncertaintyDays: Int,
    val confidence: PredictionConfidence,
    val confidenceReasonRu: String,
)

object CycleCalculator {

    private const val MIN_VALID_GAP_DAYS = 15
    private const val MAX_VALID_GAP_DAYS = 60
    private const val MAX_RECENT_CYCLES = 6
    private const val DEFAULT_LUTEAL_DAYS = 14
    private const val MIN_LUTEAL_DAYS = 12
    private const val MAX_LUTEAL_DAYS = 15
    private const val FIGO_NORMAL_MIN_CYCLE = 24
    private const val FIGO_NORMAL_MAX_CYCLE = 38
    private const val NHS_OWH_MIN_CYCLE = 21

    fun normalizeCycleLength(length: Int): Int =
        length.coerceIn(CycleSettings.MIN_CYCLE_LENGTH, CycleSettings.MAX_CYCLE_LENGTH)

    fun normalizePeriodLength(length: Int, cycleLength: Int): Int {
        val safeCycle = normalizeCycleLength(cycleLength)
        return length.coerceIn(CycleSettings.MIN_PERIOD_LENGTH, minOf(CycleSettings.MAX_PERIOD_LENGTH, safeCycle - 7))
    }

    /**
     * Анализирует до 6 последних завершённых циклов: индивидуальное среднее, взвешенное среднее
     * (больший вес недавним циклам), минимум/максимум, разброс, тренд смещения и достоверность.
     */
    fun analyzeCycleLengths(
        settings: CycleSettings,
        confirmedIntervals: List<PeriodInterval>,
    ): CycleLengthStats {
        val sortedAsc = confirmedIntervals.sortedBy { it.startEpochDay }
        val allValidGaps = sortedAsc.zipWithNext { a, b -> (b.startEpochDay - a.startEpochDay).toInt() }
            .filter { it in MIN_VALID_GAP_DAYS..MAX_VALID_GAP_DAYS }
        val recentGaps = allValidGaps.takeLast(MAX_RECENT_CYCLES)
        val count = recentGaps.size

        val simpleAvg = if (count > 0) {
            recentGaps.average().roundToInt()
        } else {
            settings.cycleLength
        }

        // Линейное взвешивание недавних циклов (последний цикл имеет наибольший вес),
        // чтобы прогноз плавно подстраивался при смещении длительности цикла.
        val weightedAvg = if (count >= 3) {
            var weightedSum = 0.0
            var totalWeight = 0.0
            recentGaps.forEachIndexed { idx, value ->
                val weight = (idx + 1).toDouble()
                weightedSum += value * weight
                totalWeight += weight
            }
            (weightedSum / totalWeight).roundToInt()
        } else {
            simpleAvg
        }

        val safeCycle = normalizeCycleLength(weightedAvg)

        val recentPeriods = sortedAsc.map { (it.endEpochDay - it.startEpochDay + 1L).toInt() }
            .filter { it in 1..14 }
            .takeLast(MAX_RECENT_CYCLES)
        val rawPeriod = if (recentPeriods.isNotEmpty()) {
            recentPeriods.average().roundToInt()
        } else {
            settings.periodLength
        }
        val safePeriod = normalizePeriodLength(rawPeriod, safeCycle)

        val minCycle = recentGaps.minOrNull()
        val maxCycle = recentGaps.maxOrNull()
        val variation = if (minCycle != null && maxCycle != null) maxCycle - minCycle else null

        // Определение тренда смещения цикла (меняющийся цикл)
        val (hasTrendShift, trendDescription) = detectTrendShift(recentGaps)

        val outsideClinicalRange = (minCycle != null && minCycle < NHS_OWH_MIN_CYCLE) ||
            (maxCycle != null && maxCycle > FIGO_NORMAL_MAX_CYCLE)

        val regularity = when {
            count < 2 || variation == null -> CycleRegularity.INSUFFICIENT
            variation >= 10 || outsideClinicalRange -> CycleRegularity.IRREGULAR
            variation >= 8 -> CycleRegularity.MODERATE
            else -> CycleRegularity.REGULAR
        }
        val isIrregular = regularity == CycleRegularity.IRREGULAR

        // Определение достоверности и диапазона неопределённости (±N дней)
        val mode = settings.trackingMode
        if (mode.predictionsSuppressed) {
            return CycleLengthStats(
                effectiveCycleLength = safeCycle,
                effectivePeriodLength = safePeriod,
                simpleAverageCycleLength = normalizeCycleLength(simpleAvg),
                weightedAverageCycleLength = safeCycle,
                minCycleLength = minCycle,
                maxCycleLength = maxCycle,
                variationDays = variation,
                analyzedCyclesCount = count,
                regularity = regularity,
                isIrregular = isIrregular,
                hasTrendShift = hasTrendShift,
                trendDescriptionRu = trendDescription,
                periodUncertaintyDays = 0,
                confidence = PredictionConfidence.NOT_APPLICABLE,
                confidenceReasonRu = mode.limitationRu,
            )
        }

        val halfRange = variation?.let { ceil(it / 2.0).toInt() } ?: 4
        val (confidence, uncertainty, reason) = when {
            count == 0 -> Triple(
                PredictionConfidence.LOW,
                4,
                "Нет завершённых циклов в истории: расчёт опирается только на введённые настройки."
            )
            count == 1 -> Triple(
                PredictionConfidence.LOW,
                3,
                "Проанализирован 1 цикл. Для индивидуального прогноза нужно минимум 3–6 циклов."
            )
            count == 2 -> Triple(
                PredictionConfidence.LOW,
                maxOf(3, halfRange),
                "Проанализировано 2 цикла (разброс $variation дн.). Добавьте ещё циклы для уточнения."
            )
            isIrregular -> Triple(
                PredictionConfidence.LOW,
                maxOf(4, halfRange),
                buildIrregularReason(count, minCycle, maxCycle, variation, outsideClinicalRange)
            )
            hasTrendShift -> Triple(
                PredictionConfidence.MEDIUM,
                (halfRange + 1).coerceIn(2, 6),
                "По последним $count циклам замечено смещение длительности — окно прогноза расширено."
            )
            count >= 4 && variation != null && variation <= 7 &&
                (minCycle ?: safeCycle) >= FIGO_NORMAL_MIN_CYCLE &&
                (maxCycle ?: safeCycle) <= FIGO_NORMAL_MAX_CYCLE -> Triple(
                PredictionConfidence.HIGH,
                halfRange.coerceIn(1, 3),
                "Стабильная история из $count циклов (разброс $variation дн., норма FIGO 2018)."
            )
            variation != null && variation <= 7 -> Triple(
                PredictionConfidence.MEDIUM,
                halfRange.coerceIn(1, 3),
                "Проанализировано $count цикла (разброс $variation дн.). При 4–6 регулярных циклах точность выше."
            )
            else -> Triple(
                PredictionConfidence.MEDIUM,
                halfRange.coerceIn(2, 5),
                "Умеренные колебания по $count циклам (разброс $variation дн.). Возможен сдвиг дат."
            )
        }

        return CycleLengthStats(
            effectiveCycleLength = safeCycle,
            effectivePeriodLength = safePeriod,
            simpleAverageCycleLength = normalizeCycleLength(simpleAvg),
            weightedAverageCycleLength = safeCycle,
            minCycleLength = minCycle,
            maxCycleLength = maxCycle,
            variationDays = variation,
            analyzedCyclesCount = count,
            regularity = regularity,
            isIrregular = isIrregular,
            hasTrendShift = hasTrendShift,
            trendDescriptionRu = trendDescription,
            periodUncertaintyDays = uncertainty,
            confidence = confidence,
            confidenceReasonRu = reason,
        )
    }

    private fun detectTrendShift(recentGaps: List<Int>): Pair<Boolean, String> {
        if (recentGaps.size < 3) return false to ""
        return if (recentGaps.size == 3) {
            val diff = recentGaps.last() - recentGaps.first()
            if (abs(diff) >= 4) {
                true to if (diff > 0) {
                    "Тенденция к удлинению цикла (${recentGaps.first()} → ${recentGaps.last()} дн.)"
                } else {
                    "Тенденция к укорочению цикла (${recentGaps.first()} → ${recentGaps.last()} дн.)"
                }
            } else {
                false to ""
            }
        } else {
            val split = recentGaps.size / 2
            val olderAvg = recentGaps.take(split).average()
            val newerAvg = recentGaps.drop(split).average()
            val diff = newerAvg - olderAvg
            if (abs(diff) >= 3.0) {
                true to if (diff > 0) {
                    "Цикл постепенно удлиняется (в среднем ${olderAvg.roundToInt()} → ${newerAvg.roundToInt()} дн.)"
                } else {
                    "Цикл постепенно укорачивается (в среднем ${olderAvg.roundToInt()} → ${newerAvg.roundToInt()} дн.)"
                }
            } else {
                false to ""
            }
        }
    }

    private fun buildIrregularReason(
        count: Int,
        minCycle: Int?,
        maxCycle: Int?,
        variation: Int?,
        outsideClinicalRange: Boolean,
    ): String {
        val base = "Проанализировано $count циклов"
        return if (outsideClinicalRange && minCycle != null && maxCycle != null) {
            "$base: диапазон $minCycle–$maxCycle дн. выходит за привычные границы (21–38 дн.). Календарь ненадёжен."
        } else {
            "$base: разброс ${variation ?: 0} дн. превышает норму FIGO (7–9 дн.). Прогноз дан с широким окном."
        }
    }

    /**
     * Сохраняем вспомогательную функцию для обратной совместимости.
     */
    fun resolveEffectiveLengths(
        settings: CycleSettings,
        confirmedIntervals: List<PeriodInterval>,
    ): Pair<Int, Int> {
        val stats = analyzeCycleLengths(settings, confirmedIntervals)
        return stats.effectiveCycleLength to stats.effectivePeriodLength
    }

    /**
     * День овуляции в цикле (от 1): по данным NCBI Endotext, NHS и Mayo Clinic,
     * лютеиновая фаза относительно стабильна (~14 дней до следующих месячных).
     */
    fun calculateOvulationDayInCycle(cycleLength: Int, periodLength: Int): Int {
        val safeCycle = normalizeCycleLength(cycleLength)
        val safePeriod = normalizePeriodLength(periodLength, safeCycle)
        val rawOvulation = safeCycle - DEFAULT_LUTEAL_DAYS
        return rawOvulation.coerceIn(safePeriod + 2, safeCycle - 4)
    }

    fun calculateSummary(
        settings: CycleSettings,
        confirmedIntervals: List<PeriodInterval> = emptyList(),
        today: CycleDate = CycleDate.today(),
    ): CycleSummary {
        val mode = settings.trackingMode
        val stats = analyzeCycleLengths(settings, confirmedIntervals)
        val safeCycleLength = stats.effectiveCycleLength
        val safePeriodLength = stats.effectivePeriodLength

        val todayEpoch = today.toEpochDay()
        val latestConfirmedStart = confirmedIntervals
            .filter { it.startEpochDay <= todayEpoch }
            .maxByOrNull { it.startEpochDay }
            ?.startEpochDay

        val baseStartEpoch = latestConfirmedStart ?: minOf(settings.lastPeriodStartEpochDay, todayEpoch)
        val daysSinceBase = (todayEpoch - baseStartEpoch).coerceAtLeast(0L)

        // В режимах без прогноза овуляции/менструации не перематываем цикл и не строим фертильное окно
        val isPastExpectedStart = !mode.predictionsSuppressed && daysSinceBase > safeCycleLength
        val activeCycleStartEpoch = if (!mode.predictionsSuppressed && latestConfirmedStart == null && isPastExpectedStart) {
            val completedCycles = (daysSinceBase - 1L) / safeCycleLength
            baseStartEpoch + completedCycles * safeCycleLength
        } else {
            baseStartEpoch
        }

        val cycleDay = (todayEpoch - activeCycleStartEpoch).toInt() + 1
        val lateDays = if (!mode.predictionsSuppressed && latestConfirmedStart != null && isPastExpectedStart) {
            (daysSinceBase - safeCycleLength).toInt().coerceAtLeast(0)
        } else {
            0
        }

        val ovulationDay = calculateOvulationDayInCycle(safeCycleLength, safePeriodLength)
        // По данным OWH, Mayo Clinic, NHS и Endotext: фертильное окно ≈ 6 дней (5 до + день овуляции)
        val fertileStart = (ovulationDay - 5).coerceAtLeast(safePeriodLength + 1)
        val fertileEnd = ovulationDay.coerceAtMost(safeCycleLength - 2)

        // Диапазон неопределённости овуляции с учётом личного min/max и вариабельности лютеиновой фазы (12–15 дн.)
        val ovEarliest: Int
        val ovLatest: Int
        if (stats.minCycleLength != null && stats.maxCycleLength != null && stats.analyzedCyclesCount >= 2) {
            val rawEarliest = stats.minCycleLength - MAX_LUTEAL_DAYS
            val rawLatest = stats.maxCycleLength - MIN_LUTEAL_DAYS
            val extra = if (stats.hasTrendShift) 1 else 0
            ovEarliest = (rawEarliest - extra).coerceIn(safePeriodLength + 1, ovulationDay)
            ovLatest = (rawLatest + extra).coerceAtLeast(ovulationDay)
        } else {
            val spread = stats.periodUncertaintyDays.coerceIn(1, 3)
            ovEarliest = (ovulationDay - spread).coerceAtLeast(safePeriodLength + 1)
            ovLatest = (ovulationDay + spread).coerceAtMost(safeCycleLength - 2)
        }

        val fertileEarliest = (ovEarliest - 5).coerceAtLeast(safePeriodLength + 1)
        val fertileLatest = (ovLatest + 1).coerceAtLeast(fertileEnd)

        val confirmedTodayInterval = confirmedIntervals.firstOrNull {
            todayEpoch in it.startEpochDay..it.endEpochDay
        }
        val isPeriodByInterval = confirmedTodayInterval != null
        val isPeriodBySchedule = confirmedTodayInterval == null && cycleDay in 1..safePeriodLength
        val isPeriodActive = isPeriodByInterval || (!mode.predictionsSuppressed && latestConfirmedStart == null && isPeriodBySchedule)

        val currentPhase = when {
            isPeriodActive -> CyclePhase.MENSTRUATION
            mode.predictionsSuppressed -> CyclePhase.FOLLICULAR
            lateDays > 0 -> CyclePhase.LUTEAL
            latestConfirmedStart == null && cycleDay <= safePeriodLength -> CyclePhase.MENSTRUATION
            cycleDay in (ovulationDay - 1)..(ovulationDay + 1) -> CyclePhase.OVULATION
            cycleDay < ovulationDay -> CyclePhase.FOLLICULAR
            else -> CyclePhase.LUTEAL
        }

        val isOvulationAvailable = !mode.predictionsSuppressed
        val conceptionChance = when {
            !isOvulationAvailable -> ConceptionChance.NOT_APPLICABLE
            lateDays > 0 -> ConceptionChance.LOW
            cycleDay in (ovulationDay - 2)..ovulationDay -> ConceptionChance.HIGH
            cycleDay in fertileEarliest..fertileLatest -> ConceptionChance.MEDIUM
            else -> ConceptionChance.LOW
        }

        val nextPeriodEpoch = activeCycleStartEpoch + safeCycleLength
        val nextPeriodDate = CycleDate.fromEpochDay(nextPeriodEpoch)
        val daysUntilNextPeriod = if (mode.predictionsSuppressed) {
            0
        } else {
            (nextPeriodEpoch - todayEpoch).toInt().coerceAtLeast(0)
        }

        val (earliestNextEpoch, latestNextEpoch) = if (stats.isIrregular &&
            stats.minCycleLength != null &&
            stats.maxCycleLength != null
        ) {
            (activeCycleStartEpoch + stats.minCycleLength) to (activeCycleStartEpoch + stats.maxCycleLength)
        } else {
            (nextPeriodEpoch - stats.periodUncertaintyDays) to (nextPeriodEpoch + stats.periodUncertaintyDays)
        }

        val currentCycleOvulationEpoch = activeCycleStartEpoch + (ovulationDay - 1)
        val nextOvulationEpoch = when {
            !isOvulationAvailable -> todayEpoch
            lateDays > 0 -> todayEpoch + (ovulationDay - 1).coerceAtLeast(1)
            todayEpoch <= currentCycleOvulationEpoch -> currentCycleOvulationEpoch
            else -> nextPeriodEpoch + (ovulationDay - 1)
        }
        val nextOvulationDate = CycleDate.fromEpochDay(nextOvulationEpoch)
        val daysUntilOvulation = if (isOvulationAvailable) {
            (nextOvulationEpoch - todayEpoch).toInt().coerceAtLeast(0)
        } else {
            0
        }

        val currentPeriodDayNumber = when {
            confirmedTodayInterval != null -> (todayEpoch - confirmedTodayInterval.startEpochDay).toInt() + 1
            isPeriodActive -> cycleDay
            else -> 0
        }

        val limitationNote = if (mode.predictionsSuppressed) {
            mode.limitationRu
        } else {
            "Календарный прогноз не подтверждает овуляцию и не является надёжным методом предотвращения беременности."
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
            lateDays = lateDays,
            trackingMode = mode,
            nextPeriodEarliestDate = CycleDate.fromEpochDay(earliestNextEpoch),
            nextPeriodLatestDate = CycleDate.fromEpochDay(latestNextEpoch),
            periodUncertaintyDays = stats.periodUncertaintyDays,
            ovulationEarliestDayInCycle = ovEarliest,
            ovulationLatestDayInCycle = ovLatest,
            fertileEarliestDayInCycle = fertileEarliest,
            fertileLatestDayInCycle = fertileLatest,
            confidence = stats.confidence,
            confidenceReasonRu = stats.confidenceReasonRu,
            analyzedCyclesCount = stats.analyzedCyclesCount,
            minObservedCycleLength = stats.minCycleLength,
            maxObservedCycleLength = stats.maxCycleLength,
            cycleVariationDays = stats.variationDays,
            isIrregular = stats.isIrregular,
            hasTrendShift = stats.hasTrendShift,
            trendDescriptionRu = stats.trendDescriptionRu,
            isOvulationPredictionAvailable = isOvulationAvailable,
            limitationNoteRu = limitationNote,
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
        val suppressPredictions = summary.trackingMode.predictionsSuppressed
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
            val isPredictedPeriod = !suppressPredictions &&
                !isConfirmed &&
                isFutureOrCurrentCycle &&
                !(isInAnchorCycle && hasConfirmedForAnchorCycle) &&
                dayInCycle in 1..safePeriodLength
            val isOvulation = !suppressPredictions && dayInCycle == ovulationDay
            val isFertile = !suppressPredictions && dayInCycle in fertileStart..fertileEnd

            val dayPhase = when {
                isConfirmed -> CyclePhase.MENSTRUATION
                suppressPredictions -> CyclePhase.FOLLICULAR
                isPredictedPeriod && dayInCycle <= safePeriodLength -> CyclePhase.MENSTRUATION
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
        val stats = analyzeCycleLengths(settings, confirmedIntervals)

        val historyEntries = sortedAsc.mapIndexed { index, interval ->
            val nextStart = sortedAsc.getOrNull(index + 1)?.startEpochDay
            val gap = nextStart?.let { (it - interval.startEpochDay).toInt() }
                ?.takeIf { it in MIN_VALID_GAP_DAYS..MAX_VALID_GAP_DAYS }
            CycleHistoryEntry(
                startDate = CycleDate.fromEpochDay(interval.startEpochDay),
                endDate = CycleDate.fromEpochDay(interval.endEpochDay),
                periodLengthDays = (interval.endEpochDay - interval.startEpochDay + 1L).toInt().coerceAtLeast(1),
                cycleLengthDays = gap,
            )
        }.reversed().take(MAX_RECENT_CYCLES)

        val summary = calculateSummary(settings, confirmedIntervals, today)
        val ovulationDay = calculateOvulationDayInCycle(summary.cycleLength, summary.periodLength)
        val forecast = if (settings.trackingMode.predictionsSuppressed) {
            emptyList()
        } else {
            val forecastBaseEpoch = maxOf(today.toEpochDay(), summary.nextPeriodDate.toEpochDay())
            (0 until 3).map { idx ->
                val start = CycleDate.fromEpochDay(forecastBaseEpoch + idx * summary.cycleLength)
                val end = start.plusDays((summary.periodLength - 1).toLong())
                val ovulation = start.plusDays((ovulationDay - 1).toLong())
                CycleForecastEntry(
                    cycleIndex = idx + 1,
                    periodStartDate = start,
                    periodEndDate = end,
                    ovulationDate = ovulation,
                )
            }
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
            averageCycleLength = stats.simpleAverageCycleLength,
            averagePeriodLength = stats.effectivePeriodLength,
            minCycleLength = stats.minCycleLength,
            maxCycleLength = stats.maxCycleLength,
            regularity = stats.regularity,
            history = historyEntries,
            upcomingForecast = forecast,
            topMoods = moodCounts.entries.sortedByDescending { it.value }.take(4).map { it.key to it.value },
            topSymptoms = symptomCounts.entries.sortedByDescending { it.value }.take(4).map { it.key to it.value },
            totalLoggedDays = loggedDays,
            averageWaterGlasses = avgWater,
            averageSleepHours = avgSleep,
            trackingMode = settings.trackingMode,
            weightedCycleLength = stats.weightedAverageCycleLength,
            analyzedCyclesCount = stats.analyzedCyclesCount,
            cycleVariationDays = stats.variationDays,
            confidence = stats.confidence,
            confidenceReasonRu = stats.confidenceReasonRu,
            hasTrendShift = stats.hasTrendShift,
            trendDescriptionRu = stats.trendDescriptionRu,
            isOvulationPredictionAvailable = !settings.trackingMode.predictionsSuppressed,
            limitationNoteRu = summary.limitationNoteRu,
        )
    }
}
