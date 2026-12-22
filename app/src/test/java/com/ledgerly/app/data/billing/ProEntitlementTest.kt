package com.ledgerly.app.data.billing

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ProEntitlementTest {

    private fun purchase(state: OwnedState, acknowledged: Boolean = true, product: String = PRO_PRODUCT_ID, token: String = "t") =
        OwnedPurchase(listOf(product), state, acknowledged, token)

    @Test
    fun `only a completed purchase of ledgerly_pro grants Pro`() {
        assertTrue(EntitlementLogic.grantsPro(listOf(purchase(OwnedState.PURCHASED))))
        assertFalse(EntitlementLogic.grantsPro(listOf(purchase(OwnedState.PENDING))))
        assertFalse(EntitlementLogic.grantsPro(listOf(purchase(OwnedState.UNSPECIFIED))))
        assertFalse(EntitlementLogic.grantsPro(listOf(purchase(OwnedState.PURCHASED, product = "something_else"))))
        assertFalse(EntitlementLogic.grantsPro(emptyList()))
    }

    @Test
    fun `pending is reported only while nothing is purchased`() {
        assertTrue(EntitlementLogic.hasPending(listOf(purchase(OwnedState.PENDING))))
        assertFalse(EntitlementLogic.hasPending(listOf(purchase(OwnedState.PENDING), purchase(OwnedState.PURCHASED))))
        assertFalse(EntitlementLogic.hasPending(emptyList()))
    }

    @Test
    fun `only unacknowledged completed purchases need acknowledging`() {
        val list = listOf(
            purchase(OwnedState.PURCHASED, acknowledged = false, token = "a"),
            purchase(OwnedState.PURCHASED, acknowledged = true, token = "b"),
            purchase(OwnedState.PENDING, acknowledged = false, token = "c"),
            purchase(OwnedState.PURCHASED, acknowledged = false, product = "other", token = "d"),
        )
        assertEquals(listOf("a"), EntitlementLogic.toAcknowledge(list).map { it.token })
    }

    @Test
    fun `starts from the cache so Pro works offline at launch`() {
        assertTrue(ProEntitlement(InMemoryEntitlementStore(cachedPro = true), debugAllowed = false).isPro.value)
        assertFalse(ProEntitlement(InMemoryEntitlementStore(cachedPro = false), debugAllowed = false).isPro.value)
    }

    @Test
    fun `a successful query overrides the cache both ways`() {
        val store = InMemoryEntitlementStore(cachedPro = true)
        val e = ProEntitlement(store, debugAllowed = false)
        e.applyQuery(emptyList()) // e.g. refunded
        assertFalse(e.isPro.value)
        assertFalse(store.cachedPro)

        e.applyQuery(listOf(purchase(OwnedState.PURCHASED)))
        assertTrue(e.isPro.value)
        assertTrue(store.cachedPro)
    }

    @Test
    fun `pending purchase does not grant Pro until it completes`() {
        val store = InMemoryEntitlementStore()
        val e = ProEntitlement(store, debugAllowed = false)
        e.applyUpdate(listOf(purchase(OwnedState.PENDING, acknowledged = false)))
        assertFalse(e.isPro.value)
        assertTrue(e.pending.value)
        assertFalse(store.cachedPro)

        e.applyUpdate(listOf(purchase(OwnedState.PURCHASED, acknowledged = false)))
        assertTrue(e.isPro.value)
        assertFalse(e.pending.value)
        assertTrue(store.cachedPro)
    }

    @Test
    fun `pending found by a query keeps Pro off`() {
        val e = ProEntitlement(InMemoryEntitlementStore(), debugAllowed = false)
        e.applyQuery(listOf(purchase(OwnedState.PENDING, acknowledged = false)))
        assertFalse(e.isPro.value)
        assertTrue(e.pending.value)
    }

    @Test
    fun `a purchase update without Pro never revokes it`() {
        val e = ProEntitlement(InMemoryEntitlementStore(cachedPro = true), debugAllowed = false)
        e.applyUpdate(listOf(purchase(OwnedState.PURCHASED, product = "other")))
        assertTrue(e.isPro.value)
    }

    @Test
    fun `debug override works only when allowed`() {
        val release = ProEntitlement(InMemoryEntitlementStore(debugOverride = true), debugAllowed = false)
        assertFalse(release.isPro.value)
        release.setDebugOverride(true)
        assertFalse(release.isPro.value)

        val store = InMemoryEntitlementStore()
        val debug = ProEntitlement(store, debugAllowed = true)
        debug.setDebugOverride(true)
        assertTrue(debug.isPro.value)
        assertTrue(store.debugOverride)
        assertFalse(debug.playPro.value)
        // A real query result doesn't clear the override, and the override never touches the Play cache.
        debug.applyQuery(emptyList())
        assertTrue(debug.isPro.value)
        assertFalse(store.cachedPro)
        debug.setDebugOverride(false)
        assertFalse(debug.isPro.value)
    }
}
