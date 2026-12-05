package com.spendly.tracker.presentation.report

import androidx.activity.compose.LocalActivity
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.spendly.tracker.R
import com.spendly.tracker.data.manager.PremiumManager
import com.spendly.tracker.ui.components.SheetOptionRow
import com.spendly.tracker.ui.components.cards.SectionHeaderV2
import com.spendly.tracker.ui.theme.Dimensions
import com.spendly.tracker.ui.theme.Spacing
import kotlinx.coroutines.launch

@StringRes
internal fun ReportPeriodKind.labelRes(): Int = when (this) {
    ReportPeriodKind.CalendarMonth -> R.string.report_calendar_month
    ReportPeriodKind.PayPeriod -> R.string.report_pay_period
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ReportPeriodSheet(
    selected: ReportPeriodKind,
    onDismiss: () -> Unit,
    onSelect: (ReportPeriodKind) -> Unit,
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = Dimensions.Padding.content)
                .padding(bottom = Spacing.lg)
                .selectableGroup(),
        ) {
            SectionHeaderV2(title = stringResource(R.string.report_period_title))
            ReportPeriodKind.entries.forEach { kind ->
                SheetOptionRow(
                    title = stringResource(kind.labelRes()),
                    selected = kind == selected,
                    onClick = { onSelect(kind) },
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ReportFilterSheet(
    report: MonthlyReport,
    onDismiss: () -> Unit,
    onApply: (ReportFilters) -> Unit,
) {
    var accounts by rememberSaveable { mutableStateOf(ArrayList(report.filters.accounts)) }
    var categories by rememberSaveable { mutableStateOf(ArrayList(report.filters.categories)) }
    val unlinked = stringResource(R.string.report_unlinked_account)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth()
                .padding(horizontal = Dimensions.Padding.content)
                .padding(bottom = Spacing.lg),
            verticalArrangement = Arrangement.spacedBy(Spacing.sm),
        ) {
            SectionHeaderV2(
                title = stringResource(R.string.report_filters),
                action = {
                    TextButton(
                        enabled = accounts.isNotEmpty() || categories.isNotEmpty(),
                        onClick = {
                            accounts = arrayListOf()
                            categories = arrayListOf()
                        },
                    ) { Text(stringResource(R.string.report_clear_filters)) }
                },
            )
            LazyColumn(modifier = Modifier.fillMaxWidth().weight(1f, fill = false)) {
                if (report.accounts.isEmpty() && report.categories.isEmpty()) {
                    item {
                        Text(
                            stringResource(R.string.report_no_filter_options),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                } else {
                    item {
                        Text(
                            stringResource(R.string.report_filter_hint),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                if (report.accounts.isNotEmpty()) {
                    item { SectionHeaderV2(title = stringResource(R.string.report_filter_accounts)) }
                    items(report.accounts) { key ->
                        FilterChoice(
                            label = accountLabel(key, unlinked),
                            selected = key in accounts,
                            onChange = { selected -> accounts = updatedChoices(accounts, key, selected) },
                        )
                    }
                }
                if (report.categories.isNotEmpty()) {
                    item { SectionHeaderV2(title = stringResource(R.string.report_filter_categories)) }
                    items(report.categories) { category ->
                        FilterChoice(
                            label = category,
                            selected = category in categories,
                            onChange = { selected -> categories = updatedChoices(categories, category, selected) },
                        )
                    }
                }
            }
            Button(
                onClick = { onApply(ReportFilters(accounts.toSet(), categories.toSet())) },
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
            ) { Text(stringResource(R.string.report_apply_filters)) }
        }
    }
}

private fun updatedChoices(choices: List<String>, value: String, selected: Boolean): ArrayList<String> =
    ArrayList(if (selected) choices + value else choices - value)

@Composable
private fun FilterChoice(label: String, selected: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth()
            .heightIn(min = 48.dp)
            .toggleable(value = selected, role = Role.Checkbox, onValueChange = onChange)
            .padding(vertical = Spacing.xs),
        horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Checkbox(checked = selected, onCheckedChange = null)
        Text(label, style = MaterialTheme.typography.bodyLarge)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ReportPlusSheet(viewModel: MonthlyReportViewModel, onDismiss: () -> Unit) {
    val activity = LocalActivity.current
    val scope = rememberCoroutineScope()
    val isPremium by viewModel.isPremium.collectAsStateWithLifecycle()
    val price by viewModel.formattedPrice.collectAsStateWithLifecycle()
    val purchasing by viewModel.isPurchasing.collectAsStateWithLifecycle()
    val pending by viewModel.isPurchasePending.collectAsStateWithLifecycle()
    val restoring by viewModel.isRestoring.collectAsStateWithLifecycle()
    val error by viewModel.purchaseError.collectAsStateWithLifecycle()
    var restoreMessage by rememberSaveable { mutableStateOf<Int?>(null) }
    LaunchedEffect(Unit) { viewModel.loadPurchaseOptions() }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = Dimensions.Padding.content)
                .padding(bottom = Spacing.lg),
            verticalArrangement = Arrangement.spacedBy(Spacing.sm),
        ) {
            SectionHeaderV2(title = stringResource(R.string.report_plus_title))
            if (isPremium) {
                Text(stringResource(R.string.report_plus_unlocked), style = MaterialTheme.typography.bodyLarge)
                TextButton(onClick = onDismiss, modifier = Modifier.align(Alignment.End)) {
                    Text(stringResource(R.string.report_close))
                }
            } else {
                Text(
                    stringResource(R.string.report_plus_description),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                val purchasePrice = price
                val status = when {
                    pending -> R.string.report_purchase_pending
                    purchasing -> R.string.report_opening_checkout
                    restoring -> R.string.report_restoring
                    else -> restoreMessage
                }
                status?.let { Text(stringResource(it), style = MaterialTheme.typography.bodyMedium) }
                error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                if (!pending && purchasePrice != null) {
                    Button(
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                        enabled = activity != null && !purchasing && !restoring,
                        onClick = {
                            restoreMessage = null
                            activity?.let(viewModel::purchase)
                        },
                    ) { Text(stringResource(R.string.report_buy_with_price, purchasePrice)) }
                } else if (!pending && !purchasing) {
                    Text(stringResource(R.string.report_price_unavailable), style = MaterialTheme.typography.bodyMedium)
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TextButton(
                        enabled = !purchasing && !restoring,
                        onClick = {
                            restoreMessage = null
                            scope.launch {
                                restoreMessage = when (viewModel.restore()) {
                                    PremiumManager.RestoreResult.RESTORED, PremiumManager.RestoreResult.PENDING -> null
                                    PremiumManager.RestoreResult.NOT_OWNED -> R.string.report_restore_empty
                                    PremiumManager.RestoreResult.UNAVAILABLE -> R.string.report_restore_failed
                                }
                            }
                        },
                    ) { Text(stringResource(R.string.report_restore_purchase)) }
                    if (purchasePrice == null && !pending && !purchasing) {
                        TextButton(onClick = viewModel::loadPurchaseOptions, enabled = !restoring) {
                            Text(stringResource(R.string.report_retry))
                        }
                    }
                }
            }
        }
    }
}
