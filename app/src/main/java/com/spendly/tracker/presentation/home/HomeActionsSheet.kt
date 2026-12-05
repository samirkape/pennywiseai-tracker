package com.spendly.tracker.presentation.home

import android.view.HapticFeedbackConstants
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Savings
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.ShoppingBag
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.PreviewParameter
import androidx.compose.ui.tooling.preview.PreviewParameterProvider
import androidx.compose.ui.unit.dp
import com.spendly.tracker.R
import com.spendly.tracker.ui.components.SegmentedSection
import com.spendly.tracker.ui.components.SettingsRow
import com.spendly.tracker.ui.preview.SpendlyThemePreviews
import com.spendly.tracker.ui.theme.SpendlyBadgeTokens
import com.spendly.tracker.ui.theme.SpendlyTheme

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeActionsSheet(
    visible: Boolean,
    isScanning: Boolean,
    smsAllowed: Boolean,
    onGrantSms: () -> Unit,
    onDismiss: () -> Unit,
    onRefresh: () -> Unit,
    onAdd: () -> Unit,
    onSearch: () -> Unit,
    onBudgets: () -> Unit,
    onAnalytics: () -> Unit,
    onFullResync: () -> Unit,
    onAddPurchase: (() -> Unit)? = null,
) {
    if (!visible) return
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
    ) {
        HomeActionsContent(
            isScanning, smsAllowed, onGrantSms, onDismiss, onRefresh, onAdd,
            onSearch, onBudgets, onAnalytics, onFullResync, onAddPurchase,
        )
    }
}

@Composable
private fun HomeActionsContent(
    isScanning: Boolean,
    smsAllowed: Boolean,
    onGrantSms: () -> Unit,
    onDismiss: () -> Unit,
    onRefresh: () -> Unit,
    onAdd: () -> Unit,
    onSearch: () -> Unit,
    onBudgets: () -> Unit,
    onAnalytics: () -> Unit,
    onFullResync: () -> Unit,
    onAddPurchase: (() -> Unit)?,
) {
    val view = LocalView.current
    fun open(action: () -> Unit) {
        view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
        onDismiss()
        action()
    }

    val gap = MaterialTheme.colorScheme.surfaceContainerHigh
    Column(
        modifier = Modifier.verticalScroll(rememberScrollState()).padding(start = 16.dp, end = 16.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        SegmentedSection(
            header = stringResource(R.string.home_actions_title),
            gapColor = gap,
            items = buildList {
                add {
                    SettingsRow(
                        title = stringResource(
                            when {
                                isScanning -> R.string.home_scan_running
                                !smsAllowed -> R.string.home_grant_sms_access
                                else -> R.string.home_action_refresh
                            },
                        ),
                        icon = if (smsAllowed) Icons.Rounded.Sync else Icons.Rounded.Lock,
                        badgeToken = SpendlyBadgeTokens.automation,
                        subtitle = stringResource(
                            if (smsAllowed) R.string.home_action_refresh_subtitle else R.string.home_sms_scope_short,
                        ),
                        enabled = !isScanning,
                        onClick = { open(if (smsAllowed) onRefresh else onGrantSms) },
                    )
                }
                add {
                    SettingsRow(
                        stringResource(R.string.home_action_add), Icons.Rounded.Add, SpendlyBadgeTokens.finance,
                        onClick = { open(onAdd) },
                    )
                }
                if (onAddPurchase != null) add {
                    SettingsRow(
                        stringResource(R.string.planned_purchases_add), Icons.Rounded.ShoppingBag, SpendlyBadgeTokens.finance,
                        onClick = { open(onAddPurchase) },
                    )
                }
                add {
                    SettingsRow(
                        stringResource(R.string.home_action_search), Icons.Rounded.Search, SpendlyBadgeTokens.data,
                        onClick = { open(onSearch) },
                    )
                }
                add {
                    SettingsRow(
                        stringResource(R.string.home_action_budgets), Icons.Rounded.Savings, SpendlyBadgeTokens.finance,
                        onClick = { open(onBudgets) },
                    )
                }
                add {
                    SettingsRow(
                        stringResource(R.string.home_action_analytics), Icons.Rounded.BarChart, SpendlyBadgeTokens.finance,
                        onClick = { open(onAnalytics) },
                    )
                }
            },
        )
        SegmentedSection(header = "", gapColor = gap, items = listOf {
            SettingsRow(
                title = stringResource(R.string.home_action_full_resync),
                icon = Icons.Rounded.Sync,
                badgeToken = SpendlyBadgeTokens.automation,
                subtitle = stringResource(R.string.home_action_full_resync_subtitle),
                enabled = smsAllowed && !isScanning,
                onClick = { open(onFullResync) },
            )
        })
    }
}

internal enum class HomeActionsPreviewCase { Ready, Scanning, PermissionOff, PlannerUnavailable }

internal class HomeActionsPreviewProvider : PreviewParameterProvider<HomeActionsPreviewCase> {
    override val values = HomeActionsPreviewCase.entries.asSequence()
}

@SpendlyThemePreviews
@Composable
private fun HomeActionsPreview(@PreviewParameter(HomeActionsPreviewProvider::class) state: HomeActionsPreviewCase) {
    SpendlyTheme {
        Surface(color = MaterialTheme.colorScheme.surfaceContainerHigh) {
            HomeActionsContent(
                isScanning = state == HomeActionsPreviewCase.Scanning,
                smsAllowed = state != HomeActionsPreviewCase.PermissionOff,
                onGrantSms = {}, onDismiss = {}, onRefresh = {}, onAdd = {},
                onSearch = {}, onBudgets = {}, onAnalytics = {}, onFullResync = {},
                onAddPurchase = if (state == HomeActionsPreviewCase.PlannerUnavailable) null else ({ }),
            )
        }
    }
}
