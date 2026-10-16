package com.ledgerly.app.domain.money

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AmountExpressionTest {

    private fun type(keys: String, decimals: Int = 2): AmountExpression =
        keys.fold(AmountExpression()) { e, k -> e.input(k, decimals) }

    @Test
    fun `adds and respects precedence`() {
        assertEquals(1_250_000L, type("1000+250").evaluateMinor(0))
        assertEquals(1_500_000L, type("1000+250×2").evaluateMinor(0))
        assertEquals(250_000L, type("1000÷4").evaluateMinor(0))
        assertEquals(750_000L, type("1000-250").evaluateMinor(0))
    }

    @Test
    fun `decimals are limited by currency`() {
        assertEquals("12.34", type("12.345").raw)
        assertEquals("12", type("12.", decimals = 0).raw)
        assertEquals(12_340L, type("12.34").evaluateMinor(2))
    }

    @Test
    fun `operators replace each other and need a number first`() {
        assertEquals("", type("+").raw)
        assertEquals("5×", type("5+×").raw)
        assertTrue(type("5+").hasOperator)
        assertFalse(type("5").hasOperator)
    }

    @Test
    fun `invalid results are null`() {
        assertNull(type("5÷0").evaluateMinor(2))
        assertNull(type("5-10").evaluateMinor(2))
        assertNull(AmountExpression().evaluateMinor(2))
    }

    @Test
    fun `trailing operator is ignored when evaluating`() {
        assertEquals(5_000L, type("5+").evaluateMinor(2))
    }

    @Test
    fun `display groups digits and uses a true minus`() {
        val usd = Currencies.USD
        assertEquals("1,000 + 250", type("1000+250").display(usd))
        assertEquals("2,000 − 5.5", type("2000-5.5").display(usd))
    }

    @Test
    fun `round trips existing amounts`() {
        assertEquals("1225", AmountExpression.fromMinor(1_225_000, 0).raw)
        assertEquals("3.25", AmountExpression.fromMinor(3_250, 2).raw)
        assertEquals("15", AmountExpression.fromMinor(15_000, 2).raw)
    }
}
