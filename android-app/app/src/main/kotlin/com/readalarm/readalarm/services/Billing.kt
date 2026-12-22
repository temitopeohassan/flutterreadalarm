package com.readalarm.readalarm.services

import android.app.Activity
import android.content.Context
import com.android.billingclient.api.AcknowledgePurchaseParams
import com.android.billingclient.api.BillingClient
import com.android.billingclient.api.BillingClientStateListener
import com.android.billingclient.api.BillingFlowParams
import com.android.billingclient.api.BillingResult
import com.android.billingclient.api.PendingPurchasesParams
import com.android.billingclient.api.ProductDetails
import com.android.billingclient.api.Purchase
import com.android.billingclient.api.QueryProductDetailsParams
import com.android.billingclient.api.QueryPurchasesParams
import com.readalarm.readalarm.data.logEvent

/**
 * Premium subscriptions sold through Google Play Billing.
 *
 * Play Console needs two subscriptions with these product ids, each with
 * one auto-renewing base plan: monthly ₦1,500 and yearly ₦12,000.
 * Purchases are checked on the phone only.
 */
object PremiumPlans {
    const val MONTHLY = "readalarm_premium_monthly"
    const val YEARLY = "readalarm_premium_yearly"
    val ALL = setOf(MONTHLY, YEARLY)
}

enum class BillingEventKind { PURCHASED, PENDING, FAILED, CANCELLED }

data class BillingEvent(val kind: BillingEventKind, val productId: String? = null, val message: String? = null)

enum class BuyResult { STARTED, UNAVAILABLE, FAILED }

/** Callbacks run on the main thread (Play Billing's listener thread). */
class Billing(context: Context, private val onEvent: (BillingEvent) -> Unit) {
    private val details = mutableMapOf<String, ProductDetails>()

    private val client: BillingClient = BillingClient.newBuilder(context.applicationContext)
        .setListener { result, purchases -> handle(result, purchases) }
        .enablePendingPurchases(PendingPurchasesParams.newBuilder().enableOneTimeProducts().build())
        .build()

    private fun handle(result: BillingResult, purchases: List<Purchase>?) {
        when (result.responseCode) {
            BillingClient.BillingResponseCode.OK -> purchases.orEmpty().forEach(::process)
            BillingClient.BillingResponseCode.USER_CANCELED -> onEvent(BillingEvent(BillingEventKind.CANCELLED))
            else -> onEvent(BillingEvent(BillingEventKind.FAILED, message = result.debugMessage.ifEmpty { null }))
        }
    }

    private fun process(p: Purchase) {
        val product = p.products.firstOrNull { it in PremiumPlans.ALL } ?: return
        when (p.purchaseState) {
            Purchase.PurchaseState.PURCHASED -> {
                onEvent(BillingEvent(BillingEventKind.PURCHASED, product))
                acknowledge(p)
            }
            Purchase.PurchaseState.PENDING -> onEvent(BillingEvent(BillingEventKind.PENDING, product))
        }
    }

    /** Unacknowledged purchases are refunded by Google after 3 days. */
    private fun acknowledge(p: Purchase) {
        if (p.isAcknowledged) return
        client.acknowledgePurchase(AcknowledgePurchaseParams.newBuilder().setPurchaseToken(p.purchaseToken).build()) {
            if (it.responseCode != BillingClient.BillingResponseCode.OK) logEvent("Acknowledging purchase failed: ${it.debugMessage}")
        }
    }

    private fun connected(then: (Boolean) -> Unit) {
        if (client.isReady) return then(true)
        try {
            client.startConnection(object : BillingClientStateListener {
                override fun onBillingSetupFinished(result: BillingResult) =
                    then(result.responseCode == BillingClient.BillingResponseCode.OK)

                override fun onBillingServiceDisconnected() {}
            })
        } catch (e: Exception) {
            then(false)
        }
    }

    private fun load(then: (Boolean) -> Unit) {
        if (details.size == PremiumPlans.ALL.size) return then(true)
        connected { ok ->
            if (!ok) return@connected then(false)
            val params = QueryProductDetailsParams.newBuilder().setProductList(
                PremiumPlans.ALL.map {
                    QueryProductDetailsParams.Product.newBuilder().setProductId(it)
                        .setProductType(BillingClient.ProductType.SUBS).build()
                },
            ).build()
            client.queryProductDetailsAsync(params) { _, list ->
                list.forEach { details[it.productId] = it }
                then(details.isNotEmpty())
            }
        }
    }

    /** The base plan's offer (no offer id). */
    private fun basePlan(d: ProductDetails) =
        d.subscriptionOfferDetails?.let { offers -> offers.firstOrNull { it.offerId == null } ?: offers.firstOrNull() }

    /** Store prices by product id; empty when the store isn't available. */
    fun prices(then: (Map<String, String>) -> Unit) = load {
        then(
            details.mapNotNull { (id, d) ->
                basePlan(d)?.pricingPhases?.pricingPhaseList?.lastOrNull()?.formattedPrice?.let { id to it }
            }.toMap(),
        )
    }

    fun buy(activity: Activity, productId: String, then: (BuyResult) -> Unit) = load { ok ->
        val d = details[productId]
        val offer = d?.let(::basePlan)
        if (!ok || d == null || offer == null) return@load then(BuyResult.UNAVAILABLE)
        val params = BillingFlowParams.newBuilder().setProductDetailsParamsList(
            listOf(
                BillingFlowParams.ProductDetailsParams.newBuilder().setProductDetails(d)
                    .setOfferToken(offer.offerToken).build(),
            ),
        ).build()
        activity.runOnUiThread {
            val result = client.launchBillingFlow(activity, params)
            then(if (result.responseCode == BillingClient.BillingResponseCode.OK) BuyResult.STARTED else BuyResult.FAILED)
        }
    }

    /** Premium products owned now, or null if the store couldn't be asked. */
    fun ownedPremium(then: (Set<String>?) -> Unit) = connected { ok ->
        if (!ok) return@connected then(null)
        client.queryPurchasesAsync(
            QueryPurchasesParams.newBuilder().setProductType(BillingClient.ProductType.SUBS).build(),
        ) { result, purchases ->
            if (result.responseCode != BillingClient.BillingResponseCode.OK) return@queryPurchasesAsync then(null)
            val owned = mutableSetOf<String>()
            for (p in purchases) {
                if (p.purchaseState != Purchase.PurchaseState.PURCHASED) continue
                val product = p.products.firstOrNull { it in PremiumPlans.ALL } ?: continue
                owned += product
                acknowledge(p)
            }
            then(owned)
        }
    }
}
