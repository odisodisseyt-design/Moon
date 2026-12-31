package com.example

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import com.example.domain.model.CycleDate
import com.example.domain.model.HolidaySeasonPolicy

/**
 * Автоматически переключает иконку приложения на главном экране:
 * с 20 декабря по 10 января включительно — новогодняя, в остальное время — постоянная.
 */
object HolidayIconManager {
    const val REGULAR_ALIAS_CLASS = "com.example.MainActivityRegularAlias"
    const val HOLIDAY_ALIAS_CLASS = "com.example.MainActivityHolidayAlias"

    fun syncLauncherIcon(
        context: Context,
        date: CycleDate = CycleDate.today(),
    ) {
        val pm = context.packageManager ?: return
        val pkg = context.packageName
        val regularComponent = ComponentName(pkg, REGULAR_ALIAS_CLASS)
        val holidayComponent = ComponentName(pkg, HOLIDAY_ALIAS_CLASS)

        val useHoliday = HolidaySeasonPolicy.isNewYearHoliday(date)
        val targetComponent = if (useHoliday) holidayComponent else regularComponent
        val targetDefaultEnabled = !useHoliday
        val otherComponent = if (useHoliday) regularComponent else holidayComponent
        val otherDefaultEnabled = useHoliday

        val targetEnabled = isEffectivelyEnabled(pm, targetComponent, targetDefaultEnabled)
        val otherEnabled = isEffectivelyEnabled(pm, otherComponent, otherDefaultEnabled)

        if (targetEnabled && !otherEnabled) return

        try {
            // Сначала включаем нужный alias, и только потом выключаем старый,
            // чтобы на лаунчере ни на мгновение не исчезал ярлык приложения.
            if (!targetEnabled) {
                pm.setComponentEnabledSetting(
                    targetComponent,
                    PackageManager.COMPONENT_ENABLED_STATE_ENABLED,
                    PackageManager.DONT_KILL_APP,
                )
            }
            if (otherEnabled) {
                pm.setComponentEnabledSetting(
                    otherComponent,
                    PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
                    PackageManager.DONT_KILL_APP,
                )
            }
        } catch (_: Exception) {
            // На тестовых или ограниченных прошивках безопасный откат без падения
        }
    }

    internal fun isEffectivelyEnabled(
        pm: PackageManager,
        component: ComponentName,
        defaultEnabledInManifest: Boolean,
    ): Boolean {
        return when (pm.getComponentEnabledSetting(component)) {
            PackageManager.COMPONENT_ENABLED_STATE_ENABLED -> true
            PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
            PackageManager.COMPONENT_ENABLED_STATE_DISABLED_USER,
            PackageManager.COMPONENT_ENABLED_STATE_DISABLED_UNTIL_USED -> false
            else -> defaultEnabledInManifest
        }
    }
}
