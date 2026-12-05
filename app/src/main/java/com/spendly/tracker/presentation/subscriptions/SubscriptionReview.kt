package com.spendly.tracker.presentation.subscriptions

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.spendly.tracker.R
import com.spendly.tracker.data.database.entity.SubscriptionSuggestionEntity
import com.spendly.tracker.presentation.prepaid.formatPrepaidDate
import com.spendly.tracker.ui.components.BrandIcon
import com.spendly.tracker.ui.components.cards.SpendlyCardV2
import com.spendly.tracker.ui.theme.Dimensions
import com.spendly.tracker.ui.theme.Spacing
import com.spendly.tracker.utils.CurrencyFormatter

internal enum class SubscriptionReviewDecision { ADD, SKIP, IGNORE }

@Composable
internal fun SubscriptionReviewPrompt(count: Int, onClick: () -> Unit) {
    SpendlyCardV2(modifier = Modifier.fillMaxWidth(), onClick = onClick, contentPadding = 12.dp) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(Icons.Outlined.Notifications, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(stringResource(R.string.subscription_review_title), style = MaterialTheme.typography.titleSmall)
                Text(
                    pluralStringResource(R.plurals.subscription_review_count, count, count),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SubscriptionReviewSheet(
    suggestion: SubscriptionSuggestionEntity,
    count: Int,
    isSaving: Boolean,
    onDismiss: () -> Unit,
    onDecision: (SubscriptionReviewDecision) -> Unit
) {
    ModalBottomSheet(
        onDismissRequest = { if (!isSaving) onDismiss() },
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState())
                .padding(horizontal = Dimensions.Padding.content).padding(bottom = Spacing.md),
            verticalArrangement = Arrangement.spacedBy(Spacing.md)
        ) {
            Text(
                pluralStringResource(R.plurals.subscription_review_count, count, count),
                style = MaterialTheme.typography.titleLarge
            )
            SpendlyCardV2(modifier = Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(Spacing.md),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        BrandIcon(merchantName = suggestion.merchant, size = 40.dp, showBackground = true)
                        Column(Modifier.weight(1f)) {
                            Text(suggestion.merchant, style = MaterialTheme.typography.titleMedium)
                            Text(
                                CurrencyFormatter.formatCurrency(suggestion.amount, suggestion.currency),
                                style = MaterialTheme.typography.bodyLarge
                            )
                        }
                    }
                    Text(
                        if (suggestion.transactionId != null) stringResource(
                            R.string.subscription_review_payment_evidence,
                            formatPrepaidDate(suggestion.observedAt.toLocalDate())
                        ) else stringResource(R.string.subscription_review_mandate_evidence),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Button(
                onClick = { onDecision(SubscriptionReviewDecision.ADD) },
                enabled = !isSaving,
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
            ) {
                Text(stringResource(R.string.subs_fab_add_cd))
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                TextButton(onClick = { onDecision(SubscriptionReviewDecision.SKIP) }, enabled = !isSaving) {
                    Text(stringResource(R.string.subscription_review_skip))
                }
                TextButton(
                    onClick = { onDecision(SubscriptionReviewDecision.IGNORE) },
                    enabled = !isSaving
                ) {
                    Text(stringResource(R.string.subscription_review_ignore))
                }
            }
        }
    }
}
