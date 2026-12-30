package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.LocalDrink
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Thermostat
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.TextButton
import com.example.domain.calculator.DayLogSnapshot
import com.example.domain.model.CycleDate
import com.example.domain.model.FlowIntensity
import com.example.domain.model.MoodOption
import com.example.domain.model.PainLevelHelper
import com.example.domain.model.SymptomOption
import com.example.ui.theme.LocalLunaColors
import java.util.Locale
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun DayLogBottomSheet(
    targetDate: CycleDate,
    initialLog: DayLogSnapshot?,
    initialIsPeriodDay: Boolean,
    onDismiss: () -> Unit,
    onSave: (
        moods: List<MoodOption>,
        symptoms: List<SymptomOption>,
        note: String,
        isPeriodDay: Boolean,
        flowIntensity: FlowIntensity,
        waterGlasses: Int,
        sleepHours: Int,
        basalTempCelsius: Float?,
        painLevel: Int,
    ) -> Unit,
) {
    val lunaColors = LocalLunaColors.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var isPeriod by remember(targetDate) { mutableStateOf(initialIsPeriodDay) }
    var flowIntensity by remember(targetDate) {
        mutableStateOf(
            initialLog?.flowIntensity?.takeIf { it != FlowIntensity.NONE }
                ?: if (initialIsPeriodDay) FlowIntensity.MEDIUM else FlowIntensity.NONE
        )
    }
    var selectedMoods by remember(targetDate) { mutableStateOf(initialLog?.moods?.toSet() ?: emptySet()) }
    var selectedSymptoms by remember(targetDate) { mutableStateOf(initialLog?.symptoms?.toSet() ?: emptySet()) }
    var painLevel by remember(targetDate) { mutableIntStateOf(initialLog?.painLevel?.coerceIn(0, 10) ?: 0) }
    var waterGlasses by remember(targetDate) { mutableIntStateOf(initialLog?.waterGlasses ?: 0) }
    var sleepHours by remember(targetDate) { mutableIntStateOf(initialLog?.sleepHours ?: 0) }
    var basalTemp by remember(targetDate) { mutableStateOf(initialLog?.basalTempCelsius) }
    var note by remember(targetDate) { mutableStateOf(initialLog?.note ?: "") }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text(
                text = "Самочувствие · ${targetDate.formatDayMonthRu()}",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "День менструации",
                        style = MaterialTheme.typography.titleMedium,
                    )
                    Text(
                        text = "Ярко выделится в календаре",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Switch(
                    checked = isPeriod,
                    onCheckedChange = {
                        isPeriod = it
                        if (it && flowIntensity == FlowIntensity.NONE) {
                            flowIntensity = FlowIntensity.MEDIUM
                        }
                    },
                    modifier = Modifier.testTag("sheet_period_switch"),
                )
            }

            if (isPeriod) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(text = "Интенсивность выделений", style = MaterialTheme.typography.titleMedium)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        listOf(FlowIntensity.LIGHT, FlowIntensity.MEDIUM, FlowIntensity.HEAVY).forEach { level ->
                            val selected = flowIntensity == level
                            FilterChip(
                                selected = selected,
                                onClick = { flowIntensity = level },
                                label = { Text(level.titleRu) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = lunaColors.periodCardBg,
                                    selectedLabelColor = lunaColors.brightPeriodPink,
                                ),
                                modifier = Modifier.testTag("flow_chip_${level.code}"),
                            )
                        }
                    }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(text = "Эмоции и настроение", style = MaterialTheme.typography.titleMedium)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    MoodOption.entries.forEach { mood ->
                        val selected = mood in selectedMoods
                        FilterChip(
                            selected = selected,
                            onClick = {
                                selectedMoods = if (selected) selectedMoods - mood else selectedMoods + mood
                            },
                            label = { Text(mood.titleRu) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = lunaColors.activePillBg,
                                selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
                            ),
                            modifier = Modifier.testTag("mood_chip_${mood.code}"),
                        )
                    }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(text = "Физические ощущения", style = MaterialTheme.typography.titleMedium)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    SymptomOption.entries.forEach { symptom ->
                        val selected = symptom in selectedSymptoms
                        FilterChip(
                            selected = selected,
                            onClick = {
                                selectedSymptoms = if (selected) selectedSymptoms - symptom else selectedSymptoms + symptom
                            },
                            label = { Text(symptom.titleRu) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = lunaColors.ovulationContainer,
                                selectedLabelColor = lunaColors.onOvulationContainer,
                            ),
                            modifier = Modifier.testTag("symptom_chip_${symptom.code}"),
                        )
                    }
                }
            }

            // Шкала болевых ощущений от 1 до 10 (передаётся партнёру)
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = if (painLevel >= 7) lunaColors.periodCardBg else MaterialTheme.colorScheme.surfaceVariant,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("sheet_pain_scale_card"),
            ) {
                val activeColor = when {
                    painLevel == 0 -> MaterialTheme.colorScheme.primary
                    painLevel <= 3 -> lunaColors.ovulationAccent
                    painLevel <= 6 -> MaterialTheme.colorScheme.primary
                    else -> lunaColors.brightPeriodPink
                }
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Болевые ощущения (1–10)",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Text(
                                text = if (painLevel == 0) {
                                    "Не указано · партнёр не увидит шкалу"
                                } else {
                                    "$painLevel / 10 · ${PainLevelHelper.labelRu(painLevel)}"
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = if (painLevel > 0) FontWeight.SemiBold else FontWeight.Normal,
                                color = if (painLevel > 0) activeColor else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.testTag("sheet_pain_value_text"),
                            )
                        }
                        if (painLevel > 0) {
                            TextButton(
                                onClick = { painLevel = 0 },
                                modifier = Modifier
                                    .height(48.dp)
                                    .testTag("sheet_pain_clear_button"),
                            ) {
                                Text("Сбросить")
                            }
                        }
                    }

                    Slider(
                        value = painLevel.toFloat(),
                        onValueChange = { painLevel = it.roundToInt().coerceIn(0, 10) },
                        valueRange = 0f..10f,
                        steps = 9,
                        colors = SliderDefaults.colors(
                            thumbColor = activeColor,
                            activeTrackColor = activeColor,
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("sheet_pain_slider"),
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = "0 — нет",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            text = "5 — умеренно",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            text = "10 — максимум",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            // Показатели заботы о себе: вода, сон и базальная температура
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surfaceVariant,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = "Показатели дня",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.weight(1f),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.LocalDrink,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp),
                            )
                            Text("Вода (стаканы)", style = MaterialTheme.typography.bodyMedium)
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(
                                onClick = { if (waterGlasses > 0) waterGlasses-- },
                                modifier = Modifier.testTag("sheet_water_minus"),
                            ) {
                                Icon(Icons.Rounded.Remove, contentDescription = "Уменьшить воду")
                            }
                            Text(
                                text = "$waterGlasses / 8",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                            )
                            IconButton(
                                onClick = { if (waterGlasses < 12) waterGlasses++ },
                                modifier = Modifier.testTag("sheet_water_plus"),
                            ) {
                                Icon(Icons.Rounded.Add, contentDescription = "Добавить стакан воды")
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.weight(1f),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Bedtime,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp),
                            )
                            Text("Сон (часы)", style = MaterialTheme.typography.bodyMedium)
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(
                                onClick = { if (sleepHours > 0) sleepHours-- },
                                modifier = Modifier.testTag("sheet_sleep_minus"),
                            ) {
                                Icon(Icons.Rounded.Remove, contentDescription = "Уменьшить часы сна")
                            }
                            Text(
                                text = if (sleepHours == 0) "—" else "$sleepHours ч",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                            )
                            IconButton(
                                onClick = { if (sleepHours < 16) sleepHours++ },
                                modifier = Modifier.testTag("sheet_sleep_plus"),
                            ) {
                                Icon(Icons.Rounded.Add, contentDescription = "Увеличить часы сна")
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.weight(1f),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Thermostat,
                                contentDescription = null,
                                tint = lunaColors.brightPeriodPink,
                                modifier = Modifier.size(20.dp),
                            )
                            Text("Базальная t°", style = MaterialTheme.typography.bodyMedium)
                        }
                        val tempVal = basalTemp
                        if (tempVal == null) {
                            FilterChip(
                                selected = false,
                                onClick = { basalTemp = 36.6f },
                                label = { Text("Добавить 36.6°") },
                                modifier = Modifier.testTag("sheet_temp_enable"),
                            )
                        } else {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                IconButton(
                                    onClick = {
                                        val next = (((tempVal - 0.1f) * 10f).roundToInt() / 10f)
                                        basalTemp = if (next < 35.5f) null else next
                                    },
                                    modifier = Modifier.testTag("sheet_temp_minus"),
                                ) {
                                    Icon(Icons.Rounded.Remove, contentDescription = "Понизить температуру")
                                }
                                Text(
                                    text = String.format(Locale("ru"), "%.1f°", tempVal),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                )
                                IconButton(
                                    onClick = {
                                        val next = (((tempVal + 0.1f) * 10f).roundToInt() / 10f)
                                        if (next <= 38.8f) basalTemp = next
                                    },
                                    modifier = Modifier.testTag("sheet_temp_plus"),
                                ) {
                                    Icon(Icons.Rounded.Add, contentDescription = "Повысить температуру")
                                }
                            }
                        }
                    }
                }
            }

            OutlinedTextField(
                value = note,
                onValueChange = { note = it.take(240) },
                label = { Text("Заметка для себя или партнёра") },
                placeholder = { Text("Например: хочется тепла и спокойного вечера") },
                minLines = 2,
                maxLines = 3,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("sheet_note_input"),
            )

            Spacer(modifier = Modifier.height(4.dp))

            Button(
                onClick = {
                    onSave(
                        selectedMoods.toList(),
                        selectedSymptoms.toList(),
                        note,
                        isPeriod,
                        if (isPeriod) flowIntensity else FlowIntensity.NONE,
                        waterGlasses,
                        sleepHours,
                        basalTemp,
                        painLevel,
                    )
                },
                shape = RoundedCornerShape(24.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = lunaColors.brightPeriodPink,
                    contentColor = lunaColors.onBrightPeriodPink,
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("sheet_save_button"),
            ) {
                Text("Сохранить", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            }
        }
    }
}
