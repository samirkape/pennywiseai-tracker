package com.spendly.tracker.data.repository

import android.content.Context
import android.util.Log
import androidx.room.withTransaction
import com.spendly.tracker.data.database.SpendlyDatabase
import com.spendly.tracker.data.database.dao.PrepaidAllocationDao
import com.spendly.tracker.data.database.dao.PrepaidAllocationWithCurrency
import com.spendly.tracker.data.database.dao.PrepaidExpenseDao
import com.spendly.tracker.data.database.dao.TransactionDao
import com.spendly.tracker.data.database.entity.PrepaidAllocationEntity
import com.spendly.tracker.data.database.entity.PrepaidAllocationStatus
import com.spendly.tracker.data.database.entity.PrepaidExpenseEntity
import com.spendly.tracker.data.database.entity.PrepaidExpenseStatus
import com.spendly.tracker.data.database.entity.TransactionEntity
import com.spendly.tracker.data.database.entity.TransactionType
import com.spendly.tracker.domain.model.PrepaidCoverage
import com.spendly.tracker.domain.model.observePrepaidDate
import com.spendly.tracker.domain.usecase.ComputePrepaidAllocationScheduleUseCase
import com.spendly.tracker.worker.PrepaidRenewalReminderWorker
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import java.math.BigDecimal
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.YearMonth
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class PrepaidExpenseRepository @Inject constructor(
    private val database: SpendlyDatabase,
    private val prepaidExpenseDao: PrepaidExpenseDao,
    private val prepaidAllocationDao: PrepaidAllocationDao,
    private val transactionDao: TransactionDao,
    private val computeScheduleUseCase: ComputePrepaidAllocationScheduleUseCase,
    @ApplicationContext private val context: Context
) {

    fun getActivePlans(): Flow<List<PrepaidExpenseEntity>> =
        prepaidExpenseDao.getActivePrepaidExpenses().combine(observePrepaidDate()) { plans, today ->
            plans.filter { today in it.startDate..it.endDate }
        }

    fun getAllPlans(): Flow<List<PrepaidExpenseEntity>> = prepaidExpenseDao.getAllPrepaidExpenses()

    fun getPlanByIdFlow(id: Long): Flow<PrepaidExpenseEntity?> = prepaidExpenseDao.getByIdFlow(id)

    fun getPlanForPayment(transactionId: Long): Flow<PrepaidExpenseEntity?> =
        prepaidExpenseDao.getByTransactionIdFlow(transactionId)

    suspend fun getPlanById(id: Long): PrepaidExpenseEntity? = prepaidExpenseDao.getById(id)

    fun getAllocationsForPlan(planId: Long): Flow<List<PrepaidAllocationEntity>> =
        prepaidAllocationDao.getAllocationsForPlan(planId)

    suspend fun getUpcomingRenewals(withinDays: Int = 14): List<PrepaidExpenseEntity> {
        val today = LocalDate.now()
        return prepaidExpenseDao.getUpcomingRenewals(today, today.plusDays(withinDays.toLong()))
    }

    /** The join point consumed by Analytics/Budget/Home aggregation. */
    fun getAllocationsBetween(start: LocalDate, end: LocalDate): Flow<List<PrepaidAllocationEntity>> =
        prepaidAllocationDao.getAllocationsBetweenMonths(
            YearMonth.from(start).toString(), YearMonth.from(end).toString()
        )

    /** Same as [getAllocationsBetween] but with each row's plan currency attached, for multi-currency rollups. */
    fun getAllocationsWithCurrencyBetween(start: LocalDate, end: LocalDate): Flow<List<PrepaidAllocationWithCurrency>> =
        prepaidAllocationDao.getAllocationsWithCurrencyBetweenMonths(
            YearMonth.from(start).toString(), YearMonth.from(end).toString()
        )

    /** Records the full expense on the payment date and tracks its coverage separately. */
    suspend fun createPlan(
        merchantName: String,
        category: String,
        totalAmount: BigDecimal,
        currency: String,
        coverage: PrepaidCoverage,
        paymentDateTime: LocalDateTime,
        accountNumber: String?,
        notes: String?
    ): Long = database.withTransaction {
        validateCoverage(coverage)
        require(totalAmount > BigDecimal.ZERO) { "Enter a positive payment amount." }
        val transaction = TransactionEntity(
            amount = totalAmount,
            merchantName = merchantName,
            category = category,
            transactionType = TransactionType.EXPENSE,
            dateTime = paymentDateTime,
            accountNumber = accountNumber,
            transactionHash = UUID.randomUUID().toString(),
            currency = currency,
            description = notes
        )
        val transactionId = transactionDao.insertTransaction(transaction)
        check(transactionId > 0) { "Couldn’t record the payment." }
        linkPlan(transaction.copy(id = transactionId), coverage, notes)
    }.also { refreshRenewalAlerts() }

    suspend fun createPlanFromTransaction(
        transactionId: Long,
        coverage: PrepaidCoverage
    ): Long = database.withTransaction {
        validateCoverage(coverage)
        val transaction = requireNotNull(transactionDao.getTransactionById(transactionId)) {
            "This payment is no longer available."
        }
        require(transaction.canTrackAsPrepaid()) { "Choose an eligible expense." }
        require(prepaidExpenseDao.getByTransactionId(transactionId) == null) {
            "This payment already has a prepaid plan."
        }
        linkPlan(transaction, coverage, null)
    }.also { refreshRenewalAlerts() }

    private fun refreshRenewalAlerts() {
        runCatching { PrepaidRenewalReminderWorker.enqueueCleanup(context) }
            .onFailure { Log.w("PrepaidExpenseRepository", "Could not schedule renewal alert cleanup", it) }
    }

    private suspend fun linkPlan(
        transaction: TransactionEntity,
        coverage: PrepaidCoverage,
        notes: String?
    ): Long {
        val planId = prepaidExpenseDao.insert(
            PrepaidExpenseEntity(
                sourceTransactionId = transaction.id,
                merchantName = transaction.merchantName,
                category = transaction.category,
                totalAmount = transaction.amount,
                currency = transaction.currency,
                startDate = coverage.start,
                totalMonths = coverage.calendarMonths,
                endDate = coverage.end,
                notes = notes,
                profileId = transaction.profileId,
                exactCoverage = true
            )
        )
        transactionDao.updateTransaction(transaction.copy(prepaidExpenseId = planId))
        insertScheduleFrom(planId, transaction.amount, coverage.start, coverage.calendarMonths, transaction.category)
        return planId
    }

    private fun validateCoverage(coverage: PrepaidCoverage) {
        require(coverage.isValid) { "Choose coverage between one day and 120 months." }
    }

    suspend fun updateCoverage(planId: Long, coverage: PrepaidCoverage) = database.withTransaction {
        validateCoverage(coverage)
        val plan = requireNotNull(prepaidExpenseDao.getById(planId)) { "This plan is no longer available." }
        require(plan.status == PrepaidExpenseStatus.ACTIVE || plan.status == PrepaidExpenseStatus.COMPLETED) {
            "Coverage can only be edited for current or expired plans."
        }
        if (coverage.start == plan.startDate && coverage.end == plan.endDate) return@withTransaction

        prepaidAllocationDao.deleteAllForPlan(planId)
        insertScheduleFrom(planId, plan.totalAmount, coverage.start, coverage.calendarMonths, plan.category)
        prepaidExpenseDao.update(
            plan.copy(
                startDate = coverage.start,
                endDate = coverage.end,
                totalMonths = coverage.calendarMonths,
                status = PrepaidExpenseStatus.ACTIVE,
                updatedAt = LocalDateTime.now(),
                exactCoverage = true
            )
        )
    }

    suspend fun removeTracking(planId: Long) = database.withTransaction {
        val plan = prepaidExpenseDao.getById(planId) ?: return@withTransaction
        val payment = transactionDao.getTransactionById(plan.sourceTransactionId)
        if (payment?.prepaidExpenseId == planId) {
            transactionDao.updateTransaction(payment.copy(prepaidExpenseId = null))
        }
        prepaidExpenseDao.deleteById(planId)
    }

    private suspend fun insertScheduleFrom(
        planId: Long,
        amount: BigDecimal,
        fromDate: LocalDate,
        months: Int,
        category: String
    ) {
        if (months <= 0) return
        val now = LocalDateTime.now()
        val drafts = computeScheduleUseCase.compute(amount, fromDate, months)
        prepaidAllocationDao.insertAll(
            drafts.map { draft ->
                PrepaidAllocationEntity(
                    prepaidExpenseId = planId,
                    periodYearMonth = draft.periodYearMonth.toString(),
                    allocatedAmount = draft.amount,
                    category = category,
                    status = PrepaidAllocationStatus.PENDING,
                    createdAt = now,
                    updatedAt = now
                )
            }
        )
    }

    /** Adds trailing months without disturbing existing rows. */
    suspend fun extendPlan(planId: Long, additionalMonths: Int, additionalAmount: BigDecimal) {
        val plan = prepaidExpenseDao.getById(planId) ?: return
        if (plan.status != PrepaidExpenseStatus.ACTIVE) return

        val extensionStart = YearMonth.from(plan.endDate).plusMonths(1)
        insertScheduleFrom(planId, additionalAmount, extensionStart.atDay(1), additionalMonths, plan.category)

        val newEndDate = extensionStart.plusMonths((additionalMonths - 1).toLong()).atEndOfMonth()
        prepaidExpenseDao.update(
            plan.copy(
                totalAmount = plan.totalAmount + additionalAmount,
                totalMonths = plan.totalMonths + additionalMonths,
                endDate = newEndDate,
                updatedAt = LocalDateTime.now()
            )
        )
    }

    /**
     * Stops future recognition, keeps history. Past months remain RECOGNIZED for
     * historical accuracy; months from the current one onward are REVERSED. No
     * refund transaction is created — cancellation is not the same as a refund.
     */
    suspend fun cancelPlan(planId: Long, effectiveFromMonth: YearMonth = YearMonth.now()) = database.withTransaction {
        val plan = prepaidExpenseDao.getById(planId) ?: return@withTransaction
        if (plan.status != PrepaidExpenseStatus.ACTIVE || plan.endDate < LocalDate.now()) return@withTransaction
        val now = LocalDateTime.now()
        prepaidAllocationDao.reverseFutureAllocations(planId, effectiveFromMonth.minusMonths(1).toString(), now)
        prepaidExpenseDao.updateStatus(planId, PrepaidExpenseStatus.CANCELLED.name, now, now)
    }

    /**
     * Partial or full refund. Allocations for months after the refund month are
     * reversed and the remaining unrecognized amount is re-spread over the rest of
     * the plan. Months already recognized before the refund date are untouched. A
     * full refund (nothing left unrecognized) marks the plan REFUNDED.
     */
    suspend fun refundPlan(planId: Long, refundAmount: BigDecimal, refundDate: LocalDate) {
        val plan = prepaidExpenseDao.getById(planId) ?: return
        val refundMonth = YearMonth.from(refundDate)
        val now = LocalDateTime.now()

        val keptAllocations = prepaidAllocationDao.getAllocationsForPlanSync(planId)
            .filter { it.status != PrepaidAllocationStatus.REVERSED && YearMonth.parse(it.periodYearMonth) <= refundMonth }
        val recognizedSoFar = keptAllocations.fold(BigDecimal.ZERO) { acc, a -> acc + a.allocatedAmount }

        prepaidAllocationDao.reverseFutureAllocations(planId, refundMonth.toString(), now)

        val newTotal = (plan.totalAmount - refundAmount).coerceAtLeast(BigDecimal.ZERO)
        val remainingAmount = (newTotal - recognizedSoFar).coerceAtLeast(BigDecimal.ZERO)
        val remainingMonths = YearMonth.from(plan.endDate).let { end ->
            if (end <= refundMonth) 0 else java.time.temporal.ChronoUnit.MONTHS.between(refundMonth, end).toInt()
        }

        if (remainingMonths > 0 && remainingAmount > BigDecimal.ZERO) {
            insertScheduleFrom(planId, remainingAmount, refundMonth.plusMonths(1).atDay(1), remainingMonths, plan.category)
        }

        val isFullRefund = remainingAmount <= BigDecimal.ZERO
        prepaidExpenseDao.update(
            plan.copy(
                totalAmount = newTotal,
                status = if (isFullRefund) PrepaidExpenseStatus.REFUNDED else PrepaidExpenseStatus.ACTIVE,
                updatedAt = now
            )
        )
    }

    /** Called when the *source payment* transaction itself is deleted directly. */
    suspend fun onSourceTransactionDeleted(transactionId: Long) {
        val plan = prepaidExpenseDao.getByTransactionId(transactionId) ?: return
        prepaidExpenseDao.deleteById(plan.id) // CASCADE removes prepaid_allocations rows
    }
}


internal fun TransactionEntity.canTrackAsPrepaid(): Boolean =
    (transactionType == TransactionType.EXPENSE || transactionType == TransactionType.CREDIT) &&
        amount > BigDecimal.ZERO && !isExcludedFromTracking && !isRecurring && !isDeleted
