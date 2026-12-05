package com.spendly.tracker.data.manager

import android.app.Activity
import android.content.Context
import android.util.Log
import com.android.billingclient.api.AcknowledgePurchaseParams
import com.android.billingclient.api.BillingClient
import com.android.billingclient.api.BillingClient.BillingResponseCode
import com.android.billingclient.api.BillingClientStateListener
import com.android.billingclient.api.BillingFlowParams
import com.android.billingclient.api.BillingResult
import com.android.billingclient.api.PendingPurchasesParams
import com.android.billingclient.api.ProductDetails
import com.android.billingclient.api.Purchase
import com.android.billingclient.api.PurchasesResult
import com.android.billingclient.api.QueryProductDetailsParams
import com.android.billingclient.api.QueryPurchasesParams
import com.android.billingclient.api.acknowledgePurchase
import com.android.billingclient.api.queryProductDetails
import com.android.billingclient.api.queryPurchasesAsync
import com.spendly.tracker.R
import com.spendly.tracker.core.Constants
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.resume

@Singleton
class PremiumManager @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private val prefs = context.getSharedPreferences("premium_prefs", Context.MODE_PRIVATE)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val purchaseQuery = Mutex()
    private val offerQuery = Mutex()
    private val acknowledgmentsInFlight = mutableSetOf<String>()

    private val _isPremium = MutableStateFlow(prefs.getBoolean(KEY_IS_PREMIUM, false))
    val isPremium = _isPremium.asStateFlow()

    private val _purchaseError = MutableStateFlow<String?>(null)
    val purchaseError = _purchaseError.asStateFlow()

    private val _isPurchasing = MutableStateFlow(false)
    val isPurchasing = _isPurchasing.asStateFlow()

    private val _formattedPrice = MutableStateFlow<String?>(null)
    val formattedPrice = _formattedPrice.asStateFlow()

    private val _isPurchasePending = MutableStateFlow(false)
    val isPurchasePending = _isPurchasePending.asStateFlow()

    private val _isRestoring = MutableStateFlow(false)
    val isRestoring = _isRestoring.asStateFlow()

    private var initialConnection: Deferred<Boolean>? = null
    private var hasConnected = false
    private var foregroundRefresh: Job? = null
    private var purchaseUpdateVersion = 0L
    private var activeRestores = 0

    private val billingClient = BillingClient.newBuilder(context)
        .setListener { result, purchases ->
            scope.launch { handlePurchaseUpdate(result, purchases.orEmpty()) }
        }
        .enablePendingPurchases(PendingPurchasesParams.newBuilder().enableOneTimeProducts().build())
        .enableAutoServiceReconnection()
        .build()

    fun connect() {
        scope.launch {
            if (foregroundRefresh?.isActive == true) return@launch
            foregroundRefresh = scope.launch {
                // Discover prices independently so an ownership query cannot delay the paywall.
                launch { loadOffer() }
                reconcilePurchases()
            }
        }
    }

    suspend fun restorePurchases(): RestoreResult = withContext(Dispatchers.Main.immediate) {
        activeRestores++
        _isRestoring.value = true
        try {
            reconcilePurchases()
        } finally {
            activeRestores--
            _isRestoring.value = activeRestores > 0
        }
    }

    fun launchPurchaseFlow(activity: Activity) {
        scope.launch {
            if (_isPurchasing.value || _isPremium.value || _isPurchasePending.value) return@launch
            _isPurchasing.value = true
            _purchaseError.value = null
            val offer = loadOffer()
            if (_isPremium.value || _isPurchasePending.value || activity.isFinishing || activity.isDestroyed) {
                _isPurchasing.value = false
                return@launch
            }
            if (offer == null) {
                purchaseFailed(R.string.plus_billing_offer_unavailable)
                return@launch
            }

            val product = BillingFlowParams.ProductDetailsParams.newBuilder()
                .setProductDetails(offer.product)
                .apply { offer.details.offerToken?.takeIf { it.isNotEmpty() }?.let(::setOfferToken) }
                .build()
            val params = BillingFlowParams.newBuilder()
                .setProductDetailsParamsList(listOf(product))
                .build()
            val result = billingClient.launchBillingFlow(activity, params)
            if (result.responseCode != BillingResponseCode.OK) {
                handlePurchaseUpdate(result, emptyList())
            }
        }
    }

    fun clearError() {
        _purchaseError.value = null
    }

    private suspend fun ensureConnected(): Boolean {
        if (hasConnected) return true // Later API calls use BillingClient's automatic reconnection.
        val connection = initialConnection?.takeUnless { it.isCompleted } ?: scope.async {
            val result = suspendCancellableCoroutine { continuation ->
                billingClient.startConnection(object : BillingClientStateListener {
                    override fun onBillingSetupFinished(result: BillingResult) {
                        continuation.resume(result.responseCode == BillingResponseCode.OK)
                    }

                    override fun onBillingServiceDisconnected() = Unit
                })
            }
            hasConnected = result
            result
        }.also { initialConnection = it }
        return connection.await()
    }

    private suspend fun loadOffer(): Offer? = offerQuery.withLock {
        val offer = if (ensureConnected()) {
            val result = billingClient.queryProductDetails(PRODUCT_QUERY)
            if (result.billingResult.responseCode == BillingResponseCode.OK) {
                val product = result.productDetailsList?.firstOrNull { it.productId == PRODUCT_ID }
                val options = product?.oneTimePurchaseOfferDetailsList.orEmpty()
                val details = options.firstOrNull { it.isBuyOption() && it.offerId == null }
                    ?: options.firstOrNull { it.isBuyOption() }
                    ?: product?.oneTimePurchaseOfferDetails?.takeIf { it.isBuyOption() }
                if (product != null && details != null) Offer(product, details) else null
            } else {
                Log.w(TAG, "Offer query failed with code ${result.billingResult.responseCode}")
                null
            }
        } else {
            null
        }
        _formattedPrice.value = offer?.details?.formattedPrice
        offer
    }

    private suspend fun reconcilePurchases(): RestoreResult = purchaseQuery.withLock {
        if (!ensureConnected()) return@withLock RestoreResult.UNAVAILABLE

        // A checkout callback can contain newer state than a query already in progress.
        var version: Long
        var result: PurchasesResult
        do {
            version = purchaseUpdateVersion
            result = billingClient.queryPurchasesAsync(PURCHASE_QUERY)
        } while (version != purchaseUpdateVersion)
        if (result.billingResult.responseCode != BillingResponseCode.OK) {
            Log.w(TAG, "Purchase query failed with code ${result.billingResult.responseCode}")
            return@withLock RestoreResult.UNAVAILABLE
        }

        val purchases = result.purchasesList.filter { PRODUCT_ID in it.products }
        val completed = purchases.filter { it.purchaseState == Purchase.PurchaseState.PURCHASED }
        val pending = completed.isEmpty() && purchases.any {
            it.purchaseState == Purchase.PurchaseState.PENDING
        }
        setPremium(completed.isNotEmpty())
        _isPurchasePending.value = pending
        completed.forEach(::acknowledge)

        when {
            completed.isNotEmpty() -> RestoreResult.RESTORED
            pending -> RestoreResult.PENDING
            else -> RestoreResult.NOT_OWNED
        }
    }

    private suspend fun handlePurchaseUpdate(result: BillingResult, purchases: List<Purchase>) {
        val wasPurchasing = _isPurchasing.value
        _isPurchasing.value = false
        when (result.responseCode) {
            BillingResponseCode.OK -> {
                val matching = purchases.filter { PRODUCT_ID in it.products }
                purchaseUpdateVersion++
                val completed = matching.filter { it.purchaseState == Purchase.PurchaseState.PURCHASED }
                if (completed.isNotEmpty()) {
                    setPremium(true)
                    _isPurchasePending.value = false
                    completed.forEach(::acknowledge)
                } else if (!_isPremium.value && matching.any { it.purchaseState == Purchase.PurchaseState.PENDING }) {
                    _isPurchasePending.value = true
                }
                if (matching.isEmpty()) reconcilePurchases()
            }
            BillingResponseCode.USER_CANCELED -> Unit
            BillingResponseCode.ITEM_ALREADY_OWNED -> {
                val restore = reconcilePurchases()
                if (restore == RestoreResult.UNAVAILABLE || restore == RestoreResult.NOT_OWNED) {
                    _purchaseError.value = context.getString(R.string.plus_billing_purchase_failed)
                }
            }
            else -> if (wasPurchasing) {
                Log.w(TAG, "Purchase failed with code ${result.responseCode}")
                purchaseFailed(R.string.plus_billing_purchase_failed)
            }
        }
    }

    private fun acknowledge(purchase: Purchase) {
        val token = purchase.purchaseToken
        if (purchase.isAcknowledged || !acknowledgmentsInFlight.add(token)) return
        scope.launch {
            try {
                val params = AcknowledgePurchaseParams.newBuilder().setPurchaseToken(token).build()
                repeat(3) { attempt ->
                    val result = billingClient.acknowledgePurchase(params)
                    when (result.responseCode) {
                        BillingResponseCode.OK -> return@launch
                        BillingResponseCode.SERVICE_DISCONNECTED,
                        BillingResponseCode.SERVICE_UNAVAILABLE,
                        BillingResponseCode.NETWORK_ERROR,
                        BillingResponseCode.ERROR -> {
                            if (attempt < 2) delay(1_000L shl attempt)
                        }
                        else -> {
                            Log.w(TAG, "Acknowledgment failed with code ${result.responseCode}")
                            return@launch
                        }
                    }
                }
                Log.w(TAG, "Acknowledgment will be retried on the next purchase refresh")
            } finally {
                acknowledgmentsInFlight.remove(token)
            }
        }
    }

    private fun setPremium(value: Boolean) {
        if (_isPremium.value == value) return
        prefs.edit().putBoolean(KEY_IS_PREMIUM, value).apply()
        _isPremium.value = value
    }

    private fun purchaseFailed(message: Int) {
        _isPurchasing.value = false
        _purchaseError.value = context.getString(message)
    }

    private fun ProductDetails.OneTimePurchaseOfferDetails.isBuyOption() =
        rentalDetails == null && preorderDetails == null

    private data class Offer(
        val product: ProductDetails,
        val details: ProductDetails.OneTimePurchaseOfferDetails
    )

    enum class RestoreResult { RESTORED, NOT_OWNED, PENDING, UNAVAILABLE }

    private companion object {
        const val TAG = "PremiumManager"
        const val KEY_IS_PREMIUM = "is_premium"
        const val PRODUCT_ID = Constants.Billing.PREMIUM_PRODUCT_ID

        val PURCHASE_QUERY: QueryPurchasesParams = QueryPurchasesParams.newBuilder()
            .setProductType(BillingClient.ProductType.INAPP)
            .build()

        val PRODUCT_QUERY: QueryProductDetailsParams = QueryProductDetailsParams.newBuilder()
            .setProductList(
                listOf(
                    QueryProductDetailsParams.Product.newBuilder()
                        .setProductId(PRODUCT_ID)
                        .setProductType(BillingClient.ProductType.INAPP)
                        .build()
                )
            )
            .build()
    }
}
