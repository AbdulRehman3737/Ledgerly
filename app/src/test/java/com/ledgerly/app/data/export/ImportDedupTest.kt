package com.ledgerly.app.data.export

import com.ledgerly.app.domain.model.TxType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ImportDedupTest {

    private fun k(amount: Long, day: Long = 20_000, note: String = "Coffee", type: TxType = TxType.EXPENSE) =
        ImportDedup.key(type, amount, day, note)

    @Test
    fun reimportingTheSameRowsAddsNothing() {
        val rows = listOf(k(450), k(1200, note = "Lunch"), k(500_000, note = "", type = TxType.INCOME))
        val dedup = ImportDedup(rows)
        assertEquals(0, rows.count { !dedup.claim(it) })
    }

    @Test
    fun identicalRowsAreCountedNotCollapsed() {
        val dedup = ImportDedup(listOf(k(450), k(450)))
        assertTrue(dedup.claim(k(450)))
        assertTrue(dedup.claim(k(450)))
        assertFalse("a third identical coffee is new", dedup.claim(k(450)))
    }

    @Test
    fun anyDifferenceMakesARowNew() {
        val dedup = ImportDedup(listOf(k(450)))
        assertFalse(dedup.claim(k(451)))
        assertFalse(dedup.claim(k(450, day = 20_001)))
        assertFalse(dedup.claim(k(450, note = "Tea")))
        assertFalse(dedup.claim(k(450, type = TxType.INCOME)))
        assertTrue(dedup.claim(k(450)))
    }

    @Test
    fun noteMatchIgnoresCaseAndSurroundingSpace() {
        val dedup = ImportDedup(listOf(k(450, note = "Coffee")))
        assertTrue(dedup.claim(k(450, note = "  coffee ")))
    }
}
