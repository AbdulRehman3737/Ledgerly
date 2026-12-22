package com.ledgerly.app.data.db

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.ledgerly.app.domain.model.BudgetPeriod
import com.ledgerly.app.domain.model.TxType

/**
 * The single ledger row. Ledgerly keeps one ledger; this row stores its base currency (name, icon
 * and colour are legacy and unused in the UI). Every other table points at it through a
 * `profileId` column. The table and column names are kept as-is so no migration is needed and
 * backups stay compatible; callers never see the id (see LedgerRepository).
 */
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
    /** v4: file name of a receipt photo in app-private storage (filesDir/receipts), or empty. */
    @ColumnInfo(defaultValue = "") val receipt: String = "",
    /** v4: space-separated lowercase tags without "#", e.g. "work trip". */
    @ColumnInfo(defaultValue = "") val tags: String = "",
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
    /** v4: amount received when the two accounts use different currencies (null = same as amountMinor). */
    val toAmountMinor: Long? = null,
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
    val profileId: Long = 0, // set by LedgerRepository on insert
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

enum class DebtDirection { LENT, BORROWED }

/** Money lent to or borrowed from a person; settled through [DebtPaymentEntity] rows. */
@Entity(
    tableName = "debts",
    foreignKeys = [ForeignKey(entity = ProfileEntity::class, parentColumns = ["id"], childColumns = ["profileId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index(value = ["profileId"])],
)
data class DebtEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val profileId: Long = 0, // set by LedgerRepository on insert
    val person: String,
    val direction: DebtDirection,
    val amountMinor: Long,
    val dateEpochDay: Long,
    val dueEpochDay: Long?,
    val note: String,
    val createdAt: Long,
)

@Entity(
    tableName = "debt_payments",
    foreignKeys = [ForeignKey(entity = DebtEntity::class, parentColumns = ["id"], childColumns = ["debtId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index(value = ["debtId"])],
)
data class DebtPaymentEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val debtId: Long,
    val amountMinor: Long,
    val dateEpochDay: Long,
    val createdAt: Long,
)

@Entity(
    tableName = "goals",
    foreignKeys = [ForeignKey(entity = ProfileEntity::class, parentColumns = ["id"], childColumns = ["profileId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index(value = ["profileId"])],
)
data class GoalEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val profileId: Long = 0, // set by LedgerRepository on insert
    val name: String,
    val icon: String,
    val colorArgb: Long,
    val targetMinor: Long,
    val deadlineEpochDay: Long?,
    val archived: Boolean = false,
    val createdAt: Long,
)

@Entity(
    tableName = "goal_contributions",
    foreignKeys = [ForeignKey(entity = GoalEntity::class, parentColumns = ["id"], childColumns = ["goalId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index(value = ["goalId"])],
)
data class GoalContributionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val goalId: Long,
    /** Positive adds to the goal, negative withdraws from it. */
    val amountMinor: Long,
    val dateEpochDay: Long,
    val createdAt: Long,
)

/** Manual, offline exchange rate: 1 unit of [code] = [ratePerBaseMicro] / 1,000,000 units of the base currency. */
@Entity(tableName = "exchange_rates")
data class ExchangeRateEntity(
    @PrimaryKey val code: String,
    val ratePerBaseMicro: Long,
    val updatedAt: Long,
)

@Entity(tableName = "app_settings")
data class AppSettingEntity(
    @PrimaryKey val key: String,
    val value: String,
)