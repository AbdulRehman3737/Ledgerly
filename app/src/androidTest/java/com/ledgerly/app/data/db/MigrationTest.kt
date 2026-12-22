package com.ledgerly.app.data.db

import androidx.room.Room
import androidx.room.testing.MigrationTestHelper
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Harness for every Room migration. Each future migration adds a test here that seeds the
 * previous schema, migrates, and asserts row counts and money sums are unchanged.
 */
@RunWith(AndroidJUnit4::class)
class MigrationTest {

    private val dbName = "migration-test.db"

    @get:Rule
    val helper = MigrationTestHelper(
        InstrumentationRegistry.getInstrumentation(),
        LedgerDatabase::class.java,
    )

    @Test
    fun currentSchemaOpensAndKeepsSums() {
        helper.createDatabase(dbName, 2).apply {
            execSQL("INSERT INTO profiles (id, name, icon, colorArgb, currencyCode, createdAt) VALUES (1, 'Ledger', 'wallet', 0, 'PKR', 0)")
            execSQL("INSERT INTO categories (id, profileId, name, type, icon, colorArgb, isSystem, archived) VALUES (1, 1, 'Food', 'EXPENSE', 'food', 4278190080, 1, 0)")
            execSQL("INSERT INTO transactions (profileId, categoryId, type, amountMinor, dateEpochDay, note, createdAt) VALUES (1, 1, 'EXPENSE', 122500, 20740, 'zero degree', 0)")
            execSQL("INSERT INTO transactions (profileId, categoryId, type, amountMinor, dateEpochDay, note, createdAt) VALUES (1, 1, 'EXPENSE', 600000, 20741, 'cat food', 0)")
            close()
        }
        val db = Room.databaseBuilder(
            InstrumentationRegistry.getInstrumentation().targetContext,
            LedgerDatabase::class.java,
            dbName,
        ).addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4).build()
        val cursor = db.openHelper.writableDatabase.query("SELECT COUNT(*), SUM(amountMinor) FROM transactions")
        cursor.moveToFirst()
        assertEquals(2, cursor.getInt(0))
        assertEquals(7_225_000L, cursor.getLong(1)) // v2 -> v3 moved amounts to 3 decimal places (x10)
        cursor.close()
        db.close()
    }

    @Test
    fun migrate2To3KeepsCountsScalesSumsAndAssignsAccounts() {
        helper.createDatabase(dbName + "3", 2).apply {
            execSQL("INSERT INTO profiles (id, name, icon, colorArgb, currencyCode, createdAt) VALUES (1, 'Ledger', 'wallet', 0, 'PKR', 0)")
            execSQL("INSERT INTO categories (id, profileId, name, type, icon, colorArgb, isSystem, archived) VALUES (1, 1, 'Food', 'EXPENSE', 'food', 0, 1, 0)")
            execSQL("INSERT INTO transactions (profileId, categoryId, type, amountMinor, dateEpochDay, note, createdAt) VALUES (1, 1, 'EXPENSE', 122500, 20740, 'a', 0)")
            execSQL("INSERT INTO transactions (profileId, categoryId, type, amountMinor, dateEpochDay, note, createdAt) VALUES (1, 1, 'EXPENSE', 600000, 20741, 'b', 0)")
            execSQL("INSERT INTO budgets (profileId, categoryId, amountMinor, period, createdAt) VALUES (1, NULL, 2000000, 'MONTHLY', 0)")
            close()
        }
        val db = helper.runMigrationsAndValidate(dbName + "3", 3, true, MIGRATION_2_3)
        db.query("SELECT COUNT(*), SUM(amountMinor), SUM(accountId = (SELECT id FROM accounts LIMIT 1)) FROM transactions").use { c ->
            c.moveToFirst()
            assertEquals(2, c.getInt(0))
            assertEquals(7_225_000L, c.getLong(1))
            assertEquals(2, c.getInt(2))
        }
        db.query("SELECT amountMinor FROM budgets").use { c -> c.moveToFirst(); assertEquals(20_000_000L, c.getLong(0)) }
        db.query("SELECT COUNT(*) FROM accounts").use { c -> c.moveToFirst(); assertEquals(1, c.getInt(0)) }
    }
}
