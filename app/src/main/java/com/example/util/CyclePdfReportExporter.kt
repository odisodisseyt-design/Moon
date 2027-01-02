package com.example.util

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import androidx.core.content.FileProvider
import com.example.domain.calculator.CycleAlertSeverity
import com.example.domain.calculator.CycleInsights
import com.example.domain.model.CycleAnalytics
import com.example.domain.model.CycleSummary
import com.example.domain.model.formatDaysCountRu
import java.io.File
import java.io.FileOutputStream
import java.util.Locale

/**
 * Офлайн-генератор PDF-отчёта для гинеколога на базе стандартного android.graphics.pdf.PdfDocument.
 * Не требует сети, Google-сервисов или сторонних библиотек.
 */
object CyclePdfReportExporter {

    private const val PAGE_WIDTH = 595 // A4 pt
    private const val PAGE_HEIGHT = 842
    private const val MARGIN_X = 42f
    private const val MAX_CONTENT_WIDTH = PAGE_WIDTH - MARGIN_X * 2f

    fun exportAndShare(
        context: Context,
        summary: CycleSummary,
        analytics: CycleAnalytics,
        insights: CycleInsights,
    ): Boolean {
        return try {
            val file = generatePdfFile(context, summary, analytics, insights)
            val uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                file,
            )
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = "application/pdf"
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_SUBJECT, "Отчёт цикла «Луна» (${summary.today.formatShortRu()})")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(Intent.createChooser(intent, "Отправить PDF-отчёт для врача"))
            true
        } catch (_: ActivityNotFoundException) {
            false
        } catch (_: Exception) {
            false
        }
    }

    internal sealed interface ReportLine {
        data class Title(val text: String) : ReportLine
        data class Section(val text: String) : ReportLine
        data class Body(val text: String) : ReportLine
        data class Space(val pt: Float) : ReportLine
        data object Divider : ReportLine
        data class Footer(val text: String) : ReportLine
    }

    internal fun buildReportLines(
        summary: CycleSummary,
        analytics: CycleAnalytics,
        insights: CycleInsights,
    ): List<ReportLine> = buildList {
        add(ReportLine.Title("Отчёт о менструальном цикле · Луна"))
        add(ReportLine.Body("Дата формирования: ${summary.today.formatShortRu()}  |  Режим: ${summary.trackingMode.titleRu}"))
        add(ReportLine.Space(10f))

        add(ReportLine.Section("1. Основные показатели"))
        if (summary.isOvulationPredictionAvailable) {
            add(ReportLine.Body("Текущий день цикла: ${summary.cycleDay} из ${summary.cycleLength} (${summary.currentPhase.titleRu})"))
            add(ReportLine.Body("Индивидуальная средняя длина: ${formatDaysCountRu(analytics.averageCycleLength)} (взвешенная: ${formatDaysCountRu(analytics.weightedCycleLength)})"))
            add(ReportLine.Body("Средняя длительность менструации: ${formatDaysCountRu(analytics.averagePeriodLength)}"))
            add(ReportLine.Body("Регулярность: ${analytics.regularity.titleRu}"))
            if (analytics.minCycleLength != null && analytics.maxCycleLength != null) {
                val varText = analytics.cycleVariationDays?.let { " (разброс $it дн.)" }.orEmpty()
                add(ReportLine.Body("Диапазон последних циклов: ${analytics.minCycleLength}–${analytics.maxCycleLength} дн.$varText"))
            }
            add(ReportLine.Body("Прогноз следующей менструации: ${summary.nextPeriodEarliestDate.formatShortRu()} — ${summary.nextPeriodLatestDate.formatShortRu()} (±${summary.periodUncertaintyDays} дн.)"))
            add(ReportLine.Body("Расчётное окно овуляции: ${summary.ovulationEarliestDayInCycle}–${summary.ovulationLatestDayInCycle} дн. цикла"))
            add(ReportLine.Body("Достоверность прогноза: ${summary.confidence.titleRu}. ${summary.confidenceReasonRu}"))
            if (summary.hasTrendShift && summary.trendDescriptionRu.isNotBlank()) {
                add(ReportLine.Body("Тенденция: ${summary.trendDescriptionRu}"))
            }
        } else {
            add(ReportLine.Body(summary.trackingMode.descriptionRu))
            add(ReportLine.Body(summary.limitationNoteRu))
        }
        add(ReportLine.Space(8f))

        if (insights.medicalAlerts.isNotEmpty()) {
            add(ReportLine.Section("2. Наблюдения для обсуждения с врачом"))
            insights.medicalAlerts.forEach { alert ->
                val prefix = when (alert.severity) {
                    CycleAlertSeverity.URGENT -> "[Важно] "
                    CycleAlertSeverity.ATTENTION -> "[Внимание] "
                    CycleAlertSeverity.INFO -> "[Справка] "
                }
                add(ReportLine.Body("$prefix${alert.titleRu}: ${alert.descriptionRu} ${alert.actionAdviceRu}"))
            }
            add(ReportLine.Space(8f))
        }

        if (insights.forecastAccuracy.entries.isNotEmpty()) {
            add(ReportLine.Section("3. Точность прошлых прогнозов"))
            val mae = insights.forecastAccuracy.meanAbsErrorDays?.let {
                String.format(Locale.forLanguageTag("ru"), "%.1f дн.", it)
            } ?: "—"
            val pct = insights.forecastAccuracy.withinTwoDaysPercent?.let { "$it%" } ?: "—"
            add(ReportLine.Body("Среднее отклонение: $mae  |  Попадание в ±2 дня: $pct  |  Задержек (>3 дн.): ${insights.forecastAccuracy.delayedCyclesCount}"))
            add(ReportLine.Space(8f))
        }

        if (insights.symptomPatterns.isNotEmpty()) {
            add(ReportLine.Section("4. Повторяющиеся симптомы по записям"))
            insights.symptomPatterns.forEach { pattern ->
                add(ReportLine.Body("• ${pattern.summaryRu}"))
            }
            add(ReportLine.Space(8f))
        }

        if (insights.painTrend != null) {
            add(ReportLine.Section("5. Интенсивность боли"))
            add(ReportLine.Body(insights.painTrend.summaryRu))
            add(ReportLine.Space(8f))
        }

        if (insights.trendPoints.isNotEmpty()) {
            add(ReportLine.Section("6. История циклов (последние ${insights.trendPoints.size})"))
            insights.trendPoints.reversed().forEach { pt ->
                val cycleLen = pt.cycleLengthDays?.let { "$it дн." } ?: "текущий"
                val painPart = if (pt.maxPainLevel > 0) ", пик боли ${pt.maxPainLevel}/10" else ""
                val flag = if (pt.isOutOfRange) " [вне ориентира 24–38 дн.]" else ""
                add(ReportLine.Body("• ${pt.startDate.formatShortRu()} — менстр. ${pt.periodLengthDays} дн., цикл: $cycleLen$painPart$flag"))
            }
            add(ReportLine.Space(10f))
        }

        add(ReportLine.Divider)
        add(ReportLine.Footer(summary.limitationNoteRu))
        add(ReportLine.Footer(insights.disclaimerRu))
        add(ReportLine.Footer("Источники ориентиров: FIGO 2018, NCBI Endotext, Office on Women's Health, Mayo Clinic, NHS."))
    }

    internal fun generatePdfFile(
        context: Context,
        summary: CycleSummary,
        analytics: CycleAnalytics,
        insights: CycleInsights,
    ): File {
        val reportsDir = File(context.cacheDir, "reports").apply { mkdirs() }
        // Удаляем старые временные отчёты, чтобы не копить файлы в кэше
        reportsDir.listFiles()?.forEach { old ->
            if (old.isFile && old.name.endsWith(".pdf")) old.delete()
        }
        val safeDate = String.format(Locale.US, "%04d-%02d-%02d", summary.today.year, summary.today.month, summary.today.day)
        val outFile = File(reportsDir, "luna_cycle_report_$safeDate.pdf")
        val lines = buildReportLines(summary, analytics, insights)

        val document = PdfDocument()
        try {
            val writer = PdfPageWriter(document)
            lines.forEach { line ->
                when (line) {
                    is ReportLine.Title -> writer.drawTitle(line.text)
                    is ReportLine.Section -> writer.drawSection(line.text)
                    is ReportLine.Body -> writer.drawBody(line.text)
                    is ReportLine.Space -> writer.space(line.pt)
                    ReportLine.Divider -> writer.drawDivider()
                    is ReportLine.Footer -> writer.drawFooter(line.text)
                }
            }
            writer.finishCurrentPage()

            FileOutputStream(outFile).use { stream ->
                document.writeTo(stream)
            }
        } finally {
            document.close()
        }
        return outFile
    }

    private class PdfPageWriter(private val document: PdfDocument) {
        private var pageNumber = 0
        private var page: PdfDocument.Page? = null
        private var canvas: Canvas? = null
        private var y = 52f

        private val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(180, 48, 96)
            textSize = 18f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        private val sectionPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(42, 34, 48)
            textSize = 12.5f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        private val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(58, 52, 64)
            textSize = 10.5f
        }
        private val footerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(112, 102, 118)
            textSize = 8.8f
        }
        private val dividerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(220, 206, 214)
            strokeWidth = 1f
        }

        init {
            startNewPage()
        }

        private fun startNewPage() {
            finishCurrentPage()
            pageNumber++
            val info = PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNumber).create()
            page = document.startPage(info)
            canvas = page?.canvas
            y = 48f
        }

        fun finishCurrentPage() {
            val active = page ?: return
            document.finishPage(active)
            page = null
            canvas = null
        }

        private fun ensureSpace(heightNeeded: Float) {
            if (y + heightNeeded > PAGE_HEIGHT - 44f) {
                startNewPage()
            }
        }

        fun space(amount: Float) {
            y += amount
        }

        fun drawTitle(text: String) {
            ensureSpace(28f)
            canvas?.drawText(text, MARGIN_X, y, titlePaint)
            y += 24f
        }

        fun drawSection(text: String) {
            ensureSpace(22f)
            canvas?.drawText(text, MARGIN_X, y, sectionPaint)
            y += 16f
        }

        fun drawDivider() {
            ensureSpace(14f)
            canvas?.drawLine(MARGIN_X, y, PAGE_WIDTH - MARGIN_X, y, dividerPaint)
            y += 12f
        }

        fun drawBody(text: String) {
            drawWrapped(text, bodyPaint, 14f)
        }

        fun drawFooter(text: String) {
            drawWrapped(text, footerPaint, 11.5f)
        }

        private fun drawWrapped(text: String, paint: Paint, lineHeight: Float) {
            val words = text.split(" ")
            val lineBuilder = StringBuilder()
            for (word in words) {
                val candidate = if (lineBuilder.isEmpty()) word else "$lineBuilder $word"
                if (paint.measureText(candidate) <= MAX_CONTENT_WIDTH) {
                    lineBuilder.clear()
                    lineBuilder.append(candidate)
                } else {
                    if (lineBuilder.isNotEmpty()) {
                        ensureSpace(lineHeight)
                        canvas?.drawText(lineBuilder.toString(), MARGIN_X, y, paint)
                        y += lineHeight
                        lineBuilder.clear()
                    }
                    lineBuilder.append(word)
                }
            }
            if (lineBuilder.isNotEmpty()) {
                ensureSpace(lineHeight)
                canvas?.drawText(lineBuilder.toString(), MARGIN_X, y, paint)
                y += lineHeight
            }
        }
    }
}
