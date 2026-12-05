package com.spendly.tracker.ui.screens.analytics

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedButton
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Slider
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import com.spendly.tracker.R
import com.spendly.tracker.ui.components.cards.SpendlyCardV2
import com.spendly.tracker.ui.theme.Spacing
import com.spendly.tracker.utils.CurrencyFormatter
import com.spendly.tracker.utils.DateRangeUtils
import java.math.BigDecimal
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.TextStyle as DateTextStyle
import java.util.Locale
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.roundToInt

private const val CUSTOM_MIN_MONTHS = 2
private const val CUSTOM_MAX_MONTHS = 24
private const val MAX_BARS_WITH_VALUE_LABELS = 8

@Composable
fun SavingsRateCard(
    summary: SavingsRateSummary,
    onWindowSelected: (Int) -> Unit,
    customMonths: Int,
    onCustomMonthsChanged: (Int) -> Unit,
    onRangeSelected: (start: YearMonth, end: YearMonth?) -> Unit,
    projection: SavingsProjection?,
    projectionHorizon: Int,
    onProjectionHorizonSelected: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    var periodMenuOpen by remember { mutableStateOf(false) }
    var customPeriodOpen by rememberSaveable { mutableStateOf(false) }
    val range = summary.customRange
    var selectedMonthKey by rememberSaveable(summary.windowMonths, range?.startMonth, range?.endMonth) {
        mutableStateOf<String?>(null)
    }
    var monthMenuOpen by remember { mutableStateOf(false) }
    var monthDetailsOpen by rememberSaveable(selectedMonthKey) { mutableStateOf(false) }
    val selectedIndex = summary.months.indexOfFirst { it.month.toString() == selectedMonthKey }
    val selected = summary.months.getOrNull(selectedIndex)

    Column(modifier, verticalArrangement = Arrangement.spacedBy(Spacing.md)) {
        SpendlyCardV2(modifier = Modifier.fillMaxWidth()) {
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    stringResource(R.string.savings_reporting_period),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.align(Alignment.CenterVertically),
                )
                Box(Modifier.align(Alignment.CenterVertically)) {
                    TextButton(
                        onClick = { periodMenuOpen = true },
                        modifier = Modifier.heightIn(min = 48.dp),
                        contentPadding = PaddingValues(horizontal = Spacing.xs),
                    ) {
                        Text(savingsPeriodLabel(summary), modifier = Modifier.weight(1f, fill = false))
                        Icon(
                            Icons.Default.ExpandMore,
                            contentDescription = stringResource(R.string.savings_period_choose),
                            modifier = Modifier.size(18.dp),
                        )
                    }
                    DropdownMenu(
                        expanded = periodMenuOpen,
                        onDismissRequest = { periodMenuOpen = false },
                    ) {
                        SAVINGS_RATE_WINDOW_OPTIONS.forEach { months ->
                            SavingsPeriodOption(
                                label = stringResource(R.string.savings_preview_last_months, months),
                                isCurrent = range == null && summary.windowMonths == months,
                                onSelect = {
                                    periodMenuOpen = false
                                    onWindowSelected(months)
                                },
                            )
                        }
                        SavingsPeriodOption(
                            label = stringResource(R.string.savings_period_custom_title),
                            isCurrent = range != null || summary.windowMonths !in SAVINGS_RATE_WINDOW_OPTIONS,
                            onSelect = {
                                periodMenuOpen = false
                                customPeriodOpen = true
                            },
                        )
                    }
                }
            }
            SavingsHeadline(summary)
            if (!summary.hasData) {
                Spacer(Modifier.height(Spacing.sm))
                Text(
                    stringResource(R.string.savings_rate_empty),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else if (summary.months.any { it.ratePercent == null }) {
                Spacer(Modifier.height(Spacing.sm))
                Text(
                    stringResource(R.string.savings_rate_income_months_only),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        if (summary.months.isNotEmpty()) {
            SpendlyCardV2(modifier = Modifier.fillMaxWidth()) {
                val average = summary.averagePercent
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalArrangement = Arrangement.spacedBy(Spacing.xs),
                ) {
                    Text(
                        stringResource(R.string.savings_rate_monthly),
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.align(Alignment.CenterVertically),
                    )
                    if (average != null) {
                        SavingsOverallLegend(average, Modifier.align(Alignment.CenterVertically))
                    }
                }
                val showMonthButton = summary.months.size > 12
                val chooseMonthLabel = stringResource(R.string.savings_rate_view_months)
                Box {
                    if (summary.hasData) {
                        val chartLabel = stringResource(R.string.savings_rate_chart_label)
                        SavingsRateChart(
                            modifier = Modifier
                                .semantics {
                                    contentDescription = chartLabel
                                    onClick(label = chooseMonthLabel) {
                                        monthMenuOpen = true
                                        true
                                    }
                                }
                                .onKeyEvent { event ->
                                    val openMonths = event.type == KeyEventType.KeyUp &&
                                        event.key in listOf(Key.Enter, Key.DirectionCenter)
                                    if (openMonths) monthMenuOpen = true
                                    openMonths
                                }
                                .focusable(),
                            months = summary.months,
                            averagePercent = average,
                            selectedIndex = selectedIndex.takeIf { it >= 0 },
                            onSelect = { index ->
                                selectedMonthKey = summary.months[index].month.toString().takeUnless { it == selectedMonthKey }
                            },
                        )
                    } else {
                        TextButton(onClick = { monthMenuOpen = true }) { Text(chooseMonthLabel) }
                    }
                    DropdownMenu(
                        expanded = monthMenuOpen,
                        onDismissRequest = { monthMenuOpen = false },
                        modifier = Modifier.heightIn(max = 360.dp),
                    ) {
                        summary.months.asReversed().forEach { month ->
                            DropdownMenuItem(
                                text = { Text(savingsMonthLabel(month)) },
                                onClick = {
                                    selectedMonthKey = month.month.toString()
                                    monthMenuOpen = false
                                },
                            )
                        }
                    }
                }

                if (summary.hasData && showMonthButton) {
                    TextButton(onClick = { monthMenuOpen = true }) { Text(chooseMonthLabel) }
                } else if (summary.hasData && selected == null) {
                    Text(
                        stringResource(R.string.savings_rate_chart_hint),
                        modifier = Modifier.padding(top = Spacing.xs),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (selected != null) {
                    Spacer(Modifier.height(Spacing.xs))
                    SavingsMonthSummary(selected, onClick = { monthDetailsOpen = true })
                }
            }
        }

        SpendlyCardV2(modifier = Modifier.fillMaxWidth()) {
            SavingsProjectionFooter(
                projection = projection,
                horizon = projectionHorizon,
                currency = summary.currency,
                onHorizonSelected = onProjectionHorizonSelected,
            )
        }
    }

    if (monthDetailsOpen && selected != null) {
        SavingsMonthDetailsSheet(summary, selected) { monthDetailsOpen = false }
    }

    if (customPeriodOpen) {
        SavingsCustomPeriodDialog(
            summary = summary,
            customMonths = customMonths,
            onDismiss = { customPeriodOpen = false },
            onWindowSelected = onWindowSelected,
            onCustomMonthsChanged = onCustomMonthsChanged,
            onRangeSelected = onRangeSelected,
        )
    }
}

@Composable
private fun SavingsOverallLegend(rate: Float, modifier: Modifier = Modifier) {
    val lineColor = MaterialTheme.colorScheme.tertiary
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
    ) {
        Canvas(Modifier.size(width = 14.dp, height = 2.dp)) {
            drawLine(
                color = lineColor,
                start = Offset(0f, size.height / 2f),
                end = Offset(size.width, size.height / 2f),
                strokeWidth = size.height,
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 4f), 0f),
            )
        }
        Text(
            stringResource(R.string.savings_rate_overall_value, rate.roundToInt()),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun SavingsMonthSummary(month: MonthlySavingsRate, onClick: () -> Unit) {
    val compactPeriod = if (month.isCalendarMonth()) {
        formatMonthYear(month.month)
    } else {
        DateRangeUtils.formatDateRange(month.start, month.end)
    }
    val rate = month.ratePercent
    val detailsLabel = stringResource(R.string.savings_rate_month_details)
    Row(
        modifier = Modifier.fillMaxWidth()
            .heightIn(min = 48.dp)
            .semantics { liveRegion = LiveRegionMode.Polite }
            .clickable(role = Role.Button, onClickLabel = detailsLabel, onClick = onClick)
            .padding(vertical = Spacing.xs),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
    ) {
        Column(Modifier.weight(1f)) {
            Text(compactPeriod, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
            if (month.isCurrent) {
                Text(
                    stringResource(R.string.savings_rate_in_progress_short),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Text(
            text = when {
                rate == null -> stringResource(R.string.savings_history_no_income)
                rate < 0f -> stringResource(R.string.savings_history_overspent, abs(rate.roundToInt()))
                else -> stringResource(R.string.savings_history_rate, rate.roundToInt())
            },
            modifier = Modifier.weight(1f),
            textAlign = TextAlign.End,
            style = MaterialTheme.typography.labelLarge,
            color = rateColor(rate),
        )
        Icon(
            Icons.AutoMirrored.Filled.KeyboardArrowRight,
            contentDescription = null,
            modifier = Modifier.size(18.dp),
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SavingsMonthDetailsSheet(
    summary: SavingsRateSummary,
    month: MonthlySavingsRate,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(
            modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(Spacing.md),
            verticalArrangement = Arrangement.spacedBy(Spacing.sm),
        ) {
            Text(savingsMonthLabel(month), style = MaterialTheme.typography.titleLarge)
            if (!month.isCalendarMonth()) {
                Text(
                    DateRangeUtils.formatDateRange(month.start, month.end),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            SavingsHeadline(summary, month)
        }
    }
}

private fun MonthlySavingsRate.isCalendarMonth(): Boolean =
    start == month.atDay(1) && end == month.atEndOfMonth()

@Composable
private fun SavingsPeriodOption(label: String, isCurrent: Boolean, onSelect: () -> Unit) {
    DropdownMenuItem(
        text = { Text(label) },
        onClick = onSelect,
        modifier = Modifier.semantics { selected = isCurrent },
        trailingIcon = if (isCurrent) { { Icon(Icons.Default.Check, contentDescription = null) } } else null,
    )
}

@Composable
internal fun savingsPeriodLabel(summary: SavingsRateSummary): String {
    val range = summary.customRange
    return if (range != null) {
        val start = summary.months.firstOrNull()?.month ?: range.startMonth
        val end = summary.months.lastOrNull()?.month ?: range.resolvedEnd()
        val startLabel = if (start.year == end.year) {
            start.month.getDisplayName(DateTextStyle.SHORT, Locale.getDefault())
        } else {
            formatMonthYear(start)
        }
        stringResource(R.string.savings_rate_period_dates, startLabel, formatMonthYear(end))
    } else {
        stringResource(R.string.savings_preview_last_months, summary.windowMonths)
    }
}

@Composable
private fun savingsMonthLabel(month: MonthlySavingsRate): String {
    val label = formatMonthYear(month.month)
    return if (month.isCurrent) stringResource(R.string.savings_rate_in_progress, label) else label
}

@Composable
private fun SavingsCustomPeriodDialog(
    summary: SavingsRateSummary,
    customMonths: Int,
    onDismiss: () -> Unit,
    onWindowSelected: (Int) -> Unit,
    onCustomMonthsChanged: (Int) -> Unit,
    onRangeSelected: (YearMonth, YearMonth?) -> Unit,
) {
    val range = summary.customRange
    val now = YearMonth.now()
    var useDates by rememberSaveable {
        mutableStateOf(range != null || summary.windowMonths in SAVINGS_RATE_WINDOW_OPTIONS)
    }
    var months by rememberSaveable {
        mutableIntStateOf(customMonths.coerceIn(CUSTOM_MIN_MONTHS, CUSTOM_MAX_MONTHS))
    }
    var startKey by rememberSaveable {
        mutableStateOf((range?.startMonth ?: now.minusMonths(summary.windowMonths.toLong() - 1)).toString())
    }
    var endKey by rememberSaveable { mutableStateOf(range?.endMonth?.toString()) }
    var pickingEdge by rememberSaveable { mutableStateOf<RangeEdge?>(null) }
    val start = YearMonth.parse(startKey)
    val end = endKey?.let(YearMonth::parse)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.savings_period_custom_title)) },
        text = {
            Column(
                Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(Spacing.sm),
            ) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                    FilterChip(
                        selected = !useDates,
                        onClick = { useDates = false },
                        label = { Text(stringResource(R.string.savings_period_custom_months)) },
                    )
                    FilterChip(
                        selected = useDates,
                        onClick = { useDates = true },
                        label = { Text(stringResource(R.string.savings_period_custom_dates)) },
                    )
                }
                if (useDates) {
                    OutlinedButton(onClick = { pickingEdge = RangeEdge.START }) {
                        Text(stringResource(R.string.savings_rate_from, formatMonthYear(start)))
                    }
                    OutlinedButton(onClick = { pickingEdge = RangeEdge.END }) {
                        Text(stringResource(
                            R.string.savings_rate_to,
                            end?.let(::formatMonthYear) ?: stringResource(R.string.savings_rate_now),
                        ))
                    }
                } else {
                    Text(stringResource(R.string.savings_preview_last_months, months))
                    Slider(
                        value = months.toFloat(),
                        onValueChange = { months = it.roundToInt() },
                        valueRange = CUSTOM_MIN_MONTHS.toFloat()..CUSTOM_MAX_MONTHS.toFloat(),
                        steps = CUSTOM_MAX_MONTHS - CUSTOM_MIN_MONTHS - 1,
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                if (useDates) {
                    onRangeSelected(start, end)
                } else {
                    onCustomMonthsChanged(months)
                    onWindowSelected(months)
                }
                onDismiss()
            }) { Text(stringResource(R.string.savings_period_apply)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.common_cancel)) }
        },
    )
    pickingEdge?.let { edge ->
        SavingsDatePickerDialog(
            edge = edge,
            initial = if (edge == RangeEdge.START) start.atDay(1) else end?.atDay(1),
            onDismiss = { pickingEdge = null },
            onNow = {
                endKey = null
                pickingEdge = null
            },
            onConfirm = { date ->
                val picked = YearMonth.from(date)
                when (edge) {
                    RangeEdge.START -> {
                        val newStart = picked.coerceAtMost(now.minusMonths(1))
                        startKey = newStart.toString()
                        endKey = end?.takeIf { it > newStart }?.toString()
                    }
                    RangeEdge.END -> {
                        endKey = picked.takeIf { it < now }?.toString()
                        if (picked < now) startKey = minOf(start, picked.minusMonths(1)).toString()
                    }
                }
                pickingEdge = null
            },
        )
    }
}

@Composable
private fun SavingsProjectionFooter(
    projection: SavingsProjection?,
    horizon: Int,
    currency: String,
    onHorizonSelected: (Int) -> Unit,
) {
    var detailsOpen by rememberSaveable { mutableStateOf(false) }
    val detailsState = stringResource(
        if (detailsOpen) R.string.savings_estimate_details_expanded else R.string.savings_estimate_details_collapsed,
    )
    val percent = projection?.projectedPercent
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
        Row(
            modifier = Modifier.fillMaxWidth()
                .heightIn(min = 48.dp)
                .semantics { stateDescription = detailsState }
                .clickable(role = Role.Button) { detailsOpen = !detailsOpen },
            horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.savings_estimated_savings),
                    style = MaterialTheme.typography.titleMedium,
                )
                Text(
                    text = stringResource(R.string.savings_rate_estimate_horizon, horizon),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Icon(
                imageVector = if (detailsOpen) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        if (percent == null) {
            Text(
                text = stringResource(R.string.savings_rate_projection_empty),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            Text(
                text = stringResource(
                    if (percent < 0f) R.string.savings_preview_overspent else R.string.savings_preview_saved,
                    abs(percent.roundToInt()),
                ),
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                color = rateColor(percent),
            )
        }

        if (detailsOpen) {
            if (projection != null) {
                SavingsProjectionDetails(projection, currency)
            }
            Spacer(Modifier.height(Spacing.xs))
            Text(
                text = stringResource(R.string.savings_rate_projection_horizon),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            FlowRow(horizontalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                SAVINGS_PROJECTION_HORIZON_OPTIONS.forEach { months ->
                    FilterChip(
                        selected = horizon == months,
                        onClick = { onHorizonSelected(months) },
                        label = { Text(stringResource(R.string.savings_estimate_month_option, months)) },
                    )
                }
            }
        }
    }
}

@Composable
private fun SavingsProjectionDetails(projection: SavingsProjection, currency: String) {
    projection.range?.let { (start, end) ->
        Text(
            text = stringResource(R.string.savings_rate_projected_range, projectionRangeLabel(start, end)),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
    if (projection.usesCurrentMonthPace && projection.basisMonths > 0) {
        Text(
            text = stringResource(R.string.savings_projection_includes_current),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
    val amount = CurrencyFormatter.formatCurrencyWhole(projection.projectedSaved.abs(), currency)
    val overspent = projection.projectedSaved.signum() < 0
    val basisText = if (projection.basisMonths > 0) {
        stringResource(
            if (overspent) R.string.savings_rate_projection_overspent_months else R.string.savings_rate_projection_months,
            amount,
            projection.basisMonths,
        )
    } else {
        stringResource(
            if (overspent) R.string.savings_rate_projection_overspent_current else R.string.savings_rate_projection_current,
            amount,
        )
    }
    Text(
        text = basisText,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

/** "Oct – Dec", or "Dec 26 – Feb 27" when the horizon crosses a year. */
private fun projectionRangeLabel(start: YearMonth, end: YearMonth): String {
    val pattern = if (start.year == end.year) "MMM" else "MMM yy"
    val fmt = java.time.format.DateTimeFormatter.ofPattern(pattern, Locale.getDefault())
    return "${start.format(fmt)} – ${end.format(fmt)}"
}

private enum class RangeEdge { START, END }

private fun formatMonthYear(month: YearMonth): String =
    "${month.month.getDisplayName(DateTextStyle.SHORT, Locale.getDefault())} ${month.year}"

/** Single-date picker for one edge of the range; the end edge can also snap back to "Now". */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SavingsDatePickerDialog(
    edge: RangeEdge,
    initial: LocalDate?,
    onDismiss: () -> Unit,
    onNow: () -> Unit,
    onConfirm: (LocalDate) -> Unit,
) {
    // Epoch-day millis keep the picked day stable across timezones.
    val state = rememberDatePickerState(
        initialSelectedDateMillis = initial?.toEpochDay()?.times(86_400_000L),
        selectableDates = object : SelectableDates {
            override fun isSelectableDate(utcTimeMillis: Long): Boolean =
                utcTimeMillis / 86_400_000L <= LocalDate.now().toEpochDay()
        },
    )
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(
                enabled = state.selectedDateMillis != null,
                onClick = { state.selectedDateMillis?.let { onConfirm(LocalDate.ofEpochDay(it / 86_400_000L)) } },
            ) { Text(stringResource(R.string.common_ok)) }
        },
        dismissButton = {
            Row {
                if (edge == RangeEdge.END) {
                    TextButton(onClick = onNow) {
                        Text(stringResource(R.string.savings_rate_now))
                    }
                }
                TextButton(onClick = onDismiss) {
                    Text(stringResource(R.string.common_cancel))
                }
            }
        },
    ) {
        DatePicker(
            state = state,
            title = {
                Text(
                    text = stringResource(
                        if (edge == RangeEdge.START) {
                            R.string.savings_rate_start_date
                        } else {
                            R.string.savings_rate_end_date
                        }
                    ),
                    modifier = Modifier.padding(
                        start = Spacing.lg,
                        end = Spacing.sm,
                        top = Spacing.md,
                    ),
                )
            },
        )
    }
}

@Composable
private fun SavingsHeadline(summary: SavingsRateSummary, month: MonthlySavingsRate? = null) {
    val percent = if (month != null) month.ratePercent else summary.averagePercent
    val income = month?.income ?: summary.ratedMonths.sumOf { it.income }
    val spent = month?.spent ?: summary.ratedMonths.sumOf { it.spent }
    val saved = income - spent
    val emptyMonth = month != null && income.signum() == 0 && spent.signum() == 0

    val modifier = if (month != null) Modifier.semantics(mergeDescendants = true) {
        liveRegion = LiveRegionMode.Polite
    } else Modifier
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
        Text(
            text = when {
                emptyMonth -> stringResource(R.string.savings_rate_no_activity)
                month != null && percent == null -> stringResource(R.string.savings_rate_no_income)
                percent == null -> stringResource(R.string.savings_rate_unavailable)
                percent < 0f -> stringResource(R.string.savings_history_overspent, abs(percent.roundToInt()))
                else -> stringResource(R.string.savings_history_rate, percent.roundToInt())
            },
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.SemiBold,
            color = rateColor(percent),
        )
        if (!emptyMonth && (month != null || summary.hasData)) {
            StatCell(R.string.savings_rate_stat_income, income, summary.currency)
            StatCell(R.string.savings_rate_stat_spent, spent, summary.currency)
            StatCell(
                if (saved.signum() >= 0) R.string.savings_rate_stat_saved else R.string.savings_rate_stat_overspent,
                saved.abs(),
                summary.currency,
            )
        }
    }
}

@Composable
private fun StatCell(label: Int, value: BigDecimal, currency: String) {
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = stringResource(label),
            modifier = Modifier.weight(1f),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = CurrencyFormatter.formatCurrencyWhole(value, currency),
            modifier = Modifier.weight(1f),
            textAlign = TextAlign.End,
            style = MaterialTheme.typography.bodyMedium,
        )
    }
}

@Composable
private fun SavingsRateChart(
    months: List<MonthlySavingsRate>,
    averagePercent: Float?,
    selectedIndex: Int?,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val textMeasurer = rememberTextMeasurer()
    val colors = MaterialTheme.colorScheme
    val positiveColor = colors.primary
    val negativeColor = colors.error
    val gridColor = colors.onSurface.copy(alpha = 0.1f)
    val baselineColor = colors.onSurface.copy(alpha = 0.35f)
    val averageColor = colors.tertiary
    val labelStyle = MaterialTheme.typography.labelSmall.copy(color = colors.onSurface.copy(alpha = 0.7f))
    val valueStyle = MaterialTheme.typography.labelSmall.copy(color = colors.onSurface.copy(alpha = 0.85f))

    val axis = remember(months) { rateAxis(months) }
    val progress = remember { Animatable(0f) }
    LaunchedEffect(months) {
        progress.snapTo(0f)
        progress.animateTo(1f, tween(500))
    }

    val density = LocalDensity.current
    val yLabelWidth = maxOf(
        textMeasurer.measure("${axis.min.roundToInt()}%", labelStyle).size.width,
        textMeasurer.measure("${axis.max.roundToInt()}%", labelStyle).size.width,
    )
    val labelHeight = textMeasurer.measure("100%", labelStyle).size.height
    val currentLabel = if (months.any { it.isCurrent }) {
        textMeasurer.measure(
            stringResource(R.string.savings_rate_axis_so_far),
            MaterialTheme.typography.labelSmall.copy(color = colors.primary),
        )
    } else null
    val currentLabelHeight = with(density) { (currentLabel?.size?.height ?: 0).toDp() }
    val yAxisWidthDp = with(density) { maxOf(40.dp, yLabelWidth.toDp() + 8.dp) }
    val xLabelHeightDp = with(density) { labelHeight.toDp() + 8.dp } + currentLabelHeight
    val topPadDp = with(density) { labelHeight.toDp() + 6.dp }
    val bottomPadDp = with(density) { labelHeight.toDp() + 4.dp }

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(160.dp + currentLabelHeight)
            .pointerInput(months, selectedIndex) {
                detectTapGestures { offset ->
                    val left = yAxisWidthDp.toPx()
                    val width = size.width - left
                    if (offset.x < left || width <= 0f) return@detectTapGestures
                    val index = ((offset.x - left) / (width / months.size)).toInt()
                    if (index in months.indices) onSelect(index)
                }
            },
    ) {
        val left = yAxisWidthDp.toPx()
        val right = size.width
        val top = topPadDp.toPx()
        val bottom = size.height - xLabelHeightDp.toPx() - bottomPadDp.toPx()
        val chartHeight = bottom - top
        val chartWidth = right - left
        if (chartHeight <= 0f || chartWidth <= 0f) return@Canvas

        val span = axis.max - axis.min
        fun yFor(value: Float) = top + (axis.max - value) / span * chartHeight
        val zeroY = yFor(0f)

        // Grid, y labels and the stronger zero baseline.
        val dash = PathEffect.dashPathEffect(floatArrayOf(8f, 4f), 0f)
        var tick = axis.min
        while (tick <= axis.max + 0.01f) {
            val y = yFor(tick)
            val isZero = tick == 0f
            drawLine(
                color = if (isZero) baselineColor else gridColor,
                start = Offset(left, y),
                end = Offset(right, y),
                strokeWidth = if (isZero) 1.5f else 1f,
                pathEffect = if (isZero) null else dash,
            )
            val text = textMeasurer.measure("${tick.roundToInt()}%", labelStyle)
            drawText(text, topLeft = Offset(left - text.size.width - 6.dp.toPx(), y - text.size.height / 2f))
            tick += axis.step
        }

        val slot = chartWidth / months.size
        val barWidth = (slot * 0.55f).coerceAtMost(28.dp.toPx())
        val showValues = months.size <= MAX_BARS_WITH_VALUE_LABELS

        val sampleWidth = textMeasurer.measure(xLabel(months.first(), months.size), labelStyle).size.width
        val maxLabels = (chartWidth / (sampleWidth + 8.dp.toPx())).toInt().coerceAtLeast(2)
        val labelStep = if (months.size > maxLabels) ceil(months.size.toFloat() / maxLabels).toInt() else 1

        months.forEachIndexed { index, m ->
            val centerX = left + slot * index + slot / 2f
            val rate = m.ratePercent
            val dimmed = selectedIndex != null && selectedIndex != index

            if (rate != null) {
                val target = yFor(rate.coerceIn(axis.min, axis.max))
                val barEnd = zeroY + (target - zeroY) * progress.value
                val topY = minOf(zeroY, barEnd)
                val height = abs(barEnd - zeroY)
                if (height > 0.5f) {
                    drawRoundRect(
                        color = (if (rate >= 0f) positiveColor else negativeColor).copy(
                            alpha = when {
                                dimmed -> 0.3f
                                m.isCurrent && selectedIndex != index -> 0.55f
                                else -> 0.9f
                            },
                        ),
                        topLeft = Offset(centerX - barWidth / 2f, topY),
                        size = Size(barWidth, height),
                        cornerRadius = CornerRadius(6.dp.toPx(), 6.dp.toPx()),
                    )
                }
                if (showValues && progress.value > 0.9f) {
                    val outside = textMeasurer.measure("${rate.roundToInt()}%", valueStyle)
                    val outsideY = if (rate >= 0f) target - outside.size.height - 3.dp.toPx() else target + 3.dp.toPx()
                    // Keep the label clear of the average line by tucking it inside the bar.
                    val hitsAverage = averagePercent != null && rate >= 0f &&
                        yFor(averagePercent.coerceIn(axis.min, axis.max)).let { it > outsideY - 2.dp.toPx() && it < outsideY + outside.size.height + 2.dp.toPx() }
                    if (hitsAverage && height > outside.size.height + 8.dp.toPx()) {
                        val insideColor = if (dimmed) colors.onSurface else colors.onPrimary
                        val inside = textMeasurer.measure("${rate.roundToInt()}%", valueStyle.copy(color = insideColor))
                        drawText(inside, topLeft = Offset(centerX - inside.size.width / 2f, target + 4.dp.toPx()))
                    } else {
                        drawText(outside, topLeft = Offset(centerX - outside.size.width / 2f, outsideY))
                    }
                }
            } else {
                // No income that month: a small tick on the baseline.
                drawLine(
                    color = baselineColor,
                    start = Offset(centerX - 4.dp.toPx(), zeroY),
                    end = Offset(centerX + 4.dp.toPx(), zeroY),
                    strokeWidth = 3f,
                )
            }

            if (index % labelStep == 0 || index == months.lastIndex || m.isCurrent) {
                val text = textMeasurer.measure(xLabel(m, months.size), labelStyle)
                val labelTop = size.height - xLabelHeightDp.toPx() + 4.dp.toPx()
                val labelX = (centerX - text.size.width / 2f).coerceIn(0f, (size.width - text.size.width).coerceAtLeast(0f))
                drawText(text, topLeft = Offset(labelX, labelTop))
                if (m.isCurrent && currentLabel != null) {
                    val noteX = (centerX - currentLabel.size.width / 2f)
                        .coerceIn(0f, (size.width - currentLabel.size.width).coerceAtLeast(0f))
                    drawText(currentLabel, topLeft = Offset(noteX, labelTop + text.size.height))
                }
            }
        }

        if (averagePercent != null) {
            val avgY = yFor(averagePercent.coerceIn(axis.min, axis.max))
            drawLine(
                color = averageColor,
                start = Offset(left, avgY),
                end = Offset(right, avgY),
                strokeWidth = 1.5.dp.toPx(),
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(14f, 8f), 0f),
            )
        }
    }
}

private data class RateAxis(val min: Float, val max: Float, val step: Float)

/** Axis in whole-percent steps that always includes 0 and every bar. */
private fun rateAxis(months: List<MonthlySavingsRate>): RateAxis {
    val rates = months.mapNotNull { it.ratePercent }
    val high = (rates.maxOrNull() ?: 0f).coerceAtLeast(25f)
    val low = (rates.minOrNull() ?: 0f).coerceAtMost(0f)
    val range = high - low
    val step = when {
        range <= 100f -> 25f
        range <= 200f -> 50f
        else -> 100f
    }
    return RateAxis(
        min = floor(low / step) * step,
        max = ceil(high / step) * step,
        step = step,
    )
}

private fun xLabel(m: MonthlySavingsRate, total: Int): String {
    val name = m.month.month.getDisplayName(DateTextStyle.SHORT, Locale.getDefault())
    return if (total > 12) "$name ${m.month.year % 100}" else name
}

@Composable
private fun rateColor(percent: Float?): Color = when {
    percent == null -> MaterialTheme.colorScheme.onSurfaceVariant
    percent < 0f -> MaterialTheme.colorScheme.error
    else -> MaterialTheme.colorScheme.primary
}
