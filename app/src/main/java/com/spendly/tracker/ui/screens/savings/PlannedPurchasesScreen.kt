package com.spendly.tracker.ui.screens.savings

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.tween
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.spendly.tracker.R
import com.spendly.tracker.data.repository.PurchasePlanner
import com.spendly.tracker.data.repository.SpendDateScenario
import com.spendly.tracker.domain.usecase.PlannedPurchase
import com.spendly.tracker.domain.usecase.PlannedPurchaseCategory
import com.spendly.tracker.ui.effects.animateProgressFraction
import com.spendly.tracker.ui.theme.Dimensions
import com.spendly.tracker.domain.usecase.PurchaseForecast
import com.spendly.tracker.domain.usecase.PurchaseForecastMonth
import com.spendly.tracker.domain.usecase.PurchaseFundingSource
import com.spendly.tracker.domain.usecase.PurchaseRateComparison
import com.spendly.tracker.ui.components.SpendlyStandardScaffold
import com.spendly.tracker.ui.components.cards.SpendlyCardV2
import com.spendly.tracker.ui.theme.Spacing
import com.spendly.tracker.utils.CurrencyFormatter
import java.math.BigDecimal
import java.text.NumberFormat
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale

@Composable
fun PlannedPurchasesEntryCard(
    onClick: () -> Unit,
    viewModel: PlannedPurchasesViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val planner = state?.planner
    val next = planner?.let { plan ->
        val upcoming = plan.purchases.filter { !it.skipped && !it.hasLink }
        upcoming.minWithOrNull(compareBy(
            { plan.forecast.timings[it.id]?.month == null },
            { plan.forecast.timings[it.id]?.month },
            { it.category },
            { it.requiredBy ?: LocalDate.MAX },
        ))
    }

    SavingsNavigationCard(stringResource(R.string.planned_purchases_title), onClick) {
        when {
            state == null -> PlannerCaption(stringResource(R.string.savings_loading))
            state?.failedToLoad == true -> PlannerCaption(stringResource(R.string.planned_purchases_load_error))
            planner == null -> PlannerCaption(stringResource(R.string.planned_purchases_setup))
            next == null -> PlannerCaption(stringResource(R.string.planned_purchases_queue_empty))
            else -> {
                Text(next.name, style = MaterialTheme.typography.bodyMedium)
                SpendPlanningStatus(planner, next, compact = true)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlannedPurchasesScreen(
    onNavigateBack: () -> Unit,
    onRecordPurchase: (String) -> Unit,
    openAddOnEntry: Boolean = false,
    viewModel: PlannedPurchasesViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val busy by viewModel.busy.collectAsStateWithLifecycle()
    val model = state
    val planner = model?.planner
    val context = LocalContext.current
    val snackbar = remember { SnackbarHostState() }
    LaunchedEffect(viewModel, context) {
        viewModel.messages.collect { snackbar.showSnackbar(context.getString(it)) }
    }
    var setupOpen by rememberSaveable { mutableStateOf(false) }
    var editorId by rememberSaveable { mutableStateOf<String?>(null) }
    var linkId by rememberSaveable { mutableStateOf<String?>(null) }
    var dialogCurrency by rememberSaveable { mutableStateOf<String?>(null) }
    var pendingAdd by rememberSaveable { mutableStateOf(openAddOnEntry) }
    var addAfterSetup by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(model?.currency, model?.failedToLoad) {
        val loaded = model ?: return@LaunchedEffect
        if (dialogCurrency != null && dialogCurrency != loaded.currency) {
            setupOpen = false
            editorId = null
            linkId = null
            addAfterSetup = false
        }
        dialogCurrency = loaded.currency
        if (pendingAdd && !loaded.failedToLoad) {
            pendingAdd = false
            if (loaded.planner == null) {
                addAfterSetup = true
                setupOpen = true
            } else {
                editorId = ""
            }
        }
    }

    val listState = rememberLazyListState()
    var pastExpanded by rememberSaveable { mutableStateOf(false) }
    val editing = editorId
    val purchase = planner?.purchases?.find { it.id == editing }
    val archived = purchase != null && (purchase.skipped || purchase.hasLink)
    if (planner != null && editing != null && (editing.isEmpty() || purchase != null) && !archived) {
        BackHandler { if (!busy) editorId = null }
        val closeEditor = { if (!busy) editorId = null }
        key(editing, planner.currency) {
            PurchaseEditor(
                planner = planner,
                purchase = purchase,
                busy = busy,
                onDismiss = closeEditor,
                snackbarHost = { SnackbarHost(snackbar) },
                onSave = { viewModel.savePurchase(planner.currency, it) { editorId = null } },
                onRecord = {
                    editorId = null
                    onRecordPurchase(it)
                },
                onLink = {
                    editorId = null
                    linkId = it
                },
                onSkip = { viewModel.skip(it) { editorId = null } },
            )
        }
        return
    }

    SpendlyStandardScaffold(
        title = stringResource(R.string.planned_purchases_title),
        onNavigateBack = onNavigateBack,
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.TopCenter) {
            LazyColumn(
                state = listState,
                modifier = Modifier.widthIn(max = 680.dp).fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(Spacing.sm),
                contentPadding = PaddingValues(Spacing.md),
            ) {
                when {
                    model == null -> item {
                        Box(Modifier.fillMaxWidth().padding(Spacing.lg), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator()
                        }
                    }
                    model.failedToLoad -> item { Text(stringResource(R.string.planned_purchases_load_error)) }
                    planner == null -> item {
                        SpendlyCardV2(modifier = Modifier.fillMaxWidth()) {
                            Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                                Text(stringResource(R.string.planned_purchases_setup_description))
                                Button(onClick = { setupOpen = true }) {
                                    Text(stringResource(R.string.planned_purchases_setup))
                                }
                            }
                        }
                    }
                    else -> {
                        item {
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                                Button(onClick = { editorId = "" }, enabled = !busy) {
                                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.padding(end = Spacing.xs))
                                    Text(stringResource(R.string.planned_purchases_add))
                                }
                                TextButton(onClick = { setupOpen = true }, enabled = !busy) {
                                    Text(stringResource(R.string.planned_purchases_edit_setup))
                                }
                            }
                        }
                        val queue = planner.purchases.filter { !it.skipped && !it.hasLink }
                        val past = planner.purchases.filter { it.skipped || it.hasLink }
                        if (queue.isEmpty()) {
                            item { PlannerCaption(stringResource(R.string.planned_purchases_queue_empty)) }
                        }
                        for (category in PlannedPurchaseCategory.entries) {
                            val group = queue.filter { it.category == category }
                            if (group.isEmpty()) continue
                            item { PlannerSection(if (category == PlannedPurchaseCategory.ESSENTIAL) {
                                R.string.planned_purchases_essentials
                            } else {
                                R.string.planned_purchases_optional_queue
                            }) }
                            itemsIndexed(group, key = { _, purchase -> purchase.id }) { index, purchase ->
                                PurchaseRow(
                                    planner, purchase, { editorId = purchase.id },
                                    modifier = Modifier.animateItem(),
                                    onMoveUp = if (!busy && index > 0) ({ viewModel.move(purchase.id, -1) }) else null,
                                    onMoveDown = if (!busy && index < group.lastIndex) ({ viewModel.move(purchase.id, 1) }) else null,
                                )
                            }
                        }
                        item {
                            PurchaseForecastCard(planner, model.goalEndMonth, model.goalForecastMonths)
                        }
                        if (past.isNotEmpty()) {
                            item {
                                TextButton(onClick = { pastExpanded = !pastExpanded }) {
                                    Text(stringResource(R.string.planned_purchases_past_count, past.size))
                                    Icon(
                                        if (pastExpanded) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                                        contentDescription = null,
                                    )
                                }
                            }
                            if (pastExpanded) {
                                itemsIndexed(past, key = { _, purchase -> purchase.id }) { _, purchase ->
                                    PurchaseRow(planner, purchase, { editorId = purchase.id }, Modifier.animateItem())
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (setupOpen && model != null) {
        PurchaseFundingDialog(model, busy, {
            setupOpen = false
            addAfterSetup = false
        }) { protectedRate, funds ->
            viewModel.saveFunding(model.currency, protectedRate, funds) {
                if (addAfterSetup) editorId = ""
                setupOpen = false
                addAfterSetup = false
            }
        }
    }
    if (planner != null && purchase != null && archived) {
        ArchivedPurchaseDialog(
            planner, purchase, busy,
            onDismiss = { editorId = null },
            onLink = {
                editorId = null
                linkId = it
            },
            onReturn = { viewModel.returnToQueue(it.id, clearLink = it.hasLink) { editorId = null } },
        )
    }
    val linking = linkId
    if (planner != null && linking != null) {
        val candidates = remember(planner.currency) { viewModel.linkCandidates(planner.currency) }
        PurchaseLinkDialog(
            planner.currency, candidates, busy,
            onDismiss = {
                linkId = null
                editorId = linking
            },
            onLink = { transactionId -> viewModel.link(linking, transactionId) { linkId = null } },
        )
    }
}

@Composable
private fun PurchaseForecastCard(
    planner: PurchasePlanner,
    goalEndMonth: YearMonth,
    months: List<PurchaseForecastMonth>,
) {
    val forecast = planner.forecast
    var showDetails by rememberSaveable { mutableStateOf(false) }
    SpendlyCardV2(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.animateContentSize(tween(Dimensions.Animation.quick)),
            verticalArrangement = Arrangement.spacedBy(Spacing.sm),
        ) {
            Text(stringResource(R.string.planned_purchases_impact_title), style = MaterialTheme.typography.titleMedium)
            if (months.isEmpty()) {
                PlannerCaption(stringResource(
                    R.string.planned_purchases_goal_before_forecast,
                    purchaseMonth(goalEndMonth),
                    purchaseMonth(forecast.months.first().month),
                ))
                return@Column
            }
            PlannerCaption(purchaseRange(months.first().month, months.last().month))
            if (months.last().month < goalEndMonth) {
                PlannerCaption(stringResource(
                    R.string.planned_purchases_goal_after_forecast,
                    purchaseMonth(goalEndMonth),
                ))
            }
            val rates = forecast.rates(months)
            if (rates != null) {
                Text(purchaseRate(rates.withPlans), style = MaterialTheme.typography.headlineMedium)
                if (rates.change.signum() < 0) {
                    PlannerCaption(stringResource(R.string.planned_purchases_forecast_comparison, decimalRate(rates.change.abs())))
                }
            } else {
                Text(stringResource(R.string.planned_purchases_no_history))
                PlannerCaption(stringResource(R.string.planned_purchases_history_hint))
            }
            TextButton(onClick = { showDetails = !showDetails }) {
                Text(stringResource(if (showDetails) R.string.planned_purchases_hide_forecast_details else R.string.planned_purchases_forecast_details))
                Icon(
                    if (showDetails) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                    contentDescription = null,
                    modifier = Modifier.padding(start = Spacing.xs),
                )
            }
            if (showDetails) {
                val targetMonth = maxOf(months.first().month, planner.funding.firstMonth)
                val target = planner.funding.protectedRate(targetMonth).toBigDecimal()
                if (rates != null) {
                    PlannerCaption(stringResource(R.string.planned_purchases_forecast_without_rate, purchaseRate(rates.withoutPlans)))
                    PlannerCaption(stringResource(
                        if (forecast.usesSalary) R.string.planned_purchases_basis_salary else R.string.planned_purchases_basis_income,
                        forecast.basisMonths,
                    ))
                    val first = planner.historyPeriods.firstOrNull()
                    val last = planner.historyPeriods.lastOrNull()
                    if (first != null && last != null) {
                        PlannerCaption(stringResource(
                            R.string.planned_purchases_basis_range,
                            purchaseDate(first.start),
                            purchaseDate(last.endInclusive),
                        ))
                    }
                }
                val targetLabel = if (rates != null && rates.withPlans < target) {
                    R.string.planned_purchases_below_target
                } else {
                    R.string.planned_purchases_protecting
                }
                PlannerCaption(stringResource(targetLabel, purchaseRate(target)))
                PlannerCaption(stringResource(R.string.planned_purchases_forecast_actuals_explanation))
                val firstShortfall = months.firstOrNull { it.remainingFunds?.signum() == -1 }
                if (firstShortfall != null) {
                    Text(
                        stringResource(R.string.planned_purchases_range_shortfall,
                            CurrencyFormatter.formatCurrency(checkNotNull(firstShortfall.remainingFunds).abs(), planner.currency),
                            purchaseMonth(firstShortfall.month)),
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
        }
    }
}

@Composable
internal fun PurchaseRateValues(rates: PurchaseRateComparison) {
    Row(horizontalArrangement = Arrangement.spacedBy(Spacing.md), modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.weight(1f)) {
            PlannerCaption(stringResource(R.string.planned_purchases_without_plans))
            Text(purchaseRate(rates.withoutPlans), style = MaterialTheme.typography.titleLarge)
        }
        Column(Modifier.weight(1f)) {
            PlannerCaption(stringResource(R.string.planned_purchases_with_plans))
            Text(purchaseRate(rates.withPlans), style = MaterialTheme.typography.titleLarge)
            if (rates.change.signum() != 0) {
                PlannerCaption(stringResource(R.string.planned_purchases_rate_change, decimalRate(rates.change)))
            }
        }
    }
}

@Composable
private fun PurchaseRow(
    planner: PurchasePlanner,
    purchase: PlannedPurchase,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    onMoveUp: (() -> Unit)? = null,
    onMoveDown: (() -> Unit)? = null,
) {
    SpendlyCardV2(modifier = modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(
                modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                    .clickable(role = Role.Button, onClick = onClick).padding(end = Spacing.sm),
                verticalArrangement = Arrangement.spacedBy(Spacing.xs),
            ) {
                Text(purchase.name, style = MaterialTheme.typography.titleMedium)
                val price = CurrencyFormatter.formatCurrency(purchase.price, planner.currency)
                Text(price, style = MaterialTheme.typography.bodyMedium)
                SpendPlanningStatus(planner, purchase)
                val projected = planner.forecast.timings[purchase.id]
                    ?.takeIf { planner.forecast.hasIncomeBaseline && !purchase.hasLink && !purchase.skipped }
                    ?.projectedFundingFraction(purchase.price)
                if (projected != null) {
                    val fill by animateProgressFraction(projected)
                    PlannerCaption(stringResource(R.string.planned_purchases_projected_funding))
                    LinearProgressIndicator(
                        progress = { fill },
                        modifier = Modifier.fillMaxWidth().height(6.dp),
                        drawStopIndicator = {},
                    )
                }
            }
            if (onMoveUp != null || onMoveDown != null) {
                var showActions by remember { mutableStateOf(false) }
                Box {
                    IconButton(onClick = { showActions = true }) {
                        Icon(Icons.Default.MoreVert, stringResource(R.string.planned_purchases_queue_actions, purchase.name))
                    }
                    DropdownMenu(expanded = showActions, onDismissRequest = { showActions = false }) {
                        if (onMoveUp != null) {
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.planned_purchases_move_up, purchase.name)) },
                                onClick = {
                                    showActions = false
                                    onMoveUp()
                                },
                            )
                        }
                        if (onMoveDown != null) {
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.planned_purchases_move_down, purchase.name)) },
                                onClick = {
                                    showActions = false
                                    onMoveDown()
                                },
                            )
                        }
                    }
                }
            } else {
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, modifier = Modifier.size(24.dp))
            }
        }
    }
}

@Composable
internal fun SpendPlanningStatus(
    planner: PurchasePlanner,
    purchase: PlannedPurchase,
    forecast: PurchaseForecast = planner.forecast,
    compact: Boolean = false,
    explainPace: Boolean = false,
) {
    val timing = forecast.timings[purchase.id]
    val estimate = remember(planner, purchase, forecast) { planner.estimateSpend(purchase, forecast) }
    val savingsEstimate = remember(planner, purchase, estimate, compact) {
        if (estimate == null && !compact) planner.estimateFromProjectedSavings(purchase) else null
    }
    val requiredBy = purchase.requiredBy
    val shortfall = timing?.shortfall
    val directEstimate = estimate?.scenario == SpendDateScenario.AS_PLANNED
    val recentRate = forecast.recentSavingsRate
    val protectedRate = planner.currentProtectedRate
    val showPaceShortfall = explainPace && estimate == null &&
        recentRate != null && recentRate <= protectedRate.toBigDecimal()
    val hasRequiredShortfall = shortfall != null && requiredBy != null
    val compactDeadlineWarning = compact && hasRequiredShortfall && timing?.overdue != true
    if (showPaceShortfall && savingsEstimate == null) {
        PlannerCaption(stringResource(
            R.string.planned_spend_no_room_at_recent_pace,
            purchaseRate(checkNotNull(recentRate)),
            protectedRateLabel(protectedRate),
        ))
    }
    when {
        compactDeadlineWarning -> Text(
            stringResource(
                R.string.planned_purchases_short_by,
                CurrencyFormatter.formatCurrency(checkNotNull(shortfall), planner.currency),
                purchaseDate(checkNotNull(requiredBy)),
            ),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.error,
        )
        requiredBy != null || (!directEstimate &&
            ((!showPaceShortfall && savingsEstimate == null) || purchase.plannedFor != null)) ->
            PlannerCaption(purchaseStatus(planner, purchase, forecast))
    }

    if (hasRequiredShortfall && !compactDeadlineWarning) {
        val warning = if (timing?.overdue == true) {
            R.string.planned_purchases_required_shortfall
        } else {
            R.string.planned_purchases_required_shortfall_summary
        }
        Text(
            stringResource(
                warning,
                CurrencyFormatter.formatCurrency(checkNotNull(shortfall), planner.currency),
            ),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.error,
        )
    } else if (timing?.conflictsWithEssential == true) {
        Text(
            stringResource(R.string.planned_purchases_essential_conflict),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.error,
        )
    }

    if (!showPaceShortfall && !directEstimate && !compact && shortfall == null) {
        when {
            requiredBy != null && timing == null -> PlannerCaption(stringResource(
                if (forecast.hasIncomeBaseline) R.string.planned_purchases_beyond_forecast else R.string.planned_purchases_no_history,
            ))
            purchase.plannedFor != null && timing?.month != null && !timing.overdue && !timing.conflictsWithEssential ->
                PlannerCaption(stringResource(
                    if (forecast.hasIncomeBaseline) R.string.planned_spend_timing_target_gap else R.string.planned_purchases_no_history,
                ))
        }
    }

    if (estimate != null && !compactDeadlineWarning) {
        val afterRequiredDate = requiredBy != null && estimate.date > requiredBy
        val afterPreferredMonth = purchase.neededBy?.let { YearMonth.from(estimate.date) > it } == true
        val label = when {
            afterRequiredDate && estimate.scenario == SpendDateScenario.SET_ASIDE ->
                R.string.planned_spend_date_set_aside_late
            afterRequiredDate -> R.string.planned_spend_date_late
            estimate.scenario == SpendDateScenario.SET_ASIDE -> R.string.planned_spend_date_set_aside
            estimate.scenario == SpendDateScenario.FLEXIBLE -> R.string.planned_spend_date_flexible
            else -> R.string.planned_spend_date
        }
        Text(
            stringResource(label, purchaseDate(estimate.date), protectedRateLabel(estimate.protectedRate)),
            style = MaterialTheme.typography.bodySmall,
            color = when {
                afterRequiredDate || afterPreferredMonth -> MaterialTheme.colorScheme.error
                estimate.scenario == SpendDateScenario.AS_PLANNED -> MaterialTheme.colorScheme.primary
                else -> MaterialTheme.colorScheme.onSurfaceVariant
            },
        )
    }
    if (savingsEstimate != null) {
        val date = savingsEstimate.date
        val isLate = requiredBy != null && date > requiredBy
        PlannerCaption(stringResource(R.string.planned_spend_no_date_at_target, protectedRateLabel(protectedRate)))
        Text(
            stringResource(
                if (isLate) R.string.planned_spend_projected_savings_late else R.string.planned_spend_projected_savings,
                purchaseDate(date),
            ),
            style = MaterialTheme.typography.bodySmall,
            color = if (isLate) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
    val neededBy = purchase.neededBy
    val fundingMonth = (estimate ?: savingsEstimate)?.date?.let(YearMonth::from) ?: timing?.month
    if (!compact && !purchase.hasLink && !purchase.skipped &&
        neededBy != null && (fundingMonth == null || fundingMonth > neededBy)
    ) {
        PlannerCaption(stringResource(R.string.planned_purchases_deadline_missed, purchaseMonth(neededBy)))
    }
}

@Composable
internal fun purchaseStatus(
    planner: PurchasePlanner,
    purchase: PlannedPurchase,
    forecast: PurchaseForecast = planner.forecast,
): String {
    val timing = forecast.timings[purchase.id]
    val recorded = planner.recordedAmounts[purchase.id]
    return when {
        purchase.skipped -> stringResource(R.string.planned_purchases_skipped)
        purchase.hasLink && recorded != null -> stringResource(
            R.string.planned_purchases_completed, CurrencyFormatter.formatCurrency(recorded, planner.currency),
        )
        purchase.hasLink -> stringResource(R.string.planned_purchases_missing_link)
        purchase.requiredBy != null -> stringResource(
            if (timing?.overdue == true) R.string.planned_purchases_required_overdue else R.string.planned_purchases_required_date,
            purchaseDate(purchase.requiredBy),
        )
        timing?.overdue == true && purchase.plannedFor != null ->
            stringResource(R.string.planned_purchases_overdue, purchaseMonth(purchase.plannedFor))
        purchase.plannedFor != null && timing?.shortfall != null -> stringResource(
            R.string.planned_purchases_pinned_shortfall, purchaseMonth(purchase.plannedFor),
            CurrencyFormatter.formatCurrency(timing.shortfall, planner.currency),
        )
        purchase.plannedFor != null ->
            stringResource(R.string.planned_purchases_pinned, purchaseMonth(purchase.plannedFor))
        !forecast.hasIncomeBaseline -> stringResource(R.string.planned_purchases_no_history)
        purchase.fundingSource == PurchaseFundingSource.MONTHLY_SPENDABLE && purchase.plannedFor == null ->
            stringResource(R.string.planned_purchases_monthly_no_fit)
        else -> stringResource(R.string.planned_purchases_beyond_forecast)
    }
}

@Composable
internal fun PurchaseScheduleNotes(
    planner: PurchasePlanner,
    purchase: PlannedPurchase,
    forecast: PurchaseForecast = planner.forecast,
) {
    if (purchase.skipped || purchase.hasLink) return
    val timing = forecast.timings[purchase.id]
    val due = purchase.requiredBy ?: return
    val fundingMonth = timing?.fundingMonth
    if (timing == null || fundingMonth == null) return
    if (!timing.overdue && timing.month != null && timing.month < YearMonth.from(due)) {
        PlannerCaption(stringResource(R.string.planned_purchases_payment_month, purchaseMonth(timing.month)))
    }
    if (fundingMonth < forecast.months.first().month && purchase.fundingSource == PurchaseFundingSource.MONTHLY_SPENDABLE) {
        PlannerCaption(stringResource(R.string.planned_purchases_monthly_closed))
    } else if (!timing.overdue && timing.month != null && fundingMonth < timing.month) {
        val text = if (fundingMonth < forecast.months.first().month) {
            stringResource(R.string.planned_purchases_funding_available)
        } else {
            stringResource(R.string.planned_purchases_funding_month, purchaseMonth(fundingMonth))
        }
        PlannerCaption(text)
    }
}

internal fun purchaseCategoryLabel(category: PlannedPurchaseCategory): Int = when (category) {
    PlannedPurchaseCategory.ESSENTIAL -> R.string.planned_purchases_essential
    PlannedPurchaseCategory.OPTIONAL -> R.string.planned_purchases_optional
}

internal fun purchaseFundingLabel(source: PurchaseFundingSource): Int = when (source) {
    PurchaseFundingSource.SET_ASIDE -> R.string.planned_purchases_set_aside
    PurchaseFundingSource.MONTHLY_SPENDABLE -> R.string.planned_purchases_monthly_spendable
}

@Composable
internal fun PlannerCaption(text: String) = Text(
    text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
)

@Composable
private fun PlannerSection(title: Int) = Text(
    stringResource(title), style = MaterialTheme.typography.titleSmall,
    modifier = Modifier.padding(top = Spacing.sm),
)

@Composable
internal fun purchaseRate(rate: BigDecimal): String = stringResource(R.string.planned_purchases_rate, decimalRate(rate))

@Composable
private fun protectedRateLabel(rate: Int): String =
    stringResource(R.string.planned_purchases_rate, NumberFormat.getIntegerInstance().format(rate))

private fun decimalRate(rate: BigDecimal): String = NumberFormat.getNumberInstance().apply {
    minimumFractionDigits = 1
    maximumFractionDigits = 1
}.format(rate)

internal fun purchaseMonth(month: YearMonth): String = month.format(DateTimeFormatter.ofPattern("LLLL y", Locale.getDefault()))

internal fun purchaseDate(date: LocalDate): String = date.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM))

@Composable
private fun purchaseRange(first: YearMonth, last: YearMonth): String = if (first == last) {
    purchaseMonth(first)
} else {
    stringResource(R.string.planned_purchases_forecast_range, purchaseMonth(first), purchaseMonth(last))
}
