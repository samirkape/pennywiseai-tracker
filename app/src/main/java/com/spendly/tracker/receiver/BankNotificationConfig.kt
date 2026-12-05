package com.spendly.tracker.receiver

import android.app.Notification

/**
 * Configuration and helpers for ingesting bank notifications.
 *
 * Only notifications from the allowed package list are processed for
 * transaction parsing to preserve user privacy.
 */
object BankNotificationConfig {

    private val allowedPackages: Map<String, String> = mapOf(
        // Faysal Bank (Pakistan) – alias must match FaysalBankParser.canHandle()
        "com.avanza.ambitwizfbl" to "FaysalBank",
        // Dubai First (UAE credit cards, a FAB brand) – alias must match DubaiFirstParser.canHandle()
        "com.bankfab.pbg.ae.dubaifirst" to "DubaiFirst",
        "com.phonepe.app" to UpiNotificationParser.PHONE_PE,
        "com.google.android.apps.nbu.paisa.user" to UpiNotificationParser.GOOGLE_PAY
    )

    fun isAllowed(packageName: String): Boolean =
        allowedPackages.containsKey(packageName.lowercase())

    fun senderAlias(packageName: String): String =
        allowedPackages[packageName.lowercase()] ?: packageName

    fun extractMessage(notification: Notification, includeTitle: Boolean = false): String {
        val extras = notification.extras ?: return ""

        if (includeTitle) {
            val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()?.trim()
            val body = (extras.getCharSequence(Notification.EXTRA_BIG_TEXT)?.takeIf { it.isNotBlank() }
                ?: extras.getCharSequence(Notification.EXTRA_TEXT))?.toString()?.trim()
            return listOfNotNull(title, body).filter { it.isNotBlank() }.distinct().joinToString("\n")
        }

        val textParts = buildList {
            extras.getCharSequence(Notification.EXTRA_BIG_TEXT)?.let { add(it) }
            extras.getCharSequenceArray(Notification.EXTRA_TEXT_LINES)?.forEach { add(it) }
            extras.getCharSequence(Notification.EXTRA_TEXT)?.let { add(it) }
            extras.getCharSequence(Notification.EXTRA_SUMMARY_TEXT)?.let { add(it) }
        }

        if (textParts.isNotEmpty()) {
            val merged = textParts.joinToString("\n") { it.toString() }.trim()
            if (merged.isNotBlank()) return merged
        }

        return extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()?.trim().orEmpty()
    }
}
