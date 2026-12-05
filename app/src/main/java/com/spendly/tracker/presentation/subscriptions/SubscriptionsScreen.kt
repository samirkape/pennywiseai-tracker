package com.spendly.tracker.presentation.subscriptions

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.spendly.tracker.R
import com.spendly.tracker.data.database.entity.SubscriptionEntity
import com.spendly.tracker.data.repository.SubscriptionRepository
import com.spendly.tracker.domain.model.PrepaidPlanState
import com.spendly.tracker.domain.model.coverageState
import com.spendly.tracker.presentation.prepaid.PrepaidExpensesViewModel
import com.spendly.tracker.presentation.prepaid.PrepaidPaymentPicker
import com.spendly.tracker.presentation.prepaid.SelectedPrepaidPayment
import com.spendly.tracker.ui.components.SpendlyEmptyState
import com.spendly.tracker.ui.components.ListItemPosition
import com.spendly.tracker.ui.components.SpendlyFilterChip
import com.spendly.tracker.ui.components.SpendlyStandardScaffold
import com.spendly.tracker.ui.components.cards.SectionHeaderV2
import com.spendly.tracker.ui.theme.Dimensions
import com.spendly.tracker.ui.theme.Spacing
import java.time.LocalDate
import java.time.temporal.ChronoUnit

private enum class SubscriptionFilter(val label: Int) {
    ALL(R.string.subscriptions_filter_all),
    RECURRING(R.string.subscriptions_filter_recurring),
    PREPAID(R.string.subs_prepaid_badge)
}

@OptIn(ExperimentalFoundationApi::class, ExperimentalMaterial3Api::class)
@Composable
fun SubscriptionsScreen(
    viewModel: SubscriptionsViewModel = hiltViewModel(),
    prepaidViewModel: PrepaidExpensesViewModel = hiltViewModel(),
    startOnPrepaid: Boolean = false,
    onNavigateBack: () -> Unit = {},
    onAddSubscriptionClick: () -> Unit = {},
    onAddPrepaidClick: () -> Unit = {},
    onOpenPrepaidPlan: (Long) -> Unit = {}
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val categoryIcons by viewModel.categoryIcons.collectAsStateWithLifecycle()
    val suggestions by viewModel.suggestions.collectAsStateWithLifecycle()
    val reviewingSuggestion by viewModel.reviewingSuggestion.collectAsStateWithLifecycle()
    val suggestionMessage by viewModel.suggestionMessage.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    val resources = LocalResources.current
    var filter by rememberSaveable(startOnPrepaid) {
        mutableStateOf(if (startOnPrepaid) SubscriptionFilter.PREPAID else SubscriptionFilter.ALL)
    }
    var historyOpen by rememberSaveable { mutableStateOf(false) }
    var showReview by rememberSaveable { mutableStateOf(false) }
    var showAdd by rememberSaveable { mutableStateOf(false) }
    var showPaymentPicker by rememberSaveable { mutableStateOf(false) }
    var detailsId by rememberSaveable { mutableStateOf<Long?>(null) }
    var showCostDetails by rememberSaveable { mutableStateOf(false) }
    var editing by remember { mutableStateOf<SubscriptionEntity?>(null) }
    var deleteTarget by remember { mutableStateOf<SubscriptionEntity?>(null) }

    LaunchedEffect(suggestionMessage) {
        suggestionMessage?.let {
            snackbar.showSnackbar(resources.getString(it), duration = SnackbarDuration.Short)
            viewModel.clearSuggestionMessage()
        }
    }
    LaunchedEffect(suggestions.isEmpty(), reviewingSuggestion) {
        if (suggestions.isEmpty() && reviewingSuggestion == null) showReview = false
    }
    LaunchedEffect(state.lastHiddenSubscription) {
        state.lastHiddenSubscription?.let {
            val result = snackbar.showSnackbar(
                resources.getString(R.string.subs_snackbar_hidden, it.merchantName),
                resources.getString(R.string.subs_snackbar_undo),
                duration = SnackbarDuration.Short
            )
            if (result == SnackbarResult.ActionPerformed) viewModel.undoHide() else viewModel.clearHiddenSubscription()
        }
    }

    val groups = remember(state.activeSubscriptions, state.prepaidPlans, state.today, filter) {
        val today = state.today
        val timeline = buildList<SubscriptionEntry> {
            if (filter != SubscriptionFilter.PREPAID) {
                state.activeSubscriptions.forEach { subscription ->
                    add(SubscriptionEntry.Recurring(subscription, subscription.nextPaymentDate?.let { nextMonthlyPayment(it, today) }))
                }
            }
            if (filter != SubscriptionFilter.RECURRING) {
                state.prepaidPlans.forEach { plan ->
                    add(SubscriptionEntry.Prepaid(plan, plan.coverageState(today)))
                }
            }
        }
        val comparator = compareBy<SubscriptionEntry, LocalDate?>(nullsLast()) { it.date }
            .thenBy(String.CASE_INSENSITIVE_ORDER) { it.merchant }
        timeline.sortedWith(comparator).groupBy { item ->
            when (item) {
                is SubscriptionEntry.Recurring -> {
                    val due = item.date?.let { ChronoUnit.DAYS.between(today, it) in 0..7 } == true
                    if (due) R.string.subscriptions_upcoming else R.string.prepaid_active
                }
                is SubscriptionEntry.Prepaid -> when (item.state) {
                    PrepaidPlanState.EXPIRING -> R.string.subscriptions_upcoming
                    PrepaidPlanState.ACTIVE -> R.string.prepaid_active
                    PrepaidPlanState.SCHEDULED -> R.string.prepaid_scheduled
                    else -> R.string.prepaid_history
                }
            }
        }
    }

    val showSuggestions = filter != SubscriptionFilter.PREPAID && suggestions.isNotEmpty()
    val recurringCount = if (filter == SubscriptionFilter.PREPAID) 0 else state.activeSubscriptions.size
    val prepaidCount = if (filter == SubscriptionFilter.RECURRING) 0 else state.activePrepaidCount
    val recurringCosts = if (recurringCount == 0) emptyList() else state.recurringCosts
    val prepaidCosts = if (prepaidCount == 0) emptyList() else state.prepaidCosts
    val addLabel = if (filter == SubscriptionFilter.PREPAID) R.string.prepaid_add else R.string.subs_fab_add_cd
    val onAdd = {
        when (filter) {
            SubscriptionFilter.ALL -> showAdd = true
            SubscriptionFilter.RECURRING -> onAddSubscriptionClick()
            SubscriptionFilter.PREPAID -> showPaymentPicker = true
        }
    }

    SpendlyStandardScaffold(
        title = stringResource(R.string.subs_screen_title),
        onNavigateBack = onNavigateBack,
        actions = {
            IconButton(onClick = onAdd) {
                Icon(Icons.Outlined.Add, contentDescription = stringResource(addLabel))
            }
        },
        snackbarHost = { SnackbarHost(snackbar) }
    ) { padding ->
        Box(
            modifier = Modifier.fillMaxSize().padding(padding).consumeWindowInsets(padding),
            contentAlignment = Alignment.TopCenter
        ) {
            if (state.isLoading) {
                CircularProgressIndicator(Modifier.align(Alignment.Center))
            } else {
                key(filter) {
                    LazyColumn(
                        modifier = Modifier.widthIn(max = 640.dp).fillMaxSize(),
                        contentPadding = PaddingValues(
                            start = Dimensions.Padding.content,
                            end = Dimensions.Padding.content,
                            top = Spacing.md,
                            bottom = Spacing.lg
                        )
                    ) {
                        if (recurringCount + prepaidCount > 0) {
                            item(key = "summary") {
                                SubscriptionSummary(
                                    recurring = recurringCosts,
                                    prepaid = prepaidCosts,
                                    activeCount = recurringCount + prepaidCount,
                                    prices = state.prices,
                                    onOpen = { showCostDetails = true }
                                )
                            }
                            item(key = "summary_gap") { Spacer(Modifier.height(Spacing.sm)) }
                        }
                        stickyHeader(key = "subscription_filters") {
                            SubscriptionFilterBar(filter) { filter = it }
                        }
                        if (showSuggestions) {
                            item(key = "subscription_review") {
                                Box(Modifier.padding(top = Spacing.sm)) {
                                    SubscriptionReviewPrompt(suggestions.size) { showReview = true }
                                }
                            }
                        }
                        if (groups.isEmpty() && !showSuggestions) {
                            item(key = "empty") {
                                val (title, description) = when (filter) {
                                    SubscriptionFilter.ALL -> R.string.subscriptions_empty to R.string.subscriptions_empty_description
                                    SubscriptionFilter.RECURRING -> R.string.subscriptions_empty_recurring to R.string.subscriptions_empty_recurring_description
                                    SubscriptionFilter.PREPAID -> R.string.prepaid_empty_title to R.string.prepaid_empty_body
                                }
                                Box(
                                    modifier = Modifier.fillParentMaxHeight(0.72f).fillMaxWidth(),
                                    contentAlignment = Alignment.Center
                                ) {
                                    SpendlyEmptyState(
                                        icon = Icons.Outlined.Subscriptions,
                                        headline = stringResource(title),
                                        description = stringResource(description),
                                        actionLabel = stringResource(addLabel),
                                        onAction = onAdd
                                    )
                                }
                            }
                        }
                        listOf(
                            R.string.subscriptions_upcoming, R.string.prepaid_active,
                            R.string.prepaid_scheduled, R.string.prepaid_history
                        ).forEach { section ->
                            val entries = groups[section].orEmpty()
                            if (entries.isEmpty()) return@forEach
                            val history = section == R.string.prepaid_history
                            item(key = section) {
                                if (history) {
                                    TextButton(
                                        onClick = { historyOpen = !historyOpen },
                                        modifier = Modifier.padding(top = Spacing.sm)
                                    ) {
                                        Icon(
                                            if (historyOpen) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                                            contentDescription = null
                                        )
                                        Spacer(Modifier.width(Spacing.xs))
                                        Text(stringResource(R.string.subscriptions_history_count, entries.size))
                                    }
                                } else {
                                    SectionHeaderV2(
                                        title = stringResource(section),
                                        modifier = Modifier.padding(top = Spacing.sm),
                                        action = {
                                            Text(
                                                stringResource(R.string.subscriptions_monthly_column),
                                                style = MaterialTheme.typography.labelMedium,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    )
                                }
                            }
                            if (!history || historyOpen) {
                                val rows = if (history) entries.asReversed() else entries
                                itemsIndexed(rows, key = { _, entry -> entry.key }) { index, entry ->
                                    SubscriptionListRow(
                                        item = entry,
                                        today = state.today,
                                        prices = state.prices,
                                        categoryIcons = categoryIcons,
                                        position = ListItemPosition.from(index, rows.size),
                                        modifier = Modifier.animateItem(),
                                        onClick = {
                                            when (entry) {
                                                is SubscriptionEntry.Recurring -> detailsId = entry.subscription.id
                                                is SubscriptionEntry.Prepaid -> onOpenPrepaidPlan(entry.plan.id)
                                            }
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showCostDetails) {
        SubscriptionCostDetails(recurringCosts, prepaidCosts, state.prices) { showCostDetails = false }
    }

    if (showReview) {
        suggestions.firstOrNull()?.let { suggestion ->
            SubscriptionReviewSheet(
                suggestion = suggestion,
                count = suggestions.size,
                isSaving = reviewingSuggestion != null,
                onDismiss = { showReview = false },
                onDecision = { viewModel.reviewSuggestion(suggestion, it) }
            )
        }
    }
    if (showAdd) {
        AddSubscriptionSheet(
            onDismiss = { showAdd = false },
            onRecurring = {
                showAdd = false
                onAddSubscriptionClick()
            },
            onPrepaid = {
                showAdd = false
                showPaymentPicker = true
            }
        )
    }
    if (showPaymentPicker) {
        PrepaidPaymentPicker(
            viewModel = prepaidViewModel,
            title = stringResource(R.string.prepaid_add),
            onDismiss = { showPaymentPicker = false },
            onCreateNew = { showPaymentPicker = false; onAddPrepaidClick() },
            onSelect = { showPaymentPicker = false; prepaidViewModel.selectPayment(it) }
        )
    } else {
        SelectedPrepaidPayment(prepaidViewModel, onSaved = onOpenPrepaidPlan, onChangePayment = { showPaymentPicker = true })
    }

    detailsId?.let { id ->
        state.activeSubscriptions.firstOrNull { it.id == id }?.let { subscription ->
            RecurringSubscriptionDetails(
                subscription,
                today = state.today,
                categoryIcon = categoryIcons[subscription.category],
                onDismiss = { detailsId = null },
                onEdit = { detailsId = null; editing = subscription },
                onHide = { detailsId = null; viewModel.hideSubscription(subscription.id) },
                onDelete = { detailsId = null; deleteTarget = subscription }
            )
        }
    }
    editing?.let {
        SubscriptionEditDialog(it, onDismiss = { editing = null }) { updated ->
            viewModel.saveSubscriptionEdits(updated)
            editing = null
        }
    }
    deleteTarget?.let { subscription ->
        AlertDialog(
            onDismissRequest = { deleteTarget = null },
            title = { Text(stringResource(R.string.subs_delete_title)) },
            text = {
                val message = stringResource(R.string.subs_delete_message, subscription.merchantName)
                val hint = if (subscription.bankName == SubscriptionRepository.MANUAL_SUBSCRIPTION_BANK) {
                    "\n\n" + stringResource(R.string.subs_delete_message_recurring_hint)
                } else ""
                Text(message + hint)
            },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.deleteSubscriptionPermanently(subscription.id)
                    deleteTarget = null
                }) { Text(stringResource(R.string.subs_delete_confirm)) }
            },
            dismissButton = {
                TextButton(onClick = { deleteTarget = null }) { Text(stringResource(R.string.subs_action_cancel)) }
            }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SubscriptionFilterBar(selected: SubscriptionFilter, onSelect: (SubscriptionFilter) -> Unit) {
    Surface(color = MaterialTheme.colorScheme.background, modifier = Modifier.fillMaxWidth()) {
        FlowRow(
            modifier = Modifier.fillMaxWidth().selectableGroup(),
            horizontalArrangement = Arrangement.spacedBy(Spacing.sm)
        ) {
            SubscriptionFilter.entries.forEach { option ->
                SpendlyFilterChip(
                    label = stringResource(option.label),
                    selected = selected == option,
                    onClick = { onSelect(option) }
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AddSubscriptionSheet(onDismiss: () -> Unit, onRecurring: () -> Unit, onPrepaid: () -> Unit) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = Dimensions.Padding.content).padding(bottom = Spacing.md),
            verticalArrangement = Arrangement.spacedBy(Spacing.sm)
        ) {
            Text(stringResource(R.string.subscriptions_add_type), style = MaterialTheme.typography.titleLarge)
            ListItem(
                modifier = Modifier.clickable(role = Role.Button, onClick = onRecurring),
                headlineContent = { Text(stringResource(R.string.subscriptions_filter_recurring)) },
                supportingContent = { Text(stringResource(R.string.subscriptions_recurring_description)) },
                leadingContent = { Icon(Icons.Outlined.Repeat, contentDescription = null) },
                trailingContent = { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null) }
            )
            ListItem(
                modifier = Modifier.clickable(role = Role.Button, onClick = onPrepaid),
                headlineContent = { Text(stringResource(R.string.subs_prepaid_badge)) },
                supportingContent = { Text(stringResource(R.string.subscriptions_prepaid_description)) },
                leadingContent = { Icon(Icons.Outlined.CalendarMonth, contentDescription = null) },
                trailingContent = { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null) }
            )
        }
    }
}
