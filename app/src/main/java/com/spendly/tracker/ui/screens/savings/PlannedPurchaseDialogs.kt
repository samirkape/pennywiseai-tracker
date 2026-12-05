package com.spendly.tracker.ui.screens.savings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.spendly.tracker.R
import com.spendly.tracker.data.database.entity.TransactionEntity
import com.spendly.tracker.data.repository.PurchasePlanner
import com.spendly.tracker.domain.usecase.PlannedPurchase
import com.spendly.tracker.domain.usecase.PlannedPurchaseCategory
import com.spendly.tracker.domain.usecase.PurchaseFundingSource
import com.spendly.tracker.ui.components.cards.SpendlyCardV2
import com.spendly.tracker.ui.theme.Spacing
import com.spendly.tracker.utils.CurrencyFormatter
import kotlinx.coroutines.flow.Flow
import java.math.BigDecimal
import java.text.DecimalFormatSymbols
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Currency

@Composable
internal fun PurchaseFundingDialog(
    state: PlannedPurchasesState,
    busy: Boolean,
    onDismiss: () -> Unit,
    onSave: (Int, BigDecimal) -> Unit,
) {
    val planner = state.planner
    val rate = planner?.currentProtectedRate ?: state.suggestedRate
    var percentText by rememberSaveable { mutableStateOf(rate?.toString().orEmpty()) }
    var fundsText by rememberSaveable { mutableStateOf(planner?.funding?.openingFunds?.toPlainString() ?: "0") }
    val percent = percentText.toIntOrNull()?.takeIf { it in 0..100 }
    val funds = purchaseMoney(fundsText, state.currency)?.takeIf { it.signum() >= 0 }
    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        title = { Text(stringResource(if (planner == null) R.string.planned_purchases_setup else R.string.planned_purchases_edit_setup)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                PlannerCaption(stringResource(R.string.planned_purchases_setup_description))
                OutlinedTextField(
                    modifier = Modifier.fillMaxWidth(),
                    value = percentText,
                    onValueChange = { if (it.length <= 3 && it.all(Char::isDigit)) percentText = it },
                    label = { Text(stringResource(R.string.planned_purchases_protected_label)) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    isError = percentText.isNotEmpty() && percent == null,
                )
                if (planner == null && state.suggestedRate != null) {
                    PlannerCaption(stringResource(R.string.planned_purchases_suggested_goal, purchaseRate(state.suggestedRate.toBigDecimal())))
                }
                OutlinedTextField(
                    modifier = Modifier.fillMaxWidth(),
                    value = fundsText,
                    onValueChange = { if (it.length <= 24) fundsText = it },
                    label = { Text(stringResource(R.string.planned_purchases_opening_funds, state.currency)) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    isError = fundsText.isNotEmpty() && funds == null,
                )
                PlannerCaption(stringResource(R.string.planned_purchases_opening_hint))
            }
        },
        confirmButton = {
            TextButton(
                enabled = !busy && percent != null && (funds != null || fundsText.isBlank()),
                onClick = { if (percent != null) onSave(percent, funds ?: BigDecimal.ZERO) },
            ) { Text(stringResource(R.string.planned_purchases_save)) }
        },
        dismissButton = { TextButton(enabled = !busy, onClick = onDismiss) { Text(stringResource(R.string.common_cancel)) } },
    )
}

@Composable
internal fun PurchaseEditor(
    planner: PurchasePlanner,
    purchase: PlannedPurchase?,
    busy: Boolean,
    onDismiss: () -> Unit,
    onSave: (PlannedPurchase) -> Unit,
    onRecord: (String) -> Unit,
    onLink: (String) -> Unit,
    onSkip: (String) -> Unit,
    snackbarHost: @Composable () -> Unit,
) {
    var name by rememberSaveable(purchase?.id) { mutableStateOf(purchase?.name.orEmpty()) }
    var priceText by rememberSaveable(purchase?.id) { mutableStateOf(purchase?.price?.toPlainString().orEmpty()) }
    var neededByKey by rememberSaveable(purchase?.id) { mutableStateOf(purchase?.neededBy?.toString()) }
    var requiredByKey by rememberSaveable(purchase?.id) { mutableStateOf(purchase?.requiredBy?.toString()) }
    var categoryKey by rememberSaveable(purchase?.id) {
        mutableStateOf((purchase?.category ?: PlannedPurchaseCategory.OPTIONAL).name)
    }
    var fundingSourceKey by rememberSaveable(purchase?.id) {
        mutableStateOf((purchase?.fundingSource ?: PurchaseFundingSource.SET_ASIDE).name)
    }
    var plannedForKey by rememberSaveable(purchase?.id) { mutableStateOf(purchase?.plannedFor?.toString()) }
    var pickingDeadline by rememberSaveable { mutableStateOf(false) }
    var pickingPlan by remember { mutableStateOf(false) }
    val category = PlannedPurchaseCategory.valueOf(categoryKey)
    val fundingSource = PurchaseFundingSource.valueOf(fundingSourceKey)
    val availableMonths = remember(planner, fundingSource) { planner.availableMonths(fundingSource) }
    val essential = category == PlannedPurchaseCategory.ESSENTIAL
    val neededBy = neededByKey?.let(YearMonth::parse).takeUnless { essential }
    val requiredBy = requiredByKey?.let(LocalDate::parse).takeIf { essential }
    val plannedFor = plannedForKey?.let(YearMonth::parse)
    val requiredMonth = requiredBy?.let(YearMonth::from)
    val pinAfterDeadline = requiredMonth != null && plannedFor != null && plannedFor > requiredMonth
    val unavailableMonth = plannedFor != null && plannedFor !in availableMonths &&
        (plannedFor != purchase?.plannedFor || fundingSource != purchase?.fundingSource)
    val automaticMonthLabel = if (requiredBy == null) {
        R.string.planned_spend_use_forecast_date
    } else {
        R.string.planned_spend_use_required_date
    }
    val price = purchaseMoney(priceText, planner.currency)?.takeIf { it.signum() > 0 }
    val draft = price?.takeUnless { pinAfterDeadline || unavailableMonth }?.let {
        PlannedPurchase(
            purchase?.id.orEmpty(), name.trim(), it, neededBy, plannedFor,
            category = category, requiredBy = requiredBy, fundingSource = fundingSource,
        )
    }
    val canSave = draft != null && draft.name.isNotEmpty()

    SavingsForm(
        title = stringResource(if (purchase == null) R.string.planned_purchases_add else R.string.planned_purchases_edit),
        saveLabel = stringResource(R.string.planned_purchases_save),
        canSave = !busy && canSave,
        onBack = onDismiss,
        onSave = { if (draft != null) onSave(draft) },
        snackbarHost = snackbarHost,
    ) {
        OutlinedTextField(
            modifier = Modifier.fillMaxWidth(),
            value = name,
            onValueChange = { if (it.length <= 120) name = it },
            label = { Text(stringResource(R.string.planned_purchases_name)) },
            singleLine = true,
        )
        OutlinedTextField(
            modifier = Modifier.fillMaxWidth(),
            value = priceText,
            onValueChange = { if (it.length <= 24) priceText = it },
            label = { Text(stringResource(R.string.planned_purchases_price, planner.currency)) },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            singleLine = true,
            isError = priceText.isNotEmpty() && price == null,
        )
        if (draft != null) PurchasePreview(planner, draft)
        Column {
            PlannerCaption(stringResource(R.string.planned_purchases_category))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                PlannedPurchaseCategory.entries.forEach { option ->
                    FilterChip(
                        selected = category == option,
                        onClick = { categoryKey = option.name },
                        label = { Text(stringResource(purchaseCategoryLabel(option))) },
                    )
                }
            }
            if (essential) PlannerCaption(stringResource(R.string.planned_purchases_essential_hint))
        }
        Column {
            val label = if (essential) R.string.planned_purchases_required_by else R.string.planned_purchases_needed_by
            val noDate = if (essential) R.string.planned_purchases_no_required_date else R.string.planned_purchases_no_deadline
            val date = if (essential) requiredBy?.let(::purchaseDate) else neededBy?.let(::purchaseMonth)
            PlannerCaption(stringResource(label))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                OutlinedButton(onClick = { pickingDeadline = true }) {
                    Text(date ?: stringResource(noDate))
                }
                if (date != null) TextButton(onClick = {
                    if (essential) requiredByKey = null else neededByKey = null
                }) {
                    Text(stringResource(R.string.planned_purchases_clear_date))
                }
            }
        }
        Column {
            PlannerCaption(stringResource(R.string.planned_purchases_funding_source))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                PurchaseFundingSource.entries.forEach { option ->
                    FilterChip(
                        selected = fundingSource == option,
                        onClick = { fundingSourceKey = option.name },
                        label = { Text(stringResource(purchaseFundingLabel(option))) },
                    )
                }
            }
            PlannerCaption(stringResource(if (fundingSource == PurchaseFundingSource.SET_ASIDE) {
                R.string.planned_purchases_set_aside_hint
            } else {
                R.string.planned_purchases_monthly_spendable_hint
            }))
        }
        Column {
            PlannerCaption(stringResource(R.string.planned_spend_timing))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                Box {
                    TextButton(onClick = { pickingPlan = true }) {
                        Text(
                            if (plannedFor == null) {
                                stringResource(R.string.planned_spend_set_month)
                            } else {
                                stringResource(R.string.planned_purchases_pinned, purchaseMonth(plannedFor))
                            },
                        )
                    }
                    DropdownMenu(expanded = pickingPlan, onDismissRequest = { pickingPlan = false }) {
                        DropdownMenuItem(text = { Text(stringResource(automaticMonthLabel)) }, onClick = {
                            plannedForKey = null
                            pickingPlan = false
                        })
                        availableMonths.filter { requiredMonth == null || it <= requiredMonth }.forEach { month ->
                            DropdownMenuItem(text = { Text(purchaseMonth(month)) }, onClick = {
                                plannedForKey = month.toString()
                                pickingPlan = false
                            })
                        }
                    }
                }
                if (plannedFor != null) {
                    TextButton(onClick = { plannedForKey = null }) { Text(stringResource(automaticMonthLabel)) }
                }
            }
            if (pinAfterDeadline) {
                Text(stringResource(R.string.planned_purchases_after_required_date), color = MaterialTheme.colorScheme.error)
            } else if (unavailableMonth) {
                Text(stringResource(R.string.planned_purchases_source_month), color = MaterialTheme.colorScheme.error)
            }
        }
        if (purchase != null) {
            HorizontalDivider()
            TextButton(enabled = !busy, onClick = { onRecord(purchase.id) }) {
                Text(stringResource(R.string.planned_purchases_record))
            }
            TextButton(enabled = !busy, onClick = { onLink(purchase.id) }) {
                Text(stringResource(R.string.planned_purchases_link))
            }
            TextButton(enabled = !busy, onClick = { onSkip(purchase.id) }) {
                Text(stringResource(if (purchase.category == PlannedPurchaseCategory.ESSENTIAL) {
                    R.string.planned_purchases_no_longer_needed
                } else {
                    R.string.planned_purchases_skip
                }))
            }
        }
    }
    if (pickingDeadline) {
        PurchaseDeadlinePicker(requiredBy ?: neededBy?.atEndOfMonth(), essential, { pickingDeadline = false }) {
            if (essential) requiredByKey = it.toString() else neededByKey = YearMonth.from(it).toString()
            pickingDeadline = false
        }
    }
}

@Composable
private fun PurchasePreview(planner: PurchasePlanner, draft: PlannedPurchase) {
    val preview = remember(planner, draft) { planner.preview(draft) }
    val timing = preview.timings[draft.id]
    val rates = preview.rates(preview.months.filter { it.month == timing?.month })
    var detailsOpen by rememberSaveable { mutableStateOf(false) }
    SpendlyCardV2(modifier = Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
            Text(stringResource(R.string.planned_purchases_preview), style = MaterialTheme.typography.titleMedium)
            SpendPlanningStatus(planner, draft, preview, explainPace = true)
            if (rates != null || (draft.requiredBy != null && timing?.fundingMonth != null)) {
                TextButton(onClick = { detailsOpen = !detailsOpen }) {
                    Text(stringResource(
                        if (detailsOpen) R.string.planned_purchases_hide_forecast_details
                        else R.string.planned_purchases_forecast_details,
                    ))
                }
                if (detailsOpen) {
                    PurchaseScheduleNotes(planner, draft, preview)
                    if (draft.fundingSource == PurchaseFundingSource.MONTHLY_SPENDABLE && timing != null) {
                        val funding = preview.months.firstOrNull { it.month == (timing.fundingMonth ?: timing.month) }
                        funding?.remainingMonthlySpendable?.let { remaining ->
                            PlannerCaption(stringResource(
                                R.string.planned_purchases_monthly_room,
                                CurrencyFormatter.formatCurrency(remaining.max(BigDecimal.ZERO), planner.currency),
                                purchaseMonth(funding.month),
                            ))
                        }
                    }
                    if (rates != null) PurchaseRateValues(rates)
                }
            }
        }
    }
}

@Composable
internal fun ArchivedPurchaseDialog(
    planner: PurchasePlanner,
    purchase: PlannedPurchase,
    busy: Boolean,
    onDismiss: () -> Unit,
    onLink: (String) -> Unit,
    onReturn: (PlannedPurchase) -> Unit,
) {
    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        title = { Text(purchase.name) },
        text = {
            Column {
                PlannerCaption(stringResource(purchaseCategoryLabel(purchase.category)))
                PlannerCaption(stringResource(purchaseFundingLabel(purchase.fundingSource)))
                Text(purchaseStatus(planner, purchase))
                if (purchase.hasLink && purchase.id !in planner.recordedAmounts) {
                    TextButton(enabled = !busy, onClick = { onLink(purchase.id) }) {
                        Text(stringResource(R.string.planned_purchases_link))
                    }
                }
                TextButton(enabled = !busy, onClick = { onReturn(purchase) }) {
                    Text(stringResource(R.string.planned_purchases_return))
                }
            }
        },
        confirmButton = { TextButton(enabled = !busy, onClick = onDismiss) { Text(stringResource(R.string.planned_purchases_done)) } },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PurchaseDeadlinePicker(initial: LocalDate?, exactDate: Boolean, onDismiss: () -> Unit, onPick: (LocalDate) -> Unit) {
    val firstDate = if (exactDate) LocalDate.now() else YearMonth.now().atDay(1)
    val state = rememberDatePickerState(
        initialSelectedDateMillis = initial?.takeIf { it >= firstDate }?.toEpochDay()?.times(86_400_000L),
        selectableDates = object : SelectableDates {
            override fun isSelectableDate(utcTimeMillis: Long): Boolean =
                LocalDate.ofEpochDay(utcTimeMillis / 86_400_000L) >= firstDate
        },
    )
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(enabled = state.selectedDateMillis != null, onClick = {
                state.selectedDateMillis?.let { onPick(LocalDate.ofEpochDay(it / 86_400_000L)) }
            }) { Text(stringResource(R.string.common_ok)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.common_cancel)) } },
    ) {
        val title = if (exactDate) R.string.planned_purchases_pick_required_date else R.string.planned_purchases_pick_deadline
        DatePicker(state = state, title = { Text(stringResource(title), modifier = Modifier.padding(start = Spacing.md, top = Spacing.md)) })
    }
}

@Composable
internal fun PurchaseLinkDialog(
    currency: String,
    candidates: Flow<List<TransactionEntity>>,
    busy: Boolean,
    onDismiss: () -> Unit,
    onLink: (Long) -> Unit,
) {
    val transactions by candidates.collectAsStateWithLifecycle(initialValue = emptyList())
    var query by rememberSaveable { mutableStateOf("") }
    var selectedId by rememberSaveable { mutableStateOf<Long?>(null) }
    val matches = remember(transactions, query) {
        val filter = query.trim()
        transactions.filter { it.merchantName.contains(filter, ignoreCase = true) || it.amount.toPlainString().contains(filter) }
    }
    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        title = { Text(stringResource(R.string.planned_purchases_link)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                OutlinedTextField(
                    modifier = Modifier.fillMaxWidth(),
                    value = query,
                    onValueChange = { query = it },
                    label = { Text(stringResource(R.string.planned_purchases_link_search)) },
                    singleLine = true,
                )
                if (matches.isEmpty()) PlannerCaption(stringResource(R.string.planned_purchases_link_empty))
                val dateFormat = remember { DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM) }
                LazyColumn(modifier = Modifier.heightIn(max = 280.dp)) {
                    items(matches, key = { it.id }) { candidate ->
                        ListItem(
                            modifier = Modifier.clickable(enabled = !busy, role = Role.RadioButton) { selectedId = candidate.id },
                            leadingContent = { RadioButton(selected = selectedId == candidate.id, onClick = null) },
                            headlineContent = { Text(candidate.merchantName) },
                            supportingContent = {
                                Text("${CurrencyFormatter.formatCurrency(candidate.amount, currency)} · ${candidate.dateTime.format(dateFormat)}")
                            },
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(enabled = !busy && matches.any { it.id == selectedId }, onClick = { selectedId?.let(onLink) }) {
                Text(stringResource(R.string.planned_purchases_link_confirm))
            }
        },
        dismissButton = { TextButton(enabled = !busy, onClick = onDismiss) { Text(stringResource(R.string.common_cancel)) } },
    )
}

private fun purchaseMoney(text: String, currency: String): BigDecimal? {
    val decimalSeparator = DecimalFormatSymbols.getInstance().decimalSeparator
    val fractionDigits = runCatching { Currency.getInstance(currency).defaultFractionDigits }.getOrDefault(2)
    return text.trim().map { c -> c.digitToIntOrNull()?.digitToChar() ?: c }.joinToString("")
        .replace(decimalSeparator, '.')
        .takeIf { it.matches(Regex("[0-9]+(\\.[0-9]*)?|\\.[0-9]+")) }
        ?.toBigDecimalOrNull()
        ?.takeIf { it.stripTrailingZeros().scale() <= fractionDigits.coerceAtLeast(0) }
}
