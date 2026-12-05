# Spendly screen matrix

Inventory of 60 Compose source files in the current checkout (53 screens and 7 bottom sheets). The waves follow feature dependencies and the order users typically encounter the flows.

[Wave 1](#wave-1) · [Wave 2](#wave-2) · [Wave 3](#wave-3) · [Wave 4](#wave-4)

The listed states are verification targets. Some are already implemented, while others describe the expected behavior when a dependency fails or data is unavailable. Keep a single checklist per file, including the variants it renders. The audit checkbox refers to the design and interaction audit of the surface.

## Wave 1

App entry, Home, and daily transactions.

### MainScreen

[app/src/main/java/com/spendly/tracker/ui/MainScreen.kt](../app/src/main/java/com/spendly/tracker/ui/MainScreen.kt)

Child destination loading and empty content with navigation still available. No pending daily review or tutorial. Review prompt with only today’s items or only older items. Child screen owns its error and permission copy.

The emulator follow-up verified all four navigation labels at 200% font size and opened Home and Settings from the labeled bar.

- [ ] Audited
- [ ] Refactored
- [ ] Empty/All-States Verified
- [ ] Device Screenshot Checked

### OnBoardingScreen

[app/src/main/java/com/spendly/tracker/ui/screens/onboarding/OnBoardingScreen.kt](../app/src/main/java/com/spendly/tracker/ui/screens/onboarding/OnBoardingScreen.kt)

First launch with SMS access off. Permission denied or skipped with manual tracking available. Notification denied while SMS is allowed. Initial scan running, scan finished with zero transactions, and scan failure or interruption.

- [ ] Audited
- [ ] Refactored
- [ ] Empty/All-States Verified
- [ ] Device Screenshot Checked

### PermissionScreen

[app/src/main/java/com/spendly/tracker/ui/screens/PermissionScreen.kt](../app/src/main/java/com/spendly/tracker/ui/screens/PermissionScreen.kt)

SMS permission off on first request, denied after request, and permanently denied with a Settings recovery path. Confirm the granted handoff. Standalone source file has no registered destination in the current navigation graph.

- [ ] Audited
- [ ] Refactored
- [ ] Empty/All-States Verified
- [ ] Device Screenshot Checked

### AppLockScreen

[app/src/main/java/com/spendly/tracker/ui/screens/AppLockScreen.kt](../app/src/main/java/com/spendly/tracker/ui/screens/AppLockScreen.kt)

Locked before authentication. Authentication in progress, canceled, or failed. Biometrics or device credential unavailable. Verify the app-owned surface separately if Android blanks the system credential prompt.

- [ ] Audited
- [ ] Refactored
- [ ] Empty/All-States Verified
- [ ] Device Screenshot Checked

### HomeScreen

[app/src/main/java/com/spendly/tracker/presentation/home/HomeScreen.kt](../app/src/main/java/com/spendly/tracker/presentation/home/HomeScreen.kt)

Initial balance and feed loading. Onboarded Empty with SMS allowed. SMS Permission Off with manual entry available. A selected day or period with no activity. SMS scan running or failed.

Verified Home and the three sheets below on the Android emulator with the release build and synthetic data. Live checks covered a populated day, a day with no activity, and the SMS-off manual entry path. Light and dark previews covered the full state matrix, including simulated scan failure. The Home state tests also cover scan failure.

The accessibility follow-up checked the hero and sheet layouts at 200% font size, including navigation labels and the SMS-off manual-entry route. Sampled Home labels and dates measured at least 8.34:1 in light and dark mode. Quick Actions opened from the visible overflow, and the transaction detail menu exposed tracking and deletion actions.

- [x] Audited
- [x] Refactored
- [x] Empty/All-States Verified
- [x] Device Screenshot Checked

### HomeActionsSheet

[app/src/main/java/com/spendly/tracker/presentation/home/HomeActionsSheet.kt](../app/src/main/java/com/spendly/tracker/presentation/home/HomeActionsSheet.kt)

Refresh while a scan is running. SMS permission off when a scan is requested. Planned-spending action unavailable. If the scan cannot start or fails, verify feedback in Home.

- [x] Audited
- [x] Refactored
- [x] Empty/All-States Verified
- [x] Device Screenshot Checked

### HomeTileSheet

[app/src/main/java/com/spendly/tracker/presentation/home/HomeTileSheet.kt](../app/src/main/java/com/spendly/tracker/presentation/home/HomeTileSheet.kt)

Fresh defaults, all optional tiles hidden, and planned spending unavailable. Verify the fixed customization controls remain usable on an empty dashboard.

- [x] Audited
- [x] Refactored
- [x] Empty/All-States Verified
- [x] Device Screenshot Checked

### AvatarPickerSheet

[app/src/main/java/com/spendly/tracker/presentation/home/AvatarPickerSheet.kt](../app/src/main/java/com/spendly/tracker/presentation/home/AvatarPickerSheet.kt)

No custom avatar with initials selected. Missing display name or unresolved avatar selection falls back to initials.

- [x] Audited
- [x] Refactored
- [x] Empty/All-States Verified
- [x] Device Screenshot Checked

### TransactionsScreen

[app/src/main/java/com/spendly/tracker/presentation/transactions/TransactionsScreen.kt](../app/src/main/java/com/spendly/tracker/presentation/transactions/TransactionsScreen.kt)

Initial loading. Onboarded Empty. SMS Permission Off with manual records still available. No results after search, filter, category, merchant, or period selection. Limited SMS history and CSV export failure.

The emulator follow-up checked search and empty results with the software keyboard open at 200% font size.

- [ ] Audited
- [ ] Refactored
- [ ] Empty/All-States Verified
- [ ] Device Screenshot Checked

### TransactionDetailScreen

[app/src/main/java/com/spendly/tracker/presentation/transactions/TransactionDetailScreen.kt](../app/src/main/java/com/spendly/tracker/presentation/transactions/TransactionDetailScreen.kt)

Loading a transaction. Deleted or missing transaction. No SMS source, receipts, splits, or similar transactions. No eligible refund, goal, group, or prepaid link. Invalid amount and save failure.

The emulator follow-up verified the tracking and deletion actions in the visible overflow on a synthetic transaction.

- [ ] Audited
- [ ] Refactored
- [ ] Empty/All-States Verified
- [ ] Device Screenshot Checked

### AddScreen

[app/src/main/java/com/spendly/tracker/presentation/add/AddScreen.kt](../app/src/main/java/com/spendly/tracker/presentation/add/AddScreen.kt)

Blank Transaction, Subscription, and Prepaid forms. No existing account or categories loaded. Unrecognized SMS or shared text lacks a usable amount or merchant. Invalid required fields, saving, and save failure. Manual entry with SMS Permission Off.

The emulator follow-up opened all three entry tabs at 200% font size and verified that the currency code fits. The manual form opened with SMS permission off.

- [ ] Audited
- [ ] Refactored
- [ ] Empty/All-States Verified
- [ ] Device Screenshot Checked

### MerchantDetailScreen

[app/src/main/java/com/spendly/tracker/presentation/merchant/MerchantDetailScreen.kt](../app/src/main/java/com/spendly/tracker/presentation/merchant/MerchantDetailScreen.kt)

Loading a merchant. Unknown, renamed, or deleted merchant. No transactions in the selected period and too little history for the trend. Load failure stays distinguishable from an empty result.

- [ ] Audited
- [ ] Refactored
- [ ] Empty/All-States Verified
- [ ] Device Screenshot Checked

### SelfTransferReviewSheet

[app/src/main/java/com/spendly/tracker/presentation/transactions/SelfTransferReviewSheet.kt](../app/src/main/java/com/spendly/tracker/presentation/transactions/SelfTransferReviewSheet.kt)

No pending transfer or queue exhausted. Current transaction removed. Missing bank or account metadata. Verify the sheet dismisses cleanly when there is no current item.

- [ ] Audited
- [ ] Refactored
- [ ] Empty/All-States Verified
- [ ] Device Screenshot Checked

### MerchantRenameReviewSheet

[app/src/main/java/com/spendly/tracker/presentation/transactions/MerchantRenameReviewSheet.kt](../app/src/main/java/com/spendly/tracker/presentation/transactions/MerchantRenameReviewSheet.kt)

Zero matching candidates. End of queue or current transaction unavailable. Verify completion or dismissal without an empty review card.

- [ ] Audited
- [ ] Refactored
- [ ] Empty/All-States Verified
- [ ] Device Screenshot Checked

## Wave 2

Accounts, budgets, goals, and commitments.

### BudgetGroupsScreen

[app/src/main/java/com/spendly/tracker/presentation/budgetgroups/BudgetGroupsScreen.kt](../app/src/main/java/com/spendly/tracker/presentation/budgetgroups/BudgetGroupsScreen.kt)

Loading budgets. Onboarded Empty with smart defaults and custom budget entry points. Existing budget and zero spending in the selected period. No period history and budget setup or save failure.

- [ ] Audited
- [ ] Refactored
- [ ] Empty/All-States Verified
- [ ] Device Screenshot Checked

### BudgetGroupEditScreen

[app/src/main/java/com/spendly/tracker/presentation/budgetgroups/BudgetGroupEditScreen.kt](../app/src/main/java/com/spendly/tracker/presentation/budgetgroups/BudgetGroupEditScreen.kt)

Loading an existing budget. Blank creation form. No category limits, no remaining categories to add, invalid limit, saving, and save failure.

- [ ] Audited
- [ ] Refactored
- [ ] Empty/All-States Verified
- [ ] Device Screenshot Checked

### ManageAccountsScreen

[app/src/main/java/com/spendly/tracker/presentation/accounts/ManageAccountsScreen.kt](../app/src/main/java/com/spendly/tracker/presentation/accounts/ManageAccountsScreen.kt)

Onboarded Empty with Add Account available. Accounts present but all hidden, no linked cards, and no balance history. Loading or update failure stays distinct from an empty account list.

- [ ] Audited
- [ ] Refactored
- [ ] Empty/All-States Verified
- [ ] Device Screenshot Checked

### AddAccountScreen

[app/src/main/java/com/spendly/tracker/presentation/accounts/AddAccountScreen.kt](../app/src/main/java/com/spendly/tracker/presentation/accounts/AddAccountScreen.kt)

Blank form by account type. Missing name or balance, invalid balance or credit limit, duplicate account, saving, and save failure.

- [ ] Audited
- [ ] Refactored
- [ ] Empty/All-States Verified
- [ ] Device Screenshot Checked

### AccountDetailScreen

[app/src/main/java/com/spendly/tracker/presentation/accounts/AccountDetailScreen.kt](../app/src/main/java/com/spendly/tracker/presentation/accounts/AccountDetailScreen.kt)

Loading balance and transactions. Missing or removed account. No transactions in the selected period, no balance history, or insufficient chart data. Verify the registered detail in preview if there is no live entry point.

- [ ] Audited
- [ ] Refactored
- [ ] Empty/All-States Verified
- [ ] Device Screenshot Checked

### SubscriptionsScreen

[app/src/main/java/com/spendly/tracker/presentation/subscriptions/SubscriptionsScreen.kt](../app/src/main/java/com/spendly/tracker/presentation/subscriptions/SubscriptionsScreen.kt)

Loading. Onboarded Empty for All, Recurring, and Prepaid filters. Filter with no matches. No pending suggestions or new payment to review. Refresh or save failure. Prepaid Expenses also opens this file with the Prepaid filter.

- [ ] Audited
- [ ] Refactored
- [ ] Empty/All-States Verified
- [ ] Device Screenshot Checked

### PrepaidPlanScreen

[app/src/main/java/com/spendly/tracker/presentation/prepaid/PrepaidPlanScreen.kt](../app/src/main/java/com/spendly/tracker/presentation/prepaid/PrepaidPlanScreen.kt)

Loading a plan. Missing or removed plan. No eligible payment when linking or renewing, no payment search matches, invalid coverage dates, save in progress, and action failure.

- [ ] Audited
- [ ] Refactored
- [ ] Empty/All-States Verified
- [ ] Device Screenshot Checked

### TransactionGroupsScreen

[app/src/main/java/com/spendly/tracker/presentation/groups/TransactionGroupsScreen.kt](../app/src/main/java/com/spendly/tracker/presentation/groups/TransactionGroupsScreen.kt)

Loading. Onboarded Empty with Create Group available. Blank or invalid group name and creation failure.

- [ ] Audited
- [ ] Refactored
- [ ] Empty/All-States Verified
- [ ] Device Screenshot Checked

### TransactionGroupDetailScreen

[app/src/main/java/com/spendly/tracker/presentation/groups/TransactionGroupDetailScreen.kt](../app/src/main/java/com/spendly/tracker/presentation/groups/TransactionGroupDetailScreen.kt)

Loading. Deleted or unknown group. Group with zero linked transactions, no spending in the selected range, or no ungrouped transactions to add. Search with no matches and edit or link failure.

- [ ] Audited
- [ ] Refactored
- [ ] Empty/All-States Verified
- [ ] Device Screenshot Checked

### LoansScreen

[app/src/main/java/com/spendly/tracker/presentation/loans/LoansScreen.kt](../app/src/main/java/com/spendly/tracker/presentation/loans/LoansScreen.kt)

Loading. Onboarded Empty with no active, settled, or import-candidate records. Only settled records, or no candidates to import. Import action failure.

- [ ] Audited
- [ ] Refactored
- [ ] Empty/All-States Verified
- [ ] Device Screenshot Checked

### LoanDetailScreen

[app/src/main/java/com/spendly/tracker/presentation/loans/LoanDetailScreen.kt](../app/src/main/java/com/spendly/tracker/presentation/loans/LoanDetailScreen.kt)

Loading. Missing or deleted loan. No linked transactions or eligible payments, payment search with no matches, manual payment validation, and save or settle failure.

- [ ] Audited
- [ ] Refactored
- [ ] Empty/All-States Verified
- [ ] Device Screenshot Checked

### LoanAccountAnalyticsScreen

[app/src/main/java/com/spendly/tracker/presentation/loans/LoanAccountAnalyticsScreen.kt](../app/src/main/java/com/spendly/tracker/presentation/loans/LoanAccountAnalyticsScreen.kt)

Loading loan summaries. No linked accounts or no totals for Lent from, Borrowed into, and Settled. Show zero or unavailable data explicitly for each tab.

- [ ] Audited
- [ ] Refactored
- [ ] Empty/All-States Verified
- [ ] Device Screenshot Checked

### GoalsScreen

[app/src/main/java/com/spendly/tracker/presentation/goals/GoalsScreen.kt](../app/src/main/java/com/spendly/tracker/presentation/goals/GoalsScreen.kt)

Loading. Onboarded Empty with New Goal available. No active goals with archived goals present and empty archived section. Load failure stays distinct from zero goals.

- [ ] Audited
- [ ] Refactored
- [ ] Empty/All-States Verified
- [ ] Device Screenshot Checked

### GoalEditScreen

[app/src/main/java/com/spendly/tracker/presentation/goals/GoalEditScreen.kt](../app/src/main/java/com/spendly/tracker/presentation/goals/GoalEditScreen.kt)

Blank create form. Existing goal loading or missing. No categories for automatic tracking, invalid target or date, saving, and save failure.

- [ ] Audited
- [ ] Refactored
- [ ] Empty/All-States Verified
- [ ] Device Screenshot Checked

### GoalDetailScreen

[app/src/main/java/com/spendly/tracker/presentation/goals/GoalDetailScreen.kt](../app/src/main/java/com/spendly/tracker/presentation/goals/GoalDetailScreen.kt)

Loading. Missing or removed goal. Goal with zero contributions, missing linked contribution transaction, invalid deposit, and deposit failure.

- [ ] Audited
- [ ] Refactored
- [ ] Empty/All-States Verified
- [ ] Device Screenshot Checked

### PlannedPurchasesScreen

[app/src/main/java/com/spendly/tracker/ui/screens/savings/PlannedPurchasesScreen.kt](../app/src/main/java/com/spendly/tracker/ui/screens/savings/PlannedPurchasesScreen.kt)

Loading or load failure. Planner setup required. Configured with zero upcoming plans or no history. Insufficient income history for a forecast, funding shortfall, no matching expense to link, and save or link failure.

- [ ] Audited
- [ ] Refactored
- [ ] Empty/All-States Verified
- [ ] Device Screenshot Checked

## Wave 3

Analytics, insights, savings, and reports.

### AnalyticsScreen

[app/src/main/java/com/spendly/tracker/ui/screens/analytics/AnalyticsScreen.kt](../app/src/main/java/com/spendly/tracker/ui/screens/analytics/AnalyticsScreen.kt)

Loading the reporting period. Empty Overview and Spending for the selected period, zero recorded income, and zero investment records. Insufficient comparison or trend history and category or merchant sections with no results.

- [ ] Audited
- [ ] Refactored
- [ ] Empty/All-States Verified
- [ ] Device Screenshot Checked

### AnalyticsBreakdownScreen

[app/src/main/java/com/spendly/tracker/ui/screens/analytics/AnalyticsBreakdownScreen.kt](../app/src/main/java/com/spendly/tracker/ui/screens/analytics/AnalyticsBreakdownScreen.kt)

Loading a breakdown. Selected metric or period with no transactions, no payment source or account data, and insufficient chart data. Registered route. Verify through preview if the current Analytics UI offers no entry point.

- [ ] Audited
- [ ] Refactored
- [ ] Empty/All-States Verified
- [ ] Device Screenshot Checked

### CategoryAnalyticsScreen

[app/src/main/java/com/spendly/tracker/ui/screens/analytics/CategoryAnalyticsScreen.kt](../app/src/main/java/com/spendly/tracker/ui/screens/analytics/CategoryAnalyticsScreen.kt)

Loading the selected category and period. No matching transactions or merchants. Missing category or date range. Distinguish an unavailable summary from zero spending.

- [ ] Audited
- [ ] Refactored
- [ ] Empty/All-States Verified
- [ ] Device Screenshot Checked

### CreditCardAnalyticsScreen

[app/src/main/java/com/spendly/tracker/ui/screens/analytics/CreditCardAnalyticsScreen.kt](../app/src/main/java/com/spendly/tracker/ui/screens/analytics/CreditCardAnalyticsScreen.kt)

Loading. No credit cards, transactions, or lending records. Selected card, category, person, or billing cycle with no matches. Missing statement-day setup or unavailable billing dates.

- [ ] Audited
- [ ] Refactored
- [ ] Empty/All-States Verified
- [ ] Device Screenshot Checked

### BehavioralStatsScreen

[app/src/main/java/com/spendly/tracker/ui/screens/behavioral/BehavioralStatsScreen.kt](../app/src/main/java/com/spendly/tracker/ui/screens/behavioral/BehavioralStatsScreen.kt)

Loading. No spending in the selected period. Insufficient data for forecast or time patterns, no top merchants, and no results after period changes.

- [ ] Audited
- [ ] Refactored
- [ ] Empty/All-States Verified
- [ ] Device Screenshot Checked

### InsightsScreen

[app/src/main/java/com/spendly/tracker/ui/screens/insights/InsightsScreen.kt](../app/src/main/java/com/spendly/tracker/ui/screens/insights/InsightsScreen.kt)

Loading the current period. No insights this period or all-time. Custom range with no insights and insufficient data for a comparison. No categorization nudge when there is nothing to review.

- [ ] Audited
- [ ] Refactored
- [ ] Empty/All-States Verified
- [ ] Device Screenshot Checked

### InsightDetailScreen

[app/src/main/java/com/spendly/tracker/ui/screens/insights/InsightDetailScreen.kt](../app/src/main/java/com/spendly/tracker/ui/screens/insights/InsightDetailScreen.kt)

Loading. Insight no longer available in the selected period. No breakdown items or contributing transactions. Error on load or feedback submission where surfaced.

- [ ] Audited
- [ ] Refactored
- [ ] Empty/All-States Verified
- [ ] Device Screenshot Checked

### QuickCategorizeScreen

[app/src/main/java/com/spendly/tracker/ui/screens/insights/QuickCategorizeScreen.kt](../app/src/main/java/com/spendly/tracker/ui/screens/insights/QuickCategorizeScreen.kt)

Loading. No uncategorized transactions across All, Today, and Historical scopes. All caught up after the last item. No category or tag matches and categorization failure.

- [ ] Audited
- [ ] Refactored
- [ ] Empty/All-States Verified
- [ ] Device Screenshot Checked

### SavingsScreen

[app/src/main/java/com/spendly/tracker/ui/screens/savings/SavingsScreen.kt](../app/src/main/java/com/spendly/tracker/ui/screens/savings/SavingsScreen.kt)

Savings overview and trends without income or sufficient history. Goal overview, editor, and child pages while loading or when no active goal exists. Forecast and simulation unavailable without income. Empty history or contributions, reminders off, invalid target, and save failure.

- [ ] Audited
- [ ] Refactored
- [ ] Empty/All-States Verified
- [ ] Device Screenshot Checked

### MonthlyReportScreen

[app/src/main/java/com/spendly/tracker/presentation/report/MonthlyReportScreen.kt](../app/src/main/java/com/spendly/tracker/presentation/report/MonthlyReportScreen.kt)

Loading the report. No spending in the selected window. Filters exclude all transactions. Load failure with Retry. Comparison or export behind Plus, PDF writing, and PDF export failure.

- [ ] Audited
- [ ] Refactored
- [ ] Empty/All-States Verified
- [ ] Device Screenshot Checked

### ReportCashFlowScreen

[app/src/main/java/com/spendly/tracker/presentation/report/ReportCashFlowScreen.kt](../app/src/main/java/com/spendly/tracker/presentation/report/ReportCashFlowScreen.kt)

Waiting for the period or loading cash flow. No reportable cash flow for the selected period. No contributing transactions in a selected branch. Load failure with Retry.

- [ ] Audited
- [ ] Refactored
- [ ] Empty/All-States Verified
- [ ] Device Screenshot Checked

### ReportComparisonSheet

[app/src/main/java/com/spendly/tracker/presentation/report/ReportComparisonSheet.kt](../app/src/main/java/com/spendly/tracker/presentation/report/ReportComparisonSheet.kt)

Loading. No data in either period, data in only one period, and no category changes. Comparison load failure with Retry.

- [ ] Audited
- [ ] Refactored
- [ ] Empty/All-States Verified
- [ ] Device Screenshot Checked

## Wave 4

Settings, data access, and automation.

### SettingsScreen

[app/src/main/java/com/spendly/tracker/ui/screens/settings/SettingsScreen.kt](../app/src/main/java/com/spendly/tracker/ui/screens/settings/SettingsScreen.kt)

Contacts and notification access off or denied. App lock unavailable without a device authenticator. Connector disabled or missing an API key. No automatic backup to restore, import or export in progress, canceled picker, and backup failure.

- [ ] Audited
- [ ] Refactored
- [ ] Empty/All-States Verified
- [ ] Device Screenshot Checked

### AppearanceScreen

[app/src/main/java/com/spendly/tracker/ui/screens/settings/AppearanceScreen.kt](../app/src/main/java/com/spendly/tracker/ui/screens/settings/AppearanceScreen.kt)

Default appearance with no custom selections. Wallpaper-derived colors unavailable on older Android. Conditional accent and AMOLED controls absent for the selected mode. No dataset empty state for this preference screen.

- [ ] Audited
- [ ] Refactored
- [ ] Empty/All-States Verified
- [ ] Device Screenshot Checked

### PayPeriodSettingsScreen

[app/src/main/java/com/spendly/tracker/ui/screens/settings/PayPeriodSettingsScreen.kt](../app/src/main/java/com/spendly/tracker/ui/screens/settings/PayPeriodSettingsScreen.kt)

Default calendar month with no custom window. Missing or invalid custom dates and failed validation or save. No dataset empty state for the settings form.

- [ ] Audited
- [ ] Refactored
- [ ] Empty/All-States Verified
- [ ] Device Screenshot Checked

### ExchangeRatesScreen

[app/src/main/java/com/spendly/tracker/presentation/exchangerates/ExchangeRatesScreen.kt](../app/src/main/java/com/spendly/tracker/presentation/exchangerates/ExchangeRatesScreen.kt)

Loading rates. No exchange rates or multi-currency activity. Invalid custom rate, refresh failure or offline rates, and save failure.

- [ ] Audited
- [ ] Refactored
- [ ] Empty/All-States Verified
- [ ] Device Screenshot Checked

### CategoriesScreen

[app/src/main/java/com/spendly/tracker/presentation/categories/CategoriesScreen.kt](../app/src/main/java/com/spendly/tracker/presentation/categories/CategoriesScreen.kt)

No custom categories, empty expense or income section, and no eligible replacement when deleting a category. Invalid or duplicate category name and save or delete failure.

- [ ] Audited
- [ ] Refactored
- [ ] Empty/All-States Verified
- [ ] Device Screenshot Checked

### MerchantAliasesScreen

[app/src/main/java/com/spendly/tracker/ui/screens/settings/MerchantAliasesScreen.kt](../app/src/main/java/com/spendly/tracker/ui/screens/settings/MerchantAliasesScreen.kt)

Loading. No aliases saved, search with no matches, and no audit flags. Missing source or display value when editing, invalid or duplicate alias, and save failure.

- [ ] Audited
- [ ] Refactored
- [ ] Empty/All-States Verified
- [ ] Device Screenshot Checked

### UnrecognizedSmsScreen

[app/src/main/java/com/spendly/tracker/ui/screens/unrecognized/UnrecognizedSmsScreen.kt](../app/src/main/java/com/spendly/tracker/ui/screens/unrecognized/UnrecognizedSmsScreen.kt)

Loading the review queue. No unrecognized messages with SMS access on. SMS Permission Off. No items under Show Reported and no parser suggestions. Add, report, or delete failure where surfaced.

- [ ] Audited
- [ ] Refactored
- [ ] Empty/All-States Verified
- [ ] Device Screenshot Checked

### TeachMessageSheet

[app/src/main/java/com/spendly/tracker/ui/screens/unrecognized/TeachMessageSheet.kt](../app/src/main/java/com/spendly/tracker/ui/screens/unrecognized/TeachMessageSheet.kt)

No learned formats for this sender. Required example fields not marked, missing or invalid currency, and no valid message selection. Verify save failure feedback in the host if the sheet delegates it.

- [ ] Audited
- [ ] Refactored
- [ ] Empty/All-States Verified
- [ ] Device Screenshot Checked

### RulesScreen

[app/src/main/java/com/spendly/tracker/ui/screens/rules/RulesScreen.kt](../app/src/main/java/com/spendly/tracker/ui/screens/rules/RulesScreen.kt)

Loading rules. No active or custom rules, or automation disabled. Batch preview loading and zero matches. Apply in progress, partial failures, and batch error.

- [ ] Audited
- [ ] Refactored
- [ ] Empty/All-States Verified
- [ ] Device Screenshot Checked

### CreateRuleScreen

[app/src/main/java/com/spendly/tracker/ui/screens/rules/CreateRuleScreen.kt](../app/src/main/java/com/spendly/tracker/ui/screens/rules/CreateRuleScreen.kt)

Blank rule, missing required conditions or actions, invalid value, or missing source transaction for the prefilled flow. Saving and save failure.

- [ ] Audited
- [ ] Refactored
- [ ] Empty/All-States Verified
- [ ] Device Screenshot Checked

### QuickKeywordRulesScreen

[app/src/main/java/com/spendly/tracker/ui/screens/rules/QuickKeywordRulesScreen.kt](../app/src/main/java/com/spendly/tracker/ui/screens/rules/QuickKeywordRulesScreen.kt)

Loading. No keyword rules or no enabled rules. Batch preview with zero matches, apply in progress, partial failure, and apply or undo error.

- [ ] Audited
- [ ] Refactored
- [ ] Empty/All-States Verified
- [ ] Device Screenshot Checked

### EditQuickKeywordRuleScreen

[app/src/main/java/com/spendly/tracker/ui/screens/rules/EditQuickKeywordRuleScreen.kt](../app/src/main/java/com/spendly/tracker/ui/screens/rules/EditQuickKeywordRuleScreen.kt)

Blank keyword form, missing or invalid input, and an existing rule unavailable for edit. Dry run loading and zero matches. Save or apply progress and failure.

- [ ] Audited
- [ ] Refactored
- [ ] Empty/All-States Verified
- [ ] Device Screenshot Checked

### ImportStatementScreen

[app/src/main/java/com/spendly/tracker/presentation/statement/ImportStatementScreen.kt](../app/src/main/java/com/spendly/tracker/presentation/statement/ImportStatementScreen.kt)

No file selected or file picker canceled. Parsing or importing. Password required or rejected, missing required column mappings, unsupported or invalid file, preview with no importable rows or duplicates only, and import failure. Root route is registered. Verify via preview if the Settings action is unavailable.

- [ ] Audited
- [ ] Refactored
- [ ] Empty/All-States Verified
- [ ] Device Screenshot Checked

### SmsParserDebugScreen

[app/src/main/java/com/spendly/tracker/ui/screens/settings/SmsParserDebugScreen.kt](../app/src/main/java/com/spendly/tracker/ui/screens/settings/SmsParserDebugScreen.kt)

Blank sender or SMS body, no parser for the sender, parser found but message does not match, and parser error. Use synthetic SMS text.

- [ ] Audited
- [ ] Refactored
- [ ] Empty/All-States Verified
- [ ] Device Screenshot Checked

### ConnectorSettingsScreen

[app/src/main/java/com/spendly/tracker/ui/screens/connector/ConnectorSettingsScreen.kt](../app/src/main/java/com/spendly/tracker/ui/screens/connector/ConnectorSettingsScreen.kt)

Feature disabled in Settings. Enabled with no saved key, blank or invalid model or API key, key storage failure, and key cleared. Use simulated credentials for verification.

- [ ] Audited
- [ ] Refactored
- [ ] Empty/All-States Verified
- [ ] Device Screenshot Checked

### ConnectorAnalysisScreen

[app/src/main/java/com/spendly/tracker/ui/screens/connector/ConnectorAnalysisScreen.kt](../app/src/main/java/com/spendly/tracker/ui/screens/connector/ConnectorAnalysisScreen.kt)

Connector disabled or no API key. Selected window with zero transactions or insufficient comparison data. Building preview, analyzing, preparing a brief, and canceled save. Provider, network, or export error. Verify on-device summary when remote analysis is unavailable.

- [ ] Audited
- [ ] Refactored
- [ ] Empty/All-States Verified
- [ ] Device Screenshot Checked

### ChatScreen

[app/src/main/java/com/spendly/tracker/ui/screens/chat/ChatScreen.kt](../app/src/main/java/com/spendly/tracker/ui/screens/chat/ChatScreen.kt)

Model missing, download in progress or failed, empty conversation, generation in progress, and model or generation error. The feature flag is off and the route is still registered. Use a preview for verification if there is no live entry point.

- [ ] Audited
- [ ] Refactored
- [ ] Empty/All-States Verified
- [ ] Device Screenshot Checked

### FAQScreen

[app/src/main/java/com/spendly/tracker/ui/screens/settings/FAQScreen.kt](../app/src/main/java/com/spendly/tracker/ui/screens/settings/FAQScreen.kt)

Static content with sections initially collapsed and support handoff unavailable if the device has no handler. No dataset empty state. FAQ is registered. Verify via preview if there is no live entry point.

- [ ] Audited
- [ ] Refactored
- [ ] Empty/All-States Verified
- [ ] Device Screenshot Checked
