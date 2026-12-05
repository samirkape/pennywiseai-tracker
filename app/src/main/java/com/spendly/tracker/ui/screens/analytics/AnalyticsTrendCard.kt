package com.spendly.tracker.ui.screens.analytics

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ShowChart
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.spendly.tracker.ui.components.BalancePoint
import com.spendly.tracker.ui.components.charts.ChartCard
import com.spendly.tracker.ui.components.charts.TimePoint
import com.spendly.tracker.ui.components.charts.TimeSeriesChart
import com.spendly.tracker.ui.components.charts.TimeSeriesSeries
import com.spendly.tracker.ui.components.charts.TimeSeriesStyle
import com.spendly.tracker.ui.theme.Dimensions
import com.spendly.tracker.ui.theme.Spacing
import com.spendly.tracker.ui.theme.spendAmber
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit

/**
 * Spend over the active period as a line or bar chart.
 *
 * The default mark follows the bucket size: a day-by-day series reads as a trend line, while
 * weeks/months/years are discrete periods, so they start as bars with the toggle still there.
 */
@Composable
fun AnalyticsSpendTrendSection(
    trend: List<BalancePoint>,
    currency: String,
    modifier: Modifier = Modifier,
) {
    if (trend.size < 2) return

    val palette = LocalAnalyticsPalette.current
    val bucketKey = remember(trend) { if (trend.isDailySeries()) "daily" else "aggregated" }
    val defaultStyle = if (bucketKey == "daily") TimeSeriesStyle.LINE else TimeSeriesStyle.BAR
    var styleName by rememberSaveable(bucketKey) { mutableStateOf(defaultStyle.name) }
    val style = remember(styleName) {
        runCatching { TimeSeriesStyle.valueOf(styleName) }.getOrDefault(defaultStyle)
    }

    val colors = MaterialTheme.colorScheme
    val peakColor = colors.spendAmber
    val points = remember(trend, peakColor) { trend.toTimePoints(peakColor) }
    val seriesColor = colors.onSurface.copy(alpha = if (style == TimeSeriesStyle.BAR) 0.32f else 0.56f)

    Column(modifier = modifier.fillMaxWidth()) {
        AnalyticsSectionHeader(
            title = "Spending trend",
            trailing = {
                AnalyticsTrendStyleToggle(
                    style = style,
                    onToggle = {
                        styleName = if (style == TimeSeriesStyle.LINE) {
                            TimeSeriesStyle.BAR.name
                        } else {
                            TimeSeriesStyle.LINE.name
                        }
                    },
                )
            },
        )
        ChartCard {
            TimeSeriesChart(
                series = listOf(
                    TimeSeriesSeries(
                        name = "Spending",
                        points = points,
                        color = seriesColor,
                        style = style,
                        // Only the line gets the soft fill; bars already carry their own weight.
                        filled = style == TimeSeriesStyle.LINE,
                    ),
                ),
                currency = currency,
                height = 168.dp,
            )
            Text(
                text = if (style == TimeSeriesStyle.LINE) {
                    "Drag across the line to read each bucket's total."
                } else {
                    "Drag across the bars to read each bucket's total."
                },
                style = MaterialTheme.typography.bodySmall,
                color = palette.textSecondary,
                modifier = Modifier.padding(top = Spacing.sm),
            )
        }
    }
}

/** Mirrors the category list/chart toggle so both section actions look identical. */
@Composable
private fun AnalyticsTrendStyleToggle(
    style: TimeSeriesStyle,
    onToggle: () -> Unit,
) {
    val isLine = style == TimeSeriesStyle.LINE
    TextButton(onClick = onToggle) {
        Icon(
            imageVector = if (isLine) Icons.Default.BarChart else Icons.AutoMirrored.Filled.ShowChart,
            contentDescription = if (isLine) "Switch to bar chart" else "Switch to line chart",
            modifier = Modifier.size(Dimensions.Icon.small),
        )
        Spacer(Modifier.width(Spacing.xs))
        Text(text = if (isLine) "Bar" else "Line")
    }
}

/**
 * True when the ViewModel emitted one bucket per calendar day. Weekly, monthly and yearly
 * buckets all have gaps larger than a day, so they leave the chart on its bar default.
 */
private fun List<BalancePoint>.isDailySeries(): Boolean {
    if (size < 2) return false
    val sorted = sortedBy { it.timestamp }
    return sorted.zipWithNext().all { (earlier, later) ->
        ChronoUnit.DAYS.between(earlier.timestamp, later.timestamp) == 1L
    }
}

/** Maps analytics trend buckets onto the chart's label/value pairs. */
private fun List<BalancePoint>.toTimePoints(peakColor: Color): List<TimePoint> {
    if (isEmpty()) return emptyList()
    val sorted = sortedBy { it.timestamp }
    val isYearly = sorted.size > 1 && sorted.all { it.timestamp.dayOfYear == 1 }
    val isMonthly = !isYearly && sorted.all { it.timestamp.dayOfMonth == 1 }
    val spansYears = sorted.first().timestamp.year != sorted.last().timestamp.year
    val peakIndex = sorted.indices.maxByOrNull { sorted[it].balance }
    return sorted.mapIndexed { index, point ->
        val label = when {
            isYearly -> point.timestamp.format(DateTimeFormatter.ofPattern("yyyy"))
            isMonthly && spansYears -> point.timestamp.format(DateTimeFormatter.ofPattern("MMM yy"))
            isMonthly -> point.timestamp.format(DateTimeFormatter.ofPattern("MMM"))
            else -> point.timestamp.format(DateTimeFormatter.ofPattern("dd MMM"))
        }
        TimePoint(
            label = label,
            value = point.balance.toDouble(),
            highlightColor = peakColor.takeIf { index == peakIndex && point.balance.signum() > 0 },
            bucketId = point.timestamp.toLocalDate().toString(),
        )
    }
}
