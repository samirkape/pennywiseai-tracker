package com.spendly.tracker.presentation.report

import android.content.Context
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.text.TextUtils
import androidx.core.os.ConfigurationCompat
import com.spendly.tracker.R
import com.spendly.tracker.utils.CurrencyFormatter
import java.io.IOException
import java.text.NumberFormat
import java.util.Locale

internal fun writeMonthlyReportPdf(context: Context, uri: Uri, report: MonthlyReport) {
    val locale = ConfigurationCompat.getLocales(context.resources.configuration)[0] ?: Locale.getDefault()
    val period = report.period
    val periodType = context.getString(
        if (period.kind == ReportPeriodKind.CalendarMonth) R.string.report_calendar_month else R.string.report_pay_period
    )
    val percentFormat = NumberFormat.getPercentInstance(locale)
    val smallShare = context.getString(R.string.report_small_share, percentFormat.format(SMALL_CATEGORY_FRACTION))

    val document = PdfDocument()
    try {
        val pdf = ReportPdfPage(document)
        pdf.text("Spendly", size = 12f, bold = true, color = ReportPdfPage.ACCENT)
        pdf.text(context.getString(R.string.report_title), size = 30f, bold = true)
        pdf.text(period.label(locale, includeYear = true), size = 17f, bold = true)
        val count = context.resources.getQuantityString(
            R.plurals.report_transaction_count, report.transactionCount, report.transactionCount,
        )
        pdf.text("$periodType · $count", color = ReportPdfPage.MUTED)
        pdf.gap(14)
        if (report.filters.accounts.isNotEmpty()) {
            val unlinked = context.getString(R.string.report_unlinked_account)
            pdf.text(context.getString(R.string.report_filter_accounts), bold = true, keepWithNext = true)
            for (account in report.filters.accounts.sorted()) {
                pdf.text(accountLabel(account, unlinked))
            }
        }
        if (report.filters.categories.isNotEmpty()) {
            pdf.text(context.getString(R.string.report_filter_categories), bold = true, keepWithNext = true)
            for (category in report.filters.categories.sorted()) {
                pdf.text(category)
            }
        }
        for (entry in report.spending) {
            pdf.gap(16)
            pdf.total(
                context.getString(R.string.report_spending_by_currency, entry.currency),
                CurrencyFormatter.formatCurrency(entry.total, entry.currency),
            )
            for (category in entry.categories) {
                val amount = CurrencyFormatter.formatCurrency(category.amount, entry.currency)
                val fraction = category.fractionOf(entry.total)
                pdf.category(
                    category.name,
                    context.getString(
                        R.string.report_pdf_category_amount,
                        amount,
                        category.shareLabel(entry.total, percentFormat, smallShare),
                    ),
                    fraction,
                )
            }
        }
        pdf.finish()

        val stream = context.contentResolver.openOutputStream(uri, "wt")
            ?: throw IOException("Unable to open report document")
        stream.use(document::writeTo)
    } finally {
        document.close()
    }
}

private class ReportPdfPage(private val document: PdfDocument) {
    private var number = 0
    private var y = MARGIN
    private var page = startPage()
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)

    fun gap(points: Int) {
        y += points
    }

    fun text(
        value: String,
        size: Float = 12f,
        bold: Boolean = false,
        keepWithNext: Boolean = false,
        color: Int = INK,
    ) {
        val layout = layout(value, size, bold, color)
        ensureSpace(layout.height + if (keepWithNext) 28 else 0)
        drawText(layout, MARGIN, y)
        y += layout.height + 9
    }

    fun total(label: String, amount: String) {
        val labelLayout = layout(label, 12f, true, ACCENT, CONTENT_WIDTH - 32)
        val amountLayout = layout(amount, 27f, true, INK, CONTENT_WIDTH - 32)
        val height = labelLayout.height + amountLayout.height + 38
        ensureSpace(height + 36)
        roundedRect(MARGIN, y, CONTENT_WIDTH, height, 10f, PANEL)
        drawText(labelLayout, MARGIN + 16, y + 16)
        drawText(amountLayout, MARGIN + 16, y + 22 + labelLayout.height)
        y += height + 16
    }

    fun category(name: String, value: String, fraction: Float) {
        val valueWidth = CONTENT_WIDTH * 2 / 5
        val nameLayout = layout(name, 12f, true, INK, CONTENT_WIDTH - valueWidth - 8)
        val valueLayout = layout(value, 11f, false, MUTED, valueWidth, Layout.Alignment.ALIGN_OPPOSITE)
        val height = maxOf(nameLayout.height, valueLayout.height)
        ensureSpace(height + 23)
        drawText(nameLayout, MARGIN, y)
        drawText(valueLayout, MARGIN + CONTENT_WIDTH - valueWidth, y)
        y += height + 6
        roundedRect(MARGIN, y, CONTENT_WIDTH, 4, 2f, PANEL)
        val barWidth = (CONTENT_WIDTH * fraction).toInt()
        if (barWidth > 0) roundedRect(MARGIN, y, barWidth, 4, 2f, ACCENT)
        y += 13
    }

    private fun layout(
        value: String,
        size: Float,
        bold: Boolean,
        color: Int,
        width: Int = CONTENT_WIDTH,
        alignment: Layout.Alignment = Layout.Alignment.ALIGN_NORMAL,
    ): StaticLayout {
        val paint = TextPaint(TextPaint.ANTI_ALIAS_FLAG).apply {
            this.color = color
            textSize = size
            typeface = if (bold) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
        }
        return StaticLayout.Builder.obtain(value, 0, value.length, paint, width)
            .setAlignment(alignment)
            .setEllipsize(TextUtils.TruncateAt.END)
            .setMaxLines(8)
            .setIncludePad(false)
            .build()

    }

    private fun ensureSpace(needed: Int) {
        if (y + needed > HEIGHT - MARGIN - 22) {
            finish()
            page = startPage()
        }
    }

    private fun drawText(layout: StaticLayout, x: Int, top: Int) {
        page.canvas.apply {
            save()
            translate(x.toFloat(), top.toFloat())
            layout.draw(this)
            restore()
        }
    }

    private fun roundedRect(x: Int, top: Int, width: Int, height: Int, radius: Float, color: Int) {
        fill.color = color
        page.canvas.drawRoundRect(
            x.toFloat(), top.toFloat(), (x + width).toFloat(), (top + height).toFloat(), radius, radius, fill,
        )
    }

    fun finish() {
        val footer = layout(number.toString(), 10f, false, MUTED, alignment = Layout.Alignment.ALIGN_OPPOSITE)
        drawText(footer, MARGIN, HEIGHT - MARGIN)
        document.finishPage(page)
    }

    private fun startPage(): PdfDocument.Page {
        y = MARGIN
        return document.startPage(PdfDocument.PageInfo.Builder(WIDTH, HEIGHT, ++number).create())
    }

    companion object {
        private const val WIDTH = 595
        private const val HEIGHT = 842
        private const val MARGIN = 42
        private const val CONTENT_WIDTH = WIDTH - MARGIN * 2
        private val PANEL = Color.rgb(232, 240, 250)
        private val INK = Color.rgb(22, 37, 56)
        val ACCENT = Color.rgb(26, 84, 143)
        val MUTED = Color.rgb(71, 87, 105)
    }
}
