package com.spendly.tracker.domain.usecase

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.math.BigDecimal
import java.time.LocalDate
import java.time.YearMonth

class PlanPurchasesTest {
    private val november = YearMonth.of(2026, 11)
    private val december = november.plusMonths(1)
    private val january = december.plusMonths(1)
    private val february = january.plusMonths(1)
    private val funding = PurchaseFunding(
        startedAt = november.atDay(22).atStartOfDay(),
        openingFunds = BigDecimal.ZERO,
        protectedRates = mapOf(december to 20),
    )
    private val usualMonth = PurchaseMonthActuals(
        income = money(80_000),
        ordinarySpending = money(54_000),
        salary = money(80_000),
    )
    private val history = (1L..6L).associate { november.minusMonths(it) to usualMonth }
    private val phone = PlannedPurchase("phone", "Phone", money(18_000))
    private val desk = PlannedPurchase("desk", "Desk", money(12_000))

    @Test
    fun `projected funding reflects the price shortfall for scheduled purchases`() {
        val timing = PurchaseTiming(month = january, shortfall = money(3_000))
        assertEquals(0.75f, timing.projectedFundingFraction(money(12_000)))
        assertEquals(0f, timing.projectedFundingFraction(money(2_000)))
        assertEquals(1f, timing.copy(shortfall = null).projectedFundingFraction(money(12_000)))
        assertNull(timing.copy(month = null).projectedFundingFraction(money(12_000)))
        assertNull(timing.copy(overdue = true).projectedFundingFraction(money(12_000)))
        assertNull(timing.copy(conflictsWithEssential = true).projectedFundingFraction(money(12_000)))
        assertNull(timing.projectedFundingFraction(BigDecimal.ZERO))
    }

    @Test
    fun `shared funds determine dates and savings rate for the whole queue`() {
        val forecast = plan(listOf(phone, desk))
        assertEquals(january, forecast.timings[phone.id]?.month)
        assertEquals(february, forecast.timings[desk.id]?.month)
        val rates = checkNotNull(forecast.rates(forecast.months.take(3)))
        assertAmount("32.5", rates.withoutPlans)
        assertAmount("20.0", rates.withPlans)
        assertAmount("-12.5", rates.change)
        assertAmount("0", forecast.months[2].remainingFunds)

        val reordered = plan(listOf(desk, phone))
        assertEquals(january, reordered.timings[desk.id]?.month)
        assertEquals(february, reordered.timings[phone.id]?.month)
        assertEquals(rates, reordered.rates(reordered.months.take(3)))
    }

    @Test
    fun `goal comparison includes purchases in the deadline month and leaves out later purchases`() {
        val forecast = plan(listOf(phone, desk))
        val range = forecast.monthsThrough(january)

        assertEquals(listOf(december, january), range.map { it.month })
        val rates = checkNotNull(forecast.rates(range))
        assertAmount("32.5", rates.withoutPlans)
        assertAmount("21.25", rates.withPlans)
        assertAmount("-11.25", rates.change)
        assertEquals(february, forecast.timings[desk.id]?.month)
    }

    @Test
    fun `goal comparison stays within the available forecast months`() {
        val forecast = plan(emptyList())

        assertTrue(forecast.monthsThrough(november).isEmpty())
        assertEquals(listOf(december), forecast.monthsThrough(december).map { it.month })
        assertEquals(forecast.months, forecast.monthsThrough(december.plusYears(2)))
    }

    @Test
    fun `flexible items reserve enough for later pinned purchases`() {
        val trip = PlannedPurchase("trip", "Trip", money(25_000), plannedFor = february)
        val forecast = plan(listOf(phone, desk, trip))
        assertEquals(february, forecast.timings[trip.id]?.month)
        assertEquals(february.plusMonths(2), forecast.timings[phone.id]?.month)
        assertEquals(february.plusMonths(3), forecast.timings[desk.id]?.month)
        assertNull(forecast.timings[trip.id]?.shortfall)
    }

    @Test
    fun `pinned shortfalls remain in rate projections while elapsed pins require review`() {
        val forecast = plan(listOf(phone.copy(plannedFor = december), desk.copy(plannedFor = november)))
        assertAmount("8000", forecast.timings[phone.id]?.shortfall)
        assertEquals(december, forecast.timings[phone.id]?.month)
        assertTrue(forecast.timings[desk.id]?.overdue == true)
        assertAmount("18000", forecast.months.sumOf { it.plannedSpending })
    }

    @Test
    fun `rollover uses actual funds and the effective rate for each completed month`() {
        val revised = funding.copy(protectedRates = funding.protectedRates + (january to 25))
        val actuals = history + (november to usualMonth) + (december to usualMonth)
        val forecast = plan(listOf(phone), today = january.atDay(1), actuals = actuals)
        assertEquals(january, forecast.timings[phone.id]?.month)
        assertAmount("2000", forecast.months.first().remainingFunds)

        val revisedForecast = plan(listOf(phone), today = january.atDay(1), actuals = actuals, funding = revised)
        assertEquals(february, revisedForecast.timings[phone.id]?.month)
        assertAmount("16000", revisedForecast.months.first().remainingFunds)
    }

    @Test
    fun `recorded purchases reduce the opening funds once and leave the estimate out of the rate`() {
        val setup = funding.copy(openingFunds = money(20_000))
        val forecast = plan(listOf(phone.copy(hasLink = true), desk), funding = setup, setupMonthSpending = money(18_000))
        assertNull(forecast.timings[phone.id])
        assertEquals(december, forecast.timings[desk.id]?.month)
        assertAmount("0", forecast.months.first().remainingFunds)

        val afterRollover = plan(
            listOf(phone.copy(hasLink = true)), today = january.atDay(1),
            actuals = history + (november to usualMonth) + (december to usualMonth.copy(recordedPurchases = money(18_000))),
        )
        assertAmount("2000", afterRollover.months.first().remainingFunds)
        val rates = checkNotNull(afterRollover.rates(afterRollover.months.take(3)))
        assertAmount("32.5", rates.withPlans)
        assertAmount("0", rates.change)
    }

    @Test
    fun `missing income keeps chosen months visible without assigning new dates`() {
        val forecast = plan(listOf(phone, desk.copy(plannedFor = december)), actuals = emptyMap())
        assertFalse(forecast.hasIncomeBaseline)
        assertNull(forecast.timings[phone.id])
        assertEquals(december, forecast.timings[desk.id]?.month)
        assertNull(forecast.rates(forecast.months))
    }

    @Test
    fun `a mid-month renewal reserves prior month funds and counts as spending in the due month`() {
        val insurance = phone.copy(category = PlannedPurchaseCategory.ESSENTIAL, requiredBy = january.atDay(15))
        val forecast = plan(listOf(desk, insurance))

        assertEquals(december, forecast.timings[insurance.id]?.fundingMonth)
        assertEquals(january, forecast.timings[insurance.id]?.month)
        assertAmount("8000", forecast.timings[insurance.id]?.shortfall)
        assertAmount("0", forecast.months[0].plannedSpending)
        assertAmount("18000", forecast.months[1].plannedSpending)
        assertEquals(february, forecast.timings[desk.id]?.month)
    }

    @Test
    fun `an optional pin warns when it would use funds needed by an essential`() {
        val insurance = phone.copy(category = PlannedPurchaseCategory.ESSENTIAL, requiredBy = february.atDay(15))
        val optional = desk.copy(price = money(8_000), plannedFor = december)
        val forecast = plan(listOf(optional, insurance))

        assertNull(forecast.timings[insurance.id]?.shortfall)
        assertTrue(forecast.timings[optional.id]?.conflictsWithEssential == true)
        assertEquals(december, forecast.timings[optional.id]?.month)
        assertAmount("8000", forecast.months[0].plannedSpending)
        assertAmount("-6000", forecast.months[1].remainingFunds)
    }

    @Test
    fun `an overdue required purchase continues to reserve opening funds`() {
        val insurance = desk.copy(category = PlannedPurchaseCategory.ESSENTIAL, requiredBy = november.atDay(20))
        val forecast = plan(
            listOf(insurance, phone),
            funding = funding.copy(openingFunds = money(3_000)),
        )

        assertTrue(forecast.timings[insurance.id]?.overdue == true)
        assertAmount("9000", forecast.timings[insurance.id]?.shortfall)
        assertEquals(february, forecast.timings[phone.id]?.month)
    }

    @Test
    fun `flexible essentials use the pool before optional items in the user queue`() {
        val service = phone.copy(category = PlannedPurchaseCategory.ESSENTIAL)
        val forecast = plan(listOf(desk, service))

        assertEquals(january, forecast.timings[service.id]?.month)
        assertEquals(february, forecast.timings[desk.id]?.month)
    }

    @Test
    fun `month-end essentials reserve that month's funds and earliest deadlines take precedence`() {
        val monthEnd = phone.copy(category = PlannedPurchaseCategory.ESSENTIAL, requiredBy = december.atEndOfMonth())
        val first = desk.copy(price = money(10_000), category = PlannedPurchaseCategory.ESSENTIAL, requiredBy = january.atDay(15))
        val later = monthEnd.copy(requiredBy = january.atDay(18))

        assertEquals(december, plan(listOf(monthEnd)).timings[monthEnd.id]?.fundingMonth)
        val forecast = plan(listOf(later, first))
        assertNull(forecast.timings[first.id]?.shortfall)
        assertAmount("18000", forecast.timings[later.id]?.shortfall)
    }

    @Test
    fun `monthly spendable does not use earlier headroom or opening funds`() {
        val monthly = phone.copy(fundingSource = PurchaseFundingSource.MONTHLY_SPENDABLE)
        val startingFunds = funding.copy(openingFunds = money(30_000))

        assertNull(plan(listOf(monthly), funding = startingFunds).timings[monthly.id])
        assertEquals(december, plan(listOf(phone), funding = startingFunds).timings[phone.id]?.month)

        val pinned = plan(listOf(monthly.copy(plannedFor = december)), funding = startingFunds)
        assertAmount("8000", pinned.timings[monthly.id]?.shortfall)
    }

    @Test
    fun `a monthly purchase leaves less to carry forward for a set-aside purchase`() {
        val service = desk.copy(
            price = money(8_000),
            category = PlannedPurchaseCategory.ESSENTIAL,
            fundingSource = PurchaseFundingSource.MONTHLY_SPENDABLE,
            plannedFor = december,
        )
        val actuals = history + (november to usualMonth)
        val mixed = plan(listOf(phone, service), today = december.atDay(10), actuals = actuals)

        assertEquals(february, mixed.timings[phone.id]?.month)
        assertAmount("2000", mixed.months.first().remainingMonthlySpendable)
        assertAmount("2000", mixed.months.first().remainingFunds)
        assertAmount("8000", mixed.months.first().plannedSpending)
    }

    @Test
    fun `monthly funding can use the setup month without spending money already set aside`() {
        val monthly = desk.copy(price = money(6_000), fundingSource = PurchaseFundingSource.MONTHLY_SPENDABLE)
        val forecast = plan(listOf(monthly), funding = funding.copy(openingFunds = money(5_000)))

        assertEquals(november, forecast.timings[monthly.id]?.month)
        assertAmount("4000", forecast.months.first().remainingMonthlySpendable)
        assertAmount("5000", forecast.months.first().remainingFunds)
        val rates = checkNotNull(forecast.rates(forecast.months.take(1)))
        assertAmount("25", rates.withPlans)
    }

    @Test
    fun `a recorded monthly purchase counts once against the current allowance`() {
        val monthly = desk.copy(price = money(6_000), fundingSource = PurchaseFundingSource.MONTHLY_SPENDABLE)
        val next = monthly.copy(id = "next", price = money(4_000))
        val afterPurchase = usualMonth.copy(recordedPurchases = money(6_000), monthlySpendablePurchases = money(6_000))
        val forecast = plan(listOf(monthly.copy(hasLink = true), next), actuals = history + (november to afterPurchase))

        assertEquals(november, forecast.timings[next.id]?.month)
        assertAmount("0", forecast.months.first().remainingMonthlySpendable)
        assertAmount("4000", forecast.months.first().plannedSpending)
        assertAmount("60000", forecast.months.first().spendingBeforePlans)
    }

    @Test
    fun `forecast uses the selected savings periods as its baseline`() {
        val lowerSpendPeriod = usualMonth.copy(ordinarySpending = money(26_000))
        val selectedHistory = listOf(lowerSpendPeriod, lowerSpendPeriod) + List(6) { usualMonth }
        val forecast = planPurchases(funding, emptyList(), history, selectedHistory, BigDecimal.ZERO, november.atDay(22))
        assertEquals(8, forecast.basisMonths)
        assertAmount("47000", forecast.months.first().spendingBeforePlans)
        assertAmount("41.25", forecast.rates(forecast.months)?.withoutPlans)
    }

    private fun plan(
        purchases: List<PlannedPurchase>,
        today: LocalDate = november.atDay(22),
        actuals: Map<YearMonth, PurchaseMonthActuals> = history,
        funding: PurchaseFunding = this.funding,
        setupMonthSpending: BigDecimal = BigDecimal.ZERO,
    ): PurchaseForecast {
        val current = YearMonth.from(today)
        val start = maxOf(current.minusMonths(6), actuals.keys.minOrNull() ?: current)
        val periods = generateSequence(start) { it.plusMonths(1) }
            .takeWhile { it < current }
            .map { actuals[it] ?: PurchaseMonthActuals() }
            .toList()
        return planPurchases(funding, purchases, actuals, periods, setupMonthSpending, today)
    }

    private fun money(amount: Int) = amount.toBigDecimal()

    private fun assertAmount(expected: String, actual: BigDecimal?) {
        assertEquals(BigDecimal(expected).stripTrailingZeros(), actual?.stripTrailingZeros())
    }
}
