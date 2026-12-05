package com.spendly.tracker.widget

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.spendly.tracker.data.currency.CurrencyConversionService
import com.spendly.tracker.data.database.entity.BudgetGroupType
import com.spendly.tracker.data.database.entity.TransactionType
import com.spendly.tracker.data.preferences.UserPreferencesRepository
import com.spendly.tracker.data.repository.BudgetCategorySpending
import com.spendly.tracker.data.repository.BudgetGroupRepository
import com.spendly.tracker.data.repository.BudgetGroupSpending
import com.spendly.tracker.data.repository.SalaryMonthOverrideRepository
import com.spendly.tracker.data.repository.countsTowardBudgetSpending
import com.spendly.tracker.utils.DateRangeUtils
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import kotlinx.coroutines.flow.first
import java.util.concurrent.TimeUnit

@HiltWorker
class BudgetWidgetUpdateWorker @AssistedInject constructor(
    @Assisted appContext: Context,
    @Assisted workerParams: WorkerParameters,
    private val budgetGroupRepository: BudgetGroupRepository,
    private val userPreferencesRepository: UserPreferencesRepository,
    private val currencyConversionService: CurrencyConversionService,
    private val salaryMonthOverrideRepository: SalaryMonthOverrideRepository
) : CoroutineWorker(appContext, workerParams) {

    companion object {
        private const val WORK_NAME = "budget_widget_update"
        private const val WORK_NAME_PERIODIC = "budget_widget_update_periodic"

        fun enqueueOneShot(context: Context) {
            val request = OneTimeWorkRequestBuilder<BudgetWidgetUpdateWorker>().build()
            WorkManager.getInstance(context)
                .enqueueUniqueWork(WORK_NAME, ExistingWorkPolicy.REPLACE, request)
        }

        fun enqueuePeriodicUpdate(context: Context) {
            val request = PeriodicWorkRequestBuilder<BudgetWidgetUpdateWorker>(
                30, TimeUnit.MINUTES
            ).build()
            WorkManager.getInstance(context)
                .enqueueUniquePeriodicWork(
                    WORK_NAME_PERIODIC,
                    ExistingPeriodicWorkPolicy.KEEP,
                    request
                )
        }

        fun cancelPeriodicUpdate(context: Context) {
            WorkManager.getInstance(context).cancelUniqueWork(WORK_NAME_PERIODIC)
        }
    }

    override suspend fun doWork(): Result {
        return try {
            val isUnifiedMode = userPreferencesRepository.unifiedCurrencyMode.first()
            val baseCurrency = userPreferencesRepository.baseCurrency.first()
            val displayCurrency = userPreferencesRepository.displayCurrency.first()
            val currency = if (isUnifiedMode) displayCurrency else baseCurrency
            val monthStartDay = userPreferencesRepository.monthStartDay.first()
            val useFinancialMonth = userPreferencesRepository.useFinancialMonth.first()
            val useFixedEnd = userPreferencesRepository.useFixedBudgetPeriodEnd.first()
            val budgetPeriodEndDay = userPreferencesRepository.budgetPeriodEndDay.first()
            val overrides = salaryMonthOverrideRepository.overridesMap.first()
            val adjustment = userPreferencesRepository.salaryDayAdjustment.first()

            val today = java.time.LocalDate.now()
            val yearMonth = java.time.YearMonth.from(today)
            val (financialStart, financialEnd) = if (useFinancialMonth) {
                DateRangeUtils.budgetPeriodRangeForOffset(
                    today, 0, monthStartDay, useFixedEnd, budgetPeriodEndDay, overrides, adjustment
                )
            } else {
                yearMonth.atDay(1) to yearMonth.atEndOfMonth()
            }
            val resetDate = if (useFinancialMonth && useFixedEnd) {
                // A fixed end can leave a gap before the next cycle's start.
                DateRangeUtils.budgetPeriodRangeForOffset(
                    today, -1, monthStartDay, useFixedEnd, budgetPeriodEndDay, overrides, adjustment
                ).first
            } else {
                financialEnd.plusDays(1)
            }
            val prevEnd = financialStart.minusDays(1)
            val (prevFinancialStart, prevFinancialEnd) = if (useFinancialMonth) {
                DateRangeUtils.calculateBudgetPeriodRange(
                    prevEnd,
                    monthStartDay,
                    useFixedEnd,
                    budgetPeriodEndDay,
                    overrides,
                    adjustment
                )
            } else {
                val prevYM = yearMonth.minusMonths(1)
                prevYM.atDay(1) to prevYM.atEndOfMonth()
            }

            val summary = if (isUnifiedMode) {
                val raw = budgetGroupRepository.getGroupSpendingAllCurrencies(
                    financialStart, financialEnd
                ).first()

                // Convert raw to summary with currency conversion
                val incomeTransactions = raw.allTransactions.filter {
                    // Loan-linked rows (lent money / repayments) are not real income
                    it.transaction.transactionType == TransactionType.INCOME &&
                        it.transaction.loanId == null
                }
                var totalIncome = java.math.BigDecimal.ZERO
                for (tx in incomeTransactions) {
                    totalIncome += currencyConversionService.convertAmount(
                        tx.transaction.amount, tx.transaction.currency, displayCurrency
                    )
                }

                val categoryAmounts = mutableMapOf<String, java.math.BigDecimal>()
                raw.allTransactions.forEach { txWithSplits ->
                    // Spending only; transfers and investments never consume budget limits.
                    if (txWithSplits.transaction.countsTowardBudgetSpending()) {
                        txWithSplits.getAmountByCategory().forEach { (category, amount) ->
                            val converted = currencyConversionService.convertAmount(amount, txWithSplits.transaction.currency, displayCurrency)
                            val categoryName = category.ifEmpty { "Others" }
                            categoryAmounts[categoryName] = (categoryAmounts[categoryName] ?: java.math.BigDecimal.ZERO) + converted
                        }
                    }
                }
                val totalAllExpenses = categoryAmounts.values.fold(java.math.BigDecimal.ZERO) { acc, amount -> acc + amount }

                val groupSpendingList = raw.budgetsWithCategories.map { group ->
                    val isTrackingAll = group.categories.isEmpty()
                    val catSpending = if (isTrackingAll) {
                        emptyList()
                    } else {
                        group.categories.map { cat ->
                            val actual = categoryAmounts[cat.categoryName] ?: java.math.BigDecimal.ZERO
                            val convertedBudget = currencyConversionService.convertAmount(
                                cat.budgetAmount, baseCurrency, displayCurrency
                            )
                            BudgetCategorySpending(cat.categoryName, convertedBudget, actual, 0f, java.math.BigDecimal.ZERO)
                        }
                    }
                    val totalBudget = if (isTrackingAll) {
                        currencyConversionService.convertAmount(
                            group.budget.limitAmount, baseCurrency, displayCurrency
                        )
                    } else {
                        catSpending.fold(java.math.BigDecimal.ZERO) { acc, c -> acc + c.budgetAmount }
                    }
                    val totalActual = if (isTrackingAll) {
                        totalAllExpenses
                    } else {
                        catSpending.fold(java.math.BigDecimal.ZERO) { acc, c -> acc + c.actualAmount }
                    }
                    val remaining = totalBudget - totalActual
                    val pctUsed = if (totalBudget > java.math.BigDecimal.ZERO) {
                        (totalActual.toFloat() / totalBudget.toFloat() * 100f).coerceAtLeast(0f)
                    } else 0f
                    val dailyAllowance = if (raw.daysRemaining > 0 && remaining > java.math.BigDecimal.ZERO) {
                        remaining.divide(java.math.BigDecimal(raw.daysRemaining), 0, java.math.RoundingMode.HALF_UP)
                    } else java.math.BigDecimal.ZERO
                    BudgetGroupSpending(
                        group = group,
                        categorySpending = catSpending,
                        totalBudget = totalBudget,
                        totalActual = totalActual,
                        remaining = remaining,
                        percentageUsed = pctUsed,
                        dailyAllowance = dailyAllowance,
                        daysRemaining = raw.daysRemaining,
                        daysElapsed = raw.daysElapsed,
                        isTrackingAllExpenses = isTrackingAll
                    )
                }

                val limitGroups = groupSpendingList.filter { it.group.budget.groupType == BudgetGroupType.LIMIT }
                val totalLimitBudget = limitGroups.fold(java.math.BigDecimal.ZERO) { acc, g -> acc + g.totalBudget }
                val totalLimitSpent = limitGroups.fold(java.math.BigDecimal.ZERO) { acc, g -> acc + g.totalActual }

                // Calculate previous month savings for delta
                val limitCategoryNames = raw.budgetsWithCategories
                    .filter { it.budget.groupType == BudgetGroupType.LIMIT }
                    .flatMap { it.categories }
                    .map { it.categoryName }
                    .toSet()

                val prevCategoryAmounts = mutableMapOf<String, java.math.BigDecimal>()
                raw.prevTransactions.forEach { txWithSplits ->
                    if (txWithSplits.transaction.countsTowardBudgetSpending()) {
                        txWithSplits.getAmountByCategory().forEach { (category, amount) ->
                            val converted = currencyConversionService.convertAmount(
                                amount, txWithSplits.transaction.currency, displayCurrency
                            )
                            val categoryName = category.ifEmpty { "Others" }
                            prevCategoryAmounts[categoryName] =
                                (prevCategoryAmounts[categoryName] ?: java.math.BigDecimal.ZERO) + converted
                        }
                    }
                }

                val prevLimitSpent = limitCategoryNames.fold(java.math.BigDecimal.ZERO) { acc, catName ->
                    acc + (prevCategoryAmounts[catName] ?: java.math.BigDecimal.ZERO)
                }

                var prevIncome = java.math.BigDecimal.ZERO
                raw.prevTransactions
                    .filter { it.transaction.transactionType == TransactionType.INCOME &&
                        it.transaction.loanId == null }
                    .forEach { tx ->
                        prevIncome += currencyConversionService.convertAmount(
                            tx.transaction.amount, tx.transaction.currency, displayCurrency
                        )
                    }

                val prevSavings = prevIncome - prevLimitSpent

                widgetBudgetFigures(
                    groups = groupSpendingList,
                    totalIncome = totalIncome,
                    pageLimitBudget = totalLimitBudget,
                    pageLimitSpent = totalLimitSpent,
                    pageDaysRemaining = raw.daysRemaining,
                    prevSavings = prevSavings,
                    currency = currency
                )
            } else {
                val spending = budgetGroupRepository.getGroupSpending(
                    financialStart, financialEnd, currency
                ).first()

                val prevSpending = budgetGroupRepository.getGroupSpending(
                    prevFinancialStart, prevFinancialEnd, currency
                ).first()

                widgetBudgetFigures(
                    groups = spending.groups,
                    totalIncome = spending.totalIncome,
                    pageLimitBudget = spending.totalLimitBudget,
                    pageLimitSpent = spending.totalLimitSpent,
                    pageDaysRemaining = spending.daysRemaining,
                    prevSavings = prevSpending.netSavings,
                    currency = currency
                )
            }

            BudgetWidgetDataStore.update(applicationContext, summary.copy(resetDate = resetDate))
            BudgetWidgetReceiver().updateBoundWidgets(applicationContext)

            Result.success()
        } catch (e: Exception) {
            Result.retry()
        }
    }
}
