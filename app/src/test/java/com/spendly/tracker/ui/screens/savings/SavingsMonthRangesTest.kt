package com.spendly.tracker.ui.screens.savings

import com.spendly.tracker.ui.screens.analytics.SavingsCustomRange
import com.spendly.tracker.ui.screens.analytics.SavingsRateSummary
import com.spendly.tracker.ui.screens.analytics.computeMonthlySavingsRates
import com.spendly.tracker.ui.screens.analytics.computeSavingsProjection
import com.spendly.tracker.utils.DateRangeUtils
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.math.BigDecimal
import java.time.LocalDate
import java.time.YearMonth

class SavingsMonthRangesTest {

    private val today = LocalDate.of(2026, 11, 22)
    private val nov = YearMonth.of(2026, 11)
    private val oct = nov.minusMonths(1)
    private val nav = SavingsNav(25, emptyMap(), fixedPeriodEnd = false, periodEndDay = 31)

    @Test
    fun customRangeThroughToday_endsAtActivePayPeriodBeforePayday() {
        val mar = YearMonth.of(2026, 3)
        val ranges = savingsMonthRanges(
            window = 9,
            usesCalendar = false,
            nav = nav,
            today = today,
            customRange = SavingsCustomRange(mar),
        )

        assertEquals((0L..7L).map(mar::plusMonths), ranges.map { it.first })
        assertEquals(LocalDate.of(2026, 10, 25) to LocalDate.of(2026, 11, 24), ranges.last().second)
        assertTrue(today in ranges.last().second.first..ranges.last().second.second)
    }

    @Test
    fun rollingRange_advancesOnAdjustedPayday() {
        val adjusted = nav.copy(overrides = mapOf(nov.toString() to 22))
        val ranges = savingsMonthRanges(3, false, adjusted, today)

        assertEquals(listOf(nov.minusMonths(2), oct, nov), ranges.map { it.first })
        assertEquals(today, ranges.last().second.first)
    }

    @Test
    fun monthEndPaydayShiftedToMonday_keepsPriorPeriodActiveUntilThen() {
        val sunday = LocalDate.of(2024, 9, 1)
        val adjusted = nav.copy(
            monthStartDay = 31,
            salaryDayAdjustment = DateRangeUtils.SalaryDayAdjustment.FOLLOWING_WEEKDAY,
        )

        val sundayRanges = savingsMonthRanges(2, false, adjusted, sunday)
        val mondayRanges = savingsMonthRanges(2, false, adjusted, sunday.plusDays(1))

        assertEquals(YearMonth.of(2024, 7), sundayRanges.last().first)
        assertEquals(sunday, sundayRanges.last().second.second)
        assertEquals(YearMonth.of(2024, 8), mondayRanges.last().first)
        assertEquals(sunday.plusDays(1), mondayRanges.last().second.first)
    }

    @Test
    fun calendarRange_keepsMonthEndForForecastPacing() = runBlocking {
        val ranges = savingsMonthRanges(2, true, nav, today)
        val months = computeMonthlySavingsRates(emptyList(), ranges, currentMonth = nov) { it.amount }
        val summary = SavingsRateSummary(months = listOf(
            months[0].copy(income = BigDecimal(1000), spent = BigDecimal(300)),
            months[1].copy(income = BigDecimal(1000), spent = BigDecimal(200)),
        ))

        assertEquals(nov.atEndOfMonth(), months.last().end)
        val current = checkNotNull(computeSavingsProjection(summary, 3, today)).months.first()
        assertEquals(BigDecimal("280.00"), current.spent)
    }
}
