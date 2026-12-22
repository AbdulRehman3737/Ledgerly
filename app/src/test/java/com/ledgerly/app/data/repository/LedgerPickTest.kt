package com.ledgerly.app.data.repository

import com.ledgerly.app.data.db.ProfileEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** The repository scopes every query to one ledger row; this pins down which row that is. */
class LedgerPickTest {

    private fun row(id: Long, createdAt: Long, currency: String = "USD") =
        ProfileEntity(id = id, name = "L$id", icon = "avatar_wallet", colorArgb = 0, currencyCode = currency, createdAt = createdAt)

    @Test fun noRowsMeansNotOnboarded() {
        assertNull(LedgerRepository.pickLedger(emptyList()))
    }

    @Test fun freshInstallUsesTheCanonicalRow() {
        assertEquals(LedgerRepository.LEDGER_PROFILE_ID, LedgerRepository.pickLedger(listOf(row(1, 10)))?.id)
    }

    @Test fun canonicalRowWinsEvenWhenNotOldest() {
        // Rows arrive ordered by createdAt; an older legacy row must not shadow id 1.
        assertEquals(1L, LedgerRepository.pickLedger(listOf(row(7, 5), row(1, 10)))?.id)
    }

    @Test fun migratedInstallWithoutCanonicalRowUsesOldest() {
        val picked = LedgerRepository.pickLedger(listOf(row(4, 5, "PKR"), row(9, 10, "EUR")))
        assertEquals(4L, picked?.id)
        assertEquals("PKR", picked?.currencyCode)
    }
}
