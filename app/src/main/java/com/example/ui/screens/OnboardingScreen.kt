package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.domain.calculator.CycleCalculator
import com.example.domain.model.CycleDate
import com.example.domain.model.CycleSettings
import com.example.domain.model.UserRole
import com.example.domain.model.formatDaysCountRu
import com.example.ui.theme.LocalLunaColors

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun OnboardingScreen(
    onComplete: (role: UserRole, cycleLength: Int, periodLength: Int, lastStartEpoch: Long, ownerName: String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val lunaColors = LocalLunaColors.current
    val today = remember { CycleDate.today() }

    var selectedRole by remember { mutableStateOf(UserRole.OWNER) }
    var ownerName by remember { mutableStateOf("Любимая") }
    var cycleLength by remember { mutableIntStateOf(CycleSettings.DEFAULT_CYCLE_LENGTH) }
    var periodLength by remember { mutableIntStateOf(CycleSettings.DEFAULT_PERIOD_LENGTH) }
    var lastStartEpochDay by remember { mutableLongStateOf(today.minusDays(22).toEpochDay()) }

    val previewSummary = remember(cycleLength, periodLength, lastStartEpochDay) {
        CycleCalculator.calculateSummary(
            settings = CycleSettings(cycleLength, periodLength, lastStartEpochDay),
            today = today,
        )
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        lunaColors.topGradientStart,
                        lunaColors.topGradientMid,
                        MaterialTheme.colorScheme.background,
                    )
                )
            ),
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 600.dp)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = "Добро пожаловать в Луну",
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onBackground,
            )
            Text(
                text = "Настройте параметры перед началом, чтобы приложение само рассчитало ваш цикл, овуляцию и прогнозы.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            // Выбор роли устройства
            Card(
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text(
                        text = "Кто будет пользоваться этим устройством?",
                        style = MaterialTheme.typography.titleMedium,
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        UserRole.entries.forEach { role ->
                            val selected = selectedRole == role
                            FilterChip(
                                selected = selected,
                                onClick = { selectedRole = role },
                                label = { Text(role.titleRu) },
                                leadingIcon = {
                                    Icon(
                                        imageVector = if (role == UserRole.OWNER) Icons.Rounded.AutoAwesome else Icons.Rounded.Favorite,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp),
                                    )
                                },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = lunaColors.activePillBg,
                                    selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("onboarding_role_${role.name.lowercase()}"),
                            )
                        }
                    }

                    if (selectedRole == UserRole.OWNER) {
                        OutlinedTextField(
                            value = ownerName,
                            onValueChange = { ownerName = it.take(30) },
                            label = { Text("Ваше имя для партнёра") },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("onboarding_name_input"),
                        )
                    }
                }
            }

            if (selectedRole == UserRole.OWNER) {
                Card(
                    shape = RoundedCornerShape(24.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        StepperRow(
                            title = "Длительность цикла",
                            subtitle = "Обычно от 21 до 35 дней",
                            valueText = formatDaysCountRu(cycleLength),
                            onDecrement = {
                                if (cycleLength > CycleSettings.MIN_CYCLE_LENGTH) cycleLength--
                            },
                            onIncrement = {
                                if (cycleLength < CycleSettings.MAX_CYCLE_LENGTH) cycleLength++
                            },
                            minusTag = "onboarding_cycle_minus",
                            plusTag = "onboarding_cycle_plus",
                        )

                        StepperRow(
                            title = "Длительность менструации",
                            subtitle = "Сколько дней обычно идут месячные",
                            valueText = formatDaysCountRu(periodLength),
                            onDecrement = {
                                if (periodLength > CycleSettings.MIN_PERIOD_LENGTH) periodLength--
                            },
                            onIncrement = {
                                val maxAllowed = minOf(CycleSettings.MAX_PERIOD_LENGTH, cycleLength - 7)
                                if (periodLength < maxAllowed) periodLength++
                            },
                            minusTag = "onboarding_period_minus",
                            plusTag = "onboarding_period_plus",
                        )

                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                text = "Дата начала последних месячных",
                                style = MaterialTheme.typography.titleMedium,
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                IconButton(
                                    onClick = { lastStartEpochDay -= 1L },
                                    modifier = Modifier.testTag("onboarding_date_minus"),
                                ) {
                                    Icon(Icons.Rounded.Remove, contentDescription = "На день раньше")
                                }
                                Text(
                                    text = CycleDate.fromEpochDay(lastStartEpochDay).formatShortRu(),
                                    style = MaterialTheme.typography.titleMedium,
                                    color = lunaColors.brightPeriodPink,
                                    fontWeight = FontWeight.Bold,
                                    textAlign = TextAlign.Center,
                                )
                                IconButton(
                                    onClick = {
                                        if (lastStartEpochDay < today.toEpochDay()) {
                                            lastStartEpochDay += 1L
                                        }
                                    },
                                    modifier = Modifier.testTag("onboarding_date_plus"),
                                ) {
                                    Icon(Icons.Rounded.Add, contentDescription = "На день позже")
                                }
                            }
                            FlowRow(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                listOf(
                                    "Сегодня" to 0L,
                                    "7 дн. назад" to 7L,
                                    "14 дн. назад" to 14L,
                                    "22 дн. назад" to 22L,
                                ).forEach { (label, daysAgo) ->
                                    val targetEpoch = today.minusDays(daysAgo).toEpochDay()
                                    FilterChip(
                                        selected = lastStartEpochDay == targetEpoch,
                                        onClick = { lastStartEpochDay = targetEpoch },
                                        label = { Text(label) },
                                    )
                                }
                            }
                        }
                    }
                }

                // Автоматический предпросмотр расчёта овуляции и следующих месячных
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = lunaColors.periodCardBg,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = "Автоматический расчёт",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary,
                        )
                        Text(
                            text = "Овуляция: ${previewSummary.ovulationDayInCycle}-й день цикла (${previewSummary.nextOvulationDate.formatDayMonthRu()})",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            text = "Следующая менструация: ${previewSummary.nextPeriodDate.formatShortRu()} (через ${formatDaysCountRu(previewSummary.daysUntilNextPeriod)})",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            } else {
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = lunaColors.cycleCardBg,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = "После запуска откройте вкладку «Партнёр», чтобы ввести адрес сервера на ПК и 6-значный код пары.",
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(16.dp),
                    )
                }
            }

            Button(
                onClick = {
                    onComplete(
                        selectedRole,
                        cycleLength,
                        periodLength,
                        lastStartEpochDay,
                        ownerName,
                    )
                },
                shape = RoundedCornerShape(28.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = lunaColors.brightPeriodPink,
                    contentColor = lunaColors.onBrightPeriodPink,
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp)
                    .testTag("onboarding_start_button"),
            ) {
                Text(
                    text = "Начать",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                )
            }
            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}

@Composable
fun StepperRow(
    title: String,
    subtitle: String,
    valueText: String,
    onDecrement: () -> Unit,
    onIncrement: () -> Unit,
    minusTag: String,
    plusTag: String,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(text = title, style = MaterialTheme.typography.titleMedium)
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onDecrement, modifier = Modifier.testTag(minusTag)) {
                Icon(Icons.Rounded.Remove, contentDescription = "Уменьшить $title")
            }
            Text(
                text = valueText,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.widthIn(min = 68.dp),
                textAlign = TextAlign.Center,
            )
            IconButton(onClick = onIncrement, modifier = Modifier.testTag(plusTag)) {
                Icon(Icons.Rounded.Add, contentDescription = "Увеличить $title")
            }
        }
    }
}
