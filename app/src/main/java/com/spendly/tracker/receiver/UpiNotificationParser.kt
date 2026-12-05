package com.spendly.tracker.receiver

import com.spendly.parser.core.ParsedTransaction
import com.spendly.parser.core.TransactionType

internal object UpiNotificationParser {
    const val PHONE_PE = "PhonePe"
    const val GOOGLE_PAY = "Google Pay"
    val senders = listOf(PHONE_PE, GOOGLE_PAY)

    private const val AMOUNT = """(?:₹|Rs\.?|INR)\s*((?:\d{1,3}(?:,\d{2})*,\d{3}|\d+)(?:\.\d{1,2})?)"""
    private const val PARTY = """([^\n]+?)"""
    private val outgoing = listOf(
        """(?:you\s+)?(?:paid|sent)\s+$AMOUNT\s+to\s+$PARTY""",
        """$AMOUNT\s+(?:paid|sent)\s+to\s+$PARTY""",
        """payment of\s+$AMOUNT\s+to\s+$PARTY\s+(?:was\s+)?successful"""
    ).map { Regex("^$it$", RegexOption.IGNORE_CASE) }

    private val incoming = listOf(
        """(?:you\s+)?received\s+$AMOUNT\s+from\s+$PARTY""",
        """$AMOUNT\s+received\s+from\s+$PARTY"""
    ).map { Regex("^$it$", RegexOption.IGNORE_CASE) }

    private val paidYou = Regex("^$PARTY\\s+paid you\\s+$AMOUNT$", RegexOption.IGNORE_CASE)
    private val phonePePaid = Regex("^payment of $AMOUNT successful by $PARTY$", RegexOption.IGNORE_CASE)
    private val phonePeAutoPay = Regex("^auto[ -]?pay successful!?$", RegexOption.IGNORE_CASE)
    private val phonePeAutoDebit = Regex(
        "^$AMOUNT has been auto-debited towards $PARTY$", RegexOption.IGNORE_CASE
    )
    private val unsuccessful = Regex(
        """\b(?:request(?:ed|s)?|pending|failed|declined|cancelled|canceled|unsuccessful|reversed|cashback|reminder)\b|\bnot\s+(?:paid|successful)\b""",
        RegexOption.IGNORE_CASE
    )
    private val reference = Regex(
        """\b(?:UPI\s+(?:ref(?:erence)?|transaction\s+id)|UTR|RRN)\s*(?:no\.?|number)?\s*[:#-]?\s*(\d{12})\b""",
        RegexOption.IGNORE_CASE
    )

    fun supports(sender: String): Boolean = sender == PHONE_PE || sender == GOOGLE_PAY

    fun parse(text: String, sender: String, timestamp: Long): ParsedTransaction? {
        if (!supports(sender) || unsuccessful.containsMatchIn(text)) return null

        val lines = text.lineSequence().map { it.trim().trimEnd('.') }.filter { it.isNotBlank() }.toList()
        val candidates = lines + lines.joinToString(" ")
        val ref = reference.find(text)?.groupValues?.get(1)
        if (sender == PHONE_PE) {
            lines.firstNotNullOfOrNull(phonePePaid::matchEntire)?.let { confirmation ->
                val (_, amount, payer) = confirmation.groupValues
                // The same title is used when the phone's owner pays someone else.
                if (lines.any { it.equals("$payer has paid you", ignoreCase = true) }) {
                    return transaction(amount, payer, TransactionType.INCOME, ref, text, sender, timestamp)
                }
            }
            if (lines.any(phonePeAutoPay::matches)) {
                lines.firstNotNullOfOrNull(phonePeAutoDebit::matchEntire)?.let {
                    return transaction(it.groupValues[1], it.groupValues[2], TransactionType.EXPENSE, ref, text, sender, timestamp)
                }
            }
        }
        for (candidate in candidates) {
            val payment = candidate.substring(0, reference.find(candidate)?.range?.first ?: candidate.length)
                .trimEnd(' ', ',', '.', '-', '•')
            outgoing.firstNotNullOfOrNull { it.matchEntire(payment) }?.let {
                return transaction(it.groupValues[1], it.groupValues[2], TransactionType.EXPENSE, ref, text, sender, timestamp)
            }
            incoming.firstNotNullOfOrNull { it.matchEntire(payment) }?.let {
                return transaction(it.groupValues[1], it.groupValues[2], TransactionType.INCOME, ref, text, sender, timestamp)
            }
            paidYou.matchEntire(payment)?.let {
                return transaction(it.groupValues[2], it.groupValues[1], TransactionType.INCOME, ref, text, sender, timestamp)
            }
        }
        return null
    }

    private fun transaction(
        rawAmount: String,
        merchant: String,
        type: TransactionType,
        reference: String?,
        text: String,
        sender: String,
        timestamp: Long
    ): ParsedTransaction? {
        val amount = rawAmount.replace(",", "").toBigDecimalOrNull()?.takeIf { it.signum() > 0 } ?: return null
        val transaction = ParsedTransaction(
            amount = amount,
            type = type,
            merchant = merchant,
            reference = reference,
            accountLast4 = null,
            balance = null,
            smsBody = text,
            sender = sender,
            timestamp = timestamp,
            bankName = sender
        )
        // Separate identical legitimate payments when the app omits the reference.
        val identity = reference ?: "$timestamp|$text"
        return transaction.copy(transactionHash = transaction.copy(smsBody = "$type|$identity").generateTransactionId())
    }
}
