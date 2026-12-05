package com.spendly.tracker.presentation.prepaid

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Clear
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.spendly.tracker.R
import com.spendly.tracker.data.database.entity.PrepaidExpenseEntity
import com.spendly.tracker.ui.components.BrandIcon
import com.spendly.tracker.ui.components.cards.SpendlyCardV2
import com.spendly.tracker.ui.theme.Dimensions
import com.spendly.tracker.ui.theme.Spacing
import com.spendly.tracker.utils.CurrencyFormatter

@Composable
internal fun PrepaidBackButton(onBack: () -> Unit) {
    IconButton(onClick = onBack) {
        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.prepaid_back))
    }
}

@Composable
internal fun SelectedPrepaidPayment(
    viewModel: PrepaidExpensesViewModel,
    onSaved: (Long) -> Unit,
    onChangePayment: () -> Unit,
    renewFrom: PrepaidExpenseEntity? = null
) {
    val payment by viewModel.selectedPayment.collectAsStateWithLifecycle()
    val isSaving by viewModel.isSaving.collectAsStateWithLifecycle()
    val error by viewModel.errorMessage.collectAsStateWithLifecycle()
    payment?.let { transaction ->
        val paymentDate = transaction.dateTime.toLocalDate()
        key(transaction.id) {
            PrepaidSetupSheet(
                title = stringResource(if (renewFrom == null) R.string.prepaid_setup else R.string.prepaid_renew_title),
                merchant = transaction.merchantName,
                amount = transaction.amount,
                currency = transaction.currency,
                paymentDate = paymentDate,
                initial = renewFrom?.renewalInput(paymentDate) ?: PrepaidCoverageInput(start = paymentDate),
                isSaving = isSaving,
                error = error,
                onDismiss = { viewModel.selectPayment(null) },
                onChangePayment = {
                    viewModel.selectPayment(null)
                    onChangePayment()
                },
                onSave = { viewModel.convertTransaction(transaction.id, it, onSaved) }
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun PrepaidPaymentPicker(
    viewModel: PrepaidExpensesViewModel,
    title: String,
    onDismiss: () -> Unit,
    onCreateNew: () -> Unit,
    onSelect: (com.spendly.tracker.data.database.entity.TransactionEntity) -> Unit
) {
    val query by viewModel.searchQuery.collectAsStateWithLifecycle()
    val candidates by viewModel.candidates.collectAsStateWithLifecycle()

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = Dimensions.Padding.content),
            verticalArrangement = Arrangement.spacedBy(Spacing.sm)
        ) {
            Text(title, style = MaterialTheme.typography.headlineSmall)
            SpendlyCardV2(modifier = Modifier.fillMaxWidth(), onClick = onCreateNew) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(Spacing.md)
                ) {
                    Icon(Icons.Outlined.Add, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Text(
                        stringResource(R.string.prepaid_new_payment),
                        modifier = Modifier.weight(1f),
                        style = MaterialTheme.typography.titleSmall
                    )
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null)
                }
            }

            Text(
                stringResource(R.string.prepaid_link_payment),
                modifier = Modifier.padding(top = Spacing.sm),
                style = MaterialTheme.typography.titleMedium
            )
            OutlinedTextField(
                value = query,
                onValueChange = viewModel::updateSearchQuery,
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                label = { Text(stringResource(R.string.prepaid_search_payments)) },
                leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
                trailingIcon = if (query.isNotEmpty()) {
                    {
                        IconButton(onClick = { viewModel.updateSearchQuery("") }) {
                            Icon(Icons.Outlined.Clear, contentDescription = stringResource(R.string.prepaid_clear_search))
                        }
                    }
                } else null
            )

            val results = candidates
            when {
                results == null -> LinearProgressIndicator(Modifier.fillMaxWidth())
                results.isEmpty() -> Text(
                    stringResource(if (query.isBlank()) R.string.prepaid_no_payments else R.string.prepaid_no_matches),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = Spacing.md)
                )
                else -> {
                    if (query.isBlank()) {
                        Text(
                            stringResource(R.string.prepaid_recent_payments),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = Spacing.sm)
                        )
                    }
                    LazyColumn(
                        modifier = Modifier.weight(1f, fill = false),
                        verticalArrangement = Arrangement.spacedBy(Spacing.xs)
                    ) {
                        items(results, key = { it.id }) { transaction ->
                            SpendlyCardV2(modifier = Modifier.fillMaxWidth(), onClick = { onSelect(transaction) }) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(Spacing.sm)
                                ) {
                                    BrandIcon(merchantName = transaction.merchantName, size = 32.dp, showBackground = true)
                                    Column(Modifier.weight(1f)) {
                                        Text(
                                            transaction.merchantName,
                                            style = MaterialTheme.typography.titleSmall,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            formatPrepaidDate(transaction.dateTime.toLocalDate()),
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            style = MaterialTheme.typography.bodySmall
                                        )
                                    }
                                    Text(
                                        CurrencyFormatter.formatCurrency(transaction.amount, transaction.currency),
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.Medium
                                    )
                                }
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(Spacing.sm))
        }
    }
}
