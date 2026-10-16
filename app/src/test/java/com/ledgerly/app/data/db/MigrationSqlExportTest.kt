package com.ledgerly.app.data.db

import androidx.sqlite.db.SupportSQLiteDatabase
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.lang.reflect.Proxy

/**
 * Records the exact SQL that MIGRATION_2_3 executes (via a proxy database) and writes it to
 * build/migration_2_3.sql, so the migration can be dry-run with sqlite3 on a copy of a real
 * database without installing anything on a device.
 */
class MigrationSqlExportTest {

    @Test
    fun `export migration 2 to 3 sql`() {
        val statements = mutableListOf<String>()
        val db = Proxy.newProxyInstance(
            SupportSQLiteDatabase::class.java.classLoader,
            arrayOf(SupportSQLiteDatabase::class.java),
        ) { _, method, args ->
            if (method.name == "execSQL") statements += args!![0] as String
            null
        } as SupportSQLiteDatabase

        MIGRATION_2_3.migrate(db)

        val buildDir = listOf(File("build"), File("app/build")).first { it.exists() }
        File(buildDir, "migration_2_3.sql").writeText(statements.joinToString(";\n", postfix = ";\n"))
        assertTrue(statements.any { it.contains("amountMinor = amountMinor * 10") })
        assertTrue(statements.none { it.contains("DROP TABLE", ignoreCase = true) })
    }

    @Test
    fun `export migration 3 to 4 sql`() {
        val statements = mutableListOf<String>()
        val db = Proxy.newProxyInstance(
            SupportSQLiteDatabase::class.java.classLoader,
            arrayOf(SupportSQLiteDatabase::class.java),
        ) { _, method, args ->
            if (method.name == "execSQL") statements += args!![0] as String
            null
        } as SupportSQLiteDatabase
        MIGRATION_3_4.migrate(db)
        val buildDir = listOf(File("build"), File("app/build")).first { it.exists() }
        File(buildDir, "migration_3_4.sql").writeText(statements.joinToString(";\n", postfix = ";\n"))
        assertTrue(statements.none { it.contains("DROP", ignoreCase = true) || it.startsWith("UPDATE") || it.startsWith("DELETE") })
    }
}
