package com.spendly.tracker.receiver

import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.util.Log
import com.spendly.tracker.BuildConfig
import com.spendly.tracker.data.repository.BankNotificationRepository
import com.spendly.tracker.data.repository.TransactionRepository
import com.spendly.tracker.data.manager.SmsTransactionProcessor
import com.spendly.parser.core.bank.BankParserFactory
import com.spendly.tracker.worker.BankNotificationRetryWorker
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId

/**
 * Notification listener that ingests bank app notifications and routes them
 * through the existing parser pipeline.
 */
class BankNotificationListenerService : NotificationListenerService() {

    @EntryPoint
    @InstallIn(SingletonComponent::class)
    interface NotificationListenerEntryPoint {
        fun smsTransactionProcessor(): SmsTransactionProcessor
        fun bankNotificationRepository(): BankNotificationRepository
        fun transactionRepository(): TransactionRepository
    }

    companion object {
        private const val TAG = "BankNotificationListener"
    }

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onListenerConnected() {
        val repository = EntryPointAccessors.fromApplication(
            applicationContext, NotificationListenerEntryPoint::class.java
        ).bankNotificationRepository()
        serviceScope.launch {
            try {
                for (notification in repository.getUnprocessed()) {
                    if (UpiNotificationParser.supports(notification.senderAlias)) {
                        val timestamp = notification.postedAt.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
                        BankNotificationRetryWorker.enqueueUpi(applicationContext, notification.id, timestamp)
                    }
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Failed to schedule pending UPI notifications")
            }
        }
    }

    override fun onNotificationPosted(sbn: StatusBarNotification) {
        val packageName = sbn.packageName ?: return

        if (!BankNotificationConfig.isAllowed(packageName)) {
            return
        }

        val senderAlias = BankNotificationConfig.senderAlias(packageName)
        val isUpi = UpiNotificationParser.supports(senderAlias)
        val traceUpi = BuildConfig.DEBUG && isUpi
        if (traceUpi) Log.d(TAG, "$senderAlias notification received")

        // Skip group summaries to avoid duplicate processing
        if ((sbn.notification.flags and android.app.Notification.FLAG_GROUP_SUMMARY) != 0) {
            if (traceUpi) Log.d(TAG, "$senderAlias notification ignored: group summary")
            return
        }

        val timestamp = sbn.postTime
        val body = BankNotificationConfig.extractMessage(sbn.notification, includeTitle = isUpi)
        if (body.isBlank()) {
            if (traceUpi) Log.d(TAG, "$senderAlias notification rejected: empty text")
            return
        }

        if (isUpi) {
            if (UpiNotificationParser.parse(body, senderAlias, timestamp) == null) {
                if (traceUpi) Log.d(TAG, "$senderAlias notification rejected by parser")
                return
            }
            if (traceUpi) Log.d(TAG, "$senderAlias notification parsed")
        }

        val entryPoint = EntryPointAccessors.fromApplication(
            applicationContext,
            NotificationListenerEntryPoint::class.java
        )
        val processor = entryPoint.smsTransactionProcessor()
        val notificationRepository = entryPoint.bankNotificationRepository()
        val transactionRepository = entryPoint.transactionRepository()

        serviceScope.launch {
            var notificationId: Long? = null
            try {
                notificationId = notificationRepository.logNotification(
                    packageName = packageName,
                    senderAlias = senderAlias,
                    messageBody = body,
                    postedAtMillis = timestamp
                ).takeIf { it > 0 }
            } catch (e: Exception) {
                Log.e(TAG, "Failed to store bank notification", e)
            }

            if (isUpi) {
                notificationId?.let { BankNotificationRetryWorker.enqueueUpi(applicationContext, it, timestamp) }
                if (traceUpi && notificationId != null) Log.d(TAG, "$senderAlias notification queued")
                return@launch
            }

            try {
                // Cross-dedup: check if SMS already created this transaction.
                // Parse first to get amount, then look for an existing transaction
                // with the same amount within a ±2-minute window.
                val parsed = BankParserFactory.parse(body, senderAlias, timestamp)
                if (parsed != null) {
                    val eventTime = LocalDateTime.ofInstant(
                        Instant.ofEpochMilli(timestamp), ZoneId.systemDefault()
                    )
                    val windowStart = eventTime.minusMinutes(2)
                    val windowEnd = eventTime.plusMinutes(2)
                    val existing = transactionRepository.getTransactionByAmountAndDate(
                        parsed.amount, windowStart, windowEnd
                    )
                    if (existing.any { it.bankName == parsed.bankName }) {
                        Log.d(TAG, "Notification skipped: duplicate of SMS transaction")
                        if (notificationId != null) {
                            notificationRepository.markProcessed(notificationId, null)
                        }
                        return@launch
                    }
                }

                val result = processor.processAndSaveTransaction(
                    sender = senderAlias,
                    body = body,
                    timestamp = timestamp
                )
                if (!result.success) {
                    Log.d(TAG, "Notification skipped: ${result.reason}")
                } else if (notificationId != null) {
                    notificationRepository.markProcessed(notificationId, result.transactionId)
                }
            } catch (e: Exception) {
                Log.e(TAG, "Failed to process bank notification", e)
                BankNotificationRetryWorker.enqueue(applicationContext)
            }
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        serviceScope.cancel()
    }
}
