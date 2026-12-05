package com.spendly.tracker.domain.usecase

import com.spendly.tracker.data.database.dao.TransactionDao
import com.spendly.tracker.data.database.entity.TransactionEntity
import com.spendly.tracker.data.database.entity.TransactionType
import com.spendly.tracker.data.repository.TransactionRepository
import com.spendly.tracker.domain.model.rule.ActionType
import com.spendly.tracker.domain.model.rule.ConditionOperator
import com.spendly.tracker.domain.model.rule.RuleAction
import com.spendly.tracker.domain.model.rule.RuleCondition
import com.spendly.tracker.domain.model.rule.TransactionField
import com.spendly.tracker.domain.model.rule.TransactionRule
import com.spendly.tracker.domain.repository.RuleRepository
import com.spendly.tracker.domain.service.RuleEngine
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test
import java.lang.reflect.Proxy
import java.math.BigDecimal
import java.time.LocalDateTime

class ApplyRulesToPastTransactionsTest {
    private val rule = TransactionRule(
        name = "Block sample notices",
        conditions = listOf(RuleCondition(TransactionField.SMS_TEXT, ConditionOperator.CONTAINS, "Sample notice")),
        actions = listOf(RuleAction(TransactionField.CATEGORY, ActionType.BLOCK, "")),
    )
    private val rows = listOf(
        transaction(1, category = "Bills"),
        transaction(2, category = "Others").copy(isExcludedFromTracking = true),
        transaction(3, category = "Others").copy(smsBody = "Sample receipt"),
        transaction(4, category = "Others").copy(isDeleted = true),
    ).associateBy { it.id }.toMutableMap()

    private val transactionDao = stub<TransactionDao> { method, args ->
        when (method) {
            "getAllTransactions" -> flowOf(rows.values.filterNot { it.isDeleted })
            "updateTransaction" -> {
                val row = args.first() as TransactionEntity
                rows[row.id] = row
                Unit
            }
            else -> error("Unexpected transaction DAO call $method")
        }
    }
    private val useCase = ApplyRulesToPastTransactionsUseCase(
        transactionRepository = TransactionRepository(transactionDao, stub(), stub(), stub()),
        ruleRepository = stub<RuleRepository>(),
        ruleEngine = RuleEngine(),
    )

    @Test
    fun previewAndApplyAllIncludeExcludedTransactions() = runBlocking {
        val preview = useCase.previewRuleApplication(rule)

        assertEquals(3, preview.totalScanned)
        assertEquals(2, preview.totalWouldBlock)
        assertEquals(1, preview.totalUncategorizedMatched)
        assertEquals(2, useCase.applyRuleToAllTransactions(rule).totalDeleted)
        assertEquals(setOf(1L, 2L, 4L), rows.values.filter { it.isDeleted }.map { it.id }.toSet())
        assertEquals(0, useCase.previewRuleApplication(rule).totalMatched)
    }

    @Test
    fun uncategorizedApplyDeletesOnlyMatchesFromThatScope() = runBlocking {
        val result = useCase.applyRuleToUncategorizedTransactions(rule)

        assertEquals(1, result.totalDeleted)
        assertEquals(setOf(2L, 4L), rows.values.filter { it.isDeleted }.map { it.id }.toSet())
        assertEquals(1, useCase.previewRuleApplication(rule).totalWouldBlock)
    }

    private fun transaction(id: Long, category: String) = TransactionEntity(
        id = id,
        amount = BigDecimal.TEN,
        merchantName = "Sample Merchant",
        category = category,
        transactionType = TransactionType.EXPENSE,
        dateTime = LocalDateTime.of(2026, 1, 1, 10, 0),
        smsBody = "Sample notice from sender",
        transactionHash = "sample-notice-$id",
    )

    private inline fun <reified T> stub(
        crossinline handle: (String, Array<out Any?>) -> Any? = { method, _ -> error("Unexpected call $method") },
    ): T = Proxy.newProxyInstance(T::class.java.classLoader, arrayOf(T::class.java)) { _, method, args ->
        handle(method.name, args.orEmpty())
    } as T
}
