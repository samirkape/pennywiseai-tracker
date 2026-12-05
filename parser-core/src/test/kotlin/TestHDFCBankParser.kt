package com.spendly.parser.core.bank

import com.spendly.parser.core.test.ExpectedTransaction
import com.spendly.parser.core.test.ParserTestCase
import com.spendly.parser.core.test.ParserTestUtils
import com.spendly.parser.core.test.SimpleTestCase
import org.junit.jupiter.api.*
import java.math.BigDecimal

class HDFCBankParserTest {
    @TestFactory
    fun `test HDFC Bank Parser comprehensive test suite`(): List<DynamicTest> {
        val parser = HDFCBankParser()

        ParserTestUtils.printTestHeader(
            parserName = "HDFC Bank",
            bankName = parser.getBankName(),
            currency = parser.getCurrency()
        )

        val testCases = listOf(
            // Bill Alert - should NOT parse as transaction
            ParserTestCase(
                name = "SmartEMI offer naming a past spend - Should Not Parse",
                message = "More spends, smaller payments. Convert Rs.3619 spent on your HDFC Bank Credit Card ending xx0000 to SmartEMI: https://example.com/a T&C",
                sender = "AX-HDFCBN-P",
                shouldParse = false
            ),
            ParserTestCase(
                name = "Bill Alert Notification - Should Not Parse",
                message = """New Bill Alert:
Your XUBA00000TST1A Bill 1234567890 of Rs.1500.00 is due on 15-Jan-2026. To pay, login to HDFC Bank Net/Mobile Banking>BillPay
T&C. Ignore if paid""",
                sender = "CP-HDFCBK-S",
                shouldParse = false
            ),

            // NACH Mandate processing notification - should NOT parse as transaction
            ParserTestCase(
                name = "NACH Mandate Received for Processing - Should Not Parse",
                message = "Auto Pay HDFC Bank NACH Mandate : Rs. 100000.00 UMRN:HDFC7031703262015557 To:NationalSecuritiesClearin Freq ADHO received today for processing.",
                sender = "VM-HDFCBK-S",
                shouldParse = false
            ),

            // Actual transaction examples that SHOULD parse
            ParserTestCase(
                name = "Credit card spend - merchant containing On",
                message = "Spent Rs.572.25 On HDFC Bank Card 0000 At ..GAME ON On 2026-11-22:08:26:20.Not You? To Block+Reissue Call 0000000000/SMS BLOCK CC 0000 to 0000000000",
                sender = "AD-HDFCBK-S",
                expected = ExpectedTransaction(
                    amount = BigDecimal("572.25"),
                    currency = "INR",
                    type = com.spendly.parser.core.TransactionType.CREDIT,
                    merchant = "GAME ON"
                )
            ),
            ParserTestCase(
                name = "Credit card spend - dot-padded merchant",
                message = "Spent Rs.572.25 On HDFC Bank Card 0000 At ..SAMPLE CAFE HOUSE On 2026-11-22:08:26:20.Not You? To Block+Reissue Call 0000000000/SMS BLOCK CC 0000 to 0000000000",
                sender = "AD-HDFCBK-S",
                expected = ExpectedTransaction(
                    amount = BigDecimal("572.25"),
                    currency = "INR",
                    type = com.spendly.parser.core.TransactionType.CREDIT,
                    merchant = "SAMPLE CAFE HOUSE"
                )
            ),
            ParserTestCase(
                name = "Credit card spend - truncated merchant ending in underscore",
                message = "Spent Rs.572.25 On HDFC Bank Card 0000 At ..SAMPLE CAFE HOU_ On 2026-11-22:08:26:20.Not You? To Block+Reissue Call 0000000000/SMS BLOCK CC 0000 to 0000000000",
                sender = "AD-HDFCBK-S",
                expected = ExpectedTransaction(
                    amount = BigDecimal("572.25"),
                    currency = "INR",
                    type = com.spendly.parser.core.TransactionType.CREDIT,
                    merchant = "SAMPLE CAFE HOU"
                )
            ),
            ParserTestCase(
                name = "UPI Debit Transaction",
                message = "Rs.500.00 debited from A/c XX1234 on 20-Oct-25 to merchant@upi (UPI Ref No 123456789012)",
                sender = "CP-HDFCBK-S",
                expected = ExpectedTransaction(
                    amount = BigDecimal("500.00"),
                    currency = "INR",
                    type = com.spendly.parser.core.TransactionType.EXPENSE,
                    accountLast4 = "1234",
                    reference = "123456789012"
                )
            ),

            ParserTestCase(
                name = "Sent from A/C with asterisk mask",
                message = "Sent Rs.15000.00 From HDFC Bank A/C *1234 To TEST MERCHANT PVT LTD On 01/01/26 Ref 567890567890 Not You? Call 18005556789/SMS BLOCK UPI to 7305556789",
                sender = "HDFCBK",
                expected = ExpectedTransaction(
                    amount = BigDecimal("15000.00"),
                    currency = "INR",
                    type = com.spendly.parser.core.TransactionType.EXPENSE,
                    accountLast4 = "1234",
                    merchant = "TEST MERCHANT"
                )
            ),

            // ACH payroll salary (ACH substring must not classify as investment)
            ParserTestCase(
                name = "ACH C-SAL salary credit",
                message = "Update! INR 1,97,317.00 deposited in HDFC Bank A/c XX2518 on 24-DEC-25 for ACH C-SAL-THWORKSTECHINDPV-SalaryDec254.Avl bal INR 1,97,317.00. Cheque deposits in A/C are subject to clearing",
                sender = "VD-HDFCBK-S",
                expected = ExpectedTransaction(
                    amount = BigDecimal("197317.00"),
                    currency = "INR",
                    type = com.spendly.parser.core.TransactionType.INCOME,
                    accountLast4 = "2518",
                    merchant = "THWORKSTECHINDPV",
                ),
            ),

            ParserTestCase(
                name = "ACH C- SAL salary credit (HDFC space variant)",
                message = "Update! INR 1,87,883.00 deposited in HDFC Bank A/c XX2518 on 25-MAY-26 for ACH C- SAL-THWORKSTECHINDPV-SALMAY41255.Avl bal INR 1,88,679.22. Cheque deposits in A/C are subject to clearing",
                sender = "VM-HDFCBK-S",
                expected = ExpectedTransaction(
                    amount = BigDecimal("187883.00"),
                    currency = "INR",
                    type = com.spendly.parser.core.TransactionType.INCOME,
                    accountLast4 = "2518",
                    merchant = "THWORKSTECHINDPV",
                ),
            ),

            // Credit card autopay / without OTP/PIN (e.g. insurance mandate on card)
            ParserTestCase(
                name = "HDFC Card charge without OTP/PIN at merchant",
                message = "Rs.3151 without OTP/PIN HDFC Bank Card x1655 At TALIC On 2026-05-23:09:37:05.Not U? Block&Reissue:Call 18002586161 / SMS BLOCK CC 1655 to 7308080808",
                sender = "VM-HDFCBK-S",
                expected = ExpectedTransaction(
                    amount = BigDecimal("3151"),
                    currency = "INR",
                    type = com.spendly.parser.core.TransactionType.CREDIT,
                    merchant = "TALIC",
                ),
            ),

            // OTP delivery must still be rejected (even if it mentions card/amount)
            ParserTestCase(
                name = "OTP login SMS must not parse as transaction",
                message = "HDFC Bank: OTP is 847291 for Rs.3151 transaction on your Card x1655. Do not share OTP with anyone.",
                sender = "VM-HDFCBK-S",
                shouldParse = false,
            ),

            ParserTestCase(
                name = "Sent UPI multiline - To payee on next lines",
                message = """Sent Rs.25.00
From HDFC Bank A/C *2518
To Prajwal Kirana
On 24/05/26
Ref 919580778477
Not You?
Call 18002586161/SMS BLOCK UPI to 7308080808""",
                sender = "VM-HDFCBK-S",
                expected = ExpectedTransaction(
                    amount = BigDecimal("25.00"),
                    currency = "INR",
                    type = com.spendly.parser.core.TransactionType.EXPENSE,
                    accountLast4 = "2518",
                    merchant = "Prajwal Kirana",
                    reference = "919580778477",
                ),
            ),

            // IMPS credit (refund) — "Received!" format
            ParserTestCase(
                name = "IMPS credit Received format - Myntra refund",
                message = """Received!
INR 229.00 in HDFC Bank A/c xx2518
On 24-05-26
For IMPS -**MYNTRA DESIGNS PRIVATE LIMITE-**
614415473838
Avl bal INR 1,276.99""",
                sender = "VM-HDFCBK-S",
                expected = ExpectedTransaction(
                    amount = BigDecimal("229.00"),
                    currency = "INR",
                    type = com.spendly.parser.core.TransactionType.INCOME,
                    accountLast4 = "2518",
                    merchant = "MYNTRA DESIGNS",
                    balance = BigDecimal("1276.99"),
                ),
            ),

            // UPI credit via phone-number VPA — parentheses hold ref number, not merchant name
            ParserTestCase(
                name = "UPI Credit via phone-number VPA - no merchant extracted",
                message = "HDFC Bank: Rs. 100000.00 credited to a/c XXXXXX2518 on 14-10-24 by a/c linked to VPA 8421169029@axl (UPI Ref No 428812121156).",
                sender = "CP-HDFCBK-S",
                expected = ExpectedTransaction(
                    amount = BigDecimal("100000.00"),
                    currency = "INR",
                    type = com.spendly.parser.core.TransactionType.INCOME,
                    accountLast4 = "2518",
                    merchant = null,
                    reference = "428812121156"
                )
            ),

            // P2P UPI debit: parens contain "UPI Ref No", not a merchant name
            // VPA_WITH_NAME would wrongly capture the ref number; dedicated pattern extracts the VPA username instead.
            ParserTestCase(
                name = "UPI Debit to Personal VPA - Ref Number in Parens",
                message = "HDFC Bank: Rs 5000.00 debited from a/c **2518 on 06-06-23 to VPA niks9029@ybl(UPI Ref No 315761726827). Not you? Call on 18002586161 to report",
                sender = "CP-HDFCBK-S",
                expected = ExpectedTransaction(
                    amount = BigDecimal("5000.00"),
                    currency = "INR",
                    type = com.spendly.parser.core.TransactionType.EXPENSE,
                    accountLast4 = "2518",
                    merchant = "niks9029",
                    reference = "315761726827"
                )
            ),

            // P2M UPI debit where the SMS drops the '@' delimiter from the VPA entirely
            ParserTestCase(
                name = "UPI Debit to Merchant VPA - Missing '@' Delimiter",
                message = "HDFC Bank: Rs 199.00 debited from a/c **2518 on 15-07-23 to VPA netflixupi.payuhdfcbank(UPI Ref No 319622371691). Not you? Call on 18002586161 to report",
                sender = "CP-HDFCBK-S",
                expected = ExpectedTransaction(
                    amount = BigDecimal("199.00"),
                    currency = "INR",
                    type = com.spendly.parser.core.TransactionType.EXPENSE,
                    accountLast4 = "2518",
                    merchant = "netflixupi",
                    reference = "319622371691"
                )
            ),

            // Wallet spend uses "Deducted" (#1136)
            ParserTestCase(
                name = "Wallet deduction - Expense",
                message = "Rs.50 Deducted\nFrom PayZapp Wallet\nOn 05-11-2026 10:19:24\nBal: Rs.120.00\nNot you? Report:\nhttps://1.hdfc.bank.in/HDFCBK/s/9 or SMS BLOCKXXW to 5676712",
                sender = "VM-HDFCBK-S",
                expected = ExpectedTransaction(
                    amount = BigDecimal("50"),
                    currency = "INR",
                    type = com.spendly.parser.core.TransactionType.EXPENSE
                )
            ),

            // NEFT deposit (salary/income)
            ParserTestCase(
                name = "NEFT Credit Deposit - Income",
                message = "Update! INR 1.00 deposited in HDFC Bank A/c XX9999 on 30-MAR-26 for NEFT Cr-CITI0100000-ACME TECHNOLOGIES-PERSON NAME-CITIN99999999999.Avl bal INR 8.00. Cheque deposits in A/C are subject to clearing",
                sender = "CP-HDFCBK-S",
                expected = ExpectedTransaction(
                    amount = BigDecimal("1.00"),
                    currency = "INR",
                    type = com.spendly.parser.core.TransactionType.INCOME,
                    accountLast4 = "9999",
                    merchant = "ACME TECHNOLOGIES",
                    balance = BigDecimal("8.00")
                )
            ),

            // Credit-card refund — incoming credit to the card. Reported via
            // TODO.md: parser was dropping these silently because the message
            // lacks the standard "debited/credited/spent/..." keywords.
            ParserTestCase(
                name = "Credit Card Refund Initiated - Income",
                message = "Refund initiated: Amt: Rs.34274.66 on HDFC Bank Credit Card 1111. To receive your Refund,please update your Bank details: TnC.",
                sender = "VM-HDFCBK-S",
                expected = ExpectedTransaction(
                    amount = BigDecimal("34274.66"),
                    currency = "INR",
                    type = com.spendly.parser.core.TransactionType.INCOME,
                    accountLast4 = "1111"
                )
            ),

            // Credit-card transaction reversal — money returns to the card, so it
            // reduces outstanding (INCOME). Like the refund above, the message has
            // none of the standard debit/credit keywords. (#698)
            ParserTestCase(
                name = "Credit Card Transaction Reversed - Income",
                message = "Transaction Reversed!On HDFC Bank CREDIT Card xx5555 Amt: Rs.862.16 By AMAZON                000 On 2026-08-21:05:20:26",
                sender = "VM-HDFCBK-S",
                expected = ExpectedTransaction(
                    amount = BigDecimal("862.16"),
                    currency = "INR",
                    type = com.spendly.parser.core.TransactionType.INCOME,
                    merchant = "AMAZON",
                    accountLast4 = "5555"
                )
            ),

            ParserTestCase(
                name = "NetBanking Payment Successful - Expense",
                message = "Payment Successful! Rs. 12345.67 from A/c ****4321 to ACMEPAYMENTS via HDFC Bank NetBanking. Not you?Call 18002586161",
                sender = "VM-HDFCBK-S",
                expected = ExpectedTransaction(
                    amount = BigDecimal("12345.67"),
                    currency = "INR",
                    type = com.spendly.parser.core.TransactionType.EXPENSE,
                    accountLast4 = "4321",
                    merchant = "ACMEPAYMENTS"
                )
            ),

            // Card-side bill-payment confirmation is a receipt, not a spend/income
            // entry. Upstream ignores it; the bank-account debit remains the
            // CC_BILL_PAYMENT leg. Do not turn this back into a TRANSFER row.
            ParserTestCase(
                name = "Credit card payment credited confirmation - Should Not Parse",
                message = "HDFC Bank Cardmember, Online Payment of Rs.300 vide Ref# SAMPLE123 was credited to your card ending 1234 On 13/NOV/2026_value Date 13/NOV/2026",
                sender = "AX-HDFCBK-S",
                shouldParse = false
            ),

            ParserTestCase(
                name = "Large credit card payment credited confirmation - Should Not Parse",
                message = "HDFC Bank Cardmember, Online Payment of Rs.30000 vide Ref# 152114350TONPHy was credited to your card ending 9908 On 01/JUN/2026_value Date 01/JUN/2026",
                sender = "AX-HDFCBK-S",
                shouldParse = false
            ),

            ParserTestCase(
                name = "Pixel Play Credit Card UPI - decimal amount",
                message = "A transaction of Rs. 2,379.11 was made using your HDFC Bank Pixel Play Credit Card at credpay.redbus@axis via UPI 000000000000 on 16/11/26 at 21:37. Not you? Block your Card: https://example.invalid/b or SMS BLOCKPCC 0000 to 1800000000",
                sender = "JM-HDFC-BK",
                expected = ExpectedTransaction(
                    amount = BigDecimal("2379.11"),
                    currency = "INR",
                    type = com.spendly.parser.core.TransactionType.CREDIT,
                    merchant = "credpay.redbus",
                    accountLast4 = "0000"
                )
            ),

            ParserTestCase(
                name = "Pixel Play Credit Card UPI - whole amount",
                message = "A transaction of Rs. 2,222 was made using your HDFC Bank Pixel Play Credit Card at credpay.redbus@axis via UPI 000000000000 on 16/11/26 at 21:37. Not you? Block your Card: https://example.invalid/b or SMS BLOCKPCC 0000 to 1800000000",
                sender = "JM-HDFC-BK",
                expected = ExpectedTransaction(
                    amount = BigDecimal("2222"),
                    currency = "INR",
                    type = com.spendly.parser.core.TransactionType.CREDIT,
                    merchant = "credpay.redbus",
                    accountLast4 = "0000"
                )
            ),
            ParserTestCase(
                name = "Pixel Play Credit Card UPI - numeric VPA keeps merchant",
                message = "A transaction of Rs. 2,222 was made using your HDFC Bank Pixel Play Credit Card at 0000000000@axis via UPI 000000000000 on 16/11/26 at 21:37. Not you? Block your Card: https://example.invalid/b or SMS BLOCKPCC 0000 to 1800000000",
                sender = "JM-HDFC-BK",
                expected = ExpectedTransaction(
                    amount = BigDecimal("2222"),
                    currency = "INR",
                    type = com.spendly.parser.core.TransactionType.CREDIT,
                    merchant = "0000000000",
                    accountLast4 = "0000"
                )
            ),

            ParserTestCase(
                name = "Pixel Play non-transaction card-block message - Should Not Parse",
                message = "Block your HDFC Bank Pixel Play Credit Card for transactions above Rs. 5,000.00? SMS BLOCKPCC 0000 to 1800000000",
                sender = "JM-HDFC-BK",
                shouldParse = false
            )
        )

        val handleCases: List<Pair<String, Boolean>> = listOf(
            "CP-HDFCBK-S" to true,
            "AX-HDFCBK-S" to true,
            "JM-HDFCBK-S" to true,
            "JM-HDFC-BK" to true,
            "HDFCBANK" to true,
            "SBI" to false,
            "" to false
        )

        return ParserTestUtils.runTestSuite(parser, testCases, handleCases, "HDFC Bank Parser Tests")

    }

    @TestFactory
    fun `factory routes Pixel Play UPI alerts to HDFC`(): List<DynamicTest> =
        ParserTestUtils.runFactoryTestSuite(
            listOf(
                SimpleTestCase(
                    bankName = "HDFC Bank",
                    sender = "JM-HDFC-BK",
                    currency = "INR",
                    message = "A transaction of Rs. 2,222 was made using your HDFC Bank Pixel Play Credit Card at credpay.redbus@axis via UPI 000000000000 on 16/11/26 at 21:37. Not you? Block your Card: https://example.invalid/b or SMS BLOCKPCC 0000 to 1800000000",
                    expected = ExpectedTransaction(
                        amount = BigDecimal("2222"),
                        currency = "INR",
                        type = com.spendly.parser.core.TransactionType.CREDIT,
                        merchant = "credpay.redbus"
                    )
                )
            ),
            "HDFC Pixel Play Factory Tests"
        )
}
