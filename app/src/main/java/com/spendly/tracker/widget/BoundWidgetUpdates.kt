package com.spendly.tracker.widget

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.GlanceAppWidgetReceiver

internal suspend fun GlanceAppWidgetReceiver.updateBoundWidgets(
    context: Context,
    beforeUpdate: suspend (Int) -> Unit = {},
) {
    // Use Android's provider binding so a stale Glance class mapping cannot cross widget types.
    val provider = ComponentName(context, javaClass)
    val appWidgetIds = AppWidgetManager.getInstance(context).getAppWidgetIds(provider)
    val manager = GlanceAppWidgetManager(context)
    for (appWidgetId in appWidgetIds) {
        val glanceId = try {
            manager.getGlanceIdBy(appWidgetId)
        } catch (_: IllegalArgumentException) {
            // The launcher removed the widget after we fetched the IDs.
            continue
        }
        beforeUpdate(appWidgetId)
        glanceAppWidget.update(context, glanceId)
    }
}
