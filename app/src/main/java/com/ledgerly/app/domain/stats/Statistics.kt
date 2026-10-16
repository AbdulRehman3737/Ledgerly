package com.ledgerly.app.domain.stats

import com.ledgerly.app.data.db.CategoryEntity
import com.ledgerly.app.data.db.TransactionWithCategory
import com.ledgerly.app.domain.model.TxType
import com.ledgerly.app.domain.time.Period
import java.time.YearMonth
import java.time.format.DateTimeFormatter

data class MonthPoint(
    val yearMonth: YearMonth,
    val income: Long = 0,
    val expense: Long = 0,
) {
    val net: Long get() = income - expense
    fun label(): String = yearMonth.format(DateTimeFormatter.ofPattern("MMM"))
}

data class DayPoint(
    val dayEpochDay: Long,
    val income: Long = 0,
    val expense: Long = 0,
) {
    val net: Long get() = income - expense
}

data class CatStat(
    val category: CategoryEntity,
    val amountMinor: Long,
)

/**
 * All aggregation logic is pure Kotlin operating on locally stored rows.
 * No data ever leaves the device.
 */
object Statistics {

    fun total(txs: List<TransactionWithCategory>, type: TxType, period: Period? = null): Long {
        var sum = 0L
        for (t in txs) {
            if (t.transaction.type != type) continue
            if (period != null && !period.contains(t.transaction.dateEpochDay)) continue
            sum += t.transaction.amountMinor
        }
        return sum
    }

    fun income(txs: List<TransactionWithCategory>, period: Period? = null): Long =
        total(txs, TxType.INCOME, period)

    fun expense(txs: List<TransactionWithCategory>, period: Period? = null): Long =
        total(txs, TxType.EXPENSE, period)

    fun net(txs: List<TransactionWithCategory>, period: Period? = null): Long =
        income(txs, period) - expense(txs, period)

    fun categoryBreakdown(txs: List<TransactionWithCategory>, type: TxType, period: Period? = null): List<CatStat> {
        val map = LinkedHashMap<Long, CatStat>()
        for (t in txs) {
            if (t.transaction.type != type) continue
            if (period != null && !period.contains(t.transaction.dateEpochDay)) continue
            val cat = t.category ?: continue
            val existing = map[cat.id]
            if (existing != null) {
                map[cat.id] = existing.copy(amountMinor = existing.amountMinor + t.transaction.amountMinor)
            } else {
                map[cat.id] = CatStat(cat, t.transaction.amountMinor)
            }
        }
        return map.values.sortedByDescending { it.amountMinor }
    }

    fun topCategories(txs: List<TransactionWithCategory>, type: TxType, n: Int, period: Period? = null): List<CatStat> =
        categoryBreakdown(txs, type, period).take(n)

    fun monthlySeries(txs: List<TransactionWithCategory>, months: List<YearMonth>): List<MonthPoint> {
        val map = HashMap<YearMonth, LongArray>()
        for (m in months) map[m] = longArrayOf(0, 0)
        for (t in txs) {
            val ym = java.time.LocalDate.ofEpochDay(t.transaction.dateEpochDay).let { YearMonth.from(it) }
            val arr = map[ym] ?: continue
            if (t.transaction.type == TxType.INCOME) arr[0] += t.transaction.amountMinor else arr[1] += t.transaction.amountMinor
        }
        return months.map { MonthPoint(it, map[it]!![0], map[it]!![1]) }
    }

    fun dailySeries(txs: List<TransactionWithCategory>, period: Period): List<DayPoint> {
        val days = period.start.toEpochDay()..period.endInclusive.toEpochDay()
        val map = HashMap<Long, LongArray>()
        for (d in days) map[d] = longArrayOf(0, 0)
        for (t in txs) {
            val e = map[t.transaction.dateEpochDay] ?: continue
            if (t.transaction.type == TxType.INCOME) e[0] += t.transaction.amountMinor else e[1] += t.transaction.amountMinor
        }
        return days.map { DayPoint(it, map[it]!![0], map[it]!![1]) }
    }

    fun spentForCategory(txs: List<TransactionWithCategory>, categoryId: Long, period: Period? = null): Long {
        var sum = 0L
        for (t in txs) {
            if (t.transaction.type != TxType.EXPENSE) continue
            if (t.transaction.categoryId != categoryId) continue
            if (period != null && !period.contains(t.transaction.dateEpochDay)) continue
            sum += t.transaction.amountMinor
        }
        return sum
    }

    /**
     * Cumulative spend per day of [month] (index 0 = day 1). Stops at [throughDay] (inclusive)
     * when given, so the current month's line ends today.
     */
    fun cumulativeDaily(
        txs: List<TransactionWithCategory>,
        type: TxType,
        month: java.time.YearMonth,
        throughDay: Int = month.lengthOfMonth(),
    ): List<Long> {
        val days = throughDay.coerceIn(0, month.lengthOfMonth())
        val perDay = LongArray(days)
        val first = month.atDay(1).toEpochDay()
        for (t in txs) {
            if (t.transaction.type != type) continue
            val idx = (t.transaction.dateEpochDay - first).toInt()
            if (idx in 0 until days) perDay[idx] += kotlin.math.abs(t.transaction.amountMinor)
        }
        var run = 0L
        return perDay.map { run += it; run }
    }

    /** One bar of the income-vs-expenses chart. */
    data class Bucket(val start: java.time.LocalDate, val label: String, val income: Long, val expense: Long)

    /**
     * Adaptive buckets for a period: days up to 31 days, ISO weeks up to ~3 months, months beyond
     * that. Fixes the "one giant bar" chart for single-month periods.
     */
    fun buckets(txs: List<TransactionWithCategory>, period: com.ledgerly.app.domain.time.Period): List<Bucket> {
        val days = period.endInclusive.toEpochDay() - period.start.toEpochDay() + 1
        val starts = mutableListOf<java.time.LocalDate>()
        val labels = mutableListOf<String>()
        when {
            days <= 31 -> {
                var d = period.start
                while (!d.isAfter(period.endInclusive)) { starts += d; labels += d.dayOfMonth.toString(); d = d.plusDays(1) }
            }
            days <= 92 -> {
                var d = period.start.with(java.time.temporal.TemporalAdjusters.previousOrSame(java.time.DayOfWeek.MONDAY))
                while (!d.isAfter(period.endInclusive)) {
                    starts += d
                    labels += d.format(java.time.format.DateTimeFormatter.ofPattern("d MMM"))
                    d = d.plusWeeks(1)
                }
            }
            else -> {
                var m = YearMonth.from(period.start)
                while (!m.isAfter(YearMonth.from(period.endInclusive))) {
                    starts += m.atDay(1)
                    labels += m.format(java.time.format.DateTimeFormatter.ofPattern("MMM"))
                    m = m.plusMonths(1)
                }
            }
        }
        val income = LongArray(starts.size)
        val expense = LongArray(starts.size)
        val startDays = starts.map { it.toEpochDay() }
        for (t in txs) {
            val day = t.transaction.dateEpochDay
            if (!period.contains(day)) continue
            var idx = startDays.binarySearch(day)
            if (idx < 0) idx = -idx - 2
            if (idx < 0) continue
            if (t.transaction.type == TxType.INCOME) income[idx] += t.transaction.amountMinor else expense[idx] += t.transaction.amountMinor
        }
        return starts.indices.map { Bucket(starts[it], labels[it], income[it], expense[it]) }
    }
}
