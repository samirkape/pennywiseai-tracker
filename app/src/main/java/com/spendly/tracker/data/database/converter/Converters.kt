package com.spendly.tracker.data.database.converter

import androidx.room.TypeConverter
import com.spendly.tracker.data.database.entity.BudgetGroupType
import com.spendly.tracker.data.database.entity.BudgetImpactType
import com.spendly.tracker.data.database.entity.BudgetPeriodType
import com.spendly.tracker.data.database.entity.ContributionSource
import com.spendly.tracker.data.database.entity.GoalStatus
import com.spendly.tracker.data.database.entity.GoalTrackingMode
import com.spendly.tracker.data.database.entity.GoalType
import com.spendly.tracker.data.database.entity.SubscriptionState
import com.spendly.tracker.data.database.entity.LoanDirection
import com.spendly.tracker.data.database.entity.LoanStatus
import com.spendly.tracker.data.database.entity.TransactionType
import com.spendly.tracker.domain.model.Beneficiary
import com.spendly.tracker.domain.model.Recurrence
import com.spendly.tracker.domain.model.SpendingFlexibility
import com.spendly.tracker.domain.model.SpendingNature
import java.math.BigDecimal
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

class Converters {
    // Handle both ISO format (2025-08-01T18:17:16) and space format (2025-08-01 18:17:16)
    private val dateTimeFormatter = DateTimeFormatter.ISO_LOCAL_DATE_TIME
    private val dateTimeFormatterWithSpace = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")
    private val dateFormatter = DateTimeFormatter.ISO_LOCAL_DATE
    
    @TypeConverter
    fun fromBigDecimal(value: BigDecimal?): String? {
        return value?.toString()
    }
    
    @TypeConverter
    fun toBigDecimal(value: String?): BigDecimal? {
        return value?.let { BigDecimal(it) }
    }
    
    @TypeConverter
    fun fromLocalDateTime(value: LocalDateTime?): String? {
        return value?.format(dateTimeFormatter)
    }
    
    @TypeConverter
    fun toLocalDateTime(value: String?): LocalDateTime? {
        return value?.let { dateStr ->
            try {
                // Try ISO format first (with 'T')
                LocalDateTime.parse(dateStr, dateTimeFormatter)
            } catch (e: Exception) {
                // Fall back to space format
                LocalDateTime.parse(dateStr, dateTimeFormatterWithSpace)
            }
        }
    }
    
    @TypeConverter
    fun fromLocalDate(value: LocalDate?): String? {
        return value?.format(dateFormatter)
    }
    
    @TypeConverter
    fun toLocalDate(value: String?): LocalDate? {
        return value?.let { dateString ->
            // Handle invalid dates
            if (dateString == "0000-00-00" || dateString.isBlank()) {
                return null
            }
            try {
                LocalDate.parse(dateString, dateFormatter)
            } catch (e: Exception) {
                android.util.Log.w("Converters", "Invalid date format: $dateString", e)
                null
            }
        }
    }
    
    @TypeConverter
    fun fromTransactionType(value: TransactionType): String {
        return value.name
    }
    
    @TypeConverter
    fun toTransactionType(value: String): TransactionType {
        return TransactionType.valueOf(value)
    }
    
    @TypeConverter
    fun fromSubscriptionState(value: SubscriptionState): String {
        return value.name
    }

    @TypeConverter
    fun toSubscriptionState(value: String): SubscriptionState {
        return SubscriptionState.valueOf(value)
    }

    @TypeConverter
    fun fromBudgetPeriodType(value: BudgetPeriodType): String {
        return value.name
    }

    @TypeConverter
    fun toBudgetPeriodType(value: String): BudgetPeriodType {
        return BudgetPeriodType.valueOf(value)
    }

    @TypeConverter
    fun fromBudgetGroupType(value: BudgetGroupType): String {
        return value.name
    }

    @TypeConverter
    fun toBudgetGroupType(value: String): BudgetGroupType {
        return BudgetGroupType.valueOf(value)
    }

    @TypeConverter
    fun fromBudgetImpactType(value: BudgetImpactType?): String? {
        return value?.name
    }

    @TypeConverter
    fun toBudgetImpactType(value: String?): BudgetImpactType? {
        return value?.let { BudgetImpactType.valueOf(it) }
    }

    @TypeConverter
    fun fromLoanDirection(value: LoanDirection): String {
        return value.name
    }

    @TypeConverter
    fun toLoanDirection(value: String): LoanDirection {
        return LoanDirection.valueOf(value)
    }

    @TypeConverter
    fun fromLoanStatus(value: LoanStatus): String {
        return value.name
    }

    @TypeConverter
    fun toLoanStatus(value: String): LoanStatus {
        return LoanStatus.valueOf(value)
    }

    @TypeConverter
    fun fromGoalType(value: GoalType): String = value.name

    @TypeConverter
    fun toGoalType(value: String): GoalType = GoalType.valueOf(value)

    @TypeConverter
    fun fromGoalStatus(value: GoalStatus): String = value.name

    @TypeConverter
    fun toGoalStatus(value: String): GoalStatus = GoalStatus.valueOf(value)

    @TypeConverter
    fun fromGoalTrackingMode(value: GoalTrackingMode): String = value.name

    @TypeConverter
    fun toGoalTrackingMode(value: String): GoalTrackingMode = GoalTrackingMode.valueOf(value)

    @TypeConverter
    fun fromContributionSource(value: ContributionSource): String = value.name

    @TypeConverter
    fun toContributionSource(value: String): ContributionSource = ContributionSource.valueOf(value)

    // Classification overrides are nullable: null means "use the inferred value".

    @TypeConverter
    fun fromSpendingNature(value: SpendingNature?): String? = value?.name

    @TypeConverter
    fun toSpendingNature(value: String?): SpendingNature? =
        value?.let { SpendingNature.valueOf(it) }

    @TypeConverter
    fun fromSpendingFlexibility(value: SpendingFlexibility?): String? = value?.name

    @TypeConverter
    fun toSpendingFlexibility(value: String?): SpendingFlexibility? =
        value?.let { SpendingFlexibility.valueOf(it) }

    @TypeConverter
    fun fromBeneficiary(value: Beneficiary?): String? = value?.name

    @TypeConverter
    fun toBeneficiary(value: String?): Beneficiary? =
        value?.let { Beneficiary.valueOf(it) }

    @TypeConverter
    fun fromRecurrence(value: Recurrence?): String? = value?.name

    @TypeConverter
    fun toRecurrence(value: String?): Recurrence? =
        value?.let { Recurrence.valueOf(it) }
}