package com.spendly.tracker.widget

import android.content.Context
import android.view.View
import androidx.annotation.DrawableRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.ColorFilter
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalContext
import androidx.glance.action.Action
import androidx.glance.action.clickable
import androidx.glance.appwidget.cornerRadius
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextAlign
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import com.spendly.tracker.R
import com.spendly.tracker.ui.theme.Dimensions
import com.spendly.tracker.ui.theme.Spacing
import com.spendly.tracker.ui.theme.Typography
import com.spendly.tracker.utils.CurrencyFormatter
import java.math.BigDecimal
import java.math.RoundingMode
import java.util.Locale

/*
 * Shared pieces for Spendly's home-screen widgets: a consistent title/label
 * scale, a thin progress bar, and the empty state. Kept separate from the
 * individual widget screens so the family can grow without re-implementing
 * the same layout primitives.
 */

val Context.isRtlLayout: Boolean
    get() = resources.configuration.layoutDirection == View.LAYOUT_DIRECTION_RTL

/** [getString] with Latin digits, so percentages match the widget's money formatting. */
fun Context.latinString(id: Int, vararg args: Any): String =
    String.format(Locale.US, getString(id), *args)

object WidgetDefaults {
    val padding = 14.dp
    val barHeight = 6.dp
}

@Composable
internal fun WidgetCard(
    action: Action,
    compact: Boolean,
    content: @Composable () -> Unit
) {
    // The launcher allocates the slot. The card's background follows its content.
    Box(
        modifier = GlanceModifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = GlanceModifier
                .fillMaxWidth()
                .background(ImageProvider(R.drawable.bg_widget_card))
                .padding(
                    horizontal = WidgetDefaults.padding,
                    vertical = if (compact) Spacing.sm else 13.dp
                )
                .clickable(action)
        ) {
            content()
        }
    }
}

/** Section title: the widget's name, as in its header. */
@Composable
fun WidgetTitle(text: String, modifier: GlanceModifier = GlanceModifier) {
    Text(
        text = text,
        maxLines = 1,
        modifier = modifier,
        style = TextStyle(
            color = ColorProvider(R.color.widget_card_text),
            fontSize = Typography.titleSmall.fontSize,
            fontWeight = FontWeight.Medium,
            textAlign = TextAlign.Start
        )
    )
}

@Composable
internal fun WidgetHeading(
    text: String,
    @DrawableRes icon: Int,
    accent: ColorProvider,
    modifier: GlanceModifier = GlanceModifier
) {
    Row(modifier = modifier, verticalAlignment = Alignment.CenterVertically) {
        Image(
            provider = ImageProvider(icon),
            contentDescription = null,
            modifier = GlanceModifier.size(14.dp),
            colorFilter = ColorFilter.tint(accent)
        )
        Spacer(GlanceModifier.width(6.dp))
        WidgetTitle(text)
    }
}

/** Small supporting text: a figure's label, a row's meta line. */
@Composable
fun WidgetLabel(
    text: String,
    modifier: GlanceModifier = GlanceModifier,
    color: ColorProvider = ColorProvider(R.color.widget_card_secondary),
    fontWeight: FontWeight = FontWeight.Normal,
    fontSize: TextUnit = Typography.bodySmall.fontSize
) {
    Text(
        text = text,
        maxLines = 1,
        modifier = modifier,
        style = TextStyle(
            color = color,
            fontSize = fontSize,
            fontWeight = fontWeight,
            textAlign = TextAlign.Start
        )
    )
}

@Composable
internal fun WidgetAmount(
    text: String,
    fontSize: TextUnit,
    color: ColorProvider = ColorProvider(R.color.widget_card_text),
    modifier: GlanceModifier = GlanceModifier
) {
    Text(
        text = text,
        modifier = modifier,
        maxLines = 1,
        style = TextStyle(color = color, fontSize = fontSize, fontWeight = FontWeight.Bold)
    )
}

/** The goal's track and fill have their own rounded ends. */
@Composable
fun WidgetProgressBar(
    fraction: Float,
    width: Dp,
    modifier: GlanceModifier = GlanceModifier
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(WidgetDefaults.barHeight)
            .background(ImageProvider(R.drawable.bg_widget_goal_track)),
        contentAlignment = Alignment.CenterStart
    ) {
        val fillWidth = width * fraction.coerceIn(0f, 1f)
        if (fillWidth >= 1.dp) {
            Spacer(
                GlanceModifier
                    .width(fillWidth)
                    .height(WidgetDefaults.barHeight)
                    .background(ImageProvider(R.drawable.bg_widget_goal_fill))
            )
        }
    }
}

/**
 * Nothing to show yet: what's missing, what to do, and (when it helps) a
 * button that does it, so an empty widget is never a dead end.
 */
@Composable
fun WidgetEmptyState(
    title: String,
    hint: String,
    button: String? = null,
    onButton: Action? = null
) {
    Column(
        modifier = GlanceModifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = title,
            maxLines = 2,
            style = TextStyle(
                color = ColorProvider(R.color.widget_card_text),
                fontSize = Typography.titleSmall.fontSize,
                fontWeight = FontWeight.Medium,
                textAlign = TextAlign.Center
            )
        )
        Spacer(GlanceModifier.height(Spacing.xs))
        Text(
            text = hint,
            maxLines = 2,
            style = TextStyle(
                color = ColorProvider(R.color.widget_card_secondary),
                fontSize = Typography.bodySmall.fontSize,
                textAlign = TextAlign.Center
            )
        )
        if (button != null && onButton != null) {
            Spacer(GlanceModifier.height(Spacing.sm))
            Box(
                modifier = GlanceModifier
                    .height(Dimensions.Component.minTouchTarget)
                    .clickable(onButton),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = button,
                    maxLines = 1,
                    modifier = GlanceModifier
                        .cornerRadius(Spacing.lg)
                        .background(GlanceTheme.colors.primary)
                        .padding(horizontal = Spacing.md, vertical = Spacing.sm),
                    style = TextStyle(
                        color = GlanceTheme.colors.onPrimary,
                        fontSize = Typography.labelLarge.fontSize,
                        fontWeight = FontWeight.Medium
                    )
                )
            }
        }
    }
}

/**
 * A total at a glance: whole units ("JD 241", not "JD241.198"). A missing
 * currency means there is no snapshot yet, so show a dash rather than a
 * made-up zero.
 */
@Composable
fun totalText(amount: BigDecimal, currency: String): String = when {
    currency.isEmpty() -> "—"
    else -> widgetMoney(LocalContext.current, wholeUnits(amount), currency)
}

/** [amount] as [totalText] shows it; decide "over" or "left" on this, not the exact figure. */
fun wholeUnits(amount: BigDecimal): BigDecimal = amount.setScale(0, RoundingMode.HALF_UP)

/**
 * [CurrencyFormatter.formatCurrency] for a widget: a space after a lettered
 * symbol ("JD 241"), and the sign kept on the left. The formatter decides the
 * locale from the process, which in a widget isn't necessarily the app's.
 */
fun widgetMoney(context: Context, amount: BigDecimal, currency: String): String {
    val symbol = CurrencyFormatter.getCurrencySymbol(currency)
    var text = CurrencyFormatter.formatCurrency(amount.abs(), currency).trim('⁦', '⁩')
    if (symbol.lastOrNull()?.isLetter() == true &&
        text.startsWith(symbol) &&
        text.length > symbol.length
    ) {
        text = "$symbol ${text.removePrefix(symbol)}"
    }
    if (amount.signum() < 0) text = "-$text"
    return if (context.isRtlLayout) "⁦$text⁩" else text
}
