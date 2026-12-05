package com.spendly.tracker.presentation.subscriptions

import android.text.format.DateFormat
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.spendly.tracker.R
import com.spendly.tracker.data.database.entity.SubscriptionEntity
import com.spendly.tracker.data.repository.SubscriptionRepository
import com.spendly.tracker.domain.model.PrepaidPlanState
import com.spendly.tracker.domain.model.monthlyEquivalent
import com.spendly.tracker.presentation.prepaid.formatPrepaidDate
import com.spendly.tracker.presentation.prepaid.prepaidCountdown
import com.spendly.tracker.ui.components.BrandIcon
import com.spendly.tracker.ui.components.GroupedListItem
import com.spendly.tracker.ui.components.ListItemPosition
import com.spendly.tracker.ui.components.listItemPadding
import com.spendly.tracker.ui.components.toShape
import com.spendly.tracker.ui.components.cards.SpendlyCardV2
import com.spendly.tracker.ui.theme.Dimensions
import com.spendly.tracker.ui.theme.Spacing
import com.spendly.tracker.ui.theme.spendAmber
import com.spendly.tracker.ui.theme.spendAmberBg
import com.spendly.tracker.utils.CurrencyFormatter
import java.math.BigDecimal
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit

@Composable
internal fun subscriptionAmountLabel(amount: SubscriptionAmount, includeCode: Boolean = false): String {
    val formatted = CurrencyFormatter.formatCurrency(amount.value, amount.currency)
    return if (includeCode) stringResource(R.string.subscriptions_amount_currency_code, formatted, amount.currency)
    else formatted
}

@Composable
internal fun SubscriptionListRow(
    item: SubscriptionEntry,
    today: LocalDate,
    prices: SubscriptionPrices,
    categoryIcons: Map<String, String?>,
    position: ListItemPosition,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    val daysUntil = item.date?.let { ChronoUnit.DAYS.between(today, it) }
    val (subtitle, amount) = when (item) {
        is SubscriptionEntry.Recurring ->
            recurringDateLabel(item.date, today) to prices.amount(item.subscription.amount, item.subscription.currency)
        is SubscriptionEntry.Prepaid -> {
            val status = when (item.state) {
                PrepaidPlanState.ACTIVE, PrepaidPlanState.EXPIRING -> prepaidEndLabel(daysUntil ?: 0)
                else -> prepaidCountdown(item.plan, today)
            }
            status to prices.amount(item.plan.monthlyEquivalent, item.plan.currency)
        }
    }
    val category = when (item) {
        is SubscriptionEntry.Recurring -> item.subscription.category
        is SubscriptionEntry.Prepaid -> item.plan.category
    }
    val isPrepaid = item is SubscriptionEntry.Prepaid
    val cost = subscriptionAmountLabel(amount)
    val visibleCost = if (isPrepaid) stringResource(R.string.subscriptions_approximate_amount, cost) else cost
    val spokenCost = stringResource(
        if (isPrepaid) R.string.subscriptions_prepaid_accessible_amount else R.string.subscriptions_recurring_accessible_amount,
        cost
    )
    val upcoming = when (item) {
        is SubscriptionEntry.Recurring -> true
        is SubscriptionEntry.Prepaid -> item.state == PrepaidPlanState.EXPIRING
    }
    val imminent = upcoming && daysUntil != null && daysUntil in 0..3
    GroupedListItem(
        modifier = modifier,
        headline = {
            Text(
                item.merchant,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        },
        supporting = {
            if (imminent) {
                Surface(
                    shape = MaterialTheme.shapes.extraSmall,
                    color = if (daysUntil == 0L) colors.errorContainer else colors.spendAmberBg,
                    contentColor = if (daysUntil == 0L) colors.onErrorContainer else colors.spendAmber
                ) {
                    Text(
                        subtitle,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp),
                        style = MaterialTheme.typography.labelSmall
                    )
                }
            } else {
                Text(subtitle)
            }
        },
        leading = {
            BrandIcon(
                merchantName = item.merchant,
                size = 32.dp,
                categoryOverride = category,
                iconKey = categoryIcons[category]
            )
        },
        trailing = {
            Text(
                visibleCost,
                modifier = Modifier.widthIn(max = 116.dp).clearAndSetSemantics { contentDescription = spokenCost },
                style = MaterialTheme.typography.titleSmall.copy(fontFeatureSettings = "tnum"),
                fontWeight = FontWeight.Medium,
                textAlign = TextAlign.End
            )
        },
        shape = position.toShape(),
        padding = PaddingValues(vertical = listItemPadding.calculateTopPadding()),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = Spacing.sm),
        onClick = onClick,
        onClickLabel = stringResource(R.string.subscriptions_open_details)
    )
}

@Composable
private fun recurringDateLabel(date: LocalDate?, today: LocalDate): String {
    if (date == null) return stringResource(R.string.subscriptions_no_billing_date)
    val days = ChronoUnit.DAYS.between(today, date)
    return when (days) {
        0L -> stringResource(R.string.subscriptions_bills_today)
        1L -> stringResource(R.string.subscriptions_bills_tomorrow)
        in 2..7 -> stringResource(R.string.subscriptions_bills_in_days, days.toInt())
        else -> {
            val locale = LocalResources.current.configuration.locales[0]
            val label = when (date.year) {
                today.year -> date.format(DateTimeFormatter.ofPattern(DateFormat.getBestDateTimePattern(locale, "MMMd"), locale))
                else -> formatPrepaidDate(date)
            }
            stringResource(R.string.subscriptions_bills_on, label)
        }
    }
}

@Composable
private fun prepaidEndLabel(days: Long): String = when (days) {
    0L -> stringResource(R.string.prepaid_ends_today)
    1L -> stringResource(R.string.subscriptions_ends_tomorrow)
    else -> stringResource(R.string.subscriptions_ends_in_days, days.toInt())
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun RecurringSubscriptionDetails(
    subscription: SubscriptionEntity,
    today: LocalDate,
    categoryIcon: String?,
    onDismiss: () -> Unit,
    onEdit: () -> Unit,
    onHide: () -> Unit,
    onDelete: () -> Unit
) {
    val isManual = subscription.bankName == SubscriptionRepository.MANUAL_SUBSCRIPTION_BANK
    val notesLabel = stringResource(if (isManual) R.string.subs_item_notes_title else R.string.subs_item_sms_title)
    val next = subscription.nextPaymentDate?.let { nextMonthlyPayment(it, today) }
    var showSms by rememberSaveable(subscription.id) { mutableStateOf(false) }
    var showOptions by remember { mutableStateOf(false) }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState())
                .padding(horizontal = Dimensions.Padding.content).padding(bottom = Spacing.md),
            verticalArrangement = Arrangement.spacedBy(Spacing.md)
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(Spacing.md),
                verticalAlignment = Alignment.CenterVertically
            ) {
                BrandIcon(
                    merchantName = subscription.merchantName,
                    categoryOverride = subscription.category,
                    iconKey = categoryIcon
                )
                Text(
                    subscription.merchantName,
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.weight(1f)
                )
                Box {
                    IconButton(onClick = { showOptions = true }) {
                        Icon(Icons.Outlined.MoreVert, contentDescription = stringResource(R.string.subs_item_menu_cd))
                    }
                    DropdownMenu(expanded = showOptions, onDismissRequest = { showOptions = false }) {
                        DropdownMenuItem(
                            leadingIcon = { Icon(Icons.Outlined.VisibilityOff, contentDescription = null) },
                            text = { Text(stringResource(R.string.subs_item_menu_hide)) },
                            onClick = { showOptions = false; onHide() }
                        )
                        HorizontalDivider()
                        DropdownMenuItem(
                            leadingIcon = { Icon(Icons.Outlined.Delete, contentDescription = null) },
                            text = { Text(stringResource(R.string.subs_item_menu_delete)) },
                            onClick = { showOptions = false; onDelete() },
                            colors = MenuDefaults.itemColors(
                                textColor = MaterialTheme.colorScheme.error,
                                leadingIconColor = MaterialTheme.colorScheme.error
                            )
                        )
                    }
                }
            }
            Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                Text(
                    stringResource(
                        R.string.subscriptions_amount_monthly,
                        CurrencyFormatter.formatCurrency(subscription.amount, subscription.currency)
                    ),
                    style = MaterialTheme.typography.headlineSmall
                )
                Text(
                    next?.let { stringResource(R.string.subs_edit_next_payment, formatPrepaidDate(it)) }
                        ?: stringResource(R.string.subscriptions_no_billing_date),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (!subscription.category.isNullOrBlank()) {
                ListItem(
                    headlineContent = { Text(subscription.category) },
                    leadingContent = { Icon(Icons.Outlined.Category, contentDescription = null) },
                    colors = ListItemDefaults.colors(containerColor = Color.Transparent)
                )
            }
            if (!subscription.bankName.isNullOrBlank() && !isManual) {
                ListItem(
                    headlineContent = { Text(subscription.bankName) },
                    leadingContent = { Icon(Icons.Outlined.AccountBalance, contentDescription = null) },
                    colors = ListItemDefaults.colors(containerColor = Color.Transparent)
                )
            }
            if (!subscription.smsBody.isNullOrBlank()) {
                TextButton(onClick = { showSms = !showSms }) {
                    Text(notesLabel)
                    Icon(if (showSms) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore, contentDescription = null)
                }
                if (showSms) {
                    SpendlyCardV2(modifier = Modifier.fillMaxWidth()) {
                        Text(subscription.smsBody, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
            Button(onClick = onEdit, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                Text(stringResource(R.string.subs_edit_title))
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SubscriptionEditDialog(
    subscription: SubscriptionEntity,
    onDismiss: () -> Unit,
    onSave: (SubscriptionEntity) -> Unit,
) {
    var merchant by remember(subscription.id) { mutableStateOf(subscription.merchantName) }
    var amountText by remember(subscription.id) {
        mutableStateOf(subscription.amount.stripTrailingZeros().toPlainString())
    }
    var category by remember(subscription.id) { mutableStateOf(subscription.category.orEmpty()) }
    var nextDate by remember(subscription.id) {
        mutableStateOf(subscription.nextPaymentDate ?: LocalDate.now().plusMonths(1))
    }
    var showDatePicker by remember { mutableStateOf(false) }
    var amountError by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.subs_edit_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(Spacing.md)) {
                OutlinedTextField(
                    value = merchant,
                    onValueChange = { merchant = it },
                    label = { Text(stringResource(R.string.subs_edit_merchant)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = amountText,
                    onValueChange = { amountText = it; amountError = false },
                    isError = amountError,
                    label = { Text(stringResource(R.string.subs_edit_amount)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = category,
                    onValueChange = { category = it },
                    label = { Text(stringResource(R.string.subs_edit_category_optional)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedButton(onClick = { showDatePicker = true }, modifier = Modifier.fillMaxWidth()) {
                    Text(
                        stringResource(
                            R.string.subs_edit_next_payment,
                            nextDate.format(DateTimeFormatter.ofPattern("MMM d, yyyy")),
                        )
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val amt = runCatching { BigDecimal(amountText.trim()) }.getOrNull()
                    if (merchant.isBlank() || amt == null || amt <= BigDecimal.ZERO) {
                        amountError = true
                        return@TextButton
                    }
                    onSave(
                        subscription.copy(
                            merchantName = merchant.trim(),
                            amount = amt,
                            category = category.trim().ifBlank { null },
                            nextPaymentDate = nextDate,
                            updatedAt = LocalDateTime.now(),
                        )
                    )
                }
            ) { Text(stringResource(R.string.subs_action_save)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.subs_action_cancel)) }
        },
    )
    if (showDatePicker) {
        val millisInitial = nextDate.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
        val datePickerState = rememberDatePickerState(initialSelectedDateMillis = millisInitial)
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        datePickerState.selectedDateMillis?.let { ms ->
                            nextDate = Instant.ofEpochMilli(ms)
                                .atZone(ZoneOffset.UTC).toLocalDate()
                        }
                        showDatePicker = false
                    }
                ) { Text(stringResource(R.string.subs_action_ok)) }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) {
                    Text(stringResource(R.string.subs_action_cancel))
                }
            },
        ) { DatePicker(state = datePickerState) }
    }
}
