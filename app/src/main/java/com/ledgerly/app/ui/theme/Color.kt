package com.ledgerly.app.ui.theme

import androidx.compose.ui.graphics.Color

// "Ledger paper" tokens. Light and dark are tuned as a pair; contrast ratios are asserted
// in ThemeContrastTest. Screens must read colors through MaterialTheme / LedgerTheme.colors,
// never raw literals.

// --- Shared accents ---
val Champagne = Color(0xFFD9BE88)

// --- Light: warm paper canvas, near-white cards, ink text ---
val LightCanvas = Color(0xFFF3F0E8)
val LightCard = Color(0xFFFFFEFB)
val LightFill = Color(0xFFECE7DC)
val LightFillHigh = Color(0xFFE3DDCF)
val LightHairline = Color(0x1216140F)   // ink @ 7%
val LightOutlineSoft = Color(0x2916140F) // ink @ 16%
val LightInk = Color(0xFF16140F)
val LightSecondaryText = Color(0xFF6B655A)
val LightMeta = Color(0xFF7A7366)
val LightAction = Color(0xFF16140F)
val LightOnAction = Color(0xFFFFFEFB)
val LightPine = Color(0xFF0E4B3A)
val LightPrimaryContainer = Color(0xFFD6E8DD)
val LightOnPrimaryContainer = Color(0xFF0A2E22)
val LightHeroTop = Color(0xFF165A46)
val LightHeroBottom = Color(0xFF0B3A2D)
val LightOnHero = Color(0xFFF4EFE4)
val LightHeroMuted = Color(0xFFB9D3C7)
val LightIncome = Color(0xFF1A7048)
val LightExpense = Color(0xFFB03A2E)
val LightWarning = Color(0xFF8F6206)
val LightIncomeContainer = Color(0xFFE3F1E7)
val LightExpenseContainer = Color(0xFFF7E4DF)

// --- Dark: warm charcoal canvas, highlight-edged cards, cream text ---
val DarkCanvas = Color(0xFF0E0D0B)
val DarkCard = Color(0xFF1A1916)
val DarkFill = Color(0xFF24221E)
val DarkFillHigh = Color(0xFF2E2B26)
val DarkHairline = Color(0x0FFFFFFF)    // white @ 6%
val DarkOutlineSoft = Color(0x29FFFFFF) // white @ 16%
val DarkInk = Color(0xFFF2EEE6)
val DarkSecondaryText = Color(0xFFA8A193)
val DarkMeta = Color(0xFF8C8577)
val DarkAction = Color(0xFFEDE7DA)
val DarkOnAction = Color(0xFF16140F)
val DarkPine = Color(0xFF86CFAE)
val DarkPrimaryContainer = Color(0xFF1E4A3C)
val DarkOnPrimaryContainer = Color(0xFFC3EBD8)
val DarkHeroTop = Color(0xFF1B4D3E)
val DarkHeroBottom = Color(0xFF0D2A22)
val DarkOnHero = Color(0xFFF2EEE6)
val DarkHeroMuted = Color(0xFFA9C7BA)
val DarkIncome = Color(0xFF7DD3A6)
val DarkExpense = Color(0xFFEE8E80)
val DarkWarning = Color(0xFFE5B65A)
val DarkIncomeContainer = Color(0xFF173326)
val DarkExpenseContainer = Color(0xFF3A211D)

// --- Legacy names still referenced by screens; mapped onto the new tokens ---
val IncomeGreen = LightIncome
val IncomeGreenDark = DarkIncome
val ExpenseRed = LightExpense
val ExpenseRedDark = DarkExpense
val AmberWarn = LightWarning
val AmberWarnDark = DarkWarning
val LightPrimary = LightPine
val EmeraldLight = LightPine
val EmeraldDark = DarkPine
val EmeraldTint = LightPrimaryContainer
val InkDarkPine = LightHeroBottom
val LightBackground = LightCanvas
val LightSurface = LightCard
val LightOnSurface = LightInk
val DarkBackground = DarkCanvas
val DarkSurface = DarkCard
val DarkOnSurface = DarkInk
val DarkPrimary = DarkPine
