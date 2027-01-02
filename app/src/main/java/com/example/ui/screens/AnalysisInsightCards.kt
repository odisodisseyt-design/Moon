package com.example.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoGraph
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.HealthAndSafety
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.TrendingUp
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.domain.calculator.CycleAlertSeverity
import com.example.domain.calculator.CycleMedicalAlert
import com.example.domain.calculator.CycleTrendPoint
import com.example.domain.calculator.ForecastAccuracySummary
import com.example.domain.calculator.PainTrendSummary
import com.example.domain.calculator.SymptomPatternInsight
import com.example.ui.theme.LocalLunaColors
import java.util.Locale

@Composable
fun MedicalAlertsCard(
    alerts: List<CycleMedicalAlert>,
    disclaimerRu: String,
    modifier: Modifier = Modifier,
) {
    if (alerts.isEmpty()) return
    val lunaColors = LocalLunaColors.current

    Card(
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        modifier = modifier
            .fillMaxWidth()
            .testTag("analysis_medical_alerts_card"),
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
                    imageVector = Icons.Rounded.HealthAndSafety,
                    contentDescription = null,
                    tint = lunaColors.brightPeriodPink,
                    modifier = Modifier.size(20.dp),
                )
                Text(
                    text = "На что стоит обратить внимание",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                )
            }

            alerts.forEach { alert ->
                val bg = when (alert.severity) {
                    CycleAlertSeverity.URGENT -> MaterialTheme.colorScheme.errorContainer
                    CycleAlertSeverity.ATTENTION -> lunaColors.periodCardBg
                    CycleAlertSeverity.INFO -> lunaColors.cycleCardBg
                }
                val titleColor = when (alert.severity) {
                    CycleAlertSeverity.URGENT -> MaterialTheme.colorScheme.onErrorContainer
                    CycleAlertSeverity.ATTENTION -> lunaColors.brightPeriodPink
                    CycleAlertSeverity.INFO -> lunaColors.cycleHeadingColor
                }
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = bg,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("medical_alert_${alert.id}"),
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text(
                            text = alert.titleRu,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = titleColor,
                        )
                        Text(
                            text = alert.descriptionRu,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = alert.actionAdviceRu,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            Text(
                text = disclaimerRu,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
fun CycleTrendChartCard(
    trendPoints: List<CycleTrendPoint>,
    modifier: Modifier = Modifier,
) {
    val completed = remember(trendPoints) { trendPoints.filter { it.cycleLengthDays != null } }
    if (completed.size < 2) return

    val lunaColors = LocalLunaColors.current
    var selectedRange by remember { mutableIntStateOf(6) }
    val shownPoints = if (selectedRange == 12) completed.takeLast(12) else completed.takeLast(6)

    Card(
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        modifier = modifier
            .fillMaxWidth()
            .testTag("analysis_trend_chart_card"),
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
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AutoGraph,
                        contentDescription = null,
                        tint = lunaColors.cycleHeadingColor,
                        modifier = Modifier.size(20.dp),
                    )
                    Text(
                        text = "Динамика циклов",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                    )
                }
                if (completed.size >= 7) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(6, 12).forEach { count ->
                            FilterChip(
                                selected = selectedRange == count,
                                onClick = { selectedRange = count },
                                label = { Text("$count ц.") },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = lunaColors.activePillBg,
                                ),
                                modifier = Modifier
                                    .defaultMinSize(minHeight = 48.dp)
                                    .testTag("analysis_chart_range_$count"),
                            )
                        }
                    }
                }
            }

            val maxLen = maxOf(42, shownPoints.maxOfNotNull { it.cycleLengthDays } ?: 42)
            val normalColor = lunaColors.cycleHeadingColor
            val alertColor = lunaColors.brightPeriodPink
            val periodBarColor = lunaColors.ovulationAccent
            val refLineColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)
            val refBandColor = lunaColors.ovulationContainer.copy(alpha = 0.35f)

            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(148.dp)
                    .padding(top = 6.dp),
            ) {
                val topY = 8f
                val chartH = size.height - 16f
                val yForDays = { days: Int ->
                    val ratio = (days.toFloat() / maxLen.toFloat()).coerceIn(0f, 1f)
                    topY + chartH * (1f - ratio)
                }

                // Ориентирная зона FIGO 2018 (24–38 дн.)
                val bandTop = yForDays(38)
                val bandBottom = yForDays(24)
                drawRect(
                    color = refBandColor,
                    topLeft = Offset(0f, bandTop),
                    size = Size(size.width, (bandBottom - bandTop).coerceAtLeast(1f)),
                )
                val dashEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 8f), 0f)
                drawLine(
                    color = refLineColor,
                    start = Offset(0f, bandTop),
                    end = Offset(size.width, bandTop),
                    strokeWidth = 1.5f,
                    pathEffect = dashEffect,
                )
                drawLine(
                    color = refLineColor,
                    start = Offset(0f, bandBottom),
                    end = Offset(size.width, bandBottom),
                    strokeWidth = 1.5f,
                    pathEffect = dashEffect,
                )

                val slotW = size.width / shownPoints.size.coerceAtLeast(1)
                val barW = (slotW * 0.58f).coerceAtMost(34.dp.toPx())

                shownPoints.forEachIndexed { idx, pt ->
                    val days = pt.cycleLengthDays ?: return@forEachIndexed
                    val x = idx * slotW + (slotW - barW) / 2f
                    val barTop = yForDays(days)
                    val barH = (topY + chartH - barTop).coerceAtLeast(6f)
                    drawRoundRect(
                        color = if (pt.isOutOfRange) alertColor else normalColor,
                        topLeft = Offset(x, barTop),
                        size = Size(barW, barH),
                        cornerRadius = CornerRadius(10f, 10f),
                    )
                    // Нижняя отметка длительности менструации внутри столбца
                    val periodTop = yForDays(pt.periodLengthDays.coerceAtMost(days))
                    val periodH = (topY + chartH - periodTop).coerceAtLeast(4f)
                    drawRoundRect(
                        color = periodBarColor,
                        topLeft = Offset(x, periodTop),
                        size = Size(barW, periodH),
                        cornerRadius = CornerRadius(8f, 8f),
                    )
                }
            }

            val isDenseChart = shownPoints.size > 7
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                shownPoints.forEach { pt ->
                    Column(
                        modifier = Modifier.weight(1f),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(
                            text = "${pt.cycleLengthDays ?: "—"}",
                            style = if (isDenseChart) MaterialTheme.typography.labelSmall else MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            color = if (pt.isOutOfRange) lunaColors.brightPeriodPink else MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = if (isDenseChart) "${pt.startDate.day}/${pt.startDate.month}" else "${pt.startDate.day}.${pt.startDate.month}",
                            style = MaterialTheme.typography.labelSmall,
                            maxLines = 1,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                LegendChip(color = normalColor, label = "Норма 24–38 дн.")
                LegendChip(color = alertColor, label = "Вне ориентира")
                LegendChip(color = periodBarColor, label = "Менстр.")
            }
        }
    }
}

@Composable
private fun LegendChip(color: androidx.compose.ui.graphics.Color, label: String) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Box(
            modifier = Modifier
                .size(10.dp)
                .background(color, RoundedCornerShape(3.dp)),
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
fun ForecastAccuracyCard(
    accuracy: ForecastAccuracySummary,
    modifier: Modifier = Modifier,
) {
    val mae = accuracy.meanAbsErrorDays ?: return
    val lunaColors = LocalLunaColors.current

    Card(
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        modifier = modifier
            .fillMaxWidth()
            .testTag("analysis_accuracy_card"),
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
                    imageVector = Icons.Rounded.CheckCircle,
                    contentDescription = null,
                    tint = lunaColors.ovulationAccent,
                    modifier = Modifier.size(20.dp),
                )
                Text(
                    text = "Точность прошлых прогнозов",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                MetricTile(
                    title = "Ср. отклонение",
                    value = String.format(Locale.forLanguageTag("ru"), "%.1f дн.", mae),
                    bgColor = lunaColors.cycleCardBg,
                    modifier = Modifier.weight(1f),
                )
                MetricTile(
                    title = "Попадание ±2 дн.",
                    value = "${accuracy.withinTwoDaysPercent ?: 0}%",
                    bgColor = lunaColors.ovulationContainer,
                    modifier = Modifier.weight(1f),
                )
                MetricTile(
                    title = "Задержки >3 дн.",
                    value = "${accuracy.delayedCyclesCount}",
                    bgColor = lunaColors.periodCardBg,
                    modifier = Modifier.weight(1f),
                )
            }
            Text(
                text = "Рассчитано ретроспективно по ${accuracy.entries.size} последним циклам (прогноз сравнивался с фактической датой начала без заглядывания вперёд).",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun MetricTile(
    title: String,
    value: String,
    bgColor: androidx.compose.ui.graphics.Color,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = bgColor,
        modifier = modifier,
    ) {
        Column(modifier = Modifier.padding(10.dp)) {
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
fun SymptomPatternsCard(
    patterns: List<SymptomPatternInsight>,
    modifier: Modifier = Modifier,
) {
    if (patterns.isEmpty()) return
    val lunaColors = LocalLunaColors.current

    Card(
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        modifier = modifier
            .fillMaxWidth()
            .testTag("analysis_patterns_card"),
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
                    imageVector = Icons.Rounded.Lightbulb,
                    contentDescription = null,
                    tint = lunaColors.ovulationAccent,
                    modifier = Modifier.size(20.dp),
                )
                Text(
                    text = "Ваши закономерности",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                )
            }
            patterns.forEach { pattern ->
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = lunaColors.fertileCardBg,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = pattern.summaryRu,
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(12.dp),
                    )
                }
            }
            Text(
                text = "Это наблюдение по вашим записям, а не медицинский диагноз.",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
fun PainTrendCard(
    painTrend: PainTrendSummary,
    modifier: Modifier = Modifier,
) {
    val lunaColors = LocalLunaColors.current

    Surface(
        shape = RoundedCornerShape(22.dp),
        color = if (painTrend.isRising) lunaColors.periodCardBg else lunaColors.cycleCardBg,
        modifier = modifier
            .fillMaxWidth()
            .testTag("analysis_pain_trend_card"),
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Icon(
                imageVector = Icons.Rounded.TrendingUp,
                contentDescription = null,
                tint = if (painTrend.isRising) lunaColors.brightPeriodPink else lunaColors.cycleHeadingColor,
                modifier = Modifier.size(22.dp),
            )
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = "Динамика боли между циклами",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = painTrend.summaryRu,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
        }
    }
}

private inline fun <T, R : Comparable<R>> List<T>.maxOfNotNull(selector: (T) -> R?): R? {
    var maxValue: R? = null
    for (element in this) {
        val value = selector(element) ?: continue
        if (maxValue == null || value > maxValue) {
            maxValue = value
        }
    }
    return maxValue
}
