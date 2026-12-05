package com.spendly.tracker.presentation.subscriptions

import org.junit.Assert.assertEquals
import org.junit.Test
import java.math.BigDecimal
import java.time.LocalDate

class SubscriptionEntriesTest {
    @Test
    fun `a charge due today appears in this billing cycle`() {
        val today = LocalDate.of(2026, 11, 26)

        assertEquals(today, nextMonthlyPayment(today, today))
        assertEquals(today, nextMonthlyPayment(today.minusMonths(1), today))
    }

    @Test
    fun `short months do not move the underlying billing day`() {
        val originalDate = LocalDate.of(2026, 1, 31)

        assertEquals(LocalDate.of(2026, 2, 28), nextMonthlyPayment(originalDate, LocalDate.of(2026, 2, 26)))
        assertEquals(LocalDate.of(2026, 3, 31), nextMonthlyPayment(originalDate, LocalDate.of(2026, 3, 1)))
    }

    @Test
    fun `an unavailable rate keeps the amount in its native currency`() {
        val prices = SubscriptionPrices("USD", mapOf("EUR" to BigDecimal("1.20")))
        val totals = prices.totals(
            listOf(
                prices.amount(BigDecimal("20"), "USD"),
                prices.amount(BigDecimal("10"), "EUR"),
                prices.amount(BigDecimal("300"), "INR")
            )
        )

        assertEquals(
            listOf(SubscriptionAmount(BigDecimal("300"), "INR"), SubscriptionAmount(BigDecimal("32.00"), "USD")),
            totals
        )
    }
}
