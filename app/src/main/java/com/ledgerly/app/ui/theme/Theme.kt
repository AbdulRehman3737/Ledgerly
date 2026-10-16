package com.ledgerly.app.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ledgerly.app.R

// ---------------------------------------------------------------------------------------------
// Fonts: Instrument Serif for display (>= 28sp only), Geist for everything else.
// ---------------------------------------------------------------------------------------------

val InstrumentSerif = FontFamily(
    Font(R.font.instrument_serif_regular, FontWeight.Normal, FontStyle.Normal),
    Font(R.font.instrument_serif_italic, FontWeight.Normal, FontStyle.Italic),
)

@OptIn(ExperimentalTextApi::class)
private fun geist(weight: Int) = Font(
    R.font.geist_variable,
    weight = FontWeight(weight),
    variationSettings = FontVariation.Settings(FontVariation.weight(weight)),
)

val Geist = FontFamily(geist(400), geist(500), geist(600))

private const val NUMERIC = "tnum, lnum"

private fun sans(size: Float, line: Float, weight: Int, tracking: Float = if (size >= 15f) -0.2f else 0f) = TextStyle(
    fontFamily = Geist,
    fontWeight = FontWeight(weight),
    fontSize = size.sp,
    lineHeight = line.sp,
    letterSpacing = tracking.sp,
    fontFeatureSettings = NUMERIC,
)

private fun serif(size: Float, line: Float, tracking: Float, style: FontStyle = FontStyle.Normal) = TextStyle(
    fontFamily = InstrumentSerif,
    fontWeight = FontWeight.Normal,
    fontStyle = style,
    fontSize = size.sp,
    lineHeight = line.sp,
    letterSpacing = tracking.sp,
    fontFeatureSettings = "lnum",
)

private val AppTypography = Typography(
    displayLarge = serif(60f, 60f, -1.5f),      // hero amount
    displayMedium = serif(44f, 48f, -1f),
    displaySmall = serif(36f, 40f, -0.5f),      // screen titles
    headlineLarge = serif(32f, 36f, -0.5f),
    headlineMedium = serif(28f, 32f, -0.3f),    // sheet titles, empty-state titles
    headlineSmall = serif(30f, 36f, -0.4f),
    titleLarge = sans(20f, 26f, 500),           // amountLarge
    titleMedium = sans(15f, 20f, 600),          // section titles
    titleSmall = sans(14.5f, 20f, 500, -0.1f),  // row titles
    bodyLarge = sans(15f, 22f, 400),
    bodyMedium = sans(14f, 20f, 400, 0f),
    bodySmall = sans(12.5f, 17f, 400),          // meta
    labelLarge = sans(15f, 20f, 500),           // buttons
    labelMedium = sans(12f, 15f, 500),
    labelSmall = sans(11f, 14f, 500),           // tab labels, axes
)

/** Styles that have no Material slot. */
@Immutable
object LedgerType {
    val heroAmount: TextStyle get() = AppTypography.displayLarge
    val sheetAmount: TextStyle = serif(78f, 78f, -2f)
    val screenTitle: TextStyle get() = AppTypography.displaySmall
    val monthTitle: TextStyle = serif(28f, 32f, -0.3f, FontStyle.Italic)
    val rowAmount: TextStyle = sans(14.5f, 20f, 500, -0.2f)
    val keypadDigit: TextStyle = sans(25f, 30f, 400, 0f)
    fun scaled(style: TextStyle, factor: Float): TextUnit = (style.fontSize.value * factor).sp
}

// ---------------------------------------------------------------------------------------------
// Colors
// ---------------------------------------------------------------------------------------------

@Immutable
data class LedgerColors(
    val isDark: Boolean,
    val canvas: Color,
    val card: Color,
    val fill: Color,
    val fillHigh: Color,
    val hairline: Color,
    val outlineSoft: Color,
    val ink: Color,
    val secondary: Color,
    val meta: Color,
    val action: Color,
    val onAction: Color,
    val pine: Color,
    val primaryContainer: Color,
    val onPrimaryContainer: Color,
    val heroTop: Color,
    val heroBottom: Color,
    val onHero: Color,
    val heroMuted: Color,
    val champagne: Color,
    val income: Color,
    val expense: Color,
    val warning: Color,
    val incomeContainer: Color,
    val expenseContainer: Color,
)

val LightLedgerColors = LedgerColors(
    isDark = false,
    canvas = LightCanvas, card = LightCard, fill = LightFill, fillHigh = LightFillHigh,
    hairline = LightHairline, outlineSoft = LightOutlineSoft,
    ink = LightInk, secondary = LightSecondaryText, meta = LightMeta,
    action = LightAction, onAction = LightOnAction,
    pine = LightPine, primaryContainer = LightPrimaryContainer, onPrimaryContainer = LightOnPrimaryContainer,
    heroTop = LightHeroTop, heroBottom = LightHeroBottom, onHero = LightOnHero, heroMuted = LightHeroMuted,
    champagne = Champagne,
    income = LightIncome, expense = LightExpense, warning = LightWarning,
    incomeContainer = LightIncomeContainer, expenseContainer = LightExpenseContainer,
)

val DarkLedgerColors = LedgerColors(
    isDark = true,
    canvas = DarkCanvas, card = DarkCard, fill = DarkFill, fillHigh = DarkFillHigh,
    hairline = DarkHairline, outlineSoft = DarkOutlineSoft,
    ink = DarkInk, secondary = DarkSecondaryText, meta = DarkMeta,
    action = DarkAction, onAction = DarkOnAction,
    pine = DarkPine, primaryContainer = DarkPrimaryContainer, onPrimaryContainer = DarkOnPrimaryContainer,
    heroTop = DarkHeroTop, heroBottom = DarkHeroBottom, onHero = DarkOnHero, heroMuted = DarkHeroMuted,
    champagne = Champagne,
    income = DarkIncome, expense = DarkExpense, warning = DarkWarning,
    incomeContainer = DarkIncomeContainer, expenseContainer = DarkExpenseContainer,
)

private val LocalLedgerColors = staticCompositionLocalOf { LightLedgerColors }

object LedgerTheme {
    val colors: LedgerColors
        @Composable @ReadOnlyComposable get() = LocalLedgerColors.current
}

private fun scheme(c: LedgerColors) = if (c.isDark) {
    darkColorScheme(
        primary = c.pine, onPrimary = c.onAction,
        primaryContainer = c.primaryContainer, onPrimaryContainer = c.onPrimaryContainer,
        secondary = c.secondary, onSecondary = c.card,
        secondaryContainer = c.fill, onSecondaryContainer = c.ink,
        tertiary = c.champagne, onTertiary = c.onAction,
        tertiaryContainer = c.fillHigh, onTertiaryContainer = c.ink,
        background = c.canvas, onBackground = c.ink,
        surface = c.card, onSurface = c.ink,
        surfaceVariant = c.fill, onSurfaceVariant = c.secondary,
        surfaceTint = Color.Transparent,
        outline = c.meta, outlineVariant = Color(0xFF2A2824),
        surfaceContainerLowest = c.canvas, surfaceContainerLow = c.card,
        surfaceContainer = c.fill, surfaceContainerHigh = c.fillHigh, surfaceContainerHighest = c.fillHigh,
        inverseSurface = c.ink, inverseOnSurface = c.card, inversePrimary = LightPine,
        error = c.expense, onError = c.onAction,
        errorContainer = c.expenseContainer, onErrorContainer = c.ink,
        scrim = Color.Black,
    )
} else {
    lightColorScheme(
        primary = c.pine, onPrimary = c.card,
        primaryContainer = c.primaryContainer, onPrimaryContainer = c.onPrimaryContainer,
        secondary = c.secondary, onSecondary = c.card,
        secondaryContainer = c.fill, onSecondaryContainer = c.ink,
        tertiary = Color(0xFF7A5B32), onTertiary = c.card,
        tertiaryContainer = c.fillHigh, onTertiaryContainer = c.ink,
        background = c.canvas, onBackground = c.ink,
        surface = c.card, onSurface = c.ink,
        surfaceVariant = c.fill, onSurfaceVariant = c.secondary,
        surfaceTint = Color.Transparent,
        outline = c.meta, outlineVariant = Color(0xFFE6E0D4),
        surfaceContainerLowest = c.card, surfaceContainerLow = c.card,
        surfaceContainer = c.fill, surfaceContainerHigh = c.fillHigh, surfaceContainerHighest = c.fillHigh,
        inverseSurface = c.ink, inverseOnSurface = c.card, inversePrimary = DarkPine,
        error = c.expense, onError = c.card,
        errorContainer = c.expenseContainer, onErrorContainer = c.ink,
        scrim = Color.Black,
    )
}

private val AppShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(30.dp),
)

@Composable
fun LedgerlyTheme(darkTheme: Boolean, content: @Composable () -> Unit) {
    val colors = if (darkTheme) DarkLedgerColors else LightLedgerColors
    CompositionLocalProvider(LocalLedgerColors provides colors) {
        MaterialTheme(
            colorScheme = scheme(colors),
            typography = AppTypography,
            shapes = AppShapes,
            content = content,
        )
    }
}
