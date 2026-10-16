package com.ledgerly.app.domain.stats

import com.ledgerly.app.data.db.CategoryEntity
import com.ledgerly.app.data.db.TransactionEntity
import com.ledgerly.app.data.db.TransactionWithCategory
import com.ledgerly.app.domain.model.TxType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CategoryRankingTest {

    private fun cat(id: Long, name: String, type: TxType = TxType.EXPENSE) =
        CategoryEntity(id = id, profileId = 1, name = name, type = type, icon = "x", colorArgb = 1, isSystem = false)

    private fun tx(id: Long, catId: Long, day: Long, note: String = "", type: TxType = TxType.EXPENSE) =
        TransactionWithCategory(
            TransactionEntity(id = id, profileId = 1, categoryId = catId, type = type, amountMinor = 100, dateEpochDay = day, note = note, createdAt = 0),
            null,
        )

    private val cats = listOf(cat(1, "Bills"), cat(2, "Food"), cat(3, "Car"), cat(9, "Salary", TxType.INCOME))

    @Test
    fun `most used in the window comes first`() {
        val txs = listOf(tx(1, 2, 100), tx(2, 2, 101), tx(3, 1, 102))
        val ranked = CategoryRanking.rank(cats, txs, TxType.EXPENSE, todayEpochDay = 110)
        assertEquals(listOf("Food", "Bills", "Car"), ranked.map { it.name })
    }

    @Test
    fun `old usage outside the window does not count`() {
        val txs = listOf(tx(1, 3, 1), tx(2, 3, 2), tx(3, 1, 105))
        val ranked = CategoryRanking.rank(cats, txs, TxType.EXPENSE, todayEpochDay = 110)
        assertEquals("Bills", ranked.first().name)
    }

    @Test
    fun `notes predict the category`() {
        val txs = listOf(tx(1, 2, 100, "zero degree"), tx(2, 2, 101, "Zero Degree"), tx(3, 1, 102, "internet"))
        assertEquals(2L, CategoryRanking.predictFromNote("zero degree", txs, TxType.EXPENSE))
        assertEquals(1L, CategoryRanking.predictFromNote("inter", txs, TxType.EXPENSE))
        assertNull(CategoryRanking.predictFromNote("x", txs, TxType.EXPENSE))
    }

    @Test
    fun `note suggestions are prefix matches by frequency`() {
        val txs = listOf(tx(1, 2, 1, "zero degree"), tx(2, 2, 2, "zero degree"), tx(3, 2, 3, "zinger"))
        assertEquals(listOf("zero degree", "zinger"), CategoryRanking.noteSuggestions("z", txs, TxType.EXPENSE))
    }

    @Test
    fun `last used picks the latest of the type`() {
        val txs = listOf(tx(1, 2, 100), tx(2, 3, 105), tx(3, 9, 106, type = TxType.INCOME))
        assertEquals(3L, CategoryRanking.lastUsed(txs, TxType.EXPENSE))
    }
}
