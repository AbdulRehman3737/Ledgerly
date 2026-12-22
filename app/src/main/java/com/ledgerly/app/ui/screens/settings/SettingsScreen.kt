package com.ledgerly.app.ui.screens.settings

import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ledgerly.app.BuildConfig
import com.ledgerly.app.R
import com.ledgerly.app.data.db.CategoryEntity
import com.ledgerly.app.domain.colors.Palette
import com.ledgerly.app.domain.icons.IconCatalog
import com.ledgerly.app.domain.model.ThemeMode
import com.ledgerly.app.domain.model.TxType
import com.ledgerly.app.ui.LedgerViewModel
import com.ledgerly.app.ui.components.CategoryTile
import com.ledgerly.app.ui.components.CircleIconButton
import com.ledgerly.app.ui.components.ColorChoiceRow
import com.ledgerly.app.ui.components.CurrencyFormatSheet
import com.ledgerly.app.ui.components.IconChoiceGrid
import com.ledgerly.app.ui.components.LedgerRule
import com.ledgerly.app.ui.components.LedgerSheet
import com.ledgerly.app.ui.components.LedgerShapes
import com.ledgerly.app.ui.components.ListGroup
import com.ledgerly.app.ui.components.PrimaryButton
import com.ledgerly.app.ui.components.SearchField
import com.ledgerly.app.ui.components.SectionHeader
import com.ledgerly.app.ui.components.SegmentedControl
import com.ledgerly.app.ui.components.categoryColor
import com.ledgerly.app.ui.components.formatPreview
import com.ledgerly.app.ui.components.ledgerCard
import com.ledgerly.app.ui.theme.LedgerTheme
import kotlinx.coroutines.launch

/**
 * Settings (spec C8): grouped rows that open focused sheets — General, Money, Data, About —
 * and a separate danger zone that needs ERASE typed to wipe everything.
 */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    vm: LedgerViewModel,
    darkTheme: Boolean,
    onBack: (() -> Unit)? = null,
    onNavigate: (String) -> Unit = {},
) {
    val c = LedgerTheme.colors
    val accounts by vm.accounts.collectAsStateWithLifecycle()
    val recurring by vm.recurring.collectAsStateWithLifecycle()
    val appLock by vm.appLock.collectAsStateWithLifecycle()
    val secureScreen by vm.secureScreen.collectAsStateWithLifecycle()
    val backupFolder by vm.backupFolder.collectAsStateWithLifecycle()
    val lastBackupAt by vm.lastBackupAt.collectAsStateWithLifecycle()
    val reminderTime by vm.reminderTime.collectAsStateWithLifecycle()
    val budgetAlerts by vm.budgetAlerts.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val categoriesAll by vm.categoriesAll.collectAsStateWithLifecycle()
    val themeMode by vm.themeMode.collectAsStateWithLifecycle()
    val formatPrefs by vm.formatPrefs.collectAsStateWithLifecycle()
    val allTx by vm.transactions.collectAsStateWithLifecycle()
    val currency = vm.currency()

    var sheet by remember { mutableStateOf<String?>(null) }
    var wipe by remember { mutableStateOf(false) }

    val toast: (String) -> Unit = { msg -> Toast.makeText(context.applicationContext, msg, Toast.LENGTH_LONG).show() }
    var pickReminder by remember { mutableStateOf(false) }
    var afterPermission by remember { mutableStateOf<(() -> Unit)?>(null) }
    val notifPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) afterPermission?.invoke() else toast("Notifications are off for Ledgerly in system settings.")
        afterPermission = null
    }
    fun withNotifications(action: () -> Unit) {
        if (android.os.Build.VERSION.SDK_INT >= 33 &&
            androidx.core.content.ContextCompat.checkSelfPermission(context, android.Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED
        ) {
            afterPermission = action
            notifPermission.launch(android.Manifest.permission.POST_NOTIFICATIONS)
        } else action()
    }

    val isPro by vm.isPro.collectAsStateWithLifecycle()
    val proPrice by vm.proPrice.collectAsStateWithLifecycle()
    val autoEncrypted by vm.autoBackupEncrypted.collectAsStateWithLifecycle()
    val gate = com.ledgerly.app.ui.screens.pro.rememberProGate(vm)

    // Manual backup: optional passphrase first, then the file picker.
    var askExportPassphrase by remember { mutableStateOf(false) }
    var exportPassphrase by remember { mutableStateOf<CharArray?>(null) }
    // Restore: an encrypted file waits here until its passphrase is entered.
    var lockedBackup by remember { mutableStateOf<String?>(null) }
    var unlockError by remember { mutableStateOf<String?>(null) }
    var unlocking by remember { mutableStateOf(false) }
    var askAutoPassphrase by remember { mutableStateOf(false) }

    suspend fun restore(raw: String) {
        val report = vm.importJson(raw)
        toast(
            if (report.isSuccess) "Restored ${report.addedTransactions} transactions, ${report.addedCategories} new categories, ${report.addedBudgets} budgets"
            else report.warnings.firstOrNull() ?: "Nothing was imported.",
        )
    }

    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri: Uri? ->
        val passphrase = exportPassphrase
        exportPassphrase = null
        if (uri == null) { passphrase?.fill(' '); return@rememberLauncherForActivityResult }
        scope.launch {
            val ok = runCatching {
                val payload = vm.exportJson(passphrase)
                context.contentResolver.openOutputStream(uri)?.use { it.write(payload.toByteArray(Charsets.UTF_8)); true } ?: false
            }.getOrDefault(false)
            toast(if (ok) (if (passphrase != null) "Encrypted backup saved. Keep the passphrase somewhere safe." else "Backup saved") else "Couldn't save the backup. Try another folder.")
        }
    }
    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val raw = runCatching { context.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() } }.getOrNull().orEmpty()
            if (raw.isEmpty()) return@launch toast("That file couldn't be read.")
            if (vm.isEncryptedBackup(raw)) {
                unlockError = null
                lockedBackup = raw
            } else {
                restore(raw)
            }
        }
    }
    val xlsxExportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"),
    ) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val data = vm.exportXlsx()
            val ok = data.isNotEmpty() && runCatching { context.contentResolver.openOutputStream(uri)?.use { it.write(data); true } ?: false }.getOrDefault(false)
            toast(if (ok) "Spreadsheet saved" else "Couldn't save the spreadsheet.")
        }
    }
    val xlsxImportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val bytes = runCatching { context.contentResolver.openInputStream(uri)?.use { it.readBytes() } }.getOrNull()
            if (bytes == null || bytes.isEmpty()) return@launch toast("That file couldn't be read.")
            val report = vm.importXlsx(bytes)
            toast(
                if (report.isSuccess) "Imported ${report.addedTransactions} transactions and ${report.addedCategories} categories"
                else report.warnings.firstOrNull() ?: "Nothing was imported.",
            )
        }
    }

    // CSV / bank statement: the file is read here, then the mapping sheet takes over.
    var csvTable by remember { mutableStateOf<com.ledgerly.app.data.export.CsvImport.CsvTable?>(null) }
    val csvImportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val table = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                runCatching {
                    val bytes = context.contentResolver.openInputStream(uri)?.use { input ->
                        // A statement is never this big; refuse rather than run out of memory.
                        val buf = input.readNBytesCompat(CSV_MAX_BYTES + 1)
                        if (buf.size > CSV_MAX_BYTES) null else buf
                    }
                    bytes?.takeIf { it.isNotEmpty() }?.let { com.ledgerly.app.data.export.CsvImport.read(it) }
                }.getOrNull()
            }
            when {
                table == null -> toast("That file couldn’t be read.")
                table.columnCount < 2 || table.dataRows.isEmpty() -> toast("That doesn’t look like a statement. Export it from your bank as CSV and try again.")
                else -> csvTable = table
            }
        }
    }

    val folderLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        runCatching {
            context.contentResolver.takePersistableUriPermission(
                uri,
                android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION or android.content.Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
            )
        }
        scope.launch {
            vm.setBackupFolder(uri.toString()).join()
            val outcome = com.ledgerly.app.data.work.AutoBackupWorker.runBackup(context, (context.applicationContext as com.ledgerly.app.LedgerlyApp).container.repository)
            toast(backupMessage(outcome, first = true))
        }
    }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            if (onBack != null) {
                CircleIconButton(ImageVector.vectorResource(R.drawable.ph_arrow_left_regular), "Back", onBack)
                Spacer(Modifier.width(14.dp))
            }
            Text("Settings", style = MaterialTheme.typography.displaySmall, color = c.ink)
        }

        Group("Ledgerly Pro") {
            SettingRow(
                R.drawable.ph_sparkle_duotone,
                if (isPro) "Pro is unlocked" else "Unlock Ledgerly Pro" + (proPrice?.let { " · $it" } ?: ""),
                if (isPro) "Thank you for supporting an app with no ads and no tracking"
                else "Widgets, currencies, receipts, debts and goals, recaps, daily backup. One-time purchase.",
            ) { onNavigate("pro") }
        }
        Group("General") {
            SettingRow(R.drawable.ph_currency_circle_dollar_regular, "Currency and format", formatPreview(currency)) { sheet = "currency" }
            LedgerRule(startInset = 56.dp)
            val hasForeign = accounts.any { !it.currencyCode.equals(currency.code, ignoreCase = true) }
            SettingRow(R.drawable.ph_globe_regular, "Exchange rates", if (isPro || hasForeign) "For accounts in other currencies" else "For accounts in other currencies · Pro") {
                // Rates for accounts that already use another currency always stay editable.
                if (hasForeign) sheet = "rates" else gate.require(com.ledgerly.app.ui.screens.pro.ProFeature.CURRENCIES) { sheet = "rates" }
            }
            LedgerRule(startInset = 56.dp)
            SettingRow(
                R.drawable.ph_circle_half_regular, "Appearance",
                when (themeMode) { ThemeMode.SYSTEM -> "Match the system"; ThemeMode.LIGHT -> "Light"; ThemeMode.DARK -> "Dark" },
            ) { sheet = "appearance" }
        }
        Group("Money") {
            SettingRow(R.drawable.ph_wallet_regular, "Accounts", "${accounts.count { !it.archived }} active · balances, transfers, adjustments") { onNavigate("accounts") }
            LedgerRule(startInset = 56.dp)
            SettingRow(R.drawable.ph_repeat_regular, "Recurring", if (recurring.isEmpty()) "Rent, bills, salary — logged automatically" else "${recurring.count { it.active }} active") { onNavigate("recurring") }
            LedgerRule(startInset = 56.dp)
            SettingRow(R.drawable.ph_hand_coins_duotone, "Debts", "Money you lent or borrowed" + if (isPro) "" else " · Pro") { onNavigate("debts") }
            LedgerRule(startInset = 56.dp)
            SettingRow(R.drawable.ph_piggy_bank_regular, "Goals", "Save towards something" + if (isPro) "" else " · Pro") { onNavigate("goals") }
            LedgerRule(startInset = 56.dp)
            SettingRow(R.drawable.ph_tag_regular, "Categories", "${categoriesAll.count { !it.archived }} in use · ${categoriesAll.count { it.archived }} hidden") { sheet = "categories" }
        }
        Group("Notifications") {
            ToggleRow(R.drawable.ph_bell_regular, "Daily reminder", reminderTime?.let { "At $it, only if you haven't logged anything" } ?: "A gentle nudge to log the day", reminderTime != null) { on ->
                if (on) withNotifications { pickReminder = true } else vm.setReminderTime(null)
            }
            LedgerRule(startInset = 56.dp)
            ToggleRow(R.drawable.ph_warning_regular, "Budget alerts", "When a budget reaches 80% and 100%", budgetAlerts) { on ->
                if (on) withNotifications { vm.setBudgetAlerts(true) } else vm.setBudgetAlerts(false)
            }
        }
        Group("Security") {
            ToggleRow(R.drawable.ph_lock_simple_regular, "App lock", "Fingerprint, face or screen lock to open Ledgerly", appLock) { vm.setAppLock(it) }
            LedgerRule(startInset = 56.dp)
            ToggleRow(R.drawable.ph_eye_slash_regular, "Hide in recent apps", "Blank the preview and block screenshots", secureScreen) { vm.setSecureScreen(it) }
        }
        Group("Automatic backup") {
            val pro = com.ledgerly.app.ui.screens.pro.ProFeature.AUTO_BACKUP
            SettingRow(
                R.drawable.ph_cloud_duotone,
                when {
                    backupFolder == null -> "Choose a backup folder" + if (isPro) "" else " · Pro"
                    !isPro -> "Daily backup is paused"
                    else -> "Daily backup is on"
                },
                when {
                    backupFolder != null && !isPro -> "Daily backup is part of Ledgerly Pro. Files already saved stay in your folder."
                    else -> lastBackupAt?.let { "Last saved " + java.text.DateFormat.getDateTimeInstance(java.text.DateFormat.MEDIUM, java.text.DateFormat.SHORT).format(java.util.Date(it)) }
                        ?: "Pick a folder (e.g. one synced to Drive) and we'll keep the last 7 days"
                },
            ) { gate.require(pro) { folderLauncher.launch(null) } }
            if (backupFolder != null && isPro) {
                LedgerRule(startInset = 56.dp)
                ToggleRow(
                    R.drawable.ph_lock_simple_regular,
                    "Encrypt daily backups",
                    if (autoEncrypted) "On: files need your passphrase to restore. It can't be recovered if lost."
                    else "Off: daily files are plain JSON. Anyone who can open the folder can read them.",
                    autoEncrypted,
                ) { on ->
                    if (on) askAutoPassphrase = true
                    else scope.launch { vm.setAutoBackupPassphrase(null); toast("Daily backups will be saved as plain JSON.") }
                }
                LedgerRule(startInset = 56.dp)
                SettingRow(R.drawable.ph_download_simple_regular, "Back up now", "Save a copy to your folder") {
                    scope.launch {
                        val outcome = com.ledgerly.app.data.work.AutoBackupWorker.runBackup(context, (context.applicationContext as com.ledgerly.app.LedgerlyApp).container.repository)
                        toast(backupMessage(outcome, first = false))
                    }
                }
            }
            if (backupFolder != null) {
                LedgerRule(startInset = 56.dp)
                SettingRow(R.drawable.ph_x_regular, "Turn off daily backup", "Existing backup files stay where they are") { vm.setBackupFolder(null) }
            }
        }
        Group("Data") {
            SettingRow(R.drawable.ph_file_xls_regular, "Import from Money Manager", "Bring in an .xlsx export") {
                xlsxImportLauncher.launch(arrayOf("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", "application/octet-stream", "*/*"))
            }
            LedgerRule(startInset = 56.dp)
            SettingRow(R.drawable.ph_file_text_regular, "Import CSV / bank statement", "Choose which column is which, then import") {
                csvImportLauncher.launch(arrayOf("text/csv", "text/comma-separated-values", "text/plain", "*/*"))
            }
            LedgerRule(startInset = 56.dp)
            SettingRow(R.drawable.ph_export_regular, "Export spreadsheet", "Every transaction as .xlsx") {
                xlsxExportLauncher.launch("Ledgerly_${java.time.LocalDate.now()}.xlsx")
            }
            LedgerRule(startInset = 56.dp)
            SettingRow(R.drawable.ph_download_simple_regular, "Back up", "Save everything to a .json file, optionally encrypted") {
                askExportPassphrase = true
            }
            LedgerRule(startInset = 56.dp)
            SettingRow(R.drawable.ph_upload_simple_regular, "Restore", "Merge a backup (plain or encrypted) into this ledger") {
                importLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
            }
        }
        Group("About") {
            SettingRow(R.drawable.ph_shield_check_regular, "Private by design", "No account, no ads, no tracking. Your ledger stays on this phone unless you export it.") {}
            LedgerRule(startInset = 56.dp)
            SettingRow(R.drawable.ph_info_regular, "Ledgerly ${BuildConfig.VERSION_NAME}", "Fonts: Instrument Serif, Geist (OFL) · Icons: Phosphor (MIT)") {}
        }

        Column(Modifier.padding(start = 16.dp, end = 16.dp, top = 28.dp, bottom = 32.dp)) {
            SectionHeader("Danger zone", inset = false, modifier = Modifier.padding(horizontal = 4.dp))
            Row(
                Modifier.fillMaxWidth().ledgerCard().clickable(role = Role.Button) { wipe = true }.padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(ImageVector.vectorResource(R.drawable.ph_trash_regular), null, tint = c.expense, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(16.dp))
                Column {
                    Text("Erase all data", style = MaterialTheme.typography.titleSmall, color = c.expense)
                    Text("Deletes every transaction, category and budget.", style = MaterialTheme.typography.bodySmall, color = c.meta)
                }
            }
        }
    }

    when (sheet) {
        "currency" -> CurrencyFormatSheet(
            currencyCode = currency.code,
            prefs = formatPrefs,
            hasData = allTx.isNotEmpty(),
            onCurrencyChange = { vm.setCurrency(it) },
            onPrefsChange = { vm.setFormatPrefs(it) },
            onDismiss = { sheet = null },
        )
        "appearance" -> LedgerSheet(onDismiss = { sheet = null }) {
            Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 20.dp).padding(bottom = 20.dp)) {
                Text("Appearance", style = MaterialTheme.typography.headlineMedium, color = c.ink)
                Spacer(Modifier.height(14.dp))
                SegmentedControl(
                    options = listOf("System", "Light", "Dark"),
                    selectedIndex = themeMode.ordinal,
                    onSelect = { vm.setTheme(ThemeMode.entries[it]) },
                )
            }
        }
        "rates" -> {
            val rates by vm.rates.collectAsStateWithLifecycle()
            com.ledgerly.app.ui.components.RatesSheet(
                baseCode = currency.code,
                foreignCodes = accounts.filter { !it.archived }.map { it.currencyCode.uppercase() }.distinct().filter { it != currency.code },
                rates = rates,
                onSave = { code, micro -> vm.putRate(code, micro) },
                onDismiss = { sheet = null },
            )
        }
        "categories" -> CategoriesSheet(vm, categoriesAll, onDismiss = { sheet = null }, toast = toast)
    }

    if (pickReminder) {
        val state = androidx.compose.material3.rememberTimePickerState(initialHour = 21, initialMinute = 0)
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { pickReminder = false },
            containerColor = c.card,
            title = { Text("Remind me at", style = MaterialTheme.typography.headlineMedium, color = c.ink) },
            text = { androidx.compose.material3.TimePicker(state = state) },
            confirmButton = {
                TextButton(onClick = {
                    vm.setReminderTime("%02d:%02d".format(state.hour, state.minute))
                    pickReminder = false
                }) { Text("Set", color = c.ink) }
            },
            dismissButton = { TextButton(onClick = { pickReminder = false }) { Text("Cancel", color = c.secondary) } },
        )
    }

    csvTable?.let { table -> CsvImportSheet(vm, table, onDismiss = { csvTable = null }) }

    if (wipe) EraseDialog(onConfirm = { vm.wipeAll(); wipe = false }, onDismiss = { wipe = false })

    if (askExportPassphrase) {
        PassphraseDialog(
            mode = PassphraseMode.EXPORT,
            onConfirm = { pass ->
                askExportPassphrase = false
                exportPassphrase = pass
                val suffix = if (pass != null) "_encrypted" else ""
                exportLauncher.launch("ledgerly_backup_${java.time.LocalDate.now()}$suffix.json")
            },
            onDismiss = { askExportPassphrase = false },
        )
    }

    lockedBackup?.let { raw ->
        PassphraseDialog(
            mode = PassphraseMode.UNLOCK,
            error = unlockError,
            busy = unlocking,
            onConfirm = { pass ->
                if (pass == null) return@PassphraseDialog
                unlocking = true
                scope.launch {
                    vm.decryptBackup(raw, pass)
                        .onSuccess { plain ->
                            lockedBackup = null
                            unlockError = null
                            restore(plain)
                        }
                        .onFailure { unlockError = it.message }
                    unlocking = false
                }
            },
            onDismiss = { lockedBackup = null; unlockError = null },
        )
    }

    if (askAutoPassphrase) {
        var saving by remember { mutableStateOf(false) }
        PassphraseDialog(
            mode = PassphraseMode.AUTO_BACKUP,
            busy = saving,
            onConfirm = { pass ->
                if (pass == null) return@PassphraseDialog
                saving = true
                scope.launch {
                    val ok = vm.setAutoBackupPassphrase(pass)
                    saving = false
                    askAutoPassphrase = false
                    toast(if (ok) "Daily backups are now encrypted. Restoring them needs this passphrase." else "Couldn't set up encryption on this device.")
                }
            },
            onDismiss = { askAutoPassphrase = false },
        )
    }
}

private const val CSV_MAX_BYTES = 20 * 1024 * 1024

/** InputStream.readNBytes is API 33+; this reads up to [limit] bytes on any version. */
private fun java.io.InputStream.readNBytesCompat(limit: Int): ByteArray {
    val out = java.io.ByteArrayOutputStream()
    val buf = ByteArray(64 * 1024)
    var total = 0
    while (total < limit) {
        val n = read(buf, 0, minOf(buf.size, limit - total))
        if (n < 0) break
        out.write(buf, 0, n)
        total += n
    }
    return out.toByteArray()
}

private fun backupMessage(outcome: com.ledgerly.app.data.work.AutoBackupWorker.Outcome, first: Boolean): String = when (outcome) {
    com.ledgerly.app.data.work.AutoBackupWorker.Outcome.SAVED -> if (first) "Backed up. Ledgerly will save a copy here every day." else "Backup saved"
    com.ledgerly.app.data.work.AutoBackupWorker.Outcome.SKIPPED -> "Daily backup is part of Ledgerly Pro."
    com.ledgerly.app.data.work.AutoBackupWorker.Outcome.WRITE_FAILED -> if (first) "Couldn't write to that folder. Pick another one." else "Couldn't write to the folder. Choose it again."
    com.ledgerly.app.data.work.AutoBackupWorker.Outcome.KEY_UNAVAILABLE -> "The encryption key is gone (screen lock reset?). Turn encryption off and on again to set the passphrase."
}

@Composable
private fun Group(title: String, content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.padding(start = 16.dp, end = 16.dp, top = 20.dp)) {
        SectionHeader(title, inset = false, modifier = Modifier.padding(horizontal = 4.dp))
        ListGroup(content = content)
    }
}

@Composable
private fun ToggleRow(@DrawableRes icon: Int, title: String, subtitle: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    val c = LedgerTheme.colors
    Row(
        Modifier.fillMaxWidth().clickable(role = Role.Switch) { onChange(!checked) }.padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(ImageVector.vectorResource(icon), null, tint = c.secondary, modifier = Modifier.size(22.dp))
        Spacer(Modifier.width(18.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall, color = c.ink)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = c.meta)
        }
        androidx.compose.material3.Switch(
            checked = checked,
            onCheckedChange = onChange,
            colors = androidx.compose.material3.SwitchDefaults.colors(
                checkedThumbColor = c.onAction, checkedTrackColor = c.action,
                uncheckedThumbColor = c.secondary, uncheckedTrackColor = c.fill, uncheckedBorderColor = c.outlineSoft,
            ),
        )
    }
}

@Composable
private fun SettingRow(@DrawableRes icon: Int, title: String, subtitle: String, onClick: () -> Unit) {
    val c = LedgerTheme.colors
    Row(
        Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onClick).padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(ImageVector.vectorResource(icon), null, tint = c.secondary, modifier = Modifier.size(22.dp))
        Spacer(Modifier.width(18.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall, color = c.ink)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = c.meta, maxLines = 2)
        }
    }
}

/** Typed confirmation: the button only works once ERASE is typed. */
@Composable
private fun EraseDialog(onConfirm: () -> Unit, onDismiss: () -> Unit) {
    val c = LedgerTheme.colors
    var typed by remember { mutableStateOf("") }
    val ready = typed.trim().equals("ERASE", ignoreCase = false)
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = c.card,
        title = { Text("Erase everything?", style = MaterialTheme.typography.headlineMedium, color = c.ink) },
        text = {
            Column {
                Text("This can't be undone. Back up first if you might want this data again. Type ERASE to confirm.", style = MaterialTheme.typography.bodyMedium, color = c.secondary)
                Spacer(Modifier.height(12.dp))
                Box(Modifier.fillMaxWidth().height(48.dp).clip(LedgerShapes.Input).background(c.fill).padding(horizontal = 14.dp), contentAlignment = Alignment.CenterStart) {
                    if (typed.isEmpty()) Text("ERASE", style = MaterialTheme.typography.bodyLarge, color = c.meta)
                    BasicTextField(
                        typed, { typed = it }, singleLine = true,
                        textStyle = MaterialTheme.typography.bodyLarge.copy(color = c.ink),
                        cursorBrush = SolidColor(c.ink),
                        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        },
        confirmButton = { TextButton(onClick = onConfirm, enabled = ready) { Text("Erase", color = if (ready) c.expense else c.meta) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel", color = c.secondary) } },
    )
}

@Composable
private fun CategoriesSheet(vm: LedgerViewModel, categories: List<CategoryEntity>, onDismiss: () -> Unit, toast: (String) -> Unit) {
    val c = LedgerTheme.colors
    val scope = rememberCoroutineScope()
    var tab by rememberSaveable { mutableStateOf(0) }
    var query by rememberSaveable { mutableStateOf("") }
    var editing by remember { mutableStateOf<CategoryEntity?>(null) }
    var creating by remember { mutableStateOf(false) }
    var merging by remember { mutableStateOf<CategoryEntity?>(null) }
    val type = if (tab == 0) TxType.EXPENSE else TxType.INCOME
    val shown = categories.filter { it.type == type && (query.isBlank() || it.name.contains(query.trim(), ignoreCase = true)) }
        .sortedWith(compareBy<CategoryEntity> { it.archived }.thenBy { it.name.lowercase() })

    LedgerSheet(onDismiss = onDismiss) {
        Column(Modifier.fillMaxWidth().navigationBarsPadding().imePadding().padding(horizontal = 16.dp).padding(bottom = 12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Categories", style = MaterialTheme.typography.headlineMedium, color = c.ink, modifier = Modifier.weight(1f))
                Text(
                    "New",
                    style = MaterialTheme.typography.labelLarge,
                    color = c.ink,
                    modifier = Modifier.clip(CircleShape).background(c.fill).clickable { creating = true }.padding(horizontal = 14.dp, vertical = 8.dp),
                )
            }
            Spacer(Modifier.height(12.dp))
            SegmentedControl(listOf("Expenses", "Income"), tab, { tab = it })
            Spacer(Modifier.height(10.dp))
            SearchField(query, { query = it }, "Search categories")
            Spacer(Modifier.height(8.dp))
            LazyColumn(Modifier.heightIn(max = 460.dp)) {
                items(shown, key = { it.id }) { cat ->
                    Row(
                        Modifier.fillMaxWidth().clip(LedgerShapes.Small).clickable { editing = cat }.padding(horizontal = 4.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        CategoryTile(IconCatalog.vectorFor(cat.icon, cat.name), categoryColor(cat.colorArgb).let { if (cat.archived) it.copy(alpha = 0.4f) else it })
                        Spacer(Modifier.width(14.dp))
                        Column(Modifier.weight(1f)) {
                            Text(cat.name, style = MaterialTheme.typography.titleSmall, color = if (cat.archived) c.meta else c.ink)
                            if (cat.archived) Text("Hidden", style = MaterialTheme.typography.bodySmall, color = c.meta)
                        }
                        Text(
                            "Merge",
                            style = MaterialTheme.typography.bodySmall,
                            color = c.secondary,
                            modifier = Modifier.clip(CircleShape).clickable { merging = cat }.padding(horizontal = 10.dp, vertical = 8.dp),
                        )
                        Box(
                            Modifier.size(40.dp).clip(CircleShape).clickable(onClickLabel = if (cat.archived) "Show" else "Hide") { vm.setCategoryArchived(cat.id, !cat.archived) },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                ImageVector.vectorResource(if (cat.archived) R.drawable.ph_eye_regular else R.drawable.ph_eye_slash_regular),
                                if (cat.archived) "Show ${cat.name}" else "Hide ${cat.name}",
                                tint = c.secondary,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }
                }
            }
            Text(
                "Hidden categories keep their past transactions but disappear from new entries and budgets.",
                style = MaterialTheme.typography.bodySmall,
                color = c.meta,
                modifier = Modifier.padding(top = 8.dp),
            )
        }
    }

    if (creating || editing != null) {
        CategoryFormSheet(
            editing = editing,
            defaultType = type,
            onSave = { id, name, t, icon, color -> vm.upsertCategory(id, name, t, icon, color); creating = false; editing = null },
            onDismiss = { creating = false; editing = null },
        )
    }
    merging?.let { from ->
        LedgerSheet(onDismiss = { merging = null }) {
            Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 18.dp).padding(bottom = 16.dp)) {
                Text("Merge ${from.name} into…", style = MaterialTheme.typography.headlineMedium, color = c.ink)
                Text("Its transactions move to the category you pick, and ${from.name} is hidden. Amounts don't change.", style = MaterialTheme.typography.bodyMedium, color = c.secondary)
                Spacer(Modifier.height(12.dp))
                LazyColumn(Modifier.heightIn(max = 380.dp)) {
                    items(categories.filter { it.type == from.type && it.id != from.id && !it.archived }, key = { it.id }) { into ->
                        Row(
                            Modifier.fillMaxWidth().clip(LedgerShapes.Small).clickable {
                                scope.launch {
                                    val moved = vm.mergeCategory(from.id, into.id)
                                    toast("Moved $moved transactions into ${into.name}")
                                    merging = null
                                }
                            }.padding(vertical = 8.dp, horizontal = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            CategoryTile(IconCatalog.vectorFor(into.icon, into.name), categoryColor(into.colorArgb))
                            Spacer(Modifier.width(14.dp))
                            Text(into.name, style = MaterialTheme.typography.titleSmall, color = c.ink)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CategoryFormSheet(
    editing: CategoryEntity?,
    defaultType: TxType,
    onSave: (Long?, String, TxType, String, Long) -> Unit,
    onDismiss: () -> Unit,
) {
    val c = LedgerTheme.colors
    var name by rememberSaveable { mutableStateOf(editing?.name ?: "") }
    var type by rememberSaveable { mutableStateOf(editing?.type ?: defaultType) }
    var icon by rememberSaveable { mutableStateOf(editing?.let { IconCatalog.resolve(it.icon, it.name).key } ?: IconCatalog.OTHER.key) }
    var iconTouched by rememberSaveable { mutableStateOf(editing != null) }
    var color by rememberSaveable { mutableStateOf(editing?.colorArgb?.let { Palette.color(it) } ?: Palette.CATEGORY_COLORS.first()) }
    var iconQuery by rememberSaveable { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }

    LedgerSheet(onDismiss = onDismiss) {
        Column(Modifier.fillMaxWidth().navigationBarsPadding().imePadding().padding(horizontal = 18.dp).padding(bottom = 14.dp).verticalScroll(rememberScrollState())) {
            Text(if (editing == null) "New category" else "Edit category", style = MaterialTheme.typography.headlineMedium, color = c.ink)
            Spacer(Modifier.height(14.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                CategoryTile(androidx.compose.ui.graphics.vector.ImageVector.vectorResource(IconCatalog.byKey(icon).res), categoryColor(color), size = 52.dp, iconSize = 26.dp)
                Spacer(Modifier.width(14.dp))
                Box(Modifier.weight(1f).height(52.dp).clip(LedgerShapes.Input).background(c.fill).padding(horizontal = 14.dp), contentAlignment = Alignment.CenterStart) {
                    if (name.isEmpty()) Text("Name, e.g. Dining out", style = MaterialTheme.typography.bodyLarge, color = c.secondary)
                    BasicTextField(
                        value = name,
                        onValueChange = {
                            name = it.take(32)
                            error = null
                            if (!iconTouched) IconCatalog.suggest(it)?.let { s -> icon = s.key }
                        },
                        singleLine = true,
                        textStyle = MaterialTheme.typography.bodyLarge.copy(color = c.ink),
                        cursorBrush = SolidColor(c.ink),
                        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Done),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
            error?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = c.expense, modifier = Modifier.padding(top = 6.dp)) }
            if (editing == null) {
                Spacer(Modifier.height(12.dp))
                SegmentedControl(listOf("Expense", "Income"), if (type == TxType.EXPENSE) 0 else 1, { type = if (it == 0) TxType.EXPENSE else TxType.INCOME })
            }
            Spacer(Modifier.height(16.dp))
            Text("Color", style = MaterialTheme.typography.titleMedium, color = c.ink)
            Spacer(Modifier.height(8.dp))
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Palette.CATEGORY_COLORS.chunked(8).forEach { row ->
                    ColorChoiceRow(colors = row, selected = color, onSelect = { color = it })
                }
            }
            Spacer(Modifier.height(16.dp))
            Text("Icon", style = MaterialTheme.typography.titleMedium, color = c.ink)
            Spacer(Modifier.height(8.dp))
            SearchField(iconQuery, { iconQuery = it }, "Search icons")
            Spacer(Modifier.height(10.dp))
            IconChoiceGrid(
                icons = IconCatalog.ALL.filter { iconQuery.isBlank() || it.label.contains(iconQuery.trim(), ignoreCase = true) || it.key.contains(iconQuery.trim(), ignoreCase = true) },
                selectedKeys = listOf(icon),
                onSelect = { icon = it; iconTouched = true },
            )
            Spacer(Modifier.height(16.dp))
            PrimaryButton(if (editing == null) "Create category" else "Save changes", {
                val cleaned = name.trim()
                if (cleaned.isEmpty()) error = "Give it a name" else onSave(editing?.id, cleaned, type, icon, color)
            })
        }
    }
}

