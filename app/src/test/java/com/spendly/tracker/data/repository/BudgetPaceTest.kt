package com.spendly.tracker.data.repository

import org.junit.Assert.assertEquals
import org.junit.Test
import java.math.BigDecimal
import java.time.LocalDate

class BudgetPaceTest {
    @Test
    fun `records first-day and next-month expenses in chronological order`() {
        val start = LocalDate.of(2026, 10, 30)
        val pace = BudgetPace(start, daysInPeriod = 4, daysElapsed = 4)
        pace.recordSpending(start.plusDays(2), "Food", BigDecimal("30"))
        pace.recordSpending(start, "Food", BigDecimal("10"))
        pace.recordSpending(start, "Travel", BigDecimal("5"))
        pace.recordSpending(start.plusDays(3), "Food", BigDecimal("20"))

        val (actual, planned) = pace.seriesFor(setOf("Food"), BigDecimal("100"))

        assertEquals(listOf(0.0, 10.0, 10.0, 40.0, 60.0), actual)
        assertEquals(listOf(0.0, 25.0, 50.0, 75.0, 100.0), planned)
        assertEquals(listOf(0.0, 15.0, 15.0, 45.0, 65.0), pace.seriesFor(null, BigDecimal("100")).first)
    }

    @Test
    fun `plots zero spending on an empty first day and uses the full period for pace`() {
        val start = LocalDate.of(2026, 1, 25)
        val pace = BudgetPace(start, daysInPeriod = 32, daysElapsed = 1)
        pace.recordSpending(start.minusDays(1), "Food", BigDecimal("50"))
        pace.recordSpending(start.plusDays(1), "Food", BigDecimal("20"))

        val (actual, planned) = pace.seriesFor(null, BigDecimal("320"))

        assertEquals(listOf(0.0, 0.0), actual)
        assertEquals(listOf(0.0, 10.0), planned)
    }

    @Test
    fun `applies a budget refund on its date without reducing spending in other categories`() {
        val start = LocalDate.of(2026, 1, 25)
        val pace = BudgetPace(start, daysInPeriod = 4, daysElapsed = 4)
        pace.recordSpending(start, "Food", BigDecimal("20"))
        pace.recordSpending(start, "Travel", BigDecimal("50"))
        pace.recordSpending(start.plusDays(1), "Food", BigDecimal("-30"))
        pace.recordSpending(start.plusDays(3), "Food", BigDecimal("15"))

        assertEquals(listOf(0.0, 70.0, 50.0, 50.0, 55.0), pace.seriesFor(null, BigDecimal("100")).first)
    }
}
