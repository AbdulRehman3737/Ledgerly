package com.ledgerly.app.data.repository

import androidx.room.withTransaction
import com.ledgerly.app.data.db.AccountEntity
import com.ledgerly.app.data.db.DebtEntity
import com.ledgerly.app.data.db.DebtPaymentEntity
import com.ledgerly.app.data.db.ExchangeRateEntity
import com.ledgerly.app.data.db.GoalContributionEntity
import com.ledgerly.app.data.db.GoalEntity
import com.ledgerly.app.data.db.AccountType
import com.ledgerly.app.data.db.AppSettingEntity
import com.ledgerly.app.data.db.DEFAULT_ACCOUNT_COLOR
import com.ledgerly.app.data.db.Frequency
import com.ledgerly.app.data.db.RecurringRuleEntity
import com.ledgerly.app.data.db.TransferEntity
import com.ledgerly.app.data.db.TransferKind
import com.ledgerly.app.domain.stats.Balances
import com.ledgerly.app.domain.stats.Tags
import com.ledgerly.app.domain.time.Recurrence
import com.ledgerly.app.data.db.BudgetEntity
import com.ledgerly.app.data.db.CategoryEntity
import com.ledgerly.app.data.db.LedgerDatabase
import com.ledgerly.app.data.db.ProfileEntity
import com.ledgerly.app.data.db.Seed
import com.ledgerly.app.data.db.TransactionEntity
import com.ledgerly.app.data.db.TransactionWithCategory
import com.ledgerly.app.data.export.BackupCodec
import com.ledgerly.app.data.export.ExportProfile
import com.ledgerly.app.data.export.ImportDedup
import com.ledgerly.app.data.export.ParsedBackup
import com.ledgerly.app.data.export.ParsedCategory
import com.ledgerly.app.data.export.XlsxCodec
import com.ledgerly.app.data.export.XlsxRow
import com.ledgerly.app.domain.colors.Palette
import com.ledgerly.app.domain.icons.IconCatalog
import com.ledgerly.app.domain.money.Currencies
import com.ledgerly.app.domain.money.DecimalsMode
import com.ledgerly.app.domain.money.FormatPrefs
import com.ledgerly.app.domain.money.NumberStyle
import com.ledgerly.app.domain.money.SymbolDisplay
import com.ledgerly.app.domain.money.SymbolPosition
import com.ledgerly.app.domain.model.BudgetPeriod
import com.ledgerly.app.domain.model.ThemeMode
import com.ledgerly.app.domain.model.TxType
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map

data class ImportReport(
    val importedProfiles: Int,
    val addedCategories: Int,
    val addedTransactions: Int,
    val addedBudgets: Int,
    val warnings: List<String>,
) {
    val isSuccess: Boolean get() = importedProfiles > 0
}

/** Outcome of a CSV / bank-statement import; [warnings] are row-numbered reasons rows were skipped. */
data class CsvImportReport(
    val imported: Int,
    val duplicates: Int,
    val skipped: Int,
    val addedCategories: Int,
    val warnings: List<String>,
) {
    val message: String get() = com.ledgerly.app.data.export.CsvImport.summary(imported, duplicates, skipped)
}

/**
 * Single source of truth for the app's data.
 *
 * Ledgerly keeps one ledger. The database still has a `profiles` table and a `profileId` column
 * on every table (from an early multi-profile design; kept so existing installs and backups need
 * no migration), but that id never leaves this class: callers just ask for "the" transactions,
 * accounts and so on, and the repository scopes every query to the single ledger row, which
 * also stores the base currency.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class LedgerRepository(private val db: LedgerDatabase) {

    companion object {
        /** Id given to the ledger row on a fresh install. Migrated installs may use another id. */
        const val LEDGER_PROFILE_ID = 1L

        /**
         * Picks the single ledger row: the canonical id if present, otherwise the oldest row
         * ([rows] is ordered by creation time). Extra rows can only exist on very old installs.
         */
        fun pickLedger(rows: List<ProfileEntity>): ProfileEntity? =
            rows.firstOrNull { it.id == LEDGER_PROFILE_ID } ?: rows.firstOrNull()
        const val KEY_THEME = "theme_mode"
        const val KEY_USED = "used_before"
        const val KEY_FORMAT = "money_format"
        const val KEY_APP_LOCK = "app_lock"
        const val KEY_SECURE_SCREEN = "secure_screen"
        const val KEY_BACKUP_URI = "backup_folder_uri"
        const val KEY_LAST_BACKUP = "last_backup_at"

        fun encodeFormat(p: FormatPrefs): String =
            listOf(p.symbolDisplay.name, p.symbolPosition.name, p.numberStyle.name, p.decimals.name, p.customSymbol)
                .joinToString("|")

        fun decodeFormat(raw: String?): FormatPrefs {
            val f = raw?.split("|") ?: return FormatPrefs()
            return FormatPrefs(
                symbolDisplay = f.getOrNull(0)?.let { runCatching { SymbolDisplay.valueOf(it) }.getOrNull() } ?: SymbolDisplay.SYMBOL,
                symbolPosition = f.getOrNull(1)?.let { runCatching { SymbolPosition.valueOf(it) }.getOrNull() } ?: SymbolPosition.AUTO,
                numberStyle = f.getOrNull(2)?.let { runCatching { NumberStyle.valueOf(it) }.getOrNull() } ?: NumberStyle.AUTO,
                decimals = f.getOrNull(3)?.let { runCatching { DecimalsMode.valueOf(it) }.getOrNull() } ?: DecimalsMode.AUTO,
                customSymbol = f.drop(4).joinToString("|"),
            )
        }
    }

    private val profileDao = db.profileDao()
    private val categoryDao = db.categoryDao()
    private val transactionDao = db.transactionDao()
    private val budgetDao = db.budgetDao()
    private val settingsDao = db.settingsDao()
    private val accountDao = db.accountDao()
    private val transferDao = db.transferDao()
    private val recurringDao = db.recurringDao()
    private val debtDao = db.debtDao()
    private val goalDao = db.goalDao()
    private val rateDao = db.rateDao()

    // ---- Observables ----

    /** The single ledger row (base currency), or null before onboarding has finished. */
    val ledger: Flow<ProfileEntity?> = profileDao.observeAll().map { pickLedger(it) }.distinctUntilChanged()

    /** Scopes a per-ledger query to the current ledger row; empty until the ledger exists. */
    private fun <T> perLedger(query: (Long) -> Flow<List<T>>): Flow<List<T>> =
        ledger.map { it?.id }.distinctUntilChanged().flatMapLatest { id -> if (id == null) flowOf(emptyList()) else query(id) }

    val themeMode: Flow<ThemeMode> = settingsDao.observe(KEY_THEME).map {
        when (it?.value) {
            "LIGHT" -> ThemeMode.LIGHT
            "DARK" -> ThemeMode.DARK
            else -> ThemeMode.SYSTEM
        }
    }

    val formatPrefs: Flow<FormatPrefs> = settingsDao.observe(KEY_FORMAT).map { decodeFormat(it?.value) }

    val usedBefore: Flow<Boolean> = settingsDao.observe(KEY_USED).map { it != null }

    val transactions: Flow<List<TransactionWithCategory>> = perLedger { transactionDao.observeAll(it) }

    val categoriesActive: Flow<List<CategoryEntity>> = perLedger { categoryDao.observeActive(it) }

    val categoriesAll: Flow<List<CategoryEntity>> = perLedger { categoryDao.observeAll(it) }

    val accounts: Flow<List<AccountEntity>> = perLedger { accountDao.observeAll(it) }

    val transfers: Flow<List<TransferEntity>> = perLedger { transferDao.observeAll(it) }

    val recurring: Flow<List<RecurringRuleEntity>> = perLedger { recurringDao.observeAll(it) }

    val debts: Flow<List<DebtEntity>> = perLedger { debtDao.observeAll(it) }
    val debtPayments: Flow<List<DebtPaymentEntity>> = debtDao.observePayments()
    val goals: Flow<List<GoalEntity>> = perLedger { goalDao.observeAll(it) }
    val goalContributions: Flow<List<GoalContributionEntity>> = goalDao.observeContributions()
    val rates: Flow<List<ExchangeRateEntity>> = rateDao.observeAll()

    // ---- Debts ----
    suspend fun upsertDebt(debt: DebtEntity): Long {
        val d = if (debt.profileId == 0L) debt.copy(profileId = ledgerId()) else debt
        return if (d.id == 0L) debtDao.insert(d) else { debtDao.update(d); d.id }
    }
    suspend fun deleteDebt(d: DebtEntity) = debtDao.delete(d)
    suspend fun addDebtPayment(debtId: Long, amountMinor: Long, dateEpochDay: Long): Long =
        debtDao.insertPayment(DebtPaymentEntity(debtId = debtId, amountMinor = amountMinor, dateEpochDay = dateEpochDay, createdAt = System.currentTimeMillis()))
    suspend fun deleteDebtPayment(p: DebtPaymentEntity) = debtDao.deletePayment(p)

    // ---- Goals ----
    suspend fun upsertGoal(goal: GoalEntity): Long {
        val g = if (goal.profileId == 0L) goal.copy(profileId = ledgerId()) else goal
        return if (g.id == 0L) goalDao.insert(g) else { goalDao.update(g); g.id }
    }
    suspend fun deleteGoal(g: GoalEntity) = goalDao.delete(g)
    suspend fun addGoalContribution(goalId: Long, amountMinor: Long, dateEpochDay: Long): Long =
        goalDao.insertContribution(GoalContributionEntity(goalId = goalId, amountMinor = amountMinor, dateEpochDay = dateEpochDay, createdAt = System.currentTimeMillis()))

    // ---- Exchange rates (manual, offline) ----
    suspend fun putRate(code: String, ratePerBaseMicro: Long) =
        rateDao.put(ExchangeRateEntity(code.uppercase(), ratePerBaseMicro, System.currentTimeMillis()))
    suspend fun deleteRate(code: String) = rateDao.delete(code.uppercase())

    suspend fun setAccountCurrency(accountId: Long, code: String) {
        val a = accountDao.getById(accountId) ?: return
        accountDao.update(a.copy(currencyCode = code.uppercase()))
    }

    // ---- Receipts: copied into app-private storage so they survive the source being deleted ----
    fun receiptsDir(context: android.content.Context): java.io.File =
        java.io.File(context.filesDir, "receipts").apply { mkdirs() }

    /** Copies (and downsizes) an image into private storage; returns the stored file name. */
    suspend fun importReceipt(context: android.content.Context, uri: android.net.Uri): String? = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
        runCatching {
            val bitmap = context.contentResolver.openInputStream(uri)?.use { android.graphics.BitmapFactory.decodeStream(it) } ?: return@runCatching null
            val maxSide = 1600f
            val scale = minOf(1f, maxSide / maxOf(bitmap.width, bitmap.height))
            val scaled = if (scale < 1f) android.graphics.Bitmap.createScaledBitmap(bitmap, (bitmap.width * scale).toInt(), (bitmap.height * scale).toInt(), true) else bitmap
            val name = "r_" + System.currentTimeMillis() + ".jpg"
            java.io.File(receiptsDir(context), name).outputStream().use { scaled.compress(android.graphics.Bitmap.CompressFormat.JPEG, 82, it) }
            name
        }.getOrNull()
    }

    fun deleteReceiptFile(context: android.content.Context, name: String) {
        if (name.isNotBlank()) java.io.File(receiptsDir(context), name).delete()
    }

    val budgets: Flow<List<BudgetEntity>> = perLedger { budgetDao.observeAll(it) }

    // ---- Settings ----

    suspend fun setTheme(mode: ThemeMode) {
        settingsDao.put(AppSettingEntity(KEY_THEME, mode.name))
    }

    /** The id of the single ledger row, reusing whatever row already exists on a migrated DB. */
    private suspend fun ledgerId(): Long = pickLedger(profileDao.observeAll().first())?.id ?: LEDGER_PROFILE_ID

    /** Ensures the single ledger row exists, seeding default categories on first run. Idempotent. */
    suspend fun ensureInitialized(currencyCode: String) {
        val existing = pickLedger(profileDao.observeAll().first())
        if (existing != null) {
            if (currencyCode.isNotBlank() && !currencyCode.equals(existing.currencyCode, ignoreCase = true)) {
                profileDao.update(existing.copy(currencyCode = Currencies.fromCode(currencyCode).code))
            }
            defaultAccountId(existing.id)
            settingsDao.put(AppSettingEntity(KEY_USED, "1"))
            return
        }
        val id = profileDao.insert(
            ProfileEntity(
                id = LEDGER_PROFILE_ID,
                name = "Ledger",
                icon = IconCatalog.AV_WALLET.key,
                colorArgb = 0xFF0F5A45L,
                currencyCode = Currencies.fromCode(currencyCode).code,
                createdAt = System.currentTimeMillis(),
            )
        )
        if (id == LEDGER_PROFILE_ID) seedCategories(LEDGER_PROFILE_ID)
        defaultAccountId(LEDGER_PROFILE_ID)
        settingsDao.put(AppSettingEntity(KEY_USED, "1"))
    }

    fun setting(key: String): Flow<String?> = settingsDao.observe(key).map { it?.value }

    suspend fun settingNow(key: String): String? = settingsDao.get(key)?.value

    suspend fun putSetting(key: String, value: String) = settingsDao.put(AppSettingEntity(key, value))

    suspend fun setFormatPrefs(prefs: FormatPrefs) {
        settingsDao.put(AppSettingEntity(KEY_FORMAT, encodeFormat(prefs)))
    }

    suspend fun setCurrency(code: String) {
        val profile = profileDao.getById(ledgerId()) ?: return
        profileDao.update(profile.copy(currencyCode = Currencies.fromCode(code).code))
    }

    private suspend fun seedCategories(profileId: Long) {
        for (row in Seed.DEFAULT_CATEGORIES) {
            categoryDao.insert(
                CategoryEntity(
                    profileId = profileId,
                    name = row.name,
                    type = row.type,
                    icon = row.icon,
                    colorArgb = Seed.colorOf(row.colorHex),
                    isSystem = true,
                )
            )
        }
    }

    // ---- Transactions ----

    suspend fun saveTransaction(
        type: TxType,
        amountMinor: Long,
        dateEpochDay: Long,
        note: String,
        categoryId: Long?,
        accountId: Long? = null,
        receipt: String = "",
    ): Long {
        val profileId = ledgerId()
        val category = resolveCategory(profileId, type, categoryId)
        return transactionDao.insert(
            TransactionEntity(
                profileId = profileId,
                categoryId = category.id,
                type = type,
                amountMinor = amountMinor,
                dateEpochDay = dateEpochDay,
                note = note.trim(),
                createdAt = System.currentTimeMillis(),
                accountId = validAccountId(profileId, accountId),
                receipt = receipt,
                tags = Tags.fromNote(note),
            )
        )
    }

    // ---- Accounts ----

    /** The first active account, creating "Main account" when the ledger has none. */
    private suspend fun defaultAccountId(profileId: Long): Long {
        accountDao.getAll(profileId).firstOrNull { !it.archived }?.let { return it.id }
        val currency = profileDao.getById(profileId)?.currencyCode ?: "USD"
        return accountDao.insert(
            AccountEntity(
                profileId = profileId, name = "Main account", type = AccountType.CASH, colorArgb = DEFAULT_ACCOUNT_COLOR,
                openingBalanceMinor = 0, currencyCode = currency, createdAt = System.currentTimeMillis(),
            ),
        )
    }

    private suspend fun validAccountId(profileId: Long, accountId: Long?): Long {
        if (accountId != null) accountDao.getById(accountId)?.takeIf { it.profileId == profileId }?.let { return it.id }
        return defaultAccountId(profileId)
    }

    suspend fun upsertAccount(id: Long?, name: String, type: AccountType, colorArgb: Long, openingBalanceMinor: Long, currencyCode: String? = null): Long =
        upsertAccount(ledgerId(), id, name, type, colorArgb, openingBalanceMinor, currencyCode)

    private suspend fun upsertAccount(profileId: Long, id: Long?, name: String, type: AccountType, colorArgb: Long, openingBalanceMinor: Long, currencyCode: String?): Long {
        val clean = name.trim().ifEmpty { "Account" }
        val existing = id?.let { accountDao.getById(it) }
        return if (existing != null) {
            accountDao.update(existing.copy(name = clean, type = type, colorArgb = colorArgb or 0xFF000000L, openingBalanceMinor = openingBalanceMinor, currencyCode = currencyCode?.uppercase() ?: existing.currencyCode))
            existing.id
        } else {
            val currency = currencyCode?.uppercase() ?: profileDao.getById(profileId)?.currencyCode ?: "USD"
            val order = accountDao.getAll(profileId).size
            accountDao.insert(
                AccountEntity(
                    profileId = profileId, name = clean, type = type, colorArgb = colorArgb or 0xFF000000L,
                    openingBalanceMinor = openingBalanceMinor, currencyCode = currency, sortOrder = order,
                    createdAt = System.currentTimeMillis(),
                ),
            )
        }
    }

    /** Hides an account; the last active account can't be hidden. Returns false when refused. */
    suspend fun setAccountArchived(id: Long, archived: Boolean): Boolean {
        val acct = accountDao.getById(id) ?: return false
        if (archived && accountDao.getAll(acct.profileId).count { !it.archived } <= 1) return false
        accountDao.update(acct.copy(archived = archived))
        return true
    }

    private suspend fun balances(profileId: Long): Map<Long, Long> = Balances.perAccount(
        accountDao.getAll(profileId),
        transactionDao.observeAll(profileId).first().map { it.transaction },
        transferDao.getAll(profileId),
    )

    private suspend fun accountByName(profileId: Long, name: String, cache: MutableMap<String, Long>): Long {
        val key = name.trim().lowercase()
        if (key.isEmpty()) return defaultAccountId(profileId)
        cache[key]?.let { return it }
        val found = accountDao.getAll(profileId).firstOrNull { it.name.trim().lowercase() == key }?.id
            ?: upsertAccount(profileId, null, name.trim(), AccountType.OTHER, DEFAULT_ACCOUNT_COLOR, 0, null)
        cache[key] = found
        return found
    }

    // ---- Transfers and adjustments ----

    suspend fun addTransfer(fromId: Long, toId: Long, amountMinor: Long, dateEpochDay: Long, note: String, toAmountMinor: Long? = null): Long {
        require(amountMinor > 0 && fromId != toId) { "A transfer needs two different accounts and a positive amount" }
        return transferDao.insert(
            TransferEntity(
                profileId = ledgerId(), kind = TransferKind.TRANSFER, fromAccountId = fromId, toAccountId = toId,
                amountMinor = amountMinor, dateEpochDay = dateEpochDay, note = note.trim(), createdAt = System.currentTimeMillis(),
                toAmountMinor = toAmountMinor,
            ),
        )
    }

    suspend fun updateTransfer(t: TransferEntity) = transferDao.update(t)

    suspend fun deleteTransfer(t: TransferEntity) = transferDao.delete(t)

    suspend fun restoreTransfer(t: TransferEntity): Long = transferDao.insert(t.copy(id = 0))

    /**
     * "Actual balance is X": records a one-sided adjustment so the account matches reality.
     * Adjustments never count as income or spending. Returns the signed difference.
     */
    suspend fun reconcile(accountId: Long, actualMinor: Long, dateEpochDay: Long): Long {
        val profileId = ledgerId()
        val current = balances(profileId)[accountId] ?: 0L
        val diff = Balances.adjustmentFor(current, actualMinor)
        if (diff == 0L) return 0L
        transferDao.insert(
            TransferEntity(
                profileId = profileId, kind = TransferKind.ADJUSTMENT,
                fromAccountId = if (diff < 0) accountId else null,
                toAccountId = if (diff > 0) accountId else null,
                amountMinor = kotlin.math.abs(diff), dateEpochDay = dateEpochDay,
                note = "Balance adjustment", createdAt = System.currentTimeMillis(),
            ),
        )
        return diff
    }

    /**
     * Turns an expense such as "cash withdraw" into a transfer between two accounts, keeping the
     * same amount, date and note. Only ever runs on an explicit per-item confirmation.
     */
    suspend fun convertToTransfer(txId: Long, fromId: Long, toId: Long): Boolean {
        val tx = transactionDao.getById(txId) ?: return false
        if (fromId == toId) return false
        db.withTransaction {
            transferDao.insert(
                TransferEntity(
                    profileId = tx.profileId, kind = TransferKind.TRANSFER, fromAccountId = fromId, toAccountId = toId,
                    amountMinor = tx.amountMinor, dateEpochDay = tx.dateEpochDay, note = tx.note, createdAt = tx.createdAt,
                ),
            )
            transactionDao.delete(tx)
        }
        return true
    }

    // ---- Recurring ----

    /** Rules built by the UI carry no ledger id (0); it is filled in here. */
    suspend fun upsertRecurring(rule: RecurringRuleEntity): Long {
        val r = if (rule.profileId == 0L) rule.copy(profileId = ledgerId()) else rule
        return if (r.id == 0L) recurringDao.insert(r) else { recurringDao.update(r); r.id }
    }

    suspend fun deleteRecurring(rule: RecurringRuleEntity) = recurringDao.delete(rule)

    /**
     * Posts every occurrence that is due up to [todayEpochDay] and advances each rule. Safe to run
     * repeatedly (app start and the daily worker): an occurrence is posted once because the rule's
     * next due date moves past it in the same transaction.
     */
    suspend fun postDueRecurring(todayEpochDay: Long = java.time.LocalDate.now().toEpochDay()): Int {
        var posted = 0
        db.withTransaction {
            for (rule in recurringDao.due(todayEpochDay)) {
                var next = rule.nextDueEpochDay
                var guard = 0
                while (next <= todayEpochDay && (rule.endEpochDay == null || next <= rule.endEpochDay) && guard < 400) {
                    transactionDao.insert(
                        TransactionEntity(
                            profileId = rule.profileId, categoryId = rule.categoryId, type = rule.type, amountMinor = rule.amountMinor,
                            dateEpochDay = next, note = rule.note, createdAt = System.currentTimeMillis(), accountId = rule.accountId,
                        ),
                    )
                    posted++
                    guard++
                    next = Recurrence.next(rule.startEpochDay, next, rule.frequency)
                }
                val ended = rule.endEpochDay != null && next > rule.endEpochDay
                recurringDao.update(rule.copy(nextDueEpochDay = next, active = rule.active && !ended))
            }
        }
        return posted
    }

    suspend fun updateTransaction(tx: TransactionEntity) {
        transactionDao.update(tx.copy(tags = Tags.fromNote(tx.note)))
    }

    suspend fun deleteTransaction(id: Long) {
        val tx = transactionDao.getById(id) ?: return
        transactionDao.delete(tx)
    }

    /** Re-inserts a transaction (used by delete-undo). Places a fresh row with same data. */
    suspend fun insertTransactionRaw(tx: TransactionEntity): Long {
        val cat = categoryDao.getById(tx.categoryId) ?: return -1
        if (cat.profileId != tx.profileId) return -1
        return transactionDao.insert(tx.copy(id = 0))
    }

    private suspend fun resolveCategory(profileId: Long, type: TxType, categoryId: Long?): CategoryEntity {
        if (categoryId != null && categoryId > 0) {
            val cat = categoryDao.getById(categoryId)
            if (cat != null && cat.profileId == profileId && cat.type == type && !cat.archived) return cat
        }
        val byType = categoryDao.getByType(profileId, type)
        val other = byType.firstOrNull { it.name.equals("Other", ignoreCase = true) }
        if (other != null) return other
        if (byType.isNotEmpty()) return byType.first()
        val created = CategoryEntity(
            profileId = profileId,
            name = "Other",
            type = type,
            icon = IconCatalog.OTHER.key,
            colorArgb = if (type == TxType.EXPENSE) 0xFF475569L else 0xFF14B8A6L,
            isSystem = true,
        )
        val id = categoryDao.insert(created)
        return created.copy(id = id)
    }

    // ---- Categories ----

    suspend fun upsertCategory(
        id: Long?,
        name: String,
        type: TxType,
        icon: String,
        colorArgb: Long,
        isSystem: Boolean,
    ): Long {
        val profileId = ledgerId()
        val clean = name.trim()
        val safeIcon = IconCatalog.byKey(icon).key
        if (id != null && id > 0) {
            val existing = categoryDao.getById(id) ?: return -1
            categoryDao.update(existing.copy(name = clean.ifBlank { existing.name }, icon = safeIcon, colorArgb = colorArgb))
            return id
        }
        var finalName = clean.ifBlank { "Unnamed" }
        var suffix = 2
        while (categoryDao.countByName(profileId, finalName, type) > 0) {
            finalName = "${clean.ifBlank { "Unnamed" }} ($suffix)"
            suffix++
        }
        return categoryDao.insert(
            CategoryEntity(
                profileId = profileId,
                name = finalName,
                type = type,
                icon = safeIcon,
                colorArgb = colorArgb,
                isSystem = isSystem,
            )
        )
    }

    /**
     * Moves every transaction from [fromId] into [intoId] (same type only) and hides [fromId].
     * Amounts and dates are untouched; only the category reference changes.
     */
    suspend fun mergeCategory(fromId: Long, intoId: Long): Int {
        val from = categoryDao.getById(fromId) ?: return 0
        val into = categoryDao.getById(intoId) ?: return 0
        if (from.id == into.id || from.type != into.type) return 0
        var moved = 0
        db.withTransaction {
            val sql = db.openHelper.writableDatabase
            sql.query("SELECT COUNT(*) FROM transactions WHERE categoryId = ?", arrayOf<Any>(fromId)).use { c -> if (c.moveToFirst()) moved = c.getInt(0) }
            sql.execSQL("UPDATE transactions SET categoryId = ? WHERE categoryId = ?", arrayOf<Any>(intoId, fromId))
            budgetDao.deleteForCategory(from.profileId, fromId)
            categoryDao.setArchived(fromId, true)
        }
        return moved
    }

    suspend fun setCategoryArchived(id: Long, archived: Boolean) {
        val cat = categoryDao.getById(id) ?: return
        categoryDao.setArchived(id, archived)
        if (archived) budgetDao.deleteForCategory(cat.profileId, id)
    }

    // ---- Budgets ----

    suspend fun upsertBudget(categoryId: Long, amountMinor: Long): Long {
        require(amountMinor > 0) { "Budget amount must be positive" }
        val profileId = ledgerId()
        val existing = budgetDao.getForCategory(profileId, categoryId)
        val entity = BudgetEntity(
            id = existing?.id ?: 0,
            profileId = profileId,
            categoryId = categoryId,
            amountMinor = amountMinor,
            period = BudgetPeriod.MONTHLY,
            createdAt = existing?.createdAt ?: System.currentTimeMillis(),
        )
        return if (existing != null) {
            budgetDao.update(entity)
            entity.id
        } else {
            budgetDao.insert(entity)
        }
    }

    suspend fun upsertOverallBudget(amountMinor: Long): Long {
        require(amountMinor > 0) { "Budget amount must be positive" }
        val profileId = ledgerId()
        val existing = budgetDao.getOverall(profileId)
        val entity = BudgetEntity(
            id = existing?.id ?: 0,
            profileId = profileId,
            categoryId = null,
            amountMinor = amountMinor,
            period = BudgetPeriod.MONTHLY,
            createdAt = existing?.createdAt ?: System.currentTimeMillis(),
        )
        return if (existing != null) {
            budgetDao.update(entity)
            entity.id
        } else {
            budgetDao.insert(entity)
        }
    }

    suspend fun deleteOverallBudget() = budgetDao.deleteOverall(ledgerId())

    suspend fun deleteBudget(budgetId: Long) {
        val entity = budgetDao.getById(budgetId) ?: return
        budgetDao.delete(entity)
    }

    // ---- Export / Import ----

    suspend fun exportAll(): String {
        val id = ledgerId()
        val ledger = profileDao.getById(id) ?: return "{}"
        val bundle = listOf(
            ExportProfile(
                profile = ledger,
                categories = categoryDao.observeAll(id).first(),
                transactions = transactionDao.observeAll(id).first().map { it.transaction },
                budgets = budgetDao.observeAll(id).first(),
                accounts = accountDao.getAll(id),
                transfers = transferDao.getAll(id),
            )
        )
        return BackupCodec.encode(bundle)
    }

    suspend fun importJson(raw: String): ImportReport = try {
        db.withTransaction { applyImport(BackupCodec.parse(raw)) }
    } catch (e: Exception) {
        ImportReport(0, 0, 0, 0, listOf("This file isn't a Ledgerly backup, or it's damaged. Nothing was imported."))
    }

    /** Builds an .xlsx spreadsheet of every transaction in the ledger, matching the MoneyManager layout. */
    suspend fun exportXlsx(): ByteArray {
        val profileId = ledgerId()
        val profile = profileDao.getById(profileId) ?: return ByteArray(0)
        val categories = categoryDao.observeAll(profileId).first().associateBy { it.id }
        val transactions = transactionDao.observeAll(profileId).first()
        val accountNames = accountDao.getAll(profileId).associate { it.id to it.name }
        val rows = transactions.map { twc ->
            XlsxRow(
                category = twc.category?.name ?: "Other",
                note = twc.transaction.note,
                amountMinor = twc.transaction.amountMinor,
                currencyCode = profile.currencyCode,
                type = twc.transaction.type,
                dateEpochDay = twc.transaction.dateEpochDay,
                account = accountNames[twc.transaction.accountId].orEmpty(),
            )
        }
        return XlsxCodec.encode(rows)
    }

    /** Imports an .xlsx spreadsheet into the ledger, reusing matching categories and creating new ones. */
    suspend fun importXlsx(bytes: ByteArray): ImportReport {
        val profileId = ledgerId()
        val parsed = try {
            XlsxCodec.parse(bytes)
        } catch (e: Exception) {
            return ImportReport(0, 0, 0, 0, listOf("This spreadsheet couldn't be read. Export it again from Money Manager as .xlsx and retry."))
        }
        var addedCategories = 0
        var addedTransactions = 0
        var skippedDuplicates = 0

        val accountCache = mutableMapOf<String, Long>()
        // All or nothing: a failure partway through must not leave half a spreadsheet in the ledger.
        if (parsed.rows.isNotEmpty()) db.withTransaction {
            val dedup = ImportDedup(
                transactionDao.observeAll(profileId).first().map {
                    ImportDedup.key(it.transaction.type, it.transaction.amountMinor, it.transaction.dateEpochDay, it.transaction.note)
                }
            )
            val existing = categoryDao.getActive(profileId)
            val idByKey = mutableMapOf<String, Long>()
            val profileCurrency = profileDao.getById(profileId)?.currencyCode

            for (r in parsed.rows) {
                if (dedup.claim(ImportDedup.key(r.type, r.amountMinor, r.dateEpochDay, r.note))) {
                    skippedDuplicates++
                    continue
                }
                val key = r.type.name + "|" + r.categoryName
                val categoryId = existing.firstOrNull {
                    it.type == r.type && it.name.equals(r.categoryName, ignoreCase = true)
                }?.id ?: idByKey[key] ?: run {
                    val newId = categoryDao.insert(
                        CategoryEntity(
                            profileId = profileId,
                            name = r.categoryName,
                            type = r.type,
                            icon = if (r.type == TxType.EXPENSE) IconCatalog.OTHER.key else IconCatalog.SALARY.key,
                            colorArgb = Palette.CATEGORY_COLORS[(r.categoryName.hashCode() and 0x7fffffff) % Palette.CATEGORY_COLORS.size],
                            isSystem = false,
                        )
                    )
                    if (newId != 0L) {
                        idByKey[key] = newId
                        addedCategories++
                    }
                    newId
                }
                if (categoryId <= 0L) continue
                transactionDao.insert(
                    TransactionEntity(
                        profileId = profileId,
                        categoryId = categoryId,
                        type = r.type,
                        amountMinor = r.amountMinor,
                        dateEpochDay = r.dateEpochDay,
                        note = r.note,
                        createdAt = System.currentTimeMillis(),
                        accountId = accountByName(profileId, r.accountName, accountCache),
                    )
                )
                addedTransactions++
            }

            if (profileCurrency != null) {
                for (r in parsed.rows) {
                    val code = Currencies.fromCode(r.currencyCode).code
                    if (!code.equals(profileCurrency, ignoreCase = true)) {
                        parsed.warnings += "Row ${r.rowNumber}: currency '$code' differs from profile currency; amounts added as-is."
                    }
                }
            }
        } else {
            parsed.warnings += "No importable rows found in the spreadsheet."
        }
        if (skippedDuplicates > 0) {
            parsed.warnings += if (skippedDuplicates == 1) "1 row was already in Ledgerly and was skipped."
            else "$skippedDuplicates rows were already in Ledgerly and were skipped."
        }

        return ImportReport(
            importedProfiles = if (addedTransactions > 0) 1 else 0,
            addedCategories = addedCategories,
            addedTransactions = addedTransactions,
            addedBudgets = 0,
            warnings = parsed.warnings,
        )
    }

    /**
     * Imports rows from a mapped CSV / bank statement into the ledger. Rows with no account name
     * go to [targetAccountId]; rows with no category go to "Other" for their type. All or nothing,
     * and rows already in the ledger (same type, amount, day and note) are skipped, so importing
     * the same statement twice adds nothing.
     */
    suspend fun importCsv(mapped: com.ledgerly.app.data.export.CsvImport.MappedCsv, targetAccountId: Long?): CsvImportReport {
        val profileId = ledgerId()
        var added = 0
        var duplicates = 0
        var addedCategories = 0
        try {
            if (mapped.rows.isNotEmpty()) db.withTransaction {
                val dedup = ImportDedup(
                    transactionDao.observeAll(profileId).first().map {
                        ImportDedup.key(it.transaction.type, it.transaction.amountMinor, it.transaction.dateEpochDay, it.transaction.note)
                    }
                )
                val target = validAccountId(profileId, targetAccountId)
                val existing = categoryDao.getActive(profileId)
                val idByKey = mutableMapOf<String, Long>()
                val accountCache = mutableMapOf<String, Long>()
                val now = System.currentTimeMillis()
                for (r in mapped.rows) {
                    if (dedup.claim(ImportDedup.key(r.type, r.amountMinor, r.dateEpochDay, r.note))) {
                        duplicates++
                        continue
                    }
                    val name = r.categoryName.ifBlank { "Other" }
                    val key = r.type.name + "|" + name.lowercase()
                    val categoryId = idByKey[key]
                        ?: existing.firstOrNull { it.type == r.type && it.name.equals(name, ignoreCase = true) }?.id
                        ?: categoryDao.insert(
                            CategoryEntity(
                                profileId = profileId,
                                name = name,
                                type = r.type,
                                icon = if (r.type == TxType.EXPENSE) IconCatalog.OTHER.key else IconCatalog.SALARY.key,
                                colorArgb = Palette.CATEGORY_COLORS[(name.hashCode() and 0x7fffffff) % Palette.CATEGORY_COLORS.size],
                                isSystem = false,
                            )
                        ).also { if (it > 0) addedCategories++ }
                    if (categoryId <= 0L) continue
                    idByKey[key] = categoryId
                    transactionDao.insert(
                        TransactionEntity(
                            profileId = profileId,
                            categoryId = categoryId,
                            type = r.type,
                            amountMinor = r.amountMinor,
                            dateEpochDay = r.dateEpochDay,
                            note = r.note,
                            createdAt = now,
                            accountId = if (r.accountName.isBlank()) target else accountByName(profileId, r.accountName, accountCache),
                        )
                    )
                    added++
                }
            }
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            return CsvImportReport(0, 0, mapped.skipped, 0, listOf("Something went wrong while importing, so nothing was added. Try again."))
        }
        return CsvImportReport(added, duplicates, mapped.skipped, addedCategories, mapped.warnings)
    }

    private suspend fun applyImport(backup: ParsedBackup): ImportReport {
        ensureInitialized("") // guarantee the single ledger row exists
        val ledgerId = ledgerId()
        var addedCategories = 0
        var addedTransactions = 0
        var addedBudgets = 0

        if (backup.profiles.size > 1) {
            backup.warnings += "This backup contains ${backup.profiles.size} profiles, but Ledgerly now keeps a single ledger. Only the first profile was imported."
        }
        val profile = backup.profiles.firstOrNull()
            ?: return ImportReport(0, 0, 0, 0, backup.warnings)

        val idByKey = mutableMapOf<String, Long>()
        // Existing categories are matched by type + name so an import never duplicates them.
        for (existing in categoryDao.observeAll(ledgerId).first()) {
            idByKey.putIfAbsent(BackupCodec.categoryKey(existing.type, existing.name), existing.id)
        }
        for (c in profile.categories) {
            val key = BackupCodec.categoryKey(c.type, c.name)
            if (idByKey.containsKey(key)) continue
            val newId = categoryDao.insert(toEntity(ledgerId, c))
            if (newId > 0L) {
                idByKey[key] = newId
                addedCategories++
            }
        }

        val accountCache = mutableMapOf<String, Long>()
        for (a in profile.accounts) {
            val key = a.name.trim().lowercase()
            val existing = accountDao.getAll(ledgerId).firstOrNull { it.name.trim().lowercase() == key }
            accountCache[key] = existing?.id ?: accountDao.insert(
                AccountEntity(
                    profileId = ledgerId, name = a.name.trim(), type = a.type, colorArgb = a.colorArgb or 0xFF000000L,
                    openingBalanceMinor = a.openingBalanceMinor, currencyCode = a.currencyCode, archived = a.archived,
                    createdAt = System.currentTimeMillis(),
                ),
            )
        }

        for (t in profile.transactions) {
            val catId = idByKey[t.categoryKey]
                ?: resolveImportCategory(ledgerId, t.type, idByKey)
                ?: continue
            transactionDao.insert(
                TransactionEntity(
                    profileId = ledgerId,
                    categoryId = catId,
                    type = t.type,
                    amountMinor = t.amountMinor,
                    dateEpochDay = t.dateEpochDay,
                    note = t.note,
                    createdAt = t.createdAt,
                    accountId = accountByName(ledgerId, t.accountName, accountCache),
                )
            )
            addedTransactions++
        }

        for (t in profile.transfers) {
            transferDao.insert(
                TransferEntity(
                    profileId = ledgerId, kind = t.kind,
                    fromAccountId = t.fromAccount?.let { accountByName(ledgerId, it, accountCache) },
                    toAccountId = t.toAccount?.let { accountByName(ledgerId, it, accountCache) },
                    amountMinor = t.amountMinor, dateEpochDay = t.dateEpochDay, note = t.note, createdAt = t.createdAt,
                    toAmountMinor = t.toAmountMinor,
                ),
            )
        }

        for (b in profile.budgets) {
            if (b.amountMinor <= 0) continue
            if (b.categoryKey.equals(BackupCodec.OVERALL_KEY, ignoreCase = true)) {
                upsertOverallBudget(b.amountMinor)
            } else {
                val categoryId = idByKey[b.categoryKey] ?: continue
                upsertBudget(categoryId, b.amountMinor)
            }
            addedBudgets++
        }
        return ImportReport(
            importedProfiles = 1,
            addedCategories = addedCategories,
            addedTransactions = addedTransactions,
            addedBudgets = addedBudgets,
            warnings = backup.warnings,
        )
    }

    private suspend fun resolveImportCategory(
        profileId: Long,
        type: TxType,
        idByKey: MutableMap<String, Long>,
    ): Long? {
        val otherKey = BackupCodec.categoryKey(type, "Other")
        idByKey[otherKey]?.let { return it }
        val newId = categoryDao.insert(
            CategoryEntity(
                profileId = profileId,
                name = "Other",
                type = type,
                icon = IconCatalog.OTHER.key,
                colorArgb = if (type == TxType.EXPENSE) 0xFF475569L else 0xFF14B8A6L,
                isSystem = true,
            )
        )
        if (newId != 0L) idByKey[otherKey] = newId
        return newId
    }

    private fun toEntity(profileId: Long, c: ParsedCategory): CategoryEntity =
        CategoryEntity(
            profileId = profileId,
            name = c.name,
            type = c.type,
            icon = c.icon,
            colorArgb = c.colorArgb,
            isSystem = c.isSystem,
            archived = c.archived,
        )

    /** Deletes every row in dependency order (transactions reference categories with RESTRICT). */
    suspend fun wipeAll() {
        db.withTransaction {
            val sql = db.openHelper.writableDatabase
            sql.execSQL("DELETE FROM recurring_rules")
            sql.execSQL("DELETE FROM debt_payments")
            sql.execSQL("DELETE FROM debts")
            sql.execSQL("DELETE FROM goal_contributions")
            sql.execSQL("DELETE FROM goals")
            sql.execSQL("DELETE FROM exchange_rates")
            sql.execSQL("DELETE FROM transfers")
            sql.execSQL("DELETE FROM transactions")
            sql.execSQL("DELETE FROM budgets")
            sql.execSQL("DELETE FROM categories")
            sql.execSQL("DELETE FROM accounts")
            sql.execSQL("DELETE FROM profiles")
        }
        settingsDao.put(AppSettingEntity(KEY_USED, ""))
    }
}