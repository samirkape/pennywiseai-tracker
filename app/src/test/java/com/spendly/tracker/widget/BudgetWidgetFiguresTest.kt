package com.spendly.tracker.widget

import com.spendly.tracker.data.database.entity.BudgetCategoryEntity
import com.spendly.tracker.data.database.entity.BudgetEntity
import com.spendly.tracker.data.database.entity.BudgetGroupType
import com.spendly.tracker.data.database.entity.BudgetPeriodType
import com.spendly.tracker.data.database.entity.BudgetWithCategories
import com.spendly.tracker.data.repository.BudgetGroupSpending
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.LocalDate

/** The Budget widget's figures, especially overlapping budgets (#1420). */
class BudgetWidgetFiguresTest {

    @Test
    fun `reset countdown uses calendar days and hides a past or unknown reset`() {
        val reset = LocalDate.of(2027, 1, 1)
        val data = BudgetWidgetData(resetDate = reset)

        assertEquals(12, data.daysUntilReset(LocalDate.of(2026, 12, 20)))
        assertEquals(1, data.daysUntilReset(reset.minusDays(1)))
        assertEquals(0, data.daysUntilReset(reset))
        assertNull(data.daysUntilReset(reset.plusDays(1)))
        assertNull(BudgetWidgetData().daysUntilReset(reset))
    }

    @Test
    fun `an all-spending budget alone is the total, not added to an overlapping category budget`() {
        val data = figures(
            group(limit = "40000", spent = "8000", allSpending = true),
            group(limit = "16500", spent = "5000", category = "Food")
        )

        assertAmount("40000", data.totalLimit)
        assertAmount("8000", data.totalSpent)
        assertAmount("32000", data.remaining)
        assertEquals(20f, data.percentageUsed, 0.01f)
        // 32,000 over the 22 days left.
        assertAmount("1455", data.dailyAllowance)
        // Savings count the all-spending budget's spend once, with no arrow.
        assertAmount("42000", data.netSavings)
        assertEquals(84f, data.savingsRate, 0.01f)
        assertNull(data.savingsDelta)
    }

    @Test
    fun `without an all-spending budget the category budgets add up`() {
        val data = figures(
            group(limit = "16500", spent = "5000", category = "Food"),
            group(limit = "5000", spent = "3000", category = "Shopping")
        )

        assertAmount("21500", data.totalLimit)
        assertAmount("8000", data.totalSpent)
        assertAmount("13500", data.remaining)
        assertAmount("614", data.dailyAllowance)
        // Saved / Overspent: income less the page's limits, its arrow against last period.
        assertAmount("42000", data.netSavings)
        assertAmount("41000", data.savingsDelta!!)
    }

    @Test
    fun `a non-monthly all-spending budget does not stand in for the page's savings`() {
        val data = figures(
            group(limit = "40000", spent = "8000", allSpending = true, period = BudgetPeriodType.WEEKLY),
            group(limit = "16500", spent = "5000", category = "Food")
        )

        // The widget figures are still the all-spending budget's.
        assertAmount("40000", data.totalLimit)
        assertAmount("8000", data.totalSpent)
        // Savings use the page's spend, and the arrow stays comparable.
        assertAmount("37000", data.netSavings)
        assertAmount("36000", data.savingsDelta!!)
    }

    @Test
    fun `a zero-limit all-spending budget is ignored`() {
        val data = figures(
            group(limit = "0", spent = "0", allSpending = true),
            group(limit = "16500", spent = "5000", category = "Food")
        )

        assertAmount("16500", data.totalLimit)
        assertAmount("5000", data.totalSpent)
    }

    private fun figures(vararg groups: BudgetGroupSpending): BudgetWidgetData {
        val limitGroups = groups.filter { it.group.budget.groupType == BudgetGroupType.LIMIT }
        val pageLimitBudget = limitGroups.fold(BigDecimal.ZERO) { acc, g -> acc + g.totalBudget }
        val pageLimitSpent = limitGroups.fold(BigDecimal.ZERO) { acc, g -> acc + g.totalActual }
        return widgetBudgetFigures(
            groups = groups.toList(),
            totalIncome = BigDecimal("50000"),
            pageLimitBudget = pageLimitBudget,
            pageLimitSpent = pageLimitSpent,
            pageDaysRemaining = 22,
            prevSavings = BigDecimal("1000"),
            currency = "INR"
        )
    }

    private fun group(
        limit: String,
        spent: String,
        allSpending: Boolean = false,
        category: String? = null,
        period: BudgetPeriodType = BudgetPeriodType.MONTHLY
    ): BudgetGroupSpending {
        val limitAmount = BigDecimal(limit)
        val spentAmount = BigDecimal(spent)
        val remaining = limitAmount - spentAmount
        val percentage = if (limitAmount > BigDecimal.ZERO) {
            spentAmount.toFloat() / limitAmount.toFloat() * 100f
        } else {
            0f
        }
        val daily = if (remaining > BigDecimal.ZERO) {
            remaining.divide(BigDecimal(22), 0, RoundingMode.HALF_UP)
        } else {
            BigDecimal.ZERO
        }
        val budget = BudgetWithCategories(
            budget = BudgetEntity(
                id = 1,
                name = category ?: "All spending",
                limitAmount = limitAmount,
                periodType = period,
                startDate = LocalDate.of(2026, 3, 1),
                endDate = LocalDate.of(2026, 3, 31),
                groupType = BudgetGroupType.LIMIT,
                includeAllCategories = allSpending
            ),
            categories = category?.let {
                listOf(
                    BudgetCategoryEntity(
                        budgetId = 1,
                        categoryName = it,
                        budgetAmount = limitAmount
                    )
                )
            }.orEmpty()
        )
        return BudgetGroupSpending(
            group = budget,
            categorySpending = emptyList(),
            totalBudget = limitAmount,
            totalActual = spentAmount,
            remaining = remaining,
            percentageUsed = percentage,
            dailyAllowance = daily,
            daysRemaining = 22,
            daysElapsed = 9,
            isTrackingAllExpenses = allSpending
        )
    }

    private fun assertAmount(expected: String, actual: BigDecimal) {
        assertEquals(
            "expected $expected but was $actual",
            0,
            BigDecimal(expected).compareTo(actual)
        )
    }
}
