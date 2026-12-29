package com.example.ui.screens

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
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
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.domain.model.CyclePhase
import com.example.domain.model.MoodOption
import com.example.domain.model.SymptomOption
import com.example.domain.model.UserRole
import com.example.domain.model.formatDaysCountRu
import com.example.ui.LunaUiState
import com.example.ui.theme.LocalLunaColors
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PartnerScreen(
    uiState: LunaUiState,
    onCheckServer: (String) -> Unit,
    onCreatePair: (serverUrl: String, ownerName: String) -> Unit,
    onJoinPair: (serverUrl: String, pairCode: String) -> Unit,
    onSyncNow: () -> Unit,
    onDisconnectPair: () -> Unit,
    onSaveOwnerName: (String) -> Unit = {},
    onUpdateSharing: (ownerName: String, sharePhase: Boolean, shareMoods: Boolean, notifyOnStart: Boolean) -> Unit,
    onSwitchRole: (UserRole) -> Unit,
    onTogglePreview: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val lunaColors = LocalLunaColors.current
    val prefs = uiState.preferences

    var serverUrlDraft by remember(prefs.serverBaseUrl) { mutableStateOf(prefs.serverBaseUrl) }
    var ownerNameDraft by remember(prefs.ownerName) { mutableStateOf(prefs.ownerName) }
    var joinCodeDraft by remember(prefs.pairCode) { mutableStateOf(prefs.pairCode) }
    var showApiSpecDialog by remember { mutableStateOf(false) }
    var localHintMessage by remember { mutableStateOf("") }

    if (showApiSpecDialog) {
        AlertDialog(
            onDismissRequest = { showApiSpecDialog = false },
            title = { Text("API сервера на ПК") },
            text = {
                Text(
                    "Поднимите лёгкий HTTP/HTTPS сервер на вашем ПК (например, на порту 8080) со следующими маршрутами:\n\n" +
                        "• GET /api/health → {\"status\":\"ok\"}\n" +
                        "• POST /api/pair/create → {\"pairCode\":\"LUNA42\",\"ownerToken\":\"...\"}\n" +
                        "• POST /api/pair/join → {\"pairCode\":\"LUNA42\",\"partnerToken\":\"...\",\"status\":{...}}\n" +
                        "• PUT /api/pair/{code}/status (заголовок X-Pair-Token = ownerToken) → сохраняет статус и возвращает {\"status\":\"ok\"}\n" +
                        "• GET /api/pair/{code}/status (заголовок X-Pair-Token = ownerToken или partnerToken) → возвращает JSON статуса (ownerName, cycleDay, cycleLength, periodLength, phaseName, daysUntilNextPeriod, daysUntilOvulation, nextPeriodDateLabel, moods, symptoms, note, lastPeriodAlertAtMillis, updatedAtMillis)"
                )
            },
            confirmButton = {
                TextButton(onClick = { showApiSpecDialog = false }) {
                    Text("Понятно")
                }
            },
        )
    }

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
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Связь с партнёром",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                )
                IconButton(
                    onClick = { showApiSpecDialog = true },
                    modifier = Modifier.testTag("partner_api_info_button"),
                ) {
                    Icon(Icons.Rounded.Info, contentDescription = "Формат API для сервера на ПК")
                }
            }

            // Переключатель роли устройства
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                UserRole.entries.forEach { role ->
                    FilterChip(
                        selected = prefs.userRole == role,
                        onClick = { onSwitchRole(role) },
                        label = { Text(role.titleRu) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = lunaColors.activePillBg,
                            selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("partner_role_${role.name.lowercase()}"),
                    )
                }
            }

            // Карточка подключения к серверу на ПК
            Card(
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text(
                        text = "Ваш сервер на ПК",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                    )
                    OutlinedTextField(
                        value = serverUrlDraft,
                        onValueChange = { serverUrlDraft = it },
                        label = { Text("Адрес сервера") },
                        placeholder = { Text("http://192.168.1.50:8080") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("partner_server_url_input"),
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        OutlinedButton(
                            onClick = { onCheckServer(serverUrlDraft) },
                            enabled = !uiState.transient.isSyncingServer,
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("partner_check_server_button"),
                        ) {
                            Text("Проверить связь")
                        }
                        if (prefs.pairCode.isNotBlank()) {
                            Button(
                                onClick = onSyncNow,
                                enabled = !uiState.transient.isSyncingServer,
                                colors = ButtonDefaults.buttonColors(containerColor = lunaColors.brightPeriodPink),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("partner_sync_now_button"),
                            ) {
                                if (uiState.transient.isSyncingServer) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(18.dp),
                                        color = MaterialTheme.colorScheme.onPrimary,
                                        strokeWidth = 2.dp,
                                    )
                                } else {
                                    Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.size(6.dp))
                                    Text("Синхронизировать")
                                }
                            }
                        }
                    }

                    if (prefs.lastPartnerSyncAt > 0L) {
                        val fmt = SimpleDateFormat("dd.MM.yyyy HH:mm", Locale("ru"))
                        Text(
                            text = "Последняя синхронизация: ${fmt.format(Date(prefs.lastPartnerSyncAt))}",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }

                    val displayedMessage = localHintMessage.ifBlank { uiState.transient.syncStatusMessage }
                    val displayedIsError = localHintMessage.isBlank() && uiState.transient.syncStatusIsError
                    if (displayedMessage.isNotBlank()) {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = if (displayedIsError) {
                                MaterialTheme.colorScheme.errorContainer
                            } else {
                                lunaColors.ovulationContainer
                            },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                text = displayedMessage,
                                style = MaterialTheme.typography.bodyMedium,
                                color = if (displayedIsError) {
                                    MaterialTheme.colorScheme.onErrorContainer
                                } else {
                                    lunaColors.onOvulationContainer
                                },
                                modifier = Modifier.padding(12.dp),
                            )
                        }
                    }
                }
            }

            if (prefs.userRole == UserRole.OWNER) {
                // Приглашение партнёра и настройки видимости
                Card(
                    shape = RoundedCornerShape(24.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Text(
                            text = "Приглашение партнёра",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                        )
                        OutlinedTextField(
                            value = ownerNameDraft,
                            onValueChange = {
                                ownerNameDraft = it.take(30)
                                localHintMessage = ""
                            },
                            label = { Text("Как отображать ваше имя") },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("partner_owner_name_input"),
                        )
                        if (ownerNameDraft.trim() != prefs.ownerName && ownerNameDraft.isNotBlank()) {
                            OutlinedButton(
                                onClick = {
                                    localHintMessage = ""
                                    onSaveOwnerName(ownerNameDraft)
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("partner_save_name_button"),
                            ) {
                                Text("Сохранить имя")
                            }
                        }

                        if (prefs.pairCode.isBlank()) {
                            Button(
                                onClick = { onCreatePair(serverUrlDraft, ownerNameDraft) },
                                enabled = !uiState.transient.isSyncingServer,
                                colors = ButtonDefaults.buttonColors(containerColor = lunaColors.brightPeriodPink),
                                shape = RoundedCornerShape(20.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(50.dp)
                                    .testTag("partner_create_code_button"),
                            ) {
                                Text("Создать код пары на сервере")
                            }
                        } else {
                            Surface(
                                shape = RoundedCornerShape(18.dp),
                                color = lunaColors.periodCardBg,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Column {
                                        Text(
                                            text = "Код вашей пары",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                        Text(
                                            text = prefs.pairCode,
                                            style = MaterialTheme.typography.headlineSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = lunaColors.brightPeriodPink,
                                        )
                                    }
                                    Row {
                                        IconButton(
                                            onClick = {
                                                copyText(context, prefs.pairCode)
                                                localHintMessage = "Код пары скопирован: ${prefs.pairCode}"
                                            },
                                            modifier = Modifier.testTag("partner_copy_code_button"),
                                        ) {
                                            Icon(
                                                Icons.Rounded.ContentCopy,
                                                contentDescription = stringResource(R.string.cd_copy_code),
                                            )
                                        }
                                        IconButton(
                                            onClick = {
                                                shareInvite(
                                                    context = context,
                                                    serverUrl = serverUrlDraft,
                                                    pairCode = prefs.pairCode,
                                                    ownerName = ownerNameDraft,
                                                )
                                            },
                                            modifier = Modifier.testTag("partner_share_invite_button"),
                                        ) {
                                            Icon(
                                                Icons.Rounded.Share,
                                                contentDescription = stringResource(R.string.cd_share_invite),
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        SettingSwitchRow(
                            title = "Показывать фазу и отсчёт",
                            subtitle = "Партнёр видит день цикла и сколько дней до месячных",
                            checked = prefs.sharePhaseWithPartner,
                            onCheckedChange = {
                                onUpdateSharing(
                                    ownerNameDraft,
                                    it,
                                    prefs.shareMoodsWithPartner,
                                    prefs.notifyPartnerOnStart,
                                )
                            },
                            testTag = "partner_share_phase_switch",
                        )

                        SettingSwitchRow(
                            title = "Показывать эмоции и ощущения",
                            subtitle = "Выбранное настроение и самочувствие передаются партнёру",
                            checked = prefs.shareMoodsWithPartner,
                            onCheckedChange = {
                                onUpdateSharing(
                                    ownerNameDraft,
                                    prefs.sharePhaseWithPartner,
                                    it,
                                    prefs.notifyPartnerOnStart,
                                )
                            },
                            testTag = "partner_share_moods_switch",
                        )

                        SettingSwitchRow(
                            title = "Уведомлять о начале месячных",
                            subtitle = "Предлагать отправку уведомления партнёру при старте цикла",
                            checked = prefs.notifyPartnerOnStart,
                            onCheckedChange = {
                                onUpdateSharing(
                                    ownerNameDraft,
                                    prefs.sharePhaseWithPartner,
                                    prefs.shareMoodsWithPartner,
                                    it,
                                )
                            },
                            testTag = "partner_notify_start_switch",
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            OutlinedButton(
                                onClick = {
                                    onTogglePreview(!uiState.transient.showPartnerPreviewInOwnerMode)
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("partner_preview_toggle_button"),
                            ) {
                                Icon(Icons.Rounded.Visibility, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.size(6.dp))
                                Text(
                                    if (uiState.transient.showPartnerPreviewInOwnerMode) "Скрыть вид" else "Как видит партнёр"
                                )
                            }
                            if (prefs.pairCode.isNotBlank()) {
                                TextButton(
                                    onClick = onDisconnectPair,
                                    modifier = Modifier.height(48.dp),
                                ) {
                                    Text("Отвязать")
                                }
                            }
                        }
                    }
                }

                if (uiState.transient.showPartnerPreviewInOwnerMode) {
                    val todayLog = uiState.todayLog
                    PartnerDashboardCard(
                        ownerName = prefs.ownerName,
                        cycleDay = if (prefs.sharePhaseWithPartner) uiState.summary.cycleDay else 0,
                        cycleLength = uiState.summary.cycleLength,
                        phaseName = if (prefs.sharePhaseWithPartner) uiState.summary.currentPhase.titleRu else "Скрыто настройками",
                        phaseHint = uiState.summary.currentPhase.partnerHintRu,
                        daysUntilNextPeriod = if (prefs.sharePhaseWithPartner) uiState.summary.daysUntilNextPeriod else -1,
                        nextPeriodLabel = if (prefs.sharePhaseWithPartner) uiState.summary.nextPeriodDate.formatShortRu() else "",
                        moods = if (prefs.shareMoodsWithPartner) todayLog?.moods.orEmpty() else emptyList(),
                        symptoms = if (prefs.shareMoodsWithPartner) todayLog?.symptoms.orEmpty() else emptyList(),
                        note = if (prefs.shareMoodsWithPartner) todayLog?.note.orEmpty() else "",
                        hasPeriodStartAlert = uiState.summary.isPeriodActiveToday,
                        isPreview = true,
                    )
                }
            } else {
                // Экран для устройства партнёра
                Card(
                    shape = RoundedCornerShape(24.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Text(
                            text = "Подключение по коду пары",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                        )
                        OutlinedTextField(
                            value = joinCodeDraft,
                            onValueChange = { joinCodeDraft = it.uppercase().take(10) },
                            label = { Text("Код от партнёрши") },
                            placeholder = { Text("Например: LUNA72") },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("partner_join_code_input"),
                        )
                        Button(
                            onClick = { onJoinPair(serverUrlDraft, joinCodeDraft) },
                            enabled = !uiState.transient.isSyncingServer,
                            colors = ButtonDefaults.buttonColors(containerColor = lunaColors.brightPeriodPink),
                            shape = RoundedCornerShape(20.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp)
                                .testTag("partner_join_submit_button"),
                        ) {
                            Text("Подключиться к паре")
                        }
                    }
                }

                val snap = uiState.partnerSnapshot
                if (snap != null) {
                    val moods = snap.moodCodesCsv.split(",").mapNotNull { MoodOption.fromCode(it.trim()) }
                    val symptoms = snap.symptomCodesCsv.split(",").mapNotNull { SymptomOption.fromCode(it.trim()) }
                    val phaseHint = CyclePhase.entries.firstOrNull { it.titleRu == snap.phaseName }?.partnerHintRu
                        ?: "Будьте рядом и поддерживайте тёплую атмосферу."
                    val sevenDaysMs = 7L * 24L * 60L * 60L * 1000L
                    val isRecentAlert = snap.lastPeriodAlertAtMillis > 0L &&
                        (System.currentTimeMillis() - snap.lastPeriodAlertAtMillis) in 0L..sevenDaysMs
                    PartnerDashboardCard(
                        ownerName = snap.ownerName,
                        cycleDay = snap.cycleDay,
                        cycleLength = snap.cycleLength,
                        phaseName = snap.phaseName,
                        phaseHint = phaseHint,
                        daysUntilNextPeriod = snap.daysUntilNextPeriod,
                        nextPeriodLabel = snap.nextPeriodDateLabel,
                        moods = moods,
                        symptoms = symptoms,
                        note = snap.note,
                        hasPeriodStartAlert = isRecentAlert,
                        isPreview = false,
                    )
                } else {
                    Surface(
                        shape = RoundedCornerShape(22.dp),
                        color = lunaColors.cycleCardBg,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = "После подключения здесь появится текущая фаза цикла, эмоции, физические ощущения и уведомления о начале месячных.",
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.padding(18.dp),
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PartnerDashboardCard(
    ownerName: String,
    cycleDay: Int,
    cycleLength: Int,
    phaseName: String,
    phaseHint: String,
    daysUntilNextPeriod: Int,
    nextPeriodLabel: String,
    moods: List<MoodOption>,
    symptoms: List<SymptomOption>,
    note: String,
    hasPeriodStartAlert: Boolean,
    isPreview: Boolean,
) {
    val lunaColors = LocalLunaColors.current
    Card(
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("partner_dashboard_card"),
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Favorite,
                    contentDescription = null,
                    tint = lunaColors.brightPeriodPink,
                )
                Column {
                    Text(
                        text = if (isPreview) "Так видит партнёр ($ownerName)" else ownerName,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = phaseName,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }

            if (hasPeriodStartAlert) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = lunaColors.periodCardBg,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = "Отмечено начало менструации — самое время для заботы и тепла.",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = lunaColors.brightPeriodPink,
                        modifier = Modifier.padding(12.dp),
                    )
                }
            }

            if (cycleDay > 0) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = lunaColors.cycleCardBg,
                        modifier = Modifier.weight(1f),
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Text("День цикла", style = MaterialTheme.typography.labelMedium)
                            Text(
                                text = "$cycleDay из $cycleLength",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                    }
                    if (daysUntilNextPeriod >= 0) {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = lunaColors.fertileCardBg,
                            modifier = Modifier.weight(1f),
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Text("До менструации", style = MaterialTheme.typography.labelMedium)
                                Text(
                                    text = if (daysUntilNextPeriod == 0) "Сегодня" else formatDaysCountRu(daysUntilNextPeriod),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                )
                                if (nextPeriodLabel.isNotBlank()) {
                                    Text(nextPeriodLabel, style = MaterialTheme.typography.labelMedium)
                                }
                            }
                        }
                    }
                }
            }

            Text(text = "Эмоции и ощущения сегодня", style = MaterialTheme.typography.titleMedium)
            if (moods.isEmpty() && symptoms.isEmpty() && note.isBlank()) {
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
                if (note.isNotBlank()) {
                    Text(
                        text = "Сообщение: «$note»",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium,
                    )
                }
            }

            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceVariant,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    text = "Совет заботы: $phaseHint",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(12.dp),
                )
            }
        }
    }
}

@Composable
fun SettingSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(text = title, style = MaterialTheme.typography.titleMedium)
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.testTag(testTag),
        )
    }
}

private fun copyText(context: Context, text: String) {
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
    clipboard?.setPrimaryClip(ClipData.newPlainText("Код пары Луна", text))
}

private fun shareInvite(
    context: Context,
    serverUrl: String,
    pairCode: String,
    ownerName: String,
) {
    val text = "Привет! Приглашаю тебя подключиться ко мне в приложении «Луна» ($ownerName).\n" +
        "Код пары: $pairCode\n" +
        (if (serverUrl.isNotBlank()) "Адрес сервера: $serverUrl" else "")
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_TEXT, text.trim())
    }
    try {
        context.startActivity(Intent.createChooser(intent, "Пригласить партнёра"))
    } catch (_: ActivityNotFoundException) {
        copyText(context, text.trim())
    }
}
