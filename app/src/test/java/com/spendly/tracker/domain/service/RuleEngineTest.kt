package com.spendly.tracker.domain.service

import com.spendly.tracker.data.database.entity.TransactionEntity
import com.spendly.tracker.data.database.entity.TransactionType
import com.spendly.tracker.domain.model.rule.*
import org.junit.Assert.*
import org.junit.Test
import java.math.BigDecimal
import java.time.LocalDateTime

class RuleEngineTest {
    private val engine = RuleEngine()
    private val transaction = TransactionEntity(
        amount = BigDecimal.TEN, merchantName = "Test merchant", category = "Others",
        transactionType = TransactionType.EXPENSE, dateTime = LocalDateTime.of(2026, 1, 1, 12, 0),
        smsBody = "NAV calculated. Your folio request was successfully PROCESSED.",
        transactionHash = "rule-test",
    )
    private fun rule(value: String) = TransactionRule(
        name = "Test rule",
        conditions = listOf(RuleCondition(TransactionField.SMS_TEXT, ConditionOperator.CONTAINS_ALL_WORDS, value)),
        actions = listOf(RuleAction(TransactionField.CATEGORY, ActionType.BLOCK, "")),
    )

    @Test fun allWordsBlocksWhenWordsAreSeparatedReorderedAndMixedCase() {
        assertNotNull(engine.shouldBlockTransaction(transaction, null, listOf(rule("Folio processed NAV"))))
    }
    @Test fun allWordsRequiresEveryWordAndRejectsEmptyInput() {
        for (value in listOf("Folio processed missing", "  ")) {
            assertNull(engine.shouldBlockTransaction(transaction, null, listOf(rule(value))))
        }
    }
    @Test fun phraseMatchingStillRequiresTheWholePhrase() {
        val rule = rule("Folio processed NAV").let {
            it.copy(conditions = it.conditions.map { c -> c.copy(operator = ConditionOperator.CONTAINS) })
        }
        assertNull(engine.shouldBlockTransaction(transaction, null, listOf(rule)))
    }
    @Test fun allWordsCanClearAnExistingField() {
        val rule = rule("Folio processed NAV").copy(actions = listOf(RuleAction(TransactionField.CATEGORY, ActionType.CLEAR, "")))
        val (updated, applications) = engine.evaluateRules(transaction, null, listOf(rule))
        assertEquals("", updated.category)
        assertEquals(1, applications.size)
    }
    @Test fun invalidRegexMatchesNothingInsteadOfThrowing() {
        val rule = TransactionRule(
            name = "Broken pattern",
            conditions = listOf(RuleCondition(TransactionField.MERCHANT, ConditionOperator.REGEX_MATCHES, "[")),
            actions = listOf(RuleAction(TransactionField.CATEGORY, ActionType.SET, "Broken")),
        )
        val (updated, applications) = engine.evaluateRules(transaction, null, listOf(rule))
        assertEquals("Others", updated.category)
        assertTrue(applications.isEmpty())
    }
}
