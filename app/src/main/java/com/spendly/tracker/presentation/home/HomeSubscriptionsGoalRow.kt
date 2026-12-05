package com.spendly.tracker.presentation.home

import com.spendly.tracker.ui.theme.Dimensions
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.EmojiEvents
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.lerp
import com.spendly.tracker.data.database.entity.GoalEntity
import com.spendly.tracker.ui.components.cards.SpendlyCardV2
import com.spendly.tracker.ui.theme.Spacing
import com.spendly.tracker.ui.theme.cardBorder
import com.spendly.tracker.ui.theme.spendGreen
import com.spendly.tracker.utils.CurrencyFormatter
import java.math.BigDecimal
import java.time.format.DateTimeFormatter
import kotlin.math.absoluteValue

@Composable
internal fun GoalsPagerCard(
    goals: List<GoalEntity>,
    currency: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val greenColor = MaterialTheme.colorScheme.spendGreen
    val trackColor = MaterialTheme.colorScheme.cardBorder

    SpendlyCardV2(
        modifier = modifier.defaultMinSize(minHeight = 220.dp),
        onClick = onClick,
        contentPadding = Spacing.md
    ) {
        if (goals.isEmpty()) {
            Row(verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
                modifier = Modifier.padding(bottom = 10.dp)) {
                Icon(Icons.Outlined.EmojiEvents, contentDescription = null,
                    tint = greenColor, modifier = Modifier.size(15.dp))
                Text("GOALS", style = MaterialTheme.typography.labelSmall,
                    color = greenColor, letterSpacing = 0.66.sp)
            }
            Text("Set a savings goal\nto get started",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(top = Spacing.md))
        } else {
            val pagerState = rememberPagerState(pageCount = { goals.size })

            // Header: icon + label + animated dots
            Row(modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                Icon(Icons.Outlined.EmojiEvents, contentDescription = null,
                    tint = greenColor, modifier = Modifier.size(15.dp))
                Text("GOALS", style = MaterialTheme.typography.labelSmall,
                    color = greenColor, letterSpacing = 0.66.sp,
                    modifier = Modifier.weight(1f))
                if (goals.size > 1) {
                    Row(horizontalArrangement = Arrangement.spacedBy(3.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        repeat(goals.size) { i ->
                            val isActive = pagerState.currentPage == i
                            val dotSize by animateDpAsState(
                                targetValue = if (isActive) 6.dp else 4.dp,
                                animationSpec = tween(Dimensions.Animation.quick), label = "dot$i")
                            Box(modifier = Modifier.size(dotSize).background(
                                if (isActive) greenColor else MaterialTheme.colorScheme.cardBorder,
                                CircleShape))
                        }
                    }
                }
            }

            // Fixed height on pager is required — SubcomposeLayout can't provide
            // intrinsic height, so a fixed size short-circuits the query safely.
            HorizontalPager(
                state = pagerState,
                modifier = Modifier.fillMaxWidth().height(165.dp)
            ) { page ->
                val goal = goals[page]
                val progress = if (goal.targetAmount > BigDecimal.ZERO)
                    (goal.currentAmount.toFloat() / goal.targetAmount.toFloat() * 100)
                        .toInt().coerceIn(0, 100)
                else 0
                val rawOffset = (pagerState.currentPage - page) +
                    pagerState.currentPageOffsetFraction
                val pageOffset = rawOffset.absoluteValue

                Column(
                    modifier = Modifier.fillMaxWidth().graphicsLayer {
                        alpha  = lerp(0.65f, 1f, 1f - pageOffset.coerceIn(0f, 1f))
                        scaleX = lerp(0.88f, 1f, 1f - pageOffset.coerceIn(0f, 1f))
                        scaleY = lerp(0.88f, 1f, 1f - pageOffset.coerceIn(0f, 1f))
                    },
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    GoalDonutContent(goal, progress, currency, greenColor, trackColor)
                }
            }
        }
    }
}

@Composable
private fun GoalDonutContent(
    goal: GoalEntity,
    progress: Int,
    currency: String,
    greenColor: androidx.compose.ui.graphics.Color,
    trackColor: androidx.compose.ui.graphics.Color
) {
    val dateFmt = DateTimeFormatter.ofPattern("MMM yyyy")

    Box(modifier = Modifier.size(80.dp), contentAlignment = Alignment.Center) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val strokeWidth = 6.dp.toPx()
            val inset  = strokeWidth / 2f
            val arcSz  = Size(size.width - strokeWidth, size.height - strokeWidth)
            val arcOff = Offset(inset, inset)
            drawArc(trackColor, -90f, 360f, false, arcOff, arcSz,
                style = Stroke(strokeWidth, cap = StrokeCap.Round))
            val sweep = (progress / 100f) * 360f
            if (sweep > 0f)
                drawArc(greenColor, -90f, sweep, false, arcOff, arcSz,
                    style = Stroke(strokeWidth, cap = StrokeCap.Round))
        }
        Text("$progress%", style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurface)
    }

    Spacer(Modifier.height(Spacing.sm))

    Text(goal.name, style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurface,
        textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis,
        modifier = Modifier.fillMaxWidth())

    Spacer(Modifier.height(Spacing.xs))

    Text(CurrencyFormatter.formatCurrency(goal.currentAmount, currency),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurface,
        textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())

    Text(
        text = "of ${CurrencyFormatter.formatCurrency(goal.targetAmount, currency)} · ${goal.targetDate.format(dateFmt)}",
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth(), maxLines = 1, overflow = TextOverflow.Ellipsis)
}

