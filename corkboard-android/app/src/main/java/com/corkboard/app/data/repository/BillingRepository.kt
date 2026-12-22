package com.corkboard.app.data.repository

import android.app.Activity
import android.content.Context
import android.content.SharedPreferences
import android.widget.Toast
import com.android.billingclient.api.AcknowledgePurchaseParams
import com.android.billingclient.api.BillingClient
import com.android.billingclient.api.BillingClientStateListener
import com.android.billingclient.api.BillingFlowParams
import com.android.billingclient.api.BillingResult
import com.android.billingclient.api.PendingPurchasesParams
import com.android.billingclient.api.ProductDetails
import com.android.billingclient.api.Purchase
import com.android.billingclient.api.PurchasesUpdatedListener
import com.android.billingclient.api.QueryProductDetailsParams
import com.android.billingclient.api.QueryPurchasesParams
import com.corkboard.app.BuildConfig
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class BillingRepository(
    private val context: Context
) : PurchasesUpdatedListener {

    companion object {
        const val PRODUCT_ID_REMOVE_ADS = "corkboard_remove_ads"
        private const val PREFS_NAME = "corkboard_billing_prefs"
        private const val KEY_IS_AD_FREE = "is_ad_free"

        fun isAdFreeCached(context: Context): Boolean {
            return context.applicationContext
                .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .getBoolean(KEY_IS_AD_FREE, false)
        }
    }

    private val appContext = context.applicationContext
    private val prefs: SharedPreferences = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _isAdFree = MutableStateFlow(prefs.getBoolean(KEY_IS_AD_FREE, false))
    val isAdFree: StateFlow<Boolean> = _isAdFree.asStateFlow()

    private val _removeAdsPrice = MutableStateFlow<String?>("$2.99")
    val removeAdsPrice: StateFlow<String?> = _removeAdsPrice.asStateFlow()

    private var cachedProductDetails: ProductDetails? = null
    @Volatile
    private var isConnecting = false

    private val pendingPurchasesParams = PendingPurchasesParams.newBuilder()
        .enableOneTimeProducts()
        .build()

    private val billingClient: BillingClient = BillingClient.newBuilder(appContext)
        .setListener(this)
        .enablePendingPurchases(pendingPurchasesParams)
        .build()

    init {
        startConnection()
    }

    fun startConnection(onReady: (() -> Unit)? = null) {
        if (billingClient.isReady) {
            onReady?.invoke()
            return
        }
        if (isConnecting && onReady == null) return
        isConnecting = true
        billingClient.startConnection(object : BillingClientStateListener {
            override fun onBillingSetupFinished(billingResult: BillingResult) {
                isConnecting = false
                if (billingResult.responseCode == BillingClient.BillingResponseCode.OK) {
                    queryProductDetails()
                    queryExistingPurchases()
                    onReady?.invoke()
                }
            }

            override fun onBillingServiceDisconnected() {
                isConnecting = false
            }
        })
    }

    fun endConnection() {
        isConnecting = false
        if (billingClient.isReady) {
            billingClient.endConnection()
        }
    }

    private fun queryProductDetails() {
        val productList = listOf(
            QueryProductDetailsParams.Product.newBuilder()
                .setProductId(PRODUCT_ID_REMOVE_ADS)
                .setProductType(BillingClient.ProductType.INAPP)
                .build()
        )

        val params = QueryProductDetailsParams.newBuilder()
            .setProductList(productList)
            .build()

        billingClient.queryProductDetailsAsync(params) { billingResult, queryProductDetailsResult ->
            if (billingResult.responseCode == BillingClient.BillingResponseCode.OK) {
                val details = queryProductDetailsResult.productDetailsList.firstOrNull { it.productId == PRODUCT_ID_REMOVE_ADS }
                cachedProductDetails = details
                val price = details?.oneTimePurchaseOfferDetails?.formattedPrice
                if (price != null) {
                    _removeAdsPrice.value = price
                }
            }
        }
    }

    fun queryExistingPurchases(onResult: ((Boolean) -> Unit)? = null) {
        if (!billingClient.isReady) {
            startConnection { queryExistingPurchases(onResult) }
            return
        }

        val params = QueryPurchasesParams.newBuilder()
            .setProductType(BillingClient.ProductType.INAPP)
            .build()

        billingClient.queryPurchasesAsync(params) { billingResult, purchases ->
            if (billingResult.responseCode == BillingClient.BillingResponseCode.OK) {
                var hasActiveAdFree = false
                for (purchase in purchases) {
                    if (purchase.products.contains(PRODUCT_ID_REMOVE_ADS) &&
                        purchase.purchaseState == Purchase.PurchaseState.PURCHASED) {
                        hasActiveAdFree = true
                        if (!purchase.isAcknowledged) {
                            acknowledgePurchase(purchase)
                        }
                    }
                }
                if (hasActiveAdFree) {
                    setAdFreeStatus(true)
                }
                onResult?.invoke(hasActiveAdFree)
            } else {
                onResult?.invoke(false)
            }
        }
    }

    override fun onPurchasesUpdated(billingResult: BillingResult, purchases: List<Purchase>?) {
        if (billingResult.responseCode == BillingClient.BillingResponseCode.OK && purchases != null) {
            for (purchase in purchases) {
                if (purchase.products.contains(PRODUCT_ID_REMOVE_ADS) &&
                    purchase.purchaseState == Purchase.PurchaseState.PURCHASED) {
                    acknowledgePurchase(purchase)
                    setAdFreeStatus(true)
                }
            }
        }
    }

    private fun acknowledgePurchase(purchase: Purchase) {
        val params = AcknowledgePurchaseParams.newBuilder()
            .setPurchaseToken(purchase.purchaseToken)
            .build()

        billingClient.acknowledgePurchase(params) { billingResult ->
            if (billingResult.responseCode == BillingClient.BillingResponseCode.OK) {
                setAdFreeStatus(true)
            }
        }
    }

    fun launchBillingFlow(activity: Activity): Boolean {
        if (!billingClient.isReady) {
            startConnection {
                activity.runOnUiThread {
                    launchBillingFlow(activity)
                }
            }
            Toast.makeText(activity, "Connecting to Google Play...", Toast.LENGTH_SHORT).show()
            return false
        }

        val details = cachedProductDetails
        if (details == null) {
            // When testing in Debug mode without a published Google Play in-app product track:
            if (BuildConfig.DEBUG) {
                val newStatus = !_isAdFree.value
                setAdFreeStatus(newStatus)
                val msg = if (newStatus) "Ad-Free Unlocked (Debug Mode) ✨" else "Ads Re-enabled (Debug Mode)"
                Toast.makeText(activity, msg, Toast.LENGTH_SHORT).show()
                return true
            }
            queryProductDetails()
            Toast.makeText(activity, "Loading purchase details from Google Play...", Toast.LENGTH_SHORT).show()
            return false
        }

        val productDetailsParamsList = listOf(
            BillingFlowParams.ProductDetailsParams.newBuilder()
                .setProductDetails(details)
                .build()
        )

        val flowParams = BillingFlowParams.newBuilder()
            .setProductDetailsParamsList(productDetailsParamsList)
            .build()

        val response = billingClient.launchBillingFlow(activity, flowParams)
        return response.responseCode == BillingClient.BillingResponseCode.OK
    }

    fun setAdFreeStatus(isAdFree: Boolean) {
        _isAdFree.value = isAdFree
        prefs.edit().putBoolean(KEY_IS_AD_FREE, isAdFree).apply()
    }
}
