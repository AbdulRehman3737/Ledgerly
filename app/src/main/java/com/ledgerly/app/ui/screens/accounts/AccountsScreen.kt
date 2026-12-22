package com.ledgerly.app.ui.screens.accounts

import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ledgerly.app.R
import com.ledgerly.app.data.db.AccountEntity
import com.ledgerly.app.data.db.AccountType
import com.ledgerly.app.data.db.TransactionWithCategory
import com.ledgerly.app.domain.colors.Palette
import com.ledgerly.app.domain.model.TxType
import com.ledgerly.app.domain.money.AmountExpression
import com.ledgerly.app.domain.money.CurrencyInfo
import com.ledgerly.app.domain.money.MoneyFormatter
import com.ledgerly.app.domain.money.SignMode
import com.ledgerly.app.ui.LedgerViewModel
import com.ledgerly.app.ui.components.CategoryTile
import com.ledgerly.app.ui.components.CircleIconButton
import com.ledgerly.app.ui.components.ColorChoiceRow
import com.ledgerly.app.ui.components.Keypad
import com.ledgerly.app.ui.components.LedgerRule
import com.ledgerly.app.ui.components.LedgerSheet
import com.ledgerly.app.ui.components.LedgerShapes
import com.ledgerly.app.ui.components.ListGroup
import com.ledgerly.app.ui.components.MoneyText
import com.ledgerly.app.ui.components.PrimaryButton
import com.ledgerly.app.ui.components.SecondaryButton
import com.ledgerly.app.ui.components.SectionHeader
import com.ledgerly.app.ui.components.SegmentedControl
import com.ledgerly.app.ui.components.categoryColor
import com.ledgerly.app.ui.components.heroSurface
import com.ledgerly.app.ui.theme.LedgerTheme
import com.ledgerly.app.ui.theme.LedgerType
import kotlinx.coroutines.launch

@DrawableRes
fun accountIcon(type: AccountType): Int = when (type) {
    AccountType.CASH -> R.drawable.ph_wallet_duotone
    AccountType.BANK -> R.drawable.ph_bank_duotone
    AccountType.CARD -> R.drawable.ph_credit_card_duotone
    AccountType.WALLET -> R.drawable.ph_device_mobile_duotone
    AccountType.SAVINGS -> R.drawable.ph_piggy_bank_duotone
    AccountType.OTHER -> R.drawable.ph_coins_duotone
}

@Composable
fun accountTypeLabel(type: AccountType): String = when (type) {
    AccountType.CASH -> stringResource(R.string.accounts_type_cash)
    AccountType.BANK -> stringResource(R.string.accounts_type_bank)
    AccountType.CARD -> stringResource(R.string.accounts_type_card)
    AccountType.WALLET -> stringResource(R.string.accounts_type_wallet)
    AccountType.SAVINGS -> stringResource(R.string.accounts_type_savings)
    AccountType.OTHER -> stringResource(R.string.accounts_type_other)
}

/** Words that suggest an expense was really money moving between accounts. */
private val TRANSFER_HINTS = listOf("withdraw", "atm", "transfer", "deposit", "top up", "topup", "load wallet", "jazzcash", "easypaisa")

/**
 * Accounts (spec Phase 3): net worth on the hero, balances per account, add/edit, "Update
 * balance" (reconcile with an adjustment), hide, and a review of expenses that look like
 * transfers (each converted only after its own confirmation).
 */
@Composable
fun AccountsScreen(
    vm: LedgerViewModel,
    onBack: () -> Unit,
    snack: (message: String, actionLabel: String?, onAction: (() -> Unit)?) -> Unit,
) {
    val c = LedgerTheme.colors
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val accounts by vm.accounts.collectAsStateWithLifecycle()
    val currencyGate = com.ledgerly.app.ui.screens.pro.rememberProGate(vm)
    val balances by vm.balances.collectAsStateWithLifecycle()
    val netWorth by vm.netWorth.collectAsStateWithLifecycle()
    val txs by vm.transactions.collectAsStateWithLifecycle()
    val currency = vm.currency()

    var editing by remember { mutableStateOf<AccountEntity?>(null) }
    var creating by remember { mutableStateOf(false) }
    var reconciling by remember { mutableStateOf<AccountEntity?>(null) }
    var reviewing by remember { mutableStateOf(false) }

    val candidates = txs.filter { t ->
        t.transaction.type == TxType.EXPENSE && TRANSFER_HINTS.any { t.transaction.note.contains(it, ignoreCase = true) }
    }
    val active = accounts.filter { !it.archived }
    val hidden = accounts.filter { it.archived }

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 32.dp)) {
        item {
            Row(Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                CircleIconButton(ImageVector.vectorResource(R.drawable.ph_arrow_left_regular), stringResource(R.string.common_back), onBack)
                Spacer(Modifier.width(14.dp))
                Text(stringResource(R.string.accounts_title), style = MaterialTheme.typography.displaySmall, color = c.ink)
            }
            Column(Modifier.fillMaxWidth().heroSurface().padding(18.dp)) {
                Text(stringResource(R.string.common_net_worth), style = MaterialTheme.typography.labelMedium, color = c.heroMuted)
                MoneyText(netWorth, currency, MaterialTheme.typography.displayLarge, color = c.onHero, mutedColor = c.heroMuted, display = true)
                Text(pluralStringResource(R.plurals.accounts_count, active.size, active.size), style = MaterialTheme.typography.bodySmall, color = c.heroMuted)
            }
        }
        item {
            Column(Modifier.padding(top = 24.dp)) {
                SectionHeader(stringResource(R.string.accounts_your_accounts), actionLabel = stringResource(R.string.accounts_add), onAction = { creating = true }, inset = false, modifier = Modifier.padding(horizontal = 4.dp))
                ListGroup {
                    active.forEachIndexed { i, a ->
                        if (i > 0) LedgerRule(startInset = 68.dp)
                        AccountRow(a, balances[a.id] ?: 0L, if (a.currencyCode.equals(currency.code, true)) currency else com.ledgerly.app.domain.money.Currencies.resolve(a.currencyCode), onClick = { editing = a }, onReconcile = { reconciling = a })
                    }
                }
            }
        }
        if (candidates.isNotEmpty() && active.size > 1) {
            item {
                Row(
                    Modifier.fillMaxWidth().padding(top = 16.dp).clip(LedgerShapes.Card).background(c.primaryContainer)
                        .clickable { reviewing = true }.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(pluralStringResource(R.plurals.accounts_transfer_candidates, candidates.size, candidates.size), style = MaterialTheme.typography.titleSmall, color = c.onPrimaryContainer)
                        Text(stringResource(R.string.accounts_transfer_candidates_body), style = MaterialTheme.typography.bodySmall, color = c.onPrimaryContainer)
                    }
                }
            }
        } else if (candidates.isNotEmpty()) {
            item {
                Text(
                    stringResource(R.string.accounts_tip_add_account),
                    style = MaterialTheme.typography.bodySmall,
                    color = c.secondary,
                    modifier = Modifier.padding(top = 14.dp, start = 4.dp, end = 4.dp),
                )
            }
        }
        if (hidden.isNotEmpty()) {
            item {
                Column(Modifier.padding(top = 24.dp)) {
                    SectionHeader(stringResource(R.string.accounts_hidden), inset = false, modifier = Modifier.padding(horizontal = 4.dp))
                    ListGroup {
                        hidden.forEachIndexed { i, a ->
                            if (i > 0) LedgerRule(startInset = 68.dp)
                            AccountRow(a, balances[a.id] ?: 0L, if (a.currencyCode.equals(currency.code, true)) currency else com.ledgerly.app.domain.money.Currencies.resolve(a.currencyCode), onClick = { editing = a }, onReconcile = null)
                        }
                    }
                }
            }
        }
    }

    if (creating || editing != null) {
        AccountEditorSheet(
            initial = editing,
            currency = currency,
            gate = currencyGate,
            onSave = { name, type, color, opening, code ->
                vm.upsertAccount(editing?.id, name, type, color, opening, code)
                creating = false
                editing = null
            },
            onToggleHidden = editing?.let { acct ->
                {
                    scope.launch {
                        val ok = vm.setAccountArchived(acct.id, !acct.archived)
                        if (!ok) snack(context.getString(R.string.accounts_keep_one_visible), null, null)
                    }
                    editing = null
                }
            },
            onDismiss = { creating = false; editing = null },
        )
    }
    reconciling?.let { acct ->
        ReconcileSheet(
            account = acct,
            current = balances[acct.id] ?: 0L,
            currency = if (acct.currencyCode.equals(currency.code, true)) currency else com.ledgerly.app.domain.money.Currencies.resolve(acct.currencyCode),
            onConfirm = { actual ->
                scope.launch {
                    val diff = vm.reconcile(acct.id, actual)
                    snack(
                        if (diff == 0L) context.getString(R.string.accounts_already_matches, acct.name)
                        else context.getString(R.string.accounts_adjusted_by, acct.name, MoneyFormatter.format(diff, currency, SignMode.ALWAYS)),
                        null, null,
                    )
                }
                reconciling = null
            },
            onDismiss = { reconciling = null },
        )
    }
    if (reviewing) {
        TransferReviewSheet(
            candidates = candidates,
            accounts = active,
            currency = currency,
            onConvert = { tx, from, to ->
                scope.launch {
                    if (vm.convertToTransfer(tx.transaction.id, from, to)) snack(context.getString(R.string.accounts_converted_to_transfer), null, null)
                }
            },
            onDismiss = { reviewing = false },
        )
    }
}

@Composable
private fun AccountRow(a: AccountEntity, balance: Long, currency: CurrencyInfo, onClick: () -> Unit, onReconcile: (() -> Unit)?) {
    val c = LedgerTheme.colors
    Row(
        Modifier.fillMaxWidth().clickable(onClickLabel = stringResource(R.string.accounts_edit_name, a.name), onClick = onClick).padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CategoryTile(ImageVector.vectorResource(accountIcon(a.type)), categoryColor(a.colorArgb))
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(a.name, style = MaterialTheme.typography.titleSmall, color = c.ink)
            Text(accountTypeLabel(a.type), style = MaterialTheme.typography.bodySmall, color = c.meta)
        }
        Column(horizontalAlignment = Alignment.End) {
            MoneyText(balance, currency, LedgerType.rowAmount, color = if (balance < 0) c.expense else c.ink, mutedColor = c.meta)
            if (onReconcile != null) {
                Text(
                    stringResource(R.string.accounts_update_balance),
                    style = MaterialTheme.typography.labelMedium,
                    color = c.secondary,
                    modifier = Modifier.clip(CircleShape).clickable(role = Role.Button, onClick = onReconcile).padding(horizontal = 6.dp, vertical = 4.dp),
                )
            }
        }
    }
}

@Composable
private fun AccountEditorSheet(
    initial: AccountEntity?,
    currency: CurrencyInfo,
    onSave: (String, AccountType, Long, Long, String) -> Unit,
    gate: com.ledgerly.app.ui.screens.pro.ProGate,
    onToggleHidden: (() -> Unit)?,
    onDismiss: () -> Unit,
) {
    val c = LedgerTheme.colors
    var name by remember { mutableStateOf(initial?.name ?: "") }
    var type by remember { mutableStateOf(initial?.type ?: AccountType.BANK) }
    var color by remember { mutableStateOf(initial?.colorArgb ?: Palette.CATEGORY_COLORS[9]) }
    var raw by remember { mutableStateOf(initial?.let { AmountExpression.fromMinor(kotlin.math.abs(it.openingBalanceMinor), currency.decimals).raw } ?: "") }
    var negative by remember { mutableStateOf((initial?.openingBalanceMinor ?: 0L) < 0) }
    var editingAmount by remember { mutableStateOf(false) }
    var code by remember { mutableStateOf(initial?.currencyCode ?: currency.code) }
    var pickCurrency by remember { mutableStateOf(false) }
    val expr = AmountExpression(raw)
    val opening = (expr.evaluateMinor(currency.decimals) ?: 0L).let { if (negative) -it else it }
    val types = AccountType.entries
    LedgerSheet(onDismiss = onDismiss) {
        Column(Modifier.fillMaxWidth().navigationBarsPadding().imePadding().padding(horizontal = 18.dp).padding(bottom = 14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(if (initial == null) stringResource(R.string.accounts_new_account) else stringResource(R.string.accounts_edit_account), style = MaterialTheme.typography.headlineMedium, color = c.ink, modifier = Modifier.weight(1f))
                if (onToggleHidden != null) {
                    Text(
                        if (initial?.archived == true) stringResource(R.string.accounts_show) else stringResource(R.string.accounts_hide),
                        style = MaterialTheme.typography.labelLarge,
                        color = c.secondary,
                        modifier = Modifier.clip(CircleShape).clickable(onClick = onToggleHidden).padding(10.dp),
                    )
                }
            }
            Spacer(Modifier.height(12.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                CategoryTile(ImageVector.vectorResource(accountIcon(type)), categoryColor(color), size = 52.dp, iconSize = 26.dp)
                Spacer(Modifier.width(14.dp))
                Box(Modifier.weight(1f).height(52.dp).clip(LedgerShapes.Input).background(c.fill).padding(horizontal = 14.dp), contentAlignment = Alignment.CenterStart) {
                    if (name.isEmpty()) Text(stringResource(R.string.accounts_name_placeholder), style = MaterialTheme.typography.bodyLarge, color = c.secondary)
                    BasicTextField(
                        name, { name = it.take(32) }, singleLine = true,
                        textStyle = MaterialTheme.typography.bodyLarge.copy(color = c.ink), cursorBrush = SolidColor(c.ink),
                        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
            Spacer(Modifier.height(12.dp))
            androidx.compose.foundation.lazy.LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(types) { t ->
                    Text(
                        accountTypeLabel(t),
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (t == type) c.onAction else c.ink,
                        modifier = Modifier.clip(CircleShape).background(if (t == type) c.action else c.fill)
                            .clickable(role = Role.RadioButton) { type = t }.padding(horizontal = 14.dp, vertical = 8.dp),
                    )
                }
            }
            Spacer(Modifier.height(12.dp))
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Palette.CATEGORY_COLORS.chunked(8).forEach { row -> ColorChoiceRow(row, color, { color = it }) }
            }
            Spacer(Modifier.height(10.dp))
            Row(
                Modifier.fillMaxWidth().clip(LedgerShapes.Input).background(c.fill).clickable { pickCurrency = true }.padding(14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.common_currency), style = MaterialTheme.typography.bodySmall, color = c.meta)
                    if (initial != null && code != initial.currencyCode) Text(stringResource(R.string.accounts_currency_change_note), style = MaterialTheme.typography.labelSmall, color = c.warning)
                }
                Text(code, style = MaterialTheme.typography.titleSmall, color = c.ink)
            }
            Spacer(Modifier.height(10.dp))
            Row(
                Modifier.fillMaxWidth().clip(LedgerShapes.Input).background(c.fill).clickable { editingAmount = !editingAmount }.padding(14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.accounts_starting_balance), style = MaterialTheme.typography.bodySmall, color = c.meta)
                    Text(stringResource(R.string.accounts_starting_balance_hint), style = MaterialTheme.typography.labelSmall, color = c.meta)
                }
                MoneyText(opening, currency, LedgerType.rowAmount, color = c.ink, mutedColor = c.meta)
            }
            if (editingAmount) {
                Spacer(Modifier.height(8.dp))
                SegmentedControl(listOf(stringResource(R.string.accounts_positive), stringResource(R.string.accounts_owed_negative)), if (negative) 1 else 0, { negative = it == 1 })
                Spacer(Modifier.height(4.dp))
                Keypad(expr, currency.decimals, currency.decimalSeparator, { raw = it.raw })
            }
            Spacer(Modifier.height(12.dp))
            PrimaryButton(if (initial == null) stringResource(R.string.accounts_add_account) else stringResource(R.string.common_save_changes), { onSave(name, type, color, opening, code) }, enabled = name.isNotBlank())
        }
    }
    if (pickCurrency) {
        com.ledgerly.app.ui.components.CurrencyPickerSheet(code, com.ledgerly.app.domain.money.FormatPrefs(), onSelect = { sel ->
            pickCurrency = false
            // The base currency (and a currency the account already uses) is free; adding another one is Pro.
            if (sel.equals(currency.code, ignoreCase = true) || sel.equals(initial?.currencyCode, ignoreCase = true)) code = sel
            else gate.require(com.ledgerly.app.ui.screens.pro.ProFeature.CURRENCIES) { code = sel }
        }, onDismiss = { pickCurrency = false })
    }
}

@Composable
private fun ReconcileSheet(account: AccountEntity, current: Long, currency: CurrencyInfo, onConfirm: (Long) -> Unit, onDismiss: () -> Unit) {
    val c = LedgerTheme.colors
    var raw by remember { mutableStateOf("") }
    val expr = AmountExpression(raw)
    val actual = expr.evaluateMinor(currency.decimals)
    LedgerSheet(onDismiss = onDismiss) {
        Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 18.dp).padding(bottom = 14.dp)) {
            Text(stringResource(R.string.accounts_reconcile_title, account.name), style = MaterialTheme.typography.headlineMedium, color = c.ink)
            Text(stringResource(R.string.accounts_reconcile_body, MoneyFormatter.format(current, currency)), style = MaterialTheme.typography.bodyMedium, color = c.secondary)
            Spacer(Modifier.height(10.dp))
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                MoneyText(actual ?: 0L, currency, LedgerType.heroAmount, color = if (raw.isEmpty()) c.meta else c.ink, mutedColor = c.meta, display = true)
            }
            actual?.let {
                Text(
                    stringResource(R.string.accounts_adjustment, MoneyFormatter.format(it - current, currency, SignMode.ALWAYS)),
                    style = MaterialTheme.typography.bodySmall, color = c.meta, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth(),
                )
            }
            Spacer(Modifier.height(8.dp))
            Keypad(expr, currency.decimals, currency.decimalSeparator, { raw = it.raw })
            Spacer(Modifier.height(10.dp))
            PrimaryButton(stringResource(R.string.accounts_set_balance), { actual?.let(onConfirm) }, enabled = actual != null && !expr.hasOperator)
        }
    }
}

@Composable
private fun TransferReviewSheet(
    candidates: List<TransactionWithCategory>,
    accounts: List<AccountEntity>,
    currency: CurrencyInfo,
    onConvert: (TransactionWithCategory, Long, Long) -> Unit,
    onDismiss: () -> Unit,
) {
    val c = LedgerTheme.colors
    var done by remember { mutableStateOf(setOf<Long>()) }
    LedgerSheet(onDismiss = onDismiss) {
        Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 18.dp).padding(bottom = 14.dp)) {
            Text(stringResource(R.string.accounts_review_transfers), style = MaterialTheme.typography.headlineMedium, color = c.ink)
            Text(stringResource(R.string.accounts_review_transfers_body), style = MaterialTheme.typography.bodyMedium, color = c.secondary)
            Spacer(Modifier.height(10.dp))
            LazyColumn(Modifier.heightIn(max = 480.dp)) {
                items(candidates.filter { it.transaction.id !in done }, key = { it.transaction.id }) { tx ->
                    var from by remember { mutableStateOf(accounts.firstOrNull { it.type == AccountType.BANK }?.id ?: accounts.first().id) }
                    var to by remember { mutableStateOf(accounts.firstOrNull { it.type == AccountType.CASH && it.id != from }?.id ?: accounts.first { it.id != from }.id) }
                    Column(Modifier.fillMaxWidth().padding(vertical = 10.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(tx.transaction.note, style = MaterialTheme.typography.titleSmall, color = c.ink)
                                Text(com.ledgerly.app.ui.components.dayLabel(androidx.compose.ui.platform.LocalContext.current, tx.transaction.dateEpochDay), style = MaterialTheme.typography.bodySmall, color = c.meta)
                            }
                            Text(MoneyFormatter.format(tx.transaction.amountMinor, currency), style = LedgerType.rowAmount, color = c.ink)
                        }
                        Spacer(Modifier.height(6.dp))
                        AccountPicker(stringResource(R.string.common_from), accounts, from) { from = it }
                        AccountPicker(stringResource(R.string.accounts_to), accounts, to) { to = it }
                        Spacer(Modifier.height(6.dp))
                        SecondaryButton(stringResource(R.string.accounts_convert), {
                            if (from != to) {
                                onConvert(tx, from, to)
                                done = done + tx.transaction.id
                            }
                        }, Modifier.fillMaxWidth())
                    }
                    LedgerRule()
                }
            }
        }
    }
}

@Composable
fun AccountPicker(label: String, accounts: List<AccountEntity>, selected: Long, onSelect: (Long) -> Unit) {
    val c = LedgerTheme.colors
    Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = c.meta, modifier = Modifier.width(44.dp))
        androidx.compose.foundation.lazy.LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            items(accounts, key = { it.id }) { a ->
                Text(
                    a.name,
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (a.id == selected) c.onAction else c.ink,
                    modifier = Modifier.clip(CircleShape).background(if (a.id == selected) c.action else c.fill)
                        .clickable(role = Role.RadioButton) { onSelect(a.id) }.padding(horizontal = 12.dp, vertical = 7.dp),
                )
            }
        }
    }
}

