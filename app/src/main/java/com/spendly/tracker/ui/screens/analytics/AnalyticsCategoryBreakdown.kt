package com.spendly.tracker.ui.screens.analytics

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DonutLarge
import androidx.compose.material.icons.filled.FormatListBulleted
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.spendly.tracker.ui.components.BrandIcon
import com.spendly.tracker.ui.components.charts.ChartCard
import com.spendly.tracker.ui.theme.Dimensions
import com.spendly.tracker.ui.theme.Spacing
import com.spendly.tracker.utils.CurrencyFormatter
import java.math.BigDecimal
import kotlin.math.atan2
import kotlin.math.sqrt

private data class PieSlice(
    val label: String,
    val amount: BigDecimal,
    val color: Color,
    val category: CategoryData? = null,
)

@Composable
fun AnalyticsCategoryPieChart(
    categories: List<CategoryData>,
    currency: String,
    onCategoryClick: (CategoryData) -> Unit,
    onOtherCategoriesClick: () -> Unit,
) {
    val palette = LocalAnalyticsPalette.current
    val slices = remember(categories, palette) {
        val accents = listOf(palette.primary, palette.settlement, palette.outflow, palette.income, palette.alert)
        val top = categories.take(CATEGORY_PREVIEW_COUNT)
        val remainder = categories.drop(CATEGORY_PREVIEW_COUNT).fold(BigDecimal.ZERO) { total, item -> total + item.amount }
        buildList {
            top.forEachIndexed { index, category ->
                add(PieSlice(category.name, category.amount, accents[index], category))
            }
            if (remainder > BigDecimal.ZERO) add(PieSlice("Other categories", remainder, palette.track))
        }
    }
    val total = remember(slices) { slices.fold(BigDecimal.ZERO) { sum, slice -> sum + slice.amount } }
    if (total <= BigDecimal.ZERO) return

    val onSliceClick = rememberUpdatedState<(PieSlice) -> Unit> { slice ->
        val category = slice.category
        if (category != null) onCategoryClick(category) else onOtherCategoriesClick()
    }

    val typography = MaterialTheme.typography
    ChartCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(164.dp)
                    .pointerInput(slices, total) {
                        detectTapGestures { offset ->
                            val center = Offset(size.width / 2f, size.height / 2f)
                            val dx = offset.x - center.x
                            val dy = offset.y - center.y
                            val distance = sqrt(dx * dx + dy * dy)
                            val outer = minOf(size.width, size.height) / 2f
                            val inner = outer - 24.dp.toPx()
                            if (distance !in inner..outer) return@detectTapGestures

                            val degrees = Math.toDegrees(atan2(dy.toDouble(), dx.toDouble())).toFloat()
                            val position = ((degrees + 90f) % 360f + 360f) % 360f
                            var cursor = 0f
                            val totalValue = total.toFloat()
                            slices.firstOrNull { slice ->
                                val next = cursor + slice.amount.toFloat() / totalValue * 360f
                                val matches = position >= cursor && position < next
                                cursor = next
                                matches
                            }?.let(onSliceClick.value)
                        }
                    },
                contentAlignment = Alignment.Center,
            ) {
                Canvas(Modifier.fillMaxSize()) {
                    val stroke = 24.dp.toPx()
                    val diameter = size.minDimension - stroke
                    val topLeft = Offset((size.width - diameter) / 2f, (size.height - diameter) / 2f)
                    var start = -90f
                    slices.forEach { slice ->
                        val sweep = slice.amount.toFloat() / total.toFloat() * 360f
                        drawArc(
                            color = slice.color,
                            startAngle = start + 1.25f,
                            sweepAngle = (sweep - 2.5f).coerceAtLeast(0f),
                            useCenter = false,
                            topLeft = topLeft,
                            size = Size(diameter, diameter),
                            style = Stroke(width = stroke, cap = StrokeCap.Butt),
                        )
                        start += sweep
                    }
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(horizontal = 18.dp)) {
                    Text(
                        text = "Total spent",
                        style = typography.labelMedium,
                        color = palette.textSecondary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = CurrencyFormatter.formatAbbreviated(total.toDouble(), currency),
                        style = typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = palette.textPrimary,
                        maxLines = 1,
                    )
                }
            }

            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                slices.forEach { slice ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { onSliceClick.value(slice) }
                            .padding(vertical = 5.dp),
                        horizontalArrangement = Arrangement.spacedBy(7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(Modifier.size(8.dp).clip(CircleShape).background(slice.color))
                        Text(
                            text = slice.label,
                            modifier = Modifier.weight(1f),
                            style = typography.labelMedium,
                            fontWeight = FontWeight.Medium,
                            color = palette.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = "${(slice.amount.toFloat() / total.toFloat() * 100).toInt()}%",
                            style = typography.labelMedium,
                            color = palette.textSecondary,
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun AnalyticsExpandCategoriesButton(hiddenCount: Int, expanded: Boolean, onClick: () -> Unit) {
    TextButton(onClick = onClick, modifier = Modifier.fillMaxWidth()) {
        Text(
            text = if (expanded) "Show top $CATEGORY_PREVIEW_COUNT" else "Show $hiddenCount more categories",
        )
        Spacer(Modifier.width(Spacing.xs))
        Icon(
            imageVector = if (expanded) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
            contentDescription = null,
            modifier = Modifier.size(Dimensions.Icon.small),
        )
    }
}

@Composable
internal fun AnalyticsBreakdownViewToggle(view: CategoryBreakdownView, onToggle: () -> Unit) {
    TextButton(onClick = onToggle) {
        Icon(
            imageVector = if (view == CategoryBreakdownView.LIST) Icons.Default.DonutLarge else Icons.Default.FormatListBulleted,
            contentDescription = if (view == CategoryBreakdownView.LIST) "Show category chart" else "Show category list",
            modifier = Modifier.size(Dimensions.Icon.small),
        )
        Spacer(Modifier.width(Spacing.xs))
        Text(
            text = if (view == CategoryBreakdownView.LIST) "Chart" else "List",
        )
    }
}

@Composable
fun AnalyticsMerchantRows(merchants: List<MerchantData>, currency: String, onClick: (MerchantData) -> Unit) {
    val palette = LocalAnalyticsPalette.current
    val typography = MaterialTheme.typography
    ChartCard(contentPadding = PaddingValues(horizontal = Spacing.md)) {
        merchants.forEachIndexed { index, merchant ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onClick(merchant) }
                    .padding(vertical = 9.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                BrandIcon(merchantName = merchant.name, size = 34.dp, showBackground = true)
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = merchant.name,
                        style = typography.bodyMedium,
                        fontWeight = FontWeight.Medium,
                        color = palette.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = "${merchant.transactionCount} transaction${if (merchant.transactionCount == 1) "" else "s"}",
                        style = typography.bodySmall,
                        color = palette.textSecondary,
                    )
                }
                Text(
                    text = CurrencyFormatter.formatCurrency(merchant.amount, currency),
                    style = typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = palette.textPrimary,
                    maxLines = 1,
                )
            }
            if (index != merchants.lastIndex) HorizontalDivider(color = palette.hairline)
        }
    }
}
