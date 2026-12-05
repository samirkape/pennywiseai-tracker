package com.spendly.tracker.presentation.report

import java.math.BigDecimal
import java.time.LocalDate
import java.time.temporal.ChronoUnit

internal data class ReportWindow(
    val period: ReportPeriod,
    val previous: ReportPeriod,
    val periodsBack: Long,
) {
    fun comparisonPeriods(today: LocalDate): Pair<ReportPeriod, ReportPeriod> {
        if (today !in period.start..period.endInclusive) return period to previous
        val elapsedDays = ChronoUnit.DAYS.between(period.start, today)
        return period.copy(endInclusive = today) to previous.copy(
            endInclusive = minOf(previous.endInclusive, previous.start.plusDays(elapsedDays)),
        )
    }
}

internal data class ReportComparison(
    val selected: ReportPeriod,
    val previous: ReportPeriod,
    val currencies: List<CurrencyComparison>,
)

internal data class CurrencyComparison(
    val currency: String,
    val selectedTotal: BigDecimal,
    val previousTotal: BigDecimal,
    val categoryChanges: List<CategoryChange>,
) {
    val change: BigDecimal get() = selectedTotal - previousTotal
}

internal data class CategoryChange(val name: String, val amount: BigDecimal)

internal fun compareSpending(
    selected: List<CurrencySpending>,
    previous: List<CurrencySpending>,
): List<CurrencyComparison> {
    val selectedByCurrency = selected.associateBy { it.currency }
    val previousByCurrency = previous.associateBy { it.currency }
    return (selectedByCurrency.keys + previousByCurrency.keys).sorted().map { currency ->
        val current = selectedByCurrency[currency]
        val prior = previousByCurrency[currency]
        val selectedCategories = current?.categories.orEmpty().associate { it.name to it.amount }
        val previousCategories = prior?.categories.orEmpty().associate { it.name to it.amount }
        val changes = (selectedCategories.keys + previousCategories.keys).map { name ->
            CategoryChange(
                name,
                selectedCategories.getOrDefault(name, BigDecimal.ZERO) -
                    previousCategories.getOrDefault(name, BigDecimal.ZERO),
            )
        }.filter { it.amount.signum() != 0 }
            .sortedWith(compareByDescending<CategoryChange> { it.amount.abs() }.thenBy { it.name })
        CurrencyComparison(currency, current?.total ?: BigDecimal.ZERO, prior?.total ?: BigDecimal.ZERO, changes)
    }
}
