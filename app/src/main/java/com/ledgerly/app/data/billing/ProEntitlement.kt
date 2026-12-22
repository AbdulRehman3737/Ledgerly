package com.ledgerly.app.data.billing

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Pure entitlement logic for "Ledgerly Pro" (a one-time, non-consumable Play product).
 * Nothing here touches Android or the Billing Library, so it runs in JVM unit tests;
 * [PlayBillingRepository] maps Play's Purchase objects to [OwnedPurchase] and feeds them in.
 */

const val PRO_PRODUCT_ID = "ledgerly_pro"

enum class OwnedState { PURCHASED, PENDING, UNSPECIFIED }

/** The parts of a Play Purchase the entitlement depends on. */
data class OwnedPurchase(
    val products: List<String>,
    val state: OwnedState,
    val acknowledged: Boolean,
    val token: String,
)

object EntitlementLogic {
    /** Only a completed purchase unlocks Pro; pending (e.g. cash at a store) never does. */
    fun grantsPro(purchases: List<OwnedPurchase>): Boolean =
        purchases.any { PRO_PRODUCT_ID in it.products && it.state == OwnedState.PURCHASED }

    fun hasPending(purchases: List<OwnedPurchase>): Boolean =
        purchases.any { PRO_PRODUCT_ID in it.products && it.state == OwnedState.PENDING } && !grantsPro(purchases)

    /** Completed purchases Play still needs us to acknowledge (unacknowledged ones refund after 3 days). */
    fun toAcknowledge(purchases: List<OwnedPurchase>): List<OwnedPurchase> =
        purchases.filter { PRO_PRODUCT_ID in it.products && it.state == OwnedState.PURCHASED && !it.acknowledged }
}

/** Where the last known entitlement survives between launches (SharedPreferences on device). */
interface EntitlementStore {
    var cachedPro: Boolean
    var debugOverride: Boolean
}

class InMemoryEntitlementStore(override var cachedPro: Boolean = false, override var debugOverride: Boolean = false) : EntitlementStore

/**
 * Holds the Pro state. Starts from the cache so Pro works offline at launch; a successful
 * Play purchases query replaces it (including revoking after a refund). Purchase updates
 * from the buy flow can only grant, since they list just the purchases that changed.
 *
 * [debugAllowed] is BuildConfig.DEBUG in the app: the override is ignored in release builds.
 */
class ProEntitlement(private val store: EntitlementStore, private val debugAllowed: Boolean) {

    private val _playPro = MutableStateFlow(store.cachedPro)
    private val _pending = MutableStateFlow(false)
    private val _debug = MutableStateFlow(debugAllowed && store.debugOverride)
    private val _isPro = MutableStateFlow(compute())

    /** True when Play (or, in debug builds only, the override) says Pro is unlocked. */
    val isPro: StateFlow<Boolean> = _isPro.asStateFlow()
    /** A purchase is waiting for payment; Pro is not granted yet. */
    val pending: StateFlow<Boolean> = _pending.asStateFlow()
    val debugOverride: StateFlow<Boolean> = _debug.asStateFlow()
    /** Play's answer alone, ignoring the debug override. */
    val playPro: StateFlow<Boolean> = _playPro.asStateFlow()

    private fun compute() = _playPro.value || _debug.value

    private fun publish() { _isPro.value = compute() }

    /** Result of a *successful* queryPurchasesAsync: the full list of what the user owns. */
    fun applyQuery(purchases: List<OwnedPurchase>) {
        val pro = EntitlementLogic.grantsPro(purchases)
        _playPro.value = pro
        _pending.value = EntitlementLogic.hasPending(purchases)
        store.cachedPro = pro
        publish()
    }

    /** Purchases reported by PurchasesUpdatedListener after the buy flow. */
    fun applyUpdate(purchases: List<OwnedPurchase>) {
        if (EntitlementLogic.grantsPro(purchases)) {
            _playPro.value = true
            _pending.value = false
            store.cachedPro = true
        } else if (EntitlementLogic.hasPending(purchases)) {
            _pending.value = true
        }
        publish()
    }

    fun setDebugOverride(on: Boolean) {
        if (!debugAllowed) return
        store.debugOverride = on
        _debug.value = on
        publish()
    }
}
