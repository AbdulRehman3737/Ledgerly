package com.ledgerly.app.domain.stats

import com.ledgerly.app.data.db.AccountEntity
import com.ledgerly.app.data.db.TransactionEntity
import com.ledgerly.app.data.db.TransferEntity
import com.ledgerly.app.domain.model.TxType

/**
 * Account balances: opening balance + income − expenses + transfers in − transfers out
 * (adjustments are one-sided transfers). Transfers and adjustments never count as income or
 * spending anywhere else in the app.
 */
object Balances {

    fun perAccount(
        accounts: List<AccountEntity>,
        transactions: List<TransactionEntity>,
        transfers: List<TransferEntity>,
        throughEpochDay: Long = Long.MAX_VALUE,
    ): Map<Long, Long> {
        val out = HashMap<Long, Long>()
        for (a in accounts) out[a.id] = a.openingBalanceMinor
        for (t in transactions) {
            if (t.dateEpochDay > throughEpochDay) continue
            val delta = if (t.type == TxType.INCOME) t.amountMinor else -t.amountMinor
            out[t.accountId] = (out[t.accountId] ?: 0L) + delta
        }
        for (t in transfers) {
            if (t.dateEpochDay > throughEpochDay) continue
            t.fromAccountId?.let { out[it] = (out[it] ?: 0L) - t.amountMinor }
            t.toAccountId?.let { out[it] = (out[it] ?: 0L) + (t.toAmountMinor ?: t.amountMinor) }
        }
        return out
    }

    /** Total across non-archived accounts. */
    fun netWorth(accounts: List<AccountEntity>, transactions: List<TransactionEntity>, transfers: List<TransferEntity>): Long {
        val per = perAccount(accounts, transactions, transfers)
        return accounts.filter { !it.archived }.sumOf { per[it.id] ?: 0L }
    }

    /**
     * The one-sided transfer needed so [accountId]'s balance becomes [actualMinor]:
     * positive = money appears (to the account), negative = money disappears (from it).
     */
    fun adjustmentFor(currentMinor: Long, actualMinor: Long): Long = actualMinor - currentMinor
}
