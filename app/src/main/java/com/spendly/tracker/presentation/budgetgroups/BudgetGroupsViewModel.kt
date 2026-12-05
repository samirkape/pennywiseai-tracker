package com.spendly.tracker.presentation.budgetgroups

import android.content.Context
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.spendly.tracker.data.currency.CurrencyConversionService
import com.spendly.tracker.data.database.entity.BudgetGroupType
import com.spendly.tracker.data.database.entity.TransactionType
import com.spendly.tracker.data.preferences.UserPreferencesRepository
import com.spendly.tracker.data.repository.BudgetCategorySpending
import com.spendly.tracker.data.repository.BudgetGroupRepository
import com.spendly.tracker.data.repository.BudgetGroupSpending
import com.spendly.tracker.data.repository.BudgetGroupSpendingRaw
import com.spendly.tracker.data.repository.BudgetOverallSummary
import com.spendly.tracker.data.repository.BudgetPace
import com.spendly.tracker.data.repository.countsTowardBudgetSpending
import com.spendly.tracker.data.repository.SalaryMonthOverrideRepository
import com.spendly.tracker.utils.DateRangeUtils
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import javax.inject.Inject

data class BudgetTrendPoint(
    val periodStart: LocalDate,
    val periodEnd: LocalDate,
    // Spending against budgets for the period.
    val spent: BigDecimal,
    val budget: BigDecimal
) {
    val isOverBudget: Boolean
        get() = budget > BigDecimal.ZERO && spent > budget
}

data class BudgetGroupsUiState(
    val summary: BudgetOverallSummary? = null,
    val trend: List<BudgetTrendPoint> = emptyList(),
    val isLoading: Boolean = true,
    val hasGroups: Boolean = false,
    val selectedYear: Int = LocalDate.now().year,
    val selectedMonth: Int = LocalDate.now().monthValue,
    val currency: String = "INR",
    val baseCurrency: String = "INR",
    val isUnifiedMode: Boolean = false,
    val useFinancialMonth: Boolean = true,
    val periodLabel: String = ""
)

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class BudgetGroupsViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val budgetGroupRepository: BudgetGroupRepository,
    private val userPreferencesRepository: UserPreferencesRepository,
    private val currencyConversionService: CurrencyConversionService,
    private val salaryMonthOverrideRepository: SalaryMonthOverrideRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(BudgetGroupsUiState())
    val uiState: StateFlow<BudgetGroupsUiState> = _uiState.asStateFlow()

    private val _selectedYearMonth = MutableStateFlow(YearMonth.now())

    private data class SpendingParams(
        val displayCurrency: String,
        val baseCurrency: String,
        val unifiedMode: Boolean,
        val yearMonth: YearMonth,
        val monthStartDay: Int,
        val useFinancial: Boolean,
        val useFixedEnd: Boolean,
        val endDom: Int,
        val overrides: Map<String, Int>,
        val adjustment: DateRangeUtils.SalaryDayAdjustment =
            DateRangeUtils.SalaryDayAdjustment.EXACT
    )

    companion object {
        private const val TAG = "BudgetGroupsVM"
        private const val TREND_PERIODS = 6
    }

    init {
        loadBudgetData()
        observeActiveGroups()
    }

    private fun observeActiveGroups() {
        viewModelScope.launch {
            budgetGroupRepository.getActiveGroups().collect { groups ->
                _uiState.value = _uiState.value.copy(hasGroups = groups.isNotEmpty())
            }
        }
    }

    private fun loadBudgetData() {
        viewModelScope.launch {
            combine(
                userPreferencesRepository.baseCurrency,
                userPreferencesRepository.unifiedCurrencyMode,
                userPreferencesRepository.displayCurrency,
                _selectedYearMonth,
                userPreferencesRepository.monthStartDay,
                userPreferencesRepository.useFinancialMonth,
                userPreferencesRepository.useFixedBudgetPeriodEnd,
                userPreferencesRepository.budgetPeriodEndDay,
                salaryMonthOverrideRepository.overridesMap,
                userPreferencesRepository.salaryDayAdjustment
            ) { args ->
                val baseCurrency = args[0] as String
                val unifiedMode = args[1] as Boolean
                val displayCurrency = args[2] as String
                val yearMonth = args[3] as YearMonth
                val monthStartDay = args[4] as Int
                val useFinancial = args[5] as Boolean
                val useFixedEnd = args[6] as Boolean
                val endDom = args[7] as Int
                @Suppress("UNCHECKED_CAST")
                val overrides = args[8] as Map<String, Int>
                val adjustment = args[9] as DateRangeUtils.SalaryDayAdjustment
                SpendingParams(
                    if (unifiedMode) displayCurrency else baseCurrency,
                    baseCurrency,
                    unifiedMode,
                    yearMonth,
                    monthStartDay,
                    useFinancial,
                    useFixedEnd,
                    endDom,
                    overrides,
                    adjustment
                )
            }.flatMapLatest { params ->
                val isCurrentMonth = params.yearMonth == YearMonth.now()
                val (currentStart, currentEnd) = resolveSelectedRange(params)
                val summaryFlow: Flow<BudgetOverallSummary> = if (params.useFinancial) {
                    if (params.unifiedMode) {
                        budgetGroupRepository.getGroupSpendingAllCurrencies(currentStart, currentEnd)
                            .map { raw -> convertRawToSummary(raw, params.displayCurrency, params.baseCurrency) }
                    } else {
                        budgetGroupRepository.getGroupSpending(currentStart, currentEnd, params.displayCurrency)
                    }
                } else {
                    android.util.Log.d("PWDebug", "=== BudgetGroupsVM date range (calendar) ===")
                    android.util.Log.d("PWDebug", "yearMonth=${params.yearMonth} useFinancial=${params.useFinancial} isCurrentMonth=$isCurrentMonth")
                    if (params.unifiedMode) {
                        budgetGroupRepository.getGroupSpendingAllCurrencies(params.yearMonth.year, params.yearMonth.monthValue)
                            .map { raw -> convertRawToSummary(raw, params.displayCurrency, params.baseCurrency) }
                    } else {
                        budgetGroupRepository.getGroupSpending(params.yearMonth.year, params.yearMonth.monthValue, params.displayCurrency)
                    }
                }
                summaryFlow.map { summary ->
                    // Trend ends at the selected period; its last point always mirrors the
                    // live summary so the chart and hero can never disagree.
                    val trend = buildPastTrend(params, currentStart) + BudgetTrendPoint(
                        periodStart = currentStart,
                        periodEnd = currentEnd,
                        spent = summary.totalLimitSpent,
                        budget = summary.totalLimitBudget
                    )
                    Triple(params, summary, trend)
                }
            }.collect { (params, summary, trend) ->
                val selectedPeriod = trend.last()
                val periodLabel = if (params.useFinancial) {
                    DateRangeUtils.formatDateRange(selectedPeriod.periodStart, selectedPeriod.periodEnd)
                } else {
                    params.yearMonth.format(DateTimeFormatter.ofPattern("MMMM yyyy"))
                }
                _uiState.value = _uiState.value.copy(
                    summary = summary,
                    trend = trend,
                    currency = params.displayCurrency,
                    baseCurrency = params.baseCurrency,
                    isUnifiedMode = params.unifiedMode,
                    selectedYear = params.yearMonth.year,
                    selectedMonth = params.yearMonth.monthValue,
                    useFinancialMonth = params.useFinancial,
                    periodLabel = periodLabel,
                    isLoading = false
                )
            }
        }
    }

    /** Resolves the date range of the period currently selected in the UI. */
    private fun resolveSelectedRange(params: SpendingParams): Pair<LocalDate, LocalDate> {
        val yearMonth = params.yearMonth
        if (!params.useFinancial) return yearMonth.atDay(1) to yearMonth.atEndOfMonth()

        val today = LocalDate.now()
        return DateRangeUtils.budgetPeriodRangeForOffset(
            today = today,
            periodsBack = yearMonth.until(YearMonth.from(today), ChronoUnit.MONTHS),
            startDay = params.monthStartDay,
            useFixedEndDay = params.useFixedEnd,
            fixedEndDayOfMonth = params.endDom,
            overrides = params.overrides,
            adjustment = params.adjustment
        )
    }

    /**
     * Builds trend points for the [TREND_PERIODS] periods preceding the selected one,
     * oldest first. Historical periods resolve through month snapshots, so past budget
     * structure is preserved even after the user edits a bucket.
     */
    private suspend fun buildPastTrend(params: SpendingParams, selectedPeriodStart: LocalDate): List<BudgetTrendPoint> {
        return try {
            val pastRanges = mutableListOf<Pair<LocalDate, LocalDate>>()
            if (params.useFinancial) {
                var cursor = selectedPeriodStart.minusDays(1)
                repeat(TREND_PERIODS - 1) {
                    val range = DateRangeUtils.calculateBudgetPeriodRange(
                        cursor,
                        params.monthStartDay,
                        params.useFixedEnd,
                        params.endDom,
                        params.overrides,
                        params.adjustment
                    )
                    pastRanges.add(0, range)
                    cursor = range.first.minusDays(1)
                }
            } else {
                var cursor = params.yearMonth.minusMonths(1)
                repeat(TREND_PERIODS - 1) {
                    pastRanges.add(0, cursor.atDay(1) to cursor.atEndOfMonth())
                    cursor = cursor.minusMonths(1)
                }
            }

            pastRanges.map { (start, end) ->
                val summary = if (params.unifiedMode) {
                    convertRawToSummary(
                        budgetGroupRepository.getGroupSpendingAllCurrencies(start, end).first(),
                        params.displayCurrency,
                        params.baseCurrency
                    )
                } else {
                    budgetGroupRepository.getGroupSpending(start, end, params.displayCurrency).first()
                }
                BudgetTrendPoint(
                    periodStart = start,
                    periodEnd = end,
                    spent = summary.totalLimitSpent,
                    budget = summary.totalLimitBudget
                )
            }
        } catch (e: Exception) {
            android.util.Log.w(TAG, "Failed to build budget trend: ${e.message}")
            emptyList()
        }
    }

    fun toggleMonthViewMode() {
        viewModelScope.launch {
            withContext(NonCancellable) {
                userPreferencesRepository.updateUseFinancialMonth(!_uiState.value.useFinancialMonth)
            }
        }
    }

    private suspend fun convertRawToSummary(
        raw: BudgetGroupSpendingRaw,
        displayCurrency: String,
        baseCurrency: String
    ): BudgetOverallSummary {
        val incomeTransactions = raw.allTransactions.filter {
            // Loan-linked rows (lent money / repayments) are not real income
            it.transaction.transactionType == TransactionType.INCOME &&
                it.transaction.loanId == null
        }
        var totalIncome = BigDecimal.ZERO
        for (tx in incomeTransactions) {
            totalIncome = totalIncome.add(
                currencyConversionService.convertAmount(tx.transaction.amount, tx.transaction.currency, displayCurrency)
            )
        }

        // Primary category or split lines only; junction tags do not contribute amounts.
        // Spending only: investments are savings, not spending, so they never count
        // against budget limits.
        val categoryAmounts = mutableMapOf<String, BigDecimal>()
        val spendingPace = BudgetPace(raw.periodStart, raw.daysInPeriod, raw.daysElapsed)
        raw.allTransactions.forEach { txWithSplits ->
            val tx = txWithSplits.transaction
            if (tx.countsTowardBudgetSpending()) {
                txWithSplits.getAmountByCategory().forEach { (category, amount) ->
                    val converted = currencyConversionService.convertAmount(amount, tx.currency, displayCurrency)
                    val categoryName = category.ifEmpty { "Others" }
                    categoryAmounts[categoryName] =
                        (categoryAmounts[categoryName] ?: BigDecimal.ZERO) + converted
                    spendingPace.recordSpending(tx.dateTime.toLocalDate(), categoryName, converted)
                }
            }
        }

        val groupSpendingList = raw.budgetsWithCategories.map { group ->
            val isTrackingAll = group.categories.isEmpty()
            android.util.Log.d("BudgetBucket", "--- group '${group.budget.name}' [${group.budget.groupType}] trackAll=$isTrackingAll categories=${group.categories.map { it.categoryName }} ---")
            val catSpending = group.categories.map { cat ->
                val actual = categoryAmounts[cat.categoryName] ?: BigDecimal.ZERO
                val convertedBudget = currencyConversionService.convertAmount(cat.budgetAmount, baseCurrency, displayCurrency)
                android.util.Log.d("BudgetBucket", "  cat='${cat.categoryName}' budget=$convertedBudget actual=$actual pct=${if (convertedBudget > BigDecimal.ZERO) (actual.toFloat() / convertedBudget.toFloat() * 100f) else 0f}%")
                val pctUsed = if (convertedBudget > BigDecimal.ZERO) {
                    (actual.toFloat() / convertedBudget.toFloat() * 100f).coerceAtLeast(0f)
                } else 0f
                val dailySpend = if (raw.daysElapsed > 0 && actual > BigDecimal.ZERO) {
                    actual.divide(BigDecimal(raw.daysElapsed), 0, RoundingMode.HALF_UP)
                } else BigDecimal.ZERO
                BudgetCategorySpending(
                    categoryName = cat.categoryName,
                    budgetAmount = convertedBudget,
                    actualAmount = actual,
                    percentageUsed = pctUsed,
                    dailySpend = dailySpend
                )
            }
            val totalBudget = if (isTrackingAll) {
                currencyConversionService.convertAmount(group.budget.limitAmount, baseCurrency, displayCurrency)
            } else {
                catSpending.fold(BigDecimal.ZERO) { acc, c -> acc + c.budgetAmount }
            }
            val totalActual = if (isTrackingAll) {
                categoryAmounts.values.fold(BigDecimal.ZERO) { acc, v -> acc + v }
            } else {
                catSpending.fold(BigDecimal.ZERO) { acc, c -> acc + c.actualAmount }
            }
            val remaining = totalBudget - totalActual
            val pctUsed = if (totalBudget > BigDecimal.ZERO) {
                (totalActual.toFloat() / totalBudget.toFloat() * 100f).coerceAtLeast(0f)
            } else 0f
            val dailyAllowance = if (raw.daysRemaining > 0 && remaining > BigDecimal.ZERO) {
                remaining.divide(BigDecimal(raw.daysRemaining), 0, RoundingMode.HALF_UP)
            } else BigDecimal.ZERO

            val catNames = if (isTrackingAll) null else group.categories.map { it.categoryName }.toSet()
            val (cumSpending, budgetPace) = spendingPace.seriesFor(catNames, totalBudget)

            BudgetGroupSpending(
                group = group,
                categorySpending = if (isTrackingAll) emptyList() else catSpending,
                totalBudget = totalBudget,
                totalActual = totalActual,
                remaining = remaining,
                percentageUsed = pctUsed,
                dailyAllowance = dailyAllowance,
                daysRemaining = raw.daysRemaining,
                daysElapsed = raw.daysElapsed,
                isTrackingAllExpenses = isTrackingAll,
                dailyCumulativeSpending = cumSpending,
                dailyBudgetPace = budgetPace
            )
        }

        val limitGroups = groupSpendingList.filter { it.group.budget.groupType == BudgetGroupType.LIMIT }
        val targetGroups = groupSpendingList.filter { it.group.budget.groupType == BudgetGroupType.TARGET }
        val expectedGroups = groupSpendingList.filter { it.group.budget.groupType == BudgetGroupType.EXPECTED }

        val totalLimitBudget = limitGroups.fold(BigDecimal.ZERO) { acc, g -> acc + g.totalBudget }
        val totalLimitSpent = limitGroups.fold(BigDecimal.ZERO) { acc, g -> acc + g.totalActual }
        val totalTargetGoal = targetGroups.fold(BigDecimal.ZERO) { acc, g -> acc + g.totalBudget }
        val totalTargetActual = targetGroups.fold(BigDecimal.ZERO) { acc, g -> acc + g.totalActual }
        val totalExpectedBudget = expectedGroups.fold(BigDecimal.ZERO) { acc, g -> acc + g.totalBudget }
        val totalExpectedActual = expectedGroups.fold(BigDecimal.ZERO) { acc, g -> acc + g.totalActual }

        val netSavings = totalIncome - totalLimitSpent
        val savingsRate = if (totalIncome > BigDecimal.ZERO) {
            (netSavings.toFloat() / totalIncome.toFloat() * 100f)
        } else 0f

        val limitRemaining = totalLimitBudget - totalLimitSpent
        val dailyAllowance = if (raw.daysRemaining > 0 && limitRemaining > BigDecimal.ZERO) {
            limitRemaining.divide(BigDecimal(raw.daysRemaining), 0, RoundingMode.HALF_UP)
        } else BigDecimal.ZERO

        return BudgetOverallSummary(
            groups = groupSpendingList,
            totalIncome = totalIncome,
            totalLimitBudget = totalLimitBudget,
            totalLimitSpent = totalLimitSpent,
            totalTargetGoal = totalTargetGoal,
            totalTargetActual = totalTargetActual,
            totalExpectedBudget = totalExpectedBudget,
            totalExpectedActual = totalExpectedActual,
            netSavings = netSavings,
            savingsRate = savingsRate,
            dailyAllowance = dailyAllowance,
            daysRemaining = raw.daysRemaining,
            currency = displayCurrency
        )
    }

    fun selectPreviousMonth() {
        _selectedYearMonth.value = _selectedYearMonth.value.minusMonths(1)
        _uiState.value = _uiState.value.copy(isLoading = true)
    }

    fun selectNextMonth() {
        val next = _selectedYearMonth.value.plusMonths(1)
        if (!next.isAfter(YearMonth.now())) {
            _selectedYearMonth.value = next
            _uiState.value = _uiState.value.copy(isLoading = true)
        }
    }

    fun selectCurrentMonth() {
        _selectedYearMonth.value = YearMonth.now()
    }

    fun deleteGroup(budgetId: Long) {
        viewModelScope.launch {
            budgetGroupRepository.deleteGroup(budgetId)
            com.spendly.tracker.widget.BudgetWidgetUpdateWorker.enqueueOneShot(context)
        }
    }
    
    fun moveGroupUp(budgetId: Long) {
        viewModelScope.launch {
            budgetGroupRepository.moveGroupUp(budgetId)
            com.spendly.tracker.widget.BudgetWidgetUpdateWorker.enqueueOneShot(context)
        }
    }
    
    fun moveGroupDown(budgetId: Long) {
        viewModelScope.launch {
            budgetGroupRepository.moveGroupDown(budgetId)
            com.spendly.tracker.widget.BudgetWidgetUpdateWorker.enqueueOneShot(context)
        }
    }

    private var isCreatingSmartDefaults = false

    fun runSmartDefaults() {
        if (isCreatingSmartDefaults) return
        viewModelScope.launch {
            isCreatingSmartDefaults = true
            try {
                val baseCurrency = userPreferencesRepository.baseCurrency.first()
                budgetGroupRepository.createSmartDefaults(baseCurrency)
                com.spendly.tracker.widget.BudgetWidgetUpdateWorker.enqueueOneShot(context)
            } finally {
                isCreatingSmartDefaults = false
            }
        }
    }

}
