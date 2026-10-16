package com.ledgerly.app.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance
import com.ledgerly.app.domain.colors.CategoryColors
import org.junit.Assert.assertTrue
import org.junit.Test

/** WCAG contrast gates for the "Ledger paper" tokens (spec C2, C3, C9). */
class ThemeContrastTest {

    private fun ratio(a: Color, b: Color): Double {
        val la = a.luminance() + 0.05
        val lb = b.luminance() + 0.05
        return maxOf(la, lb) / minOf(la, lb)
    }

    private fun assertContrast(name: String, fg: Color, bg: Color, min: Double) {
        val r = ratio(fg, bg)
        assertTrue("$name contrast ${"%.2f".format(r)} < $min", r >= min)
    }

    private fun textPairs(c: LedgerColors) = listOf(
        Triple("ink/card", c.ink, c.card),
        Triple("ink/canvas", c.ink, c.canvas),
        Triple("secondary/card", c.secondary, c.card),
        Triple("secondary/canvas", c.secondary, c.canvas),
        Triple("meta/card", c.meta, c.card),
        Triple("onAction/action", c.onAction, c.action),
        Triple("pine/card", c.pine, c.card),
        Triple("income/card", c.income, c.card),
        Triple("expense/card", c.expense, c.card),
        Triple("onPrimaryContainer/primaryContainer", c.onPrimaryContainer, c.primaryContainer),
        Triple("onHero/heroTop", c.onHero, c.heroTop),
        Triple("heroMuted/heroTop", c.heroMuted, c.heroTop),
        Triple("heroMuted/heroBottom", c.heroMuted, c.heroBottom),
        Triple("champagne/heroTop", c.champagne, c.heroTop),
    )

    @Test
    fun `light text pairs meet AA`() {
        textPairs(LightLedgerColors).forEach { (n, fg, bg) -> assertContrast("light $n", fg, bg, 4.5) }
    }

    @Test
    fun `dark text pairs meet AA`() {
        textPairs(DarkLedgerColors).forEach { (n, fg, bg) -> assertContrast("dark $n", fg, bg, 4.5) }
    }

    @Test
    fun `light meta is never used on the canvas`() {
        // Documents the C2 rule: light meta on canvas falls below AA, so it is card-only.
        assertTrue(ratio(LightLedgerColors.meta, LightLedgerColors.canvas) < 4.5)
    }

    @Test
    fun `category icons are legible on their tiles in both themes`() {
        CategoryColors.TONES.forEach { tone ->
            listOf(false to LightLedgerColors, true to DarkLedgerColors).forEach { (dark, c) ->
                val icon = Color((if (dark) tone.dark else tone.light).toInt())
                val tile = icon.copy(alpha = if (dark) 0.22f else 0.20f).compositeOver(c.card)
                assertContrast("${tone.name} ${if (dark) "dark" else "light"} icon/tile", icon, tile, 3.0)
            }
        }
    }
}
