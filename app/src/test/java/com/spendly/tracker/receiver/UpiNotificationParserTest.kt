package com.spendly.tracker.receiver

import com.spendly.parser.core.TransactionType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Test

class UpiNotificationParserTest {
    @Test
    fun parsesOutgoingGooglePayWithReference() {
        val text = "You paid ₹1,240.50 to Sample Store\nUPI reference: 123456789012"
        val parsed = requireNotNull(UpiNotificationParser.parse(text, UpiNotificationParser.GOOGLE_PAY, 1000))
        assertEquals("1240.50", parsed.amount.toPlainString())
        assertEquals("Sample Store", parsed.merchant)
        assertEquals(TransactionType.EXPENSE, parsed.type)
        assertEquals("123456789012", parsed.reference)
        assertEquals(parsed.transactionHash, UpiNotificationParser.parse(text, parsed.sender, 2000)?.transactionHash)
    }

    @Test
    fun parsesSplitPhonePeNotification() {
        val text = "Received ₹600\nfrom Sample Shop"
        val parsed = requireNotNull(UpiNotificationParser.parse(text, UpiNotificationParser.PHONE_PE, 1000))
        assertEquals(TransactionType.INCOME, parsed.type)
        assertEquals("Sample Shop", parsed.merchant)
        assertNotEquals(parsed.transactionHash, UpiNotificationParser.parse(text, parsed.sender, 2000)?.transactionHash)
    }

    @Test
    fun skipsRequestsFailedPaymentsAndOtherSenders() {
        val sender = UpiNotificationParser.PHONE_PE
        assertNull(UpiNotificationParser.parse("Sample Shop requested ₹600", sender, 1000))
        assertNull(UpiNotificationParser.parse("You paid ₹600 to Sample Shop\nPayment failed", sender, 1000))
        assertNull(UpiNotificationParser.parse("You paid ₹600 to Sample Shop", "Unknown", 1000))
    }

    @Test
    fun ignoresPhonePePaymentConfirmationWithoutDirection() {
        val title = "Payment of ₹60 successful by Sample Person"
        val body = "Sample Person has made a payment using UPI Lite."
        assertNull(UpiNotificationParser.parse("$title\n$body", UpiNotificationParser.PHONE_PE, 1000))
        assertNull(UpiNotificationParser.parse(title, UpiNotificationParser.PHONE_PE, 1000))
    }

    @Test
    fun parsesPhonePeCompletedPaymentAndAutopay() {
        val sender = UpiNotificationParser.PHONE_PE
        val incoming = "Payment of ₹125 successful by Sample Person\nSample Person has paid you."
        val outgoing = "AutoPay successful!\n₹299 has been auto-debited towards Sample Subscription."
        val credit = requireNotNull(UpiNotificationParser.parse(incoming, sender, 1000))
        val debit = requireNotNull(UpiNotificationParser.parse(outgoing, sender, 1000))
        assertEquals(TransactionType.INCOME, credit.type)
        assertEquals("Sample Person", credit.merchant)
        assertEquals("125", credit.amount.toPlainString())
        assertEquals(TransactionType.EXPENSE, debit.type)
        assertEquals("Sample Subscription", debit.merchant)
        assertEquals("299", debit.amount.toPlainString())
        assertNull(UpiNotificationParser.parse(outgoing.replace("successful", "pending"), sender, 1000))
    }
}
