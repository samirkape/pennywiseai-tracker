package com.spendly.tracker.data.repository

import java.math.BigDecimal
import java.time.LocalDate
import java.time.temporal.ChronoUnit

internal class BudgetPace(
    private val periodStart: LocalDate,
    private val daysInPeriod: Int,
    daysElapsed: Int
) {
    private val dailySpending = List(daysElapsed.coerceIn(0, daysInPeriod)) {
        mutableMapOf<String, BigDecimal>()
    }

    fun recordSpending(date: LocalDate, category: String, amount: BigDecimal) {
        val dayIndex = ChronoUnit.DAYS.between(periodStart, date).toInt()
        val day = dailySpending.getOrNull(dayIndex) ?: return
        day[category] = (day[category] ?: BigDecimal.ZERO) + amount
    }

    fun seriesFor(categoryNames: Set<String>?, budget: BigDecimal): Pair<List<Double>, List<Double>> {
        if (dailySpending.isEmpty()) return emptyList<Double>() to emptyList()

        val runningByCategory = mutableMapOf<String, BigDecimal>()
        val cumulative = buildList {
            // Index 0 is the period opening. Index 1 is the first day's closing total.
            add(0.0)
            for (day in dailySpending) {
                day.forEach { (category, amount) ->
                    if (categoryNames == null || category in categoryNames) {
                        runningByCategory[category] = (runningByCategory[category] ?: BigDecimal.ZERO) + amount
                    }
                }
                add(runningByCategory.values.sumOf { it.coerceAtLeast(BigDecimal.ZERO) }.toDouble())
            }
        }
        return cumulative to dailyBudgetPace(budget, dailySpending.size, daysInPeriod)
    }
}

internal fun dailyBudgetPace(budget: BigDecimal, daysElapsed: Int, daysInPeriod: Int): List<Double> {
    if (budget <= BigDecimal.ZERO || daysElapsed < 1 || daysInPeriod < 1) return emptyList()

    val totalBudget = budget.toDouble()
    return (0..daysElapsed.coerceAtMost(daysInPeriod)).map { day ->
        totalBudget * (day.toDouble() / daysInPeriod)
    }
}
