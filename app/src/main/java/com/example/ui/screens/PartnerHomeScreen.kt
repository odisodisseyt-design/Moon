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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.VolunteerActivism
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.local.PartnerSnapshotEntity
import com.example.domain.model.CyclePhase
import com.example.domain.model.MoodOption
import com.example.domain.model.PainLevelHelper
import com.example.domain.model.SymptomOption
import com.example.domain.model.formatDaysCountRu
import com.example.ui.LunaUiState
import com.example.ui.ServerConnectionStatus
import com.example.ui.components.FallingSnowOverlay
import com.example.ui.components.TopHolidayGarland
import com.example.ui.theme.LocalLunaColors
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun PartnerHomeScreen(
    uiState: LunaUiState,
    onJoinPair: (pairCode: String) -> Unit,
    onSyncNow: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val lunaColors = LocalLunaColors.current
    val prefs = uiState.preferences
    val snap = uiState.partnerSnapshot
    val dateFormatter = remember { SimpleDateFormat("dd.MM HH:mm:ss", Locale("ru")) }
    var joinCodeDraft by remember(prefs.pairCode) { mutableStateOf(prefs.pairCode) }

    val statusColor = when (uiState.transient.serverStatus) {
        ServerConnectionStatus.ONLINE -> lunaColors.ovulationAccent
        ServerConnectionStatus.OFFLINE -> MaterialTheme.colorScheme.error
        ServerConnectionStatus.CHECKING -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    val statusBg = when (uiState.transient.serverStatus) {
        ServerConnectionStatus.ONLINE -> lunaColors.ovulationContainer
        ServerConnectionStatus.OFFLINE -> MaterialTheme.colorScheme.errorContainer
        ServerConnectionStatus.CHECKING -> MaterialTheme.colorScheme.surfaceVariant
    }
    val statusLabel = when (uiState.transient.serverStatus) {
        ServerConnectionStatus.ONLINE -> stringResource(R.string.status_online)
        ServerConnectionStatus.OFFLINE -> stringResource(R.string.status_offline)
        ServerConnectionStatus.CHECKING -> stringResource(R.string.status_checking)
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colorStops = arrayOf(
                        0.0f to lunaColors.topGradientStart,
                        0.32f to lunaColors.topGradientMid,
                        0.62f to lunaColors.topGradientEnd,
                        1.0f to MaterialTheme.colorScheme.background,
                    )
                )
            )
            .drawBehind {
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            lunaColors.heroGlowRose.copy(alpha = if (lunaColors.isDark) 0.36f else 0.48f),
                            Color.Transparent,
                        ),
                        center = Offset(size.width * 0.5f, size.height * 0.24f),
                        radius = size.width * 0.6f,
                    ),
                    radius = size.width * 0.6f,
                    center = Offset(size.width * 0.5f, size.height * 0.24f),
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
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // Верхняя панель: живой статус, обновить, настройки
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Surface(
                    shape = RoundedCornerShape(50),
                    color = statusBg,
                    modifier = Modifier.testTag("partner_home_status_badge"),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .background(statusColor, CircleShape),
                        )
                        Text(
                            text = statusLabel,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = statusColor,
                        )
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (prefs.pairCode.isNotBlank()) {
                        IconButton(
                            onClick = onSyncNow,
                            enabled = !uiState.transient.isSyncingServer,
                            modifier = Modifier.testTag("partner_home_refresh_button"),
                        ) {
                            if (uiState.transient.isSyncingServer) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(20.dp),
                                    strokeWidth = 2.dp,
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Rounded.Refresh,
                                    contentDescription = stringResource(R.string.cd_refresh),
                                    tint = MaterialTheme.colorScheme.onBackground,
                                )
                            }
                        }
                    }
                    IconButton(
                        onClick = onOpenSettings,
                        modifier = Modifier.testTag("partner_home_settings_button"),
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
                }
            }

            // Ошибка / системное сообщение синхронизации
            if (uiState.transient.syncStatusMessage.isNotBlank()) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = if (uiState.transient.syncStatusIsError) {
                        MaterialTheme.colorScheme.errorContainer
                    } else {
                        lunaColors.ovulationContainer
                    },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = uiState.transient.syncStatusMessage,
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (uiState.transient.syncStatusIsError) {
                            MaterialTheme.colorScheme.onErrorContainer
                        } else {
                            lunaColors.onOvulationContainer
                        },
                        modifier = Modifier.padding(14.dp),
                    )
                }
            }

            if (prefs.pairCode.isBlank()) {
                // Минималистичное подключение по коду пары
                Spacer(modifier = Modifier.height(18.dp))
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(64.dp)
                            .clip(CircleShape)
                            .background(lunaColors.activePillBg),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Link,
                            contentDescription = null,
                            tint = lunaColors.brightPeriodPink,
                            modifier = Modifier.size(30.dp),
                        )
                    }
                    Text(
                        text = "Подключитесь к паре",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center,
                    )
                    Text(
                        text = "Введите код, которым поделилась девушка. Здесь будут только её статус, настроение и советы заботы.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )
                }

                Card(
                    shape = RoundedCornerShape(24.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("partner_home_connect_card"),
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        OutlinedTextField(
                            value = joinCodeDraft,
                            onValueChange = { raw ->
                                joinCodeDraft = raw.uppercase()
                                    .filter { it.isLetterOrDigit() || it == '_' || it == '-' }
                                    .take(16)
                            },
                            label = { Text("Код пары") },
                            placeholder = { Text("Например: LUNA72") },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("partner_home_code_input"),
                        )
                        Button(
                            onClick = { onJoinPair(joinCodeDraft) },
                            enabled = !uiState.transient.isSyncingServer && joinCodeDraft.isNotBlank(),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = lunaColors.brightPeriodPink,
                                contentColor = lunaColors.onBrightPeriodPink,
                            ),
                            shape = RoundedCornerShape(24.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(52.dp)
                                .testTag("partner_home_connect_button"),
                        ) {
                            Text(
                                text = "Подключиться",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                    }
                }
            } else if (snap == null) {
                // Пара подключена, ожидаем первые данные
                Spacer(modifier = Modifier.height(24.dp))
                Card(
                    shape = RoundedCornerShape(26.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        CircularProgressIndicator(
                            color = lunaColors.brightPeriodPink,
                            strokeWidth = 3.dp,
                            modifier = Modifier.size(32.dp),
                        )
                        Text(
                            text = "Пара ${prefs.pairCode} подключена",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            text = "Ждём свежие данные — они появятся здесь автоматически.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                        )
                    }
                }
            } else {
                PartnerHeroAndDetails(
                    snap = snap,
                    isAutoSyncing = uiState.transient.isAutoSyncing,
                    lastSyncAtMillis = prefs.lastPartnerSyncAt,
                    dateFormatter = dateFormatter,
                )
            }
            Spacer(modifier = Modifier.height(16.dp))
        }
        if (uiState.isHolidaySeason) {
            FallingSnowOverlay(modifier = Modifier.fillMaxSize())
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PartnerHeroAndDetails(
    snap: PartnerSnapshotEntity,
    isAutoSyncing: Boolean,
    lastSyncAtMillis: Long,
    dateFormatter: SimpleDateFormat,
) {
    val lunaColors = LocalLunaColors.current
    val moods = snap.moodCodesCsv.split(",").mapNotNull { MoodOption.fromCode(it.trim()) }
    val symptoms = snap.symptomCodesCsv.split(",").mapNotNull { SymptomOption.fromCode(it.trim()) }
    val phaseHint = CyclePhase.entries.firstOrNull { it.titleRu == snap.phaseName }?.partnerHintRu
        ?: "Будьте рядом и поддерживайте тёплую атмосферу."
    val sevenDaysMs = 7L * 24L * 60L * 60L * 1000L
    val skewToleranceMs = 5L * 60L * 1000L
    val isRecentAlert = snap.lastPeriodAlertAtMillis > 0L &&
        (System.currentTimeMillis() - snap.lastPeriodAlertAtMillis) in (-skewToleranceMs)..sevenDaysMs

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("partner_home_dashboard"),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        // Главный блок: имя, фаза и ключевой отсчёт
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(54.dp)
                    .clip(CircleShape)
                    .background(lunaColors.activePillBg),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.Favorite,
                    contentDescription = null,
                    tint = lunaColors.brightPeriodPink,
                    modifier = Modifier.size(28.dp),
                )
            }
            Text(
                text = snap.ownerName,
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onBackground,
            )
            Text(
                text = snap.phaseName.ifBlank { "Обновление статуса" },
                style = MaterialTheme.typography.displayLarge.copy(fontSize = 30.sp),
                fontWeight = FontWeight.Bold,
                color = lunaColors.brightPeriodPink,
                textAlign = TextAlign.Center,
            )
            Text(
                text = when {
                    isAutoSyncing -> "Обновление…"
                    lastSyncAtMillis > 0L -> "Обновлено: ${dateFormatter.format(Date(lastSyncAtMillis))}"
                    else -> "Синхронизация активна"
                },
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        // Важное уведомление о начале менструации
        if (isRecentAlert) {
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = lunaColors.periodCardBg,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("partner_home_period_alert"),
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Favorite,
                        contentDescription = null,
                        tint = lunaColors.brightPeriodPink,
                        modifier = Modifier.size(24.dp),
                    )
                    Text(
                        text = "Отмечено начало менструации — самое время для заботы и тепла.",
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = lunaColors.brightPeriodPink,
                    )
                }
            }
        }

        // Компактные карточки дня цикла и обратного отсчёта (только если девушка ими делится)
        if (snap.cycleDay > 0 || snap.daysUntilNextPeriod >= 0) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                if (snap.cycleDay > 0) {
                    Surface(
                        shape = RoundedCornerShape(22.dp),
                        color = lunaColors.cycleCardBg,
                        modifier = Modifier.weight(1f),
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Text(
                                text = "День цикла",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Text(
                                text = "${snap.cycleDay} из ${snap.cycleLength}",
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                                color = lunaColors.cycleHeadingColor,
                            )
                        }
                    }
                }
                if (snap.daysUntilNextPeriod >= 0) {
                    Surface(
                        shape = RoundedCornerShape(22.dp),
                        color = lunaColors.fertileCardBg,
                        modifier = Modifier.weight(1f),
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Text(
                                text = "До менструации",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Text(
                                text = if (snap.daysUntilNextPeriod == 0) {
                                    "Сегодня"
                                } else {
                                    formatDaysCountRu(snap.daysUntilNextPeriod)
                                },
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                            )
                            if (snap.nextPeriodDateLabel.isNotBlank()) {
                                Text(
                                    text = snap.nextPeriodDateLabel,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }
        }

        // Шкала болевых ощущений (1–10)
        if (snap.painLevel in 1..10) {
            PartnerPainLevelCard(
                painLevel = snap.painLevel,
                modifier = Modifier.testTag("partner_home_pain_card"),
            )
        }

        // Совет заботы — главный полезный блок для партнёра
        Card(
            shape = RoundedCornerShape(24.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("partner_home_care_tip_card"),
        ) {
            Row(
                modifier = Modifier.padding(18.dp),
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(lunaColors.ovulationContainer),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.VolunteerActivism,
                        contentDescription = null,
                        tint = lunaColors.ovulationAccent,
                        modifier = Modifier.size(22.dp),
                    )
                }
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "Совет заботы",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = phaseHint,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        // Эмоции, самочувствие и заметка на сегодня
        Card(
            shape = RoundedCornerShape(24.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("partner_home_mood_card"),
        ) {
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = "Как она себя чувствует сегодня",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                )
                if (moods.isEmpty() && symptoms.isEmpty() && snap.note.isBlank()) {
                    Text(
                        text = "Сегодня пока нет новых отметок самочувствия.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        moods.forEach { mood ->
                            AssistChip(
                                onClick = {},
                                label = { Text(mood.titleRu) },
                                colors = AssistChipDefaults.assistChipColors(
                                    containerColor = lunaColors.activePillBg,
                                    labelColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                ),
                            )
                        }
                        symptoms.forEach { symptom ->
                            AssistChip(
                                onClick = {},
                                label = { Text(symptom.titleRu) },
                                colors = AssistChipDefaults.assistChipColors(
                                    containerColor = lunaColors.ovulationContainer,
                                    labelColor = lunaColors.onOvulationContainer,
                                ),
                            )
                        }
                    }
                    if (snap.note.isNotBlank()) {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                text = "«${snap.note}»",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium,
                                modifier = Modifier.padding(12.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun PartnerPainLevelCard(
    painLevel: Int,
    modifier: Modifier = Modifier,
) {
    val lunaColors = LocalLunaColors.current
    val safePain = PainLevelHelper.normalize(painLevel)
    if (safePain <= 0) return

    val severityColor = when (safePain) {
        in 1..3 -> lunaColors.ovulationAccent
        in 4..6 -> MaterialTheme.colorScheme.primary
        in 7..8 -> lunaColors.brightPeriodPink
        else -> MaterialTheme.colorScheme.error
    }
    val cardBg = if (safePain >= 7) lunaColors.periodCardBg else MaterialTheme.colorScheme.surface
    val trackColor = MaterialTheme.colorScheme.surfaceVariant

    Card(
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = cardBg),
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Болевые ощущения",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = PainLevelHelper.labelRu(safePain),
                        style = MaterialTheme.typography.bodyMedium,
                        color = severityColor,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
                Text(
                    text = "$safePain / 10",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = severityColor,
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                for (step in 1..10) {
                    val active = step <= safePain
                    val stepColor = when {
                        !active -> trackColor
                        step <= 3 -> lunaColors.ovulationAccent
                        step <= 6 -> MaterialTheme.colorScheme.primary
                        step <= 8 -> lunaColors.brightPeriodPink
                        else -> MaterialTheme.colorScheme.error
                    }
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(10.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(stepColor),
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = "1",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = "5",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = "10",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            val careTip = PainLevelHelper.partnerCareAdviceRu(safePain)
            if (careTip.isNotBlank()) {
                Text(
                    text = careTip,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}
