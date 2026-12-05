package com.spendly.tracker.data.repository

import com.spendly.tracker.data.database.entity.BudgetGroupType
import com.spendly.tracker.data.database.entity.BudgetWithCategories
import com.spendly.tracker.data.database.entity.TransactionWithSplits
import java.math.BigDecimal
import java.time.LocalDate

data class BudgetCategorySpending(
    val categoryName: String,
    val budgetAmount: BigDecimal,
    val actualAmount: BigDecimal,
    val percentageUsed: Float,
    val dailySpend: BigDecimal
)

data class BudgetGroupSpending(
    val group: BudgetWithCategories,
    val categorySpending: List<BudgetCategorySpending>,
    val totalBudget: BigDecimal,
    val totalActual: BigDecimal,
    val remaining: BigDecimal,
    val percentageUsed: Float,
    val dailyAllowance: BigDecimal,
    val daysRemaining: Int,
    val daysElapsed: Int,
    val isTrackingAllExpenses: Boolean = false,
    val dailyCumulativeSpending: List<Double> = emptyList(),
    val dailyBudgetPace: List<Double> = emptyList()
)

data class BudgetOverallSummary(
    val groups: List<BudgetGroupSpending>,
    val totalIncome: BigDecimal,
    val totalLimitBudget: BigDecimal,
    // Spending only: investment outflows (saving, not spending) never count toward
    // budget limits or their derived totals.
    val totalLimitSpent: BigDecimal,
    val totalTargetGoal: BigDecimal,
    val totalTargetActual: BigDecimal,
    val totalExpectedBudget: BigDecimal,
    val totalExpectedActual: BigDecimal,
    val netSavings: BigDecimal,
    val savingsRate: Float,
    val dailyAllowance: BigDecimal,
    val daysRemaining: Int,
    val currency: String
) {
    internal fun dailyLimitSpending(): List<Double> {
        val spending = groups.filter { it.group.budget.groupType == BudgetGroupType.LIMIT }
            .map { it.dailyCumulativeSpending }
        val points = spending.maxOfOrNull { it.size } ?: 0
        return List(points) { day -> spending.sumOf { it.getOrElse(day) { 0.0 } } }
    }
}

data class BudgetGroupSpendingRaw(
    val budgetsWithCategories: List<BudgetWithCategories>,
    val allTransactions: List<TransactionWithSplits>,
    val prevTransactions: List<TransactionWithSplits>,
    val periodStart: LocalDate,
    val daysInPeriod: Int,
    val daysElapsed: Int,
    val daysRemaining: Int
)
