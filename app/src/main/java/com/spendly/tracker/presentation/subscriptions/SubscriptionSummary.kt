package com.spendly.tracker.presentation.subscriptions

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.spendly.tracker.R
import com.spendly.tracker.ui.components.cards.SpendlyCardV2
import com.spendly.tracker.ui.theme.Dimensions
import com.spendly.tracker.ui.theme.Spacing
import com.spendly.tracker.ui.theme.spendAmber
import com.spendly.tracker.ui.theme.spendPurple
import java.math.BigDecimal
import java.math.MathContext

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SubscriptionSummary(
    recurring: List<SubscriptionAmount>,
    prepaid: List<SubscriptionAmount>,
    activeCount: Int,
    prices: SubscriptionPrices,
    onOpen: () -> Unit
) {
    val typography = MaterialTheme.typography
    val colors = MaterialTheme.colorScheme
    val total = remember(recurring, prepaid, prices) { prices.totals(recurring + prepaid) }
    val mixedCurrency = total.size > 1
    SpendlyCardV2(
        modifier = Modifier.fillMaxWidth(),
        onClick = onOpen,
        colors = CardDefaults.cardColors(containerColor = colors.surfaceContainer),
        contentPadding = 12.dp
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    stringResource(
                        if (prepaid.isEmpty()) R.string.subscriptions_monthly_billing else R.string.prepaid_monthly_equivalent
                    ),
                    style = typography.labelMedium,
                    color = colors.onSurfaceVariant
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(Spacing.md)) {
                    total.forEach { amount ->
                        Text(
                            subscriptionAmountLabel(amount, includeCode = mixedCurrency),
                            style = (if (mixedCurrency) typography.titleLarge else typography.headlineMedium)
                                .copy(fontFeatureSettings = "tnum"),
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
            Column(
                horizontalAlignment = Alignment.End,
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    pluralStringResource(R.plurals.subscriptions_active_count, activeCount, activeCount),
                    style = typography.labelSmall,
                    color = colors.onSurfaceVariant,
                    textAlign = TextAlign.End
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        stringResource(R.string.subscriptions_breakdown_action),
                        style = typography.labelMedium,
                        color = colors.primary
                    )
                    Icon(
                        Icons.AutoMirrored.Filled.KeyboardArrowRight,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                        tint = colors.primary
                    )
                }
            }
        }
        if (recurring.isNotEmpty() && prepaid.isNotEmpty() && !mixedCurrency) {
            val recurringAmount = recurring.single()
            val prepaidAmount = prepaid.single()
            val recurringColor = colors.spendAmber
            val prepaidColor = colors.spendPurple
            val combined = recurringAmount.value + prepaidAmount.value
            val split = if (combined.signum() > 0) {
                recurringAmount.value.divide(combined, MathContext.DECIMAL64).toFloat()
            } else 0f
            Spacer(Modifier.height(Spacing.sm))
            if (split > 0f && split < 1f) {
                Row(
                    modifier = Modifier.fillMaxWidth().height(4.dp).clip(CircleShape),
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Box(Modifier.fillMaxHeight().weight(split).background(recurringColor))
                    Box(Modifier.fillMaxHeight().weight(1f - split).background(prepaidColor))
                }
                Spacer(Modifier.height(Spacing.sm))
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                SubscriptionCostLegend(
                    stringResource(R.string.subscriptions_filter_recurring),
                    subscriptionAmountLabel(recurringAmount),
                    recurringColor,
                    Modifier.weight(1f)
                )
                SubscriptionCostLegend(
                    stringResource(R.string.subs_prepaid_badge),
                    subscriptionAmountLabel(prepaidAmount),
                    prepaidColor,
                    Modifier.weight(1f)
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SubscriptionCostLegend(label: String, value: String, color: Color, modifier: Modifier) {
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Box(Modifier.padding(top = 5.dp).size(6.dp).clip(CircleShape).background(color))
        FlowRow(
            modifier = Modifier.weight(1f),
            horizontalArrangement = Arrangement.spacedBy(Spacing.xs)
        ) {
            Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(value, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
private fun SubscriptionCostMetric(label: String, value: String, modifier: Modifier = Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(label, style = MaterialTheme.typography.labelMedium)
        Text(value, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SubscriptionCostDetails(
    recurring: List<SubscriptionAmount>,
    prepaid: List<SubscriptionAmount>,
    prices: SubscriptionPrices,
    onDismiss: () -> Unit
) {
    val total = remember(recurring, prepaid, prices) { prices.totals(recurring + prepaid) }
    val mixedCurrency = total.size > 1
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState())
                .padding(horizontal = Dimensions.Padding.content).padding(bottom = Spacing.lg),
            verticalArrangement = Arrangement.spacedBy(Spacing.md)
        ) {
            Text(stringResource(R.string.subscriptions_cost_breakdown), style = MaterialTheme.typography.headlineSmall)
            total.forEach { amount ->
                val yearly = amount.copy(value = amount.value.multiply(BigDecimal(12)))
                SpendlyCardV2(Modifier.fillMaxWidth()) {
                    Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                        SubscriptionCostMetric(
                            stringResource(R.string.prepaid_monthly_equivalent),
                            subscriptionAmountLabel(amount, includeCode = mixedCurrency)
                        )
                        if (recurring.isNotEmpty() && prepaid.isNotEmpty()) {
                            recurring.firstOrNull { it.currency == amount.currency }?.let {
                                SubscriptionCostMetric(
                                    stringResource(R.string.subscriptions_filter_recurring), subscriptionAmountLabel(it)
                                )
                            }
                            prepaid.firstOrNull { it.currency == amount.currency }?.let {
                                SubscriptionCostMetric(
                                    stringResource(R.string.subs_prepaid_badge), subscriptionAmountLabel(it)
                                )
                            }
                        }
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        SubscriptionCostMetric(
                            stringResource(R.string.subscriptions_annual_estimate),
                            stringResource(R.string.subs_summary_yearly, subscriptionAmountLabel(yearly))
                        )
                    }
                }
            }
        }
    }
}
