package com.ledgerly.app.ui.screens.debts

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ledgerly.app.R
import com.ledgerly.app.data.db.DebtDirection
import com.ledgerly.app.data.db.DebtEntity
import com.ledgerly.app.data.db.DebtPaymentEntity
import com.ledgerly.app.domain.money.AmountExpression
import com.ledgerly.app.domain.money.CurrencyInfo
import com.ledgerly.app.domain.money.MoneyFormatter
import com.ledgerly.app.domain.stats.Debts
import com.ledgerly.app.ui.LedgerViewModel
import com.ledgerly.app.ui.components.CircleIconButton
import com.ledgerly.app.ui.components.ConfirmDialog
import com.ledgerly.app.ui.components.DatePickerDialog
import com.ledgerly.app.ui.components.EmptyState
import com.ledgerly.app.ui.components.Keypad
import com.ledgerly.app.ui.components.LedgerRule
import com.ledgerly.app.ui.components.LedgerSheet
import com.ledgerly.app.ui.components.LedgerShapes
import com.ledgerly.app.ui.components.ListGroup
import com.ledgerly.app.ui.components.MetaChip
import com.ledgerly.app.ui.components.MoneyText
import com.ledgerly.app.ui.components.PrimaryButton
import com.ledgerly.app.ui.components.SectionHeader
import com.ledgerly.app.ui.components.SegmentedControl
import com.ledgerly.app.ui.components.dayLabel
import com.ledgerly.app.ui.components.heroSurface
import com.ledgerly.app.ui.screens.home.BudgetBar
import com.ledgerly.app.ui.theme.LedgerTheme
import com.ledgerly.app.ui.theme.LedgerType
import java.time.LocalDate
import java.time.format.DateTimeFormatter

/** Debts and loans: who owes whom, partial payments, settle-up. Separate from income/spending. */
@Composable
fun DebtsScreen(vm: LedgerViewModel, onBack: () -> Unit) {
    val c = LedgerTheme.colors
    val debts by vm.debts.collectAsStateWithLifecycle()
    val payments by vm.debtPayments.collectAsStateWithLifecycle()
    val currency = vm.currency()
    var creating by remember { mutableStateOf(false) }
    val isPro by vm.isPro.collectAsStateWithLifecycle()
    // Debts and goals are Pro: existing ones stay fully usable, only creating new ones is gated.
    val gate = com.ledgerly.app.ui.screens.pro.rememberProGate(vm)
    var open by remember { mutableStateOf<DebtEntity?>(null) }
    val openList = debts.filter { !Debts.isSettled(it, payments) }
    val settled = debts.filter { Debts.isSettled(it, payments) }
    val owedToYou = openList.filter { it.direction == DebtDirection.LENT }.sumOf { Debts.remaining(it, payments) }
    val youOwe = openList.filter { it.direction == DebtDirection.BORROWED }.sumOf { Debts.remaining(it, payments) }

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 32.dp)) {
        item {
            Row(Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                CircleIconButton(ImageVector.vectorResource(R.drawable.ph_arrow_left_regular), stringResource(R.string.common_back), onBack)
                Spacer(Modifier.width(14.dp))
                Text(stringResource(R.string.common_debts), style = MaterialTheme.typography.displaySmall, color = c.ink, modifier = Modifier.weight(1f))
                CircleIconButton(ImageVector.vectorResource(R.drawable.ph_plus_regular), stringResource(R.string.debts_new_debt), { gate.require(com.ledgerly.app.ui.screens.pro.ProFeature.DEBTS_GOALS) { creating = true } })
            }
        }
        if (debts.isEmpty()) {
            item {
                EmptyState(
                    icon = ImageVector.vectorResource(R.drawable.ph_hand_coins_duotone),
                    title = stringResource(R.string.debts_empty_title),
                    message = stringResource(R.string.debts_empty_message),
                    actionLabel = if (isPro) stringResource(R.string.debts_add_debt) else stringResource(R.string.debts_add_debt_pro),
                    onAction = { gate.require(com.ledgerly.app.ui.screens.pro.ProFeature.DEBTS_GOALS) { creating = true } },
                )
            }
            return@LazyColumn
        }
        item {
            Row(Modifier.fillMaxWidth().heroSurface().padding(18.dp)) {
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.debts_owed_to_you), style = MaterialTheme.typography.labelMedium, color = c.heroMuted)
                    MoneyText(owedToYou, currency, MaterialTheme.typography.titleLarge, color = c.onHero, mutedColor = c.heroMuted)
                }
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.debts_you_owe), style = MaterialTheme.typography.labelMedium, color = c.heroMuted)
                    MoneyText(youOwe, currency, MaterialTheme.typography.titleLarge, color = c.onHero, mutedColor = c.heroMuted)
                }
            }
        }
        if (openList.isNotEmpty()) item {
            Spacer(Modifier.height(24.dp))
            SectionHeader(stringResource(R.string.debts_open), inset = false, modifier = Modifier.padding(horizontal = 4.dp))
            ListGroup {
                openList.forEachIndexed { i, d ->
                    if (i > 0) LedgerRule(startInset = 68.dp)
                    DebtRow(d, payments, currency) { open = d }
                }
            }
        }
        if (settled.isNotEmpty()) item {
            Spacer(Modifier.height(24.dp))
            SectionHeader(stringResource(R.string.debts_settled), inset = false, modifier = Modifier.padding(horizontal = 4.dp))
            ListGroup {
                settled.forEachIndexed { i, d ->
                    if (i > 0) LedgerRule(startInset = 68.dp)
                    DebtRow(d, payments, currency) { open = d }
                }
            }
        }
    }

    if (creating) DebtEditorSheet(currency, onSave = { vm.upsertDebt(it); creating = false }, onDismiss = { creating = false })
    open?.let { d ->
        DebtDetailSheet(
            debt = d,
            payments = payments.filter { it.debtId == d.id },
            currency = currency,
            onPay = { vm.addDebtPayment(d.id, it) },
            onUndoPayment = { vm.deleteDebtPayment(it) },
            onDelete = { vm.deleteDebt(d); open = null },
            onDismiss = { open = null },
        )
    }
}

@Composable
private fun DebtRow(d: DebtEntity, payments: List<DebtPaymentEntity>, currency: CurrencyInfo, onClick: () -> Unit) {
    val c = LedgerTheme.colors
    val left = Debts.remaining(d, payments)
    val lent = d.direction == DebtDirection.LENT
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 14.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(40.dp).clip(LedgerShapes.Tile).background(c.fill), contentAlignment = Alignment.Center) {
            Text(d.person.take(1).uppercase(), style = MaterialTheme.typography.titleMedium, color = c.ink)
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(d.person, style = MaterialTheme.typography.titleSmall, color = c.ink)
            val dueDate = d.dueEpochDay?.let { LocalDate.ofEpochDay(it).format(DateTimeFormatter.ofPattern("d MMM")) }
            val status = if (dueDate == null) {
                if (lent) stringResource(R.string.debts_owes_you) else stringResource(R.string.debts_you_owe)
            } else {
                if (lent) stringResource(R.string.debts_owes_you_due, dueDate) else stringResource(R.string.debts_you_owe_due, dueDate)
            }
            Text(status, style = MaterialTheme.typography.bodySmall, color = c.meta)
            if (left > 0 && left < d.amountMinor) {
                Spacer(Modifier.height(6.dp))
                BudgetBar(1f - left.toFloat() / d.amountMinor, c.pine)
            }
        }
        Spacer(Modifier.width(10.dp))
        MoneyText(if (left == 0L) d.amountMinor else left, currency, LedgerType.rowAmount, color = if (left == 0L) c.meta else if (lent) c.income else c.ink, mutedColor = c.meta)
    }
}

@Composable
private fun DebtEditorSheet(currency: CurrencyInfo, onSave: (DebtEntity) -> Unit, onDismiss: () -> Unit) {
    val c = LedgerTheme.colors
    var person by remember { mutableStateOf("") }
    var lent by remember { mutableStateOf(true) }
    var raw by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }
    var date by remember { mutableStateOf(LocalDate.now()) }
    var due by remember { mutableStateOf<LocalDate?>(null) }
    var pick by remember { mutableStateOf<String?>(null) }
    val expr = AmountExpression(raw)
    val amount = expr.evaluateMinor(currency.decimals)
    LedgerSheet(onDismiss = onDismiss) {
        Column(Modifier.fillMaxWidth().navigationBarsPadding().imePadding().padding(horizontal = 18.dp).padding(bottom = 14.dp).verticalScroll(rememberScrollState())) {
            Text(stringResource(R.string.debts_new_debt), style = MaterialTheme.typography.headlineMedium, color = c.ink)
            Spacer(Modifier.height(10.dp))
            SegmentedControl(listOf(stringResource(R.string.debts_i_lent), stringResource(R.string.debts_i_borrowed)), if (lent) 0 else 1, { lent = it == 0 })
            Spacer(Modifier.height(10.dp))
            Field(person, { person = it.take(40) }, stringResource(R.string.debts_person_placeholder))
            Box(Modifier.fillMaxWidth().padding(vertical = 6.dp), contentAlignment = Alignment.Center) {
                MoneyText(amount ?: 0L, currency, LedgerType.heroAmount, color = if (raw.isEmpty()) c.meta else c.ink, mutedColor = c.meta, display = true)
            }
            Row {
                MetaChip(ImageVector.vectorResource(R.drawable.ph_calendar_blank_regular), dayLabel(androidx.compose.ui.platform.LocalContext.current, date.toEpochDay()), { pick = "date" })
                Spacer(Modifier.width(6.dp))
                MetaChip(ImageVector.vectorResource(R.drawable.ph_clock_regular), due?.let { stringResource(R.string.debts_due, it.format(DateTimeFormatter.ofPattern("d MMM"))) } ?: stringResource(R.string.debts_due_date), { pick = "due" })
            }
            Spacer(Modifier.height(8.dp))
            Field(note, { note = it.take(80) }, stringResource(R.string.debts_note_placeholder))
            Keypad(expr, currency.decimals, currency.decimalSeparator, { raw = it.raw })
            Spacer(Modifier.height(10.dp))
            PrimaryButton(stringResource(R.string.debts_save), {
                val a = amount ?: return@PrimaryButton
                onSave(
                    DebtEntity(
                        person = person.trim(), direction = if (lent) DebtDirection.LENT else DebtDirection.BORROWED,
                        amountMinor = a, dateEpochDay = date.toEpochDay(), dueEpochDay = due?.toEpochDay(), note = note.trim(),
                        createdAt = System.currentTimeMillis(),
                    ),
                )
            }, enabled = person.isNotBlank() && (amount ?: 0L) > 0 && !expr.hasOperator)
        }
    }
    when (pick) {
        "date" -> DatePickerDialog(onDateSelected = { date = it }, onDismiss = { pick = null }, initialDate = date)
        "due" -> DatePickerDialog(onDateSelected = { due = it }, onDismiss = { pick = null }, initialDate = due ?: LocalDate.now().plusWeeks(2))
    }
}

@Composable
private fun DebtDetailSheet(
    debt: DebtEntity,
    payments: List<DebtPaymentEntity>,
    currency: CurrencyInfo,
    onPay: (Long) -> Unit,
    onUndoPayment: (DebtPaymentEntity) -> Unit,
    onDelete: () -> Unit,
    onDismiss: () -> Unit,
) {
    val c = LedgerTheme.colors
    val left = Debts.remaining(debt, payments)
    var raw by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf(false) }
    val expr = AmountExpression(raw)
    val amount = expr.evaluateMinor(currency.decimals)
    LedgerSheet(onDismiss = onDismiss) {
        Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 18.dp).padding(bottom = 14.dp).verticalScroll(rememberScrollState())) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(debt.person, style = MaterialTheme.typography.headlineMedium, color = c.ink, modifier = Modifier.weight(1f))
                Text(stringResource(R.string.common_delete), style = MaterialTheme.typography.labelLarge, color = c.expense, modifier = Modifier.clip(CircleShape).clickable { confirm = true }.padding(10.dp))
            }
            Text(
                if (debt.direction == DebtDirection.LENT) stringResource(R.string.debts_owes_you_of, MoneyFormatter.format(left, currency), MoneyFormatter.format(debt.amountMinor, currency))
                else stringResource(R.string.debts_you_owe_of, MoneyFormatter.format(left, currency), MoneyFormatter.format(debt.amountMinor, currency)),
                style = MaterialTheme.typography.bodyLarge, color = c.secondary,
            )
            if (debt.note.isNotBlank()) Text(debt.note, style = MaterialTheme.typography.bodyMedium, color = c.meta)
            if (payments.isNotEmpty()) {
                Spacer(Modifier.height(10.dp))
                payments.sortedByDescending { it.dateEpochDay }.forEach { p ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(stringResource(R.string.debts_paid, dayLabel(androidx.compose.ui.platform.LocalContext.current, p.dateEpochDay)), style = MaterialTheme.typography.bodyMedium, color = c.secondary, modifier = Modifier.weight(1f))
                        Text(MoneyFormatter.format(p.amountMinor, currency), style = LedgerType.rowAmount, color = c.ink)
                        Text(stringResource(R.string.common_undo), style = MaterialTheme.typography.labelMedium, color = c.meta, modifier = Modifier.clip(CircleShape).clickable { onUndoPayment(p) }.padding(8.dp))
                    }
                }
            }
            if (left > 0) {
                Spacer(Modifier.height(10.dp))
                Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    MoneyText(amount ?: 0L, currency, LedgerType.heroAmount, color = if (raw.isEmpty()) c.meta else c.ink, mutedColor = c.meta, display = true)
                }
                Keypad(expr, currency.decimals, currency.decimalSeparator, { raw = it.raw })
                Spacer(Modifier.height(10.dp))
                PrimaryButton(
                    if (raw.isEmpty()) stringResource(R.string.debts_settle_in_full) else stringResource(R.string.debts_record_payment),
                    { onPay(if (raw.isEmpty()) left else minOf(amount ?: 0L, left)); raw = "" },
                    enabled = raw.isEmpty() || ((amount ?: 0L) > 0 && !expr.hasOperator),
                )
            }
        }
    }
    if (confirm) ConfirmDialog(stringResource(R.string.debts_delete_title), stringResource(R.string.debts_delete_message), stringResource(R.string.common_delete), onConfirm = onDelete, onDismiss = { confirm = false })
}

@Composable
private fun Field(value: String, onChange: (String) -> Unit, placeholder: String) {
    val c = LedgerTheme.colors
    Box(Modifier.fillMaxWidth().padding(vertical = 4.dp).height(48.dp).clip(LedgerShapes.Input).background(c.fill).padding(horizontal = 14.dp), contentAlignment = Alignment.CenterStart) {
        if (value.isEmpty()) Text(placeholder, style = MaterialTheme.typography.bodyLarge, color = c.secondary)
        BasicTextField(
            value, onChange, singleLine = true,
            textStyle = MaterialTheme.typography.bodyLarge.copy(color = c.ink), cursorBrush = SolidColor(c.ink),
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

