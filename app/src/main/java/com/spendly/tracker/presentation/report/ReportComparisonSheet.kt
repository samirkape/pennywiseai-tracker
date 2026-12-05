package com.spendly.tracker.presentation.report

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.spendly.tracker.R
import com.spendly.tracker.ui.components.cards.SectionHeaderV2
import com.spendly.tracker.ui.screens.analytics.AnalyticsConceptTheme
import com.spendly.tracker.ui.screens.analytics.AnalyticsStat
import com.spendly.tracker.ui.screens.analytics.AnalyticsSummaryPanel
import com.spendly.tracker.ui.screens.analytics.AnalyticsSummaryRow
import com.spendly.tracker.ui.screens.analytics.AnalyticsSupportingStats
import com.spendly.tracker.ui.screens.analytics.LocalAnalyticsPalette
import com.spendly.tracker.ui.theme.Dimensions
import com.spendly.tracker.ui.theme.Spacing
import com.spendly.tracker.utils.CurrencyFormatter
import com.spendly.tracker.utils.DateRangeUtils
import kotlinx.coroutines.CancellationException
import java.math.BigDecimal
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
@OptIn(ExperimentalMaterial3Api::class)
internal fun ReportComparisonSheet(
    viewModel: MonthlyReportViewModel,
    window: ReportWindow,
    filters: ReportFilters,
    locale: Locale,
    onDismiss: () -> Unit,
) {
    var retry by remember { mutableIntStateOf(0) }
    val result = key(window, filters, retry) {
        produceState<Result<ReportComparison>?>(null) {
            value = try {
                Result.success(viewModel.compare(window, filters))
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                Result.failure(error)
            }
        }.value
    }
    val comparison = result?.getOrNull()
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        AnalyticsConceptTheme {
            LazyColumn(
                contentPadding = PaddingValues(horizontal = Dimensions.Padding.content, vertical = Spacing.lg),
                verticalArrangement = Arrangement.spacedBy(Spacing.sm),
            ) {
                item { SectionHeaderV2(title = stringResource(R.string.report_comparison_title)) }
                when {
                    result == null -> item {
                        Box(Modifier.fillMaxWidth().padding(Spacing.lg), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator()
                        }
                    }
                    comparison == null -> item {
                        Text(stringResource(R.string.report_comparison_error))
                        TextButton(onClick = { retry++ }) { Text(stringResource(R.string.report_retry)) }
                    }
                    comparison.currencies.isEmpty() -> item {
                        Text(stringResource(R.string.report_comparison_empty))
                    }
                    else -> comparison.currencies.forEach { currency ->
                        item(key = currency.currency) {
                            ComparisonTotals(currency, comparison, locale)
                        }
                        item(key = "${currency.currency}_change") {
                            val palette = LocalAnalyticsPalette.current
                            val change = currency.change
                            AnalyticsSummaryPanel(
                                rows = listOf(AnalyticsSummaryRow(
                                    label = stringResource(R.string.report_comparison_change),
                                    value = signedAmount(change, currency.currency),
                                    valueColor = when (change.signum()) {
                                        1 -> palette.alert
                                        -1 -> palette.income
                                        else -> palette.textPrimary
                                    },
                                )),
                            )
                        }
                        if (currency.categoryChanges.isNotEmpty()) {
                            item(key = "${currency.currency}_categories") {
                                SectionHeaderV2(title = stringResource(R.string.report_comparison_categories))
                            }
                            item(key = "${currency.currency}_category_changes") {
                                val palette = LocalAnalyticsPalette.current
                                AnalyticsSummaryPanel(rows = currency.categoryChanges.map { change ->
                                    AnalyticsSummaryRow(
                                        label = change.name,
                                        value = signedAmount(change.amount, currency.currency),
                                        valueColor = if (change.amount.signum() > 0) palette.alert else palette.income,
                                    )
                                })
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ComparisonTotals(currency: CurrencyComparison, comparison: ReportComparison, locale: Locale) {
    val palette = LocalAnalyticsPalette.current
    val formatter = remember(locale) { DateTimeFormatter.ofPattern("MMM d", locale) }
    SectionHeaderV2(title = stringResource(R.string.report_spending_by_currency, currency.currency))
    AnalyticsSupportingStats(
        start = AnalyticsStat(
            label = stringResource(R.string.report_comparison_selected),
            value = CurrencyFormatter.formatCurrency(currency.selectedTotal, currency.currency),
            foot = DateRangeUtils.formatDateRange(comparison.selected.start, comparison.selected.endInclusive, formatter),
            dotColor = palette.primary,
            footMaxLines = 2,
        ),
        end = AnalyticsStat(
            label = stringResource(R.string.report_comparison_previous),
            value = CurrencyFormatter.formatCurrency(currency.previousTotal, currency.currency),
            foot = DateRangeUtils.formatDateRange(comparison.previous.start, comparison.previous.endInclusive, formatter),
            dotColor = MaterialTheme.colorScheme.outline,
            footMaxLines = 2,
        ),
    )
}

private fun signedAmount(amount: BigDecimal, currency: String): String {
    val formatted = CurrencyFormatter.formatCurrency(amount, currency)
    return if (amount.signum() > 0) "+$formatted" else formatted
}
