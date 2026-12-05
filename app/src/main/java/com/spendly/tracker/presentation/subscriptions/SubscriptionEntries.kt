package com.spendly.tracker.presentation.subscriptions

import com.spendly.tracker.data.database.entity.PrepaidExpenseEntity
import com.spendly.tracker.data.database.entity.SubscriptionEntity
import com.spendly.tracker.domain.model.PrepaidPlanState
import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.ChronoUnit

internal sealed interface SubscriptionEntry {
    val key: String
    val merchant: String
    val date: LocalDate?

    data class Recurring(val subscription: SubscriptionEntity, override val date: LocalDate?) : SubscriptionEntry {
        override val key = "recurring_${subscription.id}"
        override val merchant = subscription.merchantName
    }

    data class Prepaid(val plan: PrepaidExpenseEntity, val state: PrepaidPlanState) : SubscriptionEntry {
        override val key = "prepaid_${plan.id}"
        override val merchant = plan.merchantName
        override val date = when (state) {
            PrepaidPlanState.SCHEDULED -> plan.startDate
            PrepaidPlanState.CANCELLED -> plan.cancelledAt?.toLocalDate() ?: plan.endDate
            else -> plan.endDate
        }
    }
}

internal fun nextMonthlyPayment(date: LocalDate, today: LocalDate): LocalDate {
    if (date >= today) return date
    val months = ChronoUnit.MONTHS.between(YearMonth.from(date), YearMonth.from(today))
    val thisMonth = date.plusMonths(months)
    return if (thisMonth >= today) thisMonth else date.plusMonths(months + 1)
}
