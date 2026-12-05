package com.spendly.tracker.data.repository

import com.spendly.tracker.data.database.dao.BankNotificationDao
import com.spendly.tracker.data.database.entity.BankNotificationEntity
import com.spendly.tracker.receiver.UpiNotificationParser
import java.security.MessageDigest
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class BankNotificationRepository @Inject constructor(
    private val dao: BankNotificationDao
) {

    suspend fun logNotification(
        packageName: String,
        senderAlias: String,
        messageBody: String,
        postedAtMillis: Long
    ): Long {
        val postedAt = LocalDateTime.ofInstant(
            Instant.ofEpochMilli(postedAtMillis),
            ZoneId.systemDefault()
        )

        // Distinct UPI payments can have identical wording within the same minute.
        val timeBucket = if (UpiNotificationParser.supports(senderAlias)) {
            postedAtMillis
        } else {
            postedAtMillis / 60_000
        }
        val messageHash = hash("$packageName|$senderAlias|$timeBucket|$messageBody")

        val entity = BankNotificationEntity(
            packageName = packageName,
            senderAlias = senderAlias,
            messageBody = messageBody,
            messageHash = messageHash,
            postedAt = postedAt
        )

        return dao.insert(entity)
    }

    suspend fun markProcessed(id: Long, transactionId: Long?) {
        dao.updateStatus(id, processed = true, transactionId = transactionId)
    }

    suspend fun getUnprocessed(): List<BankNotificationEntity> =
        dao.getUnprocessed()

    suspend fun getPending(id: Long): BankNotificationEntity? = dao.getPending(id)

    suspend fun hasLinkedUpiNotification(id: Long): Boolean =
        dao.hasLinkedNotification(id, UpiNotificationParser.senders)

    private fun hash(input: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
        val bytes = digest.digest(input.toByteArray())
        return bytes.joinToString("") { "%02x".format(it) }
    }
}
