package com.spendly.tracker.domain.model

import com.spendly.tracker.data.database.entity.PrepaidExpenseEntity
import com.spendly.tracker.data.database.entity.PrepaidExpenseStatus
import org.junit.Assert.*
import org.junit.Test
import java.math.BigDecimal
import java.time.LocalDate

class PrepaidCoverageTest {
    @Test
    fun `custom months count from the actual start date`() {
        val coverage = PrepaidCoverage.forMonths(LocalDate.of(2026, 11, 26), 5)

        assertEquals(LocalDate.of(2027, 4, 25), coverage.end)
        assertEquals(BigDecimal("200.00"), coverage.monthlyEquivalent(BigDecimal("1000")))
    }

    @Test
    fun `month anniversary clamps correctly on short months`() {
        val coverage = PrepaidCoverage.forMonths(LocalDate.of(2028, 1, 31), 1)

        assertEquals(LocalDate.of(2028, 2, 28), coverage.end)
        assertEquals(BigDecimal("99.00"), coverage.monthlyEquivalent(BigDecimal("99")))
    }

    @Test
    fun `exact dates support a partial month and same day coverage`() {
        val start = LocalDate.of(2026, 4, 1)
        val halfMonth = PrepaidCoverage(start, start.plusDays(14))
        val singleDay = PrepaidCoverage(start, start)

        assertTrue(singleDay.isValid)
        assertFalse(PrepaidCoverage(start, start.minusDays(1)).isValid)
        assertEquals(BigDecimal("600.00"), halfMonth.monthlyEquivalent(BigDecimal("300")))
        assertEquals(BigDecimal("30.00"), singleDay.monthlyEquivalent(BigDecimal.ONE))
    }

    @Test
    fun `legacy plans keep their original dates and monthly rate`() {
        val plan = plan(
            PrepaidCoverage(LocalDate.of(2026, 6, 25), LocalDate.of(2026, 7, 31)),
            exactCoverage = false
        )

        assertEquals(BigDecimal("150.00"), plan.monthlyEquivalent)
        assertEquals(LocalDate.of(2026, 7, 31), plan.coverage.end)
    }

    @Test
    fun `final day still has coverage and progress completes the day after`() {
        val start = LocalDate.of(2026, 6, 20)
        val coverage = PrepaidCoverage.forMonths(start, 2)
        val plan = plan(coverage)

        assertEquals(PrepaidPlanState.SCHEDULED, plan.coverageState(start.minusDays(1)))
        assertEquals(PrepaidPlanState.ACTIVE, plan.coverageState(start))
        assertEquals(1L, coverage.daysUntilEnd(coverage.end.minusDays(1)))
        assertEquals(PrepaidPlanState.EXPIRING, plan.coverageState(coverage.end))
        assertEquals(0L, coverage.daysUntilEnd(coverage.end))
        assertTrue(coverage.progress(coverage.end) < 1f)
        assertEquals(PrepaidPlanState.EXPIRED, plan.coverageState(coverage.end.plusDays(1)))
        assertEquals(1f, coverage.progress(coverage.end.plusDays(1)), 0f)
    }

    @Test
    fun `cancelled and refunded plans keep their history status after expiry`() {
        val start = LocalDate.of(2026, 6, 20)
        val plan = plan(PrepaidCoverage.forMonths(start, 2))

        assertEquals(PrepaidPlanState.CANCELLED, plan.copy(status = PrepaidExpenseStatus.CANCELLED).coverageState(start.plusYears(1)))
        assertEquals(PrepaidPlanState.REFUNDED, plan.copy(status = PrepaidExpenseStatus.REFUNDED).coverageState(start.plusYears(1)))
    }

    private fun plan(coverage: PrepaidCoverage, exactCoverage: Boolean = true) = PrepaidExpenseEntity(
        sourceTransactionId = 1,
        merchantName = "Example",
        category = "Others",
        totalAmount = BigDecimal("300"),
        startDate = coverage.start,
        endDate = coverage.end,
        totalMonths = coverage.calendarMonths,
        exactCoverage = exactCoverage
    )
}
