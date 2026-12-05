package com.spendly.tracker.widget

import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.net.toUri
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.ImageProvider
import androidx.glance.LocalContext
import androidx.glance.LocalSize
import androidx.glance.action.Action
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.unit.ColorProvider
import com.spendly.tracker.MainActivity
import com.spendly.tracker.R
import com.spendly.tracker.ui.theme.Spacing
import com.spendly.tracker.ui.theme.Typography
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull
import java.math.BigDecimal
import java.text.NumberFormat
import java.time.LocalDate

/** Spendable balance and time left in the active budget cycle. */
class BudgetWidget : GlanceAppWidget() {

    override val sizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val initial = try {
            withTimeoutOrNull(5000L) {
                BudgetWidgetDataStore.getData(context).first()
            } ?: BudgetWidgetData()
        } catch (e: Exception) {
            android.util.Log.e("BudgetWidget", "Failed to load widget data", e)
            BudgetWidgetData()
        }

        provideContent {
            // A session still alive when the worker writes recomposes from
            // here; provideGlance doesn't run again for it.
            val data by remember { BudgetWidgetDataStore.getData(context) }.collectAsState(initial)
            GlanceTheme(
                colors = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    GlanceTheme.colors
                } else {
                    SpendlyWidgetTheme.colors
                }
            ) {
                Content(data)
            }
        }
    }

    @Composable
    private fun Content(data: BudgetWidgetData) {
        val context = LocalContext.current
        val size = LocalSize.current
        val fontScale = context.resources.configuration.fontScale.coerceAtLeast(1f)
        val height = size.height / fontScale
        val width = size.width / fontScale
        val roomy = height >= 146.dp
        val accent = ColorProvider(R.color.widget_budget_accent)
        WidgetCard(action = openBudgets(context), compact = !roomy) {
            if (data.totalLimit <= BigDecimal.ZERO) {
                WidgetEmptyState(
                    title = context.getString(R.string.widget_budget_empty_title),
                    hint = context.getString(R.string.widget_budget_empty_hint),
                    button = if (roomy) context.getString(R.string.widget_budget_create) else null,
                    onButton = if (roomy) openBudgets(context) else null
                )
                return@WidgetCard
            }

            val days = data.daysUntilReset(LocalDate.now())
            val showTile = height >= 120.dp && width >= 252.dp && days != null
            val amountSize = when {
                roomy && width >= 320.dp -> Typography.headlineLarge.fontSize
                roomy && width >= 280.dp -> Typography.headlineMedium.fontSize
                else -> Typography.headlineSmall.fontSize
            }
            val over = wholeUnits(data.remaining) < BigDecimal.ZERO

            Row(
                modifier = GlanceModifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = GlanceModifier.defaultWeight()) {
                    Row(
                        modifier = GlanceModifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        WidgetHeading(
                            text = context.getString(R.string.widget_budget_title),
                            icon = R.drawable.ic_widget_budget,
                            accent = accent,
                            modifier = GlanceModifier.defaultWeight()
                        )
                        if (!showTile && days != null) {
                            Spacer(GlanceModifier.width(Spacing.xs))
                            WidgetLabel(
                                text = if (days == 0) context.getString(R.string.widget_budget_resets_today)
                                else context.resources.getQuantityString(R.plurals.widget_budget_days_to_reset, days, days),
                                color = accent,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }
                    if (roomy) Spacer(GlanceModifier.height(7.dp))
                    WidgetAmount(
                        text = totalText(data.remaining.abs(), data.currency),
                        fontSize = amountSize,
                        color = if (over) GlanceTheme.colors.error else ColorProvider(R.color.widget_card_text)
                    )
                    WidgetLabel(context.getString(
                        if (over) R.string.widget_budget_over_label else R.string.widget_budget_left_label
                    ))
                }

                if (showTile && days != null) {
                    Spacer(GlanceModifier.width(Spacing.sm))
                    Countdown(days, fontScale, if (roomy) 80.dp * fontScale else null)
                }
            }

            if (height >= 104.dp) {
                Spacer(GlanceModifier.height(if (roomy) 10.dp else Spacing.xs))
                Spacer(GlanceModifier.fillMaxWidth().height(1.dp).background(ColorProvider(R.color.widget_budget_divider)))
                Spacer(GlanceModifier.height(if (roomy) Spacing.sm else Spacing.xs))
                Row(
                    modifier = GlanceModifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val showAllowance = data.dailyAllowance > BigDecimal.ZERO && days != 0
                    if (showAllowance) {
                        WidgetLabel(
                            text = context.getString(
                                R.string.widget_budget_daily_allowance,
                                totalText(data.dailyAllowance, data.currency)
                            ),
                            modifier = GlanceModifier.defaultWeight(),
                            color = accent,
                            fontWeight = FontWeight.Medium
                        )
                    }
                    if (!showAllowance || width >= 252.dp) {
                        if (showAllowance) Spacer(GlanceModifier.width(Spacing.sm))
                        WidgetLabel(context.getString(
                            R.string.widget_budget_limit,
                            totalText(data.totalLimit, data.currency)
                        ))
                    }
                }
            }
        }
    }

    @Composable
    private fun Countdown(days: Int, fontScale: Float, tileHeight: Dp?) {
        val context = LocalContext.current
        val accent = ColorProvider(R.color.widget_budget_accent)
        val tile = GlanceModifier.width(104.dp * fontScale)
        Column(
            modifier = (if (tileHeight == null) tile else tile.height(tileHeight))
                .background(ImageProvider(R.drawable.bg_widget_countdown))
                .padding(horizontal = 10.dp, vertical = Spacing.sm),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (days == 0) {
                WidgetLabel(
                    text = context.getString(R.string.widget_budget_resets_today),
                    color = accent,
                    fontWeight = FontWeight.Medium
                )
            } else {
                WidgetAmount(
                    text = NumberFormat.getIntegerInstance().format(days),
                    fontSize = Typography.headlineMedium.fontSize,
                    color = accent
                )
                WidgetLabel(
                    text = context.resources.getQuantityString(R.plurals.widget_budget_until_reset, days),
                    color = accent,
                    fontWeight = FontWeight.Medium,
                    fontSize = 11.sp
                )
            }
        }
    }
}

/** The app's Budgets screen. The data URI keeps this PendingIntent apart from the goal widgets'. */
private fun openBudgets(context: Context): Action = actionStartActivity(
    Intent(context, MainActivity::class.java).apply {
        flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        data = "spendly-widget://budget-widget".toUri()
        putExtra(MainActivity.EXTRA_OPEN_BUDGETS, true)
    }
)
