package com.ledgerly.app.domain.money

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MoneyTest {

    private val usd = Currencies.USD
    private val pkr = Currencies.PKR

    @Test
    fun `toMinor keeps three decimal precision`() {
        assertEquals(123_450L, Money.toMinor(123.45))
        assertEquals(1_000L, Money.toMinor(1.0))
    }

    @Test
    fun `format uses symbol and grouping`() {
        assertEquals("\$1,234.56", Money.format(1_234_560, usd))
        assertEquals("Rs\u00A01,235", Money.format(1_234_560, pkr))
        assertEquals("\$0.00", Money.format(0, usd))
    }

    @Test
    fun `format puts a true minus before the symbol`() {
        assertEquals("\u2212\$5.00", Money.format(-5_000, usd))
    }

    @Test
    fun `formatSigned adds explicit sign`() {
        assertEquals("+\$10.00", Money.formatSigned(10_000, usd, positive = true))
        assertEquals("\u2212\$10.00", Money.formatSigned(10_000, usd, positive = false))
        assertEquals("\u2212\$10.00", Money.formatSigned(-10_000, usd, positive = false))
    }

    @Test
    fun `parse handles commas dots and decimals`() {
        assertEquals(1_234_560L, Money.parse("1,234.56"))
        assertEquals(500_000L, Money.parse("500"))
        assertEquals(500_000L, Money.parse("500.00"))
        assertEquals(1_250L, Money.parse("1.25"))
    }

    @Test
    fun `parse rejects malformed input`() {
        assertNull(Money.parse(""))
        assertNull(Money.parse("12.345"))
        assertNull(Money.parse("abc"))
        assertNull(Money.parse("-5"))
        assertNull(Money.parse(".."))
    }

    @Test
    fun `parse respects currency decimals`() {
        assertEquals(12_340L, Money.parse("12.34", decimals = 2))
        assertNull(Money.parse("12.345", decimals = 2))
        assertEquals(12_000L, Money.parse("12", decimals = 0))
    }

    @Test
    fun `toInputString round trips`() {
        assertEquals("3.25", Money.toInputString(3_250, usd.decimals))
        assertEquals("15", Money.toInputString(15_000, pkr.decimals))
    }

    @Test
    fun `compact formats abbreviations`() {
        assertEquals("\$1.2k", Money.compact(1_200_000, usd))
        assertEquals("\$5", Money.compact(5_000, usd))
    }

    @Test
    fun `abs works for negative and zero`() {
        assertEquals(42L, Money.abs(-42L))
        assertEquals(0L, Money.abs(0L))
    }
}