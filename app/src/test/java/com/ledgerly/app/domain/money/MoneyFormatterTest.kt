package com.ledgerly.app.domain.money

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Locale

class MoneyFormatterTest {

    private val nb = " "
    private val minus = "−"

    private fun cur(code: String, style: NumberStyle, prefs: FormatPrefs = FormatPrefs()) =
        Currencies.resolve(code, prefs.copy(numberStyle = style), Locale.US)

    @Test
    fun `PKR western grouping with zero decimals`() {
        val pkr = cur("PKR", NumberStyle.COMMA_DOT)
        assertEquals("Rs${nb}1,356,173", MoneyFormatter.format(1_356_173_000, pkr))
        assertEquals("${minus}Rs${nb}21,289", MoneyFormatter.format(-21_289_000, pkr))
    }

    @Test
    fun `PKR and INR lakh grouping`() {
        val pkr = cur("PKR", NumberStyle.INDIAN)
        assertEquals("Rs${nb}13,56,173", MoneyFormatter.format(1_356_173_000, pkr))
        val inr = cur("INR", NumberStyle.INDIAN)
        assertEquals("₹1,23,45,678.90", MoneyFormatter.format(12_345_678_900, inr))
    }

    @Test
    fun `euro in German and French styles`() {
        val de = cur("EUR", NumberStyle.DOT_COMMA, FormatPrefs(symbolPosition = SymbolPosition.AFTER))
        assertEquals("1.234,56${nb}€", MoneyFormatter.format(1_234_560, de))
        val fr = cur("EUR", NumberStyle.SPACE_COMMA, FormatPrefs(symbolPosition = SymbolPosition.AFTER))
        assertEquals("1${nb}234,56${nb}€", MoneyFormatter.format(1_234_560, fr))
    }

    @Test
    fun `swiss apostrophe grouping`() {
        val chf = cur("CHF", NumberStyle.APOSTROPHE_DOT)
        assertEquals("CHF${nb}1'234.56", MoneyFormatter.format(1_234_560, chf))
    }

    @Test
    fun `yen has no decimals and KWD has three`() {
        assertEquals("¥1,235", MoneyFormatter.format(1_234_560, cur("JPY", NumberStyle.COMMA_DOT)))
        assertEquals(3, cur("KWD", NumberStyle.COMMA_DOT).decimals)
        assertEquals("KD${nb}1.234", MoneyFormatter.format(1_234, cur("KWD", NumberStyle.COMMA_DOT)))
    }

    @Test
    fun `sign modes`() {
        val usd = cur("USD", NumberStyle.COMMA_DOT)
        assertEquals("+$12.50", MoneyFormatter.format(12_500, usd, SignMode.ALWAYS))
        assertEquals("${minus}$12.50", MoneyFormatter.format(-12_500, usd, SignMode.ALWAYS))
        assertEquals("$12.50", MoneyFormatter.format(-12_500, usd, SignMode.NONE))
        assertEquals("$0.00", MoneyFormatter.format(0, usd, SignMode.ALWAYS))
        assertEquals("${minus}$1.00", MoneyFormatter.formatDirectional(1_000, usd, income = false))
    }

    @Test
    fun `symbol display options`() {
        val code = cur("USD", NumberStyle.COMMA_DOT, FormatPrefs(symbolDisplay = SymbolDisplay.CODE))
        assertEquals("USD${nb}5.00", MoneyFormatter.format(5_000, code))
        val custom = cur("PKR", NumberStyle.COMMA_DOT, FormatPrefs(symbolDisplay = SymbolDisplay.CUSTOM, customSymbol = "₨"))
        assertEquals("₨", custom.symbol)
        val after = cur("SEK", NumberStyle.SPACE_COMMA)
        assertEquals("100,00${nb}kr", MoneyFormatter.format(100_000, after))
    }

    @Test
    fun `compact forms`() {
        val usd = cur("USD", NumberStyle.COMMA_DOT)
        assertEquals("$41.2k", MoneyFormatter.compact(41_247_000, usd))
        assertEquals("$3.2M", MoneyFormatter.compact(3_200_000_000, usd))
        assertEquals("$950", MoneyFormatter.compact(950_000, usd))
        val lakh = cur("PKR", NumberStyle.INDIAN)
        assertEquals("Rs${nb}13.6 L", MoneyFormatter.compact(1_356_173_000, lakh))
        assertEquals("Rs${nb}1.4 Cr", MoneyFormatter.compact(14_000_000_000, lakh))
    }

    @Test
    fun `isolate wraps for RTL safety`() {
        val s = MoneyFormatter.format(1_000, cur("USD", NumberStyle.COMMA_DOT), isolate = true)
        assertTrue(s.startsWith("⁦") && s.endsWith("⁩"))
    }

    @Test
    fun `parts expose symbol and fraction separately`() {
        val p = MoneyFormatter.parts(-1_234_560, cur("USD", NumberStyle.COMMA_DOT))
        assertEquals(minus, p.sign)
        assertEquals("$", p.symbol)
        assertEquals("1,234", p.integer)
        assertEquals(".56", p.fraction)
    }

    @Test
    fun `large values are exact`() {
        val usd = cur("USD", NumberStyle.COMMA_DOT)
        assertEquals("$9,223,372,036,854,775.81", MoneyFormatter.format(Long.MAX_VALUE, usd))
    }

    @Test
    fun `unknown codes fall back to USD and all codes resolve`() {
        assertEquals("USD", Currencies.resolve("ZZZ").code)
        assertTrue(Currencies.allCodes.size > 100)
        Currencies.allCodes.forEach { Currencies.resolve(it, FormatPrefs(), Locale.US) }
    }
}
