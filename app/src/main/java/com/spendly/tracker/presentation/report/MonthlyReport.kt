package com.spendly.tracker.presentation.report

import com.spendly.tracker.data.database.entity.TransactionEntity
import com.spendly.tracker.data.database.entity.TransactionWithSplits
import com.spendly.tracker.presentation.common.matchesAnalyticsSpendingFilter
import com.spendly.tracker.utils.DateRangeUtils
import java.math.BigDecimal
import java.math.MathContext
import java.text.NumberFormat
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale

internal data class ReportFilters(
    val accounts: Set<String> = emptySet(),
    val categories: Set<String> = emptySet(),
)

internal data class MonthlyReport(
    val period: ReportPeriod,
    val transactionCount: Int,
    val spending: List<CurrencySpending>,
    val accounts: List<String>,
    val categories: List<String>,
    val filters: ReportFilters,
)

internal data class CurrencySpending(
    val currency: String,
    val total: BigDecimal,
    val categories: List<CategorySpending>,
) {
    fun categoryGroups(): Pair<List<CategorySpending>, List<CategorySpending>> {
        val minimum = total * SMALL_CATEGORY_FRACTION
        val (main, small) = categories.partition { it.amount >= minimum }
        // A long list of equally small categories still gets a leading row.
        return if (main.isEmpty()) small.take(1) to small.drop(1) else main to small
    }
}

internal val SMALL_CATEGORY_FRACTION = BigDecimal("0.01")

internal data class CategorySpending(val name: String, val amount: BigDecimal) {
    fun fractionOf(total: BigDecimal): Float = amount.divide(total, MathContext.DECIMAL32).toFloat()

    fun shareLabel(total: BigDecimal, percentFormat: NumberFormat, smallShare: String): String =
        if (amount < total * SMALL_CATEGORY_FRACTION) smallShare
        else percentFormat.format(fractionOf(total).toDouble())
}

internal enum class ReportPeriodKind { CalendarMonth, PayPeriod }

internal data class ReportPeriod(
    val kind: ReportPeriodKind,
    val start: LocalDate,
    val endInclusive: LocalDate,
) {
    fun label(locale: Locale, includeYear: Boolean = false): String = when (kind) {
        ReportPeriodKind.CalendarMonth -> start.format(DateTimeFormatter.ofPattern("LLLL y", locale))
        ReportPeriodKind.PayPeriod -> if (includeYear) {
            val date = DateTimeFormatter.ofPattern("MMM d, y", locale)
            "${start.format(date)} – ${endInclusive.format(date)}"
        } else {
            DateRangeUtils.formatDateRange(start, endInclusive, DateTimeFormatter.ofPattern("MMM d", locale))
        }
    }

    fun suggestedPdfName(): String = when (kind) {
        ReportPeriodKind.CalendarMonth -> "Spendly-${YearMonth.from(start)}.pdf"
        ReportPeriodKind.PayPeriod -> "Spendly-${start}_${endInclusive}.pdf"
    }

    companion object {
        fun month(month: YearMonth) = ReportPeriod(ReportPeriodKind.CalendarMonth, month.atDay(1), month.atEndOfMonth())
    }
}

internal fun buildMonthlyReport(
    period: ReportPeriod,
    transactions: List<TransactionWithSplits>,
    filters: ReportFilters,
): MonthlyReport {
    val availableAccounts = filters.accounts.toMutableSet()
    val availableCategories = filters.categories.toMutableSet()
    val spendingByCurrency = sortedMapOf<String, MutableMap<String, BigDecimal>>()
    var transactionCount = 0

    for (row in transactions) {
        val transaction = row.transaction
        if (transaction.dateTime.toLocalDate() !in period.start..period.endInclusive ||
            !transaction.matchesAnalyticsSpendingFilter() ||
            transaction.amount.signum() <= 0
        ) continue

        val account = transaction.reportAccount()
        availableAccounts.add(account)
        var included = false
        for ((category, amount) in row.reportSpendingAllocations()) {
            availableCategories.add(category)
            if (filters.accounts.isNotEmpty() && account !in filters.accounts) continue
            if (filters.categories.isNotEmpty() && category !in filters.categories) continue
            val categoryTotals = spendingByCurrency.getOrPut(transaction.currency) { mutableMapOf() }
            categoryTotals[category] = categoryTotals.getOrDefault(category, BigDecimal.ZERO) + amount
            included = true
        }
        if (included) transactionCount++
    }

    return MonthlyReport(
        period = period,
        transactionCount = transactionCount,
        spending = spendingByCurrency.map { (currency, categories) ->
            CurrencySpending(
                currency = currency,
                total = categories.values.sumOf { it },
                categories = categories.map { (name, amount) -> CategorySpending(name, amount) }
                    .sortedWith(compareByDescending<CategorySpending> { it.amount }.thenBy { it.name }),
            )
        },
        accounts = availableAccounts.sortedWith(String.CASE_INSENSITIVE_ORDER),
        categories = availableCategories.sortedWith(String.CASE_INSENSITIVE_ORDER),
        filters = filters,
    )
}

internal fun TransactionWithSplits.reportSpendingAllocations(): List<CategorySpending> {
    val allocations = if (splits.isEmpty()) listOf(transaction.category to transaction.amount)
    else splits.map { it.category to it.amount }
    return allocations.mapNotNull { (category, amount) ->
        amount.takeIf { it.signum() > 0 }?.let { CategorySpending(category.ifBlank { "Others" }, it) }
    }
}

// Account identifiers follow the existing bank/account fields used by Transactions.
// Separate the fields so different banks sharing a card suffix remain distinct.
private fun TransactionEntity.reportAccount(): String {
    val bank = bankName.orEmpty().trim()
    val number = accountNumber.orEmpty().trim().takeLast(4)
    if (bank.isEmpty() || number.isEmpty()) return ""
    return "$bank\n$number"
}

internal fun accountLabel(key: String, unlinkedLabel: String): String {
    if (key.isEmpty()) return unlinkedLabel
    return "${key.substringBeforeLast('\n')} ••${key.substringAfterLast('\n').takeLast(4)}"
}

