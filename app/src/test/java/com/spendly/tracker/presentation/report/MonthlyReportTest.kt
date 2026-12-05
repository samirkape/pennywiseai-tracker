package com.spendly.tracker.presentation.report

import com.spendly.tracker.data.database.entity.TransactionEntity
import com.spendly.tracker.data.database.entity.TransactionSplitEntity
import com.spendly.tracker.data.database.entity.TransactionType
import com.spendly.tracker.data.database.entity.TransactionWithSplits
import com.spendly.tracker.domain.usecase.RefundAdjustments
import org.junit.Assert.assertEquals
import org.junit.Test
import java.math.BigDecimal
import java.text.NumberFormat
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.YearMonth
import java.util.Locale

class MonthlyReportTest {
    private val month = YearMonth.of(2026, 3)
    private val calendarPeriod = ReportPeriod.month(month)

    @Test
    fun categoryPreviewGroupsAmountsBelowOnePercentWithoutDroppingThem() {
        val main = CategorySpending("Main", BigDecimal("985.5"))
        val threshold = CategorySpending("At threshold", BigDecimal("10"))
        val small = CategorySpending("Small", BigDecimal("4"))
        val other = CategorySpending("Others", BigDecimal("0.5"))
        val spending = CurrencySpending("INR", BigDecimal("1000"), listOf(main, threshold, small, other))

        val (visible, collapsed) = spending.categoryGroups()
        val percent = NumberFormat.getPercentInstance(Locale.US)

        assertEquals(listOf(main, threshold), visible)
        assertEquals(listOf(small, other), collapsed)
        assertEquals(0, BigDecimal("4.5").compareTo(collapsed.sumOf { it.amount }))
        assertEquals("<1%", other.shareLabel(spending.total, percent, "<1%"))
        assertEquals("1%", threshold.shareLabel(spending.total, percent, "<1%"))
    }

    @Test
    fun keepsCurrenciesSeparateAndUsesAnalyticsSpendingRules() {
        val input = listOf(
            row(1, "30", type = TransactionType.CREDIT),
            row(2, "22", currency = "USD"),
            row(3, "300", type = TransactionType.TRANSFER),
            row(4, "400", loanId = 4),
            row(5, "500", type = TransactionType.INVESTMENT),
            row(6, "600", dateTime = month.plusMonths(1).atDay(1).atStartOfDay()),
        )

        val report = buildMonthlyReport(calendarPeriod, input, ReportFilters())

        assertEquals(2, report.transactionCount)
        assertEquals(
            mapOf("INR" to "30".toBigDecimal(), "USD" to "22".toBigDecimal()),
            report.spending.associate { it.currency to it.total },
        )
    }

    @Test
    fun filtersUseOnlySelectedNetSplitAmountsAndGroupAccountSuffixVariants() {
        val card = row(1, "100", accountNumber = "XXXX0001").copy(
            splits = listOf(
                TransactionSplitEntity(transactionId = 1, category = "Food", amount = "40".toBigDecimal()),
                TransactionSplitEntity(transactionId = 1, category = "Shopping", amount = "60".toBigDecimal()),
            ),
        )
        val transactions = RefundAdjustments.netWithSplits(
            listOf(card, row(2, "10", accountNumber = "0001"), row(3, "500", accountNumber = "0002")),
            mapOf(1L to "50".toBigDecimal()),
        )
        val options = buildMonthlyReport(calendarPeriod, transactions, ReportFilters())
        val account = options.accounts.single { accountLabel(it, "") == "Example Bank ••0001" }

        val report = buildMonthlyReport(
            calendarPeriod,
            transactions,
            ReportFilters(accounts = setOf(account), categories = setOf("Food")),
        )

        assertEquals(2, report.accounts.size)
        assertEquals(listOf("Food", "Shopping"), report.categories)
        assertEquals(2, report.transactionCount)
        assertEquals(listOf("Food"), report.spending.single().categories.map { it.name })
        assertEquals(0, BigDecimal("30").compareTo(report.spending.single().total))
    }

    @Test
    fun payPeriodIncludesBothBoundaryDatesAcrossMonths() {
        val start = LocalDate.of(2026, 2, 25)
        val end = LocalDate.of(2026, 3, 24)
        val period = ReportPeriod(ReportPeriodKind.PayPeriod, start, end)
        val transactions = listOf(
            row(1, "100", dateTime = start.atStartOfDay().minusNanos(1)),
            row(2, "3", dateTime = start.atStartOfDay()),
            row(3, "5", dateTime = end.plusDays(1).atStartOfDay().minusNanos(1)),
            row(4, "100", dateTime = end.plusDays(1).atStartOfDay()),
        )

        val report = buildMonthlyReport(period, transactions, ReportFilters())

        assertEquals(period, report.period)
        assertEquals(2, report.transactionCount)
        assertEquals(BigDecimal("8"), report.spending.single().total)
        assertEquals("Spendly-2026-02-25_2026-03-24.pdf", period.suggestedPdfName())
    }

    private fun row(
        id: Long,
        amount: String,
        currency: String = "INR",
        type: TransactionType = TransactionType.EXPENSE,
        loanId: Long? = null,
        accountNumber: String = "0001",
        dateTime: LocalDateTime = month.atEndOfMonth().atTime(23, 59, 59, 900_000_000),
    ) = TransactionWithSplits(
        transaction = TransactionEntity(
            id = id,
            amount = amount.toBigDecimal(),
            merchantName = "Example merchant",
            category = "Food",
            transactionType = type,
            dateTime = dateTime,
            transactionHash = id.toString(),
            currency = currency,
            bankName = "Example Bank",
            accountNumber = accountNumber,
            loanId = loanId,
        ),
        splits = emptyList(),
    )
}
