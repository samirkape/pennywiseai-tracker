package com.spendly.tracker.data.manager

import android.util.Log
import com.spendly.parser.core.MessageTemplates
import com.spendly.parser.core.ParsedTransaction
import com.spendly.parser.core.bank.BankParserFactory
import com.spendly.tracker.data.preferences.TaughtSenderAutoAddStore
import com.spendly.tracker.data.preferences.TaughtTemplatesStore
import com.spendly.tracker.data.repository.CardRepository
import com.spendly.tracker.data.repository.UnrecognizedSmsRepository
import kotlinx.coroutines.CancellationException
import java.time.ZoneId
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Reads a message with the templates the user taught, and books it when they
 * confirm (#279). Booking goes through [SmsTransactionProcessor], the same path
 * a bank parser takes, so duplicate detection, merchant mappings and rules all
 * still apply.
 */
@Singleton
class TaughtMessageBooker @Inject constructor(
    private val processor: SmsTransactionProcessor,
    private val templates: TaughtTemplatesStore,
    private val unrecognizedSms: UnrecognizedSmsRepository,
    private val cards: CardRepository,
    private val autoAddStore: TaughtSenderAutoAddStore,
) {
    enum class Outcome {
        /** A new transaction. */
        SAVED,

        /** Nothing to do: already booked, deleted before, or blocked by the user's own settings. */
        SETTLED,

        /** It couldn't be saved. The message stays where it is so nothing is lost. */
        FAILED,
    }

    /** What a taught template reads in this message. A bank parser that reads it always wins. */
    fun read(sender: String, body: String, timestamp: Long): ParsedTransaction? {
        val forSender = templates.forSender(sender)
        if (forSender.isEmpty() || builtInReads(sender, body, timestamp)) return null
        return MessageTemplates.matchAny(forSender, body, sender, timestamp)
    }

    /** Books a waiting message and clears it from the unrecognized list on success. */
    suspend fun bookWaiting(unrecognizedSmsId: Long): Outcome {
        val sms = unrecognizedSms.getById(unrecognizedSmsId) ?: return Outcome.SETTLED
        val timestamp = sms.receivedAt.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        return bookMessage(sms.sender, sms.smsBody, timestamp, unrecognizedSmsId)
    }

    /**
     * Reads a message afresh, so it reflects the templates as they are now, and
     * books it. A failure leaves the message in the list for the user to retry.
     */
    suspend fun bookMessage(
        sender: String,
        body: String,
        timestamp: Long,
        unrecognizedSmsId: Long? = null,
    ): Outcome {
        val parsed = read(sender, body, timestamp)
        // A bank parser that now reads the message means there is nothing left to teach.
        if (parsed == null) return if (builtInReads(sender, body, timestamp)) Outcome.SETTLED else Outcome.FAILED
        val outcome = attempt { book(parsed) } ?: Outcome.FAILED
        // A message the user confirmed, read by their template, counts toward offering automatic adding.
        if (outcome == Outcome.SAVED) {
            attempt { autoAddStore.recordConfirmation(TaughtTemplatesStore.normalize(sender)) }
        }
        if (outcome != Outcome.FAILED && unrecognizedSmsId != null) {
            runCatching { unrecognizedSms.deleteMessage(unrecognizedSmsId) }
        }
        return outcome
    }

    /** Books [parsed]. */
    suspend fun book(parsed: ParsedTransaction): Outcome {
        val result = save(parsed)
        return when {
            result.success -> Outcome.SAVED
            result.reason in SETTLED_REASONS -> Outcome.SETTLED
            result.reason?.startsWith("Blocked by rule") == true -> Outcome.SETTLED
            else -> Outcome.FAILED
        }
    }

    /**
     * Adds a message on its own, for a sender the user switched automatic adding on for, through
     * the same save as a confirmed one: duplicates, ignored accounts, blocking and category rules apply.
     *
     * Null means nothing was decided and the caller offers the message as usual: the switch is off,
     * the message is older than the switch, text from this sender was seen before, no template reads
     * it, or saving failed. A result means the message is dealt with: saved, or skipped on purpose
     * (duplicate, deleted before, ignored account, blocked by one of the user's rules). Never counts
     * as a confirmation.
     *
     * Deliberately live-only: the scan worker keeps booking bank-parser matches, and a message this
     * sender already sent (waiting, settled or dismissed) is never added on its own.
     */
    suspend fun autoAdd(
        sender: String,
        body: String,
        timestamp: Long,
    ): SmsTransactionProcessor.ProcessingResult? {
        val since = autoAddStore.onSince(TaughtTemplatesStore.normalize(sender)) ?: return null
        if (timestamp < since) return null
        // Any row for this text, waiting, settled or dismissed, means it was seen: a redelivery,
        // a re-post, or text the user dismissed. A failed lookup counts as seen.
        if (attempt { unrecognizedSms.exists(sender, body) } != false) return null
        val parsed = read(sender, body, timestamp) ?: return null
        val result = attempt { save(parsed) } ?: return null
        val settled = result.reason in SETTLED_REASONS ||
            result.reason?.startsWith("Blocked by rule") == true
        if (!result.success && !settled) return null
        return result
    }

    private suspend fun save(parsed: ParsedTransaction): SmsTransactionProcessor.ProcessingResult {
        // A card the app knows moves its linked account, and ignoring that account covers it.
        val isCard = parsed.accountLast4?.let { cards.getCard(parsed.bankName, it) } != null
        val toSave = if (isCard && !parsed.isFromCard) parsed.copy(isFromCard = true) else parsed
        return processor.saveParsedTransaction(toSave, toSave.smsBody)
    }

    /** A database error here is a booking that failed, not a crash of the screen that asked for it. */
    private inline fun <T> attempt(block: () -> T): T? = try {
        block()
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Log.e(TAG, "Couldn't book a taught message", e)
        null
    }

    private fun builtInReads(sender: String, body: String, timestamp: Long): Boolean =
        BankParserFactory.getParsers(sender).any { it.parse(body, sender, timestamp) != null }

    private companion object {
        const val TAG = "TaughtMessageBooker"
        val SETTLED_REASONS = setOf("Duplicate transaction", "Transaction was previously deleted")
    }
}
