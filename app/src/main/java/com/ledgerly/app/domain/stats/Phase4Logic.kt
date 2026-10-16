package com.ledgerly.app.domain.stats

import com.ledgerly.app.data.db.DebtDirection
import com.ledgerly.app.data.db.DebtEntity
import com.ledgerly.app.data.db.DebtPaymentEntity
import com.ledgerly.app.data.db.GoalContributionEntity
import com.ledgerly.app.data.db.GoalEntity
import com.ledgerly.app.data.db.TransactionWithCategory
import com.ledgerly.app.domain.model.TxType
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.ChronoUnit

/** Debts: what's still owed after payments, and the net position with everyone. */
object Debts {
    fun remaining(debt: DebtEntity, payments: List<DebtPaymentEntity>): Long =
        (debt.amountMinor - payments.filter { it.debtId == debt.id }.sumOf { it.amountMinor }).coerceAtLeast(0L)

    fun isSettled(debt: DebtEntity, payments: List<DebtPaymentEntity>) = remaining(debt, payments) == 0L

    /** Positive: others owe you more than you owe them. */
    fun netPosition(debts: List<DebtEntity>, payments: List<DebtPaymentEntity>): Long =
        debts.sumOf { d -> remaining(d, payments).let { if (d.direction == DebtDirection.LENT) it else -it } }
}

/** Savings goals: saved so far, progress, and how much per month keeps the deadline. */
object Goals {
    fun saved(goal: GoalEntity, contributions: List<GoalContributionEntity>): Long =
        contributions.filter { it.goalId == goal.id }.sumOf { it.amountMinor }.coerceAtLeast(0L)

    fun progress(goal: GoalEntity, contributions: List<GoalContributionEntity>): Float =
        if (goal.targetMinor <= 0) 0f else (saved(goal, contributions).toFloat() / goal.targetMinor).coerceIn(0f, 1f)

    /** Per-month amount needed to reach the target by the deadline (null without a deadline or once reached). */
    fun monthlyNeeded(goal: GoalEntity, contributions: List<GoalContributionEntity>, today: LocalDate = LocalDate.now()): Long? {
        val deadline = goal.deadlineEpochDay?.let(LocalDate::ofEpochDay) ?: return null
        val left = goal.targetMinor - saved(goal, contributions)
        if (left <= 0) return null
        val months = ChronoUnit.MONTHS.between(YearMonth.from(today), YearMonth.from(deadline)).coerceAtLeast(0) + 1
        return (left + months - 1) / months
    }
}

/**
 * Manual exchange rates (offline). A rate is stored as micro-units of the base currency per one
 * unit of the foreign currency; conversion is exact BigDecimal math, rounded half-up.
 */
object Fx {
    fun toBase(amountMinor: Long, code: String, baseCode: String, ratesMicro: Map<String, Long>): Long {
        if (code.equals(baseCode, ignoreCase = true)) return amountMinor
        val rate = ratesMicro[code.uppercase()] ?: return amountMinor
        return BigDecimal.valueOf(amountMinor).multiply(BigDecimal.valueOf(rate))
            .divide(BigDecimal.valueOf(1_000_000), 0, RoundingMode.HALF_UP).longValueExact()
    }

    fun parseRateMicro(text: String): Long? = text.trim().replace(",", ".").toBigDecimalOrNull()
        ?.takeIf { it.signum() > 0 }
        ?.multiply(BigDecimal.valueOf(1_000_000))?.setScale(0, RoundingMode.HALF_UP)?.longValueExact()

    fun formatRate(micro: Long): String = BigDecimal.valueOf(micro).divide(BigDecimal.valueOf(1_000_000)).stripTrailingZeros().toPlainString()
}

/** One insight card. [amountMinor] is optional supporting money for typesetting. */
data class Insight(val kind: Kind, val title: String, val body: String, val amountMinor: Long? = null, val categoryId: Long? = null) {
    enum class Kind { UP, DOWN, UNUSUAL, HABIT, STREAK }
}

/**
 * Plain-language insights from the user's own history (spec Phase 4): biggest category change
 * vs last month (same point in the month), unusually large spends, the most frequent place,
 * and no-spend days. Everything is computed locally.
 */
object InsightsEngine {

    fun generate(txs: List<TransactionWithCategory>, today: LocalDate = LocalDate.now(), formatMoney: (Long) -> String): List<Insight> {
        val out = mutableListOf<Insight>()
        val expenses = txs.filter { it.transaction.type == TxType.EXPENSE }
        val month = YearMonth.from(today)
        val day = today.dayOfMonth
        val thisStart = month.atDay(1).toEpochDay()
        val lastMonth = month.minusMonths(1)
        val lastStart = lastMonth.atDay(1).toEpochDay()
        val lastSameDay = lastMonth.atDay(minOf(day, lastMonth.lengthOfMonth())).toEpochDay()

        // 1) Category change vs last month at the same point.
        val thisByCat = expenses.filter { it.transaction.dateEpochDay in thisStart..today.toEpochDay() }.groupBy { it.transaction.categoryId }
        val lastByCat = expenses.filter { it.transaction.dateEpochDay in lastStart..lastSameDay }.groupBy { it.transaction.categoryId }
        val changes = (thisByCat.keys + lastByCat.keys).map { id ->
            val now = thisByCat[id].orEmpty().sumOf { it.transaction.amountMinor }
            val before = lastByCat[id].orEmpty().sumOf { it.transaction.amountMinor }
            Triple(id, now, before)
        }.filter { (_, now, before) -> before > 0 && now > 0 }
        changes.maxByOrNull { (_, now, before) -> now - before }?.let { (id, now, before) ->
            val name = (thisByCat[id] ?: lastByCat[id])?.firstOrNull()?.category?.name ?: "A category"
            if (now > before * 5 / 4) {
                out += Insight(Insight.Kind.UP, "$name is up ${(now - before) * 100 / before}%", "You've spent ${formatMoney(now)} on $name so far, against ${formatMoney(before)} by this point last month.", now - before, id)
            }
        }
        changes.minByOrNull { (_, now, before) -> now - before }?.let { (id, now, before) ->
            val name = (thisByCat[id] ?: lastByCat[id])?.firstOrNull()?.category?.name ?: "A category"
            if (now < before * 3 / 4) {
                out += Insight(Insight.Kind.DOWN, "$name is down ${(before - now) * 100 / before}%", "Nice — ${formatMoney(before - now)} less on $name than at this point last month.", before - now, id)
            }
        }

        // 2) Unusually large spend this month: > 3x the category's median over the last 90 days.
        val from = today.minusDays(90).toEpochDay()
        val recent = expenses.filter { it.transaction.dateEpochDay >= from }
        val medians = recent.groupBy { it.transaction.categoryId }.mapValues { (_, l) ->
            val sorted = l.map { it.transaction.amountMinor }.sorted()
            if (sorted.size < 4) null else sorted[sorted.size / 2]
        }
        expenses.filter { it.transaction.dateEpochDay >= thisStart }
            .filter { t -> medians[t.transaction.categoryId]?.let { t.transaction.amountMinor > it * 3 } == true }
            .maxByOrNull { it.transaction.amountMinor }
            ?.let { t ->
                val what = t.transaction.note.ifBlank { t.category?.name ?: "One expense" }
                out += Insight(Insight.Kind.UNUSUAL, "A bigger spend than usual", "$what (${formatMoney(t.transaction.amountMinor)}) is over 3× your typical ${t.category?.name ?: "spend"}.", t.transaction.amountMinor, t.transaction.categoryId)
            }

        // 3) Most frequent place/note over the last 90 days.
        recent.filter { it.transaction.note.isNotBlank() }
            .groupBy { it.transaction.note.trim().lowercase() }
            .filter { it.value.size >= 3 }
            .maxByOrNull { it.value.size }
            ?.let { (_, list) ->
                val total = list.sumOf { it.transaction.amountMinor }
                out += Insight(Insight.Kind.HABIT, "Your regular: ${list.first().transaction.note.trim()}", "${list.size} times in 90 days, ${formatMoney(total)} in total.", total)
            }

        // 4) No-spend days this month.
        val spendDays = expenses.filter { it.transaction.dateEpochDay in thisStart..today.toEpochDay() }.map { it.transaction.dateEpochDay }.toSet()
        val quiet = day - spendDays.size
        if (day >= 7 && quiet >= 3) {
            out += Insight(Insight.Kind.STREAK, "$quiet no-spend days this month", "Out of $day days so far. Every quiet day adds up.")
        }
        return out
    }
}

/** Tags are written inline in notes as #words; stored lowercase, space-separated, de-duplicated. */
object Tags {
    private val pattern = Regex("""#([\p{L}\p{N}_-]{1,30})""")

    fun fromNote(note: String): String =
        pattern.findAll(note).map { it.groupValues[1].lowercase() }.distinct().joinToString(" ")

    fun list(tags: String): List<String> = tags.split(' ').filter { it.isNotBlank() }
}
