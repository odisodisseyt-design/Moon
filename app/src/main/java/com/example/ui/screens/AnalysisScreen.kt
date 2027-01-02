package com.example.ui.screens

import android.content.ActivityNotFoundException
import android.content.Intent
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
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.domain.model.CycleRegularity
import com.example.domain.model.PredictionConfidence
import com.example.domain.model.formatDaysCountRu
import com.example.ui.LunaUiState
import com.example.ui.theme.LocalLunaColors
import com.example.util.CyclePdfReportExporter
import java.util.Locale

@Composable
fun AnalysisScreen(
    uiState: LunaUiState,
    onBuildReport: () -> String = { "" },
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val lunaColors = LocalLunaColors.current
    val analytics = uiState.analytics
    val summary = uiState.summary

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
                    text = "Анализ цикла",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                )
                IconButton(
                    onClick = {
                        val report = onBuildReport()
                        if (report.isNotBlank()) {
                            val intent = Intent(Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(Intent.EXTRA_TEXT, report)
                            }
                            try {
                                context.startActivity(Intent.createChooser(intent, "Отправить отчёт о цикле"))
                            } catch (_: ActivityNotFoundException) {
                                // Нет доступного приложения для отправки текста
                            }
                        }
                    },
                    modifier = Modifier.testTag("analysis_share_report_button"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Share,
                        contentDescription = "Поделиться отчётом цикла",
                        tint = lunaColors.brightPeriodPink,
                    )
                }
            }

            val predictionsSuppressed = analytics.trackingMode.predictionsSuppressed
            val insights = uiState.insights

            if (insights.medicalAlerts.isNotEmpty()) {
                MedicalAlertsCard(
                    alerts = insights.medicalAlerts,
                    disclaimerRu = insights.disclaimerRu,
                )
            }

            if (predictionsSuppressed) {
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = lunaColors.cycleCardBg,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("analysis_mode_banner"),
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = "Режим: ${analytics.trackingMode.titleRu}",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = lunaColors.cycleHeadingColor,
                        )
                        Text(
                            text = analytics.trackingMode.descriptionRu,
                            style = MaterialTheme.typography.bodyMedium,
                        )
                        Text(
                            text = analytics.limitationNoteRu,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Surface(
                        shape = RoundedCornerShape(22.dp),
                        color = lunaColors.cycleCardBg,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("analysis_avg_cycle_card"),
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Text("Средний цикл", style = MaterialTheme.typography.labelLarge)
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = formatDaysCountRu(analytics.weightedCycleLength),
                                style = MaterialTheme.typography.headlineSmall,
                                fontWeight = FontWeight.Bold,
                            )
                            if (analytics.analyzedCyclesCount > 0) {
                                Text(
                                    text = "По ${analytics.analyzedCyclesCount} посл. циклам",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                    Surface(
                        shape = RoundedCornerShape(22.dp),
                        color = lunaColors.periodCardBg,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("analysis_avg_period_card"),
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Text("Длительность", style = MaterialTheme.typography.labelLarge)
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = formatDaysCountRu(analytics.averagePeriodLength),
                                style = MaterialTheme.typography.headlineSmall,
                                fontWeight = FontWeight.Bold,
                                color = lunaColors.brightPeriodPink,
                            )
                        }
                    }
                }

                // Показатель достоверности прогноза и ограничения
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = when (analytics.confidence) {
                        PredictionConfidence.HIGH -> lunaColors.ovulationContainer
                        PredictionConfidence.MEDIUM -> lunaColors.fertileCardBg
                        PredictionConfidence.LOW -> lunaColors.periodCardBg
                        PredictionConfidence.NOT_APPLICABLE -> MaterialTheme.colorScheme.surfaceVariant
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("analysis_confidence_card"),
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = "Достоверность прогноза: ${analytics.confidence.titleRu}",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                        )
                        if (analytics.confidenceReasonRu.isNotBlank()) {
                            Text(
                                text = analytics.confidenceReasonRu,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        if (summary.periodUncertaintyDays > 0) {
                            Text(
                                text = "Погрешность даты начала: ±${summary.periodUncertaintyDays} дн. (${summary.nextPeriodEarliestDate.formatDayMonthRu()}–${summary.nextPeriodLatestDate.formatDayMonthRu()})",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                        if (analytics.hasTrendShift && analytics.trendDescriptionRu.isNotBlank()) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.8f),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text(
                                    text = analytics.trendDescriptionRu,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.padding(10.dp),
                                )
                            }
                        }
                        Text(
                            text = analytics.limitationNoteRu,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }

                // Индекс регулярности цикла
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = when (analytics.regularity) {
                        CycleRegularity.REGULAR -> lunaColors.ovulationContainer
                        CycleRegularity.MODERATE -> lunaColors.fertileCardBg
                        CycleRegularity.IRREGULAR -> lunaColors.periodCardBg
                        CycleRegularity.INSUFFICIENT -> MaterialTheme.colorScheme.surface
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("analysis_regularity_card"),
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = "Регулярность: ${analytics.regularity.titleRu}",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            text = analytics.regularity.descriptionRu,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        if (analytics.minCycleLength != null && analytics.maxCycleLength != null) {
                            val variationPart = analytics.cycleVariationDays?.let { " · разброс ${formatDaysCountRu(it)}" }.orEmpty()
                            Text(
                                text = "Диапазон: ${analytics.minCycleLength}–${analytics.maxCycleLength} дн.$variationPart",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                    }
                }

                // Текущая расчётная структура цикла
                Card(
                    shape = RoundedCornerShape(24.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text(
                            text = "Структура вашего цикла",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            text = "Менструация: 1–${summary.periodLength} дн. · Овуляция ~ ${summary.ovulationEarliestDayInCycle}–${summary.ovulationLatestDayInCycle} дн. · Фертильное окно (с неопределённостью): ${summary.fertileEarliestDayInCycle}–${summary.fertileLatestDayInCycle} дн.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        val safeLen = summary.cycleLength.coerceAtLeast(1)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(14.dp)
                                .clip(RoundedCornerShape(8.dp)),
                            horizontalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            val periodDays = summary.periodLength.coerceAtLeast(0)
                            val preOvulationDays = ((summary.fertileStartDayInCycle - 1) - summary.periodLength).coerceAtLeast(0)
                            val fertileDays = (summary.fertileEndDayInCycle - summary.fertileStartDayInCycle + 1).coerceAtLeast(0)
                            val lutealDays = (safeLen - summary.fertileEndDayInCycle).coerceAtLeast(0)

                            if (periodDays > 0) {
                                Box(modifier = Modifier.weight(periodDays.toFloat() / safeLen).fillMaxSize().background(lunaColors.brightPeriodPink))
                            }
                            if (preOvulationDays > 0) {
                                Box(modifier = Modifier.weight(preOvulationDays.toFloat() / safeLen).fillMaxSize().background(lunaColors.cycleCardBg))
                            }
                            if (fertileDays > 0) {
                                Box(modifier = Modifier.weight(fertileDays.toFloat() / safeLen).fillMaxSize().background(lunaColors.ovulationAccent))
                            }
                            if (lutealDays > 0) {
                                Box(modifier = Modifier.weight(lutealDays.toFloat() / safeLen).fillMaxSize().background(lunaColors.fertileCardBg))
                            }
                        }
                    }
                }

                // Прогноз на ближайшие 3 цикла
                Card(
                    shape = RoundedCornerShape(24.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("analysis_forecast_card"),
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.CalendarMonth,
                                contentDescription = null,
                                tint = lunaColors.brightPeriodPink,
                                modifier = Modifier.size(20.dp),
                            )
                            Text(
                                text = "Прогноз на 3 цикла вперёд",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                        if (summary.periodUncertaintyDays > 0) {
                            Text(
                                text = "Ожидаемый диапазон неопределённости: ±${summary.periodUncertaintyDays} дн. (пересчитывается после каждой новой записи).",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }

                        analytics.upcomingForecast.forEach { item ->
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Column {
                                        Text(
                                            text = "${item.periodStartDate.formatDayMonthRu()} — ${item.periodEndDate.formatDayMonthRu()}",
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.SemiBold,
                                        )
                                        Text(
                                            text = "Овуляция ~ ${item.ovulationDate.formatDayMonthRu()}",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = lunaColors.ovulationAccent,
                                        )
                                    }
                                    Text(
                                        text = "Цикл +${item.cycleIndex}",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                    }
                }
                // Динамика циклов за 6–12 циклов и ретроспективная точность прогнозов
                CycleTrendChartCard(trendPoints = insights.trendPoints)
                ForecastAccuracyCard(accuracy = insights.forecastAccuracy)
                SymptomPatternsCard(patterns = insights.symptomPatterns)
                insights.painTrend?.let { PainTrendCard(painTrend = it) }
            }

            // История записанных циклов
            if (analytics.history.isNotEmpty()) {
                Card(
                    shape = RoundedCornerShape(24.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("analysis_history_card"),
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text(
                            text = "История циклов",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                        )
                        analytics.history.forEach { entry ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column {
                                    Text(
                                        text = "${entry.startDate.formatShortRu()} — ${entry.endDate.formatShortRu()}",
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.Medium,
                                    )
                                    Text(
                                        text = "Длительность: ${formatDaysCountRu(entry.periodLengthDays)}",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                entry.cycleLengthDays?.let { gap ->
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = lunaColors.cycleCardBg,
                                    ) {
                                        Text(
                                            text = "${formatDaysCountRu(gap)}",
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.Bold,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Средние показатели воды и сна
            if (analytics.averageWaterGlasses != null || analytics.averageSleepHours != null) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    analytics.averageWaterGlasses?.let { avgW ->
                        Surface(
                            shape = RoundedCornerShape(20.dp),
                            color = lunaColors.cycleCardBg,
                            modifier = Modifier.weight(1f),
                        ) {
                            Column(modifier = Modifier.padding(14.dp)) {
                                Text("Вода в среднем", style = MaterialTheme.typography.labelMedium)
                                Text(
                                    text = String.format(Locale("ru"), "%.1f ст./день", avgW),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                )
                            }
                        }
                    }
                    analytics.averageSleepHours?.let { avgS ->
                        Surface(
                            shape = RoundedCornerShape(20.dp),
                            color = lunaColors.fertileCardBg,
                            modifier = Modifier.weight(1f),
                        ) {
                            Column(modifier = Modifier.padding(14.dp)) {
                                Text("Сон в среднем", style = MaterialTheme.typography.labelMedium)
                                Text(
                                    text = String.format(Locale("ru"), "%.1f ч/сутки", avgS),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                )
                            }
                        }
                    }
                }
            }

            // Статистика настроения и ощущений
            Card(
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text(
                        text = "Частые эмоции и ощущения",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = "Дней с заметками: ${analytics.totalLoggedDays} · Записанных циклов: ${analytics.recordedCyclesCount}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )

                    if (analytics.topMoods.isEmpty() && analytics.topSymptoms.isEmpty()) {
                        Text(
                            text = "Отмечайте самочувствие кнопкой «+», и здесь появится наглядная динамика.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    } else {
                        val maxCount = maxOf(
                            analytics.topMoods.maxOfOrNull { it.second } ?: 1,
                            analytics.topSymptoms.maxOfOrNull { it.second } ?: 1,
                        ).coerceAtLeast(1)

                        analytics.topMoods.forEach { (mood, count) ->
                            StatBarRow(
                                label = mood.titleRu,
                                count = count,
                                progress = count.toFloat() / maxCount,
                                barColor = lunaColors.brightPeriodPink,
                            )
                        }
                        analytics.topSymptoms.forEach { (sym, count) ->
                            StatBarRow(
                                label = sym.titleRu,
                                count = count,
                                progress = count.toFloat() / maxCount,
                                barColor = lunaColors.ovulationAccent,
                            )
                        }
                    }
                }
            }

            Button(
                onClick = {
                    CyclePdfReportExporter.exportAndShare(
                        context = context,
                        summary = summary,
                        analytics = analytics,
                        insights = insights,
                    )
                },
                shape = RoundedCornerShape(22.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = lunaColors.brightPeriodPink,
                    contentColor = lunaColors.onBrightPeriodPink,
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("analysis_export_pdf_button"),
            ) {
                Icon(Icons.Rounded.PictureAsPdf, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.size(8.dp))
                Text("PDF-отчёт для гинеколога")
            }

            OutlinedButton(
                onClick = {
                    val report = onBuildReport()
                    if (report.isNotBlank()) {
                        val intent = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(Intent.EXTRA_TEXT, report)
                        }
                        try {
                            context.startActivity(Intent.createChooser(intent, "Отправить отчёт о цикле"))
                        } catch (_: ActivityNotFoundException) {
                            // Нет доступного приложения для отправки текста
                        }
                    }
                },
                shape = RoundedCornerShape(22.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp),
            ) {
                Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.size(8.dp))
                Text("Выгрузить текстовый отчёт")
            }

            Surface(
                shape = RoundedCornerShape(22.dp),
                color = MaterialTheme.colorScheme.surfaceVariant,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("analysis_medical_note_card"),
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = "Научные ориентиры и ограничения",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = "По данным FIGO 2018, NCBI Endotext, Office on Women's Health, Mayo Clinic и NHS: у взрослых нормальная частота цикла составляет 24–38 дней (часто упоминается 21–35), кровотечение длится до 7–8 дней, а лютеиновая фаза относительно стабильна (~12–15 дней), тогда как фолликулярная фаза задаёт большую часть вариативности.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = "Регулярным считается цикл с разбросом не более 7–9 дней. При циклах короче 21 или длиннее 38 дней, разбросе от 10 дней, кровотечении дольше 8 дней, межменструальных выделениях или сильной боли рекомендуется консультация врача.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = "Календарный прогноз строится детерминированным алгоритмом только как справочный ориентир: он не подтверждает факт овуляции и не является надёжным методом предотвращения беременности.",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}

@Composable
private fun StatBarRow(
    label: String,
    count: Int,
    progress: Float,
    barColor: androidx.compose.ui.graphics.Color,
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(text = label, style = MaterialTheme.typography.bodyMedium)
            Text(
                text = "$count",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
            )
        }
        LinearProgressIndicator(
            progress = { progress.coerceIn(0f, 1f) },
            color = barColor,
            trackColor = MaterialTheme.colorScheme.surfaceVariant,
            modifier = Modifier
                .fillMaxWidth()
                .height(8.dp)
                .clip(RoundedCornerShape(4.dp)),
        )
    }
}
