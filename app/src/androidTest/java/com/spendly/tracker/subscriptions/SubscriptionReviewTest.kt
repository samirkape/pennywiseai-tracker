package com.spendly.tracker.subscriptions

import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.spendly.parser.core.MandateInfo
import com.spendly.tracker.data.database.SpendlyDatabase
import com.spendly.tracker.data.database.entity.TransactionEntity
import com.spendly.tracker.data.database.entity.TransactionType
import com.spendly.tracker.data.repository.SubscriptionRepository
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.math.BigDecimal
import java.time.LocalDate
import java.time.LocalDateTime

@RunWith(AndroidJUnit4::class)
class SubscriptionReviewTest {
    private lateinit var database: SpendlyDatabase
    private lateinit var repository: SubscriptionRepository

    @Before
    fun setup() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        database = Room.inMemoryDatabaseBuilder(context, SpendlyDatabase::class.java).build()
        repository = SubscriptionRepository(database, database.subscriptionDao(), database.transactionDao())
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun mandateRequiresApprovalAndLaterEvidenceUpdatesTheApprovedSubscription() = runBlocking {
        val now = LocalDateTime.now().withNano(0)
        detectMandate(now)
        detectMandate(now)

        assertTrue(repository.getActiveSubscriptions().first().isEmpty())
        val suggestion = repository.observeSuggestions().first().single()
        assertTrue(repository.addSuggestion(suggestion.key, suggestion.observedAt))
        assertTrue(repository.observeSuggestions().first().isEmpty())

        detectMandate(now.plusDays(1), BigDecimal("140"))
        val approved = repository.getActiveSubscriptions().first().single()
        assertEquals(0, BigDecimal("140").compareTo(approved.amount))
        assertTrue(repository.observeSuggestions().first().isEmpty())
    }

    @Test
    fun skipDismissesReplayAndIgnoreAlsoDismissesFreshEvidence() = runBlocking {
        val now = LocalDateTime.now().withNano(0)
        detectMandate(now)
        val skipped = repository.observeSuggestions().first().single()
        repository.dismissSuggestion(skipped.key, skipped.observedAt, ignoreForever = false)
        detectMandate(now)
        assertTrue(repository.observeSuggestions().first().isEmpty())

        detectMandate(now.plusDays(2))
        val next = repository.observeSuggestions().first().single()
        assertEquals(skipped.key, next.key)
        repository.dismissSuggestion(next.key, next.observedAt, ignoreForever = true)
        detectMandate(now.plusDays(3), amount = BigDecimal("200"))

        assertTrue(repository.observeSuggestions().first().isEmpty())
        assertTrue(repository.getActiveSubscriptions().first().isEmpty())
    }

    @Test
    fun repeatedPaymentsStayUntrackedUntilTheirSuggestionIsAdded() = runBlocking {
        val today = LocalDate.now()
        for (offset in listOf(60L, 30L, 0L)) {
            val transaction = TransactionEntity(
                merchantName = "Example Streaming",
                amount = BigDecimal("150"),
                currency = "INR",
                category = "Others",
                transactionType = TransactionType.EXPENSE,
                dateTime = today.minusDays(offset).atStartOfDay(),
                transactionHash = "subscription-review-fixture-$offset"
            )
            val id = database.transactionDao().insertTransaction(transaction)
            repository.considerSubscriptionCharge(transaction.copy(id = id))
            assertFalse(database.transactionDao().getTransactionById(id)!!.isRecurring)
        }

        assertTrue(repository.getActiveSubscriptions().first().isEmpty())
        val suggestion = repository.observeSuggestions().first().single()
        val transactionId = requireNotNull(suggestion.transactionId)
        assertTrue(repository.addSuggestion(suggestion.key, suggestion.observedAt))
        assertTrue(database.transactionDao().getTransactionById(transactionId)!!.isRecurring)
        assertEquals("Example Streaming", repository.getActiveSubscriptions().first().single().merchantName)
    }

    private suspend fun detectMandate(observedAt: LocalDateTime, amount: BigDecimal = BigDecimal("120")) {
        val info = object : MandateInfo {
            override val amount = amount
            override val nextDeductionDate: String? = null
            override val merchant = "Example Mandate"
            override val umn = "fixture-mandate"
        }
        repository.considerSubscriptionMandate(info, "Example Bank", "INR", observedAt, "Fixture")
    }
}
