package com.spendly.tracker.ui.screens.analytics

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.spendly.tracker.R
import com.spendly.tracker.ui.components.SpendlyStandardScaffold
import com.spendly.tracker.ui.theme.Dimensions
import com.spendly.tracker.ui.theme.Spacing
import com.spendly.tracker.utils.CurrencyFormatter
import com.spendly.tracker.utils.DateRangeUtils
import java.time.LocalDate

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun CategoryAnalyticsScreen(
    category: String,
    viewModel: AnalyticsViewModel,
    onNavigateBack: () -> Unit,
    onNavigateToTransactions: (merchant: String?, range: Pair<LocalDate, LocalDate>, currency: String) -> Unit,
) {
    val categoryAnalytics = remember(viewModel, category) { viewModel.categoryAnalytics(category) }
    val state by categoryAnalytics.collectAsStateWithLifecycle(initialValue = CategoryAnalyticsUiState())
    val summary = state.summary
    val range = state.range

    AnalyticsConceptTheme {
        SpendlyStandardScaffold(title = category, onNavigateBack = onNavigateBack) { padding ->
            if (summary == null || range == null) {
                Box(Modifier.fillMaxSize().padding(padding).padding(Dimensions.Padding.content), Alignment.Center) {
                    if (state.isLoading) CircularProgressIndicator()
                    else Text(stringResource(R.string.category_analytics_empty))
                }
            } else {
                Column(
                    modifier = Modifier.fillMaxSize()
                        .padding(padding)
                        .verticalScroll(rememberScrollState())
                        .padding(Dimensions.Padding.content),
                    verticalArrangement = Arrangement.spacedBy(Spacing.sm),
                ) {
                    Text(
                        text = DateRangeUtils.formatDateRange(range.first, range.second),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    AnalyticsHero(
                        eyebrow = stringResource(R.string.category_analytics_spending),
                        amount = CurrencyFormatter.formatCurrency(summary.amount, state.currency),
                        caption = pluralStringResource(
                            R.plurals.category_analytics_transactions,
                            summary.transactionCount,
                            summary.transactionCount,
                        ),
                    )
                    TextButton(onClick = { onNavigateToTransactions(null, range, state.currency) }) {
                        Text(stringResource(R.string.category_analytics_view_transactions))
                    }

                    AnalyticsSpendTrendSection(trend = state.trend, currency = state.currency)

                    if (state.merchants.isNotEmpty()) {
                        AnalyticsSectionHeader(title = stringResource(R.string.category_analytics_top_merchants))
                        AnalyticsMerchantRows(merchants = state.merchants, currency = state.currency) { merchant ->
                            onNavigateToTransactions(merchant.name, range, state.currency)
                        }
                    }
                }
            }
        }
    }
}
