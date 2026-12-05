package com.spendly.tracker.data.repository

import com.spendly.tracker.domain.usecase.PlannedPurchase
import com.spendly.tracker.domain.usecase.PlannedPurchaseCategory
import com.spendly.tracker.domain.usecase.PurchaseFunding
import com.spendly.tracker.domain.usecase.PurchaseFundingSource
import com.spendly.tracker.domain.usecase.PurchaseMonthActuals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.math.BigDecimal
import java.time.LocalDate
import java.time.YearMonth

class PlannedSpendDateTest {
    private val today = LocalDate.of(2026, 11, 22)
    private val december = YearMonth.of(2026, 12)
    private val january = december.plusMonths(1)
    private val february = january.plusMonths(1)
    private val funding = PurchaseFunding(today.atStartOfDay(), BigDecimal.ZERO, mapOf(december to 70))
    private val travel = PlannedPurchase("travel", "Travel", BigDecimal(18_000))
    private val usualMonth = PurchaseMonthActuals(income = BigDecimal(80_000), ordinarySpending = BigDecimal(14_000))

    @Test
    fun flexibleSpend_fitsByMonthEndAtTheProtectedRate() {
        val estimate = planner(listOf(travel)).estimateSpend(travel)

        assertEquals(SpendDateEstimate(january.atEndOfMonth(), 70, SpendDateScenario.AS_PLANNED), estimate)
    }

    @Test
    fun pinnedSpendWithShortfall_getsFlexibleDateFromTheSameQueue() {
        val pinned = travel.copy(plannedFor = december)
        val planner = planner(listOf(pinned))

        assertEquals(
            SpendDateEstimate(january.atEndOfMonth(), 70, SpendDateScenario.FLEXIBLE),
            planner.estimateSpend(pinned),
        )
        assertEquals(december, planner.forecast.timings.getValue(travel.id).month)
    }

    @Test
    fun spendTooLargeForOneMonth_getsAnExplicitSetAsideAlternative() {
        val monthly = travel.copy(fundingSource = PurchaseFundingSource.MONTHLY_SPENDABLE)

        assertEquals(
            SpendDateEstimate(january.atEndOfMonth(), 70, SpendDateScenario.SET_ASIDE),
            planner(listOf(monthly)).estimateSpend(monthly),
        )
    }

    @Test
    fun requiredExpense_doesNotCountIncomeThatArrivesAfterTheDeadline() {
        val renewal = travel.copy(category = PlannedPurchaseCategory.ESSENTIAL, requiredBy = january.atDay(15))
        val affordableRenewal = renewal.copy(price = BigDecimal(6_000))

        assertEquals(
            SpendDateEstimate(january.atEndOfMonth(), 70, SpendDateScenario.FLEXIBLE),
            planner(listOf(renewal)).estimateSpend(renewal),
        )
        assertEquals(
            SpendDateEstimate(december.atEndOfMonth(), 70, SpendDateScenario.AS_PLANNED),
            planner(listOf(affordableRenewal)).estimateSpend(affordableRenewal),
        )
    }

    @Test
    fun spendDate_accountsForLaterEssentialCommitment() {
        val discretionary = travel.copy(price = BigDecimal(6_000), plannedFor = december)
        val renewal = travel.copy(
            id = "renewal",
            category = PlannedPurchaseCategory.ESSENTIAL,
            requiredBy = february.atDay(15),
        )

        assertEquals(
            SpendDateEstimate(february.atEndOfMonth(), 70, SpendDateScenario.FLEXIBLE),
            planner(listOf(discretionary, renewal)).estimateSpend(discretionary),
        )
    }

    @Test
    fun noDate_whenHistoryIsMissingOrUsualSpendingExceedsTheAvailableAmount() {
        val pinned = travel.copy(plannedFor = december)
        val overBudget = usualMonth.copy(ordinarySpending = BigDecimal(30_000))
        assertNull(planner(listOf(pinned), history = emptyList()).estimateSpend(pinned))
        assertNull(planner(listOf(travel), history = listOf(overBudget, overBudget)).estimateSpend(travel))
    }

    @Test
    fun recentPaceBelowTheTarget_explainsWhyAPlanWithoutADateCannotFit() {
        val baseline = PurchaseMonthActuals(
            income = BigDecimal(200_000),
            ordinarySpending = BigDecimal(63_600),
        )
        val unpinned = travel.copy(price = BigDecimal(40_000), fundingSource = PurchaseFundingSource.MONTHLY_SPENDABLE)
        val preview = planner(listOf(unpinned), history = listOf(baseline, baseline))

        assertEquals(BigDecimal("68.2000"), preview.forecast.recentSavingsRate)
        assertEquals(70, preview.currentProtectedRate)
        assertNull(preview.forecast.timings[unpinned.id])
        assertNull(preview.estimateSpend(unpinned))
    }

    @Test
    fun redirectingProjectedSavings_estimatesALaterDateAfterExistingCommitments() {
        val baseline = PurchaseMonthActuals(
            income = BigDecimal(100_000),
            ordinarySpending = BigDecimal(31_800),
        )
        val otherSpend = travel.copy(id = "other", price = BigDecimal(40_000), plannedFor = december)
        val monthly = travel.copy(price = BigDecimal(50_000), fundingSource = PurchaseFundingSource.MONTHLY_SPENDABLE)
        val planner = planner(listOf(monthly, otherSpend), history = listOf(baseline, baseline))

        assertNull(planner.estimateSpend(monthly))
        assertEquals(
            SpendDateEstimate(january.atEndOfMonth(), 0, SpendDateScenario.PROJECTED_SAVINGS),
            planner.estimateFromProjectedSavings(monthly),
        )
        assertEquals(70, planner.currentProtectedRate)
        assertNull(planner.forecast.timings[monthly.id])
        assertEquals(december, planner.forecast.timings[otherSpend.id]?.month)
    }

    @Test
    fun redirectingProjectedSavings_hasNoDateWhenThereIsNoProjectedSurplus() {
        val baseline = usualMonth.copy(ordinarySpending = usualMonth.income)
        val planner = planner(listOf(travel), history = listOf(baseline, baseline))

        assertNull(planner.estimateFromProjectedSavings(travel))
    }

    @Test
    fun estimateUsesTheEffectiveProtectedRateWhenThePlanFits() {
        val revisedFunding = funding.copy(protectedRates = funding.protectedRates + (january to 65))

        assertEquals(
            SpendDateEstimate(january.atEndOfMonth(), 65, SpendDateScenario.AS_PLANNED),
            planner(listOf(travel), funding = revisedFunding).estimateSpend(travel),
        )
    }

    private fun planner(
        purchases: List<PlannedPurchase>,
        funding: PurchaseFunding = this.funding,
        history: List<PurchaseMonthActuals> = listOf(usualMonth, usualMonth),
    ) = PurchasePlanner(
        currency = "INR",
        funding = funding,
        purchases = purchases,
        recordedAmounts = emptyMap(),
        historyPeriods = emptyList(),
        actuals = emptyMap(),
        history = history,
        setupMonthPurchases = BigDecimal.ZERO,
        today = today,
    )
}
