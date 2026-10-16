package com.ledgerly.app.ui.components

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ChartMathTest {

    @Test
    fun `flat segments get zero tangents so cumulative lines never dip`() {
        val xs = floatArrayOf(0f, 1f, 2f, 3f, 4f)
        val ys = floatArrayOf(0f, 0f, 10f, 10f, 30f)
        val m = ChartMath.monotoneTangents(xs, ys)
        assertEquals(0f, m[1], 0f)
        assertEquals(0f, m[3], 0f)
        assertTrue(m.all { it >= 0f })
    }
}
