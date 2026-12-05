package com.spendly.tracker.ui.screens.settings

import android.content.Intent
import android.content.res.Configuration
import android.provider.Settings
import androidx.compose.animation.*
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import com.spendly.tracker.ui.effects.overScrollVertical
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import android.net.Uri
import com.spendly.tracker.R
import com.spendly.tracker.core.Constants
import com.spendly.tracker.connector.domain.AiProvider
import com.spendly.tracker.data.backup.ImportStrategy
import com.spendly.tracker.data.backup.RestoreOptions
import com.spendly.tracker.utils.DateRangeUtils
import com.spendly.tracker.ui.components.CustomTitleTopAppBar
import com.spendly.tracker.ui.components.SegmentedSection
import com.spendly.tracker.ui.components.SettingsRow
import com.spendly.tracker.ui.components.TonalIconBadge
import com.spendly.tracker.ui.theme.Dimensions
import com.spendly.tracker.ui.theme.SpendlyBadgeTokens
import com.spendly.tracker.ui.theme.SpendlyTheme
import com.spendly.tracker.ui.theme.Spacing
import com.spendly.tracker.ui.theme.rememberBadgeColors
import com.spendly.tracker.ui.utils.LocalWindowSizeInfo
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeSource
import com.spendly.tracker.ui.viewmodel.ThemeViewModel
import com.spendly.tracker.utils.CurrencyFormatter


@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    themeViewModel: ThemeViewModel,
    modifier: Modifier = Modifier,
    onNavigateBack: () -> Unit,
    onNavigateToMonthlyReport: () -> Unit,
    onNavigateToCategories: () -> Unit = {},
    onNavigateToUnrecognizedSms: () -> Unit = {},
    onNavigateToMerchantAliases: () -> Unit = {},
    onNavigateToManageAccounts: () -> Unit = {},
    onNavigateToRules: () -> Unit = {},
    onNavigateToBudgets: () -> Unit = {},
    onNavigateToExchangeRates: () -> Unit = {},
    onNavigateToAppearance: () -> Unit = {},
    onNavigateToImportStatement: () -> Unit = {},
    onNavigateToPayPeriodSettings: () -> Unit = {},
    onNavigateToSmsParserDebug: () -> Unit = {},
    onNavigateToConnectorSettings: () -> Unit = {},
    onNavigateToConnectorAnalysis: () -> Unit = {},
    settingsViewModel: SettingsViewModel = hiltViewModel(),
    appLockViewModel: com.spendly.tracker.ui.viewmodel.AppLockViewModel = hiltViewModel(),
    permissionViewModel: com.spendly.tracker.ui.viewmodel.PermissionViewModel = hiltViewModel()
) {
    val themeUiState by themeViewModel.themeUiState.collectAsStateWithLifecycle()
    val appLockUiState by appLockViewModel.uiState.collectAsStateWithLifecycle()
    val smsScanMonths by settingsViewModel.smsScanMonths.collectAsStateWithLifecycle(initialValue = 3)
    val smsScanAllTime by settingsViewModel.smsScanAllTime.collectAsStateWithLifecycle(initialValue = false)
    val autoLinkRefunds by settingsViewModel.autoLinkRefundsEnabled.collectAsStateWithLifecycle(initialValue = true)
    val connectorEnabled by settingsViewModel.connectorEnabled.collectAsStateWithLifecycle(initialValue = false)
    val connectorProvider by settingsViewModel.connectorProvider.collectAsStateWithLifecycle(
        initialValue = AiProvider.GEMINI
    )
    val connectorHasApiKey by settingsViewModel.connectorHasApiKey.collectAsStateWithLifecycle(initialValue = false)
    val baseCurrency by settingsViewModel.baseCurrency.collectAsStateWithLifecycle(initialValue = "")
    val monthStartDay by settingsViewModel.monthStartDay.collectAsStateWithLifecycle(initialValue = 1)
    val importExportMessage by settingsViewModel.importExportMessage.collectAsStateWithLifecycle()
    val postRestoreScanInfo by settingsViewModel.postRestoreScanInfo.collectAsStateWithLifecycle()
    val exportedBackupFile by settingsViewModel.exportedBackupFile.collectAsStateWithLifecycle()
    val unifiedCurrencyMode by settingsViewModel.unifiedCurrencyMode.collectAsStateWithLifecycle(initialValue = false)
val displayCurrency by settingsViewModel.displayCurrency.collectAsStateWithLifecycle(initialValue = "")
    val availableCurrencies by settingsViewModel.availableCurrencies.collectAsStateWithLifecycle()
    val useContactsForVpa by settingsViewModel.useContactsForVpa.collectAsStateWithLifecycle(initialValue = false)
    // Launches the runtime permission request. If granted, we flip the
    // preference on; if denied, leave the switch off so the user can try
    // again without us silently turning the feature on later.
    val readContactsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) settingsViewModel.setUseContactsForVpa(true)
    }
    var showSmsScanDialog by remember { mutableStateOf(false) }
    var showImportStrategyDialog by remember { mutableStateOf(false) }
    var showRestoreOptionsDialog by remember { mutableStateOf(false) }
    var pendingImportUri by remember { mutableStateOf<Uri?>(null) }
    var selectedImportStrategy by remember { mutableStateOf(ImportStrategy.MERGE) }
    var selectedRestoreOptions by remember { mutableStateOf(RestoreOptions()) }
    // Grouped labels for the consolidated selective restore UI
    
    var showExportOptionsDialog by remember { mutableStateOf(false) }
    var showTimeoutDialog by remember { mutableStateOf(false) }
    var showBaseCurrencySheet by remember { mutableStateOf(false) }
    var showDisplayCurrencySheet by remember { mutableStateOf(false) }
    var searchQuery by rememberSaveable { mutableStateOf("") }
    val permissionUiState by permissionViewModel.uiState.collectAsStateWithLifecycle()
    val hasNotificationAccess = permissionUiState.hasNotificationAccess
    val context = LocalContext.current
    val notificationAccessLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) {
        permissionViewModel.refreshNotificationAccess()
    }

    val autoBackup = remember { settingsViewModel.latestAutoBackup() }

    // The API key may have been added/removed on the connector screen while this
    // screen was in the background.
    LifecycleResumeEffect(Unit) {
        settingsViewModel.refreshConnectorApiKey()
        onPauseOrDispose { }
    }

    // File picker for import
    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent(),
        onResult = { uri ->
            uri?.let {
                pendingImportUri = it
                selectedImportStrategy = ImportStrategy.MERGE
                showImportStrategyDialog = true
            }
        }
    )

    // File saver for export
    val exportSaveLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/octet-stream"),
        onResult = { uri ->
            uri?.let {
                settingsViewModel.saveBackupToFile(it)
            }
        }
    )

    // Scroll behaviors for collapsible TopAppBar
    val scrollBehaviorSmall = TopAppBarDefaults.pinnedScrollBehavior()
    val scrollBehaviorLarge = scrollBehaviorSmall
    val hazeState = remember { HazeState() }

    Scaffold(
        modifier = modifier,
        containerColor = Color.Transparent,
        topBar = {
            CustomTitleTopAppBar(
                scrollBehaviorSmall = scrollBehaviorSmall,
                scrollBehaviorLarge = scrollBehaviorLarge,
                title = "Settings",
                hasBackButton = true,
                hasActionButton = true,
                navigationContent = { SettingsNavigationContent(onNavigateBack) },
                hazeState = hazeState
            )
        }
    ) { paddingValues ->
        val windowSizeInfo = LocalWindowSizeInfo.current
        val normalizedQuery = searchQuery.trim()
        fun matchesQuery(vararg terms: String): Boolean =
            normalizedQuery.isBlank() ||
                terms.any { it.contains(normalizedQuery, ignoreCase = true) }

        val smsStatus = if (hasNotificationAccess) "SMS on" else "SMS off"
        val baseCurrencyLabel = "${CurrencyFormatter.getCurrencySymbol(baseCurrency)} $baseCurrency"
        val displayCurrencyLabel = "${CurrencyFormatter.getCurrencySymbol(displayCurrency)} $displayCurrency"
        val payPeriodLabel = when (monthStartDay) {
            DateRangeUtils.LAST_DAY_SENTINEL -> "Last day"
            1 -> "1st"
            else -> "${monthStartDay}th"
        }
        val smsScanLabel = if (smsScanAllTime) "All time" else "$smsScanMonths mo"

        Column(
            modifier = Modifier
                .fillMaxSize()
                .hazeSource(hazeState)
                .background(MaterialTheme.colorScheme.background)
                .overScrollVertical()
                .verticalScroll(rememberScrollState())
                .padding(paddingValues)
                .padding(Dimensions.Padding.content)
                .padding(bottom = windowSizeInfo.bottomNavBarPadding + Spacing.md),
            verticalArrangement = Arrangement.spacedBy(Spacing.md)
        ) {
            SettingsSearchField(
                query = searchQuery,
                onQueryChange = { searchQuery = it },
            )

            // ── Spendly Plus hero ──
            val showPlus = matchesQuery("spendly plus", "spending report", "monthly report", "report")
            if (showPlus) {
                SpendlyPlusHero(onClick = onNavigateToMonthlyReport)
            }

            // ── Money & Tracking ──
            val moneyItems = buildList<@Composable () -> Unit> {
                if (matchesQuery("accounts", "banks", "bank accounts", "sms")) {
                    add {
                        SettingsRow(
                            title = "Accounts & Banks",
                            subtitle = "Bank accounts and SMS access",
                            icon = Icons.Rounded.AccountBalance,
                            badgeToken = SpendlyBadgeTokens.system,
                            trailingValue = smsStatus,
                            onClick = onNavigateToManageAccounts,
                        )
                    }
                }
                if (matchesQuery("categories", "category", "expense categories", "income categories")) {
                    add {
                        SettingsRow(
                            title = "Categories",
                            subtitle = "Manage expense and income categories",
                            icon = Icons.Rounded.Category,
                            badgeToken = SpendlyBadgeTokens.finance,
                            onClick = onNavigateToCategories,
                        )
                    }
                }
                if (matchesQuery("budgets", "budget", "spending limits")) {
                    add {
                        SettingsRow(
                            title = "Budgets",
                            subtitle = "Track spending limits by category",
                            icon = Icons.Rounded.AccountBalanceWallet,
                            badgeToken = SpendlyBadgeTokens.finance,
                            onClick = onNavigateToBudgets,
                        )
                    }
                }
                if (matchesQuery("default currency", "base currency", "currency", baseCurrency)) {
                    add {
                        SettingsRow(
                            title = "Default Currency",
                            subtitle = "Currency used for conversions",
                            icon = Icons.Rounded.Flag,
                            badgeToken = SpendlyBadgeTokens.finance,
                            trailingValue = baseCurrencyLabel,
                            onClick = { showBaseCurrencySheet = true },
                        )
                    }
                }
                if (matchesQuery("unified currency", "convert", "display currency", "currency")) {
                    add {
                        SettingsRow(
                            title = "Unified Currency Mode",
                            subtitle = "Convert spends to display currency",
                            icon = Icons.Rounded.CurrencyExchange,
                            badgeToken = SpendlyBadgeTokens.finance,
                            checked = unifiedCurrencyMode,
                            onCheckedChange = { settingsViewModel.setUnifiedCurrencyMode(it) },
                        )
                    }
                }
                if (unifiedCurrencyMode && matchesQuery("display currency", "currency")) {
                    add {
                        SettingsRow(
                            title = "Display Currency",
                            subtitle = "All amounts use this currency",
                            icon = Icons.Rounded.AttachMoney,
                            badgeToken = SpendlyBadgeTokens.finance,
                            trailingValue = displayCurrencyLabel,
                            onClick = { showDisplayCurrencySheet = true },
                        )
                    }
                }
                if (matchesQuery("exchange rates", "rates", "currency")) {
                    add {
                        SettingsRow(
                            title = "Exchange Rates",
                            subtitle = "View and customize rates",
                            icon = Icons.Rounded.SwapHoriz,
                            badgeToken = SpendlyBadgeTokens.finance,
                            onClick = onNavigateToExchangeRates,
                        )
                    }
                }
                if (matchesQuery("pay period", "pay cycle", "salary", "month start")) {
                    add {
                        SettingsRow(
                            title = stringResource(R.string.pay_period_settings_title),
                            subtitle = "Monthly or custom pay cycle",
                            icon = Icons.Rounded.CalendarToday,
                            badgeToken = SpendlyBadgeTokens.system,
                            trailingValue = payPeriodLabel,
                            onClick = onNavigateToPayPeriodSettings,
                        )
                    }
                }
                if (matchesQuery("sms scan", "scan period", "sms history", "sms")) {
                    add {
                        SettingsRow(
                            title = "SMS Scan Period",
                            subtitle = if (smsScanAllTime) "Scan all SMS messages" else "Scan last $smsScanMonths months",
                            icon = Icons.Rounded.CalendarMonth,
                            badgeToken = SpendlyBadgeTokens.data,
                            trailingValue = smsScanLabel,
                            onClick = { showSmsScanDialog = true },
                        )
                    }
                }
                if (matchesQuery("bank notifications", "notification access", "notifications", "sms")) {
                    add {
                        SettingsRow(
                            title = "Bank Notification Access",
                            subtitle = if (hasNotificationAccess) "Enabled" else "Enable bank notifications",
                            icon = Icons.Rounded.Notifications,
                            badgeToken = SpendlyBadgeTokens.system,
                            trailingValue = if (hasNotificationAccess) "On" else "Off",
                            onClick = {
                                val intent = Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)
                                notificationAccessLauncher.launch(intent)
                            },
                        )
                    }
                }
                if (matchesQuery("unrecognized sms", "unsupported bank", "sms")) {
                    add {
                        SettingsRow(
                            title = "Unrecognized SMS",
                            subtitle = "Report unsupported bank messages",
                            icon = Icons.Rounded.Sms,
                            badgeToken = SpendlyBadgeTokens.data,
                            onClick = onNavigateToUnrecognizedSms,
                        )
                    }
                }
                if (matchesQuery("merchant aliases", "merchant names", "merchants")) {
                    add {
                        SettingsRow(
                            title = "Merchant Aliases",
                            subtitle = "Customize how merchant names appear",
                            icon = Icons.Rounded.Store,
                            badgeToken = SpendlyBadgeTokens.automation,
                            onClick = onNavigateToMerchantAliases,
                        )
                    }
                }
            }
            if (moneyItems.isNotEmpty()) {
                SegmentedSection(header = "Money & Tracking", items = moneyItems)
            }

            // ── Automation & AI ──
            val automationItems = buildList<@Composable () -> Unit> {
                if (matchesQuery("smart rules", "rules", "automation", "categorization")) {
                    add {
                        SettingsRow(
                            title = "Smart Rules",
                            subtitle = "Automatic transaction categorization",
                            icon = Icons.Rounded.AutoAwesome,
                            badgeToken = SpendlyBadgeTokens.automation,
                            onClick = onNavigateToRules,
                        )
                    }
                }
                if (matchesQuery("refunds", "refund", "auto-link")) {
                    add {
                        SettingsRow(
                            title = "Auto-link refunds",
                            subtitle = "Net refunds against original expenses",
                            icon = Icons.Rounded.Link,
                            badgeToken = SpendlyBadgeTokens.finance,
                            checked = autoLinkRefunds,
                            onCheckedChange = { settingsViewModel.setAutoLinkRefundsEnabled(it) },
                        )
                    }
                }
                if (Constants.Features.AI_CONNECTOR_ENABLED) {
                    if (matchesQuery("ai connector", "ai", "chatgpt", "claude", "gemini")) {
                        add {
                            SettingsRow(
                                title = "AI Connector",
                                subtitle = "Analyse with your own API key",
                                icon = Icons.Rounded.Psychology,
                                badgeToken = SpendlyBadgeTokens.automation,
                                checked = connectorEnabled,
                                onCheckedChange = { settingsViewModel.setConnectorEnabled(it) },
                            )
                        }
                    }
                    if (connectorEnabled && matchesQuery("provider", "api key", "ai", "connector")) {
                        add {
                            SettingsRow(
                                title = "Provider & API Key",
                                subtitle = if (connectorHasApiKey) {
                                    "${connectorProvider.displayName} • key saved"
                                } else {
                                    "${connectorProvider.displayName} • add your key"
                                },
                                icon = Icons.Rounded.Key,
                                badgeToken = SpendlyBadgeTokens.data,
                                onClick = onNavigateToConnectorSettings,
                            )
                        }
                    }
                    if (connectorEnabled && matchesQuery("analyse", "analysis", "spending", "ai", "connector")) {
                        add {
                            SettingsRow(
                                title = "Analyse Spending",
                                subtitle = "Analyse here or share the brief",
                                icon = Icons.Rounded.AutoAwesome,
                                badgeToken = SpendlyBadgeTokens.automation,
                                onClick = onNavigateToConnectorAnalysis,
                            )
                        }
                    }
                }
                if (matchesQuery("upi", "contact names", "contacts", "vpa")) {
                    add {
                        SettingsRow(
                            title = "UPI contact names",
                            subtitle = "Show contact names for UPI IDs",
                            icon = Icons.Rounded.Contacts,
                            badgeToken = SpendlyBadgeTokens.system,
                            checked = useContactsForVpa,
                            onCheckedChange = { wantsOn ->
                                if (wantsOn) {
                                    val alreadyGranted = androidx.core.content.ContextCompat
                                        .checkSelfPermission(
                                            context,
                                            android.Manifest.permission.READ_CONTACTS
                                        ) == android.content.pm.PackageManager.PERMISSION_GRANTED
                                    if (alreadyGranted) {
                                        settingsViewModel.setUseContactsForVpa(true)
                                    } else {
                                        readContactsLauncher.launch(android.Manifest.permission.READ_CONTACTS)
                                    }
                                } else {
                                    settingsViewModel.setUseContactsForVpa(false)
                                }
                            },
                        )
                    }
                }
            }
            if (automationItems.isNotEmpty()) {
                SegmentedSection(header = "Automation & AI", items = automationItems)
            }

            // ── App, Security & Data ──
            val appItems = buildList<@Composable () -> Unit> {
                if (matchesQuery("appearance", "theme", "colors", "fonts", "dark mode")) {
                    add {
                        SettingsRow(
                            title = "Appearance",
                            subtitle = stringResource(R.string.settings_appearance_subtitle),
                            icon = Icons.Rounded.Palette,
                            badgeToken = SpendlyBadgeTokens.plus,
                            onClick = onNavigateToAppearance,
                        )
                    }
                }
                if (matchesQuery("app lock", "biometric", "security", "lock")) {
                    add {
                        SettingsRow(
                            title = "App Lock",
                            subtitle = if (appLockUiState.canUseBiometric) {
                                "Protect your data with biometrics"
                            } else {
                                appLockUiState.biometricCapability.getErrorMessage()
                            },
                            icon = Icons.Rounded.Lock,
                            badgeToken = SpendlyBadgeTokens.system,
                            checked = appLockUiState.isLockEnabled,
                            onCheckedChange = { appLockViewModel.setAppLockEnabled(it) },
                            enabled = appLockUiState.canUseBiometric,
                        )
                    }
                    if (appLockUiState.isLockEnabled) {
                        add {
                            SettingsRow(
                                title = "Lock Timeout",
                                subtitle = when (appLockUiState.timeoutMinutes) {
                                    0 -> "Lock immediately"
                                    1 -> "After 1 minute"
                                    else -> "After ${appLockUiState.timeoutMinutes} minutes"
                                },
                                icon = Icons.Rounded.Timer,
                                badgeToken = SpendlyBadgeTokens.system,
                                onClick = { showTimeoutDialog = true },
                            )
                        }
                    }
                }
                if (matchesQuery("export", "backup", "export data")) {
                    add {
                        SettingsRow(
                            title = "Export Data",
                            subtitle = "Backup all data to a file",
                            icon = Icons.Rounded.Upload,
                            badgeToken = SpendlyBadgeTokens.data,
                            onClick = { settingsViewModel.exportBackup() },
                        )
                    }
                }
                if (matchesQuery("import", "restore", "backup")) {
                    add {
                        SettingsRow(
                            title = "Import Data",
                            subtitle = "Restore from backup — merge or overwrite",
                            icon = Icons.Rounded.Download,
                            badgeToken = SpendlyBadgeTokens.data,
                            onClick = { importLauncher.launch("*/*") },
                        )
                    }
                }
                autoBackup?.let { (uri, label) ->
                    if (matchesQuery("restore auto-backup", "auto-backup", "backup", "restore")) {
                        add {
                            SettingsRow(
                                title = "Restore Auto-Backup",
                                subtitle = label,
                                icon = Icons.Rounded.Restore,
                                badgeToken = SpendlyBadgeTokens.data,
                                onClick = {
                                    pendingImportUri = uri
                                    selectedImportStrategy = ImportStrategy.MERGE
                                    showImportStrategyDialog = true
                                },
                            )
                        }
                    }
                }
                if (matchesQuery("developer", "sms parser", "debugger", "developer tools")) {
                    add {
                        SettingsRow(
                            title = "SMS Parser Debugger",
                            subtitle = "Paste an SMS to test the parser",
                            icon = Icons.Rounded.BugReport,
                            badgeToken = SpendlyBadgeTokens.system,
                            onClick = onNavigateToSmsParserDebug,
                        )
                    }
                }
            }
            if (appItems.isNotEmpty()) {
                SegmentedSection(header = "App, Security & Data", items = appItems)
            }

            if (!showPlus && moneyItems.isEmpty() && automationItems.isEmpty() && appItems.isEmpty()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = Spacing.xxl),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Search,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(Dimensions.Icon.extraLarge),
                    )
                    Spacer(modifier = Modifier.height(Spacing.md))
                    Text(
                        text = "No settings found",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = "Try a different keyword",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            // App Version
            Spacer(modifier = Modifier.height(Spacing.sm))
            Text(
                text = "Spendly v${com.spendly.tracker.BuildConfig.VERSION_NAME}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.fillMaxWidth(),
                textAlign = TextAlign.Center,
            )
            Spacer(modifier = Modifier.height(Spacing.md))
        }
    }

    // ── Dialogs ──

    // Currency picker sheets
    if (showBaseCurrencySheet) {
        CurrencyPickerSheet(
            title = "Default Currency",
            currencies = availableCurrencies,
            selected = baseCurrency,
            onSelect = {
                settingsViewModel.updateBaseCurrency(it)
                showBaseCurrencySheet = false
            },
            onDismiss = { showBaseCurrencySheet = false },
        )
    }
    if (showDisplayCurrencySheet) {
        CurrencyPickerSheet(
            title = "Display Currency",
            currencies = availableCurrencies,
            selected = displayCurrency,
            onSelect = {
                settingsViewModel.setDisplayCurrency(it)
                showDisplayCurrencySheet = false
            },
            onDismiss = { showDisplayCurrencySheet = false },
        )
    }

    // SMS Scan Period Dialog
    if (showSmsScanDialog) {
        AlertDialog(
            onDismissRequest = { showSmsScanDialog = false },
            title = { Text("SMS Scan Period") },
            text = {
                Column(
                    verticalArrangement = Arrangement.spacedBy(Spacing.sm)
                ) {
                    Text(
                        text = "Choose how many months of SMS history to scan for transactions",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Spacer(modifier = Modifier.height(Spacing.md))

                    val options = listOf(-1) + listOf(1, 2, 3, 6, 12, 24)
                    options.forEach { months ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    if (months == -1) {
                                        settingsViewModel.updateSmsScanAllTime(true)
                                    } else {
                                        settingsViewModel.updateSmsScanMonths(months)
                                        settingsViewModel.updateSmsScanAllTime(false)
                                    }
                                    showSmsScanDialog = false
                                }
                                .padding(vertical = Spacing.sm),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            val isSelected = if (months == -1) smsScanAllTime else smsScanMonths == months && !smsScanAllTime
                            RadioButton(
                                selected = isSelected,
                                onClick = {
                                    if (months == -1) {
                                        settingsViewModel.updateSmsScanAllTime(true)
                                    } else {
                                        settingsViewModel.updateSmsScanMonths(months)
                                        settingsViewModel.updateSmsScanAllTime(false)
                                    }
                                    showSmsScanDialog = false
                                }
                            )
                            Spacer(modifier = Modifier.width(Spacing.md))
                            Text(
                                text = when (months) {
                                    -1 -> "All Time"
                                    1 -> "1 month"
                                    24 -> "2 years"
                                    else -> "$months months"
                                },
                                style = MaterialTheme.typography.bodyLarge
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showSmsScanDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }

    if (showImportStrategyDialog && pendingImportUri != null) {
        AlertDialog(
            onDismissRequest = {
                showImportStrategyDialog = false
                pendingImportUri = null
            },
            title = { Text(stringResource(R.string.backup_restore_dialog_title)) },
            text = {
                Column {
                    Text(
                        text = stringResource(R.string.backup_restore_dialog_hint),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Spacer(modifier = Modifier.height(Spacing.md))
                    ImportStrategyOption(
                        title = stringResource(R.string.backup_restore_merge_title),
                        subtitle = stringResource(R.string.backup_restore_merge_hint),
                        selected = selectedImportStrategy == ImportStrategy.MERGE,
                        onSelect = { selectedImportStrategy = ImportStrategy.MERGE },
                    )
                    ImportStrategyOption(
                        title = stringResource(R.string.backup_restore_overwrite_title),
                        subtitle = stringResource(R.string.backup_restore_overwrite_hint),
                        selected = selectedImportStrategy == ImportStrategy.REPLACE_ALL,
                        onSelect = { selectedImportStrategy = ImportStrategy.REPLACE_ALL },
                    )
                    ImportStrategyOption(
                        title = stringResource(R.string.backup_restore_selective_title),
                        subtitle = stringResource(R.string.backup_restore_selective_hint),
                        selected = selectedImportStrategy == ImportStrategy.SELECTIVE,
                        onSelect = { selectedImportStrategy = ImportStrategy.SELECTIVE },
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        if (selectedImportStrategy == ImportStrategy.SELECTIVE) {
                            // Open the selective restore dialog instead
                            selectedRestoreOptions = RestoreOptions()
                            showImportStrategyDialog = false
                            showRestoreOptionsDialog = true
                        } else {
                            pendingImportUri?.let { uri ->
                                settingsViewModel.importBackup(uri, selectedImportStrategy)
                            }
                            showImportStrategyDialog = false
                            pendingImportUri = null
                        }
                    },
                ) {
                    Text(stringResource(R.string.backup_restore_confirm))
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        showImportStrategyDialog = false
                        pendingImportUri = null
                    },
                ) {
                    Text("Cancel")
                }
            },
        )
    }

    // Selective restore checkbox dialog
    if (showRestoreOptionsDialog && pendingImportUri != null) {
        AlertDialog(
            onDismissRequest = {
                showRestoreOptionsDialog = false
                pendingImportUri = null
            },
            title = { Text(stringResource(R.string.backup_restore_selective_title)) },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(Spacing.xs)
                ) {
                    Text(
                        text = stringResource(R.string.backup_restore_selective_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(modifier = Modifier.height(Spacing.sm))
                    RestoreCheckboxRow(
                        label = stringResource(R.string.backup_restore_select_transactions),
                        checked = selectedRestoreOptions.transactionsAndCategories,
                        onCheckedChange = { selectedRestoreOptions = selectedRestoreOptions.copy(transactionsAndCategories = it) }
                    )
                    RestoreCheckboxRow(
                        label = stringResource(R.string.backup_restore_select_accounts),
                        checked = selectedRestoreOptions.accountsAndCards,
                        onCheckedChange = { selectedRestoreOptions = selectedRestoreOptions.copy(accountsAndCards = it) }
                    )
                    RestoreCheckboxRow(
                        label = stringResource(R.string.backup_restore_select_subscriptions),
                        checked = selectedRestoreOptions.subscriptions,
                        onCheckedChange = { selectedRestoreOptions = selectedRestoreOptions.copy(subscriptions = it) }
                    )
                    RestoreCheckboxRow(
                        label = stringResource(R.string.backup_restore_select_budgets),
                        checked = selectedRestoreOptions.budgets,
                        onCheckedChange = { selectedRestoreOptions = selectedRestoreOptions.copy(budgets = it) }
                    )
                    RestoreCheckboxRow(
                        label = stringResource(R.string.backup_restore_select_rules),
                        checked = selectedRestoreOptions.rules,
                        onCheckedChange = { selectedRestoreOptions = selectedRestoreOptions.copy(rules = it) }
                    )
                    RestoreCheckboxRow(
                        label = stringResource(R.string.backup_restore_select_loans),
                        checked = selectedRestoreOptions.loans,
                        onCheckedChange = { selectedRestoreOptions = selectedRestoreOptions.copy(loans = it) }
                    )
                    RestoreCheckboxRow(
                        label = stringResource(R.string.backup_restore_select_goals),
                        checked = selectedRestoreOptions.goals,
                        onCheckedChange = { selectedRestoreOptions = selectedRestoreOptions.copy(goals = it) }
                    )
                    RestoreCheckboxRow(
                        label = stringResource(R.string.backup_restore_select_planned_spending),
                        checked = selectedRestoreOptions.plannedSpending,
                        onCheckedChange = { selectedRestoreOptions = selectedRestoreOptions.copy(plannedSpending = it) }
                    )
                    RestoreCheckboxRow(
                        label = stringResource(R.string.backup_restore_select_prepaid),
                        checked = selectedRestoreOptions.prepaidExpenses,
                        onCheckedChange = { selectedRestoreOptions = selectedRestoreOptions.copy(prepaidExpenses = it) }
                    )
                    RestoreCheckboxRow(
                        label = stringResource(R.string.backup_restore_select_exchange_rates),
                        checked = selectedRestoreOptions.exchangeRates,
                        onCheckedChange = { selectedRestoreOptions = selectedRestoreOptions.copy(exchangeRates = it) }
                    )
                    RestoreCheckboxRow(
                        label = stringResource(R.string.backup_restore_select_settings),
                        checked = selectedRestoreOptions.settingsAndPreferences,
                        onCheckedChange = { selectedRestoreOptions = selectedRestoreOptions.copy(settingsAndPreferences = it) }
                    )
                    RestoreCheckboxRow(
                        label = stringResource(R.string.backup_restore_select_other),
                        checked = selectedRestoreOptions.otherData,
                        onCheckedChange = { selectedRestoreOptions = selectedRestoreOptions.copy(otherData = it) }
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        pendingImportUri?.let { uri ->
                            settingsViewModel.importBackup(uri, selectedRestoreOptions)
                        }
                        showRestoreOptionsDialog = false
                        pendingImportUri = null
                    },
                ) {
                    Text(stringResource(R.string.backup_restore_select_restore))
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        showRestoreOptionsDialog = false
                        pendingImportUri = null
                    },
                ) {
                    Text("Cancel")
                }
            },
        )
    }

    // Post-restore scan prompt
    postRestoreScanInfo?.let { info ->
        val latestDate = java.time.Instant.ofEpochMilli(info.fromTimestamp)
            .atZone(java.time.ZoneId.systemDefault())
            .toLocalDate()
            .format(java.time.format.DateTimeFormatter.ofPattern("MMM d, yyyy"))
        AlertDialog(
            onDismissRequest = { settingsViewModel.dismissPostRestoreScanPrompt() },
            title = { Text("Backup Restored") },
            text = {
                Column {
                    Text(info.message)
                    Spacer(modifier = Modifier.height(Spacing.md))
                    Text(
                        "Your backup has transactions up to $latestDate. Scan for newer transactions?",
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { settingsViewModel.triggerPostRestoreScan() }) {
                    Text("Scan Now")
                }
            },
            dismissButton = {
                TextButton(onClick = { settingsViewModel.dismissPostRestoreScanPrompt() }) {
                    Text("Dismiss")
                }
            }
        )
    }

    // Show import/export message
    importExportMessage?.let { message ->
        if (exportedBackupFile != null && message.contains("successfully! Choose")) {
            showExportOptionsDialog = true
        } else {
            LaunchedEffect(message) {
                kotlinx.coroutines.delay(5000)
                settingsViewModel.clearImportExportMessage()
            }

            AlertDialog(
                onDismissRequest = { settingsViewModel.clearImportExportMessage() },
                title = { Text("Backup Status") },
                text = { Text(message) },
                confirmButton = {
                    TextButton(onClick = { settingsViewModel.clearImportExportMessage() }) {
                        Text("OK")
                    }
                }
            )
        }
    }

    // Export options dialog
    if (showExportOptionsDialog && exportedBackupFile != null) {
        val timestamp = java.time.LocalDateTime.now().format(
            java.time.format.DateTimeFormatter.ofPattern("yyyy_MM_dd_HHmmss")
        )
        val fileName = "Spendly_Backup_$timestamp.spendlybackup"

        AlertDialog(
            onDismissRequest = {
                showExportOptionsDialog = false
                settingsViewModel.clearImportExportMessage()
            },
            title = { Text("Save Backup") },
            text = {
                Column {
                    Text("Backup created successfully!")
                    Spacer(modifier = Modifier.height(Spacing.sm))
                    Text("Choose how you want to save it:", style = MaterialTheme.typography.bodyMedium)
                }
            },
            confirmButton = {
                Column {
                    TextButton(
                        onClick = {
                            settingsViewModel.saveBackupToDownloads()
                            showExportOptionsDialog = false
                            settingsViewModel.clearImportExportMessage()
                        }
                    ) {
                        Icon(Icons.Default.Download, contentDescription = null)
                        Spacer(modifier = Modifier.width(Spacing.xs))
                        Text("Save to Downloads")
                    }

                    TextButton(
                        onClick = {
                            exportSaveLauncher.launch(fileName)
                            showExportOptionsDialog = false
                            settingsViewModel.clearImportExportMessage()
                        }
                    ) {
                        Icon(Icons.Default.SaveAlt, contentDescription = null)
                        Spacer(modifier = Modifier.width(Spacing.xs))
                        Text("Save to Files")
                    }

                    TextButton(
                        onClick = {
                            settingsViewModel.shareBackup()
                            showExportOptionsDialog = false
                            settingsViewModel.clearImportExportMessage()
                        }
                    ) {
                        Icon(Icons.Default.Share, contentDescription = null)
                        Spacer(modifier = Modifier.width(Spacing.xs))
                        Text("Share")
                    }
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        showExportOptionsDialog = false
                        settingsViewModel.clearImportExportMessage()
                    }
                ) {
                    Text("Cancel")
                }
            }
        )
    }

    // Lock Timeout Dialog
    if (showTimeoutDialog) {
        AlertDialog(
            onDismissRequest = { showTimeoutDialog = false },
            title = { Text("Lock Timeout") },
            text = {
                Column(
                    verticalArrangement = Arrangement.spacedBy(Spacing.sm)
                ) {
                    Text(
                        text = "Choose when to lock the app after it goes to background",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Spacer(modifier = Modifier.height(Spacing.md))

                    val timeoutOptions = listOf(
                        0 to "Immediately",
                        1 to "1 minute",
                        5 to "5 minutes",
                        15 to "15 minutes"
                    )

                    timeoutOptions.forEach { (minutes, label) ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    appLockViewModel.setTimeoutMinutes(minutes)
                                    showTimeoutDialog = false
                                }
                                .padding(vertical = Spacing.sm),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(
                                selected = appLockUiState.timeoutMinutes == minutes,
                                onClick = {
                                    appLockViewModel.setTimeoutMinutes(minutes)
                                    showTimeoutDialog = false
                                }
                            )
                            Spacer(modifier = Modifier.width(Spacing.sm))
                            Text(
                                text = label,
                                style = MaterialTheme.typography.bodyMedium
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showTimeoutDialog = false }) {
                    Text("Done")
                }
            }
        )
    }
}

// ── Reusable Settings Components ──

@Composable
private fun SettingsSearchField(
    query: String,
    onQueryChange: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    TextField(
        value = query,
        onValueChange = onQueryChange,
        modifier = modifier.fillMaxWidth(),
        placeholder = { Text("Search settings", style = MaterialTheme.typography.bodyLarge) },
        leadingIcon = {
            Icon(
                imageVector = Icons.Rounded.Search,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        },
        trailingIcon = {
            if (query.isNotEmpty()) {
                IconButton(onClick = { onQueryChange("") }) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Clear search",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        },
        singleLine = true,
        shape = RoundedCornerShape(24.dp),
        colors = TextFieldDefaults.colors(
            focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            focusedIndicatorColor = Color.Transparent,
            unfocusedIndicatorColor = Color.Transparent,
            disabledIndicatorColor = Color.Transparent,
        ),
        textStyle = MaterialTheme.typography.bodyLarge,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SpendlyPlusHero(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        onClick = onClick,
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = Spacing.md, vertical = Spacing.md),
            horizontalArrangement = Arrangement.spacedBy(Spacing.md),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TonalIconBadge(
                icon = Icons.Rounded.Star,
                badgeColors = rememberBadgeColors(SpendlyBadgeTokens.plus),
                size = 44.dp,
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.settings_plus_heading),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    text = stringResource(R.string.settings_monthly_report),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                )
            }
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CurrencyPickerSheet(
    title: String,
    currencies: List<String>,
    selected: String,
    onSelect: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 480.dp)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = Spacing.md),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
            )
            Spacer(modifier = Modifier.height(Spacing.sm))
            currencies.forEach { currency ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .selectable(
                            selected = currency == selected,
                            onClick = { onSelect(currency) },
                        )
                        .padding(vertical = Spacing.sm),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    RadioButton(
                        selected = currency == selected,
                        onClick = { onSelect(currency) },
                    )
                    Spacer(modifier = Modifier.width(Spacing.sm))
                    Text(
                        text = "${CurrencyFormatter.getCurrencySymbol(currency)} $currency",
                        style = MaterialTheme.typography.bodyLarge,
                    )
                }
            }
            Spacer(modifier = Modifier.height(Spacing.lg))
        }
    }
}

@Composable
private fun SettingsNavigationContent(onNavigateBack: () -> Unit) {
    Box(
        modifier = Modifier
            .animateContentSize()
            .padding(start = Spacing.md)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onNavigateBack,
            ),
    ) {
        IconButton(
            onClick = onNavigateBack,
            colors = IconButtonDefaults.iconButtonColors(
                containerColor = MaterialTheme.colorScheme.surfaceContainer,
                contentColor = MaterialTheme.colorScheme.onBackground
            )
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = "Back",
                modifier = Modifier.size(Dimensions.Icon.small)
            )
        }
    }
}

@Composable
private fun ImportStrategyOption(
    title: String,
    subtitle: String,
    selected: Boolean,
    onSelect: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .selectable(
                selected = selected,
                onClick = onSelect,
            )
            .padding(vertical = Spacing.sm),
        verticalAlignment = Alignment.Top,
    ) {
        RadioButton(
            selected = selected,
            onClick = onSelect,
        )
        Spacer(modifier = Modifier.width(Spacing.md))
        Column {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun RestoreCheckboxRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(vertical = Spacing.sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Checkbox(
            checked = checked,
            onCheckedChange = onCheckedChange,
        )
        Spacer(modifier = Modifier.width(Spacing.sm))
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
        )
    }
}

@Preview(name = "Settings rows — light", showBackground = true)
@Preview(
    name = "Settings rows — dark",
    showBackground = true,
    uiMode = Configuration.UI_MODE_NIGHT_YES,
)
@Composable
private fun SettingsRowsPreview() {
    SpendlyTheme {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.background)
                .padding(Dimensions.Padding.content),
            verticalArrangement = Arrangement.spacedBy(Spacing.md),
        ) {
            SettingsSearchField(query = "", onQueryChange = {})
            SpendlyPlusHero(onClick = {})
            SegmentedSection(
                header = "Money & Tracking",
                items = listOf(
                    {
                        SettingsRow(
                            title = "Accounts & Banks",
                            subtitle = "Bank accounts and SMS access",
                            icon = Icons.Rounded.AccountBalance,
                            badgeToken = SpendlyBadgeTokens.system,
                            trailingValue = "SMS on",
                            onClick = {},
                        )
                    },
                    {
                        SettingsRow(
                            title = "Unified Currency Mode",
                            subtitle = "Convert spends to display currency",
                            icon = Icons.Rounded.CurrencyExchange,
                            badgeToken = SpendlyBadgeTokens.finance,
                            checked = true,
                            onCheckedChange = {},
                        )
                    },
                ),
            )
        }
    }
}
