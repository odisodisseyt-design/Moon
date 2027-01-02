package com.example.data.repository

import com.example.data.local.CycleDao
import com.example.data.local.CyclePeriodEntity
import com.example.data.local.DailyLogEntity
import com.example.data.local.PartnerSnapshotEntity
import com.example.data.local.UserPreferencesRepository
import com.example.domain.calculator.CycleCalculator
import com.example.domain.calculator.DayLogSnapshot
import com.example.domain.calculator.PeriodInterval
import com.example.domain.model.CycleDate
import com.example.domain.model.FlowIntensity
import com.example.domain.model.MoodOption
import com.example.domain.model.SymptomOption
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class CycleRepository(
    private val dao: CycleDao,
    private val preferencesRepository: UserPreferencesRepository,
) {
    val periodsFlow: Flow<List<PeriodInterval>> = dao.observePeriods().map { list ->
        list.map { PeriodInterval(it.startEpochDay, it.endEpochDay) }
    }

    val logsFlow: Flow<Map<Long, DayLogSnapshot>> = dao.observeDailyLogs().map { entities ->
        entities.associate { entity ->
            entity.epochDay to entity.toSnapshot()
        }
    }

    val partnerSnapshotFlow: Flow<PartnerSnapshotEntity?> = dao.observeLatestPartnerSnapshot()

    suspend fun seedInitialPeriodIfNeeded(startEpochDay: Long, periodLength: Int) {
        seedInitialPeriodsIfNeeded(
            periods = listOf(
                PeriodInterval(
                    startEpochDay = startEpochDay,
                    endEpochDay = startEpochDay + (periodLength.coerceIn(2, 10) - 1),
                )
            ),
            fallbackStartEpochDay = startEpochDay,
            periodLength = periodLength,
        )
    }

    /**
     * Сохраняет стартовую историю циклов, указанную при первом запуске.
     * Не перезаписывает уже существующие записи, объединяет пересекающиеся интервалы
     * и отбрасывает даты в будущем.
     */
    suspend fun seedInitialPeriodsIfNeeded(
        periods: List<PeriodInterval>,
        fallbackStartEpochDay: Long,
        periodLength: Int,
        today: CycleDate = CycleDate.today(),
    ) {
        val existing = dao.getPeriodsOnce()
        if (existing.isNotEmpty()) return

        val todayEpoch = today.toEpochDay()
        val safeLen = periodLength.coerceIn(2, 10)
        val raw = periods.ifEmpty {
            listOf(PeriodInterval(fallbackStartEpochDay, fallbackStartEpochDay + (safeLen - 1)))
        }
        val normalized = raw
            .filter { it.startEpochDay <= todayEpoch }
            .map { interval ->
                val start = interval.startEpochDay
                val duration = (interval.endEpochDay - start + 1L).coerceIn(1L, 14L)
                val end = minOf(start + (duration - 1L), todayEpoch)
                PeriodInterval(start, maxOf(start, end))
            }
            .sortedBy { it.startEpochDay }

        val merged = mutableListOf<PeriodInterval>()
        for (item in normalized) {
            val prev = merged.lastOrNull()
            if (prev != null && item.startEpochDay <= prev.endEpochDay + 1L) {
                merged[merged.lastIndex] = PeriodInterval(
                    startEpochDay = prev.startEpochDay,
                    endEpochDay = maxOf(prev.endEpochDay, item.endEpochDay),
                )
            } else {
                merged.add(item)
            }
        }

        val finalList = merged.ifEmpty {
            val safeStart = minOf(fallbackStartEpochDay, todayEpoch)
            listOf(PeriodInterval(safeStart, minOf(safeStart + (safeLen - 1), todayEpoch)))
        }
        finalList.forEach { interval ->
            dao.insertPeriod(
                CyclePeriodEntity(
                    startEpochDay = interval.startEpochDay,
                    endEpochDay = interval.endEpochDay,
                )
            )
        }
    }

    /**
     * Синхронизирует последний подтверждённый интервал с датой «Последнее начало» из настроек,
     * не затрагивая более ранние циклы, заметки, настроение и водный баланс.
     * Возвращает фактически применённую дату начала.
     */
    suspend fun updateLatestPeriodStart(
        oldStartEpochDay: Long,
        newStartEpochDay: Long,
        periodLength: Int,
        today: CycleDate = CycleDate.today(),
    ): Long {
        val todayEpoch = today.toEpochDay()
        val safeNewStart = minOf(newStartEpochDay, todayEpoch)
        if (oldStartEpochDay == safeNewStart) return safeNewStart

        val existing = dao.getPeriodsOnce()
        if (existing.isEmpty()) return safeNewStart

        val target = existing.firstOrNull { it.startEpochDay == oldStartEpochDay }
            ?: existing.filter { it.startEpochDay <= todayEpoch }.maxByOrNull { it.startEpochDay }
            ?: return safeNewStart

        if (target.startEpochDay == safeNewStart) return safeNewStart

        val others = existing.filter { it.id != target.id }
        val durationDays = (target.endEpochDay - target.startEpochDay + 1L)
            .takeIf { it in 1L..14L }
            ?: periodLength.toLong().coerceIn(2L, 10L)
        val newEndEpoch = safeNewStart + (durationDays - 1L)
        val collides = others.any { safeNewStart <= it.endEpochDay && newEndEpoch >= it.startEpochDay }
        if (collides) return target.startEpochDay

        dao.deletePeriodById(target.id)
        dao.insertPeriod(
            CyclePeriodEntity(
                startEpochDay = safeNewStart,
                endEpochDay = newEndEpoch,
            )
        )

        // Очищаем старый флаг isPeriodDay на сдвинутых днях, чтобы календарь не оставлял «фантомные» дни
        for (epoch in target.startEpochDay..target.endEpochDay) {
            if (epoch in safeNewStart..newEndEpoch) continue
            val log = dao.getDailyLog(epoch)
            if (log != null && log.isPeriodDay) {
                dao.upsertDailyLog(
                    log.copy(
                        isPeriodDay = false,
                        flowCode = FlowIntensity.NONE.code,
                        updatedAtMillis = System.currentTimeMillis(),
                    )
                )
            }
        }
        return safeNewStart
    }

    suspend fun startPeriodToday(today: CycleDate = CycleDate.today()) {
        val prefs = preferencesRepository.getSnapshot()
        val todayEpoch = today.toEpochDay()
        val safePeriodLen = CycleCalculator.normalizePeriodLength(
            prefs.cycleSettings.periodLength,
            prefs.cycleSettings.cycleLength
        )

        val existing = dao.getPeriodsOnce()
        val endEpoch = todayEpoch + (safePeriodLen - 1)
        val overlapping = existing.filter {
            todayEpoch <= it.endEpochDay + 1L && endEpoch >= it.startEpochDay - 1L
        }
        if (overlapping.isEmpty()) {
            dao.insertPeriod(
                CyclePeriodEntity(
                    startEpochDay = todayEpoch,
                    endEpochDay = endEpoch,
                )
            )
        } else {
            val alreadyCoversToday = overlapping.any { todayEpoch in it.startEpochDay..it.endEpochDay }
            if (!alreadyCoversToday) {
                val mergedStart = minOf(todayEpoch, overlapping.minOf { it.startEpochDay })
                val mergedEnd = maxOf(endEpoch, overlapping.maxOf { it.endEpochDay })
                overlapping.forEach { dao.deletePeriodById(it.id) }
                dao.insertPeriod(CyclePeriodEntity(startEpochDay = mergedStart, endEpochDay = mergedEnd))
            }
        }

        val existingLog = dao.getDailyLog(todayEpoch)
        dao.upsertDailyLog(
            DailyLogEntity(
                epochDay = todayEpoch,
                isPeriodDay = true,
                moodCodesCsv = existingLog?.moodCodesCsv ?: "",
                symptomCodesCsv = existingLog?.symptomCodesCsv ?: "",
                note = existingLog?.note ?: "",
                flowCode = existingLog?.flowCode?.takeIf { it != FlowIntensity.NONE.code } ?: FlowIntensity.MEDIUM.code,
                waterGlasses = existingLog?.waterGlasses ?: 0,
                sleepHours = existingLog?.sleepHours ?: 0,
                basalTempCelsius = existingLog?.basalTempCelsius,
                painLevel = existingLog?.painLevel ?: 0,
                updatedAtMillis = System.currentTimeMillis(),
            )
        )

        preferencesRepository.updateCycleSettings(
            cycleLength = prefs.cycleSettings.cycleLength,
            periodLength = prefs.cycleSettings.periodLength,
            lastPeriodStartEpochDay = todayEpoch,
        )
    }

    suspend fun endPeriodToday(today: CycleDate = CycleDate.today()) {
        val todayEpoch = today.toEpochDay()
        val existing = dao.getPeriodsOnce()
        val active = existing.firstOrNull { todayEpoch in it.startEpochDay..it.endEpochDay }
        if (active != null) {
            if (todayEpoch > active.startEpochDay) {
                dao.insertPeriod(active.copy(endEpochDay = todayEpoch - 1))
            } else {
                // Завершение в 1-й день удаляет сегодняшнюю запись целиком
                dao.deletePeriodById(active.id)
                val prefs = preferencesRepository.getSnapshot()
                if (prefs.cycleSettings.lastPeriodStartEpochDay == active.startEpochDay) {
                    val previousStart = existing
                        .filter { it.id != active.id && it.startEpochDay < todayEpoch }
                        .maxByOrNull { it.startEpochDay }
                        ?.startEpochDay
                        ?: today.minusDays(22).toEpochDay()
                    preferencesRepository.updateCycleSettings(
                        cycleLength = prefs.cycleSettings.cycleLength,
                        periodLength = prefs.cycleSettings.periodLength,
                        lastPeriodStartEpochDay = previousStart,
                    )
                }
            }
        }
        val existingLog = dao.getDailyLog(todayEpoch)
        if (existingLog != null && existingLog.isPeriodDay) {
            dao.upsertDailyLog(
                existingLog.copy(
                    isPeriodDay = false,
                    flowCode = FlowIntensity.NONE.code,
                    updatedAtMillis = System.currentTimeMillis(),
                )
            )
        }
    }

    suspend fun togglePeriodDay(date: CycleDate) {
        val epoch = date.toEpochDay()
        val existing = dao.getPeriodsOnce()
        val matching = existing.firstOrNull { epoch in it.startEpochDay..it.endEpochDay }
        val log = dao.getDailyLog(epoch)

        if (matching != null) {
            when {
                matching.startEpochDay == matching.endEpochDay -> dao.deletePeriodById(matching.id)
                epoch == matching.startEpochDay -> dao.insertPeriod(matching.copy(startEpochDay = epoch + 1))
                epoch == matching.endEpochDay -> dao.insertPeriod(matching.copy(endEpochDay = epoch - 1))
                else -> {
                    dao.insertPeriod(matching.copy(endEpochDay = epoch - 1))
                    dao.insertPeriod(CyclePeriodEntity(startEpochDay = epoch + 1, endEpochDay = matching.endEpochDay))
                }
            }
            if (log != null) {
                dao.upsertDailyLog(
                    log.copy(
                        isPeriodDay = false,
                        flowCode = FlowIntensity.NONE.code,
                        updatedAtMillis = System.currentTimeMillis(),
                    )
                )
            }
        } else {
            val prefs = preferencesRepository.getSnapshot()
            // Если рядом есть интервалы (вчера и/или завтра), объединяем их в один непрерывный цикл
            val adjacentBefore = existing.firstOrNull { it.endEpochDay == epoch - 1 }
            val adjacentAfter = existing.firstOrNull { it.startEpochDay == epoch + 1 }
            when {
                adjacentBefore != null && adjacentAfter != null && adjacentBefore.id != adjacentAfter.id -> {
                    dao.insertPeriod(adjacentBefore.copy(endEpochDay = adjacentAfter.endEpochDay))
                    dao.deletePeriodById(adjacentAfter.id)
                }
                adjacentBefore != null -> dao.insertPeriod(adjacentBefore.copy(endEpochDay = epoch))
                adjacentAfter != null -> dao.insertPeriod(adjacentAfter.copy(startEpochDay = epoch))
                else -> dao.insertPeriod(CyclePeriodEntity(startEpochDay = epoch, endEpochDay = epoch))
            }
            dao.upsertDailyLog(
                DailyLogEntity(
                    epochDay = epoch,
                    isPeriodDay = true,
                    moodCodesCsv = log?.moodCodesCsv ?: "",
                    symptomCodesCsv = log?.symptomCodesCsv ?: "",
                    note = log?.note ?: "",
                    flowCode = log?.flowCode?.takeIf { it != FlowIntensity.NONE.code } ?: FlowIntensity.MEDIUM.code,
                    waterGlasses = log?.waterGlasses ?: 0,
                    sleepHours = log?.sleepHours ?: 0,
                    basalTempCelsius = log?.basalTempCelsius,
                    painLevel = log?.painLevel ?: 0,
                    updatedAtMillis = System.currentTimeMillis(),
                )
            )
            if (epoch > prefs.cycleSettings.lastPeriodStartEpochDay && adjacentBefore == null) {
                preferencesRepository.updateCycleSettings(
                    cycleLength = prefs.cycleSettings.cycleLength,
                    periodLength = prefs.cycleSettings.periodLength,
                    lastPeriodStartEpochDay = epoch,
                )
            }
        }
    }

    suspend fun setPeriodDay(date: CycleDate, isPeriod: Boolean) {
        val epoch = date.toEpochDay()
        val existing = dao.getPeriodsOnce()
        val matchingIntervals = existing.filter { epoch in it.startEpochDay..it.endEpochDay }
        val log = dao.getDailyLog(epoch)

        if (!isPeriod) {
            matchingIntervals.forEach { matching ->
                when {
                    matching.startEpochDay == matching.endEpochDay -> dao.deletePeriodById(matching.id)
                    epoch == matching.startEpochDay -> dao.insertPeriod(matching.copy(startEpochDay = epoch + 1))
                    epoch == matching.endEpochDay -> dao.insertPeriod(matching.copy(endEpochDay = epoch - 1))
                    else -> {
                        dao.insertPeriod(matching.copy(endEpochDay = epoch - 1))
                        dao.insertPeriod(CyclePeriodEntity(startEpochDay = epoch + 1, endEpochDay = matching.endEpochDay))
                    }
                }
            }
            if (log != null && log.isPeriodDay) {
                dao.upsertDailyLog(
                    log.copy(
                        isPeriodDay = false,
                        flowCode = FlowIntensity.NONE.code,
                        updatedAtMillis = System.currentTimeMillis(),
                    )
                )
            }
        } else if (matchingIntervals.isEmpty() || log?.isPeriodDay != true) {
            if (matchingIntervals.isEmpty()) {
                val adjacentBefore = existing.firstOrNull { it.endEpochDay == epoch - 1 }
                val adjacentAfter = existing.firstOrNull { it.startEpochDay == epoch + 1 }
                when {
                    adjacentBefore != null && adjacentAfter != null && adjacentBefore.id != adjacentAfter.id -> {
                        dao.insertPeriod(adjacentBefore.copy(endEpochDay = adjacentAfter.endEpochDay))
                        dao.deletePeriodById(adjacentAfter.id)
                    }
                    adjacentBefore != null -> dao.insertPeriod(adjacentBefore.copy(endEpochDay = epoch))
                    adjacentAfter != null -> dao.insertPeriod(adjacentAfter.copy(startEpochDay = epoch))
                    else -> dao.insertPeriod(CyclePeriodEntity(startEpochDay = epoch, endEpochDay = epoch))
                }
            }
            dao.upsertDailyLog(
                DailyLogEntity(
                    epochDay = epoch,
                    isPeriodDay = true,
                    moodCodesCsv = log?.moodCodesCsv ?: "",
                    symptomCodesCsv = log?.symptomCodesCsv ?: "",
                    note = log?.note ?: "",
                    flowCode = log?.flowCode?.takeIf { it != FlowIntensity.NONE.code } ?: FlowIntensity.MEDIUM.code,
                    waterGlasses = log?.waterGlasses ?: 0,
                    sleepHours = log?.sleepHours ?: 0,
                    basalTempCelsius = log?.basalTempCelsius,
                    painLevel = log?.painLevel ?: 0,
                    updatedAtMillis = System.currentTimeMillis(),
                )
            )
            val prefs = preferencesRepository.getSnapshot()
            if (epoch > prefs.cycleSettings.lastPeriodStartEpochDay && matchingIntervals.isEmpty() &&
                existing.none { it.endEpochDay == epoch - 1 }
            ) {
                preferencesRepository.updateCycleSettings(
                    cycleLength = prefs.cycleSettings.cycleLength,
                    periodLength = prefs.cycleSettings.periodLength,
                    lastPeriodStartEpochDay = epoch,
                )
            }
        }
    }

    suspend fun markPeriodStartOnDate(startDate: CycleDate) {
        val prefs = preferencesRepository.getSnapshot()
        val startEpoch = startDate.toEpochDay()
        val safePeriodLen = CycleCalculator.normalizePeriodLength(
            prefs.cycleSettings.periodLength,
            prefs.cycleSettings.cycleLength,
        )
        val endEpoch = startEpoch + (safePeriodLen - 1)
        val existing = dao.getPeriodsOnce()
        val overlapping = existing.filter { startEpoch <= it.endEpochDay + 1L && endEpoch >= it.startEpochDay - 1L }
        val alreadyContained = overlapping.any { startEpoch >= it.startEpochDay && endEpoch <= it.endEpochDay }
        if (!alreadyContained) {
            if (overlapping.isEmpty()) {
                dao.insertPeriod(CyclePeriodEntity(startEpochDay = startEpoch, endEpochDay = endEpoch))
            } else {
                val mergedStart = minOf(startEpoch, overlapping.minOf { it.startEpochDay })
                val mergedEnd = maxOf(endEpoch, overlapping.maxOf { it.endEpochDay })
                overlapping.forEach { dao.deletePeriodById(it.id) }
                dao.insertPeriod(CyclePeriodEntity(startEpochDay = mergedStart, endEpochDay = mergedEnd))
            }
        }
        val existingLog = dao.getDailyLog(startEpoch)
        dao.upsertDailyLog(
            DailyLogEntity(
                epochDay = startEpoch,
                isPeriodDay = true,
                moodCodesCsv = existingLog?.moodCodesCsv ?: "",
                symptomCodesCsv = existingLog?.symptomCodesCsv ?: "",
                note = existingLog?.note ?: "",
                flowCode = existingLog?.flowCode?.takeIf { it != FlowIntensity.NONE.code } ?: FlowIntensity.MEDIUM.code,
                waterGlasses = existingLog?.waterGlasses ?: 0,
                sleepHours = existingLog?.sleepHours ?: 0,
                basalTempCelsius = existingLog?.basalTempCelsius,
                painLevel = existingLog?.painLevel ?: 0,
                updatedAtMillis = System.currentTimeMillis(),
            )
        )
        if (startEpoch >= prefs.cycleSettings.lastPeriodStartEpochDay) {
            preferencesRepository.updateCycleSettings(
                cycleLength = prefs.cycleSettings.cycleLength,
                periodLength = prefs.cycleSettings.periodLength,
                lastPeriodStartEpochDay = startEpoch,
            )
        }
    }

    suspend fun saveDayMoodAndSymptoms(
        date: CycleDate,
        moods: List<MoodOption>,
        symptoms: List<SymptomOption>,
        note: String,
        flowIntensity: FlowIntensity = FlowIntensity.NONE,
        waterGlasses: Int = 0,
        sleepHours: Int = 0,
        basalTempCelsius: Float? = null,
        painLevel: Int = 0,
    ) {
        val epoch = date.toEpochDay()
        val existing = dao.getDailyLog(epoch)
        val periods = dao.getPeriodsOnce()
        val isPeriod = existing?.isPeriodDay ?: periods.any { epoch in it.startEpochDay..it.endEpochDay }
        dao.upsertDailyLog(
            DailyLogEntity(
                epochDay = epoch,
                isPeriodDay = isPeriod,
                moodCodesCsv = moods.joinToString(",") { it.code },
                symptomCodesCsv = symptoms.joinToString(",") { it.code },
                note = note.trim().take(240),
                flowCode = if (isPeriod) flowIntensity.code else FlowIntensity.NONE.code,
                waterGlasses = waterGlasses.coerceIn(0, 12),
                sleepHours = sleepHours.coerceIn(0, 16),
                basalTempCelsius = basalTempCelsius?.takeIf { it.isFinite() }?.coerceIn(35.0f, 39.5f),
                painLevel = painLevel.coerceIn(0, 10),
                updatedAtMillis = System.currentTimeMillis(),
            )
        )
    }

    suspend fun incrementTodayWater(delta: Int, today: CycleDate = CycleDate.today()) {
        val epoch = today.toEpochDay()
        val existing = dao.getDailyLog(epoch)
        val nextWater = ((existing?.waterGlasses ?: 0) + delta).coerceIn(0, 12)
        if (existing != null) {
            dao.upsertDailyLog(
                existing.copy(
                    waterGlasses = nextWater,
                    updatedAtMillis = System.currentTimeMillis(),
                )
            )
        } else {
            val periods = dao.getPeriodsOnce()
            val isPeriod = periods.any { epoch in it.startEpochDay..it.endEpochDay }
            dao.upsertDailyLog(
                DailyLogEntity(
                    epochDay = epoch,
                    isPeriodDay = isPeriod,
                    waterGlasses = nextWater,
                    updatedAtMillis = System.currentTimeMillis(),
                )
            )
        }
    }

    suspend fun savePartnerSnapshot(snapshot: PartnerSnapshotEntity) {
        dao.upsertPartnerSnapshot(snapshot)
    }

    suspend fun clearPartnerSnapshot() {
        dao.clearPartnerSnapshots()
    }

    private fun DailyLogEntity.toSnapshot(): DayLogSnapshot {
        val moods = moodCodesCsv.split(",")
            .mapNotNull { code -> MoodOption.fromCode(code.trim()) }
        val symptoms = symptomCodesCsv.split(",")
            .mapNotNull { code -> SymptomOption.fromCode(code.trim()) }
        return DayLogSnapshot(
            epochDay = epochDay,
            isPeriodDay = isPeriodDay,
            moods = moods,
            symptoms = symptoms,
            note = note,
            flowIntensity = FlowIntensity.fromCode(flowCode),
            waterGlasses = waterGlasses,
            sleepHours = sleepHours,
            basalTempCelsius = basalTempCelsius,
            painLevel = painLevel.coerceIn(0, 10),
        )
    }
}
