package com.ledgerly.app.domain.stats

import com.ledgerly.app.data.db.CategoryEntity
import com.ledgerly.app.data.db.TransactionWithCategory
import com.ledgerly.app.domain.model.TxType

/**
 * Orders categories for the Add sheet's quick strip: most used in the last 90 days first,
 * ties broken by recency, then alphabetically. Also predicts a category from a note using
 * the notes the user has written before ("zero degree" → Food).
 */
object CategoryRanking {

    fun rank(
        categories: List<CategoryEntity>,
        txs: List<TransactionWithCategory>,
        type: TxType,
        todayEpochDay: Long,
        windowDays: Int = 90,
    ): List<CategoryEntity> {
        val candidates = categories.filter { it.type == type && !it.archived }
        val from = todayEpochDay - windowDays
        val counts = HashMap<Long, Int>()
        val lastUsed = HashMap<Long, Long>()
        for (t in txs) {
            if (t.transaction.type != type) continue
            val id = t.transaction.categoryId
            val day = t.transaction.dateEpochDay
            if (day >= from) counts[id] = (counts[id] ?: 0) + 1
            if (day > (lastUsed[id] ?: Long.MIN_VALUE)) lastUsed[id] = day
        }
        return candidates.sortedWith(
            compareByDescending<CategoryEntity> { counts[it.id] ?: 0 }
                .thenByDescending { lastUsed[it.id] ?: Long.MIN_VALUE }
                .thenBy { it.name.lowercase() },
        )
    }

    /** The category most recently used of [type], if any. */
    fun lastUsed(txs: List<TransactionWithCategory>, type: TxType): Long? =
        txs.filter { it.transaction.type == type }
            .maxByOrNull { it.transaction.dateEpochDay * 1_000_000 + it.transaction.id }
            ?.transaction?.categoryId

    /** Predicts a category from previous notes: exact match first, then prefix match. */
    fun predictFromNote(note: String, txs: List<TransactionWithCategory>, type: TxType): Long? {
        val n = note.trim().lowercase()
        if (n.length < 2) return null
        val sameType = txs.filter { it.transaction.type == type && it.transaction.note.isNotBlank() }
        fun best(match: (String) -> Boolean): Long? = sameType
            .filter { match(it.transaction.note.trim().lowercase()) }
            .groupingBy { it.transaction.categoryId }
            .eachCount()
            .maxByOrNull { it.value }
            ?.key
        return best { it == n } ?: best { it.startsWith(n) }
    }

    /** Distinct previous notes that start with what's typed, most frequent first. */
    fun noteSuggestions(prefix: String, txs: List<TransactionWithCategory>, type: TxType, limit: Int = 5): List<String> {
        val p = prefix.trim().lowercase()
        return txs.asSequence()
            .filter { it.transaction.type == type && it.transaction.note.isNotBlank() }
            .map { it.transaction.note.trim() }
            .filter { p.isEmpty() || (it.lowercase().startsWith(p) && it.lowercase() != p) }
            .groupingBy { it }
            .eachCount()
            .entries
            .sortedByDescending { it.value }
            .take(limit)
            .map { it.key }
    }
}
