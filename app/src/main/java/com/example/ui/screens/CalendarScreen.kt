package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.WaterDrop
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.domain.model.CalendarDayInfo
import com.example.domain.model.CycleDate
import com.example.domain.model.FlowIntensity
import com.example.ui.LunaUiState
import com.example.ui.theme.LocalLunaColors
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CalendarScreen(
    uiState: LunaUiState,
    onSelectDate: (CycleDate) -> Unit,
    onChangeMonth: (Int) -> Unit,
    onJumpToday: () -> Unit,
    onTogglePeriodOnSelected: () -> Unit,
    onMarkPeriodStartOnSelected: () -> Unit = {},
    onEditSelectedDayLog: (CycleDate) -> Unit,
    modifier: Modifier = Modifier,
) {
    val lunaColors = LocalLunaColors.current
    val monthDate = CycleDate(uiState.transient.calendarYear, uiState.transient.calendarMonth, 1)
    val selectedDate = uiState.transient.selectedCalendarDate
    val selectedDayInfo = uiState.calendarDays.firstOrNull { it.date == selectedDate }
    val selectedLog = uiState.selectedDayLog

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 620.dp)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // Заголовок месяца и навигация
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                IconButton(
                    onClick = { onChangeMonth(-1) },
                    modifier = Modifier.testTag("calendar_prev_month"),
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowLeft,
                        contentDescription = stringResource(R.string.cd_previous_month),
                    )
                }

                Text(
                    text = monthDate.formatMonthYearRu(),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                )

                Row(verticalAlignment = Alignment.CenterVertically) {
                    TextButton(
                        onClick = onJumpToday,
                        modifier = Modifier.testTag("calendar_jump_today"),
                    ) {
                        Text("Сегодня")
                    }
                    IconButton(
                        onClick = { onChangeMonth(1) },
                        modifier = Modifier.testTag("calendar_next_month"),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                            contentDescription = stringResource(R.string.cd_next_month),
                        )
                    }
                }
            }

            // Легенда календаря (яркий цвет для дней месячных)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                LegendItem(color = lunaColors.brightPeriodPink, label = "Месячные")
                LegendItem(
                    color = lunaColors.brightPeriodPink.copy(alpha = 0.25f),
                    borderColor = lunaColors.brightPeriodPink,
                    label = "Прогноз",
                )
                LegendItem(color = lunaColors.ovulationAccent, label = "Овуляция")
                LegendItem(color = MaterialTheme.colorScheme.primary.copy(alpha = 0.35f), label = "Заметка")
            }

            // Сетка календаря
            Card(
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Row(modifier = Modifier.fillMaxWidth()) {
                        listOf("Пн", "Вт", "Ср", "Чт", "Пт", "Сб", "Вс").forEach { dayName ->
                            Text(
                                text = dayName,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }

                    val weeks = uiState.calendarDays.chunked(7)
                    weeks.forEach { week ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            week.forEach { dayInfo ->
                                CalendarDayCell(
                                    dayInfo = dayInfo,
                                    isSelected = dayInfo.date == selectedDate,
                                    onClick = { onSelectDate(dayInfo.date) },
                                    modifier = Modifier.weight(1f),
                                )
                            }
                        }
                    }
                }
            }

            // Карточка выбранного дня
            Card(
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("calendar_selected_day_card"),
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column {
                            Text(
                                text = selectedDate.formatDayMonthRu(),
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                            )
                            val dayCycleSuffix = selectedDayInfo?.let {
                                "${it.dayInCycle}-й день · ${it.phase.titleRu}"
                            }.orEmpty()
                            val statusText = when {
                                selectedDayInfo?.isConfirmedPeriod == true -> "Отмечен день менструации"
                                selectedDayInfo?.isPredictedPeriod == true -> "Ожидаемый день менструации по графику"
                                selectedDayInfo?.isOvulation == true -> "Расчётный день овуляции"
                                selectedDayInfo?.isFertileWindow == true -> "Фертильное окно"
                                else -> "Спокойный день цикла"
                            }
                            Text(
                                text = if (dayCycleSuffix.isNotBlank()) "$statusText · $dayCycleSuffix" else statusText,
                                style = MaterialTheme.typography.bodyMedium,
                                color = if (selectedDayInfo?.isConfirmedPeriod == true) {
                                    lunaColors.brightPeriodPink
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                            )
                        }
                    }

                    val hasMetrics = selectedLog != null && (
                        selectedLog.flowIntensity != FlowIntensity.NONE ||
                            selectedLog.waterGlasses > 0 ||
                            selectedLog.sleepHours > 0 ||
                            selectedLog.basalTempCelsius != null ||
                            selectedLog.painLevel > 0
                        )

                    if (selectedLog != null && (
                            selectedLog.moods.isNotEmpty() ||
                                selectedLog.symptoms.isNotEmpty() ||
                                selectedLog.note.isNotBlank() ||
                                hasMetrics
                            )
                    ) {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            if (selectedLog.flowIntensity != FlowIntensity.NONE && selectedDayInfo?.isConfirmedPeriod == true) {
                                AssistChip(
                                    onClick = { onEditSelectedDayLog(selectedDate) },
                                    label = { Text("Выделения: ${selectedLog.flowIntensity.titleRu}") },
                                )
                            }
                            if (selectedLog.painLevel > 0) {
                                AssistChip(
                                    onClick = { onEditSelectedDayLog(selectedDate) },
                                    label = { Text("Боль: ${selectedLog.painLevel}/10") },
                                )
                            }
                            if (selectedLog.waterGlasses > 0) {
                                AssistChip(
                                    onClick = { onEditSelectedDayLog(selectedDate) },
                                    label = { Text("Вода: ${selectedLog.waterGlasses} ст.") },
                                )
                            }
                            if (selectedLog.sleepHours > 0) {
                                AssistChip(
                                    onClick = { onEditSelectedDayLog(selectedDate) },
                                    label = { Text("Сон: ${selectedLog.sleepHours} ч") },
                                )
                            }
                            selectedLog.basalTempCelsius?.let { t ->
                                AssistChip(
                                    onClick = { onEditSelectedDayLog(selectedDate) },
                                    label = { Text(String.format(Locale("ru"), "БТ: %.1f°", t)) },
                                )
                            }
                            selectedLog.moods.forEach { mood ->
                                AssistChip(onClick = { onEditSelectedDayLog(selectedDate) }, label = { Text(mood.titleRu) })
                            }
                            selectedLog.symptoms.forEach { sym ->
                                AssistChip(onClick = { onEditSelectedDayLog(selectedDate) }, label = { Text(sym.titleRu) })
                            }
                        }
                        if (selectedLog.note.isNotBlank()) {
                            Text(
                                text = "Заметка: ${selectedLog.note}",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Button(
                            onClick = onTogglePeriodOnSelected,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = lunaColors.brightPeriodPink,
                                contentColor = lunaColors.onBrightPeriodPink,
                            ),
                            shape = RoundedCornerShape(18.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("calendar_toggle_period_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.WaterDrop,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(modifier = Modifier.size(6.dp))
                            Text(
                                text = if (selectedDayInfo?.isConfirmedPeriod == true) "Снять день" else "Отметить день",
                                maxLines = 1,
                            )
                        }

                        OutlinedButton(
                            onClick = { onEditSelectedDayLog(selectedDate) },
                            shape = RoundedCornerShape(18.dp),
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("calendar_edit_mood_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Edit,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(modifier = Modifier.size(6.dp))
                            Text("Запись")
                        }
                    }

                    if (selectedDayInfo?.isConfirmedPeriod != true) {
                        TextButton(
                            onClick = onMarkPeriodStartOnSelected,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("calendar_mark_period_start_button"),
                        ) {
                            Text(
                                text = "Начались месячные с ${selectedDate.formatDayMonthRu()} (${uiState.preferences.cycleSettings.periodLength} дн.)",
                                color = lunaColors.brightPeriodPink,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}

@Composable
private fun CalendarDayCell(
    dayInfo: CalendarDayInfo,
    isSelected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val lunaColors = LocalLunaColors.current

    val cellBg = when {
        dayInfo.isConfirmedPeriod -> lunaColors.brightPeriodPink
        dayInfo.isPredictedPeriod -> lunaColors.brightPeriodPink.copy(alpha = 0.20f)
        dayInfo.isOvulation -> lunaColors.ovulationAccent.copy(alpha = 0.35f)
        dayInfo.isFertileWindow -> lunaColors.ovulationAccent.copy(alpha = 0.14f)
        else -> Color.Transparent
    }

    val textColor = when {
        dayInfo.isConfirmedPeriod -> lunaColors.onBrightPeriodPink
        !dayInfo.isCurrentMonth -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
        dayInfo.isPredictedPeriod -> lunaColors.brightPeriodPink
        else -> MaterialTheme.colorScheme.onSurface
    }

    val borderModifier = when {
        isSelected -> Modifier.border(2.dp, MaterialTheme.colorScheme.onBackground, CircleShape)
        dayInfo.isPredictedPeriod -> Modifier.border(1.5.dp, lunaColors.brightPeriodPink, CircleShape)
        dayInfo.isToday -> Modifier.border(1.5.dp, MaterialTheme.colorScheme.primary, CircleShape)
        else -> Modifier
    }

    Box(
        modifier = modifier
            .aspectRatio(1f)
            .clip(CircleShape)
            .background(cellBg)
            .then(borderModifier)
            .clickable(onClick = onClick)
            .testTag("calendar_day_${dayInfo.date.toIsoKey()}"),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = dayInfo.date.day.toString(),
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = if (dayInfo.isConfirmedPeriod || dayInfo.isToday || isSelected) {
                    FontWeight.Bold
                } else {
                    FontWeight.Medium
                },
                color = textColor,
            )
            if (dayInfo.hasMoodOrSymptomLog) {
                Box(
                    modifier = Modifier
                        .size(5.dp)
                        .clip(CircleShape)
                        .background(
                            if (dayInfo.isConfirmedPeriod) Color.White else MaterialTheme.colorScheme.primary
                        )
                )
            }
        }
    }
}

@Composable
private fun LegendItem(
    color: Color,
    label: String,
    borderColor: Color? = null,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box(
            modifier = Modifier
                .size(12.dp)
                .clip(CircleShape)
                .background(color)
                .then(
                    if (borderColor != null) Modifier.border(1.5.dp, borderColor, CircleShape) else Modifier
                )
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
