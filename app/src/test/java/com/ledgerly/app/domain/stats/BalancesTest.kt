package com.ledgerly.app.domain.stats

import com.ledgerly.app.data.db.AccountEntity
import com.ledgerly.app.data.db.AccountType
import com.ledgerly.app.data.db.TransactionEntity
import com.ledgerly.app.data.db.TransferEntity
import com.ledgerly.app.data.db.TransferKind
import com.ledgerly.app.domain.model.TxType
import org.junit.Assert.assertEquals
import org.junit.Test

class BalancesTest {

    private fun acct(id: Long, opening: Long = 0, archived: Boolean = false) =
        AccountEntity(id = id, profileId = 1, name = "A$id", type = AccountType.CASH, colorArgb = 0, openingBalanceMinor = opening, currencyCode = "PKR", archived = archived, createdAt = 0)

    private fun tx(account: Long, type: TxType, amount: Long, day: Long = 10) =
        TransactionEntity(profileId = 1, categoryId = 1, type = type, amountMinor = amount, dateEpochDay = day, createdAt = 0, accountId = account)

    private fun tr(from: Long?, to: Long?, amount: Long, kind: TransferKind = TransferKind.TRANSFER) =
        TransferEntity(profileId = 1, kind = kind, fromAccountId = from, toAccountId = to, amountMinor = amount, dateEpochDay = 10, createdAt = 0)

    @Test
    fun `transfers move money without changing net worth`() {
        val accounts = listOf(acct(1, opening = 10_000), acct(2))
        val txs = listOf(tx(1, TxType.INCOME, 5_000), tx(1, TxType.EXPENSE, 2_000))
        val transfers = listOf(tr(1, 2, 3_000))
        val per = Balances.perAccount(accounts, txs, transfers)
        assertEquals(10_000L, per[1])
        assertEquals(3_000L, per[2])
        assertEquals(13_000L, Balances.netWorth(accounts, txs, transfers))
    }

    @Test
    fun `adjustments are one sided`() {
        val accounts = listOf(acct(1))
        val up = Balances.perAccount(accounts, emptyList(), listOf(tr(null, 1, 700, TransferKind.ADJUSTMENT)))
        assertEquals(700L, up[1])
        val down = Balances.perAccount(accounts, emptyList(), listOf(tr(1, null, 700, TransferKind.ADJUSTMENT)))
        assertEquals(-700L, down[1])
        assertEquals(-250L, Balances.adjustmentFor(currentMinor = 1_000, actualMinor = 750))
    }

    @Test
    fun `archived accounts are excluded from net worth`() {
        val accounts = listOf(acct(1, 100), acct(2, 900, archived = true))
        assertEquals(100L, Balances.netWorth(accounts, emptyList(), emptyList()))
    }
}
