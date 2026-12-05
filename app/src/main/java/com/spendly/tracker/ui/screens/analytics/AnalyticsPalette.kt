package com.spendly.tracker.ui.screens.analytics

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import com.spendly.tracker.ui.theme.expense
import com.spendly.tracker.ui.theme.income

/**
 * Colour roles the analytics layout needs, resolved from the app theme — the screen does not
 * carry a palette of its own. Every value below is a [androidx.compose.material3.ColorScheme]
 * role or one of the semantic extensions documented in `docs/design.md`, so the screen follows
 * dynamic colour, the selected accent, light/dark and AMOLED without special-casing.
 */
@Immutable
data class AnalyticsPalette(
    val canvas: Color,
    val surfaceRaised: Color,
    val surfaceTile: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    /** Lead accent: investments and insight icons. */
    val primary: Color,
    /** Insight card fill and content. */
    val primarySoft: Color,
    val onPrimarySoft: Color,
    /** Income. */
    val income: Color,
    val incomeSoft: Color,
    /** Alerts, notices, negative movement. */
    val alert: Color,
    val alertSoft: Color,
    /** Credit-card bill payments. */
    val settlement: Color,
    /** Actual expenses. */
    val outflow: Color,
    val hairline: Color,
    /** Unfilled chart track. */
    val track: Color,
)

@Composable
fun rememberAnalyticsPalette(): AnalyticsPalette {
    val scheme = MaterialTheme.colorScheme
    // Semantic extensions are @Composable getters, so resolve them in composition.
    val income = scheme.income
    val expense = scheme.expense

    return remember(scheme, income, expense) {
        AnalyticsPalette(
            canvas = scheme.background,
            surfaceRaised = scheme.surfaceContainerHigh,
            surfaceTile = scheme.surfaceContainerHighest,
            textPrimary = scheme.onSurface,
            textSecondary = scheme.onSurfaceVariant,
            primary = scheme.primary,
            primarySoft = scheme.primaryContainer,
            onPrimarySoft = scheme.onPrimaryContainer,
            income = income,
            incomeSoft = income.softContainer(scheme.surfaceContainerLow),
            alert = scheme.error,
            alertSoft = scheme.error.softContainer(scheme.surfaceContainerLow),
            settlement = scheme.tertiary,
            outflow = expense,
            hairline = scheme.outlineVariant,
            track = scheme.surfaceContainerHighest,
        )
    }
}

/**
 * Material has no "success container", so tint the semantic ink over the surface the same way
 * Material builds its own containers. 8% keeps the ink's AA ratio intact in both schemes.
 */
private fun Color.softContainer(base: Color): Color =
    copy(alpha = 0.08f).compositeOver(base)

val LocalAnalyticsPalette = staticCompositionLocalOf<AnalyticsPalette> {
    error("AnalyticsPalette is only available inside AnalyticsConceptTheme")
}

/**
 * Publishes the resolved roles to the analytics composables. It deliberately does not wrap the
 * subtree in a second [MaterialTheme]: the screen uses the same scheme as the rest of the app,
 * so Material components inside it (top app bar, chips, menus) stay on the design system.
 */
@Composable
fun AnalyticsConceptTheme(content: @Composable () -> Unit) {
    CompositionLocalProvider(
        LocalAnalyticsPalette provides rememberAnalyticsPalette(),
        content = content,
    )
}
