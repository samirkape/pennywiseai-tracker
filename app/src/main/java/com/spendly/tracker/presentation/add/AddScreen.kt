package com.spendly.tracker.presentation.add

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import com.spendly.tracker.R
import com.spendly.tracker.ui.components.SpendlyScaffold
import com.spendly.tracker.ui.theme.*
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddScreen(
    viewModel: AddViewModel = hiltViewModel(),
    initialTab: Int = 0,
    recordingPurchase: Boolean = false,
    onNavigateBack: () -> Unit = {},
    onTransactionSaved: (Long) -> Unit = { onNavigateBack() },
    renewingPrepaid: Boolean = false,
    onPrepaidSaved: (Long) -> Unit = { onNavigateBack() }
) {
    val transactionUiState by viewModel.transactionUiState.collectAsState()
    val fromUnrecognized = transactionUiState.fromUnrecognizedSms
    
    SpendlyScaffold(
        title = when {
            fromUnrecognized -> "Add from SMS"
            recordingPurchase -> stringResource(R.string.planned_purchases_record)
            renewingPrepaid -> stringResource(R.string.prepaid_renew_title)
            initialTab == 2 -> stringResource(R.string.prepaid_add)
            else -> "Add New"
        },
        navigationIcon = {
            IconButton(onClick = onNavigateBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
            }
        }
    ) { paddingValues ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .consumeWindowInsets(paddingValues)
        ) {
            if (fromUnrecognized || recordingPurchase) {
                TransactionTabContent(
                    viewModel = viewModel,
                    onSave = onTransactionSaved,
                )
            } else if (initialTab == 2) {
                PrepaidExpenseTabContent(viewModel, onSave = onPrepaidSaved)
            } else {
                val pagerState = rememberPagerState(initialPage = initialTab.coerceIn(0, 2), pageCount = { 3 })
                val coroutineScope = rememberCoroutineScope()
                val tabs = listOf("Transaction", "Subscription", "Prepaid")

                PrimaryScrollableTabRow(
                    selectedTabIndex = pagerState.currentPage,
                    containerColor = MaterialTheme.colorScheme.surface,
                    contentColor = MaterialTheme.colorScheme.onSurface,
                    edgePadding = 0.dp,
                ) {
                    tabs.forEachIndexed { index, title ->
                        Tab(
                            text = { Text(title, maxLines = 1) },
                            selected = pagerState.currentPage == index,
                            onClick = {
                                coroutineScope.launch {
                                    pagerState.animateScrollToPage(index)
                                }
                            }
                        )
                    }
                }

                HorizontalPager(
                    state = pagerState,
                    modifier = Modifier.fillMaxSize()
                ) { page ->
                    when (page) {
                        0 -> TransactionTabContent(
                            viewModel = viewModel,
                            onSave = onTransactionSaved
                        )
                        1 -> SubscriptionTabContent(
                            viewModel = viewModel,
                            onSave = onNavigateBack
                        )
                        2 -> PrepaidExpenseTabContent(
                            viewModel = viewModel,
                            onSave = onPrepaidSaved
                        )
                    }
                }
            }
        }
    }
}
