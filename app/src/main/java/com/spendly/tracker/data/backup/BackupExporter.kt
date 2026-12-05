package com.spendly.tracker.data.backup

import android.content.Context
import android.os.Build
import com.google.gson.GsonBuilder
import com.spendly.tracker.BuildConfig
import com.spendly.tracker.data.database.SpendlyDatabase
import com.spendly.tracker.data.database.entity.*
import com.spendly.tracker.data.preferences.UserPreferencesRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.first
import java.io.File
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class BackupExporter @Inject constructor(
    @ApplicationContext private val context: Context,
    private val database: SpendlyDatabase,
    private val userPreferencesRepository: UserPreferencesRepository
) {
    
    private val gson = GsonBuilder()
        .setPrettyPrinting()
        .setDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'")
        .registerTypeAdapter(LocalDateTime::class.java, LocalDateTimeTypeAdapter())
        .registerTypeAdapter(LocalDate::class.java, LocalDateTypeAdapter())
        .registerTypeAdapter(java.math.BigDecimal::class.java, BigDecimalTypeAdapter())
        .create()
    
    /**
     * Export complete app data to a backup file
     */
    suspend fun exportBackup(
        privacy: ExportPrivacy = ExportPrivacy.FULL
    ): ExportResult {
        return try {
            // Collect all data
            val backup = createBackup(privacy)
            
            // Create backup file
            val file = createBackupFile()
            
            // Write JSON to file
            file.writeText(gson.toJson(backup))
            
            ExportResult.Success(file)
        } catch (e: Exception) {
            ExportResult.Error("Export failed: ${e.message}")
        }
    }
    
    /**
     * Create backup data structure
     */
    private suspend fun createBackup(privacy: ExportPrivacy): SpendlyBackup {
        // Get all database data
        val transactions = database.transactionDao().getAllTransactions().first()
        val categories = database.categoryDao().getAllCategories().first()
        val cards = database.cardDao().getAllCards().first()
        val accountBalances = database.accountBalanceDao().getAllBalances().first()
        val subscriptions = database.subscriptionDao().getAllSubscriptions().first()
        val merchantMappings = database.merchantMappingDao().getAllMappings().first()
        val merchantAliases = database.merchantAliasDao().getAllAliasesList()
        val unrecognizedSms = database.unrecognizedSmsDao().getAllUnrecognizedSms().first()
        val chatMessages = database.chatDao().getAllMessages().first()
        val rules = database.ruleDao().getAllRules().first()
        val ruleApplications = database.ruleApplicationDao().getAllApplications().first()
        val exchangeRates = database.exchangeRateDao().getAllRatesFlow().first()
        val budgets = database.budgetDao().getAllBudgets().first()
        val budgetCategories = database.budgetDao().getAllBudgetCategories().first()
        val transactionSplits = database.transactionSplitDao().getAllSplits().first()
        val bankNotifications = database.bankNotificationDao().getAllNotifications().first()
        val salaryMonthOverrides = database.salaryMonthOverrideDao().getAllOverrides().first()
        val transactionReceipts = database.transactionReceiptDao().getAllReceipts()
        val loans = database.loanDao().getAllLoans().first()
        val transactionGroups = database.transactionGroupDao().getAllGroups().first()
        val goals = database.goalDao().getAllGoals().first()
        val goalContributions = mutableListOf<GoalContributionEntity>()
        goals.forEach { goal ->
            goalContributions.addAll(database.goalContributionDao().getContributionsForGoalSync(goal.id))
        }
        val profiles = database.profileDao().getAllProfiles()
        val subscriptionSuggestions = database.subscriptionSuggestionDao().getAllSuggestions()
        val prepaidExpenses = database.prepaidExpenseDao().getAllPrepaidExpenses().first()
        val prepaidAllocations = database.prepaidAllocationDao().getAllAllocations()
        val plannedPurchases = database.plannedPurchaseDao().getAllPurchases()
        val purchaseFunding = database.plannedPurchaseDao().getAllFunding()
        val purchaseProtectedRates = database.plannedPurchaseDao().getAllProtectedRates()

        // Get preferences from repository
        val prefs = userPreferencesRepository.userPreferences.first()
        val systemPrompt = userPreferencesRepository.getSystemPrompt().first()
        val firstLaunchTime = userPreferencesRepository.getFirstLaunchTime().first()
        val hasShownReviewPrompt = userPreferencesRepository.getHasShownReviewPrompt().first()
        val lastReviewPromptTime = userPreferencesRepository.getLastReviewPromptTime().first()
        val lastScanTimestamp = userPreferencesRepository.getLastScanTimestamp().first()
        val lastScanPeriod = userPreferencesRepository.getLastScanPeriod().first()
        val smsScanAllTime = userPreferencesRepository.smsScanAllTime.first()
        val baseCurrency = userPreferencesRepository.baseCurrency.first()
        val unifiedCurrencyMode = userPreferencesRepository.unifiedCurrencyMode.first()
        val displayCurrency = userPreferencesRepository.displayCurrency.first()
        val monthlyBudgetLimit = userPreferencesRepository.monthlyBudgetLimit.first()
        val isBalanceHidden = userPreferencesRepository.isBalanceHidden.first()
        val analyticsChartType = userPreferencesRepository.getAnalyticsChartType().first()
        val compactAnalyticsCards = userPreferencesRepository.compactAnalyticsCardsEnabled.first()
        val isAppLockEnabled = userPreferencesRepository.isAppLockEnabled.first()
        val appLockTimeoutMinutes = userPreferencesRepository.appLockTimeoutMinutes.first()
        val monthStartDay = userPreferencesRepository.monthStartDay.first()
        val useFinancialMonth = userPreferencesRepository.useFinancialMonth.first()
        val useFixedBudgetPeriodEnd = userPreferencesRepository.useFixedBudgetPeriodEnd.first()
        val budgetPeriodEndDay = userPreferencesRepository.budgetPeriodEndDay.first()
        val dismissedSalarySuggestions = userPreferencesRepository.dismissedSalarySuggestions.first()
        val selectedProfileId = userPreferencesRepository.selectedProfileId.first()
        val insightsDataWindowMonths = userPreferencesRepository.insightsDataWindowMonths.first()
        val creditCardBillingCycleDay = userPreferencesRepository.creditCardBillingCycleDay.first()
        val creditCardBillingCyclePerCard = userPreferencesRepository.creditCardBillingCyclePerCard.first()
            .entries.joinToString(";") { "${it.key}=${it.value}" }.ifEmpty { null }

        // Calculate statistics
        val dateRange = if (transactions.isNotEmpty()) {
            val sorted = transactions.sortedBy { it.dateTime }
            DateRange(
                earliest = sorted.first().dateTime.toString(),
                latest = sorted.last().dateTime.toString()
            )
        } else null
        
        // Apply privacy settings if needed
        val finalTransactions = when (privacy) {
            ExportPrivacy.FULL -> transactions
            ExportPrivacy.MASKED -> transactions.map { it.copy(
                smsBody = "[REDACTED]",
                accountNumber = it.accountNumber?.takeLast(4)?.let { "****$it" }
            )}
            ExportPrivacy.ANONYMOUS -> transactions.map { it.copy(
                merchantName = "Merchant",
                description = null,
                smsBody = "[REDACTED]",
                accountNumber = "****"
            )}
        }
        
        // Determine what's actually exported based on privacy mode
        // Rules are included in all modes as they contain no PII
        val exportedRules = rules
        val exportedExchangeRates = if (privacy == ExportPrivacy.FULL) exchangeRates else emptyList()
        val exportedBudgets = if (privacy == ExportPrivacy.FULL) budgets else emptyList()
        val exportedBudgetCategories = if (privacy == ExportPrivacy.FULL) budgetCategories else emptyList()
        val exportedTransactionSplits = if (privacy == ExportPrivacy.FULL) transactionSplits else emptyList()
        val exportedBankNotifications = if (privacy == ExportPrivacy.FULL) bankNotifications else emptyList()
        val exportedRuleApplications = if (privacy == ExportPrivacy.FULL) ruleApplications else emptyList()
        val exportedSalaryMonthOverrides = if (privacy == ExportPrivacy.FULL) salaryMonthOverrides else emptyList()
        val exportedLoans = if (privacy == ExportPrivacy.FULL) loans else emptyList()
        val exportedTransactionGroups = if (privacy == ExportPrivacy.FULL) transactionGroups else emptyList()
        val exportedSubscriptionSuggestions =
            if (privacy == ExportPrivacy.FULL) subscriptionSuggestions else emptyList()
        val exportedPrepaidExpenses = if (privacy == ExportPrivacy.FULL) prepaidExpenses else emptyList()
        val exportedPrepaidAllocations = if (privacy == ExportPrivacy.FULL) prepaidAllocations else emptyList()
        val exportedPlannedPurchases = if (privacy == ExportPrivacy.FULL) plannedPurchases else emptyList()
        val exportedPurchaseFunding = if (privacy == ExportPrivacy.FULL) purchaseFunding else emptyList()
        val exportedPurchaseProtectedRates =
            if (privacy == ExportPrivacy.FULL) purchaseProtectedRates else emptyList()

        return SpendlyBackup(
            metadata = BackupMetadata(
                exportId = UUID.randomUUID().toString(),
                appVersion = BuildConfig.VERSION_NAME,
                databaseVersion = 20, // Current database version
                device = "${Build.MANUFACTURER} ${Build.MODEL}",
                androidVersion = Build.VERSION.SDK_INT,
                statistics = BackupStatistics(
                    totalTransactions = finalTransactions.size,
                    totalCategories = categories.size,
                    totalCards = cards.size,
                    totalSubscriptions = subscriptions.size,
                    totalRules = exportedRules.size,
                    totalRuleApplications = exportedRuleApplications.size,
                    totalExchangeRates = exportedExchangeRates.size,
                    totalBudgets = exportedBudgets.size,
                    totalBudgetCategories = exportedBudgetCategories.size,
                    totalTransactionSplits = exportedTransactionSplits.size,
                    totalBankNotifications = exportedBankNotifications.size,
                    totalReceipts = transactionReceipts.size,
                    totalLoans = exportedLoans.size,
                    totalTransactionGroups = exportedTransactionGroups.size,
                    totalProfiles = profiles.size,
                    totalGoals = goals.size,
                    totalGoalContributions = goalContributions.size,
                    totalSubscriptionSuggestions = exportedSubscriptionSuggestions.size,
                    totalPrepaidExpenses = exportedPrepaidExpenses.size,
                    totalPrepaidAllocations = exportedPrepaidAllocations.size,
                    totalPlannedPurchases = exportedPlannedPurchases.size,
                    totalPurchaseFunding = exportedPurchaseFunding.size,
                    totalPurchaseProtectedRates = exportedPurchaseProtectedRates.size,
                    dateRange = dateRange
                )
            ),
            database = DatabaseSnapshot(
                transactions = finalTransactions,
                categories = categories,
                cards = cards,
                accountBalances = accountBalances,
                subscriptions = subscriptions,
                subscriptionSuggestions = exportedSubscriptionSuggestions,
                prepaidExpenses = exportedPrepaidExpenses,
                prepaidAllocations = exportedPrepaidAllocations,
                plannedPurchases = exportedPlannedPurchases,
                purchaseFunding = exportedPurchaseFunding,
                purchaseProtectedRates = exportedPurchaseProtectedRates,
                merchantMappings = merchantMappings,
                merchantAliases = merchantAliases,
                unrecognizedSms = if (privacy == ExportPrivacy.FULL) unrecognizedSms else emptyList(),
                chatMessages = if (privacy == ExportPrivacy.FULL) chatMessages else emptyList(),
                rules = exportedRules,
                ruleApplications = exportedRuleApplications,
                exchangeRates = exportedExchangeRates,
                budgets = exportedBudgets,
                budgetCategories = exportedBudgetCategories,
                transactionSplits = exportedTransactionSplits,
                bankNotifications = exportedBankNotifications,
                salaryMonthOverrides = exportedSalaryMonthOverrides,
                transactionReceipts = transactionReceipts,
                loans = exportedLoans,
                transactionGroups = exportedTransactionGroups,
                profiles = profiles,
                goals = goals,
                goalContributions = goalContributions
            ),
            preferences = PreferencesSnapshot(
                theme = ThemePreferences(
                    isDarkThemeEnabled = prefs.isDarkThemeEnabled,
                    isDynamicColorEnabled = prefs.isDynamicColorEnabled,
                    themeStyle = prefs.themeStyle.name,
                    accentColor = prefs.accentColor.name,
                    isAmoledMode = prefs.isAmoledMode,
                    appFont = prefs.appFont.name,
                    blurEffectsEnabled = prefs.blurEffectsEnabled,
                    navBarStyle = prefs.navBarStyle.name,
                    analyticsChartType = analyticsChartType,
                    compactAnalyticsCards = compactAnalyticsCards,
                    coverStyle = prefs.coverStyle.name
                ),
                sms = SmsPreferences(
                    hasSkippedSmsPermission = prefs.hasSkippedSmsPermission,
                    smsScanMonths = prefs.smsScanMonths,
                    smsScanAllTime = smsScanAllTime,
                    lastScanTimestamp = lastScanTimestamp,
                    lastScanPeriod = lastScanPeriod
                ),
                developer = DeveloperPreferences(
                    isDeveloperModeEnabled = prefs.isDeveloperModeEnabled,
                    systemPrompt = systemPrompt
                ),
                app = AppPreferences(
                    hasShownScanTutorial = prefs.hasShownScanTutorial,
                    firstLaunchTime = firstLaunchTime,
                    hasShownReviewPrompt = hasShownReviewPrompt,
                    lastReviewPromptTime = lastReviewPromptTime,
                    baseCurrency = baseCurrency,
                    unifiedCurrencyMode = unifiedCurrencyMode,
                    displayCurrency = displayCurrency,
                    monthlyBudgetLimit = monthlyBudgetLimit?.toPlainString(),
                    balanceHidden = isBalanceHidden,
                    userName = prefs.userName,
                    profileImageUri = prefs.profileImageUri,
                    profileBackgroundColor = prefs.profileBackgroundColor,
                    hasCompletedOnboarding = prefs.hasCompletedOnboarding,
                    mainAccountKey = prefs.mainAccountKey,
                    monthStartDay = monthStartDay,
                    useFinancialMonth = useFinancialMonth,
                    useFixedBudgetPeriodEnd = useFixedBudgetPeriodEnd,
                    budgetPeriodEndDay = budgetPeriodEndDay,
                    dismissedSalarySuggestions = dismissedSalarySuggestions
                        .joinToString("|").ifEmpty { null },
                    selectedProfileId = selectedProfileId,
                    insightsDataWindowMonths = insightsDataWindowMonths,
                    creditCardBillingCycleDay = creditCardBillingCycleDay,
                    creditCardBillingCyclePerCard = creditCardBillingCyclePerCard
                ),
                security = SecurityPreferences(
                    appLockEnabled = isAppLockEnabled,
                    appLockTimeoutMinutes = appLockTimeoutMinutes
                )
            )
        )
    }
    
    /**
     * Create backup file in cache directory
     */
    private fun createBackupFile(): File {
        val exportDir = File(context.cacheDir, "backups")
        if (!exportDir.exists()) {
            exportDir.mkdirs()
        }
        
        val timestamp = LocalDateTime.now().format(
            DateTimeFormatter.ofPattern("yyyy_MM_dd_HHmmss")
        )
        val fileName = "Spendly_Backup_$timestamp.spendlybackup"
        
        return File(exportDir, fileName)
    }
}