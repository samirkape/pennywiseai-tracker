package com.spendly.tracker.widget

import android.content.Context

/**
 * One call to refresh every widget that renders transaction-derived data.
 * Invoke after a transaction is added, edited or removed so the widgets do not
 * sit on a stale snapshot until their next periodic update. Each worker is
 * unique work with REPLACE policy, so rapid calls coalesce.
 */
object WidgetRefresher {

    fun refreshTransactionWidgets(context: Context) {
        val appContext = context.applicationContext
        RecentTransactionsWidgetUpdateWorker.enqueueOneShot(appContext)
        BudgetWidgetUpdateWorker.enqueueOneShot(appContext)
        SavingsWidgetUpdateWorker.enqueueOneShot(appContext)
    }
}
