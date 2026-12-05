package com.spendly.tracker.ui.screens.analytics

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.spendly.tracker.data.currency.CurrencyConversionService
import com.spendly.tracker.data.database.entity.TransactionEntity
import com.spendly.tracker.data.database.entity.TransactionType
import com.spendly.tracker.data.database.entity.TransactionWithSplits
import com.spendly.tracker.data.preferences.UserPreferencesRepository
import com.spendly.tracker.data.repository.SalaryMonthOverrideRepository
import com.spendly.tracker.data.repository.TransactionRepository
import com.spendly.tracker.data.repository.InsightsRepository
import com.spendly.tracker.domain.model.SmartInsight
import com.spendly.tracker.domain.usecase.ComputeInsightsUseCase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import com.spendly.tracker.presentation.common.TimePeriod
import com.spendly.tracker.presentation.common.TransactionTypeFilter
import com.spendly.tracker.presentation.common.defaultTimePeriod
import com.spendly.tracker.presentation.common.PaymentMode
import com.spendly.tracker.presentation.common.matchesAnalyticsSpendingFilter
import com.spendly.tracker.presentation.common.matchesAnalyticsIncomeFilter
import com.spendly.tracker.presentation.common.paymentMode
import com.spendly.tracker.presentation.common.getDateRangeForPeriod
import com.spendly.tracker.presentation.common.getDateRangeForYearMonthNavigation
import com.spendly.tracker.presentation.common.isCcBillPayment
import com.spendly.tracker.presentation.common.countsOnceTowardCcBillPaymentTotal
import com.spendly.tracker.presentation.common.resolveDateRangeForSelection
import com.spendly.tracker.utils.CurrencyUtils
import com.spendly.tracker.utils.DateRangeUtils
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import java.math.BigDecimal
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.YearMonth
import java.time.temporal.ChronoUnit
import javax.inject.Inject
import com.spendly.tracker.ui.components.BalancePoint

enum class ChartType { LINE, BAR, HEATMAP }

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class AnalyticsViewModel @Inject constructor(
    private val transactionRepository: TransactionRepository,
    private val userPreferencesRepository: UserPreferencesRepository,
    private val currencyConversionService: CurrencyConversionService,
    private val salaryMonthOverrideRepository: SalaryMonthOverrideRepository,
    private val insightsRepository: InsightsRepository,
    private val computeInsightsUseCase: ComputeInsightsUseCase,
    private val savedStateHandle: androidx.lifecycle.SavedStateHandle
) : ViewModel() {

    private val periodSelection = MutableStateFlow<AnalyticsPeriodSelection?>(null)
    
    private val _transactionTypeFilter = MutableStateFlow(TransactionTypeFilter.EXPENSE)
    val transactionTypeFilter: StateFlow<TransactionTypeFilter> = _transactionTypeFilter.asStateFlow()

    private val _selectedCurrency = MutableStateFlow("")
    val selectedCurrency: StateFlow<String> = _selectedCurrency.asStateFlow()

    private val _categoryFilter = MutableStateFlow<String?>(null)
    val categoryFilter: StateFlow<String?> = _categoryFilter.asStateFlow()

    private val _isUnifiedMode = MutableStateFlow(false)
    val isUnifiedMode: StateFlow<Boolean> = _isUnifiedMode.asStateFlow()

    val useFinancialMonth: StateFlow<Boolean> = userPreferencesRepository.useFinancialMonth
        .stateIn(viewModelScope, SharingStarted.Eagerly, true)

    val compactAnalyticsCards: StateFlow<Boolean> = userPreferencesRepository.compactAnalyticsCardsEnabled
        .stateIn(viewModelScope, SharingStarted.Eagerly, true)

    private val navMonthStartDay: StateFlow<Int> = userPreferencesRepository.monthStartDay
        .stateIn(viewModelScope, SharingStarted.Eagerly, 1)

    private val navUseFixedBudgetPeriodEnd: StateFlow<Boolean> = userPreferencesRepository.useFixedBudgetPeriodEnd
        .stateIn(viewModelScope, SharingStarted.Eagerly, false)

    private val navBudgetPeriodEndDay: StateFlow<Int> = userPreferencesRepository.budgetPeriodEndDay
        .stateIn(viewModelScope, SharingStarted.Eagerly, 31)

    private val navOverridesMap: StateFlow<Map<String, Int>> = salaryMonthOverrideRepository.overridesMap
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyMap())

    private val navSalaryDayAdjustment: StateFlow<DateRangeUtils.SalaryDayAdjustment> =
        userPreferencesRepository.salaryDayAdjustment
            .stateIn(viewModelScope, SharingStarted.Eagerly, DateRangeUtils.SalaryDayAdjustment.EXACT)

    private val _selectedChartType = MutableStateFlow(ChartType.LINE)
    val selectedChartType: StateFlow<ChartType> = _selectedChartType.asStateFlow()

    /** Current day, refreshed at midnight so an open-ended custom range keeps extending. */
    private val _today = MutableStateFlow(LocalDate.now())

    private val periodAnchorMonthKey = "periodAnchorMonth"

    /** True when month scrubber follows calendar months; false for pay-month boundaries. */
    private val periodNavUsesCalendarKey = "periodNavUsesCalendar"

    init {
        viewModelScope.launch {
            val (savedName, savedRange) = userPreferencesRepository.getAnalyticsPeriod().first()
            val savedPeriod = savedName?.let { name -> runCatching { TimePeriod.valueOf(name) }.getOrNull() }
            val restoredPeriod = when {
                savedPeriod == TimePeriod.CUSTOM && savedRange == null -> null
                else -> savedPeriod
            } ?: defaultTimePeriod(userPreferencesRepository.useFinancialMonth.first())

            if (restoredPeriod == TimePeriod.CUSTOM && savedRange != null) {
                val end = if (savedRange.endsNow) LocalDate.now().toEpochDay() else savedRange.endEpochDay
                savedStateHandle["customDateRange"] = savedRange.startEpochDay to end
                savedStateHandle["customRangeEndsNow"] = savedRange.endsNow
            } else if (restoredPeriod != TimePeriod.CUSTOM) {
                savedStateHandle["customDateRange"] = null
                savedStateHandle["customRangeEndsNow"] = false
            }
            updatePeriodAnchorForChip(restoredPeriod)
            publishPeriodSelection(restoredPeriod, persist = false)
        }

        // Keep an open-ended custom range current while the screen stays open across midnight.
        viewModelScope.launch {
            while (true) {
                _today.value = LocalDate.now()
                val now = LocalDateTime.now()
                val nextMidnight = now.toLocalDate().plusDays(1).atStartOfDay()
                delay(Duration.between(now, nextMidnight).toMillis().coerceAtLeast(60_000L))
            }
        }

        viewModelScope.launch {
            userPreferencesRepository.getAnalyticsChartType().collect { saved ->
                if (saved != null) {
                    try {
                        _selectedChartType.value = ChartType.valueOf(saved)
                    } catch (_: IllegalArgumentException) { }
                }
            }
        }

        // Load unified mode and baseCurrency preferences
        viewModelScope.launch {
            val baseCurrency = userPreferencesRepository.baseCurrency.first()
            _selectedCurrency.value = baseCurrency
            combine(
                userPreferencesRepository.unifiedCurrencyMode,
                userPreferencesRepository.displayCurrency
            ) { unifiedMode, displayCurrency ->
                unifiedMode to displayCurrency
            }.collect { (unifiedMode, displayCurrency) ->
                _isUnifiedMode.value = unifiedMode
                if (unifiedMode) {
                    _selectedCurrency.value = displayCurrency
                }
            }
        }

        viewModelScope.launch {
            computeInsightsUseCase()
        }
    }

    private fun publishPeriodSelection(period: TimePeriod, persist: Boolean = true) {
        val range = savedStateHandle.get<Pair<Long, Long>>("customDateRange")
        val selection = AnalyticsPeriodSelection(
            period = period,
            customRange = range?.let { LocalDate.ofEpochDay(it.first) to LocalDate.ofEpochDay(it.second) },
            endsNow = savedStateHandle.get<Boolean>("customRangeEndsNow") == true,
            anchorMonth = savedStateHandle.get<String>(periodAnchorMonthKey)?.let(YearMonth::parse),
        )
        periodSelection.value = selection
        if (persist) {
            viewModelScope.launch {
                userPreferencesRepository.saveAnalyticsPeriod(
                    period.name, range?.first, range?.second, selection.endsNow,
                )
            }
        }
    }

    private val _availableCurrencies = MutableStateFlow<List<String>>(emptyList())
    val availableCurrencies: StateFlow<List<String>> = _availableCurrencies.asStateFlow()

    private val _categorizationCoverage = MutableStateFlow(1f)
    val categorizationCoverage: StateFlow<Float> = _categorizationCoverage.asStateFlow()

    val insights: StateFlow<List<SmartInsight>> = insightsRepository.getAllInsights()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    // UI state used by the composable
    val uiState: StateFlow<AnalyticsUiState> = combine(
        combine(
            periodSelection.filterNotNull(),
            _today,
            _transactionTypeFilter,
            _selectedCurrency.filter { it.isNotBlank() },
        ) { selection, today, typeFilter, currency ->
            listOf(selection, today, typeFilter, currency)
        },
        combine(
            _isUnifiedMode,
            _categoryFilter,
        ) { isUnified, catFilter ->
            listOf(isUnified, catFilter)
        },
        combine(
            userPreferencesRepository.monthStartDay,
            userPreferencesRepository.useFinancialMonth,
            userPreferencesRepository.useFixedBudgetPeriodEnd,
            userPreferencesRepository.budgetPeriodEndDay,
            salaryMonthOverrideRepository.overridesMap,
            userPreferencesRepository.salaryDayAdjustment,
        ) { args ->
            @Suppress("UNCHECKED_CAST")
            listOf(
                args[0], args[1], args[2], args[3], args[4],
                args[5] as DateRangeUtils.SalaryDayAdjustment,
            )
        },
    ) { periodPack, filterPack, prefsPack ->
        @Suppress("UNCHECKED_CAST")
        val pl = periodPack as List<Any?>
        @Suppress("UNCHECKED_CAST")
        val fl = filterPack as List<Any?>
        @Suppress("UNCHECKED_CAST")
        val pr = prefsPack as List<Any?>
        val selection = pl[0] as AnalyticsPeriodSelection
        val today = pl[1] as LocalDate
        FilterState(
            period = selection.period,
            customRange = selection.customRange?.let { (start, end) ->
                start to if (selection.endsNow) maxOf(today, start) else end
            },
            anchorMonth = selection.anchorMonth,
            typeFilter = pl[2] as TransactionTypeFilter,
            currency = pl[3] as String,
            isUnifiedMode = fl[0] as Boolean,
            categoryFilter = fl[1] as String?,
            monthStartDay = pr[0] as Int,
            useFinancialMonth = pr[1] as Boolean,
            monthStartOverrides = pr[4] as Map<String, Int>,
            useFixedBudgetPeriodEnd = pr[2] as Boolean,
            budgetPeriodEndDay = pr[3] as Int,
            salaryDayAdjustment = pr[5] as DateRangeUtils.SalaryDayAdjustment,
        )
    }.flatMapLatest { filterState ->
        val period = if (filterState.period == TimePeriod.CUSTOM && filterState.customRange == null) {
            defaultTimePeriod(filterState.useFinancialMonth)
        } else filterState.period
        val dateRange = resolveDateRangeForSelection(
            period = period,
            customRange = filterState.customRange,
            monthStartDay = filterState.monthStartDay,
            useFinancialMonth = filterState.useFinancialMonth,
            monthStartOverrides = filterState.monthStartOverrides,
            useFixedBudgetPeriodEnd = filterState.useFixedBudgetPeriodEnd,
            budgetPeriodEndDay = filterState.budgetPeriodEndDay,
            salaryDayAdjustment = filterState.salaryDayAdjustment,
        )
        if (dateRange == null) {
            flowOf(AnalyticsUiState(period = period, periodAnchorMonth = filterState.anchorMonth))
        } else {
            // First load all transactions for the date range to get available currencies
            transactionRepository.getNetTransactionsBetweenDates(
                startDate = dateRange.first,
                endDate = dateRange.second
            ).flatMapLatest { allTransactions ->
                // Update available currencies using standard sorting (INR first, then alphabetical)
                val allCurrencies = CurrencyUtils.sortCurrencies(
                    allTransactions.map { it.currency }.distinct()
                )
                _availableCurrencies.value = allCurrencies

                val displayCurrency = if (filterState.isUnifiedMode || filterState.currency in allCurrencies) {
                    filterState.currency
                } else {
                    allCurrencies.firstOrNull() ?: filterState.currency
                }
                if (_selectedCurrency.value == filterState.currency && displayCurrency != filterState.currency) {
                    _selectedCurrency.value = displayCurrency
                }
                val transactions = if (filterState.isUnifiedMode) {
                    transactionRepository.getTransactionsWithSplitsFiltered(dateRange.first, dateRange.second)
                } else {
                    transactionRepository.getTransactionsWithSplitsFiltered(dateRange.first, dateRange.second, displayCurrency)
                }
                transactions.map { it to displayCurrency }
            }.mapLatest { (allTransactionsWithSplits, displayCurrency) ->
                val isUnified = filterState.isUnifiedMode
                val transactionTypeFilter = filterState.typeFilter
                // Filter by transaction type in memory (splits are already loaded)
                // Exclude loan repayments — they are fixed obligations, not discretionary spending
                // EXPENSE filter includes CREDIT card transactions — both represent money spent
                val filteredTransactionsWithSplits = (when (transactionTypeFilter) {
                    TransactionTypeFilter.ALL -> allTransactionsWithSplits
                    TransactionTypeFilter.EXPENSE -> allTransactionsWithSplits.filter {
                        it.transaction.matchesAnalyticsSpendingFilter()
                    }
                    TransactionTypeFilter.INCOME -> allTransactionsWithSplits.filter {
                        it.transaction.transactionType == com.spendly.tracker.data.database.entity.TransactionType.INCOME
                    }
                    TransactionTypeFilter.CREDIT -> allTransactionsWithSplits.filter {
                        it.transaction.transactionType == com.spendly.tracker.data.database.entity.TransactionType.CREDIT
                    }
                    TransactionTypeFilter.TRANSFER -> allTransactionsWithSplits.filter {
                        it.transaction.transactionType == com.spendly.tracker.data.database.entity.TransactionType.TRANSFER
                    }
                    TransactionTypeFilter.CC_BILL_PAYMENT -> allTransactionsWithSplits.filter {
                        it.transaction.isCcBillPayment()
                    }
                    TransactionTypeFilter.INVESTMENT -> allTransactionsWithSplits.filter {
                        it.transaction.transactionType == com.spendly.tracker.data.database.entity.TransactionType.INVESTMENT
                    }
                    TransactionTypeFilter.EXCLUDED -> allTransactionsWithSplits.filter {
                        it.transaction.isExcludedFromTracking
                    }
                }).filter { it.transaction.loanId == null }

                // Compute available categories BEFORE applying category filter
                val allCategoryNames = filteredTransactionsWithSplits
                    .flatMap { txWithSplits -> txWithSplits.getAmountByCategory().keys }
                    .map { it.ifEmpty { "Others" } }
                    .distinct()
                    .sorted()

                // Apply category filter
                val categoryFilteredWithSplits = filterState.categoryFilter?.let { cat ->
                    filteredTransactionsWithSplits.filter { txWithSplits ->
                        txWithSplits.getAmountByCategory().keys
                            .map { it.ifEmpty { "Others" } }
                            .contains(cat)
                    }
                } ?: filteredTransactionsWithSplits

                val filteredTransactions = categoryFilteredWithSplits.map { it.transaction }

                // Calculate total — convert if unified mode
                var totalSpending = BigDecimal.ZERO
                if (isUnified) {
                    for (tx in filteredTransactions) {
                        totalSpending += currencyConversionService.convertAmount(tx.amount, tx.currency, displayCurrency)
                    }
                } else {
                    totalSpending = filteredTransactions.sumOf { it.amount.toDouble() }.toBigDecimal()
                }

                // Keep the allocated amounts so the category detail uses the same totals.
                val categorySpending = mutableMapOf<String, MutableList<CategorySpend>>()
                for (txWithSplits in categoryFilteredWithSplits) {
                    val transaction = txWithSplits.transaction
                    txWithSplits.getAmountByCategory().forEach { (category, amount) ->
                        val categoryName = category.ifEmpty { "Others" }
                        val converted = convertAmount(amount, transaction.currency, displayCurrency, isUnified)
                        val spends = categorySpending.getOrPut(categoryName) { mutableListOf() }
                        val last = spends.lastOrNull()
                        if (last != null && last.transaction.id == transaction.id) {
                            spends[spends.lastIndex] = last.copy(amount = last.amount + converted)
                        } else {
                            spends.add(CategorySpend(transaction, converted))
                        }
                    }
                }

                val categoryBreakdown = categorySpending.map { (categoryName, spends) ->
                    val categoryTotal = spends.sumOf { it.amount }
                    CategoryData(
                        name = categoryName,
                        amount = categoryTotal,
                        percentage = if (totalSpending > BigDecimal.ZERO) {
                            (categoryTotal.divide(totalSpending, 4, java.math.RoundingMode.HALF_UP) * BigDecimal(100)).toFloat()
                        } else 0f,
                        transactionCount = spends.size
                    )
                }.sortedByDescending { it.amount }

                // Group by merchant — convert if unified
                val merchantBreakdown = filteredTransactions
                    .groupBy { it.merchantName }
                    .entries
                    .map { (merchant, txns) ->
                        val merchantAmount = if (isUnified) {
                            var sum = BigDecimal.ZERO
                            for (tx in txns) {
                                sum += currencyConversionService.convertAmount(tx.amount, tx.currency, displayCurrency)
                            }
                            sum
                        } else {
                            txns.sumOf { it.amount.toDouble() }.toBigDecimal()
                        }
                        MerchantData(
                            name = merchant,
                            amount = merchantAmount,
                            transactionCount = txns.size,
                            isSubscription = txns.any { it.isRecurring }
                        )
                    }
                    .sortedByDescending { it.amount }
                    .take(10)

                // Calculate average amount
                val averageAmount = if (filteredTransactions.isNotEmpty()) {
                    totalSpending.divide(BigDecimal(filteredTransactions.size), 2, java.math.RoundingMode.HALF_UP)
                } else {
                    BigDecimal.ZERO
                }

                // Get top category info
                val topCategory = categoryBreakdown.firstOrNull()

                // Compute categorization coverage (percentage of transactions with categories other than "Others")
                val totalCount = filteredTransactions.size
                val categorizedCount = filteredTransactions.count { it.category != "Others" && !it.category.isNullOrBlank() }
                val coverage = if (totalCount > 0) categorizedCount.toFloat() / totalCount else 1f
                _categorizationCoverage.value = coverage

                // Previous period, using its real boundaries. A pay month can be 30 or 31 days
                // long, so deriving the previous period by counting backwards from the current
                // start drifts by a day and drops rows dated on the previous period's first day.
                val previousPeriod = previousPeriodRange(
                    dateRange = dateRange,
                    period = period,
                    isMonthNavigation = filterState.anchorMonth != null,
                    monthStartDay = filterState.monthStartDay,
                    useFinancialMonth = filterState.useFinancialMonth,
                    monthStartOverrides = filterState.monthStartOverrides,
                    useFixedBudgetPeriodEnd = filterState.useFixedBudgetPeriodEnd,
                    budgetPeriodEndDay = filterState.budgetPeriodEndDay,
                    salaryDayAdjustment = filterState.salaryDayAdjustment,
                )
                val previousPeriodTxs = if (filterState.isUnifiedMode) {
                    transactionRepository.getTransactionsWithSplitsFiltered(
                        startDate = previousPeriod.first,
                        endDate = previousPeriod.second,
                    ).first()
                } else {
                    transactionRepository.getTransactionsWithSplitsFiltered(
                        startDate = previousPeriod.first,
                        endDate = previousPeriod.second,
                        currency = displayCurrency,
                    ).first()
                }
                // Flow totals (outflow, spending) are compared against the slice of the previous
                // period covering the days elapsed so far, so a running period is never compared
                // against a full one. Lumpy totals (income, investments) are credited on a fixed
                // day, so they are compared against the whole previous period - slicing it would
                // drop the salary/SIP and report a meaningless jump.
                val elapsedRange = elapsedAlignedRange(previousPeriod, dateRange)
                val elapsedPreviousTxs = previousPeriodTxs.filter {
                    val date = it.transaction.dateTime.toLocalDate()
                    !date.isBefore(elapsedRange.first) && !date.isAfter(elapsedRange.second)
                }

                val periodOutflow = computePeriodOutflow(
                    allTransactionsWithSplits = allTransactionsWithSplits,
                    isUnified = isUnified,
                    displayCurrency = displayCurrency,
                    previousPeriodTxs = elapsedPreviousTxs,
                )

                val incomeSummary = computeIncomeSummary(
                    allTransactionsWithSplits = allTransactionsWithSplits,
                    previousPeriodTxs = previousPeriodTxs,
                    isUnified = isUnified,
                    displayCurrency = displayCurrency,
                    outflowTotal = periodOutflow?.total ?: BigDecimal.ZERO,
                )

                val investmentInsights = computeInvestmentInsights(
                    allTransactionsWithSplits = allTransactionsWithSplits,
                    previousPeriodTxs = previousPeriodTxs,
                    isUnified = isUnified,
                    displayCurrency = displayCurrency,
                )

                val paymentModeBreakdown = if (transactionTypeFilter == TransactionTypeFilter.EXPENSE) {
                    computePaymentModeBreakdown(
                        transactions = allTransactionsWithSplits.map { it.transaction },
                        totalSpending = totalSpending,
                        isUnified = isUnified,
                        displayCurrency = displayCurrency,
                        previousPeriodTxs = elapsedPreviousTxs.map { it.transaction },
                    )
                } else {
                    null
                }

                val accountBreakdowns = mutableMapOf<String, List<AccountSpendData>>()
                if (periodOutflow != null) {
                    val outflowTxs = allTransactionsWithSplits.map { it.transaction }
                        .filter { tx ->
                            !tx.isExcludedFromTracking && (
                                tx.matchesAnalyticsSpendingFilter() ||
                                    tx.transactionType == TransactionType.INVESTMENT ||
                                    tx.countsOnceTowardCcBillPaymentTotal()
                                )
                        }
                    var outflowTotalForBreakdown = BigDecimal.ZERO
                    if (isUnified) {
                        for (tx in outflowTxs) {
                            outflowTotalForBreakdown += currencyConversionService.convertAmount(tx.amount, tx.currency, displayCurrency)
                        }
                    } else {
                        outflowTotalForBreakdown = outflowTxs.sumOf { it.amount.toDouble() }.toBigDecimal()
                    }
                    accountBreakdowns["outflow"] = computeAccountBreakdownForList(
                        transactions = outflowTxs,
                        totalAmount = outflowTotalForBreakdown,
                        isUnified = isUnified,
                        displayCurrency = displayCurrency,
                        currencyConversionService = currencyConversionService,
                    )
                }

                val spendingTxs = if (transactionTypeFilter == TransactionTypeFilter.ALL) {
                    filteredTransactions.filter { it.matchesAnalyticsSpendingFilter() && !it.isExcludedFromTracking }
                } else {
                    filteredTransactions.filter { !it.isExcludedFromTracking }
                }
                var spendingTotalForBreakdown = BigDecimal.ZERO
                if (isUnified) {
                    for (tx in spendingTxs) {
                        spendingTotalForBreakdown += currencyConversionService.convertAmount(tx.amount, tx.currency, displayCurrency)
                    }
                } else {
                    spendingTotalForBreakdown = spendingTxs.sumOf { it.amount.toDouble() }.toBigDecimal()
                }
                val amountBuckets = computeAmountBuckets(
                    transactions = spendingTxs,
                    isUnified = isUnified,
                    displayCurrency = displayCurrency,
                )
                accountBreakdowns["spending"] = computeAccountBreakdownForList(
                    transactions = spendingTxs,
                    totalAmount = spendingTotalForBreakdown,
                    isUnified = isUnified,
                    displayCurrency = displayCurrency,
                    currencyConversionService = currencyConversionService,
                )

                if (investmentInsights != null) {
                    val investmentTxs = allTransactionsWithSplits.map { it.transaction }
                        .filter { it.transactionType == TransactionType.INVESTMENT && !it.isExcludedFromTracking }
                    accountBreakdowns["investments"] = computeAccountBreakdownForList(
                        transactions = investmentTxs,
                        totalAmount = investmentInsights.totalInvested,
                        isUnified = isUnified,
                        displayCurrency = displayCurrency,
                        currencyConversionService = currencyConversionService,
                    )
                }

                // One set of buckets feeds every series, so spending, income and outflow
                // always line up on the same axis.
                val trendBuckets = trendBuckets(
                    transactions = filteredTransactions,
                    startDate = dateRange.first,
                    endDate = dateRange.second,
                    selectedPeriod = period,
                )
                val allPeriodTransactions = allTransactionsWithSplits.map { it.transaction }

                // Same rules as computeIncomeSummary, so the source list always sums to the hero figure.
                val incomeSources = allPeriodTransactions
                    .filter {
                        !it.isExcludedFromTracking &&
                            it.transactionType == TransactionType.INCOME &&
                            it.loanId == null
                    }
                    .groupBy { it.merchantName.trim().ifBlank { "Income" } }
                    .map { (name, rows) ->
                        IncomeSourceData(
                            name = name,
                            total = rows.fold(BigDecimal.ZERO) { acc, tx ->
                                acc + convertAmount(tx.amount, tx.currency, displayCurrency, isUnified)
                            },
                            count = rows.size,
                        )
                    }
                    .filter { it.total > BigDecimal.ZERO }
                    .sortedByDescending { it.total }

                AnalyticsUiState(
                    transactions = filteredTransactions,
                    periodTransactions = allPeriodTransactions,
                    totalExpense = totalSpending,
                    totalIncome = BigDecimal.ZERO,
                    netSavings = BigDecimal.ZERO,
                    categoryBreakdown = categoryBreakdown,
                    topMerchants = merchantBreakdown,
                    amountBuckets = amountBuckets,
                    spendingTrend = calculateSpendingTrend(filteredTransactions, trendBuckets, displayCurrency),
                    incomeTrend = calculateIncomeTrend(
                        transactions = allPeriodTransactions,
                        buckets = trendBuckets,
                        isUnified = isUnified,
                        displayCurrency = displayCurrency,
                    ),
                    outflowTrend = calculateOutflowTrend(
                        transactions = allPeriodTransactions,
                        buckets = trendBuckets,
                        isUnified = isUnified,
                        displayCurrency = displayCurrency,
                    ),
                    isLoading = false,
                    error = null,
                    dateRange = dateRange,
                    period = period,
                    periodAnchorMonth = filterState.anchorMonth,
                    periodStart = dateRange.first,
                    periodEnd = dateRange.second,
                    periodOutflow = periodOutflow,
                    incomeSummary = incomeSummary,
                    investmentInsights = investmentInsights,
                    paymentModeBreakdown = paymentModeBreakdown,
                    accountBreakdowns = accountBreakdowns,
                    currency = displayCurrency,
                    insights = insights.value,
                    incomeSources = incomeSources,
                    categorizationCoverage = coverage,
                    categorySpending = categorySpending,
                )
            }
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = AnalyticsUiState(isLoading = true)
    )

    internal fun categoryAnalytics(category: String): Flow<CategoryAnalyticsUiState> = uiState.map { state ->
        val summary = state.categoryBreakdown.firstOrNull { it.name == category }
        val range = state.dateRange
        if (summary == null || range == null) {
            return@map CategoryAnalyticsUiState(isLoading = state.isLoading)
        }

        val spending = state.categorySpending[category].orEmpty()
        val dailyTotals = spending.groupingBy { it.transaction.dateTime.toLocalDate() }
            .fold(BigDecimal.ZERO) { total, spend -> total + spend.amount }
        val trend = trendBuckets(state.transactions, range.first, range.second, state.period).map { bucket ->
            var date = bucket.start
            var amount = BigDecimal.ZERO
            while (date <= bucket.end) {
                amount += dailyTotals[date] ?: BigDecimal.ZERO
                date = date.plusDays(1)
            }
            BalancePoint(bucket.timestamp.atStartOfDay(), amount, state.currency)
        }
        val merchants = spending.groupBy { it.transaction.merchantName }.map { (merchant, spends) ->
            MerchantData(
                name = merchant,
                amount = spends.sumOf { it.amount },
                transactionCount = spends.size,
                isSubscription = spends.any { it.transaction.isRecurring },
            )
        }.sortedByDescending { it.amount }.take(5)

        CategoryAnalyticsUiState(
            isLoading = false,
            summary = summary,
            range = range,
            currency = state.currency,
            trend = trend,
            merchants = merchants,
        )
    }.flowOn(Dispatchers.Default)

    fun selectPeriod(period: TimePeriod) {
        if (period != TimePeriod.CUSTOM) {
            savedStateHandle["customDateRange"] = null
            savedStateHandle["customRangeEndsNow"] = false
            updatePeriodAnchorForChip(period)
        }
        publishPeriodSelection(period)
    }

    private fun updatePeriodAnchorForChip(period: TimePeriod) {
        val anchor = when (period) {
            TimePeriod.THIS_MONTH, TimePeriod.CALENDAR_MONTH -> YearMonth.now()
            TimePeriod.LAST_MONTH -> YearMonth.now().minusMonths(1)
            TimePeriod.LAST_3_MONTHS, TimePeriod.LAST_6_MONTHS, TimePeriod.THIS_YEAR -> null
            TimePeriod.ALL, TimePeriod.CURRENT_FY, TimePeriod.CUSTOM -> null
        }
        savedStateHandle[periodAnchorMonthKey] = anchor?.toString()
        when (period) {
            TimePeriod.CALENDAR_MONTH -> savedStateHandle[periodNavUsesCalendarKey] = true
            TimePeriod.THIS_MONTH, TimePeriod.LAST_MONTH -> savedStateHandle[periodNavUsesCalendarKey] = false
            TimePeriod.LAST_3_MONTHS, TimePeriod.LAST_6_MONTHS, TimePeriod.THIS_YEAR, TimePeriod.ALL, TimePeriod.CURRENT_FY -> savedStateHandle.remove<Boolean>(periodNavUsesCalendarKey)
            TimePeriod.CUSTOM -> Unit
        }
    }

    /** Whether scrubber steps calendar months vs pay months (from chip or persisted nav mode). */
    private fun resolveUsesCalendarMonthNavigation(): Boolean {
        savedStateHandle.get<Boolean>(periodNavUsesCalendarKey)?.let { return it }
        return periodSelection.value?.period == TimePeriod.CALENDAR_MONTH
    }

    fun setTransactionTypeFilter(filter: TransactionTypeFilter) {
        _transactionTypeFilter.value = filter
    }

    fun selectCurrency(currency: String) {
        _selectedCurrency.value = currency
    }

    fun setCategoryFilter(category: String) {
        _categoryFilter.value = category
    }

    fun clearCategoryFilter() {
        _categoryFilter.value = null
    }

    fun setChartType(type: ChartType) {
        _selectedChartType.value = type
        viewModelScope.launch {
            userPreferencesRepository.saveAnalyticsChartType(type.name)
        }
    }

    /**
     * @param anchorMonth When set (month scrubber), keeps prev/next navigation. Null for manual date-picker ranges.
     */
    fun setCustomDateRange(
        startDate: LocalDate,
        endDate: LocalDate,
        anchorMonth: YearMonth? = null,
    ) {
        require(startDate <= endDate) {
            "Start date ($startDate) must be before or equal to end date ($endDate)"
        }
        savedStateHandle["customDateRange"] = startDate.toEpochDay() to endDate.toEpochDay()
        savedStateHandle["customRangeEndsNow"] = false
        savedStateHandle[periodAnchorMonthKey] = anchorMonth?.toString()
        if (anchorMonth == null) {
            savedStateHandle.remove<Boolean>(periodNavUsesCalendarKey)
        }
        publishPeriodSelection(TimePeriod.CUSTOM)
    }

    /**
     * Sets a custom range that starts on [startDate] and keeps its end on the current day.
     *
     * The stored end is refreshed to today each time the range is read, so the analytics period
     * grows by a day without the user having to edit it.
     */
    fun setCustomDateRangeUntilNow(startDate: LocalDate) {
        val today = LocalDate.now()
        require(startDate <= today) {
            "Start date ($startDate) must be before or equal to today ($today)"
        }
        savedStateHandle["customDateRange"] = startDate.toEpochDay() to today.toEpochDay()
        savedStateHandle["customRangeEndsNow"] = true
        savedStateHandle[periodAnchorMonthKey] = null
        savedStateHandle.remove<Boolean>(periodNavUsesCalendarKey)
        publishPeriodSelection(TimePeriod.CUSTOM)
    }

    /**
     * Steps to an adjacent pay-month or calendar-month anchor ([yearMonth] key).
     */
    fun stepMonth(offset: Long) {
        val yearMonth = periodSelection.value?.anchorMonth?.plusMonths(offset) ?: return
        if (yearMonth > YearMonth.now()) return
        val payPeriodEnabled = useFinancialMonth.value
        val usesCalendar = resolveUsesCalendarMonthNavigation()
        when {
            yearMonth == YearMonth.now() && usesCalendar ->
                selectPeriod(TimePeriod.CALENDAR_MONTH)
            yearMonth == YearMonth.now() && !usesCalendar && payPeriodEnabled ->
                selectPeriod(TimePeriod.THIS_MONTH)
            yearMonth == YearMonth.now() && !usesCalendar && !payPeriodEnabled ->
                selectPeriod(TimePeriod.CALENDAR_MONTH)
            else -> {
                val range = getDateRangeForYearMonthNavigation(
                    yearMonth = yearMonth,
                    useCalendarMonth = usesCalendar,
                    monthStartDay = navMonthStartDay.value,
                    monthStartOverrides = navOverridesMap.value,
                    useFixedBudgetPeriodEnd = navUseFixedBudgetPeriodEnd.value,
                    budgetPeriodEndDay = navBudgetPeriodEndDay.value,
                    salaryDayAdjustment = navSalaryDayAdjustment.value,
                )
                setCustomDateRange(range.first, range.second, anchorMonth = yearMonth)
            }
        }
    }

    /**
     * One bucket of the trend axis.
     *
     * Every series (spending, income, outflow) is bucketed with the same boundaries so the
     * lines can be compared directly without one of them drifting out of alignment.
     */
    private data class TrendBucket(
        val start: LocalDate,
        val end: LocalDate,
        val timestamp: LocalDate,
    )

    private fun trendBuckets(
        transactions: List<com.spendly.tracker.data.database.entity.TransactionEntity>,
        startDate: LocalDate,
        endDate: LocalDate,
        selectedPeriod: TimePeriod,
    ): List<TrendBucket> {
        val buckets = mutableListOf<TrendBucket>()

        when {
            selectedPeriod == TimePeriod.ALL || selectedPeriod == TimePeriod.CURRENT_FY -> {
                val actualStartDate = if (selectedPeriod == TimePeriod.ALL && transactions.isNotEmpty()) {
                    val firstTxDate = transactions.minByOrNull { it.dateTime }?.dateTime?.toLocalDate() ?: startDate
                    if (firstTxDate.isAfter(startDate)) firstTxDate.withDayOfMonth(1) else startDate
                } else {
                    startDate
                }

                val yearsInRange = ChronoUnit.YEARS.between(actualStartDate, endDate)
                val aggregateByYear = selectedPeriod == TimePeriod.ALL && yearsInRange >= 2

                if (aggregateByYear) {
                    var currentYear = actualStartDate.withDayOfYear(1)
                    val lastYear = endDate.withDayOfYear(1)
                    while (!currentYear.isAfter(lastYear) && !currentYear.isAfter(LocalDate.now().withDayOfYear(1))) {
                        val endOfYear = currentYear.withDayOfYear(currentYear.lengthOfYear())
                        buckets.add(
                            TrendBucket(
                                start = currentYear,
                                end = endOfYear,
                                timestamp = currentYear,
                            )
                        )
                        currentYear = currentYear.plusYears(1)
                    }
                } else {
                    var currentMonth = actualStartDate.withDayOfMonth(1)
                    val lastMonth = endDate.withDayOfMonth(1)
                    while (!currentMonth.isAfter(lastMonth) && !currentMonth.isAfter(LocalDate.now().withDayOfMonth(1))) {
                        val endOfMonth = currentMonth.withDayOfMonth(currentMonth.lengthOfMonth())
                        buckets.add(
                            TrendBucket(
                                start = currentMonth,
                                end = endOfMonth,
                                timestamp = currentMonth,
                            )
                        )
                        currentMonth = currentMonth.plusMonths(1)
                    }
                }
            }
            selectedPeriod in setOf(
                TimePeriod.LAST_3_MONTHS,
                TimePeriod.LAST_6_MONTHS,
                TimePeriod.THIS_YEAR,
            ) -> {
                var currentMonth = startDate.withDayOfMonth(1)
                val lastMonth = endDate.withDayOfMonth(1)
                while (!currentMonth.isAfter(lastMonth) && !currentMonth.isAfter(LocalDate.now().withDayOfMonth(1))) {
                    val endOfMonth = currentMonth.withDayOfMonth(currentMonth.lengthOfMonth())
                    buckets.add(
                        TrendBucket(
                            start = currentMonth,
                            end = endOfMonth,
                            timestamp = currentMonth,
                        )
                    )
                    currentMonth = currentMonth.plusMonths(1)
                }
            }
            else -> {
                val rangeDays = ChronoUnit.DAYS.between(startDate, endDate).toInt() + 1
                if (rangeDays > 90) {
                    // Aggregate into weekly buckets when range exceeds 3 months
                    val weekStart = startDate.minusDays(startDate.dayOfWeek.value.toLong() - 1)
                    var currentWeek = weekStart
                    while (!currentWeek.isAfter(endDate) && !currentWeek.isAfter(LocalDate.now())) {
                        val weekEnd = currentWeek.plusDays(6).coerceAtMost(endDate).coerceAtMost(LocalDate.now())
                        val bucketStart = currentWeek.coerceAtLeast(startDate)
                        buckets.add(
                            TrendBucket(
                                start = bucketStart,
                                end = weekEnd,
                                timestamp = bucketStart,
                            )
                        )
                        currentWeek = currentWeek.plusWeeks(1)
                    }
                } else {
                    var currentDate = startDate
                    while (!currentDate.isAfter(endDate) && !currentDate.isAfter(LocalDate.now())) {
                        buckets.add(
                            TrendBucket(
                                start = currentDate,
                                end = currentDate,
                                timestamp = currentDate,
                            )
                        )
                        currentDate = currentDate.plusDays(1)
                    }
                }
            }
        }
        return buckets
    }

    private fun calculateSpendingTrend(
        transactions: List<com.spendly.tracker.data.database.entity.TransactionEntity>,
        buckets: List<TrendBucket>,
        displayCurrency: String,
    ): List<BalancePoint> {
        val currency = transactions.firstOrNull()?.currency ?: displayCurrency
        return buckets.map { bucket ->
            val totalAmount = transactions
                .filter { it.dateTime.toLocalDate() in bucket.start..bucket.end }
                .sumOf { it.amount.toDouble() }
                .toBigDecimal()
            BalancePoint(
                timestamp = bucket.timestamp.atStartOfDay(),
                balance = totalAmount,
                currency = currency,
            )
        }
    }

    /**
     * Income per bucket, using the same rules as [computeIncomeSummary] so the trend and the
     * summary card can never disagree.
     */
    private suspend fun calculateIncomeTrend(
        transactions: List<com.spendly.tracker.data.database.entity.TransactionEntity>,
        buckets: List<TrendBucket>,
        isUnified: Boolean,
        displayCurrency: String,
    ): List<BalancePoint> = buckets.map { bucket ->
        var total = BigDecimal.ZERO
        for (tx in transactions) {
            if (tx.isExcludedFromTracking) continue
            if (!tx.matchesAnalyticsIncomeFilter()) continue
            if (tx.dateTime.toLocalDate() !in bucket.start..bucket.end) continue
            total += convertAmount(tx.amount, tx.currency, displayCurrency, isUnified)
        }
        BalancePoint(
            timestamp = bucket.timestamp.atStartOfDay(),
            balance = total,
            currency = displayCurrency,
        )
    }

    /**
     * Outflow per bucket: spending plus investments plus card bill payments, matching
     * [computePeriodOutflow] so "net flow" on the trend means the same thing as the hero card.
     */
    private suspend fun calculateOutflowTrend(
        transactions: List<com.spendly.tracker.data.database.entity.TransactionEntity>,
        buckets: List<TrendBucket>,
        isUnified: Boolean,
        displayCurrency: String,
    ): List<BalancePoint> = buckets.map { bucket ->
        var total = BigDecimal.ZERO
        for (tx in transactions) {
            if (tx.isExcludedFromTracking) continue
            val counts = tx.matchesAnalyticsSpendingFilter() ||
                tx.transactionType == TransactionType.INVESTMENT ||
                tx.countsOnceTowardCcBillPaymentTotal()
            if (!counts) continue
            if (tx.dateTime.toLocalDate() !in bucket.start..bucket.end) continue
            total += convertAmount(tx.amount, tx.currency, displayCurrency, isUnified)
        }
        BalancePoint(
            timestamp = bucket.timestamp.atStartOfDay(),
            balance = total,
            currency = displayCurrency,
        )
    }

    private suspend fun convertAmount(
        amount: BigDecimal,
        fromCurrency: String,
        toCurrency: String,
        isUnified: Boolean,
    ): BigDecimal = if (isUnified) {
        currencyConversionService.convertAmount(amount, fromCurrency, toCurrency)
    } else {
        amount
    }

    private suspend fun computePeriodOutflow(
        allTransactionsWithSplits: List<TransactionWithSplits>,
        isUnified: Boolean,
        displayCurrency: String,
        previousPeriodTxs: List<TransactionWithSplits> = emptyList(),
    ): PeriodOutflowSummary? {
        var spending = BigDecimal.ZERO
        var invested = BigDecimal.ZERO
        var ccBillPayment = BigDecimal.ZERO
        var spendingCount = 0
        var investmentCount = 0
        var ccBillPaymentCount = 0

        for (item in allTransactionsWithSplits) {
            val tx = item.transaction
            if (tx.isExcludedFromTracking) continue
            val amount = convertAmount(tx.amount, tx.currency, displayCurrency, isUnified)
            when {
                tx.matchesAnalyticsSpendingFilter() -> { spending += amount; spendingCount++ }
                tx.transactionType == TransactionType.INVESTMENT -> { invested += amount; investmentCount++ }
                tx.countsOnceTowardCcBillPaymentTotal() -> { ccBillPayment += amount; ccBillPaymentCount++ }
            }
        }

        val total = spending + invested + ccBillPayment
        if (total <= BigDecimal.ZERO) return null

        var previousTotal = BigDecimal.ZERO
        var previousSpending = BigDecimal.ZERO
        for (item in previousPeriodTxs) {
            val tx = item.transaction
            if (tx.isExcludedFromTracking) continue
            val amount = convertAmount(tx.amount, tx.currency, displayCurrency, isUnified)
            when {
                tx.matchesAnalyticsSpendingFilter() -> { previousTotal += amount; previousSpending += amount }
                tx.transactionType == TransactionType.INVESTMENT -> previousTotal += amount
                tx.countsOnceTowardCcBillPaymentTotal() -> previousTotal += amount
            }
        }
        val deltaPercent = if (previousTotal > BigDecimal.ZERO) {
            val delta = total.subtract(previousTotal)
            (delta.divide(previousTotal, 4, java.math.RoundingMode.HALF_UP) * BigDecimal(100)).toFloat()
        } else null
        val spendingDeltaPercent = if (previousSpending > BigDecimal.ZERO) {
            val delta = spending.subtract(previousSpending)
            (delta.divide(previousSpending, 4, java.math.RoundingMode.HALF_UP) * BigDecimal(100)).toFloat()
        } else null

        return PeriodOutflowSummary(
            total = total,
            spending = spending,
            invested = invested,
            ccBillPayment = ccBillPayment,
            transactionCount = spendingCount + investmentCount + ccBillPaymentCount,
            spendingTransactionCount = spendingCount,
            investmentTransactionCount = investmentCount,
            ccBillPaymentTransactionCount = ccBillPaymentCount,
            currency = displayCurrency,
            deltaPercent = deltaPercent,
            spendingDeltaPercent = spendingDeltaPercent,
        )
    }

    private suspend fun computeIncomeSummary(
        allTransactionsWithSplits: List<TransactionWithSplits>,
        previousPeriodTxs: List<TransactionWithSplits>,
        isUnified: Boolean,
        displayCurrency: String,
        outflowTotal: BigDecimal,
    ): PeriodIncomeSummary? {
        suspend fun incomeAmounts(items: List<TransactionWithSplits>) = items
            .map { it.transaction }
            .filter { !it.isExcludedFromTracking && it.transactionType == TransactionType.INCOME && it.loanId == null }
            .map { convertAmount(it.amount, it.currency, displayCurrency, isUnified) }

        val current = incomeAmounts(allTransactionsWithSplits)
        if (current.isEmpty()) return null
        val total = current.fold(BigDecimal.ZERO) { acc, a -> acc + a }
        if (total <= BigDecimal.ZERO) return null

        val previousTotal = incomeAmounts(previousPeriodTxs).fold(BigDecimal.ZERO) { acc, a -> acc + a }
        val deltaPercent = if (previousTotal > BigDecimal.ZERO) {
            (total.subtract(previousTotal).divide(previousTotal, 4, java.math.RoundingMode.HALF_UP) * BigDecimal(100)).toFloat()
        } else null

        return PeriodIncomeSummary(
            total = total,
            transactionCount = current.size,
            largest = current.max(),
            net = total - outflowTotal,
            currency = displayCurrency,
            deltaPercent = deltaPercent,
        )
    }

    private suspend fun computeInvestmentInsights(
        allTransactionsWithSplits: List<TransactionWithSplits>,
        previousPeriodTxs: List<TransactionWithSplits>,
        isUnified: Boolean,
        displayCurrency: String,
    ): InvestmentInsights? {
        val investmentTxs = allTransactionsWithSplits.filter {
            it.transaction.transactionType == TransactionType.INVESTMENT &&
                !it.transaction.isExcludedFromTracking
        }
        if (investmentTxs.isEmpty()) return null

        var totalInvested = BigDecimal.ZERO
        for (item in investmentTxs) {
            val tx = item.transaction
            totalInvested += convertAmount(tx.amount, tx.currency, displayCurrency, isUnified)
        }
        val count = investmentTxs.size

        var previousTotal = BigDecimal.ZERO
        for (item in previousPeriodTxs) {
            val tx = item.transaction
            if (tx.transactionType == TransactionType.INVESTMENT && !tx.isExcludedFromTracking) {
                previousTotal += convertAmount(tx.amount, tx.currency, displayCurrency, isUnified)
            }
        }

        val deltaPercent = if (previousTotal > BigDecimal.ZERO) {
            val delta = totalInvested.subtract(previousTotal)
            (delta.divide(previousTotal, 4, java.math.RoundingMode.HALF_UP) * BigDecimal(100)).toFloat()
        } else {
            null
        }

        val topMerchants = investmentTxs
            .groupBy { it.transaction.merchantName }
            .map { (merchant, txns) ->
                var merchantTotal = BigDecimal.ZERO
                for (item in txns) {
                    val tx = item.transaction
                    merchantTotal += convertAmount(tx.amount, tx.currency, displayCurrency, isUnified)
                }
                MerchantData(
                    name = merchant,
                    amount = merchantTotal,
                    transactionCount = txns.size,
                    isSubscription = txns.any { it.transaction.isRecurring },
                )
            }
            .sortedByDescending { it.amount }
            .take(10)

        val recurringCount = investmentTxs.count { it.transaction.isRecurring }

        var largestInvestment = BigDecimal.ZERO
        for (item in investmentTxs) {
            val tx = item.transaction
            val converted = convertAmount(tx.amount, tx.currency, displayCurrency, isUnified)
            if (converted > largestInvestment) largestInvestment = converted
        }

        val categoryAmounts = mutableMapOf<String, BigDecimal>()
        val categoryCounts = mutableMapOf<String, Int>()
        for (item in investmentTxs) {
            val tx = item.transaction
            val splits = item.splits
            val amountsByCategory = if (splits.isNotEmpty()) {
                splits.associate { split ->
                    val cat = split.category.ifEmpty { "Others" }
                    cat to convertAmount(split.amount, tx.currency, displayCurrency, isUnified)
                }
            } else {
                val cat = tx.category.ifEmpty { "Others" }
                mapOf(cat to convertAmount(tx.amount, tx.currency, displayCurrency, isUnified))
            }
            amountsByCategory.forEach { (category, amount) ->
                categoryAmounts[category] = (categoryAmounts[category] ?: BigDecimal.ZERO) + amount
                categoryCounts[category] = (categoryCounts[category] ?: 0) + 1
            }
        }
        val topCategoryEntry = categoryAmounts.maxByOrNull { it.value }
        val topCategory = topCategoryEntry?.key
        val topCategoryPercentage = if (topCategory != null && totalInvested > BigDecimal.ZERO) {
            (topCategoryEntry.value.divide(totalInvested, 4, java.math.RoundingMode.HALF_UP) * BigDecimal(100)).toFloat()
        } else {
            0f
        }

        return InvestmentInsights(
            totalInvested = totalInvested,
            transactionCount = count,
            recurringCount = recurringCount,
            largestInvestment = largestInvestment,
            topCategory = topCategory,
            topCategoryPercentage = topCategoryPercentage,
            previousPeriodTotal = previousTotal,
            deltaPercent = deltaPercent,
            topMerchants = topMerchants,
            currency = displayCurrency,
        )
    }

    private suspend fun computeAmountBuckets(
        transactions: List<TransactionEntity>,
        isUnified: Boolean,
        displayCurrency: String,
    ): List<AmountBucketData> {
        if (transactions.isEmpty()) return emptyList()
        val amounts = transactions.map { tx ->
            if (isUnified) {
                currencyConversionService.convertAmount(tx.amount, tx.currency, displayCurrency)
            } else {
                tx.amount
            }
        }
        val total = amounts.fold(BigDecimal.ZERO) { acc, a -> acc + a }
        return AMOUNT_BUCKETS.map { bucket ->
            val inBucket = amounts.filter { it >= bucket.min && (bucket.max == null || it < bucket.max) }
            val bucketTotal = inBucket.fold(BigDecimal.ZERO) { acc, a -> acc + a }
            AmountBucketData(
                label = bucket.label,
                rangeLabel = bucket.rangeLabel,
                amount = bucketTotal,
                transactionCount = inBucket.size,
                minAmount = bucket.min.toLong(),
                maxAmount = bucket.max?.toLong(),
                percentage = if (total > BigDecimal.ZERO) {
                    bucketTotal.divide(total, 4, java.math.RoundingMode.HALF_UP).toFloat() * 100f
                } else 0f,
            )
        }
    }

    private data class AmountBucketRange(
        val label: String,
        val rangeLabel: String,
        val min: BigDecimal,
        val max: BigDecimal?,
    )

    private companion object {
        val AMOUNT_BUCKETS = listOf(
            AmountBucketRange("Small", "Under 500", BigDecimal.ZERO, BigDecimal(500)),
            AmountBucketRange("Medium", "500 – 2,000", BigDecimal(500), BigDecimal(2000)),
            AmountBucketRange("Large", "2,000 – 10,000", BigDecimal(2000), BigDecimal(10000)),
            AmountBucketRange("Very large", "10,000+", BigDecimal(10000), null),
        )
    }

    private suspend fun computePaymentModeBreakdown(
        transactions: List<TransactionEntity>,
        totalSpending: BigDecimal,
        isUnified: Boolean,
        displayCurrency: String,
        previousPeriodTxs: List<TransactionEntity> = emptyList(),
    ): PaymentModeBreakdown? {
        val spendingTxs = transactions.filter {
            !it.isExcludedFromTracking && it.matchesAnalyticsSpendingFilter()
        }
        if (spendingTxs.isEmpty()) return null

        var creditTotal = BigDecimal.ZERO
        var creditCount = 0
        var bankTotal = BigDecimal.ZERO
        var bankCount = 0
        var cashTotal = BigDecimal.ZERO
        var cashCount = 0

        for (tx in spendingTxs) {
            val mode = tx.paymentMode() ?: continue
            val converted = convertAmount(tx.amount, tx.currency, displayCurrency, isUnified)
            when (mode) {
                PaymentMode.CREDIT_CARD -> { creditTotal += converted; creditCount++ }
                PaymentMode.BANK_ACCOUNT -> { bankTotal += converted; bankCount++ }
                PaymentMode.CASH -> { cashTotal += converted; cashCount++ }
            }
        }

        fun stat(mode: PaymentMode, total: BigDecimal, count: Int): PaymentModeStat? {
            if (total <= BigDecimal.ZERO) return null
            return PaymentModeStat(
                mode = mode,
                total = total,
                transactionCount = count,
                percentOfTotal = if (totalSpending > BigDecimal.ZERO) {
                    (total.divide(totalSpending, 4, java.math.RoundingMode.HALF_UP) * BigDecimal(100)).toFloat()
                } else 0f,
            )
        }

        val creditCard = stat(PaymentMode.CREDIT_CARD, creditTotal, creditCount)
        val bankAccount = stat(PaymentMode.BANK_ACCOUNT, bankTotal, bankCount)
        val cash = stat(PaymentMode.CASH, cashTotal, cashCount)

        val cardAndBank = if (creditCard != null || bankAccount != null) {
            val cTotal = creditCard?.total ?: BigDecimal.ZERO
            val bTotal = bankAccount?.total ?: BigDecimal.ZERO
            val combined = cTotal + bTotal
            if (combined <= BigDecimal.ZERO) null else {
                CardAndBankSpendSummary(
                    total = combined,
                    transactionCount = (creditCard?.transactionCount ?: 0) + (bankAccount?.transactionCount ?: 0),
                    creditTotal = cTotal,
                    creditCount = creditCard?.transactionCount ?: 0,
                    bankTotal = bTotal,
                    bankCount = bankAccount?.transactionCount ?: 0,
                    percentOfSpending = if (totalSpending > BigDecimal.ZERO) {
                        (combined.divide(totalSpending, 4, java.math.RoundingMode.HALF_UP) * BigDecimal(100)).toFloat()
                    } else 0f,
                )
            }
        } else null

        if (cardAndBank == null && cash == null) return null

        var prevSpending = BigDecimal.ZERO
        for (tx in previousPeriodTxs) {
            if (!tx.isExcludedFromTracking && tx.matchesAnalyticsSpendingFilter()) {
                prevSpending += convertAmount(tx.amount, tx.currency, displayCurrency, isUnified)
            }
        }
        val deltaPercent = if (prevSpending > BigDecimal.ZERO) {
            val delta = totalSpending.subtract(prevSpending)
            (delta.divide(prevSpending, 4, java.math.RoundingMode.HALF_UP) * BigDecimal(100)).toFloat()
        } else null

        return PaymentModeBreakdown(
            cardAndBank = cardAndBank,
            cash = cash,
            currency = displayCurrency,
            deltaPercent = deltaPercent,
            totalTransactionCount = spendingTxs.size,
        )
    }
}

/**
 * The period immediately before the current one, for period-over-period deltas.
 *
 * Month based selections (pay month, calendar month, a month picked in the scrubber) use the real
 * boundaries of the preceding month. Pay months are 30 or 31 days long, so deriving the previous
 * period by counting backwards from the current start drifts by a day and drops rows dated on the
 * first day of the previous period (a salary credited on the 25th, for instance). Rolling ranges
 * (last 3/6 months, year, all time) keep an equal length window right before the current one.
 */
internal fun previousPeriodRange(
    dateRange: Pair<LocalDate, LocalDate>,
    period: TimePeriod,
    isMonthNavigation: Boolean,
    monthStartDay: Int,
    useFinancialMonth: Boolean,
    monthStartOverrides: Map<String, Int>,
    useFixedBudgetPeriodEnd: Boolean,
    budgetPeriodEndDay: Int,
    salaryDayAdjustment: DateRangeUtils.SalaryDayAdjustment = DateRangeUtils.SalaryDayAdjustment.EXACT,
): Pair<LocalDate, LocalDate> {
    val isMonthBased = period == TimePeriod.THIS_MONTH ||
        period == TimePeriod.CALENDAR_MONTH ||
        period == TimePeriod.LAST_MONTH ||
        (period == TimePeriod.CUSTOM && isMonthNavigation)
    if (!isMonthBased) return equalLengthWindowBefore(dateRange)

    val previousAnchor = dateRange.first.minusDays(1)
    return if (useFinancialMonth) {
        DateRangeUtils.calculateBudgetPeriodRange(
            today = previousAnchor,
            startDay = monthStartDay,
            useFixedEndDay = useFixedBudgetPeriodEnd,
            fixedEndDayOfMonth = budgetPeriodEndDay,
            overrides = monthStartOverrides,
            adjustment = salaryDayAdjustment,
        )
    } else {
        val previousStart = previousAnchor.withDayOfMonth(
            minOf(dateRange.first.dayOfMonth, previousAnchor.lengthOfMonth())
        )
        previousStart to previousAnchor
    }
}

/**
 * Slice of [previousPeriod] covering the same number of days that have elapsed in the current
 * period, so a running period is never compared against a full one. Returns the whole previous
 * period when the current one has already ended.
 */
internal fun elapsedAlignedRange(
    previousPeriod: Pair<LocalDate, LocalDate>,
    currentRange: Pair<LocalDate, LocalDate>,
    today: LocalDate = LocalDate.now(),
): Pair<LocalDate, LocalDate> {
    val currentStart = currentRange.first
    val currentEnd = currentRange.second
    if (currentEnd <= today) return previousPeriod
    val fullDays = ChronoUnit.DAYS.between(currentStart, currentEnd) + 1
    val elapsedDays = (ChronoUnit.DAYS.between(currentStart, today) + 1).coerceIn(1, fullDays)
    val previousDays = ChronoUnit.DAYS.between(previousPeriod.first, previousPeriod.second) + 1
    val sliceDays = elapsedDays.coerceAtMost(previousDays)
    return previousPeriod.first to previousPeriod.first.plusDays(sliceDays - 1)
}

/** Window of the same length as [dateRange], ending the day before it starts. */
internal fun equalLengthWindowBefore(dateRange: Pair<LocalDate, LocalDate>): Pair<LocalDate, LocalDate> {
    val days = ChronoUnit.DAYS.between(dateRange.first, dateRange.second) + 1
    val previousEnd = dateRange.first.minusDays(1)
    return previousEnd.minusDays(days - 1) to previousEnd
}

/**
 * Internal state for combining all filter parameters.
 * Used in reactive Flow to trigger data reload when any filter changes.
 */
private data class AnalyticsPeriodSelection(
    val period: TimePeriod,
    val customRange: Pair<LocalDate, LocalDate>?,
    val endsNow: Boolean,
    val anchorMonth: YearMonth?,
)

private data class FilterState(
    val period: TimePeriod,
    val customRange: Pair<LocalDate, LocalDate>?,
    val anchorMonth: YearMonth?,
    val typeFilter: TransactionTypeFilter,
    val currency: String,
    val isUnifiedMode: Boolean = false,
    val categoryFilter: String? = null,
    val monthStartDay: Int = 1,
    val useFinancialMonth: Boolean = true,
    val monthStartOverrides: Map<String, Int> = emptyMap(),
    val useFixedBudgetPeriodEnd: Boolean = false,
    val budgetPeriodEndDay: Int = 31,
    val salaryDayAdjustment: DateRangeUtils.SalaryDayAdjustment =
        DateRangeUtils.SalaryDayAdjustment.EXACT
)

data class AnalyticsUiState(
    val transactions: List<TransactionEntity> = emptyList(),
    /** Every transaction in the active period, before the type filter is applied. */
    val periodTransactions: List<TransactionEntity> = emptyList(),
    val totalExpense: BigDecimal = BigDecimal.ZERO,
    val totalIncome: BigDecimal = BigDecimal.ZERO,
    val netSavings: BigDecimal = BigDecimal.ZERO,
    val categoryBreakdown: List<CategoryData> = emptyList(),
    val topMerchants: List<MerchantData> = emptyList(),
    val amountBuckets: List<AmountBucketData> = emptyList(),
    val spendingTrend: List<BalancePoint> = emptyList(),
    /** Income per trend bucket — same rules as [PeriodIncomeSummary]. */
    val incomeTrend: List<BalancePoint> = emptyList(),
    /** Spending + investments + card bill payments per trend bucket. */
    val outflowTrend: List<BalancePoint> = emptyList(),
    val isLoading: Boolean = false,
    val error: String? = null,
    val dateRange: Pair<LocalDate, LocalDate>? = null,
    val period: TimePeriod = TimePeriod.THIS_MONTH,
    val periodAnchorMonth: YearMonth? = null,
    val periodStart: LocalDate? = null,
    val periodEnd: LocalDate? = null,
    val periodOutflow: PeriodOutflowSummary? = null,
    val incomeSummary: PeriodIncomeSummary? = null,
    val investmentInsights: InvestmentInsights? = null,
    val paymentModeBreakdown: PaymentModeBreakdown? = null,
    val accountBreakdowns: Map<String, List<AccountSpendData>> = emptyMap(),
    val currency: String = "INR",
    val insights: List<SmartInsight> = emptyList(),
    /** Income grouped by payer, converted to the display currency and filtered like [incomeSummary]. */
    val incomeSources: List<IncomeSourceData> = emptyList(),
    val categorizationCoverage: Float = 1f,
    val categorySpending: Map<String, List<CategorySpend>> = emptyMap(),
)

data class CategorySpend(val transaction: TransactionEntity, val amount: BigDecimal)

internal data class CategoryAnalyticsUiState(
    val isLoading: Boolean = true,
    val summary: CategoryData? = null,
    val range: Pair<LocalDate, LocalDate>? = null,
    val currency: String = "INR",
    val trend: List<BalancePoint> = emptyList(),
    val merchants: List<MerchantData> = emptyList(),
)

/** One payer's contribution to the active period income. */
data class IncomeSourceData(
    val name: String,
    val total: BigDecimal,
    val count: Int,
)

/** Spending plus investments for the active period (independent of type filter). */
data class PeriodOutflowSummary(
    val total: BigDecimal,
    val spending: BigDecimal,
    val invested: BigDecimal,
    val ccBillPayment: BigDecimal = BigDecimal.ZERO,
    val transactionCount: Int,
    val spendingTransactionCount: Int,
    val investmentTransactionCount: Int,
    val ccBillPaymentTransactionCount: Int = 0,
    val currency: String,
    val deltaPercent: Float? = null,
    val spendingDeltaPercent: Float? = null,
)

/** Income received in the active period (loan-linked rows and excluded rows are ignored). */
data class PeriodIncomeSummary(
    val total: BigDecimal,
    val transactionCount: Int,
    val largest: BigDecimal,
    /** Income minus period outflow; negative when outflow exceeded income. */
    val net: BigDecimal,
    val currency: String,
    val deltaPercent: Float? = null,
)

data class InvestmentInsights(
    val totalInvested: BigDecimal,
    val transactionCount: Int,
    val recurringCount: Int,
    val largestInvestment: BigDecimal,
    val topCategory: String?,
    val topCategoryPercentage: Float,
    val previousPeriodTotal: BigDecimal,
    val deltaPercent: Float?,
    val topMerchants: List<MerchantData>,
    val currency: String,
)

data class PaymentModeStat(
    val mode: PaymentMode,
    val total: BigDecimal,
    val transactionCount: Int,
    val percentOfTotal: Float,
)

data class CardAndBankSpendSummary(
    val total: BigDecimal,
    val transactionCount: Int,
    val creditTotal: BigDecimal,
    val creditCount: Int,
    val bankTotal: BigDecimal,
    val bankCount: Int,
    val percentOfSpending: Float,
)

data class PaymentModeBreakdown(
    val cardAndBank: CardAndBankSpendSummary?,
    val cash: PaymentModeStat?,
    val currency: String,
    val deltaPercent: Float? = null,
    val totalTransactionCount: Int = 0,
)

/** Spend grouped by single-transaction size (e.g. small purchases vs large ones). */
data class AmountBucketData(
    val label: String,
    val rangeLabel: String,
    val amount: BigDecimal,
    val transactionCount: Int,
    val percentage: Float,
    /** Inclusive lower bound of the bucket, whole currency units. */
    val minAmount: Long,
    /** Exclusive upper bound, or null for the open-ended top bucket. */
    val maxAmount: Long?,
)

data class CategoryData(
    val name: String,
    val amount: BigDecimal,
    val percentage: Float,
    val transactionCount: Int
)

data class MerchantData(
    val name: String,
    val amount: BigDecimal,
    val transactionCount: Int,
    val isSubscription: Boolean
)

data class AccountSpendData(
    val bankName: String,
    val accountLast4: String,
    val isCreditCard: Boolean,
    val total: BigDecimal,
    val transactionCount: Int,
    val percentOfTotal: Float,
    val currency: String,
)

private suspend fun computeAccountBreakdownForList(
    transactions: List<com.spendly.tracker.data.database.entity.TransactionEntity>,
    totalAmount: BigDecimal,
    isUnified: Boolean,
    displayCurrency: String,
    currencyConversionService: com.spendly.tracker.data.currency.CurrencyConversionService,
): List<AccountSpendData> {
    if (totalAmount <= BigDecimal.ZERO) return emptyList()

    val amountMap = mutableMapOf<String, BigDecimal>()
    val countMap = mutableMapOf<String, Int>()
    val metaMap = mutableMapOf<String, Triple<String, String, Boolean>>()

    for (tx in transactions) {
        val bankName = tx.bankName
        val accountLast4 = tx.accountNumber
        if (bankName.isNullOrBlank() || accountLast4.isNullOrBlank()) continue

        val key = "$bankName-$accountLast4"
        val converted = if (isUnified) {
            currencyConversionService.convertAmount(tx.amount, tx.currency, displayCurrency)
        } else {
            tx.amount
        }

        amountMap[key] = (amountMap[key] ?: BigDecimal.ZERO) + converted
        countMap[key] = (countMap[key] ?: 0) + 1
        if (!metaMap.containsKey(key)) {
            val isCreditCard = tx.transactionType == com.spendly.tracker.data.database.entity.TransactionType.CREDIT
            metaMap[key] = Triple(bankName, accountLast4, isCreditCard)
        }
    }

    return amountMap.map { (key, total) ->
        val (bankName, accountLast4, isCreditCard) = metaMap[key]!!
        val percent = (total.divide(totalAmount, 4, java.math.RoundingMode.HALF_UP) * BigDecimal(100)).toFloat()
        AccountSpendData(
            bankName = bankName,
            accountLast4 = accountLast4,
            isCreditCard = isCreditCard,
            total = total,
            transactionCount = countMap[key]!!,
            percentOfTotal = percent,
            currency = displayCurrency,
        )
    }.sortedByDescending { it.total }
}

