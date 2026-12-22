package com.ledgerly.app.data.billing

import android.app.Activity
import android.content.Context
import android.content.SharedPreferences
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
import com.ledgerly.app.BuildConfig
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlin.coroutines.resume

/** What the Pro screen and the gates need from billing. Fakeable for tests and previews. */
interface BillingRepository {
    val isPro: StateFlow<Boolean>
    val pending: StateFlow<Boolean>
    /** Localized Play price, e.g. "$4.99"; null until Play answers (or offline). */
    val price: StateFlow<String?>
    val debugOverride: StateFlow<Boolean>
    val debugAvailable: Boolean

    /** Re-reads owned purchases from Play. Called at app start and whenever the app resumes. */
    fun refresh()
    /** Starts the Play purchase sheet. Returns a user-facing problem, or null if the sheet opened. */
    suspend fun buy(activity: Activity): String?
    /** Explicit "Restore purchase": returns a user-facing result line. */
    suspend fun restore(): String
    fun setDebugOverride(on: Boolean)
}

/** SharedPreferences-backed cache (outside Room, so "Erase all data" never drops a paid unlock). */
class PrefsEntitlementStore(private val prefs: SharedPreferences) : EntitlementStore {
    override var cachedPro: Boolean
        get() = prefs.getBoolean(KEY_PRO, false)
        set(v) { prefs.edit().putBoolean(KEY_PRO, v).apply() }
    override var debugOverride: Boolean
        get() = prefs.getBoolean(KEY_DEBUG, false)
        set(v) { prefs.edit().putBoolean(KEY_DEBUG, v).apply() }

    companion object {
        const val FILE = "ledgerly_entitlement"
        private const val KEY_PRO = "pro_cached"
        private const val KEY_DEBUG = "pro_debug_override"

        fun of(context: Context) = PrefsEntitlementStore(context.applicationContext.getSharedPreferences(FILE, Context.MODE_PRIVATE))
    }
}

/** Cached entitlement for code that runs without the UI (widgets, workers). */
object ProCache {
    fun isPro(context: Context): Boolean {
        val store = PrefsEntitlementStore.of(context)
        return store.cachedPro || (BuildConfig.DEBUG && store.debugOverride)
    }
}

/**
 * Google Play Billing for the one-time "ledgerly_pro" product. Billing talks to the Play Store
 * app over IPC; Ledgerly itself makes no network requests.
 */
class PlayBillingRepository(context: Context, private val onProChanged: (Boolean) -> Unit = {}) : BillingRepository {

    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val entitlement = ProEntitlement(PrefsEntitlementStore.of(appContext), BuildConfig.DEBUG)
    private val connectLock = Mutex()
    private val _price = MutableStateFlow<String?>(null)
    private var details: ProductDetails? = null

    override val isPro: StateFlow<Boolean> = entitlement.isPro
    override val pending: StateFlow<Boolean> = entitlement.pending
    override val price: StateFlow<String?> = _price.asStateFlow()
    override val debugOverride: StateFlow<Boolean> = entitlement.debugOverride
    override val debugAvailable: Boolean = BuildConfig.DEBUG

    private val client: BillingClient = BillingClient.newBuilder(appContext)
        .setListener { result, purchases ->
            if (result.responseCode == BillingClient.BillingResponseCode.OK && purchases != null) {
                scope.launch { handle(purchases, fullList = false) }
            } else if (result.responseCode == BillingClient.BillingResponseCode.ITEM_ALREADY_OWNED) {
                refresh()
            }
        }
        .enablePendingPurchases(PendingPurchasesParams.newBuilder().enableOneTimeProducts().build())
        .enableAutoServiceReconnection()
        .build()

    init {
        scope.launch { isPro.collect { onProChanged(it) } }
    }

    private suspend fun connect(): Boolean = connectLock.withLock {
        if (client.isReady) return true
        suspendCancellableCoroutine { cont ->
            client.startConnection(object : BillingClientStateListener {
                override fun onBillingSetupFinished(result: BillingResult) {
                    if (cont.isActive) cont.resume(result.responseCode == BillingClient.BillingResponseCode.OK)
                }
                override fun onBillingServiceDisconnected() {
                    if (cont.isActive) cont.resume(false)
                }
            })
        }
    }

    override fun refresh() {
        scope.launch { queryOwned() ; loadDetails() }
    }

    /** Returns true when Play answered (so the cache was replaced), false when it couldn't be reached. */
    private suspend fun queryOwned(): Boolean {
        if (!connect()) return false
        val params = QueryPurchasesParams.newBuilder().setProductType(BillingClient.ProductType.INAPP).build()
        val (result, purchases) = suspendCancellableCoroutine { cont ->
            client.queryPurchasesAsync(params) { r, list -> if (cont.isActive) cont.resume(r to list) }
        }
        if (result.responseCode != BillingClient.BillingResponseCode.OK) return false
        handle(purchases, fullList = true)
        return true
    }

    private suspend fun loadDetails(): ProductDetails? {
        details?.let { return it }
        if (!connect()) return null
        val params = QueryProductDetailsParams.newBuilder()
            .setProductList(
                listOf(
                    QueryProductDetailsParams.Product.newBuilder()
                        .setProductId(PRO_PRODUCT_ID)
                        .setProductType(BillingClient.ProductType.INAPP)
                        .build(),
                ),
            ).build()
        val found = suspendCancellableCoroutine { cont ->
            client.queryProductDetailsAsync(params) { r, res ->
                if (cont.isActive) cont.resume(if (r.responseCode == BillingClient.BillingResponseCode.OK) res.productDetailsList.firstOrNull() else null)
            }
        }
        if (found != null) {
            details = found
            _price.value = found.oneTimePurchaseOfferDetails?.formattedPrice
        }
        return found
    }

    private suspend fun handle(purchases: List<Purchase>, fullList: Boolean) {
        val owned = purchases.map { it.toOwned() }
        if (fullList) entitlement.applyQuery(owned) else entitlement.applyUpdate(owned)
        EntitlementLogic.toAcknowledge(owned).forEach { acknowledge(it.token) }
    }

    private suspend fun acknowledge(token: String) {
        if (!connect()) return
        val params = AcknowledgePurchaseParams.newBuilder().setPurchaseToken(token).build()
        suspendCancellableCoroutine { cont -> client.acknowledgePurchase(params) { if (cont.isActive) cont.resume(Unit) } }
    }

    override suspend fun buy(activity: Activity): String? {
        if (isPro.value && entitlement.playPro.value) return "Ledgerly Pro is already unlocked."
        if (!connect()) return "Google Play isn't available right now. Try again in a moment."
        val pd = loadDetails() ?: return "Ledgerly Pro isn't available from Google Play on this device yet."
        val params = BillingFlowParams.newBuilder()
            .setProductDetailsParamsList(listOf(BillingFlowParams.ProductDetailsParams.newBuilder().setProductDetails(pd).build()))
            .build()
        val result = client.launchBillingFlow(activity, params)
        return when (result.responseCode) {
            BillingClient.BillingResponseCode.OK -> null
            BillingClient.BillingResponseCode.ITEM_ALREADY_OWNED -> { queryOwned(); null }
            else -> "Couldn't open Google Play (${result.responseCode}). Try again."
        }
    }

    override suspend fun restore(): String {
        if (!queryOwned()) return "Couldn't reach Google Play. Your current unlock stays as it is."
        return when {
            entitlement.playPro.value -> "Ledgerly Pro restored. Thank you!"
            entitlement.pending.value -> "Your purchase is still pending. Pro unlocks once payment completes."
            else -> "No Ledgerly Pro purchase found for this Google account."
        }
    }

    override fun setDebugOverride(on: Boolean) = entitlement.setDebugOverride(on)

    private fun Purchase.toOwned() = OwnedPurchase(
        products = products,
        state = when (purchaseState) {
            Purchase.PurchaseState.PURCHASED -> OwnedState.PURCHASED
            Purchase.PurchaseState.PENDING -> OwnedState.PENDING
            else -> OwnedState.UNSPECIFIED
        },
        acknowledged = isAcknowledged,
        token = purchaseToken,
    )
}
