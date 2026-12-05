package com.spendly.tracker.data.repository

import com.spendly.tracker.data.database.dao.AccountBalanceDao
import com.spendly.tracker.data.database.entity.AccountBalanceEntity
import com.spendly.tracker.data.database.entity.ProfileEntity
import kotlinx.coroutines.flow.Flow
import java.math.BigDecimal
import java.time.LocalDateTime
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class AccountBalanceRepository @Inject constructor(
    private val accountBalanceDao: AccountBalanceDao
) {
    
    suspend fun insertBalance(balance: AccountBalanceEntity): Long {
        return accountBalanceDao.insertBalance(balance)
    }
    
    suspend fun getLatestBalance(bankName: String, accountLast4: String): AccountBalanceEntity? {
        return accountBalanceDao.getLatestBalance(bankName, accountLast4)
    }
    
    fun getLatestBalanceFlow(bankName: String, accountLast4: String): Flow<AccountBalanceEntity?> {
        return accountBalanceDao.getLatestBalanceFlow(bankName, accountLast4)
    }
    
    fun getAllLatestBalances(): Flow<List<AccountBalanceEntity>> {
        return accountBalanceDao.getAllLatestBalances()
    }
    
    fun getTotalBalance(): Flow<BigDecimal?> {
        return accountBalanceDao.getTotalBalance()
    }
    
    fun getBalanceHistory(
        bankName: String,
        accountLast4: String,
        startDate: LocalDateTime,
        endDate: LocalDateTime
    ): Flow<List<AccountBalanceEntity>> {
        return accountBalanceDao.getBalanceHistory(bankName, accountLast4, startDate, endDate)
    }
    
    fun getAccountCount(): Flow<Int> {
        return accountBalanceDao.getAccountCount()
    }
    
    suspend fun deleteOldBalances(beforeDate: LocalDateTime): Int {
        return accountBalanceDao.deleteOldBalances(beforeDate)
    }
    
    suspend fun updateBalance(balance: AccountBalanceEntity) {
        accountBalanceDao.updateBalance(balance)
    }
    
    suspend fun deleteBalance(balance: AccountBalanceEntity) {
        accountBalanceDao.deleteBalance(balance)
    }
    
    /**
     * Inserts a balance record from a transaction if it has balance information.
     * Preserves the existing account's profileId if one exists.
     */
    suspend fun insertBalanceFromTransaction(
        bankName: String?,
        accountLast4: String?,
        balance: BigDecimal?,
        creditLimit: BigDecimal? = null,
        timestamp: LocalDateTime,
        transactionId: Long?,
        isCreditCard: Boolean = false
    ) {
        if (bankName != null && accountLast4 != null && (balance != null || creditLimit != null)) {
            val existing = getLatestBalance(bankName, accountLast4)
            val balanceEntity = AccountBalanceEntity(
                bankName = bankName,
                accountLast4 = accountLast4,
                balance = balance ?: BigDecimal.ZERO,
                timestamp = timestamp,
                transactionId = transactionId,
                creditLimit = creditLimit,
                isCreditCard = isCreditCard,
                profileId = existing?.profileId ?: ProfileEntity.PERSONAL_ID
            )
            insertBalance(balanceEntity)
        }
    }

    /**
     * Inserts a balance update from a balance notification SMS.
     * Preserves the existing account's profileId if one exists.
     */
    suspend fun insertBalanceUpdate(
        bankName: String,
        accountLast4: String,
        balance: BigDecimal,
        timestamp: LocalDateTime,
        smsSource: String? = null,
        sourceType: String? = null,
        currency: String = "INR"
    ): Long {
        val existing = getLatestBalance(bankName, accountLast4)
        val balanceEntity = AccountBalanceEntity(
            bankName = bankName,
            accountLast4 = accountLast4,
            balance = balance,
            timestamp = timestamp,
            transactionId = null,
            smsSource = smsSource?.take(500),  // Limit to 500 chars
            sourceType = sourceType,
            currency = currency,
            profileId = existing?.profileId ?: ProfileEntity.PERSONAL_ID
        )
        return insertBalance(balanceEntity)
    }
    
    suspend fun getBalanceHistoryForAccount(bankName: String, accountLast4: String): List<AccountBalanceEntity> {
        return accountBalanceDao.getBalanceHistoryForAccount(bankName, accountLast4)
    }
    
    suspend fun deleteBalanceById(id: Long) {
        accountBalanceDao.deleteBalanceById(id)
    }
    
    suspend fun updateBalanceById(id: Long, newBalance: BigDecimal) {
        accountBalanceDao.updateBalanceById(id, newBalance)
    }
    
    suspend fun getBalanceCountForAccount(bankName: String, accountLast4: String): Int {
        return accountBalanceDao.getBalanceCountForAccount(bankName, accountLast4)
    }

    fun getBalancesFromDate(startDate: LocalDateTime): Flow<List<AccountBalanceEntity>> {
        return accountBalanceDao.getBalancesFromDate(startDate)
    }

    suspend fun deleteAccount(bankName: String, accountLast4: String): Int {
        return accountBalanceDao.deleteAccount(bankName, accountLast4)
    }

    suspend fun updateAccountBankName(oldBankName: String, accountLast4: String, newBankName: String): Int {
        return accountBalanceDao.updateAccountBankName(oldBankName, accountLast4, newBankName)
    }

    suspend fun updateStatementDay(bankName: String, accountLast4: String, statementDay: Int?): Int {
        return accountBalanceDao.updateStatementDay(bankName, accountLast4, statementDay)
    }

    suspend fun deleteAllBalances() {
        accountBalanceDao.deleteAllBalances()
    }

    suspend fun setAccountProfile(bankName: String, accountLast4: String, profileId: Long): Int {
        return accountBalanceDao.setAccountProfile(bankName, accountLast4, profileId)
    }

    suspend fun getAllKnownAccountLast4s(): List<String> {
        return accountBalanceDao.getAllKnownAccountLast4s()
    }

    /**
     * The account's balance as of [end]: the newest recorded balance at or
     * before that time. Null when the account has no balance rows at all.
     */
    suspend fun balanceAsOf(bankName: String, accountLast4: String, end: LocalDateTime): BigDecimal? {
        val history = accountBalanceDao.getBalanceHistoryForAccount(bankName, accountLast4)
        return history.firstOrNull { it.timestamp <= end }?.balance
            ?: history.lastOrNull()?.takeIf { it.timestamp <= end }?.balance
    }

    /**
     * Whether the account's balance is user-maintained (a MANUAL snapshot is
     * the latest row and no SMS-sourced balance exists for it).
     */
    suspend fun isManualAccount(bankName: String, accountLast4: String): Boolean {
        val latest = getLatestBalance(bankName, accountLast4) ?: return false
        if (latest.isCreditCard) return false
        return latest.sourceType == "MANUAL" &&
            historyHasSmsSource(bankName, accountLast4).not()
    }

    private suspend fun historyHasSmsSource(bankName: String, accountLast4: String): Boolean =
        accountBalanceDao.getBalanceHistoryForAccount(bankName, accountLast4)
            .any { it.smsSource != null }

    /**
     * "Set balance" for statement import: writes the user's figure as a new
     * MANUAL snapshot dated [at] (the statement's end), so a later bank-reported
     * balance still wins.
     */
    suspend fun setCurrentBalance(
        bankName: String,
        accountLast4: String,
        newBalance: BigDecimal,
        at: LocalDateTime = LocalDateTime.now()
    ) {
        val latest = getLatestBalance(bankName, accountLast4)
        insertBalance(
            AccountBalanceEntity(
                bankName = bankName,
                accountLast4 = accountLast4,
                balance = newBalance,
                timestamp = at,
                creditLimit = latest?.creditLimit,
                isCreditCard = latest?.isCreditCard ?: false,
                currency = latest?.currency ?: "INR",
                accountType = latest?.accountType,
                sourceType = "MANUAL",
                profileId = latest?.profileId ?: ProfileEntity.PERSONAL_ID
            )
        )
    }
}