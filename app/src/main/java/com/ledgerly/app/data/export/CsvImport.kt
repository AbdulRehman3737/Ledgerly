package com.ledgerly.app.data.export

import com.ledgerly.app.domain.model.TxType
import com.ledgerly.app.domain.money.Money
import java.math.BigDecimal
import java.math.RoundingMode
import java.nio.ByteBuffer
import java.nio.charset.CharacterCodingException
import java.nio.charset.Charset
import java.nio.charset.CodingErrorAction
import java.text.ParsePosition
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeFormatterBuilder
import java.time.format.ResolverStyle
import java.util.Locale

/**
 * Pure CSV / bank-statement import: reading the file, guessing which column is which, and turning
 * rows into transactions. No Android or database code, so every rule here is unit-tested.
 *
 * The flow is [read] → [guessMapping] (the user adjusts it on the mapping sheet) → [map].
 */
object CsvImport {

    /** A parsed file: [records] are every non-blank record, header included when [hasHeader]. */
    data class CsvTable(
        val records: List<List<String>>,
        val delimiter: Char,
        val hasHeader: Boolean,
        /** Preamble records dropped before [records], so row numbers still match the file. */
        val leadingSkipped: Int = 0,
    ) {
        val columnCount: Int get() = records.maxOfOrNull { it.size } ?: 0
        val header: List<String> get() = if (hasHeader) records.firstOrNull().orEmpty() else emptyList()
        /** Data rows paired with their 1-based record number in the file (header counts as row 1). */
        val dataRows: List<Pair<Int, List<String>>>
            get() = records.mapIndexed { i, r -> (i + 1 + leadingSkipped) to r }.drop(if (hasHeader) 1 else 0)

        /** "Date", or "Column C" when the file has no header (or the header cell is blank). */
        fun columnLabel(index: Int): String =
            header.getOrNull(index)?.trim()?.takeIf { it.isNotEmpty() } ?: "Column ${columnLetter(index)}"
    }

    enum class DateFormat(val label: String, pattern: String) {
        ISO("2024-03-31", "u-M-d"),
        DAY_MONTH_SLASH("31/03/2024", "d/M/u"),
        MONTH_DAY_SLASH("03/31/2024", "M/d/u"),
        DAY_MONTH_DOT("31.03.2024", "d.M.u"),
        DAY_MONTH_NAME("31 Mar 2024", "d[ ][-][MMMM][MMM][ ][-]u");

        internal val formatter: DateTimeFormatter = DateTimeFormatterBuilder()
            .parseCaseInsensitive()
            .appendPattern(pattern)
            .toFormatter(Locale.ENGLISH)
            .withResolverStyle(ResolverStyle.STRICT)
    }

    data class Mapping(
        val date: Int,
        /** Signed amount column; ignored when [debit] or [credit] is set. */
        val amount: Int? = null,
        /** Money-out column (always an expense, whatever its sign). */
        val debit: Int? = null,
        /** Money-in column (always income). */
        val credit: Int? = null,
        val note: Int? = null,
        val category: Int? = null,
        val account: Int? = null,
        val dateFormat: DateFormat = DateFormat.ISO,
        /** True: "-12.50" is spending (bank statements). False: "12.50" is spending (many card statements). */
        val negativeIsExpense: Boolean = true,
        /** Decimal separator for amounts; null guesses per value. */
        val decimalComma: Boolean? = null,
    ) {
        val usesDebitCredit: Boolean get() = debit != null || credit != null
        val isComplete: Boolean get() = date >= 0 && (usesDebitCredit || amount != null)
    }

    data class CsvRow(
        val type: TxType,
        val amountMinor: Long,
        val dateEpochDay: Long,
        val note: String,
        /** Blank when the file has no category for this row. */
        val categoryName: String,
        /** Blank means "the account picked on the mapping sheet". */
        val accountName: String,
        val rowNumber: Int,
    )

    data class MappedCsv(
        val rows: List<CsvRow>,
        val skipped: Int,
        val warnings: List<String>,
    )

    // ---- Decoding ----

    /** UTF-8 (with or without BOM), UTF-16 with BOM, and Windows-1252 for files that aren't valid UTF-8. */
    fun decode(bytes: ByteArray): String {
        fun has(vararg b: Int) = bytes.size >= b.size && b.indices.all { bytes[it] == b[it].toByte() }
        return when {
            has(0xEF, 0xBB, 0xBF) -> String(bytes, 3, bytes.size - 3, Charsets.UTF_8)
            has(0xFF, 0xFE) -> String(bytes, 2, bytes.size - 2, Charsets.UTF_16LE)
            has(0xFE, 0xFF) -> String(bytes, 2, bytes.size - 2, Charsets.UTF_16BE)
            else -> try {
                Charsets.UTF_8.newDecoder()
                    .onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT)
                    .decode(ByteBuffer.wrap(bytes)).toString()
            } catch (e: CharacterCodingException) {
                String(bytes, Charset.forName("windows-1252"))
            }
        }.removePrefix("\uFEFF")
    }

    // ---- Tokenising ----

    /**
     * RFC 4180-style parsing: quoted fields may contain the delimiter, line breaks and doubled
     * quotes (""). CRLF, LF and CR line endings all work. Blank lines are dropped.
     */
    fun parse(text: String, delimiter: Char): List<List<String>> {
        val records = ArrayList<List<String>>()
        var record = ArrayList<String>()
        val field = StringBuilder()
        var inQuotes = false
        var fieldWasQuoted = false
        var i = 0
        fun endField() {
            record.add(if (fieldWasQuoted) field.toString() else field.toString().trim())
            field.setLength(0)
            fieldWasQuoted = false
        }
        fun endRecord() {
            endField()
            if (record.any { it.isNotBlank() }) records.add(record)
            record = ArrayList()
        }
        while (i < text.length) {
            val ch = text[i]
            if (inQuotes) {
                if (ch == '"') {
                    if (i + 1 < text.length && text[i + 1] == '"') { field.append('"'); i++ } else inQuotes = false
                } else field.append(ch)
            } else when {
                ch == '"' && field.isBlank() && !fieldWasQuoted -> { field.setLength(0); inQuotes = true; fieldWasQuoted = true }
                ch == delimiter -> endField()
                ch == '\r' -> { endRecord(); if (i + 1 < text.length && text[i + 1] == '\n') i++ }
                ch == '\n' -> endRecord()
                // Text after a closing quote (e.g. `"a" ,`) is kept rather than lost.
                else -> if (!fieldWasQuoted || !ch.isWhitespace()) field.append(ch)
            }
            i++
        }
        if (field.isNotEmpty() || record.isNotEmpty() || fieldWasQuoted) endRecord()
        return records
    }

    private val DELIMITERS = charArrayOf(',', ';', '\t', '|')

    /** The delimiter that splits the first lines into the most consistent number (≥ 2) of fields. */
    fun detectDelimiter(text: String): Char {
        val sample = sampleLines(text, 30)
        var best = ','
        var bestScore = -1.0
        for (d in DELIMITERS) {
            val counts = parse(sample, d).map { it.size }
            if (counts.isEmpty()) continue
            val mode = counts.groupingBy { it }.eachCount().maxWith(compareBy({ it.value }, { it.key }))
            if (mode.key < 2) continue
            // Consistency first, then more columns (so "1,50;Coffee" prefers ';' over ',').
            val score = mode.value.toDouble() / counts.size * 1000 + mode.key
            if (score > bestScore) { bestScore = score; best = d }
        }
        return best
    }

    /** The first [n] physical lines, extended so a quoted field isn't cut in half. */
    private fun sampleLines(text: String, n: Int): String {
        var lines = 0
        var inQuotes = false
        for (i in text.indices) {
            val ch = text[i]
            if (ch == '"') inQuotes = !inQuotes
            if (ch == '\n' && !inQuotes && ++lines >= n) return text.substring(0, i)
        }
        return text
    }

    /** Decodes, detects the delimiter, drops preamble lines and decides whether there is a header. */
    fun read(bytes: ByteArray): CsvTable = readText(decode(bytes))

    fun readText(text: String): CsvTable {
        val delimiter = detectDelimiter(text)
        var records = parse(text, delimiter)
        var dropped = 0
        // Bank exports often start with a few lines of account details before the real table.
        if (records.size > 2) {
            val mode = records.groupingBy { it.size }.eachCount().maxWith(compareBy({ it.value }, { it.key })).key
            if (mode >= 3) {
                val start = records.indexOfFirst { it.size >= mode - 1 }
                if (start > 0) { records = records.drop(start); dropped = start }
            }
        }
        return CsvTable(records, delimiter, hasHeader = looksLikeHeader(records), leadingSkipped = dropped)
    }

    /** A first row with no date and no amount in it, followed by rows that have them, is a header. */
    fun looksLikeHeader(records: List<List<String>>): Boolean {
        val first = records.firstOrNull() ?: return false
        val firstHasData = first.any { parseAnyDate(it) != null || parseAmountMinor(it, null) != null }
        if (firstHasData) return false
        if (records.size == 1) return first.any { it.isNotBlank() }
        return records.drop(1).take(5).any { r -> r.any { parseAnyDate(it) != null } }
    }

    // ---- Dates ----

    fun parseDate(raw: String, format: DateFormat): LocalDate? {
        val s = raw.trim().trim('"').trim()
        if (s.isEmpty()) return null
        return try {
            val pos = ParsePosition(0)
            val parsed = format.formatter.parse(s, pos)
            // Allow a trailing time ("2024-03-31 14:05", "2024-03-31T14:05:00Z") but nothing else.
            val rest = s.substring(pos.index)
            if (rest.isNotEmpty() && !(rest[0].isWhitespace() || rest[0] == 'T')) return null
            if (rest.isNotEmpty() && rest.drop(1).isNotEmpty() && !rest.drop(1).trim().first().isDigit()) return null
            val date = LocalDate.from(parsed)
            when {
                date.year < 100 -> date.plusYears(2000) // "31/03/24"
                date.year < 1900 || date.year > 2200 -> null
                else -> date
            }
        } catch (e: Exception) {
            null
        }
    }

    private fun parseAnyDate(raw: String): LocalDate? =
        DateFormat.entries.firstNotNullOfOrNull { parseDate(raw, it) }

    /**
     * The format that reads the most [values]. When day-first and month-first read the same
     * number (every day ≤ 12), [preferDayFirst] breaks the tie.
     */
    fun detectDateFormat(values: List<String>, preferDayFirst: Boolean = true): DateFormat? {
        val sample = values.filter { it.isNotBlank() }
        if (sample.isEmpty()) return null
        val order = if (preferDayFirst) DateFormat.entries
        else DateFormat.entries.sortedBy { if (it == DateFormat.MONTH_DAY_SLASH) 0 else 1 }
        val scored = order.map { f -> f to sample.count { parseDate(it, f) != null } }
        val best = scored.maxOf { it.second }
        if (best == 0) return null
        return scored.first { it.second == best }.first
    }

    // ---- Amounts ----

    /**
     * Reads a money amount into signed minor units: "1,234.56", "1.234,56", "-12.50", "(12.50)",
     * "12.50-", "$12.50", "€ 1 234,50", "1'234.50", "12.50 CR"/"12.50 DR". Returns null for
     * anything that isn't a number. [decimalComma] fixes the decimal separator; null guesses.
     */
    fun parseAmountMinor(raw: String, decimalComma: Boolean?): Long? {
        var s = raw.trim()
        if (s.isEmpty()) return null
        var negative = false
        val upper = s.uppercase(Locale.ROOT)
        if (upper.endsWith("DR")) { negative = true; s = s.dropLast(2) }
        else if (upper.endsWith("CR")) s = s.dropLast(2)
        s = s.trim()
        if (s.startsWith("(") && s.endsWith(")")) { negative = !negative; s = s.substring(1, s.length - 1) }
        // Unicode minus and the hyphen variants banks use.
        s = s.replace('\u2212', '-').replace('\u2013', '-').replace('\u2012', '-')
        // Drop currency symbols/codes and spaces (incl. no-break and thin spaces) and apostrophes.
        // More than three letters is text ("Store 2041"), not an amount with a currency code.
        if (s.count { it.isLetter() } > 3) return null
        val sb = StringBuilder()
        for (ch in s) {
            if (ch.isDigit() || ch == '.' || ch == ',' || ch == '-' || ch == '+') sb.append(ch)
            else if (ch.isLetter() || ch.isWhitespace() || ch == '\'' || ch == '\u2019' || ch == '\u00A0' || ch == '\u202F' ||
                Character.getType(ch) == Character.CURRENCY_SYMBOL.toInt()) continue
            else return null
        }
        s = sb.toString()
        if (s.startsWith("-") || s.startsWith("+")) { if (s[0] == '-') negative = !negative; s = s.substring(1) }
        else if (s.endsWith("-")) { negative = !negative; s = s.dropLast(1) }
        else if (s.endsWith("+")) s = s.dropLast(1)
        if (s.isEmpty() || s.any { it == '-' || it == '+' } || !s.any { it.isDigit() }) return null

        val comma = decimalComma ?: guessDecimalComma(s)
        val decimalSep = if (comma) ',' else '.'
        val groupSep = if (comma) '.' else ','
        if (s.count { it == decimalSep } > 1) return null
        val intPart = s.substringBefore(decimalSep)
        val fracPart = if (s.contains(decimalSep)) s.substringAfter(decimalSep) else ""
        if (fracPart.contains(groupSep)) return null
        val digits = intPart.replace(groupSep.toString(), "")
        if (digits.isEmpty() && fracPart.isEmpty()) return null
        val number = BigDecimal((digits.ifEmpty { "0" }) + if (fracPart.isNotEmpty()) ".$fracPart" else "")
        val minor = number.multiply(BigDecimal(Money.SCALE)).setScale(0, RoundingMode.HALF_UP).toLong()
        return if (negative) -minor else minor
    }

    /** For a single value: the last separator is the decimal one unless it groups exactly 3 digits. */
    private fun guessDecimalComma(s: String): Boolean {
        val lastComma = s.lastIndexOf(',')
        val lastDot = s.lastIndexOf('.')
        if (lastComma >= 0 && lastDot >= 0) return lastComma > lastDot
        if (lastComma >= 0) {
            // "1,234" / "12,345,678" read as thousands; "12,5" / "12,50" / "1,2345" as decimals.
            return !(s.count { it == ',' } > 1 || s.length - lastComma - 1 == 3)
        }
        return false
    }

    /**
     * Decides the decimal separator for a whole column: a value ending in ",d" or ",dd" (or with
     * both separators, comma last) means decimal comma; ".d"/".dd" means decimal point.
     */
    fun detectDecimalComma(values: List<String>): Boolean? {
        var comma = 0
        var dot = 0
        val tailComma = Regex(",\\d{1,2}$")
        val tailDot = Regex("\\.\\d{1,2}$")
        for (v in values) {
            val s = v.filter { it.isDigit() || it == ',' || it == '.' }
            val lc = s.lastIndexOf(','); val ld = s.lastIndexOf('.')
            when {
                lc >= 0 && ld >= 0 -> if (lc > ld) comma++ else dot++
                tailComma.containsMatchIn(s) -> comma++
                tailDot.containsMatchIn(s) -> dot++
            }
        }
        return when {
            comma > dot -> true
            dot > comma -> false
            else -> null
        }
    }

    // ---- Guessing the mapping ----

    private val DATE_WORDS = listOf("date", "posted", "booking", "datum", "fecha", "data", "time", "day")
    private val AMOUNT_WORDS = listOf("amount", "value", "sum", "betrag", "importe", "montant", "total", "net")
    private val DEBIT_WORDS = listOf("debit", "withdrawal", "paid out", "money out", "out", "spent", "outflow", "charge")
    private val CREDIT_WORDS = listOf("credit", "deposit", "paid in", "money in", "in", "received", "inflow")
    private val NOTE_WORDS = listOf("description", "memo", "narrative", "details", "payee", "merchant", "note", "reference", "particulars", "name", "text", "beschreibung", "concepto", "libelle")
    private val CATEGORY_WORDS = listOf("category", "categorie", "kategorie", "categoria")
    private val ACCOUNT_WORDS = listOf("account", "konto", "cuenta", "compte", "wallet")
    private val NEVER_AMOUNT = listOf("balance", "saldo", "solde", "currency", "rate", "id", "number", "no.")

    private fun words(h: String) = h.lowercase(Locale.ROOT).replace(Regex("[^\\p{L}\\p{N}. ]"), " ").trim()

    private fun headerMatches(h: String, keys: List<String>): Boolean {
        val w = words(h)
        if (w.isEmpty()) return false
        return keys.any { k -> w == k || w.split(Regex("\\s+")).contains(k) || (k.contains(' ') && w.contains(k)) }
    }

    /** A first guess from header names and the values themselves; the user can change any of it. */
    fun guessMapping(table: CsvTable, preferDayFirst: Boolean = true): Mapping {
        val cols = table.columnCount
        val rows = table.dataRows.map { it.second }
        fun column(i: Int) = rows.map { it.getOrNull(i).orEmpty() }
        fun dateScore(i: Int): Int = column(i).count { parseAnyDate(it) != null }
        fun amountScore(i: Int): Int = column(i).count { it.isNotBlank() && parseAnyDate(it) == null && parseAmountMinor(it, null) != null }
        val header = table.header
        // Keys are in priority order: "Description" beats "Reference" whichever column comes first.
        fun byHeader(keys: List<String>, exclude: Set<Int> = emptySet()): Int? = keys.firstNotNullOfOrNull { k ->
            (0 until cols).firstOrNull { it !in exclude && headerMatches(header.getOrNull(it).orEmpty(), listOf(k)) }
        }

        val taken = mutableSetOf<Int>()
        val date = (byHeader(DATE_WORDS)?.takeIf { dateScore(it) > 0 || rows.isEmpty() }
            ?: (0 until cols).maxByOrNull { dateScore(it) }?.takeIf { dateScore(it) > 0 }
            ?: 0)
        taken += date
        // "Balance", "Value date" and the like are never the amount.
        val neverAmount = (0 until cols).filter {
            val h = header.getOrNull(it).orEmpty()
            headerMatches(h, NEVER_AMOUNT) || headerMatches(h, DATE_WORDS)
        }.toSet()

        var amount = byHeader(AMOUNT_WORDS, taken + neverAmount)
        var debit: Int? = null
        var credit: Int? = null
        if (amount == null) {
            debit = byHeader(DEBIT_WORDS, taken + neverAmount)
            credit = byHeader(CREDIT_WORDS, taken + neverAmount + setOfNotNull(debit))
            if (debit == null || credit == null) {
                debit = null; credit = null
                amount = (0 until cols).filter { it !in taken && it !in neverAmount }
                    .maxByOrNull { amountScore(it) }?.takeIf { amountScore(it) > 0 }
            }
        }
        taken += setOfNotNull(amount, debit, credit)
        val category = byHeader(CATEGORY_WORDS, taken)
        taken += setOfNotNull(category)
        val account = byHeader(ACCOUNT_WORDS, taken)
        taken += setOfNotNull(account)
        val note = byHeader(NOTE_WORDS, taken)
            ?: (0 until cols).filter { it !in taken && it !in neverAmount }
                .maxByOrNull { i -> column(i).count { it.isNotBlank() && parseAmountMinor(it, null) == null && parseAnyDate(it) == null } }
                ?.takeIf { i -> column(i).any { it.isNotBlank() && parseAmountMinor(it, null) == null } }

        val amountValues = listOfNotNull(amount, debit, credit).flatMap { column(it) }
        return Mapping(
            date = date,
            amount = amount,
            debit = debit,
            credit = credit,
            note = note,
            category = category,
            account = account,
            dateFormat = detectDateFormat(column(date), preferDayFirst) ?: DateFormat.ISO,
            negativeIsExpense = true,
            decimalComma = detectDecimalComma(amountValues),
        )
    }

    // ---- Mapping rows to transactions ----

    fun map(table: CsvTable, m: Mapping): MappedCsv {
        val out = ArrayList<CsvRow>()
        val warnings = ArrayList<String>()
        var skipped = 0
        fun skip(row: Int, why: String) { skipped++; warnings += "Row $row: $why" }

        for ((rowNumber, r) in table.dataRows) {
            fun cell(i: Int?) = if (i == null) "" else r.getOrNull(i).orEmpty().trim()
            val dateText = cell(m.date)
            val date = parseDate(dateText, m.dateFormat)
            if (date == null) {
                skip(rowNumber, if (dateText.isEmpty()) "no date, skipped." else "couldn’t read the date ‘$dateText’, skipped.")
                continue
            }
            val signed: Long
            if (m.usesDebitCredit) {
                val outText = cell(m.debit)
                val inText = cell(m.credit)
                val out = if (outText.isEmpty()) 0L else parseAmountMinor(outText, m.decimalComma)
                val inn = if (inText.isEmpty()) 0L else parseAmountMinor(inText, m.decimalComma)
                if (out == null || inn == null) {
                    skip(rowNumber, "couldn’t read the amount ‘${if (out == null) outText else inText}’, skipped.")
                    continue
                }
                signed = Math.abs(inn) - Math.abs(out)
            } else {
                val text = cell(m.amount)
                val v = if (text.isEmpty()) null else parseAmountMinor(text, m.decimalComma)
                if (v == null) {
                    skip(rowNumber, if (text.isEmpty()) "no amount, skipped." else "couldn’t read the amount ‘$text’, skipped.")
                    continue
                }
                signed = if (m.negativeIsExpense) v else -v
            }
            if (signed == 0L) { skip(rowNumber, "the amount is zero, skipped."); continue }
            out += CsvRow(
                type = if (signed < 0) TxType.EXPENSE else TxType.INCOME,
                amountMinor = Math.abs(signed),
                dateEpochDay = date.toEpochDay(),
                note = cell(m.note).replace(Regex("\\s+"), " "),
                categoryName = cell(m.category),
                accountName = cell(m.account),
                rowNumber = rowNumber,
            )
        }
        return MappedCsv(out, skipped, warnings)
    }

    /** "Imported 12 transactions; 3 were already in Ledgerly; 1 row skipped." */
    fun summary(imported: Int, duplicates: Int, skipped: Int): String {
        val parts = mutableListOf(
            when (imported) {
                0 -> "Nothing new to import"
                1 -> "Imported 1 transaction"
                else -> "Imported $imported transactions"
            },
        )
        if (duplicates > 0) parts += if (duplicates == 1) "1 was already in Ledgerly" else "$duplicates were already in Ledgerly"
        if (skipped > 0) parts += if (skipped == 1) "1 row skipped" else "$skipped rows skipped"
        return parts.joinToString("; ") + "."
    }

    fun columnLetter(index: Int): String {
        var n = index + 1
        val sb = StringBuilder()
        while (n > 0) { val r = (n - 1) % 26; sb.insert(0, 'A' + r); n = (n - 1) / 26 }
        return sb.toString()
    }
}
