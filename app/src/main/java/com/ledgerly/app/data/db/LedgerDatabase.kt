package com.ledgerly.app.data.db

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.TypeConverters

@Database(
    entities = [
        ProfileEntity::class,
        CategoryEntity::class,
        TransactionEntity::class,
        BudgetEntity::class,
        AppSettingEntity::class,
        AccountEntity::class,
        TransferEntity::class,
        RecurringRuleEntity::class,
    ],
    version = 3,
    exportSchema = true,
)
@TypeConverters(Converters::class)
abstract class LedgerDatabase : RoomDatabase() {
    abstract fun profileDao(): ProfileDao
    abstract fun categoryDao(): CategoryDao
    abstract fun transactionDao(): TransactionDao
    abstract fun budgetDao(): BudgetDao
    abstract fun settingsDao(): SettingsDao
    abstract fun accountDao(): AccountDao
    abstract fun transferDao(): TransferDao
    abstract fun recurringDao(): RecurringDao

    companion object {
        const val NAME = "ledgerly.db"
    }
}