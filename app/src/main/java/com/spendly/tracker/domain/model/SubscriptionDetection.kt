package com.spendly.tracker.domain.model

import com.spendly.tracker.data.database.entity.SubscriptionSuggestionEntity
import com.spendly.tracker.data.database.entity.SubscriptionSuggestionStatus
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import java.util.Locale

private val merchantWhitespace = Regex("\\s+")

internal fun subscriptionSuggestionKey(merchant: String, currency: String): String =
    "${currency.trim().uppercase(Locale.ROOT)}:${merchant.trim().lowercase(Locale.ROOT).replace(merchantWhitespace, " ")}"

internal fun isMonthlyPaymentPattern(charge: LocalDate, previous: List<LocalDate>): Boolean {
    val recent = previous.asSequence().filter { it < charge }.distinct().sortedDescending().take(2).toList()
    return recent.size == 2 &&
        ChronoUnit.DAYS.between(recent[0], charge) in 26..35 &&
        ChronoUnit.DAYS.between(recent[1], recent[0]) in 26..35
}

internal fun SubscriptionSuggestionEntity.shouldReplace(previous: SubscriptionSuggestionEntity?): Boolean {
    if (previous == null) return true
    return when (previous.status) {
        SubscriptionSuggestionStatus.IGNORED -> false
        SubscriptionSuggestionStatus.SKIPPED -> observedAt.toLocalDate() > previous.observedAt.toLocalDate()
        SubscriptionSuggestionStatus.PENDING ->
            observedAt > previous.observedAt &&
                (transactionId == null || previous.transactionId != null)
    }
}
