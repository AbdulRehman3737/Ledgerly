package com.ledgerly.app.ui.screens.budgets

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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ledgerly.app.R
import com.ledgerly.app.data.db.BudgetEntity
import com.ledgerly.app.data.db.CategoryEntity
import com.ledgerly.app.domain.icons.IconCatalog
import com.ledgerly.app.domain.model.TxType
import com.ledgerly.app.domain.money.AmountExpression
import com.ledgerly.app.domain.money.CurrencyInfo
import com.ledgerly.app.domain.money.MoneyFormatter
import com.ledgerly.app.domain.stats.BudgetSuggestions
import com.ledgerly.app.domain.stats.Statistics
import com.ledgerly.app.domain.time.Period
import com.ledgerly.app.ui.LedgerViewModel
import com.ledgerly.app.ui.components.CategoryChoice
import com.ledgerly.app.ui.components.CategoryTile
import com.ledgerly.app.ui.components.ConfirmDialog
import com.ledgerly.app.ui.components.DonutChart
import com.ledgerly.app.ui.components.DonutSlice
import com.ledgerly.app.ui.components.EmptyState
import com.ledgerly.app.ui.components.Keypad
import com.ledgerly.app.ui.components.LedgerRule
import com.ledgerly.app.ui.components.LedgerSheet
import com.ledgerly.app.ui.components.ListGroup
import com.ledgerly.app.ui.components.MoneyText
import com.ledgerly.app.ui.components.PeriodPill
import com.ledgerly.app.ui.components.PrimaryButton
import com.ledgerly.app.ui.components.SecondaryButton
import com.ledgerly.app.ui.components.SectionHeader
import com.ledgerly.app.ui.components.categoryColor
import com.ledgerly.app.ui.components.ledgerCard
import com.ledgerly.app.ui.screens.home.BudgetBar
import com.ledgerly.app.ui.theme.LedgerTheme
import com.ledgerly.app.ui.theme.LedgerType
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter

private data class BudgetLine(val budget: BudgetEntity, val category: CategoryEntity?, val spent: Long)

/**
 * Budgets (spec C8): month stepper; overall ring with what's left and a safe daily amount;
 * category rows; one CTA. Empty state offers budgets suggested from the last 3 months.
 */
@Composable
fun BudgetsScreen(vm: LedgerViewModel, darkTheme: Boolean) {
    val c = LedgerTheme.colors
    val txs by vm.statsTransactions.collectAsStateWithLifecycle()
    val budgets by vm.budgets.collectAsStateWithLifecycle()
    val categories by vm.categoriesAll.collectAsStateWithLifecycle()
    val currency = vm.currency()

    var monthKey by rememberSaveable { mutableStateOf(YearMonth.now().toString()) }
    val month = YearMonth.parse(monthKey)
    val period = Period(month.atDay(1), month.atEndOfMonth())
    var editor by remember { mutableStateOf<BudgetLine?>(null) }
    var creating by remember { mutableStateOf(false) }
    var showSuggestions by remember { mutableStateOf(false) }

    val catById = categories.associateBy { it.id }
    val overall = budgets.firstOrNull { it.categoryId == null }?.let { BudgetLine(it, null, Statistics.expense(txs, period)) }
    val lines = budgets.mapNotNull { b ->
        val cat = b.categoryId?.let { catById[it] } ?: return@mapNotNull null
        if (cat.archived) return@mapNotNull null
        BudgetLine(b, cat, Statistics.spentForCategory(txs, cat.id, period))
    }.sortedByDescending { it.spent.toFloat() / it.budget.amountMinor.coerceAtLeast(1) }
    val suggestions = remember(txs, categories) { BudgetSuggestions.suggest(txs, categories) }

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp)) {
        item {
            Row(Modifier.fillMaxWidth().padding(start = 4.dp, top = 12.dp, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.budgets_title), style = MaterialTheme.typography.displaySmall, color = c.ink, modifier = Modifier.weight(1f))
            }
            PeriodPill(
                label = month.format(DateTimeFormatter.ofPattern(if (month.year == YearMonth.now().year) "MMMM" else "MMMM yyyy")),
                onClick = { monthKey = YearMonth.now().toString() },
                onPrevious = { monthKey = month.minusMonths(1).toString() },
                onNext = if (month < YearMonth.now()) ({ monthKey = month.plusMonths(1).toString() }) else null,
                modifier = Modifier.padding(bottom = 16.dp),
            )
        }

        if (overall == null && lines.isEmpty()) {
            item {
                EmptyState(
                    icon = ImageVector.vectorResource(R.drawable.ph_piggy_bank_regular),
                    title = stringResource(R.string.budgets_empty_title),
                    message = if (suggestions.isNotEmpty()) stringResource(R.string.budgets_empty_message_suggest)
                    else stringResource(R.string.budgets_empty_message),
                    actionLabel = if (suggestions.isNotEmpty()) stringResource(R.string.budgets_suggest_budgets) else stringResource(R.string.budgets_create_budget),
                    onAction = { if (suggestions.isNotEmpty()) showSuggestions = true else creating = true },
                )
                if (suggestions.isNotEmpty()) {
                    Text(
                        stringResource(R.string.budgets_set_one_yourself),
                        style = MaterialTheme.typography.labelLarge,
                        color = c.secondary,
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(CircleShape)
                            .clickable(role = Role.Button) { creating = true }
                            .padding(12.dp),
                    )
                }
            }
            return@LazyColumn
        }

        overall?.let { o ->
            item { OverallCard(o, month, currency, onClick = { editor = o }) }
        }

        if (lines.isNotEmpty()) {
            item {
                Column(Modifier.padding(top = 28.dp)) {
                    SectionHeader(stringResource(R.string.budgets_by_category), inset = false, modifier = Modifier.padding(horizontal = 4.dp))
                    ListGroup {
                        lines.forEachIndexed { i, line ->
                            if (i > 0) LedgerRule(startInset = 68.dp)
                            CategoryBudgetRow(line, currency) { editor = line }
                        }
                    }
                }
            }
        }

        item {
            Column(Modifier.padding(top = 20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SecondaryButton(stringResource(R.string.budgets_add_budget), { creating = true }, Modifier.fillMaxWidth())
                if (suggestions.isNotEmpty()) {
                    Text(
                        stringResource(R.string.budgets_suggest_from_last_3_months),
                        style = MaterialTheme.typography.labelLarge,
                        color = c.secondary,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth().clip(CircleShape).clickable { showSuggestions = true }.padding(12.dp),
                    )
                }
            }
        }
    }

    if (creating || editor != null) {
        BudgetEditorSheet(
            initial = editor,
            categories = categories.filter { it.type == TxType.EXPENSE && !it.archived },
            existing = budgets,
            currency = currency,
            onSave = { categoryId, amount ->
                if (categoryId == null) vm.upsertOverallBudget(amount) else vm.upsertBudget(categoryId, amount)
                creating = false
                editor = null
            },
            onDelete = editor?.let { line ->
                {
                    if (line.category == null) vm.deleteOverallBudget() else vm.deleteBudget(line.budget.id)
                    editor = null
                }
            },
            onDismiss = { creating = false; editor = null },
        )
    }
    if (showSuggestions) {
        SuggestionsSheet(
            suggestions = suggestions,
            currency = currency,
            onApply = { chosen ->
                chosen.forEach { s -> if (s.category == null) vm.upsertOverallBudget(s.amountMinor) else vm.upsertBudget(s.category.id, s.amountMinor) }
                showSuggestions = false
            },
            onDismiss = { showSuggestions = false },
        )
    }
}

@Composable
private fun OverallCard(line: BudgetLine, month: YearMonth, currency: CurrencyInfo, onClick: () -> Unit) {
    val c = LedgerTheme.colors
    val limit = line.budget.amountMinor
    val left = limit - line.spent
    val fraction = line.spent.toFloat() / limit.coerceAtLeast(1)
    val color = when {
        fraction > 1f -> c.expense
        fraction >= 0.8f -> c.warning
        else -> c.pine
    }
    val isCurrent = month == YearMonth.now()
    val daysLeft = if (isCurrent) month.lengthOfMonth() - LocalDate.now().dayOfMonth + 1 else 0
    Row(
        Modifier.fillMaxWidth().ledgerCard().clickable(onClickLabel = stringResource(R.string.budgets_edit_overall), onClick = onClick).padding(18.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        DonutChart(
            slices = listOf(DonutSlice(color, line.spent.coerceAtMost(limit).toFloat(), stringResource(R.string.common_spent)), DonutSlice(androidx.compose.ui.graphics.Color.Transparent, (limit - line.spent).coerceAtLeast(0).toFloat(), stringResource(R.string.budgets_left))),
            size = 112.dp,
            stroke = 12.dp,
            centerLabel = stringResource(R.string.budgets_used),
            centerValue = stringResource(R.string.budgets_percent, (fraction * 100).toInt()),
        )
        Spacer(Modifier.width(18.dp))
        Column(Modifier.weight(1f)) {
            Text(stringResource(R.string.common_overall), style = MaterialTheme.typography.labelMedium, color = c.meta)
            Text(if (left >= 0) stringResource(R.string.common_left_to_spend) else stringResource(R.string.budgets_over_budget_by), style = MaterialTheme.typography.bodySmall, color = c.secondary)
            MoneyText(kotlin.math.abs(left), currency, MaterialTheme.typography.titleLarge, color = if (left >= 0) c.ink else c.expense, mutedColor = c.meta)
            Spacer(Modifier.height(6.dp))
            Text(stringResource(R.string.budgets_spent_of_limit, MoneyFormatter.format(line.spent, currency), MoneyFormatter.format(limit, currency)), style = MaterialTheme.typography.bodySmall, color = c.meta)
            if (isCurrent && left > 0) {
                Text(pluralStringResource(R.plurals.budgets_per_day_for_days, daysLeft, MoneyFormatter.format(left / daysLeft.coerceAtLeast(1), currency), daysLeft), style = MaterialTheme.typography.bodySmall, color = c.meta)
            }
        }
    }
}

@Composable
private fun CategoryBudgetRow(line: BudgetLine, currency: CurrencyInfo, onClick: () -> Unit) {
    val c = LedgerTheme.colors
    val cat = line.category!!
    val limit = line.budget.amountMinor
    val fraction = line.spent.toFloat() / limit.coerceAtLeast(1)
    val color = categoryColor(cat.colorArgb)
    val barColor = when {
        fraction > 1f -> c.expense
        fraction >= 0.8f -> c.warning
        else -> color
    }
    val left = limit - line.spent
    Row(
        Modifier.fillMaxWidth().clickable(onClickLabel = stringResource(R.string.budgets_edit_category_budget, cat.name), onClick = onClick).padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CategoryTile(IconCatalog.vectorFor(cat.icon, cat.name), color)
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(cat.name, style = MaterialTheme.typography.titleSmall, color = c.ink, modifier = Modifier.weight(1f))
                Text(
                    if (left >= 0) stringResource(R.string.budgets_amount_left, MoneyFormatter.format(left, currency)) else stringResource(R.string.budgets_over_by, MoneyFormatter.format(-left, currency)),
                    style = MaterialTheme.typography.bodySmall,
                    color = if (left >= 0) c.secondary else c.expense,
                )
            }
            Spacer(Modifier.height(6.dp))
            BudgetBar(fraction, barColor)
            Spacer(Modifier.height(4.dp))
            Text(stringResource(R.string.budgets_spent_of_limit, MoneyFormatter.format(line.spent, currency), MoneyFormatter.format(limit, currency)), style = MaterialTheme.typography.labelSmall, color = c.meta)
        }
    }
}

@Composable
private fun BudgetEditorSheet(
    initial: BudgetLine?,
    categories: List<CategoryEntity>,
    existing: List<BudgetEntity>,
    currency: CurrencyInfo,
    onSave: (Long?, Long) -> Unit,
    onDelete: (() -> Unit)?,
    onDismiss: () -> Unit,
) {
    val c = LedgerTheme.colors
    // 0 = overall; otherwise a category id
    var target by remember { mutableStateOf(initial?.category?.id ?: if (existing.none { it.categoryId == null }) 0L else categories.firstOrNull()?.id ?: 0L) }
    var raw by remember { mutableStateOf(initial?.let { AmountExpression.fromMinor(it.budget.amountMinor, currency.decimals).raw } ?: "") }
    var confirmDelete by remember { mutableStateOf(false) }
    val expr = AmountExpression(raw)
    val value = expr.evaluateMinor(currency.decimals)
    LedgerSheet(onDismiss = onDismiss) {
        Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 18.dp).padding(bottom = 12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(if (initial == null) stringResource(R.string.budgets_new_budget) else stringResource(R.string.budgets_edit_budget), style = MaterialTheme.typography.headlineMedium, color = c.ink, modifier = Modifier.weight(1f))
                if (onDelete != null) {
                    Text(
                        stringResource(R.string.common_delete),
                        style = MaterialTheme.typography.labelLarge,
                        color = c.expense,
                        modifier = Modifier.clip(CircleShape).clickable { confirmDelete = true }.padding(10.dp),
                    )
                }
            }
            if (initial == null) {
                Spacer(Modifier.height(12.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    item {
                        Column(
                            Modifier.clip(CircleShape).clickable { target = 0L }.padding(vertical = 6.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            CategoryTile(ImageVector.vectorResource(R.drawable.ph_wallet_regular), c.pine, size = 48.dp, iconSize = 24.dp, selected = target == 0L)
                            Spacer(Modifier.height(6.dp))
                            Text(stringResource(R.string.common_overall), style = MaterialTheme.typography.labelMedium, color = if (target == 0L) c.ink else c.secondary)
                        }
                    }
                    items(categories, key = { it.id }) { cat ->
                        CategoryChoice(cat, selected = target == cat.id, onClick = { target = cat.id })
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
            Text(stringResource(R.string.budgets_monthly_limit), style = MaterialTheme.typography.labelMedium, color = c.meta, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                MoneyText(value ?: 0L, currency, LedgerType.heroAmount, color = if (raw.isEmpty()) c.meta else c.ink, mutedColor = c.meta, display = true)
            }
            Spacer(Modifier.height(8.dp))
            Keypad(expr, currency.decimals, currency.decimalSeparator, onChange = { raw = it.raw })
            Spacer(Modifier.height(10.dp))
            PrimaryButton(
                text = if (expr.hasOperator) "= " + (value?.let { MoneyFormatter.format(it, currency) } ?: "…") else stringResource(R.string.budgets_save_budget),
                enabled = (value ?: 0L) > 0L,
                onClick = {
                    if (expr.hasOperator) { value?.let { raw = AmountExpression.fromMinor(it, currency.decimals).raw } }
                    else value?.let { onSave(target.takeIf { it != 0L }, it) }
                },
            )
        }
    }
    if (confirmDelete && onDelete != null) {
        ConfirmDialog(
            title = stringResource(R.string.budgets_delete_title),
            message = stringResource(R.string.budgets_delete_message),
            confirmText = stringResource(R.string.common_delete),
            onConfirm = onDelete,
            onDismiss = { confirmDelete = false },
        )
    }
}

@Composable
private fun SuggestionsSheet(
    suggestions: List<BudgetSuggestions.Suggestion>,
    currency: CurrencyInfo,
    onApply: (List<BudgetSuggestions.Suggestion>) -> Unit,
    onDismiss: () -> Unit,
) {
    val c = LedgerTheme.colors
    var chosen by remember { mutableStateOf(suggestions.take(6).toSet()) }
    LedgerSheet(onDismiss = onDismiss) {
        Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 18.dp).padding(bottom = 12.dp)) {
            Text(stringResource(R.string.budgets_suggested_budgets), style = MaterialTheme.typography.headlineMedium, color = c.ink)
            Text(stringResource(R.string.budgets_suggested_body), style = MaterialTheme.typography.bodyMedium, color = c.secondary)
            Spacer(Modifier.height(12.dp))
            LazyColumn(Modifier.heightIn(max = 380.dp)) {
                items(suggestions) { s ->
                    val on = s in chosen
                    Row(
                        Modifier.fillMaxWidth().clip(com.ledgerly.app.ui.components.LedgerShapes.Small)
                            .clickable(role = Role.Checkbox) { chosen = if (on) chosen - s else chosen + s }
                            .padding(vertical = 10.dp, horizontal = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            Modifier.size(22.dp).clip(CircleShape).background(if (on) c.action else c.fill),
                            contentAlignment = Alignment.Center,
                        ) {
                            if (on) Icon(ImageVector.vectorResource(R.drawable.ph_check_regular), null, tint = c.onAction, modifier = Modifier.size(14.dp))
                        }
                        Spacer(Modifier.width(12.dp))
                        Text(s.category?.name ?: stringResource(R.string.budgets_overall_all_spending), style = MaterialTheme.typography.titleSmall, color = c.ink, modifier = Modifier.weight(1f))
                        Text(MoneyFormatter.format(s.amountMinor, currency), style = LedgerType.rowAmount, color = c.ink)
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
            PrimaryButton(pluralStringResource(R.plurals.budgets_apply_count, chosen.size, chosen.size), { onApply(chosen.toList()) }, enabled = chosen.isNotEmpty())
        }
    }
}
