package com.spendly.tracker.ui.screens.analytics

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.spendly.tracker.R
import com.spendly.tracker.data.database.entity.TransactionEntity
import com.spendly.tracker.data.database.entity.TransactionType
import com.spendly.tracker.presentation.common.TimePeriod
import com.spendly.tracker.presentation.common.TransactionTypeFilter
import com.spendly.tracker.ui.components.CustomDateRangePickerDialog
import com.spendly.tracker.ui.components.CustomTitleTopAppBar
import com.spendly.tracker.ui.effects.overScrollVertical
import com.spendly.tracker.ui.effects.rememberOverscrollFlingBehavior
import com.spendly.tracker.ui.screens.savings.SavingsViewModel
import com.spendly.tracker.ui.theme.Dimensions
import com.spendly.tracker.ui.theme.Spacing
import com.spendly.tracker.ui.utils.LocalWindowSizeInfo
import com.spendly.tracker.utils.CurrencyFormatter
import com.spendly.tracker.utils.DateRangeUtils
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeSource
import kotlinx.coroutines.launch
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Analytics, laid out as a native mobile analytics screen: one dominant figure per view,
 * supporting numbers that stay quiet, compact breakdowns instead of KPI grid walls.
 *
 * The tab switch swaps the whole view — each view has its own hero, its own supporting pair
 * and its own drill-downs, so the screen never becomes a scrolling dashboard.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AnalyticsScreen(
    viewModel: AnalyticsViewModel = hiltViewModel(),
    onNavigateToChat: () -> Unit = {},
    onNavigateToTransactions: (
        category: String?,
        merchant: String?,
        period: String?,
        currency: String?,
        transactionType: String?,
        startDateEpochDay: Long?,
        endDateEpochDay: Long?,
        paymentMode: String?,
        bankName: String?,
        accountLast4: String?,
    ) -> Unit = { _, _, _, _, _, _, _, _, _, _ -> },
    onNavigateToTransactionsByAmount: (
        minAmount: Long?,
        maxAmount: Long?,
        currency: String?,
        transactionType: String?,
        startDateEpochDay: Long?,
        endDateEpochDay: Long?,
    ) -> Unit = { _, _, _, _, _, _ -> },
    onNavigateToTransactionsMultiCategory: (categories: String, period: String?, currency: String?, startDateEpochDay: Long?, endDateEpochDay: Long?) -> Unit = { _, _, _, _, _ -> },
    onNavigateToTransaction: (Long) -> Unit = {},
    onNavigateToHome: () -> Unit = {},
    onNavigateToBehavioralStats: () -> Unit = {},
    onNavigateToBreakdown: (tileKey: String) -> Unit = {},
    onNavigateToInsights: () -> Unit = {},
    onNavigateToCreditCardAnalytics: (startEpoch: Long, endEpoch: Long, currency: String) -> Unit = { _, _, _ -> },
    onNavigateToSavings: () -> Unit = {},
    onNavigateToCategoryAnalytics: (String) -> Unit = {},
) {
    AnalyticsConceptTheme {
        val palette = LocalAnalyticsPalette.current

        val uiState by viewModel.uiState.collectAsStateWithLifecycle()
        val selectedPeriod = uiState.period
        val periodAnchorMonth = uiState.periodAnchorMonth
        val selectedCurrency = uiState.currency
        val customDateRange = uiState.dateRange.takeIf { selectedPeriod == TimePeriod.CUSTOM }

        // The full savings experience lives on its own page; the overview only links to it.
        val savingsViewModel: SavingsViewModel = hiltViewModel()
        val savingsRate by savingsViewModel.savingsRate.collectAsStateWithLifecycle()
        val savingsProjection by savingsViewModel.savingsProjection.collectAsStateWithLifecycle()

        var showDateRangePicker by rememberSaveable { mutableStateOf(false) }
        var showPeriodOptions by rememberSaveable { mutableStateOf(false) }
        var selectedTab by rememberSaveable { mutableStateOf(AnalyticsOverviewTab.OUTFLOW) }

        val listState = rememberSaveable(saver = LazyListState.Saver) { LazyListState() }
        val scrollScope = rememberCoroutineScope()

        fun selectTab(tab: AnalyticsOverviewTab) {
            if (selectedTab == tab) return
            selectedTab = tab
            scrollScope.launch { listState.animateScrollToItem(0) }
        }

        val periodRangeLabel = uiState.dateRange?.let(DateRangeUtils::formatDateRange) ?: selectedPeriod.label

        val drillDownPeriodEpochs: Pair<Long?, Long?> = remember(uiState.periodStart, uiState.periodEnd) {
            val start = uiState.periodStart
            val end = uiState.periodEnd
            if (start == null || end == null) null to null else start.toEpochDay() to end.toEpochDay()
        }

        fun drillDownToTransactions(
            category: String? = null,
            merchant: String? = null,
            transactionType: String? = null,
            paymentMode: String? = null,
        ) {
            onNavigateToTransactions(
                category,
                merchant,
                TimePeriod.CUSTOM.name,
                selectedCurrency,
                transactionType,
                drillDownPeriodEpochs.first,
                drillDownPeriodEpochs.second,
                paymentMode,
                null,
                null,
            )
        }

        val scrollBehaviorSmall = TopAppBarDefaults.pinnedScrollBehavior()
        val hazeState = remember { HazeState() }

        Scaffold(
            containerColor = palette.canvas,
            topBar = {
                CustomTitleTopAppBar(
                    scrollBehaviorSmall = scrollBehaviorSmall,
                    scrollBehaviorLarge = scrollBehaviorSmall,
                    title = "Analytics",
                    hazeState = hazeState,
                    hasActionButton = true,
                    actionContent = {
                        IconButton(onClick = onNavigateToInsights) {
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(CircleShape)
                                    .background(palette.surfaceRaised),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = Icons.Default.AutoAwesome,
                                    contentDescription = "Smart Insights",
                                    modifier = Modifier.size(20.dp),
                                    tint = palette.textPrimary,
                                )
                            }
                        }
                    },
                )
            },
        ) { paddingValues ->
            if (uiState.isLoading) {
                Box(Modifier.fillMaxSize().padding(paddingValues), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
                return@Scaffold
            }
            val windowSizeInfo = LocalWindowSizeInfo.current
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .background(palette.canvas)
                    .padding(top = paddingValues.calculateTopPadding()),
            ) {
                // The active window and view switch stay pinned; only the active view scrolls.
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = Dimensions.Padding.content),
                ) {
                    AnalyticsPeriodControlRow(
                        rangeLabel = periodRangeLabel,
                        periodLabel = periodControlLabel(selectedPeriod, periodAnchorMonth),
                        onOpenPeriodPicker = { showPeriodOptions = true },
                        // Month presets and steered months can be browsed; fixed windows cannot.
                        onPrevious = periodAnchorMonth?.let {
                            { viewModel.stepMonth(-1) }
                        },
                        onNext = periodAnchorMonth
                            ?.takeIf { it < YearMonth.now() }
                            ?.let { { viewModel.stepMonth(1) } },
                    )
                    AnalyticsTabs(
                        selectedTab = selectedTab,
                        onTabSelected = ::selectTab,
                    )
                    Spacer(Modifier.height(Spacing.md))
                }

                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .overScrollVertical()
                        .hazeSource(hazeState),
                    contentPadding = PaddingValues(
                        start = Dimensions.Padding.content,
                        end = Dimensions.Padding.content,
                        bottom = windowSizeInfo.bottomNavBarPadding + Spacing.lg,
                    ),
                    verticalArrangement = Arrangement.spacedBy(0.dp),
                    flingBehavior = rememberOverscrollFlingBehavior { listState },
                ) {
                    item {
                        Crossfade(
                            targetState = selectedTab,
                            animationSpec = tween(Dimensions.Animation.quick),
                            label = "analytics_view",
                        ) { tab ->
                            when (tab) {
                                AnalyticsOverviewTab.OUTFLOW -> OverviewView(
                                    uiState = uiState,
                                    currency = selectedCurrency,
                                    savingsRate = savingsRate,
                                    savingsProjection = savingsProjection,
                                    onNavigateToInsights = onNavigateToInsights,
                                    onNavigateToSavings = onNavigateToSavings,
                                    onSeeAllCategories = { selectTab(AnalyticsOverviewTab.SPENDING) },
                                    onCategoryClick = onNavigateToCategoryAnalytics,
                                    onDrillDown = ::drillDownToTransactions,
                                )
                                AnalyticsOverviewTab.SPENDING -> SpendingView(
                                    uiState = uiState,
                                    currency = selectedCurrency,
                                    onCategoryClick = onNavigateToCategoryAnalytics,
                                    onDrillDown = ::drillDownToTransactions,
                                )
                                AnalyticsOverviewTab.INVESTED -> InvestmentsView(
                                    uiState = uiState,
                                    currency = selectedCurrency,
                                    onDrillDown = ::drillDownToTransactions,
                                )
                                AnalyticsOverviewTab.INCOME -> IncomeView(
                                    uiState = uiState,
                                    currency = selectedCurrency,
                                    onDrillDown = ::drillDownToTransactions,
                                )
                            }
                        }
                    }
                }
            }
        }

        if (showPeriodOptions) {
            AnalyticsPeriodPickerSheet(
                options = analyticsPeriods,
                selectedPeriod = selectedPeriod,
                onDismiss = { showPeriodOptions = false },
                onSelect = { period ->
                    showPeriodOptions = false
                    if (period == TimePeriod.CUSTOM) {
                        showDateRangePicker = true
                    } else {
                        viewModel.selectPeriod(period)
                    }
                },
            )
        }

        if (showDateRangePicker) {
            CustomDateRangePickerDialog(
                onDismiss = { showDateRangePicker = false },
                onConfirm = { startDate, endDate ->
                    viewModel.setCustomDateRange(startDate, endDate)
                    showDateRangePicker = false
                },
                onConfirmNow = { startDate ->
                    viewModel.setCustomDateRangeUntilNow(startDate)
                    showDateRangePicker = false
                },
                initialStartDate = customDateRange?.first,
                initialEndDate = customDateRange?.second,
            )
        }
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// Overview
// ─────────────────────────────────────────────────────────────────────────────

@Composable
private fun OverviewView(
    uiState: AnalyticsUiState,
    currency: String,
    savingsRate: SavingsRateSummary,
    savingsProjection: SavingsProjection?,
    onNavigateToInsights: () -> Unit,
    onNavigateToSavings: () -> Unit,
    onSeeAllCategories: () -> Unit,
    onCategoryClick: (String) -> Unit,
    onDrillDown: (String?, String?, String?, String?) -> Unit,
) {
    val palette = LocalAnalyticsPalette.current
    val outflow = uiState.periodOutflow
    val spending = outflow?.spending ?: uiState.totalExpense
    val invested = uiState.investmentInsights?.totalInvested ?: outflow?.invested ?: BigDecimal.ZERO
    val income = uiState.incomeSummary?.total ?: uiState.totalIncome
    val totalOutflow = outflow?.total ?: spending

    Column {
        AnalyticsHero(
            eyebrow = "NET SPENDING",
            amount = CurrencyFormatter.formatCurrency(spending, currency),
            caption = "Your actual expenses after matched refunds",
            delta = outflow?.spendingDeltaPercent?.let { formatDelta(it) },
            deltaIncreasing = (outflow?.spendingDeltaPercent ?: 0f) >= 0f,
            deltaTone = deltaToneFor(outflow?.spendingDeltaPercent, invert = false),
            onAmountClick = { onDrillDown(null, null, TransactionTypeFilter.EXPENSE.name, null) },
        )

        AnalyticsSupportingStats(
            start = AnalyticsStat(
                label = "Investments",
                value = CurrencyFormatter.formatAbbreviated(invested.toDouble(), currency),
                foot = "Recorded this period",
                dotColor = palette.primary,
            ),
            end = AnalyticsStat(
                label = "Income",
                value = CurrencyFormatter.formatAbbreviated(income.toDouble(), currency),
                foot = "All recorded receipts",
                dotColor = palette.income,
            ),
            onStartClick = { onDrillDown(null, null, TransactionTypeFilter.INVESTMENT.name, null) },
            onEndClick = { onDrillDown(null, null, TransactionTypeFilter.INCOME.name, null) },
        )

        Spacer(Modifier.height(Spacing.md))

        AnalyticsSectionHeader(
            title = "Where your money went",
            action = "Details",
            onAction = { onDrillDown(null, null, null, null) },
        )
        AnalyticsFlowCard(
            total = CurrencyFormatter.formatAbbreviated(totalOutflow.toDouble(), currency),
            totalLabel = "Total cash outflow",
            segments = listOf(
                AnalyticsFlowSegment(
                    label = "Investments",
                    amount = CurrencyFormatter.formatCurrencyWhole(invested, currency),
                    share = shareOf(invested, totalOutflow),
                    color = palette.primary,
                    onClick = { onDrillDown(null, null, TransactionTypeFilter.INVESTMENT.name, null) },
                ),
                AnalyticsFlowSegment(
                    label = "Credit-card payments",
                    amount = CurrencyFormatter.formatCurrencyWhole(outflow?.ccBillPayment ?: BigDecimal.ZERO, currency),
                    share = shareOf(outflow?.ccBillPayment ?: BigDecimal.ZERO, totalOutflow),
                    color = palette.settlement,
                    onClick = { onDrillDown(null, null, TransactionTypeFilter.CC_BILL_PAYMENT.name, null) },
                ),
                AnalyticsFlowSegment(
                    label = "Actual expenses",
                    amount = CurrencyFormatter.formatCurrencyWhole(spending, currency),
                    share = shareOf(spending, totalOutflow),
                    color = palette.outflow,
                    onClick = { onDrillDown(null, null, TransactionTypeFilter.EXPENSE.name, null) },
                ),
            ),
            note = "Card bill payments settle purchases already included in expenses. " +
                "They are shown here as cash outflow, not additional spending.",
        )

        AnalyticsSpendTrendSection(
            trend = uiState.spendingTrend,
            currency = currency,
            modifier = Modifier.padding(top = Spacing.md),
        )

        val topCategories = uiState.categoryBreakdown.sortedByDescending { it.amount }.take(4)
        if (topCategories.isNotEmpty()) {
            Spacer(Modifier.height(Spacing.md))
            AnalyticsSectionHeader(
                title = "Top spending categories",
                action = "See all",
                onAction = onSeeAllCategories,
            )
            AnalyticsCategoryRows(
                rows = topCategories.toCategoryRows(currency, palette) { category ->
                    onCategoryClick(category.name)
                },
            )
        }

        val insight = uiState.insights.firstOrNull()
        if (insight != null) {
            Spacer(Modifier.height(Spacing.md))
            AnalyticsInsightCallout(
                title = insight.title,
                copy = insight.secondaryText.ifBlank { insight.primaryValue },
                onClick = onNavigateToInsights,
            )
        } else if (uiState.categorizationCoverage < 1f) {
            Spacer(Modifier.height(Spacing.md))
            AnalyticsInsightCallout(
                title = "Some spending is still uncategorised",
                copy = "Tap to review the transactions that need a category before the breakdown is final.",
                onClick = onNavigateToInsights,
            )
        }

        // Savings rate + projection live on their own page; this is the teaser into it.
        Spacer(Modifier.height(Spacing.md))
        AnalyticsSectionHeader(
            title = "Savings",
            action = "Open",
            onAction = onNavigateToSavings,
        )
        val savedRate = savingsRate.averagePercent
        val projectedRate = savingsProjection?.projectedPercent
        AnalyticsSupportingStats(
            start = AnalyticsStat(
                label = "Overall saved",
                value = savingsRateLabel(savedRate),
                foot = if (savingsRate.hasData) {
                    stringResource(R.string.savings_preview_last_months, savingsRate.windowMonths)
                } else {
                    stringResource(R.string.savings_preview_no_income)
                },
                dotColor = if ((savedRate ?: 0f) < 0f) palette.alert else palette.income,
            ),
            end = AnalyticsStat(
                label = "Projected",
                value = savingsRateLabel(projectedRate),
                foot = stringResource(
                    R.string.savings_preview_next_months,
                    savingsProjection?.horizonMonths ?: SAVINGS_PROJECTION_DEFAULT_HORIZON,
                ),
                dotColor = if ((projectedRate ?: 0f) < 0f) palette.alert else palette.income,
            ),
            onStartClick = onNavigateToSavings,
            onEndClick = onNavigateToSavings,
        )
    }
}

/** "23%", "-12%" or an em dash when the window has no income to rate against. */
private fun savingsRateLabel(percent: Float?): String =
    percent?.let { "${it.roundToInt()}%" } ?: "—"

// ─────────────────────────────────────────────────────────────────────────────
// Spending
// ─────────────────────────────────────────────────────────────────────────────

@Composable
private fun SpendingView(
    uiState: AnalyticsUiState,
    currency: String,
    onCategoryClick: (String) -> Unit,
    onDrillDown: (String?, String?, String?, String?) -> Unit,
) {
    val palette = LocalAnalyticsPalette.current
    val outflow = uiState.periodOutflow
    val spending = outflow?.spending ?: uiState.totalExpense
    val count = outflow?.spendingTransactionCount ?: 0
    val average = if (count > 0) spending.divide(BigDecimal(count), 2, RoundingMode.HALF_UP) else BigDecimal.ZERO
    val sorted = uiState.categoryBreakdown.sortedByDescending { it.amount }
    var categoryView by rememberSaveable { mutableStateOf(CategoryBreakdownView.LIST) }
    var categoriesExpanded by rememberSaveable { mutableStateOf(false) }
    val visibleCategories = if (categoriesExpanded) sorted else sorted.take(CATEGORY_PREVIEW_COUNT)
    val hiddenCategoryCount = (sorted.size - visibleCategories.size).coerceAtLeast(0)

    Column {
        AnalyticsHero(
            eyebrow = "SPENDING",
            amount = CurrencyFormatter.formatCurrency(spending, currency),
            caption = "Net expenses · $count expense transaction${if (count == 1) "" else "s"}",
            delta = outflow?.spendingDeltaPercent?.let { formatDelta(it) },
            deltaIncreasing = (outflow?.spendingDeltaPercent ?: 0f) >= 0f,
            deltaTone = deltaToneFor(outflow?.spendingDeltaPercent, invert = false),
            onAmountClick = { onDrillDown(null, null, TransactionTypeFilter.EXPENSE.name, null) },
        )

        AnalyticsSupportingStats(
            start = AnalyticsStat(
                label = "Gross expenses",
                value = CurrencyFormatter.formatCurrencyWhole(spending, currency),
                foot = "Before adjustments",
                dotColor = palette.outflow,
            ),
            end = AnalyticsStat(
                label = "Per transaction",
                value = CurrencyFormatter.formatCurrencyWhole(average, currency),
                foot = "$count transactions",
                dotColor = palette.outflow.copy(alpha = 0.55f),
            ),
        )

        if (sorted.isNotEmpty()) {
            Spacer(Modifier.height(Spacing.md))
            AnalyticsSectionHeader(
                title = "Category breakdown",
                trailing = {
                    AnalyticsBreakdownViewToggle(
                        view = categoryView,
                        onToggle = {
                            categoryView = if (categoryView == CategoryBreakdownView.LIST) {
                                CategoryBreakdownView.CHART
                            } else {
                                CategoryBreakdownView.LIST
                            }
                        },
                    )
                },
            )
            Crossfade(
                targetState = categoryView,
                animationSpec = tween(Dimensions.Animation.quick),
                label = "categoryChartType",
            ) { view ->
                Column {
                    when (view) {
                        CategoryBreakdownView.LIST -> {
                            AnalyticsCategoryRows(
                                rows = visibleCategories.toCategoryRows(currency, palette) { category ->
                                    onCategoryClick(category.name)
                                },
                            )
                            if (hiddenCategoryCount > 0 || categoriesExpanded) {
                                AnalyticsExpandCategoriesButton(
                                    hiddenCount = hiddenCategoryCount,
                                    expanded = categoriesExpanded,
                                    onClick = { categoriesExpanded = !categoriesExpanded },
                                )
                            }
                        }
                        CategoryBreakdownView.CHART -> AnalyticsCategoryPieChart(
                            categories = sorted,
                            currency = currency,
                            onCategoryClick = { onCategoryClick(it.name) },
                            onOtherCategoriesClick = {
                                categoriesExpanded = true
                                categoryView = CategoryBreakdownView.LIST
                            },
                        )
                    }
                }
            }

            val topMerchants = uiState.topMerchants.take(TOP_MERCHANT_COUNT)
            if (topMerchants.isNotEmpty()) {
                Spacer(Modifier.height(Spacing.md))
                AnalyticsSectionHeader(
                    title = "Top merchants",
                    trailing = { AnalyticsEyebrow("HIGH TO LOW") },
                )
                AnalyticsMerchantRows(
                    merchants = topMerchants,
                    currency = currency,
                    onClick = { merchant ->
                        onDrillDown(null, merchant.name, TransactionTypeFilter.EXPENSE.name, null)
                    },
                )
            }
        }

        anomalyNotice(uiState)?.let { (title, copy) ->
            Spacer(Modifier.height(Spacing.md))
            AnalyticsNoticeCallout(mark = "!", title = title, copy = copy)
        }

        val payments = uiState.paymentModeBreakdown
        if (payments != null) {
            Spacer(Modifier.height(Spacing.md))
            val cardAndBank = payments.cardAndBank
            val cash = payments.cash
            AnalyticsSummaryPanel(
                eyebrow = "PAYMENT METHODS",
                rows = listOf(
                    AnalyticsSummaryRow(
                        label = "UPI / bank",
                        value = cardAndBank?.bankTotal
                            ?.takeIf { it > BigDecimal.ZERO }
                            ?.let { "${CurrencyFormatter.formatCurrencyWhole(it, currency)} · ${sharePercent(it, spending)}" }
                            ?: "Not recorded",
                        onClick = { onDrillDown(null, null, TransactionTypeFilter.EXPENSE.name, "BANK_ACCOUNT") },
                    ),
                    AnalyticsSummaryRow(
                        label = "Credit card",
                        value = cardAndBank?.creditTotal
                            ?.takeIf { it > BigDecimal.ZERO }
                            ?.let { "${CurrencyFormatter.formatCurrencyWhole(it, currency)} · ${sharePercent(it, spending)}" }
                            ?: "Not recorded",
                        onClick = { onDrillDown(null, null, TransactionTypeFilter.EXPENSE.name, "CREDIT_CARD") },
                    ),
                    AnalyticsSummaryRow(
                        label = "Cash",
                        value = cash?.total
                            ?.takeIf { it > BigDecimal.ZERO }
                            ?.let { CurrencyFormatter.formatCurrencyWhole(it, currency) }
                            ?: "Not recorded",
                        onClick = { onDrillDown(null, null, TransactionTypeFilter.EXPENSE.name, "CASH") },
                    ),
                ),
            )
        }
    }
}

internal const val CATEGORY_PREVIEW_COUNT = 5
private const val TOP_MERCHANT_COUNT = 5

internal enum class CategoryBreakdownView { LIST, CHART }

// ─────────────────────────────────────────────────────────────────────────────
// Investments
// ─────────────────────────────────────────────────────────────────────────────

@Composable
private fun InvestmentsView(
    uiState: AnalyticsUiState,
    currency: String,
    onDrillDown: (String?, String?, String?, String?) -> Unit,
) {
    val palette = LocalAnalyticsPalette.current
    val investment = uiState.investmentInsights
    val total = investment?.totalInvested ?: BigDecimal.ZERO
    val count = investment?.transactionCount ?: 0
    val recurring = investment?.recurringCount ?: 0
    val investments = uiState.periodTransactions
        .filter { it.transactionType == TransactionType.INVESTMENT && !it.isExcludedFromTracking }
        .sortedByDescending { it.dateTime }
    val duplicates = remember(investments) { findDuplicateInvestments(investments) }

    Column {
        AnalyticsHero(
            eyebrow = "RECORDED INVESTMENTS",
            amount = CurrencyFormatter.formatCurrency(total, currency),
            caption = buildString {
                append("$count investment record${if (count == 1) "" else "s"}")
                if (recurring > 0) append(" · $recurring recurring")
                if (duplicates.isNotEmpty()) append(" · ${duplicates.size} to verify")
            },
            delta = investment?.deltaPercent?.let { formatDelta(it) },
            deltaIncreasing = (investment?.deltaPercent ?: 0f) >= 0f,
            deltaTone = deltaToneFor(investment?.deltaPercent, invert = true),
            onAmountClick = { onDrillDown(null, null, TransactionTypeFilter.INVESTMENT.name, null) },
        )

        if (duplicates.isNotEmpty()) {
            AnalyticsNoticeCallout(
                mark = "!",
                title = "Possible duplicate · ${CurrencyFormatter.formatCurrencyWhole(duplicates.sumOf { it.amount }, currency)}",
                copy = duplicates.joinToString(", ") { "${it.merchantName} on ${it.dateLabel}" } +
                    (if (duplicates.size == 1) " appears" else " appear") +
                    " more than once. Review the source transactions before changing either record.",
            )
        }

        Spacer(Modifier.height(Spacing.md))
        AnalyticsSectionHeader(
            title = "Investment activity",
            trailing = { AnalyticsEyebrow("RECORDED") },
        )
        AnalyticsSummaryPanel(
            rows = buildList {
                add(AnalyticsSummaryRow("Recorded total", CurrencyFormatter.formatCurrencyWhole(total, currency)))
                add(AnalyticsSummaryRow("Recurring plans", "$recurring"))
                add(
                    AnalyticsSummaryRow(
                        label = "Largest",
                        value = CurrencyFormatter.formatCurrencyWhole(investment?.largestInvestment ?: BigDecimal.ZERO, currency),
                    )
                )
                val average = if (count > 0) total.divide(BigDecimal(count), 2, RoundingMode.HALF_UP) else BigDecimal.ZERO
                add(AnalyticsSummaryRow("Average", CurrencyFormatter.formatCurrencyWhole(average, currency)))
                if (duplicates.isNotEmpty()) {
                    add(
                        AnalyticsSummaryRow(
                            label = "Possible duplicate",
                            value = CurrencyFormatter.formatCurrencyWhole(duplicates.sumOf { it.amount }, currency),
                            valueColor = palette.alert,
                        )
                    )
                }
            },
        )

        val verify = duplicates.take(3).map { duplicate ->
            AnalyticsTxRow(
                name = "${duplicate.merchantName} · ${duplicate.dateLabel}",
                subtitle = "Recorded ${duplicate.count} times",
                amount = CurrencyFormatter.formatCurrency(duplicate.amount, currency),
                badge = "Possible duplicate",
                badgeColor = palette.outflow,
                iconText = duplicate.initial,
            )
        }
        val recent = investments
            .filterNot { tx -> duplicates.any { it.matches(tx) } }
            .take(4)
            .map { tx ->
                AnalyticsTxRow(
                    name = "${tx.merchantName} · ${tx.dateTime.format(DATE_LABEL)}",
                    subtitle = if (tx.isRecurring) "Recurring investment" else "Recorded investment",
                    amount = CurrencyFormatter.formatCurrency(tx.amount, currency),
                    iconText = tx.merchantName.take(1).uppercase(),
                    badge = if (tx.isRecurring) "Recurring" else null,
                    badgeColor = palette.primary,
                    onClick = { onDrillDown(null, tx.merchantName, TransactionTypeFilter.INVESTMENT.name, null) },
                )
            }

        if (verify.isNotEmpty()) {
            Spacer(Modifier.height(Spacing.md))
            AnalyticsSectionHeader(title = "Items to verify")
            AnalyticsTransactionRows(rows = verify)
        }
        if (recent.isNotEmpty()) {
            Spacer(Modifier.height(Spacing.md))
            AnalyticsSectionHeader(
                title = "Recent investments",
                action = "See all",
                onAction = { onDrillDown(null, null, TransactionTypeFilter.INVESTMENT.name, null) },
            )
            AnalyticsTransactionRows(rows = recent)
        }
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// Income
// ─────────────────────────────────────────────────────────────────────────────

@Composable
private fun IncomeView(
    uiState: AnalyticsUiState,
    currency: String,
    onDrillDown: (String?, String?, String?, String?) -> Unit,
) {
    val palette = LocalAnalyticsPalette.current
    val summary = uiState.incomeSummary
    val total = summary?.total ?: uiState.totalIncome
    val count = summary?.transactionCount ?: 0
    val sources = uiState.incomeSources

    Column {
        AnalyticsHero(
            eyebrow = "TOTAL RECORDED INCOME",
            amount = CurrencyFormatter.formatCurrency(total, currency),
            caption = "$count income transaction${if (count == 1) "" else "s"} · includes non-salary receipts",
            delta = summary?.deltaPercent?.let { formatDelta(it) },
            deltaIncreasing = (summary?.deltaPercent ?: 0f) >= 0f,
            deltaTone = deltaToneFor(summary?.deltaPercent, invert = true),
            onAmountClick = { onDrillDown(null, null, TransactionTypeFilter.INCOME.name, null) },
        )

        if (sources.isNotEmpty()) {
            AnalyticsSectionHeader(title = "Income sources")
            AnalyticsTransactionRows(
                rows = sources.take(6).mapIndexed { index, source ->
                    AnalyticsTxRow(
                        name = source.name,
                        subtitle = if (source.count == 1) "Recorded income" else "${source.count} credits",
                        amount = CurrencyFormatter.formatCurrency(source.total, currency),
                        iconText = source.name.take(1).uppercase(),
                        iconTint = if (index == 0) palette.income else palette.primary,
                        onClick = { onDrillDown(null, source.name, TransactionTypeFilter.INCOME.name, null) },
                    )
                },
            )
        } else {
            AnalyticsSummaryPanel(
                eyebrow = "INCOME SOURCES",
                rows = listOf(
                    AnalyticsSummaryRow("Largest receipt", CurrencyFormatter.formatCurrencyWhole(summary?.largest ?: BigDecimal.ZERO, currency)),
                    AnalyticsSummaryRow("Transactions", "$count"),
                ),
            )
        }

        val largestShare = summary?.largest?.let { shareOf(it, total) } ?: 0f
        if (count > 0 && largestShare < 0.8f) {
            Spacer(Modifier.height(Spacing.md))
            AnalyticsNoticeCallout(
                mark = "i",
                title = "Income is not all recurring",
                copy = "Keep one-off receipts separate from salary when judging monthly earning power.",
            )
        }
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// Derivation helpers
// ─────────────────────────────────────────────────────────────────────────────

private val DATE_LABEL: DateTimeFormatter = DateTimeFormatter.ofPattern("d MMM")

/** Steered months have no preset of their own, so the control names the month instead of "Custom". */
private val CONTROL_MONTH_LABEL: DateTimeFormatter = DateTimeFormatter.ofPattern("MMM yyyy")

private val analyticsPeriods = listOf(
    TimePeriod.THIS_MONTH,
    TimePeriod.CALENDAR_MONTH,
    TimePeriod.LAST_MONTH,
    TimePeriod.LAST_3_MONTHS,
    TimePeriod.LAST_6_MONTHS,
    TimePeriod.THIS_YEAR,
    TimePeriod.CURRENT_FY,
    TimePeriod.CUSTOM,
)

private fun periodControlLabel(period: TimePeriod, anchorMonth: YearMonth?): String =
    if (period == TimePeriod.CUSTOM && anchorMonth != null) {
        anchorMonth.format(CONTROL_MONTH_LABEL)
    } else {
        periodChipLabel(period)
    }

internal fun periodChipLabel(period: TimePeriod): String = when (period) {
    TimePeriod.THIS_MONTH -> "Pay month"
    TimePeriod.CALENDAR_MONTH -> "Calendar month"
    TimePeriod.LAST_MONTH -> "Last month"
    TimePeriod.LAST_3_MONTHS -> "Last 3 months"
    TimePeriod.LAST_6_MONTHS -> "Last 6 months"
    TimePeriod.THIS_YEAR -> "This year"
    TimePeriod.CURRENT_FY -> "This FY"
    TimePeriod.CUSTOM -> "Custom"
    else -> period.label
}

private fun formatDelta(deltaPercent: Float): String {
    val rounded = abs(deltaPercent).roundToInt()
    val prefix = when {
        deltaPercent > 0f -> "+"
        deltaPercent < 0f -> "-"
        else -> ""
    }
    return "$prefix$rounded%"
}

private fun deltaToneFor(deltaPercent: Float?, invert: Boolean): HeroDeltaTone {
    val delta = deltaPercent ?: return HeroDeltaTone.NEUTRAL
    if (abs(delta).roundToInt() == 0) return HeroDeltaTone.NEUTRAL
    val rising = delta >= 0f
    // Spending up is bad, income up is good; invert flips the judgement for income.
    val good = if (invert) rising else !rising
    return if (good) HeroDeltaTone.GOOD else HeroDeltaTone.BAD
}

private fun shareOf(part: BigDecimal, whole: BigDecimal): Float =
    if (whole > BigDecimal.ZERO) part.divide(whole, 4, RoundingMode.HALF_UP).toFloat().coerceIn(0f, 1f) else 0f

private fun sharePercent(part: BigDecimal, whole: BigDecimal): String =
    "${(shareOf(part, whole) * 100).roundToInt()}%"

private fun List<CategoryData>.toCategoryRows(
    currency: String,
    palette: AnalyticsPalette,
    onClick: (CategoryData) -> Unit,
): List<AnalyticsCategoryRow> {
    val max = maxOfOrNull { it.amount } ?: BigDecimal.ZERO
    // The reference cycles the palette down the list rather than tinting every bar the same.
    val accents = listOf(palette.primary, palette.settlement, palette.outflow, palette.income)
    return mapIndexed { index, category ->
        AnalyticsCategoryRow(
            name = category.name,
            amount = CurrencyFormatter.formatCurrency(category.amount, currency),
            fraction = shareOf(category.amount, max),
            color = accents[index % accents.size],
            icon = categoryIcon(category.name),
            onClick = { onClick(category) },
        )
    }
}

private fun anomalyNotice(uiState: AnalyticsUiState): Pair<String, String>? {
    val insight = uiState.insights.firstOrNull { it.type == com.spendly.tracker.domain.model.InsightType.ANOMALY }
        ?: return null
    return insight.title to insight.secondaryText.ifBlank { insight.primaryValue }
}

private data class DuplicateInvestment(
    val merchantName: String,
    val amount: BigDecimal,
    val count: Int,
    val dateLabel: String,
    val key: Triple<String, BigDecimal, java.time.LocalDate>,
) {
    val initial: String get() = merchantName.take(1).uppercase()
    fun matches(tx: TransactionEntity): Boolean =
        tx.merchantName.trim().lowercase() == key.first &&
            tx.amount.compareTo(key.second) == 0 &&
            tx.dateTime.toLocalDate() == key.third
}

/**
 * Two records for the same merchant, the same amount and the same day are the only
 * duplicate signal available without a second query, so that is what we surface.
 */
private fun findDuplicateInvestments(transactions: List<TransactionEntity>): List<DuplicateInvestment> =
    transactions
        .groupBy { Triple(it.merchantName.trim().lowercase(), it.amount, it.dateTime.toLocalDate()) }
        .filter { it.value.size > 1 }
        .map { (key, rows) ->
            DuplicateInvestment(
                merchantName = rows.first().merchantName.trim(),
                amount = key.second,
                count = rows.size,
                dateLabel = key.third.format(DATE_LABEL),
                key = key,
            )
        }
        .sortedByDescending { it.amount }
