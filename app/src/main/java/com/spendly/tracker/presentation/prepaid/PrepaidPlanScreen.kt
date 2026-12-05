package com.spendly.tracker.presentation.prepaid

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Receipt
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.spendly.tracker.R
import com.spendly.tracker.data.database.entity.PrepaidExpenseEntity
import com.spendly.tracker.domain.model.PrepaidPlanState
import com.spendly.tracker.domain.model.coverage
import com.spendly.tracker.domain.model.coverageState
import com.spendly.tracker.domain.model.monthlyEquivalent
import com.spendly.tracker.ui.components.BrandIcon
import com.spendly.tracker.ui.components.SpendlyScaffold
import com.spendly.tracker.ui.components.cards.SpendlyCardV2
import com.spendly.tracker.ui.theme.Dimensions
import com.spendly.tracker.ui.theme.Spacing
import com.spendly.tracker.utils.CurrencyFormatter
import java.time.LocalDate

@Composable
fun PrepaidPlanScreen(
    planId: Long,
    onNavigateBack: () -> Unit,
    onViewPayment: (Long) -> Unit,
    onRecordRenewal: (Long) -> Unit,
    onOpenPlan: (Long) -> Unit,
    viewModel: PrepaidExpensesViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val isSaving by viewModel.isSaving.collectAsStateWithLifecycle()
    val error by viewModel.errorMessage.collectAsStateWithLifecycle()
    val plan = state.plans.firstOrNull { it.id == planId }
    val status = plan?.coverageState(state.today)
    val canEdit = status != PrepaidPlanState.CANCELLED && status != PrepaidPlanState.REFUNDED
    val canCancel = status in setOf(PrepaidPlanState.SCHEDULED, PrepaidPlanState.ACTIVE, PrepaidPlanState.EXPIRING)
    var showMenu by remember { mutableStateOf(false) }
    var showEdit by rememberSaveable { mutableStateOf(false) }
    var showRenewal by rememberSaveable { mutableStateOf(false) }
    var confirmation by rememberSaveable { mutableStateOf<PrepaidPlanAction?>(null) }
    val snackbar = remember { SnackbarHostState() }

    LaunchedEffect(error, showEdit) {
        if (error != null && !showEdit && viewModel.selectedPayment.value == null) {
            snackbar.showSnackbar(error.orEmpty())
            viewModel.clearError()
        }
    }

    SpendlyScaffold(
        title = stringResource(R.string.prepaid_plan_details),
        navigationIcon = { PrepaidBackButton(onNavigateBack) },
        snackbarHost = { SnackbarHost(snackbar) },
        actions = {
            if (plan != null) {
                Box {
                    IconButton(onClick = { showMenu = true }, enabled = !isSaving) {
                        Icon(Icons.Outlined.MoreVert, contentDescription = stringResource(R.string.prepaid_plan_options))
                    }
                    DropdownMenu(expanded = showMenu, onDismissRequest = { showMenu = false }) {
                        if (canCancel) {
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.prepaid_cancel_plan)) },
                                onClick = { showMenu = false; confirmation = PrepaidPlanAction.CANCEL }
                            )
                        }
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.prepaid_remove), color = MaterialTheme.colorScheme.error) },
                            onClick = { showMenu = false; confirmation = PrepaidPlanAction.REMOVE }
                        )
                    }
                }
            }
        }
    ) { padding ->
        Box(
            modifier = Modifier.fillMaxSize().padding(padding).consumeWindowInsets(padding),
            contentAlignment = Alignment.TopCenter
        ) {
            when {
                state.isLoading -> CircularProgressIndicator(Modifier.align(Alignment.Center))
                plan == null -> Text(
                    stringResource(R.string.prepaid_not_found),
                    modifier = Modifier.align(Alignment.Center).padding(Spacing.md)
                )
                else -> Column(
                    modifier = Modifier.widthIn(max = 640.dp).fillMaxWidth()
                        .verticalScroll(rememberScrollState()).padding(Dimensions.Padding.content),
                    verticalArrangement = Arrangement.spacedBy(Spacing.md)
                ) {
                    PrepaidPlanCard(plan, state.today, expanded = true)
                    plan.notes?.takeIf { it.isNotBlank() }?.let {
                        Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Button(
                        onClick = {
                            viewModel.updateSearchQuery(plan.merchantName)
                            showRenewal = true
                        },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                    ) {
                        Icon(Icons.Outlined.Refresh, contentDescription = null)
                        Spacer(Modifier.width(Spacing.sm))
                        Text(stringResource(R.string.prepaid_renew))
                    }
                    if (canEdit) {
                        OutlinedButton(
                            onClick = { viewModel.clearError(); showEdit = true },
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                        ) {
                            Icon(Icons.Outlined.Edit, contentDescription = null)
                            Spacer(Modifier.width(Spacing.sm))
                            Text(stringResource(R.string.prepaid_edit))
                        }
                    }
                    SpendlyCardV2(
                        modifier = Modifier.fillMaxWidth(),
                        onClick = { onViewPayment(plan.sourceTransactionId) }
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(Spacing.md)
                        ) {
                            Icon(Icons.Outlined.Receipt, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Text(
                                stringResource(R.string.prepaid_payment_view),
                                modifier = Modifier.weight(1f),
                                style = MaterialTheme.typography.titleSmall
                            )
                            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null)
                        }
                    }
                }
            }
        }
    }

    if (plan != null && showRenewal) {
        PrepaidPaymentPicker(
            viewModel = viewModel,
            title = stringResource(R.string.prepaid_renew_title),
            onDismiss = { showRenewal = false },
            onCreateNew = { showRenewal = false; onRecordRenewal(planId) }
        ) { payment ->
            showRenewal = false
            viewModel.selectPayment(payment)
        }
    } else if (plan != null) {
        SelectedPrepaidPayment(
            viewModel,
            onSaved = onOpenPlan,
            onChangePayment = { showRenewal = true },
            renewFrom = plan
        )
    }
    if (plan != null && showEdit) {
        PrepaidSetupSheet(
            title = stringResource(R.string.prepaid_edit),
            merchant = plan.merchantName,
            amount = plan.totalAmount,
            currency = plan.currency,
            initial = PrepaidCoverageInput(start = plan.startDate, end = plan.endDate, useEndDate = true, months = plan.renewalMonths()),
            existingMonthlyEquivalent = plan.monthlyEquivalent,
            error = error,
            isSaving = isSaving,
            onDismiss = { showEdit = false; viewModel.clearError() },
            onSave = { viewModel.updateCoverage(planId, it) { showEdit = false } }
        )
    }

    confirmation?.let { action ->
        val remove = action == PrepaidPlanAction.REMOVE
        AlertDialog(
            onDismissRequest = { confirmation = null },
            title = { Text(stringResource(if (remove) R.string.prepaid_remove_title else R.string.prepaid_cancel_title)) },
            text = { Text(stringResource(if (remove) R.string.prepaid_remove_body else R.string.prepaid_cancel_body)) },
            confirmButton = {
                TextButton(
                    enabled = !isSaving,
                    onClick = {
                        confirmation = null
                        if (remove) viewModel.removeTracking(planId, onNavigateBack)
                        else viewModel.cancelPlan(planId)
                    }
                ) {
                    Text(
                        stringResource(if (remove) R.string.prepaid_remove else R.string.prepaid_cancel_plan),
                        color = MaterialTheme.colorScheme.error
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmation = null }) { Text(stringResource(R.string.prepaid_keep_plan)) }
            }
        )
    }
}

private enum class PrepaidPlanAction { CANCEL, REMOVE }

@Composable
internal fun PrepaidPlanCard(
    plan: PrepaidExpenseEntity,
    today: LocalDate,
    onClick: (() -> Unit)? = null,
    expanded: Boolean = false,
    isPayment: Boolean = false
) {
    val colors = MaterialTheme.colorScheme
    val state = plan.coverageState(today)
    val amount = CurrencyFormatter.formatCurrency(plan.totalAmount, plan.currency)
    val monthly = stringResource(
        R.string.prepaid_monthly_rate,
        CurrencyFormatter.formatCurrency(plan.monthlyEquivalent, plan.currency)
    )
    val countdown = prepaidCountdown(plan, today)
    val accent = if (state == PrepaidPlanState.EXPIRING) colors.tertiary else colors.primary
    val hasCountdown = state == PrepaidPlanState.ACTIVE || state == PrepaidPlanState.EXPIRING
    val dateRange = stringResource(R.string.prepaid_date_range, formatPrepaidDate(plan.startDate), formatPrepaidDate(plan.endDate))
    val supporting = if (!hasCountdown) dateRange else stringResource(R.string.prepaid_ends, formatPrepaidDate(plan.endDate))
    SpendlyCardV2(modifier = Modifier.fillMaxWidth(), onClick = onClick) {
        Column(verticalArrangement = Arrangement.spacedBy(if (expanded) Spacing.lg else Spacing.md)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Spacing.md)
            ) {
                if (isPayment) {
                    Icon(Icons.Outlined.CalendarMonth, contentDescription = null, tint = accent, modifier = Modifier.size(32.dp))
                } else {
                    BrandIcon(merchantName = plan.merchantName, size = if (expanded) 48.dp else 40.dp, showBackground = true)
                }
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        if (isPayment) stringResource(R.string.prepaid_plan_view) else plan.merchantName,
                        style = if (expanded) MaterialTheme.typography.headlineSmall else MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = if (expanded) 3 else 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        if (expanded) plan.category else supporting,
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.onSurfaceVariant
                    )
                }
                if (expanded) {
                    val badgeColor = if (state == PrepaidPlanState.EXPIRING) colors.tertiaryContainer else colors.secondaryContainer
                    val badgeContent = if (state == PrepaidPlanState.EXPIRING) colors.onTertiaryContainer else colors.onSecondaryContainer
                    Surface(color = badgeColor, contentColor = badgeContent, shape = MaterialTheme.shapes.small) {
                        Text(
                            stringResource(prepaidStateLabel(state)),
                            modifier = Modifier.padding(horizontal = Spacing.sm, vertical = Spacing.xs),
                            style = MaterialTheme.typography.labelMedium
                        )
                    }
                } else if (onClick != null) {
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = colors.onSurfaceVariant)
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                Text(
                    countdown,
                    style = if (expanded) MaterialTheme.typography.headlineMedium else MaterialTheme.typography.titleMedium,
                    color = if (hasCountdown) accent else colors.onSurface,
                    fontWeight = FontWeight.SemiBold
                )
                if (hasCountdown) {
                    LinearProgressIndicator(
                        progress = { plan.coverage.progress(today) },
                        modifier = Modifier.fillMaxWidth().height(6.dp),
                        color = accent,
                        trackColor = colors.surfaceContainerHighest,
                        gapSize = 0.dp,
                        drawStopIndicator = {}
                    )
                }
                if (expanded) {
                    Text(dateRange, style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
                }
            }

            HorizontalDivider(color = colors.outlineVariant)
            if (expanded) {
                Row(horizontalArrangement = Arrangement.spacedBy(Spacing.md)) {
                    PrepaidCost(stringResource(R.string.prepaid_total_paid), amount, Modifier.weight(1f))
                    PrepaidCost(stringResource(R.string.prepaid_monthly_equivalent), monthly, Modifier.weight(1f))
                }
            } else {
                Row(horizontalArrangement = Arrangement.spacedBy(Spacing.md)) {
                    Text(
                        if (isPayment) stringResource(R.string.prepaid_coverage) else amount,
                        modifier = Modifier.weight(1f),
                        style = MaterialTheme.typography.labelLarge
                    )
                    Text(monthly, style = MaterialTheme.typography.labelMedium, color = colors.onSurfaceVariant)
                }
            }
        }
    }
}

@Composable
private fun PrepaidCost(label: String, value: String, modifier: Modifier = Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
internal fun prepaidCountdown(plan: PrepaidExpenseEntity, today: LocalDate): String =
    when (val state = plan.coverageState(today)) {
        PrepaidPlanState.ACTIVE, PrepaidPlanState.EXPIRING -> {
            val daysLeft = plan.coverage.daysUntilEnd(today).toInt()
            if (daysLeft == 0) stringResource(R.string.prepaid_ends_today)
            else pluralStringResource(R.plurals.prepaid_days_left, daysLeft, daysLeft)
        }
        PrepaidPlanState.SCHEDULED -> stringResource(R.string.prepaid_starts, formatPrepaidDate(plan.startDate))
        PrepaidPlanState.EXPIRED -> stringResource(R.string.prepaid_ended, formatPrepaidDate(plan.endDate))
        else -> stringResource(prepaidStateLabel(state))
    }

private fun prepaidStateLabel(state: PrepaidPlanState): Int = when (state) {
    PrepaidPlanState.SCHEDULED -> R.string.prepaid_scheduled
    PrepaidPlanState.ACTIVE -> R.string.prepaid_active
    PrepaidPlanState.EXPIRING -> R.string.prepaid_expiring
    PrepaidPlanState.EXPIRED -> R.string.prepaid_expired
    PrepaidPlanState.CANCELLED -> R.string.prepaid_cancelled
    PrepaidPlanState.REFUNDED -> R.string.prepaid_refunded
}
