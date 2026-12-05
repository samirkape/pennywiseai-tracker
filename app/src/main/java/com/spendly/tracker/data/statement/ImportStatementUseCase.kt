package com.spendly.tracker.data.statement

import android.content.Context
import android.net.Uri
import androidx.room.withTransaction
import com.spendly.parser.core.ParsedTransaction
import com.spendly.tracker.data.database.SpendlyDatabase
import com.spendly.tracker.data.database.entity.AccountBalanceEntity
import com.spendly.tracker.data.database.entity.TransactionEntity
import com.spendly.tracker.data.preferences.UserPreferencesRepository
import com.spendly.tracker.data.repository.AccountBalanceRepository
import com.spendly.tracker.data.repository.TransactionRepository
import com.spendly.tracker.widget.WidgetRefresher
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.time.LocalDateTime
import java.time.LocalTime
import javax.inject.Inject

/**
 * Statement import in three steps: read the file (a supported bank PDF,
 * or any bank's .xlsx/.csv through a column mapping), [preview] what it would
 * change without writing, then [commit] the rows the user kept and
 * [balanceCheck] the statement's closing balance against the account's.
 */
class ImportStatementUseCase @Inject constructor(
    private val transactionRepository: TransactionRepository,
    private val accountBalanceRepository: AccountBalanceRepository,
    private val preferences: UserPreferencesRepository,
    private val database: SpendlyDatabase,
    @ApplicationContext private val context: Context
) {
    sealed interface PdfRead {
        data class Parsed(val transactions: List<ParsedTransaction>) : PdfRead
        data class Error(val message: String) : PdfRead
        /** The statement PDF is locked; ask for its password ([wrongPassword]: the last one failed). */
        data class PasswordRequired(val wrongPassword: Boolean) : PdfRead
    }

    suspend fun readPdf(uri: Uri, password: String? = null): PdfRead = withContext(Dispatchers.IO) {
        try {
            val text = PdfTextExtractor.extractText(context, uri, password)
            val parser = PdfParserFactory.getParser(text)
                ?: return@withContext PdfRead.Error(
                    "Unsupported statement format. Supported: Google Pay, PhonePe, Paytm, slice, ICICI Bank."
                )
            val parsed = parser.parse(text)
            if (parsed.isEmpty()) {
                PdfRead.Error("No transactions found in the statement.")
            } else {
                PdfRead.Parsed(parsed)
            }
        } catch (e: PdfPasswordRequiredException) {
            PdfRead.PasswordRequired(e.wrongPassword)
        } catch (e: Exception) {
            PdfRead.Error("Couldn't read this PDF. Make sure it's a valid statement file.")
        }
    }

    /** A spreadsheet the user can fix; [message] says what's wrong. */
    class UnreadableFileException(message: String) : Exception(message)

    /** The spreadsheet's rows; throws [UnreadableFileException] for a file the user can fix. */
    suspend fun readTable(uri: Uri): List<List<String>> = withContext(Dispatchers.IO) {
        fun unreadable(message: String) = UnreadableFileException(message)
        val bytes = context.contentResolver.openInputStream(uri)?.use { input ->
            input.readNBytesCompat(MAX_FILE_BYTES + 1).takeIf { it.size <= MAX_FILE_BYTES }
                ?: throw unreadable("This file is too large to import (max 20 MB).")
        } ?: throw unreadable("Couldn't read the selected file.")
        val rows = try {
            StatementTableParser.readTable(bytes)
        } catch (e: OutOfMemoryError) {
            throw unreadable("This file is too large to import.")
        } catch (e: StatementTableParser.LegacyXlsException) {
            throw unreadable(e.message ?: "Save it as .xlsx or .csv and import that.")
        } catch (e: StatementTableParser.TooManyRowsException) {
            throw unreadable("This statement has more than ${XlsxReader.MAX_ROWS} rows. Export a shorter period and import that.")
        } catch (e: XlsxReader.Date1904Exception) {
            throw unreadable("This workbook uses the 1904 date system. Save it as .csv and import that.")
        }
        if (rows.none { row -> row.any(String::isNotBlank) }) {
            throw unreadable("No rows found in this file.")
        }
        rows
    }

    suspend fun savedMappings(): Map<String, StatementColumnMapping> =
        StatementTableParser.decodeMappings(preferences.statementColumnMappings.first())

    suspend fun saveMapping(rows: List<List<String>>, mapping: StatementColumnMapping) {
        val signature = StatementTableParser.signature(rows.getOrNull(mapping.headerRow).orEmpty())
        if (signature.isEmpty()) return
        val updated = savedMappings() + (signature to mapping)
        preferences.setStatementColumnMappings(StatementTableParser.encodeMappings(updated))
    }

    /** Accounts a statement can belong to (credit cards included; their balance isn't checked). */
    suspend fun accounts(): List<AccountBalanceEntity> =
        accountBalanceRepository.getAllLatestBalances().first()
            .sortedBy { "${it.bankName} ${it.accountLast4}".lowercase() }

    /** The currency a statement's rows are tagged with. */
    fun currencyOf(account: AccountBalanceEntity): String = account.currency

    suspend fun baseCurrency(): String = preferences.baseCurrency.first()

    /** Matches [parsed] against stored transactions exactly as [commit] will, writing nothing. */
    suspend fun preview(parsed: List<ParsedTransaction>): StatementImportPlan = withContext(Dispatchers.IO) {
        StatementImportProcessor(repositoryStore()).plan(parsed)
    }

    /**
     * Imports [parsed], adding only the rows at [keep] (the preview's new rows
     * the user left ticked). Matching runs again inside one database
     * transaction so an SMS saved or edited while the preview was open is
     * matched as it is now, never overwritten with the preview's copy or
     * duplicated.
     */
    suspend fun commit(parsed: List<ParsedTransaction>, keep: Set<Int>): StatementImportResult.Success =
        withContext(Dispatchers.IO) {
            val result = database.withTransaction {
                val processor = StatementImportProcessor(repositoryStore())
                val plan = processor.plan(parsed)
                val excluded = plan.rows.indices.toSet() - keep
                processor.apply(plan, excluded)
            }
            WidgetRefresher.refreshTransactionWidgets(context)
            result
        }

    /**
     * The account a PDF statement is about: the one account with the rows'
     * bank name (and last 4, when the statement prints it). Null when it's
     * ambiguous or unknown.
     */
    suspend fun resolveAccount(parsed: List<ParsedTransaction>): AccountBalanceEntity? {
        val bank = parsed.map { it.bankName }.distinct().singleOrNull() ?: return null
        val last4 = parsed.mapNotNull { it.accountLast4 }.distinct().let { if (it.size > 1) return null else it.singleOrNull() }
        return accounts()
            .filter { it.bankName.equals(bank, ignoreCase = true) && (last4 == null || it.accountLast4 == last4) }
            .singleOrNull()
    }

    /**
     * Statement's closing balance vs the app's for [account] at the end of the
     * statement's last day. Null when there's nothing to compare: no balance in
     * the statement, no account, a credit card (its statement balance is what's
     * owed, not held), or a statement in another currency.
     */
    suspend fun balanceCheck(parsed: List<ParsedTransaction>, account: AccountBalanceEntity?): StatementBalanceCheck? {
        account ?: return null
        if (account.isCreditCard) return null
        val currency = currencyOf(account)
        val closing = StatementBalanceCheck.closingRow(parsed.filter { it.currency == currency }) ?: return null
        val asOf = StatementBalanceCheck.dateOf(closing)
        val end = asOf.atTime(LocalTime.MAX)
        return withContext(Dispatchers.IO) {
            val bank = account.bankName
            val last4 = account.accountLast4
            val statementBalance = closing.balance!!
            val appBalance = accountBalanceRepository.balanceAsOf(bank, last4, end)
            val latest = accountBalanceRepository.getLatestBalance(bank, last4)
            StatementBalanceCheck(
                bankName = bank,
                accountLast4 = last4,
                accountLabel = account.displayLabel,
                currency = currency,
                asOf = asOf,
                statementBalance = statementBalance,
                appBalance = appBalance,
                correction = StatementBalanceCheck.correctionFor(
                    statementBalance = statementBalance,
                    appBalance = appBalance,
                    currentBalance = latest?.balance,
                    isManual = accountBalanceRepository.isManualAccount(bank, last4),
                    recordedAfterStatement = latest != null && latest.timestamp > end
                )
            )
        }
    }

    /**
     * "Set balance": recomputes the check and writes its correction in one
     * transaction, so a balance SMS landing after the result screen opened is
     * read rather than overwritten. Returns the fresh check (null: nothing written).
     */
    suspend fun applyBalance(parsed: List<ParsedTransaction>, account: AccountBalanceEntity): StatementBalanceCheck? =
        withContext(Dispatchers.IO) {
            database.withTransaction {
                val check = balanceCheck(parsed, account) ?: return@withTransaction null
                val target = check.correction ?: return@withTransaction null
                // Dated at the statement's end (never in the future) so a later
                // bank balance still wins.
                val at = minOf(check.asOf.atTime(LocalTime.MAX), LocalDateTime.now())
                accountBalanceRepository.setCurrentBalance(check.bankName, check.accountLast4, target, at)
                check
            }
        }

    private fun repositoryStore() = object : StatementImportProcessor.TransactionStore {
        override suspend fun getTransactionsByHashes(hashes: List<String>): List<TransactionEntity> =
            transactionRepository.getTransactionsByHashes(hashes)

        override suspend fun getTransactionsBetween(start: LocalDateTime, end: LocalDateTime): List<TransactionEntity> =
            transactionRepository.getTransactionsBetweenDatesList(start, end)

        override suspend fun updateTransaction(transaction: TransactionEntity) {
            transactionRepository.updateTransaction(transaction)
        }

        override suspend fun insertTransactions(transactions: List<TransactionEntity>) {
            transactionRepository.insertTransactions(transactions)
        }
    }

    companion object {
        private const val MAX_FILE_BYTES = 20 * 1024 * 1024

        private fun java.io.InputStream.readNBytesCompat(limit: Int): ByteArray {
            val out = java.io.ByteArrayOutputStream()
            val buffer = ByteArray(8192)
            while (out.size() < limit) {
                val n = read(buffer, 0, minOf(buffer.size, limit - out.size()))
                if (n < 0) break
                out.write(buffer, 0, n)
            }
            return out.toByteArray()
        }
    }
}

/** Label for pickers and the balance check: "HDFC ••1234". */
val AccountBalanceEntity.displayLabel: String
    get() = "$bankName ••$accountLast4"
