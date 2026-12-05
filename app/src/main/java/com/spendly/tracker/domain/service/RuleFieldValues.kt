package com.spendly.tracker.domain.service

import com.spendly.tracker.data.database.entity.TransactionEntity
import com.spendly.tracker.domain.model.rule.TransactionField
import java.time.format.DateTimeFormatter
import java.util.Locale

private val ruleTimeFormatter = DateTimeFormatter.ofPattern("HH:mm", Locale.ROOT)

internal fun TransactionField.readFrom(transaction: TransactionEntity, smsText: String? = null): String =
    when (this) {
        TransactionField.AMOUNT -> transaction.amount.toString()
        TransactionField.TYPE -> transaction.transactionType.name
        TransactionField.CATEGORY -> transaction.category.orEmpty()
        TransactionField.MERCHANT -> transaction.merchantName
        TransactionField.NARRATION -> transaction.description.orEmpty()
        TransactionField.SMS_TEXT -> smsText?.trim()?.takeIf { it.isNotEmpty() } ?: transaction.smsBody.orEmpty()
        TransactionField.SMS_SENDER -> transaction.smsSender.orEmpty()
        TransactionField.BANK_NAME -> transaction.bankName.orEmpty()
        TransactionField.TRANSACTION_HOUR -> transaction.dateTime.hour.toString().padStart(2, '0')
        TransactionField.TRANSACTION_TIME -> transaction.dateTime.format(ruleTimeFormatter)
        TransactionField.TRANSACTION_DAY_OF_WEEK -> transaction.dateTime.dayOfWeek.value.toString()
        TransactionField.TRANSACTION_DAY_OF_MONTH -> transaction.dateTime.dayOfMonth.toString().padStart(2, '0')
        TransactionField.TRANSACTION_DATE -> transaction.dateTime.toLocalDate().toString()
        TransactionField.SEARCHABLE_TEXT -> QuickKeywordRuleMatcher.buildSearchableText(transaction, smsText)
        TransactionField.TAGS -> transaction.tags
        TransactionField.CURRENCY -> transaction.currency
        TransactionField.ACCOUNT_LAST4 -> transaction.accountNumber.orEmpty().trim().takeLast(4)
        TransactionField.FROM_ACCOUNT_LAST4 -> transaction.fromAccount.orEmpty().trim().takeLast(4)
        TransactionField.TO_ACCOUNT_LAST4 -> transaction.toAccount.orEmpty().trim().takeLast(4)
        TransactionField.REFERENCE -> transaction.reference.orEmpty()
        TransactionField.BALANCE_AFTER -> transaction.balanceAfter?.toString().orEmpty()
    }
