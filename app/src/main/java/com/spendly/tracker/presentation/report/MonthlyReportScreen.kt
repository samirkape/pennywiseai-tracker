package com.spendly.tracker.presentation.report

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.CompareArrows
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.StarOutline
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import androidx.core.os.ConfigurationCompat
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.spendly.tracker.R
import com.spendly.tracker.ui.components.SpendlyEmptyState
import com.spendly.tracker.ui.components.SpendlyStandardScaffold
import com.spendly.tracker.ui.components.cards.SectionHeaderV2
import com.spendly.tracker.ui.screens.analytics.AnalyticsCategoryRow
import com.spendly.tracker.ui.screens.analytics.AnalyticsCategoryRows
import com.spendly.tracker.ui.screens.analytics.AnalyticsConceptTheme
import com.spendly.tracker.ui.screens.analytics.AnalyticsHero
import com.spendly.tracker.ui.screens.analytics.AnalyticsPeriodControlRow
import com.spendly.tracker.ui.screens.analytics.AnalyticsSummaryPanel
import com.spendly.tracker.ui.screens.analytics.AnalyticsSummaryRow
import com.spendly.tracker.ui.screens.analytics.LocalAnalyticsPalette
import com.spendly.tracker.ui.screens.analytics.categoryIcon
import com.spendly.tracker.ui.theme.Dimensions
import com.spendly.tracker.ui.theme.Spacing
import com.spendly.tracker.utils.CurrencyFormatter
import kotlinx.coroutines.launch
import java.text.NumberFormat
import java.util.Locale

private enum class ReportSheet { Period, Filters, Plus, Comparison }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MonthlyReportScreen(
    onNavigateBack: () -> Unit,
    onOpenCashFlow: () -> Unit,
    viewModel: MonthlyReportViewModel = hiltViewModel(),
) {
    val context = LocalContext.current
    val locale = ConfigurationCompat.getLocales(LocalConfiguration.current)[0] ?: Locale.getDefault()
    val window by viewModel.window.collectAsStateWithLifecycle()
    val state by viewModel.state.collectAsStateWithLifecycle()
    val savedFilters by viewModel.savedFilters.collectAsStateWithLifecycle()
    val isPremium by viewModel.isPremium.collectAsStateWithLifecycle()
    val isTestingPlus by viewModel.isTestingPlus.collectAsStateWithLifecycle()
    val exportStatus by viewModel.exportStatus.collectAsStateWithLifecycle()
    var sheet by rememberSaveable { mutableStateOf<ReportSheet?>(null) }
    var showActions by remember { mutableStateOf(false) }
    val snackbar = remember { SnackbarHostState() }
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val period = window?.period
    val visibleReport = (state as? ReportState.Ready)?.report
    val visiblePeriod = visibleReport?.period ?: period
    val periodKind = visiblePeriod?.kind ?: ReportPeriodKind.CalendarMonth
    val report = visibleReport?.takeIf { it.period == period }
    val filterCount = (report?.filters?.accounts?.size ?: 0) + (report?.filters?.categories?.size ?: 0)
    val shareableExport = (exportStatus as? ReportExport.Saved)?.takeIf { isPremium && it.report == report }
    val currentShareableExport by rememberUpdatedState(shareableExport)

    val export = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/pdf"),
        viewModel::finishExport,
    )

    suspend fun sharePdf(result: ReportExport.Saved) {
        if (currentShareableExport != result) return
        val share = Intent(Intent.ACTION_SEND).apply {
            type = "application/pdf"
            putExtra(Intent.EXTRA_STREAM, result.uri)
            clipData = ClipData.newRawUri("PDF", result.uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        try {
            context.startActivity(Intent.createChooser(share, null))
        } catch (_: ActivityNotFoundException) {
            snackbar.showSnackbar(context.getString(R.string.report_share_error))
        } catch (_: SecurityException) {
            snackbar.showSnackbar(context.getString(R.string.report_share_error))
        }
    }

    LaunchedEffect(period) { listState.scrollToItem(0) }
    LaunchedEffect(exportStatus) {
        when (val result = exportStatus) {
            is ReportExport.Saved -> if (currentShareableExport == result) {
                val feedback = snackbar.showSnackbar(
                    message = context.getString(R.string.report_pdf_saved),
                    actionLabel = context.getString(R.string.report_share_pdf),
                )
                if (feedback == SnackbarResult.ActionPerformed) sharePdf(result)
            }
            ReportExport.Failed -> snackbar.showSnackbar(context.getString(R.string.report_pdf_error))
            else -> Unit
        }
    }

    AnalyticsConceptTheme {
        SpendlyStandardScaffold(
            title = stringResource(R.string.report_title),
            onNavigateBack = onNavigateBack,
            snackbarHost = { SnackbarHost(snackbar) },
            actions = {
                val filtersLabel = if (filterCount == 0) stringResource(R.string.report_filters)
                else stringResource(R.string.report_filters_count, filterCount)
                IconButton(enabled = report != null, onClick = { sheet = ReportSheet.Filters }) {
                    BadgedBox(badge = {
                        if (filterCount > 0) {
                            Badge(
                                modifier = Modifier.clearAndSetSemantics {},
                                containerColor = MaterialTheme.colorScheme.primaryContainer,
                                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                            ) { Text(filterCount.toString()) }
                        }
                    }) {
                        Icon(Icons.Default.FilterList, contentDescription = filtersLabel)
                    }
                }
                Box {
                    val plusIndicator: (@Composable () -> Unit)? = if (isPremium) null else {
                        { Icon(Icons.Default.Lock, contentDescription = stringResource(R.string.report_plus_title)) }
                    }
                    IconButton(onClick = { showActions = true }) {
                        Icon(Icons.Default.MoreVert, contentDescription = stringResource(R.string.report_actions))
                    }
                    DropdownMenu(expanded = showActions, onDismissRequest = { showActions = false }) {
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.report_cash_flow)) },
                            leadingIcon = { Icon(Icons.Default.BarChart, contentDescription = null) },
                            onClick = {
                                showActions = false
                                onOpenCashFlow()
                            },
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.report_compare)) },
                            leadingIcon = { Icon(Icons.Default.CompareArrows, contentDescription = null) },
                            trailingIcon = plusIndicator,
                            enabled = report != null,
                            onClick = {
                                showActions = false
                                sheet = if (isPremium) ReportSheet.Comparison else ReportSheet.Plus
                            },
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.report_export_pdf)) },
                            leadingIcon = { Icon(Icons.Default.PictureAsPdf, contentDescription = null) },
                            trailingIcon = plusIndicator,
                            enabled = report != null && exportStatus != ReportExport.Writing &&
                                (!isPremium || report.spending.isNotEmpty()),
                            onClick = {
                                showActions = false
                                if (isPremium) viewModel.prepareExport()?.let(export::launch)
                                else sheet = ReportSheet.Plus
                            },
                        )
                        shareableExport?.let { result ->
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.report_share_pdf)) },
                                leadingIcon = { Icon(Icons.Default.Share, contentDescription = null) },
                                onClick = {
                                    showActions = false
                                    scope.launch { sharePdf(result) }
                                },
                            )
                        }
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.report_save_filters)) },
                            leadingIcon = { Icon(Icons.Default.BookmarkBorder, contentDescription = null) },
                            trailingIcon = plusIndicator,
                            enabled = report != null,
                            onClick = {
                                showActions = false
                                if (viewModel.saveFilters()) {
                                    scope.launch { snackbar.showSnackbar(context.getString(R.string.report_filters_saved)) }
                                } else {
                                    sheet = ReportSheet.Plus
                                }
                            },
                        )
                        if (isPremium && savedFilters != null) {
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.report_apply_saved_filters)) },
                                onClick = {
                                    showActions = false
                                    viewModel.applySavedFilters()
                                },
                            )
                        }
                        if (!isPremium) {
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.report_plus_title)) },
                                leadingIcon = { Icon(Icons.Default.StarOutline, contentDescription = null) },
                                onClick = {
                                    showActions = false
                                    sheet = ReportSheet.Plus
                                },
                            )
                        }
                        if (viewModel.canTestPlus) {
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.report_test_plus)) },
                                trailingIcon = { Switch(checked = isTestingPlus, onCheckedChange = null) },
                                onClick = {
                                    viewModel.setTestPlus(!isTestingPlus)
                                    showActions = false
                                },
                            )
                        }
                    }
                }
            },
        ) { insets ->
            Box(Modifier.fillMaxSize().padding(insets), contentAlignment = Alignment.TopCenter) {
                Column(
                    Modifier.widthIn(max = 680.dp)
                        .fillMaxSize()
                        .padding(horizontal = Dimensions.Padding.content),
                ) {
                    AnalyticsPeriodControlRow(
                        periodLabel = stringResource(periodKind.labelRes()),
                        rangeLabel = visiblePeriod?.label(locale) ?: stringResource(R.string.report_period_title),
                        onOpenPeriodPicker = { sheet = ReportSheet.Period },
                        onPrevious = window?.let { { viewModel.movePeriod(1) } },
                        onNext = window?.takeIf { it.periodsBack > 0 }?.let { { viewModel.movePeriod(-1) } },
                        previousLabel = stringResource(R.string.report_previous_period),
                        nextLabel = stringResource(R.string.report_next_period),
                    )
                    if (exportStatus == ReportExport.Writing) LinearProgressIndicator(Modifier.fillMaxWidth())
                    LazyColumn(
                        state = listState,
                        modifier = Modifier.fillMaxWidth().weight(1f),
                        contentPadding = PaddingValues(top = Spacing.sm, bottom = Spacing.lg),
                        verticalArrangement = Arrangement.spacedBy(Spacing.sm),
                    ) {
                        when {
                            state == ReportState.Failed -> item {
                                SpendlyEmptyState(
                                    icon = Icons.Default.BarChart,
                                    headline = stringResource(R.string.report_load_error),
                                    description = stringResource(R.string.report_reload_hint),
                                    actionLabel = stringResource(R.string.report_retry),
                                    onAction = viewModel::retry,
                                )
                            }
                            visibleReport == null -> item {
                                Box(Modifier.fillMaxWidth().padding(Spacing.lg), contentAlignment = Alignment.Center) {
                                    CircularProgressIndicator()
                                }
                            }
                            visibleReport.spending.isEmpty() -> item {
                                SpendlyEmptyState(
                                    icon = Icons.Default.BarChart,
                                    headline = stringResource(R.string.report_empty_title),
                                    description = stringResource(R.string.report_empty),
                                    actionLabel = stringResource(R.string.report_filters).takeIf { filterCount > 0 },
                                    onAction = { sheet = ReportSheet.Filters },
                                )
                            }
                            else -> {
                                item { ReportSpendingSummary(visibleReport) }
                                visibleReport.spending.forEach { spending ->
                                    item(key = spending.currency) {
                                        ReportCategories(spending, visibleReport.spending.size > 1, locale)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    when (sheet) {
        ReportSheet.Period -> ReportPeriodSheet(
            selected = periodKind,
            onDismiss = { sheet = null },
            onSelect = {
                viewModel.selectPeriod(it)
                sheet = null
            },
        )
        ReportSheet.Filters -> if (report != null) {
            ReportFilterSheet(
                report = report,
                onDismiss = { sheet = null },
                onApply = {
                    viewModel.applyFilters(it)
                    sheet = null
                },
            )
        }
        ReportSheet.Plus -> ReportPlusSheet(viewModel, onDismiss = { sheet = null })
        ReportSheet.Comparison -> {
            val selectedWindow = window
            if (!isPremium) ReportPlusSheet(viewModel, onDismiss = { sheet = null })
            else if (selectedWindow != null && report != null) {
                ReportComparisonSheet(viewModel, selectedWindow, report.filters, locale, onDismiss = { sheet = null })
            }
        }
        null -> Unit
    }
}

@Composable
private fun ReportSpendingSummary(report: MonthlyReport) {
    val count = pluralStringResource(R.plurals.report_transaction_count, report.transactionCount, report.transactionCount)
    val spending = report.spending.singleOrNull()
    if (spending != null) {
        AnalyticsHero(
            eyebrow = stringResource(R.string.report_spending_by_currency, spending.currency),
            amount = CurrencyFormatter.formatCurrency(spending.total, spending.currency),
            caption = count,
        )
    } else {
        AnalyticsSummaryPanel(
            eyebrow = stringResource(R.string.report_spending_totals),
            rows = report.spending.map { currency ->
                AnalyticsSummaryRow(currency.currency, CurrencyFormatter.formatCurrency(currency.total, currency.currency))
            },
        )
        Text(
            text = count,
            modifier = Modifier.padding(top = Spacing.xs),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun ReportCategories(spending: CurrencySpending, includesMultipleCurrencies: Boolean, locale: Locale) {
    val palette = LocalAnalyticsPalette.current
    val accents = listOf(palette.primary, palette.settlement, palette.outflow, palette.income)
    val percentFormat = remember(locale) { NumberFormat.getPercentInstance(locale) }
    val smallShare = stringResource(R.string.report_small_share, percentFormat.format(SMALL_CATEGORY_FRACTION))
    val (main, small) = remember(spending) { spending.categoryGroups() }
    var expanded by rememberSaveable(spending) { mutableStateOf(false) }

    fun row(
        category: CategorySpending,
        icon: ImageVector,
        color: Color,
        trailingIcon: ImageVector? = null,
        onClickLabel: String? = null,
        onClick: (() -> Unit)? = null,
    ) = AnalyticsCategoryRow(
        name = category.name,
        amount = CurrencyFormatter.formatCurrency(category.amount, spending.currency),
        fraction = category.fractionOf(spending.total),
        color = color,
        icon = icon,
        supportingAmount = category.shareLabel(spending.total, percentFormat, smallShare),
        trailingIcon = trailingIcon,
        onClickLabel = onClickLabel,
        onClick = onClick,
    )

    Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
        SectionHeaderV2(
            title = if (includesMultipleCurrencies) stringResource(R.string.report_categories_by_currency, spending.currency)
            else stringResource(R.string.report_filter_categories),
        )
        AnalyticsCategoryRows(
            rows = buildList {
                main.forEachIndexed { index, category ->
                    add(row(category, categoryIcon(category.name), accents[index % accents.size]))
                }
                if (small.isNotEmpty()) {
                    val group = CategorySpending(
                        name = pluralStringResource(R.plurals.report_small_categories, small.size, small.size),
                        amount = small.sumOf(CategorySpending::amount),
                    )
                    add(row(
                        group,
                        icon = Icons.Default.MoreHoriz,
                        color = palette.textSecondary,
                        trailingIcon = if (expanded) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                        onClickLabel = stringResource(
                            if (expanded) R.string.report_collapse_small_categories else R.string.report_expand_small_categories
                        ),
                        onClick = { expanded = !expanded },
                    ))
                }
            },
        )
        AnimatedVisibility(
            visible = expanded && small.isNotEmpty(),
            enter = expandVertically(tween(Dimensions.Animation.quick)) + fadeIn(tween(Dimensions.Animation.quick)),
            exit = shrinkVertically(tween(Dimensions.Animation.quick)) + fadeOut(tween(Dimensions.Animation.quick)),
        ) {
            AnalyticsCategoryRows(
                rows = small.map { category -> row(category, categoryIcon(category.name), palette.textSecondary) },
            )
        }
    }
}
