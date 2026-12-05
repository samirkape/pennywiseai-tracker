package com.spendly.tracker.presentation.report

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.rememberTransformableState
import androidx.compose.foundation.gestures.transformable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ZoomIn
import androidx.compose.material.icons.filled.ZoomOut
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.spendly.tracker.R
import com.spendly.tracker.ui.components.cards.SectionHeaderV2
import com.spendly.tracker.ui.components.charts.ChartCard
import com.spendly.tracker.ui.screens.analytics.LocalAnalyticsPalette
import com.spendly.tracker.ui.theme.Spacing
import com.spendly.tracker.utils.CurrencyFormatter
import java.math.MathContext

@Composable
internal fun ReportFlowChart(flow: CurrencyCashFlow, onBranchClick: (CashFlowBranch) -> Unit) {
    val branches = remember(flow) { flow.branches() }
    val shares = remember(flow, branches) {
        branches.map { it.amount.divide(flow.spending.total, MathContext.DECIMAL32).toFloat() }
    }
    val palette = LocalAnalyticsPalette.current
    val colors = listOf(palette.primary, palette.settlement, palette.outflow, palette.income)
    val density = LocalDensity.current
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val bandHeight = 112.dp
    val labelHeight = 64.dp * density.fontScale
    val rows = shares.map { maxOf(labelHeight, bandHeight * it + Spacing.sm) }
    var zoom by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }
    var viewport by remember { mutableStateOf(IntSize.Zero) }

    fun transform(scale: Float, pan: Offset) {
        zoom = scale.coerceIn(1f, 3f)
        val extraWidth = viewport.width * (zoom - 1) / 2
        val extraHeight = viewport.height * (zoom - 1) / 2
        offset = Offset(pan.x.coerceIn(-extraWidth, extraWidth), pan.y.coerceIn(-extraHeight, extraHeight))
    }

    val gestures = rememberTransformableState { zoomChange, panChange, _ ->
        transform(zoom * zoomChange, offset + panChange)
    }
    ChartCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            SectionHeaderV2(title = stringResource(R.string.report_flow_categories), modifier = Modifier.weight(1f))
            IconButton(onClick = { transform(zoom / 1.5f, offset) }, enabled = zoom > 1f) {
                Icon(Icons.Default.ZoomOut, stringResource(R.string.report_flow_zoom_out), Modifier.size(20.dp))
            }
            IconButton(onClick = { transform(zoom * 1.5f, offset) }, enabled = zoom < 3f) {
                Icon(Icons.Default.ZoomIn, stringResource(R.string.report_flow_zoom_in), Modifier.size(20.dp))
            }
        }
        Box(
            Modifier.fillMaxWidth()
                .height(rows.fold(0.dp) { total, row -> total + row })
                .clipToBounds()
                .onSizeChanged { viewport = it }
                .transformable(state = gestures, canPan = { zoom > 1f }),
        ) {
            Box(
                Modifier.fillMaxSize().graphicsLayer {
                    scaleX = zoom
                    scaleY = zoom
                    translationX = offset.x
                    translationY = offset.y
                },
            ) {
                Canvas(Modifier.fillMaxSize()) {
                    scale(scaleX = if (rtl) -1f else 1f, scaleY = 1f) {
                        val left = 0f
                        val middle = size.width * 0.19f
                        val right = size.width * 0.46f
                        val node = 6.dp.toPx()
                        val height = bandHeight.toPx()
                        val top = (size.height - height) / 2f
                        val missing = height * flow.aboveIncome.divide(flow.spending.total, MathContext.DECIMAL32).toFloat()
                        val covered = height - missing
                        if (covered > 0f) {
                            val y = top - if (missing > 0f) node / 2 else 0f
                            ribbon(left + node, middle, y, top, covered, palette.income)
                            drawRect(palette.income, Offset(left, y), Size(node, covered))
                        }
                        if (missing > 0f) {
                            val y = top + covered + if (covered > 0f) node / 2 else 0f
                            ribbon(left + node, middle, y, top + covered, missing, palette.alert)
                            drawRect(palette.alert, Offset(left, y), Size(node, missing))
                        }
                        drawRect(palette.outflow, Offset(middle, top), Size(node, height))
                        var sourceY = top
                        var rowY = 0f
                        shares.forEachIndexed { index, share ->
                            val rowHeight = rows[index].toPx()
                            val thickness = height * share
                            val targetY = rowY + (rowHeight - thickness) / 2
                            val color = colors[index % colors.size]
                            ribbon(middle + node, right, sourceY, targetY, thickness, color)
                            drawRect(color, Offset(right, targetY), Size(node, thickness))
                            sourceY += thickness
                            rowY += rowHeight
                        }
                    }
                }
                Column(Modifier.fillMaxWidth()) {
                    branches.forEachIndexed { index, branch ->
                        Row(Modifier.fillMaxWidth().height(rows[index]), verticalAlignment = Alignment.CenterVertically) {
                            Spacer(Modifier.fillMaxWidth(0.46f))
                            Column(
                                Modifier.weight(1f).fillMaxHeight()
                                    .clickable(role = Role.Button) { onBranchClick(branch) }
                                    .padding(start = Spacing.md),
                                verticalArrangement = Arrangement.Center,
                            ) {
                                Text(
                                    branch.name ?: stringResource(R.string.report_flow_other),
                                    style = MaterialTheme.typography.bodyMedium,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    CurrencyFormatter.formatCurrency(branch.amount, flow.spending.currency),
                                    style = MaterialTheme.typography.titleSmall,
                                )
                            }
                        }
                    }
                }
            }
        }
        Text(
            stringResource(R.string.report_flow_hint),
            modifier = Modifier.padding(top = Spacing.sm),
            style = MaterialTheme.typography.bodySmall,
            color = palette.textSecondary,
        )
    }
}

private fun DrawScope.ribbon(startX: Float, endX: Float, startY: Float, endY: Float, height: Float, color: Color) {
    val middleX = (startX + endX) / 2
    val shape = Path().apply {
        moveTo(startX, startY)
        cubicTo(middleX, startY, middleX, endY, endX, endY)
        lineTo(endX, endY + height)
        cubicTo(middleX, endY + height, middleX, startY + height, startX, startY + height)
        close()
    }
    drawPath(shape, color.copy(alpha = 0.4f))
}
