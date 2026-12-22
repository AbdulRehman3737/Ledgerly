package com.ledgerly.app.ui.screens.goals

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
import androidx.compose.foundation.lazy.items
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
import com.ledgerly.app.data.db.GoalContributionEntity
import com.ledgerly.app.data.db.GoalEntity
import com.ledgerly.app.domain.colors.Palette
import com.ledgerly.app.domain.icons.IconCatalog
import com.ledgerly.app.domain.money.AmountExpression
import com.ledgerly.app.domain.money.CurrencyInfo
import com.ledgerly.app.domain.money.MoneyFormatter
import com.ledgerly.app.domain.stats.Goals
import com.ledgerly.app.ui.LedgerViewModel
import com.ledgerly.app.ui.components.CircleIconButton
import com.ledgerly.app.ui.components.ColorChoiceRow
import com.ledgerly.app.ui.components.ConfirmDialog
import com.ledgerly.app.ui.components.DatePickerDialog
import com.ledgerly.app.ui.components.DonutChart
import com.ledgerly.app.ui.components.DonutSlice
import com.ledgerly.app.ui.components.EmptyState
import com.ledgerly.app.ui.components.Keypad
import com.ledgerly.app.ui.components.LedgerSheet
import com.ledgerly.app.ui.components.LedgerShapes
import com.ledgerly.app.ui.components.MetaChip
import com.ledgerly.app.ui.components.MoneyText
import com.ledgerly.app.ui.components.PrimaryButton
import com.ledgerly.app.ui.components.SegmentedControl
import com.ledgerly.app.ui.components.categoryColor
import com.ledgerly.app.ui.components.ledgerCard
import com.ledgerly.app.ui.theme.LedgerTheme
import com.ledgerly.app.ui.theme.LedgerType
import java.time.LocalDate
import java.time.format.DateTimeFormatter

/** Savings goals: target, deadline, contributions, and the monthly amount that keeps you on track. */
@Composable
fun GoalsScreen(vm: LedgerViewModel, onBack: () -> Unit) {
    val c = LedgerTheme.colors
    val goals by vm.goals.collectAsStateWithLifecycle()
    val contributions by vm.goalContributions.collectAsStateWithLifecycle()
    val currency = vm.currency()
    var creating by remember { mutableStateOf(false) }
    val isPro by vm.isPro.collectAsStateWithLifecycle()
    // Debts and goals are Pro: existing ones stay fully usable, only creating new ones is gated.
    val gate = com.ledgerly.app.ui.screens.pro.rememberProGate(vm)
    var open by remember { mutableStateOf<GoalEntity?>(null) }

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 32.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            Row(Modifier.fillMaxWidth().padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                CircleIconButton(ImageVector.vectorResource(R.drawable.ph_arrow_left_regular), stringResource(R.string.common_back), onBack)
                Spacer(Modifier.width(14.dp))
                Text(stringResource(R.string.common_goals), style = MaterialTheme.typography.displaySmall, color = c.ink, modifier = Modifier.weight(1f))
                CircleIconButton(ImageVector.vectorResource(R.drawable.ph_plus_regular), stringResource(R.string.goals_new_goal), { gate.require(com.ledgerly.app.ui.screens.pro.ProFeature.DEBTS_GOALS) { creating = true } })
            }
        }
        if (goals.isEmpty()) {
            item {
                EmptyState(
                    icon = ImageVector.vectorResource(R.drawable.ph_piggy_bank_regular),
                    title = stringResource(R.string.goals_empty_title),
                    message = stringResource(R.string.goals_empty_message),
                    actionLabel = if (isPro) stringResource(R.string.goals_create_a_goal) else stringResource(R.string.goals_create_a_goal_pro),
                    onAction = { gate.require(com.ledgerly.app.ui.screens.pro.ProFeature.DEBTS_GOALS) { creating = true } },
                )
            }
        }
        items(goals, key = { it.id }) { g -> GoalCard(g, contributions, currency) { open = g } }
    }

    if (creating) GoalEditorSheet(currency, onSave = { vm.upsertGoal(it); creating = false }, onDismiss = { creating = false })
    open?.let { g ->
        GoalSheet(
            goal = g,
            contributions = contributions,
            currency = currency,
            onContribute = { vm.addGoalContribution(g.id, it) },
            onDelete = { vm.deleteGoal(g); open = null },
            onDismiss = { open = null },
        )
    }
}

@Composable
private fun GoalCard(g: GoalEntity, contributions: List<GoalContributionEntity>, currency: CurrencyInfo, onClick: () -> Unit) {
    val c = LedgerTheme.colors
    val color = categoryColor(g.colorArgb)
    val saved = Goals.saved(g, contributions)
    val progress = Goals.progress(g, contributions)
    val monthly = Goals.monthlyNeeded(g, contributions)
    Row(Modifier.fillMaxWidth().ledgerCard().clickable(onClick = onClick).padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
        DonutChart(
            slices = listOf(DonutSlice(color, progress, stringResource(R.string.goals_saved)), DonutSlice(androidx.compose.ui.graphics.Color.Transparent, 1f - progress, stringResource(R.string.goals_left))),
            size = 76.dp, stroke = 9.dp, centerValue = stringResource(R.string.goals_percent, (progress * 100).toInt()),
        )
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            Text(g.name, style = MaterialTheme.typography.titleMedium, color = c.ink)
            Text(stringResource(R.string.goals_saved_of_target, MoneyFormatter.format(saved, currency), MoneyFormatter.format(g.targetMinor, currency)), style = MaterialTheme.typography.bodySmall, color = c.secondary)
            when {
                progress >= 1f -> Text(stringResource(R.string.goals_reached), style = MaterialTheme.typography.bodySmall, color = c.income)
                monthly != null -> Text(stringResource(R.string.goals_monthly_to_make_it, MoneyFormatter.format(monthly, currency), LocalDate.ofEpochDay(g.deadlineEpochDay!!).format(DateTimeFormatter.ofPattern("MMM yyyy"))), style = MaterialTheme.typography.bodySmall, color = c.meta)
            }
        }
    }
}

@Composable
private fun GoalEditorSheet(currency: CurrencyInfo, onSave: (GoalEntity) -> Unit, onDismiss: () -> Unit) {
    val c = LedgerTheme.colors
    var name by remember { mutableStateOf("") }
    var raw by remember { mutableStateOf("") }
    var color by remember { mutableStateOf(Palette.CATEGORY_COLORS[11]) }
    var deadline by remember { mutableStateOf<LocalDate?>(null) }
    var pick by remember { mutableStateOf(false) }
    val expr = AmountExpression(raw)
    val target = expr.evaluateMinor(currency.decimals)
    LedgerSheet(onDismiss = onDismiss) {
        Column(Modifier.fillMaxWidth().navigationBarsPadding().imePadding().padding(horizontal = 18.dp).padding(bottom = 14.dp).verticalScroll(rememberScrollState())) {
            Text(stringResource(R.string.goals_new_goal), style = MaterialTheme.typography.headlineMedium, color = c.ink)
            Spacer(Modifier.height(10.dp))
            Box(Modifier.fillMaxWidth().height(48.dp).clip(LedgerShapes.Input).background(c.fill).padding(horizontal = 14.dp), contentAlignment = Alignment.CenterStart) {
                if (name.isEmpty()) Text(stringResource(R.string.goals_name_placeholder), style = MaterialTheme.typography.bodyLarge, color = c.secondary)
                BasicTextField(name, { name = it.take(40) }, singleLine = true, textStyle = MaterialTheme.typography.bodyLarge.copy(color = c.ink), cursorBrush = SolidColor(c.ink), keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences), modifier = Modifier.fillMaxWidth())
            }
            Spacer(Modifier.height(10.dp))
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) { Palette.CATEGORY_COLORS.chunked(8).forEach { ColorChoiceRow(it, color, { v -> color = v }) } }
            Spacer(Modifier.height(8.dp))
            MetaChip(ImageVector.vectorResource(R.drawable.ph_calendar_blank_regular), deadline?.let { stringResource(R.string.goals_by_date, it.format(DateTimeFormatter.ofPattern("d MMM yyyy"))) } ?: stringResource(R.string.goals_deadline_optional), { pick = true })
            Text(stringResource(R.string.goals_target), style = MaterialTheme.typography.labelMedium, color = c.meta, modifier = Modifier.padding(top = 10.dp))
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                MoneyText(target ?: 0L, currency, LedgerType.heroAmount, color = if (raw.isEmpty()) c.meta else c.ink, mutedColor = c.meta, display = true)
            }
            Keypad(expr, currency.decimals, currency.decimalSeparator, { raw = it.raw })
            Spacer(Modifier.height(10.dp))
            PrimaryButton(stringResource(R.string.goals_create_goal), {
                val t = target ?: return@PrimaryButton
                onSave(GoalEntity(name = name.trim(), icon = IconCatalog.suggest(name)?.key ?: "savings", colorArgb = color, targetMinor = t, deadlineEpochDay = deadline?.toEpochDay(), createdAt = System.currentTimeMillis()))
            }, enabled = name.isNotBlank() && (target ?: 0L) > 0 && !expr.hasOperator)
        }
    }
    if (pick) DatePickerDialog(onDateSelected = { deadline = it }, onDismiss = { pick = false }, initialDate = LocalDate.now().plusMonths(6))
}

@Composable
private fun GoalSheet(
    goal: GoalEntity,
    contributions: List<GoalContributionEntity>,
    currency: CurrencyInfo,
    onContribute: (Long) -> Unit,
    onDelete: () -> Unit,
    onDismiss: () -> Unit,
) {
    val c = LedgerTheme.colors
    var raw by remember { mutableStateOf("") }
    var withdraw by remember { mutableStateOf(false) }
    var confirm by remember { mutableStateOf(false) }
    val expr = AmountExpression(raw)
    val amount = expr.evaluateMinor(currency.decimals)
    val saved = Goals.saved(goal, contributions)
    LedgerSheet(onDismiss = onDismiss) {
        Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 18.dp).padding(bottom = 14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(goal.name, style = MaterialTheme.typography.headlineMedium, color = c.ink, modifier = Modifier.weight(1f))
                Text(stringResource(R.string.common_delete), style = MaterialTheme.typography.labelLarge, color = c.expense, modifier = Modifier.clip(CircleShape).clickable { confirm = true }.padding(10.dp))
            }
            Text(stringResource(R.string.goals_saved_of, MoneyFormatter.format(saved, currency), MoneyFormatter.format(goal.targetMinor, currency)), style = MaterialTheme.typography.bodyLarge, color = c.secondary)
            Spacer(Modifier.height(10.dp))
            SegmentedControl(listOf(stringResource(R.string.goals_add_money), stringResource(R.string.goals_take_out)), if (withdraw) 1 else 0, { withdraw = it == 1 })
            Box(Modifier.fillMaxWidth().padding(vertical = 6.dp), contentAlignment = Alignment.Center) {
                MoneyText(amount ?: 0L, currency, LedgerType.heroAmount, color = if (raw.isEmpty()) c.meta else c.ink, mutedColor = c.meta, display = true)
            }
            Keypad(expr, currency.decimals, currency.decimalSeparator, { raw = it.raw })
            Spacer(Modifier.height(10.dp))
            PrimaryButton(if (withdraw) stringResource(R.string.goals_take_out) else stringResource(R.string.goals_add_to_goal), {
                val a = amount ?: return@PrimaryButton
                onContribute(if (withdraw) -minOf(a, saved) else a)
                raw = ""
            }, enabled = (amount ?: 0L) > 0 && !expr.hasOperator)
            Text(
                stringResource(R.string.goals_footer_note),
                style = MaterialTheme.typography.bodySmall, color = c.meta, modifier = Modifier.padding(top = 8.dp),
            )
        }
    }
    if (confirm) ConfirmDialog(stringResource(R.string.goals_delete_title), stringResource(R.string.goals_delete_message), stringResource(R.string.common_delete), onConfirm = onDelete, onDismiss = { confirm = false })
}
