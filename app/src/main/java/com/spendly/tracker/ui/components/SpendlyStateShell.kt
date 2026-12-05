package com.spendly.tracker.ui.components

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Receipt
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.spendly.tracker.R
import com.spendly.tracker.ui.components.skeleton.TransactionItemSkeleton
import com.spendly.tracker.ui.theme.SpendlyBadgeToken
import com.spendly.tracker.ui.theme.SpendlyBadgeTokens
import com.spendly.tracker.ui.theme.rememberBadgeColors

sealed interface SpendlyUiState<out T> {
    data object Loading : SpendlyUiState<Nothing>
    data class Empty(val reason: EmptyReason) : SpendlyUiState<Nothing>
    data class PermissionRequired(val explanation: String) : SpendlyUiState<Nothing>
    data class Error(val message: String) : SpendlyUiState<Nothing>
    data class Content<T>(val data: T) : SpendlyUiState<T>
}

enum class EmptyReason(
    @get:StringRes internal val headline: Int,
    @get:StringRes internal val description: Int,
) {
    Onboarded(R.string.spendly_empty_headline, R.string.spendly_empty_description),
    NoResults(R.string.spendly_no_results_headline, R.string.spendly_no_results_description),
    NoActivity(R.string.spendly_no_activity_headline, R.string.spendly_no_activity_description),
}

data class SpendlyStateAction(val label: String, val onClick: () -> Unit)

/** Pass the surrounding Scaffold's padding here. The content slot receives the inset viewport. */
@Composable
fun <T> SpendlyStateShell(
    state: SpendlyUiState<T>,
    innerPadding: PaddingValues,
    primaryAction: SpendlyStateAction,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
    secondaryAction: SpendlyStateAction? = null,
    fillViewport: Boolean = true,
    content: @Composable (T) -> Unit,
) {
    Box(
        modifier = modifier
            .then(if (fillViewport) Modifier.fillMaxSize() else Modifier.fillMaxWidth())
            .background(MaterialTheme.colorScheme.surface)
            .padding(innerPadding)
            .consumeWindowInsets(innerPadding)
            .padding(bottom = 24.dp),
    ) {
        when (state) {
            is SpendlyUiState.Content -> content(state.data)
            SpendlyUiState.Loading -> {
                val loading = stringResource(R.string.spendly_state_loading)
                SegmentedSection(
                    header = "",
                    items = List<@Composable () -> Unit>(3) { { TransactionItemSkeleton() } },
                    modifier = Modifier.padding(16.dp).semantics { contentDescription = loading },
                )
            }
            is SpendlyUiState.Empty -> SpendlyEmptyState(
                headline = stringResource(state.reason.headline),
                description = stringResource(state.reason.description),
                icon = if (state.reason == EmptyReason.Onboarded) Icons.Rounded.Receipt else Icons.Rounded.Search,
                primaryAction = primaryAction,
                secondaryAction = secondaryAction,
                modifier = Modifier.align(Alignment.Center),
            )
            is SpendlyUiState.PermissionRequired -> Surface(
                modifier = Modifier.align(Alignment.Center).padding(horizontal = 16.dp),
                shape = RoundedCornerShape(24.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
            ) {
                SpendlyEmptyState(
                    headline = stringResource(R.string.spendly_permission_headline),
                    description = state.explanation,
                    icon = Icons.Rounded.Lock,
                    badgeToken = SpendlyBadgeTokens.system,
                    primaryAction = primaryAction,
                    secondaryAction = secondaryAction,
                )
            }
            is SpendlyUiState.Error -> Surface(
                modifier = Modifier.align(Alignment.Center).padding(horizontal = 24.dp),
                shape = RoundedCornerShape(24.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
            ) {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()).padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = state.message,
                        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                        style = MaterialTheme.typography.bodyMedium,
                        textAlign = TextAlign.Center,
                    )
                    FilledTonalButton(onClick = onRetry) {
                        Text(stringResource(R.string.spendly_state_retry))
                    }
                }
            }
        }
    }
}

@Composable
fun SpendlyEmptyState(
    headline: String,
    description: String,
    icon: ImageVector,
    primaryAction: SpendlyStateAction,
    modifier: Modifier = Modifier,
    badgeToken: SpendlyBadgeToken = SpendlyBadgeTokens.data,
    secondaryAction: SpendlyStateAction? = null,
) {
    Column(
        modifier = modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        TonalIconBadge(icon, rememberBadgeColors(badgeToken), size = 56.dp)
        Text(
            text = headline,
            modifier = Modifier.semantics { heading() },
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = description,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        Button(onClick = primaryAction.onClick) { Text(primaryAction.label) }
        if (secondaryAction != null) {
            TextButton(onClick = secondaryAction.onClick) { Text(secondaryAction.label) }
        }
    }
}
