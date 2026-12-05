package com.spendly.tracker.presentation.home

import com.spendly.tracker.ui.theme.Dimensions
import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import android.view.HapticFeedbackConstants
import androidx.activity.ComponentActivity
import androidx.work.WorkInfo
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.interaction.collectIsPressedAsState

import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.outlined.Savings
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.TrendingUp
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier

import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.geometry.Rect
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.PreviewParameter
import androidx.compose.ui.tooling.preview.PreviewParameterProvider
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.window.Dialog
import kotlinx.coroutines.delay
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.navigation.NavController
import com.spendly.tracker.R
import com.spendly.tracker.data.database.entity.LoanEntity
import com.spendly.tracker.data.database.entity.TransactionEntity
import com.spendly.tracker.data.database.entity.TransactionType
import com.spendly.tracker.domain.model.HomeTile
import com.spendly.tracker.ui.components.SpendlyCard
import com.spendly.tracker.ui.components.cards.SpendlyCardV2
import com.spendly.tracker.ui.components.EmptyReason
import com.spendly.tracker.ui.components.SpendlyScaffold
import com.spendly.tracker.ui.components.SpendlyStateAction
import com.spendly.tracker.ui.components.SpendlyStateShell
import com.spendly.tracker.ui.components.SpendlyUiState
import com.spendly.tracker.ui.components.TransactionRow
import com.spendly.tracker.data.contacts.LocalMerchantDisplay
import com.spendly.tracker.utils.formatAmount
import com.spendly.tracker.ui.preview.SpendlyThemePreviews
import com.spendly.tracker.ui.components.PayPeriodSalarySuggestionDialog
import com.spendly.tracker.ui.components.SmsParsingProgressDialog
import com.spendly.tracker.ui.components.cards.HomeHeroPager
import com.spendly.tracker.ui.screens.payperiod.PayPeriodExplorerContent
import com.spendly.tracker.ui.components.cards.formatStatAmount
import com.spendly.tracker.ui.components.spotlightTarget
import com.spendly.tracker.presentation.common.defaultTimePeriodNavParam
import com.spendly.tracker.presentation.common.loanLabelFor
import com.spendly.tracker.ui.components.ProfileFilterDropdown
import com.spendly.tracker.ui.components.profileFilterIcon
import com.spendly.tracker.ui.components.CustomTitleTopAppBar
import com.spendly.tracker.ui.effects.overScrollVertical
import com.spendly.tracker.ui.effects.rememberOverscrollFlingBehavior
import com.spendly.tracker.ui.theme.*
import com.spendly.tracker.ui.utils.LocalWindowSizeInfo
import com.spendly.tracker.utils.CurrencyFormatter
import com.spendly.tracker.utils.DateRangeUtils
import dev.chrisbanes.haze.HazeDefaults
import dev.chrisbanes.haze.HazeEffectScope
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeEffect
import dev.chrisbanes.haze.hazeSource
import kotlinx.coroutines.launch
import java.math.BigDecimal
import java.time.DayOfWeek
import java.time.LocalDate

/**
 * Primary dashboard: hero balances and charts, date-scoped feed, and recent activity.
 * Layout follows **Pattern A — Hero home** ([docs/scaffold-patterns.md](../../../../../docs/scaffold-patterns.md)):
 * collapsing [CustomTitleTopAppBar], then scrollable content. Secondary actions also live in the quick-actions
 * sheet (menu FAB) to avoid crowding the hero.
 */

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    viewModel: HomeViewModel = hiltViewModel(),
    navController: NavController,
    blurEffects: Boolean = false,
    onNavigateToSettings: () -> Unit = {},
    onNavigateToTransactions: (period: String) -> Unit = {},
    onNavigateToInvestmentTransactions: (period: String) -> Unit = {},
    onNavigateToIncomeTransactions: (period: String) -> Unit = {},
    onNavigateToAnalytics: () -> Unit = {},
    onNavigateToTransactionsWithSearch: (period: String) -> Unit = {},
    onNavigateToSubscriptions: () -> Unit = {},
    onNavigateToBudgets: () -> Unit = {},
    onNavigateToLoans: () -> Unit = {},
    onNavigateToPrepaidExpenses: () -> Unit = {},
    onNavigateToTransactionGroups: () -> Unit = {},
    onLoanClick: (Long) -> Unit = {},
    onNavigateToGoals: () -> Unit = {},
    onNavigateToAddScreen: () -> Unit = {},
    onNavigateToManageAccounts: () -> Unit = {},
    onTransactionClick: (Long) -> Unit = {},
    onCreateSmartRule: ((Long) -> Unit)? = null,
    onGroupClick: (Long) -> Unit = {},
    onTransactionTypeClick: (String?) -> Unit = {},
    onFabPositioned: (Rect) -> Unit = {},
    onNavigateToPayPeriodSettings: () -> Unit = {},
    onNavigateToPayPeriodExplorer: (Long, Long) -> Unit = { _, _ -> },
    onNavigateToThisWeekTransactions: (startEpochDay: Long, endEpochDay: Long) -> Unit = { _, _ -> },
    onOpenPlannedPurchases: (() -> Unit)? = null,
    onAddPlannedPurchase: (() -> Unit)? = null,
) {
    val uiState by viewModel.uiState.collectAsState()
    val hiddenTiles by viewModel.hiddenHomeTiles.collectAsState()
    val hasTransactionHistory by viewModel.hasTransactionHistory.collectAsState()
    val showSubscriptions = HomeTile.SUBSCRIPTIONS !in hiddenTiles
    val showGoals = HomeTile.GOALS !in hiddenTiles
    val showPrepaidExpenses = HomeTile.PREPAID_EXPENSES !in hiddenTiles
    val showLoans = HomeTile.LOANS !in hiddenTiles
    val showTransactionGroups = HomeTile.TRANSACTION_GROUPS !in hiddenTiles
    val openPlannedPurchases = onOpenPlannedPurchases?.takeUnless { HomeTile.PLANNED_PURCHASES in hiddenTiles }
    val openPurchaseCount by viewModel.openPurchaseCount.collectAsState()
    val loansById by viewModel.loansById.collectAsState()
    val transactionsPeriod = defaultTimePeriodNavParam(uiState.useFinancialMonth)
    val deletedTransaction by viewModel.deletedTransaction.collectAsState()
    val smsScanWorkInfo by viewModel.smsScanWorkInfo.collectAsState()
    val activity = LocalActivity.current

    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    // State for full resync confirmation dialog and quick-actions sheet
    var showFullResyncDialog by remember { mutableStateOf(false) }
    var showActionsSheet by remember { mutableStateOf(false) }
    var showHomeTileSheet by rememberSaveable { mutableStateOf(false) }
    var keepHomeAtTop by remember { mutableStateOf(false) }
    var showHomeHelpDialog by remember { mutableStateOf(false) }
    var showSpendTimelineSheet by remember { mutableStateOf(false) }
    var showAvatarPicker by remember { mutableStateOf(false) }

    val context = LocalContext.current
    fun hasSmsPermission() = ContextCompat.checkSelfPermission(
        context, Manifest.permission.READ_SMS,
    ) == PackageManager.PERMISSION_GRANTED

    var smsAllowed by remember { mutableStateOf(hasSmsPermission()) }
    var smsRequested by rememberSaveable { mutableStateOf(false) }
    var scanStartFailed by rememberSaveable { mutableStateOf(false) }
    var fullScanRequested by rememberSaveable { mutableStateOf(false) }
    val permissions = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        smsRequested = true
        smsAllowed = hasSmsPermission()
        if (smsAllowed) viewModel.autoScanIfNeeded()
    }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        val granted = hasSmsPermission()
        if (granted && !smsAllowed) viewModel.autoScanIfNeeded()
        smsAllowed = granted
    }
    val grantSms: () -> Unit = {
        if (smsRequested && activity != null &&
            !ActivityCompat.shouldShowRequestPermissionRationale(activity, Manifest.permission.READ_SMS)
        ) {
            context.startActivity(
                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null)),
            )
        } else {
            permissions.launch(arrayOf(Manifest.permission.READ_SMS, Manifest.permission.RECEIVE_SMS))
        }
    }
    fun startScan(forceResync: Boolean = false) {
        smsAllowed = hasSmsPermission()
        if (!smsAllowed || uiState.isScanning) return
        fullScanRequested = forceResync
        scanStartFailed = !runCatching { viewModel.scanSmsMessages(forceResync) }.getOrDefault(false)
    }

    val feedStatus = homeFeedStatus(
        isLoading = uiState.isLoading,
        hasHistory = hasTransactionHistory,
        hasItems = uiState.recentItems.isNotEmpty(),
        isToday = uiState.selectedDate == LocalDate.now(),
        smsAllowed = smsAllowed,
        isScanning = uiState.isScanning,
        scanFailed = scanStartFailed || smsScanWorkInfo?.state == WorkInfo.State.FAILED,
    )

    // Haptic feedback
    val view = LocalView.current

    // Haptic on successful SMS scan completion
    LaunchedEffect(smsScanWorkInfo?.state) {
        if (smsScanWorkInfo?.state == WorkInfo.State.SUCCEEDED) {
            view.performHapticFeedback(HapticFeedbackConstants.CONFIRM)
        }
    }

    // Enter-always scroll behavior — top bar hides when scrolling down, reappears on scroll up
    val scrollBehaviorSmall = TopAppBarDefaults.enterAlwaysScrollBehavior()
    val scrollBehaviorLarge = scrollBehaviorSmall

    // Haze state for TopAppBar blur
    val hazeState = remember { HazeState() }

    val hazeStateHero = remember { HazeState() }

    // LazyColumn scroll state for overscroll physics
    val lazyListState = rememberLazyListState()
    LaunchedEffect(hiddenTiles) {
        // A restored tile can appear above the lazy list's current scroll anchor.
        if (keepHomeAtTop) lazyListState.requestScrollToItem(0)
    }

    // Staggered entrance animation state — only animates on first composition
    var hasAnimated by rememberSaveable { mutableStateOf(false) }
    val density = LocalDensity.current
    val slideOffsetPx = with(density) { 30.dp.roundToPx() }

    // Mark entrance animation as complete after all stagger delays have fired
    LaunchedEffect(Unit) {
        if (!hasAnimated) {
            delay(380)
            hasAnimated = true
        }
    }

    // Check for app updates and reviews when the screen is first displayed
    LaunchedEffect(Unit) {
        viewModel.autoScanIfNeeded()
        // Refresh account balances to ensure proper currency conversion
        viewModel.refreshAccountBalances()

        activity?.let {
            val componentActivity = it as ComponentActivity
            
            // Check for app updates
            viewModel.checkForAppUpdate(
                activity = componentActivity,
                snackbarHostState = snackbarHostState,
                scope = scope
            )
            
            // Check for in-app review eligibility
            viewModel.checkForInAppReview(componentActivity)
        }
    }
    
    // Refresh hidden accounts whenever this screen becomes visible
    // This ensures changes from ManageAccountsScreen are reflected immediately
    DisposableEffect(Unit) {
        viewModel.refreshHiddenAccounts()
        onDispose { }
    }
    
    // Handle delete undo snackbar
    LaunchedEffect(deletedTransaction) {
        deletedTransaction?.let { transaction ->
            // Clear the state immediately to prevent re-triggering
            viewModel.clearDeletedTransaction()
            
            scope.launch {
                val result = snackbarHostState.showSnackbar(
                    message = "Transaction deleted",
                    actionLabel = "Undo",
                    duration = SnackbarDuration.Short
                )
                if (result == SnackbarResult.ActionPerformed) {
                    // Pass the transaction directly since state is already cleared
                    viewModel.undoDeleteTransaction(transaction)
                }
            }
        }
    }
    
    // Confirm + undo snackbar after accepting a pay-period suggestion
    LaunchedEffect(uiState.payPeriodUpdateInfo) {
        val info = uiState.payPeriodUpdateInfo ?: return@LaunchedEffect
        viewModel.consumePayPeriodUpdateInfo()
        val rangeText = DateRangeUtils.formatDateRange(info.newRange.first, info.newRange.second)
        val result = snackbarHostState.showSnackbar(
            message = context.getString(R.string.pay_period_update_snackbar, rangeText),
            actionLabel = context.getString(R.string.txn_bulk_undo_action),
            duration = SnackbarDuration.Long
        )
        if (result == SnackbarResult.ActionPerformed) {
            viewModel.undoPayPeriodOverride()
        }
    }

    // Clear snackbar when navigating away
    DisposableEffect(Unit) {
        onDispose {
            snackbarHostState.currentSnackbarData?.dismiss()
        }
    }

    val spendTimelineSheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    uiState.payPeriodSuggestion?.let { suggestion ->
        PayPeriodSalarySuggestionDialog(
            suggestion = suggestion,
            onAccept = { viewModel.acceptPayPeriodSuggestion() },
            onDismiss = { viewModel.dismissPayPeriodSuggestion() },
        )
    }
    
    SpendlyScaffold(
        modifier = Modifier.nestedScroll(scrollBehaviorLarge.nestedScrollConnection),
        containerColor = MaterialTheme.colorScheme.surface,
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        customTopBar = {
            CustomTitleTopAppBar(
                scrollBehaviorSmall = scrollBehaviorSmall,
                scrollBehaviorLarge = scrollBehaviorLarge,
                title = stringResource(R.string.brand_display_name),
                isHomeScreen = true,
                userName = uiState.userName,
                profileImageUri = uiState.profileImageUri,
                profileBackgroundColor = uiState.profileBackgroundColor,
                onAvatarClick = { showAvatarPicker = true },
                hazeState = hazeState,
                blurEffects = blurEffects,
                actionContent = {
                    val colors = IconButtonDefaults.iconButtonColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainer.copy(
                            alpha = if (blurEffects) 0.5f else 1f,
                        ),
                        contentColor = MaterialTheme.colorScheme.inverseSurface,
                    )
                    Row(
                        modifier = Modifier.padding(end = Spacing.sm),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        IconButton(
                            onClick = {
                                keepHomeAtTop = !lazyListState.canScrollBackward
                                showHomeTileSheet = true
                            },
                            colors = colors,
                        ) {
                            Icon(
                                imageVector = Icons.Default.Tune,
                                contentDescription = stringResource(R.string.home_tiles_customize),
                                modifier = Modifier.size(Dimensions.Icon.medium),
                            )
                        }
                        IconButton(
                            onClick = {
                                view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                onNavigateToTransactionsWithSearch(transactionsPeriod)
                            },
                            colors = colors,
                        ) {
                            Icon(
                                imageVector = Icons.Default.Search,
                                contentDescription = stringResource(R.string.home_search),
                                modifier = Modifier.size(Dimensions.Icon.medium),
                            )
                        }
                        IconButton(onClick = { showActionsSheet = true }, colors = colors) {
                            Icon(Icons.Rounded.MoreVert, stringResource(R.string.home_open_actions))
                        }
                    }
                }
            )
        }
    ) { paddingValues ->
    val bottomInset = paddingValues.calculateBottomPadding() + LocalWindowSizeInfo.current.bottomNavBarPadding
    Box(modifier = Modifier.fillMaxSize()) {
        LazyColumn(
            state = lazyListState,
            modifier = Modifier
                .fillMaxSize()
                .hazeSource(hazeState)
                .overScrollVertical(),
            flingBehavior = rememberOverscrollFlingBehavior { lazyListState },
            contentPadding = PaddingValues(
                top = paddingValues.calculateTopPadding(),
                bottom = bottomInset + 24.dp + 56.dp + Dimensions.Padding.content,
            ),
        ) {
            if (HomeTile.SPENDING_SUMMARY !in hiddenTiles) item(key = HomeTile.SPENDING_SUMMARY.preferenceKey) {
                HomeHero(
                    uiState = uiState,
                    onToggleSpendingMode = viewModel::toggleSpendingMonthMode,
                    onCurrencySelect = viewModel::selectCurrency,
                    onNavigateToTransactions = { onNavigateToTransactions(transactionsPeriod) },
                    onNavigateToInvestmentTransactions = { onNavigateToInvestmentTransactions(transactionsPeriod) },
                    onNavigateToBudgets = onNavigateToBudgets,
                    onShowBreakdown = viewModel::showBreakdownDialog,
                    onOpenPayPeriodSettings = onNavigateToPayPeriodSettings,
                    onSpendSoFarClick = if (uiState.payPeriodStartEpochDay >= 0L && uiState.payPeriodEndEpochDay >= 0L) {
                        { showSpendTimelineSheet = true }
                    } else null,
                    blurEffects = blurEffects,
                    hazeState = hazeStateHero,
                )
            }

            if (feedStatus == HomeFeedStatus.PermissionOff || feedStatus == HomeFeedStatus.Failed ||
                feedStatus == HomeFeedStatus.Empty || feedStatus == HomeFeedStatus.Scanning
            ) {
                item(key = "home_feed_status") {
                    HomeFeedStatusPanel(feedStatus, grantSms, onNavigateToAddScreen) { startScan(fullScanRequested) }
                }
            }

            // ── Section 2: This week snapshot ────────────────────────────────
            if (hasTransactionHistory == true && HomeTile.THIS_WEEK !in hiddenTiles) item(key = HomeTile.THIS_WEEK.preferenceKey) {
                HomeThisWeekCard(
                    thisWeekSpend = uiState.thisWeekSpend,
                    lastWeekSpend = uiState.lastWeekSpend,
                    currency = uiState.selectedCurrency,
                    onClick = {
                        val weekStart = LocalDate.now().with(DayOfWeek.MONDAY)
                        val weekEnd = weekStart.plusDays(6)
                        onNavigateToThisWeekTransactions(weekStart.toEpochDay(), weekEnd.toEpochDay())
                    },
                    modifier = Modifier.padding(horizontal = Dimensions.Padding.content)
                )
            }

            // ── Section 3: Last 7 days bar chart ─────────────────────────────
            if (hasTransactionHistory == true && HomeTile.LAST_SEVEN_DAYS !in hiddenTiles && uiState.last7DaysSpend.isNotEmpty()) {
                item(key = HomeTile.LAST_SEVEN_DAYS.preferenceKey) {
                    HomeLast7DaysCard(
                        last7DaysSpend = uiState.last7DaysSpend,
                        previous7DaysTotal = uiState.last7DaysPrevTotal,
                        currency = uiState.selectedCurrency,
                        onClick = onNavigateToAnalytics,
                        modifier = Modifier.padding(horizontal = Dimensions.Padding.content, vertical = Spacing.xs)
                    )
                }
            }

            // ── Section 5: Smart Insights (after hero/chart, before goals) ──────
            if (HomeTile.SMART_INSIGHTS !in hiddenTiles && uiState.insights.isNotEmpty()) {
                item(key = HomeTile.SMART_INSIGHTS.preferenceKey) {
                    val visible = remember { mutableStateOf(hasAnimated) }
                    LaunchedEffect(Unit) {
                        if (!hasAnimated) { delay(10); visible.value = true }
                    }
                    AnimatedVisibility(
                        visible = visible.value,
                        enter = fadeIn(tween(Dimensions.Animation.standard)) + slideInVertically(
                            initialOffsetY = { slideOffsetPx },
                            animationSpec = tween(Dimensions.Animation.standard)
                        )
                    ) {
                        SmartInsightsCard(
                            insights = uiState.insights,
                            onInsightAction = { insight ->
                                when (insight.type) {
                                    InsightType.SUBSCRIPTION_UPCOMING -> onNavigateToSubscriptions()
                                    InsightType.GOAL_MILESTONE -> onNavigateToGoals()
                                    else -> onNavigateToAnalytics()
                                }
                            },
                            modifier = Modifier.padding(horizontal = Dimensions.Padding.content, vertical = Spacing.xs)
                        )
                    }
                }
            }

            if (showGoals) item(key = "goals") {
                GoalsPagerCard(
                    goals = uiState.activeGoals,
                    currency = uiState.selectedCurrency,
                    onClick = onNavigateToGoals,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = Dimensions.Padding.content, vertical = Spacing.xs)
                )
            }

            if (showSubscriptions || showPrepaidExpenses || showLoans || showTransactionGroups || openPlannedPurchases != null) item(key = "shortcuts") {
                HomeShortcutsCard(
                    subscriptionCount = uiState.activeSubscriptionCount,
                    onSubscriptions = onNavigateToSubscriptions.takeIf { showSubscriptions },
                    showPrepaidExpenses = showPrepaidExpenses,
                    showLoans = showLoans,
                    showTransactionGroups = showTransactionGroups,
                    prepaidCount = uiState.activePrepaidCount,
                    loanCount = uiState.openLoanCount,
                    groupCount = uiState.transactionGroupCount,
                    onPrepaidExpenses = onNavigateToPrepaidExpenses,
                    onLoans = onNavigateToLoans,
                    onTransactionGroups = onNavigateToTransactionGroups,
                    purchaseCount = openPurchaseCount,
                    onPlannedPurchases = openPlannedPurchases,
                    modifier = Modifier.padding(horizontal = Dimensions.Padding.content, vertical = Spacing.xs)
                )
            }

            // 2. Feed header — day zone (20ms)
            item(key = "daily_feed_header") {
                val visible = remember { mutableStateOf(hasAnimated) }
                LaunchedEffect(Unit) {
                    if (!hasAnimated) { delay(20); visible.value = true }
                }
                AnimatedVisibility(
                    visible = visible.value,
                    enter = fadeIn(tween(Dimensions.Animation.standard)) + slideInVertically(
                        initialOffsetY = { slideOffsetPx },
                        animationSpec = tween(Dimensions.Animation.standard)
                    )
                ) {
                    HomeFeedDateNavigator(
                        uiState = uiState,
                        transactionsPeriod = transactionsPeriod,
                        onNavigateToTransactions = onNavigateToTransactions,
                        onNavigateDateBy = viewModel::navigateDateBy,
                        onNavigateToDate = viewModel::navigateToDate,
                        getDailyExpensesForMonth = viewModel::getDailyExpensesForMonth,
                        getDailyExpensesBetween = viewModel::getDailyExpensesBetween,
                        modifier = Modifier.padding(horizontal = Dimensions.Padding.content),
                    )
                }
            }

            when {
                feedStatus == HomeFeedStatus.Loading || feedStatus == HomeFeedStatus.NoActivity -> {
                    item(key = "daily_feed_state") {
                        HomeFeedStatusPanel(feedStatus, grantSms, onNavigateToAddScreen) { startScan() }
                    }
                }
                !uiState.isLoading -> items(
                    items = uiState.recentItems,
                    key = { item ->
                        when (item) {
                            is HomeRecentItem.SingleTransaction -> "transaction_${item.transaction.id}"
                            is HomeRecentItem.GroupItem -> "group_${item.group.id}"
                        }
                    },
                ) { item ->
                    HomeTransactionRow(
                        item = item,
                        displayCurrency = uiState.selectedCurrency.takeIf { uiState.isUnifiedMode },
                        loansById = loansById,
                        onTransactionClick = onTransactionClick,
                        onGroupClick = onGroupClick,
                        onCreateSmartRule = onCreateSmartRule,
                        onExcludeToggle = viewModel::toggleExcludedFromTracking,
                        onDelete = viewModel::deleteTransaction,
                    )
                }
            }
        }

        // FAB press feedback: scale down while pressed (design.md § Motion & Animation).
        val fabInteractionSource = remember { MutableInteractionSource() }
        val fabPressed by fabInteractionSource.collectIsPressedAsState()
        val fabScale by animateFloatAsState(
            targetValue = if (fabPressed) 0.92f else 1f,
            animationSpec = spring(
                dampingRatio = Spring.DampingRatioNoBouncy,
                stiffness = Spring.StiffnessMedium,
            ),
            label = "fabScale",
        )

        Surface(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(
                    end = Dimensions.Padding.content,
                    bottom = bottomInset + Dimensions.Padding.content,
                )
                .graphicsLayer {
                    scaleX = fabScale
                    scaleY = fabScale
                }
                .combinedClickable(
                    role = Role.Button,
                    interactionSource = fabInteractionSource,
                    indication = null,
                    onLongClickLabel = stringResource(R.string.home_open_actions),
                    onClick = {
                        view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                        onNavigateToAddScreen()
                    },
                    onLongClick = {
                        view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                        showActionsSheet = true
                    },
                )
                .spotlightTarget(onFabPositioned),
            shape = CircleShape,
            color = MaterialTheme.colorScheme.primaryContainer,
            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
            tonalElevation = 4.dp,
            shadowElevation = 0.dp,
        ) {
            Box(
                modifier = Modifier.size(56.dp),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Default.Add,
                    contentDescription = stringResource(R.string.home_action_add),
                )
            }
        }

        AvatarPickerSheet(
            visible = showAvatarPicker,
            currentUri = uiState.profileImageUri,
            userName = uiState.userName,
            onDismiss = { showAvatarPicker = false },
            onSelect = { uri ->
                viewModel.updateProfileImage(uri)
                showAvatarPicker = false
            },
        )

        HomeActionsSheet(
            visible = showActionsSheet,
            isScanning = uiState.isScanning,
            smsAllowed = smsAllowed,
            onGrantSms = grantSms,
            onDismiss = { showActionsSheet = false },
            onRefresh = { startScan() },
            onAdd = onNavigateToAddScreen,
            onAddPurchase = onAddPlannedPurchase,
            onSearch = { onNavigateToTransactionsWithSearch(transactionsPeriod) },
            onBudgets = onNavigateToBudgets,
            onAnalytics = onNavigateToAnalytics,
            onFullResync = { showFullResyncDialog = true },
        )

        if (showHomeTileSheet) {
            HomeTileSheet(
                hiddenTiles = hiddenTiles,
                plannedPurchasesAvailable = onOpenPlannedPurchases != null,
                onToggleTile = viewModel::toggleHomeTile,
                onDismiss = { showHomeTileSheet = false },
            )
        }

        if (showHomeHelpDialog) {
            AlertDialog(
                onDismissRequest = { showHomeHelpDialog = false },
                title = {
                    Text(
                        text = stringResource(R.string.home_help_title),
                        style = MaterialTheme.typography.headlineSmall,
                    )
                },
                text = {
                    val scrollState = rememberScrollState()
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .verticalScroll(scrollState),
                        verticalArrangement = Arrangement.spacedBy(Spacing.md),
                    ) {
                        Text(
                            text = stringResource(R.string.home_help_categories_title),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = stringResource(R.string.home_help_categories_body),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            text = stringResource(R.string.home_help_tags_title),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = stringResource(R.string.home_help_tags_body),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                },
                confirmButton = {
                    TextButton(onClick = { showHomeHelpDialog = false }) {
                        Text(stringResource(R.string.home_help_got_it))
                    }
                },
            )
        }

        // Full Resync Confirmation Dialog
        if (showFullResyncDialog) {
            AlertDialog(
                onDismissRequest = { showFullResyncDialog = false },
                icon = {
                    Icon(
                        imageVector = Icons.Default.Sync,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                },
                title = {
                    Text("Full Resync")
                },
                text = {
                    Text(
                        "This will reprocess all SMS messages from scratch. " +
                        "Use this to fix issues caused by updated bank parsers.\n\n" +
                        "This may take a few seconds depending on your message history."
                    )
                },
                confirmButton = {
                    Button(
                        onClick = {
                            showFullResyncDialog = false
                            startScan(forceResync = true)
                        }
                    ) {
                        Text("Resync All")
                    }
                },
                dismissButton = {
                    TextButton(
                        onClick = { showFullResyncDialog = false }
                    ) {
                        Text("Cancel")
                    }
                }
            )
        }

        // SMS Parsing Progress Dialog
        SmsParsingProgressDialog(
            isVisible = uiState.isScanning && !showActionsSheet,
            workInfo = smsScanWorkInfo,
            onDismiss = { viewModel.cancelSmsScan() },
            onCancel = { viewModel.cancelSmsScan() }
        )

        if (uiState.showBreakdownDialog) {
            BreakdownDialog(
                currentMonthIncome = uiState.currentMonthIncome,
                currentMonthExpenses = uiState.currentMonthExpenses,
                currency = uiState.selectedCurrency,
                onNavigateToIncomeTransactions = {
                    viewModel.hideBreakdownDialog()
                    onNavigateToIncomeTransactions(transactionsPeriod)
                },
                onDismiss = { viewModel.hideBreakdownDialog() }
            )
        }

        if (showSpendTimelineSheet) {
            ModalBottomSheet(
                onDismissRequest = { showSpendTimelineSheet = false },
                sheetState = spendTimelineSheetState,
                dragHandle = { BottomSheetDefaults.DragHandle() },
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = Spacing.xl),
                ) {
                    Text(
                        text = stringResource(R.string.pay_period_explorer_title),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(
                            horizontal = Dimensions.Padding.content,
                            vertical = Spacing.sm,
                        ),
                    )
                    PayPeriodExplorerContent(
                        periodStartEpochDay = uiState.payPeriodStartEpochDay,
                        periodEndEpochDay = uiState.payPeriodEndEpochDay,
                        modifier = Modifier.fillMaxWidth(),
                        showViewTransactionsButton = true,
                        onViewTransactions = {
                            showSpendTimelineSheet = false
                            onNavigateToTransactions(transactionsPeriod)
                        },
                    )
                }
            }
        }

    }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun BreakdownDialog(
    currentMonthIncome: BigDecimal,
    currentMonthExpenses: BigDecimal,
    currency: String = "INR",
    onNavigateToIncomeTransactions: () -> Unit,
    onDismiss: () -> Unit,
) {
    val now = LocalDate.now()
    val currentPeriod = "${now.month.getDisplayName(java.time.format.TextStyle.FULL, java.util.Locale.getDefault())} 1–${now.dayOfMonth}"
    val incomeFormatted = CurrencyFormatter.formatCurrency(
        currentMonthIncome.setScale(0, java.math.RoundingMode.HALF_UP), currency
    )
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        dragHandle = { BottomSheetDefaults.DragHandle() },
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = Dimensions.Padding.content)
                .padding(bottom = Spacing.xl),
            verticalArrangement = Arrangement.spacedBy(Spacing.md),
        ) {
            Text(
                text = "Where does $incomeFormatted come from?",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
            )

            SpendlyCardV2(
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.primaryContainer
                ),
                modifier = Modifier.fillMaxWidth(),
                contentPadding = Spacing.sm,
            ) {
                Text(
                    text = "Total of all credit / salary transactions automatically detected from your bank SMS messages during this pay period.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                )
            }

            HorizontalDivider()

            Text(
                text = "This period  ·  $currentPeriod",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.primary,
            )

            // Income row — tappable to drill down into income transactions
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onNavigateToIncomeTransactions() }
                    .padding(vertical = Spacing.xs),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
                ) {
                    Text(
                        text = "Income (from SMS)",
                        style = MaterialTheme.typography.bodyLarge,
                    )
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                        contentDescription = "View income transactions",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp),
                    )
                }
                Text(
                    text = "+${CurrencyFormatter.formatCurrency(currentMonthIncome.abs(), currency)}",
                    style = MaterialTheme.typography.bodyLarge,
                    color = if (!isSystemInDarkTheme()) income_light else income_dark,
                )
            }

            BreakdownRow(label = "Expenses", amount = currentMonthExpenses, isIncome = false, currency = currency)

            TextButton(
                onClick = onDismiss,
                modifier = Modifier.align(Alignment.End),
            ) {
                Text("Close")
            }
        }
    }
}

@Composable
private fun BreakdownRow(
    label: String,
    amount: BigDecimal,
    isIncome: Boolean,
    isBold: Boolean = false,
    currency: String = "INR"
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = if (isBold) FontWeight.Bold else FontWeight.Normal
        )
        Text(
            text = "${if (isIncome) "+" else "-"}${CurrencyFormatter.formatCurrency(amount.abs(), currency)}",
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = if (isBold) FontWeight.Bold else FontWeight.Normal,
            color = if (isIncome) {
                if (!isSystemInDarkTheme()) income_light else income_dark
            } else {
                if (!isSystemInDarkTheme()) expense_light else expense_dark
            }
        )
    }
}

private enum class ListItemPosition { Top, Middle, Bottom, Single }

/**
 * Label for a loan-linked row ("Lent to Asha"), or null when the row is not part of a loan.
 * Loan-linked rows are neither income nor spend, so they must not read as a plain debit.
 */
private fun TransactionEntity.loanLabel(loansById: Map<Long, LoanEntity>): String? {
    val loanId = loanId ?: return null
    val loan = loansById[loanId] ?: return null
    return loanLabelFor(this, loan)
}

@Composable
private fun ListItemPosition.toShape(): RoundedCornerShape = when (this) {
    ListItemPosition.Top -> RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp, bottomStart = 4.dp, bottomEnd = 4.dp)
    ListItemPosition.Middle -> RoundedCornerShape(4.dp)
    ListItemPosition.Bottom -> RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp, bottomStart = 16.dp, bottomEnd = 16.dp)
    ListItemPosition.Single -> RoundedCornerShape(16.dp)
}

@Composable
private fun MenuListItem(
    headline: String,
    icon: @Composable () -> Unit,
    position: ListItemPosition,
    onClick: () -> Unit,
) {
    val shape = position.toShape()
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = Dimensions.Padding.content, vertical = 2.dp)
            .clip(shape)
            .background(MaterialTheme.colorScheme.surfaceContainerLow, shape)
            .clickable(onClick = onClick)
            .padding(horizontal = Dimensions.Padding.content, vertical = Spacing.sm)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            CompositionLocalProvider(
                LocalContentColor provides MaterialTheme.colorScheme.secondary
            ) { icon() }
            Text(
                text = headline,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

// ── Change this to switch between the two strip styles ───────────────────────
private enum class DateStripStyle { DotTrack, NumberStrip }
private val ACTIVE_DATE_STRIP = DateStripStyle.DotTrack

// ── Variant A: dot-on-a-line strip ───────────────────────────────────────────
@Composable
private fun DayDotTrack(
    days: List<LocalDate>,
    selectedDate: LocalDate,
    dailyTotals: Map<LocalDate, BigDecimal>,
    onSelectDate: (LocalDate) -> Unit,
    modifier: Modifier = Modifier,
) {
    val windowSizeInfo = LocalWindowSizeInfo.current
    val isCompact = windowSizeInfo.widthSizeClass == com.spendly.tracker.ui.utils.WindowWidthSizeClass.Compact
    val minDayWidth = if (isCompact) 48.dp else 0.dp

    Box(modifier = modifier.fillMaxWidth()) {
        // Connecting line behind the dots
        Box(
            modifier = Modifier
                .align(Alignment.Center)
                .fillMaxWidth()
                .padding(horizontal = 14.dp)
                .height(1.dp)
                .background(
                    MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f),
                    RoundedCornerShape(1.dp),
                ),
        )

        if (isCompact) {
            // Horizontal scroll on compact screens
            androidx.compose.foundation.layout.Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .selectableGroup(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                days.forEach { date ->
                    DayDotTrackItem(
                        date = date,
                        selectedDate = selectedDate,
                        dailyTotals = dailyTotals,
                        onSelectDate = onSelectDate,
                        minDayWidth = minDayWidth,
                    )
                }
            }
        } else {
            // Original layout for medium/expanded screens
            Row(
                modifier = Modifier.fillMaxWidth().selectableGroup(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                days.forEach { date ->
                    DayDotTrackItem(
                        date = date,
                        selectedDate = selectedDate,
                        dailyTotals = dailyTotals,
                        onSelectDate = onSelectDate,
                        minDayWidth = minDayWidth,
                    )
                }
            }
        }
    }
}

@Composable
private fun androidx.compose.foundation.layout.RowScope.DayDotTrackItem(
    date: LocalDate,
    selectedDate: LocalDate,
    dailyTotals: Map<LocalDate, BigDecimal>,
    onSelectDate: (LocalDate) -> Unit,
    minDayWidth: androidx.compose.ui.unit.Dp,
) {
    val isSelected = date == selectedDate
    val hasActivity = (dailyTotals[date] ?: BigDecimal.ZERO) > BigDecimal.ZERO
    val dateDescription = date.format(java.time.format.DateTimeFormatter.ofLocalizedDate(java.time.format.FormatStyle.FULL))
    val dotSize by animateDpAsState(
        targetValue = if (isSelected) 10.dp else if (hasActivity) 6.dp else 4.dp,
        animationSpec = tween(150),
        label = "dotSize",
    )
    // Compact: fixed 48.dp width inside a horizontally scrollable Row.
    // Medium/Expanded: equal share of the Row via weight (weight must be > 0).
    val sizeModifier =
        if (minDayWidth > 0.dp) Modifier.width(minDayWidth) else Modifier.weight(1f)
    Column(
        modifier = sizeModifier
            .heightIn(min = 48.dp)
            .semantics(mergeDescendants = true) { contentDescription = dateDescription }
            .selectable(selected = isSelected, role = Role.Tab, onClick = { onSelectDate(date) }),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically),
    ) {
        Text(
            text = date.dayOfWeek.getDisplayName(
                java.time.format.TextStyle.NARROW,
                java.util.Locale.getDefault(),
            ),
            style = MaterialTheme.typography.labelSmall,
            fontSize = 9.sp,
            color = if (isSelected) MaterialTheme.colorScheme.onSurface
            else MaterialTheme.colorScheme.onSurfaceVariant,
            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
            modifier = Modifier.clearAndSetSemantics {},
        )
        Box(
            modifier = Modifier
                .size(dotSize)
                .background(
                    color = when {
                        isSelected -> MaterialTheme.colorScheme.primary
                        hasActivity -> MaterialTheme.colorScheme.onSurfaceVariant
                        else -> MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)
                    },
                    shape = CircleShape,
                ),
        )
        Text(
            text = date.dayOfMonth.toString(),
            style = MaterialTheme.typography.labelSmall,
            fontSize = if (isSelected) 11.sp else 10.sp,
            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
            color = if (isSelected) MaterialTheme.colorScheme.onSurface
            else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.clearAndSetSemantics {},
        )
    }
}

// ── Variant D: number strip with accent underline ────────────────────────────
@Composable
private fun DayNumberStrip(
    days: List<LocalDate>,
    selectedDate: LocalDate,
    dailyTotals: Map<LocalDate, BigDecimal>,
    onSelectDate: (LocalDate) -> Unit,
    modifier: Modifier = Modifier,
) {
    val today = LocalDate.now()
    val windowSizeInfo = LocalWindowSizeInfo.current
    val isCompact = windowSizeInfo.widthSizeClass == com.spendly.tracker.ui.utils.WindowWidthSizeClass.Compact
    val minDayWidth = if (isCompact) 48.dp else 0.dp

    if (isCompact) {
        // Horizontal scroll on compact screens
        androidx.compose.foundation.layout.Row(
            modifier = modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            days.forEach { date ->
                DayNumberStripItem(
                    date = date,
                    selectedDate = selectedDate,
                    today = today,
                    dailyTotals = dailyTotals,
                    onSelectDate = onSelectDate,
                    minDayWidth = minDayWidth,
                )
            }
        }
    } else {
        // Original layout for medium/expanded screens
        Row(
            modifier = modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            days.forEach { date ->
                DayNumberStripItem(
                    date = date,
                    selectedDate = selectedDate,
                    today = today,
                    dailyTotals = dailyTotals,
                    onSelectDate = onSelectDate,
                    minDayWidth = minDayWidth,
                )
            }
        }
    }
}

@Composable
private fun androidx.compose.foundation.layout.RowScope.DayNumberStripItem(
    date: LocalDate,
    selectedDate: LocalDate,
    today: LocalDate,
    dailyTotals: Map<LocalDate, BigDecimal>,
    onSelectDate: (LocalDate) -> Unit,
    minDayWidth: androidx.compose.ui.unit.Dp,
) {
    val isSelected = date == selectedDate
    val hasActivity = (dailyTotals[date] ?: BigDecimal.ZERO) > BigDecimal.ZERO
    val underlineColor = MaterialTheme.colorScheme.primary
    val underlineAlpha by animateFloatAsState(
        targetValue = if (isSelected) 1f else 0f,
        animationSpec = tween(150),
        label = "underline",
    )
    // Compact: fixed 48.dp width inside a horizontally scrollable Row.
    // Medium/Expanded: equal share of the Row via weight (weight must be > 0).
    val sizeModifier =
        if (minDayWidth > 0.dp) Modifier.width(minDayWidth) else Modifier.weight(1f)
    Column(
        modifier = sizeModifier
            .clickable(
                indication = null,
                interactionSource = remember { MutableInteractionSource() },
            ) { onSelectDate(date) }
            .padding(bottom = 3.dp)
            .drawBehind {
                // Accent underline — color captured outside drawBehind scope
                val lineY = size.height
                drawLine(
                    color = underlineColor.copy(alpha = underlineAlpha),
                    start = androidx.compose.ui.geometry.Offset(size.width * 0.2f, lineY),
                    end = androidx.compose.ui.geometry.Offset(size.width * 0.8f, lineY),
                    strokeWidth = 2.dp.toPx(),
                    cap = androidx.compose.ui.graphics.StrokeCap.Round,
                )
            },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(
            text = date.dayOfWeek.getDisplayName(
                java.time.format.TextStyle.NARROW,
                java.util.Locale.getDefault(),
            ),
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
            color = if (isSelected) MaterialTheme.colorScheme.onSurfaceVariant
            else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f),
        )
        Text(
            text = date.dayOfMonth.toString(),
            style = MaterialTheme.typography.labelMedium.copy(fontSize = if (isSelected) 13.sp else 11.sp),
            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
            color = if (isSelected) MaterialTheme.colorScheme.onSurface
            else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f),
        )
        // Spend activity dot — tiny, only on days with transactions
        Box(
            modifier = Modifier
                .size(3.dp)
                .background(
                    color = if (hasActivity)
                        MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = if (isSelected) 0.7f else 0.35f)
                    else
                        androidx.compose.ui.graphics.Color.Transparent,
                    shape = CircleShape,
                ),
        )
    }
}

@Composable
private fun HomeFeedDateNavigator(
    uiState: HomeUiState,
    transactionsPeriod: String,
    onNavigateToTransactions: (String) -> Unit,
    onNavigateDateBy: (Int) -> Unit,
    onNavigateToDate: (LocalDate) -> Unit,
    getDailyExpensesForMonth: (LocalDate) -> kotlinx.coroutines.flow.Flow<Map<LocalDate, BigDecimal>>,
    getDailyExpensesBetween: (LocalDate, LocalDate) -> kotlinx.coroutines.flow.Flow<Map<LocalDate, BigDecimal>>,
    modifier: Modifier = Modifier,
) {
    val today = LocalDate.now()
    val selectedDate = uiState.selectedDate
    var showDatePicker by remember { mutableStateOf(false) }
    val isDark = isSystemInDarkTheme()
    val spendColor = if (isDark) expense_dark else expense_light
    val incomeColor = if (isDark) income_dark else income_light

    val netSpend = remember(uiState.recentItems, uiState.isUnifiedMode) {
        var net = BigDecimal.ZERO
        fun apply(tx: com.spendly.tracker.data.database.entity.TransactionEntity, amount: BigDecimal) {
            if (tx.isExcludedFromTracking) return
            if (tx.loanId != null) return // Loan rows are not real income/expense
            when (tx.transactionType) {
                TransactionType.EXPENSE,
                TransactionType.CREDIT -> net += amount
                TransactionType.INCOME -> net -= amount
                else -> Unit
            }
        }
        uiState.recentItems.forEach { item ->
            when (item) {
                is HomeRecentItem.SingleTransaction -> {
                    val tx = item.transaction
                    apply(tx, if (uiState.isUnifiedMode) item.convertedAmount ?: tx.amount else tx.amount)
                }
                is HomeRecentItem.GroupItem -> {
                    item.transactions.forEach { tx ->
                        apply(tx, if (uiState.isUnifiedMode) item.convertedAmounts[tx.id] ?: tx.amount else tx.amount)
                    }
                }
            }
        }
        net
    }

    val isNetIncome = netSpend < BigDecimal.ZERO
    val hasSpend = netSpend != BigDecimal.ZERO

    val stripStart = today.minusDays(6)
    val dailyTotals by produceState(
        initialValue = emptyMap<LocalDate, BigDecimal>(),
        key1 = stripStart,
        key2 = today,
    ) {
        getDailyExpensesBetween(stripStart, today).collect { value = it }
    }

    // Must track [today]: a bare remember { } freezes the 7-day window from first composition
    // (strip would never roll forward after midnight or when returning to Home days later).
    val stripDays = remember(today) { (6 downTo 0).map { today.minusDays(it.toLong()) } }

    val dayLabel = when (selectedDate) {
        today -> "Today"
        today.minusDays(1) -> "Yesterday"
        else -> selectedDate.format(java.time.format.DateTimeFormatter.ofPattern("EEE, MMM d"))
    }.uppercase()

    // Column wrapper is required — this composable is called inside AnimatedVisibility
    // which uses Box internally; without it siblings would overlap instead of stack.
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(Spacing.sm),
    ) {
        // ── Date strip (A: dot track  |  D: number strip) ────────────────────
        when (ACTIVE_DATE_STRIP) {
            DateStripStyle.DotTrack -> DayDotTrack(
                days = stripDays,
                selectedDate = selectedDate,
                dailyTotals = dailyTotals,
                onSelectDate = onNavigateToDate,
            )
            DateStripStyle.NumberStrip -> DayNumberStrip(
                days = stripDays,
                selectedDate = selectedDate,
                dailyTotals = dailyTotals,
                onSelectDate = onNavigateToDate,
            )
        }

        // ── Copilot-style section header ──────────────────────────────────────
        Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(4.dp))
                        .clickable(role = Role.Button, onClickLabel = stringResource(R.string.home_change_day)) {
                            showDatePicker = true
                        }
                        .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                        .padding(end = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        text = dayLabel,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.6.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                        contentDescription = null,
                        modifier = Modifier
                            .size(14.dp)
                            .graphicsLayer { rotationZ = -90f },
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (hasSpend) {
                    Text(
                        text = "${if (isNetIncome) "+" else ""}${
                            CurrencyFormatter.formatCurrency(netSpend.abs(), uiState.selectedCurrency)
                        }",
                        style = MaterialTheme.typography.amountText,
                        fontWeight = FontWeight.Bold,
                        color = if (isNetIncome) incomeColor else spendColor,
                        modifier = Modifier.align(Alignment.CenterVertically),
                    )
                }
            }

        }
    }

    if (showDatePicker) {
        CalendarBottomSheet(
            selectedDate = selectedDate,
            today = today,
            selectedCurrency = uiState.selectedCurrency,
            getDailyExpenses = getDailyExpensesForMonth,
            onDismiss = { showDatePicker = false },
            onDateSelected = { picked ->
                onNavigateToDate(picked)
                showDatePicker = false
            },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CalendarBottomSheet(
    selectedDate: LocalDate,
    today: LocalDate,
    selectedCurrency: String,
    getDailyExpenses: (LocalDate) -> kotlinx.coroutines.flow.Flow<Map<LocalDate, java.math.BigDecimal>>,
    onDismiss: () -> Unit,
    onDateSelected: (LocalDate) -> Unit,
) {
    var displayMonth by remember(selectedDate) { mutableStateOf(selectedDate.withDayOfMonth(1)) }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    val dailyExpenses by produceState(
        initialValue = emptyMap<LocalDate, java.math.BigDecimal>(),
        key1 = displayMonth,
    ) {
        getDailyExpenses(displayMonth).collect { value = it }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
        dragHandle = { BottomSheetDefaults.DragHandle() },
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = Spacing.md)
                .padding(bottom = Spacing.xl),
            verticalArrangement = Arrangement.spacedBy(Spacing.sm),
        ) {
            // Month navigation header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = { displayMonth = displayMonth.minusMonths(1) }) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                        contentDescription = "Previous month"
                    )
                }
                Text(
                    text = displayMonth.format(java.time.format.DateTimeFormatter.ofPattern("MMMM yyyy")),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
                IconButton(
                    onClick = { displayMonth = displayMonth.plusMonths(1) },
                    enabled = displayMonth.isBefore(today.withDayOfMonth(1))
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                        contentDescription = "Next month",
                        tint = if (displayMonth.isBefore(today.withDayOfMonth(1)))
                            MaterialTheme.colorScheme.onSurface
                        else
                            MaterialTheme.colorScheme.onSurface.copy(alpha = 0.3f)
                    )
                }
            }

            // Day-of-week headers
            val dowLabels = listOf("Su", "Mo", "Tu", "We", "Th", "Fr", "Sa")
            Row(modifier = Modifier.fillMaxWidth()) {
                dowLabels.forEach { label ->
                    Text(
                        text = label,
                        modifier = Modifier.weight(1f),
                        textAlign = TextAlign.Center,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Day grid
            val firstDayOfMonth = displayMonth
            val startOffset = firstDayOfMonth.dayOfWeek.value % 7 // Sunday = 0
            val daysInMonth = firstDayOfMonth.lengthOfMonth()
            val totalCells = startOffset + daysInMonth
            val rows = (totalCells + 6) / 7
            val isDark = androidx.compose.foundation.isSystemInDarkTheme()
            val expenseColor = if (isDark) expense_dark else expense_light

            repeat(rows) { row ->
                Row(modifier = Modifier.fillMaxWidth()) {
                    repeat(7) { col ->
                        val cellIndex = row * 7 + col
                        val dayNumber = cellIndex - startOffset + 1
                        val cellDate = if (dayNumber in 1..daysInMonth)
                            firstDayOfMonth.withDayOfMonth(dayNumber) else null
                        val isFuture = cellDate != null && cellDate.isAfter(today)
                        val isSelected = cellDate == selectedDate
                        val isToday = cellDate == today
                        val expense = cellDate?.let { dailyExpenses[it] }
                        val hasExpense = expense != null && expense > java.math.BigDecimal.ZERO

                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .height(56.dp)
                                .then(
                                    if (cellDate != null && !isFuture)
                                        Modifier.clickable { onDateSelected(cellDate) }
                                    else Modifier
                                ),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            if (cellDate != null) {
                                // Day number circle
                                Box(
                                    modifier = Modifier
                                        .size(30.dp)
                                        .clip(CircleShape)
                                        .background(
                                            when {
                                                isSelected -> MaterialTheme.colorScheme.primary
                                                isToday -> MaterialTheme.colorScheme.primaryContainer
                                                else -> Color.Transparent
                                            }
                                        ),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = dayNumber.toString(),
                                        style = MaterialTheme.typography.bodySmall,
                                        fontWeight = if (isSelected || isToday) FontWeight.Bold else FontWeight.Normal,
                                        color = when {
                                            isSelected -> MaterialTheme.colorScheme.onPrimary
                                            isToday -> MaterialTheme.colorScheme.onPrimaryContainer
                                            isFuture -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.3f)
                                            else -> MaterialTheme.colorScheme.onSurface
                                        }
                                    )
                                }
                                // Expense amount below the day number
                                if (hasExpense && !isFuture) {
                                    Text(
                                        text = CurrencyFormatter.formatAbbreviated(
                                            expense!!.toDouble(), selectedCurrency
                                        ),
                                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 8.sp),
                                        color = expenseColor.copy(alpha = if (isSelected) 0.85f else 1f),
                                        textAlign = TextAlign.Center,
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HomeGoalsSummaryCard(
    summary: GoalsSummaryForHome,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val progress = if (summary.totalTarget > BigDecimal.ZERO)
        (summary.totalCurrent.toFloat() / summary.totalTarget.toFloat()).coerceIn(0f, 1f)
    else 0f

    Card(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = Dimensions.Padding.content, vertical = Spacing.sm),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Spacing.sm)
        ) {
            Icon(
                imageVector = Icons.Default.EmojiEvents,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(Dimensions.Icon.medium)
            )
            Column(modifier = Modifier.weight(1f)) {
                if (summary.activeCount == 0) {
                    Text(
                        text = "Financial Goals",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "Set a savings goal to get started",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "${summary.activeCount} ${if (summary.activeCount == 1) "goal" else "goals"} active",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "${summary.avgProgressPercent}% saved",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    LinearProgressIndicator(
                        progress = { progress },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(4.dp)
                            .clip(androidx.compose.foundation.shape.RoundedCornerShape(2.dp)),
                        color = MaterialTheme.colorScheme.primary,
                        trackColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.2f)
                    )
                }
            }
            Icon(
                imageVector = Icons.Default.ChevronRight,
                contentDescription = "View goals",
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}


@Composable
private fun HomeHero(
    uiState: HomeUiState,
    onToggleSpendingMode: () -> Unit = {},
    onCurrencySelect: (String) -> Unit = {},
    onNavigateToTransactions: () -> Unit = {},
    onNavigateToInvestmentTransactions: () -> Unit = {},
    onNavigateToBudgets: () -> Unit = {},
    onShowBreakdown: () -> Unit = {},
    onOpenPayPeriodSettings: (() -> Unit)? = null,
    onSpendSoFarClick: (() -> Unit)? = null,
    blurEffects: Boolean = false,
    hazeState: HazeState = remember { HazeState() },
) {
    val modifier = Modifier.fillMaxWidth().padding(horizontal = Dimensions.Padding.content)
    if (!uiState.isBalanceReady) {
        com.spendly.tracker.ui.components.skeleton.BalanceCardSkeleton(modifier)
        return
    }
    HomeHeroPager(
        modifier = modifier,
        currency = uiState.selectedCurrency,
        currentMonthExpenses = uiState.currentMonthExpenses,
        currentMonthIncome = uiState.currentMonthIncome,
        currentMonthTotal = uiState.currentMonthTotal,
        currentMonthInvestment = uiState.currentMonthInvestment,
        periodDayLabel = uiState.periodDayLabel,
        availableCurrencies = uiState.availableCurrencies,
        isUnifiedMode = uiState.isUnifiedMode,
        spendingPeriodLabel = uiState.spendingPeriodLabel,
        useFinancialMonth = uiState.useFinancialMonth,
        onToggleSpendingMode = onToggleSpendingMode,
        onCurrencySelect = onCurrencySelect,
        onNavigateToTransactions = onNavigateToTransactions,
        onNavigateToInvestmentTransactions = onNavigateToInvestmentTransactions,
        onNavigateToBudgets = onNavigateToBudgets,
        onShowBreakdown = onShowBreakdown,
        onOpenPayPeriodSettings = onOpenPayPeriodSettings,
        onSpendSoFarClick = onSpendSoFarClick,
        blurEffects = blurEffects,
        hazeState = hazeState,
    )
}

internal enum class HomeFeedStatus { Content, Loading, Empty, PermissionOff, NoActivity, Scanning, Failed }

internal fun homeFeedStatus(
    isLoading: Boolean,
    hasHistory: Boolean?,
    hasItems: Boolean,
    isToday: Boolean,
    smsAllowed: Boolean,
    isScanning: Boolean,
    scanFailed: Boolean,
): HomeFeedStatus = when {
    !smsAllowed -> HomeFeedStatus.PermissionOff
    isScanning -> HomeFeedStatus.Scanning
    scanFailed -> HomeFeedStatus.Failed
    isLoading -> HomeFeedStatus.Loading
    hasItems -> HomeFeedStatus.Content
    hasHistory == null -> HomeFeedStatus.Loading
    hasHistory || !isToday -> HomeFeedStatus.NoActivity
    else -> HomeFeedStatus.Empty
}

@Composable
private fun HomeFeedStatusPanel(
    status: HomeFeedStatus,
    onGrantSms: () -> Unit,
    onAddManually: () -> Unit,
    onRetry: () -> Unit,
) {
    if (status == HomeFeedStatus.Scanning) {
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(stringResource(R.string.home_scan_running), style = MaterialTheme.typography.bodyMedium)
            LinearProgressIndicator(Modifier.fillMaxWidth())
        }
        return
    }

    val state = when (status) {
        HomeFeedStatus.Loading -> SpendlyUiState.Loading
        HomeFeedStatus.Empty -> SpendlyUiState.Empty(EmptyReason.Onboarded)
        HomeFeedStatus.NoActivity -> SpendlyUiState.Empty(EmptyReason.NoActivity)
        HomeFeedStatus.PermissionOff -> SpendlyUiState.PermissionRequired(stringResource(R.string.home_sms_scope))
        HomeFeedStatus.Failed -> SpendlyUiState.Error(stringResource(R.string.home_scan_failed))
        HomeFeedStatus.Content, HomeFeedStatus.Scanning -> return
    }
    val addAction = SpendlyStateAction(stringResource(R.string.home_add_manually), onAddManually)
    val needsPermission = status == HomeFeedStatus.PermissionOff
    SpendlyStateShell(
        state = state,
        innerPadding = PaddingValues(),
        modifier = Modifier.heightIn(max = 380.dp),
        fillViewport = false,
        primaryAction = if (needsPermission) {
            SpendlyStateAction(stringResource(R.string.home_grant_sms_access), onGrantSms)
        } else addAction,
        secondaryAction = addAction.takeIf { needsPermission },
        onRetry = onRetry,
        content = {},
    )
}

@Composable
private fun HomeTransactionRow(
    item: HomeRecentItem,
    displayCurrency: String?,
    loansById: Map<Long, LoanEntity> = emptyMap(),
    onTransactionClick: (Long) -> Unit = {},
    onGroupClick: (Long) -> Unit = {},
    onCreateSmartRule: ((Long) -> Unit)? = null,
    onExcludeToggle: (TransactionEntity) -> Unit = {},
    onDelete: (TransactionEntity) -> Unit = {},
) {
    val colors = MaterialTheme.colorScheme
    val view = LocalView.current
    val modifier = Modifier.padding(horizontal = Dimensions.Padding.content)
    when (item) {
        is HomeRecentItem.SingleTransaction -> {
            val transaction = item.transaction
            var showActions by remember(transaction.id) { mutableStateOf(false) }
            val loan = transaction.loanLabel(loansById)
            val type = transaction.transactionType
            val sign = when {
                transaction.loanId != null -> ""
                type == TransactionType.INCOME -> "+"
                type == TransactionType.TRANSFER -> ""
                else -> "-"
            }
            val amount = if (displayCurrency != null && item.convertedAmount != null) {
                CurrencyFormatter.formatCurrency(item.convertedAmount, displayCurrency)
            } else transaction.formatAmount()
            val metadata = when {
                transaction.isExcludedFromTracking -> stringResource(R.string.home_hero_metric_excluded)
                loan != null -> loan
                transaction.transferKind == com.spendly.tracker.data.database.entity.TransferKind.CC_BILL_PAYMENT -> "Card payment"
                type == TransactionType.TRANSFER -> "Transfer"
                else -> transaction.category
            }
            Box(modifier) {
                TransactionRow(
                    title = LocalMerchantDisplay.current(transaction.merchantName) ?: transaction.merchantName,
                    subtitle = metadata,
                    amount = "$sign$amount",
                    icon = when (type) {
                        TransactionType.TRANSFER -> Icons.Rounded.SwapHoriz
                        TransactionType.INVESTMENT -> Icons.Rounded.TrendingUp
                        else -> Icons.Rounded.ReceiptLong
                    },
                    badgeToken = when (type) {
                        TransactionType.TRANSFER -> SpendlyBadgeTokens.system
                        TransactionType.INVESTMENT -> SpendlyBadgeTokens.automation
                        else -> SpendlyBadgeTokens.finance
                    },
                    amountColor = when {
                        transaction.isExcludedFromTracking -> colors.onSurfaceVariant
                        sign == "+" -> colors.income
                        sign == "-" -> colors.expense
                        else -> colors.onSurface
                    },
                    onClick = {
                        view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                        onTransactionClick(transaction.id)
                    },
                    onLongClick = { showActions = true },
                    onLongClickLabel = stringResource(R.string.transaction_options),
                )
                DropdownMenu(expanded = showActions, onDismissRequest = { showActions = false }) {
                    if (onCreateSmartRule != null) DropdownMenuItem(
                        text = { Text(stringResource(R.string.create_smart_rule)) },
                        onClick = { showActions = false; onCreateSmartRule(transaction.id) },
                    )
                    DropdownMenuItem(
                        text = {
                            Text(stringResource(
                                if (transaction.isExcludedFromTracking) R.string.home_transaction_include
                                else R.string.home_transaction_exclude,
                            ))
                        },
                        onClick = { showActions = false; onExcludeToggle(transaction) },
                    )
                    DropdownMenuItem(
                        text = { Text("Delete", color = colors.error) },
                        onClick = { showActions = false; onDelete(transaction) },
                    )
                }
            }
        }
        is HomeRecentItem.GroupItem -> {
            val total = remember(item) {
                item.transactions.fold(BigDecimal.ZERO) { sum, transaction ->
                    val amount = item.convertedAmounts[transaction.id] ?: transaction.amount
                    when {
                        transaction.loanId != null -> sum
                        transaction.transactionType == TransactionType.INCOME -> sum + amount
                        transaction.transactionType == TransactionType.EXPENSE ||
                            transaction.transactionType == TransactionType.CREDIT -> sum - amount
                        else -> sum
                    }
                }
            }
            val currency = displayCurrency ?: item.transactions.firstOrNull()?.currency ?: "INR"
            TransactionRow(
                title = item.group.name,
                subtitle = androidx.compose.ui.res.pluralStringResource(
                    R.plurals.home_group_transaction_count, item.transactions.size, item.transactions.size,
                ),
                amount = (if (total.signum() < 0) "-" else "+") + CurrencyFormatter.formatCurrency(total.abs(), currency),
                icon = Icons.Rounded.Folder,
                badgeToken = SpendlyBadgeTokens.data,
                amountColor = if (total.signum() < 0) colors.expense else colors.income,
                modifier = modifier,
                onClick = { onGroupClick(item.group.id) },
            )
        }
    }
}

internal class HomePreviewProvider : PreviewParameterProvider<HomeFeedStatus> {
    override val values = HomeFeedStatus.entries.asSequence()
    override fun getDisplayName(index: Int): String = when (val status = HomeFeedStatus.entries[index]) {
        HomeFeedStatus.Content -> "Populated"
        HomeFeedStatus.Empty -> "Onboarded Empty"
        HomeFeedStatus.PermissionOff -> "SMS Off"
        else -> status.name
    }
}

@SpendlyThemePreviews
@Composable
private fun HomePreview(@PreviewParameter(HomePreviewProvider::class) status: HomeFeedStatus) {
    val today = LocalDate.now()
    val transactions = if (status == HomeFeedStatus.Content) {
        listOf(1250L, 320L, 86L).mapIndexed { index, amount ->
            HomeRecentItem.SingleTransaction(
                TransactionEntity(
                    id = index.toLong() + 1,
                    amount = BigDecimal.valueOf(amount),
                    merchantName = "Merchant ${'A' + index}",
                    category = "Category",
                    transactionType = TransactionType.EXPENSE,
                    dateTime = today.atTime(10, index),
                    transactionHash = "preview-$index",
                ),
            )
        }
    } else emptyList()
    val state = HomeUiState(
        isBalanceReady = status != HomeFeedStatus.Loading,
        selectedDate = if (status == HomeFeedStatus.NoActivity) today.minusDays(1) else today,
        currentMonthExpenses = if (transactions.isEmpty()) BigDecimal.ZERO else BigDecimal("1656"),
        currentMonthIncome = if (transactions.isEmpty()) BigDecimal.ZERO else BigDecimal("8500"),
        currentMonthTotal = if (transactions.isEmpty()) BigDecimal.ZERO else BigDecimal("6844"),
        recentItems = transactions,
        spendingPeriodLabel = "This month",
    )
    SpendlyTheme {
        SpendlyScaffold(
            title = stringResource(R.string.brand_display_name),
            bottomBar = {
                NavigationBar(containerColor = MaterialTheme.colorScheme.surfaceContainer) {
                    NavigationBarItem(
                        selected = true,
                        onClick = {},
                        icon = { Icon(Icons.Rounded.ReceiptLong, null) },
                        label = { Text("Home") },
                    )
                }
            },
        ) { innerPadding ->
            LazyColumn(
                modifier = Modifier.background(MaterialTheme.colorScheme.surface),
                contentPadding = PaddingValues(
                    top = innerPadding.calculateTopPadding(),
                    bottom = innerPadding.calculateBottomPadding() + 24.dp,
                ),
            ) {
                item { HomeHero(state) }
                if (status == HomeFeedStatus.Content || status == HomeFeedStatus.NoActivity) {
                    item {
                        HomeFeedDateNavigator(
                            uiState = state,
                            transactionsPeriod = "",
                            onNavigateToTransactions = {},
                            onNavigateDateBy = {},
                            onNavigateToDate = {},
                            getDailyExpensesForMonth = { kotlinx.coroutines.flow.flowOf(emptyMap()) },
                            getDailyExpensesBetween = { _, _ -> kotlinx.coroutines.flow.flowOf(emptyMap()) },
                            modifier = Modifier.padding(horizontal = Dimensions.Padding.content),
                        )
                    }
                }
                if (status == HomeFeedStatus.Content) {
                    items(transactions) { HomeTransactionRow(it, displayCurrency = null) }
                } else {
                    item { HomeFeedStatusPanel(status, {}, {}, {}) }
                }
            }
        }
    }
}
