package com.spendly.tracker.presentation.add

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.spendly.tracker.R
import com.spendly.tracker.presentation.prepaid.PrepaidCoverageFields
import com.spendly.tracker.presentation.prepaid.PrepaidCoveragePreview
import com.spendly.tracker.presentation.prepaid.PrepaidDateField
import com.spendly.tracker.presentation.categories.CategoryEditDialog
import com.spendly.tracker.ui.components.cards.SpendlyCardV2
import com.spendly.tracker.ui.theme.*
import com.spendly.tracker.utils.CurrencyFormatter
import java.math.BigDecimal

private val prepaidTopShape = RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp, bottomStart = 4.dp, bottomEnd = 4.dp)
private val prepaidBottomShape = RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp, bottomStart = 16.dp, bottomEnd = 16.dp)
private val prepaidMiddleShape = RoundedCornerShape(4.dp)
private val prepaidFullShape = RoundedCornerShape(16.dp)

@Composable
private fun prepaidFilledColors() = TextFieldDefaults.colors(
    focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
    focusedIndicatorColor = Color.Transparent,
    unfocusedIndicatorColor = Color.Transparent,
    focusedLabelColor = MaterialTheme.colorScheme.primary,
    unfocusedLabelColor = MaterialTheme.colorScheme.onSurfaceVariant
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PrepaidExpenseTabContent(
    viewModel: AddViewModel,
    onSave: (Long) -> Unit
) {
    val uiState by viewModel.prepaidExpenseUiState.collectAsStateWithLifecycle()
    val categories by viewModel.categories.collectAsState()

    var showCategoryMenu by remember { mutableStateOf(false) }
    var showCreateCategoryDialog by remember { mutableStateOf(false) }
    var showCurrencyMenu by remember { mutableStateOf(false) }

    Column(modifier = Modifier.fillMaxSize().imePadding()) {
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(Dimensions.Padding.content),
            verticalArrangement = Arrangement.spacedBy(Spacing.md)
        ) {
            uiState.error?.let { errorMessage ->
                SpendlyCardV2(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
                    contentPadding = 12.dp
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                        Icon(Icons.Default.Error, contentDescription = null, tint = MaterialTheme.colorScheme.onErrorContainer)
                        Text(
                            text = errorMessage,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer
                        )
                    }
                }
            }

            Text(stringResource(R.string.prepaid_payment), style = MaterialTheme.typography.titleMedium)

            // Amount row: currency + amount
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
                verticalAlignment = Alignment.Top
            ) {
                ExposedDropdownMenuBox(
                    expanded = showCurrencyMenu,
                    onExpandedChange = { showCurrencyMenu = it },
                    modifier = Modifier.width(130.dp)
                ) {
                    TextField(
                        value = uiState.currency,
                        textStyle = MaterialTheme.typography.bodyMedium,
                        onValueChange = {},
                        readOnly = true,
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = showCurrencyMenu) },
                        modifier = Modifier.menuAnchor(MenuAnchorType.PrimaryNotEditable),
                        singleLine = true,
                        shape = prepaidFullShape,
                        colors = prepaidFilledColors()
                    )
                    ExposedDropdownMenu(expanded = showCurrencyMenu, onDismissRequest = { showCurrencyMenu = false }) {
                        CurrencyFormatter.getSupportedCurrencies().forEach { currency ->
                            DropdownMenuItem(
                                text = { Text("${CurrencyFormatter.getCurrencySymbol(currency)} $currency") },
                                onClick = {
                                    viewModel.updatePrepaidCurrency(currency)
                                    showCurrencyMenu = false
                                }
                            )
                        }
                    }
                }

                TextField(
                    value = uiState.amount,
                    onValueChange = viewModel::updatePrepaidAmount,
                    label = { Text(stringResource(R.string.prepaid_amount)) },
                    textStyle = MaterialTheme.typography.headlineSmall.copy(fontFeatureSettings = "tnum"),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    isError = uiState.amountError != null,
                    supportingText = uiState.amountError?.let { { Text(it) } },
                    modifier = Modifier.weight(1f),
                    singleLine = true,
                    shape = prepaidFullShape,
                    colors = prepaidFilledColors()
                )
            }

            // Merchant + Category + Notes (connected group)
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(1.5.dp)
            ) {
                TextField(
                    value = uiState.merchantName,
                    onValueChange = viewModel::updatePrepaidMerchant,
                    label = { Text(stringResource(R.string.prepaid_merchant)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    shape = prepaidTopShape,
                    leadingIcon = { Icon(Icons.Default.Receipt, contentDescription = null) },
                    isError = uiState.merchantError != null,
                    supportingText = uiState.merchantError?.let { { Text(it) } },
                    colors = prepaidFilledColors()
                )

                ExposedDropdownMenuBox(
                    expanded = showCategoryMenu,
                    onExpandedChange = { showCategoryMenu = it },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    TextField(
                        value = uiState.category,
                        onValueChange = {},
                        label = { Text("Category") },
                        readOnly = true,
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .menuAnchor(MenuAnchorType.PrimaryNotEditable),
                        shape = prepaidMiddleShape,
                        leadingIcon = { Icon(Icons.Default.Category, contentDescription = null) },
                        trailingIcon = { Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = null) },
                        isError = uiState.categoryError != null,
                        supportingText = uiState.categoryError?.let { { Text(it) } },
                        colors = prepaidFilledColors()
                    )

                    ExposedDropdownMenu(expanded = showCategoryMenu, onDismissRequest = { showCategoryMenu = false }) {
                        categories.forEach { category ->
                            DropdownMenuItem(
                                text = { Text(category.name) },
                                onClick = {
                                    viewModel.updatePrepaidCategory(category.name)
                                    showCategoryMenu = false
                                }
                            )
                        }
                        if (categories.isNotEmpty()) HorizontalDivider()
                        DropdownMenuItem(
                            text = {
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp), tint = MaterialTheme.colorScheme.primary)
                                    Text("Create new category", color = MaterialTheme.colorScheme.primary)
                                }
                            },
                            onClick = {
                                showCategoryMenu = false
                                showCreateCategoryDialog = true
                            }
                        )
                    }
                }

                TextField(
                    value = uiState.notes,
                    onValueChange = viewModel::updatePrepaidNotes,
                    label = { Text("Notes (optional)") },
                    modifier = Modifier.fillMaxWidth(),
                    shape = prepaidBottomShape,
                    leadingIcon = { Icon(Icons.Default.Description, contentDescription = null) },
                    colors = prepaidFilledColors()
                )
            }

            PrepaidDateField(
                label = stringResource(R.string.prepaid_payment_date),
                date = uiState.paymentDate,
                onDateSelected = viewModel::updatePrepaidPaymentDate
            )
            HorizontalDivider()
            PrepaidCoverageFields(uiState.coverageInput, viewModel::updatePrepaidCoverage)
            uiState.coverageInput.coverage?.let { coverage ->
                PrepaidCoveragePreview(
                    coverage,
                    uiState.amount.toBigDecimalOrNull()?.takeIf { it > BigDecimal.ZERO },
                    uiState.currency
                )
            }
            Text(
                stringResource(R.string.prepaid_payment_note),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        Surface(color = MaterialTheme.colorScheme.surface) {
            Button(
                onClick = { viewModel.savePrepaidExpense(onSave) },
                enabled = uiState.isValid && !uiState.isLoading,
                modifier = Modifier.padding(horizontal = Dimensions.Padding.content, vertical = Spacing.sm)
                    .fillMaxWidth().heightIn(min = 48.dp)
            ) {
                if (uiState.isLoading) {
                    CircularProgressIndicator(modifier = Modifier.size(Dimensions.Icon.small), strokeWidth = 2.dp)
                } else {
                    Text(stringResource(R.string.prepaid_save))
                }
            }
        }
    }

    if (showCreateCategoryDialog) {
        CategoryEditDialog(
            category = null,
            onDismiss = { showCreateCategoryDialog = false },
            onSave = { name, color, isIncome, icon ->
                viewModel.createAndSelectPrepaidCategory(name, color, isIncome, icon)
                showCreateCategoryDialog = false
            }
        )
    }
}
