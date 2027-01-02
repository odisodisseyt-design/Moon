package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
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
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CalendarToday
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import android.app.DatePickerDialog
import com.example.R
import com.example.domain.calculator.CycleCalculator
import com.example.domain.calculator.PeriodInterval
import com.example.domain.model.CycleDate
import com.example.domain.model.CycleSettings
import com.example.domain.model.UserRole
import com.example.domain.model.formatDaysCountRu
import com.example.ui.theme.LocalLunaColors

private data class PastCycleDraft(
    val id: Long,
    val startEpochDay: Long,
    val periodLengthDays: Int,
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun OnboardingScreen(
    onComplete: (
        role: UserRole,
        cycleLength: Int,
        periodLength: Int,
        lastStartEpoch: Long,
        ownerName: String,
        initialPairCode: String,
    ) -> Unit,
    modifier: Modifier = Modifier,
    onCompleteWithHistory: ((
        role: UserRole,
        cycleLength: Int,
        periodLength: Int,
        lastStartEpoch: Long,
        ownerName: String,
        initialPairCode: String,
        pastPeriods: List<PeriodInterval>,
    ) -> Unit)? = null,
) {
    val context = LocalContext.current
    val lunaColors = LocalLunaColors.current
    val today = remember { CycleDate.today() }

    var selectedRole by remember { mutableStateOf<UserRole?>(null) }
    var ownerName by remember { mutableStateOf("Любимая") }
    var pairCodeDraft by remember { mutableStateOf("") }
    var cycleLength by remember { mutableIntStateOf(CycleSettings.DEFAULT_CYCLE_LENGTH) }
    var periodLength by remember { mutableIntStateOf(CycleSettings.DEFAULT_PERIOD_LENGTH) }
    var lastStartEpochDay by remember { mutableLongStateOf(today.minusDays(22).toEpochDay()) }
    var nextDraftId by remember { mutableLongStateOf(1L) }
    val pastCycles = remember { mutableStateListOf<PastCycleDraft>() }

    val combinedIntervals = remember(pastCycles.toList(), lastStartEpochDay, periodLength) {
        val current = PeriodInterval(
            startEpochDay = lastStartEpochDay,
            endEpochDay = lastStartEpochDay + (periodLength.coerceIn(2, 10) - 1),
        )
        val past = pastCycles.map { draft ->
            PeriodInterval(
                startEpochDay = draft.startEpochDay,
                endEpochDay = draft.startEpochDay + (draft.periodLengthDays.coerceIn(2, 10) - 1),
            )
        }
        (past + current).distinctBy { it.startEpochDay }.sortedBy { it.startEpochDay }
    }

    val previewSummary = remember(cycleLength, periodLength, lastStartEpochDay, combinedIntervals) {
        CycleCalculator.calculateSummary(
            settings = CycleSettings(cycleLength, periodLength, lastStartEpochDay),
            confirmedIntervals = combinedIntervals,
            today = today,
        )
    }

    fun showDatePickerFor(initialEpoch: Long, maxEpoch: Long, onPicked: (Long) -> Unit) {
        val safeInitialEpoch = minOf(initialEpoch, maxEpoch)
        val initial = CycleDate.fromEpochDay(safeInitialEpoch)
        val dialog = DatePickerDialog(
            context,
            { _, year, monthZeroBased, dayOfMonth ->
                val picked = CycleDate(year, monthZeroBased + 1, dayOfMonth).toEpochDay()
                onPicked(minOf(picked, maxEpoch))
            },
            initial.year,
            initial.month - 1,
            initial.day,
        )
        dialog.datePicker.maxDate = maxEpoch * 86_400_000L + 43_200_000L
        dialog.show()
    }

    BackHandler(enabled = selectedRole != null) {
        selectedRole = null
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
        AnimatedContent(
            targetState = selectedRole,
            transitionSpec = { fadeIn() togetherWith fadeOut() },
            label = "onboarding_role_step",
        ) { roleStep ->
            Column(
                modifier = Modifier
                    .widthIn(max = 600.dp)
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 24.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                when (roleStep) {
                    null -> {
                        Spacer(modifier = Modifier.height(24.dp))
                        Box(
                            modifier = Modifier
                                .size(64.dp)
                                .clip(CircleShape)
                                .background(lunaColors.activePillBg)
                                .align(Alignment.CenterHorizontally),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Favorite,
                                contentDescription = null,
                                tint = lunaColors.brightPeriodPink,
                                modifier = Modifier.size(32.dp),
                            )
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Луна",
                            style = MaterialTheme.typography.headlineSmall,
                            color = lunaColors.brightPeriodPink,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Text(
                            text = stringResource(R.string.onboarding_who_are_you),
                            style = MaterialTheme.typography.displaySmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onBackground,
                            textAlign = TextAlign.Center,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("onboarding_role_chooser_title"),
                        )
                        Text(
                            text = stringResource(R.string.onboarding_who_subtitle),
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Spacer(modifier = Modifier.height(8.dp))

                        RoleChoiceCard(
                            title = UserRole.OWNER.titleRu,
                            subtitle = stringResource(R.string.role_owner_subtitle),
                            icon = Icons.Rounded.AutoAwesome,
                            containerColor = lunaColors.periodCardBg,
                            accentColor = lunaColors.brightPeriodPink,
                            onClick = { selectedRole = UserRole.OWNER },
                            testTag = "onboarding_role_owner",
                        )

                        RoleChoiceCard(
                            title = UserRole.PARTNER.titleRu,
                            subtitle = stringResource(R.string.role_partner_subtitle),
                            icon = Icons.Rounded.Favorite,
                            containerColor = lunaColors.cycleCardBg,
                            accentColor = lunaColors.cycleHeadingColor,
                            onClick = { selectedRole = UserRole.PARTNER },
                            testTag = "onboarding_role_partner",
                        )

                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "Роль всегда можно изменить позже в настройках.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }

                    UserRole.OWNER -> {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            IconButton(
                                onClick = { selectedRole = null },
                                modifier = Modifier.testTag("onboarding_back_to_role"),
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                    contentDescription = stringResource(R.string.cd_back),
                                )
                            }
                            Text(
                                text = "Настройка для себя",
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                            )
                        }

                        Text(
                            text = "Укажите пару параметров — «Луна» сама рассчитает цикл, овуляцию и прогнозы.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )

                        Card(
                            shape = RoundedCornerShape(24.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        ) {
                            Column(
                                modifier = Modifier.padding(18.dp),
                                verticalArrangement = Arrangement.spacedBy(16.dp),
                            ) {
                                OutlinedTextField(
                                    value = ownerName,
                                    onValueChange = { ownerName = it.take(30) },
                                    label = { Text("Ваше имя для партнёра") },
                                    singleLine = true,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("onboarding_name_input"),
                                )

                                StepperRow(
                                    title = "Длительность цикла",
                                    subtitle = "Обычно от 21 до 35 дней",
                                    valueText = formatDaysCountRu(cycleLength),
                                    onDecrement = {
                                        if (cycleLength > CycleSettings.MIN_CYCLE_LENGTH) {
                                            cycleLength--
                                            val maxAllowedPeriod = minOf(CycleSettings.MAX_PERIOD_LENGTH, cycleLength - 7)
                                            if (periodLength > maxAllowedPeriod) {
                                                periodLength = maxAllowedPeriod
                                            }
                                        }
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

                        // Необязательный ввод прошлых циклов для мгновенного индивидуального анализа
                        Card(
                            shape = RoundedCornerShape(24.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            modifier = Modifier.testTag("onboarding_past_cycles_card"),
                        ) {
                            Column(
                                modifier = Modifier.padding(18.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Text(
                                    text = "Прошлые циклы (по желанию)",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                )
                                Text(
                                    text = "Укажите 1–6 прошлых дат начала — с последней датой «Луна» сразу рассчитает индивидуальную длину, разброс и достоверность.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )

                                val hasInvalidPastCycleSpacing = remember(pastCycles.toList(), lastStartEpochDay) {
                                    if (pastCycles.isEmpty()) {
                                        false
                                    } else {
                                        val sortedStarts = (pastCycles.map { it.startEpochDay } + lastStartEpochDay).sorted()
                                        val hasLatePast = pastCycles.any { it.startEpochDay > lastStartEpochDay - 15L }
                                        val hasTooClose = sortedStarts.zipWithNext().any { (a, b) -> b - a < 15L }
                                        hasLatePast || hasTooClose
                                    }
                                }
                                if (hasInvalidPastCycleSpacing) {
                                    Text(
                                        text = "Проверьте даты: интервал между началами циклов должен быть минимум 15 дней, и прошлые циклы должны быть раньше последнего начала.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.error,
                                        modifier = Modifier.testTag("onboarding_past_cycle_warning"),
                                    )
                                }

                                pastCycles.forEachIndexed { idx, draft ->
                                    val draftDate = CycleDate.fromEpochDay(draft.startEpochDay)
                                    Surface(
                                        shape = RoundedCornerShape(16.dp),
                                        color = lunaColors.cycleCardBg,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("onboarding_past_cycle_item_$idx"),
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                            verticalArrangement = Arrangement.spacedBy(4.dp),
                                        ) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically,
                                            ) {
                                                Box(
                                                    modifier = Modifier
                                                        .clip(RoundedCornerShape(10.dp))
                                                        .clickable {
                                                            showDatePickerFor(
                                                                initialEpoch = draft.startEpochDay,
                                                                maxEpoch = lastStartEpochDay - 15L,
                                                            ) { picked ->
                                                                pastCycles[idx] = draft.copy(startEpochDay = picked)
                                                            }
                                                        }
                                                        .padding(horizontal = 6.dp, vertical = 14.dp)
                                                        .testTag("onboarding_past_cycle_date_$idx"),
                                                    contentAlignment = Alignment.CenterStart,
                                                ) {
                                                    Text(
                                                        text = "Цикл ${idx + 1} · ${draftDate.formatShortRu()}",
                                                        style = MaterialTheme.typography.labelLarge,
                                                        fontWeight = FontWeight.SemiBold,
                                                    )
                                                }
                                                Row(verticalAlignment = Alignment.CenterVertically) {
                                                    IconButton(
                                                        onClick = {
                                                            pastCycles[idx] = draft.copy(startEpochDay = draft.startEpochDay - 1L)
                                                        },
                                                        modifier = Modifier.testTag("onboarding_past_cycle_minus_$idx"),
                                                    ) {
                                                        Icon(Icons.Rounded.Remove, contentDescription = "Раньше на день")
                                                    }
                                                    IconButton(
                                                        onClick = {
                                                            if (draft.startEpochDay + 1L < lastStartEpochDay - 14L) {
                                                                pastCycles[idx] = draft.copy(startEpochDay = draft.startEpochDay + 1L)
                                                            }
                                                        },
                                                        modifier = Modifier.testTag("onboarding_past_cycle_plus_$idx"),
                                                    ) {
                                                        Icon(Icons.Rounded.Add, contentDescription = "Позже на день")
                                                    }
                                                    IconButton(
                                                        onClick = { pastCycles.removeAt(idx) },
                                                        modifier = Modifier.testTag("onboarding_past_cycle_remove_$idx"),
                                                    ) {
                                                        Icon(
                                                            imageVector = Icons.Rounded.DeleteOutline,
                                                            contentDescription = "Удалить цикл",
                                                            tint = MaterialTheme.colorScheme.error,
                                                        )
                                                    }
                                                }
                                            }
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically,
                                            ) {
                                                Text(
                                                    text = "Длительность: ${formatDaysCountRu(draft.periodLengthDays)}",
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                )
                                                Row(verticalAlignment = Alignment.CenterVertically) {
                                                    IconButton(
                                                        onClick = {
                                                            if (draft.periodLengthDays > CycleSettings.MIN_PERIOD_LENGTH) {
                                                                pastCycles[idx] = draft.copy(periodLengthDays = draft.periodLengthDays - 1)
                                                            }
                                                        },
                                                        modifier = Modifier.testTag("onboarding_past_len_minus_$idx"),
                                                    ) {
                                                        Icon(Icons.Rounded.Remove, contentDescription = "Меньше дней")
                                                    }
                                                    IconButton(
                                                        onClick = {
                                                            if (draft.periodLengthDays < CycleSettings.MAX_PERIOD_LENGTH) {
                                                                pastCycles[idx] = draft.copy(periodLengthDays = draft.periodLengthDays + 1)
                                                            }
                                                        },
                                                        modifier = Modifier.testTag("onboarding_past_len_plus_$idx"),
                                                    ) {
                                                        Icon(Icons.Rounded.Add, contentDescription = "Больше дней")
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }

                                if (pastCycles.size < 6) {
                                    OutlinedButton(
                                        onClick = {
                                            val earliest = minOf(
                                                lastStartEpochDay,
                                                pastCycles.minOfOrNull { it.startEpochDay } ?: lastStartEpochDay,
                                            )
                                            val suggestedStart = earliest - cycleLength.toLong()
                                            pastCycles.add(
                                                PastCycleDraft(
                                                    id = nextDraftId++,
                                                    startEpochDay = suggestedStart,
                                                    periodLengthDays = periodLength,
                                                )
                                            )
                                        },
                                        shape = RoundedCornerShape(18.dp),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(48.dp)
                                            .testTag("onboarding_add_past_cycle_button"),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.CalendarToday,
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp),
                                        )
                                        Spacer(modifier = Modifier.size(8.dp))
                                        Text(
                                            if (pastCycles.isEmpty()) "Добавить прошлый цикл" else "Добавить ещё цикл (${pastCycles.size}/6)"
                                        )
                                    }
                                }
                            }
                        }

                        Surface(
                            shape = RoundedCornerShape(22.dp),
                            color = lunaColors.periodCardBg,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("onboarding_preview_card"),
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Text(
                                    text = if (previewSummary.analyzedCyclesCount > 0) {
                                        "Индивидуальный расчёт (${previewSummary.analyzedCyclesCount} ц. · достоверность: ${previewSummary.confidence.titleRu})"
                                    } else {
                                        "Автоматический расчёт"
                                    },
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                                Text(
                                    text = "Длина цикла: ${formatDaysCountRu(previewSummary.cycleLength)} · Овуляция ~ ${previewSummary.ovulationEarliestDayInCycle}–${previewSummary.ovulationLatestDayInCycle} дн.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold,
                                )
                                Text(
                                    text = "Следующая менструация: ${previewSummary.nextPeriodDate.formatShortRu()} (±${previewSummary.periodUncertaintyDays} дн.)",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }

                        Button(
                            onClick = {
                                val pastIntervals = pastCycles
                                    .map { draft ->
                                        PeriodInterval(
                                            startEpochDay = draft.startEpochDay,
                                            endEpochDay = draft.startEpochDay + (draft.periodLengthDays.coerceIn(2, 10) - 1),
                                        )
                                    }
                                    .sortedBy { it.startEpochDay }
                                if (onCompleteWithHistory != null) {
                                    onCompleteWithHistory(
                                        UserRole.OWNER,
                                        cycleLength,
                                        periodLength,
                                        lastStartEpochDay,
                                        ownerName,
                                        "",
                                        pastIntervals,
                                    )
                                } else {
                                    onComplete(
                                        UserRole.OWNER,
                                        cycleLength,
                                        periodLength,
                                        lastStartEpochDay,
                                        ownerName,
                                        "",
                                    )
                                }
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
                    }

                    UserRole.PARTNER -> {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            IconButton(
                                onClick = { selectedRole = null },
                                modifier = Modifier.testTag("onboarding_back_to_role"),
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                    contentDescription = stringResource(R.string.cd_back),
                                )
                            }
                            Text(
                                text = "Вход для партнёра",
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                            )
                        }

                        Text(
                            text = "Только важное: фаза цикла, настроение, уведомления о начале месячных и короткие советы заботы.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )

                        Card(
                            shape = RoundedCornerShape(24.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        ) {
                            Column(
                                modifier = Modifier.padding(18.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Text(
                                    text = "Код пары",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                )
                                Text(
                                    text = "Если код уже есть — введите его сейчас. Можно подключиться и позже на главном экране.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                OutlinedTextField(
                                    value = pairCodeDraft,
                                    onValueChange = { raw ->
                                        pairCodeDraft = raw.uppercase()
                                            .filter { it.isLetterOrDigit() || it == '_' || it == '-' }
                                            .take(16)
                                    },
                                    label = { Text("Код от девушки") },
                                    placeholder = { Text("Например: LUNA72") },
                                    singleLine = true,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("onboarding_partner_code_input"),
                                )
                            }
                        }

                        Button(
                            onClick = {
                                onComplete(
                                    UserRole.PARTNER,
                                    CycleSettings.DEFAULT_CYCLE_LENGTH,
                                    CycleSettings.DEFAULT_PERIOD_LENGTH,
                                    lastStartEpochDay,
                                    ownerName,
                                    pairCodeDraft,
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
                                text = if (pairCodeDraft.isNotBlank()) "Подключиться и начать" else "Продолжить без кода",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }
}

@Composable
private fun RoleChoiceCard(
    title: String,
    subtitle: String,
    icon: ImageVector,
    containerColor: androidx.compose.ui.graphics.Color,
    accentColor: androidx.compose.ui.graphics.Color,
    onClick: () -> Unit,
    testTag: String,
) {
    Surface(
        shape = RoundedCornerShape(26.dp),
        color = containerColor,
        tonalElevation = 2.dp,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(26.dp))
            .border(
                width = 1.dp,
                color = accentColor.copy(alpha = 0.22f),
                shape = RoundedCornerShape(26.dp),
            )
            .clickable(onClick = onClick)
            .testTag(testTag),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 22.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(54.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.85f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = accentColor,
                    modifier = Modifier.size(28.dp),
                )
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onBackground,
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                contentDescription = null,
                tint = accentColor,
                modifier = Modifier.size(22.dp),
            )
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
