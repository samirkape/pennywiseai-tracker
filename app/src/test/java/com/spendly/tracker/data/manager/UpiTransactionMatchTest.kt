package com.spendly.tracker.data.manager

import com.spendly.tracker.data.database.entity.TransactionEntity
import com.spendly.tracker.data.database.entity.TransactionType
import com.spendly.tracker.receiver.UpiNotificationParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.math.BigDecimal
import java.time.LocalDateTime

class UpiTransactionMatchTest {
    private val time = LocalDateTime.of(2026, 1, 1, 12, 0)
    private val notification = TransactionEntity(
        id = 1, amount = BigDecimal("250"), currency = "INR", dateTime = time,
        transactionType = TransactionType.EXPENSE, merchantName = "Sample Store",
        category = "Shopping", smsSender = UpiNotificationParser.PHONE_PE,
        smsBody = "You paid ₹250 to Sample Store", transactionHash = "notification"
    )
    private val sms = notification.copy(
        id = 2, amount = BigDecimal("250.00"), dateTime = time.plusMinutes(3),
        merchantName = "Masked label", smsSender = "TESTBK", bankName = "Sample Bank",
        smsBody = "UPI debit of INR 250.00", accountNumber = "0000",
        balanceAfter = BigDecimal("1000"), transactionHash = "sms"
    )

    @Test
    fun matchesEitherArrivalOrderIncludingAnSmsAfterTheFallback() {
        assertEquals(sms, findUpiCounterpart(notification, listOf(sms)))
        assertEquals(notification, findUpiCounterpart(sms, listOf(notification)))
        val renamed = notification.copy(merchantName = "My label", merchantManuallyEdited = true)
        val merged = renamed.withUpiSources(sms)
        assertEquals(notification.id, merged.id)
        assertEquals("My label", merged.merchantName)
        assertEquals(sms.bankName, merged.bankName)
        assertEquals(sms.accountNumber, merged.accountNumber)
        assertEquals(sms.balanceAfter, merged.balanceAfter)
        assertEquals(sms.transactionHash, merged.transactionHash)
        assertEquals(sms.smsBody, merged.smsBody)
    }

    @Test
    fun prefersAnExactReferenceEvenForAnSmsOutsideTheTimeWindow() {
        val referenced = notification.copy(reference = "123456789012")
        val exact = sms.copy(reference = referenced.reference, dateTime = time.plusHours(1))
        assertEquals(exact, findUpiCounterpart(referenced, listOf(sms, exact)))
        assertEquals(referenced, findUpiCounterpart(exact, listOf(referenced)))
    }

    @Test
    fun requiresOnePlausibleUpiMatchAndRejectsConflictingReferences() {
        assertNull(findUpiCounterpart(notification, listOf(sms, sms.copy(id = 3))))
        assertNull(findUpiCounterpart(notification, listOf(sms.copy(smsBody = "Card payment of INR 250.00"))))
        assertNull(findUpiCounterpart(notification, listOf(sms.copy(dateTime = time.plusHours(1)))))
        assertNull(
            findUpiCounterpart(
                notification.copy(reference = "123456789012"),
                listOf(sms.copy(reference = "123456789013"))
            )
        )
    }
}
