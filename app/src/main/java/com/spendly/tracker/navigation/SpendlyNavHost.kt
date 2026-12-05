package com.spendly.tracker.navigation

import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.withResumed
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.toRoute
import com.spendly.tracker.R
import com.spendly.tracker.ui.LocalNavAnimatedVisibilityScope
import com.spendly.tracker.ui.LocalSharedTransitionScope
import com.spendly.tracker.ui.MainScreen
import com.spendly.tracker.ui.effects.LocalSavedTransactionId
import com.spendly.tracker.ui.effects.pageEnter
import com.spendly.tracker.ui.effects.pageExit
import com.spendly.tracker.ui.effects.pageSlideOffset
import com.spendly.tracker.ui.theme.Dimensions
import com.spendly.tracker.core.Constants
import com.spendly.tracker.ui.utils.adaptiveMaxWidth
import com.spendly.tracker.ui.viewmodel.RulesViewModel
import com.spendly.tracker.ui.viewmodel.RulesViewModel.EditorSaveState
import com.spendly.tracker.ui.viewmodel.ThemeViewModel
import kotlinx.coroutines.delay

/**
 * Safe version of popBackStack that prevents rapid back presses from causing
 * screen overlap. Only pops if the current entry is fully RESUMED.
 */
fun NavHostController.safePopBackStack() {
    if (currentBackStackEntry?.lifecycle?.currentState == Lifecycle.State.RESUMED) {
        popBackStack()
    }
}

private const val NEW_RULE_ID = "new_rule_id"

internal fun NavHostController.navigateToCreateSmartRule(transactionId: Long) {
    navigate(CreateRule(sourceTransactionId = transactionId)) { launchSingleTop = true }
}

@Composable
fun SpendlyNavHost(
    navController: NavHostController,
    modifier: Modifier = Modifier,
    themeViewModel: ThemeViewModel = hiltViewModel(),
    startDestination: Any = Home(),
    onEditComplete: () -> Unit = {},
    openSavings: Boolean = false,
    editSavingsGoal: Boolean = false,
    onOpenSavingsHandled: () -> Unit = {},
    onEditSavingsGoalHandled: () -> Unit = {}
) {
    // Use a stable start destination
    val stableStartDestination = remember { startDestination }
    val pageOffset = pageSlideOffset()
    var savedTransactionId by remember { mutableStateOf<Long?>(null) }
    val currentEntry by navController.currentBackStackEntryAsState()
    LaunchedEffect(savedTransactionId, currentEntry) {
        if (savedTransactionId != null && currentEntry?.destination?.hasRoute<TransactionDetail>() != true) {
            delay(1_000)
            savedTransactionId = null
        }
    }

    SharedTransitionLayout {
    CompositionLocalProvider(
        LocalSharedTransitionScope provides this@SharedTransitionLayout,
        LocalSavedTransactionId provides savedTransactionId,
    ) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentAlignment = Alignment.Center,
    ) {
    NavHost(
        navController = navController,
        startDestination = stableStartDestination,
        modifier = modifier
            .adaptiveMaxWidth()
            .fillMaxWidth()
            .fillMaxHeight(),
        enterTransition = { pageEnter(pageOffset) },
        exitTransition = { pageExit(-pageOffset / 2) },
        popEnterTransition = { pageEnter(-pageOffset / 2, Dimensions.Animation.quick) },
        popExitTransition = { pageExit(pageOffset) },
    ) {
        composable<AppLock> {
            com.spendly.tracker.ui.screens.AppLockScreen(
                onUnlocked = {
                    navController.navigate(Home()) {
                        launchSingleTop = true
                        popUpTo(AppLock) { inclusive = true }
                    }
                }
            )
        }
        composable<OnBoarding> {
            com.spendly.tracker.ui.screens.onboarding.OnBoardingScreen(
                onOnboardingComplete = {
                    navController.navigate(Home()) {
                        launchSingleTop = true
                        popUpTo(OnBoarding) { inclusive = true }
                    }
                }
            )
        }
        composable<Home> { backStackEntry ->
            val homeArgs = backStackEntry.toRoute<Home>()
            CompositionLocalProvider(LocalNavAnimatedVisibilityScope provides this@composable) {
                MainScreen(
                    rootNavController = navController,
                    initialCategory = homeArgs.category,
                    initialMerchant = homeArgs.merchant,
                    initialPeriod = homeArgs.period,
                    initialCurrency = homeArgs.currency,
                    initialTransactionType = homeArgs.transactionType,
                    initialStartDateEpochDay = homeArgs.startDateEpochDay,
                    initialEndDateEpochDay = homeArgs.endDateEpochDay,
                    initialPaymentMode = homeArgs.paymentMode,
                    initialBankName = homeArgs.bankName,
                    initialAccountLast4 = homeArgs.accountLast4,
                    openSavings = openSavings,
                    editSavingsGoal = editSavingsGoal,
                    onOpenSavingsHandled = onOpenSavingsHandled,
                    onEditSavingsGoalHandled = onEditSavingsGoalHandled
                )
            }
        }

        composable<MonthlyReport> {
            com.spendly.tracker.presentation.report.MonthlyReportScreen(
                onNavigateBack = { navController.safePopBackStack() },
                onOpenCashFlow = { navController.navigate(ReportCashFlow) { launchSingleTop = true } },
            )
        }

        composable<ReportCashFlow> { entry ->
            val report = remember(entry) { navController.getBackStackEntry<MonthlyReport>() }
            com.spendly.tracker.presentation.report.ReportCashFlowScreen(
                viewModel = hiltViewModel(report),
                onNavigateBack = { navController.safePopBackStack() },
            )
        }

        composable<Settings> {
            com.spendly.tracker.ui.screens.settings.SettingsScreen(
                onNavigateToMonthlyReport = {
                    navController.navigate(MonthlyReport) { launchSingleTop = true }
                },
                themeViewModel = themeViewModel,
                onNavigateBack = {
                    navController.safePopBackStack()
                },
                onNavigateToCategories = {
                    navController.navigate(Categories) { launchSingleTop = true }
                },
                onNavigateToUnrecognizedSms = {
                    navController.navigate(UnrecognizedSms) { launchSingleTop = true }
                },
                onNavigateToMerchantAliases = {
                    navController.navigate(MerchantAliases) { launchSingleTop = true }
                },
                onNavigateToBudgets = {
                    navController.navigate(BudgetGroups) { launchSingleTop = true }
                },
                onNavigateToExchangeRates = {
                    navController.navigate(ExchangeRates) { launchSingleTop = true }
                },
                onNavigateToImportStatement = {
                    navController.navigate(ImportStatement) { launchSingleTop = true }
                },
                onNavigateToPayPeriodSettings = {
                    navController.navigate(PayPeriodSettings) { launchSingleTop = true }
                },
                onNavigateToConnectorSettings = {
                    navController.navigate(ConnectorSettings) { launchSingleTop = true }
                },
                onNavigateToConnectorAnalysis = {
                    navController.navigate(ConnectorAnalysis) { launchSingleTop = true }
                }
            )
        }

        composable<Subscriptions> {
            com.spendly.tracker.presentation.subscriptions.SubscriptionsScreen(
                onNavigateBack = {
                    navController.safePopBackStack()
                },
                onAddSubscriptionClick = {
                    navController.navigate(AddTransaction(initialTab = 1)) { launchSingleTop = true }
                },
                onAddPrepaidClick = {
                    navController.navigate(AddTransaction(initialTab = 2)) { launchSingleTop = true }
                },
                onOpenPrepaidPlan = { navController.navigate(PrepaidPlan(it)) { launchSingleTop = true } }
            )
        }

        composable<PrepaidExpenses> {
            com.spendly.tracker.presentation.subscriptions.SubscriptionsScreen(
                startOnPrepaid = true,
                onAddSubscriptionClick = {
                    navController.navigate(AddTransaction(initialTab = 1)) { launchSingleTop = true }
                },
                onAddPrepaidClick = {
                    navController.navigate(AddTransaction(initialTab = 2)) { launchSingleTop = true }
                },
                onOpenPrepaidPlan = { navController.navigate(PrepaidPlan(it)) { launchSingleTop = true } },
                onNavigateBack = {
                    navController.safePopBackStack()
                }
            )
        }

        composable<PrepaidPlan> { entry ->
            com.spendly.tracker.presentation.prepaid.PrepaidPlanScreen(
                planId = entry.toRoute<PrepaidPlan>().planId,
                onNavigateBack = { navController.safePopBackStack() },
                onViewPayment = { paymentId ->
                    val previous = navController.previousBackStackEntry
                    if (previous?.destination?.hasRoute<TransactionDetail>() == true &&
                        previous.toRoute<TransactionDetail>().transactionId == paymentId
                    ) {
                        navController.safePopBackStack()
                    } else {
                        navController.navigate(TransactionDetail(paymentId)) { launchSingleTop = true }
                    }
                },
                onRecordRenewal = {
                    navController.navigate(AddTransaction(initialTab = 2, renewPrepaidPlanId = it)) {
                        launchSingleTop = true
                    }
                },
                onOpenPlan = { navController.navigate(PrepaidPlan(it)) }
            )
        }

        composable<PayPeriodSettings> {
            com.spendly.tracker.ui.screens.settings.PayPeriodSettingsScreen(
                onNavigateBack = { navController.safePopBackStack() }
            )
        }

        composable<Categories> {
            com.spendly.tracker.presentation.categories.CategoriesScreen(
                onNavigateBack = {
                    navController.safePopBackStack()
                }
            )
        }
        
        composable<TransactionDetail>(
            enterTransition = { pageEnter(0) },
            popExitTransition = { pageExit(0) },
        ) { backStackEntry ->
            val transactionDetail = backStackEntry.toRoute<TransactionDetail>()
            CompositionLocalProvider(LocalNavAnimatedVisibilityScope provides this@composable) {
                com.spendly.tracker.presentation.transactions.TransactionDetailScreen(
                    transactionId = transactionDetail.transactionId,
                    onSaved = { savedTransactionId = transactionDetail.transactionId },
                    onNavigateBack = {
                        onEditComplete()
                        navController.safePopBackStack()
                    },
                    onNavigateToLoanDetail = { loanId ->
                        navController.navigate(LoanDetail(loanId)) {
                            launchSingleTop = true
                        }
                    },
                    onFindSimilar = { merchant ->
                        navController.navigate(TransactionsByMerchant(merchant)) {
                            launchSingleTop = true
                        }
                    },
                    onNavigateToTransactionDetail = { targetTransactionId ->
                        navController.navigate(TransactionDetail(targetTransactionId))
                    },
                    onMerchantClick = { merchant ->
                        navController.navigate(MerchantDetail(merchant)) {
                            launchSingleTop = true
                        }
                    },
                    onCreateSmartRule = navController::navigateToCreateSmartRule,
                    onOpenPrepaidPlan = { planId ->
                        val previous = navController.previousBackStackEntry
                        if (previous?.destination?.hasRoute<PrepaidPlan>() == true &&
                            previous.toRoute<PrepaidPlan>().planId == planId
                        ) {
                            navController.safePopBackStack()
                        } else {
                            navController.navigate(PrepaidPlan(planId)) { launchSingleTop = true }
                        }
                    }
                )
            }
        }
        
        composable<MerchantDetail> { backStackEntry ->
            val args = backStackEntry.toRoute<MerchantDetail>()
            CompositionLocalProvider(LocalNavAnimatedVisibilityScope provides this@composable) {
                com.spendly.tracker.presentation.merchant.MerchantDetailScreen(
                    merchant = args.merchant,
                    onNavigateBack = { navController.safePopBackStack() },
                    onViewAllTransactions = { merchant ->
                        navController.navigate(TransactionsByMerchant(merchant)) { launchSingleTop = true }
                    }
                )
            }
        }

        composable<AddTransaction>(
            // Add opens with a scale and fade from the floating action button.
            enterTransition = {
                fadeIn(tween(Dimensions.Animation.standard, easing = Dimensions.Easing.standard)) +
                    scaleIn(
                        initialScale = 0.92f,
                        animationSpec = tween(Dimensions.Animation.standard, easing = Dimensions.Easing.standard),
                    )
            },
            popExitTransition = {
                fadeOut(tween(Dimensions.Animation.quick)) +
                    scaleOut(
                        targetScale = 0.92f,
                        animationSpec = tween(Dimensions.Animation.quick, easing = Dimensions.Easing.standard),
                    )
            },
        ) { backStackEntry ->
            val route = backStackEntry.toRoute<AddTransaction>()
            com.spendly.tracker.presentation.add.AddScreen(
                initialTab = route.initialTab,
                recordingPurchase = route.plannedPurchaseId.isNotEmpty(),
                renewingPrepaid = route.renewPrepaidPlanId > 0,
                onTransactionSaved = { id ->
                    if (navController.currentBackStackEntry == backStackEntry) {
                        savedTransactionId = id.takeIf { it > 0 }
                        navController.popBackStack()
                    }
                },
                onPrepaidSaved = { planId ->
                    navController.safePopBackStack()
                    if (route.initialTab == 2) navController.navigate(PrepaidPlan(planId))
                },
                onNavigateBack = {
                    navController.safePopBackStack()
                }
            )
        }
        
        composable<MerchantAliases> {
            com.spendly.tracker.ui.screens.settings.MerchantAliasesScreen(
                onNavigateBack = { navController.safePopBackStack() },
            )
        }

        composable<UnrecognizedSms> {
            com.spendly.tracker.ui.screens.unrecognized.UnrecognizedSmsScreen(
                onNavigateBack = {
                    navController.safePopBackStack()
                },
                onAddAsTransaction = { smsId ->
                    navController.navigate(AddTransaction(unrecognizedSmsId = smsId)) {
                        launchSingleTop = true
                    }
                },
                onCreateRule = { smsBody, sender ->
                    navController.navigate(
                        EditQuickKeywordRule(
                            prefilledKeywords = smsBody,
                            prefilledName = sender,
                        )
                    ) {
                        launchSingleTop = true
                    }
                },
            )
        }
        
        composable<Faq> {
            com.spendly.tracker.ui.screens.settings.FAQScreen(
                onNavigateBack = {
                    navController.safePopBackStack()
                }
            )
        }

        composable<Rules> { backStackEntry ->
            val newRuleId by backStackEntry.savedStateHandle
                .getStateFlow<String?>(NEW_RULE_ID, null)
                .collectAsStateWithLifecycle()
            com.spendly.tracker.ui.screens.rules.RulesScreen(
                newRuleId = newRuleId,
                onNewRuleOptionsDismissed = { backStackEntry.savedStateHandle[NEW_RULE_ID] = null },
                onNavigateBack = {
                    navController.safePopBackStack()
                },
                onNavigateToCreateRule = {
                    navController.navigate(CreateRule()) {
                        launchSingleTop = true
                    }
                },
                onNavigateToEditRule = { ruleId ->
                    navController.navigate(CreateRule(ruleId = ruleId)) {
                        launchSingleTop = true
                    }
                },
                onNavigateToQuickKeywordRules = {
                    navController.navigate(QuickKeywordRules) {
                        launchSingleTop = true
                    }
                },
            )
        }

        composable<QuickKeywordRules> {
            com.spendly.tracker.ui.screens.rules.QuickKeywordRulesScreen(
                onNavigateBack = { navController.safePopBackStack() },
                onNavigateToEdit = { ruleId ->
                    navController.navigate(EditQuickKeywordRule(ruleId = ruleId)) {
                        launchSingleTop = true
                    }
                },
            )
        }

        composable<EditQuickKeywordRule> { backStackEntry ->
            val route = backStackEntry.toRoute<EditQuickKeywordRule>()
            com.spendly.tracker.ui.screens.rules.EditQuickKeywordRuleScreen(
                ruleId = route.ruleId,
                onNavigateBack = { navController.safePopBackStack() },
                prefilledKeywords = route.prefilledKeywords,
                prefilledName = route.prefilledName,
            )
        }

        composable<CreateRule> { backStackEntry ->
            val createRule = backStackEntry.toRoute<CreateRule>()
            val rulesViewModel: RulesViewModel = hiltViewModel()
            val saveState by rulesViewModel.editorSaveState.collectAsStateWithLifecycle()
            LaunchedEffect(saveState) {
                val saved = saveState as? EditorSaveState.Saved ?: return@LaunchedEffect
                backStackEntry.lifecycle.withResumed {
                    if (navController.currentBackStackEntry != backStackEntry) return@withResumed

                    val previous = navController.previousBackStackEntry
                    when {
                        createRule.ruleId != null -> navController.safePopBackStack()
                        previous?.destination?.hasRoute<Rules>() == true -> {
                            previous.savedStateHandle[NEW_RULE_ID] = saved.ruleId
                            navController.safePopBackStack()
                        }
                        else -> {
                            navController.navigate(Rules) {
                                popUpTo<CreateRule> { inclusive = true }
                            }
                            navController.currentBackStackEntry?.savedStateHandle?.set(NEW_RULE_ID, saved.ruleId)
                        }
                    }
                }
            }

            val sourceTransaction = createRule.sourceTransactionId?.let { transactionId ->
                val sourceFlow = remember(rulesViewModel, transactionId) {
                    rulesViewModel.ruleSourceTransaction(transactionId)
                }
                val sourceResult by sourceFlow.collectAsStateWithLifecycle(initialValue = null)
                val result = sourceResult
                if (result == null) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                    return@composable
                }
                result.getOrNull() ?: run {
                    AlertDialog(
                        onDismissRequest = { navController.safePopBackStack() },
                        title = { Text(stringResource(R.string.create_smart_rule)) },
                        text = { Text(stringResource(R.string.smart_rule_source_unavailable)) },
                        confirmButton = {
                            TextButton(onClick = { navController.safePopBackStack() }) {
                                Text(stringResource(android.R.string.ok))
                            }
                        },
                    )
                    return@composable
                }
            }

            // Collect rules from the flow to find the existing rule
            val rules by rulesViewModel.rules.collectAsStateWithLifecycle()
            val existingRule = createRule.ruleId?.let { ruleId ->
                rules.firstOrNull { it.id == ruleId }
            }

            com.spendly.tracker.ui.screens.rules.CreateRuleScreen(
                onNavigateBack = {
                    navController.safePopBackStack()
                },
                onSaveRule = rulesViewModel::createRule,
                existingRule = existingRule,
                sourceTransaction = sourceTransaction,
                isSaving = saveState == EditorSaveState.Saving || saveState is EditorSaveState.Saved,
                showSaveError = saveState == EditorSaveState.Failed,
            )
        }
        
        composable<AccountDetail> {
            com.spendly.tracker.presentation.accounts.AccountDetailScreen(
                onNavigateBack = { navController.safePopBackStack() },
                onTransactionClick = { id ->
                    navController.navigate(TransactionDetail(id)) {
                        launchSingleTop = true
                    }
                }
            )
        }

        composable<BudgetGroups> {
            com.spendly.tracker.presentation.budgetgroups.BudgetGroupsScreen(
                onNavigateBack = {
                    navController.safePopBackStack()
                },
                onNavigateToGroupEdit = { groupId ->
                    navController.navigate(BudgetGroupEdit(groupId)) {
                        launchSingleTop = true
                    }
                },
                onNavigateToCategory = { category, yearMonth, currency ->
                    navController.navigate(TransactionsWithFilter(category, yearMonth, currency)) {
                        launchSingleTop = true
                    }
                }
            )
        }

        composable<BudgetGroupEdit> {
            com.spendly.tracker.presentation.budgetgroups.BudgetGroupEditScreen(
                onNavigateBack = {
                    navController.safePopBackStack()
                }
            )
        }

        composable<Loans> {
            com.spendly.tracker.presentation.loans.LoansScreen(
                onNavigateBack = {
                    navController.safePopBackStack()
                },
                onNavigateToLoanDetail = { loanId ->
                    navController.navigate(LoanDetail(loanId)) {
                        launchSingleTop = true
                    }
                },
                onNavigateToAnalytics = {
                    navController.navigate(LoanAccountAnalytics) {
                        launchSingleTop = true
                    }
                }
            )
        }

        composable<LoanAccountAnalytics> {
            com.spendly.tracker.presentation.loans.LoanAccountAnalyticsScreen(
                onNavigateBack = { navController.safePopBackStack() },
                onNavigateToTransactionDetail = { txId ->
                    navController.navigate(TransactionDetail(txId)) {
                        launchSingleTop = true
                    }
                }
            )
        }

        composable<LoanDetail> {
            com.spendly.tracker.presentation.loans.LoanDetailScreen(
                onNavigateBack = {
                    navController.safePopBackStack()
                },
                onNavigateToTransactionDetail = { txId ->
                    navController.navigate(TransactionDetail(txId)) {
                        launchSingleTop = true
                    }
                }
            )
        }

        composable<TransactionGroups> {
            com.spendly.tracker.presentation.groups.TransactionGroupsScreen(
                onNavigateBack = {
                    navController.safePopBackStack()
                },
                onNavigateToGroupDetail = { groupId ->
                    navController.navigate(TransactionGroupDetail(groupId)) {
                        launchSingleTop = true
                    }
                }
            )
        }

        composable<TransactionGroupDetail> {
            com.spendly.tracker.presentation.groups.TransactionGroupDetailScreen(
                onNavigateBack = {
                    navController.safePopBackStack()
                },
                onNavigateToTransactionDetail = { txId ->
                    navController.navigate(TransactionDetail(txId)) {
                        launchSingleTop = true
                    }
                }
            )
        }

        composable<ExchangeRates> {
            com.spendly.tracker.presentation.exchangerates.ExchangeRatesScreen(
                onNavigateBack = {
                    navController.safePopBackStack()
                }
            )
        }

        composable<ImportStatement> {
            com.spendly.tracker.presentation.statement.ImportStatementScreen(
                onNavigateBack = {
                    navController.safePopBackStack()
                }
            )
        }

        composable<TransactionsWithFilter> { backStackEntry ->
            val args = backStackEntry.toRoute<TransactionsWithFilter>()
            com.spendly.tracker.presentation.transactions.TransactionsScreen(
                initialCategory = args.category,
                initialPeriod = args.period,
                initialCurrency = args.currency,
                onNavigateBack = { navController.safePopBackStack() },
                onCreateSmartRule = navController::navigateToCreateSmartRule,
                onTransactionClick = { transactionId ->
                    navController.navigate(TransactionDetail(transactionId)) { launchSingleTop = true }
                },
                onAddTransactionClick = {
                    navController.navigate(AddTransaction()) { launchSingleTop = true }
                },
                onNavigateToSettings = {
                    navController.navigate(Settings) { launchSingleTop = true }
                }
            )
        }

        composable<TransactionsByMerchant> { backStackEntry ->
            val args = backStackEntry.toRoute<TransactionsByMerchant>()
            com.spendly.tracker.presentation.transactions.TransactionsScreen(
                initialMerchant = args.merchant,
                initialPeriod = "ALL",
                onNavigateBack = { navController.safePopBackStack() },
                onCreateSmartRule = navController::navigateToCreateSmartRule,
                onTransactionClick = { transactionId ->
                    navController.navigate(TransactionDetail(transactionId)) { launchSingleTop = true }
                },
                onAddTransactionClick = {
                    navController.navigate(AddTransaction()) { launchSingleTop = true }
                },
                onNavigateToSettings = {
                    navController.navigate(Settings) { launchSingleTop = true }
                }
            )
        }

        composable<Insights> {
            com.spendly.tracker.ui.screens.insights.InsightsScreen(
                onBack = { navController.safePopBackStack() },
                onNavigateToBehavioralStats = { month ->
                    navController.navigate(BehavioralStats(month.toString())) { launchSingleTop = true }
                },
                onNavigateToQuickCategorize = {
                    navController.navigate(QuickCategorize()) { launchSingleTop = true }
                },
                onNavigateToTransactions = { category, merchant, period, currency, transactionType, startDateEpoch, endDateEpoch, paymentMode, bankName, accountLast4 ->
                    navController.navigate(
                        Home(
                            category = category,
                            merchant = merchant,
                            period = period,
                            currency = currency,
                            transactionType = transactionType,
                            startDateEpochDay = startDateEpoch,
                            endDateEpochDay = endDateEpoch,
                            paymentMode = paymentMode,
                            bankName = bankName,
                            accountLast4 = accountLast4
                        )
                    ) {
                        launchSingleTop = true
                        popUpTo(Home()) { inclusive = true }
                    }
                },
                onNavigateToInsightDetail = { insightId, anchorMonth, customStart, customEnd ->
                    navController.navigate(
                        InsightDetail(insightId, anchorMonth, customStart, customEnd)
                    ) { launchSingleTop = true }
                }
            )
        }

        composable<InsightDetail> {
            com.spendly.tracker.ui.screens.insights.InsightDetailScreen(
                onBack = { navController.safePopBackStack() },
                onTransactionClick = { transactionId ->
                    navController.navigate(TransactionDetail(transactionId)) { launchSingleTop = true }
                }
            )
        }

        if (Constants.Features.AI_CONNECTOR_ENABLED) {
            composable<ConnectorSettings> {
                com.spendly.tracker.ui.screens.connector.ConnectorSettingsScreen(
                    onNavigateBack = { navController.safePopBackStack() }
                )
            }

            composable<ConnectorAnalysis> {
                com.spendly.tracker.ui.screens.connector.ConnectorAnalysisScreen(
                    onNavigateBack = { navController.safePopBackStack() },
                    onNavigateToConnectorSettings = {
                        navController.navigate(ConnectorSettings) { launchSingleTop = true }
                    }
                )
            }
        }

        composable<BehavioralStats> {
            com.spendly.tracker.ui.screens.behavioral.BehavioralStatsScreen(
                onNavigateBack = { navController.safePopBackStack() },
                onNavigateToTransaction = { transactionId ->
                    navController.navigate(TransactionDetail(transactionId)) { launchSingleTop = true }
                },
                onNavigateToTransactionsMultiCategory = { categories, period, currency, startDateEpoch, endDateEpoch ->
                    navController.navigate(
                        TransactionsByCategories(
                            categories = categories,
                            period = period,
                            currency = currency,
                            startDateEpochDay = startDateEpoch,
                            endDateEpochDay = endDateEpoch
                        )
                    ) {
                        launchSingleTop = true
                    }
                },
            )
        }

        composable<TransactionsByCategories> { backStackEntry ->
            val args = backStackEntry.toRoute<TransactionsByCategories>()
            com.spendly.tracker.presentation.transactions.TransactionsScreen(
                initialCategories = args.categories,
                initialPeriod = args.period,
                initialCurrency = args.currency,
                initialPeriodStartEpoch = args.startDateEpochDay,
                initialPeriodEndEpoch = args.endDateEpochDay,
                onNavigateBack = { navController.safePopBackStack() },
                onCreateSmartRule = navController::navigateToCreateSmartRule,
                onTransactionClick = { transactionId ->
                    navController.navigate(TransactionDetail(transactionId)) { launchSingleTop = true }
                },
                onAddTransactionClick = {
                    navController.navigate(AddTransaction()) { launchSingleTop = true }
                },
                onNavigateToSettings = {
                    navController.navigate(Settings) { launchSingleTop = true }
                }
            )
        }

        composable<QuickCategorize> {
            com.spendly.tracker.ui.screens.insights.QuickCategorizeScreen(
                onBack = { navController.safePopBackStack() },
                onReviewOlder = {
                    navController.navigate(QuickCategorize(scope = "historical")) {
                        launchSingleTop = true
                    }
                }
            )
        }

        composable<Goals> {
            com.spendly.tracker.presentation.goals.GoalsScreen(
                onNavigateBack = { navController.safePopBackStack() },
                onGoalClick = { goalId ->
                    navController.navigate(GoalDetail(goalId)) { launchSingleTop = true }
                },
                onCreateGoal = {
                    navController.navigate(GoalEdit()) { launchSingleTop = true }
                }
            )
        }

        composable<GoalDetail> { backStackEntry ->
            CompositionLocalProvider(LocalNavAnimatedVisibilityScope provides this@composable) {
                com.spendly.tracker.presentation.goals.GoalDetailScreen(
                    onNavigateBack = { navController.safePopBackStack() },
                    onNavigateToEdit = { goalId ->
                        navController.navigate(GoalEdit(goalId)) { launchSingleTop = true }
                    },
                    onNavigateToTransaction = { txId ->
                        navController.navigate(TransactionDetail(txId)) { launchSingleTop = true }
                    }
                )
            }
        }

        composable<GoalEdit> {
            com.spendly.tracker.presentation.goals.GoalEditScreen(
                onNavigateBack = { navController.safePopBackStack() },
                onSaved = { navController.safePopBackStack() }
            )
        }

    } // end NavHost
    } // end centered content Box
    } // end CompositionLocalProvider
    } // end SharedTransitionLayout
}
