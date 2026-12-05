package com.spendly.tracker.presentation.home

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Receipt
import androidx.compose.material.icons.outlined.ShoppingBag
import androidx.compose.material.icons.outlined.SwapHoriz
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.spendly.tracker.R
import com.spendly.tracker.ui.components.cards.SpendlyCardV2
import com.spendly.tracker.ui.theme.Spacing
import com.spendly.tracker.ui.theme.cardBorder
import com.spendly.tracker.ui.theme.spendAmber
import com.spendly.tracker.ui.theme.spendGreen
import com.spendly.tracker.ui.theme.spendPurple

@Composable
fun HomeShortcutsCard(
    subscriptionCount: Int,
    onSubscriptions: (() -> Unit)?,
    prepaidCount: Int,
    loanCount: Int,
    groupCount: Int,
    onPrepaidExpenses: () -> Unit,
    onLoans: () -> Unit,
    onTransactionGroups: () -> Unit,
    modifier: Modifier = Modifier,
    purchaseCount: Int = 0,
    onPlannedPurchases: (() -> Unit)? = null,
    showPrepaidExpenses: Boolean = true,
    showLoans: Boolean = true,
    showTransactionGroups: Boolean = true,
) {
    val scheme = MaterialTheme.colorScheme
    val shortcuts = buildList {
        if (onSubscriptions != null) {
            add(HomeShortcut(
                icon = Icons.Outlined.Refresh,
                tint = scheme.spendAmber,
                label = stringResource(R.string.home_subscriptions_tile),
                value = subscriptionCount.toString(),
                caption = stringResource(R.string.home_subscriptions_active),
                onClick = onSubscriptions,
            ))
        }
        if (showLoans) {
            add(HomeShortcut(
                icon = Icons.Outlined.SwapHoriz,
                tint = scheme.spendPurple,
                label = "Loans",
                value = loanCount.toString(),
                caption = "open",
                onClick = onLoans,
            ))
        }
        if (onPlannedPurchases != null) {
            add(HomeShortcut(
                icon = Icons.Outlined.ShoppingBag,
                tint = scheme.onSecondaryContainer,
                label = stringResource(R.string.planned_purchases_shortcut),
                value = purchaseCount.toString(),
                caption = stringResource(R.string.planned_purchases_shortcut_caption),
                onClick = onPlannedPurchases,
            ))
        }
        if (showPrepaidExpenses) {
            add(HomeShortcut(
                icon = Icons.Outlined.Receipt,
                tint = scheme.spendGreen,
                label = "Prepaid",
                value = prepaidCount.toString(),
                caption = if (prepaidCount == 1) "active plan" else "active plans",
                onClick = onPrepaidExpenses,
            ))
        }
        if (showTransactionGroups) {
            add(HomeShortcut(
                icon = Icons.Outlined.Folder,
                tint = scheme.primary,
                label = "Groups",
                value = groupCount.toString(),
                caption = if (groupCount == 1) "group" else "groups",
                onClick = onTransactionGroups,
            ))
        }
    }
    if (shortcuts.isEmpty()) return

    BoxWithConstraints(modifier = modifier.fillMaxWidth()) {
        val columns = when {
            maxWidth >= 560.dp -> shortcuts.size
            shortcuts.size == 4 -> 2
            else -> 3
        }
        SpendlyCardV2(modifier = Modifier.fillMaxWidth(), contentPadding = 0.dp) {
            shortcuts.chunked(columns).forEachIndexed { index, row ->
                if (index > 0) {
                    HorizontalDivider(
                        modifier = Modifier.padding(horizontal = Spacing.md),
                        color = scheme.cardBorder,
                    )
                }
                ShortcutRow(row)
            }
        }
    }
}

private data class HomeShortcut(
    val icon: ImageVector,
    val tint: Color,
    val label: String,
    val value: String,
    val caption: String,
    val onClick: () -> Unit,
)

@Composable
private fun ShortcutRow(shortcuts: List<HomeShortcut>) {
    val colors = MaterialTheme.colorScheme
    val typography = MaterialTheme.typography
    Row(modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Max)) {
        shortcuts.forEachIndexed { index, shortcut ->
            if (index > 0) {
                VerticalDivider(
                    modifier = Modifier.fillMaxHeight().padding(vertical = Spacing.md),
                    color = colors.cardBorder,
                )
            }
            Column(
                modifier = Modifier.weight(1f).fillMaxHeight()
                    .clickable(role = Role.Button, onClick = shortcut.onClick)
                    .padding(horizontal = Spacing.xs, vertical = Spacing.md),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
                ) {
                    Icon(shortcut.icon, contentDescription = null, tint = shortcut.tint, modifier = Modifier.size(14.dp))
                    Text(shortcut.label, style = typography.labelMedium, color = colors.onSurfaceVariant)
                }
                Text(
                    text = shortcut.value,
                    style = typography.titleLarge.copy(fontFeatureSettings = "tnum"),
                    fontWeight = FontWeight.SemiBold,
                    color = colors.onSurface,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(top = Spacing.sm),
                )
                Text(
                    text = shortcut.caption,
                    style = typography.bodySmall,
                    color = colors.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}
