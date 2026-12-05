package com.spendly.tracker.presentation.report

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.os.ConfigurationCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.spendly.tracker.R
import com.spendly.tracker.ui.components.SpendlyEmptyState
import com.spendly.tracker.ui.components.SpendlyStandardScaffold
import com.spendly.tracker.ui.components.cards.SectionHeaderV2
import com.spendly.tracker.ui.screens.analytics.AnalyticsConceptTheme
import com.spendly.tracker.ui.screens.analytics.AnalyticsPeriodControlRow
import com.spendly.tracker.ui.screens.analytics.AnalyticsSummaryPanel
import com.spendly.tracker.ui.screens.analytics.AnalyticsSummaryRow
import com.spendly.tracker.ui.screens.analytics.LocalAnalyticsPalette
import com.spendly.tracker.ui.theme.Dimensions
import com.spendly.tracker.ui.theme.Spacing
import com.spendly.tracker.utils.CurrencyFormatter
import kotlinx.coroutines.CancellationException
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ReportCashFlowScreen(viewModel: MonthlyReportViewModel, onNavigateBack: () -> Unit) {
    val window by viewModel.window.collectAsStateWithLifecycle()
    val baseCurrency by viewModel.baseCurrency.collectAsStateWithLifecycle(initialValue = "")
    val locale = ConfigurationCompat.getLocales(LocalConfiguration.current)[0] ?: Locale.getDefault()
    val period = window?.period
    val kind = period?.kind ?: ReportPeriodKind.CalendarMonth
    var showPeriod by rememberSaveable { mutableStateOf(false) }
    var currency by rememberSaveable { mutableStateOf<String?>(null) }
    var retry by remember { mutableIntStateOf(0) }
    var branch by remember(period, currency) { mutableStateOf<CashFlowBranch?>(null) }
    val result = key(period, retry) {
        produceState<Result<ReportCashFlow>?>(null) {
            if (period == null) return@produceState
            value = try {
                Result.success(viewModel.loadCashFlow(period))
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                Result.failure(error)
            }
        }.value
    }
    val flow = result?.getOrNull()
    val currencies = flow?.currencies.orEmpty()
    val selected = currencies.firstOrNull { it.spending.currency == (currency ?: baseCurrency) }
        ?: currencies.firstOrNull { it.spending.currency == baseCurrency }
        ?: currencies.firstOrNull()

    AnalyticsConceptTheme {
        SpendlyStandardScaffold(title = stringResource(R.string.report_cash_flow), onNavigateBack = onNavigateBack) { insets ->
            Box(Modifier.fillMaxSize().padding(insets), contentAlignment = Alignment.TopCenter) {
                Column(Modifier.widthIn(max = 680.dp).fillMaxSize().padding(horizontal = Dimensions.Padding.content)) {
                    AnalyticsPeriodControlRow(
                        rangeLabel = period?.label(locale) ?: stringResource(R.string.report_period_title),
                        periodLabel = stringResource(kind.labelRes()),
                        onOpenPeriodPicker = { showPeriod = true },
                        onPrevious = window?.let { { viewModel.movePeriod(1) } },
                        onNext = window?.takeIf { it.periodsBack > 0 }?.let { { viewModel.movePeriod(-1) } },
                        previousLabel = stringResource(R.string.report_previous_period),
                        nextLabel = stringResource(R.string.report_next_period),
                    )
                    when {
                        result == null -> Box(
                            Modifier.fillMaxWidth().padding(Spacing.lg), contentAlignment = Alignment.Center,
                        ) { CircularProgressIndicator() }
                        flow == null -> SpendlyEmptyState(
                            icon = Icons.Default.BarChart,
                            headline = stringResource(R.string.report_flow_load_error),
                            description = stringResource(R.string.report_reload_hint),
                            actionLabel = stringResource(R.string.report_retry),
                            onAction = { retry++ },
                        )
                        selected == null -> SpendlyEmptyState(
                            icon = Icons.Default.BarChart,
                            headline = stringResource(R.string.report_empty_title),
                            description = stringResource(R.string.report_flow_empty),
                        )
                        else -> Column(
                            modifier = Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(bottom = Spacing.lg),
                            verticalArrangement = Arrangement.spacedBy(Spacing.sm),
                        ) {
                            Text(
                                stringResource(R.string.report_flow_all_accounts),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            if (currencies.size > 1) {
                                Row(
                                    Modifier.horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
                                ) {
                                    for (option in currencies) {
                                        val code = option.spending.currency
                                        FilterChip(
                                            selected = option == selected,
                                            onClick = { currency = code },
                                            label = { Text(code) },
                                        )
                                    }
                                }
                            }
                            CashFlowTotals(selected)
                            if (selected.spending.total.signum() > 0) {
                                key(period, selected.spending.currency) {
                                    ReportFlowChart(selected, onBranchClick = { branch = it })
                                }
                            } else {
                                Text(
                                    stringResource(R.string.report_flow_no_spending),
                                    modifier = Modifier.padding(top = Spacing.md),
                                    style = MaterialTheme.typography.bodyMedium,
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showPeriod) {
        ReportPeriodSheet(
            selected = kind,
            onDismiss = { showPeriod = false },
            onSelect = {
                viewModel.selectPeriod(it)
                showPeriod = false
            },
        )
    }
    val tapped = branch
    if (tapped != null && selected != null && flow != null) {
        CashFlowDetails(tapped, selected.spending.currency, flow, locale, onDismiss = { branch = null })
    }
}

@Composable
private fun CashFlowTotals(selected: CurrencyCashFlow) {
    val palette = LocalAnalyticsPalette.current
    val code = selected.spending.currency
    AnalyticsSummaryPanel(rows = listOf(
        AnalyticsSummaryRow(
            stringResource(R.string.report_flow_income), CurrencyFormatter.formatCurrency(selected.income, code), palette.income,
        ),
        AnalyticsSummaryRow(
            stringResource(R.string.report_flow_spending),
            CurrencyFormatter.formatCurrency(selected.spending.total, code),
            palette.outflow,
        ),
        if (selected.aboveIncome.signum() > 0) {
            AnalyticsSummaryRow(
                stringResource(R.string.report_flow_gap), CurrencyFormatter.formatCurrency(selected.aboveIncome, code), palette.alert,
            )
        } else {
            AnalyticsSummaryRow(
                stringResource(R.string.report_flow_remainder),
                CurrencyFormatter.formatCurrency(selected.incomeLessSpending, code),
            )
        },
    ))
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CashFlowDetails(
    branch: CashFlowBranch,
    currency: String,
    flow: ReportCashFlow,
    locale: Locale,
    onDismiss: () -> Unit,
) {
    var category by rememberSaveable(branch.name) { mutableStateOf(branch.name) }
    val selected = branch.categories.firstOrNull { it.name == category }
    val dateFormat = remember(locale) { DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(locale) }
    val rows = remember(flow, currency, selected) {
        if (selected == null) emptyList()
        else flow.transactions.mapNotNull { row ->
            val amount = row.cashFlowContribution(currency, selected.name)
            if (amount.signum() == 0) null else row.transaction to amount
        }
    }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        LazyColumn(contentPadding = PaddingValues(horizontal = Dimensions.Padding.content, vertical = Spacing.md)) {
            item {
                if (branch.name == null && selected != null) {
                    TextButton(onClick = { category = null }) { Text(stringResource(R.string.report_flow_other)) }
                }
                SectionHeaderV2(title = selected?.name ?: stringResource(R.string.report_flow_other))
                Text(
                    CurrencyFormatter.formatCurrency(selected?.amount ?: branch.amount, currency),
                    style = MaterialTheme.typography.headlineSmall,
                    modifier = Modifier.padding(bottom = Spacing.sm),
                )
            }
            if (selected == null) {
                items(branch.categories, key = { it.name }) { item ->
                    ListItem(
                        modifier = Modifier.clickable { category = item.name },
                        headlineContent = { Text(item.name) },
                        trailingContent = { Text(CurrencyFormatter.formatCurrency(item.amount, currency)) },
                    )
                    HorizontalDivider()
                }
            } else {
                items(rows, key = { it.first.id }) { (transaction, amount) ->
                    ListItem(
                        headlineContent = { Text(transaction.merchantName.ifBlank { selected.name }) },
                        supportingContent = { Text(transaction.dateTime.toLocalDate().format(dateFormat)) },
                        trailingContent = { Text(CurrencyFormatter.formatCurrency(amount, currency)) },
                    )
                    HorizontalDivider()
                }
            }
        }
    }
}
