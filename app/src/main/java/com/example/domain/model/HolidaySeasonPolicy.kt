package com.example.domain.model

/**
 * Сезонное правило для новогоднего оформления:
 * автоматически активно с 20 декабря по 10 января включительно.
 */
object HolidaySeasonPolicy {
    const val START_DECEMBER_DAY = 20
    const val END_JANUARY_DAY = 10

    fun isNewYearHoliday(date: CycleDate = CycleDate.today()): Boolean {
        return (date.month == 12 && date.day >= START_DECEMBER_DAY) ||
            (date.month == 1 && date.day <= END_JANUARY_DAY)
    }
}
