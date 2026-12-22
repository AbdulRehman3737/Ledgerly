package com.ledgerly.app.data.export

import com.ledgerly.app.data.export.CsvImport.DateFormat
import com.ledgerly.app.domain.model.TxType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class CsvImportTest {

    private fun day(y: Int, m: Int, d: Int) = LocalDate.of(y, m, d).toEpochDay()
    private fun minor(major: Double) = Math.round(major * 1000)

    // ---- Decoding ----

    @Test
    fun utf8BomIsStripped() {
        val bytes = byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte()) + "Date,Amount\n".toByteArray()
        assertEquals("Date,Amount\n", CsvImport.decode(bytes))
    }

    @Test
    fun utf8WithoutBomKeepsAccents() {
        assertEquals("Café,€", CsvImport.decode("Café,€".toByteArray(Charsets.UTF_8)))
    }

    @Test
    fun invalidUtf8FallsBackToWindows1252() {
        val bytes = "Caf\u00e9".toByteArray(charset("windows-1252"))
        assertEquals("Café", CsvImport.decode(bytes))
    }

    @Test
    fun utf16WithBomIsRead() {
        val bytes = byteArrayOf(0xFF.toByte(), 0xFE.toByte()) + "a;b".toByteArray(Charsets.UTF_16LE)
        assertEquals("a;b", CsvImport.decode(bytes))
    }

    // ---- Tokenising ----

    @Test
    fun quotedFieldsKeepDelimitersEscapedQuotesAndNewlines() {
        val text = "Date,Note,Amount\r\n2024-03-01,\"Coffee, large\",-4.50\r\n2024-03-02,\"He said \"\"hi\"\"\",1\n2024-03-03,\"two\nlines\",2"
        val rows = CsvImport.parse(text, ',')
        assertEquals(4, rows.size)
        assertEquals(listOf("2024-03-01", "Coffee, large", "-4.50"), rows[1])
        assertEquals("He said \"hi\"", rows[2][1])
        assertEquals("two\nlines", rows[3][1])
    }

    @Test
    fun blankLinesAndCrLineEndingsAreHandled() {
        val rows = CsvImport.parse("a,b\r\r\n\nc,d\re,f", ',')
        assertEquals(listOf(listOf("a", "b"), listOf("c", "d"), listOf("e", "f")), rows)
    }

    @Test
    fun emptyTrailingFieldIsKept() {
        assertEquals(listOf(listOf("a", "", "")), CsvImport.parse("a,,", ','))
    }

    @Test
    fun detectsCommaSemicolonTabAndPipe() {
        assertEquals(',', CsvImport.detectDelimiter("Date,Amount,Note\n2024-01-01,1.50,x\n2024-01-02,2,y"))
        assertEquals(';', CsvImport.detectDelimiter("Datum;Betrag;Text\n01.03.2024;-12,50;Kaffee\n02.03.2024;1.234,56;Lohn"))
        assertEquals('\t', CsvImport.detectDelimiter("Date\tAmount\tNote\n2024-01-01\t1,50\tx, y\n2024-01-02\t2\tz"))
        assertEquals('|', CsvImport.detectDelimiter("Date|Amount\n2024-01-01|1.50\n2024-01-02|2"))
    }

    @Test
    fun semicolonWinsOverDecimalCommaWithoutHeader() {
        // Every line has exactly one comma (the decimal), but ';' gives more, equally consistent fields.
        assertEquals(';', CsvImport.detectDelimiter("01.03.2024;-12,50;Coffee\n02.03.2024;-3,10;Bus"))
    }

    @Test
    fun quotedDelimitersDontConfuseDetection() {
        assertEquals(',', CsvImport.detectDelimiter("Date,Note,Amount\n2024-01-01,\"a;b;c\",1\n2024-01-02,\"d;e\",2"))
    }

    @Test
    fun readDropsPreambleAndDetectsHeader() {
        val text = "Account,12345678\nStatement for March\nDate,Description,Amount,Balance\n2024-03-01,Coffee,-4.50,95.50\n2024-03-02,Salary,100.00,195.50\n"
        val table = CsvImport.readText(text)
        assertTrue(table.hasHeader)
        assertEquals(listOf("Date", "Description", "Amount", "Balance"), table.header)
        assertEquals(2, table.dataRows.size)
        assertEquals("row numbers still match the file", 4, table.dataRows.first().first)
    }

    @Test
    fun fileWithoutHeaderIsDetected() {
        val table = CsvImport.readText("2024-03-01,Coffee,-4.50\n2024-03-02,Salary,100\n")
        assertFalse(table.hasHeader)
        assertEquals(2, table.dataRows.size)
        assertEquals("Column B", table.columnLabel(1))
    }

    // ---- Dates ----

    @Test
    fun parsesEachSupportedDateFormat() {
        assertEquals(LocalDate.of(2024, 3, 31), CsvImport.parseDate("2024-03-31", DateFormat.ISO))
        assertEquals(LocalDate.of(2024, 3, 31), CsvImport.parseDate("31/03/2024", DateFormat.DAY_MONTH_SLASH))
        assertEquals(LocalDate.of(2024, 3, 31), CsvImport.parseDate("03/31/2024", DateFormat.MONTH_DAY_SLASH))
        assertEquals(LocalDate.of(2024, 3, 31), CsvImport.parseDate("31.03.2024", DateFormat.DAY_MONTH_DOT))
        assertEquals(LocalDate.of(2024, 3, 31), CsvImport.parseDate("31 Mar 2024", DateFormat.DAY_MONTH_NAME))
        assertEquals(LocalDate.of(2024, 3, 5), CsvImport.parseDate("5 March 2024", DateFormat.DAY_MONTH_NAME))
        assertEquals(LocalDate.of(2024, 3, 5), CsvImport.parseDate("05-MAR-2024", DateFormat.DAY_MONTH_NAME))
        assertEquals(LocalDate.of(2024, 3, 5), CsvImport.parseDate("5/3/2024", DateFormat.DAY_MONTH_SLASH))
    }

    @Test
    fun trailingTimeIsIgnoredButJunkIsNot() {
        assertEquals(LocalDate.of(2024, 3, 31), CsvImport.parseDate("2024-03-31 14:05", DateFormat.ISO))
        assertEquals(LocalDate.of(2024, 3, 31), CsvImport.parseDate("2024-03-31T14:05:00Z", DateFormat.ISO))
        assertNull(CsvImport.parseDate("2024-03-31abc", DateFormat.ISO))
    }

    @Test
    fun impossibleDatesAreRejected() {
        assertNull(CsvImport.parseDate("31/02/2024", DateFormat.DAY_MONTH_SLASH))
        assertNull(CsvImport.parseDate("13/31/2024", DateFormat.DAY_MONTH_SLASH))
        assertNull(CsvImport.parseDate("", DateFormat.ISO))
        assertNull(CsvImport.parseDate("Coffee", DateFormat.ISO))
    }

    @Test
    fun twoDigitYearsMeanThisCentury() {
        assertEquals(LocalDate.of(2024, 3, 31), CsvImport.parseDate("31/03/24", DateFormat.DAY_MONTH_SLASH))
    }

    @Test
    fun detectsDateFormatFromValues() {
        assertEquals(DateFormat.ISO, CsvImport.detectDateFormat(listOf("2024-03-01", "2024-03-15")))
        assertEquals(DateFormat.MONTH_DAY_SLASH, CsvImport.detectDateFormat(listOf("03/01/2024", "03/25/2024")))
        assertEquals(DateFormat.DAY_MONTH_SLASH, CsvImport.detectDateFormat(listOf("01/03/2024", "25/03/2024")))
        assertEquals(DateFormat.DAY_MONTH_DOT, CsvImport.detectDateFormat(listOf("01.03.2024")))
        assertEquals(DateFormat.DAY_MONTH_NAME, CsvImport.detectDateFormat(listOf("1 Mar 2024", "12 Apr 2024")))
        assertNull(CsvImport.detectDateFormat(listOf("Coffee", "")))
    }

    @Test
    fun ambiguousDatesFollowTheLocalePreference() {
        val values = listOf("01/03/2024", "02/03/2024")
        assertEquals(DateFormat.DAY_MONTH_SLASH, CsvImport.detectDateFormat(values, preferDayFirst = true))
        assertEquals(DateFormat.MONTH_DAY_SLASH, CsvImport.detectDateFormat(values, preferDayFirst = false))
    }

    // ---- Amounts ----

    @Test
    fun parsesPlainAndGroupedAmounts() {
        assertEquals(minor(12.5), CsvImport.parseAmountMinor("12.50", null))
        assertEquals(minor(1234.56), CsvImport.parseAmountMinor("1,234.56", null))
        assertEquals(minor(1234.56), CsvImport.parseAmountMinor("1.234,56", null))
        assertEquals(minor(1234567.0), CsvImport.parseAmountMinor("1,234,567", null))
        assertEquals(minor(1234.5), CsvImport.parseAmountMinor("1'234.50", null))
        assertEquals(minor(1234.5), CsvImport.parseAmountMinor("1\u00A0234,50", null))
        assertEquals(minor(7.0), CsvImport.parseAmountMinor("7", null))
        assertEquals(minor(0.5), CsvImport.parseAmountMinor(".50", null))
    }

    @Test
    fun decimalCommaWithoutGrouping() {
        assertEquals(minor(12.5), CsvImport.parseAmountMinor("12,50", null))
        assertEquals(minor(12.5), CsvImport.parseAmountMinor("12,5", null))
        assertEquals(minor(1234.0), CsvImport.parseAmountMinor("1,234", null))
        assertEquals("explicit decimal comma", minor(1.234), CsvImport.parseAmountMinor("1,234", true))
        assertEquals("explicit decimal point", minor(1234.0), CsvImport.parseAmountMinor("1.234", true))
    }

    @Test
    fun negativeForms() {
        assertEquals(-minor(12.5), CsvImport.parseAmountMinor("-12.50", null))
        assertEquals(-minor(12.5), CsvImport.parseAmountMinor("(12.50)", null))
        assertEquals(-minor(12.5), CsvImport.parseAmountMinor("12.50-", null))
        assertEquals(-minor(12.5), CsvImport.parseAmountMinor("\u221212.50", null))
        assertEquals(-minor(12.5), CsvImport.parseAmountMinor("12.50 DR", null))
        assertEquals(minor(12.5), CsvImport.parseAmountMinor("12.50 CR", null))
        assertEquals(minor(12.5), CsvImport.parseAmountMinor("+12.50", null))
    }

    @Test
    fun currencySymbolsAndCodesAreIgnored() {
        assertEquals(-minor(12.5), CsvImport.parseAmountMinor("-$12.50", null))
        assertEquals(-minor(12.5), CsvImport.parseAmountMinor("$-12.50", null))
        assertEquals(minor(1234.5), CsvImport.parseAmountMinor("€ 1.234,50", null))
        assertEquals(minor(99.0), CsvImport.parseAmountMinor("99.00 USD", null))
        assertEquals(minor(15.0), CsvImport.parseAmountMinor("£15", null))
        assertEquals(minor(150.0), CsvImport.parseAmountMinor("₹150", null))
    }

    @Test
    fun textIsNotAnAmount() {
        assertNull(CsvImport.parseAmountMinor("Coffee", null))
        assertNull(CsvImport.parseAmountMinor("Store 2041", null))
        assertNull(CsvImport.parseAmountMinor("", null))
        assertNull(CsvImport.parseAmountMinor("-", null))
        assertNull(CsvImport.parseAmountMinor("2024-03-01", null))
        assertNull(CsvImport.parseAmountMinor("31.03.2024", null))
        assertNull(CsvImport.parseAmountMinor("1.2.3", false))
    }

    @Test
    fun detectsDecimalMarkForAColumn() {
        assertEquals(true, CsvImport.detectDecimalComma(listOf("-12,50", "1.234,56", "3")))
        assertEquals(false, CsvImport.detectDecimalComma(listOf("-12.50", "1,234.56", "3")))
        assertNull(CsvImport.detectDecimalComma(listOf("1,234", "7")))
    }

    // ---- Mapping guesses ----

    @Test
    fun guessesColumnsFromHeaderNames() {
        val table = CsvImport.readText(
            "Transaction Date,Reference,Description,Amount,Balance,Category,Account\n" +
                "2024-03-01,REF1,Coffee,-4.50,95.50,Food,Card\n",
        )
        val m = CsvImport.guessMapping(table)
        assertEquals(0, m.date)
        assertEquals(3, m.amount)
        assertEquals("Description beats Reference", 2, m.note)
        assertEquals(5, m.category)
        assertEquals(6, m.account)
        assertFalse(m.usesDebitCredit)
        assertEquals(DateFormat.ISO, m.dateFormat)
    }

    @Test
    fun guessesDebitAndCreditColumns() {
        val table = CsvImport.readText("Date,Details,Paid out,Paid in,Balance\n01/03/2024,Coffee,4.50,,95.50\n02/03/2024,Salary,,100.00,195.50\n")
        val m = CsvImport.guessMapping(table)
        assertEquals(2, m.debit)
        assertEquals(3, m.credit)
        assertNull(m.amount)
        assertEquals(1, m.note)
        assertEquals(DateFormat.DAY_MONTH_SLASH, m.dateFormat)
    }

    @Test
    fun balanceAndValueDateAreNeverTheAmount() {
        val table = CsvImport.readText("Booking date,Value date,Text,Balance,Sum\n01.03.2024,02.03.2024,Kaffee,\"1.000,00\",\"-3,50\"\n")
        val m = CsvImport.guessMapping(table)
        assertEquals(0, m.date)
        assertEquals(4, m.amount)
        assertEquals(true, m.decimalComma)
        assertEquals(DateFormat.DAY_MONTH_DOT, m.dateFormat)
    }

    @Test
    fun guessesFromValuesWhenThereIsNoHeader() {
        val table = CsvImport.readText("Coffee;01.03.2024;-3,50\nSalary;02.03.2024;1.000,00\n")
        val m = CsvImport.guessMapping(table)
        assertEquals(1, m.date)
        assertEquals(2, m.amount)
        assertEquals(0, m.note)
        assertEquals(DateFormat.DAY_MONTH_DOT, m.dateFormat)
    }

    // ---- Mapping rows ----

    private val statement = CsvImport.readText(
        "Date,Description,Amount\n" +
            "2024-03-01,Coffee,-4.50\n" +
            "2024-03-02,Salary,\"1,000.00\"\n" +
            "not a date,Broken,1\n" +
            "2024-03-03,No amount,\n" +
            "2024-03-04,Zero,0.00\n" +
            "2024-03-05,Bad amount,twelve\n",
    )

    @Test
    fun negativeAmountsAreExpensesByDefault() {
        val out = CsvImport.map(statement, CsvImport.guessMapping(statement))
        assertEquals(2, out.rows.size)
        val coffee = out.rows[0]
        assertEquals(TxType.EXPENSE, coffee.type)
        assertEquals(minor(4.5), coffee.amountMinor)
        assertEquals(day(2024, 3, 1), coffee.dateEpochDay)
        assertEquals("Coffee", coffee.note)
        assertEquals(2, coffee.rowNumber)
        assertEquals(TxType.INCOME, out.rows[1].type)
        assertEquals(minor(1000.0), out.rows[1].amountMinor)
    }

    @Test
    fun badRowsAreSkippedWithRowNumberedWarnings() {
        val out = CsvImport.map(statement, CsvImport.guessMapping(statement))
        assertEquals(4, out.skipped)
        assertEquals(4, out.warnings.size)
        assertTrue(out.warnings[0], out.warnings[0].startsWith("Row 4: couldn’t read the date"))
        assertTrue(out.warnings[1], out.warnings[1].startsWith("Row 5: no amount"))
        assertTrue(out.warnings[2], out.warnings[2].startsWith("Row 6: the amount is zero"))
        assertTrue(out.warnings[3], out.warnings[3].startsWith("Row 7: couldn’t read the amount"))
    }

    @Test
    fun positiveAmountsCanBeExpenses() {
        val card = CsvImport.readText("Date,Description,Amount\n2024-03-01,Coffee,4.50\n2024-03-02,Refund,-2.00\n")
        val out = CsvImport.map(card, CsvImport.guessMapping(card).copy(negativeIsExpense = false))
        assertEquals(TxType.EXPENSE, out.rows[0].type)
        assertEquals(TxType.INCOME, out.rows[1].type)
        assertEquals(minor(2.0), out.rows[1].amountMinor)
    }

    @Test
    fun debitAndCreditColumnsSetTheType() {
        val table = CsvImport.readText("Date;Text;Debit;Credit\n01.03.2024;Kaffee;3,50;\n02.03.2024;Lohn;;1.000,00\n03.03.2024;Gebühr;-1,00;\n04.03.2024;Nichts;;\n")
        val m = CsvImport.guessMapping(table)
        assertTrue(m.usesDebitCredit)
        val out = CsvImport.map(table, m)
        assertEquals(3, out.rows.size)
        assertEquals(TxType.EXPENSE, out.rows[0].type)
        assertEquals(minor(3.5), out.rows[0].amountMinor)
        assertEquals(TxType.INCOME, out.rows[1].type)
        assertEquals(minor(1000.0), out.rows[1].amountMinor)
        assertEquals("a negative debit is still money out", TxType.EXPENSE, out.rows[2].type)
        assertEquals(1, out.skipped)
    }

    @Test
    fun categoryAndAccountColumnsAreCarried() {
        val table = CsvImport.readText("Date,Amount,Note,Category,Account\n2024-03-01,-4.5,  Flat   white ,Coffee,Wallet\n2024-03-02,-1,Gum,,\n")
        val out = CsvImport.map(table, CsvImport.guessMapping(table))
        assertEquals("Flat white", out.rows[0].note)
        assertEquals("Coffee", out.rows[0].categoryName)
        assertEquals("Wallet", out.rows[0].accountName)
        assertEquals("", out.rows[1].categoryName)
        assertEquals("", out.rows[1].accountName)
    }

    @Test
    fun wrongDateFormatSkipsRowsInsteadOfGuessing() {
        val table = CsvImport.readText("Date,Amount\n31/03/2024,1\n")
        val out = CsvImport.map(table, CsvImport.guessMapping(table).copy(dateFormat = DateFormat.MONTH_DAY_SLASH))
        assertEquals(0, out.rows.size)
        assertEquals(1, out.skipped)
    }

    @Test
    fun shortRowsAreTreatedAsBlankCells() {
        val table = CsvImport.readText("Date,Amount,Note\n2024-03-01,-2\n")
        val out = CsvImport.map(table, CsvImport.guessMapping(table).copy(note = 2))
        assertEquals(1, out.rows.size)
        assertEquals("", out.rows[0].note)
    }

    // ---- Dedup with the import keys ----

    @Test
    fun reimportingTheSameStatementAddsNothing() {
        val first = CsvImport.map(statement, CsvImport.guessMapping(statement)).rows
        // What the ledger holds after the first import.
        val ledger = first.map { ImportDedup.key(it.type, it.amountMinor, it.dateEpochDay, it.note) }
        val again = CsvImport.readText(String(CsvImport.decode(
            byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte()) +
                "Date,Description,Amount\r\n2024-03-01,Coffee,-4.50\r\n2024-03-02,Salary,\"1,000.00\"\r\n2024-03-06,New,-1\r\n".toByteArray(),
        ).toCharArray()))
        val dedup = ImportDedup(ledger)
        val fresh = CsvImport.map(again, CsvImport.guessMapping(again)).rows
            .filterNot { dedup.claim(ImportDedup.key(it.type, it.amountMinor, it.dateEpochDay, it.note)) }
        assertEquals(listOf("New"), fresh.map { it.note })
    }

    // ---- Messages ----

    @Test
    fun summaryReadsNaturally() {
        assertEquals("Imported 12 transactions; 3 were already in Ledgerly; 2 rows skipped.", CsvImport.summary(12, 3, 2))
        assertEquals("Imported 1 transaction.", CsvImport.summary(1, 0, 0))
        assertEquals("Nothing new to import; 1 was already in Ledgerly; 1 row skipped.", CsvImport.summary(0, 1, 1))
    }

    @Test
    fun columnLetters() {
        assertEquals("A", CsvImport.columnLetter(0))
        assertEquals("Z", CsvImport.columnLetter(25))
        assertEquals("AA", CsvImport.columnLetter(26))
    }
}
