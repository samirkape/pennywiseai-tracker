package com.spendly.tracker.data.database.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import com.spendly.tracker.data.database.entity.SubscriptionSuggestionEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface SubscriptionSuggestionDao {
    @Query("SELECT * FROM subscription_suggestions WHERE status = 'PENDING' ORDER BY observedAt DESC")
    fun observePending(): Flow<List<SubscriptionSuggestionEntity>>

    @Query("SELECT COUNT(*) FROM subscription_suggestions WHERE status = 'PENDING'")
    fun observePendingCount(): Flow<Int>

    @Query("SELECT * FROM subscription_suggestions WHERE `key` = :key")
    suspend fun find(key: String): SubscriptionSuggestionEntity?

    @Upsert
    suspend fun save(suggestion: SubscriptionSuggestionEntity)

    @Query("SELECT * FROM subscription_suggestions")
    suspend fun getAllSuggestions(): List<SubscriptionSuggestionEntity>

    @Query("DELETE FROM subscription_suggestions WHERE `key` = :key")
    suspend fun delete(key: String)

    @Query("DELETE FROM subscription_suggestions")
    suspend fun deleteAll()
}
