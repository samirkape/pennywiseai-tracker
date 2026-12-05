package com.spendly.tracker.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.spendly.tracker.domain.model.HomeTile
import com.spendly.tracker.ui.screens.savings.SavingsGoalDefinition
import com.spendly.tracker.ui.screens.savings.SavingsGoals
import com.spendly.tracker.ui.screens.savings.decodeSavingsGoals
import com.spendly.tracker.ui.screens.savings.defaultSavingsGoal
import com.spendly.tracker.ui.screens.savings.encodeSavingsGoals
import com.spendly.tracker.ui.screens.savings.normalizeSavingsGoals
import com.spendly.tracker.utils.DateRangeUtils
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(
    name = "user_preferences",
    produceMigrations = { _ ->
        listOf(
            object : androidx.datastore.core.DataMigration<Preferences> {
                override suspend fun cleanUp() {}
                
                override suspend fun migrate(currentData: Preferences): Preferences {
                    val prefs = currentData.toMutablePreferences()
                    val hasCompletedOnboarding = prefs[booleanPreferencesKey("has_completed_onboarding")] == true
                    val hasAllTimeSet = prefs.contains(booleanPreferencesKey("sms_scan_all_time"))
                    
                    if (hasCompletedOnboarding && !hasAllTimeSet) {
                        prefs[booleanPreferencesKey("sms_scan_all_time")] = false
                    }
                    return prefs
                }
                
                override suspend fun shouldMigrate(currentData: Preferences): Boolean {
                    val hasCompletedOnboarding = currentData[booleanPreferencesKey("has_completed_onboarding")] == true
                    val hasAllTimeSet = currentData.contains(booleanPreferencesKey("sms_scan_all_time"))
                    return hasCompletedOnboarding && !hasAllTimeSet
                }
            }
        )
    }
)

@Singleton
class UserPreferencesRepository @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private object PreferencesKeys {
        val DARK_THEME_ENABLED = booleanPreferencesKey("dark_theme_enabled")
        val DYNAMIC_COLOR_ENABLED = booleanPreferencesKey("dynamic_color_enabled")
        val THEME_STYLE = stringPreferencesKey("theme_style")
        val ACCENT_COLOR = stringPreferencesKey("accent_color")
        val IS_AMOLED_MODE = booleanPreferencesKey("is_amoled_mode")
        val APP_FONT = stringPreferencesKey("app_font")
        val HAS_SKIPPED_SMS_PERMISSION = booleanPreferencesKey("has_skipped_sms_permission")
        val DEVELOPER_MODE_ENABLED = booleanPreferencesKey("developer_mode_enabled")
        val SYSTEM_PROMPT = stringPreferencesKey("system_prompt")
        val HAS_SHOWN_SCAN_TUTORIAL = booleanPreferencesKey("has_shown_scan_tutorial")
        val ACTIVE_DOWNLOAD_ID = longPreferencesKey("active_download_id")
        val SMS_SCAN_MONTHS = intPreferencesKey("sms_scan_months")
        val SMS_SCAN_ALL_TIME = booleanPreferencesKey("sms_scan_all_time")
        val LAST_SCAN_TIMESTAMP = longPreferencesKey("last_scan_timestamp")
        val LAST_SCAN_PERIOD = intPreferencesKey("last_scan_period")
        val BASE_CURRENCY = stringPreferencesKey("base_currency")
        val STATEMENT_COLUMN_MAPPINGS = stringPreferencesKey("statement_column_mappings")
        val HIDDEN_HOME_TILES = stringSetPreferencesKey("hidden_home_tiles")

        // App Lock preferences
        val APP_LOCK_ENABLED = booleanPreferencesKey("app_lock_enabled")
        val APP_LOCK_TIMEOUT_MINUTES = intPreferencesKey("app_lock_timeout_minutes")
        val LAST_AUTH_TIMESTAMP = longPreferencesKey("last_auth_timestamp")

        // In-App Review preferences
        val FIRST_LAUNCH_TIME = longPreferencesKey("first_launch_time")
        val HAS_SHOWN_REVIEW_PROMPT = booleanPreferencesKey("has_shown_review_prompt")
        val LAST_REVIEW_PROMPT_TIME = longPreferencesKey("last_review_prompt_time")

        // Feature discovery
        val HAS_USED_FULL_RESYNC = booleanPreferencesKey("has_used_full_resync")

        // What's New feature
        val LAST_SEEN_APP_VERSION = stringPreferencesKey("last_seen_app_version")

        // End-of-day review prompt (once per calendar day)
        val LAST_DAILY_REVIEW_PROMPT_DATE = stringPreferencesKey("last_daily_review_prompt_date")

        // Monthly Budget
        val MONTHLY_BUDGET_LIMIT = stringPreferencesKey("monthly_budget_limit")

        // Unified Currency Mode
        val UNIFIED_CURRENCY_MODE = booleanPreferencesKey("unified_currency_mode")
        val DISPLAY_CURRENCY = stringPreferencesKey("display_currency")

        // Budget Groups Migration
        val HAS_MIGRATED_TO_BUDGET_GROUPS = booleanPreferencesKey("has_migrated_to_budget_groups")

        // Balance Visibility
        val BALANCE_HIDDEN = booleanPreferencesKey("balance_hidden")

        // Selected Profile
        val SELECTED_PROFILE_ID = longPreferencesKey("selected_profile_id")

        // Blur Effects
        val BLUR_EFFECTS_ENABLED = booleanPreferencesKey("blur_effects_enabled")

        // Navigation Bar Style
        val NAV_BAR_STYLE = stringPreferencesKey("nav_bar_style")

        // Analytics Chart Type
        val ANALYTICS_CHART_TYPE = stringPreferencesKey("analytics_chart_type")
        val ANALYTICS_SELECTED_PERIOD = stringPreferencesKey("analytics_selected_period")
        val ANALYTICS_CUSTOM_RANGE_START = longPreferencesKey("analytics_custom_range_start")
        val ANALYTICS_CUSTOM_RANGE_END = longPreferencesKey("analytics_custom_range_end")
        val ANALYTICS_CUSTOM_RANGE_ENDS_NOW = booleanPreferencesKey("analytics_custom_range_ends_now")
        val SAVINGS_RATE_CUSTOM_MONTHS = intPreferencesKey("savings_rate_custom_months")
        val SAVINGS_RATE_WINDOW_MONTHS = intPreferencesKey("savings_rate_window_months")
        val SAVINGS_RATE_RANGE_START = stringPreferencesKey("savings_rate_range_start")
        val SAVINGS_RATE_RANGE_END = stringPreferencesKey("savings_rate_range_end")
        val SAVINGS_RATE_PROJECTION_HORIZON = intPreferencesKey("savings_rate_projection_horizon")
        val SAVINGS_GOAL_PERCENT = intPreferencesKey("savings_goal_percent")
        val SAVINGS_GOAL_END_MONTH = stringPreferencesKey("savings_goal_end_month")
        val SAVINGS_GOALS = stringPreferencesKey("savings_goals")
        val SAVINGS_ACTIVE_GOAL_ID = stringPreferencesKey("savings_active_goal_id")
        val SAVINGS_GOAL_LAST_CELEBRATED = intPreferencesKey("savings_goal_last_celebrated")
        val SAVINGS_NOTIFICATION_SNOOZE_UNTIL = longPreferencesKey("savings_notification_snooze_until")
        val SAVINGS_GOAL_REMINDER_ENABLED = booleanPreferencesKey("savings_goal_reminder_enabled")
        val SAVINGS_GOAL_REMINDER_DAY = intPreferencesKey("savings_goal_reminder_day")
        val SAVINGS_GOAL_REMINDER_DAYS = stringPreferencesKey("savings_goal_reminder_days")
        val SAVINGS_GOAL_REMINDER_HOUR = intPreferencesKey("savings_goal_reminder_hour")
        val SAVINGS_PACE_LAST_ALERT_AT = longPreferencesKey("savings_pace_last_alert_at")
        val SAVINGS_PACE_LAST_MILESTONE = intPreferencesKey("savings_pace_last_milestone")
        val SAVINGS_PACE_DEADLINE_NOTIFIED_MONTH = stringPreferencesKey("savings_pace_deadline_notified_month")

        // Analytics card density
        val COMPACT_ANALYTICS_CARDS = booleanPreferencesKey("compact_analytics_cards")

        // Refunds
        val AUTO_LINK_REFUNDS = booleanPreferencesKey("auto_link_refunds")

        // UPI VPA → contact name lookup (opt-in; gated by READ_CONTACTS).
        val USE_CONTACTS_FOR_VPA = booleanPreferencesKey("use_contacts_for_vpa")

        // Cover Style
        val COVER_STYLE = stringPreferencesKey("cover_style")

        // Profile & Onboarding
        val USER_NAME = stringPreferencesKey("user_name")
        val PROFILE_IMAGE_URI = stringPreferencesKey("profile_image_uri")
        val PROFILE_BACKGROUND_COLOR = intPreferencesKey("profile_background_color")
        val HAS_COMPLETED_ONBOARDING = booleanPreferencesKey("has_completed_onboarding")
        val MAIN_ACCOUNT_KEY = stringPreferencesKey("main_account_key")

        // Financial Month
        val MONTH_START_DAY = intPreferencesKey("month_start_day")
        val USE_FINANCIAL_MONTH = booleanPreferencesKey("use_financial_month")
        val USE_FIXED_BUDGET_PERIOD_END = booleanPreferencesKey("use_fixed_budget_period_end")
        val BUDGET_PERIOD_END_DAY = intPreferencesKey("budget_period_end_day")

        // Weekend payday convention: how salary day shifts when it lands on Sat/Sun
        val SALARY_DAY_ADJUSTMENT = stringPreferencesKey("salary_day_adjustment")

        // Pay-period suggestion dismissals: set of "YYYY-MM:dayOfMonth"
        val DISMISSED_SALARY_SUGGESTIONS = stringPreferencesKey("dismissed_salary_suggestions")

        // One-shot flag: has the historical credit-card-bill-payment linker pass run?
        val HAS_RUN_CC_PAYMENT_BACKFILL = booleanPreferencesKey("has_run_cc_payment_backfill")

        // Smart Insights
        val INSIGHTS_DATA_WINDOW_MONTHS = intPreferencesKey("insights_data_window_months")
        val INSIGHT_FEEDBACK = stringPreferencesKey("insight_feedback") // "insightId:up|insightId:down|..."

        // Future parsing prompt
        val FUTURE_PARSING_PROMPT_DISABLED = booleanPreferencesKey("future_parsing_prompt_disabled")

        // Credit card billing cycle
        val CREDIT_CARD_BILLING_CYCLE_DAY = intPreferencesKey("credit_card_billing_cycle_day")
        val CREDIT_CARD_BILLING_CYCLE_PER_CARD = stringPreferencesKey("credit_card_billing_cycle_per_card")
    }

    val hasRunCcPaymentBackfill: Flow<Boolean> = context.dataStore.data
        .map { it[PreferencesKeys.HAS_RUN_CC_PAYMENT_BACKFILL] ?: false }

    suspend fun setHasRunCcPaymentBackfill(value: Boolean) {
        context.dataStore.edit { it[PreferencesKeys.HAS_RUN_CC_PAYMENT_BACKFILL] = value }
    }

    // Future parsing prompt
    val isFutureParsingPromptDisabled: Flow<Boolean> = context.dataStore.data
        .map { it[PreferencesKeys.FUTURE_PARSING_PROMPT_DISABLED] ?: false }

    suspend fun isFutureParsingPromptDisabledOnce(): Boolean =
        context.dataStore.data
            .map { it[PreferencesKeys.FUTURE_PARSING_PROMPT_DISABLED] ?: false }
            .first()

    suspend fun disableFutureParsingPrompt() {
        context.dataStore.edit { it[PreferencesKeys.FUTURE_PARSING_PROMPT_DISABLED] = true }
    }

    val insightsDataWindowMonths: Flow<Int> = context.dataStore.data
        .map { it[PreferencesKeys.INSIGHTS_DATA_WINDOW_MONTHS] ?: 3 } // Default 3 months

    suspend fun updateInsightsDataWindowMonths(months: Int) {
        context.dataStore.edit { it[PreferencesKeys.INSIGHTS_DATA_WINDOW_MONTHS] = months }
    }

    val creditCardBillingCycleDay: Flow<Int> = context.dataStore.data
        .map { it[PreferencesKeys.CREDIT_CARD_BILLING_CYCLE_DAY] ?: 0 }

    suspend fun updateCreditCardBillingCycleDay(day: Int) {
        context.dataStore.edit { it[PreferencesKeys.CREDIT_CARD_BILLING_CYCLE_DAY] = day.coerceIn(0, 28) }
    }

    val creditCardBillingCyclePerCard: Flow<Map<String, Int>> = context.dataStore.data
        .map { prefs ->
            val raw = prefs[PreferencesKeys.CREDIT_CARD_BILLING_CYCLE_PER_CARD] ?: return@map emptyMap()
            raw.split(";").mapNotNull { entry ->
                val idx = entry.lastIndexOf('=')
                if (idx < 1) return@mapNotNull null
                val key = entry.substring(0, idx)
                val day = entry.substring(idx + 1).toIntOrNull() ?: return@mapNotNull null
                key to day
            }.toMap()
        }

    suspend fun updateCreditCardBillingCycleForCard(cardKey: String, day: Int) {
        context.dataStore.edit { prefs ->
            val current = parseBillingCyclePerCard(prefs[PreferencesKeys.CREDIT_CARD_BILLING_CYCLE_PER_CARD])
            val updated = current.toMutableMap().also { it[cardKey] = day.coerceIn(1, 28) }
            prefs[PreferencesKeys.CREDIT_CARD_BILLING_CYCLE_PER_CARD] = serializeBillingCyclePerCard(updated)
        }
    }

    suspend fun clearCreditCardBillingCycleForCard(cardKey: String) {
        context.dataStore.edit { prefs ->
            val current = parseBillingCyclePerCard(prefs[PreferencesKeys.CREDIT_CARD_BILLING_CYCLE_PER_CARD])
            val updated = current.toMutableMap().also { it.remove(cardKey) }
            prefs[PreferencesKeys.CREDIT_CARD_BILLING_CYCLE_PER_CARD] = serializeBillingCyclePerCard(updated)
        }
    }

    private fun parseBillingCyclePerCard(raw: String?): Map<String, Int> {
        if (raw.isNullOrBlank()) return emptyMap()
        return raw.split(";").mapNotNull { entry ->
            val idx = entry.lastIndexOf('=')
            if (idx < 1) return@mapNotNull null
            val key = entry.substring(0, idx)
            val day = entry.substring(idx + 1).toIntOrNull() ?: return@mapNotNull null
            key to day
        }.toMap()
    }

    private fun serializeBillingCyclePerCard(map: Map<String, Int>): String =
        map.entries.joinToString(";") { "${it.key}=${it.value}" }

    val userPreferences: Flow<UserPreferences> = context.dataStore.data
        .map { preferences ->
            UserPreferences(
                isDarkThemeEnabled = preferences[PreferencesKeys.DARK_THEME_ENABLED],
                isDynamicColorEnabled = preferences[PreferencesKeys.DYNAMIC_COLOR_ENABLED] ?: false,
                themeStyle = preferences[PreferencesKeys.THEME_STYLE]?.let {
                    try { ThemeStyle.valueOf(it) } catch (_: Exception) { ThemeStyle.DYNAMIC }
                } ?: ThemeStyle.DYNAMIC,
                accentColor = preferences[PreferencesKeys.ACCENT_COLOR]?.let {
                    try { AccentColor.valueOf(it) } catch (_: Exception) { AccentColor.SURFACE }
                } ?: AccentColor.SURFACE,
                isAmoledMode = preferences[PreferencesKeys.IS_AMOLED_MODE] ?: false,
                appFont = preferences[PreferencesKeys.APP_FONT]?.let {
                    try { AppFont.valueOf(it) } catch (_: Exception) { AppFont.SYSTEM }
                } ?: AppFont.SYSTEM,
                hasSkippedSmsPermission = preferences[PreferencesKeys.HAS_SKIPPED_SMS_PERMISSION] ?: false,
                isDeveloperModeEnabled = preferences[PreferencesKeys.DEVELOPER_MODE_ENABLED] ?: false,
                hasShownScanTutorial = preferences[PreferencesKeys.HAS_SHOWN_SCAN_TUTORIAL] ?: false,
                smsScanMonths = preferences[PreferencesKeys.SMS_SCAN_MONTHS] ?: 3,
                smsScanAllTime = preferences[PreferencesKeys.SMS_SCAN_ALL_TIME] ?: true,
                baseCurrency = preferences[PreferencesKeys.BASE_CURRENCY] ?: "INR",
                unifiedCurrencyMode = preferences[PreferencesKeys.UNIFIED_CURRENCY_MODE] ?: false,
                displayCurrency = preferences[PreferencesKeys.DISPLAY_CURRENCY]
                    ?: preferences[PreferencesKeys.BASE_CURRENCY] ?: "INR",
                blurEffectsEnabled = preferences[PreferencesKeys.BLUR_EFFECTS_ENABLED] ?: true,
                navBarStyle = preferences[PreferencesKeys.NAV_BAR_STYLE]?.let {
                    try { NavBarStyle.valueOf(it) } catch (_: Exception) { NavBarStyle.FLOATING }
                } ?: NavBarStyle.FLOATING,
                coverStyle = preferences[PreferencesKeys.COVER_STYLE]?.let {
                    try { CoverStyle.valueOf(it) } catch (_: Exception) { CoverStyle.AURORA }
                } ?: CoverStyle.AURORA,
                userName = preferences[PreferencesKeys.USER_NAME] ?: "User",
                profileImageUri = preferences[PreferencesKeys.PROFILE_IMAGE_URI],
                profileBackgroundColor = preferences[PreferencesKeys.PROFILE_BACKGROUND_COLOR] ?: 0,
                hasCompletedOnboarding = preferences[PreferencesKeys.HAS_COMPLETED_ONBOARDING] ?: false,
                mainAccountKey = preferences[PreferencesKeys.MAIN_ACCOUNT_KEY],
                insightsDataWindowMonths = preferences[PreferencesKeys.INSIGHTS_DATA_WINDOW_MONTHS] ?: 3
            )
        }

    val baseCurrency: Flow<String> = context.dataStore.data
        .map { preferences ->
            preferences[PreferencesKeys.BASE_CURRENCY] ?: "INR"
        }

    val hiddenHomeTiles: Flow<Set<HomeTile>> = context.dataStore.data
        .map { preferences ->
            val hiddenKeys = preferences[PreferencesKeys.HIDDEN_HOME_TILES].orEmpty()
            HomeTile.entries.filterTo(mutableSetOf()) { it.preferenceKey in hiddenKeys }
        }
        .distinctUntilChanged()

    suspend fun toggleHomeTile(tile: HomeTile) {
        context.dataStore.edit { preferences ->
            val hiddenKeys = preferences[PreferencesKeys.HIDDEN_HOME_TILES].orEmpty().toMutableSet()
            if (!hiddenKeys.remove(tile.preferenceKey)) {
                hiddenKeys.add(tile.preferenceKey)
            }
            preferences[PreferencesKeys.HIDDEN_HOME_TILES] = hiddenKeys
        }
    }

    /** Saved column mappings for statement spreadsheet imports (JSON). */
    val statementColumnMappings: Flow<String?> = context.dataStore.data
        .map { it[PreferencesKeys.STATEMENT_COLUMN_MAPPINGS] }

    suspend fun setStatementColumnMappings(json: String) {
        context.dataStore.edit { it[PreferencesKeys.STATEMENT_COLUMN_MAPPINGS] = json }
    }

    val unifiedCurrencyMode: Flow<Boolean> = context.dataStore.data
        .map { preferences ->
            preferences[PreferencesKeys.UNIFIED_CURRENCY_MODE] ?: false
        }

    val displayCurrency: Flow<String> = context.dataStore.data
        .map { preferences ->
            preferences[PreferencesKeys.DISPLAY_CURRENCY]
                ?: preferences[PreferencesKeys.BASE_CURRENCY] ?: "INR"
        }

    val isDeveloperModeEnabled: Flow<Boolean> = context.dataStore.data
        .map { preferences ->
            preferences[PreferencesKeys.DEVELOPER_MODE_ENABLED] ?: false
        }

    suspend fun updateDarkThemeEnabled(enabled: Boolean?) {
        context.dataStore.edit { preferences ->
            if (enabled == null) {
                preferences.remove(PreferencesKeys.DARK_THEME_ENABLED)
            } else {
                preferences[PreferencesKeys.DARK_THEME_ENABLED] = enabled
            }
        }
    }

    suspend fun updateDynamicColorEnabled(enabled: Boolean) {
        context.dataStore.edit { preferences ->
            preferences[PreferencesKeys.DYNAMIC_COLOR_ENABLED] = enabled
        }
    }

    suspend fun updateThemeStyle(themeStyle: ThemeStyle, dynamicColor: Boolean? = null) {
        context.dataStore.edit { preferences ->
            preferences[PreferencesKeys.THEME_STYLE] = themeStyle.name
            if (dynamicColor != null) preferences[PreferencesKeys.DYNAMIC_COLOR_ENABLED] = dynamicColor
        }
    }

    suspend fun updateAccentColor(accentColor: AccentColor) {
        context.dataStore.edit { preferences ->
            preferences[PreferencesKeys.ACCENT_COLOR] = accentColor.name
        }
    }

    suspend fun updateAmoledMode(enabled: Boolean) {
        context.dataStore.edit { preferences ->
            preferences[PreferencesKeys.IS_AMOLED_MODE] = enabled
        }
    }

    suspend fun updateAppFont(appFont: AppFont) {
        context.dataStore.edit { preferences ->
            preferences[PreferencesKeys.APP_FONT] = appFont.name
        }
    }

    suspend fun updateSkippedSmsPermission(skipped: Boolean) {
        context.dataStore.edit { preferences ->
            preferences[PreferencesKeys.HAS_SKIPPED_SMS_PERMISSION] = skipped
        }
    }
    
    suspend fun setDeveloperModeEnabled(enabled: Boolean) {
        context.dataStore.edit { preferences ->
            preferences[PreferencesKeys.DEVELOPER_MODE_ENABLED] = enabled
        }
    }
    
    suspend fun updateSystemPrompt(prompt: String) {
        context.dataStore.edit { preferences ->
            preferences[PreferencesKeys.SYSTEM_PROMPT] = prompt
        }
    }
    
    fun getSystemPrompt(): Flow<String?> = context.dataStore.data
        .map { preferences ->
            preferences[PreferencesKeys.SYSTEM_PROMPT]
        }
    
    suspend fun markScanTutorialShown() {
        context.dataStore.edit { preferences ->
            preferences[PreferencesKeys.HAS_SHOWN_SCAN_TUTORIAL] = true
        }
    }
    
    suspend fun saveActiveDownloadId(id: Long) {
        context.dataStore.edit { preferences ->
            preferences[PreferencesKeys.ACTIVE_DOWNLOAD_ID] = id
        }
    }
    
    suspend fun getActiveDownloadId(): Long? {
        return context.dataStore.data
            .map { preferences -> preferences[PreferencesKeys.ACTIVE_DOWNLOAD_ID] }
            .first()
    }
    
    suspend fun clearActiveDownloadId() {
        context.dataStore.edit { preferences ->
            preferences.remove(PreferencesKeys.ACTIVE_DOWNLOAD_ID)
        }
    }
    
    val smsScanMonths: Flow<Int> = context.dataStore.data
        .map { preferences ->
            preferences[PreferencesKeys.SMS_SCAN_MONTHS] ?: 3 // Default to 3 months
        }
    
    suspend fun updateSmsScanMonths(months: Int) {
        context.dataStore.edit { preferences ->
            preferences[PreferencesKeys.SMS_SCAN_MONTHS] = months
        }
    }

    suspend fun getSmsScanMonths(): Int {
        return context.dataStore.data
            .map { preferences -> preferences[PreferencesKeys.SMS_SCAN_MONTHS] ?: 3 }
            .first()
    }

    val smsScanAllTime: Flow<Boolean> = context.dataStore.data
        .map { preferences ->
            preferences[PreferencesKeys.SMS_SCAN_ALL_TIME] ?: true
        }

    suspend fun updateSmsScanAllTime(allTime: Boolean) {
        context.dataStore.edit { preferences ->
            preferences[PreferencesKeys.SMS_SCAN_ALL_TIME] = allTime
        }
    }

    suspend fun getSmsScanAllTime(): Boolean {
        return context.dataStore.data
            .map { preferences -> preferences[PreferencesKeys.SMS_SCAN_ALL_TIME] ?: true }
            .first()
    }
    
    suspend fun setLastScanTimestamp(timestamp: Long) {
        context.dataStore.edit { preferences ->
            preferences[PreferencesKeys.LAST_SCAN_TIMESTAMP] = timestamp
        }
    }
    
    suspend fun setLastScanPeriod(period: Int) {
        context.dataStore.edit { preferences ->
            preferences[PreferencesKeys.LAST_SCAN_PERIOD] = period
        }
    }
    
    suspend fun setFirstLaunchTime(timestamp: Long) {
        context.dataStore.edit { preferences ->
            preferences[PreferencesKeys.FIRST_LAUNCH_TIME] = timestamp
        }
    }
    
    suspend fun hasShownReviewPrompt(): Boolean {
        return context.dataStore.data
            .map { preferences -> preferences[PreferencesKeys.HAS_SHOWN_REVIEW_PROMPT] ?: false }
            .first()
    }
    
    suspend fun markReviewPromptShown() {
        context.dataStore.edit { preferences ->
            preferences[PreferencesKeys.HAS_SHOWN_REVIEW_PROMPT] = true
            preferences[PreferencesKeys.LAST_REVIEW_PROMPT_TIME] = System.currentTimeMillis()
        }
    }
    
    // Flow methods for backup/restore
    fun getLastScanTimestamp(): Flow<Long?> = context.dataStore.data
        .map { preferences -> preferences[PreferencesKeys.LAST_SCAN_TIMESTAMP] }
    
    fun getLastScanPeriod(): Flow<Int?> = context.dataStore.data
        .map { preferences -> preferences[PreferencesKeys.LAST_SCAN_PERIOD] }
    
    fun getFirstLaunchTime(): Flow<Long?> = context.dataStore.data
        .map { preferences -> preferences[PreferencesKeys.FIRST_LAUNCH_TIME] }
    
    fun getHasShownReviewPrompt(): Flow<Boolean> = context.dataStore.data
        .map { preferences -> preferences[PreferencesKeys.HAS_SHOWN_REVIEW_PROMPT] ?: false }
    
    fun getLastReviewPromptTime(): Flow<Long?> = context.dataStore.data
        .map { preferences -> preferences[PreferencesKeys.LAST_REVIEW_PROMPT_TIME] }
    
    // Update methods for import
    suspend fun updateDarkTheme(enabled: Boolean?) {
        updateDarkThemeEnabled(enabled)
    }
    
    suspend fun updateDynamicColor(enabled: Boolean) {
        updateDynamicColorEnabled(enabled)
    }
    
    suspend fun updateHasSkippedSmsPermission(skipped: Boolean) {
        updateSkippedSmsPermission(skipped)
    }
    
    suspend fun updateDeveloperMode(enabled: Boolean) {
        setDeveloperModeEnabled(enabled)
    }
    
    suspend fun updateLastScanTimestamp(timestamp: Long) {
        setLastScanTimestamp(timestamp)
    }
    
    suspend fun updateLastScanPeriod(period: Int) {
        setLastScanPeriod(period)
    }
    
    suspend fun updateFirstLaunchTime(timestamp: Long) {
        setFirstLaunchTime(timestamp)
    }
    
    suspend fun updateHasShownScanTutorial(shown: Boolean) {
        context.dataStore.edit { preferences ->
            preferences[PreferencesKeys.HAS_SHOWN_SCAN_TUTORIAL] = shown
        }
    }
    
    suspend fun updateHasShownReviewPrompt(shown: Boolean) {
        context.dataStore.edit { preferences ->
            preferences[PreferencesKeys.HAS_SHOWN_REVIEW_PROMPT] = shown
        }
    }
    
    suspend fun updateLastReviewPromptTime(timestamp: Long) {
        context.dataStore.edit { preferences ->
            preferences[PreferencesKeys.LAST_REVIEW_PROMPT_TIME] = timestamp
        }
    }

    // App Lock methods
    val isAppLockEnabled: Flow<Boolean> = context.dataStore.data
        .map { preferences ->
            preferences[PreferencesKeys.APP_LOCK_ENABLED] ?: false
        }

    suspend fun setAppLockEnabled(enabled: Boolean) {
        context.dataStore.edit { preferences ->
            preferences[PreferencesKeys.APP_LOCK_ENABLED] = enabled
        }
    }

    /**
     * Atomically updates both app lock enabled state and authentication timestamp.
     * This prevents race conditions where the flow sees enabled=true but timestamp=0.
     */
    suspend fun setAppLockEnabledWithTimestamp(enabled: Boolean) {
        context.dataStore.edit { preferences ->
            preferences[PreferencesKeys.APP_LOCK_ENABLED] = enabled
            if (enabled) {
                preferences[PreferencesKeys.LAST_AUTH_TIMESTAMP] = System.currentTimeMillis()
            }
        }
    }

    val appLockTimeoutMinutes: Flow<Int> = context.dataStore.data
        .map { preferences ->
            preferences[PreferencesKeys.APP_LOCK_TIMEOUT_MINUTES] ?: 1 // Default to 1 minute
        }

    suspend fun setAppLockTimeoutMinutes(minutes: Int) {
        context.dataStore.edit { preferences ->
            preferences[PreferencesKeys.APP_LOCK_TIMEOUT_MINUTES] = minutes
        }
    }

    /**
     * Atomically updates timeout and authentication timestamp.
     * This prevents immediate lock when changing timeout by resetting the auth time.
     */
    suspend fun setAppLockTimeoutWithTimestamp(minutes: Int) {
        context.dataStore.edit { preferences ->
            preferences[PreferencesKeys.APP_LOCK_TIMEOUT_MINUTES] = minutes
            preferences[PreferencesKeys.LAST_AUTH_TIMESTAMP] = System.currentTimeMillis()
        }
    }

    suspend fun getAppLockTimeoutMinutes(): Int {
        return context.dataStore.data
            .map { preferences -> preferences[PreferencesKeys.APP_LOCK_TIMEOUT_MINUTES] ?: 1 }
            .first()
    }

    suspend fun setLastAuthTimestamp(timestamp: Long) {
        context.dataStore.edit { preferences ->
            preferences[PreferencesKeys.LAST_AUTH_TIMESTAMP] = timestamp
        }
    }

    suspend fun getLastAuthTimestamp(): Long {
        return context.dataStore.data
            .map { preferences -> preferences[PreferencesKeys.LAST_AUTH_TIMESTAMP] ?: 0L }
            .first()
    }

    fun getLastAuthTimestampFlow(): Flow<Long> = context.dataStore.data
        .map { preferences ->
            preferences[PreferencesKeys.LAST_AUTH_TIMESTAMP] ?: 0L
        }

    // Feature discovery - Full resync hint
    val hasUsedFullResync: Flow<Boolean> = context.dataStore.data
        .map { preferences ->
            preferences[PreferencesKeys.HAS_USED_FULL_RESYNC] ?: false
        }

    suspend fun markFullResyncUsed() {
        context.dataStore.edit { preferences ->
            preferences[PreferencesKeys.HAS_USED_FULL_RESYNC] = true
        }
    }

    // What's New feature
    suspend fun getLastSeenAppVersion(): String? {
        return context.dataStore.data
            .map { preferences -> preferences[PreferencesKeys.LAST_SEEN_APP_VERSION] }
            .first()
    }

    suspend fun setLastSeenAppVersion(version: String) {
        context.dataStore.edit { preferences ->
            preferences[PreferencesKeys.LAST_SEEN_APP_VERSION] = version
        }
    }

    // End-of-day review prompt
    suspend fun getLastDailyReviewPromptDate(): String? {
        return context.dataStore.data
            .map { preferences -> preferences[PreferencesKeys.LAST_DAILY_REVIEW_PROMPT_DATE] }
            .first()
    }

    suspend fun setLastDailyReviewPromptDate(date: String) {
        context.dataStore.edit { preferences ->
            preferences[PreferencesKeys.LAST_DAILY_REVIEW_PROMPT_DATE] = date
        }
    }

    // Unified Currency Mode
    suspend fun setUnifiedCurrencyMode(enabled: Boolean) {
        context.dataStore.edit { preferences ->
            preferences[PreferencesKeys.UNIFIED_CURRENCY_MODE] = enabled
        }
    }

    suspend fun setDisplayCurrency(currency: String) {
        context.dataStore.edit { preferences ->
            preferences[PreferencesKeys.DISPLAY_CURRENCY] = currency
        }
    }

    // Budget Groups Migration
    val hasMigratedToBudgetGroups: Flow<Boolean> = context.dataStore.data
        .map { preferences ->
            preferences[PreferencesKeys.HAS_MIGRATED_TO_BUDGET_GROUPS] ?: false
        }

    suspend fun setHasMigratedToBudgetGroups(migrated: Boolean) {
        context.dataStore.edit { preferences ->
            preferences[PreferencesKeys.HAS_MIGRATED_TO_BUDGET_GROUPS] = migrated
        }
    }

    // Monthly Budget
    val monthlyBudgetLimit: Flow<java.math.BigDecimal?> = context.dataStore.data
        .map { preferences ->
            preferences[PreferencesKeys.MONTHLY_BUDGET_LIMIT]?.let { java.math.BigDecimal(it) }
        }

    suspend fun updateMonthlyBudgetLimit(amount: java.math.BigDecimal?) {
        context.dataStore.edit { preferences ->
            if (amount == null) {
                preferences.remove(PreferencesKeys.MONTHLY_BUDGET_LIMIT)
            } else {
                preferences[PreferencesKeys.MONTHLY_BUDGET_LIMIT] = amount.toPlainString()
            }
        }
    }

    suspend fun updateBaseCurrency(currency: String) {
        context.dataStore.edit { preferences ->
            preferences[PreferencesKeys.BASE_CURRENCY] = currency
        }
    }

    // Balance Visibility
    val isBalanceHidden: Flow<Boolean> = context.dataStore.data
        .map { preferences ->
            preferences[PreferencesKeys.BALANCE_HIDDEN] ?: false
        }

    suspend fun setBalanceHidden(hidden: Boolean) {
        context.dataStore.edit { preferences ->
            preferences[PreferencesKeys.BALANCE_HIDDEN] = hidden
        }
    }

    // Selected Profile
    val selectedProfileId: Flow<Long?> = context.dataStore.data
        .map { preferences -> preferences[PreferencesKeys.SELECTED_PROFILE_ID] }

    suspend fun updateSelectedProfileId(profileId: Long?) {
        context.dataStore.edit { preferences ->
            if (profileId == null) {
                preferences.remove(PreferencesKeys.SELECTED_PROFILE_ID)
            } else {
                preferences[PreferencesKeys.SELECTED_PROFILE_ID] = profileId
            }
        }
    }

    // Blur Effects
    val blurEffectsEnabled: Flow<Boolean> = context.dataStore.data
        .map { preferences ->
            preferences[PreferencesKeys.BLUR_EFFECTS_ENABLED] ?: true
        }

    suspend fun updateBlurEffectsEnabled(enabled: Boolean) {
        context.dataStore.edit { preferences ->
            preferences[PreferencesKeys.BLUR_EFFECTS_ENABLED] = enabled
        }
    }

    // Navigation Bar Style
    suspend fun updateNavBarStyle(style: NavBarStyle) {
        context.dataStore.edit { preferences ->
            preferences[PreferencesKeys.NAV_BAR_STYLE] = style.name
        }
    }

    // Analytics Chart Type
    suspend fun saveAnalyticsChartType(chartType: String) {
        context.dataStore.edit { preferences ->
            preferences[PreferencesKeys.ANALYTICS_CHART_TYPE] = chartType
        }
    }

    fun getAnalyticsChartType(): Flow<String?> = context.dataStore.data
        .map { preferences -> preferences[PreferencesKeys.ANALYTICS_CHART_TYPE] }

    /**
     * Persists the analytics custom range. When [endsNow] is true the window is open-ended:
     * [endEpochDay] is stored as today's fallback but the end keeps moving to the current day.
     */
    suspend fun saveAnalyticsPeriod(
        period: String,
        startEpochDay: Long?,
        endEpochDay: Long?,
        endsNow: Boolean = false,
    ) {
        context.dataStore.edit { preferences ->
            preferences[PreferencesKeys.ANALYTICS_SELECTED_PERIOD] = period
            if (startEpochDay != null && endEpochDay != null) {
                preferences[PreferencesKeys.ANALYTICS_CUSTOM_RANGE_START] = startEpochDay
                preferences[PreferencesKeys.ANALYTICS_CUSTOM_RANGE_END] = endEpochDay
                if (endsNow) {
                    preferences[PreferencesKeys.ANALYTICS_CUSTOM_RANGE_ENDS_NOW] = true
                } else {
                    preferences.remove(PreferencesKeys.ANALYTICS_CUSTOM_RANGE_ENDS_NOW)
                }
            } else {
                preferences.remove(PreferencesKeys.ANALYTICS_CUSTOM_RANGE_START)
                preferences.remove(PreferencesKeys.ANALYTICS_CUSTOM_RANGE_END)
                preferences.remove(PreferencesKeys.ANALYTICS_CUSTOM_RANGE_ENDS_NOW)
            }
        }
    }

    fun getAnalyticsPeriod(): Flow<Pair<String?, AnalyticsCustomRange?>> = context.dataStore.data
        .map { preferences ->
            val start = preferences[PreferencesKeys.ANALYTICS_CUSTOM_RANGE_START]
            val end = preferences[PreferencesKeys.ANALYTICS_CUSTOM_RANGE_END]
            val endsNow = preferences[PreferencesKeys.ANALYTICS_CUSTOM_RANGE_ENDS_NOW] ?: false
            val range = if (start != null && end != null) {
                AnalyticsCustomRange(start, end, endsNow)
            } else {
                null
            }
            preferences[PreferencesKeys.ANALYTICS_SELECTED_PERIOD] to range
        }

    suspend fun saveSavingsRateWindowMonths(months: Int) {
        context.dataStore.edit { preferences ->
            preferences[PreferencesKeys.SAVINGS_RATE_WINDOW_MONTHS] = months
        }
    }

    suspend fun saveSavingsRateCustomMonths(months: Int) {
        context.dataStore.edit { preferences ->
            preferences[PreferencesKeys.SAVINGS_RATE_CUSTOM_MONTHS] = months
        }
    }

    fun getSavingsRateCustomMonths(): Flow<Int?> = context.dataStore.data
        .map { preferences -> preferences[PreferencesKeys.SAVINGS_RATE_CUSTOM_MONTHS] }

    /** Persists a date-picked window; a null [end] means "Now". Pass a null [start] to clear it. */
    suspend fun saveSavingsRateRange(start: String?, end: String?) {
        context.dataStore.edit { preferences ->
            if (start == null) {
                preferences.remove(PreferencesKeys.SAVINGS_RATE_RANGE_START)
                preferences.remove(PreferencesKeys.SAVINGS_RATE_RANGE_END)
            } else {
                preferences[PreferencesKeys.SAVINGS_RATE_RANGE_START] = start
                if (end == null) preferences.remove(PreferencesKeys.SAVINGS_RATE_RANGE_END)
                else preferences[PreferencesKeys.SAVINGS_RATE_RANGE_END] = end
            }
        }
    }

    fun getSavingsRateRange(): Flow<Pair<String, String?>?> = context.dataStore.data
        .map { preferences ->
            preferences[PreferencesKeys.SAVINGS_RATE_RANGE_START]?.let { it to preferences[PreferencesKeys.SAVINGS_RATE_RANGE_END] }
        }

    fun getSavingsRateWindowMonths(): Flow<Int?> = context.dataStore.data
        .map { preferences -> preferences[PreferencesKeys.SAVINGS_RATE_WINDOW_MONTHS] }

    suspend fun saveSavingsProjectionHorizon(months: Int) {
        context.dataStore.edit { preferences ->
            preferences[PreferencesKeys.SAVINGS_RATE_PROJECTION_HORIZON] = months
        }
    }

    fun getSavingsProjectionHorizon(): Flow<Int?> = context.dataStore.data
        .map { preferences -> preferences[PreferencesKeys.SAVINGS_RATE_PROJECTION_HORIZON] }

    /** Target share of income the user wants to keep, as a whole percent. */
    suspend fun saveSavingsGoalPercent(percent: Int) {
        context.dataStore.edit { preferences ->
            preferences[PreferencesKeys.SAVINGS_GOAL_PERCENT] = percent
        }
    }

    fun getSavingsGoalPercent(): Flow<Int?> = context.dataStore.data
        .map { preferences -> preferences[PreferencesKeys.SAVINGS_GOAL_PERCENT] }

    /** Last month of the goal period, stored as an ISO year-month. */
    suspend fun saveSavingsGoalEndMonth(month: String) {
        context.dataStore.edit { preferences ->
            preferences[PreferencesKeys.SAVINGS_GOAL_END_MONTH] = month
        }
    }

    fun getSavingsGoalEndMonth(): Flow<String?> = context.dataStore.data
        .map { preferences -> preferences[PreferencesKeys.SAVINGS_GOAL_END_MONTH] }

    /**
     * Every savings goal plus the active one. Older installs have only the single
     * percent goal, so it becomes the default entry until the user adds more.
     */
    fun getSavingsGoals(): Flow<SavingsGoals> = context.dataStore.data
        .map { preferences ->
            val fallback = defaultSavingsGoal(
                percent = (preferences[PreferencesKeys.SAVINGS_GOAL_PERCENT] ?: 70)
                    .coerceIn(0, 100),
                endMonth = preferences[PreferencesKeys.SAVINGS_GOAL_END_MONTH]
                    ?.let { runCatching { java.time.YearMonth.parse(it) }.getOrNull() }
                    ?: com.spendly.tracker.ui.screens.savings.defaultSavingsGoalEndMonth(),
            )
            normalizeSavingsGoals(
                goals = decodeSavingsGoals(preferences[PreferencesKeys.SAVINGS_GOALS]),
                activeGoalId = preferences[PreferencesKeys.SAVINGS_ACTIVE_GOAL_ID],
                fallback = fallback,
            )
        }

    suspend fun saveSavingsGoals(goals: SavingsGoals) {
        val normalized = normalizeSavingsGoals(goals.goals, goals.activeGoalId)
        context.dataStore.edit { preferences ->
            preferences[PreferencesKeys.SAVINGS_GOALS] = encodeSavingsGoals(normalized.goals)
            normalized.activeGoalId?.let {
                preferences[PreferencesKeys.SAVINGS_ACTIVE_GOAL_ID] = it
            }
            normalized.activeGoal?.let { active ->
                preferences[PreferencesKeys.SAVINGS_GOAL_PERCENT] = active.normalizedPercent
                preferences[PreferencesKeys.SAVINGS_GOAL_END_MONTH] = active.endMonth.toString()
            }
        }
    }

    /** Highest milestone already celebrated in the app; avoids repeat dialogs. */
    fun getSavingsGoalLastCelebrated(): Flow<Int> = context.dataStore.data
        .map { preferences -> preferences[PreferencesKeys.SAVINGS_GOAL_LAST_CELEBRATED] ?: 0 }

    suspend fun saveSavingsGoalLastCelebrated(milestone: Int) {
        context.dataStore.edit { preferences ->
            preferences[PreferencesKeys.SAVINGS_GOAL_LAST_CELEBRATED] = milestone
        }
    }

    /** Until this timestamp, pace alerts stay quiet after the user taps "Snooze". */
    fun getSavingsNotificationSnoozeUntil(): Flow<Long> = context.dataStore.data
        .map { preferences -> preferences[PreferencesKeys.SAVINGS_NOTIFICATION_SNOOZE_UNTIL] ?: 0L }

    suspend fun saveSavingsNotificationSnoozeUntil(timestampMillis: Long) {
        context.dataStore.edit { preferences ->
            preferences[PreferencesKeys.SAVINGS_NOTIFICATION_SNOOZE_UNTIL] = timestampMillis
        }
    }

    /** Whether the savings-goal reminder notification is enabled. */
    suspend fun saveSavingsGoalReminderEnabled(enabled: Boolean) {
        context.dataStore.edit { preferences ->
            preferences[PreferencesKeys.SAVINGS_GOAL_REMINDER_ENABLED] = enabled
        }
    }

    fun getSavingsGoalReminderEnabled(): Flow<Boolean> = context.dataStore.data
        .map { preferences -> preferences[PreferencesKeys.SAVINGS_GOAL_REMINDER_ENABLED] ?: false }

    /** Preferred ISO days-of-week (Monday = 1) for the savings-goal reminder; never empty. */
    suspend fun saveSavingsGoalReminderDays(daysOfWeek: Set<Int>) {
        val normalized = daysOfWeek
            .filter { it in 1..7 }
            .toSortedSet()
            .ifEmpty { sortedSetOf(1) }
        context.dataStore.edit { preferences ->
            preferences[PreferencesKeys.SAVINGS_GOAL_REMINDER_DAYS] = normalized.joinToString(",")
        }
    }

    fun getSavingsGoalReminderDays(): Flow<Set<Int>> = context.dataStore.data
        .map { preferences -> preferences.savingsGoalReminderDays() }

    /** Reads the multi-day preference, migrating the older single-day value when needed. */
    private fun Preferences.savingsGoalReminderDays(): Set<Int> {
        val stored = this[PreferencesKeys.SAVINGS_GOAL_REMINDER_DAYS]
            ?.split(',')
            ?.mapNotNull { it.trim().toIntOrNull() }
            ?.filter { it in 1..7 }
            ?.toSet()
            .orEmpty()
        if (stored.isNotEmpty()) return stored
        val legacyDay = (this[PreferencesKeys.SAVINGS_GOAL_REMINDER_DAY] ?: 1).coerceIn(1, 7)
        return setOf(legacyDay)
    }

    /** Preferred hour (0–23) for the savings-goal reminder. */
    suspend fun saveSavingsGoalReminderHour(hour: Int) {
        context.dataStore.edit { preferences ->
            preferences[PreferencesKeys.SAVINGS_GOAL_REMINDER_HOUR] = hour.coerceIn(0, 23)
        }
    }

    fun getSavingsGoalReminderHour(): Flow<Int> = context.dataStore.data
        .map { preferences ->
            (preferences[PreferencesKeys.SAVINGS_GOAL_REMINDER_HOUR] ?: 9).coerceIn(0, 23)
        }

    /** Cooldown and de-duplication state for pace, milestone and deadline alerts. */
    suspend fun getSavingsPaceAlertState(): SavingsPaceAlertState {
        val preferences = context.dataStore.data.first()
        return SavingsPaceAlertState(
            lastAlertAtMillis = preferences[PreferencesKeys.SAVINGS_PACE_LAST_ALERT_AT] ?: 0L,
            lastMilestone = preferences[PreferencesKeys.SAVINGS_PACE_LAST_MILESTONE] ?: 0,
            deadlineNotifiedMonth = preferences[PreferencesKeys.SAVINGS_PACE_DEADLINE_NOTIFIED_MONTH],
        )
    }

    suspend fun saveSavingsPaceAlertState(state: SavingsPaceAlertState) {
        context.dataStore.edit { preferences ->
            preferences[PreferencesKeys.SAVINGS_PACE_LAST_ALERT_AT] = state.lastAlertAtMillis
            preferences[PreferencesKeys.SAVINGS_PACE_LAST_MILESTONE] = state.lastMilestone
            if (state.deadlineNotifiedMonth != null) {
                preferences[PreferencesKeys.SAVINGS_PACE_DEADLINE_NOTIFIED_MONTH] =
                    state.deadlineNotifiedMonth
            }
        }
    }

    val compactAnalyticsCardsEnabled: Flow<Boolean> = context.dataStore.data
        .map { preferences ->
            preferences[PreferencesKeys.COMPACT_ANALYTICS_CARDS] ?: true
        }

    suspend fun setCompactAnalyticsCardsEnabled(enabled: Boolean) {
        context.dataStore.edit { preferences ->
            preferences[PreferencesKeys.COMPACT_ANALYTICS_CARDS] = enabled
        }
    }

    val autoLinkRefundsEnabled: Flow<Boolean> = context.dataStore.data
        .map { preferences ->
            preferences[PreferencesKeys.AUTO_LINK_REFUNDS] ?: true
        }

    suspend fun setAutoLinkRefundsEnabled(enabled: Boolean) {
        context.dataStore.edit { preferences ->
            preferences[PreferencesKeys.AUTO_LINK_REFUNDS] = enabled
        }
    }

    // Replace UPI VPAs with matching contact names at display time.
    // Off by default — turning on prompts for READ_CONTACTS.
    val useContactsForVpa: Flow<Boolean> = context.dataStore.data
        .map { preferences ->
            preferences[PreferencesKeys.USE_CONTACTS_FOR_VPA] ?: false
        }

    suspend fun setUseContactsForVpa(enabled: Boolean) {
        context.dataStore.edit { preferences ->
            preferences[PreferencesKeys.USE_CONTACTS_FOR_VPA] = enabled
        }
    }

    // Cover Style
    suspend fun updateCoverStyle(style: CoverStyle) {
        context.dataStore.edit { preferences ->
            preferences[PreferencesKeys.COVER_STYLE] = style.name
        }
    }

    // Profile & Onboarding
    suspend fun updateUserName(name: String) {
        context.dataStore.edit { preferences ->
            preferences[PreferencesKeys.USER_NAME] = name
        }
    }

    suspend fun updateProfileImageUri(uri: String?) {
        context.dataStore.edit { preferences ->
            if (uri == null) {
                preferences.remove(PreferencesKeys.PROFILE_IMAGE_URI)
            } else {
                preferences[PreferencesKeys.PROFILE_IMAGE_URI] = uri
            }
        }
    }

    suspend fun updateProfileBackgroundColor(color: Int) {
        context.dataStore.edit { preferences ->
            preferences[PreferencesKeys.PROFILE_BACKGROUND_COLOR] = color
        }
    }

    suspend fun updateHasCompletedOnboarding(completed: Boolean) {
        context.dataStore.edit { preferences ->
            preferences[PreferencesKeys.HAS_COMPLETED_ONBOARDING] = completed
        }
    }

    suspend fun updateMainAccountKey(accountKey: String?) {
        context.dataStore.edit { preferences ->
            if (accountKey == null) {
                preferences.remove(PreferencesKeys.MAIN_ACCOUNT_KEY)
            } else {
                preferences[PreferencesKeys.MAIN_ACCOUNT_KEY] = accountKey
            }
        }
    }

    // Salary day: 0 means "Last day of month" (see DateRangeUtils.LAST_DAY_SENTINEL),
    // otherwise 1..31. Default 1 = calendar month start.
    val monthStartDay: Flow<Int> = context.dataStore.data
        .map { preferences ->
            preferences[PreferencesKeys.MONTH_START_DAY] ?: 1
        }

    suspend fun updateMonthStartDay(day: Int) {
        context.dataStore.edit { preferences ->
            preferences[PreferencesKeys.MONTH_START_DAY] = day.coerceIn(0, 31)
        }
    }

    // Whether to use financial (pay period) month boundaries instead of calendar month (default: true)
    val useFinancialMonth: Flow<Boolean> = context.dataStore.data
        .map { preferences ->
            preferences[PreferencesKeys.USE_FINANCIAL_MONTH] ?: true
        }

    suspend fun updateUseFinancialMonth(useFinancial: Boolean) {
        context.dataStore.edit { preferences ->
            preferences[PreferencesKeys.USE_FINANCIAL_MONTH] = useFinancial
        }
    }

    /**
     * When true (and [useFinancialMonth] is on), the budget period uses a recurring
     * [budgetPeriodEndDay] instead of ending the day before the next period start.
     */
    val useFixedBudgetPeriodEnd: Flow<Boolean> = context.dataStore.data
        .map { preferences ->
            preferences[PreferencesKeys.USE_FIXED_BUDGET_PERIOD_END] ?: false
        }

    suspend fun setUseFixedBudgetPeriodEnd(useFixed: Boolean) {
        context.dataStore.edit { preferences ->
            preferences[PreferencesKeys.USE_FIXED_BUDGET_PERIOD_END] = useFixed
        }
    }

    /**
     * Day-of-month for the end of a fixed pay-month window (1–31 or [DateRangeUtils.LAST_DAY_SENTINEL]).
     * Only used when [useFixedBudgetPeriodEnd] is true.
     */
    val budgetPeriodEndDay: Flow<Int> = context.dataStore.data
        .map { preferences ->
            preferences[PreferencesKeys.BUDGET_PERIOD_END_DAY] ?: 31
        }

    suspend fun updateBudgetPeriodEndDay(day: Int) {
        context.dataStore.edit { preferences ->
            preferences[PreferencesKeys.BUDGET_PERIOD_END_DAY] = day.coerceIn(0, 31)
        }
    }

    /**
     * How the salary day behaves when it lands on a weekend:
     * prepone to the nearest preceding weekday, postpone to the next, or keep the
     * literal day. Defaults to [DateRangeUtils.SalaryDayAdjustment.EXACT] so existing
     * installations keep their current boundaries until they opt in.
     */
    val salaryDayAdjustment: Flow<DateRangeUtils.SalaryDayAdjustment> = context.dataStore.data
        .map { preferences ->
            runCatching {
                DateRangeUtils.SalaryDayAdjustment.valueOf(
                    preferences[PreferencesKeys.SALARY_DAY_ADJUSTMENT]
                        ?: DateRangeUtils.SalaryDayAdjustment.EXACT.name
                )
            }.getOrDefault(DateRangeUtils.SalaryDayAdjustment.EXACT)
        }

    suspend fun updateSalaryDayAdjustment(adjustment: DateRangeUtils.SalaryDayAdjustment) {
        context.dataStore.edit { preferences ->
            preferences[PreferencesKeys.SALARY_DAY_ADJUSTMENT] = adjustment.name
        }
    }

    /**
     * Atomically applies recurring pay-month DOM anchors and enables fixed end + financial month.
     * Avoids multiple [edit] calls racing each other and the UI.
     */
    suspend fun applyFixedPayMonthDom(startDayOfMonth: Int, endDayOfMonth: Int) {
        context.dataStore.edit { preferences ->
            preferences[PreferencesKeys.MONTH_START_DAY] = startDayOfMonth.coerceIn(0, 31)
            preferences[PreferencesKeys.BUDGET_PERIOD_END_DAY] = endDayOfMonth.coerceIn(0, 31)
            preferences[PreferencesKeys.USE_FIXED_BUDGET_PERIOD_END] = true
            preferences[PreferencesKeys.USE_FINANCIAL_MONTH] = true
        }
    }


    /**
     * Dismissed pay-period suggestions, stored as a "|"-joined set of
     * "YYYY-MM:dayOfMonth" tokens so users aren't re-pestered after declining.
     */
    val dismissedSalarySuggestions: Flow<Set<String>> = context.dataStore.data
        .map { preferences ->
            preferences[PreferencesKeys.DISMISSED_SALARY_SUGGESTIONS]
                ?.split('|')
                ?.filter { it.isNotBlank() }
                ?.toSet()
                ?: emptySet()
        }

    suspend fun dismissSalarySuggestion(token: String) {
        context.dataStore.edit { preferences ->
            val current = preferences[PreferencesKeys.DISMISSED_SALARY_SUGGESTIONS]
                ?.split('|')
                ?.filter { it.isNotBlank() }
                ?.toMutableSet()
                ?: mutableSetOf()
            current.add(token)
            preferences[PreferencesKeys.DISMISSED_SALARY_SUGGESTIONS] = current.joinToString("|")
        }
    }

    /** Bulk-replace the full set of dismissed salary suggestion tokens (used during backup restore). */
    suspend fun setDismissedSalarySuggestions(tokens: Set<String>) {
        context.dataStore.edit { preferences ->
            preferences[PreferencesKeys.DISMISSED_SALARY_SUGGESTIONS] =
                tokens.filter { it.isNotBlank() }.joinToString("|")
        }
    }

    /** Map of insightId -> "up"/"down", recording the user's helpful/not-helpful feedback. */
    val insightFeedback: Flow<Map<String, String>> = context.dataStore.data
        .map { preferences ->
            preferences[PreferencesKeys.INSIGHT_FEEDBACK]
                ?.split('|')
                ?.filter { it.isNotBlank() }
                ?.mapNotNull { entry ->
                    val parts = entry.split(':', limit = 2)
                    if (parts.size == 2) parts[0] to parts[1] else null
                }
                ?.toMap()
                ?: emptyMap()
        }

    suspend fun setInsightFeedback(insightId: String, helpful: Boolean) {
        context.dataStore.edit { preferences ->
            val current = preferences[PreferencesKeys.INSIGHT_FEEDBACK]
                ?.split('|')
                ?.filter { it.isNotBlank() }
                ?.mapNotNull { entry ->
                    val parts = entry.split(':', limit = 2)
                    if (parts.size == 2) parts[0] to parts[1] else null
                }
                ?.toMap()
                ?.toMutableMap()
                ?: mutableMapOf()
            current[insightId] = if (helpful) "up" else "down"
            preferences[PreferencesKeys.INSIGHT_FEEDBACK] = current.entries.joinToString("|") { "${it.key}:${it.value}" }
        }
    }

}

/**
 * Persisted alert bookkeeping for the savings pace worker.
 *
 * [lastAlertAtMillis] drives the behind-pace cooldown, [lastMilestone] stops the same
 * milestone from being celebrated twice, and [deadlineNotifiedMonth] makes the
 * "deadline approaching" nudge fire once per goal period.
 */
data class SavingsPaceAlertState(
    val lastAlertAtMillis: Long = 0L,
    val lastMilestone: Int = 0,
    val deadlineNotifiedMonth: String? = null,
)

/**
 * Persisted analytics custom range.
 *
 * When [endsNow] is true the range is open-ended: [endEpochDay] is only a fallback and the
 * end is resolved to the current day each time, so the window keeps growing day by day.
 */
data class AnalyticsCustomRange(
    val startEpochDay: Long,
    val endEpochDay: Long,
    val endsNow: Boolean = false,
)

data class UserPreferences(
    val isDarkThemeEnabled: Boolean? = null, // null means follow system
    val isDynamicColorEnabled: Boolean = false, // Default to custom brand colors
    val themeStyle: ThemeStyle = ThemeStyle.DYNAMIC,
    val accentColor: AccentColor = AccentColor.SURFACE,
    val isAmoledMode: Boolean = false,
    val appFont: AppFont = AppFont.SYSTEM,
    val hasSkippedSmsPermission: Boolean = false,
    val isDeveloperModeEnabled: Boolean = false,
    val hasShownScanTutorial: Boolean = false,
    val smsScanMonths: Int = 3,
    val smsScanAllTime: Boolean = true,
    val baseCurrency: String = "INR",
    val unifiedCurrencyMode: Boolean = false,
    val displayCurrency: String = "INR",
    val blurEffectsEnabled: Boolean = true,
    val navBarStyle: NavBarStyle = NavBarStyle.FLOATING,
    val coverStyle: CoverStyle = CoverStyle.AURORA,
    val userName: String = "User",
    val profileImageUri: String? = null,
    val profileBackgroundColor: Int = 0,
    val hasCompletedOnboarding: Boolean = false,
    val mainAccountKey: String? = null,
    val selectedProfileId: Long? = null,
    val insightsDataWindowMonths: Int = 3
)

