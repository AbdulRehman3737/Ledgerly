package com.ledgerly.app.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.ledgerly.app.data.db.AccountEntity
import com.ledgerly.app.data.db.AccountType
import com.ledgerly.app.data.db.BudgetEntity
import com.ledgerly.app.data.db.RecurringRuleEntity
import com.ledgerly.app.data.db.TransferEntity
import com.ledgerly.app.domain.stats.Balances
import com.ledgerly.app.domain.stats.Fx
import com.ledgerly.app.data.db.DebtEntity
import com.ledgerly.app.data.db.DebtPaymentEntity
import com.ledgerly.app.data.db.GoalEntity
import com.ledgerly.app.data.db.GoalContributionEntity
import com.ledgerly.app.data.db.CategoryEntity
import com.ledgerly.app.data.db.ProfileEntity
import com.ledgerly.app.data.db.TransactionEntity
import com.ledgerly.app.data.db.TransactionWithCategory
import com.ledgerly.app.data.repository.ImportReport
import com.ledgerly.app.data.repository.LedgerRepository
import com.ledgerly.app.domain.money.Currencies
import com.ledgerly.app.domain.money.CurrencyInfo
import com.ledgerly.app.domain.money.FormatPrefs
import com.ledgerly.app.domain.model.ThemeMode
import com.ledgerly.app.domain.model.TxType
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * Single shared ViewModel exposing the app's local state and all user actions.
 * Everything is powered by Room flows — data persists immediately and survives restarts.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class LedgerViewModel(app: Application) : AndroidViewModel(app) {

    private val repo = (app as com.ledgerly.app.LedgerlyApp).container.repository

    val profiles: StateFlow<List<ProfileEntity>> = repo.profiles
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val currentProfile: StateFlow<ProfileEntity?> = repo.profiles
        .map { it.firstOrNull { p -> p.id == LedgerRepository.LEDGER_PROFILE_ID } ?: it.firstOrNull() }
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    val themeMode: StateFlow<ThemeMode> = repo.themeMode
        .stateIn(viewModelScope, SharingStarted.Eagerly, ThemeMode.SYSTEM)

    val usedBefore: StateFlow<Boolean> = repo.usedBefore
        .stateIn(viewModelScope, SharingStarted.Eagerly, false)

    val transactions: StateFlow<List<TransactionWithCategory>> = currentProfile
        .flatMapLatest { p -> if (p == null) flowOf(emptyList()) else repo.transactionsFor(p.id) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val categoriesActive: StateFlow<List<CategoryEntity>> = currentProfile
        .flatMapLatest { p -> if (p == null) flowOf(emptyList()) else repo.categoriesActive(p.id) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val categoriesAll: StateFlow<List<CategoryEntity>> = currentProfile
        .flatMapLatest { p -> if (p == null) flowOf(emptyList()) else repo.categoriesAll(p.id) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val accounts: StateFlow<List<AccountEntity>> = currentProfile
        .flatMapLatest { p -> if (p == null) flowOf(emptyList()) else repo.accountsFor(p.id) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val transfers: StateFlow<List<TransferEntity>> = currentProfile
        .flatMapLatest { p -> if (p == null) flowOf(emptyList()) else repo.transfersFor(p.id) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val recurring: StateFlow<List<RecurringRuleEntity>> = currentProfile
        .flatMapLatest { p -> if (p == null) flowOf(emptyList()) else repo.recurringFor(p.id) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    /** Live balance per account id, in that account's own currency. */
    val balances: StateFlow<Map<Long, Long>> = combine(accounts, transactions, transfers) { a, t, tr ->
        Balances.perAccount(a, t.map { it.transaction }, tr)
    }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyMap())

    /** Manual exchange rates: code -> micro-units of the base currency per 1 unit. */
    val rates: StateFlow<Map<String, Long>> = repo.rates.map { list -> list.associate { it.code to it.ratePerBaseMicro } }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyMap())

    private val accountCurrency: StateFlow<Map<Long, String>> = accounts.map { list -> list.associate { it.id to it.currencyCode } }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyMap())

    /** Converts an amount recorded in [accountId]'s currency into the ledger's base currency. */
    fun toBase(amountMinor: Long, accountId: Long): Long {
        val base = currentProfile.value?.currencyCode ?: return amountMinor
        val code = accountCurrency.value[accountId] ?: return amountMinor
        return Fx.toBase(amountMinor, code, base, rates.value)
    }

    /**
     * Transactions with amounts converted to the base currency, for every total, chart and budget.
     * With a single currency (the default) this is identical to [transactions].
     */
    val statsTransactions: StateFlow<List<TransactionWithCategory>> = combine(transactions, accountCurrency, rates, currentProfile) { t, cur, r, p ->
        val base = p?.currencyCode
        if (base == null || cur.values.all { it.equals(base, ignoreCase = true) }) t
        else t.map { tx ->
            val code = cur[tx.transaction.accountId] ?: base
            if (code.equals(base, ignoreCase = true)) tx
            else tx.copy(transaction = tx.transaction.copy(amountMinor = Fx.toBase(tx.transaction.amountMinor, code, base, r)))
        }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    /** Sum of visible account balances, converted to the base currency. */
    val netWorth: StateFlow<Long> = combine(accounts, balances, rates, currentProfile) { a, b, r, p ->
        val base = p?.currencyCode ?: "USD"
        a.filter { !it.archived }.sumOf { Fx.toBase(b[it.id] ?: 0L, it.currencyCode, base, r) }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, 0L)

    val debts: StateFlow<List<DebtEntity>> = currentProfile
        .flatMapLatest { p -> if (p == null) flowOf(emptyList()) else repo.debtsFor(p.id) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    val debtPayments: StateFlow<List<DebtPaymentEntity>> = repo.debtPayments.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    val goals: StateFlow<List<GoalEntity>> = currentProfile
        .flatMapLatest { p -> if (p == null) flowOf(emptyList()) else repo.goalsFor(p.id) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    val goalContributions: StateFlow<List<GoalContributionEntity>> = repo.goalContributions.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    fun upsertDebt(d: DebtEntity) = viewModelScope.launch {
        val pid = currentProfile.value?.id ?: return@launch
        repo.upsertDebt(if (d.profileId == 0L) d.copy(profileId = pid) else d)
    }
    fun deleteDebt(d: DebtEntity) = viewModelScope.launch { repo.deleteDebt(d) }
    fun addDebtPayment(debtId: Long, amountMinor: Long) = viewModelScope.launch { repo.addDebtPayment(debtId, amountMinor, java.time.LocalDate.now().toEpochDay()) }
    fun deleteDebtPayment(p: DebtPaymentEntity) = viewModelScope.launch { repo.deleteDebtPayment(p) }

    fun upsertGoal(g: GoalEntity) = viewModelScope.launch {
        val pid = currentProfile.value?.id ?: return@launch
        repo.upsertGoal(if (g.profileId == 0L) g.copy(profileId = pid) else g)
    }
    fun deleteGoal(g: GoalEntity) = viewModelScope.launch { repo.deleteGoal(g) }
    fun addGoalContribution(goalId: Long, amountMinor: Long) = viewModelScope.launch { repo.addGoalContribution(goalId, amountMinor, java.time.LocalDate.now().toEpochDay()) }

    fun putRate(code: String, micro: Long) = viewModelScope.launch { repo.putRate(code, micro) }
    fun deleteRate(code: String) = viewModelScope.launch { repo.deleteRate(code) }
    fun setAccountCurrency(accountId: Long, code: String) = viewModelScope.launch { repo.setAccountCurrency(accountId, code) }

    suspend fun importReceipt(uri: android.net.Uri): String? = repo.importReceipt(getApplication(), uri)
    fun receiptFile(name: String): java.io.File = java.io.File(repo.receiptsDir(getApplication()), name)
    fun deleteReceiptFile(name: String) = repo.deleteReceiptFile(getApplication(), name)

    val appLock: StateFlow<Boolean> = repo.setting(LedgerRepository.KEY_APP_LOCK).map { it == "1" }
        .stateIn(viewModelScope, SharingStarted.Eagerly, false)
    val secureScreen: StateFlow<Boolean> = repo.setting(LedgerRepository.KEY_SECURE_SCREEN).map { it == "1" }
        .stateIn(viewModelScope, SharingStarted.Eagerly, false)
    val backupFolder: StateFlow<String?> = repo.setting(LedgerRepository.KEY_BACKUP_URI).map { it?.ifBlank { null } }
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)
    val lastBackupAt: StateFlow<Long?> = repo.setting(LedgerRepository.KEY_LAST_BACKUP).map { it?.toLongOrNull() }
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    val reminderTime: StateFlow<String?> = repo.setting(com.ledgerly.app.data.work.Notifier.KEY_REMINDER_TIME).map { it?.ifBlank { null } }
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)
    val budgetAlerts: StateFlow<Boolean> = repo.setting(com.ledgerly.app.data.work.Notifier.KEY_BUDGET_ALERTS).map { it == "1" }
        .stateIn(viewModelScope, SharingStarted.Eagerly, false)

    fun setReminderTime(time: String?) = viewModelScope.launch {
        repo.putSetting(com.ledgerly.app.data.work.Notifier.KEY_REMINDER_TIME, time.orEmpty())
        com.ledgerly.app.data.work.Notifier.scheduleReminder(getApplication(), time)
    }

    fun setBudgetAlerts(on: Boolean) = viewModelScope.launch {
        repo.putSetting(com.ledgerly.app.data.work.Notifier.KEY_BUDGET_ALERTS, if (on) "1" else "0")
        if (on) com.ledgerly.app.data.work.Notifier.checkBudgets(getApplication(), repo)
    }

    /** Set by the launcher shortcut, widget or reminder; the app root opens the Add sheet once. */
    val pendingAdd = kotlinx.coroutines.flow.MutableStateFlow(false)
    /** Set when a Pro-only widget is tapped; the app root opens the Pro page once. */
    val pendingPro = kotlinx.coroutines.flow.MutableStateFlow(false)

    fun setAppLock(on: Boolean) = viewModelScope.launch { repo.putSetting(LedgerRepository.KEY_APP_LOCK, if (on) "1" else "0") }
    fun setSecureScreen(on: Boolean) = viewModelScope.launch { repo.putSetting(LedgerRepository.KEY_SECURE_SCREEN, if (on) "1" else "0") }
    fun setBackupFolder(uri: String?) = viewModelScope.launch { repo.putSetting(LedgerRepository.KEY_BACKUP_URI, uri.orEmpty()) }

    init {
        // Post any recurring entries that came due while the app was closed.
        viewModelScope.launch { repo.postDueRecurring() }
    }

    val budgets: StateFlow<List<BudgetEntity>> = currentProfile
        .flatMapLatest { p -> if (p == null) flowOf(emptyList()) else repo.budgetsFor(p.id) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val formatPrefs: StateFlow<FormatPrefs> = repo.formatPrefs
        .stateIn(viewModelScope, SharingStarted.Eagerly, FormatPrefs())

    /** The resolved display currency; recomputed whenever the code or format preferences change. */
    val currencyState: StateFlow<CurrencyInfo> = combine(currentProfile, formatPrefs) { p, prefs ->
        Currencies.resolve(p?.currencyCode, prefs)
    }.stateIn(viewModelScope, SharingStarted.Eagerly, Currencies.resolve(null))

    fun currency(): CurrencyInfo = currencyState.value

    fun setFormatPrefs(prefs: FormatPrefs) = viewModelScope.launch { repo.setFormatPrefs(prefs) }

    // ---- Settings ----

    fun setTheme(mode: ThemeMode) = viewModelScope.launch { repo.setTheme(mode) }

    fun ensureInitialized(currencyCode: String) =
        viewModelScope.launch { repo.ensureInitialized(currencyCode) }

    fun setCurrency(code: String) = viewModelScope.launch { repo.setCurrency(code) }

    // ---- Transactions ----

    fun addTransaction(type: TxType, amountMinor: Long, dateEpochDay: Long, note: String, categoryId: Long?, accountId: Long? = null, receipt: String = "") {
        val profile = currentProfile.value ?: return
        viewModelScope.launch {
            repo.saveTransaction(profile.id, type, amountMinor, dateEpochDay, note, categoryId, accountId, receipt)
            if (type == TxType.EXPENSE) com.ledgerly.app.data.work.Notifier.checkBudgets(getApplication(), repo)
            com.ledgerly.app.widget.LedgerWidgets.refresh(getApplication())
        }
    }

    // ---- Accounts, transfers, adjustments ----

    fun upsertAccount(id: Long?, name: String, type: AccountType, colorArgb: Long, openingBalanceMinor: Long, currencyCode: String? = null) {
        val profile = currentProfile.value ?: return
        viewModelScope.launch { repo.upsertAccount(profile.id, id, name, type, colorArgb, openingBalanceMinor, currencyCode) }
    }

    suspend fun setAccountArchived(id: Long, archived: Boolean): Boolean = repo.setAccountArchived(id, archived)

    fun addTransfer(fromId: Long, toId: Long, amountMinor: Long, dateEpochDay: Long, note: String, toAmountMinor: Long? = null) {
        val profile = currentProfile.value ?: return
        viewModelScope.launch { repo.addTransfer(profile.id, fromId, toId, amountMinor, dateEpochDay, note, toAmountMinor) }
    }

    fun updateTransfer(t: TransferEntity) = viewModelScope.launch { repo.updateTransfer(t) }

    fun deleteTransfer(t: TransferEntity) = viewModelScope.launch { repo.deleteTransfer(t) }

    fun restoreTransfer(t: TransferEntity) = viewModelScope.launch { repo.restoreTransfer(t) }

    suspend fun reconcile(accountId: Long, actualMinor: Long): Long {
        val profile = currentProfile.value ?: return 0
        return repo.reconcile(profile.id, accountId, actualMinor, java.time.LocalDate.now().toEpochDay())
    }

    suspend fun convertToTransfer(txId: Long, fromId: Long, toId: Long): Boolean = repo.convertToTransfer(txId, fromId, toId)

    // ---- Recurring ----

    fun upsertRecurring(rule: RecurringRuleEntity) = viewModelScope.launch {
        val profileId = currentProfile.value?.id ?: return@launch
        repo.upsertRecurring(if (rule.profileId == 0L) rule.copy(profileId = profileId) else rule)
        repo.postDueRecurring()
    }

    fun deleteRecurring(rule: RecurringRuleEntity) = viewModelScope.launch { repo.deleteRecurring(rule) }

    fun updateTransaction(tx: TransactionEntity) = viewModelScope.launch { repo.updateTransaction(tx) }

    fun deleteTransaction(id: Long) = viewModelScope.launch { repo.deleteTransaction(id) }

    fun restoreTransaction(tx: TransactionEntity) = viewModelScope.launch { repo.insertTransactionRaw(tx) }

    // ---- Categories ----

    fun upsertCategory(id: Long?, name: String, type: TxType, icon: String, colorArgb: Long) {
        val profile = currentProfile.value ?: return
        viewModelScope.launch { repo.upsertCategory(profile.id, id, name, type, icon, colorArgb, isSystem = false) }
    }

    suspend fun mergeCategory(fromId: Long, intoId: Long): Int = repo.mergeCategory(fromId, intoId)

    fun setCategoryArchived(id: Long, archived: Boolean) =
        viewModelScope.launch { repo.setCategoryArchived(id, archived) }

    // ---- Budgets ----

    fun upsertBudget(categoryId: Long, amountMinor: Long) {
        val profile = currentProfile.value ?: return
        viewModelScope.launch { repo.upsertBudget(profile.id, categoryId, amountMinor) }
    }

    fun upsertOverallBudget(amountMinor: Long) {
        val profile = currentProfile.value ?: return
        viewModelScope.launch { repo.upsertOverallBudget(profile.id, amountMinor) }
    }

    fun deleteOverallBudget() {
        val profile = currentProfile.value ?: return
        viewModelScope.launch { repo.deleteOverallBudget(profile.id) }
    }

    fun deleteBudget(budgetId: Long) = viewModelScope.launch { repo.deleteBudget(budgetId) }


    // ---- Ledgerly Pro ----

    private val billing = (app as com.ledgerly.app.LedgerlyApp).container.billing

    /** Unlocked by the one-time "ledgerly_pro" purchase (or the debug override in debug builds). */
    val isPro: StateFlow<Boolean> = billing.isPro
    val proPending: StateFlow<Boolean> = billing.pending
    val proPrice: StateFlow<String?> = billing.price
    val proDebugOverride: StateFlow<Boolean> = billing.debugOverride
    val proDebugAvailable: Boolean get() = billing.debugAvailable

    fun refreshPro() = billing.refresh()
    suspend fun buyPro(activity: android.app.Activity): String? = billing.buy(activity)
    suspend fun restorePro(): String = billing.restore()
    fun setProDebugOverride(on: Boolean) = billing.setDebugOverride(on)

    // ---- Backup encryption ----

    private val autoBackupKey = com.ledgerly.app.data.export.AutoBackupKey(app)
    private val _autoBackupEncrypted = kotlinx.coroutines.flow.MutableStateFlow(autoBackupKey.isEnabled)
    /** Daily backups are written as passphrase-encrypted envelopes instead of plain JSON. */
    val autoBackupEncrypted: StateFlow<Boolean> = _autoBackupEncrypted

    /** Sets (or with null, removes) the passphrase used for daily backups. */
    suspend fun setAutoBackupPassphrase(passphrase: CharArray?): Boolean = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
        val ok = runCatching {
            if (passphrase == null) autoBackupKey.disable() else autoBackupKey.enable(passphrase)
        }.isSuccess
        passphrase?.fill(' ')
        _autoBackupEncrypted.value = autoBackupKey.isEnabled
        ok
    }

    fun isEncryptedBackup(raw: String): Boolean = com.ledgerly.app.data.export.BackupCrypto.isEncrypted(raw)

    /** Decrypts an encrypted backup; null passphrase result means wrong passphrase (message in [Result]). */
    suspend fun decryptBackup(raw: String, passphrase: CharArray): Result<String> = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
        try {
            Result.success(com.ledgerly.app.data.export.BackupCrypto.decrypt(raw, passphrase))
        } catch (e: com.ledgerly.app.data.export.BackupCrypto.WrongPassphraseException) {
            Result.failure(Exception("That passphrase doesn't open this backup. Check it and try again."))
        } catch (e: Exception) {
            Result.failure(Exception(e.message ?: "This backup couldn't be opened."))
        } finally {
            passphrase.fill(' ')
        }
    }

    // ---- Data management ----

    /** Full JSON backup; with a non-empty [passphrase] it is wrapped in an encrypted envelope. */
    suspend fun exportJson(passphrase: CharArray? = null): String {
        val plain = repo.exportAll()
        if (passphrase == null || passphrase.isEmpty()) return plain
        return kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
            try {
                com.ledgerly.app.data.export.BackupCrypto.encrypt(plain, passphrase)
            } finally {
                passphrase.fill(' ')
            }
        }
    }

    suspend fun importJson(raw: String): ImportReport = repo.importJson(raw)

    suspend fun exportXlsx(): ByteArray {
        val profileId = currentProfile.value?.id ?: LedgerRepository.LEDGER_PROFILE_ID
        return repo.exportXlsx(profileId)
    }

    suspend fun importXlsx(bytes: ByteArray): ImportReport {
        return repo.importXlsx(LedgerRepository.LEDGER_PROFILE_ID, bytes)
    }

    suspend fun importCsv(mapped: com.ledgerly.app.data.export.CsvImport.MappedCsv, targetAccountId: Long?): com.ledgerly.app.data.repository.CsvImportReport =
        repo.importCsv(LedgerRepository.LEDGER_PROFILE_ID, mapped, targetAccountId)

    fun wipeAll() = viewModelScope.launch { repo.wipeAll() }
}