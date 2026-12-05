# Planned Purchases

Add **Planned purchases** to Android Savings. Users enter purchases they expect to make, see the estimated month each one fits, and compare their projected savings rate with and without the purchase plan. Timing is based on tracked income and spending and a savings rate the user wants to protect.

## Savings and purchase flow

**Home** shows a Purchases shortcut alongside Prepaid, Loans, and Groups. It shows the count of open plans and opens the planner. Long-press the Home add button to find **Add purchase** in Quick actions. On first use, the editor opens after savings protection is set up.

1. **Savings** shows a Planned purchases card below the savings-rate card, with the next purchase and its estimated timing. Tap it to open the planner. Keep the two projected rates together under the same date range so they can be compared directly.
2. **Planned purchases** shows the protected savings rate, the before-and-after forecast, and the purchase queue. Each row shows the amount, estimated month, and a reason if it misses the user's preferred timing. Users can reorder the queue to see both the dates and the forecast update.
3. **Add purchase** asks for a name, estimated total price, category, and funding source. **Essential** purchases include expenses such as car servicing and insurance renewal. They can have an exact **Required by** date. **Optional** purchases can have a preferred **Needed by** month. A **Planned for** month lets the user choose when to pay within the forecast window. An essential purchase with a required date can be planned for that month or earlier.
4. **Purchase details** show the forecast impact for the chosen month and when the purchase would fit if flexible. When the purchase happens, the user can record it via the existing Add Transaction flow or link an existing expense. A purchase can also be edited, skipped, or returned to the queue.

Use the standard Savings navigation stack and a Material 3 list and editor. The empty state offers **Add purchase**. The screen states the currency, date range, and forecast basis. Use text for timing and shortfalls so they are readable without color.

## How a purchase fits

The setup asks for a **protected savings rate** and offers the percentage target from the main Savings goal as a starting value when available. The user confirms the rate for the purchase plan. They can also enter money **already set aside for purchases**, which starts at zero. This amount belongs to the whole queue and excludes money earmarked for other goals.

Schedule purchases by calendar month and label the comparison with its forecast dates. Estimate income and spending from the completed periods in the selected Savings range, using the same pay-period boundaries and salary-day overrides as Savings. Show the dates used in Forecast details. Reuse Spendly's net transaction and savings classification rules. Average spending across the completed periods, including periods without income. Prefer recurring salary history for monthly income and use observed average qualifying income as the fallback. Require two completed periods with eligible income before assigning flexible purchase months. Use the same baseline for both sides of the rate comparison. Recorded Savings figures, history, widgets, and goal reminders continue to use their existing calculation.

For each month, add the following amount to the shared purchase pool. Carry positive amounts and deficits forward.

```text
new purchase funds = forecast income − forecast ordinary spending − protected savings
protected savings  = forecast income × protected savings rate
```

The pool reserves the protected rate from each funding month's income before allocating any money to purchases. An individual purchase month or forecast range can fall below the protected rate when a purchase uses money saved before that range. The first release uses the rate set in the planner. Fixed-amount goals keep their own contribution schedule, which the user can account for by setting a higher protected rate if needed.

- **Set aside** uses the opening funds and the unused amount carried forward from earlier months. Existing purchases retain this funding source.
- **Monthly spendable** uses a single month's remaining allowance after usual spending and protected savings. It can use the current month during setup when sufficient history exists. Purchases reduce that month's remaining allowance and the amount that would have carried forward. The setup month's unused allowance stays separate from the opening funds. A required deadline whose funding month has already closed shows an explicit monthly shortfall.

- **Reserve dated essentials first.** Reserve the amount by the funding month, then charge it to the projected savings rate in the payment month. A deadline before month-end uses funds available at the end of the previous month. An overdue required purchase continues to reserve funds until it is recorded, rescheduled, or marked no longer needed. Show any shortfall against the protected rate.
- **Schedule flexible essentials ahead of optional purchases.** Within each category, use the user's priority order. For each flexible item, find the earliest month in the next 12 months where its cost can be deducted and all balances from that point to the end of the forecast stay at or above zero. Deduct that cost before evaluating the next purchase. A lower-priority item can fit sooner if its cost fits in the remaining funds without moving an already scheduled item.
- **Reserve pinned optional purchases before flexible optional purchases.** Keep them in their chosen months and show a warning when the combined plan leaves an essential purchase short.
- **Explain the result.** Use “Estimated for January”, “February · needed by January”, “Planned for January · ₹4,000 short”, and “Beyond the 12-month forecast”. Show “More income history needed” when there is insufficient history. Keep unscheduled items visible in the queue with their prices.
- **Carry funds across month changes.** Store when the planner starts and the opening amount. In the setup month, only linked purchase expenses incurred after setup debit that amount. Funding and scheduling start in the next full month. For completed funding months, replace estimates with tracked income and net spending and apply the protected rate that was in effect for that month. After funding starts, a month in progress uses the greater of actual-to-date and baseline for income and ordinary spending, plus any linked purchase spending as a separate cost. Estimate availability as of month-end. Move an elapsed pinned purchase without a linked expense into **Needs review** and ask the user to link the expense or reschedule it.

Label the timing **Estimated from tracked savings**. Funding estimates apply at month-end. Persist the inputs and derive purchase dates whenever transactions, priority, prices, settings, or the date change.

## Savings rate impact

Compare the available forecast months through the active Savings goal deadline, including the deadline month. Use the same range in the Savings preview. Keep the purchase scheduling window and show when the goal ends before or after the available forecast. Compare the same months, forecast income, and already-recorded spend on both sides. Include pinned purchases even if their month shows a shortfall. Include flexible purchases once assigned to a month in the displayed range. Let users tap a purchase to preview moving it to a different month before saving the change.

```text
Projected rate = (income − ordinary spending − recorded one-off spending − planned spending) ÷ income
Rate impact    = projected rate with purchases − projected rate without purchases
```

Display rate impact in percentage points and compute the rate from period totals. The opening purchase funds affect timing only. Money spent from those funds still appears as an expense in the month of the purchase and reduces that month's projected savings rate. Show when the resulting rate is below the user's target for the displayed range.

### Example

The first funding month is December. The monthly forecast is ₹80,000 income and ₹54,000 ordinary spending. At a 20% protected rate, ₹16,000 is reserved each month, leaving ₹10,000 per month for purchases. The opening purchase pool is ₹0.

| Month | Funds before purchases | Purchase | Funds carried forward |
| --- | ---: | --- | ---: |
| December | ₹10,000 |  | ₹10,000 |
| January | ₹20,000 | Phone · ₹18,000 | ₹2,000 |
| February | ₹12,000 | Desk · ₹12,000 | ₹0 |

The December–February projected savings rate is **32.5% without purchases** and **20.0% with purchases**, a decrease of **12.5 percentage points**. The phone fits in January. If the desk is needed by January, its row shows that the plan misses the deadline by one month. Moving the desk to the top of the queue puts it in January and moves the phone to February. The three-month rate remains 20.0% because the same amount is spent within the range.

## Recording a purchase

- Keep purchase plans separate from transaction records. Saving a plan adds an estimate to the forecast. A confirmed link completes the plan and the transaction updates the recorded savings rate.
- Require a tracked expense or card purchase in the same currency and one plan per transaction. Display the recorded amount on completion, even when it differs from the estimate. The recorded amount debits the pool once, including purchases made from opening funds in the setup month. Exclude identified one-off purchases from the ordinary-spend baseline while keeping their net amount in recorded spending and the pool reconciliation.
- If a linked transaction is deleted or becomes ineligible, ask the user to review the link. Keep the item out of the forecast until the user relinks it or restores it to the queue.
- Scope the first release to the planner currency for both actual inputs and estimates. Store the currency on plans and setup so switching the base currency can resume the corresponding queue. Display that scope in unified currency mode.

## Implementation and acceptance

Add a Room repository for purchase plans, completion links, and funding setup. Keep the scenario calculation in a pure domain use case with an explicit date input and decimal amounts. The Savings ViewModel observes the planner summary for the entry card. The planner observes transactions, plans, and settings and derives its schedule and rate comparison from the same result. Follow the existing navigation and migration patterns.

- With no purchases, the compared projected rates are equal. Adding or editing a purchase changes the scenario and the purchase calendar. Historical actuals change when an eligible transaction is recorded or updated.
- The example produces January and February, and reordering swaps those months. Adding a pinned purchase reserves its funds before flexible scheduling. Combined cost is charged once against a shared pool.
- When January starts, December's actual available funds carry forward. If December matches its forecast, the phone still fits in January. If actual funds are lower, the date or shortfall updates.
- Insufficient history, no forecast income, negative purchase funds, overdue pinned items, and an item exceeding the forecast horizon each have an explicit state.
- Linking an eligible transaction removes the estimate and reconciles against the recorded amount. Deleting or unlinking that transaction preserves a recoverable purchase record.

Existing entry points and calculation references are in [SavingsScreen](../app/src/main/java/com/spendly/tracker/ui/screens/savings/SavingsScreen.kt), [SavingsViewModel](../app/src/main/java/com/spendly/tracker/ui/screens/savings/SavingsViewModel.kt), and [SavingsRateModels](../app/src/main/java/com/spendly/tracker/ui/screens/analytics/SavingsRateModels.kt). See [navigation](navigation.md), [screen shells](scaffold-patterns.md), and [Room migrations](database-migrations.md) for implementation conventions.
