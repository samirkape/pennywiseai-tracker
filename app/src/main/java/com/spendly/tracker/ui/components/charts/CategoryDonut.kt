package com.spendly.tracker.ui.components.charts

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.spendly.tracker.ui.theme.Spacing
import com.spendly.tracker.utils.CurrencyFormatter
import java.math.BigDecimal
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

/** Ring diameter as a share of the available width, with bounds for small and large screens. */
private const val DONUT_WIDTH_FRACTION = 0.48f
private val MIN_DONUT = 132.dp
private val MAX_DONUT = 196.dp

/**
 * Donut chart for the category mix.
 *
 * The ring answers "what is the mix?" in one glance, while the legend underneath carries
 * the exact amounts. A slice can be tapped to drill into the transactions behind it.
 */
@Composable
fun CategoryDonut(
    slices: List<CategorySlice>,
    currency: String,
    modifier: Modifier = Modifier,
    totalLabel: String = "Total spend",
    onSelect: (CategorySlice) -> Unit,
) {
    val palette = chartPalette()
    val textMeasurer = rememberTextMeasurer()
    var selected by remember(slices) { mutableStateOf<Int?>(null) }

    if (slices.isEmpty()) {
        ChartEmptyState(message = "No categories in this period", modifier = modifier)
        return
    }

    val total = remember(slices) { slices.fold(BigDecimal.ZERO) { acc, slice -> acc + slice.amount } }

    Column(modifier = modifier.fillMaxWidth()) {
        BoxWithConstraints(
            modifier = Modifier.fillMaxWidth(),
            contentAlignment = Alignment.Center,
        ) {
            // The ring takes about half the card width, capped so it never dominates
            // the legend underneath it.
            val diameter = (maxWidth * DONUT_WIDTH_FRACTION).coerceIn(MIN_DONUT, MAX_DONUT)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(diameter),
                contentAlignment = Alignment.Center,
            ) {
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(diameter)
                    .pointerInput(slices) {
                        detectTapGestures { offset ->
                            val canvasWidth = size.width.toFloat()
                            val canvasHeight = size.height.toFloat()
                            val center = Offset(canvasWidth / 2f, canvasHeight / 2f)
                            val outerRadius = donutRadius(canvasWidth, canvasHeight)
                            val inner = outerRadius - donutRingWidth(canvasWidth, canvasHeight) / 2f
                            val dx = offset.x - center.x
                            val dy = offset.y - center.y
                            val distance = kotlin.math.sqrt(dx * dx + dy * dy)
                            if (distance < inner || distance > outerRadius) return@detectTapGestures
                            // Screen angles run clockwise from twelve o'clock.
                            var degrees = Math.toDegrees(atan2(dy.toDouble(), dx.toDouble())).toFloat()
                            if (degrees < 0f) degrees += 360f
                            degrees = (degrees + 90f) % 360f
                            var cumulative = 0f
                            val index = slices.indexOfFirst { slice ->
                                val share = slice.share.coerceIn(0f, 1f) * 360f
                                val inSlice = degrees >= cumulative && degrees < cumulative + share
                                cumulative += share
                                inSlice
                            }
                            selected = if (index >= 0) index else null
                            if (index >= 0) onSelect(slices[index])
                        }
                    },
            ) {
                val outerRadius = donutRadius(size.width, size.height)
                val ringWidth = donutRingWidth(size.width, size.height)
                val stroke = ringWidth
                val diameter = outerRadius * 2f
                val topLeft = Offset((size.width - diameter) / 2f, (size.height - diameter) / 2f)
                var startAngle = -90f
                slices.forEachIndexed { index, slice ->
                    val sweep = slice.share.coerceIn(0f, 1f) * 360f
                    if (sweep <= 0f) return@forEachIndexed
                    // A hairline gap keeps neighbouring categories readable.
                    val gap = if (slices.size > 1) 1.2f else 0f
                    val isSelected = selected == index
                    drawArc(
                        color = slice.color,
                        startAngle = startAngle + gap / 2f,
                        sweepAngle = (sweep - gap).coerceAtLeast(0.5f),
                        useCenter = false,
                        style = Stroke(
                            width = if (isSelected) stroke * 1.12f else stroke,
                            cap = StrokeCap.Butt,
                        ),
                        topLeft = topLeft,
                        size = Size(diameter, diameter),
                    )
                    startAngle += sweep
                }
            }

            // Totals sit in the hole: the one number the ring is a breakdown of.
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = CurrencyFormatter.formatCurrencyWhole(total, currency),
                    style = ChartNumberStyle.copy(fontSize = 22.sp, color = palette.textPrimary),
                    maxLines = 1,
                )
                Text(
                    text = totalLabel,
                    fontSize = 11.sp,
                    color = palette.textSecondary,
                    maxLines = 1,
                )
            }
            }
        }

        Spacer(Modifier.height(12.dp))

        // Legend: three columns of "swatch, name, amount" - the same reading order as the
        // chart itself, so the eye can jump from a slice to its figure without a second look.
        slices.chunked(3).forEach { row ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
            ) {
                row.forEach { slice ->
                    DonutLegendCell(
                        slice = slice,
                        currency = currency,
                        modifier = Modifier.weight(1f),
                        isSelected = selected == slices.indexOf(slice),
                        onClick = {
                            selected = slices.indexOf(slice)
                            onSelect(slice)
                        },
                    )
                }
                repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

/** Thickness of the ring: a fifth of the circle keeps the hole wide enough for the total. */
private fun donutRingWidth(width: Float, height: Float): Float =
    minOf(width, height) * 0.2f

/** Outer radius of the ring, centred in the canvas. */
private fun donutRadius(width: Float, height: Float): Float =
    (minOf(width, height) - donutRingWidth(width, height)) / 2f

@Composable
private fun DonutLegendCell(
    slice: CategorySlice,
    currency: String,
    modifier: Modifier = Modifier,
    isSelected: Boolean = false,
    onClick: () -> Unit,
) {
    val palette = chartPalette()
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 4.dp)
            .height(IntrinsicSize.Min),
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        // The bar spans both lines so every entry reads as one block.
        Box(
            modifier = Modifier
                .width(3.dp)
                .fillMaxHeight()
                .clip(RoundedCornerShape(2.dp))
                .background(slice.color)
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = slice.name,
                fontSize = 11.sp,
                color = palette.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = CurrencyFormatter.formatCurrencyWhole(slice.amount, currency),
                style = ChartNumberStyle.copy(
                    fontSize = 13.sp,
                    color = if (isSelected) palette.accent else palette.textPrimary,
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
