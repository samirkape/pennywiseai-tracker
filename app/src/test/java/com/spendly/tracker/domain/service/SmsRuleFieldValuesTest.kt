package com.spendly.tracker.domain.service

import com.spendly.tracker.data.database.entity.TransactionEntity
import com.spendly.tracker.data.database.entity.TransactionType
import com.spendly.tracker.domain.model.rule.ActionType
import com.spendly.tracker.domain.model.rule.ConditionOperator
import com.spendly.tracker.domain.model.rule.RuleAction
import com.spendly.tracker.domain.model.rule.RuleCondition
import com.spendly.tracker.domain.model.rule.TransactionField
import com.spendly.tracker.domain.model.rule.TransactionRule
import org.junit.Assert.assertEquals
import org.junit.Test
import java.math.BigDecimal
import java.time.LocalDateTime

class SmsRuleFieldValuesTest {
    private val engine = RuleEngine()
    private val source = TransactionEntity(
        amount = BigDecimal("10.00"),
        merchantName = "Sample Merchant",
        category = "Others",
        transactionType = TransactionType.EXPENSE,
        dateTime = LocalDateTime.of(2026, 1, 1, 10, 15),
        smsSender = "TEST-SENDER",
        smsBody = "Sample payment received",
        bankName = "Sample Bank",
        accountNumber = "xxxx1234",
        fromAccount = "xxxx5678",
        toAccount = "xxxx9012",
        reference = "SAMPLE-REF",
        balanceAfter = BigDecimal("90.00"),
        transactionHash = "sample-sms-rule",
    )

    @Test
    fun prefilledSenderAndBankCanMatchAnotherMessage() {
        val rule = ruleMatching(TransactionField.SMS_SENDER, TransactionField.BANK_NAME)
        val later = source.copy(amount = BigDecimal("20.00"), smsBody = "Another sample payment")

        assertEquals("Shopping", engine.evaluateRules(later, later.smsBody, listOf(rule)).first.category)
        val otherSender = later.copy(smsSender = "OTHER-TEST-SENDER")
        assertEquals("Others", engine.evaluateRules(otherSender, otherSender.smsBody, listOf(rule)).first.category)
    }

    @Test
    fun optionalSmsFieldsUseTheSameValuesForPrefillAndMatching() {
        assertEquals("1234", TransactionField.ACCOUNT_LAST4.readFrom(source))
        assertEquals("5678", TransactionField.FROM_ACCOUNT_LAST4.readFrom(source))
        assertEquals("9012", TransactionField.TO_ACCOUNT_LAST4.readFrom(source))

        val rule = ruleMatching(
            TransactionField.SMS_TEXT,
            TransactionField.CURRENCY,
            TransactionField.ACCOUNT_LAST4,
            TransactionField.FROM_ACCOUNT_LAST4,
            TransactionField.TO_ACCOUNT_LAST4,
            TransactionField.REFERENCE,
            TransactionField.BALANCE_AFTER,
        )
        val restored = rule.copy(conditions = engine.deserializeConditions(engine.serializeConditions(rule.conditions)))
        assertEquals("Shopping", engine.evaluateRules(source, source.smsBody, listOf(restored)).first.category)

        val otherReference = source.copy(reference = "OTHER-TEST-REF")
        assertEquals("Others", engine.evaluateRules(otherReference, null, listOf(restored)).first.category)
    }

    private fun ruleMatching(vararg fields: TransactionField) = TransactionRule(
        name = "Sample SMS rule",
        conditions = fields.map { RuleCondition(it, ConditionOperator.EQUALS, it.readFrom(source)) },
        actions = listOf(RuleAction(TransactionField.CATEGORY, ActionType.SET, "Shopping")),
    )
}
