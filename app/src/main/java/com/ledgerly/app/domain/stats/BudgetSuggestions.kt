package com.ledgerly.app.domain.stats

import com.ledgerly.app.data.db.CategoryEntity
import com.ledgerly.app.data.db.TransactionWithCategory
import com.ledgerly.app.domain.model.TxType
import java.time.LocalDate
import java.time.YearMonth

/**
 * "Suggest budgets from my last 3 months": the average monthly spend per expense category over
 * the last [months] complete months, rounded up to a friendly number. Categories with no spend
 * are skipped. The overall suggestion is the rounded average of total monthly spend.
 */
object BudgetSuggestions {

    data class Suggestion(val category: CategoryEntity?, val amountMinor: Long)

    fun suggest(
        txs: List<TransactionWithCategory>,
        categories: List<CategoryEntity>,
        today: LocalDate = LocalDate.now(),
        months: Int = 3,
    ): List<Suggestion> {
        val end = YearMonth.from(today).minusMonths(1)
        val start = end.minusMonths((months - 1).toLong())
        val from = start.atDay(1).toEpochDay()
        val to = end.atEndOfMonth().toEpochDay()
        val perCategory = HashMap<Long, Long>()
        var total = 0L
        for (t in txs) {
            if (t.transaction.type != TxType.EXPENSE) continue
            val d = t.transaction.dateEpochDay
            if (d < from || d > to) continue
            perCategory[t.transaction.categoryId] = (perCategory[t.transaction.categoryId] ?: 0L) + t.transaction.amountMinor
            total += t.transaction.amountMinor
        }
        if (total == 0L) return emptyList()
        val byId = categories.filter { it.type == TxType.EXPENSE && !it.archived }.associateBy { it.id }
        val list = perCategory.entries
            .mapNotNull { (id, sum) -> byId[id]?.let { Suggestion(it, roundUpFriendly(sum / months)) } }
            .filter { it.amountMinor > 0 }
            .sortedByDescending { it.amountMinor }
        return listOf(Suggestion(null, roundUpFriendly(total / months))) + list
    }

    /** Rounds up to two significant digits (e.g. 11,109 → 12,000; 873 → 880), in minor units. */
    fun roundUpFriendly(amountMinor: Long): Long {
        if (amountMinor <= 0) return 0
        var step = 1L
        while (amountMinor / step >= 100) step *= 10
        return ((amountMinor + step - 1) / step) * step
    }
}
