package com.ledgerly.app.domain.money

import java.util.Locale

/** How digits are grouped and which separators are used. */
enum class NumberStyle(val sample: String) {
    AUTO("Device"),
    COMMA_DOT("1,234.56"),
    DOT_COMMA("1.234,56"),
    SPACE_COMMA("1 234,56"),
    APOSTROPHE_DOT("1'234.56"),
    INDIAN("12,34,567.89"),
}

enum class SymbolDisplay { SYMBOL, CODE, CUSTOM }
enum class SymbolPosition { AUTO, BEFORE, AFTER }
enum class DecimalsMode { AUTO, ALWAYS, NEVER }

/** User formatting preferences, stored in the app_settings table. */
data class FormatPrefs(
    val symbolDisplay: SymbolDisplay = SymbolDisplay.SYMBOL,
    val customSymbol: String = "",
    val symbolPosition: SymbolPosition = SymbolPosition.AUTO,
    val numberStyle: NumberStyle = NumberStyle.AUTO,
    val decimals: DecimalsMode = DecimalsMode.AUTO,
)

/**
 * A fully resolved display currency: everything [MoneyFormatter] needs, with user preferences
 * already applied. No exchange rates, no network — these are purely display settings.
 */
data class CurrencyInfo(
    val code: String,
    val name: String,
    val symbol: String,
    val decimals: Int,
    val symbolAfter: Boolean = false,
    val spaced: Boolean = symbol.length > 1,
    val grouping: Char = ',',
    val decimalSeparator: Char = '.',
    val indianGrouping: Boolean = false,
)

/** Curated display metadata for popular currencies; anything else falls back to its ISO code. */
private data class Meta(val symbol: String, val decimals: Int? = null, val after: Boolean = false, val spaced: Boolean? = null)

object Currencies {

    /**
     * Storage keeps three minor digits (amountMinor = major × 1000), so every ISO currency up to
     * three decimals (KWD, BHD, OMR, JOD, TND, …) is exact.
     */
    const val MAX_DECIMALS = 3

    private val META: Map<String, Meta> = mapOf(
        "PKR" to Meta("Rs", 0), "INR" to Meta("₹", spaced = false), "BDT" to Meta("৳", spaced = false),
        "LKR" to Meta("Rs"), "NPR" to Meta("Rs"), "AFN" to Meta("؋", 0, spaced = false),
        "USD" to Meta("$", spaced = false), "CAD" to Meta("$", spaced = false), "AUD" to Meta("$", spaced = false),
        "NZD" to Meta("$", spaced = false), "SGD" to Meta("$", spaced = false), "HKD" to Meta("$", spaced = false),
        "MXN" to Meta("$", spaced = false), "EUR" to Meta("€", spaced = false), "GBP" to Meta("£", spaced = false),
        "JPY" to Meta("¥", 0, spaced = false), "CNY" to Meta("¥", spaced = false), "KRW" to Meta("₩", 0, spaced = false),
        "AED" to Meta("AED"), "SAR" to Meta("SAR"), "QAR" to Meta("QR"), "KWD" to Meta("KD"),
        "BHD" to Meta("BD"), "OMR" to Meta("OMR"), "JOD" to Meta("JD"), "EGP" to Meta("E£", spaced = false),
        "TRY" to Meta("₺", spaced = false), "NGN" to Meta("₦", spaced = false), "KES" to Meta("KSh"),
        "ZAR" to Meta("R"), "GHS" to Meta("GH₵", spaced = false), "PHP" to Meta("₱", spaced = false),
        "IDR" to Meta("Rp", 0), "MYR" to Meta("RM"), "THB" to Meta("฿", spaced = false),
        "VND" to Meta("₫", 0, after = true), "BRL" to Meta("R$"), "RUB" to Meta("₽", after = true),
        "UAH" to Meta("₴", spaced = false), "PLN" to Meta("zł", after = true), "SEK" to Meta("kr", after = true),
        "NOK" to Meta("kr", after = true), "DKK" to Meta("kr", after = true), "CHF" to Meta("CHF"),
        "CZK" to Meta("Kč", after = true), "HUF" to Meta("Ft", 0, after = true), "ILS" to Meta("₪", spaced = false),
        "MAD" to Meta("MAD"), "TND" to Meta("DT"), "IQD" to Meta("IQD", 0), "IRR" to Meta("IRR", 0),
        "TWD" to Meta("NT$", spaced = false), "ARS" to Meta("$", spaced = false), "CLP" to Meta("$", 0, spaced = false),
        "COP" to Meta("$", 0, spaced = false), "PEN" to Meta("S/", spaced = false), "RON" to Meta("lei", after = true),
        "UZS" to Meta("soʻm", 0, after = true), "KZT" to Meta("₸", spaced = false), "ETB" to Meta("Br"),
        "TZS" to Meta("TSh", 0), "UGX" to Meta("USh", 0), "MMK" to Meta("K", 0), "KHR" to Meta("៛", 0, spaced = false),
    )

    /** Shown first in pickers. */
    val POPULAR: List<String> = listOf(
        "USD", "EUR", "GBP", "PKR", "INR", "AED", "SAR", "BDT", "CAD", "AUD", "TRY", "NGN",
        "IDR", "MYR", "PHP", "EGP", "QAR", "KWD", "JPY", "CNY", "BRL", "MXN", "ZAR", "KES",
    )

    private val EXCLUDED = setOf(
        "XAU", "XAG", "XPT", "XPD", "XDR", "XTS", "XXX", "XBA", "XBB", "XBC", "XBD", "XSU", "XUA",
        "CHE", "CHW", "USN", "USS", "BOV", "CLF", "COU", "MXV", "UYI", "UYW", "SDR",
    )

    /** Every ISO 4217 currency the platform knows, minus funds and precious metals. */
    val allCodes: List<String> by lazy {
        java.util.Currency.getAvailableCurrencies()
            .map { it.currencyCode }
            .filter { it !in EXCLUDED && it.length == 3 }
            .distinct()
            .sorted()
    }

    fun isKnown(code: String?): Boolean =
        code != null && runCatching { java.util.Currency.getInstance(code.uppercase()) }.isSuccess

    fun displayName(code: String, locale: Locale = Locale.getDefault()): String =
        runCatching { java.util.Currency.getInstance(code).getDisplayName(locale) }.getOrDefault(code)

    /** Best guess for the device's currency; never throws. */
    fun deviceDefault(locale: Locale = Locale.getDefault()): String =
        runCatching { java.util.Currency.getInstance(locale).currencyCode }.getOrNull()
            ?.takeIf { it !in EXCLUDED } ?: "USD"

    /** Resolves a code plus preferences into a ready-to-format [CurrencyInfo]. */
    fun resolve(code: String?, prefs: FormatPrefs = FormatPrefs(), locale: Locale = Locale.getDefault()): CurrencyInfo {
        val iso = code?.uppercase()?.takeIf { isKnown(it) } ?: "USD"
        val meta = META[iso]
        val platformDigits = runCatching { java.util.Currency.getInstance(iso).defaultFractionDigits }.getOrDefault(2)
        val baseDecimals = (meta?.decimals ?: platformDigits).coerceIn(0, MAX_DECIMALS)
        val decimals = when (prefs.decimals) {
            DecimalsMode.AUTO -> baseDecimals
            DecimalsMode.ALWAYS -> maxOf(baseDecimals, 2)
            DecimalsMode.NEVER -> 0
        }
        val symbol = when (prefs.symbolDisplay) {
            SymbolDisplay.SYMBOL -> meta?.symbol ?: iso
            SymbolDisplay.CODE -> iso
            SymbolDisplay.CUSTOM -> prefs.customSymbol.trim().ifEmpty { meta?.symbol ?: iso }
        }
        val after = when (prefs.symbolPosition) {
            SymbolPosition.AUTO -> if (prefs.symbolDisplay == SymbolDisplay.SYMBOL) meta?.after ?: false else false
            SymbolPosition.BEFORE -> false
            SymbolPosition.AFTER -> true
        }
        val spaced = after || if (prefs.symbolDisplay == SymbolDisplay.SYMBOL) meta?.spaced ?: (symbol.length > 1) else true
        val style = if (prefs.numberStyle == NumberStyle.AUTO) styleFor(locale) else prefs.numberStyle
        val (group, dec) = when (style) {
            NumberStyle.DOT_COMMA -> '.' to ','
            NumberStyle.SPACE_COMMA -> ' ' to ','
            NumberStyle.APOSTROPHE_DOT -> '\'' to '.'
            else -> ',' to '.'
        }
        return CurrencyInfo(
            code = iso,
            name = displayName(iso, locale),
            symbol = symbol,
            decimals = decimals,
            symbolAfter = after,
            spaced = spaced,
            grouping = group,
            decimalSeparator = dec,
            indianGrouping = style == NumberStyle.INDIAN,
        )
    }

    /** Maps a locale's separators onto one of the explicit styles. */
    fun styleFor(locale: Locale): NumberStyle {
        if (locale.country == "IN") return NumberStyle.INDIAN
        val symbols = java.text.DecimalFormatSymbols.getInstance(locale)
        return when {
            symbols.decimalSeparator == ',' && symbols.groupingSeparator == '.' -> NumberStyle.DOT_COMMA
            symbols.decimalSeparator == ',' -> NumberStyle.SPACE_COMMA
            symbols.groupingSeparator == '\'' || symbols.groupingSeparator == '’' -> NumberStyle.APOSTROPHE_DOT
            else -> NumberStyle.COMMA_DOT
        }
    }

    // Stable defaults used by tests and as fallbacks (Western grouping, independent of device locale).
    val PKR: CurrencyInfo get() = resolve("PKR", FormatPrefs(numberStyle = NumberStyle.COMMA_DOT), Locale.US)
    val USD: CurrencyInfo get() = resolve("USD", FormatPrefs(numberStyle = NumberStyle.COMMA_DOT), Locale.US)

    /** Popular currencies, for compact pickers. */
    val all: List<CurrencyInfo> get() = POPULAR.map { fromCode(it) }

    fun fromCode(code: String?): CurrencyInfo = resolve(code, FormatPrefs(numberStyle = NumberStyle.COMMA_DOT), Locale.US)
}
