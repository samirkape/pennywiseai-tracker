package com.spendly.tracker.presentation.report

import com.spendly.tracker.data.database.entity.TransactionEntity
import com.spendly.tracker.data.database.entity.TransactionSplitEntity
import com.spendly.tracker.data.database.entity.TransactionType
import com.spendly.tracker.data.database.entity.TransactionWithSplits
import com.spendly.tracker.domain.usecase.RefundAdjustments
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.YearMonth

class ReportCashFlowTest {
    private val month = YearMonth.of(2026, 12)

    @Test
    fun balancesEachCurrencyAndKeepsLinkedRefundsOutOfRecordedIncome() {
        val purchase = row(1, 100, TransactionType.CREDIT).copy(
            splits = listOf(
                TransactionSplitEntity(transactionId = 1, category = "Food", amount = 60.toBigDecimal()),
                TransactionSplitEntity(transactionId = 1, category = "Travel", amount = 40.toBigDecimal()),
            ),
        )
        val refund = row(2, 25, TransactionType.INCOME).let {
            it.copy(transaction = it.transaction.copy(refundOfTransactionId = 1))
        }
        val net = RefundAdjustments.netWithSplits(
            listOf(purchase, refund, row(3, 60, TransactionType.INCOME), row(4, 40, TransactionType.TRANSFER),
                row(5, 20, TransactionType.INCOME, currency = "USD")),
            mapOf(1L to 25.toBigDecimal()),
        )
        val (rupees, dollars) = buildReportCashFlow(ReportPeriod.month(month), net).currencies

        assertEquals(60.toBigDecimal(), rupees.income)
        assertEquals(0, 75.toBigDecimal().compareTo(rupees.spending.total))
        assertEquals(0, 15.toBigDecimal().compareTo(rupees.aboveIncome))
        assertEquals(0, 45.toBigDecimal().compareTo(net.first().cashFlowContribution("INR", "Food")))
        assertEquals(20.toBigDecimal(), dollars.incomeLessSpending)
    }

    @Test
    fun groupsEveryCategoryBeyondTheFirstFiveWithoutDroppingSpending() {
        val categories = (9 downTo 3).map { CategorySpending("Category $it", it.toBigDecimal()) }
        val total = categories.sumOf { it.amount }
        val branches = CurrencyCashFlow(total, CurrencySpending("INR", total, categories)).branches()

        assertEquals(6, branches.size)
        assertNull(branches.last().name)
        assertEquals(categories.drop(5), branches.last().categories)
        assertEquals(total, branches.sumOf { it.amount })
    }

    private fun row(id: Long, amount: Int, type: TransactionType, currency: String = "INR") =
        TransactionWithSplits(
            transaction = TransactionEntity(
                id = id,
                amount = amount.toBigDecimal(),
                merchantName = "Example",
                category = "Food",
                transactionType = type,
                dateTime = month.atDay(1).atStartOfDay(),
                transactionHash = id.toString(),
                currency = currency,
            ),
            splits = emptyList(),
        )
}
