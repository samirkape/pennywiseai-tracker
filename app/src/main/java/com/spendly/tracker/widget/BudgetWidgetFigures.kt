package com.spendly.tracker.widget

import com.spendly.tracker.data.database.entity.BudgetGroupType
import com.spendly.tracker.data.database.entity.BudgetPeriodType
import com.spendly.tracker.data.repository.BudgetGroupSpending
import java.math.BigDecimal
import java.math.RoundingMode

/**
 * The figures the budget widget shows.
 *
 * Spendly has no single Home "hero" budget. When an all-spending LIMIT budget is
 * present, it already covers what the category budgets spend, so the widget shows
 * that budget alone instead of adding overlapping limits (upstream #1420). The
 * first such budget in display order wins. Without one, the page's limits add up
 * as before.
 */
internal fun widgetBudgetFigures(
    groups: List<BudgetGroupSpending>,
    totalIncome: BigDecimal,
    pageLimitBudget: BigDecimal,
    pageLimitSpent: BigDecimal,
    pageDaysRemaining: Int,
    prevSavings: BigDecimal,
    currency: String
): BudgetWidgetData {
    val lead = groups.leadAllSpendingLimit()
    val limit = lead?.totalBudget ?: pageLimitBudget
    val spent = lead?.totalActual ?: pageLimitSpent
    val remaining = limit - spent
    val percentageUsed = lead?.percentageUsed ?: percentageUsed(spent, limit)
    val dailyAllowance = lead?.dailyAllowance ?: dailyAllowance(remaining, pageDaysRemaining)

    // A non-monthly lead only covers part of the page, so it can't stand in for
    // the page's spend when working out savings.
    val savingsLead = lead?.takeIf { it.group.budget.periodType == BudgetPeriodType.MONTHLY }
    val netSavings = totalIncome - (savingsLead?.totalActual ?: pageLimitSpent)
    val savingsRate = if (totalIncome > BigDecimal.ZERO) {
        netSavings.toFloat() / totalIncome.toFloat() * 100f
    } else {
        0f
    }

    return BudgetWidgetData(
        totalSpent = spent,
        totalLimit = limit,
        remaining = remaining,
        percentageUsed = percentageUsed,
        dailyAllowance = dailyAllowance,
        totalIncome = totalIncome,
        netSavings = netSavings,
        savingsRate = savingsRate,
        // Last period added every limit up, so it isn't comparable with one budget's spend.
        savingsDelta = if (savingsLead != null) null else netSavings - prevSavings,
        currency = currency
    )
}

/** The first all-spending LIMIT budget, in the order Budgets shows them. */
internal fun List<BudgetGroupSpending>.leadAllSpendingLimit(): BudgetGroupSpending? =
    firstOrNull {
        it.isTrackingAllExpenses &&
            it.group.budget.groupType == BudgetGroupType.LIMIT &&
            it.totalBudget > BigDecimal.ZERO
    }

private fun percentageUsed(spent: BigDecimal, limit: BigDecimal): Float =
    if (limit > BigDecimal.ZERO) {
        (spent.toFloat() / limit.toFloat() * 100f).coerceAtLeast(0f)
    } else {
        0f
    }

private fun dailyAllowance(remaining: BigDecimal, daysRemaining: Int): BigDecimal =
    if (daysRemaining > 0 && remaining > BigDecimal.ZERO) {
        remaining.divide(BigDecimal(daysRemaining), 0, RoundingMode.HALF_UP)
    } else {
        BigDecimal.ZERO
    }
