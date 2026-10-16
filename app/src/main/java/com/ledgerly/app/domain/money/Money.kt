package com.ledgerly.app.domain.money

import java.math.BigDecimal
import java.math.RoundingMode
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.util.Locale

/**
 * Money is stored as [Long] minor units (hundredths) so that no floating point
 * arithmetic ever happens on monetary values. All calculations are integer based.
 */
object Money {

    /** Store scale: one major unit == 1000 minor units (since schema v3), so 3-decimal currencies are exact. */
    const val SCALE: Long = 1000L

    fun toMinor(amount: Double): Long = (amount * SCALE).toLong()

    private fun decimalFormat(decimals: Int): DecimalFormat {
        val symbols = DecimalFormatSymbols(Locale.US)
        val pattern = when (decimals) {
            0 -> "#,##0"
            1 -> "#,##0.0"
            2 -> "#,##0.00"
            else -> "#,##0." + "0".repeat(decimals)
        }
        return DecimalFormat(pattern, symbols)
    }

    /** Formats a minor-unit value, e.g. "$1,234.56", "Rs 1,234", "−Rs 21,289". Delegates to [MoneyFormatter]. */
    fun format(amountMinor: Long, currency: CurrencyInfo): String =
        MoneyFormatter.format(amountMinor, currency, SignMode.NEGATIVE)

    /** Formats with an explicit +/− sign used for income/expense amounts. */
    fun formatSigned(amountMinor: Long, currency: CurrencyInfo, positive: Boolean): String =
        if (amountMinor < 0) MoneyFormatter.format(amountMinor, currency, SignMode.ALWAYS)
        else MoneyFormatter.formatDirectional(amountMinor, currency, income = positive)

    fun abs(v: Long): Long = if (v < 0) -v else v

    /**
     * Parses user typed input like "1,234.56" or "500" into minor units.
     * Returns null when the input is invalid (empty, malformed, > 2 decimal places).
     */
    fun parse(input: String, decimals: Int = 2): Long? {
        val cleaned = input.replace(",", " ").trim().replace(" ", "")
        if (cleaned.isEmpty() || cleaned.all { it == '.' }) return null
        val regex = Regex("""^\d+\.?\d{0,$decimals}$""")
        if (!regex.matches(cleaned)) return null
        val value = BigDecimal(cleaned)
        if (value.signum() < 0) return null
        val minor = value
            .multiply(BigDecimal(SCALE))
            .setScale(0, RoundingMode.HALF_UP)
            .longValueExact()
        if (minor > 999_999_999_999_999L) return null
        return minor
    }

    /** Raw numeric string without symbol or grouping, used inside the input field. */
    fun toInputString(amountMinor: Long, decimals: Int = 2): String {
        val major = BigDecimal(amountMinor).divide(BigDecimal(SCALE), decimals, RoundingMode.HALF_UP)
        return major.toPlainString()
    }

    /** Compact representation for chart axis labels, e.g. 12.5k, 3.2M, 13.6 L. */
    fun compact(amountMinor: Long, currency: CurrencyInfo): String = MoneyFormatter.compact(amountMinor, currency)
}
