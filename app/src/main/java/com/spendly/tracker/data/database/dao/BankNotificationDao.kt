package com.spendly.tracker.data.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.spendly.tracker.data.database.entity.BankNotificationEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface BankNotificationDao {
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(notification: BankNotificationEntity): Long

    @Query(
        """
        UPDATE bank_notifications
        SET processed = :processed, transaction_id = :transactionId
        WHERE id = :id
        """
    )
    suspend fun updateStatus(id: Long, processed: Boolean, transactionId: Long?)

    @Query("SELECT * FROM bank_notifications WHERE processed = 0 ORDER BY posted_at ASC")
    suspend fun getUnprocessed(): List<BankNotificationEntity>

    @Query("SELECT * FROM bank_notifications WHERE id = :id AND processed = 0")
    suspend fun getPending(id: Long): BankNotificationEntity?

    @Query("SELECT EXISTS(SELECT 1 FROM bank_notifications WHERE transaction_id = :id AND sender_alias IN (:senders))")
    suspend fun hasLinkedNotification(id: Long, senders: List<String>): Boolean

    @Query("SELECT * FROM bank_notifications ORDER BY posted_at ASC")
    fun getAllNotifications(): Flow<List<BankNotificationEntity>>

    @Query("DELETE FROM bank_notifications")
    suspend fun deleteAllNotifications()

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertOrReplace(notification: BankNotificationEntity): Long
}
