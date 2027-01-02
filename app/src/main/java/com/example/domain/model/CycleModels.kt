package com.example.domain.model

enum class CyclePhase(
    val titleRu: String,
    val partnerHintRu: String,
    val bodyTipRu: String,
    val nutritionAndCareRu: String,
) {
    MENSTRUATION(
        titleRu = "Менструация",
        partnerHintRu = "Сейчас время особой бережности: предложите тёплый чай, плед и отдых.",
        bodyTipRu = "Уровень гормонов минимальный — организму полезен мягкий режим, тепло и полноценный сон.",
        nutritionAndCareRu = "Добавьте в рацион железо и магний, пейте больше тёплой воды, замените интенсивный спорт на растяжку."
    ),
    FOLLICULAR(
        titleRu = "Фолликулярная фаза",
        partnerHintRu = "Энергия постепенно растёт — отличное время для прогулок и совместных планов.",
        bodyTipRu = "Растёт эстроген: прибавляется ясность ума, лёгкость и мотивация к новым задачам.",
        nutritionAndCareRu = "Подходит умеренно-активный ритм, свежие овощи, белок и прогулки на свежем воздухе."
    ),
    OVULATION(
        titleRu = "Овуляция",
        partnerHintRu = "Пик энергии и лёгкости, хорошее настроение и открытость к общению.",
        bodyTipRu = "Максимальная выносливость, уверенность и общительность — пик естественной энергии цикла.",
        nutritionAndCareRu = "Отличное время для активности и важных встреч; не забывайте поддерживать водный баланс."
    ),
    LUTEAL(
        titleRu = "Лютеиновая фаза",
        partnerHintRu = "Может появиться усталость или повышенная чувствительность — важны внимание и поддержка.",
        bodyTipRu = "Прогестерон замедляет темп: возможны перепады настроения, тяга к сладкому и сонливость.",
        nutritionAndCareRu = "Старайтесь спать 8 часов, снизьте количество кофеина и соли, выбирайте спокойные ритуалы отдыха."
    ),
}

enum class FlowIntensity(val code: String, val titleRu: String) {
    NONE("none", "Не указано"),
    LIGHT("light", "Скудные"),
    MEDIUM("medium", "Умеренные"),
    HEAVY("heavy", "Обильные");

    companion object {
        fun fromCode(code: String): FlowIntensity =
            entries.firstOrNull { it.code == code } ?: NONE
    }
}

enum class ConceptionChance(val headerRu: String) {
    LOW("Низкая · Оценка вероятности"),
    MEDIUM("Средняя · Фертильное окно"),
    HIGH("Высокая · Пик окна (оценка)"),
    NOT_APPLICABLE("Календарный прогноз отключён"),
}

enum class PredictionConfidence(val titleRu: String) {
    HIGH("Высокая"),
    MEDIUM("Средняя"),
    LOW("Низкая"),
    NOT_APPLICABLE("Неприменимо"),
}

enum class CycleTrackingMode(
    val code: String,
    val titleRu: String,
    val shortTitleRu: String,
    val descriptionRu: String,
    val limitationRu: String,
    val predictionsSuppressed: Boolean,
) {
    NATURAL(
        code = "natural",
        titleRu = "Обычный цикл",
        shortTitleRu = "Обычный",
        descriptionRu = "Расчёт по индивидуальной истории последних циклов с учётом вариативности и диапазона неопределённости.",
        limitationRu = "Календарный прогноз не подтверждает овуляцию и не является надёжным методом контрацепции.",
        predictionsSuppressed = false,
    ),
    PREGNANCY(
        code = "pregnancy",
        titleRu = "Беременность",
        shortTitleRu = "Беременность",
        descriptionRu = "Режим наблюдения за самочувствием во время беременности.",
        limitationRu = "Прогноз менструации, овуляции и фертильного окна отключён. По всем вопросам обращайтесь к врачу.",
        predictionsSuppressed = true,
    ),
    POSTPARTUM(
        code = "postpartum",
        titleRu = "Послеродовой период",
        shortTitleRu = "После родов",
        descriptionRu = "Период восстановления организма после родов — цикл может возвращаться постепенно и нерегулярно.",
        limitationRu = "Овуляция может произойти до первой менструации, поэтому календарные прогнозы отключены.",
        predictionsSuppressed = true,
    ),
    BREASTFEEDING(
        code = "breastfeeding",
        titleRu = "Грудное вскармливание",
        shortTitleRu = "ГВ",
        descriptionRu = "Во время лактации пролактин может задерживать или делать цикл нерегулярным.",
        limitationRu = "Грудное вскармливание не гарантирует отсутствие овуляции. Календарные прогнозы отключены.",
        predictionsSuppressed = true,
    ),
    HORMONAL_CONTRACEPTION(
        code = "hormonal_contraception",
        titleRu = "Гормональная контрацепция",
        shortTitleRu = "Контрацепция",
        descriptionRu = "На фоне приёма гормональных средств кровотечения могут быть кровотечениями отмены, а овуляция обычно подавлена.",
        limitationRu = "Календарный расчёт овуляции и фертильного окна неприменим. Следуйте инструкции и рекомендациям врача.",
        predictionsSuppressed = true,
    );

    companion object {
        fun fromCode(code: String?): CycleTrackingMode {
            val normalized = code?.trim()?.lowercase()
            return entries.firstOrNull { it.code == normalized } ?: NATURAL
        }
    }
}

enum class AppThemeMode(val titleRu: String) {
    SYSTEM("Системная"),
    LIGHT("Светлая"),
    DARK("Тёмная"),
}

enum class UserRole(val titleRu: String) {
    OWNER("Девушка"),
    PARTNER("Партнёр"),
}

enum class MoodOption(val code: String, val titleRu: String) {
    CALM("calm", "Спокойствие"),
    TENDER("tender", "Нежность"),
    JOY("joy", "Радость"),
    TIRED("tired", "Усталость"),
    IRRITABLE("irritable", "Раздражительность"),
    ANXIOUS("anxious", "Тревога"),
    SAD("sad", "Грусть"),
    INSPIRED("inspired", "Вдохновение");

    companion object {
        fun fromCode(code: String): MoodOption? = entries.firstOrNull { it.code == code }
    }
}

enum class SymptomOption(val code: String, val titleRu: String) {
    CRAMPS("cramps", "Боли в животе"),
    LOWER_BACK("lower_back", "Поясница"),
    HEADACHE("headache", "Головная боль"),
    SPASMS("spasms", "Спазмы"),
    ENERGY("energy", "Много сил"),
    SLEEPY("sleepy", "Сонливость"),
    NEEDS_CARE("needs_care", "Нужна забота"),
    CRAVINGS("cravings", "Хочется сладкого"),
    BLOATING("bloating", "Тяжесть и отёчность"),
    SKIN("skin", "Чувствительная кожа"),
    SENSITIVE("sensitive", "Чувствительность"),
    BREAST_TENDERNESS("breast_tenderness", "Чувствительность груди"),
    APPETITE("appetite", "Повышенный аппетит"),
    LIBIDO_HIGH("libido_high", "Высокое либидо"),
    DISCHARGE("discharge", "Заметные выделения"),
    FATIGUE("fatigue", "Упадок сил"),
    EXERCISE("exercise", "Тренировка"),
    SPOT_BLEEDING("spot_bleeding", "Мазня вне цикла");

    companion object {
        fun fromCode(code: String): SymptomOption? = entries.firstOrNull { it.code == code }
    }
}

data class CycleSettings(
    val cycleLength: Int = DEFAULT_CYCLE_LENGTH,
    val periodLength: Int = DEFAULT_PERIOD_LENGTH,
    val lastPeriodStartEpochDay: Long = CycleDate.today().minusDays(22).toEpochDay(),
    val trackingMode: CycleTrackingMode = CycleTrackingMode.NATURAL,
) {
    companion object {
        const val MIN_CYCLE_LENGTH = 21
        const val MAX_CYCLE_LENGTH = 40
        const val DEFAULT_CYCLE_LENGTH = 28
        const val MIN_PERIOD_LENGTH = 2
        const val MAX_PERIOD_LENGTH = 10
        const val DEFAULT_PERIOD_LENGTH = 5
    }
}

data class CycleSummary(
    val today: CycleDate,
    val cycleDay: Int,
    val cycleLength: Int,
    val periodLength: Int,
    val currentPhase: CyclePhase,
    val conceptionChance: ConceptionChance,
    val daysUntilNextPeriod: Int,
    val nextPeriodDate: CycleDate,
    val ovulationDayInCycle: Int,
    val nextOvulationDate: CycleDate,
    val daysUntilOvulation: Int,
    val fertileStartDayInCycle: Int,
    val fertileEndDayInCycle: Int,
    val isPeriodActiveToday: Boolean,
    val currentPeriodDayNumber: Int,
    val currentPeriodStartDate: CycleDate,
    val lateDays: Int = 0,
    val trackingMode: CycleTrackingMode = CycleTrackingMode.NATURAL,
    val nextPeriodEarliestDate: CycleDate = nextPeriodDate,
    val nextPeriodLatestDate: CycleDate = nextPeriodDate,
    val periodUncertaintyDays: Int = 0,
    val ovulationEarliestDayInCycle: Int = ovulationDayInCycle,
    val ovulationLatestDayInCycle: Int = ovulationDayInCycle,
    val fertileEarliestDayInCycle: Int = fertileStartDayInCycle,
    val fertileLatestDayInCycle: Int = fertileEndDayInCycle,
    val confidence: PredictionConfidence = PredictionConfidence.LOW,
    val confidenceReasonRu: String = "",
    val analyzedCyclesCount: Int = 0,
    val minObservedCycleLength: Int? = null,
    val maxObservedCycleLength: Int? = null,
    val cycleVariationDays: Int? = null,
    val isIrregular: Boolean = false,
    val hasTrendShift: Boolean = false,
    val trendDescriptionRu: String = "",
    val isOvulationPredictionAvailable: Boolean = !trackingMode.predictionsSuppressed,
    val limitationNoteRu: String = trackingMode.limitationRu,
)

data class CalendarDayInfo(
    val date: CycleDate,
    val isCurrentMonth: Boolean,
    val isToday: Boolean,
    val dayInCycle: Int,
    val phase: CyclePhase,
    val isConfirmedPeriod: Boolean,
    val isPredictedPeriod: Boolean,
    val isOvulation: Boolean,
    val isFertileWindow: Boolean,
    val hasMoodOrSymptomLog: Boolean,
    val flowIntensity: FlowIntensity = FlowIntensity.NONE,
    val waterGlasses: Int = 0,
)

data class CycleHistoryEntry(
    val startDate: CycleDate,
    val endDate: CycleDate,
    val periodLengthDays: Int,
    val cycleLengthDays: Int?,
)

data class CycleForecastEntry(
    val cycleIndex: Int,
    val periodStartDate: CycleDate,
    val periodEndDate: CycleDate,
    val ovulationDate: CycleDate,
)

enum class CycleRegularity(val titleRu: String, val descriptionRu: String) {
    INSUFFICIENT("Недостаточно данных", "Запишите минимум 3 полных цикла для точной оценки регулярности"),
    REGULAR("Регулярный цикл", "Разброс длительности в пределах нормы FIGO 2018 (до 7 дней, цикл 24–38 дн.)"),
    MODERATE("Небольшие колебания", "Колебания длительности от 8 до 9 дней — возможен небольшой сдвиг дат"),
    IRREGULAR("Нерегулярный цикл", "Разброс от 10 дней или длина вне нормы 21–38 дней — точность календаря снижена"),
}

data class CycleAnalytics(
    val recordedCyclesCount: Int,
    val averageCycleLength: Int,
    val averagePeriodLength: Int,
    val minCycleLength: Int?,
    val maxCycleLength: Int?,
    val regularity: CycleRegularity,
    val history: List<CycleHistoryEntry>,
    val upcomingForecast: List<CycleForecastEntry>,
    val topMoods: List<Pair<MoodOption, Int>>,
    val topSymptoms: List<Pair<SymptomOption, Int>>,
    val totalLoggedDays: Int,
    val averageWaterGlasses: Float?,
    val averageSleepHours: Float?,
    val trackingMode: CycleTrackingMode = CycleTrackingMode.NATURAL,
    val weightedCycleLength: Int = averageCycleLength,
    val analyzedCyclesCount: Int = 0,
    val cycleVariationDays: Int? = null,
    val confidence: PredictionConfidence = PredictionConfidence.LOW,
    val confidenceReasonRu: String = "",
    val hasTrendShift: Boolean = false,
    val trendDescriptionRu: String = "",
    val isOvulationPredictionAvailable: Boolean = !trackingMode.predictionsSuppressed,
    val limitationNoteRu: String = trackingMode.limitationRu,
)

object PainLevelHelper {
    const val MIN_PAIN = 1
    const val MAX_PAIN = 10

    fun normalize(value: Int): Int = value.coerceIn(0, MAX_PAIN)

    fun labelRu(level: Int): String = when (normalize(level)) {
        0 -> "Не указано"
        1, 2 -> "Едва заметная"
        3, 4 -> "Лёгкая"
        5, 6 -> "Умеренная"
        7, 8 -> "Сильная"
        else -> "Очень сильная"
    }

    fun partnerCareAdviceRu(level: Int): String = when (normalize(level)) {
        in 7..10 -> "Сильный дискомфорт — предложите тёплую грелку, чай, тишину и помощь с делами."
        in 4..6 -> "Заметный дискомфорт — будьте мягче, спросите, чем можно облегчить вечер."
        in 1..3 -> "Небольшой дискомфорт — просто будьте рядом и не забывайте о тепле."
        else -> ""
    }
}
