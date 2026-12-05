package com.spendly.tracker.data.database.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.google.gson.annotations.SerializedName
import com.spendly.tracker.domain.model.Beneficiary
import com.spendly.tracker.domain.model.Recurrence
import com.spendly.tracker.domain.model.SpendingFlexibility
import com.spendly.tracker.domain.model.SpendingNature
import java.math.BigDecimal
import java.time.LocalDateTime

@Entity(
    tableName = "transactions",
    indices = [
        Index(value = ["transaction_hash"], unique = true),
        Index(value = ["linked_transaction_id"]),
        Index(value = ["prepaid_expense_id"]),
        Index(value = ["refund_of_transaction_id"]),
        Index(value = ["merchant_name", "date_time"])
    ]
)
data class TransactionEntity(
    @PrimaryKey(autoGenerate = true)
    @ColumnInfo(name = "id")
    val id: Long = 0,
    
    @ColumnInfo(name = "amount")
    val amount: BigDecimal,
    
    @ColumnInfo(name = "merchant_name")
    val merchantName: String,
    
    @ColumnInfo(name = "category")
    val category: String,
    
    @ColumnInfo(name = "transaction_type")
    val transactionType: TransactionType,
    
    @ColumnInfo(name = "date_time")
    val dateTime: LocalDateTime,
    
    @SerializedName(value = "description", alternate = ["notes"])
    @ColumnInfo(name = "description")
    val description: String? = null,
    
    @ColumnInfo(name = "sms_body")
    val smsBody: String? = null,
    
    @ColumnInfo(name = "bank_name")
    val bankName: String? = null,
    
    @ColumnInfo(name = "sms_sender")
    val smsSender: String? = null,
    
    @ColumnInfo(name = "account_number")
    val accountNumber: String? = null,
    
    @ColumnInfo(name = "balance_after")
    val balanceAfter: BigDecimal? = null,
    
    @ColumnInfo(name = "transaction_hash", defaultValue = "")
    val transactionHash: String,
    
    @ColumnInfo(name = "is_recurring")
    val isRecurring: Boolean = false,
    
    @ColumnInfo(name = "is_deleted", defaultValue = "0")
    val isDeleted: Boolean = false,

    @ColumnInfo(name = "is_excluded_from_tracking", defaultValue = "0")
    val isExcludedFromTracking: Boolean = false,
    
    @ColumnInfo(name = "created_at")
    val createdAt: LocalDateTime = LocalDateTime.now(),
    
    @ColumnInfo(name = "updated_at")
    val updatedAt: LocalDateTime = LocalDateTime.now(),

    @ColumnInfo(name = "currency", defaultValue = "INR")
    val currency: String = "INR",

    @ColumnInfo(name = "from_account")
    val fromAccount: String? = null,

    @ColumnInfo(name = "to_account")
    val toAccount: String? = null,

    @ColumnInfo(name = "reference")
    val reference: String? = null,

    @ColumnInfo(name = "loan_id", defaultValue = "NULL")
    val loanId: Long? = null,

    @ColumnInfo(name = "receipt_path", defaultValue = "NULL")
    val receiptPath: String? = null,

    @ColumnInfo(name = "budget_category", defaultValue = "NULL")
    val budgetCategory: String? = null,

    @ColumnInfo(name = "budget_impact_type", defaultValue = "NULL")
    val budgetImpactType: BudgetImpactType? = null,

    @ColumnInfo(name = "group_id", defaultValue = "NULL")
    val groupId: Long? = null,

    @ColumnInfo(name = "profile_id", defaultValue = "NULL")
    val profileId: Long? = null,

    @ColumnInfo(name = "tags", defaultValue = "")
    val tags: String = "",

    @ColumnInfo(name = "linked_transaction_id", defaultValue = "NULL")
    val linkedTransactionId: Long? = null,

    @ColumnInfo(name = "transfer_kind", defaultValue = "NULL")
    val transferKind: String? = null,

    @ColumnInfo(name = "prepaid_expense_id", defaultValue = "NULL")
    val prepaidExpenseId: Long? = null,

    /**
     * True when the user manually changed this transaction's date/time via the
     * date/time picker in Transaction Details, overriding the date originally
     * parsed from the SMS. Used to show a "manually edited" indicator so users
     * aren't confused when it no longer matches the SMS text.
     */
    @ColumnInfo(name = "date_manually_edited", defaultValue = "0")
    val dateManuallyEdited: Boolean = false,

    /**
     * True when the user manually renamed this transaction's merchant, overriding
     * the name originally extracted from the SMS. Reparse passes (e.g. Full Resync)
     * must not overwrite the merchant name while this is set.
     */
    @ColumnInfo(name = "merchant_manually_edited", defaultValue = "0")
    val merchantManuallyEdited: Boolean = false,

    /**
     * True when the user manually changed this transaction's category, overriding
     * the category originally derived from parsing/rules. Reparse passes must not
     * overwrite the category while this is set.
     */
    @ColumnInfo(name = "category_manually_edited", defaultValue = "0")
    val categoryManuallyEdited: Boolean = false,

    /**
     * True when the user manually changed this transaction's type (e.g. Expense to
     * Investment), overriding the type originally derived from parsing. Reparse passes
     * must not overwrite the transaction type while this is set.
     */
    @ColumnInfo(name = "transaction_type_manually_edited", defaultValue = "0")
    val transactionTypeManuallyEdited: Boolean = false,

    /**
     * True when the user manually changed this transaction's amount, overriding the
     * amount originally extracted from the SMS. Reparse passes (background rescan /
     * Full Resync) must not overwrite the amount while this is set.
     */
    @ColumnInfo(name = "amount_manually_edited", defaultValue = "0")
    val amountManuallyEdited: Boolean = false,

    /**
     * For an INCOME row that reverses an earlier expense: the id of that original
     * expense. Linked refunds are netted out of spend and budgets against the
     * original's date.
     */
    @ColumnInfo(name = "refund_of_transaction_id", defaultValue = "NULL")
    val refundOfTransactionId: Long? = null,

    /**
     * True when the user explicitly linked or unlinked this refund. Auto-matching
     * must not touch the refund link while this is set.
     */
    @ColumnInfo(name = "refund_link_manually_edited", defaultValue = "0")
    val refundLinkManuallyEdited: Boolean = false,

    /**
     * User correction of the inferred spending nature. `null` means "use the
     * inferred value"; a value (including UNKNOWN) is an explicit override.
     */
    @ColumnInfo(name = "spending_nature_override", defaultValue = "NULL")
    val spendingNatureOverride: SpendingNature? = null,

    /** User correction of the inferred flexibility. `null` means inferred. */
    @ColumnInfo(name = "spending_flexibility_override", defaultValue = "NULL")
    val spendingFlexibilityOverride: SpendingFlexibility? = null,

    /** User correction of the inferred beneficiary. `null` means inferred. */
    @ColumnInfo(name = "beneficiary_override", defaultValue = "NULL")
    val beneficiaryOverride: Beneficiary? = null,

    /** User correction of the inferred recurrence. `null` means inferred. */
    @ColumnInfo(name = "recurrence_override", defaultValue = "NULL")
    val recurrenceOverride: Recurrence? = null,

    /**
     * Optional user correction of the generic subcategory. Kept separate from
     * tags so the brief can use a stable label without exposing free-form text.
     */
    @ColumnInfo(name = "subcategory_override", defaultValue = "NULL")
    val subcategoryOverride: String? = null
)

/**
 * Kinds of transfer-like records. Stored as raw strings in `transfer_kind`.
 * - CC_BILL_PAYMENT: credit card bill payment (the debit leg from a bank account
 *   and / or the credit leg on the card). These rows are excluded from spend.
 * - SELF_TRANSFER: a transfer between the user's own accounts (excluded from spend).
 * - OTHERS_TRANSFER: a transfer to someone else's account (included in spend tracking).
 */
object TransferKind {
    const val CC_BILL_PAYMENT = "CC_BILL_PAYMENT"
    const val SELF_TRANSFER = "SELF_TRANSFER"
    /** Auto-detected as a possible self-transfer; awaiting user confirmation. */
    const val SELF_TRANSFER_PENDING = "SELF_TRANSFER_PENDING"
    const val OTHERS_TRANSFER = "OTHERS_TRANSFER"
}

enum class BudgetImpactType {
    DEDUCT_SPENT,
    ADD_TO_LIMIT
}

enum class TransactionType {
    INCOME,     // Money received
    EXPENSE,    // Money spent from accounts
    CREDIT,     // Credit card purchases
    TRANSFER,   // Between own accounts
    INVESTMENT  // Mutual funds, stocks, etc.
}