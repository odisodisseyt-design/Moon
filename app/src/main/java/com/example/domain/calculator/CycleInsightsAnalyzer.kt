package com.example.domain.calculator

import com.example.domain.model.CycleDate
import com.example.domain.model.CycleSettings
import com.example.domain.model.CycleSummary
import com.example.domain.model.SymptomOption
import kotlin.math.abs
import kotlin.math.roundToInt

enum class CycleAlertSeverity {
    INFO,
    ATTENTION,
    URGENT,
}

data class CycleMedicalAlert(
    val id: String,
    val severity: CycleAlertSeverity,
    val titleRu: String,
    val descriptionRu: String,
    val actionAdviceRu: String,
)

data class CycleTrendPoint(
    val startDate: CycleDate,
    val cycleLengthDays: Int?,
    val periodLengthDays: Int,
    val isOutOfRange: Boolean,
    val maxPainLevel: Int,
)

data class SymptomPatternInsight(
    val symptom: SymptomOption,
    val phaseLabelRu: String,
    val matchedCycles: Int,
    val totalCycles: Int,
    val summaryRu: String,
)

data class ForecastAccuracyEntry(
    val predictedStart: CycleDate,
    val actualStart: CycleDate,
    val errorDays: Int,
    val absErrorDays: Int,
)

data class ForecastAccuracySummary(
    val entries: List<ForecastAccuracyEntry>,
    val meanAbsErrorDays: Float?,
    val withinTwoDaysPercent: Int?,
    val delayedCyclesCount: Int,
)

data class PainTrendSummary(
    val averagePeakPain: Float,
    val recentPeakPain: Float,
    val olderPeakPain: Float?,
    val isRising: Boolean,
    val summaryRu: String,
)

data class CycleInsights(
    val trendPoints: List<CycleTrendPoint>,
    val symptomPatterns: List<SymptomPatternInsight>,
    val forecastAccuracy: ForecastAccuracySummary,
    val medicalAlerts: List<CycleMedicalAlert>,
    val painTrend: PainTrendSummary?,
    val disclaimerRu: String = DEFAULT_DISCLAIMER_RU,
) {
    companion object {
        const val DEFAULT_DISCLAIMER_RU =
            "Аналитика закономерностей и предупреждения формируются по вашим записям, не ставят медицинский диагноз и не заменяют консультацию врача."
    }
}

/**
 * Детерминированный модуль аналитики этапа 2 (ориентиры FIGO 2018, NHS, Mayo Clinic, Apple Health):
 * - динамика циклов за последние 6–12 циклов;
 * - индивидуальные закономерности симптомов по фазам цикла;
 * - ретроспективная оценка точности прогнозов (walk-forward backtest) и история задержек;
 * - недиагностические медицинские предупреждения об отклонениях;
 * - динамика интенсивности боли между циклами.
 */
object CycleInsightsAnalyzer {

    private const val MIN_VALID_GAP_DAYS = 15
    private const val MAX_VALID_GAP_DAYS = 60
    private const val MAX_TREND_CYCLES = 12
    private const val FIGO_MIN_CYCLE = 24
    private const val FIGO_MAX_CYCLE = 38
    private const val NHS_MIN_CYCLE = 21
    private const val MAX_NORMAL_PERIOD_DAYS = 8
    private const val DELAY_THRESHOLD_DAYS = 3
    private const val HIGH_PAIN_THRESHOLD = 7

    fun analyze(
        settings: CycleSettings,
        confirmedIntervals: List<PeriodInterval>,
        logs: List<DayLogSnapshot>,
        summary: CycleSummary,
        today: CycleDate = CycleDate.today(),
    ): CycleInsights {
        val sortedAsc = confirmedIntervals.sortedBy { it.startEpochDay }
        val suppressed = settings.trackingMode.predictionsSuppressed

        val trendPoints = buildTrendPoints(sortedAsc, logs)
        val painTrend = buildPainTrend(trendPoints)

        if (suppressed) {
            val nonCycleAlerts = buildNonCycleMedicalAlerts(sortedAsc, logs, painTrend)
            return CycleInsights(
                trendPoints = trendPoints,
                symptomPatterns = emptyList(),
                forecastAccuracy = ForecastAccuracySummary(emptyList(), null, null, 0),
                medicalAlerts = nonCycleAlerts,
                painTrend = painTrend,
            )
        }

        val accuracy = evaluateForecastAccuracy(settings, sortedAsc)
        val patterns = findSymptomPatterns(sortedAsc, logs)
        val alerts = buildMedicalAlerts(sortedAsc, logs, summary, painTrend, today)

        return CycleInsights(
            trendPoints = trendPoints,
            symptomPatterns = patterns,
            forecastAccuracy = accuracy,
            medicalAlerts = alerts,
            painTrend = painTrend,
        )
    }

    private fun buildTrendPoints(
        sortedAsc: List<PeriodInterval>,
        logs: List<DayLogSnapshot>,
    ): List<CycleTrendPoint> {
        if (sortedAsc.isEmpty()) return emptyList()
        val points = sortedAsc.mapIndexed { idx, interval ->
            val nextStart = sortedAsc.getOrNull(idx + 1)?.startEpochDay
            val gap = nextStart?.let { (it - interval.startEpochDay).toInt() }
                ?.takeIf { it in MIN_VALID_GAP_DAYS..MAX_VALID_GAP_DAYS }
            val periodLen = (interval.endEpochDay - interval.startEpochDay + 1L).toInt().coerceAtLeast(1)
            val cycleEnd = nextStart?.minus(1L) ?: (interval.startEpochDay + 35L)
            val maxPain = logs
                .filter { it.epochDay in interval.startEpochDay..cycleEnd }
                .maxOfOrNull { it.painLevel.coerceIn(0, 10) }
                ?: 0
            val outOfRange = (gap != null && (gap < FIGO_MIN_CYCLE || gap > FIGO_MAX_CYCLE)) ||
                periodLen > MAX_NORMAL_PERIOD_DAYS
            CycleTrendPoint(
                startDate = CycleDate.fromEpochDay(interval.startEpochDay),
                cycleLengthDays = gap,
                periodLengthDays = periodLen,
                isOutOfRange = outOfRange,
                maxPainLevel = maxPain,
            )
        }
        return points.takeLast(MAX_TREND_CYCLES)
    }

    private fun evaluateForecastAccuracy(
        settings: CycleSettings,
        sortedAsc: List<PeriodInterval>,
    ): ForecastAccuracySummary {
        if (sortedAsc.size < 3) {
            return ForecastAccuracySummary(emptyList(), null, null, 0)
        }
        val entries = mutableListOf<ForecastAccuracyEntry>()
        // Начинаем с i = 2, чтобы в истории был минимум 1 завершённый цикл без подстановки настроек из будущего
        for (i in 2 until sortedAsc.size) {
            val history = sortedAsc.subList(0, i)
            val prevStart = sortedAsc[i - 1].startEpochDay
            val actualStart = sortedAsc[i].startEpochDay
            val actualGap = (actualStart - prevStart).toInt()
            if (actualGap !in MIN_VALID_GAP_DAYS..MAX_VALID_GAP_DAYS) continue

            val stats = CycleCalculator.analyzeCycleLengths(
                settings = settings.copy(lastPeriodStartEpochDay = prevStart),
                confirmedIntervals = history,
            )
            val predictedEpoch = prevStart + stats.effectiveCycleLength
            val error = (actualStart - predictedEpoch).toInt()
            entries.add(
                ForecastAccuracyEntry(
                    predictedStart = CycleDate.fromEpochDay(predictedEpoch),
                    actualStart = CycleDate.fromEpochDay(actualStart),
                    errorDays = error,
                    absErrorDays = abs(error),
                )
            )
        }
        if (entries.isEmpty()) {
            return ForecastAccuracySummary(emptyList(), null, null, 0)
        }
        val recent = entries.takeLast(MAX_TREND_CYCLES)
        val mae = recent.map { it.absErrorDays }.average().toFloat()
        val withinTwo = recent.count { it.absErrorDays <= 2 }
        val pct = ((withinTwo.toDouble() / recent.size) * 100.0).roundToInt()
        val delayed = recent.count { it.errorDays > DELAY_THRESHOLD_DAYS }
        return ForecastAccuracySummary(
            entries = recent.reversed(),
            meanAbsErrorDays = mae,
            withinTwoDaysPercent = pct,
            delayedCyclesCount = delayed,
        )
    }

    private fun findSymptomPatterns(
        sortedAsc: List<PeriodInterval>,
        logs: List<DayLogSnapshot>,
    ): List<SymptomPatternInsight> {
        if (sortedAsc.size < 2 || logs.isEmpty()) return emptyList()
        val recentCycles = sortedAsc.takeLast(6)

        // Анализируем 3 физиологически понятных окна для каждого цикла
        data class BucketKey(val symptom: SymptomOption, val phaseLabelRu: String)
        val counts = mutableMapOf<BucketKey, Int>()
        val windowCycles = mutableMapOf<String, Int>()

        val preLabel = "за 1–4 дня до начала менструации"
        val periodLabel = "в дни менструации"
        val ovLabel = "в середине цикла (около овуляции)"

        for (idx in recentCycles.indices) {
            val interval = recentCycles[idx]
            val prevInterval = recentCycles.getOrNull(idx - 1)
            val nextStart = recentCycles.getOrNull(idx + 1)?.startEpochDay

            // 1. Окно перед текущей менструацией (-4..-1)
            val preStart = interval.startEpochDay - 4L
            val preEnd = interval.startEpochDay - 1L
            val preLogs = logs.filter { it.epochDay in preStart..preEnd }
            if (preLogs.isNotEmpty() || prevInterval != null) {
                windowCycles[preLabel] = (windowCycles[preLabel] ?: 0) + 1
                preLogs.flatMap { it.symptoms }.toSet().forEach { sym ->
                    val key = BucketKey(sym, preLabel)
                    counts[key] = (counts[key] ?: 0) + 1
                }
            }

            // 2. Дни самой менструации
            val periodLogs = logs.filter { it.epochDay in interval.startEpochDay..interval.endEpochDay }
            windowCycles[periodLabel] = (windowCycles[periodLabel] ?: 0) + 1
            periodLogs.flatMap { it.symptoms }.toSet().forEach { sym ->
                val key = BucketKey(sym, periodLabel)
                counts[key] = (counts[key] ?: 0) + 1
            }

            // 3. Около расчётной овуляции (если известна длина цикла)
            val gap = nextStart?.let { (it - interval.startEpochDay).toInt() }
                ?.takeIf { it in MIN_VALID_GAP_DAYS..MAX_VALID_GAP_DAYS }
            if (gap != null) {
                val periodLen = (interval.endEpochDay - interval.startEpochDay + 1L).toInt().coerceAtLeast(1)
                val ovDay = CycleCalculator.calculateOvulationDayInCycle(gap, periodLen)
                val ovEpoch = interval.startEpochDay + (ovDay - 1)
                val ovStart = maxOf(interval.endEpochDay + 1L, ovEpoch - 2L)
                val ovEnd = ovEpoch + 2L
                if (ovStart <= ovEnd) {
                    val ovLogs = logs.filter { it.epochDay in ovStart..ovEnd }
                    windowCycles[ovLabel] = (windowCycles[ovLabel] ?: 0) + 1
                    ovLogs.flatMap { it.symptoms }.toSet().forEach { sym ->
                        val key = BucketKey(sym, ovLabel)
                        counts[key] = (counts[key] ?: 0) + 1
                    }
                }
            }
        }

        val insights = counts.entries.mapNotNull { (key, matched) ->
            val total = windowCycles[key.phaseLabelRu] ?: return@mapNotNull null
            val ratio = matched.toDouble() / total.coerceAtLeast(1)
            if (matched >= 2 && ratio >= 0.5 && key.symptom != SymptomOption.EXERCISE) {
                SymptomPatternInsight(
                    symptom = key.symptom,
                    phaseLabelRu = key.phaseLabelRu,
                    matchedCycles = matched,
                    totalCycles = total,
                    summaryRu = "В $matched из $total посл. циклов отмечалось: «${key.symptom.titleRu}» ${key.phaseLabelRu}.",
                )
            } else {
                null
            }
        }

        return insights
            .sortedWith(compareByDescending<SymptomPatternInsight> { it.matchedCycles }.thenByDescending { it.matchedCycles.toDouble() / it.totalCycles.coerceAtLeast(1) })
            .take(5)
    }

    private fun buildPainTrend(trendPoints: List<CycleTrendPoint>): PainTrendSummary? {
        val painPoints = trendPoints.filter { it.maxPainLevel > 0 }.map { it.maxPainLevel }
        if (painPoints.isEmpty()) return null
        val avg = painPoints.average().toFloat()
        val recentSlice = painPoints.takeLast(minOf(3, painPoints.size))
        val olderSlice = if (painPoints.size >= 4) painPoints.dropLast(recentSlice.size) else emptyList()
        val recentAvg = recentSlice.average().toFloat()
        val olderAvg = if (olderSlice.isNotEmpty()) olderSlice.average().toFloat() else null
        val isRising = olderAvg != null && (recentAvg - olderAvg) >= 1.5f

        val text = when {
            isRising -> "Пиковая боль в последних циклах выше предыдущих (в среднем ${formatOneDecimal(olderAvg ?: 0f)} → ${formatOneDecimal(recentAvg)} из 10)."
            recentAvg >= HIGH_PAIN_THRESHOLD -> "В последних циклах часто отмечается выраженная боль (в среднем ${formatOneDecimal(recentAvg)} из 10)."
            else -> "Средний пик дискомфорта по отмеченным циклам: ${formatOneDecimal(avg)} из 10."
        }
        return PainTrendSummary(
            averagePeakPain = avg,
            recentPeakPain = recentAvg,
            olderPeakPain = olderAvg,
            isRising = isRising,
            summaryRu = text,
        )
    }

    private fun buildNonCycleMedicalAlerts(
        sortedAsc: List<PeriodInterval>,
        logs: List<DayLogSnapshot>,
        painTrend: PainTrendSummary?,
    ): List<CycleMedicalAlert> {
        val alerts = mutableListOf<CycleMedicalAlert>()
        val recentPeriods = sortedAsc.takeLast(6)
        val prolonged = recentPeriods.filter { (it.endEpochDay - it.startEpochDay + 1L) > MAX_NORMAL_PERIOD_DAYS }
        if (prolonged.isNotEmpty()) {
            val maxDays = prolonged.maxOf { (it.endEpochDay - it.startEpochDay + 1L).toInt() }
            alerts.add(
                CycleMedicalAlert(
                    id = "prolonged_bleeding",
                    severity = CycleAlertSeverity.ATTENTION,
                    titleRu = "Продолжительное кровотечение",
                    descriptionRu = "В истории отмечены выделения длительностью до $maxDays дн. (дольше ориентира 8 дн.).",
                    actionAdviceRu = "При повторении или обильном кровотечении стоит обсудить это с врачом.",
                )
            )
        }
        appendPainAlertIfNeeded(alerts, sortedAsc, logs, painTrend)
        return alerts
    }

    private fun buildMedicalAlerts(
        sortedAsc: List<PeriodInterval>,
        logs: List<DayLogSnapshot>,
        summary: CycleSummary,
        painTrend: PainTrendSummary?,
        today: CycleDate,
    ): List<CycleMedicalAlert> {
        val alerts = mutableListOf<CycleMedicalAlert>()

        // 1. Продолжительное отсутствие менструации / выраженная задержка
        if (summary.lateDays >= 90) {
            alerts.add(
                CycleMedicalAlert(
                    id = "long_absence",
                    severity = CycleAlertSeverity.URGENT,
                    titleRu = "Длительное отсутствие менструации",
                    descriptionRu = "С даты ожидаемого начала прошло уже ${summary.lateDays} дн. (более 90 дней).",
                    actionAdviceRu = "Рекомендуется не откладывать консультацию с гинекологом для уточнения причины.",
                )
            )
        } else if (summary.lateDays >= 14) {
            alerts.add(
                CycleMedicalAlert(
                    id = "extended_delay",
                    severity = CycleAlertSeverity.ATTENTION,
                    titleRu = "Заметная задержка цикла",
                    descriptionRu = "С ожидаемой даты прошло ${summary.lateDays} дн. Причиной могут быть стресс, смена режима, гормональные колебания или беременность.",
                    actionAdviceRu = "Если задержка сохраняется, стоит сделать тест и при необходимости обратиться к врачу.",
                )
            )
        }

        // 2. Продолжительное кровотечение (> 8 дней)
        val recentPeriods = sortedAsc.takeLast(6)
        val prolonged = recentPeriods.filter { (it.endEpochDay - it.startEpochDay + 1L) > MAX_NORMAL_PERIOD_DAYS }
        if (prolonged.isNotEmpty()) {
            val maxDays = prolonged.maxOf { (it.endEpochDay - it.startEpochDay + 1L).toInt() }
            val episodeText = formatEpisodesCountRu(prolonged.size)
            alerts.add(
                CycleMedicalAlert(
                    id = "prolonged_bleeding",
                    severity = CycleAlertSeverity.ATTENTION,
                    titleRu = "Продолжительное кровотечение",
                    descriptionRu = "Зафиксировано $episodeText длительностью до $maxDays дн. (выше ориентира FIGO 8 дн.).",
                    actionAdviceRu = "Обсудите это с врачом, особенно если кровотечение обильное или вызывает слабость.",
                )
            )
        }

        // 3. Повторяющиеся слишком короткие (< 21 дн.) или длинные (> 38 дн.) циклы
        val recentGaps = sortedAsc.zipWithNext { a, b -> (b.startEpochDay - a.startEpochDay).toInt() }
            .filter { it in MIN_VALID_GAP_DAYS..MAX_VALID_GAP_DAYS }
            .takeLast(6)
        val shortCount = recentGaps.count { it < NHS_MIN_CYCLE }
        val longCount = recentGaps.count { it > FIGO_MAX_CYCLE }
        if (shortCount >= 2 || longCount >= 2) {
            val detail = when {
                shortCount >= 2 && longCount >= 2 -> "встречаются и очень короткие (< 21 дн.), и длинные (> 38 дн.) циклы"
                shortCount >= 2 -> "$shortCount из ${recentGaps.size} последних циклов короче 21 дня"
                else -> "$longCount из ${recentGaps.size} последних циклов длиннее 38 дней"
            }
            alerts.add(
                CycleMedicalAlert(
                    id = "repeated_out_of_range",
                    severity = CycleAlertSeverity.ATTENTION,
                    titleRu = "Повторяющиеся изменения длины цикла",
                    descriptionRu = "По вашим записям $detail.",
                    actionAdviceRu = "Покажите историю циклов врачу — приложение не ставит диагнозы, но это важный повод для проверки.",
                )
            )
        }

        // 4. Повторяющиеся межменструальные выделения (за последние 90 дней)
        val ninetyDaysAgo = today.minusDays(90).toEpochDay()
        val spotDays = logs.filter { log ->
            log.epochDay in ninetyDaysAgo..today.toEpochDay() &&
                SymptomOption.SPOT_BLEEDING in log.symptoms &&
                !log.isPeriodDay &&
                sortedAsc.none { log.epochDay in it.startEpochDay..it.endEpochDay }
        }
        if (spotDays.size >= 2) {
            alerts.add(
                CycleMedicalAlert(
                    id = "intermenstrual_spotting",
                    severity = CycleAlertSeverity.ATTENTION,
                    titleRu = "Повторяющиеся выделения вне цикла",
                    descriptionRu = "За последние 90 дней отмечено ${spotDays.size} дн. с мазней вне дней менструации.",
                    actionAdviceRu = "Повторяющиеся межменструальные выделения стоит обсудить с гинекологом.",
                )
            )
        }

        // 5. Сильная или усиливающаяся боль
        appendPainAlertIfNeeded(alerts, sortedAsc, logs, painTrend)

        // Порядок: сначала срочные, потом требующие внимания, потом справочные
        return alerts.sortedByDescending { it.severity.ordinal }
    }

    private fun appendPainAlertIfNeeded(
        alerts: MutableList<CycleMedicalAlert>,
        sortedAsc: List<PeriodInterval>,
        logs: List<DayLogSnapshot>,
        painTrend: PainTrendSummary?,
    ) {
        val recentSlice = sortedAsc.takeLast(6)
        val highPainCycles = recentSlice.indices.count { idx ->
            val interval = recentSlice[idx]
            val nextStart = recentSlice.getOrNull(idx + 1)?.startEpochDay
            val cycleEnd = nextStart?.minus(1L) ?: (interval.startEpochDay + 35L)
            logs.any { it.epochDay in interval.startEpochDay..cycleEnd && it.painLevel >= HIGH_PAIN_THRESHOLD }
        }
        if (highPainCycles >= 2 || painTrend?.isRising == true) {
            val desc = if (painTrend?.isRising == true) {
                painTrend.summaryRu
            } else {
                "Выраженная боль (7/10 и выше) отмечена в $highPainCycles из последних циклов."
            }
            alerts.add(
                CycleMedicalAlert(
                    id = "strong_or_rising_pain",
                    severity = CycleAlertSeverity.ATTENTION,
                    titleRu = if (painTrend?.isRising == true) "Боль усиливается между циклами" else "Повторяющаяся сильная боль",
                    descriptionRu = desc,
                    actionAdviceRu = "Если боль мешает обычным делам или нарастает, обратитесь к врачу. При резкой нестерпимой боли нужна срочная помощь.",
                )
            )
        }
    }

    private fun formatEpisodesCountRu(count: Int): String {
        val mod100 = count % 100
        val mod10 = count % 10
        val word = when {
            mod100 in 11..14 -> "эпизодов"
            mod10 == 1 -> "эпизод"
            mod10 in 2..4 -> "эпизода"
            else -> "эпизодов"
        }
        return "$count $word"
    }

    private fun formatOneDecimal(value: Float): String {
        val rounded = (value * 10f).roundToInt() / 10f
        return if (rounded % 1f == 0f) rounded.toInt().toString() else rounded.toString().replace('.', ',')
    }
}
