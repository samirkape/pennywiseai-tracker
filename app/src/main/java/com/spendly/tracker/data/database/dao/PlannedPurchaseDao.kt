package com.spendly.tracker.data.database.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert
import com.spendly.tracker.data.database.entity.PlannedPurchaseEntity
import com.spendly.tracker.data.database.entity.PurchaseFundingEntity
import com.spendly.tracker.data.database.entity.PurchaseFundingWithRates
import com.spendly.tracker.data.database.entity.PurchaseProtectedRateEntity
import com.spendly.tracker.data.database.entity.TransactionEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface PlannedPurchaseDao {
    @Query("SELECT * FROM planned_purchases WHERE currency = :currency ORDER BY priority, id")
    fun observePurchases(currency: String): Flow<List<PlannedPurchaseEntity>>

    @Query("SELECT COUNT(*) FROM planned_purchases WHERE currency = :currency AND skipped = 0 AND transactionHash IS NULL")
    fun observeOpenCount(currency: String): Flow<Int>

    @Query("SELECT * FROM planned_purchases WHERE currency = :currency ORDER BY priority, id")
    suspend fun getPurchases(currency: String): List<PlannedPurchaseEntity>

    @Query("SELECT * FROM planned_purchases WHERE id = :id")
    suspend fun getPurchase(id: String): PlannedPurchaseEntity?

    @Query("SELECT * FROM planned_purchases WHERE transactionHash = :hash")
    suspend fun getLinkedPurchase(hash: String): PlannedPurchaseEntity?

    @Query("SELECT * FROM planned_purchases")
    suspend fun getAllPurchases(): List<PlannedPurchaseEntity>

    @Upsert
    suspend fun savePurchase(purchase: PlannedPurchaseEntity)

    @Query("DELETE FROM planned_purchases")
    suspend fun deleteAllPurchases()

    @Transaction
    @Query("SELECT * FROM purchase_funding WHERE currency = :currency")
    fun observeFunding(currency: String): Flow<PurchaseFundingWithRates?>

    @Query("SELECT * FROM purchase_funding WHERE currency = :currency")
    suspend fun getFunding(currency: String): PurchaseFundingEntity?

    @Query("SELECT * FROM purchase_funding")
    suspend fun getAllFunding(): List<PurchaseFundingEntity>

    @Upsert
    suspend fun saveFunding(funding: PurchaseFundingEntity)

    @Query("DELETE FROM purchase_funding")
    suspend fun deleteAllFunding()

    @Query("SELECT * FROM purchase_protected_rates")
    suspend fun getAllProtectedRates(): List<PurchaseProtectedRateEntity>

    @Upsert
    suspend fun saveProtectedRate(rate: PurchaseProtectedRateEntity)

    @Query("DELETE FROM purchase_protected_rates")
    suspend fun deleteAllProtectedRates()

    @Query("""
        SELECT * FROM transactions
        WHERE currency = :currency AND is_deleted = 0 AND is_excluded_from_tracking = 0
        AND ((date_time >= :from AND date_time < :until) OR transaction_hash IN (
            SELECT transactionHash FROM planned_purchases
            WHERE currency = :currency AND transactionHash IS NOT NULL
        ))
        ORDER BY date_time DESC
    """)
    fun observeTransactions(
        currency: String,
        from: String,
        until: String,
    ): Flow<List<TransactionEntity>>
}
