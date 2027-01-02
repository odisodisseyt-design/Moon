package com.example.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.LocalDrink
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Spa
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.domain.model.PainLevelHelper
import com.example.domain.model.PredictionConfidence
import com.example.domain.model.formatDaysCountRu
import com.example.ui.LunaUiState
import com.example.ui.ServerConnectionStatus
import com.example.ui.components.FallingSnowOverlay
import com.example.ui.components.PetAccessory
import com.example.ui.components.TodayPetCompanionWidget
import com.example.ui.components.TopHolidayGarland
import com.example.ui.theme.LocalLunaColors
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TodayScreen(
    uiState: LunaUiState,
    onOpenSettings: () -> Unit,
    onOpenNotifications: () -> Unit,
    onPeriodButtonClick: () -> Unit,
    onConfirmPeriodAlert: (Boolean) -> Unit,
    onDismissPeriodAlert: () -> Unit,
    onOpenMoodLogger: () -> Unit,
    onOpenPartnerTab: () -> Unit,
    onOpenPetCare: () -> Unit = {},
    onAdjustWater: (Int) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val lunaColors = LocalLunaColors.current
    val summary = uiState.summary
    val todayLog = uiState.todayLog
    val predictionsSuppressed = summary.trackingMode.predictionsSuppressed

    if (uiState.transient.isPeriodStartPromptVisible) {
        AlertDialog(
            onDismissRequest = onDismissPeriodAlert,
            title = { Text("Начало менструации") },
            text = {
                Text(
                    "Отметить сегодняшнее начало цикла и отправить партнёру уведомление?"
                )
            },
            confirmButton = {
                Button(
                    onClick = { onConfirmPeriodAlert(true) },
                    colors = ButtonDefaults.buttonColors(containerColor = lunaColors.brightPeriodPink),
                    modifier = Modifier.testTag("confirm_period_notify_partner"),
                ) {
                    Text("Отметить и уведомить")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { onConfirmPeriodAlert(false) },
                    modifier = Modifier.testTag("confirm_period_only_local"),
                ) {
                    Text("Только отметить")
                }
            },
        )
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colorStops = arrayOf(
                        0.0f to lunaColors.topGradientStart,
                        0.32f to lunaColors.topGradientMid,
                        0.58f to lunaColors.topGradientEnd,
                        1.0f to MaterialTheme.colorScheme.background,
                    )
                )
            )
            .drawBehind {
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            lunaColors.heroGlowRose.copy(alpha = if (lunaColors.isDark) 0.42f else 0.55f),
                            Color.Transparent,
                        ),
                        center = Offset(size.width * 0.52f, size.height * 0.34f),
                        radius = size.width * 0.62f,
                    ),
                    radius = size.width * 0.62f,
                    center = Offset(size.width * 0.52f, size.height * 0.34f),
                )
            },
        contentAlignment = Alignment.TopCenter,
    ) {
        if (uiState.isHolidaySeason) {
            TopHolidayGarland(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth(),
            )
        }
        Column(
            modifier = Modifier
                .widthIn(max = 600.dp)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(bottom = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            // Верхняя панель: [⚙]   Вероятность зачатия   [🔔]
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                IconButton(
                    onClick = onOpenSettings,
                    modifier = Modifier.testTag("today_settings_button"),
                ) {
                    BadgedBox(
                        badge = {
                            if (uiState.hasAvailableUpdate) {
                                Badge(containerColor = lunaColors.brightPeriodPink)
                            }
                        }
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Settings,
                            contentDescription = stringResource(R.string.cd_settings),
                            tint = MaterialTheme.colorScheme.onBackground,
                        )
                    }
                }

                Text(
                    text = summary.conceptionChance.headerRu,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onBackground,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = 8.dp),
                )

                IconButton(
                    onClick = onOpenNotifications,
                    modifier = Modifier.testTag("today_notifications_button"),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Notifications,
                        contentDescription = stringResource(R.string.cd_notifications),
                        tint = MaterialTheme.colorScheme.onBackground,
                    )
                }
            }

            Spacer(modifier = Modifier.height(22.dp))

            // Центральный обратный отсчёт или спокойный заголовок особого режима
            if (predictionsSuppressed) {
                Text(
                    text = "Режим наблюдения",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = summary.trackingMode.titleRu,
                    style = MaterialTheme.typography.headlineLarge,
                    color = MaterialTheme.colorScheme.onBackground,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = 24.dp),
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = summary.trackingMode.descriptionRu,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = 28.dp),
                )
            } else if (summary.isPeriodActiveToday) {
                Text(
                    text = "Менструация",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onBackground,
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "${summary.currentPeriodDayNumber}-й день",
                    style = MaterialTheme.typography.displayLarge.copy(fontSize = 38.sp),
                    color = lunaColors.brightPeriodPink,
                    fontWeight = FontWeight.Bold,
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "Овуляция ~ ${summary.ovulationEarliestDayInCycle}–${summary.ovulationLatestDayInCycle} дн. цикла",
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else if (summary.lateDays > 0) {
                Text(
                    text = "Задержка",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onBackground,
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = formatDaysCountRu(summary.lateDays),
                    style = MaterialTheme.typography.displayLarge.copy(fontSize = 36.sp),
                    color = lunaColors.brightPeriodPink,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "Ожидались ${summary.nextPeriodDate.formatShortRu()} (±${summary.periodUncertaintyDays} дн.)",
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                Text(
                    text = "Менструации",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onBackground,
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = if (summary.daysUntilNextPeriod == 0) {
                        "ожидаются сегодня"
                    } else {
                        "через ${formatDaysCountRu(summary.daysUntilNextPeriod)}"
                    },
                    style = MaterialTheme.typography.displayLarge.copy(fontSize = 36.sp),
                    color = MaterialTheme.colorScheme.onBackground,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                )
                Spacer(modifier = Modifier.height(6.dp))
                val rangeLabel = if (summary.periodUncertaintyDays > 0) {
                    " · ±${summary.periodUncertaintyDays} дн. (${summary.nextPeriodEarliestDate.formatDayMonthRu()}–${summary.nextPeriodLatestDate.formatDayMonthRu()})"
                } else {
                    ""
                }
                Text(
                    text = "${summary.nextPeriodDate.formatShortRu()}$rangeLabel",
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = 20.dp),
                )
            }

            if (!predictionsSuppressed) {
                Spacer(modifier = Modifier.height(10.dp))
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = when (summary.confidence) {
                        PredictionConfidence.HIGH -> lunaColors.ovulationContainer
                        PredictionConfidence.MEDIUM -> lunaColors.fertileCardBg
                        PredictionConfidence.LOW -> lunaColors.periodCardBg
                        PredictionConfidence.NOT_APPLICABLE -> MaterialTheme.colorScheme.surfaceVariant
                    },
                    modifier = Modifier
                        .padding(horizontal = 20.dp)
                        .testTag("today_confidence_badge"),
                ) {
                    Text(
                        text = "Достоверность: ${summary.confidence.titleRu}",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    )
                }
                if (summary.hasTrendShift && summary.trendDescriptionRu.isNotBlank()) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = summary.trendDescriptionRu,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(horizontal = 24.dp),
                    )
                }
            }

            Spacer(modifier = Modifier.height(18.dp))

            if (predictionsSuppressed) {
                TodayPetCompanionWidget(
                    petName = uiState.preferences.petName,
                    accessory = PetAccessory.fromCode(uiState.preferences.petAccessory),
                    moods = todayLog?.moods.orEmpty(),
                    isPeriodActive = false,
                    onOpenPetCare = onOpenPetCare,
                )
                Spacer(modifier = Modifier.height(14.dp))
                Card(
                    shape = RoundedCornerShape(22.dp),
                    colors = CardDefaults.cardColors(containerColor = lunaColors.cycleCardBg),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                        .testTag("today_suppressed_mode_card"),
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = "Календарные прогнозы отключены",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = lunaColors.cycleHeadingColor,
                        )
                        Text(
                            text = summary.limitationNoteRu,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }
            } else {
                // Яркая розовая кнопка-пилюля "Начало месячн." по центру и собачка-компаньон справа (как на референсе)
                BoxWithConstraints(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp),
                ) {
                    val buttonLabel = if (summary.isPeriodActiveToday) {
                        "Закончились\nмесячн."
                    } else {
                        "Начало\nмесячн."
                    }
                    if (maxWidth >= 404.dp) {
                        Box(modifier = Modifier.fillMaxWidth()) {
                            Button(
                                onClick = onPeriodButtonClick,
                                shape = RoundedCornerShape(30.dp),
                                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 8.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = lunaColors.brightPeriodPink,
                                    contentColor = lunaColors.onBrightPeriodPink,
                                ),
                                modifier = Modifier
                                    .align(Alignment.Center)
                                    .width(164.dp)
                                    .height(58.dp)
                                    .testTag("today_period_action_button"),
                            ) {
                                Text(
                                    text = buttonLabel,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    textAlign = TextAlign.Center,
                                    lineHeight = 19.sp,
                                    maxLines = 2,
                                )
                            }

                            TodayPetCompanionWidget(
                                petName = uiState.preferences.petName,
                                accessory = PetAccessory.fromCode(uiState.preferences.petAccessory),
                                moods = todayLog?.moods.orEmpty(),
                                isPeriodActive = summary.isPeriodActiveToday,
                                onOpenPetCare = onOpenPetCare,
                                modifier = Modifier
                                    .align(Alignment.BottomEnd)
                                    .padding(top = 12.dp),
                            )
                        }
                    } else {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                        ) {
                            Button(
                                onClick = onPeriodButtonClick,
                                shape = RoundedCornerShape(30.dp),
                                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = lunaColors.brightPeriodPink,
                                    contentColor = lunaColors.onBrightPeriodPink,
                                ),
                                modifier = Modifier
                                    .height(58.dp)
                                    .weight(1f, fill = false)
                                    .testTag("today_period_action_button"),
                            ) {
                                Text(
                                    text = buttonLabel,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    textAlign = TextAlign.Center,
                                    lineHeight = 19.sp,
                                    maxLines = 2,
                                )
                            }

                            TodayPetCompanionWidget(
                                petName = uiState.preferences.petName,
                                accessory = PetAccessory.fromCode(uiState.preferences.petAccessory),
                                moods = todayLog?.moods.orEmpty(),
                                isPeriodActive = summary.isPeriodActiveToday,
                                onOpenPetCare = onOpenPetCare,
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                // Ряд из трёх пастельных карточек сводки (День цикла / След. менст. / След. овуляция)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    // Карточка 1: День цикла с кольцевым сегментным индикатором
                    Surface(
                        shape = RoundedCornerShape(22.dp),
                        color = lunaColors.cycleCardBg,
                        modifier = Modifier
                            .width(136.dp)
                            .height(164.dp)
                            .testTag("summary_card_cycle_day"),
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(14.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = "День цикла",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = lunaColors.cycleHeadingColor,
                                maxLines = 1,
                                modifier = Modifier.fillMaxWidth(),
                            )
                            CycleRingIndicator(
                                cycleDay = summary.cycleDay,
                                cycleLength = summary.cycleLength,
                                periodLength = summary.periodLength,
                                fertileStartDay = summary.fertileStartDayInCycle,
                                fertileEndDay = summary.fertileEndDayInCycle,
                                periodColor = lunaColors.brightPeriodPink,
                                ovulationColor = Color(0xFFF2C94C),
                                trackColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.45f),
                                dotColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                textColor = lunaColors.cycleHeadingColor,
                            )
                        }
                    }

                    // Карточка 2: Следующая менструация
                    Surface(
                        shape = RoundedCornerShape(22.dp),
                        color = lunaColors.periodCardBg,
                        modifier = Modifier
                            .width(146.dp)
                            .height(164.dp)
                            .testTag("summary_card_next_period"),
                    ) {
                        Box(modifier = Modifier.fillMaxSize().padding(14.dp)) {
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(
                                    text = summary.nextPeriodDate.formatShortRu(),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onBackground,
                                )
                                Text(
                                    text = "След. менст.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                if (summary.periodUncertaintyDays > 0) {
                                    Text(
                                        text = "±${summary.periodUncertaintyDays} дн.",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = lunaColors.brightPeriodPink,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                }
                            }
                            DropletDecoration(
                                color = lunaColors.brightPeriodPink.copy(alpha = 0.35f),
                                modifier = Modifier
                                    .size(50.dp)
                                    .align(Alignment.BottomEnd),
                            )
                        }
                    }

                    // Карточка 3: Расчётная овуляция / окно зачатия
                    Surface(
                        shape = RoundedCornerShape(22.dp),
                        color = lunaColors.fertileCardBg,
                        modifier = Modifier
                            .width(154.dp)
                            .height(164.dp)
                            .testTag("summary_card_ovulation"),
                    ) {
                        Box(modifier = Modifier.fillMaxSize().padding(14.dp)) {
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(
                                    text = summary.nextOvulationDate.formatShortRu(),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onBackground,
                                )
                                Text(
                                    text = if (summary.daysUntilOvulation == 0) {
                                        "Овуляция ~ сегодня"
                                    } else {
                                        "Овуляция ~ через ${formatDaysCountRu(summary.daysUntilOvulation)}"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Text(
                                    text = "${summary.ovulationEarliestDayInCycle}–${summary.ovulationLatestDayInCycle} дн. цикла",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = lunaColors.ovulationAccent,
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }
                            SproutDecoration(
                                color = Color(0xFFE3B94F).copy(alpha = 0.45f),
                                modifier = Modifier
                                    .size(50.dp)
                                    .align(Alignment.BottomEnd),
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = summary.limitationNoteRu,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .padding(horizontal = 24.dp)
                        .testTag("today_limitation_note"),
                )
            }

            Spacer(modifier = Modifier.height(18.dp))

            // Карточка "Как вы себя чувствуете сегодня?"
            Card(
                shape = RoundedCornerShape(26.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .clip(RoundedCornerShape(26.dp))
                    .clickable(onClick = onOpenMoodLogger)
                    .testTag("today_mood_card"),
            ) {
                Box(modifier = Modifier.fillMaxWidth()) {
                    val hasEntries = todayLog != null &&
                        (todayLog.moods.isNotEmpty() || todayLog.symptoms.isNotEmpty() || todayLog.note.isNotBlank() || todayLog.painLevel > 0)

                    if (!hasEntries) {
                        SunBurstDecoration(
                            color = Color(0xFFF2BE54),
                            modifier = Modifier
                                .size(74.dp)
                                .align(Alignment.BottomEnd),
                        )
                    }

                    Column(
                        modifier = Modifier.padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "Как вы себя чувствуете сегодня?",
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.weight(1f),
                            )
                            Icon(
                                imageVector = Icons.Rounded.Edit,
                                contentDescription = "Отметить эмоции и ощущения",
                                tint = lunaColors.brightPeriodPink,
                                modifier = Modifier.size(20.dp),
                            )
                        }

                        if (!hasEntries) {
                            Text(
                                text = "Отметьте эмоции и физические ощущения — при желании их увидит партнёр",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(end = 44.dp),
                            )
                        } else {
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                todayLog?.moods?.forEach { mood ->
                                    AssistChip(
                                        onClick = onOpenMoodLogger,
                                        label = { Text(mood.titleRu) },
                                        colors = AssistChipDefaults.assistChipColors(
                                            containerColor = lunaColors.activePillBg,
                                            labelColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                        ),
                                    )
                                }
                                todayLog?.symptoms?.forEach { symptom ->
                                    AssistChip(
                                        onClick = onOpenMoodLogger,
                                        label = { Text(symptom.titleRu) },
                                        colors = AssistChipDefaults.assistChipColors(
                                            containerColor = lunaColors.ovulationContainer,
                                            labelColor = lunaColors.onOvulationContainer,
                                        ),
                                    )
                                }
                                if ((todayLog?.painLevel ?: 0) > 0) {
                                    val pain = todayLog?.painLevel ?: 0
                                    AssistChip(
                                        onClick = onOpenMoodLogger,
                                        label = { Text("Боль: $pain/10 · ${PainLevelHelper.labelRu(pain)}") },
                                        colors = AssistChipDefaults.assistChipColors(
                                            containerColor = lunaColors.periodCardBg,
                                            labelColor = lunaColors.brightPeriodPink,
                                        ),
                                    )
                                }
                            }
                            if (!todayLog?.note.isNullOrBlank()) {
                                Text(
                                    text = "«${todayLog?.note}»",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Персональный гид по текущей фазе цикла и быстрый водный баланс
            Card(
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .testTag("today_phase_guide_card"),
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .clip(CircleShape)
                                .background(lunaColors.ovulationContainer),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Spa,
                                contentDescription = null,
                                tint = lunaColors.ovulationAccent,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (predictionsSuppressed) summary.trackingMode.titleRu else summary.currentPhase.titleRu,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                            )
                            Text(
                                text = if (predictionsSuppressed) "Забота о самочувствии" else "Ритм организма и забота о себе",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }

                    Text(
                        text = if (predictionsSuppressed) summary.trackingMode.descriptionRu else summary.currentPhase.bodyTipRu,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = lunaColors.fertileCardBg,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = if (predictionsSuppressed) {
                                "Отмечайте настроение, симптомы, сон и воду — эти записи помогут наблюдать за самочувствием."
                            } else {
                                summary.currentPhase.nutritionAndCareRu
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.padding(12.dp),
                        )
                    }

                    // Быстрый водный баланс на сегодня
                    val waterCount = todayLog?.waterGlasses ?: 0
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = lunaColors.cycleCardBg,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("today_water_card"),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.weight(1f),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.LocalDrink,
                                    contentDescription = null,
                                    tint = lunaColors.cycleHeadingColor,
                                    modifier = Modifier.size(20.dp),
                                )
                                Column {
                                    Text(
                                        text = "Водный баланс",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = lunaColors.cycleHeadingColor,
                                    )
                                    Text(
                                        text = "$waterCount из 8 стаканов",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                IconButton(
                                    onClick = { onAdjustWater(-1) },
                                    modifier = Modifier.testTag("today_water_minus"),
                                ) {
                                    Icon(Icons.Rounded.Remove, contentDescription = "Убрать стакан воды")
                                }
                                IconButton(
                                    onClick = { onAdjustWater(1) },
                                    modifier = Modifier.testTag("today_water_plus"),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Add,
                                        contentDescription = "Добавить стакан воды",
                                        tint = lunaColors.brightPeriodPink,
                                    )
                                }
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Аккуратная карточка статуса партнёра
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .clip(RoundedCornerShape(22.dp))
                    .clickable(onClick = onOpenPartnerTab)
                    .testTag("today_partner_banner"),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(CircleShape)
                            .background(lunaColors.activePillBg),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Favorite,
                            contentDescription = null,
                            tint = lunaColors.brightPeriodPink,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        val isPaired = uiState.preferences.pairCode.isNotBlank()
                        val serverStatus = uiState.transient.serverStatus
                        val dotColor = when (serverStatus) {
                            ServerConnectionStatus.ONLINE -> lunaColors.ovulationAccent
                            ServerConnectionStatus.OFFLINE -> MaterialTheme.colorScheme.error
                            ServerConnectionStatus.CHECKING -> MaterialTheme.colorScheme.onSurfaceVariant
                        }
                        val statusText = when (serverStatus) {
                            ServerConnectionStatus.ONLINE -> stringResource(R.string.status_online)
                            ServerConnectionStatus.OFFLINE -> stringResource(R.string.status_offline)
                            ServerConnectionStatus.CHECKING -> stringResource(R.string.status_checking)
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                text = if (isPaired) {
                                    "Пара · ${uiState.preferences.pairCode}"
                                } else {
                                    "Пригласить партнёра"
                                },
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .background(dotColor, CircleShape),
                            )
                            Text(
                                text = statusText,
                                style = MaterialTheme.typography.labelMedium,
                                color = dotColor,
                            )
                        }
                        Text(
                            text = if (isPaired) {
                                if (predictionsSuppressed) {
                                    "Режим «${summary.trackingMode.shortTitleRu}»"
                                } else {
                                    "Фаза «${summary.currentPhase.titleRu}»"
                                }
                            } else {
                                "Поделитесь фазой цикла и настроением по коду пары"
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
        if (uiState.isHolidaySeason) {
            FallingSnowOverlay(modifier = Modifier.fillMaxSize())
        }
    }
}

@Composable
private fun CycleRingIndicator(
    cycleDay: Int,
    cycleLength: Int,
    periodLength: Int,
    fertileStartDay: Int,
    fertileEndDay: Int,
    periodColor: Color,
    ovulationColor: Color,
    trackColor: Color,
    dotColor: Color,
    textColor: Color,
) {
    Box(
        modifier = Modifier.size(94.dp),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val strokeWidth = 7.dp.toPx()
            val inset = strokeWidth / 2f + 4.dp.toPx()
            val arcSize = Size(size.width - inset * 2f, size.height - inset * 2f)
            val topLeft = Offset(inset, inset)

            // Базовый круг
            drawArc(
                color = trackColor,
                startAngle = 0f,
                sweepAngle = 360f,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = strokeWidth, cap = StrokeCap.Round),
            )

            val safeLen = cycleLength.coerceAtLeast(1).toFloat()
            val periodSweep = (periodLength / safeLen) * 360f
            drawArc(
                color = periodColor,
                startAngle = -90f,
                sweepAngle = periodSweep,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = strokeWidth, cap = StrokeCap.Round),
            )

            val safeFertileStart = fertileStartDay.coerceIn(1, cycleLength.coerceAtLeast(1))
            val safeFertileEnd = fertileEndDay.coerceIn(safeFertileStart, cycleLength.coerceAtLeast(1))
            val fertileDays = (safeFertileEnd - safeFertileStart + 1).coerceAtLeast(1)
            val fertileStartAngle = -90f + ((safeFertileStart - 1) / safeLen) * 360f
            val fertileSweep = (fertileDays / safeLen) * 360f
            drawArc(
                color = ovulationColor,
                startAngle = fertileStartAngle,
                sweepAngle = fertileSweep,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = strokeWidth, cap = StrokeCap.Round),
            )

            // Маркер текущего дня цикла (при задержке фиксируем в конце круга)
            val clampedOffset = (cycleDay - 1).coerceIn(0, cycleLength.coerceAtLeast(1))
            val currentAngleDeg = -90.0 + (clampedOffset / safeLen) * 360.0
            val rad = currentAngleDeg * PI / 180.0
            val radius = arcSize.width / 2f
            val centerX = size.width / 2f
            val centerY = size.height / 2f
            val dotX = centerX + (radius * cos(rad)).toFloat()
            val dotY = centerY + (radius * sin(rad)).toFloat()
            drawCircle(
                color = Color.White,
                radius = 6.dp.toPx(),
                center = Offset(dotX, dotY),
            )
            drawCircle(
                color = dotColor,
                radius = 4.dp.toPx(),
                center = Offset(dotX, dotY),
            )
        }
        Text(
            text = cycleDay.toString(),
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold,
            color = textColor,
        )
    }
}

@Composable
private fun DropletDecoration(color: Color, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val path = Path().apply {
            moveTo(w * 0.5f, h * 0.08f)
            cubicTo(w * 0.86f, h * 0.44f, w * 0.92f, h * 0.74f, w * 0.5f, h * 0.92f)
            cubicTo(w * 0.08f, h * 0.74f, w * 0.14f, h * 0.44f, w * 0.5f, h * 0.08f)
            close()
        }
        drawPath(
            path = path,
            brush = Brush.verticalGradient(
                colors = listOf(color.copy(alpha = 0.3f), color.copy(alpha = 0.85f))
            ),
        )
        drawPath(
            path = path,
            color = color.copy(alpha = 0.95f),
            style = Stroke(width = 2.dp.toPx()),
        )
    }
}

@Composable
private fun SproutDecoration(color: Color, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        drawLine(
            color = color,
            start = Offset(w * 0.5f, h * 0.92f),
            end = Offset(w * 0.5f, h * 0.36f),
            strokeWidth = 4.dp.toPx(),
            cap = StrokeCap.Round,
        )
        val leftLeaf = Path().apply {
            moveTo(w * 0.5f, h * 0.55f)
            cubicTo(w * 0.2f, h * 0.5f, w * 0.15f, h * 0.22f, w * 0.48f, h * 0.35f)
            close()
        }
        val rightLeaf = Path().apply {
            moveTo(w * 0.5f, h * 0.55f)
            cubicTo(w * 0.8f, h * 0.5f, w * 0.85f, h * 0.22f, w * 0.52f, h * 0.35f)
            close()
        }
        drawPath(leftLeaf, color = color)
        drawPath(rightLeaf, color = color)
    }
}

@Composable
private fun SunBurstDecoration(color: Color, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val cx = size.width * 0.72f
        val cy = size.height * 0.86f
        val outerR = size.width * 0.52f
        val innerR = size.width * 0.22f
        drawCircle(
            color = color.copy(alpha = 0.22f),
            radius = outerR * 1.1f,
            center = Offset(cx, cy),
        )
        val spikes = 10
        val path = Path()
        for (i in 0 until spikes * 2) {
            val angle = (i * PI / spikes) - PI / 2.0
            val r = if (i % 2 == 0) outerR else innerR
            val x = cx + (r * cos(angle)).toFloat()
            val y = cy + (r * sin(angle)).toFloat()
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        path.close()
        drawPath(path = path, color = color.copy(alpha = 0.65f))
    }
}
