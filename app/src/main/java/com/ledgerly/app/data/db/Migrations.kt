package com.ledgerly.app.data.db

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/**
 * v1 -> v2: makes budgets.categoryId nullable so an uncategorized "Overall"
 * monthly budget can be stored (categoryId = NULL means the budget spans all
 * spending). SQLite cannot alter a column, so the budgets table is rebuilt.
 * Existing rows are copied over verbatim (they keep their real categoryId).
 */
val MIGRATION_1_2 = object : Migration(1, 2) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE budgets RENAME TO budgets_old")
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS budgets (
                id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                profileId INTEGER NOT NULL,
                categoryId INTEGER,
                amountMinor INTEGER NOT NULL,
                period TEXT NOT NULL,
                createdAt INTEGER NOT NULL,
                FOREIGN KEY(profileId) REFERENCES profiles(id) ON UPDATE NO ACTION ON DELETE CASCADE,
                FOREIGN KEY(categoryId) REFERENCES categories(id) ON UPDATE NO ACTION ON DELETE CASCADE
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            INSERT INTO budgets (id, profileId, categoryId, amountMinor, period, createdAt)
            SELECT id, profileId, categoryId, amountMinor, period, createdAt FROM budgets_old
            """.trimIndent()
        )
        db.execSQL("DROP TABLE budgets_old")
        db.execSQL("CREATE INDEX index_budgets_profileId ON budgets(profileId)")
        db.execSQL("CREATE UNIQUE INDEX index_budgets_categoryId ON budgets(categoryId)")
    }
}
/**
 * v2 -> v3: accounts, transfers/adjustments, recurring rules, and money stored at 1/1000.
 *
 * Safety properties (asserted in MigrationTest, dry-run on a copy of a real database):
 *  - no existing table is dropped or rebuilt; transactions only gains a column
 *  - every transaction is assigned to one default account ("Main account")
 *  - every amount is multiplied by exactly 10 (Money.SCALE 100 -> 1000), so the sum of
 *    amounts after migration is exactly 10x the sum before, for every type
 */
val MIGRATION_2_3 = object : Migration(2, 3) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `accounts` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `profileId` INTEGER NOT NULL, " +
                "`name` TEXT NOT NULL, `type` TEXT NOT NULL, `colorArgb` INTEGER NOT NULL, `openingBalanceMinor` INTEGER NOT NULL, " +
                "`currencyCode` TEXT NOT NULL, `archived` INTEGER NOT NULL, `sortOrder` INTEGER NOT NULL, `createdAt` INTEGER NOT NULL, " +
                "FOREIGN KEY(`profileId`) REFERENCES `profiles`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )",
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_accounts_profileId` ON `accounts` (`profileId`)")

        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `transfers` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `profileId` INTEGER NOT NULL, " +
                "`kind` TEXT NOT NULL, `fromAccountId` INTEGER, `toAccountId` INTEGER, `amountMinor` INTEGER NOT NULL, " +
                "`dateEpochDay` INTEGER NOT NULL, `note` TEXT NOT NULL, `createdAt` INTEGER NOT NULL, " +
                "FOREIGN KEY(`profileId`) REFERENCES `profiles`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE , " +
                "FOREIGN KEY(`fromAccountId`) REFERENCES `accounts`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE , " +
                "FOREIGN KEY(`toAccountId`) REFERENCES `accounts`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )",
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_transfers_profileId` ON `transfers` (`profileId`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_transfers_fromAccountId` ON `transfers` (`fromAccountId`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_transfers_toAccountId` ON `transfers` (`toAccountId`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_transfers_dateEpochDay` ON `transfers` (`dateEpochDay`)")

        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `recurring_rules` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `profileId` INTEGER NOT NULL, " +
                "`accountId` INTEGER NOT NULL, `categoryId` INTEGER NOT NULL, `type` TEXT NOT NULL, `amountMinor` INTEGER NOT NULL, " +
                "`note` TEXT NOT NULL, `frequency` TEXT NOT NULL, `startEpochDay` INTEGER NOT NULL, `nextDueEpochDay` INTEGER NOT NULL, " +
                "`endEpochDay` INTEGER, `active` INTEGER NOT NULL, `createdAt` INTEGER NOT NULL, " +
                "FOREIGN KEY(`profileId`) REFERENCES `profiles`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE , " +
                "FOREIGN KEY(`categoryId`) REFERENCES `categories`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE , " +
                "FOREIGN KEY(`accountId`) REFERENCES `accounts`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )",
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_recurring_rules_profileId` ON `recurring_rules` (`profileId`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_recurring_rules_categoryId` ON `recurring_rules` (`categoryId`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_recurring_rules_accountId` ON `recurring_rules` (`accountId`)")

        // One default account per existing profile, in that profile's currency.
        db.execSQL(
            "INSERT INTO accounts (profileId, name, type, colorArgb, openingBalanceMinor, currencyCode, archived, sortOrder, createdAt) " +
                "SELECT id, 'Main account', 'CASH', $DEFAULT_ACCOUNT_COLOR, 0, currencyCode, 0, 0, " +
                "CAST(strftime('%s','now') AS INTEGER) * 1000 FROM profiles",
        )

        db.execSQL("ALTER TABLE `transactions` ADD COLUMN `accountId` INTEGER NOT NULL DEFAULT 0")
        db.execSQL(
            "UPDATE transactions SET accountId = " +
                "(SELECT a.id FROM accounts a WHERE a.profileId = transactions.profileId ORDER BY a.id LIMIT 1)",
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_transactions_accountId` ON `transactions` (`accountId`)")

        // Money.SCALE 100 -> 1000 so 3-decimal currencies (KWD, BHD, OMR, ...) are exact.
        db.execSQL("UPDATE transactions SET amountMinor = amountMinor * 10")
        db.execSQL("UPDATE budgets SET amountMinor = amountMinor * 10")
    }
}

/** Pine (category palette), opaque ARGB as a signed 64-bit literal for SQL. */
const val DEFAULT_ACCOUNT_COLOR = 0xFF2F6B55L
