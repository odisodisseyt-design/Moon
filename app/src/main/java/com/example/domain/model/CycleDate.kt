package com.example.domain.model

import kotlin.math.abs

/**
 * Дата без привязки к часовым поясам и API 26+, совместимая с minSdk 24.
 */
data class CycleDate(
    val year: Int,
    val month: Int,
    val day: Int,
) : Comparable<CycleDate> {

    override fun compareTo(other: CycleDate): Int {
        if (year != other.year) return year.compareTo(other.year)
        if (month != other.month) return month.compareTo(other.month)
        return day.compareTo(other.day)
    }

    fun toEpochDay(): Long {
        var y = year.toLong()
        val m = month.toLong()
        val d = day.toLong()
        y -= if (m <= 2L) 1L else 0L
        val era = (if (y >= 0L) y else y - 399L) / 400L
        val yoe = y - era * 400L
        val doy = (153L * (m + (if (m > 2L) -3L else 9L)) + 2L) / 5L + d - 1L
        val doe = yoe * 365L + yoe / 4L - yoe / 100L + doy
        return era * 146097L + doe - 719468L
    }

    fun plusDays(days: Long): CycleDate = fromEpochDay(toEpochDay() + days)

    fun minusDays(days: Long): CycleDate = fromEpochDay(toEpochDay() - days)

    fun daysUntil(other: CycleDate): Int = (other.toEpochDay() - toEpochDay()).toInt()

    /**
     * День недели по ISO: 1 = Понедельник ... 7 = Воскресенье.
     */
    fun dayOfWeekIso(): Int {
        val epochDay = toEpochDay()
        // 1970-01-01 был четвергом (4)
        val mod = ((epochDay + 3L) % 7L + 7L) % 7L
        return mod.toInt() + 1
    }

    fun formatShortRu(): String {
        val monthShort = MONTHS_SHORT_RU.getOrElse(month - 1) { "" }
        return "$day $monthShort $year г."
    }

    fun formatDayMonthRu(): String {
        val monthGenitive = MONTHS_GENITIVE_RU.getOrElse(month - 1) { "" }
        return "$day $monthGenitive"
    }

    fun formatMonthYearRu(): String {
        val monthName = MONTHS_NOMINATIVE_RU.getOrElse(month - 1) { "" }
        return "$monthName $year"
    }

    fun toIsoKey(): String {
        val mStr = month.toString().padStart(2, '0')
        val dStr = day.toString().padStart(2, '0')
        return "$year-$mStr-$dStr"
    }

    companion object {
        private val MONTHS_SHORT_RU = listOf(
            "янв.", "февр.", "мар.", "апр.", "мая", "июн.",
            "июл.", "авг.", "сент.", "окт.", "нояб.", "дек."
        )

        private val MONTHS_GENITIVE_RU = listOf(
            "января", "февраля", "марта", "апреля", "мая", "июня",
            "июля", "августа", "сентября", "октября", "ноября", "декабря"
        )

        private val MONTHS_NOMINATIVE_RU = listOf(
            "Январь", "Февраль", "Март", "Апрель", "Май", "Июнь",
            "Июль", "Август", "Сентябрь", "Октябрь", "Ноябрь", "Декабрь"
        )

        fun fromEpochDay(epochDay: Long): CycleDate {
            val z = epochDay + 719468L
            val era = (if (z >= 0L) z else z - 146096L) / 146097L
            val doe = z - era * 146097L
            val yoe = (doe - doe / 1460L + doe / 36524L - doe / 146096L) / 365L
            var y = yoe + era * 400L
            val doy = doe - (365L * yoe + yoe / 4L - yoe / 100L)
            val mp = (5L * doy + 2L) / 153L
            val d = doy - (153L * mp + 2L) / 5L + 1L
            val m = mp + (if (mp < 10L) 3L else -9L)
            y += if (m <= 2L) 1L else 0L
            return CycleDate(y.toInt(), m.toInt(), d.toInt())
        }

        fun today(): CycleDate {
            val cal = java.util.Calendar.getInstance()
            return CycleDate(
                year = cal.get(java.util.Calendar.YEAR),
                month = cal.get(java.util.Calendar.MONTH) + 1,
                day = cal.get(java.util.Calendar.DAY_OF_MONTH),
            )
        }

        fun daysInMonth(year: Int, month: Int): Int {
            return when (month) {
                1, 3, 5, 7, 8, 10, 12 -> 31
                4, 6, 9, 11 -> 30
                2 -> if (isLeapYear(year)) 29 else 28
                else -> 30
            }
        }

        fun isLeapYear(year: Int): Boolean {
            return (year % 4 == 0 && year % 100 != 0) || (year % 400 == 0)
        }

        fun parseIsoKey(key: String): CycleDate? {
            val parts = key.split("-")
            if (parts.size != 3) return null
            val y = parts[0].toIntOrNull() ?: return null
            val m = parts[1].toIntOrNull() ?: return null
            val d = parts[2].toIntOrNull() ?: return null
            if (m !in 1..12 || d !in 1..daysInMonth(y, m)) return null
            return CycleDate(y, m, d)
        }
    }
}

fun formatDaysCountRu(days: Int): String {
    val absDays = abs(days)
    val mod100 = absDays % 100
    val mod10 = absDays % 10
    val suffix = when {
        mod100 in 11..14 -> "дней"
        mod10 == 1 -> "день"
        mod10 in 2..4 -> "дня"
        else -> "дней"
    }
    return "$days $suffix"
}
