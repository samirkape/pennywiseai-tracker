package com.spendly.tracker.ui.screens.analytics

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.TrendingDown
import androidx.compose.material.icons.automirrored.filled.TrendingUp
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.spendly.tracker.presentation.common.TimePeriod
import com.spendly.tracker.ui.components.PeriodPickerButton
import com.spendly.tracker.ui.components.SheetOptionRow
import com.spendly.tracker.ui.components.cards.SectionHeaderV2
import com.spendly.tracker.ui.components.cards.SectionLinkAction
import com.spendly.tracker.ui.components.charts.ChartCard
import com.spendly.tracker.ui.icons.CategoryMapping
import com.spendly.tracker.ui.effects.animateProgressFraction
import com.spendly.tracker.ui.theme.Dimensions
import com.spendly.tracker.ui.theme.Spacing

enum class AnalyticsOverviewTab(val label: String) {
    OUTFLOW("Overview"),
    SPENDING("Spending"),
    INVESTED("Investments"),
    INCOME("Income"),
}

// ─────────────────────────────────────────────────────────────────────────────
// Reporting period
// ─────────────────────────────────────────────────────────────────────────────

@Composable
fun AnalyticsPeriodControlRow(
    rangeLabel: String,
    periodLabel: String,
    onOpenPeriodPicker: () -> Unit,
    onPrevious: (() -> Unit)?,
    onNext: (() -> Unit)?,
    modifier: Modifier = Modifier,
    previousLabel: String = "Previous month",
    nextLabel: String = "Next month",
) {
    val colors = MaterialTheme.colorScheme
    Row(
        modifier = modifier.fillMaxWidth().heightIn(min = 48.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
    ) {
        if (onPrevious != null) {
            IconButton(onClick = onPrevious) {
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = previousLabel)
            }
        }
        Text(
            text = periodLabel,
            modifier = Modifier.weight(1f),
            style = MaterialTheme.typography.labelMedium,
            color = colors.onSurfaceVariant,
        )
        PeriodPickerButton(
            label = rangeLabel,
            onClick = onOpenPeriodPicker,
            modifier = Modifier.weight(2f).heightIn(min = 48.dp),
            contentColor = colors.onSurfaceVariant,
        )
        if (onPrevious != null) {
            IconButton(enabled = onNext != null, onClick = { onNext?.invoke() }) {
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = nextLabel)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AnalyticsPeriodPickerSheet(
    options: List<TimePeriod>,
    selectedPeriod: TimePeriod,
    onDismiss: () -> Unit,
    onSelect: (TimePeriod) -> Unit,
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = Dimensions.Padding.content)
                .padding(bottom = Spacing.xl)
                .selectableGroup(),
        ) {
            Text(
                text = "Reporting period",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(bottom = Spacing.sm),
            )
            options.forEach { period ->
                SheetOptionRow(
                    title = if (period == TimePeriod.CUSTOM) "Custom dates…" else periodChipLabel(period),
                    selected = selectedPeriod == period,
                    onClick = { onSelect(period) },
                )
            }
        }
    }
}

@Composable
fun AnalyticsTabs(
    selectedTab: AnalyticsOverviewTab,
    onTabSelected: (AnalyticsOverviewTab) -> Unit,
    modifier: Modifier = Modifier,
) {
    SingleChoiceSegmentedButtonRow(modifier = modifier.fillMaxWidth()) {
        AnalyticsOverviewTab.entries.forEachIndexed { index, tab ->
            SegmentedButton(
                selected = selectedTab == tab,
                onClick = { onTabSelected(tab) },
                shape = SegmentedButtonDefaults.itemShape(index, AnalyticsOverviewTab.entries.size),
                icon = {},
                contentPadding = PaddingValues(horizontal = Spacing.xs, vertical = Spacing.sm),
                label = {
                    Text(
                        text = tab.label,
                        style = MaterialTheme.typography.labelMedium,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
            )
        }
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// Hero metric
// ─────────────────────────────────────────────────────────────────────────────

/** Tone for the hero delta pill: spending up is bad, income up is good, outflow is neutral. */
enum class HeroDeltaTone { NEUTRAL, GOOD, BAD }

/**
 * The single dominant figure on the view: one eyebrow, one amount, one line of context.
 * Everything else on the page is deliberately quieter than this.
 */
@Composable
fun AnalyticsHero(
    eyebrow: String,
    amount: String,
    caption: String,
    modifier: Modifier = Modifier,
    delta: String? = null,
    deltaIncreasing: Boolean = false,
    deltaTone: HeroDeltaTone = HeroDeltaTone.NEUTRAL,
    onAmountClick: (() -> Unit)? = null,
) {
    val typography = MaterialTheme.typography
    Surface(
        modifier = modifier.fillMaxWidth().padding(bottom = Spacing.sm),
        shape = RoundedCornerShape(Dimensions.CornerRadius.large),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(
            modifier = Modifier.padding(Dimensions.Padding.content),
            verticalArrangement = Arrangement.spacedBy(Spacing.xs),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                AnalyticsEyebrow(eyebrow, modifier = Modifier.weight(1f))
                if (delta != null) {
                    AnalyticsDeltaPill(delta = delta, increasing = deltaIncreasing, tone = deltaTone)
                }
            }
            Text(
                text = amount,
                style = typography.headlineLarge.copy(letterSpacing = (-0.25).sp),
                fontWeight = FontWeight.Bold,
                autoSize = TextAutoSize.StepBased(minFontSize = 16.sp, maxFontSize = typography.headlineLarge.fontSize),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = if (onAmountClick != null) {
                    Modifier.clickable(role = Role.Button, onClick = onAmountClick).heightIn(min = 48.dp)
                } else {
                    Modifier
                },
            )
            Text(
                text = caption,
                style = typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun AnalyticsDeltaPill(
    delta: String,
    increasing: Boolean,
    tone: HeroDeltaTone,
) {
    val palette = LocalAnalyticsPalette.current
    val flat = delta.trimStart('+', '-') == "0%"
    val foreground = when (tone) {
        HeroDeltaTone.GOOD -> palette.income
        HeroDeltaTone.BAD -> palette.alert
        HeroDeltaTone.NEUTRAL -> palette.textSecondary
    }
    val background = when (tone) {
        HeroDeltaTone.GOOD -> palette.incomeSoft
        HeroDeltaTone.BAD -> palette.alertSoft
        HeroDeltaTone.NEUTRAL -> palette.surfaceRaised
    }
    Row(
        modifier = Modifier
            .clip(CircleShape)
            .background(background)
            .padding(horizontal = 9.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = when {
                flat -> Icons.Default.Remove
                increasing -> Icons.AutoMirrored.Filled.TrendingUp
                else -> Icons.AutoMirrored.Filled.TrendingDown
            },
            contentDescription = null,
            modifier = Modifier.size(12.dp),
            tint = foreground,
        )
        Text(
            text = delta,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            color = foreground,
            maxLines = 1,
        )
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// Supporting stats
// ─────────────────────────────────────────────────────────────────────────────

data class AnalyticsStat(
    val label: String,
    val value: String,
    val foot: String,
    val dotColor: Color,
    val footMaxLines: Int = 1,
)

/** Two supporting figures in a single summary strip. */
@Composable
fun AnalyticsSupportingStats(
    start: AnalyticsStat,
    end: AnalyticsStat,
    modifier: Modifier = Modifier,
    onStartClick: (() -> Unit)? = null,
    onEndClick: (() -> Unit)? = null,
) {
    val palette = LocalAnalyticsPalette.current
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(Dimensions.CornerRadius.large),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Row(modifier = Modifier.height(IntrinsicSize.Min)) {
            AnalyticsStatColumn(start, Modifier.weight(1f).fillMaxHeight(), onStartClick)
            Box(
                modifier = Modifier
                    .width(1.dp)
                    .fillMaxHeight()
                    .padding(vertical = Spacing.sm)
                    .background(palette.hairline),
            )
            AnalyticsStatColumn(end, Modifier.weight(1f).fillMaxHeight(), onEndClick)
        }
    }
}

@Composable
private fun AnalyticsStatColumn(
    stat: AnalyticsStat,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
) {
    val palette = LocalAnalyticsPalette.current
    val typography = MaterialTheme.typography
    Column(
        modifier = modifier
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = Spacing.md, vertical = 12.dp),
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(stat.dotColor),
            )
            Text(
                text = stat.label,
                style = typography.labelMedium,
                color = palette.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Text(
            text = stat.value,
            style = typography.titleLarge,
            fontWeight = FontWeight.SemiBold,
            autoSize = TextAutoSize.StepBased(minFontSize = 12.sp, maxFontSize = typography.titleLarge.fontSize),
            color = palette.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = Spacing.xs),
        )
        Text(
            text = stat.foot,
            style = typography.bodySmall,
            color = palette.textSecondary,
            maxLines = stat.footMaxLines,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// Sections
// ─────────────────────────────────────────────────────────────────────────────

/** Quiet uppercase label used beside a section title, e.g. "RECORDED". */
@Composable
fun AnalyticsEyebrow(text: String, modifier: Modifier = Modifier) {
    val palette = LocalAnalyticsPalette.current
    Text(
        text = text,
        style = MaterialTheme.typography.labelSmall,
        letterSpacing = 0.66.sp,
        color = palette.textSecondary,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier,
    )
}

@Composable
fun AnalyticsSectionHeader(
    title: String,
    modifier: Modifier = Modifier,
    action: String? = null,
    onAction: (() -> Unit)? = null,
    trailing: @Composable (() -> Unit)? = null,
) {
    SectionHeaderV2(
        title = title,
        modifier = modifier,
        action = if (action != null && onAction != null) {
            { SectionLinkAction(text = action, onClick = onAction) }
        } else {
            trailing
        },
    )
}

// ─────────────────────────────────────────────────────────────────────────────
// Cash-flow composition
// ─────────────────────────────────────────────────────────────────────────────

data class AnalyticsFlowSegment(
    val label: String,
    val amount: String,
    val share: Float,
    val color: Color,
    val onClick: (() -> Unit)? = null,
)

/** Total, one 100% stacked bar, then the legend with exact figures. */
@Composable
fun AnalyticsFlowCard(
    total: String,
    totalLabel: String,
    segments: List<AnalyticsFlowSegment>,
    modifier: Modifier = Modifier,
    note: String? = null,
) {
    val palette = LocalAnalyticsPalette.current
    val typography = MaterialTheme.typography
    Column(modifier = modifier.fillMaxWidth()) {
        ChartCard {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = Spacing.sm),
                horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
                verticalAlignment = Alignment.Bottom,
            ) {
                Text(
                    text = total,
                    style = typography.headlineSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = palette.textPrimary,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = totalLabel,
                    style = typography.bodySmall,
                    color = palette.textSecondary,
                )
            }

            val visible = segments.filter { it.share > 0f }
            if (visible.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(11.dp)
                        .clip(CircleShape)
                        .background(palette.track),
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    visible.forEach { segment ->
                        Box(
                            modifier = Modifier
                                .weight(segment.share)
                                .fillMaxHeight()
                                .clip(CircleShape)
                                .background(segment.color),
                        )
                    }
                }

                Column(
                    modifier = Modifier.padding(top = Spacing.sm),
                ) {
                    visible.forEach { segment ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .then(
                                    if (segment.onClick != null)
                                        Modifier.clickable(role = Role.Button, onClick = segment.onClick)
                                    else Modifier
                                ),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .clip(CircleShape)
                                    .background(segment.color),
                            )
                            Text(
                                text = segment.label,
                                style = typography.bodyMedium,
                                color = palette.textPrimary,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            Text(
                                text = segment.amount,
                                style = typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = palette.textPrimary,
                                maxLines = 1,
                            )
                        }
                    }
                }
            } else {
                Text(
                    text = "Nothing recorded for this period",
                    style = typography.bodySmall,
                    color = palette.textSecondary,
                )
            }
        }

        if (note != null) {
            Text(
                text = note,
                style = typography.bodySmall,
                color = palette.textSecondary,
                modifier = Modifier.padding(top = Spacing.sm),
            )
        }
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// Category breakdown
// ─────────────────────────────────────────────────────────────────────────────

data class AnalyticsCategoryRow(
    val name: String,
    val amount: String,
    val fraction: Float,
    val color: Color,
    val icon: ImageVector,
    val onClick: (() -> Unit)? = null,
    val supportingAmount: String? = null,
    val trailingIcon: ImageVector? = null,
    val onClickLabel: String? = null,
)

/** Category rows grouped in one card with a progress track for each share. */
@Composable
fun AnalyticsCategoryRows(
    rows: List<AnalyticsCategoryRow>,
    modifier: Modifier = Modifier,
) {
    val palette = LocalAnalyticsPalette.current
    val typography = MaterialTheme.typography
    ChartCard(
        modifier = modifier.animateContentSize(tween(Dimensions.Animation.quick)),
        contentPadding = PaddingValues(horizontal = Spacing.md),
    ) {
        rows.forEachIndexed { index, row ->
            key(row.name, row.trailingIcon != null) {
                val fraction by animateProgressFraction(row.fraction)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .then(
                            if (row.onClick != null) Modifier.clickable(onClickLabel = row.onClickLabel, onClick = row.onClick)
                            else Modifier
                        )
                        .padding(vertical = 11.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(palette.surfaceTile),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = row.icon,
                            contentDescription = null,
                            modifier = Modifier.size(17.dp),
                            tint = palette.textPrimary.copy(alpha = 0.8f),
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = row.name,
                            style = typography.bodyMedium,
                            fontWeight = FontWeight.Medium,
                            color = palette.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 6.dp)
                                .height(4.dp)
                                .clip(CircleShape)
                                .background(palette.track),
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth(fraction)
                                    .fillMaxHeight()
                                    .clip(CircleShape)
                                    .background(row.color),
                            )
                        }
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text(
                            text = row.amount,
                            style = typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = palette.textPrimary,
                            maxLines = 1,
                        )
                        row.supportingAmount?.let { amount ->
                            Text(
                                text = amount,
                                style = typography.labelSmall,
                                color = palette.textSecondary,
                            )
                        }
                    }
                    row.trailingIcon?.let { icon ->
                        Icon(icon, contentDescription = null, modifier = Modifier.size(Dimensions.Icon.small))
                    }
                }
            }
            if (index != rows.lastIndex) {
                HorizontalDivider(thickness = 1.dp, color = palette.hairline)
            }
        }
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// Callouts
// ─────────────────────────────────────────────────────────────────────────────

/** Tinted card for a Smart Insights preview. */
@Composable
fun AnalyticsInsightCallout(
    title: String,
    copy: String,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
) {
    val palette = LocalAnalyticsPalette.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(Dimensions.CornerRadius.large))
            .background(palette.primarySoft)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(Spacing.md),
        horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
        verticalAlignment = Alignment.Top,
    ) {
        Box(
            modifier = Modifier
                .size(29.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(palette.primary.copy(alpha = 0.16f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Default.AutoAwesome,
                contentDescription = null,
                modifier = Modifier.size(15.dp),
                tint = palette.primary,
            )
        }
        Column {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = palette.onPrimarySoft,
            )
            Text(
                text = copy,
                style = MaterialTheme.typography.bodySmall,
                color = palette.onPrimarySoft,
                modifier = Modifier.padding(top = Spacing.xs),
            )
        }
    }
}

/** Problem/warning block: same shape as the insight, alert tone instead of accent tone. */
@Composable
fun AnalyticsNoticeCallout(
    mark: String,
    title: String,
    copy: String,
    modifier: Modifier = Modifier,
) {
    val palette = LocalAnalyticsPalette.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(Dimensions.CornerRadius.large))
            .background(palette.alertSoft)
            .padding(Spacing.md),
        horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
        verticalAlignment = Alignment.Top,
    ) {
        Text(
            text = mark,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = palette.alert,
        )
        Column {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = palette.textPrimary,
            )
            Text(
                text = copy,
                style = MaterialTheme.typography.bodySmall,
                color = palette.textSecondary,
                modifier = Modifier.padding(top = Spacing.xs),
            )
        }
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// Summary panel
// ─────────────────────────────────────────────────────────────────────────────

data class AnalyticsSummaryRow(
    val label: String,
    val value: String,
    val valueColor: Color? = null,
    val onClick: (() -> Unit)? = null,
)

/** One quiet panel of label/value pairs — no tiles, no icons competing with the numbers. */
@Composable
fun AnalyticsSummaryPanel(
    rows: List<AnalyticsSummaryRow>,
    modifier: Modifier = Modifier,
    eyebrow: String? = null,
) {
    val palette = LocalAnalyticsPalette.current
    ChartCard(modifier = modifier, contentPadding = PaddingValues(horizontal = Spacing.md, vertical = Spacing.xs)) {
        if (eyebrow != null) {
            AnalyticsEyebrow(eyebrow, modifier = Modifier.padding(top = Spacing.sm))
        }
        rows.forEachIndexed { index, row ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .then(if (row.onClick != null) Modifier.clickable(onClick = row.onClick) else Modifier),
                horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = row.label,
                    style = MaterialTheme.typography.bodyMedium,
                    color = palette.textPrimary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = row.value,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = row.valueColor ?: palette.textPrimary,
                    maxLines = 1,
                )
            }
            if (index != rows.lastIndex) {
                HorizontalDivider(thickness = 1.dp, color = palette.hairline)
            }
        }
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// Transaction rows
// ─────────────────────────────────────────────────────────────────────────────

data class AnalyticsTxRow(
    val name: String,
    val subtitle: String,
    val amount: String,
    val badge: String? = null,
    val badgeColor: Color? = null,
    val iconText: String? = null,
    val icon: ImageVector? = null,
    val iconTint: Color? = null,
    val onClick: (() -> Unit)? = null,
)

/** Related records in a single list card. */
@Composable
fun AnalyticsTransactionRows(
    rows: List<AnalyticsTxRow>,
    modifier: Modifier = Modifier,
) {
    val palette = LocalAnalyticsPalette.current
    val typography = MaterialTheme.typography
    ChartCard(modifier = modifier, contentPadding = PaddingValues(horizontal = Spacing.md)) {
        rows.forEachIndexed { index, row ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .then(if (row.onClick != null) Modifier.clickable(onClick = row.onClick) else Modifier)
                    .padding(vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(RoundedCornerShape(13.dp))
                        .background(palette.surfaceTile),
                    contentAlignment = Alignment.Center,
                ) {
                    if (row.icon != null) {
                        Icon(
                            imageVector = row.icon,
                            contentDescription = null,
                            modifier = Modifier.size(17.dp),
                            tint = row.iconTint ?: palette.primary,
                        )
                    } else {
                        Text(
                            text = row.iconText.orEmpty(),
                            style = typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = row.iconTint ?: palette.primary,
                        )
                    }
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = row.name,
                        style = typography.bodyMedium,
                        fontWeight = FontWeight.Medium,
                        color = palette.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = row.subtitle,
                        style = typography.bodySmall,
                        color = palette.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = row.amount,
                        style = typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = palette.textPrimary,
                        maxLines = 1,
                    )
                    if (row.badge != null) {
                        Text(
                            text = row.badge,
                            style = typography.labelSmall,
                            color = row.badgeColor ?: palette.outflow,
                            maxLines = 1,
                        )
                    }
                }
            }
            if (index != rows.lastIndex) {
                HorizontalDivider(thickness = 1.dp, color = palette.hairline)
            }
        }
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// Helpers
// ─────────────────────────────────────────────────────────────────────────────

/** Icon for a category name, falling back to the generic "other" glyph. */
fun categoryIcon(name: String): ImageVector =
    CategoryMapping.categories[name]?.icon
        ?: CategoryMapping.categories["Others"]?.icon
        ?: Icons.Default.Remove
