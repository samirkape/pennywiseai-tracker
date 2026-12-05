package com.spendly.tracker.data.repository

import com.spendly.tracker.data.database.dao.BulkCategoryPreviewDaoRow
import com.spendly.tracker.data.database.dao.MerchantMonthlyTotal
import com.spendly.tracker.data.database.dao.PrepaidExpenseDao
import com.spendly.tracker.data.database.dao.TransactionDao
import com.spendly.tracker.data.database.dao.TransactionReceiptDao
import com.spendly.tracker.data.database.dao.TransactionSplitDao
import com.spendly.tracker.data.database.entity.TransactionEntity
import com.spendly.tracker.data.manager.UPI_SMS_MATCH_MINUTES
import com.spendly.tracker.domain.model.MerchantRenameMatch
import com.spendly.tracker.domain.model.TransactionRenameCandidate
import com.spendly.tracker.utils.MerchantRenameMatcher
import com.spendly.tracker.data.database.entity.TransactionReceiptEntity
import com.spendly.tracker.data.database.entity.TransactionSplitEntity
import com.spendly.tracker.data.database.entity.TransactionType
import com.spendly.tracker.data.database.entity.TransactionWithSplits
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.math.BigDecimal
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.YearMonth
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.min

@Singleton
class TransactionRepository @Inject constructor(
    private val transactionDao: TransactionDao,
    private val transactionSplitDao: TransactionSplitDao,
    private val transactionReceiptDao: TransactionReceiptDao,
    private val prepaidExpenseDao: PrepaidExpenseDao
) {
    companion object {
        /** Dummy lower bound when SQL `applySince` flag is off (date predicate ignored). */
        private val EPOCH_NOT_BEFORE: LocalDateTime = LocalDateTime.of(1970, 1, 1, 0, 0)

        private const val RENAME_CANDIDATE_SQL_LIMIT = 500

        /**
         * Up to six LIKE tokens (padded with "") for [TransactionDao.getDistinctMerchantNamesForRenameCandidates].
         * Uses word splits from the original label (min length 2), longer words from the new label (min 4),
         * and an optional letters-only prefix of the original for SMS-style strings.
         */
        internal fun buildRenameSearchTokens(originalMerchant: String, newMerchantName: String): List<String> {
            fun sanitize(part: String): String = part.replace("%", "").replace("_", "").trim()

            val ordered = LinkedHashSet<String>()
            fun collectWords(source: String, minLen: Int) {
                for (part in source.trim().split(Regex("[^A-Za-z0-9]+"))) {
                    val t = sanitize(part)
                    if (t.length >= minLen) ordered.add(t)
                }
            }
            collectWords(originalMerchant, minLen = 2)
            collectWords(newMerchantName, minLen = 4)

            val letters = originalMerchant.lowercase().filter { it.isLetter() }
            if (letters.length >= 4) {
                val chunk = sanitize(letters.take(8))
                if (chunk.length >= 4) ordered.add(chunk)
            }
            if (ordered.isEmpty()) {
                val fb = sanitize(originalMerchant)
                if (fb.length >= 2) ordered.add(fb.take(16))
            }
            val list = ordered.take(6).toMutableList()
            while (list.size < 6) list.add("")
            return list
        }
    }

    /**
     * In-memory undo stack for bulk category-by-merchant updates, capped at 3 entries.
     * Each entry represents one bulk operation's affected (id, oldCategory) pairs.
     */
    private val bulkCategoryUndoStack = ArrayDeque<List<Pair<Long, String>>>()
    private val undoLock = Any()

    // Undo stack for merchant rename operations: each entry is (transactionId → oldMerchantName)
    private val merchantRenameUndoStack = ArrayDeque<List<Pair<Long, String>>>()
    private val merchantRenameUndoLock = Any()

    fun rememberMerchantRenameUndo(pairs: List<Pair<Long, String>>) {
        if (pairs.isEmpty()) return
        synchronized(merchantRenameUndoLock) {
            merchantRenameUndoStack.addFirst(pairs)
            while (merchantRenameUndoStack.size > 3) merchantRenameUndoStack.removeLast()
        }
    }

    suspend fun undoLastMerchantRename(): Int {
        val pairs = synchronized(merchantRenameUndoLock) {
            merchantRenameUndoStack.removeFirstOrNull()
        } ?: return 0
        for ((id, oldName) in pairs) {
            // Undo restores the pre-rename value, so it's no longer a manual edit
            transactionDao.updateMerchantNameById(id, oldName, LocalDateTime.now(), manuallyEdited = false)
        }
        return pairs.size
    }

    suspend fun captureBulkCategoryUndoSnapshot(
        merchantName: String,
        excludeId: Long,
        notBefore: LocalDateTime?,
    ): List<Pair<Long, String>> {
        val trimmed = merchantName.trim()
        if (trimmed.isEmpty()) return emptyList()
        val applySince = if (notBefore == null) 0 else 1
        val sinceCutoff = notBefore ?: EPOCH_NOT_BEFORE
        return transactionDao.getIdCategoryPairsForBulkCategoryUpdate(
            trimmed,
            excludeId,
            applySince,
            sinceCutoff,
        ).map { it.id to it.category }
    }

    suspend fun getBulkCategoryPreviewForMerchant(
        merchantName: String,
        excludeId: Long,
        notBefore: LocalDateTime?,
        limit: Int = 20,
    ): List<BulkCategoryPreviewDaoRow> {
        val trimmed = merchantName.trim()
        if (trimmed.isEmpty()) return emptyList()
        val applySince = if (notBefore == null) 0 else 1
        val sinceCutoff = notBefore ?: EPOCH_NOT_BEFORE
        return transactionDao.getBulkCategoryPreviewRows(
            trimmed,
            excludeId,
            applySince,
            sinceCutoff,
            limit,
        )
    }

    fun rememberBulkCategoryUndo(pairs: List<Pair<Long, String>>) {
        if (pairs.isEmpty()) return
        synchronized(undoLock) {
            bulkCategoryUndoStack.addFirst(pairs)
            while (bulkCategoryUndoStack.size > 3) bulkCategoryUndoStack.removeLast()
        }
    }

    suspend fun undoLastBulkCategoryUpdate(): Boolean {
        val pairs = synchronized(undoLock) { bulkCategoryUndoStack.removeFirstOrNull() } ?: return false
        for ((id, category) in pairs) {
            transactionDao.updateTransactionCategoryById(id, category, LocalDateTime.now())
        }
        return true
    }

    fun getAllTransactions(): Flow<List<TransactionEntity>> = 
        transactionDao.getAllTransactions()
    
    suspend fun getRefundsOf(originalId: Long): List<TransactionEntity> =
        transactionDao.getRefundsOf(originalId)

    suspend fun getTransactionById(id: Long): TransactionEntity? = 
        transactionDao.getTransactionById(id)
    
    fun getTransactionsBetweenDates(
        startDate: LocalDateTime,
        endDate: LocalDateTime
    ): Flow<List<TransactionEntity>> = 
        transactionDao.getTransactionsBetweenDates(startDate, endDate)
    
    fun getTransactionsBetweenDates(
        startDate: LocalDate,
        endDate: LocalDate
    ): Flow<List<TransactionEntity>> =
        transactionDao.getTransactionsBetweenDates(
            startDate.atStartOfDay(),
            endDate.atTime(23, 59, 59)
        )

    /**
     * Same as [getTransactionsBetweenDates] but for spend calculations: linked refund
     * rows are dropped and refunded amounts are deducted from their original expense.
     */
    fun getNetTransactionsBetweenDates(
        startDate: LocalDateTime,
        endDate: LocalDateTime
    ): Flow<List<TransactionEntity>> =
        kotlinx.coroutines.flow.combine(
            getTransactionsBetweenDates(startDate, endDate),
            observeRefundedByOriginal()
        ) { txs, refunded ->
            com.spendly.tracker.domain.usecase.RefundAdjustments.net(txs, refunded)
        }

    fun getNetTransactionsBetweenDates(
        startDate: LocalDate,
        endDate: LocalDate
    ): Flow<List<TransactionEntity>> =
        kotlinx.coroutines.flow.combine(
            getTransactionsBetweenDates(startDate, endDate),
            observeRefundedByOriginal()
        ) { txs, refunded ->
            com.spendly.tracker.domain.usecase.RefundAdjustments.net(txs, refunded)
        }

    /**
     * Gets transactions filtered at the database level for better performance.
     * Combines date range, currency, and transaction type filters to reduce memory usage.
     *
     * @param startDate Start of the date range (inclusive)
     * @param endDate End of the date range (inclusive)
     * @param currency Currency code to filter by (e.g., "INR", "USD")
     * @param transactionType Optional transaction type filter (null means all types)
     * @return Flow of filtered transactions
     */
    fun getTransactionsFiltered(
        startDate: LocalDate,
        endDate: LocalDate,
        currency: String,
        transactionType: TransactionType? = null
    ): Flow<List<TransactionEntity>> =
        transactionDao.getTransactionsFiltered(
            startDate.atStartOfDay(),
            endDate.atTime(23, 59, 59),
            currency,
            transactionType
        )
    
    fun getTransactionsByType(type: TransactionType): Flow<List<TransactionEntity>> = 
        transactionDao.getTransactionsByType(type)
    
    fun getTransactionsByCategory(category: String): Flow<List<TransactionEntity>> = 
        transactionDao.getTransactionsByCategory(category)

    suspend fun reassignTransactionsByCategory(oldCategory: String, newCategory: String) {
        transactionDao.updateAllTransactionsByCategory(oldCategory, newCategory, LocalDateTime.now())
    }

    fun searchTransactions(query: String): Flow<List<TransactionEntity>> =
        transactionDao.searchTransactions(query)

    fun getAllCurrencies(): Flow<List<String>> =
        transactionDao.getAllCurrencies()

    fun getCurrenciesForPeriod(startDate: LocalDateTime, endDate: LocalDateTime): Flow<List<String>> =
        transactionDao.getCurrenciesForPeriod(startDate, endDate)
    
    fun getAllCategories(): Flow<List<String>> =
        transactionDao.getAllCategories()

    fun getTodayCategories(): Flow<List<String>> {
        val start = LocalDate.now().atStartOfDay()
        val end = LocalDate.now().atTime(23, 59, 59)
        return transactionDao.getCategoriesUsedBetweenDates(start, end)
    }

    suspend fun getTodayTransactionCount(): Int {
        val start = LocalDate.now().atStartOfDay()
        val end = LocalDate.now().atTime(23, 59, 59)
        return transactionDao.getTransactionCountBetweenDates(start, end)
    }

    /**
     * Categories previously used for this merchant (saved mapping, past transactions, tags).
     */
    suspend fun getSuggestedCategoriesForMerchant(
        merchantName: String,
        excludeTransactionId: Long,
        merchantMappingCategory: String? = null
    ): List<String> {
        val fromTransactions = transactionDao.getCategoriesForMerchant(
            merchantName = merchantName,
            excludeTransactionId = excludeTransactionId
        )
        return buildList {
            merchantMappingCategory?.let { add(it) }
            addAll(fromTransactions)
        }.distinct()
    }

    /**
     * Gets the top N categories by usage count (number of transactions).
     * Useful for showing user's most frequently used categories in notifications.
     *
     * @param limit Maximum number of categories to return (default: 3)
     * @return List of category names ordered by usage count (most used first)
     */
    suspend fun getTopCategoriesByUsage(limit: Int = 3): List<String> =
        transactionDao.getTopCategoriesByUsage(limit)

    suspend fun getMajorityCategoryForMerchant(
        merchantName: String,
        minTransactions: Int = 3,
        minConfidencePct: Int = 60,
    ): String? {
        val stats = transactionDao.getTopCategoryStats(merchantName.trim()) ?: return null
        if (stats.total < minTransactions) return null
        val confidence = stats.count * 100 / stats.total
        return if (confidence >= minConfidencePct) stats.category else null
    }

    fun getAllMerchants(): Flow<List<String>> =
        transactionDao.getAllMerchants()

    fun getMonthlyTotalsForMerchant(merchantName: String): Flow<List<MerchantMonthlyTotal>> =
        transactionDao.getMonthlyTotalsForMerchant(merchantName)

    suspend fun getTotalAmountByTypeAndPeriod(
        type: TransactionType,
        startDate: LocalDateTime,
        endDate: LocalDateTime
    ): Double? = transactionDao.getTotalAmountByTypeAndPeriod(type, startDate, endDate)
    
    suspend fun insertTransaction(transaction: TransactionEntity): Long = 
        transactionDao.insertTransaction(transaction)
    
    suspend fun insertTransactions(transactions: List<TransactionEntity>) = 
        transactionDao.insertTransactions(transactions)
    
    suspend fun updateTransaction(transaction: TransactionEntity) =
        transactionDao.updateTransaction(transaction)

    suspend fun updateExcludedFromTracking(transactionId: Long, excluded: Boolean) =
        transactionDao.updateExcludedFromTracking(transactionId, excluded)
    
    suspend fun deleteTransaction(transaction: TransactionEntity, hardDelete: Boolean = false) {
        // Drop any inbound pointers so the linked counterpart doesn't keep a
        // dangling linked_transaction_id reference.
        transactionDao.clearLinksTo(transaction.id)
        transactionDao.clearRefundLinksTo(transaction.id)
        // A prepaid plan has no basis for recognition without its source payment —
        // cascade-delete it (and its allocations, via DB CASCADE) whether the payment
        // itself is soft- or hard-deleted.
        transaction.prepaidExpenseId?.let { prepaidExpenseDao.deleteById(it) }
        if (hardDelete) {
            transactionDao.deleteTransaction(transaction)
        } else {
            transactionDao.softDeleteTransaction(transaction.id)
        }
    }

    suspend fun deleteTransactionById(id: Long, hardDelete: Boolean = false) {
        transactionDao.clearLinksTo(id)
        transactionDao.clearRefundLinksTo(id)
        transactionDao.getTransactionById(id)?.prepaidExpenseId?.let { prepaidExpenseDao.deleteById(it) }
        if (hardDelete) {
            transactionDao.deleteTransactionById(id)
        } else {
            transactionDao.softDeleteTransaction(id)
        }
    }

    suspend fun deleteAllTransactions() =
        transactionDao.deleteAllTransactions()

    // Helper method to check if transaction exists by hash
    suspend fun getTransactionByHash(transactionHash: String): TransactionEntity? =
        transactionDao.getTransactionByHash(transactionHash)

    /** Stored transactions (deleted ones included) with any of [hashes]. */
    suspend fun getTransactionsByHashes(hashes: List<String>): List<TransactionEntity> =
        transactionDao.getTransactionsByHashes(hashes)

    /** The subset of [hashes] already stored — for bulk CSV dedup. */
    suspend fun getExistingHashes(hashes: List<String>): Set<String> =
        transactionDao.getTransactionsByHashes(hashes).map { it.transactionHash }.toSet()

    /**
     * Fallback identity lookup for reparse-in-place. See [TransactionDao.getTransactionBySmsAndSender].
     */
    suspend fun getTransactionBySmsAndSender(smsBody: String, smsSender: String): TransactionEntity? =
        transactionDao.getTransactionBySmsAndSender(smsBody, smsSender)

    /**
     * Reparse-in-place update for Full Resync. See [TransactionDao.updateParsedFieldsById].
     */
    suspend fun updateParsedFieldsById(
        id: Long,
        amount: BigDecimal,
        accountNumber: String?,
        balanceAfter: BigDecimal?,
        reference: String?,
        transactionHash: String,
        updatedAt: LocalDateTime,
    ): Int = transactionDao.updateParsedFieldsById(
        id = id,
        amount = amount,
        accountNumber = accountNumber,
        balanceAfter = balanceAfter,
        reference = reference,
        transactionHash = transactionHash,
        updatedAt = updatedAt,
    )

    suspend fun getTransactionByReference(reference: String): TransactionEntity? =
        transactionDao.getTransactionByReference(reference)

    suspend fun getUpiMatchCandidates(transaction: TransactionEntity): List<TransactionEntity> =
        transactionDao.getUpiMatchCandidates(
            transaction.currency,
            transaction.transactionType,
            transaction.amount,
            transaction.reference,
            transaction.dateTime.minusMinutes(UPI_SMS_MATCH_MINUTES),
            transaction.dateTime.plusMinutes(UPI_SMS_MATCH_MINUTES)
        )

    suspend fun getTransactionByAmountAndDate(
        amount: BigDecimal,
        dateStart: LocalDateTime,
        dateEnd: LocalDateTime
    ): List<TransactionEntity> =
        transactionDao.getTransactionByAmountAndDate(amount, dateStart, dateEnd)
    
    suspend fun undoDeleteTransaction(transaction: TransactionEntity) {
        transactionDao.updateTransaction(transaction.copy(isDeleted = false))
    }
    
    suspend fun updateCategoryForMerchant(
        merchantName: String,
        newCategory: String,
        notBefore: LocalDateTime? = null,
    ) {
        val applySince = if (notBefore == null) 0 else 1
        val sinceCutoff = notBefore ?: EPOCH_NOT_BEFORE
        transactionDao.updateCategoryForMerchant(
            merchantName,
            newCategory,
            LocalDateTime.now(),
            applySince,
            sinceCutoff,
        )
    }

    suspend fun bulkUpdateTypeAndTransferKindForMerchant(
        merchantName: String,
        type: TransactionType,
        transferKind: String?,
        excludeId: Long,
        notBefore: LocalDateTime?,
    ): Int {
        val trimmed = merchantName.trim()
        if (trimmed.isEmpty()) return 0
        val applySince = if (notBefore == null) 0 else 1
        val sinceCutoff = notBefore ?: EPOCH_NOT_BEFORE
        return transactionDao.bulkUpdateTypeAndTransferKindForMerchant(
            trimmed,
            type,
            transferKind,
            excludeId,
            LocalDateTime.now(),
            applySince,
            sinceCutoff,
        )
    }

    suspend fun updateMerchantNameForMerchant(oldMerchantName: String, newMerchantName: String) {
        transactionDao.updateMerchantNameForMerchant(oldMerchantName, newMerchantName, LocalDateTime.now())
    }

    suspend fun getOtherTransactionCountForMerchant(
        merchantName: String,
        excludeId: Long,
        notBefore: LocalDateTime? = null,
    ): Int {
        val trimmed = merchantName.trim()
        if (trimmed.isEmpty()) return 0
        val applySince = if (notBefore == null) 0 else 1
        val sinceCutoff = notBefore ?: EPOCH_NOT_BEFORE
        return transactionDao.getActiveTransactionCountForMerchant(
            trimmed,
            excludeId,
            applySince,
            sinceCutoff,
        )
    }

    suspend fun getSimilarTransactionsForMerchant(
        merchantName: String,
        excludeTransactionId: Long,
    ): List<TransactionEntity> {
        return transactionDao.getActiveTransactionsForMerchant(
            merchantName.trim(),
            excludeTransactionId,
        )
    }


    suspend fun findSimilarTransactionsForRename(
        originalMerchant: String,
        newMerchantName: String,
        excludeTransactionId: Long,
        originalSmsBody: String? = null,
    ): List<TransactionRenameCandidate> {
        val merchantMatches = findSimilarMerchantMatches(
            originalMerchant,
            newMerchantName,
            excludeTransactionId,
            originalSmsBody,
        )
        return merchantMatches.flatMap { match ->
            transactionDao.getActiveTransactionsForMerchant(
                match.sourceMerchant,
                excludeTransactionId,
            ).map { txn ->
                TransactionRenameCandidate(
                    transactionId = txn.id,
                    currentMerchantName = txn.merchantName,
                    similarityScore = match.similarityScore,
                    amount = txn.amount,
                    currency = txn.currency,
                    dateTime = txn.dateTime,
                    category = txn.category,
                )
            }
        }.sortedByDescending { it.dateTime }
    }

    suspend fun updateMerchantNameForTransaction(transactionId: Long, newMerchantName: String) {
        transactionDao.updateMerchantNameById(
            transactionId = transactionId,
            newMerchantName = newMerchantName,
            updatedAt = LocalDateTime.now(),
        )
    }

    private suspend fun findSimilarMerchantMatches(
        originalMerchant: String,
        newMerchantName: String,
        excludeTransactionId: Long,
        originalSmsBody: String? = null,
    ): List<MerchantRenameMatch> {
        val newTrim = newMerchantName.trim()
        val tokens = buildRenameSearchTokens(originalMerchant, newMerchantName)
        val candidates = transactionDao.getDistinctMerchantNamesForRenameCandidates(
            excludeId = excludeTransactionId,
            newName = newTrim,
            t0 = tokens[0],
            t1 = tokens[1],
            t2 = tokens[2],
            t3 = tokens[3],
            t4 = tokens[4],
            t5 = tokens[5],
            resultLimit = RENAME_CANDIDATE_SQL_LIMIT,
        )
        val merchantDetails = candidates.map { merchant ->
            MerchantRenameMatcher.MerchantMatchDetails(
                merchantName = merchant,
                transactionCount = 1,
                sample = MerchantRenameMatcher.MerchantSample(
                    amount = BigDecimal.ZERO,
                    currency = "",
                    dateTime = LocalDateTime.now(),
                    category = "",
                ),
                smsBody = transactionDao.getRepresentativeSmsBodyForMerchant(merchant),
            )
        }
        return MerchantRenameMatcher.findCandidates(
            originalMerchant = originalMerchant,
            newMerchantName = newMerchantName,
            merchantDetails = merchantDetails,
            originalSmsBody = originalSmsBody,
        )
    }

    suspend fun getDistinctMerchantNames(): List<String> {
        return transactionDao.getDistinctMerchantNames()
    }

    suspend fun getAllUsedTags(): List<String> {
        val flattened = transactionDao.getDistinctTagStrings()
            .flatMap { it.split(",") }
            .map { it.trim() }
            .filter { it.isNotBlank() }
        val counts = flattened.groupingBy { it }.eachCount()
        return counts.entries
            .sortedWith(
                compareByDescending<Map.Entry<String, Int>> { it.value }
                    .thenBy { it.key },
            )
            .map { it.key }
    }
    
    // Additional methods for Home screen
    data class MonthlyBreakdown(
        val total: BigDecimal,
        val income: BigDecimal,
        val expenses: BigDecimal
    )
    
    fun getCurrentMonthBreakdown(): Flow<MonthlyBreakdown> {
        val now = LocalDate.now()
        val startDate = now.withDayOfMonth(1).atStartOfDay()
        val endDate = now.atTime(23, 59, 59)

        return transactionDao.getTransactionsBetweenDates(startDate, endDate)
            .map { transactions ->
                val nonLoan = transactions.filter { it.loanId == null }
                val income = nonLoan
                    .filter { it.transactionType == TransactionType.INCOME }
                    .fold(BigDecimal.ZERO) { acc, transaction -> acc + transaction.amount }
                val expenses = nonLoan
                    .filter { it.transactionType == TransactionType.EXPENSE || it.transactionType == TransactionType.CREDIT }
                    .fold(BigDecimal.ZERO) { acc, transaction -> acc + transaction.amount }
                MonthlyBreakdown(
                    total = income - expenses,
                    income = income,
                    expenses = expenses
                )
            }
    }

    fun getCurrentMonthTotal(): Flow<BigDecimal> {
        return getCurrentMonthBreakdown().map { it.total }
    }
    
    fun getLastMonthBreakdown(): Flow<MonthlyBreakdown> {
        val now = LocalDate.now()
        val dayOfMonth = now.dayOfMonth
        val lastMonth = now.minusMonths(1)

        // Compare same period: if today is 10th, compare 1st-10th of last month
        val startDate = lastMonth.withDayOfMonth(1).atStartOfDay()
        val lastMonthMaxDay = min(dayOfMonth, lastMonth.lengthOfMonth())
        val endDate = lastMonth.withDayOfMonth(lastMonthMaxDay).atTime(23, 59, 59)

        return transactionDao.getTransactionsBetweenDates(startDate, endDate)
            .map { transactions ->
                val nonLoan = transactions.filter { it.loanId == null }
                val income = nonLoan
                    .filter { it.transactionType == TransactionType.INCOME }
                    .fold(BigDecimal.ZERO) { acc, transaction -> acc + transaction.amount }
                val expenses = nonLoan
                    .filter { it.transactionType == TransactionType.EXPENSE || it.transactionType == TransactionType.CREDIT }
                    .fold(BigDecimal.ZERO) { acc, transaction -> acc + transaction.amount }
                MonthlyBreakdown(
                    total = income - expenses,
                    income = income,
                    expenses = expenses
                )
            }
    }

    fun getLastMonthTotal(): Flow<BigDecimal> {
        return getLastMonthBreakdown().map { it.total }
    }

    // Currency-grouped breakdown methods
    fun getCurrentMonthBreakdownByCurrency(): Flow<Map<String, MonthlyBreakdown>> {
        val now = LocalDate.now()
        val startDate = now.withDayOfMonth(1).atStartOfDay()
        val endDate = now.atTime(23, 59, 59)

        return transactionDao.getTransactionsBetweenDates(startDate, endDate)
            .map { transactions ->
                transactions.filter { it.loanId == null }.groupBy { it.currency }.mapValues { (_, currencyTransactions) ->
                    val income = currencyTransactions
                        .filter { it.transactionType == TransactionType.INCOME }
                        .fold(BigDecimal.ZERO) { acc, transaction -> acc + transaction.amount }
                    val expenses = currencyTransactions
                        .filter { it.transactionType == TransactionType.EXPENSE || it.transactionType == TransactionType.CREDIT }
                        .fold(BigDecimal.ZERO) { acc, transaction -> acc + transaction.amount }
                    MonthlyBreakdown(
                        total = income - expenses,
                        income = income,
                        expenses = expenses
                    )
                }
            }
    }

    fun getLastMonthBreakdownByCurrency(): Flow<Map<String, MonthlyBreakdown>> {
        val now = LocalDate.now()
        val dayOfMonth = now.dayOfMonth
        val lastMonth = now.minusMonths(1)

        // Compare same period: if today is 10th, compare 1st-10th of last month
        val startDate = lastMonth.withDayOfMonth(1).atStartOfDay()
        val lastMonthMaxDay = min(dayOfMonth, lastMonth.lengthOfMonth())
        val endDate = lastMonth.withDayOfMonth(lastMonthMaxDay).atTime(23, 59, 59)

        return transactionDao.getTransactionsBetweenDates(startDate, endDate)
            .map { transactions ->
                transactions.filter { it.loanId == null }.groupBy { it.currency }.mapValues { (_, currencyTransactions) ->
                    val income = currencyTransactions
                        .filter { it.transactionType == TransactionType.INCOME }
                        .fold(BigDecimal.ZERO) { acc, transaction -> acc + transaction.amount }
                    val expenses = currencyTransactions
                        .filter { it.transactionType == TransactionType.EXPENSE || it.transactionType == TransactionType.CREDIT }
                        .fold(BigDecimal.ZERO) { acc, transaction -> acc + transaction.amount }
                    MonthlyBreakdown(
                        total = income - expenses,
                        income = income,
                        expenses = expenses
                    )
                }
            }
    }
    
    fun getRecentTransactions(limit: Int = 5): Flow<List<TransactionEntity>> {
        return transactionDao.getAllTransactions()
            .map { transactions ->
                transactions.take(limit)
            }
    }

    fun getTransactionsByAccount(bankName: String, accountLast4: String): Flow<List<TransactionEntity>> {
        return transactionDao.getTransactionsByAccount(bankName, accountLast4)
    }
    
    fun getTransactionsByAccountAndDateRange(
        bankName: String,
        accountLast4: String,
        startDate: LocalDateTime,
        endDate: LocalDateTime
    ): Flow<List<TransactionEntity>> {
        return transactionDao.getTransactionsByAccountAndDateRange(bankName, accountLast4, startDate, endDate)
    }

    // Methods for batch rule application
    suspend fun getAllTransactionsList(): List<TransactionEntity> {
        // Get all non-deleted transactions as a list (not Flow) for batch processing
        // Use a large date range to get all transactions
        val startDate = LocalDateTime.of(2000, 1, 1, 0, 0)
        val endDate = LocalDateTime.now().plusYears(10)
        return transactionDao.getTransactionsBetweenDatesList(startDate, endDate)
    }

    suspend fun getTransactionsBetweenDatesList(
        startDate: LocalDateTime,
        endDate: LocalDateTime,
    ): List<TransactionEntity> =
        transactionDao.getTransactionsBetweenDatesList(startDate, endDate)

    suspend fun getUncategorizedTransactions(
        from: LocalDate? = null,
        untilExclusive: LocalDate? = null,
    ): List<TransactionEntity> {
        val transactions = if (from == null && untilExclusive == null) {
            getAllTransactionsList()
        } else {
            val start = (from ?: LocalDate.of(1970, 1, 1)).atStartOfDay()
            val end = (untilExclusive ?: LocalDate.now().plusYears(10))
                .atStartOfDay()
                .minusSeconds(1)
            transactionDao.getTransactionsBetweenDatesList(start, end)
        }
        // "Others" is the parser's default bucket, so treat it as uncategorized.
        return transactions.filter { transaction ->
            transaction.category.isBlank() ||
                transaction.category.equals("Others", ignoreCase = true)
        }
    }

    suspend fun getUncategorizedTransactionCount(): Int =
        transactionDao.getUncategorizedTransactionCount().first()

    fun getUncategorizedTransactionSummary(): Flow<UncategorizedTransactionSummary> =
        combine(
            transactionDao.getUncategorizedTransactionCount(),
            transactionDao.getTrackedTransactionCount(),
        ) { uncategorizedCount, totalCount ->
            UncategorizedTransactionSummary(
                uncategorizedCount = uncategorizedCount,
                totalCount = totalCount,
            )
        }

    fun getUncategorizedTransactionSummaryForPeriod(
        startDate: LocalDateTime,
        endDate: LocalDateTime,
    ): Flow<UncategorizedTransactionSummary> =
        combine(
            transactionDao.getUncategorizedTransactionCountForPeriod(startDate, endDate),
            transactionDao.getTrackedTransactionCountForPeriod(startDate, endDate),
        ) { uncategorizedCount, totalCount ->
            UncategorizedTransactionSummary(
                uncategorizedCount = uncategorizedCount,
                totalCount = totalCount,
            )
        }

    // ========== Transaction Split Methods ==========

    /**
     * Gets a transaction with its splits.
     */
    fun getTransactionWithSplits(transactionId: Long): Flow<TransactionWithSplits?> =
        transactionSplitDao.getTransactionWithSplits(transactionId)

    /**
     * Gets transactions with their splits for a date range and currency.
     * Useful for analytics that need to consider split amounts by category.
     */
    fun getTransactionsWithSplitsFiltered(
        startDate: LocalDate,
        endDate: LocalDate,
        currency: String
    ): Flow<List<TransactionWithSplits>> =
        netOfRefunds(
            transactionSplitDao.getTransactionsWithSplitsFiltered(
                startDate.atStartOfDay(),
                endDate.atTime(23, 59, 59),
                currency
            )
        )

    /**
     * Gets transactions with their splits for a date range across all currencies.
     * Used for unified currency mode where all currencies are loaded and converted.
     */
    fun getTransactionsWithSplitsFiltered(
        startDate: LocalDate,
        endDate: LocalDate
    ): Flow<List<TransactionWithSplits>> =
        netOfRefunds(
            transactionSplitDao.getTransactionsWithSplitsAllCurrencies(
                startDate.atStartOfDay(),
                endDate.atTime(23, 59, 59)
            )
        )

    /** Live refund (INCOME) rows that are linked to an original expense. */
    fun observeLinkedRefunds(): Flow<List<TransactionEntity>> = transactionDao.observeLinkedRefunds()

    /** Refunded amount per original expense id, for netting spend in view models. */
    fun observeRefundedByOriginal(): Flow<Map<Long, java.math.BigDecimal>> =
        transactionDao.observeLinkedRefunds()
            .map { com.spendly.tracker.domain.usecase.RefundAdjustments.refundedByOriginal(it) }

    private fun netOfRefunds(
        source: Flow<List<TransactionWithSplits>>
    ): Flow<List<TransactionWithSplits>> =
        kotlinx.coroutines.flow.combine(source, observeRefundedByOriginal()) { txs, refunded ->
            com.spendly.tracker.domain.usecase.RefundAdjustments.netWithSplits(txs, refunded)
        }

    /**
     * Gets transactions with splits, including excluded rows, for analytics aggregates.
     */
    fun getTransactionsWithSplitsFilteredIncludingExcluded(
        startDate: LocalDate,
        endDate: LocalDate,
        currency: String
    ): Flow<List<TransactionWithSplits>> =
        transactionSplitDao.getTransactionsWithSplitsFilteredIncludingExcluded(
            startDate.atStartOfDay(),
            endDate.atTime(23, 59, 59),
            currency
        )

    /**
     * Gets transactions with splits across all currencies, including excluded rows.
     */
    fun getTransactionsWithSplitsAllCurrenciesIncludingExcluded(
        startDate: LocalDate,
        endDate: LocalDate
    ): Flow<List<TransactionWithSplits>> =
        transactionSplitDao.getTransactionsWithSplitsAllCurrenciesIncludingExcluded(
            startDate.atStartOfDay(),
            endDate.atTime(23, 59, 59)
        )

    /**
     * Gets a transaction with its splits synchronously.
     */
    suspend fun getTransactionWithSplitsSync(transactionId: Long): TransactionWithSplits? =
        transactionSplitDao.getTransactionWithSplitsSync(transactionId)

    /**
     * Gets splits for a specific transaction.
     */
    fun getSplitsForTransaction(transactionId: Long): Flow<List<TransactionSplitEntity>> =
        transactionSplitDao.getSplitsForTransaction(transactionId)

    /**
     * Checks if a transaction has splits.
     */
    suspend fun hasSplits(transactionId: Long): Boolean =
        transactionSplitDao.hasSplits(transactionId)

    /**
     * Saves splits for a transaction, replacing any existing splits.
     */
    suspend fun saveSplits(transactionId: Long, splits: List<TransactionSplitEntity>) {
        // Delete existing splits
        transactionSplitDao.deleteSplitsForTransaction(transactionId)
        // Insert new splits
        if (splits.isNotEmpty()) {
            transactionSplitDao.insertSplits(splits.map { it.copy(transactionId = transactionId) })
        }
    }

    /**
     * Removes all splits from a transaction.
     */
    suspend fun removeSplits(transactionId: Long) {
        transactionSplitDao.deleteSplitsForTransaction(transactionId)
    }

    /**
     * Inserts a single split.
     */
    suspend fun insertSplit(split: TransactionSplitEntity): Long =
        transactionSplitDao.insertSplit(split)

    /**
     * Updates a split.
     */
    suspend fun updateSplit(split: TransactionSplitEntity) =
        transactionSplitDao.updateSplit(split)

    /**
     * Deletes a single split.
     */
    suspend fun deleteSplit(split: TransactionSplitEntity) =
        transactionSplitDao.deleteSplit(split)

    // ── Receipt methods ──

    suspend fun insertReceipts(transactionId: Long, filePaths: List<String>) {
        val entities = filePaths.map { path ->
            TransactionReceiptEntity(transactionId = transactionId, filePath = path)
        }
        transactionReceiptDao.insertReceipts(entities)
    }

    suspend fun getReceiptsForTransaction(transactionId: Long): List<TransactionReceiptEntity> =
        transactionReceiptDao.getReceiptsForTransaction(transactionId)

    suspend fun deleteReceipt(receiptId: Long) =
        transactionReceiptDao.deleteReceipt(receiptId)

    suspend fun deleteReceiptsForTransaction(transactionId: Long) =
        transactionReceiptDao.deleteReceiptsForTransaction(transactionId)

    fun getPendingSelfTransfers(): Flow<List<TransactionEntity>> =
        transactionDao.getPendingSelfTransfers()

    fun getPendingSelfTransferCount(): Flow<Int> =
        transactionDao.getPendingSelfTransferCount()

    suspend fun updateTransferKind(id: Long, transferKind: String) {
        val updatedAt = LocalDateTime.now()
        if (transferKind == com.spendly.tracker.data.database.entity.TransferKind.SELF_TRANSFER) {
            transactionDao.updateTransferKindAndCategory(id, transferKind, "", updatedAt)
        } else {
            transactionDao.updateTransferKind(id, transferKind, updatedAt)
        }
    }

    /**
     * Re-derives the `date_time` of past transactions from their stored SMS body text,
     * for transactions whose date currently reflects the SMS receipt/scan timestamp
     * instead of the date printed inside the message (see [com.spendly.parser.core.bank.BankParser.extractMessageDateTime]).
     * Only rows where the re-parsed date differs from the stored one are updated.
     */
    suspend fun reconcileTransactionDatesFromSms(): TransactionDateReconciliationResult {
        val candidates = transactionDao.getTransactionsForDateReconciliation()
        var updated = 0
        var unchanged = 0
        var unparsable = 0
        val now = LocalDateTime.now()

        for (row in candidates) {
            val parser = com.spendly.parser.core.bank.BankParserFactory.getParser(row.smsSender ?: "", row.smsBody)
                ?: row.bankName?.let { com.spendly.parser.core.bank.BankParserFactory.getParserByName(it) }

            val extractedMillis = parser?.extractMessageDateTime(row.smsBody)
            if (extractedMillis == null) {
                unparsable++
                continue
            }

            val extractedDateTime = LocalDateTime.ofInstant(
                java.time.Instant.ofEpochMilli(extractedMillis),
                java.time.ZoneId.systemDefault()
            )

            if (extractedDateTime == row.dateTime) {
                unchanged++
                continue
            }

            transactionDao.updateTransactionDateTime(row.id, extractedDateTime, now)
            updated++
        }

        return TransactionDateReconciliationResult(
            scanned = candidates.size,
            updated = updated,
            unchanged = unchanged,
            unparsable = unparsable
        )
    }
}

data class UncategorizedTransactionSummary(
    val uncategorizedCount: Int,
    val totalCount: Int,
)

/** Summary of [TransactionRepository.reconcileTransactionDatesFromSms]. */
data class TransactionDateReconciliationResult(
    val scanned: Int,
    val updated: Int,
    val unchanged: Int,
    val unparsable: Int,
)
