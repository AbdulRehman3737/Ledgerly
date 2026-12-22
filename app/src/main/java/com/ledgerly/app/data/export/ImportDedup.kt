package com.ledgerly.app.data.export

import com.ledgerly.app.domain.model.TxType
import java.util.Locale

/**
 * Recognises spreadsheet rows that are already in the ledger, so importing the same Money Manager
 * export twice (or an overlapping month) adds nothing the second time.
 *
 * It counts matches rather than just checking presence: two identical coffees on the same day in
 * the ledger cancel out two identical rows in the file, but a third row is still imported.
 */
class ImportDedup(existing: Iterable<String>) {
    private val remaining = HashMap<String, Int>().apply {
        for (k in existing) merge(k, 1, Int::plus)
    }

    /** True if [key] matches a ledger transaction not yet claimed by an earlier row; claims it. */
    fun claim(key: String): Boolean {
        val left = remaining[key] ?: return false
        if (left <= 1) remaining.remove(key) else remaining[key] = left - 1
        return true
    }

    companion object {
        fun key(type: TxType, amountMinor: Long, dateEpochDay: Long, note: String): String =
            "${type.name}|$amountMinor|$dateEpochDay|${note.trim().lowercase(Locale.ROOT)}"
    }
}
