package com.spendly.tracker.data.repository

import androidx.room.withTransaction
import com.spendly.tracker.data.database.SpendlyDatabase
import com.spendly.tracker.data.database.dao.SubscriptionDao
import com.spendly.tracker.data.database.dao.TransactionDao
import com.spendly.tracker.data.database.entity.SubscriptionEntity
import com.spendly.tracker.data.database.entity.SubscriptionState
import com.spendly.tracker.data.database.entity.SubscriptionSuggestionEntity
import com.spendly.tracker.data.database.entity.SubscriptionSuggestionStatus
import com.spendly.tracker.domain.model.isMonthlyPaymentPattern
import com.spendly.tracker.domain.model.shouldReplace
import com.spendly.tracker.domain.model.subscriptionSuggestionKey
import com.spendly.tracker.data.database.entity.TransactionEntity
import com.spendly.tracker.data.database.entity.TransactionType
import com.spendly.parser.core.MandateInfo
import com.spendly.tracker.ui.icons.CategoryMapping
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import java.math.BigDecimal
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import javax.inject.Inject
import javax.inject.Singleton
import android.util.Log

@Singleton
class SubscriptionRepository @Inject constructor(
    private val database: SpendlyDatabase,
    private val subscriptionDao: SubscriptionDao,
    private val transactionDao: TransactionDao,
) {
    private val suggestionDao = database.subscriptionSuggestionDao()

    companion object {
        private const val TAG = "SubscriptionRepository"
        /** Matches [com.spendly.tracker.domain.usecase.AddTransactionUseCase] manual subscription rows */
        const val MANUAL_SUBSCRIPTION_BANK = "Manual Entry"
    }
    
    fun getAllSubscriptions(): Flow<List<SubscriptionEntity>> = 
        subscriptionDao.getAllSubscriptions()
    
    fun getActiveSubscriptions(): Flow<List<SubscriptionEntity>> = 
        subscriptionDao.getActiveSubscriptions()
    
    fun getUpcomingSubscriptions(daysAhead: Int = 7): Flow<List<SubscriptionEntity>> {
        val futureDate = LocalDate.now().plusDays(daysAhead.toLong())
        return subscriptionDao.getUpcomingSubscriptions(futureDate)
    }
    
    suspend fun getSubscriptionById(id: Long): SubscriptionEntity? = 
        subscriptionDao.getSubscriptionById(id)
    
    suspend fun insertSubscription(subscription: SubscriptionEntity): Long = database.withTransaction {
        val id = subscriptionDao.insertSubscription(subscription)
        if (subscription.state == SubscriptionState.ACTIVE) clearMatchingSuggestion(subscription)
        id
    }

    private suspend fun clearMatchingSuggestion(subscription: SubscriptionEntity) {
        val key = subscriptionSuggestionKey(subscription.merchantName, subscription.currency)
        val suggestion = suggestionDao.find(key) ?: return
        if (suggestion.status == SubscriptionSuggestionStatus.PENDING &&
            areAmountsEqual(subscription.amount, suggestion.amount)
        ) {
            suggestionDao.delete(key)
        }
    }
    
    suspend fun updateSubscription(subscription: SubscriptionEntity) = 
        subscriptionDao.updateSubscription(subscription)
    
    suspend fun updateSubscriptionState(id: Long, state: SubscriptionState) = 
        subscriptionDao.updateSubscriptionState(id, state)
    
    suspend fun hideSubscription(id: Long) {
        Log.d(TAG, "Hiding subscription with ID: $id")
        updateSubscriptionState(id, SubscriptionState.HIDDEN)
    }
    
    suspend fun unhideSubscription(id: Long) = 
        updateSubscriptionState(id, SubscriptionState.ACTIVE)
    
    suspend fun deleteSubscription(id: Long) {
        val existing = subscriptionDao.getSubscriptionById(id)
        subscriptionDao.deleteSubscriptionById(id)
        if (existing != null && existing.bankName == MANUAL_SUBSCRIPTION_BANK) {
            val now = LocalDateTime.now()
            transactionDao.clearRecurringForMerchantAmountMatching(
                merchantName = existing.merchantName,
                amount = existing.amount,
                currency = existing.currency,
                transferType = TransactionType.TRANSFER,
                updatedAt = now,
            )
        }
    }
    
    fun observeSuggestions(): Flow<List<SubscriptionSuggestionEntity>> = suggestionDao.observePending()

    fun observeSuggestionCount(): Flow<Int> = suggestionDao.observePendingCount()

    /**
     * Checks if a transaction matches any active subscription
     */
    suspend fun matchTransactionToSubscription(transaction: TransactionEntity): SubscriptionEntity? {
        if (!transaction.canSuggestSubscription()) return null
        return subscriptionDao.getForMerchantInCurrency(transaction.merchantName, transaction.currency)
            .firstOrNull { it.state == SubscriptionState.ACTIVE && areAmountsEqual(it.amount, transaction.amount) }
    }

    /** Keeps an approved subscription current after a matching charge. */
    suspend fun updateNextPaymentDateAfterCharge(
        subscriptionId: Long,
        chargeDate: LocalDate = LocalDate.now()
    ) {
        subscriptionDao.advanceNextPaymentDate(subscriptionId, chargeDate.plusMonths(1))
    }

    private fun areAmountsEqual(amount1: BigDecimal, amount2: BigDecimal): Boolean {
        // Allow for small variations (up to 5%)
        val tolerance = amount1.multiply(BigDecimal("0.05"))
        val diff = amount1.subtract(amount2).abs()
        return diff <= tolerance
    }
    
    /** Existing subscriptions keep following bank updates. A new mandate requires review. */
    suspend fun considerSubscriptionMandate(
        info: MandateInfo,
        bank: String,
        currency: String,
        observedAt: LocalDateTime,
        smsBody: String
    ) {
        val merchant = info.merchant.trim()
        if (merchant.isEmpty() || info.amount <= BigDecimal.ZERO) return
        val today = LocalDate.now()
        val next = info.nextDeductionDate?.let { value ->
            runCatching { LocalDate.parse(value, DateTimeFormatter.ofPattern(info.dateFormat)) }.getOrNull()
        } ?: observedAt.toLocalDate().plusMonths(1)
        val suggestion = SubscriptionSuggestionEntity(
            key = subscriptionSuggestionKey(merchant, currency),
            merchant = merchant,
            currency = currency,
            amount = info.amount,
            nextPayment = next,
            observedAt = observedAt,
            category = determineCategory(merchant),
            bank = bank,
            mandateId = info.umn,
            smsBody = smsBody
        )
        database.withTransaction {
            val existing = findMatch(suggestion)
            if (existing?.state == SubscriptionState.ACTIVE) {
                if (existing.nextPaymentDate == null || next >= existing.nextPaymentDate) {
                    subscriptionDao.updateSubscription(
                        existing.copy(
                            amount = info.amount,
                            nextPaymentDate = next,
                            umn = info.umn ?: existing.umn,
                            smsBody = if (existing.bankName == MANUAL_SUBSCRIPTION_BANK) existing.smsBody else smsBody,
                            updatedAt = LocalDateTime.now()
                        )
                    )
                }
                clearMatchingSuggestion(existing)
                return@withTransaction
            }
            if (next < today && observedAt.toLocalDate() < today.minusDays(30)) return@withTransaction
            if (existing?.state == SubscriptionState.HIDDEN) {
                val previousDate = existing.nextPaymentDate
                if (next <= today || (previousDate != null && next <= previousDate)) return@withTransaction
            }
            queueSuggestion(suggestion)
        }
    }

    /** Three similar charges on successive monthly dates make a payment eligible for review. */
    suspend fun considerSubscriptionCharge(transaction: TransactionEntity) {
        try {
            val chargeDate = transaction.dateTime.toLocalDate()
            val today = LocalDate.now()
            if (!transaction.canSuggestSubscription() || transaction.isRecurring || chargeDate !in today.minusDays(35)..today) return
            val previous = transactionDao.getPreviousSubscriptionChargeCandidates(
                merchant = transaction.merchantName,
                currency = transaction.currency,
                fromDate = chargeDate.minusDays(75).atStartOfDay(),
                beforeDate = chargeDate.atStartOfDay()
            )
            val dates = previous.filter { areAmountsEqual(transaction.amount, it.amount) }.map { it.dateTime.toLocalDate() }
            if (!isMonthlyPaymentPattern(chargeDate, dates)) return
            val suggestion = SubscriptionSuggestionEntity(
                key = subscriptionSuggestionKey(transaction.merchantName, transaction.currency),
                merchant = transaction.merchantName,
                currency = transaction.currency,
                amount = transaction.amount,
                nextPayment = chargeDate.plusMonths(1),
                observedAt = transaction.dateTime,
                transactionId = transaction.id,
                category = transaction.category
            )
            database.withTransaction {
                if (findMatch(suggestion) == null) queueSuggestion(suggestion)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Could not check for a recurring charge", e)
        }
    }

    private suspend fun queueSuggestion(suggestion: SubscriptionSuggestionEntity) {
        if (suggestion.shouldReplace(suggestionDao.find(suggestion.key))) {
            suggestionDao.save(suggestion)
        }
    }

    private suspend fun findMatch(suggestion: SubscriptionSuggestionEntity): SubscriptionEntity? {
        suggestion.mandateId?.let { id -> subscriptionDao.getSubscriptionByUmn(id)?.let { return it } }
        val matches = subscriptionDao.getForMerchantInCurrency(suggestion.merchant, suggestion.currency)
            .filter { areAmountsEqual(it.amount, suggestion.amount) }
        return matches.firstOrNull { it.state == SubscriptionState.ACTIVE } ?: matches.firstOrNull()
    }

    suspend fun addSuggestion(key: String, observedAt: LocalDateTime): Boolean = database.withTransaction {
        val suggestion = suggestionDao.find(key)?.takeIf { it.status == SubscriptionSuggestionStatus.PENDING }
            ?: return@withTransaction false
        if (suggestion.observedAt != observedAt) return@withTransaction false
        val transaction = suggestion.transactionId?.let { transactionDao.getTransactionById(it) }
        if (suggestion.transactionId != null &&
            (transaction == null || !transaction.canSuggestSubscription() ||
                subscriptionSuggestionKey(transaction.merchantName, transaction.currency) != key ||
                !areAmountsEqual(suggestion.amount, transaction.amount))
        ) {
            suggestionDao.delete(key)
            return@withTransaction false
        }
        val existing = findMatch(suggestion)
        if (existing?.state != SubscriptionState.ACTIVE) {
            subscriptionDao.insertSubscription(
                SubscriptionEntity(
                    id = existing?.id ?: 0,
                    merchantName = transaction?.merchantName ?: suggestion.merchant,
                    amount = transaction?.amount ?: suggestion.amount,
                    nextPaymentDate = transaction?.dateTime?.toLocalDate()?.plusMonths(1) ?: suggestion.nextPayment,
                    bankName = suggestion.bank ?: MANUAL_SUBSCRIPTION_BANK,
                    umn = suggestion.mandateId ?: existing?.umn,
                    category = transaction?.category ?: suggestion.category,
                    smsBody = suggestion.smsBody,
                    createdAt = existing?.createdAt ?: LocalDateTime.now(),
                    currency = suggestion.currency
                )
            )
        }
        if (transaction != null && !transaction.isRecurring) {
            transactionDao.updateTransaction(transaction.copy(isRecurring = true, updatedAt = LocalDateTime.now()))
        }
        suggestionDao.delete(key)
        true
    }

    suspend fun dismissSuggestion(key: String, observedAt: LocalDateTime, ignoreForever: Boolean) = database.withTransaction {
        val suggestion = suggestionDao.find(key)?.takeIf { it.status == SubscriptionSuggestionStatus.PENDING }
            ?: return@withTransaction
        if (!ignoreForever && suggestion.observedAt != observedAt) return@withTransaction
        suggestionDao.save(
            suggestion.copy(
                status = if (ignoreForever) SubscriptionSuggestionStatus.IGNORED else SubscriptionSuggestionStatus.SKIPPED,
                observedAt = maxOf(suggestion.observedAt, LocalDateTime.now()),
                smsBody = null
            )
        )
    }

    private fun TransactionEntity.canSuggestSubscription(): Boolean =
        (transactionType == TransactionType.EXPENSE || transactionType == TransactionType.CREDIT) &&
            amount > BigDecimal.ZERO && merchantName.isNotBlank() && !isDeleted && !isExcludedFromTracking &&
            prepaidExpenseId == null && loanId == null && refundOfTransactionId == null

    /**
     * Keeps [SubscriptionEntity] rows in sync when a transaction's recurring flag or
     * merchant/amount changes on save. Only creates/updates/deletes **Manual Entry** rows so
     * mandate-backed subscriptions are not removed.
     */
    suspend fun syncRecurringWithSubscriptions(
        before: TransactionEntity,
        after: TransactionEntity,
    ) {
        if (after.transactionType == TransactionType.TRANSFER) return

        if (after.isRecurring) {
            if (before.isRecurring &&
                (before.merchantName != after.merchantName || !areAmountsEqual(before.amount, after.amount))
            ) {
                removeManualSubscriptionLinkedToTransaction(before)
            }
            upsertManualSubscriptionForRecurringTransaction(after)
            return
        }

        if (before.isRecurring && !after.isRecurring) {
            removeManualSubscriptionLinkedToTransaction(before)
        }
    }

    private suspend fun removeManualSubscriptionLinkedToTransaction(tx: TransactionEntity) {
        val candidates = subscriptionDao.getActiveSubscriptionsForMerchant(tx.merchantName)
        val match = candidates.firstOrNull {
            it.bankName == MANUAL_SUBSCRIPTION_BANK && areAmountsEqual(it.amount, tx.amount)
        } ?: return
        subscriptionDao.deleteSubscriptionById(match.id)
    }

    private suspend fun upsertManualSubscriptionForRecurringTransaction(tx: TransactionEntity) {
        val nextPayment = tx.dateTime.toLocalDate().plusMonths(1)
        val vendorSubs = subscriptionDao.getActiveSubscriptionsForMerchant(tx.merchantName)
        val manualMatch = vendorSubs.firstOrNull {
            it.bankName == MANUAL_SUBSCRIPTION_BANK && areAmountsEqual(it.amount, tx.amount)
        }
        if (manualMatch != null) {
            subscriptionDao.updateSubscription(
                manualMatch.copy(
                    merchantName = tx.merchantName,
                    amount = tx.amount,
                    category = tx.category,
                    currency = tx.currency,
                    nextPaymentDate = nextPayment,
                    updatedAt = LocalDateTime.now(),
                )
            )
            return
        }

        val primary = subscriptionDao.getActiveSubscriptionByMerchant(tx.merchantName)
        if (primary != null && primary.bankName != MANUAL_SUBSCRIPTION_BANK &&
            areAmountsEqual(primary.amount, tx.amount)
        ) {
            return
        }

        insertSubscription(
            SubscriptionEntity(
                merchantName = tx.merchantName,
                amount = tx.amount,
                nextPaymentDate = nextPayment,
                state = SubscriptionState.ACTIVE,
                bankName = MANUAL_SUBSCRIPTION_BANK,
                category = tx.category,
                currency = tx.currency,
                createdAt = LocalDateTime.now(),
                updatedAt = LocalDateTime.now(),
            )
        )
    }

    private fun determineCategory(merchantName: String): String {
        // Use unified category mapping
        return CategoryMapping.getCategory(merchantName)
    }
}