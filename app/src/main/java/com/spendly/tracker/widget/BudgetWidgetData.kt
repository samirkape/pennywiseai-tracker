package com.spendly.tracker.widget

import java.math.BigDecimal
import java.time.LocalDate
import java.time.temporal.ChronoUnit

data class BudgetWidgetData(
    val totalSpent: BigDecimal = BigDecimal.ZERO,
    val totalLimit: BigDecimal = BigDecimal.ZERO,
    val remaining: BigDecimal = BigDecimal.ZERO,
    val percentageUsed: Float = 0f,
    val dailyAllowance: BigDecimal = BigDecimal.ZERO,
    val totalIncome: BigDecimal = BigDecimal.ZERO,
    val netSavings: BigDecimal = BigDecimal.ZERO,
    val savingsRate: Float = 0f,
    val savingsDelta: BigDecimal? = null,
    val currency: String = "INR",
    val resetDate: LocalDate? = null
)

internal fun BudgetWidgetData.daysUntilReset(today: LocalDate): Int? =
    resetDate?.takeUnless { it.isBefore(today) }?.let { ChronoUnit.DAYS.between(today, it).toInt() }
