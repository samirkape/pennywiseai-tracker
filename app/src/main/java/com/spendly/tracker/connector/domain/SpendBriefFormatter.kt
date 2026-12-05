package com.spendly.tracker.connector.domain

import java.math.BigDecimal
import java.math.RoundingMode
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Renders a [SpendAnalysis] as a portable text brief the user can hand to any AI app.
 *
 * The data section is byte-for-byte the payload the connector sends over the network,
 * so both paths expose exactly the same aggregated figures.
 */
object SpendBriefFormatter {

    /** Column order of the per-transaction rows. */
    private val TRANSACTION_COLUMNS = listOf(
        "transaction_id",
        "date",
        "type",
        "amount",
        "currency",
        "category",
        "subcategory",
        "merchant_original",
        "merchant_normalized",
        "payment_method",
        "account_alias",
        "tag",
        "linked_transaction_id",
        "notes",
        "nature",
        "flexibility",
        "beneficiary",
        "recurrence",
        "behaviour",
        "refund_kind",
        "refund_status"
    )

    fun format(
        analysis: SpendAnalysis,
        question: String = "",
        transactions: List<TransactionBrief> = emptyList(),
        generatedAt: LocalDateTime = LocalDateTime.now()
    ): String = buildString {
        appendLine("SPENDLY SPENDING BRIEF")
        appendLine("Generated: ${generatedAt.format(TIMESTAMP)}")
        appendLine()
        appendLine("ABOUT THIS FILE")
        appendLine("Aggregated spending totals for one period, computed on the device.")
        appendLine("Amounts are plain decimals in the currency named below; dates are ISO (YYYY-MM-DD).")
        appendLine()
        appendLine("HOW THE NUMBERS ARE BUILT")
        appendLine("- gross_expense is every spending row in the period, before refunds.")
        appendLine("- refunds_received is money received back (refunds, returns, insurance")
        appendLine("  reimbursements, card cashback). Reimbursements are never income.")
        appendLine("- net_expense is gross_expense minus refunds_received.")
        appendLine("- A refund is linked to the expense it reverses when the original is in")
        appendLine("  the period; otherwise it is reported as an unmatched refund.")
        appendLine("- A refund counts in the period it was received, so a refund that arrives")
        appendLine("  after this period is not deducted yet.")
        appendLine("- Spending excludes transfers, credit card bill payments, investments and")
        appendLine("  loan-linked rows; those are reported separately under MONEY_MOVED.")
        appendLine("- A credit card purchase counts as spending; the card bill payment that")
        appendLine("  settles it does not, so the same money is never counted twice.")
        appendLine("- type is the financial treatment of the row (expense, income, refund,")
        appendLine("  transfer, investment, loan_payment, loan_disbursement or reversal).")
        appendLine("- The classifications are four independent dimensions, not one bucket:")
        appendLine("  nature says where the spend belongs (essential, lifestyle, obligation,")
        appendLine("  investment or unknown); flexibility says how easily it could be reduced")
        appendLine("  (non_discretionary, semi_discretionary, discretionary or unknown);")
        appendLine("  beneficiary says who it was for (self, spouse, child, parents, household,")
        appendLine("  social or unknown); recurrence says whether it repeats (recurring,")
        appendLine("  one_off or unknown).")
        appendLine("- A hospital bill can be essential in nature and one_off in recurrence at")
        appendLine("  the same time. Irregular spending is therefore recurrence=one_off, not a")
        appendLine("  separate nature that hides whether the spend was essential.")
        appendLine("- A marketplace such as Amazon or Flipkart is left as nature=unknown because")
        appendLine("  the product, not the platform, decides whether the purchase was essential.")
        appendLine("- Unknown rows are not forced into a bucket, so the nature, flexibility and")
        appendLine("  beneficiary shares need not add up to 100 percent.")
        appendLine("- A row is classified as a whole. A grocery bill is not split into staples,")
        appendLine("  convenience and premium items unless the source data itemises them.")
        appendLine("- behaviour separately says whether the amount is fixed, variable or")
        appendLine("  occasional. Unknown means the data did not say, not that the answer is zero.")
        appendLine("- DATA_QUALITY lists everything that was excluded or could not be matched.")
        appendLine("It contains amounts, dates, categories and merchant names - no messages,")
        appendLine("transaction descriptions, account numbers or bank names.")
        if (transactions.isNotEmpty()) {
            appendLine("The transaction list below covers every row in the period, spending,")
            appendLine("income, refunds and money that only moved.")
        }
        appendLine()
        appendLine("HOW TO USE IT")
        appendLine("Attach this file to ChatGPT, Claude, Gemini or any other AI assistant,")
        appendLine("then ask your question. Examples:")
        appendLine("- Where is my money going?")
        appendLine("- Which recurring charges should I cancel?")
        appendLine("- How can I save 10% next month?")
        appendLine("- Which months did I overspend, and why?")
        appendLine()

        question.trim().takeIf { it.isNotEmpty() }?.let {
            appendLine("QUESTION")
            appendLine(it)
            appendLine()
        }

        appendLine("DATA")
        append(analysis.renderPromptPayload().trimEnd())
        appendLine()

        if (transactions.isNotEmpty()) {
            appendLine()
            appendLine("TRANSACTIONS (${TRANSACTION_COLUMNS.joinToString(" | ")})")
            transactions.forEach { row ->
                appendLine("- ${row.render()}")
            }
            appendLine()
        }
    }

    /** One row of the transaction list, with `-` standing in for an empty value. */
    private fun TransactionBrief.render(): String = listOf(
        transactionId,
        date.toString(),
        type.label,
        plain(amount),
        currency,
        category,
        subcategory.orDash(),
        merchantOriginal,
        merchantNormalized,
        paymentMethod.label,
        accountAlias.orDash(),
        tag.orDash(),
        linkedTransactionId.orDash(),
        notes.orDash(),
        spendingNature.label,
        flexibility.label,
        beneficiary.label,
        recurrence.label,
        behaviour.label,
        refundKind?.label.orDash(),
        refundMatchStatus?.label.orDash()
    ).joinToString(" | ")

    private fun String?.orDash(): String = this?.takeIf { it.isNotBlank() } ?: "-"

    /** Plain decimals only, so the model cannot misread locale-specific formatting. */
    private fun plain(value: BigDecimal): String =
        value.setScale(2, RoundingMode.HALF_UP).toPlainString()

    private val TIMESTAMP: DateTimeFormatter =
        DateTimeFormatter.ofPattern("d MMM yyyy, HH:mm", Locale.US)
}
