package com.ledgerly.app.ui.screens.add

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ledgerly.app.R
import com.ledgerly.app.data.db.CategoryEntity
import com.ledgerly.app.data.db.TransactionWithCategory
import com.ledgerly.app.domain.icons.IconCatalog
import com.ledgerly.app.domain.model.TxType
import com.ledgerly.app.domain.money.AmountExpression
import com.ledgerly.app.domain.money.MoneyFormatter
import com.ledgerly.app.domain.stats.CategoryRanking
import com.ledgerly.app.ui.LedgerViewModel
import com.ledgerly.app.ui.components.CategoryChoice
import com.ledgerly.app.ui.components.CategoryTile
import com.ledgerly.app.ui.components.ConfirmDialog
import com.ledgerly.app.ui.components.DatePickerDialog
import com.ledgerly.app.ui.components.Keypad
import com.ledgerly.app.ui.components.LedgerSheet
import com.ledgerly.app.ui.components.LedgerShapes
import com.ledgerly.app.ui.components.MetaChip
import com.ledgerly.app.ui.components.MoneyText
import com.ledgerly.app.ui.components.PrimaryButton
import com.ledgerly.app.ui.components.SearchField
import com.ledgerly.app.ui.components.SegmentedControl
import com.ledgerly.app.ui.components.categoryColor
import com.ledgerly.app.ui.theme.LedgerTheme
import com.ledgerly.app.ui.theme.LedgerType
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.format.DateTimeFormatter

/**
 * Add / edit transaction (spec C7, C8): type switch, serif amount driven by a calculator keypad,
 * frequency-ranked quick categories, account/date/note chips, one primary action.
 * Long-press Save = "save and add another". Editing shows Delete.
 */
@Composable
fun AddTransactionSheet(
    vm: LedgerViewModel,
    darkTheme: Boolean,
    editing: TransactionWithCategory?,
    onDismiss: () -> Unit,
    onSaved: () -> Unit,
    onDeleted: ((TransactionWithCategory) -> Unit)? = null,
    onSavedAnother: (() -> Unit)? = null,
) {
    val c = LedgerTheme.colors
    val haptics = LocalHapticFeedback.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    // Receipt photos are Pro; a receipt already attached to an entry stays (and can be replaced only with Pro).
    val receiptGate = com.ledgerly.app.ui.screens.pro.rememberProGate(vm)
    val baseCurrency = vm.currency()
    val prefs = vm.formatPrefs.collectAsStateWithLifecycle().value
    fun currencyOf(accountId: Long?): com.ledgerly.app.domain.money.CurrencyInfo =
        vm.accounts.value.firstOrNull { it.id == accountId }?.currencyCode
            ?.takeIf { !it.equals(baseCurrency.code, ignoreCase = true) }
            ?.let { com.ledgerly.app.domain.money.Currencies.resolve(it, prefs) } ?: baseCurrency
    val allCategories by vm.categoriesActive.collectAsStateWithLifecycle()
    val txs by vm.transactions.collectAsStateWithLifecycle()
    val editId = editing?.transaction?.id

    var type by rememberSaveable(editId) { mutableStateOf(editing?.transaction?.type ?: TxType.EXPENSE) }
    var raw by rememberSaveable(editId) {
        mutableStateOf(if (editing != null) AmountExpression.fromMinor(editing.transaction.amountMinor, currencyOf(editing.transaction.accountId).decimals).raw else "")
    }
    val expression = AmountExpression(raw)
    var categoryId by rememberSaveable(editId) { mutableStateOf(editing?.transaction?.categoryId ?: 0L) }
    var categoryTouched by rememberSaveable(editId) { mutableStateOf(editing != null) }
    var note by rememberSaveable(editId) { mutableStateOf(editing?.transaction?.note ?: "") }
    var date by rememberSaveable(editId) {
        mutableStateOf(LocalDate.ofEpochDay(editing?.transaction?.dateEpochDay ?: LocalDate.now().toEpochDay()))
    }
    val accounts = vm.accounts.collectAsStateWithLifecycle().value.filter { !it.archived }
    val multiAccount = accounts.size > 1
    var transferMode by rememberSaveable(editId) { mutableStateOf(false) }
    var accountId by rememberSaveable(editId) { mutableStateOf(editing?.transaction?.accountId ?: 0L) }
    var toAccountId by rememberSaveable(editId) { mutableStateOf(0L) }
    if (accounts.isNotEmpty() && accounts.none { it.id == accountId }) {
        // Default: the account used most recently for this type.
        accountId = txs.filter { it.transaction.type == type }.maxByOrNull { it.transaction.dateEpochDay }?.transaction?.accountId
            ?.takeIf { id -> accounts.any { it.id == id } } ?: accounts.first().id
    }
    if (multiAccount && (toAccountId == accountId || accounts.none { it.id == toAccountId })) {
        toAccountId = accounts.first { it.id != accountId }.id
    }
    var showAccountPicker by remember { mutableStateOf(false) }
    var receivedText by rememberSaveable(editId) { mutableStateOf("") }
    var receipt by rememberSaveable(editId) { mutableStateOf(editing?.transaction?.receipt ?: "") }
    val receiptPicker = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia(),
    ) { uri ->
        if (uri != null) scope.launch { vm.importReceipt(uri)?.let { receipt = it } }
    }
    // Amounts are entered and stored in the chosen account's currency.
    val currency = currencyOf(accountId)
    var editingNote by remember { mutableStateOf(false) }
    var showDatePicker by remember { mutableStateOf(false) }
    var showAllCategories by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val shake = remember { Animatable(0f) }

    val today = LocalDate.now().toEpochDay()
    val ranked = remember(allCategories, txs, type) { CategoryRanking.rank(allCategories, txs, type, today) }

    // Default / repair the category whenever the type changes: it must always match the type.
    LaunchedEffect(type, ranked) {
        if (ranked.none { it.id == categoryId }) {
            categoryId = CategoryRanking.lastUsed(txs, type)?.takeIf { id -> ranked.any { it.id == id } }
                ?: ranked.firstOrNull()?.id ?: 0L
            if (editing != null && editing.transaction.type != type) categoryTouched = false
        }
    }
    // Predict the category from the note until the user picks one themselves.
    LaunchedEffect(note, type) {
        if (!categoryTouched) {
            CategoryRanking.predictFromNote(note, txs, type)?.let { predicted ->
                if (ranked.any { it.id == predicted }) categoryId = predicted
            }
        }
    }

    val selected = ranked.firstOrNull { it.id == categoryId }
    val strip = remember(ranked, categoryId) {
        val top = ranked.take(7)
        if (selected != null && top.none { it.id == selected.id }) listOf(selected) + top.take(6) else top
    }
    val evaluated = expression.evaluateMinor(currency.decimals)
    val saveLabel = if (transferMode) stringResource(R.string.add_save_transfer) else if (type == TxType.EXPENSE) stringResource(R.string.add_save_expense) else stringResource(R.string.add_save_income)

    fun reject(message: String) {
        error = message
        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
        scope.launch {
            shake.snapTo(0f)
            shake.animateTo(0f, spring(dampingRatio = 0.25f, stiffness = Spring.StiffnessHigh), initialVelocity = 900f)
        }
    }

    fun save(another: Boolean) {
        if (expression.hasOperator) {
            evaluated?.let { raw = AmountExpression.fromMinor(it, currency.decimals).raw } ?: reject(context.getString(R.string.add_error_bad_calculation))
            return
        }
        val minor = evaluated
        if (minor == null || minor <= 0) return reject(context.getString(R.string.add_error_enter_amount))
        if (transferMode) {
            if (accountId == toAccountId) return reject(context.getString(R.string.add_error_two_accounts))
            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
            val toCur = currencyOf(toAccountId)
            val received = if (toCur.code != currency.code) com.ledgerly.app.domain.money.Money.parse(receivedText.replace(toCur.decimalSeparator, '.'), toCur.decimals) else null
            if (toCur.code != currency.code && received == null) return reject(context.getString(R.string.add_error_enter_received, toCur.code))
            vm.addTransfer(accountId, toAccountId, minor, date.toEpochDay(), note.trim(), received)
            if (another) { raw = ""; note = ""; onSavedAnother?.invoke() } else { onSaved(); onDismiss() }
            return
        }
        val cat = selected ?: return reject(context.getString(R.string.add_error_pick_category))
        error = null
        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
        if (editing != null) {
            vm.updateTransaction(
                editing.transaction.copy(
                    type = type,
                    amountMinor = minor,
                    categoryId = cat.id,
                    dateEpochDay = date.toEpochDay(),
                    note = note.trim(),
                    accountId = accountId.takeIf { it != 0L } ?: editing.transaction.accountId,
                    receipt = receipt,
                ),
            )
        } else {
            vm.addTransaction(type, minor, date.toEpochDay(), note.trim(), cat.id, accountId.takeIf { it != 0L }, receipt)
        }
        if (another && editing == null) {
            raw = ""
            note = ""
            receipt = ""
            onSavedAnother?.invoke()
        } else {
            onSaved()
            onDismiss()
        }
    }

    LedgerSheet(onDismiss = onDismiss) {
        Column(
            Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .imePadding()
                .padding(horizontal = 18.dp)
                .padding(bottom = 12.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                SegmentedControl(
                    options = if (multiAccount && editing == null) listOf(stringResource(R.string.common_expense), stringResource(R.string.common_income), stringResource(R.string.add_transfer)) else listOf(stringResource(R.string.common_expense), stringResource(R.string.common_income)),
                    selectedIndex = if (transferMode) 2 else if (type == TxType.EXPENSE) 0 else 1,
                    onSelect = {
                        transferMode = it == 2
                        if (it < 2) type = if (it == 0) TxType.EXPENSE else TxType.INCOME
                    },
                    modifier = Modifier.weight(1f),
                )
                if (editing != null) {
                    Spacer(Modifier.width(10.dp))
                    Text(
                        stringResource(R.string.common_delete),
                        style = MaterialTheme.typography.labelLarge,
                        color = c.expense,
                        modifier = Modifier
                            .clip(CircleShape)
                            .clickable(role = Role.Button) { confirmDelete = true }
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                    )
                }
            }

            // Amount
            Spacer(Modifier.height(16.dp))
            Text(
                if (expression.hasOperator) expression.display(currency) else " ",
                style = MaterialTheme.typography.bodyMedium,
                color = c.meta,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
            Box(Modifier.fillMaxWidth().offset(x = shake.value.dp / 60), contentAlignment = Alignment.Center) {
                MoneyText(
                    amountMinor = evaluated ?: 0L,
                    currency = currency,
                    style = LedgerType.sheetAmount,
                    color = if (raw.isEmpty()) c.meta else c.ink,
                    mutedColor = c.meta,
                    display = true,
                )
            }
            AnimatedVisibility(error != null, enter = fadeIn(), exit = fadeOut()) {
                Text(error.orEmpty(), style = MaterialTheme.typography.bodySmall, color = c.expense, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
            }

            // Quick categories (or the two accounts of a transfer)
            Spacer(Modifier.height(14.dp))
            if (transferMode) {
                com.ledgerly.app.ui.screens.accounts.AccountPicker(stringResource(R.string.common_from), accounts, accountId) { accountId = it }
                com.ledgerly.app.ui.screens.accounts.AccountPicker(stringResource(R.string.add_to), accounts, toAccountId) { toAccountId = it }
                val toCur = currencyOf(toAccountId)
                if (toCur.code != currency.code) {
                    Row(Modifier.fillMaxWidth().padding(top = 6.dp).height(48.dp).clip(LedgerShapes.Input).background(c.fill).padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(stringResource(R.string.add_received), style = MaterialTheme.typography.bodyMedium, color = c.meta)
                        Spacer(Modifier.width(12.dp))
                        BasicTextField(receivedText, { receivedText = it.filter { ch -> ch.isDigit() || ch == '.' || ch == ',' } }, singleLine = true, textStyle = MaterialTheme.typography.bodyLarge.copy(color = c.ink), cursorBrush = SolidColor(c.ink), keyboardOptions = KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Decimal), modifier = Modifier.weight(1f))
                        Text(toCur.code, style = MaterialTheme.typography.titleSmall, color = c.secondary)
                    }
                }
            } else LazyRow(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                contentPadding = PaddingValues(horizontal = 2.dp),
            ) {
                items(strip, key = { it.id }) { cat ->
                    CategoryChoice(cat, selected = cat.id == categoryId, onClick = {
                        categoryId = cat.id
                        categoryTouched = true
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    })
                }
                item {
                    Column(
                        Modifier.clip(LedgerShapes.PickerTile).clickable { showAllCategories = true }.padding(vertical = 6.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        CategoryTile(ImageVector.vectorResource(R.drawable.ph_dots_three_regular), c.secondary, size = 48.dp, iconSize = 22.dp)
                        Spacer(Modifier.height(6.dp))
                        Text(stringResource(R.string.common_all), style = MaterialTheme.typography.labelMedium, color = c.secondary)
                    }
                }
            }

            // Meta chips
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                if (multiAccount && !transferMode) {
                    MetaChip(ImageVector.vectorResource(R.drawable.ph_wallet_regular), accounts.firstOrNull { it.id == accountId }?.name ?: stringResource(R.string.common_account), { showAccountPicker = true })
                }
                MetaChip(ImageVector.vectorResource(R.drawable.ph_calendar_blank_regular), dateLabel(date), { showDatePicker = true })
                if (!transferMode) {
                    MetaChip(
                        ImageVector.vectorResource(if (receipt.isBlank()) R.drawable.ph_receipt_regular else R.drawable.ph_check_regular),
                        if (receipt.isBlank()) stringResource(R.string.add_receipt) else stringResource(R.string.add_receipt_added),
                        {
                            receiptGate.require(com.ledgerly.app.ui.screens.pro.ProFeature.RECEIPTS) {
                                receiptPicker.launch(
                                    androidx.activity.result.PickVisualMediaRequest(androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia.ImageOnly),
                                )
                            }
                        },
                    )
                }
                MetaChip(
                    ImageVector.vectorResource(R.drawable.ph_note_pencil_regular),
                    note.ifBlank { stringResource(R.string.add_add_note) },
                    { editingNote = true },
                    modifier = Modifier.weight(1f, fill = false),
                )
            }

            if (editingNote) {
                NoteEditor(
                    note = note,
                    suggestions = CategoryRanking.noteSuggestions(note, txs, type),
                    onChange = { note = it.take(120) },
                    onDone = { editingNote = false },
                )
            } else {
                Spacer(Modifier.height(10.dp))
                Keypad(
                    expression = expression,
                    decimals = currency.decimals,
                    decimalSeparator = currency.decimalSeparator,
                    onChange = { raw = it.raw; error = null },
                )
            }

            Spacer(Modifier.height(10.dp))
            PrimaryButton(
                text = when {
                    expression.hasOperator -> "= " + (evaluated?.let { MoneyFormatter.format(it, currency) } ?: "…")
                    editing != null -> stringResource(R.string.common_save_changes)
                    else -> saveLabel
                },
                onClick = { save(another = false) },
                onLongClick = if (editing == null) ({ save(another = true) }) else null,
            )
            if (editing == null) {
                Text(
                    stringResource(R.string.add_hold_to_save_another),
                    style = MaterialTheme.typography.bodySmall,
                    color = c.meta,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
                )
            }
        }
    }

    if (showAccountPicker) {
        LedgerSheet(onDismiss = { showAccountPicker = false }) {
            Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 18.dp).padding(bottom = 16.dp)) {
                Text(stringResource(R.string.common_account), style = MaterialTheme.typography.headlineMedium, color = c.ink)
                Spacer(Modifier.height(10.dp))
                accounts.forEach { a ->
                    Row(
                        Modifier.fillMaxWidth().clip(LedgerShapes.Small).clickable { accountId = a.id; showAccountPicker = false }.padding(vertical = 10.dp, horizontal = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        CategoryTile(ImageVector.vectorResource(com.ledgerly.app.ui.screens.accounts.accountIcon(a.type)), com.ledgerly.app.ui.components.categoryColor(a.colorArgb))
                        Spacer(Modifier.width(14.dp))
                        Text(a.name, style = MaterialTheme.typography.titleSmall, color = c.ink, modifier = Modifier.weight(1f))
                        if (a.id == accountId) androidx.compose.material3.Icon(ImageVector.vectorResource(R.drawable.ph_check_regular), stringResource(R.string.add_selected), tint = c.ink, modifier = Modifier.size(18.dp))
                    }
                }
            }
        }
    }
    if (showDatePicker) {
        DatePickerDialog(onDateSelected = { date = it }, onDismiss = { showDatePicker = false }, initialDate = date)
    }
    if (showAllCategories) {
        AllCategoriesSheet(
            categories = ranked,
            selectedId = categoryId,
            onSelect = { categoryId = it.id; categoryTouched = true; showAllCategories = false },
            onDismiss = { showAllCategories = false },
        )
    }
    if (confirmDelete && editing != null) {
        ConfirmDialog(
            title = stringResource(R.string.add_delete_title),
            message = stringResource(R.string.add_delete_message),
            confirmText = stringResource(R.string.common_delete),
            destructive = true,
            onConfirm = {
                confirmDelete = false
                vm.deleteTransaction(editing.transaction.id)
                onDeleted?.invoke(editing)
                onDismiss()
            },
            onDismiss = { confirmDelete = false },
        )
    }
}

@Composable
private fun NoteEditor(note: String, suggestions: List<String>, onChange: (String) -> Unit, onDone: () -> Unit) {
    val c = LedgerTheme.colors
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    Column(Modifier.fillMaxWidth().padding(top = 10.dp)) {
        Box(
            Modifier
                .fillMaxWidth()
                .height(52.dp)
                .clip(LedgerShapes.Input)
                .background(c.fill)
                .padding(horizontal = 14.dp),
            contentAlignment = Alignment.CenterStart,
        ) {
            if (note.isEmpty()) Text(stringResource(R.string.add_note_placeholder), style = MaterialTheme.typography.bodyLarge, color = c.secondary)
            BasicTextField(
                value = note,
                onValueChange = onChange,
                singleLine = true,
                textStyle = MaterialTheme.typography.bodyLarge.copy(color = c.ink),
                cursorBrush = SolidColor(c.ink),
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { onDone() }),
                modifier = Modifier.fillMaxWidth().focusRequester(focus),
            )
        }
        if (suggestions.isNotEmpty()) {
            Spacer(Modifier.height(8.dp))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(suggestions) { s ->
                    Text(
                        s,
                        style = MaterialTheme.typography.bodyMedium,
                        color = c.ink,
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(c.fill)
                            .clickable { onChange(s); onDone() }
                            .padding(horizontal = 12.dp, vertical = 7.dp),
                    )
                }
            }
        }
        Text(
            stringResource(R.string.add_done),
            style = MaterialTheme.typography.labelLarge,
            color = c.ink,
            modifier = Modifier
                .align(Alignment.End)
                .padding(top = 6.dp)
                .clip(CircleShape)
                .clickable(role = Role.Button, onClick = onDone)
                .padding(horizontal = 12.dp, vertical = 8.dp),
        )
    }
}

@Composable
private fun AllCategoriesSheet(
    categories: List<CategoryEntity>,
    selectedId: Long,
    onSelect: (CategoryEntity) -> Unit,
    onDismiss: () -> Unit,
) {
    val c = LedgerTheme.colors
    var query by rememberSaveable { mutableStateOf("") }
    val shown = categories.filter { query.isBlank() || it.name.contains(query.trim(), ignoreCase = true) }
    LedgerSheet(onDismiss = onDismiss) {
        Column(Modifier.fillMaxWidth().navigationBarsPadding().imePadding().padding(horizontal = 18.dp)) {
            Text(stringResource(R.string.common_category), style = MaterialTheme.typography.headlineMedium, color = c.ink)
            Spacer(Modifier.height(12.dp))
            SearchField(query, { query = it }, stringResource(R.string.add_search_categories))
            Spacer(Modifier.height(12.dp))
            LazyVerticalGrid(
                columns = GridCells.Fixed(4),
                modifier = Modifier.height(420.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                items(shown, key = { it.id }) { cat ->
                    CategoryChoice(cat, selected = cat.id == selectedId, onClick = { onSelect(cat) })
                }
            }
        }
    }
}

@Composable
private fun dateLabel(date: LocalDate): String {
    val today = LocalDate.now()
    return when (date) {
        today -> stringResource(R.string.add_today)
        today.minusDays(1) -> stringResource(R.string.add_yesterday)
        else -> date.format(DateTimeFormatter.ofPattern(if (date.year == today.year) "EEE d MMM" else "d MMM yyyy"))
    }
}

