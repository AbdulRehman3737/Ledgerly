package com.ledgerly.app.domain.stats

import com.ledgerly.app.data.db.CategoryEntity
import com.ledgerly.app.data.db.DebtDirection
import com.ledgerly.app.data.db.DebtEntity
import com.ledgerly.app.data.db.DebtPaymentEntity
import com.ledgerly.app.data.db.GoalContributionEntity
import com.ledgerly.app.data.db.GoalEntity
import com.ledgerly.app.data.db.TransactionEntity
import com.ledgerly.app.data.db.TransactionWithCategory
import com.ledgerly.app.domain.model.TxType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class Phase4LogicTest {

    private fun debt(id: Long, dir: DebtDirection, amount: Long) =
        DebtEntity(id = id, profileId = 1, person = "P$id", direction = dir, amountMinor = amount, dateEpochDay = 0, dueEpochDay = null, note = "", createdAt = 0)

    @Test
    fun `debts net position and settlement`() {
        val debts = listOf(debt(1, DebtDirection.LENT, 10_000), debt(2, DebtDirection.BORROWED, 3_000))
        val pays = listOf(DebtPaymentEntity(debtId = 1, amountMinor = 4_000, dateEpochDay = 0, createdAt = 0), DebtPaymentEntity(debtId = 2, amountMinor = 3_000, dateEpochDay = 0, createdAt = 0))
        assertEquals(6_000L, Debts.remaining(debts[0], pays))
        assertTrue(Debts.isSettled(debts[1], pays))
        assertEquals(6_000L, Debts.netPosition(debts, pays))
    }

    @Test
    fun `goal progress and monthly pace`() {
        val goal = GoalEntity(id = 1, profileId = 1, name = "Trip", icon = "travel", colorArgb = 0, targetMinor = 120_000, deadlineEpochDay = LocalDate.of(2026, 12, 15).toEpochDay(), createdAt = 0)
        val c = listOf(GoalContributionEntity(goalId = 1, amountMinor = 30_000, dateEpochDay = 0, createdAt = 0))
        assertEquals(0.25f, Goals.progress(goal, c), 0.0001f)
        assertEquals(30_000L, Goals.monthlyNeeded(goal, c, LocalDate.of(2026, 10, 16)))
        assertNull(Goals.monthlyNeeded(goal.copy(deadlineEpochDay = null), c))
    }

    @Test
    fun `fx converts with micro rates and leaves the base untouched`() {
        val rates = mapOf("USD" to 280_000_000L) // 1 USD = 280 PKR
        assertEquals(2_800_000L, Fx.toBase(10_000, "USD", "PKR", rates))
        assertEquals(500L, Fx.toBase(500, "PKR", "PKR", rates))
        assertEquals(280_500_000L, Fx.parseRateMicro("280.5"))
        assertEquals("280.5", Fx.formatRate(280_500_000L))
    }

    private val food = CategoryEntity(id = 2, profileId = 1, name = "Food", type = TxType.EXPENSE, icon = "food", colorArgb = 0, isSystem = true)

    private fun tx(day: LocalDate, amount: Long, note: String = "") = TransactionWithCategory(
        TransactionEntity(profileId = 1, categoryId = 2, type = TxType.EXPENSE, amountMinor = amount, dateEpochDay = day.toEpochDay(), note = note, createdAt = 0),
        food,
    )

    @Test
    fun `insights spot category increases, habits and quiet days`() {
        val today = LocalDate.of(2026, 10, 16)
        val txs = listOf(
            tx(LocalDate.of(2026, 9, 5), 1_000, "zero degree"),
            tx(LocalDate.of(2026, 10, 3), 1_000, "zero degree"),
            tx(LocalDate.of(2026, 10, 10), 2_000, "zero degree"),
        )
        val insights = InsightsEngine.generate(txs, today) { "Rs $it" }
        assertTrue(insights.any { it.kind == Insight.Kind.UP && it.title.startsWith("Food is up 200%") })
        assertTrue(insights.any { it.kind == Insight.Kind.HABIT })
        assertTrue(insights.any { it.kind == Insight.Kind.STREAK && it.title.startsWith("14 no-spend days") })
    }
}
