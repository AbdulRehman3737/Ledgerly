package com.ledgerly.app.domain.colors

import android.graphics.Color as AndroidColor
import androidx.compose.ui.graphics.Color

/** One curated category hue, tuned separately for light and dark surfaces. */
data class CategoryTone(val name: String, val light: Long, val dark: Long)

/**
 * The 16-tone category palette and the render-time remap from legacy stored colors.
 * Stored category colors are never rewritten: [CategoryColors.resolve] maps whatever ARGB is in
 * the database onto the nearest curated tone at draw time.
 */
object CategoryColors {

    val TONES: List<CategoryTone> = listOf(
        CategoryTone("Pine", 0xFF2F6B55, 0xFF7CC4A4),
        CategoryTone("Sage", 0xFF5A7D4B, 0xFFA6C892),
        CategoryTone("Olive", 0xFF77762A, 0xFFCBC77B),
        CategoryTone("Ochre", 0xFFA8721A, 0xFFE8BA68),
        CategoryTone("Terracotta", 0xFFB1552F, 0xFFEF9D7A),
        CategoryTone("Brick", 0xFFA13B3B, 0xFFEC8C87),
        CategoryTone("Rose", 0xFFA5466A, 0xFFE898B6),
        CategoryTone("Plum", 0xFF77488A, 0xFFC79DD3),
        CategoryTone("Indigo", 0xFF4A5596, 0xFFA0AAE6),
        CategoryTone("Denim", 0xFF3A6893, 0xFF8EB8DF),
        CategoryTone("Teal", 0xFF2A7A7A, 0xFF80CBCB),
        CategoryTone("Lagoon", 0xFF28799C, 0xFF84C8E2),
        CategoryTone("Sand", 0xFF8E7247, 0xFFDBC095),
        CategoryTone("Clay", 0xFF8A5843, 0xFFD4A38B),
        CategoryTone("Slate", 0xFF56626D, 0xFFAAB5BF),
        CategoryTone("Graphite", 0xFF4B4741, 0xFFB0AAA0),
    )

    private val byName = TONES.associateBy { it.name }

    /** Exact mapping for the colors the app used to seed and offer (RGB only). */
    private val LEGACY: Map<Long, String> = mapOf(
        0xF59E0BL to "Ochre", 0x22C55EL to "Sage", 0x0891B2L to "Lagoon", 0xEA580CL to "Terracotta",
        0xDB2777L to "Rose", 0x4F46E5L to "Indigo", 0x0F766EL to "Teal", 0x8B5CF6L to "Plum",
        0xEF4444L to "Brick", 0x2563EBL to "Denim", 0x06B6D4L to "Lagoon", 0x7C3AEDL to "Plum",
        0x64748BL to "Slate", 0xD946EFL to "Rose", 0xF43F5EL to "Brick", 0x475569L to "Graphite",
        0x16A34AL to "Pine", 0x14B8A6L to "Teal", 0x0EA5A4L to "Teal", 0x84CC16L to "Olive",
        0x0D9488L to "Pine", 0xEAB308L to "Sand",
    )

    private val cache = HashMap<Long, CategoryTone>()

    fun toneFor(storedArgb: Long): CategoryTone {
        val rgb = storedArgb and 0xFFFFFF
        return cache.getOrPut(rgb) {
            TONES.firstOrNull { (it.light and 0xFFFFFF) == rgb || (it.dark and 0xFFFFFF) == rgb }
                ?: LEGACY[rgb]?.let { byName.getValue(it) }
                ?: nearest(rgb)
        }
    }

    fun resolve(storedArgb: Long, dark: Boolean): Color {
        val tone = toneFor(storedArgb)
        return Color((if (dark) tone.dark else tone.light).toInt())
    }

    private fun nearest(rgb: Long): CategoryTone {
        val hsv = FloatArray(3)
        AndroidColor.colorToHSV((rgb or 0xFF000000).toInt(), hsv)
        if (hsv[1] < 0.18f) return if (hsv[2] > 0.5f) byName.getValue("Slate") else byName.getValue("Graphite")
        return TONES.filter { it.name != "Slate" && it.name != "Graphite" }.minBy { tone ->
            val t = FloatArray(3)
            AndroidColor.colorToHSV(tone.light.toInt(), t)
            val d = kotlin.math.abs(t[0] - hsv[0])
            minOf(d, 360f - d)
        }
    }
}

/**
 * Colors offered by the category color picker, stored as packed ARGB longs so they survive
 * round trips through the database and JSON export.
 */
object Palette {

    val CATEGORY_COLORS: List<Long> = CategoryColors.TONES.map { it.light }

    val PROFILE_COLORS: List<Long> = CATEGORY_COLORS.take(8)

    /** Forces an opaque alpha so colors written without one never render invisible. */
    fun color(argb: Long): Long = argb or 0xFF000000L

    fun fromArgb(argb: Long): Color = Color(color(argb).toInt())

    fun longToCsv(argb: Long): String = String.format("#%08X", argb)

    fun csvToLong(hex: String): Long? = try { AndroidColor.parseColor(hex).toLong() and 0xFFFFFFFFL } catch (e: IllegalArgumentException) { null }
}
