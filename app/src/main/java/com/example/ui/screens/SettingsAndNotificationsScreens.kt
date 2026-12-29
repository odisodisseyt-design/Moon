package com.example.ui.screens

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.example.BuildConfig
import com.example.R
import com.example.data.remote.GitHubDomainPolicy
import com.example.domain.model.AppThemeMode
import com.example.domain.model.CycleDate
import com.example.domain.model.CycleSettings
import com.example.domain.model.formatDaysCountRu
import com.example.notifications.LunaNotificationHelper
import com.example.ui.LunaUiState
import com.example.ui.theme.LocalLunaColors
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun SettingsScreen(
    uiState: LunaUiState,
    onBack: () -> Unit,
    onUpdateCycleSettings: (cycleLength: Int, periodLength: Int, lastStartEpochDay: Long) -> Unit,
    onUpdateThemeMode: (AppThemeMode) -> Unit,
    onSetSilentUpdates: (Boolean) -> Unit,
    onCheckUpdates: () -> Unit,
    onDismissUpdate: () -> Unit,
    onDownloadUpdate: () -> Unit,
    modifier: Modifier = Modifier,
) {
    BackHandler(onBack = onBack)

    val context = LocalContext.current
    val lunaColors = LocalLunaColors.current
    val prefs = uiState.preferences

    var cycleLengthDraft by remember(prefs.cycleSettings.cycleLength) {
        mutableIntStateOf(prefs.cycleSettings.cycleLength)
    }
    var periodLengthDraft by remember(prefs.cycleSettings.periodLength) {
        mutableIntStateOf(prefs.cycleSettings.periodLength)
    }
    var lastStartDraft by remember(prefs.cycleSettings.lastPeriodStartEpochDay) {
        mutableLongStateOf(prefs.cycleSettings.lastPeriodStartEpochDay)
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
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier.testTag("settings_back_button"),
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = stringResource(R.string.cd_back),
                    )
                }
                Text(
                    text = "Настройки",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                )
            }

            // Параметры цикла
            Card(
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    Text(
                        text = "Параметры цикла",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                    )
                    StepperRow(
                        title = "Длительность цикла",
                        subtitle = "От 21 до 40 дней",
                        valueText = formatDaysCountRu(cycleLengthDraft),
                        onDecrement = {
                            if (cycleLengthDraft > CycleSettings.MIN_CYCLE_LENGTH) {
                                cycleLengthDraft--
                                onUpdateCycleSettings(cycleLengthDraft, periodLengthDraft, lastStartDraft)
                            }
                        },
                        onIncrement = {
                            if (cycleLengthDraft < CycleSettings.MAX_CYCLE_LENGTH) {
                                cycleLengthDraft++
                                onUpdateCycleSettings(cycleLengthDraft, periodLengthDraft, lastStartDraft)
                            }
                        },
                        minusTag = "settings_cycle_minus",
                        plusTag = "settings_cycle_plus",
                    )
                    StepperRow(
                        title = "Длительность месячных",
                        subtitle = "От 2 до 10 дней",
                        valueText = formatDaysCountRu(periodLengthDraft),
                        onDecrement = {
                            if (periodLengthDraft > CycleSettings.MIN_PERIOD_LENGTH) {
                                periodLengthDraft--
                                onUpdateCycleSettings(cycleLengthDraft, periodLengthDraft, lastStartDraft)
                            }
                        },
                        onIncrement = {
                            val maxP = minOf(CycleSettings.MAX_PERIOD_LENGTH, cycleLengthDraft - 7)
                            if (periodLengthDraft < maxP) {
                                periodLengthDraft++
                                onUpdateCycleSettings(cycleLengthDraft, periodLengthDraft, lastStartDraft)
                            }
                        },
                        minusTag = "settings_period_minus",
                        plusTag = "settings_period_plus",
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("Последнее начало", style = MaterialTheme.typography.titleMedium)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(
                                onClick = {
                                    lastStartDraft -= 1L
                                    onUpdateCycleSettings(cycleLengthDraft, periodLengthDraft, lastStartDraft)
                                },
                                modifier = Modifier.testTag("settings_date_minus"),
                            ) {
                                Icon(Icons.Rounded.Remove, contentDescription = "Раньше на день")
                            }
                            Text(
                                text = CycleDate.fromEpochDay(lastStartDraft).formatShortRu(),
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Bold,
                            )
                            IconButton(
                                onClick = {
                                    if (lastStartDraft < CycleDate.today().toEpochDay()) {
                                        lastStartDraft += 1L
                                        onUpdateCycleSettings(cycleLengthDraft, periodLengthDraft, lastStartDraft)
                                    }
                                },
                                modifier = Modifier.testTag("settings_date_plus"),
                            ) {
                                Icon(Icons.Rounded.Add, contentDescription = "Позже на день")
                            }
                        }
                    }
                }
            }

            // Тема оформления
            Card(
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(
                        text = "Тема оформления",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        AppThemeMode.entries.forEach { mode ->
                            FilterChip(
                                selected = prefs.themeMode == mode,
                                onClick = { onUpdateThemeMode(mode) },
                                label = { Text(mode.titleRu) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = lunaColors.activePillBg,
                                    selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("theme_chip_${mode.name.lowercase()}"),
                            )
                        }
                    }
                }
            }

            // Карточка обновлений с GitHub (совместима с Creator Program — без REQUEST_INSTALL_PACKAGES)
            Card(
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                modifier = Modifier.testTag("settings_updates_card"),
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
                        Text(
                            text = "Обновления",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            text = "v${BuildConfig.VERSION_NAME}",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }

                    SettingSwitchRow(
                        title = "Бесшумные обновления",
                        subtitle = "Фоновая проверка релизов GitHub каждые 12 часов",
                        checked = prefs.silentUpdatesEnabled,
                        onCheckedChange = onSetSilentUpdates,
                        testTag = "settings_silent_updates_switch",
                    )

                    val lastCheckedText = if (prefs.lastUpdateCheckWallMs > 0L) {
                        val fmt = SimpleDateFormat("dd.MM.yyyy HH:mm", Locale("ru"))
                        "Последняя проверка: ${fmt.format(Date(prefs.lastUpdateCheckWallMs))}"
                    } else {
                        "Проверка ещё не выполнялась"
                    }
                    Text(
                        text = lastCheckedText,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )

                    if (uiState.hasAvailableUpdate) {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = lunaColors.periodCardBg,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Text(
                                    text = "Доступна версия ${prefs.availableVersionTag}",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = lunaColors.brightPeriodPink,
                                )
                                if (prefs.availableReleaseNotes.isNotBlank()) {
                                    Text(
                                        text = prefs.availableReleaseNotes,
                                        style = MaterialTheme.typography.bodyMedium,
                                    )
                                }
                                if (uiState.transient.isDownloadingUpdate) {
                                    LinearProgressIndicator(
                                        progress = { (uiState.transient.updateDownloadProgress / 100f).coerceIn(0f, 1f) },
                                        modifier = Modifier.fillMaxWidth(),
                                    )
                                    Text(
                                        text = "Скачивание: ${uiState.transient.updateDownloadProgress}%",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                Button(
                                    onClick = onDownloadUpdate,
                                    enabled = !uiState.transient.isDownloadingUpdate,
                                    colors = ButtonDefaults.buttonColors(containerColor = lunaColors.brightPeriodPink),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("settings_download_update_button"),
                                ) {
                                    Text(if (uiState.transient.isDownloadingUpdate) "Скачивание..." else "Установить обновление")
                                }port android.Manifest
import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.example.BuildConfig
import com.example.R
import com.example.data.remote.GitHubDomainPolicy
import com.example.domain.model.AppThemeMode
import com.example.domain.model.CycleDate
import com.example.domain.model.CycleSettings
import com.example.domain.model.formatDaysCountRu
import com.example.notifications.LunaNotificationHelper
import com.example.ui.LunaUiState
import com.example.ui.theme.LocalLunaColors
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun SettingsScreen(
    uiState: LunaUiState,
    onBack: () -> Unit,
    onUpdateCycleSettings: (cycleLength: Int, periodLength: Int, lastStartEpochDay: Long) -> Unit,
    onUpdateThemeMode: (AppThemeMode) -> Unit,
    onSetSilentUpdates: (Boolean) -> Unit,
    onCheckUpdates: () -> Unit,
    onDismissUpdate: () -> Unit,
    onDownloadUpdate: () -> Unit,
    modifier: Modifier = Modifier,
) {
    BackHandler(onBack = onBack)

    val context = LocalContext.current
    val lunaColors = LocalLunaColors.current
    val prefs = uiState.preferences

    var cycleLengthDraft by remember(prefs.cycleSettings.cycleLength) {
        mutableIntStateOf(prefs.cycleSettings.cycleLength)
    }
    var periodLengthDraft by remember(prefs.cycleSettings.periodLength) {
        mutableIntStateOf(prefs.cycleSettings.periodLength)
    }
    var lastStartDraft by remember(prefs.cycleSettings.lastPeriodStartEpochDay) {
        mutableLongStateOf(prefs.cycleSettings.lastPeriodStartEpochDay)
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
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier.testTag("settings_back_button"),
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = stringResource(R.string.cd_back),
                    )
                }
                Text(
                    text = "Настройки",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                )
            }

            // Параметры цикла
            Card(
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    Text(
                        text = "Параметры цикла",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                    )
                    StepperRow(
                        title = "Длительность цикла",
                        subtitle = "От 21 до 40 дней",
                        valueText = formatDaysCountRu(cycleLengthDraft),
                        onDecrement = {
                            if (cycleLengthDraft > CycleSettings.MIN_CYCLE_LENGTH) {
                                cycleLengthDraft--
                                onUpdateCycleSettings(cycleLengthDraft, periodLengthDraft, lastStartDraft)
                            }
                        },
                        onIncrement = {
                            if (cycleLengthDraft < CycleSettings.MAX_CYCLE_LENGTH) {
                                cycleLengthDraft++
                                onUpdateCycleSettings(cycleLengthDraft, periodLengthDraft, lastStartDraft)
                            }
                        },
                        minusTag = "settings_cycle_minus",
                        plusTag = "settings_cycle_plus",
                    )
                    StepperRow(
                        title = "Длительность месячных",
                        subtitle = "От 2 до 10 дней",
                        valueText = formatDaysCountRu(periodLengthDraft),
                        onDecrement = {
                            if (periodLengthDraft > CycleSettings.MIN_PERIOD_LENGTH) {
                                periodLengthDraft--
                                onUpdateCycleSettings(cycleLengthDraft, periodLengthDraft, lastStartDraft)
                            }
                        },
                        onIncrement = {
                            val maxP = minOf(CycleSettings.MAX_PERIOD_LENGTH, cycleLengthDraft - 7)
                            if (periodLengthDraft < maxP) {
                                periodLengthDraft++
                                onUpdateCycleSettings(cycleLengthDraft, periodLengthDraft, lastStartDraft)
                            }
                        },
                        minusTag = "settings_period_minus",
                        plusTag = "settings_period_plus",
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("Последнее начало", style = MaterialTheme.typography.titleMedium)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(
                                onClick = {
                                    lastStartDraft -= 1L
                                    onUpdateCycleSettings(cycleLengthDraft, periodLengthDraft, lastStartDraft)
                                },
                                modifier = Modifier.testTag("settings_date_minus"),
                            ) {
                                Icon(Icons.Rounded.Remove, contentDescription = "Раньше на день")
                            }
                            Text(
                                text = CycleDate.fromEpochDay(lastStartDraft).formatShortRu(),
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Bold,
                            )
                            IconButton(
                                onClick = {
                                    if (lastStartDraft < CycleDate.today().toEpochDay()) {
                                        lastStartDraft += 1L
                                        onUpdateCycleSettings(cycleLengthDraft, periodLengthDraft, lastStartDraft)
                                    }
                                },
                                modifier = Modifier.testTag("settings_date_plus"),
                            ) {
                                Icon(Icons.Rounded.Add, contentDescription = "Позже на день")
                            }
                        }
                    }
                }
            }

            // Тема оформления
            Card(
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(
                        text = "Тема оформления",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        AppThemeMode.entries.forEach { mode ->
                            FilterChip(
                                selected = prefs.themeMode == mode,
                                onClick = { onUpdateThemeMode(mode) },
                                label = { Text(mode.titleRu) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = lunaColors.activePillBg,
                                    selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("theme_chip_${mode.name.lowercase()}"),
                            )
                        }
                    }
                }
            }

            // Карточка обновлений с GitHub (совместима с Creator Program — без REQUEST_INSTALL_PACKAGES)
            Card(
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                modifier = Modifier.testTag("settings_updates_card"),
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
                        Text(
                            text = "Обновления",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            text = "v${BuildConfig.VERSION_NAME}",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }

                    SettingSwitchRow(
                        title = "Бесшумные обновления",
                        subtitle = "Фоновая проверка релизов GitHub каждые 12 часов",
                        checked = prefs.silentUpdatesEnabled,
                        onCheckedChange = onSetSilentUpdates,
                        testTag = "settings_silent_updates_switch",
                    )

                    val lastCheckedText = if (prefs.lastUpdateCheckWallMs > 0L) {
                        val fmt = SimpleDateFormat("dd.MM.yyyy HH:mm", Locale("ru"))
                        "Последняя проверка: ${fmt.format(Date(prefs.lastUpdateCheckWallMs))}"
                    } else {
                        "Проверка ещё не выполнялась"
                    }
                    Text(
                        text = lastCheckedText,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )

                    if (uiState.hasAvailableUpdate) {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = lunaColors.periodCardBg,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Text(
                                    text = "Доступна версия ${prefs.availableVersionTag}",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = lunaColors.brightPeriodPink,
                                )
                                if (prefs.availableReleaseNotes.isNotBlank()) {
                                    Text(
                                        text = prefs.availableReleaseNotes,
                                        style = MaterialTheme.typography.bodyMedium,
                                    )
                                }
                                if (uiState.transient.isDownloadingUpdate) {
                                    LinearProgressIndicator(
                                        progress = { (uiState.transient.updateDownloadProgress / 100f).coerceIn(0f, 1f) },
                                        modifier = Modifier.fillMaxWidth(),
                                    )
                                    Text(
                                        text = "Скачивание: ${uiState.transient.updateDownloadProgress}%",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                Button(
                                    onClick = onDownloadUpdate,
                                    enabled = !uiState.transient.isDownloadingUpdate,
                                    colors = ButtonDefaults.buttonColors(containerColor = lunaColors.brightPeriodPink),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("settings_download_update_button"),
                                ) {
                                    Text(if (uiState.transient.isDownloadingUpdate) "Скачивание..." else "Установить обновление")
                                }
                            }
                        }
                    }

                    if (uiState.transient.updateStatusMessage.isNotBlank()) {
                        Text(
                            text = uiState.transient.updateStatusMessage,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }

                    OutlinedButton(
                        onClick = onCheckUpdates,
                        enabled = !uiState.transient.isCheckingUpdates,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("settings_check_updates_button"),
                    ) {
                        if (uiState.transient.isCheckingUpdates) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                        } else {
                            Text("Проверить обновления")
                        }
                    }
                }
            }

            // Фирменный подвал POWERED BY ARGO
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 12.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = buildAnnotatedString {
                        append(stringResource(R.string.powered_by_prefix))
                        withStyle(SpanStyle(color = lunaColors.argoAccent, fontWeight = FontWeight.Bold)) {
                            append(stringResource(R.string.powered_by_brand))
                        }
                    },
                    style = MaterialTheme.typography.labelLarge,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.testTag("settings_powered_by_argo"),
                )
                Text(
                    text = "Луна · версия ${BuildConfig.VERSION_NAME}",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
fun NotificationsScreen(
    uiState: LunaUiState,
    onBack: () -> Unit,
    onUpdateNotifications: (
        notifyBeforePeriod: Boolean,
        notifyBeforeDays: Int,
        notifyOnPeriodDay: Boolean,
        notifyOnOvulation: Boolean,
        notifyPartnerAlerts: Boolean,
        hour: Int,
        minute: Int,
    ) -> Unit,
    onSendTestNotification: () -> Unit,
    modifier: Modifier = Modifier,
) {
    BackHandler(onBack = onBack)

    val context = LocalContext.current
    val lunaColors = LocalLunaColors.current
    val prefs = uiState.preferences

    var hasPermission by remember {
        mutableStateOf(LunaNotificationHelper.hasNotificationPermission(context))
    }
    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasPermission = granted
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
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier.testTag("notifications_back_button"),
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = stringResource(R.string.cd_back),
                    )
                }
                Text(
                    text = "Уведомления",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                )
            }

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !hasPermission) {
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = lunaColors.periodCardBg,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text(
                            text = "Разрешите отправку уведомлений",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            text = "Чтобы приложение вовремя напоминало о начале менструации по графику или событиях партнёра.",
                            style = MaterialTheme.typography.bodyMedium,
                        )
                        Button(
                            onClick = { permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS) },
                            colors = ButtonDefaults.buttonColors(containerColor = lunaColors.brightPeriodPink),
                            modifier = Modifier.testTag("notifications_request_permission_button"),
                        ) {
                            Text("Разрешить уведомления")
                        }
                    }
                }
            }

            Card(
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    SettingSwitchRow(
                        title = "Напоминание заранее",
                        subtitle = "Например: «По графику завтра начнётся менструация»",
                        checked = prefs.notifyBeforePeriod,
                        onCheckedChange = {
                            onUpdateNotifications(
                                it,
                                prefs.notifyBeforeDays,
                                prefs.notifyOnPeriodDay,
                                prefs.notifyOnOvulation,
                                prefs.notifyPartnerAlerts,
                                prefs.notificationHour,
                                prefs.notificationMinute,
                            )
                        },
                        testTag = "notify_before_period_switch",
                    )

                    if (prefs.notifyBeforePeriod) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            listOf(1, 2, 3).forEach { days ->
                                FilterChip(
                                    selected = prefs.notifyBeforeDays == days,
                                    onClick = {
                                        onUpdateNotifications(
                                            prefs.notifyBeforePeriod,
                                            days,
                                            prefs.notifyOnPeriodDay,
                                            prefs.notifyOnOvulation,
                                            prefs.notifyPartnerAlerts,
                                            prefs.notificationHour,
                                            prefs.notificationMinute,
                                        )
                                    },
                                    label = { Text("За ${formatDaysCountRu(days)}") },
                                    modifier = Modifier.testTag("notify_days_chip_$days"),
                                )
                            }
                        }
                    }

                    SettingSwitchRow(
                        title = "В день начала по графику",
                        subtitle = "Напоминание отметить начало менструации",
                        checked = prefs.notifyOnPeriodDay,
                        onCheckedChange = {
                            onUpdateNotifications(
                                prefs.notifyBeforePeriod,
                                prefs.notifyBeforeDays,
                                it,
                                prefs.notifyOnOvulation,
                                prefs.notifyPartnerAlerts,
                                prefs.notificationHour,
                                prefs.notificationMinute,
                            )
                        },
                        testTag = "notify_period_day_switch",
                    )

                    SettingSwitchRow(
                        title = "День овуляции",
                        subtitle = "Уведомлять о расчётной дате овуляции",
                        checked = prefs.notifyOnOvulation,
                        onCheckedChange = {
                            onUpdateNotifications(
                                prefs.notifyBeforePeriod,
                                prefs.notifyBeforeDays,
                                prefs.notifyOnPeriodDay,
                                it,
                                prefs.notifyPartnerAlerts,
                                prefs.notificationHour,
                                prefs.notificationMinute,
                            )
                        },
                        testTag = "notify_ovulation_switch",
                    )

                    SettingSwitchRow(
                        title = "События партнёра",
                        subtitle = "Уведомление на устройстве партнёра при начале месячных",
                        checked = prefs.notifyPartnerAlerts,
                        onCheckedChange = {
                            onUpdateNotifications(
                                prefs.notifyBeforePeriod,
                                prefs.notifyBeforeDays,
                                prefs.notifyOnPeriodDay,
                                prefs.notifyOnOvulation,
                                it,
                                prefs.notificationHour,
                                prefs.notificationMinute,
                            )
                        },
                        testTag = "notify_partner_alerts_switch",
                    )
                }
            }

            OutlinedButton(
                onClick = {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !hasPermission) {
                        permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    } else {
                        onSendTestNotification()
                    }
                },
                shape = RoundedCornerShape(22.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("notifications_test_button"),
            ) {
                Icon(Icons.Rounded.NotificationsActive, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.size(8.dp))
                Text("Проверить уведомление сейчас")
            }
        }
    }
}
