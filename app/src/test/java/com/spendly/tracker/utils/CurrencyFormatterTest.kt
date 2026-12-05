package com.spendly.tracker.utils

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.math.BigDecimal

class CurrencyFormatterTest {

    @Test
    fun `IDR is selectable and formats whole rupiah with dot grouping`() {
        assertTrue("IDR" in CurrencyFormatter.getSupportedCurrencies())
        assertTrue("IDR" in CurrencyUtils.getAllSupportedCurrencies())
        assertEquals("Rp", CurrencyFormatter.getCurrencySymbol("IDR"))
        listOf("50000" to "50.000", "1500000" to "1.500.000").forEach { (amount, grouped) ->
            val out = CurrencyFormatter.formatCurrency(BigDecimal(amount), "IDR")
            assertTrue("expected Rp and $grouped in: $out", out.contains("Rp") && out.contains(grouped))
            assertFalse("no decimal comma expected in: $out", out.contains(","))
        }
    }
}
