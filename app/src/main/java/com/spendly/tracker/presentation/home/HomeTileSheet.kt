package com.spendly.tracker.presentation.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.CalendarToday
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.Savings
import androidx.compose.material.icons.rounded.ShoppingBag
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.PreviewParameter
import androidx.compose.ui.tooling.preview.PreviewParameterProvider
import androidx.compose.ui.unit.dp
import com.spendly.tracker.R
import com.spendly.tracker.domain.model.HomeTile
import com.spendly.tracker.ui.components.SegmentedSection
import com.spendly.tracker.ui.components.SettingsRow
import com.spendly.tracker.ui.preview.SpendlyThemePreviews
import com.spendly.tracker.ui.theme.SpendlyBadgeTokens
import com.spendly.tracker.ui.theme.SpendlyTheme

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun HomeTileSheet(
    hiddenTiles: Set<HomeTile>,
    plannedPurchasesAvailable: Boolean,
    onToggleTile: (HomeTile) -> Unit,
    onDismiss: () -> Unit,
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
    ) {
        HomeTileOptions(hiddenTiles, plannedPurchasesAvailable, onToggleTile, onDismiss)
    }
}

@Composable
private fun HomeTileOptions(
    hiddenTiles: Set<HomeTile>,
    plannedPurchasesAvailable: Boolean,
    onToggleTile: (HomeTile) -> Unit,
    onDismiss: () -> Unit,
) {
    Column(Modifier.padding(horizontal = 16.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(R.string.home_tiles_customize),
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.weight(1f),
            )
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.home_tiles_done)) }
        }
        SegmentedSection(
            header = "",
            gapColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            modifier = Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()).padding(bottom = 24.dp),
            items = HomeTile.entries.filter { plannedPurchasesAvailable || it != HomeTile.PLANNED_PURCHASES }.map { tile ->
                {
                    val (label, icon) = when (tile) {
                        HomeTile.SPENDING_SUMMARY -> R.string.home_tile_spending_summary to Icons.Rounded.Savings
                        HomeTile.PLANNED_PURCHASES -> R.string.planned_purchases_title to Icons.Rounded.ShoppingBag
                        HomeTile.THIS_WEEK -> R.string.home_tile_this_week to Icons.Rounded.CalendarToday
                        HomeTile.LAST_SEVEN_DAYS -> R.string.home_tile_last_seven_days to Icons.Rounded.BarChart
                        HomeTile.SMART_INSIGHTS -> R.string.home_tile_smart_insights to Icons.Rounded.AutoAwesome
                        HomeTile.SUBSCRIPTIONS -> R.string.home_more_stats_subscriptions to Icons.Rounded.Repeat
                        HomeTile.GOALS -> R.string.home_tile_goals to Icons.Rounded.EmojiEvents
                        HomeTile.PREPAID_EXPENSES -> R.string.home_tile_prepaid_expenses to Icons.Rounded.ReceiptLong
                        HomeTile.LOANS -> R.string.home_tile_loans to Icons.Rounded.SwapHoriz
                        HomeTile.TRANSACTION_GROUPS -> R.string.home_tile_transaction_groups to Icons.Rounded.Folder
                    }
                    SettingsRow(
                        title = stringResource(label),
                        icon = icon,
                        badgeToken = if (tile == HomeTile.SMART_INSIGHTS) SpendlyBadgeTokens.automation else SpendlyBadgeTokens.finance,
                        checked = tile !in hiddenTiles,
                        onCheckedChange = { onToggleTile(tile) },
                    )
                }
            },
        )
    }
}

internal enum class HomeTilePreviewCase { Defaults, AllHidden, PlannerUnavailable }

internal class HomeTilePreviewProvider : PreviewParameterProvider<HomeTilePreviewCase> {
    override val values = HomeTilePreviewCase.entries.asSequence()
}

@SpendlyThemePreviews
@Composable
private fun HomeTilesPreview(@PreviewParameter(HomeTilePreviewProvider::class) state: HomeTilePreviewCase) {
    SpendlyTheme {
        Surface(color = MaterialTheme.colorScheme.surfaceContainerHigh) {
            HomeTileOptions(
                hiddenTiles = if (state == HomeTilePreviewCase.AllHidden) HomeTile.entries.toSet() else emptySet(),
                plannedPurchasesAvailable = state != HomeTilePreviewCase.PlannerUnavailable,
                onToggleTile = {},
                onDismiss = {},
            )
        }
    }
}
