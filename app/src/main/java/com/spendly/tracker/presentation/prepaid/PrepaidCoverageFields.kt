package com.spendly.tracker.presentation.prepaid

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CalendarToday
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.spendly.tracker.R
import com.spendly.tracker.data.database.entity.PrepaidExpenseEntity
import com.spendly.tracker.data.database.entity.PrepaidExpenseStatus
import com.spendly.tracker.domain.model.PrepaidCoverage
import com.spendly.tracker.domain.model.coverage
import com.spendly.tracker.ui.components.BrandIcon
import com.spendly.tracker.ui.components.cards.SpendlyCardV2
import com.spendly.tracker.ui.theme.Dimensions
import com.spendly.tracker.ui.theme.Spacing
import com.spendly.tracker.utils.CurrencyFormatter
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.time.temporal.ChronoUnit

internal data class PrepaidCoverageInput(
    val start: LocalDate = LocalDate.now(),
    val months: String = PrepaidCoverage.DEFAULT_MONTHS.toString(),
    val end: LocalDate? = null,
    val useEndDate: Boolean = false
) {
    val coverage: PrepaidCoverage?
        get() = if (useEndDate) {
            end?.let { PrepaidCoverage(start, it) }?.takeIf { it.isValid }
        } else {
            months.toIntOrNull()
                ?.takeIf { it in 1..PrepaidCoverage.MAX_MONTHS }
                ?.let { PrepaidCoverage.forMonths(start, it) }
        }
}

internal fun PrepaidExpenseEntity.renewalMonths(): String {
    val months = if (exactCoverage) coverage.durationMonths.setScale(0, RoundingMode.HALF_UP).toInt()
    else totalMonths
    return months.coerceIn(1, PrepaidCoverage.MAX_MONTHS).toString()
}

internal fun PrepaidExpenseEntity.renewalInput(paymentDate: LocalDate): PrepaidCoverageInput {
    val start = if (status == PrepaidExpenseStatus.CANCELLED || status == PrepaidExpenseStatus.REFUNDED) paymentDate
    else maxOf(endDate.plusDays(1), paymentDate)
    val months = renewalMonths()
    val staysWholeMonths = !exactCoverage || coverage.durationMonths.stripTrailingZeros().scale() <= 0
    if (staysWholeMonths) return PrepaidCoverageInput(start = start, months = months)

    val lastAllowedDay = PrepaidCoverage.forMonths(start, PrepaidCoverage.MAX_MONTHS).end
    val end = start.plusDays(ChronoUnit.DAYS.between(startDate, endDate)).coerceAtMost(lastAllowedDay)
    return PrepaidCoverageInput(start = start, months = months, end = end, useEndDate = true)
}

internal fun formatPrepaidDate(date: LocalDate): String =
    date.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM))

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun PrepaidCoverageFields(input: PrepaidCoverageInput, onChange: (PrepaidCoverageInput) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
        Text(stringResource(R.string.prepaid_coverage), style = MaterialTheme.typography.titleMedium)
        PrepaidDateField(
            label = stringResource(R.string.prepaid_start),
            date = input.start,
            onDateSelected = { onChange(input.copy(start = it)) }
        )
        Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
            FilterChip(
                selected = !input.useEndDate,
                onClick = { onChange(input.copy(useEndDate = false)) },
                label = { Text(stringResource(R.string.prepaid_months)) }
            )
            FilterChip(
                selected = input.useEndDate,
                onClick = {
                    onChange(input.copy(useEndDate = true, end = input.end ?: input.coverage?.end))
                },
                label = { Text(stringResource(R.string.prepaid_exact_dates)) }
            )
        }
        if (input.useEndDate) {
            PrepaidDateField(
                label = stringResource(R.string.prepaid_end),
                date = input.end,
                initialDate = input.end ?: input.start,
                onDateSelected = { onChange(input.copy(end = it)) }
            )
            val end = input.end
            if (end != null && input.coverage == null) {
                Text(
                    if (end < input.start) stringResource(R.string.prepaid_end_before_start)
                    else stringResource(R.string.prepaid_invalid_dates, PrepaidCoverage.MAX_MONTHS),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
            }
        } else {
            OutlinedTextField(
                value = input.months,
                onValueChange = { value ->
                    if (value.length <= 3 && value.all { it in '0'..'9' }) onChange(input.copy(months = value))
                },
                modifier = Modifier.fillMaxWidth(),
                label = { Text(stringResource(R.string.prepaid_duration_months)) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                isError = input.months.isNotEmpty() && input.coverage == null,
                supportingText = if (input.months.isNotEmpty() && input.coverage == null) {
                    { Text(stringResource(R.string.prepaid_invalid_months, PrepaidCoverage.MAX_MONTHS)) }
                } else null,
                singleLine = true
            )
            FlowRow(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                listOf(1, 3, 6, 12, 24).forEach { months ->
                    FilterChip(
                        selected = input.months.toIntOrNull() == months,
                        onClick = { onChange(input.copy(months = months.toString())) },
                        label = { Text(months.toString()) }
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun PrepaidDateField(
    label: String,
    date: LocalDate?,
    onDateSelected: (LocalDate) -> Unit,
    initialDate: LocalDate = date ?: LocalDate.now()
) {
    var showPicker by rememberSaveable { mutableStateOf(false) }
    Surface(
        onClick = { showPicker = true },
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        Row(
            modifier = Modifier.padding(Spacing.md),
            horizontalArrangement = Arrangement.spacedBy(Spacing.md),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(Icons.Outlined.CalendarToday, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            Column {
                Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(date?.let(::formatPrepaidDate) ?: stringResource(R.string.prepaid_pick_end))
            }
        }
    }

    if (showPicker) {
        val pickerState = rememberDatePickerState(
            initialSelectedDateMillis = initialDate.atStartOfDay().toInstant(ZoneOffset.UTC).toEpochMilli()
        )
        DatePickerDialog(
            onDismissRequest = { showPicker = false },
            confirmButton = {
                TextButton(
                    enabled = pickerState.selectedDateMillis != null,
                    onClick = {
                        pickerState.selectedDateMillis?.let {
                            onDateSelected(Instant.ofEpochMilli(it).atOffset(ZoneOffset.UTC).toLocalDate())
                        }
                        showPicker = false
                    }
                ) { Text(stringResource(R.string.prepaid_done)) }
            },
            dismissButton = {
                TextButton(onClick = { showPicker = false }) { Text(stringResource(R.string.prepaid_dismiss)) }
            }
        ) { DatePicker(pickerState) }
    }
}

@Composable
internal fun PrepaidCoveragePreview(
    coverage: PrepaidCoverage,
    amount: BigDecimal?,
    currency: String,
    monthlyEquivalent: BigDecimal? = amount?.let(coverage::monthlyEquivalent)
) {
    SpendlyCardV2(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)
    ) {
        val colors = MaterialTheme.colorScheme
        Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
            if (monthlyEquivalent != null) {
                Text(
                    stringResource(R.string.prepaid_monthly_equivalent),
                    style = MaterialTheme.typography.labelLarge,
                    color = colors.onSecondaryContainer
                )
                Text(
                    stringResource(R.string.prepaid_monthly_rate, CurrencyFormatter.formatCurrency(monthlyEquivalent, currency)),
                    style = MaterialTheme.typography.headlineSmall,
                    color = colors.onSecondaryContainer
                )
            }
            Text(
                stringResource(R.string.prepaid_date_range, formatPrepaidDate(coverage.start), formatPrepaidDate(coverage.end)),
                style = MaterialTheme.typography.bodyMedium,
                color = colors.onSecondaryContainer
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun PrepaidSetupSheet(
    title: String,
    merchant: String,
    amount: BigDecimal,
    currency: String,
    initial: PrepaidCoverageInput,
    onDismiss: () -> Unit,
    onSave: (PrepaidCoverage) -> Unit,
    isSaving: Boolean,
    paymentDate: LocalDate? = null,
    existingMonthlyEquivalent: BigDecimal? = null,
    onChangePayment: (() -> Unit)? = null,
    error: String? = null
) {
    var start by rememberSaveable { mutableStateOf(initial.start.toEpochDay()) }
    var months by rememberSaveable { mutableStateOf(initial.months) }
    var end by rememberSaveable { mutableStateOf(initial.end?.toEpochDay()) }
    var useEndDate by rememberSaveable { mutableStateOf(initial.useEndDate) }
    val input = PrepaidCoverageInput(LocalDate.ofEpochDay(start), months, end?.let(LocalDate::ofEpochDay), useEndDate)
    val coverage = input.coverage
    ModalBottomSheet(
        onDismissRequest = { if (!isSaving) onDismiss() },
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ) {
        Column(Modifier.fillMaxWidth().padding(horizontal = Dimensions.Padding.content)) {
            Column(
                Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(Spacing.md)
            ) {
                Text(title, style = MaterialTheme.typography.headlineSmall)
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(Spacing.md)
                ) {
                    BrandIcon(merchantName = merchant, size = 40.dp, showBackground = true)
                    Column(Modifier.weight(1f)) {
                        Text(merchant, style = MaterialTheme.typography.titleMedium)
                        paymentDate?.let {
                            Text(
                                stringResource(R.string.prepaid_payment_on, formatPrepaidDate(it)),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Text(CurrencyFormatter.formatCurrency(amount, currency), style = MaterialTheme.typography.titleMedium)
                }
                if (onChangePayment != null) {
                    TextButton(onClick = onChangePayment, enabled = !isSaving) {
                        Text(stringResource(R.string.prepaid_change_payment))
                    }
                }
                PrepaidCoverageFields(input) {
                    start = it.start.toEpochDay()
                    months = it.months
                    end = it.end?.toEpochDay()
                    useEndDate = it.useEndDate
                }
                coverage?.let { range ->
                    PrepaidCoveragePreview(
                        range,
                        amount,
                        currency,
                        if (range == initial.coverage) existingMonthlyEquivalent ?: range.monthlyEquivalent(amount)
                        else range.monthlyEquivalent(amount)
                    )
                }
                if (paymentDate != null) {
                    Text(
                        stringResource(R.string.prepaid_payment_note),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                error?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error) }
                Spacer(Modifier.height(Spacing.xs))
            }
            Button(
                onClick = { coverage?.let(onSave) },
                enabled = coverage != null && !isSaving,
                modifier = Modifier.fillMaxWidth().padding(vertical = Spacing.sm).heightIn(min = 48.dp)
            ) {
                Text(stringResource(if (paymentDate == null) R.string.prepaid_save_coverage else R.string.prepaid_save))
            }
        }
    }
}
