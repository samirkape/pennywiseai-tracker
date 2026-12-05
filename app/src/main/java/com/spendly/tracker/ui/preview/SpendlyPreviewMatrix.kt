package com.spendly.tracker.ui.preview

import android.content.res.Configuration
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Receipt
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.tooling.preview.PreviewParameter
import androidx.compose.ui.tooling.preview.PreviewParameterProvider
import androidx.compose.ui.unit.dp
import com.spendly.tracker.ui.components.EmptyReason
import com.spendly.tracker.ui.components.SegmentedSection
import com.spendly.tracker.ui.components.SettingsRow
import com.spendly.tracker.ui.components.SpendlyScaffold
import com.spendly.tracker.ui.components.SpendlyStateAction
import com.spendly.tracker.ui.components.SpendlyStateShell
import com.spendly.tracker.ui.components.SpendlyUiState
import com.spendly.tracker.ui.components.TransactionRow
import com.spendly.tracker.ui.theme.SpendlyBadgeTokens
import com.spendly.tracker.ui.theme.SpendlyTheme

@Preview(name = "Light", uiMode = Configuration.UI_MODE_NIGHT_NO, widthDp = 360, heightDp = 640)
@Preview(name = "Dark", uiMode = Configuration.UI_MODE_NIGHT_YES, widthDp = 360, heightDp = 640)
annotation class SpendlyThemePreviews

data class SpendlyPreviewCase<out T>(val name: String, val state: SpendlyUiState<T>)

fun <T> spendlyPreviewCases(data: T): Sequence<SpendlyPreviewCase<T>> = sequenceOf(
    SpendlyPreviewCase("Populated", SpendlyUiState.Content(data)),
    SpendlyPreviewCase("Empty · Onboarded", SpendlyUiState.Empty(EmptyReason.Onboarded)),
    SpendlyPreviewCase("Loading", SpendlyUiState.Loading),
    SpendlyPreviewCase("Permission needed", SpendlyUiState.PermissionRequired("Allow SMS access to import transactions.")),
    SpendlyPreviewCase("Error", SpendlyUiState.Error("Your transactions couldn’t load.")),
)

data class PreviewTransaction(val merchant: String, val category: String, val amount: String)

fun sampleTransactions(): List<PreviewTransaction> = listOf(
    PreviewTransaction("Merchant A", "Category", "₹1,250"),
    PreviewTransaction("Merchant B", "Category", "₹320"),
    PreviewTransaction("Merchant C", "Category", "₹86"),
    PreviewTransaction("Merchant D", "Category", "₹450"),
)

class SpendlyPreviewProvider : PreviewParameterProvider<SpendlyPreviewCase<List<PreviewTransaction>>> {
    override val values = spendlyPreviewCases(sampleTransactions())
    override fun getDisplayName(index: Int): String = values.elementAt(index).name
}

@SpendlyThemePreviews
@Composable
private fun SpendlyPreviewMatrix(
    @PreviewParameter(SpendlyPreviewProvider::class) preview: SpendlyPreviewCase<List<PreviewTransaction>>,
) {
    SpendlyTheme {
        SpendlyScaffold(
            title = "Transactions",
            bottomBar = {
                NavigationBar(containerColor = MaterialTheme.colorScheme.surfaceContainer) {
                    NavigationBarItem(
                        selected = true,
                        onClick = {},
                        icon = { Icon(Icons.Rounded.Receipt, contentDescription = null) },
                        label = { Text("Transactions") },
                    )
                    NavigationBarItem(
                        selected = false,
                        onClick = {},
                        icon = { Icon(Icons.Rounded.Home, contentDescription = null) },
                        label = { Text("Home") },
                    )
                }
            },
        ) { innerPadding ->
            val needsPermission = preview.state is SpendlyUiState.PermissionRequired
            SpendlyStateShell(
                state = preview.state,
                innerPadding = innerPadding,
                primaryAction = SpendlyStateAction(if (needsPermission) "Allow SMS access" else "Add transaction") {},
                secondaryAction = if (needsPermission) SpendlyStateAction("Add manually") {} else null,
                onRetry = {},
            ) { transactions ->
                LazyColumn(
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    item {
                        SegmentedSection(
                            header = "Preferences",
                            items = listOf(
                                {
                                    SettingsRow(
                                        title = "App lock",
                                        icon = Icons.Rounded.Lock,
                                        badgeToken = SpendlyBadgeTokens.system,
                                        checked = true,
                                        onCheckedChange = {},
                                    )
                                },
                                {
                                    SettingsRow(
                                        title = "Appearance",
                                        icon = Icons.Rounded.Settings,
                                        badgeToken = SpendlyBadgeTokens.system,
                                        onClick = {},
                                    )
                                },
                            ),
                        )
                    }
                    items(transactions) { transaction ->
                        TransactionRow(
                            title = transaction.merchant,
                            amount = transaction.amount,
                            icon = Icons.Rounded.Receipt,
                            subtitle = transaction.category,
                        )
                    }
                }
            }
        }
    }
}
