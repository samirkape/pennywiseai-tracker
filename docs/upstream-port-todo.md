# Upstream Port TODO — Safest First

> Actionable, ordered port list for features upstream added **after the Spendly
> fork** (`bec02a50`, 2026-04-30). Companion to
> [`upstream-feature-gap-index.md`](upstream-feature-gap-index.md), which explains
> what is missing and why. This file answers a narrower question: **what can we
> port safely, and in what order?**

**Snapshot:** 2026-12-04 · upstream `2b0ac33e` (previous snapshots `b0a2ce43`, 2026-11-26; `fe321a06`, 2026-11-18) · Spendly `v2` @ `3ccb624c` + working tree
**Rule:** a feature is only a port candidate if upstream added it **after 2026-04-30**. Anything already present at the fork is inherited, not a gap.

---

## Safety model

| Tier | Meaning | Examples |
|---|---|---|
| **A — Drop-in** | Isolated module/file, no Room schema change, upstream tests come with it. Port with package rename only. | Bank parsers, `GenericTransactionExtractor`, `MessageTemplate`, `AmountExpression` |
| **B — Safe with adaptation** | No schema change, but touches Spendly UI/navigation/preferences. Port manually; do not cherry-pick blindly. | Duplicate transaction, swipe-to-category, calculator sheet, quick-add tile, CSV columns, date/number format |
| **C — Plan first** | Needs a Room migration, backup/export coverage, or changes to shared money logic. | Account alias/merge/low-balance, subscription fields, recurring templates, tags, split bills, webhooks |
| **D — Not a port** | Architecture/product divergence makes upstream code the wrong starting point. | Navigation 3, Settings hub split, M3 Expressive overhaul, AI access/relay, Pro paywall, modularization, i18n |

**Hard rule:** never merge upstream wholesale. Paths, package names, navigation,
database version, and money semantics all differ. Port file-by-file with tests.

---

## Sorted queue (do top to bottom)

### P0 — Parser foundation (safest, highest confidence)

- [x] **0.1 — Add the 8 missing bank parsers** (Tier A) — working tree, 2026-11-25
- [x] **0.2 — Port post-sync fixes for high-traffic banks** (Tier A) — working tree, 2026-11-27
- [x] **0.3 — Remaining parser fixes** (Tier A) — folded into 0.2, 2026-11-27
- [x] **0.4 — Add `GenericTransactionExtractor` + tests** (Tier A) — working tree, 2026-11-27
- [x] **0.5 — Add `MessageTemplate` + tests** (Tier A) — working tree, 2026-11-27
- [x] **0.6 — Refresh parsers from upstream `b0a2ce43`** (Tier A) — working tree, 2026-11-27
- [x] **0.7 — Refresh parsers from upstream `2b0ac33e`** (Tier A) — working tree, 2026-12-04

### P1 — Isolated app features, no schema

- [x] **1.0 — Budget widget snapshot redesign + refresh wiring** (Tier B) — working tree, 2026-11-24
- [x] **1.1 — Wire generic SMS suggestions into Unrecognized SMS** (Tier B, depends 0.4) — working tree, 2026-11-28
- [x] **1.1a — Fill Add category from rules before save; cancel-currency restore** (Tier B) — working tree, 2026-12-04
- [x] **1.1b — Auto-add messages from a taught sender after three confirmations** (Tier B) — working tree, 2026-12-05
- [ ] **1.2 — Calculator keypad for the amount field** (Tier B)
- [ ] **1.3 — Duplicate transaction as a prefilled draft** (Tier B)
- [ ] **1.4 — Editable reference number** (Tier B)
- [ ] **1.5 — Reference column in CSV export** (Tier B)
- [ ] **1.6 — Duplicate a smart rule** (Tier B)
- [ ] **1.7 — Quick Settings tile + launcher shortcut** (Tier B)
- [ ] **1.8 — Swipe a transaction row to change category** (Tier B)
- [ ] **1.9 — Number format setting (Auto / Indian / International)** (Tier B)
- [ ] **1.10 — Notification quick picker + “Not an expense”** (Tier B)
- [ ] **1.11 — Spending Pie widget** (Tier B)
- [ ] **1.12 — Date format setting** (Tier B, tedious)
- [ ] **1.13 — Reorderable Home sections** (Tier B)

### P2 — SMS learning loop and low-risk preferences

- [x] **2.1 — Teach a message by tapping it** (Tier B/C, depends 0.5) — folded into 1.1, 2026-11-28; backup/notification parts skipped
- [ ] **2.2 — Track notifications from any app the user picks** (Tier B)
- [ ] **2.3 — Custom SMS scan start date** (Tier B)
- [ ] **2.4 — Last-working-day budget cycle** (Tier B)
- [ ] **2.5 — Rule import/export as JSON** (Tier B)

### P3 — Schema-coupled (do not start without a migration plan)

- [ ] **3.1 — Account alias + low-balance threshold + merge + starting balance** (one migration)
- [ ] **3.2 — Subscription mark-as-paid / price-change / ENDED state**
- [ ] **3.3 — Manual recurring transaction templates**
- [ ] **3.4 — Normalized tags (`TagEntity` + cross-ref)**
- [ ] **3.5 — Split bill with contacts + UPI QR**
- [ ] **3.6 — Webhook sync**
- [ ] **3.7 — Per-budget anchors + type-aware budgets**

### D — Explicitly do not port yet

- Navigation 3, pill nav, configurable tabs, Settings hub split
- M3 Expressive component overhaul / Google Sans Flex / Mihon themes
- Room 3 + KMP migration, `core:designsystem`, `feature:*` modules
- AI access / MCP / relay / dashboard
- Pro paywall, reviews/share card (product decision first)
- Crowdin i18n/RTL (large isolated track, not a feature port)

---

## 1. Parser-core deep dive (start here)

### 1.0 What Spendly already has

Spendly synced `parser-core` on **2026-10-23** (`fd269cca`, “v2.15.53 → v2.23.0”).
The imported snapshot actually includes upstream parser work through **2026-10-22**
(Jordan banks, Suryoday, Canara fix). Upstream added the work below **after** that
snapshot. That is why only a small, reviewable batch is missing.

Do **not** copy upstream’s whole `parser-core` directory:

- Spendly is Android/JVM-only; upstream added `iosMain` shims, Kotlin/Native
  `BigDecimal`/`Normalizer`/`Currency` stubs, and iOS parity tests. Skip them.
- Upstream uses `com.pennywiseai.*`; Spendly uses `com.spendly.*`.
- Spendly has local parser helpers upstream does not: `HdfcExplicitPayee.kt`,
  `PayrollCreditDetector.kt`, and local edits in `HDFCBankParser`, `SBIBankParser`,
  `BaseIndianBankParser`, `AMEXBankParser`, `CredParser`, `OneCardParser`,
  `SouthIndianBankParser`.
- Merge only the upstream hunks below. Never replace a Spendly file that contains
  local behavior.

### P0.1 The 8 missing bank parsers (done)

- **Status:** ported into the working tree on 2026-11-25; not committed yet.
- **Landed:** all 8 parsers and their upstream tests under
  `com.spendly.parser.core.bank`, registered at the same relative positions as
  upstream. `FinancialMessageFields.labelledValue` is now module-visible for
  Mobily Pay, and `BankNotificationConfig` maps
  `com.bankfab.pbg.ae.dubaifirst` → `DubaiFirst`.
- **Catalogue:** regenerated with `scripts/update-supported-banks.sh` —
  176 banks across 26 countries; README, Play listing claim,
  `docs/supported-banks.json`, and the web bank catalogues updated.
- **Verified:** `./gradlew :parser-core:test` passes (2102 tests).
- **Note:** four untracked `TmpAxis*DebugTest.kt` scratch files in
  `parser-core/src/test/kotlin/` did not compile (they call `protected`
  parser methods from outside a subclass); they were moved to
  `$TMPDIR/opencode/spendly-tmp-parser-tests/` to run the suite.

Copy each file, rename `com.pennywiseai.parser` → `com.spendly.parser`, copy its
test, and register it in `BankParserFactory.kt` at the same relative position as
upstream.

| Bank | Country | Sender signal | Upstream commit | Test |
|---|---|---|---|---|
| Barq | Saudi Arabia | `barqapp` variants | `b9426336` (2026-11-13) | `BarqParserTest.kt` |
| City Bank (Bangladesh) | Bangladesh | `CITYBANK` | `12346eca` (2026-11-01) | `CityBankBangladeshParserTest.kt` |
| Commercial Bank of Ceylon (ComBank) | Sri Lanka | `COMBANK` (not `COMMERCIALBANK`) | `af8dcf53` (2026-10-31) | `ComBankParserTest.kt` |
| Dubai First | UAE | `DUBAIFIRST` | `c7760e0e` (2026-10-25) | `DubaiFirstParserTest.kt` |
| IFIC Bank | Bangladesh | `IFICBANK` | `2c7ee37f` (2026-11-13) | `IFICBangladeshParserTest.kt` |
| Mobily Pay | Saudi Arabia | `MOBILYPAY` | `66568cf5` (2026-11-13) | `MobilyPayParserTest.kt` |
| Orange Money | Jordan | `ORANGEMONEY` | `eefeda11` (2026-10-29) | `OrangeMoneyJordanParserTest.kt` |
| PhonePe Wallet | India | `PHONEPE` / `PHONPE`, wallet text only | `fd96a716` (2026-11-08) | `PhonePeWalletParserTest.kt` |

**Parser-specific notes**

- **Mobily Pay** needs one visibility change in `FinancialMessageFields.kt`:
  `labelledValue` goes from `private` to `fun`. Without it the parser will not compile.
- **PhonePe Wallet** must stay in the same factory position as upstream (after
  `SliceParser`, before `SuryodayBankParser`). Its `canHandle` is broad, so the
  message body check is what prevents it intercepting ordinary PhonePe bank SMS.
  Add a regression test for a PhonePe bank message that should still go to the
  bank parser.
- **ComBank** deliberately does not match `COMMERCIALBANK`; keep that comment and
  behavior.
- **Dubai First** is for app notifications, not SMS; verify the text-only path in
  `BankNotificationListenerService` too.
- **Barq** uses very narrow sender variants; do not widen them without a sample.

**Also update**

- `parser-core/src/main/kotlin/com/spendly/parser/core/bank/BankParserFactory.kt`
- `docs/supported-banks.json`
- `docs/BANK_SUPPORT.md`
- `README.md` bank/country counts (168 → 176 if all eight land)
- `app/src/main/assets/` or wherever the in-app bank catalogue lives, if separate

**Acceptance**

- `./gradlew :parser-core:test` passes.
- A table-driven test asserts each new parser rejects a close-but-wrong sender.
- The supported-banks doc test (if ported) agrees with the factory.

### P0.2 Post-sync fixes for existing banks (done)

- **Status:** all 19 items ported into the working tree on 2026-11-27; not committed yet.
- **Landed:** parsers and tests below, plus `CompiledPatterns.GENERIC_REF`
  now requires a digit in the capture and `ParserTestUtils` gained
  `expectNullReference`. Priorbank was replaced wholesale (Spendly matched the
  pre-rewrite upstream file exactly); every other file was patched hunk-by-hunk.
- **Verified:** `./gradlew :parser-core:jvmTest` passes (2172 tests) and
  `./gradlew :app:compileStandardDebugKotlin` succeeds.
- **Catalogue:** regenerated again after the Priorbank/SBI changes.
- **Skipped:** none. The excluded files (`AMEXBankParser`, `CredParser`,
  `OneCardParser`, `SouthIndianBankParser`, `BaseIndianBankParser`) remain
  Spendly-local as planned.

These are more valuable than new banks: they fix wrong amounts/types for current
users. Port in this order — highest-traffic Indian banks first.

| # | Fix | Upstream | Files | Conflict note |
|---|---|---|---|---|
| 1 | Axis credit-card merchant after “IST at” | `f8dd6a17` (2026-10-25) | `AxisBankParser.kt`, `TestAxisBankParser.kt` | Spendly file differs by 3 lines; apply the new regex block only. |
| 2 | SBI: outgoing NEFT delivery confirmation must not become income | `3ed847f6` (2026-10-31) | `SBIBankParser.kt`, `SmsReportRegressionTest.kt` | Spendly SBI has local edits; merge the guard, do not replace. |
| 3 | ICICI: skip OTP messages that mention an INR amount | `b8c40f2d` (2026-11-07) | `ICICIBankParser.kt`, `TestICICIBankParser.kt` | Small guard at the top of `parse`. |
| 4 | HDFC: future-debit notices | `fd96a716` (2026-11-08) | `HDFCBankParser.kt` | Two-line guard; Spendly HDFC has large local payee logic — add only the guard. |
| 5 | Federal Bank merchant + ICICI merchant/type fixes | `4deeedf0` (2026-11-17) | `FederalBankParser.kt`, `ICICIBankParser.kt`, tests | Merge hunks; Spendly has 31/25-line divergence in Federal. |
| 6 | Union Bank short SMS (includes `BankParser` base hunks) | `4deeedf0` (2026-11-17) | `BankParser.kt`, `UnionBankParser.kt`, `UnionBankParserTest.kt` | Spendly differs by 37/16; port the short-SMS branch + base hunks together. |
| 7 | IDBI + Equitas: Block disclaimer and UPI patterns | `7a2b339a` (2026-11-03) | `BankParser.kt`, `IDBIBankParser.kt`, `EquitasBankParser.kt`, tests | Base-class hunk + two parsers; run full parser suite. |
| 8 | City Union: UPI Autopay debits | `cfdf6b9d` (2026-11-11) | `CityUnionBankParser.kt`, test | Isolated. |
| 9 | Slice: parser fixes | `fd96a716` (2026-11-08) | `SliceParser.kt`, `SliceParserTest.kt` | Isolated. |
| 10 | NSDL: debit names the payee VPA, not the linked bank | `be3452c6` (2026-10-25) | `NSDLPaymentsBankParser.kt`, test | Isolated. |
| 11 | Karnataka / HDFC wallet fixes | `fd96a716` (2026-11-08) | `BankParser.kt`, tests | Part of the same commit; port with #4/#9. |
| 12 | Priorbank rewrite | `fd96a716` (2026-11-08) | `PriorbankParser.kt`, test | Large rewrite (−110/+42); lower priority if Priorbank usage is low. |
| 13 | Mellat: subsidy deposit SMS | `ee325e8c` (2026-10-25) | `MellatBankParser.kt`, test | Isolated. |
| 14 | Arab Bank: debit-card purchase SMS | `a13f6370` (2026-11-03) | `ArabBankParser.kt`, test | Isolated; Spendly has an older version. |
| 15 | Islamic International Arab Bank: incoming CliQ is income | `a0afe258` (2026-11-03) | parser + test | Isolated. |
| 16 | Islamic International Arab Bank: keep a second city in merchant names | `c053053b` (2026-11-07) | parser + test | Parser hunk inside a notification-layout commit; take only `cleanLocation`. |
| 17 | Generic reference must contain a digit | `b547d261` (2026-11-03) | `CompiledPatterns.kt`, `ParserTestUtils.kt` | Global change; run every parser test, not just Arab Bank. |
| 18 | Loan EMI is an expense even when the lender name is an investment keyword | `cc7817de` (2026-11-17) | `BankParser.kt`, `TestICICIBankParser.kt` | Base-class hunk; add the ICICI regression case. |
| 19 | SBI Card: ignore bill-due reminders | `6f97ba5e` (2026-11-13) | `SBIBankParser.kt`, `TestSBIParser.kt` | Large SBI hunk; merge after #2. |

**Do not port these diffs:** `AMEXBankParser`, `CredParser`, `OneCardParser`,
`SouthIndianBankParser`, `BaseIndianBankParser` — their current differences are
Spendly-local, not upstream advances. Leave them alone.

### P0.3 Core helper: `GenericTransactionExtractor` (done)

- **Status:** ported into the working tree on 2026-11-27; not committed yet.
- **Landed:** `GenericTransactionExtractor.kt` and its upstream test under
  `com.spendly.parser.core`, with `SUGGEST_AT = 60` and the confidence weights
  unchanged. Not registered in `BankParserFactory`.
- **Verified:** the upstream test passes and the full `:parser-core:jvmTest`
  suite is green (2312 tests).

- **Upstream:** `7960ba92` (2026-10-27), `parser-core/.../GenericTransactionExtractor.kt`
  plus `GenericTransactionExtractorTest.kt`.
- **What it does:** reads a likely transaction from an SMS no bank parser claims,
  returns a `Suggestion(transaction, confidence)`. Never saves anything.
- **Why safe:** pure Kotlin, no Android/Room/navigation dependencies. It reuses
  `BankParser` helpers that Spendly already has.
- **Port steps:**
  1. Copy the object, change package to `com.spendly.parser.core`.
  2. Copy the test, change package/imports.
  3. Do **not** register it in `BankParserFactory`; it is deliberately not a bank parser.
  4. Keep `SUGGEST_AT = 60` and the confidence weights unchanged until Spendly has
     field data.
- **Acceptance:** upstream test passes; a declined/failed/OTP/personal-number SMS
  returns `null`; a currency amount with a debit verb returns a suggestion.

### P0.4 Core helper: `MessageTemplate` (done)

- **Status:** ported into the working tree on 2026-11-27; not committed yet.
- **Landed:** `MessageTemplate.kt` and its upstream test under
  `com.spendly.parser.core`. No storage or UI wiring, and no `TeachMessageSheet`
  (that stays in item 2.1).
- **Verified:** the upstream test passes, including amount formats, Arabic
  decimal separators and ambiguous-template refusals; full suite green (2312 tests).

- **Upstream:** `0ba72700` (2026-11-07), `parser-core/.../MessageTemplate.kt`
  plus `MessageTemplateTest.kt` (729 + 582 lines).
- **What it does:** builds a template from tapped ranges in one SMS, then matches
  later messages only when the whole shape fits. No user-authored regex.
- **Why safe:** pure Kotlin, no storage/UI. The sheet and booking flow are separate.
- **Port steps:**
  1. Copy with package rename.
  2. Copy the test.
  3. Do not port the `TeachMessageSheet` yet; that is item 2.1.
- **Acceptance:** upstream tests pass, including amount formats, Arabic decimal
  separators, and “refuse to build an ambiguous template” cases.

### P0.5 What “core SMS parsing enhancements” also includes

These are **not** in `parser-core` but complete the same user story. Keep them
separate from the parser batch.

| Enhancement | Upstream | Why it matters | Tier |
|---|---|---|---|
| Suggest transactions from unsupported-bank SMS | `7960ba92` | Uses `GenericTransactionExtractor` in the Unrecognized SMS screen; user confirms before saving. Spendly already has the screen and a weaker `UnrecognizedSmsPrefillParser`. | B |
| Teach a message by tapping it | `0ba72700` | Adds per-sender templates, tap-to-select amount/merchant/account, booking, backup. Needs `TaughtTemplatesStore`, `SmsInboxReader`, `TeachMessageSheet`, DAO/prefs. | B/C |
| Track notifications from any app | `6758f607` | Replaces Spendly’s hardcoded `BankNotificationConfig` allowlist with a user-picked app list + learned senders. | B |
| Custom SMS scan start date | `9c102667` | Pure `SmsScanParamsCalculator` + prefs + settings; replaces “all time vs N months”. | B |
| iOS Shortcuts SMS capture | `fe69dde8` | Out of scope for Android; ignore unless iOS is in scope. | D |
| AI fallback for unknown bank SMS | upstream `shared/AiSmsReading` | Requires the AI product decision; do not start. | D |

### P0.6 Upstream refresh: parsers after `fe321a06` (done)

- **Status:** pulled 101 new upstream commits on 2026-11-27; parser-core changes
  ported into the working tree, not committed yet.
- **New parsers:** `MashreqEgyptParser` (Mashreq NEO, Egypt — registered before
  `MashreqBankParser`), `BelarusbankParser` (Belarus), and
  `StandardCharteredBangladeshParser` (StanChartBD — registered before the
  shared-brand parsers), each with its upstream test.
- **Fix:** HDFC credit-card spends keep the merchant name — merchant now ends at
  the `On` before the date, and dot-padding / trailing `_` are trimmed. Kept
  Spendly's broader card-message detection.
- **Catalogue:** regenerated to **179 banks / 26 countries**.
- **Verified:** `./gradlew :parser-core:jvmTest` passes (2407 tests);
  `./gradlew :app:compileStandardDebugKotlin` succeeds.
- **No other parser-core commits** exist in `fe321a06..b0a2ce43`.

### P0.7 Upstream refresh: parsers after `b0a2ce43` (done)

- **Status:** fetched `upstream/main` = `2b0ac33e` (2026-12-04); 94 commits after
  `b0a2ce43`, 10 touching `parser-core`. Safe parser work ported into the working
  tree, not committed yet.
- **Base guards:** `OTP_WORD` / `ASBA_WORD` whole-word matching (`0e1c69c5`), plus
  `CONVERT_SPENT_OFFER` and `CREDITED_TO_BENEFICIARY` (`8817e3c0`), so names like
  `HOTPOINT`/`SHOTPUT` and NEFT delivery reports no longer get booked or dropped.
- **New parsers:** `QNBParser` (Qatar), `DohaBankParser` (Qatar), and
  `BanqueMisrParser` (Egypt), with upstream tests, registered in
  `BankParserFactory` at the upstream relative positions. QAR added to the
  country map in `SupportedBanksDocTest`.
- **Bank fixes:** Canara compact `Cr INR …; IMPS/NEFT/RTGS` credits plus the
  card-bill-payment-not-income guard (`c6137dda`, `dd355850`); HDFC Pixel Play
  UPI alerts (`2c9e4a54`); CIB Egypt Arabic transfer/purchase/refund/withdrawal
  shapes (`d84e2fe0`); HSBC quarterly-TRB / SBI retention / ICICI NEFT
  beneficiary guards (`8817e3c0`).
- **Skipped:** `bbd3c36c` (100-file parser refactor; conflicts with Spendly-local
  edits). `6900771d` is app-side, not parser-core.
- **Catalogue:** regenerated to **182 banks / 27 countries**.
- **Verified:** `./gradlew :parser-core:jvmTest` passes (2549 tests);
  `./gradlew :app:compileStandardDebugKotlin` succeeds.

**Second-refresh app fixes ported alongside (small, high value).**

| Fix | Upstream | Spendly landing |
|---|---|---|
| Add Indonesian Rupiah (IDR) | `64203465` | `CurrencyFormatter` symbol/locale + `CurrencyUtils` list + `CurrencyFormatterTest`. |
| Rule regex that doesn't compile matches nothing | `47af6b0f` | `RuleEngine.REGEX_MATCHES` wrapped in `runCatching`. |
| Add form fills category from rules before save | `47af6b0f` | `AddViewModel.observeRulesForCategoryPrefill()` after the learned-merchant prefill; never overrides a manual choice or a transfer. |
| Cancelling a currency edit restores the converted amount | `76db0a31` | `TransactionDetailViewModel.cancelEdit()` + single in-flight `convertedAmountJob`. |

**Upstream refresh backlog (97 non-parser commits, 2026-11-26).** These are the
candidates worth adapting; nothing here is ported yet. Spendly paths differ, so
each needs manual adaptation rather than a cherry-pick.

| Candidate | Upstream | Fit | Note |
|---|---|---|---|
| Wire generic suggestions + teach-message into Unrecognized SMS | `7960ba92`, `0ba72700`, plus the current flow | B | Core helpers are now in `parser-core`; this is the natural P1.1 follow-up. Needs `TaughtTemplatesStore`, `SmsInboxReader`, sheet and booking flow. |
| Budget correctness cluster | `b445d4d8`, `aa1c2ae4`, `ddc49ed8`, `e8923575`, `408d924a`, `165cf0ec`, `31d0b445`, `bde4fb1b` | B/C | Parent-category rollup, refunds off the pace line, investments excluded, card spend consistent, rollover edge cases. High user value; adapt to Spendly's budget model. |
| SMS import check-up | `ecb65041` | C | Scan records, DAO/prefs, navigation and a new screen; upstream rewrote `OptimizedSmsReaderWorker` heavily. |
| Merchant suggestions while typing | `c02f2cb6` | B | DAO query + add-screen chips; no schema change. |
| Reimbursable expenses | `7764f0ee` | C | New transaction state and UI; needs schema/backup review. |
| Refund answer in “What was this?” | `13b2e914` | A/B | Small; map to Spendly's transaction detail flow. |
| “More from” / “More in” links | `eb72bc82` | B | Transaction detail links into filtered lists. |
| Settings search | `5d4a2e73` | B | Search index over the settings hub; Spendly's settings layout differs. |
| Privacy: show hidden amounts on demand | `215e0f2f` | B | Small UI/state change; check Spendly's existing hide-amounts flow. |
| SMS scan progress polish | `9cef2313` | A/B | Small dialog/chart animation. |
| Tracking check-up widget | `0dc818e7` | B | New widget surface; depends on the SMS check-up data. |
| Insights engine / emergency runway / calendar | `cd0e759b`, `f8f530cc`, `0579a7f4` | C/L | Large analytics surface; Spendly already has an analytics redesign in the working tree. |
| Challenges, achievements, Share Studio, PDF reports/receipts | `b0a2ce43`, `3fe2d5d3`, `864679d8`, `ec0f0835`, `25fbb118` | C/L | Product-sized features; plan before porting. |
| AI app actions, AI rule editing, AI summaries | `099b1478`, `533af4fa`, `074be69a`, `0b356833` | D | Depends on the AI/relay product decision. |
| M3 redesign, mascot, motion/font work, web redesign | `8103011d`, `46a430ad`, `91a1523d`, `3191ceaf`, `b35799d5` | D | Spendly-specific design direction; do not port. |

**Suggested parser milestone**

1. Land 0.1–0.3, run `:parser-core:test`, update bank counts.
2. Land 0.4–0.5 with no UI wiring; run new unit tests.
3. Wire 1.1 to the existing Unrecognized SMS screen; ship behind a flag if needed.
4. Start 2.1/2.2 only after the pure extractor/template layer is stable.

---

## 2. Safe app ports — details

### P1.0 Budget widget snapshot redesign (done)

- **Status:** ported into the working tree on 2026-11-24; not committed yet.
- **Upstream:** redesign `6fe9fc65` (2026-10-23), earlier stale-data/theme
  fixes `1856a520` (2026-10-17), Latin digits `14b00ada`, and the refresh
  contract `33e7db79` (2026-11-13).
- **Spendly files:** `widget/BudgetWidget.kt`, new `widget/WidgetUi.kt`,
  `widget/SpendlyWidgetTheme.kt`, `widget/BudgetWidgetDataStore.kt`,
  `res/layout/widget_preview.xml`, budget strings, new `widget/WidgetRefresher.kt`
  plus its call sites.
- **Ported:** remaining/over figure, percent row, COMPACT/REGULAR/LARGE
  layouts, empty state, progress bar, limit and daily pace, savings line,
  day/night status colors at 90%/100%, DataStore `.catch`, and the budget deep
  link.
- **Kept Spendly:** existing `BudgetWidgetUpdateWorker` data/domain logic,
  currency handling, budget cycle, `EXTRA_OPEN_BUDGETS`, and bound-widget
  updates.
- **Overlapping budgets:** also ported the follow-up fix `b29e5de8`
  (2026-11-24) that stopped the widget adding every limit together. Spendly has
  no Home hero budget, so `widget/BudgetWidgetFigures.kt` shows the first
  all-spending LIMIT budget in display order and falls back to summing the
  page's LIMIT groups. A non-monthly lead still uses the page spend for the
  savings line and keeps its delta arrow. Covered by
  `BudgetWidgetFiguresTest`.
- **Skipped:** privacy masking (`af833db8`), owl mood (`d1dd595d`), and budget
  rollover (`165cf0ec`) — post-snapshot or dependent on Spendly preference work.
- **Refresh:** `WidgetRefresher` fans out to recent/budget/savings after add,
  edit, delete, undo, exclusion/transfer-kind changes, statement import, backup
  restore, currency changes, and app launch. Budget edits already enqueue the
  budget worker directly.
- **Acceptance met:** `:app:compileStandardDebugKotlin` and widget unit tests
  pass. Device check still recommended for the picker preview and theme repaint.

### P1.1 Generic SMS suggestions in Unrecognized SMS (done)

- **Upstream:** `7960ba92` — `UnrecognizedSmsScreen.kt`, `UnrecognizedSmsViewModel.kt`,
  `AddViewModel.kt`; `0ba72700` — teach-a-message.
- **Spendly files:**
  - `domain/model/SmsSuggestion.kt` (new)
  - `data/preferences/TaughtTemplatesStore.kt` (new, prefs + JSON, no backup model)
  - `data/manager/TaughtMessageBooker.kt` (new)
  - `ui/screens/unrecognized/TeachState.kt` (new, pure)
  - `ui/screens/unrecognized/TeachMessageSheet.kt` (new, simplified M3 sheet)
  - `ui/screens/unrecognized/UnrecognizedSmsViewModel.kt`
  - `ui/screens/unrecognized/UnrecognizedSmsScreen.kt`
  - `utils/UnrecognizedSmsPrefillParser.kt`
  - `presentation/add/AddViewModel.kt`
  - `app/src/test/.../unrecognized/TeachStateTest.kt` (upstream test, package renamed)
- **Approach:** each visible SMS is read twice — first by the user's taught
  templates, then by `GenericTransactionExtractor` at `SUGGEST_AT` confidence.
  A taught template wins over the generic guess. The item card shows an amount /
  merchant / type / confidence block; tapping **Review** opens Add prefilled,
  tapping **Add** books a taught suggestion directly. Nothing is saved until the
  user confirms.
- **Teach sheet:** tap the amount, merchant words and account number in the
  message; pick direction and currency; resolve a comma/dot ambiguity; the
  preview states exactly what will be saved. Saving learns the message shape and
  books the current message through it. Learned formats can be deleted from the
  sheet.
- **Booking:** `TaughtMessageBooker` goes through
  `SmsTransactionProcessor.saveParsedTransaction`, so dedupe, merchant aliases,
  categories, rules, subscriptions and balances all still apply. A card the app
  knows is flagged `isFromCard`. Failures leave the SMS in the list.
- **Prefill:** `UnrecognizedSmsPrefillParser` now prefers the generic extractor
  for amount, merchant and currency, keeping Spendly's card/transfer/investment
  bucket rules, and `AddViewModel` overlays a taught-template read when present.
- **Deliberately skipped:** upstream's suggestion notifications, `SmsInboxReader`
  inbox picker, backup export/import of templates, and the `LearnedSendersStore`
  pre-fill. Spendly already stores unmatched SMS in `unrecognized_sms`, so the
  screen itself is the suggestion surface.
- **Acceptance met:** `:app:compileStandardDebugKotlin` passes; `TeachStateTest`
  and `UnrecognizedSmsPrefillParserTest` pass. Device check recommended for the
  tap-to-select sheet and snackbar notices.

### P1.1b Auto-add messages from a taught sender (done)

- **Upstream:** `9a256a22` (2026-12-05) — `TaughtSenderAutoAddStore`, booker and
  receiver changes.
- **Spendly files:**
  - `data/preferences/TaughtSenderAutoAddStore.kt` (new; JSON map, no table)
  - `data/manager/TaughtMessageBooker.kt` (`autoAdd`, confirmation counting)
  - `receiver/SmsBroadcastReceiver.kt` (live-only auto-add after a parser miss)
  - `ui/screens/unrecognized/UnrecognizedSmsViewModel.kt` (`taughtSenders`,
    `autoAddOffers`, `setAutoAdd`, offer dismissal)
  - `ui/screens/unrecognized/UnrecognizedSmsScreen.kt` (one-time offer card)
  - `ui/screens/unrecognized/TeachMessageSheet.kt` (per-sender switch)
  - `app/src/test/.../TaughtSenderAutoAddStoreTest.kt` (new)
- **Behaviour:** opt-in per sender, off by default. Three confirmed messages
  earned from `bookMessage` show a one-time offer; turning it on stores the
  switch time. Only live messages newer than the switch, read by one of that
  sender's templates, are booked automatically, through the same
  `saveParsedTransaction` path (dedupe, aliases, rules, balances). Any text this
  sender already sent — waiting, settled or dismissed — is never auto-added.
  Removing the last template turns the sender off; a restored backup starts off.
- **Deliberately simplified:** Spendly's receiver handles SMS only (no tracked-app
  notification path here), and the scan worker stays bank-parser-only, matching
  upstream's live-only rule.
- **Acceptance met:** `:app:compileStandardDebugKotlin` passes;
  `TaughtSenderAutoAddStoreTest` and `TeachStateTest` pass.
- **Upstream note:** this is `9a256a22` from the 16 commits after `2b0ac33e`
  (upstream/main now `4c182e0c`, 2026-12-05). The parser refresh above remains
  based on `2b0ac33e` until those commits are triaged.

### P1.2 Calculator keypad

- **Upstream:** `96f6b047` — `domain/model/AmountExpression.kt`,
  `ui/components/AmountCalculatorSheet.kt`, `TransactionTabContent.kt`, test.
- **Spendly files:** `presentation/add/TransactionTabContent.kt`, `AddViewModel.kt`,
  new `domain/model/AmountExpression.kt`, new `ui/components/AmountCalculatorSheet.kt`.
- **Skip** `QuickAddActivity.kt`; Spendly has no such activity.
- **Acceptance:** `+ − × ÷`, brackets, decimal input, rounding to the currency’s
  fraction digits, invalid expression leaves the previous amount; direct typing
  still works.

### P1.3 Duplicate transaction

- **Upstream:** `a7898b6f` (2026-05-30).
- **Approach:** add a “Duplicate” action on `TransactionDetailScreen`; pass a
  `duplicateFromId` argument to Add; prefill amount/type/category/merchant/account/
  notes/splits only.
- **Do not copy:** id, timestamp, hash, refund link, loan/goal/group links, receipt
  URI, “manually edited” flags. A duplicate is a new transaction.
- **Acceptance:** duplicate opens a draft, saving creates exactly one new row, and
  cancelling creates none.

### P1.4 Editable reference number

- **Upstream:** `32ddc593` (2026-10-26).
- **Spendly files:** `TransactionTabContent.kt`, `AddViewModel.kt`,
  `TransactionDetailScreen.kt`, `TransactionDetailViewModel.kt`,
  `AddTransactionUseCase.kt`, `TransactionDao.kt`.
- **Note:** Spendly already stores `reference`; it is only displayed today.
- **Acceptance:** add + edit persist; blank normalizes to null; no duplicate
  detection regression.

### P1.5 CSV export reference column

- **Upstream:** `857b5bb0` (2026-11-18).
- **Spendly files:** `data/export/CsvExporter.kt`, `data/csv/CsvTransactionImporter.kt`,
  export tests.
- **Scope:** add Reference (and Display Alias only if/when account aliases exist).
  Keep header/order stable for existing spreadsheets; put new columns at the end.
- **Acceptance:** export → import round-trip preserves reference; old files without
  the column still import.

### P1.6 Duplicate a smart rule

- **Upstream:** `b384da57` (2026-05-30).
- **Spendly files:** `ui/screens/rules/RulesScreen.kt`, `CreateRuleScreen.kt`,
  `SpendlyNavHost.kt`, `SpendlyDestinations.kt`.
- **Approach:** add `duplicateFromRuleId`; copy conditions/actions, force a new id
  and a “(copy)” name.
- **Acceptance:** duplicate opens the editor, saving creates a separate rule;
  edits to the copy do not touch the original.

### P1.7 Quick Settings tile + launcher shortcut

- **Upstream:** `27b586f3` (2026-09-12).
- **Spendly files:** `AndroidManifest.xml`, `MainActivity.kt`, new
  `tile/QuickAddTileService.kt`, `res/drawable/ic_quick_add.xml`, `res/xml/shortcuts.xml`.
- **Skip** the iOS Back Tap files.
- **Acceptance:** tile and long-press shortcut open Add directly; back returns to
  the previous app, not a blank task.

### P1.8 Swipe-to-change-category

- **Upstream:** `94ecf009` (2026-05-23).
- **Spendly files:** `presentation/transactions/TransactionsScreen.kt`,
  `TransactionsViewModel.kt`, `TransactionDao.kt`, `TransactionRepository.kt`.
- **Approach:** port the gesture + category sheet; keep Spendly’s row layout and
  existing undo/snackbar behavior.
- **Acceptance:** swipe opens the picker, choosing a category updates one row and
  dismisses; accidental swipe can be cancelled; no change to tap behavior.

### P1.9 Number format setting

- **Upstream:** `8947990e` (2026-06-22).
- **Spendly files:** `utils/CurrencyFormatter.kt`, `UserPreferencesRepository.kt`,
  `SettingsScreen.kt`/`SettingsViewModel.kt`, `SpendlyApplication.kt`.
- **Approach:** add `NumberFormatStyle` pref (Auto/Indian/International); default
  Auto preserves today’s output. Centralize all formatting through
  `CurrencyFormatter`; do not scatter `DecimalFormat` calls.
- **Acceptance:** unit tests for 1,00,000 vs 100,000 vs 100.000; app restart keeps
  the choice; analytics/transactions/home all respect it.

### P1.10 Notification quick picker + “Not an expense”

- **Upstream:** `5271279d` (2026-05-31) and `606949c2` (2026-11-02).
- **Spendly files:** `receiver/SmsBroadcastReceiver.kt`,
  `receiver/NotificationActionReceiver.kt`, `AndroidManifest.xml`,
  `TransactionDao.kt`, `TransactionRepository.kt`, strings.
- **Approach:** add the “More categories…” activity/sheet; add
  `ACTION_EXCLUDE`/`ACTION_UNDO_EXCLUDE` mapped to Spendly’s
  `isExcludedFromTracking` (not upstream’s `excluded_from_analytics`).
- **Keep** Spendly’s existing 3-category buttons until the new picker is proven;
  add the extra action rather than replacing the notification in one step.
- **Acceptance:** “Not an expense” flips only the exclusion flag, refreshes widgets,
  and offers Undo; category picker works from the notification without opening the app.

### P1.11 Spending Pie widget

- **Upstream:** `eea6b8bc` (2026-08-10).
- **Spendly files:** new `widget/CategoryPieWidget*.kt`, manifest receiver,
  WidgetRefresher integration.
- **Approach:** copy the widget + data store; adapt theme to Spendly’s widget
  theme; reuse existing transaction queries rather than upstream’s exact queries.
- **Acceptance:** widget renders category slices + total, updates after add/edit/
  delete, respects currency and empty state.

### P1.12 Date format setting

- **Upstream:** `522deb99` (2026-10-30).
- **Scope:** 26+ screens. Do this only after centralizing date formatting in one
  Spendly utility; otherwise the port becomes a mechanical 26-file diff.
- **Acceptance:** default format unchanged; setting persists; all user-facing dates
  and CSV exports use the chosen format.

### P1.13 Reorderable Home sections

- **Upstream:** `fe321a06` (2026-11-18).
- **Spendly files:** `presentation/home/HomeScreen.kt`, `HomeViewModel.kt`,
  `UserPreferencesRepository.kt`, new `HomeSection` order pref.
- **Approach:** Spendly Home is a fixed sequence, so port the *idea* (ordered enum
  list + drag sheet), not upstream’s `HomeSections.kt` composables.
- **Acceptance:** reorder persists; all sections still render; reset-to-default works.

---

## 3. P2 — SMS learning loop and preferences

### P2.1 Teach a message (done via P1.1)

- **Upstream:** `0ba72700`.
- **Status:** the tap-to-teach flow shipped with P1.1: `TaughtTemplatesStore`
  (prefs/JSON), `TaughtMessageBooker`, `TeachState`, a simplified
  `TeachMessageSheet`, and the Unrecognized SMS screen wiring.
- **Deliberately skipped:** backup export/import of templates, the
  `SmsInboxReader` inbox picker, `LearnedSendersStore` account pre-fill, and the
  notification action. These are additive and can be picked up later without
  touching the booking path.
- **Acceptance met:** tap amount/merchant/account on an SMS, save, match a later
  message from the same sender, book it; never auto-save; a failed/OTP message
  never matches.

### P2.2 Any-app notification tracking

- **Upstream:** `6758f607`.
- **Port surface:** `TrackedNotificationAppsStore`, `TrackedAppsDialog`,
  `BankNotificationListenerService`, `UnrecognizedSmsDao/Repository`, settings.
- **Acceptance:** user picks an app; its notifications are parsed by the normal
  pipeline; allowlist can be reset; no notification content leaves the device.

### P2.3 Custom SMS scan start date

- **Upstream:** `9c102667`.
- **Port surface:** `SmsScanParamsCalculator` (pure), prefs, settings,
  `OptimizedSmsReaderWorker`, backup models.
- **Acceptance:** exact date picker; scan starts at chosen date; worker resumes
  correctly after reboot; backup restores the date.

### P2.4 Last-working-day budget cycle

- **Upstream:** `0623c2b9`.
- **Port surface:** new `WeekendCountryStore`, `BudgetCycle` logic, pay-period
  settings. Spendly has global `monthStartDay`/`budgetPeriodEndDay` prefs, not
  per-budget anchors.
- **Acceptance:** locale-aware last working day (Fri/Sat weekends); cycle ranges
  correct across month/year boundaries; existing cycles unchanged.

### P2.5 Rule import/export JSON

- **Upstream:** `2ac58471`.
- **Port surface:** `data/rules/RuleSharing.kt`, rules UI, codec tests.
- **Why P2:** Spendly’s rule model has extra action types (tags, block). The codec
  must round-trip Spendly’s model, not upstream’s exactly.
- **Acceptance:** unknown/extra fields rejected safely; import preview; duplicate
  names handled; no rule executes on import.

---

## 4. P3 — Schema-coupled work (plan before coding)

These are *not* safe drop-ins. Each needs a Room migration, backup/export changes,
and tests.

| Item | Upstream | Why it is Tier C |
|---|---|---|
| Account alias / merge / starting balance / low-balance | `ca22cae3`, `cd103a5a`, `774b8571` | New columns/merge re-targeting; account balances and analytics must stay consistent. |
| Subscription mark-paid / price-change / ENDED | `d19cc27a`, `8eed64a3`, `ff9c8e51` | New columns (`lastPaidAt`, funding account, direction, previous price), bill scheduling. |
| Recurring transaction templates | `eec18e90` | New entity + materialization worker + backup. |
| Normalized tags | `7b6161b7` | Replaces/complements comma-string tags; affects search, backup, analytics, import/export. |
| Split bill + UPI QR | `9b006965` | New `LoanShareEntity`, contacts, QR generation, loan netting. |
| Webhook sync | `ed9d6f50` | New tables + network + secret handling + user-facing config. |
| Per-budget anchors + type-aware budgets | `29de2504`, `4cecbbb2` | Budget entity/cycle changes; global prefs need migration to per-budget values. |

**Migration rule:** one feature per schema bump; add a migration test; update
`BackupModels` and `BackupImporter` in the same PR; never ship a column the backup
cannot round-trip.

---

## 5. Do-not-port list (and why)

| Upstream work | Why not a direct port |
|---|---|
| Navigation 3, predictive back, pill nav, configurable tabs | Spendly uses `navigation-compose`; upstream’s keys/routes are structurally different. Reimplement UX later if wanted. |
| Settings hub split | Upstream `SettingsPages.kt` is 1,569 lines tied to its nav/preferences; Spendly’s settings is one screen. Split only as a Spendly refactor. |
| M3 Expressive overhaul, Google Sans Flex, Mihon themes | Cross-cutting UI restyle; not a feature port. Do it as a design-system task with screenshots/tests. |
| Room 3 / KMP / `core:designsystem` / `feature:*` | Architecture migration, not a feature. Separate track. |
| AI access / MCP / relay / dashboard | Requires Pro/relay/product/security decisions; Spendly deliberately ships a BYO-key connector. |
| Pro paywall / reviews / share card | Spendly Plus covers saved monthly report filters and PDF exports. Review other upstream gates individually. |
| Crowdin i18n / RTL / per-app language | Large isolated translation track; worthwhile, but not a code-port quick win. |
| iOS Shortcuts / on-device AI chat | Only if iOS is in scope; Spendly’s iOS surface is much smaller. |

---

## 6. First three PRs (recommended)

1. **`parser-core`: add 8 bank parsers + factory + docs + tests.**
   Lowest risk, immediate bank coverage, no app coupling.
2. **`parser-core`: post-sync fixes for Axis/SBI/ICICI/HDFC/Union/Federal/
   Equitas/IDBI/City Union/Slice/NSDL + regression tests.**
   Fixes wrong parses for existing users; no schema.
3. **`parser-core`: `GenericTransactionExtractor` + `MessageTemplate` + tests.**
   Pure helpers; unlocks the Unrecognized SMS suggestion flow and teach-a-message.

Then take the P1 UX batch (calculator → duplicate → reference → CSV → quick tile).

---

## 7. How to update this list

- Tick a box only when the port is merged **and** the upstream tests pass locally.
- Add the local commit/PR next to the item.
- Update the matching row in `upstream-feature-gap-index.md`.
- If a port needs a schema change, move it to Tier C and write the migration note
  before coding.
- Re-check upstream after each sync: `git log <last-sync>..upstream/main -- parser-core`
  is the fastest way to find new parser work.
