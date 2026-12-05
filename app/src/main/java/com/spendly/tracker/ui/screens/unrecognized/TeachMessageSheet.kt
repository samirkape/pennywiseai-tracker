package com.spendly.tracker.ui.screens.unrecognized

import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.spendly.parser.core.AmountFormat
import com.spendly.parser.core.MessageTemplate
import com.spendly.parser.core.TransactionType
import com.spendly.tracker.ui.components.cards.SpendlyCardV2
import com.spendly.tracker.ui.theme.Dimensions
import com.spendly.tracker.ui.theme.Spacing
import com.spendly.tracker.utils.CurrencyFormatter

/**
 * One sheet: the message, tappable, above the transaction it adds up to. The
 * card is the preview, and the Save button states the result, so what's saved
 * is what's on screen.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TeachMessageSheet(
    state: TeachState,
    templates: List<MessageTemplate>,
    autoAddOn: Boolean,
    onAutoAddChange: (Boolean) -> Unit,
    onTap: (Int) -> Unit,
    onSelectField: (TeachField) -> Unit,
    onSelectType: (TransactionType) -> Unit,
    onSelectCurrency: (String) -> Unit,
    onSelectFormat: (AmountFormat) -> Unit,
    onMerchantTyped: (String) -> Unit,
    onDeleteTemplate: (MessageTemplate) -> Unit,
    onSave: () -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = Dimensions.Padding.content)
                .padding(bottom = Spacing.xl),
            verticalArrangement = Arrangement.spacedBy(Spacing.md),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                Text("Teach this message", style = MaterialTheme.typography.titleLarge)
                Text(
                    state.sender,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            TappableMessage(state = state, onTap = onTap)

            FlowRow(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                TeachField.entries.forEach { field ->
                    FilterChip(
                        selected = state.active == field,
                        onClick = { onSelectField(field) },
                        label = { Text(field.label()) },
                    )
                }
            }

            Text(
                text = when (state.active) {
                    TeachField.AMOUNT -> "Tap the amount in the message."
                    TeachField.MERCHANT -> "Tap the merchant name, word by word."
                    TeachField.ACCOUNT -> "Tap the account or card number, if the message has one."
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            SuggestionPreview(state)

            Text("Direction", style = MaterialTheme.typography.titleSmall)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                listOf(
                    TransactionType.EXPENSE,
                    TransactionType.INCOME,
                    TransactionType.CREDIT,
                    TransactionType.TRANSFER,
                    TransactionType.INVESTMENT,
                ).forEach { type ->
                    FilterChip(
                        selected = state.type == type,
                        onClick = { onSelectType(type) },
                        label = { Text(type.name.lowercase().replaceFirstChar { it.uppercase() }) },
                    )
                }
            }

            OutlinedTextField(
                value = state.currency.orEmpty(),
                onValueChange = { onSelectCurrency(it.uppercase().filter { c -> c in 'A'..'Z' }.take(3)) },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                label = { Text("Currency") },
                supportingText = {
                    if ((state.currency?.length ?: 0) != 3) Text("Three-letter code, e.g. INR")
                },
                isError = (state.currency?.length ?: 0) != 3,
            )

            if (state.canChooseFormat) {
                Text("Decimal separator", style = MaterialTheme.typography.titleSmall)
                Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                    FilterChip(
                        selected = state.amountFormat == AmountFormat.DOT_DECIMAL,
                        onClick = { onSelectFormat(AmountFormat.DOT_DECIMAL) },
                        label = { Text("1,234.56") },
                    )
                    FilterChip(
                        selected = state.amountFormat == AmountFormat.COMMA_DECIMAL,
                        onClick = { onSelectFormat(AmountFormat.COMMA_DECIMAL) },
                        label = { Text("1.234,56") },
                    )
                }
            }

            if (state.merchant == null) {
                OutlinedTextField(
                    value = state.merchantTyped,
                    onValueChange = onMerchantTyped,
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    label = { Text("Merchant (optional)") },
                    supportingText = { Text("Use this when the message doesn't name who it was.") },
                )
            }

            if (state.cannotLearn) {
                Text(
                    "This message can't be taught as it is. Try tapping a different amount or merchant.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }

            if (templates.isNotEmpty()) {
                Text("Learned formats for this sender", style = MaterialTheme.typography.titleSmall)
                SpendlyCardV2(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                "Add messages from this sender automatically",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Text(
                                "Only new messages a learned format reads. A message with the exact same text as an earlier one still waits for you to tap Add.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Switch(checked = autoAddOn, onCheckedChange = onAutoAddChange)
                    }
                }
                templates.forEach { template ->
                    SpendlyCardV2(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    "${template.type.name.lowercase().replaceFirstChar { it.uppercase() }} · ${template.currency}",
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold,
                                )
                                Text(
                                    template.fixedMerchant ?: "Matches this sender's message shape",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            IconButton(onClick = { onDeleteTemplate(template) }) {
                                Icon(
                                    Icons.Default.Delete,
                                    contentDescription = "Delete learned format",
                                    tint = MaterialTheme.colorScheme.error,
                                )
                            }
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TextButton(onClick = onDismiss, modifier = Modifier.weight(1f)) { Text("Cancel") }
                Button(
                    onClick = onSave,
                    modifier = Modifier.weight(1f),
                    enabled = state.missing == null && state.currency?.length == 3,
                ) {
                    Text("Save and add")
                }
            }
        }
    }
}

@Composable
private fun TappableMessage(state: TeachState, onTap: (Int) -> Unit) {
    var layout by remember(state.body) { mutableStateOf<TextLayoutResult?>(null) }
    val amountColor = MaterialTheme.colorScheme.primaryContainer
    val merchantColor = MaterialTheme.colorScheme.secondaryContainer
    val accountColor = MaterialTheme.colorScheme.tertiaryContainer

    val text = remember(state.body, state.amount, state.merchant, state.account, amountColor, merchantColor, accountColor) {
        buildAnnotatedString {
            append(state.body)
            fun highlight(range: IntRange?, color: Color) {
                if (range == null) return
                val start = range.first.coerceIn(0, state.body.length)
                val end = (range.last + 1).coerceIn(start, state.body.length)
                if (start < end) addStyle(SpanStyle(background = color), start, end)
            }
            highlight(state.amount, amountColor)
            highlight(state.merchant, merchantColor)
            highlight(state.account, accountColor)
        }
    }

    SpendlyCardV2(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium,
            onTextLayout = { layout = it },
            modifier = Modifier
                .fillMaxWidth()
                .pointerInput(state.spans) {
                    detectTapGestures { offset ->
                        layout?.let { onTap(it.getOffsetForPosition(offset)) }
                    }
                },
        )
    }
}

@Composable
private fun SuggestionPreview(state: TeachState) {
    SpendlyCardV2(modifier = Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
            Text(
                "This will be added as",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                state.amountValue?.let { CurrencyFormatter.formatCurrency(it, state.currency.orEmpty()) }
                    ?: "Amount not chosen",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
            )
            Text(
                listOfNotNull(
                    state.type?.name?.lowercase()?.replaceFirstChar { it.uppercase() },
                    state.merchantName.takeIf { it.isNotBlank() },
                    state.accountDigits?.let { "••$it" },
                ).joinToString(" · ").ifBlank { "Direction not chosen" },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            state.amountSource?.let {
                Text(
                    "Amount in message: $it",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

private fun TeachField.label(): String = when (this) {
    TeachField.AMOUNT -> "Amount"
    TeachField.MERCHANT -> "Merchant"
    TeachField.ACCOUNT -> "Account"
}
