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

    /** Live balance per account id (opening + income − expenses ± transfers/adjustments). */
    val balances: StateFlow<Map<Long, Long>> = combine(accounts, transactions, transfers) { a, t, tr ->
        Balances.perAccount(a, t.map { it.transaction }, tr)
    }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyMap())

    val netWorth: StateFlow<Long> = combine(accounts, balances) { a, b ->
        a.filter { !it.archived }.sumOf { b[it.id] ?: 0L }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, 0L)

    val appLock: StateFlow<Boolean> = repo.setting(LedgerRepository.KEY_APP_LOCK).map { it == "1" }
        .stateIn(viewModelScope, SharingStarted.Eagerly, false)
    val secureScreen: StateFlow<Boolean> = repo.setting(LedgerRepository.KEY_SECURE_SCREEN).map { it == "1" }
        .stateIn(viewModelScope, SharingStarted.Eagerly, false)
    val backupFolder: StateFlow<String?> = repo.setting(LedgerRepository.KEY_BACKUP_URI).map { it?.ifBlank { null } }
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)
    val lastBackupAt: StateFlow<Long?> = repo.setting(LedgerRepository.KEY_LAST_BACKUP).map { it?.toLongOrNull() }
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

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

    fun addTransaction(type: TxType, amountMinor: Long, dateEpochDay: Long, note: String, categoryId: Long?, accountId: Long? = null) {
        val profile = currentProfile.value ?: return
        viewModelScope.launch { repo.saveTransaction(profile.id, type, amountMinor, dateEpochDay, note, categoryId, accountId) }
    }

    // ---- Accounts, transfers, adjustments ----

    fun upsertAccount(id: Long?, name: String, type: AccountType, colorArgb: Long, openingBalanceMinor: Long) {
        val profile = currentProfile.value ?: return
        viewModelScope.launch { repo.upsertAccount(profile.id, id, name, type, colorArgb, openingBalanceMinor) }
    }

    suspend fun setAccountArchived(id: Long, archived: Boolean): Boolean = repo.setAccountArchived(id, archived)

    fun addTransfer(fromId: Long, toId: Long, amountMinor: Long, dateEpochDay: Long, note: String) {
        val profile = currentProfile.value ?: return
        viewModelScope.launch { repo.addTransfer(profile.id, fromId, toId, amountMinor, dateEpochDay, note) }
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

    // ---- Data management ----

    suspend fun exportJson(): String = repo.exportAll()

    suspend fun importJson(raw: String): ImportReport = repo.importJson(raw)

    suspend fun exportXlsx(): ByteArray {
        val profileId = currentProfile.value?.id ?: LedgerRepository.LEDGER_PROFILE_ID
        return repo.exportXlsx(profileId)
    }

    suspend fun importXlsx(bytes: ByteArray): ImportReport {
        return repo.importXlsx(LedgerRepository.LEDGER_PROFILE_ID, bytes)
    }

    fun wipeAll() = viewModelScope.launch { repo.wipeAll() }
}