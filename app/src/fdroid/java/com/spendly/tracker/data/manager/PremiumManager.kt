package com.spendly.tracker.data.manager

import android.app.Activity
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class PremiumManager @Inject constructor() {
    val isPremium: StateFlow<Boolean> = MutableStateFlow(true)
    val purchaseError: StateFlow<String?> = MutableStateFlow(null)
    val isPurchasing: StateFlow<Boolean> = MutableStateFlow(false)
    val formattedPrice: StateFlow<String?> = MutableStateFlow(null)
    val isPurchasePending: StateFlow<Boolean> = MutableStateFlow(false)
    val isRestoring: StateFlow<Boolean> = MutableStateFlow(false)

    fun connect() {}
    fun launchPurchaseFlow(activity: Activity) {}
    fun clearError() {}
    suspend fun restorePurchases(): RestoreResult = RestoreResult.RESTORED

    enum class RestoreResult { RESTORED, NOT_OWNED, PENDING, UNAVAILABLE }
}
