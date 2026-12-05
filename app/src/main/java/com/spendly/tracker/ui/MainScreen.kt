package com.spendly.tracker.ui

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.background
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.spendly.tracker.data.contacts.LocalMerchantDisplay
import com.spendly.tracker.data.contacts.displayMerchantName
import com.spendly.tracker.presentation.home.HomeScreen
import com.spendly.tracker.presentation.common.TimePeriod
import com.spendly.tracker.presentation.common.TransactionTypeFilter
import com.spendly.tracker.presentation.subscriptions.SubscriptionsScreen
import com.spendly.tracker.presentation.transactions.TransactionsScreen
import com.spendly.tracker.navigation.QuickCategorize
import com.spendly.tracker.ui.components.DailyReviewDialog
import com.spendly.tracker.ui.components.SpendlyBottomNavigation
import com.spendly.tracker.ui.components.SpendlyNavigationRail
import com.spendly.tracker.ui.components.SpotlightTutorial
import com.spendly.tracker.ui.components.WhatsNewDialog
import com.spendly.tracker.ui.screens.analytics.CategoryAnalyticsScreen
import com.spendly.tracker.ui.screens.savings.SavingsScreen
import com.spendly.tracker.ui.screens.savings.SavingsTrendsScreen
import com.spendly.tracker.ui.screens.savings.SavingsGoalScreen
import com.spendly.tracker.ui.screens.savings.SavingsGoalPage
import com.spendly.tracker.ui.screens.savings.SavingsGoalChildScreen
import com.spendly.tracker.ui.screens.savings.SavingsGoalEditScreen
import com.spendly.tracker.ui.screens.settings.AppearanceScreen
import com.spendly.tracker.ui.screens.chat.ChatScreen
import com.spendly.tracker.ui.screens.settings.SettingsScreen
import com.spendly.tracker.ui.utils.LocalWindowSizeInfo
import com.spendly.tracker.ui.utils.rememberWindowSizeInfo
import com.spendly.tracker.ui.viewmodel.MainViewModel
import com.spendly.tracker.ui.viewmodel.ThemeViewModel
import com.spendly.tracker.ui.viewmodel.SpotlightViewModel
import com.spendly.tracker.ui.viewmodel.DailyReviewViewModel
import com.spendly.tracker.navigation.navigateToCreateSmartRule
import com.spendly.tracker.navigation.safePopBackStack
import com.spendly.tracker.core.Constants
import com.spendly.tracker.ui.effects.pageEnter
import com.spendly.tracker.ui.effects.pageExit
import com.spendly.tracker.ui.effects.pageSlideOffset
import com.spendly.tracker.ui.theme.Dimensions
import com.spendly.tracker.ui.utils.adaptiveMaxWidth
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeSource
import java.net.URLDecoder
import java.net.URLEncoder

private fun encodeNavigationFilter(value: String): String {
    // Keep form encoding intact through Navigation's URI decoding, including its null sentinel.
    val filter = if (value == "null") "%6Eull" else URLEncoder.encode(value, "UTF-8")
    return Uri.encode(filter)
}

private val mainTabs = setOf(
    Constants.Routes.HOME,
    Constants.Routes.BUDGETS,
    Constants.Routes.ANALYTICS,
    Constants.Routes.SETTINGS,
)

@Composable
fun MainScreen(
    rootNavController: NavHostController? = null,
    navController: NavHostController = rememberNavController(),
    themeViewModel: ThemeViewModel = hiltViewModel(),
    spotlightViewModel: SpotlightViewModel = hiltViewModel(),
    mainViewModel: MainViewModel = hiltViewModel(),
    dailyReviewViewModel: DailyReviewViewModel = hiltViewModel(),
    initialCategory: String? = null,
    initialMerchant: String? = null,
    initialPeriod: String? = null,
    initialCurrency: String? = null,
    initialTransactionType: String? = null,
    initialStartDateEpochDay: Long? = null,
    initialEndDateEpochDay: Long? = null,
    initialPaymentMode: String? = null,
    initialBankName: String? = null,
    initialAccountLast4: String? = null,
    openSavings: Boolean = false,
    editSavingsGoal: Boolean = false,
    onOpenSavingsHandled: () -> Unit = {},
    onEditSavingsGoalHandled: () -> Unit = {},
) {
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route
    val baseRoute = currentRoute?.substringBefore("?") ?: ""
    val spotlightState by spotlightViewModel.spotlightState.collectAsState()
    val themeState by themeViewModel.themeUiState.collectAsState()

    // What's New dialog state
    val whatsNewVersion by mainViewModel.whatsNewVersion.collectAsState()

    // End-of-day review prompt (shown once per evening when today needs categories)
    val dailyReviewPrompt by dailyReviewViewModel.prompt.collectAsState()
    LaunchedEffect(Unit) {
        dailyReviewViewModel.checkForPrompt()
    }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        dailyReviewViewModel.checkForPrompt()
    }

    // Open the Savings page when launched from a savings-goal reminder.
    LaunchedEffect(openSavings) {
        if (openSavings) {
            navController.navigate(Constants.Routes.SAVINGS) { launchSingleTop = true }
            onOpenSavingsHandled()
        }
    }

    // UPI VPA → contact name. Read the toggle as state; the lambda closes
    // over the current value + the singleton resolver, and is provided
    // through a CompositionLocal so every transaction-rendering composable
    // (TransactionItem, TransactionDetailScreen header, etc.) can apply the
    // same rule without prop-drilling the resolver everywhere.
    val useContactsForVpa by mainViewModel.useContactsForVpa.collectAsState()
    val merchantDisplay = remember(useContactsForVpa) {
        { raw: String? -> displayMerchantName(raw, useContactsForVpa, mainViewModel.contactsResolver) }
    }

    // Haze state for blur effects
    val hazeState = remember { HazeState() }

    val isBottomNavTabRoute = baseRoute in mainTabs
    val isHomeScreen = baseRoute == Constants.Routes.HOME
    val pageOffset = pageSlideOffset()

    // Back from a bottom tab other than Home switches to Home (avoids stack overlap).
    // Pushed routes (transactions, chat, etc.) use normal pop via system back.
    BackHandler(enabled = !isHomeScreen && isBottomNavTabRoute) {
        navController.navigate(Constants.Routes.HOME) {
            popUpTo(navController.graph.startDestinationId) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    // Navigate to transactions with filter if provided
    LaunchedEffect(
        initialCategory,
        initialMerchant,
        initialPeriod,
        initialCurrency,
        initialTransactionType,
        initialStartDateEpochDay,
        initialEndDateEpochDay,
        initialPaymentMode,
        initialBankName,
        initialAccountLast4
    ) {
        if (initialCategory != null || initialMerchant != null || initialTransactionType != null || initialStartDateEpochDay != null) {
            val route = buildString {
                append("transactions")
                val params = mutableListOf<String>()
                initialCategory?.let {
                    val encoded = java.net.URLEncoder.encode(it, "UTF-8")
                    params.add("category=$encoded")
                }
                initialMerchant?.let {
                    val encoded = java.net.URLEncoder.encode(it, "UTF-8")
                    params.add("merchant=$encoded")
                }
                initialPeriod?.let { params.add("period=$it") }
                initialCurrency?.let { params.add("currency=$it") }
                initialTransactionType?.let { params.add("type=$it") }
                initialStartDateEpochDay?.let { params.add("startDateEpoch=$it") }
                initialEndDateEpochDay?.let { params.add("endDateEpoch=$it") }
                initialPaymentMode?.let { params.add("paymentMode=$it") }
                initialBankName?.let {
                    val encoded = java.net.URLEncoder.encode(it, "UTF-8")
                    params.add("bankName=$encoded")
                }
                initialAccountLast4?.let {
                    val encoded = java.net.URLEncoder.encode(it, "UTF-8")
                    params.add("accountLast4=$encoded")
                }
                if (params.isNotEmpty()) {
                    append("?")
                    append(params.joinToString("&"))
                }
            }
            navController.navigate(route) {
                launchSingleTop = true
            }
        }
    }

    val windowSizeInfo = rememberWindowSizeInfo()
    val useNavigationRail = windowSizeInfo.useNavigationRail

    CompositionLocalProvider(
        LocalWindowSizeInfo provides windowSizeInfo,
        LocalMerchantDisplay provides merchantDisplay
    ) {
    Row(modifier = Modifier
        .fillMaxSize()
        .background(MaterialTheme.colorScheme.background)
    ) {
        // NavigationRail for medium / expanded screens (tablets, landscape)
        if (useNavigationRail) {
            SpendlyNavigationRail(
                navController = navController,
                currentDestination = navBackStackEntry?.destination,
            )
        }

        Box(modifier = Modifier
            .weight(1f)
            .fillMaxHeight()
        ) {
        // What's New Dialog
        whatsNewVersion?.let { version ->
            WhatsNewDialog(
                version = version,
                onDismiss = { mainViewModel.dismissWhatsNew() }
            )
        }

        // End-of-day review prompt. Suppressed while the What's New dialog is open.
        if (whatsNewVersion == null) {
            dailyReviewPrompt?.let { prompt ->
                DailyReviewDialog(
                    prompt = prompt,
                    onReviewToday = {
                        dailyReviewViewModel.dismiss()
                        rootNavController?.navigate(QuickCategorize(scope = "today")) {
                            launchSingleTop = true
                        }
                    },
                    onReviewOlder = {
                        dailyReviewViewModel.dismiss()
                        rootNavController?.navigate(QuickCategorize(scope = "historical")) {
                            launchSingleTop = true
                        }
                    },
                    onDismiss = { dailyReviewViewModel.dismiss() }
                )
            }
        }

        // NavHost — no padding. Capped at maxContentWidth and centered so content
        // doesn't stretch across very wide (Expanded) screens.
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center,
        ) {
        NavHost(
            navController = navController,
            startDestination = Constants.Routes.HOME,
            modifier = Modifier
                .adaptiveMaxWidth()
                .fillMaxWidth()
                .fillMaxHeight()
                .hazeSource(hazeState),
            enterTransition = {
                if (initialState.destination.route in mainTabs && targetState.destination.route in mainTabs) {
                    pageEnter(0, Dimensions.Animation.quick)
                } else pageEnter(pageOffset)
            },
            exitTransition = {
                val betweenTabs = initialState.destination.route in mainTabs && targetState.destination.route in mainTabs
                pageExit(if (betweenTabs) 0 else -pageOffset / 2)
            },
            popEnterTransition = {
                val betweenTabs = initialState.destination.route in mainTabs && targetState.destination.route in mainTabs
                pageEnter(if (betweenTabs) 0 else -pageOffset / 2, Dimensions.Animation.quick)
            },
            popExitTransition = {
                val betweenTabs = initialState.destination.route in mainTabs && targetState.destination.route in mainTabs
                pageExit(if (betweenTabs) 0 else pageOffset)
            },
        ) {
            composable(Constants.Routes.HOME) {
                val homeViewModel: com.spendly.tracker.presentation.home.HomeViewModel = hiltViewModel()
                val homeUiState by homeViewModel.uiState.collectAsState()
                val transactionsPeriod = com.spendly.tracker.presentation.common.defaultTimePeriodNavParam(
                    homeUiState.useFinancialMonth
                )
                HomeScreen(
                    viewModel = homeViewModel,
                    navController = rootNavController ?: navController,
                    blurEffects = themeState.blurEffectsEnabled,
                    onOpenPlannedPurchases = {
                        navController.navigate(Constants.Routes.PLANNED_PURCHASES) { launchSingleTop = true }
                    },
                    onAddPlannedPurchase = {
                        navController.navigate("${Constants.Routes.PLANNED_PURCHASES}?add=true") { launchSingleTop = true }
                    },
                    onNavigateToPayPeriodSettings = {
                        rootNavController?.navigate(
                            com.spendly.tracker.navigation.PayPeriodSettings
                        ) { launchSingleTop = true }
                    },
                    onNavigateToPayPeriodExplorer = { startEpoch, endEpoch ->
                        navController.navigate(
                            "${Constants.Routes.PAY_PERIOD_EXPLORER}/$startEpoch/$endEpoch",
                        ) { launchSingleTop = true }
                    },
                    onNavigateToSettings = {
                        navController.navigate(Constants.Routes.SETTINGS) {
                            launchSingleTop = true
                        }
                    },
                    onNavigateToTransactions = { period ->
                        navController.navigate("transactions?period=$period") {
                            launchSingleTop = true
                        }
                    },
                    onNavigateToInvestmentTransactions = { period ->
                        navController.navigate("transactions?period=$period&type=INVESTMENT") {
                            launchSingleTop = true
                        }
                    },
                    onNavigateToIncomeTransactions = { period ->
                        navController.navigate("transactions?period=$period&type=INCOME") {
                            launchSingleTop = true
                        }
                    },
                    onNavigateToAnalytics = {
                        navController.navigate(Constants.Routes.ANALYTICS) {
                            launchSingleTop = true
                        }
                    },
                    onNavigateToTransactionsWithSearch = { period ->
                        navController.navigate("transactions?period=$period&focusSearch=true") {
                            launchSingleTop = true
                        }
                    },
                    onNavigateToThisWeekTransactions = { startEpochDay, endEpochDay ->
                        navController.navigate("transactions?startDateEpoch=$startEpochDay&endDateEpoch=$endEpochDay") {
                            launchSingleTop = true
                        }
                    },
                    onNavigateToSubscriptions = {
                        navController.navigate("subscriptions") {
                            launchSingleTop = true
                        }
                    },
                    onNavigateToPrepaidExpenses = {
                        navController.navigate("prepaid_expenses") {
                            launchSingleTop = true
                        }
                    },
                    onNavigateToTransactionGroups = {
                        rootNavController?.navigate(
                            com.spendly.tracker.navigation.TransactionGroups
                        ) { launchSingleTop = true }
                    },
                    onNavigateToBudgets = {
                        navController.navigate(Constants.Routes.BUDGETS) {
                            popUpTo(navController.graph.startDestinationId) {
                                saveState = true
                            }
                            launchSingleTop = true
                            restoreState = true
                        }
                    },
                    onNavigateToLoans = {
                        rootNavController?.navigate(
                            com.spendly.tracker.navigation.Loans
                        ) { launchSingleTop = true }
                    },
                    onLoanClick = { loanId ->
                        rootNavController?.navigate(
                            com.spendly.tracker.navigation.LoanDetail(loanId)
                        ) { launchSingleTop = true }
                    },
                    onNavigateToGoals = {
                        rootNavController?.navigate(
                            com.spendly.tracker.navigation.Goals
                        ) { launchSingleTop = true }
                    },
                    onNavigateToManageAccounts = {
                        navController.navigate("manage_accounts") {
                            launchSingleTop = true
                        }
                    },
                    onNavigateToAddScreen = {
                        rootNavController?.navigate(
                            com.spendly.tracker.navigation.AddTransaction()
                        ) { launchSingleTop = true }
                    },
                    onCreateSmartRule = rootNavController?.let { it::navigateToCreateSmartRule },
                    onTransactionClick = { transactionId ->
                        rootNavController?.navigate(
                            com.spendly.tracker.navigation.TransactionDetail(transactionId)
                        ) { launchSingleTop = true }
                    },
                    onGroupClick = { groupId ->
                        rootNavController?.navigate(
                            com.spendly.tracker.navigation.TransactionGroupDetail(groupId)
                        ) { launchSingleTop = true }
                    },
                    onTransactionTypeClick = { type ->
                        val route = buildString {
                            append("transactions?period=$transactionsPeriod")
                            type?.let { append("&type=$it") }
                        }
                        navController.navigate(route) {
                            launchSingleTop = true
                        }
                    },
                    onFabPositioned = { position ->
                        spotlightViewModel.updateFabPosition(position)
                    }
                )
            }

            composable(
                route = "transactions?category={category}&merchant={merchant}&period={period}&currency={currency}&focusSearch={focusSearch}&type={type}&categories={categories}&startDateEpoch={startDateEpoch}&endDateEpoch={endDateEpoch}&paymentMode={paymentMode}&bankName={bankName}&accountLast4={accountLast4}&minAmount={minAmount}&maxAmount={maxAmount}",
                arguments = listOf(
                    navArgument("category") {
                        type = NavType.StringType
                        nullable = true
                        defaultValue = null
                    },
                    navArgument("merchant") {
                        type = NavType.StringType
                        nullable = true
                        defaultValue = null
                    },
                    navArgument("period") {
                        type = NavType.StringType
                        nullable = true
                        defaultValue = null
                    },
                    navArgument("currency") {
                        type = NavType.StringType
                        nullable = true
                        defaultValue = null
                    },
                    navArgument("focusSearch") {
                        type = NavType.BoolType
                        defaultValue = false
                    },
                    navArgument("type") {
                        type = NavType.StringType
                        nullable = true
                        defaultValue = null
                    },
                    navArgument("categories") {
                        type = NavType.StringType
                        nullable = true
                        defaultValue = null
                    },
                    navArgument("startDateEpoch") {
                        type = NavType.StringType
                        nullable = true
                        defaultValue = null
                    },
                    navArgument("endDateEpoch") {
                        type = NavType.StringType
                        nullable = true
                        defaultValue = null
                    },
                    navArgument("paymentMode") {
                        type = NavType.StringType
                        nullable = true
                        defaultValue = null
                    },
                    navArgument("bankName") {
                        type = NavType.StringType
                        nullable = true
                        defaultValue = null
                    },
                    navArgument("accountLast4") {
                        type = NavType.StringType
                        nullable = true
                        defaultValue = null
                    },
                    navArgument("minAmount") {
                        type = NavType.StringType
                        nullable = true
                        defaultValue = null
                    },
                    navArgument("maxAmount") {
                        type = NavType.StringType
                        nullable = true
                        defaultValue = null
                    }
                )
            ) { backStackEntry ->
                val category = backStackEntry.arguments?.getString("category")
                val merchant = backStackEntry.arguments?.getString("merchant")
                val period = backStackEntry.arguments?.getString("period")
                val currency = backStackEntry.arguments?.getString("currency")
                val focusSearch = backStackEntry.arguments?.getBoolean("focusSearch") ?: false
                val transactionType = backStackEntry.arguments?.getString("type")
                val categories = backStackEntry.arguments?.getString("categories")
                val periodStartEpoch = backStackEntry.arguments?.getString("startDateEpoch")?.toLongOrNull()
                val periodEndEpoch = backStackEntry.arguments?.getString("endDateEpoch")?.toLongOrNull()
                val paymentMode = backStackEntry.arguments?.getString("paymentMode")
                val bankName = backStackEntry.arguments?.getString("bankName")
                val accountLast4 = backStackEntry.arguments?.getString("accountLast4")
                val minAmount = backStackEntry.arguments?.getString("minAmount")?.toLongOrNull()
                val maxAmount = backStackEntry.arguments?.getString("maxAmount")?.toLongOrNull()

                TransactionsScreen(
                    modifier = Modifier.imePadding(),
                    initialCategory = category,
                    initialMerchant = merchant,
                    initialPeriod = period,
                    initialCurrency = currency,
                    focusSearch = focusSearch,
                    initialTransactionType = transactionType,
                    initialPaymentMode = paymentMode,
                    initialCategories = categories,
                    initialPeriodStartEpoch = periodStartEpoch,
                    initialPeriodEndEpoch = periodEndEpoch,
                    initialBankName = bankName,
                    initialAccountLast4 = accountLast4,
                    initialMinAmount = minAmount,
                    initialMaxAmount = maxAmount,
                    onNavigateBack = {
                        navController.safePopBackStack()
                    },
                    onCreateSmartRule = rootNavController?.let { it::navigateToCreateSmartRule },
                    onTransactionClick = { transactionId ->
                        rootNavController?.navigate(
                            com.spendly.tracker.navigation.TransactionDetail(transactionId)
                        ) { launchSingleTop = true }
                    },
                    onAddTransactionClick = {
                        rootNavController?.navigate(
                            com.spendly.tracker.navigation.AddTransaction()
                        ) { launchSingleTop = true }
                    },
                    onNavigateToSettings = {
                        navController.navigate(Constants.Routes.SETTINGS) {
                            launchSingleTop = true
                        }
                    }
                )
            }

            // Both Home shortcuts open the same screen with the relevant filter selected.
            listOf("subscriptions" to false, "prepaid_expenses" to true).forEach { (route, startOnPrepaid) ->
                composable(route) {
                    SubscriptionsScreen(
                        startOnPrepaid = startOnPrepaid,
                        onNavigateBack = {
                            if (navController.currentBackStackEntry?.lifecycle?.currentState == Lifecycle.State.RESUMED &&
                                !navController.popBackStack()
                            ) {
                                navController.navigate(Constants.Routes.HOME) {
                                    popUpTo(navController.graph.startDestinationId) { saveState = true }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            }
                        },
                        onAddSubscriptionClick = {
                            rootNavController?.navigate(
                                com.spendly.tracker.navigation.AddTransaction(initialTab = 1)
                            ) { launchSingleTop = true }
                        },
                        onAddPrepaidClick = {
                            rootNavController?.navigate(
                                com.spendly.tracker.navigation.AddTransaction(initialTab = 2)
                            ) { launchSingleTop = true }
                        },
                        onOpenPrepaidPlan = {
                            rootNavController?.navigate(
                                com.spendly.tracker.navigation.PrepaidPlan(it)
                            ) { launchSingleTop = true }
                        }
                    )
                }
            }

            composable(Constants.Routes.ANALYTICS) {
                com.spendly.tracker.ui.screens.analytics.AnalyticsScreen(
                    onNavigateToChat = {
                        navController.navigate(Constants.Routes.CHAT) {
                            launchSingleTop = true
                        }
                    },
                    onNavigateToTransactions = { category, merchant, period, currency, transactionType, startDateEpoch, endDateEpoch, paymentMode, bankName, accountLast4 ->
                        val route = buildString {
                            append("transactions")
                            val params = mutableListOf<String>()
                            category?.let {
                                val encoded = java.net.URLEncoder.encode(it, "UTF-8")
                                params.add("category=$encoded")
                            }
                            merchant?.let {
                                val encoded = java.net.URLEncoder.encode(it, "UTF-8")
                                params.add("merchant=$encoded")
                            }
                            period?.let {
                                params.add("period=$it")
                            }
                            currency?.let {
                                params.add("currency=$it")
                            }
                            transactionType?.let {
                                params.add("type=$it")
                            }
                            startDateEpoch?.let {
                                params.add("startDateEpoch=$it")
                            }
                            endDateEpoch?.let {
                                params.add("endDateEpoch=$it")
                            }
                            paymentMode?.let {
                                params.add("paymentMode=$it")
                            }
                            bankName?.let {
                                val encoded = java.net.URLEncoder.encode(it, "UTF-8")
                                params.add("bankName=$encoded")
                            }
                            accountLast4?.let {
                                val encoded = java.net.URLEncoder.encode(it, "UTF-8")
                                params.add("accountLast4=$encoded")
                            }
                            if (params.isNotEmpty()) {
                                append("?")
                                append(params.joinToString("&"))
                            }
                        }
                        navController.navigate(route) {
                            launchSingleTop = true
                        }
                    },
                    onNavigateToTransactionsByAmount = { minAmount, maxAmount, currency, transactionType, startDateEpoch, endDateEpoch ->
                        val params = mutableListOf("period=${com.spendly.tracker.presentation.common.TimePeriod.CUSTOM.name}")
                        minAmount?.let { params.add("minAmount=$it") }
                        maxAmount?.let { params.add("maxAmount=$it") }
                        currency?.let { params.add("currency=$it") }
                        transactionType?.let { params.add("type=$it") }
                        startDateEpoch?.let { params.add("startDateEpoch=$it") }
                        endDateEpoch?.let { params.add("endDateEpoch=$it") }
                        navController.navigate("transactions?${params.joinToString("&")}") {
                            launchSingleTop = true
                        }
                    },
                    onNavigateToHome = {
                        navController.navigate(Constants.Routes.HOME) {
                            popUpTo(navController.graph.startDestinationId) {
                                saveState = true
                            }
                            launchSingleTop = true
                            restoreState = true
                        }
                    },
                    onNavigateToBehavioralStats = {
                        navController.navigate("behavioral_stats") {
                            launchSingleTop = true
                        }
                    },
                    onNavigateToBreakdown = { tileKey ->
                        navController.navigate("analytics_breakdown/$tileKey") {
                            launchSingleTop = true
                        }
                    },
                    onNavigateToInsights = {
                        rootNavController?.navigate(
                            com.spendly.tracker.navigation.Insights
                        ) { launchSingleTop = true }
                    },
                    onNavigateToCreditCardAnalytics = { startEpoch, endEpoch, currency ->
                        navController.navigate("${Constants.Routes.CREDIT_CARD_ANALYTICS}/$startEpoch/$endEpoch/$currency") {
                            launchSingleTop = true
                        }
                    },
                    onNavigateToSavings = {
                        navController.navigate(Constants.Routes.SAVINGS) {
                            launchSingleTop = true
                        }
                    },
                    onNavigateToCategoryAnalytics = { category ->
                        navController.navigate("${Constants.Routes.CATEGORY_ANALYTICS}/${encodeNavigationFilter(category)}") {
                            launchSingleTop = true
                        }
                    },
                )
            }

            composable(
                route = "${Constants.Routes.CATEGORY_ANALYTICS}/{category}",
                arguments = listOf(navArgument("category") { type = NavType.StringType }),
            ) { entry ->
                val analyticsEntry = remember(entry) { navController.getBackStackEntry(Constants.Routes.ANALYTICS) }
                val category = URLDecoder.decode(requireNotNull(entry.arguments?.getString("category")), "UTF-8")
                CategoryAnalyticsScreen(
                    category = category,
                    viewModel = hiltViewModel(analyticsEntry),
                    onNavigateBack = { navController.safePopBackStack() },
                    onNavigateToTransactions = { merchant, range, currency ->
                        val params = mutableListOf(
                            "category=${encodeNavigationFilter(category)}",
                            "period=${TimePeriod.CUSTOM.name}",
                            "type=${TransactionTypeFilter.EXPENSE.name}",
                            "currency=${Uri.encode(currency)}",
                            "startDateEpoch=${range.first.toEpochDay()}",
                            "endDateEpoch=${range.second.toEpochDay()}",
                        )
                        merchant?.let { params.add("merchant=${encodeNavigationFilter(it)}") }
                        navController.navigate("${Constants.Routes.TRANSACTIONS}?${params.joinToString("&")}") {
                            launchSingleTop = true
                        }
                    },
                )
            }

            val savingsRoute = Constants.Routes.SAVINGS
            val goalRoute = "$savingsRoute/goal"
            val editorRoute = "$goalRoute/edit"
            composable(savingsRoute) {
                LaunchedEffect(editSavingsGoal) {
                    if (editSavingsGoal) {
                        navController.navigate(editorRoute) { launchSingleTop = true }
                        onEditSavingsGoalHandled()
                    }
                }
                SavingsScreen(
                    onNavigateBack = { navController.safePopBackStack() },
                    onOpenTrends = { navController.navigate("$savingsRoute/trends") { launchSingleTop = true } },
                    onOpenGoal = { navController.navigate(goalRoute) { launchSingleTop = true } },
                    onOpenPlannedPurchases = {
                        navController.navigate(Constants.Routes.PLANNED_PURCHASES) { launchSingleTop = true }
                    },
                    viewModel = hiltViewModel(),
                )
            }
            composable("$savingsRoute/trends") { entry ->
                val owner = remember(entry) { navController.getBackStackEntry(savingsRoute) }
                SavingsTrendsScreen({ navController.safePopBackStack() }, hiltViewModel(owner))
            }
            composable(goalRoute) { entry ->
                val owner = remember(entry) { navController.getBackStackEntry(savingsRoute) }
                SavingsGoalScreen(
                    onNavigateBack = { navController.safePopBackStack() },
                    onEdit = { isNew ->
                        navController.navigate("$editorRoute?new=$isNew") { launchSingleTop = true }
                    },
                    onOpenPage = { page ->
                        navController.navigate("$goalRoute/${page.name.lowercase()}") { launchSingleTop = true }
                    },
                    viewModel = hiltViewModel(owner),
                )
            }
            SavingsGoalPage.entries.forEach { page ->
                composable("$goalRoute/${page.name.lowercase()}") { entry ->
                    val owner = remember(entry) { navController.getBackStackEntry(savingsRoute) }
                    SavingsGoalChildScreen(page, { navController.safePopBackStack() }, hiltViewModel(owner))
                }
            }
            composable(
                route = "$editorRoute?new={new}",
                arguments = listOf(navArgument("new") {
                    type = NavType.BoolType
                    defaultValue = false
                }),
            ) { entry ->
                val owner = remember(entry) { navController.getBackStackEntry(savingsRoute) }
                SavingsGoalEditScreen(
                    isNew = entry.arguments?.getBoolean("new") == true,
                    onNavigateBack = { navController.safePopBackStack() },
                    viewModel = hiltViewModel(owner),
                )
            }

            composable(
                route = "${Constants.Routes.PLANNED_PURCHASES}?add={add}",
                arguments = listOf(navArgument("add") {
                    type = NavType.BoolType
                    defaultValue = false
                }),
            ) { backStackEntry ->
                com.spendly.tracker.ui.screens.savings.PlannedPurchasesScreen(
                    onNavigateBack = { navController.safePopBackStack() },
                    openAddOnEntry = backStackEntry.arguments?.getBoolean("add") == true,
                    onRecordPurchase = { id ->
                        rootNavController?.navigate(com.spendly.tracker.navigation.AddTransaction(plannedPurchaseId = id)) {
                            launchSingleTop = true
                        }
                    },
                )
            }

            composable(
                route = Constants.Routes.ANALYTICS_BREAKDOWN,
                arguments = listOf(
                    navArgument("tileKey") { type = NavType.StringType },
                ),
            ) { backStackEntry ->
                val tileKey = backStackEntry.arguments?.getString("tileKey") ?: "outflow"
                com.spendly.tracker.ui.screens.analytics.AnalyticsBreakdownScreen(
                    tileKey = tileKey,
                    navController = navController,
                    onNavigateBack = { navController.safePopBackStack() },
                    onNavigateToTransactions = { category, merchant, period, currency, transactionType, startDateEpoch, endDateEpoch, paymentMode, bankName, accountLast4 ->
                        val route = buildString {
                            append("transactions")
                            val params = mutableListOf<String>()
                            category?.let {
                                val encoded = java.net.URLEncoder.encode(it, "UTF-8")
                                params.add("category=$encoded")
                            }
                            merchant?.let {
                                val encoded = java.net.URLEncoder.encode(it, "UTF-8")
                                params.add("merchant=$encoded")
                            }
                            period?.let { params.add("period=$it") }
                            currency?.let { params.add("currency=$it") }
                            transactionType?.let { params.add("type=$it") }
                            startDateEpoch?.let { params.add("startDateEpoch=$it") }
                            endDateEpoch?.let { params.add("endDateEpoch=$it") }
                            paymentMode?.let { params.add("paymentMode=$it") }
                            bankName?.let {
                                val encoded = java.net.URLEncoder.encode(it, "UTF-8")
                                params.add("bankName=$encoded")
                            }
                            accountLast4?.let {
                                val encoded = java.net.URLEncoder.encode(it, "UTF-8")
                                params.add("accountLast4=$encoded")
                            }
                            if (params.isNotEmpty()) {
                                append("?")
                                append(params.joinToString("&"))
                            }
                        }
                        navController.navigate(route) { launchSingleTop = true }
                    },
                    onNavigateToCreditCardAnalytics = { startEpoch, endEpoch, currency ->
                        navController.navigate("${Constants.Routes.CREDIT_CARD_ANALYTICS}/$startEpoch/$endEpoch/$currency") {
                            launchSingleTop = true
                        }
                    },
                )
            }

            composable(
                route = "${Constants.Routes.CREDIT_CARD_ANALYTICS}/{startEpoch}/{endEpoch}/{currency}",
                arguments = listOf(
                    navArgument("startEpoch") { type = NavType.LongType },
                    navArgument("endEpoch") { type = NavType.LongType },
                    navArgument("currency") { type = NavType.StringType },
                ),
            ) {
                com.spendly.tracker.ui.screens.analytics.CreditCardAnalyticsScreen(
                    onNavigateBack = { navController.safePopBackStack() },
                    onNavigateToTransaction = { txnId ->
                        rootNavController?.navigate(
                            com.spendly.tracker.navigation.TransactionDetail(txnId)
                        )
                    },
                )
            }

            composable(
                route = "${Constants.Routes.PAY_PERIOD_EXPLORER}/{startEpoch}/{endEpoch}",
                arguments = listOf(
                    navArgument("startEpoch") { type = NavType.LongType },
                    navArgument("endEpoch") { type = NavType.LongType },
                ),
            ) { backStackEntry ->
                val start = backStackEntry.arguments?.getLong("startEpoch") ?: 0L
                val end = backStackEntry.arguments?.getLong("endEpoch") ?: 0L
                com.spendly.tracker.ui.screens.payperiod.PayPeriodExplorerScreen(
                    periodStartEpochDay = start,
                    periodEndEpochDay = end,
                    onNavigateBack = { navController.safePopBackStack() },
                )
            }

            composable(Constants.Routes.CHAT) {
                ChatScreen(
                    onNavigateBack = { navController.safePopBackStack() },
                    onNavigateToSettings = {
                        navController.navigate(Constants.Routes.SETTINGS) {
                            launchSingleTop = true
                        }
                    },
                )
            }

            composable(Constants.Routes.BUDGETS) {
                com.spendly.tracker.presentation.budgetgroups.BudgetGroupsScreen(
                    onNavigateBack = {
                        navController.navigate(Constants.Routes.HOME) {
                            popUpTo(navController.graph.startDestinationId) {
                                saveState = true
                            }
                            launchSingleTop = true
                            restoreState = true
                        }
                    },
                    onNavigateToGroupEdit = { groupId ->
                        rootNavController?.navigate(
                            com.spendly.tracker.navigation.BudgetGroupEdit(groupId)
                        ) { launchSingleTop = true }
                    },
                    onNavigateToCategory = { category, yearMonth, currency ->
                        rootNavController?.navigate(
                            com.spendly.tracker.navigation.TransactionsWithFilter(
                                category = category,
                                period = yearMonth,
                                currency = currency
                            )
                        ) { launchSingleTop = true }
                    }
                )
            }

            composable("behavioral_stats") {
                com.spendly.tracker.ui.screens.behavioral.BehavioralStatsScreen(
                    onNavigateBack = {
                        navController.safePopBackStack()
                    },
                    onNavigateToTransaction = { transactionId ->
                        rootNavController?.navigate(
                            com.spendly.tracker.navigation.TransactionDetail(transactionId)
                        ) { launchSingleTop = true }
                    },
                    onNavigateToTransactionsMultiCategory = { categories, period, currency, startDateEpoch, endDateEpoch ->
                        val route = buildString {
                            append("transactions")
                            val params = mutableListOf("categories=$categories")
                            period?.let { params.add("period=$it") }
                            currency?.let { params.add("currency=$it") }
                            startDateEpoch?.let { params.add("startDateEpoch=$it") }
                            endDateEpoch?.let { params.add("endDateEpoch=$it") }
                            append("?")
                            append(params.joinToString("&"))
                        }
                        navController.navigate(route) { launchSingleTop = true }
                    },
                )
            }

            composable(Constants.Routes.SETTINGS) {
                SettingsScreen(
                    onNavigateToMonthlyReport = {
                        rootNavController?.navigate(com.spendly.tracker.navigation.MonthlyReport) { launchSingleTop = true }
                    },
                    themeViewModel = themeViewModel,
                    onNavigateBack = {
                        navController.safePopBackStack()
                    },
                    onNavigateToCategories = {
                        navController.navigate("categories") {
                            launchSingleTop = true
                        }
                    },
                    onNavigateToUnrecognizedSms = {
                        navController.navigate("unrecognized_sms") {
                            launchSingleTop = true
                        }
                    },
                    onNavigateToMerchantAliases = {
                        rootNavController?.navigate(
                            com.spendly.tracker.navigation.MerchantAliases
                        ) { launchSingleTop = true }
                    },
                    onNavigateToManageAccounts = {
                        navController.navigate("manage_accounts") {
                            launchSingleTop = true
                        }
                    },
                    onNavigateToRules = {
                        rootNavController?.navigate(
                            com.spendly.tracker.navigation.Rules
                        ) { launchSingleTop = true }
                    },
                    onNavigateToBudgets = {
                        navController.navigate(Constants.Routes.BUDGETS) {
                            popUpTo(navController.graph.startDestinationId) {
                                saveState = true
                            }
                            launchSingleTop = true
                            restoreState = true
                        }
                    },
                    onNavigateToExchangeRates = {
                        rootNavController?.navigate(
                            com.spendly.tracker.navigation.ExchangeRates
                        ) { launchSingleTop = true }
                    },
                    onNavigateToAppearance = {
                        navController.navigate("appearance") {
                            launchSingleTop = true
                        }
                    },
                    onNavigateToImportStatement = {
                        navController.navigate("import_statement") {
                            launchSingleTop = true
                        }
                    },
                    onNavigateToPayPeriodSettings = {
                        rootNavController?.navigate(
                            com.spendly.tracker.navigation.PayPeriodSettings
                        ) { launchSingleTop = true }
                    },
                    onNavigateToSmsParserDebug = {
                        navController.navigate(Constants.Routes.SMS_PARSER_DEBUG) {
                            launchSingleTop = true
                        }
                    },
                    onNavigateToConnectorSettings = {
                        rootNavController?.navigate(
                            com.spendly.tracker.navigation.ConnectorSettings
                        ) { launchSingleTop = true }
                    },
                    onNavigateToConnectorAnalysis = {
                        rootNavController?.navigate(
                            com.spendly.tracker.navigation.ConnectorAnalysis
                        ) { launchSingleTop = true }
                    }
                )
            }

            composable(Constants.Routes.SMS_PARSER_DEBUG) {
                com.spendly.tracker.ui.screens.settings.SmsParserDebugScreen(
                    onNavigateBack = { navController.safePopBackStack() }
                )
            }

            composable("appearance") {
                AppearanceScreen(
                    onNavigateBack = {
                        navController.safePopBackStack()
                    },
                    themeViewModel = themeViewModel
                )
            }

            composable("categories") {
                com.spendly.tracker.presentation.categories.CategoriesScreen(
                    onNavigateBack = {
                        navController.safePopBackStack()
                    }
                )
            }

            composable("unrecognized_sms") {
                com.spendly.tracker.ui.screens.unrecognized.UnrecognizedSmsScreen(
                    onNavigateBack = {
                        navController.safePopBackStack()
                    }
                )
            }

            composable("faq") {
                com.spendly.tracker.ui.screens.settings.FAQScreen(
                    onNavigateBack = {
                        navController.safePopBackStack()
                    }
                )
            }

            composable("manage_accounts") {
                com.spendly.tracker.presentation.accounts.ManageAccountsScreen(
                    onNavigateBack = {
                        navController.safePopBackStack()
                    },
                    onNavigateToAddAccount = {
                        navController.navigate("add_account") {
                            launchSingleTop = true
                        }
                    }
                )
            }


            composable("add_account") {
                com.spendly.tracker.presentation.accounts.AddAccountScreen(
                    onNavigateBack = {
                        navController.safePopBackStack()
                    }
                )
            }
        } // end NavHost
        } // end centered content Box

        if (!useNavigationRail) {
            SpendlyBottomNavigation(
                modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth(),
                navController = navController,
                currentDestination = navBackStackEntry?.destination,
                navBarStyle = themeState.navBarStyle,
                blurEffects = themeState.blurEffectsEnabled,
                hazeState = hazeState,
                visible = isBottomNavTabRoute,
            )
        }

        // Spotlight Tutorial overlay - outside Scaffold to overlay everything
        if (baseRoute == Constants.Routes.HOME && spotlightState.showTutorial && spotlightState.fabPosition != null) {
            val homeViewModel: com.spendly.tracker.presentation.home.HomeViewModel? =
                navController.currentBackStackEntry?.let { hiltViewModel(it) }

            SpotlightTutorial(
                isVisible = true,
                targetPosition = spotlightState.fabPosition,
                message = "Long-press here to scan your SMS messages for transactions",
                onDismiss = {
                    spotlightViewModel.dismissTutorial()
                },
                onTargetClick = {
                    homeViewModel?.scanSmsMessages()
                }
            )
        }
        } // end inner Box
    } // end Row
    } // end CompositionLocalProvider
}
