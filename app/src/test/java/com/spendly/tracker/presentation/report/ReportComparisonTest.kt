package com.spendly.tracker.presentation.report

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate

class ReportComparisonTest {
    @Test
    fun comparesSameElapsedDaysAcrossAnOpenPayPeriod() {
        val selected = ReportPeriod(ReportPeriodKind.PayPeriod, LocalDate.of(2026, 11, 25), LocalDate.of(2026, 12, 24))
        val previous = ReportPeriod(ReportPeriodKind.PayPeriod, LocalDate.of(2026, 10, 23), LocalDate.of(2026, 11, 24))
        val window = ReportWindow(selected, previous, periodsBack = 0)
        val (current, prior) = window.comparisonPeriods(LocalDate.of(2026, 12, 2))

        assertEquals(LocalDate.of(2026, 12, 2), current.endInclusive)
        assertEquals(LocalDate.of(2026, 10, 30), prior.endInclusive)
        assertEquals(selected to previous, window.comparisonPeriods(LocalDate.of(2026, 12, 25)))
    }

    @Test
    fun keepsCurrenciesSeparateAndRanksCategoryChangesByMagnitude() {
        fun spending(currency: String, vararg amounts: Pair<String, Long>): CurrencySpending {
            val categories = amounts.map { (name, amount) -> CategorySpending(name, amount.toBigDecimal()) }
            return CurrencySpending(currency, categories.sumOf { it.amount }, categories)
        }

        val comparison = compareSpending(
            selected = listOf(spending("INR", "Food" to 40L, "Travel" to 10L, "Home" to 5L)),
            previous = listOf(spending("INR", "Food" to 20L, "Games" to 30L, "Home" to 5L), spending("USD", "Food" to 9L)),
        )

        assertEquals(listOf("INR", "USD"), comparison.map { it.currency })
        assertEquals(listOf(0L, -9L).map { it.toBigDecimal() }, comparison.map { it.change })
        assertEquals(
            listOf(CategoryChange("Games", (-30).toBigDecimal()), CategoryChange("Food", 20.toBigDecimal()), CategoryChange("Travel", 10.toBigDecimal())),
            comparison.first().categoryChanges,
        )
    }
}
