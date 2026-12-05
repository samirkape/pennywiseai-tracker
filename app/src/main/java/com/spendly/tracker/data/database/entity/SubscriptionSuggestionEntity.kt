package com.spendly.tracker.data.database.entity

import androidx.room.Entity
import androidx.room.PrimaryKey
import java.math.BigDecimal
import java.time.LocalDate
import java.time.LocalDateTime

@Entity(tableName = "subscription_suggestions")
data class SubscriptionSuggestionEntity(
    @PrimaryKey val key: String,
    val merchant: String,
    val currency: String,
    val amount: BigDecimal,
    val nextPayment: LocalDate,
    val observedAt: LocalDateTime,
    val transactionId: Long? = null,
    val category: String? = null,
    val bank: String? = null,
    val mandateId: String? = null,
    val smsBody: String? = null,
    val status: SubscriptionSuggestionStatus = SubscriptionSuggestionStatus.PENDING
)

enum class SubscriptionSuggestionStatus { PENDING, SKIPPED, IGNORED }
