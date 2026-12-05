package com.spendly.tracker.widget

import android.content.Context
import android.content.Intent
import android.os.Build
import android.text.format.DateFormat
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.unit.dp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.LocalContext
import androidx.glance.LocalSize
import androidx.glance.action.ActionParameters
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.provideContent
import androidx.glance.layout.Alignment
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.width
import androidx.glance.semantics.contentDescription
import androidx.glance.semantics.semantics
import androidx.glance.text.FontWeight
import androidx.glance.unit.ColorProvider
import com.spendly.tracker.MainActivity
import com.spendly.tracker.R
import com.spendly.tracker.ui.theme.Spacing
import com.spendly.tracker.ui.theme.Typography
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt

class SavingsWidget : GlanceAppWidget() {

    override val sizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val appWidgetId = GlanceAppWidgetManager(context).getAppWidgetId(id)
        val snapshots = SavingsWidgetDataStore.getData(context, appWidgetId).catch { error ->
            android.util.Log.e("SavingsWidget", "Failed to load widget data", error)
            emit(SavingsWidgetData())
        }
        val initial = withTimeoutOrNull(5000L) { snapshots.first() } ?: SavingsWidgetData()

        provideContent {
            val data by snapshots.collectAsState(initial)
            GlanceTheme(
                colors = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S)
                    GlanceTheme.colors
                else
                    SpendlyWidgetTheme.colors
            ) {
                Content(data)
            }
        }
    }

    @Composable
    private fun Content(data: SavingsWidgetData) {
        val context = LocalContext.current
        val size = LocalSize.current
        val fontScale = context.resources.configuration.fontScale.coerceAtLeast(1f)
        val width = size.width / fontScale
        val height = size.height / fontScale
        val narrow = width < 224.dp
        val compact = height < 112.dp
        val roomy = height >= 138.dp
        val accent = ColorProvider(R.color.widget_savings_accent)
        val goalName = data.goalName.ifBlank { context.getString(R.string.savings_widget_title) }
        WidgetCard(
            action = actionRunCallback<OpenSavingsAction>(),
            compact = !roomy
        ) {
            if (!data.hasIncome && !(data.isFixedGoal && data.required.signum() > 0)) {
                WidgetEmptyState(
                    title = goalName,
                    hint = context.getString(R.string.savings_widget_no_income) + "\n" +
                        context.getString(R.string.savings_widget_setup)
                )
                return@WidgetCard
            }

            val today = LocalDate.now()
            val deadline = runCatching { YearMonth.parse(data.endMonth).atEndOfMonth() }.getOrNull()
            val hasTarget = data.required.signum() > 0
            val complete = data.isComplete || (hasTarget && data.saved >= data.required)
            val progress = if (complete) 1f else (data.progressPercent / 100f).coerceIn(0f, 1f)
            val fundedLabel = context.latinString(R.string.savings_widget_funded, (progress * 100).roundToInt())
            val percentageLabel = if (data.isFixedGoal) {
                fundedLabel.takeIf { hasTarget }
            } else {
                data.currentPercent?.let {
                    context.latinString(R.string.home_percent_of_income, it.roundToInt())
                }
            }
            Row(
                modifier = GlanceModifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                WidgetHeading(
                    text = goalName,
                    icon = R.drawable.ic_widget_goal,
                    accent = accent,
                    modifier = GlanceModifier.defaultWeight()
                )
                if (narrow && percentageLabel != null) {
                    Spacer(GlanceModifier.width(Spacing.sm))
                    WidgetLabel(percentageLabel)
                } else if (!compact && width >= 240.dp && deadline != null) {
                    val locale = context.resources.configuration.locales[0] ?: Locale.getDefault()
                    val skeleton = if (deadline.year == today.year) "MMMd" else "yMMMd"
                    val pattern = DateFormat.getBestDateTimePattern(locale, skeleton)
                    val date = deadline.format(DateTimeFormatter.ofPattern(pattern, locale))
                    Spacer(GlanceModifier.width(Spacing.sm))
                    WidgetLabel(context.getString(R.string.savings_widget_due, date))
                }
            }

            if (!compact) Spacer(GlanceModifier.height(if (roomy) 7.dp else Spacing.xs))
            Row(
                modifier = GlanceModifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                WidgetAmount(
                    text = totalText(data.saved, data.currency),
                    modifier = GlanceModifier.defaultWeight(),
                    fontSize = when {
                        roomy && width >= 320.dp -> Typography.headlineLarge.fontSize
                        roomy && width >= 260.dp -> Typography.headlineMedium.fontSize
                        else -> Typography.headlineSmall.fontSize
                    }
                )
                if (!narrow) {
                    Spacer(GlanceModifier.width(6.dp))
                    WidgetLabel(
                        text = percentageLabel ?: context.getString(R.string.savings_widget_saved_label),
                        modifier = GlanceModifier.padding(top = Spacing.sm)
                    )
                }
            }

            if (!compact) {
                Spacer(GlanceModifier.height(if (roomy) 9.dp else Spacing.sm))
                WidgetProgressBar(
                    progress,
                    size.width - WidgetDefaults.padding * 2,
                    if (data.isFixedGoal && percentageLabel != null) GlanceModifier
                    else GlanceModifier.semantics { contentDescription = fundedLabel }
                )
                Spacer(GlanceModifier.height(if (roomy) Spacing.sm else Spacing.xs))
            }

            val nextAction = when {
                complete -> context.getString(R.string.savings_widget_complete)
                deadline?.isBefore(today) == true || data.monthlyNeeded.signum() <= 0 ->
                    context.getString(R.string.savings_widget_remaining, totalText(data.remaining, data.currency))
                else -> context.getString(
                    R.string.savings_widget_per_month,
                    totalText(data.monthlyNeeded, data.currency)
                )
            }
            Row(
                modifier = GlanceModifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                WidgetLabel(
                    text = nextAction,
                    modifier = GlanceModifier.defaultWeight(),
                    color = accent,
                    fontWeight = FontWeight.Medium
                )
                if (!compact && width >= 240.dp && hasTarget) {
                    Spacer(GlanceModifier.width(Spacing.sm))
                    WidgetLabel(context.getString(
                        R.string.savings_widget_amount_target,
                        totalText(data.required, data.currency)
                    ))
                }
            }
        }
    }
}

/** Opens the Savings page rather than the home tab when the widget is tapped. */
class OpenSavingsAction : ActionCallback {
    override suspend fun onAction(
        context: Context,
        glanceId: GlanceId,
        parameters: ActionParameters,
    ) {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(MainActivity.EXTRA_OPEN_SAVINGS, true)
        }
        context.startActivity(intent)
    }
}
