package com.spendly.tracker.data.manager

import com.spendly.tracker.data.database.entity.TransactionEntity
import com.spendly.tracker.receiver.UpiNotificationParser

private val upiSms = Regex("""\b(?:UPI|VPA|UTR|RRN)\b""", RegexOption.IGNORE_CASE)
private val upiReference = Regex("""\d{12}""")
internal const val UPI_SMS_MATCH_MINUTES = 5L

internal val TransactionEntity.isUpiNotification: Boolean
    get() = UpiNotificationParser.supports(smsSender.orEmpty())

internal fun TransactionEntity.couldBeUpiSms(): Boolean =
    upiSms.containsMatchIn(smsBody.orEmpty()) || reference?.matches(upiReference) == true

internal fun findUpiCounterpart(
    incoming: TransactionEntity,
    candidates: List<TransactionEntity>
): TransactionEntity? {
    val compatible = candidates.filter {
        incoming.isUpiNotification != it.isUpiNotification &&
            incoming.currency == it.currency && incoming.amount.compareTo(it.amount) == 0 &&
            incoming.transactionType == it.transactionType
    }
    if (incoming.reference != null) {
        val exact = compatible.filter { it.reference == incoming.reference }
        if (exact.isNotEmpty()) return exact.singleOrNull()
    }
    return compatible.singleOrNull {
        val sms = if (incoming.isUpiNotification) it else incoming
        (incoming.reference == null || it.reference == null) &&
            upiSms.containsMatchIn(sms.smsBody.orEmpty()) &&
            isNearUpiNotification(sms, if (incoming.isUpiNotification) incoming else it)
    }
}

private fun isNearUpiNotification(sms: TransactionEntity, notification: TransactionEntity): Boolean =
    sms.dateTime >= notification.dateTime.minusMinutes(2) &&
        sms.dateTime <= notification.dateTime.plusMinutes(UPI_SMS_MATCH_MINUTES)

internal fun TransactionEntity.withUpiSources(
    bankSms: TransactionEntity
): TransactionEntity = copy(
    dateTime = if (dateManuallyEdited) dateTime else bankSms.dateTime,
    smsBody = bankSms.smsBody,
    smsSender = bankSms.smsSender,
    bankName = bankSms.bankName,
    accountNumber = bankSms.accountNumber,
    balanceAfter = bankSms.balanceAfter,
    fromAccount = bankSms.fromAccount,
    toAccount = bankSms.toAccount,
    reference = bankSms.reference ?: reference,
    transactionHash = bankSms.transactionHash
)
