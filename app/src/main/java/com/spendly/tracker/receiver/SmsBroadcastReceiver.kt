package com.spendly.tracker.receiver

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.provider.Telephony
import android.util.Log
import androidx.core.app.NotificationCompat
import com.spendly.tracker.MainActivity
import com.spendly.tracker.SpendlyApplication
import com.spendly.tracker.R
import com.spendly.tracker.data.manager.SmsTransactionProcessor
import com.spendly.tracker.data.manager.TaughtMessageBooker
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * BroadcastReceiver that intercepts incoming SMS messages in real-time
 * and processes them for transaction data using the shared SmsTransactionProcessor.
 */
class SmsBroadcastReceiver : BroadcastReceiver() {

    @EntryPoint
    @InstallIn(SingletonComponent::class)
    interface SmsBroadcastReceiverEntryPoint {
        fun smsTransactionProcessor(): SmsTransactionProcessor
        fun transactionRepository(): com.spendly.tracker.data.repository.TransactionRepository
        fun taughtMessageBooker(): TaughtMessageBooker
    }

    companion object {
        private const val TAG = "SmsBroadcastReceiver"
        const val ACTION_EDIT_TRANSACTION = "com.spendly.tracker.ACTION_EDIT_TRANSACTION"
        const val EXTRA_TRANSACTION_ID = "transaction_id"
        const val CHANNEL_ID = "transaction_notifications"
        const val CHANNEL_NAME = "Transaction Notifications"
    }

    private val receiverScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Telephony.Sms.Intents.SMS_RECEIVED_ACTION) {
            return
        }

        val messages = Telephony.Sms.Intents.getMessagesFromIntent(intent)
        if (messages.isNullOrEmpty()) {
            return
        }

        // Combine multi-part SMS messages with their timestamps
        data class SmsData(val body: StringBuilder, var timestamp: Long)
        val smsMap = mutableMapOf<String, SmsData>()
        for (message in messages) {
            val sender = message.originatingAddress ?: continue
            val body = message.messageBody ?: continue
            val timestamp = message.timestampMillis

            val existing = smsMap.getOrPut(sender) { SmsData(StringBuilder(), timestamp) }
            existing.body.append(body)
            // Use the earliest timestamp for multi-part messages
            if (timestamp < existing.timestamp) {
                existing.timestamp = timestamp
            }
        }

        // Keep the process alive until async processing finishes (required on Android 8+).
        val pendingResult = goAsync()

        receiverScope.launch {
            try {
                val entryPoint = EntryPointAccessors.fromApplication(
                    context.applicationContext,
                    SmsBroadcastReceiverEntryPoint::class.java
                )
                val processor = entryPoint.smsTransactionProcessor()

                for ((sender, smsData) in smsMap) {
                    val body = smsData.body.toString()
                    val timestamp = smsData.timestamp
                    Log.d(TAG, "Received SMS from: $sender at timestamp: $timestamp")
                    processIncomingSms(context, processor, sender, body, timestamp)
                }
            } finally {
                pendingResult.finish()
            }
        }
    }

    private suspend fun processIncomingSms(
        context: Context,
        processor: SmsTransactionProcessor,
        sender: String,
        body: String,
        timestamp: Long,
    ) {
        try {
            val result = processor.processAndSaveTransaction(sender, body, timestamp)

            if (result.success && result.transactionId != null) {
                Log.d(TAG, "Transaction saved with ID: ${result.transactionId}")
                announceSaved(context, result.transactionId)
            } else {
                Log.d(TAG, "Transaction not saved: ${result.reason}")
                // A taught sender the user switched automatic adding on for: book it on its own
                // through the same path, then announce it like any other saved transaction.
                val added = autoAddTaught(context, sender, body, timestamp)
                if (added?.success == true && added.transactionId != null) {
                    Log.d(TAG, "Taught message saved with ID: ${added.transactionId}")
                    announceSaved(context, added.transactionId)
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error processing SMS", e)
        }
    }

    /**
     * A message a taught template reads, from a sender the user switched automatic adding on for.
     * Null means it stays a suggestion (or was already handled); the switch, template and
     * duplicate checks all live in [TaughtMessageBooker.autoAdd].
     */
    private suspend fun autoAddTaught(
        context: Context,
        sender: String,
        body: String,
        timestamp: Long,
    ): SmsTransactionProcessor.ProcessingResult? = try {
        val booker = EntryPointAccessors.fromApplication(
            context.applicationContext,
            SmsBroadcastReceiverEntryPoint::class.java
        ).taughtMessageBooker()
        booker.autoAdd(sender, body, timestamp)
    } catch (e: Exception) {
        Log.e(TAG, "Couldn't auto-add a taught message", e)
        null
    }

    /** The notification that follows a saved transaction, whatever path booked it. */
    private suspend fun announceSaved(context: Context, transactionId: Long) {
        if (isAppInForeground(context)) return

        val entryPoint = EntryPointAccessors.fromApplication(
            context.applicationContext,
            SmsBroadcastReceiverEntryPoint::class.java
        )
        val repository = entryPoint.transactionRepository()
        val savedTransaction = repository.getTransactionById(transactionId) ?: return

        showTransactionNotification(
            context = context,
            transactionId = transactionId,
            amount = savedTransaction.amount.toString(),
            // The SAVED row's merchant (already case-normalized and alias-/rule-resolved).
            merchant = savedTransaction.merchantName,
            type = savedTransaction.transactionType.name,
            bankName = savedTransaction.bankName ?: "Bank",
            category = savedTransaction.category,
            repository = repository,
        )
    }

    private fun isAppInForeground(context: Context): Boolean {
        return try {
            val application = context.applicationContext as? SpendlyApplication
            application?.isAppInForeground ?: false
        } catch (e: Exception) {
            false
        }
    }

    private fun showTransactionNotification(
        context: Context,
        transactionId: Long,
        amount: String,
        merchant: String,
        type: String,
        bankName: String,
        category: String,
        repository: com.spendly.tracker.data.repository.TransactionRepository
    ) {
        receiverScope.launch {
            try {
                val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

                // Create notification channel
                val channel = NotificationChannel(
                    CHANNEL_ID,
                    CHANNEL_NAME,
                    NotificationManager.IMPORTANCE_DEFAULT
                ).apply {
                    description = "Notifications for new transactions"
                }
                notificationManager.createNotificationChannel(channel)

                // Create intent to open transaction detail
                val intent = Intent(context, MainActivity::class.java).apply {
                    action = ACTION_EDIT_TRANSACTION
                    putExtra(EXTRA_TRANSACTION_ID, transactionId)
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                }

                val pendingIntent = PendingIntent.getActivity(
                    context,
                    transactionId.toInt(),
                    intent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )

                // Format notification content
                val typeEmoji = when (type) {
                    "EXPENSE" -> "💸"
                    "INCOME" -> "💰"
                    "CREDIT" -> "💳"
                    "TRANSFER" -> "🔄"
                    "INVESTMENT" -> "📈"
                    else -> "💵"
                }

                val title = "$typeEmoji $amount - $merchant"
                val content = "$category • $bankName"

                // Get top 3 categories by usage (personalized for user)
                val topCategories = try {
                    repository.getTopCategoriesByUsage(3)
                } catch (e: Exception) {
                    Log.e(TAG, "Error fetching top categories", e)
                    // Fallback to common categories
                    listOf("Food & Dining", "Shopping", "Transportation")
                }

                // Build notification with category quick actions
                val notificationBuilder = NotificationCompat.Builder(context, CHANNEL_ID)
                    .setSmallIcon(R.drawable.ic_launcher_foreground)
                    .setContentTitle(title)
                    .setContentText(content)
                    .setPriority(NotificationCompat.PRIORITY_DEFAULT)
                    .setContentIntent(pendingIntent)
                    .setAutoCancel(true)

                // Add quick action buttons for top categories (only if different from current)
                val notificationId = transactionId.toInt()
                topCategories.filter { it != category }.take(3).forEachIndexed { index, topCategory ->
                    val categoryIntent = Intent(context, NotificationActionReceiver::class.java).apply {
                        action = NotificationActionReceiver.ACTION_CHANGE_CATEGORY
                        putExtra(NotificationActionReceiver.EXTRA_TRANSACTION_ID, transactionId)
                        putExtra(NotificationActionReceiver.EXTRA_NOTIFICATION_ID, notificationId)
                        putExtra(NotificationActionReceiver.EXTRA_NEW_CATEGORY, topCategory)
                    }

                    val categoryPendingIntent = PendingIntent.getBroadcast(
                        context,
                        transactionId.toInt() + index + 1, // Unique request code
                        categoryIntent,
                        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                    )

                    notificationBuilder.addAction(
                        0, // No icon for actions
                        topCategory,
                        categoryPendingIntent
                    )
                }

                val notification = notificationBuilder.build()
                notificationManager.notify(notificationId, notification)
            } catch (e: Exception) {
                Log.e(TAG, "Error showing notification", e)
            }
        }
    }
}
