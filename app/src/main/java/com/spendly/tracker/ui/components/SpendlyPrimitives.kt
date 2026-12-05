package com.spendly.tracker.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.spendly.tracker.ui.components.cards.SectionHeaderV2
import com.spendly.tracker.ui.theme.SpendlyBadgeToken
import com.spendly.tracker.ui.theme.SpendlyBadgeTokens
import com.spendly.tracker.ui.theme.amountText
import com.spendly.tracker.ui.theme.rememberBadgeColors

@Composable
fun SegmentedSection(
    header: String,
    items: List<@Composable () -> Unit>,
    modifier: Modifier = Modifier,
    gapColor: Color = MaterialTheme.colorScheme.background,
    compactHeader: Boolean = false,
) {
    if (items.isEmpty()) return

    val colors = MaterialTheme.colorScheme
    Column(modifier.fillMaxWidth().background(gapColor)) {
        if (header.isNotBlank()) {
            if (compactHeader) {
                // Small uppercase label (Tone 30/80) used by the settings hub.
                Text(
                    text = header.uppercase(),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 0.5.sp,
                    color = colors.onSurfaceVariant,
                    modifier = Modifier.padding(start = 16.dp, bottom = 8.dp),
                )
            } else {
                SectionHeaderV2(title = header)
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            items.forEachIndexed { index, item ->
                val top = if (index == 0) 24.dp else 4.dp
                val bottom = if (index == items.lastIndex) 24.dp else 4.dp
                val shape = RoundedCornerShape(
                    topStart = top,
                    topEnd = top,
                    bottomStart = bottom,
                    bottomEnd = bottom,
                )
                Box(Modifier.fillMaxWidth().clip(shape).background(colors.surfaceContainerLow)) {
                    item()
                }
            }
        }
    }
}

/** Use a rounded icon whose meaning is conveyed by the adjacent text. */
@Composable
fun TonalIconBadge(
    icon: ImageVector,
    badgeColors: Pair<Color, Color>,
    modifier: Modifier = Modifier,
    size: Dp = 38.dp,
) {
    Box(
        modifier = modifier.size(size).background(badgeColors.first, RoundedCornerShape(12.dp)),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = null, tint = badgeColors.second, modifier = Modifier.size(20.dp))
    }
}

@Composable
fun SettingsRow(
    title: String,
    icon: ImageVector,
    badgeToken: SpendlyBadgeToken,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    enabled: Boolean = true,
    trailingValue: String? = null,
    trailingPill: String? = null,
) {
    SpendlyRow(title, subtitle, icon, badgeToken, modifier.clickable(enabled = enabled, role = Role.Button, onClick = onClick)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            if (trailingPill != null) {
                Text(
                    text = trailingPill,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    modifier = Modifier
                        .background(
                            MaterialTheme.colorScheme.surfaceContainerHigh,
                            RoundedCornerShape(999.dp),
                        )
                        .padding(horizontal = 8.dp, vertical = 3.dp),
                )
            }
            if (trailingValue != null) {
                Text(
                    text = trailingValue,
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                )
            }
            Icon(
                Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

@Composable
fun SettingsRow(
    title: String,
    icon: ImageVector,
    badgeToken: SpendlyBadgeToken,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    enabled: Boolean = true,
    onClick: (() -> Unit)? = null,
) {
    // With an explicit row action the switch toggles on its own and tapping the
    // rest of the row opens the secondary setting (e.g. lock timeout).
    val rowModifier = if (onClick != null) {
        modifier.clickable(enabled = enabled, role = Role.Button, onClick = onClick)
    } else {
        modifier.toggleable(value = checked, enabled = enabled, role = Role.Switch, onValueChange = onCheckedChange)
    }
    SpendlyRow(title, subtitle, icon, badgeToken, rowModifier) {
        Switch(
            checked = checked,
            onCheckedChange = if (onClick != null) onCheckedChange else null,
            enabled = enabled,
        )
    }
}

@Composable
fun TransactionRow(
    title: String,
    amount: String,
    icon: ImageVector,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    badgeToken: SpendlyBadgeToken = SpendlyBadgeTokens.finance,
    onClick: (() -> Unit)? = null,
    onLongClick: (() -> Unit)? = null,
    onLongClickLabel: String? = null,
    amountColor: Color = MaterialTheme.colorScheme.onSurface,
) {
    val rowModifier = if (onClick == null) modifier else modifier.combinedClickable(
        role = Role.Button,
        onClick = onClick,
        onLongClick = onLongClick,
        onLongClickLabel = onLongClickLabel,
    )
    SpendlyRow(title, subtitle, icon, badgeToken, rowModifier) {
        Text(
            text = amount,
            style = MaterialTheme.typography.amountText,
            color = amountColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun SpendlyRow(
    title: String,
    subtitle: String?,
    icon: ImageVector,
    badgeToken: SpendlyBadgeToken,
    modifier: Modifier,
    trailing: @Composable RowScope.() -> Unit,
) {
    Row(
        modifier = modifier.fillMaxWidth().heightIn(min = 64.dp).padding(horizontal = 16.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TonalIconBadge(icon, rememberBadgeColors(badgeToken))
        Column(Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = rowSubtitle(subtitle),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        trailing()
    }
}

internal fun rowSubtitle(subtitle: String): String =
    if (subtitle.codePointCount(0, subtitle.length) <= 45) subtitle
    else subtitle.substring(0, subtitle.offsetByCodePoints(0, 44)).trimEnd() + "…"
