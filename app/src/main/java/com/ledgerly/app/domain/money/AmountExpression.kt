package com.ledgerly.app.domain.money

import java.math.BigDecimal
import java.math.RoundingMode

/**
 * The Add-sheet keypad's input model: digits, one decimal point per number, and + − × ÷.
 * Values use '.' internally; the UI swaps in the locale's separator for display.
 */
data class AmountExpression(val raw: String = "") {

    val hasOperator: Boolean get() = raw.drop(1).any { it in OPS }

    fun input(key: Char, decimals: Int): AmountExpression {
        val last = raw.lastOrNull()
        return when {
            key.isDigit() -> {
                val current = currentNumber()
                val fraction = current.substringAfter('.', "")
                when {
                    current.contains('.') && fraction.length >= decimals -> this
                    current == "0" -> AmountExpression(raw.dropLast(1) + key)
                    current.replace(".", "").length >= 12 -> this
                    else -> AmountExpression(raw + key)
                }
            }
            key == '.' -> when {
                decimals == 0 -> this
                currentNumber().contains('.') -> this
                last == null || last in OPS -> AmountExpression(raw + "0.")
                else -> AmountExpression(raw + key)
            }
            key in OPS -> when {
                raw.isEmpty() -> this
                last in OPS -> AmountExpression(raw.dropLast(1) + key)
                last == '.' -> AmountExpression(raw.dropLast(1) + key)
                else -> AmountExpression(raw + key)
            }
            else -> this
        }
    }

    fun backspace(): AmountExpression = AmountExpression(raw.dropLast(1))

    fun clear(): AmountExpression = AmountExpression("")

    /** Evaluates with × ÷ before + −. Returns null for empty input, division by zero or a negative total. */
    fun evaluateMinor(decimals: Int): Long? {
        if (raw.isEmpty()) return null
        val trimmed = raw.trimEnd { it in OPS || it == '.' }
        if (trimmed.isEmpty()) return null
        val numbers = mutableListOf<BigDecimal>()
        val ops = mutableListOf<Char>()
        val sb = StringBuilder()
        for (ch in trimmed) {
            if (ch in OPS && sb.isNotEmpty()) {
                numbers += BigDecimal(sb.toString())
                sb.clear()
                ops += ch
            } else {
                sb.append(ch)
            }
        }
        numbers += BigDecimal(sb.toString())
        // First pass: × and ÷
        val terms = mutableListOf(numbers[0])
        val addOps = mutableListOf<Char>()
        for (i in ops.indices) {
            val n = numbers[i + 1]
            when (ops[i]) {
                TIMES -> terms[terms.lastIndex] = terms.last().multiply(n)
                DIVIDE -> {
                    if (n.signum() == 0) return null
                    terms[terms.lastIndex] = terms.last().divide(n, 8, RoundingMode.HALF_UP)
                }
                else -> {
                    terms += n
                    addOps += ops[i]
                }
            }
        }
        var total = terms[0]
        addOps.forEachIndexed { i, op -> total = if (op == PLUS) total.add(terms[i + 1]) else total.subtract(terms[i + 1]) }
        if (total.signum() < 0) return null
        val rounded = total.setScale(decimals, RoundingMode.HALF_UP)
        return runCatching { rounded.multiply(BigDecimal.valueOf(Money.SCALE)).setScale(0, RoundingMode.HALF_UP).longValueExact() }.getOrNull()
    }

    /** Human display, e.g. "1,000 + 250" with grouping and the locale decimal separator. */
    fun display(currency: CurrencyInfo): String {
        if (raw.isEmpty()) return ""
        val out = StringBuilder()
        val sb = StringBuilder()
        fun flush() {
            if (sb.isEmpty()) return
            val s = sb.toString()
            val int = s.substringBefore('.')
            out.append(MoneyFormatter.group(int.ifEmpty { "0" }, currency.grouping, currency.indianGrouping))
            if (s.contains('.')) out.append(currency.decimalSeparator).append(s.substringAfter('.'))
            sb.clear()
        }
        for (ch in raw) {
            if (ch in OPS) {
                flush()
                out.append(' ').append(if (ch == MINUS) MoneyFormatter.MINUS else ch).append(' ')
            } else {
                sb.append(ch)
            }
        }
        flush()
        return out.toString().trim()
    }

    private fun currentNumber(): String = raw.takeLastWhile { it !in OPS }

    companion object {
        const val PLUS = '+'
        const val MINUS = '-'
        const val TIMES = '×'
        const val DIVIDE = '÷'
        val OPS = setOf(PLUS, MINUS, TIMES, DIVIDE)

        fun fromMinor(amountMinor: Long, decimals: Int): AmountExpression {
            if (amountMinor <= 0) return AmountExpression()
            val major = BigDecimal.valueOf(amountMinor).divide(BigDecimal.valueOf(Money.SCALE)).setScale(decimals, RoundingMode.HALF_UP)
            return AmountExpression(major.stripTrailingZeros().toPlainString().let { if (it.contains('E')) major.toPlainString() else it })
        }
    }
}
