package com.spendly.tracker.connector.data.analysis

import com.spendly.tracker.connector.domain.Beneficiary
import com.spendly.tracker.connector.domain.ExpenseBehaviour
import com.spendly.tracker.connector.domain.FinancialType
import com.spendly.tracker.connector.domain.PaymentMethod
import com.spendly.tracker.connector.domain.Recurrence
import com.spendly.tracker.connector.domain.SpendingFlexibility
import com.spendly.tracker.connector.domain.SpendingNature
import com.spendly.tracker.data.database.entity.TransactionEntity
import com.spendly.tracker.data.database.entity.TransactionType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.math.BigDecimal
import java.time.LocalDateTime

class TransactionClassifierTest {

    private fun tx(
        type: TransactionType = TransactionType.EXPENSE,
        merchant: String = "Store",
        category: String = "Shopping",
        description: String? = null,
        smsBody: String? = null,
        reference: String? = null
    ) = TransactionEntity(
        id = 1,
        amount = BigDecimal("100.00"),
        merchantName = merchant,
        category = category,
        transactionType = type,
        dateTime = LocalDateTime.of(2026, 3, 10, 12, 0),
        transactionHash = "h1",
        description = description,
        smsBody = smsBody,
        reference = reference
    )

    // ---- Payment method -----------------------------------------------------

    @Test
    fun creditCardRowsArePaidByCreditCard() {
        assertEquals(
            PaymentMethod.CREDIT_CARD,
            TransactionClassifier.paymentMethod(tx(type = TransactionType.CREDIT))
        )
    }

    @Test
    fun upiIsDetectedFromTheTransactionText() {
        assertEquals(
            PaymentMethod.UPI,
            TransactionClassifier.paymentMethod(tx(smsBody = "Rs 500 debited via UPI"))
        )
        assertEquals(
            PaymentMethod.UPI,
            TransactionClassifier.paymentMethod(tx(merchant = "Paytm"))
        )
    }

    @Test
    fun debitCardAndCashAreDetected() {
        assertEquals(
            PaymentMethod.DEBIT_CARD,
            TransactionClassifier.paymentMethod(tx(smsBody = "Debit Card Txn at Store"))
        )
        assertEquals(
            PaymentMethod.CASH,
            TransactionClassifier.paymentMethod(tx(smsBody = "ATM withdrawal"))
        )
    }

    @Test
    fun unknownIsReportedWhenNothingSays() {
        assertEquals(
            PaymentMethod.UNKNOWN,
            TransactionClassifier.paymentMethod(tx(merchant = "Corner Store"))
        )
    }

    @Test
    fun transfersAreBankTransfers() {
        assertEquals(
            PaymentMethod.BANK_TRANSFER,
            TransactionClassifier.paymentMethod(tx(type = TransactionType.TRANSFER))
        )
    }

    // ---- Refunds ------------------------------------------------------------

    @Test
    fun aLinkedRefundIsRecognised() {
        val refund = tx(type = TransactionType.INCOME).copy(refundOfTransactionId = 7L)
        assertTrue(TransactionClassifier.isLinkedRefund(refund))
    }

    @Test
    fun anUnlinkedRefundIsRecognisedFromItsWording() {
        assertTrue(
            TransactionClassifier.looksLikeRefund(
                tx(type = TransactionType.INCOME, merchant = "Corp Refund Desk")
            )
        )
        assertTrue(
            TransactionClassifier.looksLikeRefund(
                tx(type = TransactionType.INCOME, merchant = "Insurance Reimbursement")
            )
        )
    }

    @Test
    fun ordinaryIncomeIsNotMistakenForARefund() {
        assertTrue(
            !TransactionClassifier.looksLikeRefund(
                tx(type = TransactionType.INCOME, merchant = "Employer Payroll")
            )
        )
    }

    @Test
    fun aReversalIsNotARefund() {
        val reversal = tx(type = TransactionType.INCOME, merchant = "Amount reversed")
        assertTrue(TransactionClassifier.isReversal(reversal))
        assertTrue(!TransactionClassifier.looksLikeRefund(reversal))
    }

    @Test
    fun healthcareRefundsAreRecognisedByTheOriginalCategory() {
        val original = tx(category = "Healthcare")
        val refund = tx(type = TransactionType.INCOME)
        assertEquals(
            com.spendly.tracker.connector.domain.RefundKind.HEALTHCARE_INSURANCE_REIMBURSEMENT,
            TransactionClassifier.kindOfLinkedRefund(refund, original)
        )
    }

    // ---- Classification dimensions ------------------------------------------

    @Test
    fun categoriesCarryTheirSpendingNature() {
        assertEquals(
            SpendingNature.ESSENTIAL,
            SpendingCategoryClassifier.natureOf("Groceries")
        )
        assertEquals(
            SpendingNature.LIFESTYLE,
            SpendingCategoryClassifier.natureOf("Food & Dining")
        )
        assertEquals(
            SpendingNature.OBLIGATION,
            SpendingCategoryClassifier.natureOf("Credit Card Payment")
        )
        assertEquals(
            SpendingNature.INVESTMENT,
            SpendingCategoryClassifier.natureOf("Investments")
        )
        assertEquals(
            SpendingNature.UNKNOWN,
            SpendingCategoryClassifier.natureOf("")
        )
        assertEquals(
            SpendingNature.UNKNOWN,
            SpendingCategoryClassifier.natureOf("Zorblax")
        )
    }

    @Test
    fun groceriesAreEssentialButSemiDiscretionary() {
        val classification = SpendingCategoryClassifier.classify("Groceries", "BigBasket")

        assertEquals(SpendingNature.ESSENTIAL, classification.nature)
        assertEquals(SpendingFlexibility.SEMI_DISCRETIONARY, classification.flexibility)
        assertEquals(Beneficiary.HOUSEHOLD, classification.beneficiary)
        assertEquals("groceries", classification.subcategory)
    }

    @Test
    fun medicineIsEssentialAndNotDiscretionary() {
        val classification = SpendingCategoryClassifier.classify("Healthcare", "Netmeds")

        assertEquals(SpendingNature.ESSENTIAL, classification.nature)
        assertEquals(SpendingFlexibility.NON_DISCRETIONARY, classification.flexibility)
        assertEquals("pharmacy", classification.subcategory)
    }

    @Test
    fun streamingIsLifestyleAndRecurring() {
        val classification = SpendingCategoryClassifier.classify("Entertainment", "Netflix")

        assertEquals(SpendingNature.LIFESTYLE, classification.nature)
        assertEquals(SpendingFlexibility.DISCRETIONARY, classification.flexibility)
        assertEquals(Recurrence.RECURRING, classification.recurrence)
        assertEquals("streaming", classification.subcategory)
    }

    @Test
    fun aHospitalBillIsEssentialAndOneOffAtTheSameTime() {
        val classification = SpendingCategoryClassifier.classify("Healthcare", "Apollo Hospital")

        assertEquals(SpendingNature.ESSENTIAL, classification.nature)
        assertEquals(Recurrence.ONE_OFF, classification.recurrence)
    }

    @Test
    fun rentIsAnObligationRatherThanLifestyle() {
        val classification = SpendingCategoryClassifier.classify("Rent", "Landlord")

        assertEquals(SpendingNature.OBLIGATION, classification.nature)
        assertEquals(SpendingFlexibility.NON_DISCRETIONARY, classification.flexibility)
        assertEquals(Beneficiary.HOUSEHOLD, classification.beneficiary)
        assertEquals(Recurrence.RECURRING, classification.recurrence)
    }

    @Test
    fun aMarketplaceStaysUnknownUntilTheItemIsKnown() {
        val classification = SpendingCategoryClassifier.classify("Shopping", "Amazon")

        assertEquals(SpendingNature.UNKNOWN, classification.nature)
        assertEquals(SpendingFlexibility.UNKNOWN, classification.flexibility)
        assertEquals(Beneficiary.UNKNOWN, classification.beneficiary)
        assertEquals("marketplace", classification.subcategory)
    }

    @Test
    fun firstCryIsForTheChildWithoutGuessingEssentialOrLifestyle() {
        val classification = SpendingCategoryClassifier.classify("Shopping", "FirstCry")

        assertEquals(SpendingNature.UNKNOWN, classification.nature)
        assertEquals(Beneficiary.CHILD, classification.beneficiary)
        assertEquals("baby_products", classification.subcategory)
    }

    @Test
    fun personalNamesAreNeverInferredAsABeneficiary() {
        val classification = SpendingCategoryClassifier.classify("Shopping", "Amazon")

        assertEquals(Beneficiary.UNKNOWN, classification.beneficiary)
    }

    @Test
    fun categoriesCarryTheirBehaviour() {
        assertEquals(
            ExpenseBehaviour.VARIABLE,
            SpendingCategoryClassifier.behaviour("Groceries")
        )
        assertEquals(
            ExpenseBehaviour.FIXED,
            SpendingCategoryClassifier.behaviour("Bills & Utilities")
        )
        assertEquals(
            ExpenseBehaviour.OCCASIONAL,
            SpendingCategoryClassifier.behaviour("Healthcare")
        )
        assertEquals(
            ExpenseBehaviour.UNKNOWN,
            SpendingCategoryClassifier.behaviour("Zorblax")
        )
    }

    @Test
    fun aRepeatingMerchantBecomesAFixedCost() {
        assertEquals(
            ExpenseBehaviour.FIXED,
            SpendingCategoryClassifier.behaviour("Food & Dining", occurrences = 3)
        )
    }

    // ---- Persisted user overrides -------------------------------------------

    @Test
    fun aStoredOverrideWinsOverTheInference() {
        val transaction = tx(merchant = "Amazon", category = "Shopping").copy(
            spendingNatureOverride = SpendingNature.ESSENTIAL,
            spendingFlexibilityOverride = SpendingFlexibility.NON_DISCRETIONARY,
            beneficiaryOverride = Beneficiary.CHILD,
            recurrenceOverride = Recurrence.ONE_OFF,
            subcategoryOverride = "medicine",
        )

        val classification = TransactionClassifier.classificationOf(
            transaction,
            FinancialType.EXPENSE,
            merchantOccurrences = 1,
        )

        assertEquals(SpendingNature.ESSENTIAL, classification.nature)
        assertEquals(SpendingFlexibility.NON_DISCRETIONARY, classification.flexibility)
        assertEquals(Beneficiary.CHILD, classification.beneficiary)
        assertEquals(Recurrence.ONE_OFF, classification.recurrence)
        assertEquals("medicine", classification.subcategory)
    }

    @Test
    fun missingOverridesStillUseTheClassifier() {
        val transaction = tx(merchant = "Amazon", category = "Shopping")

        val classification = TransactionClassifier.classificationOf(
            transaction,
            FinancialType.EXPENSE,
            merchantOccurrences = 1,
        )

        assertEquals(SpendingNature.UNKNOWN, classification.nature)
        assertEquals(SpendingFlexibility.UNKNOWN, classification.flexibility)
        assertEquals(Beneficiary.UNKNOWN, classification.beneficiary)
    }

    @Test
    fun eachOverrideIsAppliedIndependently() {
        val transaction = tx(merchant = "Netflix", category = "Entertainment").copy(
            beneficiaryOverride = Beneficiary.HOUSEHOLD,
        )

        val classification = TransactionClassifier.classificationOf(
            transaction,
            FinancialType.EXPENSE,
            merchantOccurrences = 1,
        )

        // Only the beneficiary was corrected; the rest is still inferred.
        assertEquals(SpendingNature.LIFESTYLE, classification.nature)
        assertEquals(SpendingFlexibility.DISCRETIONARY, classification.flexibility)
        assertEquals(Beneficiary.HOUSEHOLD, classification.beneficiary)
        assertEquals(Recurrence.RECURRING, classification.recurrence)
    }
}
