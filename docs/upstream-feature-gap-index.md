# Upstream → Spendly Feature Gap Index

> **Purpose:** index of features that landed in `sarim2000/pennywiseai-tracker`
> **after the Spendly fork**, and where Spendly stands on each. This is a
> research snapshot, not a port plan or a promise that every item should be
> copied. Re-check code before acting on any row.
>
> **For execution order, use [`upstream-port-todo.md`](upstream-port-todo.md).**
> It sorts the gaps by port safety and covers the parser-core batch in detail.

**Snapshot:** 2026-12-04
**Spendly:** `v2` @ `3ccb624c` (2026-11-15) **plus uncommitted working-tree changes** (analytics redesign, statement-import parsers, DB schema 68, CSV export). Spendly statuses below were checked against the working tree, not the commit alone.
**Upstream:** `upstream/main` @ `2b0ac33e` (2026-12-04)
**Fork point:** `bec02a50` (2026-04-30)
**Divergence:** 875 upstream commits · 2,070 files changed · ~+402k / −30k lines

Parser note: Spendly synced `parser-core` on 2026-10-23 (`fd269cca`, “v2.15.53 → v2.23.0”), which is why only **8 bank parsers** are behind rather than the full six months.

---

## How to read this

| Status | Meaning |
|---|---|
| ✅ Present | Equivalent behaviour exists in Spendly (may use a different implementation). |
| 🟡 Partial | Some of the feature exists; a specific upstream capability is missing. |
| ❌ Missing | No equivalent found in Spendly source. |
| ⏸ Gated off | Code exists but is disabled by a feature flag. |
| 🔀 Fork-specific | Spendly-only behaviour; do not overwrite while porting. |

**Method:** `git log <fork-point>..upstream/main` for the feature inventory; `git diff`/file inventory and targeted source search for Spendly’s state. Absence claims are based on code search, not runtime testing. A few rows marked “verify” need a second look before implementation.

**Refresh commands:**

```bash
# What upstream added since the fork
git log --no-merges --format='%h %ad %s' --date=short \
  $(git merge-base HEAD upstream/main)..upstream/main

# Files changed upstream since the fork
git diff --stat $(git merge-base HEAD upstream/main)..upstream/main | tail -1

# Only feature commits, no parser/i18n/web noise
git log --no-merges --format='%h %ad %s' --date=short \
  $(git merge-base HEAD upstream/main)..upstream/main \
  | grep -E ' feat' | grep -viE 'parser|i18n|web|store|screenshot|crowdin'
```

---

## TL;DR — suggested investigation order

| # | Gap | Why it matters | Effort | Upstream landed |
|---|---|---|---|---|
| 1 | **Privacy: hide amounts everywhere + shake to toggle** | Upstream made this a whole-app privacy control; Spendly only has an unused `balance_hidden` pref | M | 2026-11-03 (`b5c89c72`) |
| 2 | **Notification actions: “Not an expense”, more categories, Say-style layout** | High-frequency daily surface; Spendly has only 3 category buttons + delete | M | 2026-11-02 (`606949c2`) |
| 3 | **Home sections + drag-to-reorder** | Upstream Home is now user-composable; Spendly Home is a fixed list | M | 2026-11-18 (`fe321a06`) |
| 4 | **Analytics “Group by” + tag/account scoping** | Spendly has category/merchant cards, but no single group-by picker or tag analytics | M | 2026-10-20 (`76896298`) |
| 5 | **Transactions bulk selection + selected totals + floating toolbar** | Spendly only has “apply category to past” from a detail screen | M | 2026-05-31 → 2026-11-09 (`6866865a`, `01cdc5f8`, `1151`) |
| 6 | **Unsupported-bank suggestions + teach-a-message** | Turns unrecognized SMS into a learning loop; Spendly only reports them | M–L | 2026-10-27 (`7960ba92`), 2026-11-07 (`0ba72700`) |
| 7 | **Accounts: alias, low-balance, starting balance, discrepancy, merge** | Daily money correctness; Spendly has none of these five | M–XL | 2026-06 → 2026-09 |
| 8 | **Budgets: last working day, type-aware, budget history page** | Spendly has daily allowance and snapshots, but not these cycle/type features | M | 2026-06 → 2026-11 |
| 9 | **Subscriptions: mark paid, suggested bills, price-change flags, ENDED state** | Spendly detects subscriptions but barely manages them | M | 2026-06 → 2026-11 |
| 10 | **Loans: by-person netting, split bill + UPI QR, partial/overpayment** | Spendly has loans and settle, but not the social/split workflow | M–L | 2026-05 → 2026-11 |
| 11 | **Reviews + share card** | Week/cycle/year recap and a shareable card; no equivalent in Spendly | M | 2026-11-07 (`3a4c048e`) |
| 12 | **AI chat upgrades / AI access / webhooks** | Largest product surface, but needs a product decision because Spendly gates chat off and has a different connector | XL | 2026-07 → 2026-11 |

Low-effort quick wins not in the top 12: calculator keypad (`96f6b047`), quick-add tile/shortcut (`27b586f3`), duplicate transaction (`a7898b6f`), swipe-to-change-category (`94ecf009`), date/number format settings, custom SMS scan start date, rule duplicate/import/export, account alias.

---

## 1. Capture, parsing & SMS

| Feature | Upstream | Spendly | Notes |
|---|---|---|---|
| 8 missing bank parsers | `Barq`, `City Bank Bangladesh`, `ComBank (Sri Lanka)`, `Dubai First`, `IFIC Bangladesh`, `Mobily Pay`, `Orange Money Jordan`, `PhonePe Wallet` | ✅ | Ported 2026-11-25 with upstream tests and factory registration; catalogue regenerated to 176 banks / 26 countries. Dubai First notification package added to `BankNotificationConfig`. |
| 3 more parsers from the 2026-11-26 refresh | `Mashreq Egypt`, `Belarusbank`, `Standard Chartered Bangladesh` | ✅ | Ported 2026-11-27 from `b0a2ce43` with upstream tests; catalogue now 179 banks / 26 countries. Also ported the HDFC credit-card merchant fix (`58cbcf21`). |
| 3 more parsers from the 2026-12-04 refresh | `QNB` (Qatar), `Doha Bank` (Qatar), `Banque Misr` (Egypt) | ✅ | Ported 2026-12-04 from `2b0ac33e` with upstream tests; QAR added to the country map. Catalogue now 182 banks / 27 countries. |
| Parser fixes from the 2026-12-04 refresh | Canara compact IMPS/NEFT/RTGS credits + card-bill guard, HDFC Pixel Play UPI, CIB Egypt Arabic shapes, HSBC/SBI/ICICI non-transaction guards, whole-word OTP/ASBA | ✅ | Ported 2026-12-04 hunk-by-hunk; `parser-core:jvmTest` 2549 tests green and `app` compiles. Skipped the `bbd3c36c` 100-file refactor. |
| 19 post-sync fixes for existing bank parsers | Axis, SBI, ICICI, HDFC, Federal, Union, IDBI, Equitas, City Union, Slice, NSDL, Karnataka, Priorbank, Mellat, Arab Bank, Islamic International Arab Bank, plus the generic-reference digit rule | ✅ | Ported 2026-11-27; Priorbank replaced wholesale, the rest patched hunk-by-hunk. `parser-core:jvmTest` 2172 tests green and `app` compiles. |
| Generic extractor for unsupported banks (#994) | `parser-core/.../GenericTransactionExtractor.kt` (2026-10-27, `7960ba92`) | ✅ | Ported 2026-11-27; wired into the Unrecognized SMS screen 2026-11-28. A suggestion shows amount/merchant/type/confidence and opens Add prefilled; nothing saves without confirmation. |
| Teach-a-message / message templates (#279) | `MessageTemplate.kt` + `TeachMessageSheet` (2026-11-07, `0ba72700`) | ✅ | Ported 2026-11-27; `TaughtTemplatesStore`, `TaughtMessageBooker`, `TeachState` and a simplified Spendly-style sheet shipped 2026-11-28. Skipped: backup export/import, inbox picker, learned-sender pre-fill, notification action. |
| Auto-add a taught sender after three confirmations | `9a256a22` (2026-12-05) | ✅ | Ported 2026-12-05: per-sender opt-in switch in the teach sheet, one-time offer card after three confirmed messages, live-only booking through the normal save path. Same-text messages still wait for a manual Add. |
| Any-app notification suggestions (#994 step 4) | User picks any app; senders are learned (2026-10-30 `6758f607`) | 🟡 | Spendly’s `BankNotificationConfig` is a **hardcoded allowlist**; no user app picker/learning. |
| AI fallback for unknown bank SMS | `shared/.../AiSmsReading.kt`, iOS Foundation Models fallback | ❌ | Spendly shared module has no `AiSmsReading` or `ChatAssistant`. |
| Share text into Add Transaction | `ACTION_SEND` → prefilled draft | ✅ | `AndroidManifest.xml` handles `text/plain`; `AddTransaction.sharedText` exists. |
| Real-time SMS + bank-app notifications | SMS receiver + notification listener | ✅ | Both exist in Spendly. |
| Custom SMS scan start date | Exact date picker (2026-07-15, `9c102667`) | 🟡 | Spendly only has “all time” vs “last N months”. |
| SMS scan suggestions/history banner | Scan history + “didn’t find your bank” | 🟡 | Spendly has unrecognized-SMS screen and future-parsing prompt, not the full scan-result loop. |

**Port surface:** `parser-core/src/main/kotlin/com/spendly/parser/core/bank/`, `BankParserFactory.kt`, `receiver/SmsBroadcastReceiver.kt`, `receiver/BankNotificationConfig.kt`, `worker/OptimizedSmsReaderWorker.kt`, `data/preferences/`.

---

## 2. Transactions & tags

| Feature | Upstream | Spendly | Notes |
|---|---|---|---|
| Multi-tag support | `TagEntity` + cross-ref + analytics/filter (2026-07-15, `7b6161b7`) | 🟡 | Spendly stores tags as a comma string on `TransactionEntity`; add/search works, no tag management or tag group-by. |
| Bulk-edit selection mode | Selection + bulk actions toolbar (2026-05-31, `6866865a`) | ❌ | Spendly’s closest feature is “apply category to past transactions” from `TransactionDetailScreen`. |
| Selected-row totals | Totals card for selection (2026-08-09, `01cdc5f8`) | ❌ | No selection state at all. |
| Floating bulk-actions toolbar | M3 Expressive toolbar (2026-11-09, `1151`) | ❌ | Depends on selection mode. |
| Select all visible rows | 2026-11-07 (`1142`) | ❌ | Depends on selection mode. |
| Duplicate transaction as template | 2026-05-30 (`a7898b6f`) | ❌ | Only duplicate *detection* exists in analytics. |
| Swipe-left to change category | 2026-05-23 (`94ecf009`) | ❌ | Rows are tap-only. |
| Mark any two transactions as a transfer | Pair selection + wider auto-detect | 🟡 | Spendly has `SelfTransferReviewSheet` + `TransferKind` and `from/toAccount`; no select-two-and-mark. |
| Edit reference number | Add + detail (2026-06) | ❌ | `reference` column exists but Detail only displays it; no Add/Detail field to edit it (upstream has `updateTransactionReference`). |
| Inline category add from edit | 2026-06 | ❌ | Spendly requires leaving to Categories. |
| Exclude categories from list via checkboxes | 2026-06 | ❌ | Spendly filters by category but has no exclusion checkboxes. |
| Exclude individual transaction from analytics | 2026-10 (`#451`) | ✅ | Spendly’s `isExcludedFromTracking` is used across analytics/budgets and shows an “Excluded” tag. Different column name, same intent. |
| Splits on credit-card purchases | 2026-06 | 🟡 | Generic `SplitEditor` exists and no CC-specific block was found, but this path was not runtime-tested. |
| Refund to any expense category | 2026-06 | ✅ | “Link as refund” can search and pick any expense, so the refund nets against that category (`refund_of_transaction_id`). Different model from upstream, same outcome. |
| Bulk add selected to group | 2026-10 | ❌ | Groups exist; no bulk add. |
| Advanced search / tag filter | Wizard + tags | ✅ | `TransactionsSearchWizard` and `usedTags` exist. |
| CSV export | ✅ | ✅ | `ExportTransactionsDialog` exists. Upstream added Display Alias + Reference columns (2026-11-18 `857b5bb0`); minor gap. |

**Port surface:** `presentation/transactions/TransactionsScreen.kt`, `TransactionsViewModel.kt`, `TransactionDetailScreen.kt`, `ui/components/cards/TransactionItem.kt`, `data/database/entity/TransactionEntity.kt`, `data/database/dao/TransactionDao.kt`.

**Watch out:** Spendly’s transaction model has fork-specific fields (`prepaidExpenseId`, spending nature/flexibility/beneficiary/recurrence overrides, refund linking, manual-edit flags). Do not replace it with upstream’s entity wholesale.

---

## 3. Home

| Feature | Upstream | Spendly | Notes |
|---|---|---|---|
| Drag-and-drop reorder Home sections | 2026-11-18 (`fe321a06`) | ❌ | Spendly `HomeScreen.kt` is a fixed sequence (hero → week → 7-day chart → insights → goals/subscriptions → shortcuts). |
| Declarative section model | `presentation/home/HomeSections.kt` | ❌ | Upstream sections are composable bodies placed by the screen. |
| “This Month” cash-flow card with channel breakdown | 2026-05 (`#384`) | ❌ | Spendly has week snapshot + 7-day chart, no editorial cash-flow card. |
| Safe-to-spend + month-end forecast | `SafeToSpendCard.kt` | 🟡 | Spendly has `computeSafeToSpend` only inside the savings-goal plan/widget, not Home budget forecast. |
| Payday budget suggestion | 2026-11-02 (`#1071`) | ❌ | Derived from salary/payday detection. |
| Low-balance surfaced on Home carousel | 2026-11-07 (`#1099`) | ❌ | Depends on low-balance alerts (missing). |
| Groups rail on Home | 2026-10 | 🟡 | Spendly has `HomeShortcutsCard` with a group count, not a full group rail. |
| Count credit-card spend as expense toggle | 2026-06 | ❌ | Confirmed: no `count_credit_as_expense` preference or equivalent in Spendly; upstream uses it to pick `SPENDING` vs `EXPENSE` filters. |
| Pro discovery card | 2026-09 | 🔀/❌ | Settings opens a monthly report preview with an optional Spendly Plus upgrade. |

**Port surface:** `presentation/home/HomeScreen.kt`, `HomeViewModel.kt`, `HomeShortcutsCard.kt`, `ui/components/cards/`.

---

## 4. Analytics

| Feature | Upstream | Spendly | Notes |
|---|---|---|---|
| “Group by” picker: category / merchant / account / tag / weekday | 2026-10-20 (`76896298`) | 🟡 | Spendly has category breakdown, top merchants, account tiles, tag insights — but no unified group-by selector. |
| Account scoping + hidden accounts + profile filter | 2026-06 | 🟡 | Account breakdown exists; no account filter in Analytics. |
| Spending type filter | 2026-06 | ✅ | `TransactionTypeFilter` includes Expense/Credit/Income/Transfer/Investment/CC payment. |
| Exclude individual transaction | 2026-10 | ✅ | `isExcludedFromTracking`; rows show “Excluded”. |
| Category / merchant / account drill-downs | ✅ | ✅ | Spendly has extensive drill-down screens. |
| Tag analytics | 2026-07-15 | 🟡 | `TagInsightsCard` in behavioral stats, but no tag breakdown in main Analytics. |
| Heatmap, trends, top merchants, custom range | ✅ | ✅ | Present. |
| Period-over-period comparison | ✅ | ✅ | Spendly added/fixed this (2026-10-21). |
| Donut chart | — (Spendly-specific) | 🔀 | Spendly’s Nov 15 donut work is ahead of upstream. |

**Port surface:** `ui/screens/analytics/AnalyticsScreen.kt`, `AnalyticsViewModel.kt`, `AnalyticsSummaryTilesRow.kt`, `SpendingHeatmap.kt`.

---

## 5. Budgets & goals

| Feature | Upstream | Spendly | Notes |
|---|---|---|---|
| Per-budget cycle start day | 2026-07-09 (`29de2504`) | 🟡 | Spendly has **global** pay-period prefs (`month_start_day`, `budget_period_end_day`); `BudgetEntity` has no per-budget anchors. |
| Last working day cycle | 2026-11-08 (`0623c2b9`) | ❌ | `BudgetCycle.LAST_WORKING_DAY` + locale-aware weekend logic. |
| Type-aware budgets (track a transaction type) | 2026-06-11 (`4cecbbb2`) | ❌ | Spendly budget edit is category-limit only (`BudgetGroupType` LIMIT/TARGET/EXPECTED, not transaction type). |
| Custom color per budget | ✅ | ✅ | `BudgetEntity.color`. |
| Per-day allowance | ✅ | ✅ | `dailyAllowance` in `BudgetGroupsViewModel`. |
| Budget history page | `BudgetHistoryScreen` | 🟡 | Spendly has month snapshots (`BudgetMonthSnapshotEntity`) but no dedicated history route/screen. |
| Budget warnings / overspend alerts | 2026-11-07 (`#1099`) | 🟡 | `BudgetBreachCheckWorker` exists; low-balance alerts missing. |
| Goals data + contributions | 2026-06 → 2026-11 | ✅ | Spendly has goals, contributions, detail/edit, home row, savings widget. |
| Add to goal from a transaction | 2026-11-07 (`#914`) | ✅ | `SplitGoalsBottomSheet` + `TransactionDetailViewModel.linkToGoals`. |
| Goal home card/widgets | 2026-11 | ✅/🟡 | Spendly has a goal row + configurable `SavingsWidget`; upstream has dedicated goal widgets. |
| Goal “already saved” / archived / due-date model | 2026-06 | 🟡 | Spendly uses `currentAmount`, `GoalStatus`, `trackingMode`; semantics differ. |

**Port surface:** `presentation/budgetgroups/`, `data/database/entity/BudgetEntity.kt`, `ui/screens/savings/`, `presentation/goals/`.

---

## 6. Accounts & cards

| Feature | Upstream | Spendly | Notes |
|---|---|---|---|
| Per-account currency | ✅ | ✅ | `AccountBalanceEntity.currency`. |
| Personal/Business profiles | ✅ | ✅ | `ProfileEntity` + `selected_profile_id`. |
| Account type | SAVINGS / CURRENT / CREDIT / CASH / **LOAN** | 🟡 | Spendly’s comment lists no LOAN; `AccountTypeExtensions` has no loan type. |
| Account alias | 2026-06-07 (`ca22cae3`) | ❌ | `AccountBalanceEntity` has no `alias`; the `AccountAliasRegistry` in Spendly is for connector analysis labels, not account renaming. |
| Merge two accounts | 2026-06-01 (`cd103a5a`) | ❌ | No merge flow/transaction re-targeting. |
| Balance history full page | 2026-07 | 🟡 | Spendly has `BalanceChart` + account detail; no `BalanceHistory` route/page. |
| Balance discrepancy detection + one-tap adjustment | 2026-09-14 (`7028e958`) | ❌ | No reconciliation against reported/closing balance. |
| Starting balance prompt when SMS has none | 2026-06 | ❌ | Add Account has no starting-balance step. |
| Per-account low-balance alerts | 2026-06-24 (`774b8571`) | ❌ | No `lowBalanceThreshold`, no alert worker. |
| Credit-card available limit | 2026-11-17 (`#1338`) | 🟡 | `creditLimit` is stored, but `AccountDetailScreen` labels the *limit* as “Available Credit”. No limit-minus-outstanding calculation. |
| Statement day / billing cycle | ✅ | ✅ | `statementDay` + prefs. |
| Account filter/group in Transactions & Analytics | 2026-06 | 🟡 | Transactions/Home routes accept bank/account filters; Analytics has no account scope. |
| Ignore/hide account | 2026-06 | 🟡 | `refreshHiddenAccounts` exists; verify hidden accounts are excluded everywhere. |

**Port surface:** `presentation/accounts/ManageAccountsScreen.kt`, `AccountDetailScreen.kt`, `AddAccountScreen.kt`, `data/database/entity/AccountBalanceEntity.kt`, `data/repository/AccountBalanceRepository.kt`.

---

## 7. Loans, subscriptions & recurring

| Feature | Upstream | Spendly | Notes |
|---|---|---|---|
| Loans by person with net balance + Settle up | 2026-09-24 (`bc919721`) | 🟡 | `LoanEntity.personName` + `settleLoan()` exist; no per-person netting view. |
| Split bill with up to 5 people + UPI QR requests | 2026-10-18 (`9b006965`) | ❌ | No `LoanShareEntity`, no contact split/QR. |
| Partial loan amount when tagging | 2026-05-16 (`fcde7a01`) | 🟡 | Manual repayment exists; partial link from a transaction unclear. |
| Overpayment turns the loan around | 2026-11-15 (`51d253f0`) | ❌ | `settleLoan` forgives remainder instead. |
| Subscription edit/delete | ✅ | ✅ | `SubscriptionEditDialog` + delete. |
| Tap-to-mark-paid + funding account + Paid badge | 2026-06-03 (`d19cc27a`) | ❌ | `SubscriptionEntity` has no `lastPaidAt`, `accountLast4`, or direction. |
| Suggested untracked bills from history | 2026-11-02 (`8eed64a3`) | ❌ | Spendly detects from SMS, not history mining. |
| Price-change flags | 2026-11-02 (`8eed64a3`) | ❌ | No previous-price tracking. |
| ENDED / Cancelled subscription state | 2026-06 | 🟡 | `SubscriptionState` is ACTIVE/HIDDEN only. |
| Income autopay / cycle-aware recurring | 2026-06-01 (`ff9c8e51`) | 🟡 | `billingCycle` param exists in add use case; entity/scheduling does not model direction. |
| Bill reminders before due | 2026-11 | 🟡 | `DailyReminderWorker` is a generic review reminder, not a bill schedule. |
| Recurring manual/cash transactions | 2026-09 (`#706`) | ❌ | No `RecurringTransactionEntity` or materialization worker. |
| Loan account type | 2026-06 (`#792`) | ❌ | See Accounts table. |

**Port surface:** `presentation/loans/`, `presentation/subscriptions/`, `data/database/entity/LoanEntity.kt`, `SubscriptionEntity.kt`, `data/repository/SubscriptionRepository.kt`, `worker/`.

---

## 8. Rules & categories

| Feature | Upstream | Spendly | Notes |
|---|---|---|---|
| Multiple conditions + AND/OR | ✅ | ✅ | `RuleCondition.logicalOperator`; RuleEngine supports it. |
| Multiple actions per rule | ✅ | ✅ | `RuleAction` list + ADD_TAG/REMOVE_TAG/BLOCK. |
| Account condition | 2026-05 | ❌ | `TransactionField` has no ACCOUNT; upstream uses `BankName||Last4`. |
| Edit rule | ✅ | ✅ | `CreateRule(ruleId)`. |
| Duplicate rule | 2026-05-31 (`#367`) | ❌ | Route only accepts `ruleId`, no `duplicateFromId`. |
| Import/export rules as JSON | 2026-06 | ❌ | Rules are only inside the full backup. |
| Quick keyword rules + batch apply | — (Spendly-specific) | 🔀 | Keep; upstream doesn’t have this exact workflow. |
| Category sub-categories | 2026-05 (`#374`) | ❌ | `CategoryEntity` has no `parentId`. |
| Rename built-in categories | 2026-06 (`#823`) | ❌ | No `systemName`; built-ins are fixed. |
| Hide unused/default categories | 2026-07 (`#736`) | ❌ | No `isHidden`. |
| Optional emoji icon | 2026-06 (`#760`) | ✅ | `CategoryEntity.icon`. |
| Delete category with replacement | ✅ | ✅ | `DeleteCategoryDialog`. |
| Learned merchant categories + settings screen | 2026-08 → 2026-11 | ❌ | Spendly has merchant mappings/aliases, not the learned-category review screen. |

**Port surface:** `ui/screens/rules/`, `domain/model/rule/`, `domain/service/RuleEngine.kt`, `presentation/categories/`, `data/database/entity/CategoryEntity.kt`.

---

## 9. Notifications, privacy & app lock

| Feature | Upstream | Spendly | Notes |
|---|---|---|---|
| Quick category picker on txn alert | ✅ (3 buttons) | ✅ | `SmsBroadcastReceiver` builds 3 category actions. |
| “More categories…” picker | 2026-05-31 (`5271279d`) | ❌ | No extra picker action. |
| Inline tagging from quick picker | 2026-06 | ❌ | Only category buttons. |
| “Not an expense” action | 2026-11-02 (`606949c2`) | ❌ | Delete/confirm only. |
| Say-style alert layout | 2026-11-02 (`606949c2`) | ❌ | Amount/merchant/bank layout differs. |
| Separate balance alert | 2026-11-02 | ❌ | No separate balance notification. |
| Spending conscience (opt-in) | 2026-11-08 (`4ba4dc19`) | ❌ | No equivalent. |
| Evening recap / sort today’s rows | 2026-11-02 (`#1074`) | 🟡 | `DailyReviewDialog` + daily reminder, not the full recap flow. |
| Budget / overspend / low-balance alerts | 2026-11-07 (`#1099`) | 🟡 | Budget breach worker only. |
| Hide amounts on every screen | 2026-11-03 (`#1077`) | ❌ | `isBalanceHidden` pref exists but is not wired across screens. |
| Shake to hide/show amounts | 2026-11-03 (`b5c89c72`) | ❌ | No sensor handling. |
| Biometric app lock + timeout | ✅ | ✅ | `AppLockScreen`, pref. |
| Hide amounts from recents/screenshots | 2026-11 | ❌ | Confirmed: no `FLAG_SECURE` anywhere in `app/src/main/java`. |

**Port surface:** `receiver/NotificationActionReceiver.kt`, `receiver/SmsBroadcastReceiver.kt`, `ui/screens/AppLockScreen.kt`, `data/preferences/UserPreferencesRepository.kt`, `MainActivity.kt`.

---

## 10. AI chat, AI access & webhooks

| Feature | Upstream | Spendly | Notes |
|---|---|---|---|
| On-device AI chat | Enabled by default (model download) | ⏸ | Spendly has `ChatScreen`, `ChatViewModel`, `LlmServiceImpl` and LiteRT-LM, but `Constants.Features.AI_CHAT_ENABLED = false`; no nav entry. |
| Natural-language add transaction | 2026-09-18 (`3abac1c9`) | ❌ | Tool calls from chat to Add. |
| Compare spending with last month/week | 2026-11-09 (`e30ff662`) | ❌ | Code-computed answers, not LLM arithmetic. |
| One-tap suggested questions | 2026-11-09 (`#1169`) | ❌ | No suggestion chips. |
| Review multiple transactions from chat | 2026-11-07 (`#1117`) | ❌ | No review cards/actions. |
| Voice dictation in chat | 2026-11-15 (`b0169eea`) | ❌ | No voice input. |
| Mascot / avatar reactions | 2026-11-15 (`#1300`) | ❌ | Spendly has avatars, not the owl mascot. |
| Context compaction / faster first reply | 2026-11-09 (`#1157`) | ❌ | Chat is disabled, so untested. |
| AI access from Claude/ChatGPT/dashboard | 2026-10-27 → 2026-11-08 | ❌ | Upstream `aiaccess/` + `relay/` + `docs/ai-access.md`. Spendly has no relay/MCP. |
| AI write tools (categories, aliases, rules) | 2026-11-08 (`da31e61f`) | ❌ | Opt-in, Pro. |
| Webhook sync | 2026-10-07 (`ed9d6f50`) | ❌ | Upstream `data/webhook/` + `WebhooksScreen`; no equivalent. |
| BYO-key connector (Gemini/Groq/OpenRouter/ChatGPT/Claude) | — (Spendly-specific) | 🔀 | Keep; this is Spendly’s differentiator, not a port target. |

**Product decision needed before porting:** Spendly deliberately hides chat (`AI_CHAT_ENABLED=false`) and ships a connector instead. Decide whether to (a) keep chat off and only port AI access later, (b) re-enable chat and backport the upgrades, or (c) keep connector as the only AI surface.

**Port surface:** `ui/screens/chat/`, `domain/service/LlmService.kt`, `data/service/LlmServiceImpl.kt`, `core/Constants.kt`, `shared/` (upstream moved `ChatAssistant`, `AiSmsReading` here).

---

## 11. Reviews, sharing & widgets

| Feature | Upstream | Spendly | Notes |
|---|---|---|---|
| Week / cycle / year reviews | 2026-11-07 (`3a4c048e`) | ❌ | No `PeriodReview` screens. |
| Weekly recap notification | 2026-11-07 | 🟡 | `DailyReminderWorker` is daily review, not weekly recap. |
| Honest share card | 2026-11-07 | ❌ | No `ShareCard`/share sheet. |
| Budget / recent-transactions widgets | ✅ | ✅ | Present. Budget widget updated to the 2026-11 snapshot design (`6fe9fc65`) on 2026-11-24, plus the overlapping-budget fix (`b29e5de8`) adapted to Spendly's budget groups. |
| Widget refresh after ledger/budget mutations | 2026-11-13 (`33e7db79`) | ✅ | Spendly's `WidgetRefresher` covers recent/budget/savings; upstream also fans out to pie/goal widgets Spendly does not have. |
| Savings/goal widget | ✅ | ✅/🟡 | `SavingsWidget` is configurable; upstream has dedicated goal widgets. |
| Spending pie widget | 2026-08-10 (`eea6b8bc`) | ❌ | No `CategoryPieWidget`. |
| Quick Settings tile | 2026-09-12 (`27b586f3`) | ❌ | No `TileService`. |
| Launcher shortcut | 2026-09-12 | ❌ | No `shortcuts.xml`. |
| Voice quick add | 2026-11-17 (`f34bf3d4`) | ❌ | No voice entry point. |
| Calculator keypad | 2026-11-18 (`96f6b047`) | ❌ | Plain amount field. |

**Port surface:** `widget/`, `tile/`, `app/src/main/res/xml/`, `presentation/add/`, `MainActivity.kt`.

---

## 12. Design, navigation, i18n & platform

| Feature | Upstream | Spendly | Notes |
|---|---|---|---|
| Material 3 Expressive components + motion | 2026-11-02 (`0e3fc215`, many follow-ups) | 🟡 | Spendly uses material3 `1.5.0-alpha12` and some expressive styling; missing beta components, expressive type, shared motion language. |
| Google Sans Flex | 2026-11-09 (`93ea8d40`) | ❌ | Spendly has font prefs but not the bundled typeface. |
| Mihon colour themes + theme picker | 2026-11-16 (`#1309`) | ❌ | Spendly has cover styles/accent colors, not the Mihon set. |
| Navigation 3 + predictive back | 2026-11-09 (`#1164`) | ❌ | Spendly uses `navigation-compose`; upstream moved to Navigation 3 keys. |
| Pill-style floating nav bar | 2026-11-03 (`ee4466b5`) | ❌ | Spendly has NavigationBar/Rail. |
| Configurable bottom tabs | 2026-10-18 (`58fdccb1`) | ❌ | No tab picker. |
| Split Settings into hub + pages | 2026-11-07 (`2bfdacdc`) | ❌ | Spendly is one long `SettingsScreen`. |
| i18n / Crowdin / RTL | 2026-09-23 (`a8a6a40a`) | ❌ | Only `values` + `values-night`; no translated locales. |
| Per-app language | 2026-09-23 | ❌ | No locale picker. |
| Date format toggle | 2026-10-30 (`522deb99`) | ❌ | No preference. |
| Number format toggle (Auto/Indian/International) | 2026-06-22 (`8947990e`) | ❌ | `CurrencyFormatter` hardcodes Indian formatting. |
| Onboarding language/currency picker | 2026-10-21 (`73c27b22`) | ❌ | Spendly onboarding is SMS-permission/scan only. |
| Onboarding notification timing + honest copy | 2026-11-10 (`#1183`) | 🟡 | Spendly has only WELCOME → PERMISSIONS → SMS_SCAN; it requests `POST_NOTIFICATIONS` but offers no alert-timing choice or explanatory copy. |
| “Keep tracking working” checklist | 2026-11-07 (`#1095`) | ❌ | No checklist screen. |
| Learned categories screen | 2026-11-07 (`#1144`) | ❌ | See Rules/Categories. |
| Backup every setting | 2026-11-16 (`#1313`) | ✅ | Spendly `PreferencesSnapshot` already covers theme/SMS/app/security. |
| Scheduled folder backup (daily 2 AM) | 2026-07-15 (`c1b2b214`) | ❌ | `AutoBackupManager` writes an app-internal file every 6h; no user-chosen folder/schedule. |
| Receipt photos in backup | ✅ | ✅ | `transactionReceipts` in backup snapshot. |
| Selective backup restore | — (Spendly-specific) | 🔀 | Keep. |
| Baseline profile / macrobenchmark / perf work | 2026-11 (`#1194`) | ❌ | No `baselineprofile` module. |
| Modularization: `build-logic`, `core:designsystem`, `feature:*` | 2026 (ongoing) | ❌ | Spendly is still a single `:app` module; architecture modernization is a separate track. |
| Room 3 / expanded KMP shared | 2026 | ❌ | Spendly uses Room 2.8.4 and a smaller `shared` module. |
| iOS AI chat + Shortcuts/App Intents | 2026 | ❌ | Spendly `iosApp` lacks `OnDeviceAI.swift` and `PennyWiseIntents.swift`. |
| Relay / dashboard / user guide | 2026-10 → 2026-11 | ❌ | Upstream has `relay/` (Cloudflare Worker + React dashboard) and web guide. Spendly has `spendly-web` only. |

---

## 13. Already present / do not port blindly

These are equivalent or ahead in Spendly; porting upstream’s version would risk regressions:

- **Refund matching / auto-link refunds** — `refund_of_transaction_id`, `refundLinkManuallyEdited`, `RefundOriginal` UI. Verify against upstream’s refund-to-category feature before changing.
- **Self-transfer detection/review** — `SelfTransferReviewSheet`, `TransferKind` including `CC_BILL_PAYMENT`.
- **Goals + contributions** — `GoalEntity`, `GoalContributionEntity`, `SplitGoalsBottomSheet`, savings widget/forecast.
- **Tags at storage/search level** — comma-separated `tags` + advanced search wizard + `TagInsightsCard`. Extend, don’t replace, unless doing the full TagEntity migration.
- **Exclude from analytics** — `isExcludedFromTracking` (different name from upstream `excludedFromAnalytics`).
- **Smart Insights engine** — 12 insight types, `InsightsScreen`, `SmartInsight`.
- **Behavioral stats / spending nature, flexibility, beneficiary, recurrence** — Spendly-specific analytics model.
- **Quick keyword rules + batch apply/dry-run** — `QuickKeywordRuleCompiler` / matcher; upstream has no equivalent.
- **Prepaid expenses** — `PrepaidExpenseEntity` + renewal worker.
- **Pay-period / financial-month budgeting** — salary overrides, pay-period explorer.
- **BYO-key AI connector** — Gemini/Groq/OpenRouter/ChatGPT/Claude with encrypted key; upstream has AI access instead.
- **Spendly Plus** — Optional one-time Google Play purchase for saved report filters and PDF exports. Existing Remove Ads purchases carry forward.
- **Selective backup restore** — upstream backups are all-or-nothing; Spendly’s granular restore is ahead.
- **Statement import** — Spendly already has PDF (password), XLSX/CSV mapping, preview, balance check, GPay/PhonePe/ICICI/Slice/Paytm parsers.
- **Account profiles (Personal/Business)** — already present.
- **Credit-card analytics, savings-rate card, donut chart** — Spendly-specific work.

---

## 14. Decisions / open questions for next session

1. **AI direction:** keep `AI_CHAT_ENABLED=false`, or re-enable and backport? If AI access/webhooks are wanted, the relay + Pro/business model must be decided first.
2. **Monetization:** Spendly Plus applies to monthly report extras. Upstream gates for AI access, webhooks, scheduled backup and Top Tags require separate product decisions.
3. **Schema strategy:** upstream has 30+ new columns/entities in six months. Port incrementally with Room migrations, or do a one-time “upstream schema alignment”?
4. **Tags:** keep the comma-string field and add analytics, or migrate to `TagEntity` + cross-ref? Migration affects backup/export/search.
5. **Navigation/design:** staying on `navigation-compose` avoids a large refactor; M3 Expressive work can be cherry-picked without Navigation 3.
6. **i18n:** Crowdin setup is a large but isolated track; decide whether Spendly ships multiple locales.
7. **iOS:** is Spendly’s iOS app in scope? Upstream has AI chat + Shortcuts; Spendly currently lacks both.
8. **Port method:** do **not** merge upstream wholesale (2070 files, package/namespace and architecture divergence). Port feature-by-feature, with tests, into `com.spendly.*`.

---

## Appendix A — key upstream feature commits

| Date | Commit | Feature |
|---|---|---|
| 2026-05-23 | `94ecf009` | Swipe-left to change category |
| 2026-05-30 | `a7898b6f` | Duplicate transaction as template |
| 2026-05-31 | `6866865a` | Bulk-edit selection mode |
| 2026-05-31 | `5271279d` | “More categories…” notification picker |
| 2026-06-01 | `cd103a5a` | Merge accounts |
| 2026-06-01 | `ff9c8e51` | Income autopay + cycle-aware subscriptions |
| 2026-06-03 | `d19cc27a` | Tap-to-mark-paid subscriptions |
| 2026-06-07 | `ca22cae3` | Account aliases |
| 2026-06-11 | `4cecbbb2` | Type-aware budgets |
| 2026-06-22 | `8947990e` | Number format toggle |
| 2026-06-24 | `774b8571` | Per-account low-balance alerts |
| 2026-07-09 | `29de2504` | Configurable budget cycle start |
| 2026-07-15 | `7b6161b7` | Multi-tag support |
| 2026-07-15 | `c1b2b214` | Daily 2 AM folder backup |
| 2026-07-15 | `9c102667` | Custom SMS scan start date |
| 2026-08-09 | `01cdc5f8` | Selected-row totals |
| 2026-08-10 | `eea6b8bc` | Spending Pie widget |
| 2026-08-17 | `2fc780cd` | Suggest learned merchant category |
| 2026-09-12 | `27b586f3` | Quick-add tile/shortcut |
| 2026-09-14 | `7028e958` | Balance discrepancy detection |
| 2026-09-18 | `3abac1c9` | Natural-language add transaction |
| 2026-09-23 | `a8a6a40a` | i18n / Crowdin / per-app language |
| 2026-09-24 | `bc919721` | Loans by person + Settle up |
| 2026-10-07 | `ed9d6f50` | Configurable webhook sync |
| 2026-10-18 | `9b006965` | Split bill + UPI QR |
| 2026-10-18 | `58fdccb1` | Configurable bottom tabs |
| 2026-10-20 | `76896298` | Analytics Group by picker |
| 2026-10-21 | `73c27b22` | Onboarding language/currency |
| 2026-10-21 | `a1a2249a` | Excel/CSV statement import |
| 2026-10-27 | `7960ba92` | Unsupported-bank suggestions (#994) |
| 2026-10-30 | `6758f607` | Notifications from any app the user picks |
| 2026-10-30 | `522deb99` | Date format setting |
| 2026-11-02 | `606949c2` | Say-style transaction alert + “Not an expense” |
| 2026-11-02 | `8eed64a3` | Subscription suggestions / price changes / bill reminders |
| 2026-11-02 | `0e3fc215` | Material 3 Expressive components + motion |
| 2026-11-03 | `b5c89c72` | Shake to hide/show amounts |
| 2026-11-03 | `ee4466b5` | Pill-style floating nav bar |
| 2026-11-07 | `3a4c048e` | Week/cycle/year reviews + share card |
| 2026-11-07 | `0ba72700` | Teach-a-message |
| 2026-11-07 | `e17f36f4` | Budget/overspend/low-balance alerts |
| 2026-11-08 | `da31e61f` | AI access write tools |
| 2026-11-08 | `4ba4dc19` | Spending conscience |
| 2026-11-08 | `0623c2b9` | Last working day budget cycle |
| 2026-11-09 | `e30ff662` | AI compares spending with last month/week |
| 2026-11-09 | `93ea8d40` | Google Sans Flex |
| 2026-11-15 | `b0169eea` | Voice dictation in chat |
| 2026-11-15 | `51d253f0` | Loan overpayment turns around |
| 2026-11-17 | `f34bf3d4` | Voice quick add |
| 2026-11-18 | `96f6b047` | Calculator keypad |
| 2026-11-18 | `fe321a06` | Drag-and-drop Home reorder |
| 2026-11-18 | `857b5bb0` | CSV export alias/reference columns |

## Appendix B — parser files ported from upstream

`parser-core/src/main/kotlin/com/spendly/parser/core/bank/` (all ported 2026-11-25):

- `BarqParser.kt` (Saudi Arabia)
- `CityBankBangladeshParser.kt` (Bangladesh)
- `ComBankParser.kt` (Commercial Bank of Ceylon, Sri Lanka)
- `DubaiFirstParser.kt` (UAE)
- `IFICBangladeshParser.kt` (Bangladesh)
- `MobilyPayParser.kt` (Saudi Arabia)
- `OrangeMoneyJordanParser.kt` (Jordan)
- `PhonePeWalletParser.kt` (India)

Core helpers ported 2026-11-27: `GenericTransactionExtractor.kt`, `MessageTemplate.kt`.

Also ported in the 2026-11-26 refresh: `MashreqEgyptParser.kt` (Egypt),
`BelarusbankParser.kt` (Belarus), `StandardCharteredBangladeshParser.kt`
(Bangladesh).

Also ported in the 2026-12-04 refresh: `QNBParser.kt` (Qatar),
`DohaBankParser.kt` (Qatar), `BanqueMisrParser.kt` (Egypt).

Register new parsers in `BankParserFactory.kt` (manual list) and add them to `docs/supported-banks.json` / README catalogue.

---

## Appendix C — how to keep this index fresh

- Re-run the refresh commands at the top after fetching `upstream/main`.
- When a feature is ported, change its status here and add the local commit/PR.
- Treat “❌ Missing” as “no equivalent found on 2026-11-18”; a later Spendly branch may have added it.
- Do not delete the “Fork-specific” rows — they are the guardrails for future merges.
