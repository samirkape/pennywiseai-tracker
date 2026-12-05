package com.spendly.tracker.ui.effects

import android.provider.Settings
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.spendly.tracker.ui.theme.Dimensions

internal val LocalSavedTransactionId = compositionLocalOf<Long?> { null }

@Composable
internal fun animateProgressFraction(fraction: Float): State<Float> =
    animateFloatAsState(
        targetValue = fraction.coerceIn(0f, 1f),
        animationSpec = tween(Dimensions.Animation.standard, easing = Dimensions.Easing.standard),
        label = "progressFraction",
    )

@Composable
internal fun pageSlideOffset(): Int {
    val direction = if (LocalLayoutDirection.current == LayoutDirection.Ltr) 1 else -1
    return with(LocalDensity.current) { 24.dp.roundToPx() } * direction
}

internal fun pageEnter(offset: Int, duration: Int = Dimensions.Animation.standard) =
    fadeIn(tween(duration, easing = Dimensions.Easing.standard)) +
        slideInHorizontally(tween(duration, easing = Dimensions.Easing.standard)) { offset }

internal fun pageExit(offset: Int, duration: Int = Dimensions.Animation.quick) =
    fadeOut(tween(duration, easing = Dimensions.Easing.standard)) +
        slideOutHorizontally(tween(duration, easing = Dimensions.Easing.standard)) { offset }

/**
 * True when the user has disabled system animations
 * (Settings > Accessibility > Remove animations sets the animator scale to 0).
 *
 * Read once per composition — the animator scale effectively never changes mid-session.
 * Components should use this to skip decorative motion (staggers, reveals, fills)
 * and show the end state immediately. Functional feedback (ripples etc.) stays
 * untouched since it's handled by the framework.
 */
@Composable
fun rememberReducedMotion(): Boolean {
    val context = LocalContext.current
    return remember {
        val resolver = context.contentResolver
        Settings.Global.getFloat(
            resolver,
            Settings.Global.ANIMATOR_DURATION_SCALE,
            1f,
        ) == 0f
    }
}
