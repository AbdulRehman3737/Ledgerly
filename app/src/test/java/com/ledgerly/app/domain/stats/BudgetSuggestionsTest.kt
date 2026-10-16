package com.ledgerly.app.domain.stats

import com.ledgerly.app.data.db.CategoryEntity
import com.ledgerly.app.data.db.TransactionEntity
import com.ledgerly.app.data.db.TransactionWithCategory
import com.ledgerly.app.domain.model.TxType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class BudgetSuggestionsTest {

    private fun cat(id: Long, name: String) =
        CategoryEntity(id = id, profileId = 1, name = name, type = TxType.EXPENSE, icon = "x", colorArgb = 1, isSystem = false)

    private fun tx(catId: Long, amount: Long, date: LocalDate) = TransactionWithCategory(
        TransactionEntity(profileId = 1, categoryId = catId, type = TxType.EXPENSE, amountMinor = amount, dateEpochDay = date.toEpochDay(), createdAt = 0),
        null,
    )

    @Test
    fun `rounds up to two significant digits`() {
        assertEquals(1_200_000L, BudgetSuggestions.roundUpFriendly(1_110_900L))
        assertEquals(88_000L, BudgetSuggestions.roundUpFriendly(87_300L))
        assertEquals(50L, BudgetSuggestions.roundUpFriendly(50L))
    }

    @Test
    fun `averages the last three complete months and ignores the current one`() {
        val today = LocalDate.of(2026, 10, 16)
        val txs = listOf(
            tx(1, 300_000, LocalDate.of(2026, 7, 5)),
            tx(1, 300_000, LocalDate.of(2026, 8, 5)),
            tx(1, 300_000, LocalDate.of(2026, 9, 5)),
            tx(2, 900_000, LocalDate.of(2026, 10, 2)), // current month: ignored
            tx(2, 90_000, LocalDate.of(2026, 6, 2)), // too old: ignored
        )
        val s = BudgetSuggestions.suggest(txs, listOf(cat(1, "Food"), cat(2, "Bills")), today)
        assertNull(s.first().category)
        assertEquals(300_000L, s.first().amountMinor)
        assertEquals(listOf("Food"), s.drop(1).map { it.category?.name })
    }

    @Test
    fun `no history means no suggestions`() {
        assertTrue(BudgetSuggestions.suggest(emptyList(), listOf(cat(1, "Food"))).isEmpty())
    }
}
