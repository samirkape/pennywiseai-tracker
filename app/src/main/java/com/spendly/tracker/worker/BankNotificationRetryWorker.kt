package com.spendly.tracker.worker

import android.content.Context
import android.util.Log
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.spendly.tracker.data.manager.SmsTransactionProcessor
import com.spendly.tracker.data.repository.BankNotificationRepository
import com.spendly.tracker.receiver.UpiNotificationParser
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import kotlinx.coroutines.CancellationException
import java.util.concurrent.TimeUnit

/**
 * Retries processing for bank notifications that previously failed.
 * Enqueued as a one-shot delayed job when a notification fails to parse.
 */
@HiltWorker
class BankNotificationRetryWorker @AssistedInject constructor(
    @Assisted appContext: Context,
    @Assisted workerParams: WorkerParameters,
    private val processor: SmsTransactionProcessor,
    private val notificationRepository: BankNotificationRepository
) : CoroutineWorker(appContext, workerParams) {

    companion object {
        private const val TAG = "BankNotifRetryWorker"
        private const val WORK_NAME = "bank_notification_retry"
        private const val NOTIFICATION_ID = "notification_id"

        fun enqueueUpi(context: Context, id: Long, postedAtMillis: Long) {
            val waitMillis = TimeUnit.MINUTES.toMillis(2)
            val remaining = (postedAtMillis + waitMillis - System.currentTimeMillis()).coerceIn(0, waitMillis)
            val request = OneTimeWorkRequestBuilder<BankNotificationRetryWorker>()
                .setInputData(workDataOf(NOTIFICATION_ID to id))
                .setInitialDelay(remaining, TimeUnit.MILLISECONDS)
                .build()
            WorkManager.getInstance(context).enqueueUniqueWork(
                "${WORK_NAME}_upi_$id", ExistingWorkPolicy.KEEP, request
            )
        }

        fun enqueue(context: Context) {
            val request = OneTimeWorkRequestBuilder<BankNotificationRetryWorker>()
                .setInitialDelay(15, TimeUnit.MINUTES)
                .build()
            WorkManager.getInstance(context)
                .enqueueUniqueWork(WORK_NAME, ExistingWorkPolicy.KEEP, request)
        }
    }

    override suspend fun doWork(): Result {
        val id = inputData.getLong(NOTIFICATION_ID, 0)
        if (id > 0) {
            return try {
                val notification = notificationRepository.getPending(id) ?: return Result.success()
                if (processor.processUpiNotification(notification)) Result.success() else Result.retry()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Failed to process UPI notification")
                Result.retry()
            }
        }

        val unprocessed = notificationRepository.getUnprocessed()
            .filterNot { UpiNotificationParser.supports(it.senderAlias) }
        if (unprocessed.isEmpty()) return Result.success()

        Log.d(TAG, "Retrying ${unprocessed.size} unprocessed notifications")

        for (notification in unprocessed) {
            try {
                val timestamp = notification.postedAt.atZone(java.time.ZoneId.systemDefault())
                    .toInstant().toEpochMilli()
                val sender = notification.senderAlias
                val body = notification.messageBody
                val result = processor.processAndSaveTransaction(sender, body, timestamp)
                if (result.success) {
                    notificationRepository.markProcessed(notification.id, result.transactionId)
                    Log.d(TAG, "Retry succeeded for notification ${notification.id}")
                }
            } catch (e: Exception) {
                Log.e(TAG, "Retry failed for notification ${notification.id}", e)
            }
        }

        return Result.success()
    }
}
