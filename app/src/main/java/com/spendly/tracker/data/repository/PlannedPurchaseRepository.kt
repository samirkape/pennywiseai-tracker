package com.spendly.tracker.data.repository

import androidx.room.withTransaction
import com.spendly.tracker.data.database.SpendlyDatabase
import com.spendly.tracker.data.database.entity.PlannedPurchaseEntity
import com.spendly.tracker.data.database.entity.PurchaseFundingEntity
import com.spendly.tracker.data.database.entity.PurchaseProtectedRateEntity
import com.spendly.tracker.data.database.entity.TransactionEntity
import com.spendly.tracker.domain.analytics.SpendingFilters
import com.spendly.tracker.domain.service.SalaryPayPeriodDetector
import com.spendly.tracker.domain.usecase.PURCHASE_FORECAST_MONTHS
import com.spendly.tracker.domain.usecase.PlannedPurchase
import com.spendly.tracker.domain.usecase.PlannedPurchaseCategory
import com.spendly.tracker.domain.usecase.PurchaseForecast
import com.spendly.tracker.domain.usecase.PurchaseFunding
import com.spendly.tracker.domain.usecase.PurchaseFundingSource
import com.spendly.tracker.domain.usecase.PurchaseMonthActuals
import com.spendly.tracker.domain.usecase.RefundAdjustments
import com.spendly.tracker.domain.usecase.planPurchases
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import java.math.BigDecimal
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.YearMonth
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

internal enum class SpendDateScenario { AS_PLANNED, FLEXIBLE, SET_ASIDE, PROJECTED_SAVINGS }

internal data class SpendDateEstimate(
    val date: LocalDate,
    val protectedRate: Int,
    val scenario: SpendDateScenario,
)

data class PurchasePlanner(
    val currency: String,
    val funding: PurchaseFunding,
    val purchases: List<PlannedPurchase>,
    val recordedAmounts: Map<String, BigDecimal>,
    val historyPeriods: List<ClosedRange<LocalDate>>,
    private val actuals: Map<YearMonth, PurchaseMonthActuals>,
    private val history: List<PurchaseMonthActuals>,
    private val setupMonthPurchases: BigDecimal,
    private val today: LocalDate,
) {
    val forecast = calculate(purchases)
    val currentProtectedRate: Int
        get() = funding.protectedRate(maxOf(YearMonth.from(today), funding.firstMonth))

    fun availableMonths(source: PurchaseFundingSource): List<YearMonth> {
        val firstMonth = firstPurchasableMonth(source, YearMonth.from(today), funding.firstMonth)
        return List(PURCHASE_FORECAST_MONTHS) { firstMonth.plusMonths(it.toLong()) }
    }

    fun preview(purchase: PlannedPurchase): PurchaseForecast = calculate(
        queueWith(purchase),
    )

    private fun queueWith(purchase: PlannedPurchase): List<PlannedPurchase> =
        if (purchases.any { it.id == purchase.id }) {
            purchases.map { if (it.id == purchase.id) purchase else it }
        } else purchases + purchase

    internal fun estimateSpend(
        purchase: PlannedPurchase,
        currentForecast: PurchaseForecast = forecast,
    ): SpendDateEstimate? {
        if (purchase.skipped || purchase.hasLink || !currentForecast.hasIncomeBaseline) return null

        estimateDate(purchase, currentForecast, SpendDateScenario.AS_PLANNED)?.let { return it }

        val flexible = purchase.copy(plannedFor = null, requiredBy = null)
        if (flexible != purchase) {
            estimateDate(flexible, preview(flexible), SpendDateScenario.FLEXIBLE)?.let { return it }
        }
        if (purchase.fundingSource == PurchaseFundingSource.MONTHLY_SPENDABLE) {
            val setAside = flexible.copy(fundingSource = PurchaseFundingSource.SET_ASIDE)
            return estimateDate(setAside, preview(setAside), SpendDateScenario.SET_ASIDE)
        }
        return null
    }

    internal fun estimateFromProjectedSavings(purchase: PlannedPurchase): SpendDateEstimate? {
        if (purchase.skipped || purchase.hasLink || !forecast.hasIncomeBaseline || currentProtectedRate == 0) return null

        val start = maxOf(YearMonth.from(today), funding.firstMonth)
        val availableSavings = funding.copy(
            protectedRates = funding.protectedRates.filterKeys { it < start } + (start to 0),
        )
        val flexible = purchase.copy(
            plannedFor = null,
            requiredBy = null,
            fundingSource = PurchaseFundingSource.SET_ASIDE,
        )
        val scenario = calculate(queueWith(flexible), availableSavings)
        return estimateDate(flexible, scenario, SpendDateScenario.PROJECTED_SAVINGS)
            ?.copy(protectedRate = 0)
    }

    private fun estimateDate(
        purchase: PlannedPurchase,
        forecast: PurchaseForecast,
        scenario: SpendDateScenario,
    ): SpendDateEstimate? {
        val timing = forecast.timings[purchase.id] ?: return null
        val plannedMonth = timing.month ?: return null
        if (timing.overdue || timing.shortfall != null || timing.conflictsWithEssential) return null

        val fundingMonth = timing.fundingMonth ?: plannedMonth
        val usesMonthlyAllowance = purchase.fundingSource == PurchaseFundingSource.MONTHLY_SPENDABLE
        if (usesMonthlyAllowance) {
            val remaining = forecast.months.firstOrNull { it.month == fundingMonth }?.remainingMonthlySpendable
            if (remaining == null || remaining.signum() < 0) return null
        }
        if (!usesMonthlyAllowance || fundingMonth >= funding.firstMonth) {
            val fundedThroughForecast = forecast.months.asSequence().filter { it.month >= fundingMonth }
                .all { month -> month.remainingFunds?.let { it.signum() >= 0 } == true }
            if (!fundedThroughForecast) return null
        }

        // Income and spending are forecast by month, so projected funds are available at month-end.
        val date = maxOf(today, fundingMonth.atEndOfMonth())
        val rate = funding.protectedRate(maxOf(YearMonth.from(date), funding.firstMonth))
        return SpendDateEstimate(date, rate, scenario)
    }

    private fun calculate(queue: List<PlannedPurchase>, scenarioFunding: PurchaseFunding = funding) =
        planPurchases(scenarioFunding, queue, actuals, history, setupMonthPurchases, today)
}

@Singleton
class PlannedPurchaseRepository @Inject constructor(
    private val database: SpendlyDatabase,
    private val transactionRepository: TransactionRepository,
) {
    private val dao = database.plannedPurchaseDao()

    fun observeOpenCount(currency: String): Flow<Int> = dao.observeOpenCount(currency)

    @OptIn(ExperimentalCoroutinesApi::class)
    fun observePlanner(
        currency: String,
        today: LocalDate,
        historyPeriods: List<ClosedRange<LocalDate>>,
    ): Flow<PurchasePlanner?> =
        dao.observeFunding(currency).distinctUntilChanged().flatMapLatest { settings ->
            if (settings == null) return@flatMapLatest flowOf(null)

            val funding = PurchaseFunding(
                settings.funding.startedAt,
                settings.funding.openingFunds,
                settings.rates.associate { YearMonth.parse(it.effectiveMonth) to it.percent },
            )
            val currentMonthStart = YearMonth.from(today).atDay(1)
            val historyStart = historyPeriods.minOfOrNull { it.start } ?: currentMonthStart
            val start = minOf(historyStart, currentMonthStart, funding.startedAt.toLocalDate())
            combine(
                dao.observePurchases(currency),
                dao.observeTransactions(currency, start.toString(), today.plusDays(1).toString()),
                transactionRepository.observeRefundedByOriginal(),
            ) { plans, transactions, refunds ->
                val linkedPlans = plans.filter { it.transactionHash != null }.associateBy { it.transactionHash }
                val recorded = mutableMapOf<String, BigDecimal>()
                val actuals = mutableMapOf<YearMonth, PurchaseMonthActuals>()
                val history = MutableList(historyPeriods.size) { PurchaseMonthActuals() }
                var setupSpending = BigDecimal.ZERO

                for (transaction in RefundAdjustments.net(transactions, refunds)) {
                    val date = transaction.dateTime.toLocalDate()
                    if (date > today) continue
                    val month = YearMonth.from(transaction.dateTime)
                    val amount = transaction.amount
                    val delta = when {
                        SpendingFilters.countsAsIncome(transaction) -> {
                            val isSalary = SalaryPayPeriodDetector.scoreCandidate(transaction) >=
                                SalaryPayPeriodDetector.MIN_SCORE
                            PurchaseMonthActuals(
                                income = amount,
                                salary = if (isSalary) amount else BigDecimal.ZERO,
                            )
                        }
                        SpendingFilters.countsAsSpending(transaction) -> {
                            val linkedPlan = linkedPlans[transaction.transactionHash]
                            if (linkedPlan == null) {
                                PurchaseMonthActuals(ordinarySpending = amount)
                            } else {
                                recorded[linkedPlan.id] = amount
                                val monthlySpend = linkedPlan.fundingSource == PurchaseFundingSource.MONTHLY_SPENDABLE
                                if (!monthlySpend && transaction.dateTime >= funding.startedAt && month < funding.firstMonth) {
                                    setupSpending += amount
                                }
                                PurchaseMonthActuals(
                                    recordedPurchases = amount,
                                    monthlySpendablePurchases = if (monthlySpend) amount else BigDecimal.ZERO,
                                )
                            }
                        }
                        else -> continue
                    }
                    actuals[month] = (actuals[month] ?: PurchaseMonthActuals()) + delta
                    historyPeriods.forEachIndexed { index, period ->
                        if (date in period) history[index] = history[index] + delta
                    }
                }
                PurchasePlanner(
                    currency, funding, plans.map { it.toPurchase() }, recorded, historyPeriods,
                    actuals, history, setupSpending, today,
                )
            }
        }.flowOn(Dispatchers.Default)

    suspend fun saveFunding(currency: String, percent: Int, openingFunds: BigDecimal) {
        require(percent in 0..100 && openingFunds.signum() >= 0)
        database.withTransaction {
            val now = LocalDateTime.now().withNano(0)
            val stored = dao.getFunding(currency) ?: PurchaseFundingEntity(currency, now, openingFunds)
            dao.saveFunding(stored.copy(openingFunds = openingFunds))
            val effectiveMonth = maxOf(YearMonth.from(now), YearMonth.from(stored.startedAt).plusMonths(1))
            dao.saveProtectedRate(PurchaseProtectedRateEntity(currency, effectiveMonth.toString(), percent))
        }
    }

    suspend fun savePurchase(currency: String, purchase: PlannedPurchase) {
        require(purchase.name.isNotBlank() && purchase.price.signum() > 0)
        val isEssential = purchase.category == PlannedPurchaseCategory.ESSENTIAL
        val requiredBy = purchase.requiredBy.takeIf { isEssential }
        require(requiredBy == null || purchase.plannedFor == null || purchase.plannedFor <= YearMonth.from(requiredBy))
        database.withTransaction {
            val setup = checkNotNull(dao.getFunding(currency))
            val stored = dao.getPurchase(purchase.id)
            check(stored == null || stored.currency == currency)
            val pinned = purchase.plannedFor?.toString()
            if (purchase.plannedFor != null && (pinned != stored?.plannedFor || purchase.fundingSource != stored?.fundingSource)) {
                val firstMonth = firstPurchasableMonth(
                    purchase.fundingSource, YearMonth.now(), YearMonth.from(setup.startedAt).plusMonths(1),
                )
                require(purchase.plannedFor in firstMonth..firstMonth.plusMonths(PURCHASE_FORECAST_MONTHS - 1L))
            }
            val plan = stored ?: PlannedPurchaseEntity(
                id = UUID.randomUUID().toString(),
                currency = currency,
                name = purchase.name,
                price = purchase.price,
                neededBy = null,
                plannedFor = null,
                priority = (dao.getPurchases(currency).lastOrNull()?.priority ?: 0) + 1,
            )
            dao.savePurchase(plan.copy(
                name = purchase.name.trim(),
                price = purchase.price,
                neededBy = purchase.neededBy?.takeUnless { isEssential }?.toString(),
                plannedFor = pinned,
                category = purchase.category,
                requiredBy = requiredBy?.toString(),
                fundingSource = purchase.fundingSource,
            ))
        }
    }

    suspend fun movePurchase(id: String, direction: Int) {
        require(direction == -1 || direction == 1)
        database.withTransaction {
            val plan = dao.getPurchase(id) ?: return@withTransaction
            val queue = dao.getPurchases(plan.currency).filter {
                !it.skipped && it.transactionHash == null && it.category == plan.category
            }
            val index = queue.indexOfFirst { it.id == id }
            if (index < 0) return@withTransaction
            val neighbor = queue.getOrNull(index + direction) ?: return@withTransaction
            dao.savePurchase(plan.copy(priority = neighbor.priority))
            dao.savePurchase(neighbor.copy(priority = plan.priority))
        }
    }

    suspend fun setSkipped(id: String, skipped: Boolean, clearLink: Boolean = false) {
        database.withTransaction {
            val plan = dao.getPurchase(id) ?: return@withTransaction
            dao.savePurchase(plan.copy(
                skipped = skipped,
                transactionHash = if (clearLink) null else plan.transactionHash,
                plannedFor = if (clearLink) null else plan.plannedFor,
            ))
        }
    }

    suspend fun queuedPurchase(id: String): PlannedPurchaseEntity? =
        dao.getPurchase(id)?.takeIf { !it.skipped && it.transactionHash == null }

    fun observeLinkCandidates(currency: String): Flow<List<TransactionEntity>> = combine(
        transactionRepository.getAllTransactions(),
        dao.observePurchases(currency),
    ) { transactions, plans ->
        val linked = plans.mapNotNull { it.transactionHash }.toSet()
        val today = LocalDate.now()
        transactions.filter { it.isPurchaseExpense(currency, today) && it.transactionHash !in linked }
    }.flowOn(Dispatchers.Default)

    suspend fun linkPurchase(id: String, transactionId: Long, onlyQueued: Boolean = false): Boolean =
        database.withTransaction {
            val plan = dao.getPurchase(id) ?: return@withTransaction false
            if (plan.skipped || (onlyQueued && plan.transactionHash != null)) return@withTransaction false
            val transaction = database.transactionDao().getTransactionById(transactionId)
                ?: return@withTransaction false
            if (!transaction.isPurchaseExpense(plan.currency, LocalDate.now())) return@withTransaction false
            val existing = dao.getLinkedPurchase(transaction.transactionHash)
            if (existing != null && existing.id != plan.id) return@withTransaction false
            dao.savePurchase(plan.copy(transactionHash = transaction.transactionHash))
            true
        }

    private fun TransactionEntity.isPurchaseExpense(currency: String, today: LocalDate) =
        this.currency == currency && !isDeleted && !isExcludedFromTracking &&
            transactionHash.isNotBlank() && dateTime.toLocalDate() <= today &&
            SpendingFilters.countsAsSpending(this)

    private fun PlannedPurchaseEntity.toPurchase() = PlannedPurchase(
        id = id,
        name = name,
        price = price,
        neededBy = neededBy?.let(YearMonth::parse),
        plannedFor = plannedFor?.let(YearMonth::parse),
        skipped = skipped,
        hasLink = transactionHash != null,
        category = category,
        requiredBy = requiredBy?.let(LocalDate::parse),
        fundingSource = fundingSource,
    )
}

private operator fun PurchaseMonthActuals.plus(other: PurchaseMonthActuals) = PurchaseMonthActuals(
    income = income + other.income,
    ordinarySpending = ordinarySpending + other.ordinarySpending,
    recordedPurchases = recordedPurchases + other.recordedPurchases,
    salary = salary + other.salary,
    monthlySpendablePurchases = monthlySpendablePurchases + other.monthlySpendablePurchases,
)

private fun firstPurchasableMonth(source: PurchaseFundingSource, currentMonth: YearMonth, firstSetAsideMonth: YearMonth) =
    if (source == PurchaseFundingSource.MONTHLY_SPENDABLE) currentMonth else maxOf(currentMonth, firstSetAsideMonth)
