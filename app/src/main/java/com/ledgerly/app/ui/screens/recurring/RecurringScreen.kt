package com.ledgerly.app.ui.screens.recurring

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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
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
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ledgerly.app.R
import com.ledgerly.app.data.db.AccountEntity
import com.ledgerly.app.data.db.CategoryEntity
import com.ledgerly.app.data.db.Frequency
import com.ledgerly.app.data.db.RecurringRuleEntity
import com.ledgerly.app.domain.icons.IconCatalog
import com.ledgerly.app.domain.model.TxType
import com.ledgerly.app.domain.money.AmountExpression
import com.ledgerly.app.domain.money.CurrencyInfo
import com.ledgerly.app.domain.money.SignMode
import com.ledgerly.app.ui.LedgerViewModel
import com.ledgerly.app.ui.components.CategoryChoice
import com.ledgerly.app.ui.components.CategoryTile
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
import com.ledgerly.app.ui.components.categoryColor
import com.ledgerly.app.ui.screens.accounts.AccountPicker
import com.ledgerly.app.ui.theme.LedgerTheme
import com.ledgerly.app.ui.theme.LedgerType
import java.time.LocalDate
import java.time.format.DateTimeFormatter

@Composable
fun frequencyLabel(f: Frequency): String = when (f) {
    Frequency.DAILY -> stringResource(R.string.recurring_every_day)
    Frequency.WEEKLY -> stringResource(R.string.recurring_every_week)
    Frequency.MONTHLY -> stringResource(R.string.recurring_every_month)
    Frequency.YEARLY -> stringResource(R.string.recurring_every_year)
}

/** Recurring (spec Phase 3): rent, internet, subscriptions — posted automatically when due. */
@Composable
fun RecurringScreen(vm: LedgerViewModel, onBack: () -> Unit, prefill: RecurringRuleEntity? = null) {
    val c = LedgerTheme.colors
    val rules by vm.recurring.collectAsStateWithLifecycle()
    val categories by vm.categoriesActive.collectAsStateWithLifecycle()
    val accounts by vm.accounts.collectAsStateWithLifecycle()
    val currency = vm.currency()
    var editing by remember { mutableStateOf(prefill) }
    var creating by remember { mutableStateOf(false) }
    val catById = categories.associateBy { it.id }
    val today = LocalDate.now().toEpochDay()

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 32.dp)) {
        item {
            Row(Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                CircleIconButton(ImageVector.vectorResource(R.drawable.ph_arrow_left_regular), stringResource(R.string.common_back), onBack)
                Spacer(Modifier.width(14.dp))
                Text(stringResource(R.string.common_recurring), style = MaterialTheme.typography.displaySmall, color = c.ink, modifier = Modifier.weight(1f))
                CircleIconButton(ImageVector.vectorResource(R.drawable.ph_plus_regular), stringResource(R.string.recurring_new_entry), { creating = true })
            }
        }
        if (rules.isEmpty()) {
            item {
                EmptyState(
                    icon = ImageVector.vectorResource(R.drawable.ph_repeat_regular),
                    title = stringResource(R.string.recurring_empty_title),
                    message = stringResource(R.string.recurring_empty_message),
                    actionLabel = stringResource(R.string.recurring_add_entry),
                    onAction = { creating = true },
                )
            }
        } else {
            val upcoming = rules.filter { it.active }
            val paused = rules.filter { !it.active }
            if (upcoming.isNotEmpty()) item {
                SectionHeader(stringResource(R.string.recurring_upcoming), inset = false, modifier = Modifier.padding(horizontal = 4.dp))
                ListGroup {
                    upcoming.forEachIndexed { i, r ->
                        if (i > 0) LedgerRule(startInset = 68.dp)
                        RuleRow(r, catById[r.categoryId], currency, today) { editing = r }
                    }
                }
            }
            if (paused.isNotEmpty()) item {
                Spacer(Modifier.height(24.dp))
                SectionHeader(stringResource(R.string.recurring_paused_or_finished), inset = false, modifier = Modifier.padding(horizontal = 4.dp))
                ListGroup {
                    paused.forEachIndexed { i, r ->
                        if (i > 0) LedgerRule(startInset = 68.dp)
                        RuleRow(r, catById[r.categoryId], currency, today) { editing = r }
                    }
                }
            }
        }
    }

    if (creating || editing != null) {
        RuleEditorSheet(
            initial = editing,
            categories = categories,
            accounts = accounts.filter { !it.archived },
            currency = currency,
            onSave = { vm.upsertRecurring(it); creating = false; editing = null },
            onDelete = editing?.takeIf { it.id != 0L }?.let { r -> { vm.deleteRecurring(r); editing = null } },
            onDismiss = { creating = false; editing = null },
        )
    }
}

@Composable
private fun RuleRow(r: RecurringRuleEntity, cat: CategoryEntity?, currency: CurrencyInfo, today: Long, onClick: () -> Unit) {
    val c = LedgerTheme.colors
    val next = LocalDate.ofEpochDay(r.nextDueEpochDay)
    val days = r.nextDueEpochDay - today
    val nextLabel = when {
        !r.active -> stringResource(R.string.recurring_paused)
        days == 0L -> stringResource(R.string.recurring_due_today)
        days == 1L -> stringResource(R.string.recurring_tomorrow)
        days in 2..6 -> pluralStringResource(R.plurals.recurring_in_days, days.toInt(), days.toInt())
        else -> next.format(DateTimeFormatter.ofPattern("d MMM"))
    }
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 14.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        CategoryTile(IconCatalog.vectorFor(cat?.icon, cat?.name), cat?.let { categoryColor(it.colorArgb) } ?: c.meta)
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(r.note.ifBlank { cat?.name ?: stringResource(R.string.common_recurring) }, style = MaterialTheme.typography.titleSmall, color = c.ink)
            Text("${frequencyLabel(r.frequency)} · $nextLabel", style = MaterialTheme.typography.bodySmall, color = c.meta)
        }
        val income = r.type == TxType.INCOME
        MoneyText(if (income) r.amountMinor else -r.amountMinor, currency, LedgerType.rowAmount, color = if (income) c.income else c.ink, mutedColor = c.meta, sign = SignMode.ALWAYS)
    }
}

@Composable
private fun RuleEditorSheet(
    initial: RecurringRuleEntity?,
    categories: List<CategoryEntity>,
    accounts: List<AccountEntity>,
    currency: CurrencyInfo,
    onSave: (RecurringRuleEntity) -> Unit,
    onDelete: (() -> Unit)?,
    onDismiss: () -> Unit,
) {
    val c = LedgerTheme.colors
    var type by remember { mutableStateOf(initial?.type ?: TxType.EXPENSE) }
    var raw by remember { mutableStateOf(initial?.let { AmountExpression.fromMinor(it.amountMinor, currency.decimals).raw } ?: "") }
    var categoryId by remember { mutableStateOf(initial?.categoryId ?: 0L) }
    var accountId by remember { mutableStateOf(initial?.accountId ?: accounts.firstOrNull()?.id ?: 0L) }
    var frequency by remember { mutableStateOf(initial?.frequency ?: Frequency.MONTHLY) }
    var start by remember { mutableStateOf(LocalDate.ofEpochDay(initial?.startEpochDay ?: LocalDate.now().toEpochDay())) }
    var note by remember { mutableStateOf(initial?.note ?: "") }
    var active by remember { mutableStateOf(initial?.active ?: true) }
    var pickDate by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    val expr = AmountExpression(raw)
    val amount = expr.evaluateMinor(currency.decimals)
    val ofType = categories.filter { it.type == type }
    if (ofType.none { it.id == categoryId }) categoryId = ofType.firstOrNull()?.id ?: 0L

    LedgerSheet(onDismiss = onDismiss) {
        Column(Modifier.fillMaxWidth().navigationBarsPadding().imePadding().padding(horizontal = 18.dp).padding(bottom = 14.dp).verticalScroll(rememberScrollState())) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(if (initial?.id ?: 0L == 0L) stringResource(R.string.recurring_new_entry) else stringResource(R.string.recurring_edit), style = MaterialTheme.typography.headlineMedium, color = c.ink, modifier = Modifier.weight(1f))
                if (onDelete != null) {
                    Text(stringResource(R.string.common_delete), style = MaterialTheme.typography.labelLarge, color = c.expense, modifier = Modifier.clip(CircleShape).clickable { confirmDelete = true }.padding(10.dp))
                }
            }
            Spacer(Modifier.height(10.dp))
            SegmentedControl(listOf(stringResource(R.string.common_expense), stringResource(R.string.common_income)), if (type == TxType.EXPENSE) 0 else 1, { type = if (it == 0) TxType.EXPENSE else TxType.INCOME })
            Box(Modifier.fillMaxWidth().padding(vertical = 8.dp), contentAlignment = Alignment.Center) {
                MoneyText(amount ?: 0L, currency, LedgerType.heroAmount, color = if (raw.isEmpty()) c.meta else c.ink, mutedColor = c.meta, display = true)
            }
            LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                items(ofType, key = { it.id }) { cat -> CategoryChoice(cat, cat.id == categoryId, { categoryId = cat.id }) }
            }
            Spacer(Modifier.height(8.dp))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(Frequency.entries) { f ->
                    Text(
                        frequencyLabel(f), style = MaterialTheme.typography.bodyMedium,
                        color = if (f == frequency) c.onAction else c.ink,
                        modifier = Modifier.clip(CircleShape).background(if (f == frequency) c.action else c.fill)
                            .clickable(role = Role.RadioButton) { frequency = f }.padding(horizontal = 14.dp, vertical = 8.dp),
                    )
                }
            }
            if (accounts.size > 1) {
                Spacer(Modifier.height(6.dp))
                AccountPicker(stringResource(R.string.common_from), accounts, accountId) { accountId = it }
            }
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                MetaChip(ImageVector.vectorResource(R.drawable.ph_calendar_blank_regular), stringResource(R.string.recurring_starts, start.format(DateTimeFormatter.ofPattern("d MMM yyyy"))), { pickDate = true })
                if (initial != null && initial.id != 0L) {
                    MetaChip(ImageVector.vectorResource(R.drawable.ph_repeat_regular), if (active) stringResource(R.string.recurring_pause) else stringResource(R.string.recurring_resume), { active = !active })
                }
            }
            Spacer(Modifier.height(8.dp))
            Box(Modifier.fillMaxWidth().height(48.dp).clip(LedgerShapes.Input).background(c.fill).padding(horizontal = 14.dp), contentAlignment = Alignment.CenterStart) {
                if (note.isEmpty()) Text(stringResource(R.string.recurring_name_placeholder), style = MaterialTheme.typography.bodyLarge, color = c.secondary)
                BasicTextField(note, { note = it.take(60) }, singleLine = true, textStyle = MaterialTheme.typography.bodyLarge.copy(color = c.ink), cursorBrush = SolidColor(c.ink), modifier = Modifier.fillMaxWidth())
            }
            Spacer(Modifier.height(4.dp))
            Keypad(expr, currency.decimals, currency.decimalSeparator, { raw = it.raw })
            Spacer(Modifier.height(10.dp))
            PrimaryButton(
                stringResource(R.string.recurring_save),
                {
                    val a = amount ?: return@PrimaryButton
                    val startDay = start.toEpochDay()
                    val base = initial ?: RecurringRuleEntity(
                        accountId = accountId, categoryId = categoryId, type = type, amountMinor = a, note = note.trim(),
                        frequency = frequency, startEpochDay = startDay, nextDueEpochDay = startDay, endEpochDay = null, createdAt = System.currentTimeMillis(),
                    )
                    val scheduleChanged = initial == null || initial.startEpochDay != startDay || initial.frequency != frequency
                    onSave(
                        base.copy(
                            accountId = accountId, categoryId = categoryId, type = type, amountMinor = a, note = note.trim(),
                            frequency = frequency, startEpochDay = startDay,
                            nextDueEpochDay = if (scheduleChanged) startDay else base.nextDueEpochDay, active = active,
                        ),
                    )
                },
                enabled = (amount ?: 0L) > 0 && categoryId != 0L && accountId != 0L && !expr.hasOperator,
            )
        }
    }
    if (pickDate) DatePickerDialog(onDateSelected = { start = it }, onDismiss = { pickDate = false }, initialDate = start)
    if (confirmDelete && onDelete != null) {
        ConfirmDialog(stringResource(R.string.recurring_delete_title), stringResource(R.string.recurring_delete_message), stringResource(R.string.common_delete), onConfirm = onDelete, onDismiss = { confirmDelete = false })
    }
}
