package com.ledgerly.app.data.db

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.ledgerly.app.domain.model.BudgetPeriod
import com.ledgerly.app.domain.model.TxType

@Entity(tableName = "profiles", indices = [Index(value = ["name"], unique = true)])
data class ProfileEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val icon: String,
    val colorArgb: Long,
    val currencyCode: String,
    val createdAt: Long,
)

@Entity(
    tableName = "categories",
    foreignKeys = [
        ForeignKey(
            entity = ProfileEntity::class,
            parentColumns = ["id"],
            childColumns = ["profileId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index(value = ["profileId"]), Index(value = ["type"])],
)
data class CategoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val profileId: Long,
    val name: String,
    val type: TxType,
    val icon: String,
    val colorArgb: Long,
    val isSystem: Boolean,
    val archived: Boolean = false,
)

@Entity(
    tableName = "transactions",
    foreignKeys = [
        ForeignKey(
            entity = ProfileEntity::class,
            parentColumns = ["id"],
            childColumns = ["profileId"],
            onDelete = ForeignKey.CASCADE,
        ),
        ForeignKey(
            entity = CategoryEntity::class,
            parentColumns = ["id"],
            childColumns = ["categoryId"],
            onDelete = ForeignKey.RESTRICT,
        ),
    ],
    indices = [
        Index(value = ["profileId"]),
        Index(value = ["categoryId"]),
        Index(value = ["dateEpochDay"]),
        Index(value = ["accountId"]),
    ],
)
data class TransactionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val profileId: Long,
    val categoryId: Long,
    val type: TxType,
    /** Minor units at [com.ledgerly.app.domain.money.Money.SCALE] (1/1000 since schema v3). */
    val amountMinor: Long,
    val dateEpochDay: Long,
    val note: String = "",
    val createdAt: Long,
    /** Added in v3 by ALTER TABLE, so it carries no foreign key; integrity is kept in the repository. */
    @ColumnInfo(defaultValue = "0") val accountId: Long = 0,
)

@Entity(
    tableName = "budgets",
    foreignKeys = [
        ForeignKey(
            entity = ProfileEntity::class,
            parentColumns = ["id"],
            childColumns = ["profileId"],
            onDelete = ForeignKey.CASCADE,
        ),
        ForeignKey(
            entity = CategoryEntity::class,
            parentColumns = ["id"],
            childColumns = ["categoryId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index(value = ["profileId"]), Index(value = ["categoryId"], unique = true)],
)
data class BudgetEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val profileId: Long,
    val categoryId: Long?,
    val amountMinor: Long,
    val period: BudgetPeriod,
    val createdAt: Long,
)

enum class AccountType { CASH, BANK, CARD, WALLET, SAVINGS, OTHER }

@Entity(
    tableName = "accounts",
    foreignKeys = [
        ForeignKey(entity = ProfileEntity::class, parentColumns = ["id"], childColumns = ["profileId"], onDelete = ForeignKey.CASCADE),
    ],
    indices = [Index(value = ["profileId"])],
)
data class AccountEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val profileId: Long,
    val name: String,
    val type: AccountType,
    val colorArgb: Long,
    val openingBalanceMinor: Long,
    val currencyCode: String,
    val archived: Boolean = false,
    val sortOrder: Int = 0,
    val createdAt: Long,
)

enum class TransferKind { TRANSFER, ADJUSTMENT }

/**
 * Money moving between accounts (TRANSFER) or a balance correction (ADJUSTMENT: exactly one side
 * is null — toAccountId set means money appeared, fromAccountId set means it disappeared).
 * Neither counts as income or spending.
 */
@Entity(
    tableName = "transfers",
    foreignKeys = [
        ForeignKey(entity = ProfileEntity::class, parentColumns = ["id"], childColumns = ["profileId"], onDelete = ForeignKey.CASCADE),
        ForeignKey(entity = AccountEntity::class, parentColumns = ["id"], childColumns = ["fromAccountId"], onDelete = ForeignKey.CASCADE),
        ForeignKey(entity = AccountEntity::class, parentColumns = ["id"], childColumns = ["toAccountId"], onDelete = ForeignKey.CASCADE),
    ],
    indices = [Index(value = ["profileId"]), Index(value = ["fromAccountId"]), Index(value = ["toAccountId"]), Index(value = ["dateEpochDay"])],
)
data class TransferEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val profileId: Long,
    val kind: TransferKind,
    val fromAccountId: Long?,
    val toAccountId: Long?,
    val amountMinor: Long,
    val dateEpochDay: Long,
    val note: String = "",
    val createdAt: Long,
)

enum class Frequency { DAILY, WEEKLY, MONTHLY, YEARLY }

@Entity(
    tableName = "recurring_rules",
    foreignKeys = [
        ForeignKey(entity = ProfileEntity::class, parentColumns = ["id"], childColumns = ["profileId"], onDelete = ForeignKey.CASCADE),
        ForeignKey(entity = CategoryEntity::class, parentColumns = ["id"], childColumns = ["categoryId"], onDelete = ForeignKey.CASCADE),
        ForeignKey(entity = AccountEntity::class, parentColumns = ["id"], childColumns = ["accountId"], onDelete = ForeignKey.CASCADE),
    ],
    indices = [Index(value = ["profileId"]), Index(value = ["categoryId"]), Index(value = ["accountId"])],
)
data class RecurringRuleEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val profileId: Long,
    val accountId: Long,
    val categoryId: Long,
    val type: TxType,
    val amountMinor: Long,
    val note: String,
    val frequency: Frequency,
    val startEpochDay: Long,
    val nextDueEpochDay: Long,
    val endEpochDay: Long?,
    val active: Boolean = true,
    val createdAt: Long,
)

@Entity(tableName = "app_settings")
data class AppSettingEntity(
    @PrimaryKey val key: String,
    val value: String,
)