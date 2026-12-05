package com.spendly.tracker.widget

import android.appwidget.AppWidgetManager
import android.content.Context
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver

class BudgetWidgetReceiver : GlanceAppWidgetReceiver() {

    override val glanceAppWidget: GlanceAppWidget = BudgetWidget()

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        super.onUpdate(context, appWidgetManager, appWidgetIds)
        BudgetWidgetUpdateWorker.enqueueOneShot(context)
    }

    override fun onEnabled(context: Context) {
        super.onEnabled(context)
        BudgetWidgetUpdateWorker.enqueuePeriodicUpdate(context)
        BudgetWidgetUpdateWorker.enqueueOneShot(context)
    }

    override fun onDisabled(context: Context) {
        super.onDisabled(context)
        BudgetWidgetUpdateWorker.cancelPeriodicUpdate(context)
    }
}
