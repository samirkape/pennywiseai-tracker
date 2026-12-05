package com.spendly.tracker.presentation.home

import org.junit.Assert.assertEquals
import org.junit.Test

class HomeFeedStatusTest {
    @Test
    fun `separates first-use empty feed from an empty selected day`() {
        assertEquals(HomeFeedStatus.Loading, status(hasHistory = null))
        assertEquals(HomeFeedStatus.Empty, status(hasHistory = false))
        assertEquals(HomeFeedStatus.NoActivity, status(hasHistory = false, isToday = false))
        assertEquals(HomeFeedStatus.NoActivity, status(hasHistory = true))
        assertEquals(HomeFeedStatus.Content, status(hasHistory = true, hasItems = true))
    }

    @Test
    fun `permission and scan states stay visible with existing records`() {
        assertEquals(HomeFeedStatus.PermissionOff, status(hasItems = true, smsAllowed = false))
        assertEquals(HomeFeedStatus.Scanning, status(hasItems = true, scanning = true))
        assertEquals(HomeFeedStatus.Failed, status(hasItems = true, failed = true))
    }

    private fun status(
        hasHistory: Boolean? = true,
        hasItems: Boolean = false,
        isToday: Boolean = true,
        smsAllowed: Boolean = true,
        scanning: Boolean = false,
        failed: Boolean = false,
    ) = homeFeedStatus(false, hasHistory, hasItems, isToday, smsAllowed, scanning, failed)
}
