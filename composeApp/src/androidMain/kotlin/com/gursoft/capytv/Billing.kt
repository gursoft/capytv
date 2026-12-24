package com.gursoft.capytv

import android.app.Activity
import android.content.Context
import com.android.billingclient.api.*
import com.android.billingclient.api.BillingClient.BillingResponseCode
import com.android.billingclient.api.BillingClient.ProductType
import com.gursoft.capytv.core.Plan
import kotlinx.coroutines.*
import kotlin.coroutines.resume

/** Google Play ile Premium. Ürün kimlikleri iOS ile aynıdır; Play Console'da aynı adlarla açılır. */
class Billing(ctx: Context, private val activity: () -> Activity?) {
    private val ids = listOf("com.gursoft.capytv.premium.monthly", "com.gursoft.capytv.premium.yearly", "com.gursoft.capytv.premium.lifetime")
    @Volatile var state = -1; private set
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var products: List<ProductDetails> = emptyList()
    private var waiting: CancellableContinuation<String>? = null
    private val client = BillingClient.newBuilder(ctx).enablePendingPurchases(PendingPurchasesParams.newBuilder().enableOneTimeProducts().build())
        .setListener { r, list -> scope.launch {
            val out = when {
                r.responseCode == BillingResponseCode.USER_CANCELED -> "cancel"
                r.responseCode != BillingResponseCode.OK -> "error"
                list.orEmpty().any { it.purchaseState == Purchase.PurchaseState.PENDING } -> "pending"
                else -> { list.orEmpty().forEach { accept(it) }; state = 1; "ok" }
            }
            waiting?.let { if (it.isActive) it.resume(out) }; waiting = null
        } }.build()

    init { scope.launch { refresh() } }

    private suspend fun connect(): Boolean {
        if (client.isReady) return true
        return suspendCancellableCoroutine { c -> client.startConnection(object : BillingClientStateListener {
            override fun onBillingSetupFinished(r: BillingResult) { if (c.isActive) c.resume(r.responseCode == BillingResponseCode.OK) }
            override fun onBillingServiceDisconnected() { if (c.isActive) c.resume(false) }
        }) }
    }
    private suspend fun accept(p: Purchase) {
        if (p.isAcknowledged || p.purchaseState != Purchase.PurchaseState.PURCHASED) return
        suspendCancellableCoroutine { c -> client.acknowledgePurchase(AcknowledgePurchaseParams.newBuilder().setPurchaseToken(p.purchaseToken).build()) { if (c.isActive) c.resume(Unit) } }
    }
    private suspend fun owned(type: String): List<Purchase>? = suspendCancellableCoroutine { c ->
        client.queryPurchasesAsync(QueryPurchasesParams.newBuilder().setProductType(type).build()) { r, l -> if (c.isActive) c.resume(if (r.responseCode == BillingResponseCode.OK) l else null) } }

    suspend fun refresh(): Boolean {
        if (!connect()) return state == 1
        val all = (owned(ProductType.SUBS) ?: return state == 1) + (owned(ProductType.INAPP) ?: return state == 1)
        val mine = all.filter { it.purchaseState == Purchase.PurchaseState.PURCHASED && it.products.any(ids::contains) }
        mine.forEach { accept(it) }; state = if (mine.isEmpty()) 0 else 1
        return state == 1
    }

    private suspend fun details(type: String, l: List<String>): List<ProductDetails> = suspendCancellableCoroutine { c ->
        val q = QueryProductDetailsParams.newBuilder().setProductList(l.map { QueryProductDetailsParams.Product.newBuilder().setProductId(it).setProductType(type).build() }).build()
        client.queryProductDetailsAsync(q) { r, d -> if (c.isActive) c.resume(if (r.responseCode == BillingResponseCode.OK) d else emptyList()) } }

    suspend fun plans(): List<Plan> {
        if (!connect()) return emptyList()
        products = details(ProductType.SUBS, ids.take(2)) + details(ProductType.INAPP, ids.drop(2))
        return products.mapNotNull { p ->
            val price = p.oneTimePurchaseOfferDetails?.formattedPrice ?: p.subscriptionOfferDetails?.firstOrNull()?.pricingPhases?.pricingPhaseList?.lastOrNull()?.formattedPrice ?: return@mapNotNull null
            Plan(p.productId, ids.indexOf(p.productId), price) }
    }

    suspend fun buy(id: String): String {
        val a = activity() ?: return "error"; val p = products.firstOrNull { it.productId == id } ?: return "error"
        val b = BillingFlowParams.ProductDetailsParams.newBuilder().setProductDetails(p)
        p.subscriptionOfferDetails?.firstOrNull()?.offerToken?.let(b::setOfferToken)
        return suspendCancellableCoroutine { c -> waiting = c
            val r = client.launchBillingFlow(a, BillingFlowParams.newBuilder().setProductDetailsParamsList(listOf(b.build())).build())
            if (r.responseCode != BillingResponseCode.OK) { waiting = null; if (c.isActive) c.resume("error") } }
    }
}
