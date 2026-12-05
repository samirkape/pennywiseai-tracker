package com.spendly.tracker.presentation.report

import com.spendly.tracker.data.database.entity.TransactionWithSplits
import com.spendly.tracker.domain.usecase.RefundAdjustments
import com.spendly.tracker.presentation.common.matchesAnalyticsIncomeFilter
import com.spendly.tracker.presentation.common.matchesAnalyticsSpendingFilter
import java.math.BigDecimal

internal data class ReportCashFlow(
    val currencies: List<CurrencyCashFlow>,
    val transactions: List<TransactionWithSplits>,
)

internal data class CurrencyCashFlow(val income: BigDecimal, val spending: CurrencySpending) {
    val aboveIncome: BigDecimal get() = (spending.total - income).max(BigDecimal.ZERO)
    val incomeLessSpending: BigDecimal get() = (income - spending.total).max(BigDecimal.ZERO)

    fun branches(): List<CashFlowBranch> {
        val (leading, small) = spending.categoryGroups()
        val other = leading.drop(5) + small
        return leading.take(5).map { CashFlowBranch(it.name, listOf(it)) } +
            listOfNotNull(other.takeIf { it.isNotEmpty() }?.let { CashFlowBranch(null, it) })
    }
}

internal data class CashFlowBranch(val name: String?, val categories: List<CategorySpending>) {
    val amount: BigDecimal = categories.sumOf { it.amount }
}

internal fun buildReportCashFlow(period: ReportPeriod, rows: List<TransactionWithSplits>): ReportCashFlow {
    val transactions = rows.filter { it.transaction.dateTime.toLocalDate() in period.start..period.endInclusive }
    val income = mutableMapOf<String, BigDecimal>()
    for ((transaction) in transactions) {
        if (transaction.amount.signum() > 0 && transaction.matchesAnalyticsIncomeFilter() &&
            !RefundAdjustments.isLinkedRefund(transaction)
        ) {
            income[transaction.currency] = income.getOrDefault(transaction.currency, BigDecimal.ZERO) + transaction.amount
        }
    }
    val spending = buildMonthlyReport(period, transactions, ReportFilters()).spending.associateBy { it.currency }
    val currencies = (income.keys + spending.keys).sorted().map { currency ->
        val expenses = spending[currency] ?: CurrencySpending(currency, BigDecimal.ZERO, emptyList())
        CurrencyCashFlow(income.getOrDefault(currency, BigDecimal.ZERO), expenses)
    }
    return ReportCashFlow(currencies, transactions)
}

internal fun TransactionWithSplits.cashFlowContribution(currency: String, category: String): BigDecimal {
    if (transaction.currency != currency || !transaction.matchesAnalyticsSpendingFilter() ||
        transaction.amount.signum() <= 0
    ) return BigDecimal.ZERO
    return reportSpendingAllocations().filter { it.name == category }.sumOf { it.amount }
}
