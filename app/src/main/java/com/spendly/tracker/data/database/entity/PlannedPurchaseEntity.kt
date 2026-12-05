package com.spendly.tracker.data.database.entity

import androidx.room.Embedded
import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.Relation
import com.spendly.tracker.domain.usecase.PlannedPurchaseCategory
import com.spendly.tracker.domain.usecase.PurchaseFundingSource
import java.math.BigDecimal
import java.time.LocalDateTime

@Entity(
    tableName = "planned_purchases",
    indices = [Index("currency", "priority"), Index("transactionHash", unique = true)],
)
data class PlannedPurchaseEntity(
    @PrimaryKey val id: String,
    val currency: String,
    val name: String,
    val price: BigDecimal,
    val neededBy: String?,
    val plannedFor: String?,
    val priority: Long,
    val skipped: Boolean = false,
    // Keep the link if the transaction is removed so the user can review it.
    val transactionHash: String? = null,
    @ColumnInfo(defaultValue = "'OPTIONAL'")
    val category: PlannedPurchaseCategory = PlannedPurchaseCategory.OPTIONAL,
    val requiredBy: String? = null,
    @ColumnInfo(defaultValue = "'SET_ASIDE'")
    val fundingSource: PurchaseFundingSource = PurchaseFundingSource.SET_ASIDE,
)

@Entity(tableName = "purchase_funding")
data class PurchaseFundingEntity(
    @PrimaryKey val currency: String,
    val startedAt: LocalDateTime,
    val openingFunds: BigDecimal,
)

@Entity(tableName = "purchase_protected_rates", primaryKeys = ["currency", "effectiveMonth"])
data class PurchaseProtectedRateEntity(
    val currency: String,
    val effectiveMonth: String,
    val percent: Int,
)

data class PurchaseFundingWithRates(
    @Embedded val funding: PurchaseFundingEntity,
    @Relation(parentColumn = "currency", entityColumn = "currency")
    val rates: List<PurchaseProtectedRateEntity>,
)
