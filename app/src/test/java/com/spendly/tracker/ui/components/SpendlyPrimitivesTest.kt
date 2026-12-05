package com.spendly.tracker.ui.components

import org.junit.Assert.assertEquals
import org.junit.Test

class SpendlyPrimitivesTest {
    @Test
    fun `subtitle fits the limit without splitting a Unicode code point`() {
        assertEquals("Category", rowSubtitle("Category"))
        val exactLimit = "a".repeat(45)
        assertEquals(exactLimit, rowSubtitle(exactLimit))

        val prefix = "a".repeat(43) + "💳"
        assertEquals("$prefix…", rowSubtitle("$prefix longer text"))
    }
}
