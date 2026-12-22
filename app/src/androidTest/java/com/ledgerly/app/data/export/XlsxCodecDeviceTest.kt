package com.ledgerly.app.data.export

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.ledgerly.app.domain.model.TxType
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Runs the .xlsx round trip on Android itself. Android's XML parser differs from the JVM's
 * (unsupported factory features throw there), which JVM unit tests can't catch.
 */
@RunWith(AndroidJUnit4::class)
class XlsxCodecDeviceTest {

    @Test
    fun exportedSpreadsheetReadsBackOnDevice() {
        val rows = listOf(
            XlsxRow("Food", "Lunch & coffee", 1_550, "USD", TxType.EXPENSE, 20_810, "Cash"),
            XlsxRow("Salary", "December", 500_000, "USD", TxType.INCOME, 20_805, "Bank"),
        )
        val parsed = XlsxCodec.parse(XlsxCodec.encode(rows))
        assertEquals(parsed.warnings.toString(), 2, parsed.rows.size)
        assertEquals("Lunch & coffee", parsed.rows[0].note)
        assertEquals(1_550L, parsed.rows[0].amountMinor)
        assertEquals(20_810L, parsed.rows[0].dateEpochDay)
        assertEquals(TxType.INCOME, parsed.rows[1].type)
    }
}
