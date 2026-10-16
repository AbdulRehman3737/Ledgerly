package com.ledgerly.app.domain.money

import java.math.BigDecimal
import java.math.RoundingMode

enum class SignMode {
    /** Absolute value, no sign. */
    NONE,

    /** "−" only for negative values. */
    NEGATIVE,

    /** Always "+" or "−" (zero gets no sign). */
    ALWAYS,
}

/**
 * The one place money becomes text. Pure Kotlin (no ICU, no Double) so it is unit-testable and
 * exact for any amount. Rules:
 *  - a true minus sign (U+2212) placed before the currency symbol: "−Rs 1,225", "+€12,50"
 *  - grouping and decimal separators come from the resolved [CurrencyInfo]
 *  - lakh/crore grouping when [CurrencyInfo.indianGrouping] is set
 */
object MoneyFormatter {

    const val MINUS = '−'
    private const val LRI = '⁦'
    private const val PDI = '⁩'

    /** The pieces of a formatted amount, so UI can typeset the symbol and decimals separately. */
    data class Parts(
        val sign: String,
        val symbol: String,
        val integer: String,
        /** Includes the decimal separator, or empty. */
        val fraction: String,
        val symbolAfter: Boolean,
        val spaced: Boolean,
    ) {
        val number: String get() = integer + fraction
        override fun toString(): String {
            val gap = if (spaced) " " else ""
            return if (symbolAfter) "$sign$number$gap$symbol" else "$sign$symbol$gap$number"
        }
    }

    fun parts(amountMinor: Long, currency: CurrencyInfo, sign: SignMode = SignMode.NEGATIVE): Parts {
        val negative = amountMinor < 0
        val major = BigDecimal.valueOf(amountMinor).abs()
            .divide(BigDecimal.valueOf(Money.SCALE))
            .setScale(currency.decimals, RoundingMode.HALF_UP)
        val plain = major.toPlainString()
        val intDigits = plain.substringBefore('.')
        val fracDigits = if (currency.decimals > 0) plain.substringAfter('.', "") else ""
        val signText = when (sign) {
            SignMode.NONE -> ""
            SignMode.NEGATIVE -> if (negative && major.signum() != 0) MINUS.toString() else ""
            SignMode.ALWAYS -> when {
                major.signum() == 0 -> ""
                negative -> MINUS.toString()
                else -> "+"
            }
        }
        return Parts(
            sign = signText,
            symbol = currency.symbol,
            integer = group(intDigits, currency.grouping, currency.indianGrouping),
            fraction = if (fracDigits.isEmpty()) "" else currency.decimalSeparator + fracDigits,
            symbolAfter = currency.symbolAfter,
            spaced = currency.spaced,
        )
    }

    fun format(
        amountMinor: Long,
        currency: CurrencyInfo,
        sign: SignMode = SignMode.NEGATIVE,
        isolate: Boolean = false,
    ): String {
        val text = parts(amountMinor, currency, sign).toString()
        return if (isolate) "$LRI$text$PDI" else text
    }

    /** Signed by transaction direction: income "+", expense "−". */
    fun formatDirectional(amountMinor: Long, currency: CurrencyInfo, income: Boolean): String {
        val abs = kotlin.math.abs(amountMinor)
        return format(if (income) abs else -abs, currency, SignMode.ALWAYS)
    }

    /** Short form for charts: 12.5k / 3.2M, or 13.6 L / 1.4 Cr under lakh grouping. */
    fun compact(amountMinor: Long, currency: CurrencyInfo, withSymbol: Boolean = true): String {
        val negative = amountMinor < 0
        val major = BigDecimal.valueOf(amountMinor).abs().divide(BigDecimal.valueOf(Money.SCALE))
        val steps: List<Pair<BigDecimal, String>> = if (currency.indianGrouping) {
            listOf(BigDecimal("10000000") to " Cr", BigDecimal("100000") to " L", BigDecimal("1000") to "k")
        } else {
            listOf(BigDecimal("1000000000") to "B", BigDecimal("1000000") to "M", BigDecimal("1000") to "k")
        }
        val step = steps.firstOrNull { major >= it.first }
        val body = if (step == null) {
            major.setScale(0, RoundingMode.HALF_UP).toPlainString()
        } else {
            major.divide(step.first, 1, RoundingMode.HALF_UP).stripTrailingZeros().toPlainString()
                .replace('.', currency.decimalSeparator) + step.second
        }
        val signText = if (negative && major.signum() != 0) MINUS.toString() else ""
        if (!withSymbol) return signText + body
        val gap = if (currency.spaced) " " else ""
        return if (currency.symbolAfter) "$signText$body$gap${currency.symbol}" else "$signText${currency.symbol}$gap$body"
    }

    /** Inserts grouping separators into a string of digits. */
    fun group(digits: String, separator: Char, indian: Boolean): String {
        if (digits.length <= 3) return digits
        val sb = StringBuilder()
        if (!indian) {
            digits.reversed().forEachIndexed { i, c ->
                if (i > 0 && i % 3 == 0) sb.append(separator)
                sb.append(c)
            }
            return sb.reverse().toString()
        }
        val last3 = digits.takeLast(3)
        var rest = digits.dropLast(3)
        val parts = ArrayDeque<String>()
        while (rest.length > 2) {
            parts.addFirst(rest.takeLast(2))
            rest = rest.dropLast(2)
        }
        if (rest.isNotEmpty()) parts.addFirst(rest)
        return (parts + last3).joinToString(separator.toString())
    }
}
