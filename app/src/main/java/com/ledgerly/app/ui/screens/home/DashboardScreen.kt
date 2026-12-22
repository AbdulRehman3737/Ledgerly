package com.ledgerly.app.ui.screens.home

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ledgerly.app.data.db.BudgetEntity
import com.ledgerly.app.data.db.CategoryEntity
import com.ledgerly.app.data.db.TransactionWithCategory
import com.ledgerly.app.domain.money.CurrencyInfo
import com.ledgerly.app.domain.money.Money
import com.ledgerly.app.domain.model.TxType
import com.ledgerly.app.domain.stats.CatStat
import com.ledgerly.app.domain.stats.Statistics
import com.ledgerly.app.domain.time.Period
import com.ledgerly.app.ui.LedgerViewModel
import com.ledgerly.app.ui.components.DonutChart
import com.ledgerly.app.ui.components.DonutSlice
import com.ledgerly.app.ui.components.EmptyState
import com.ledgerly.app.ui.components.FractionBar
import com.ledgerly.app.ui.components.LedgerHeroPanel
import com.ledgerly.app.ui.components.LedgerHeader
import com.ledgerly.app.ui.components.LedgerRule
import com.ledgerly.app.ui.components.LedgerSection
import com.ledgerly.app.ui.components.TransactionRow
import com.ledgerly.app.ui.components.animatedLong
import com.ledgerly.app.ui.theme.AmberWarn
import com.ledgerly.app.ui.theme.AmberWarnDark
import com.ledgerly.app.ui.theme.ExpenseRed
import com.ledgerly.app.ui.theme.ExpenseRedDark
import com.ledgerly.app.ui.theme.IncomeGreen
import com.ledgerly.app.ui.theme.IncomeGreenDark
import com.ledgerly.app.ui.theme.LightPrimary
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.clickable
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import com.ledgerly.app.R
import com.ledgerly.app.ui.theme.LedgerTheme
import com.ledgerly.app.ui.theme.LedgerType
import com.ledgerly.app.ui.components.CircleIconButton
import com.ledgerly.app.ui.components.HeroCard
import com.ledgerly.app.ui.components.HeroStat
import com.ledgerly.app.ui.components.MoneyText
import com.ledgerly.app.domain.money.MoneyFormatter
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.Canvas
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.Offset
import com.ledgerly.app.ui.components.ledgerCard
import com.ledgerly.app.ui.components.SectionHeader
import com.ledgerly.app.ui.components.ListGroup
import com.ledgerly.app.ui.components.CategoryTile
import com.ledgerly.app.ui.components.categoryColor
import com.ledgerly.app.domain.icons.IconCatalog
import java.time.YearMonth
import java.time.format.DateTimeFormatter

@Composable
fun DashboardScreen(
    vm: LedgerViewModel,
    darkTheme: Boolean,
    onAdd: () -> Unit,
    onEdit: (TransactionWithCategory) -> Unit,
    onNavigate: (String) -> Unit,
) {
    val profile by vm.ledger.collectAsStateWithLifecycle()
    val txs by vm.statsTransactions.collectAsStateWithLifecycle()
    val budgets by vm.budgets.collectAsStateWithLifecycle()
    val categoriesAll by vm.categoriesAll.collectAsStateWithLifecycle()
    val accounts by vm.accounts.collectAsStateWithLifecycle()
    val balances by vm.balances.collectAsStateWithLifecycle()
    val netWorth by vm.netWorth.collectAsStateWithLifecycle()
    val debts by vm.debts.collectAsStateWithLifecycle()
    val debtPayments by vm.debtPayments.collectAsStateWithLifecycle()
    val goals by vm.goals.collectAsStateWithLifecycle()
    val contributions by vm.goalContributions.collectAsStateWithLifecycle()
    val isPro by vm.isPro.collectAsStateWithLifecycle()
    val currency = vm.currency()

    val now = YearMonth.now()
    var selectedMonthKey by rememberSaveable { mutableStateOf(now.toString()) }
    var showMonthSheet by remember { mutableStateOf(false) }
    val selectedMonth = YearMonth.parse(selectedMonthKey)
    val period = Period(selectedMonth.atDay(1), selectedMonth.atEndOfMonth())

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item {
            HomeTopBar(
                selected = selectedMonth,
                onLabelClick = { showMonthSheet = true },
                onSettings = { onNavigate("settings") },
            )
        }

        if (profile != null) {
            item {
                Column {
                    BalanceCard(
                    selectedMonth = selectedMonth,
                    period = period,
                    txs = txs,
                    budgets = budgets,
                    currency = currency,
                )
                    AccountsStrip(
                        accounts = accounts.filter { !it.archived },
                        balances = balances,
                        netWorth = netWorth,
                        currency = currency,
                        onOpen = { onNavigate("accounts") },
                    )
                }
            }

            item {
                RecentActivityCard(
                    txs = txs,
                    currency = currency,
                    darkTheme = darkTheme,
                    onAdd = onAdd,
                    onEdit = onEdit,
                    onSeeAll = { onNavigate("history") },
                )
            }

            item {
                BudgetStatusCard(
                    selectedMonth = selectedMonth,
                    budgets = budgets,
                    txs = txs,
                    currency = currency,
                    onOpen = { onNavigate("budgets") },
                )
            }

            item {
                PlansRow(
                    debts = debts,
                    debtPayments = debtPayments,
                    goals = goals,
                    contributions = contributions,
                    currency = currency,
                    isPro = isPro,
                    onDebts = { onNavigate("debts") },
                    onGoals = { onNavigate("goals") },
                )
            }

            if (selectedMonth == YearMonth.now()) {
                val insight = com.ledgerly.app.domain.stats.InsightsEngine.generate(txs) { com.ledgerly.app.domain.money.MoneyFormatter.format(it, currency) }.firstOrNull()
                if (insight != null) item { com.ledgerly.app.ui.components.InsightCard(insight, Modifier.padding(top = 12.dp)) }
            }

            val top = Statistics.topCategories(txs, TxType.EXPENSE, 5, period)
            if (top.isNotEmpty()) {
                item {
                    WhereItWentCard(
                        top = top,
                        total = Statistics.expense(txs, period),
                        currency = currency,
                        onOpenCategory = { onNavigate("history?cat=$it") },
                    )
                }
            }
        }
    }

    if (showMonthSheet) {
        com.ledgerly.app.ui.components.MonthPickerSheet(
            firstMonth = txs.minOfOrNull { it.transaction.dateEpochDay }?.let { YearMonth.from(java.time.LocalDate.ofEpochDay(it)) },
            selected = selectedMonth,
            onSelect = { m -> if (m != null) selectedMonthKey = m.toString(); showMonthSheet = false },
            onDismiss = { showMonthSheet = false },
        )
    }
}

/**
 * Debts and Goals, side by side: a one-line status each, tap to open. Both are Ledgerly Pro;
 * the screens themselves show existing entries to everyone and gate only creating new ones.
 */
@Composable
private fun PlansRow(
    debts: List<com.ledgerly.app.data.db.DebtEntity>,
    debtPayments: List<com.ledgerly.app.data.db.DebtPaymentEntity>,
    goals: List<com.ledgerly.app.data.db.GoalEntity>,
    contributions: List<com.ledgerly.app.data.db.GoalContributionEntity>,
    currency: CurrencyInfo,
    isPro: Boolean,
    onDebts: () -> Unit,
    onGoals: () -> Unit,
) {
    val open = debts.filter { !com.ledgerly.app.domain.stats.Debts.isSettled(it, debtPayments) }
    val owedToYou = open.filter { it.direction == com.ledgerly.app.data.db.DebtDirection.LENT }
        .sumOf { com.ledgerly.app.domain.stats.Debts.remaining(it, debtPayments) }
    val youOwe = open.filter { it.direction == com.ledgerly.app.data.db.DebtDirection.BORROWED }
        .sumOf { com.ledgerly.app.domain.stats.Debts.remaining(it, debtPayments) }
    val debtLine = when {
        open.isEmpty() && debts.isEmpty() -> stringResource(R.string.home_debts_lent_or_borrowed)
        open.isEmpty() -> stringResource(R.string.home_debts_all_settled)
        youOwe > 0 && owedToYou == 0L -> stringResource(R.string.home_debts_you_owe, MoneyFormatter.compact(youOwe, currency))
        owedToYou > 0 && youOwe == 0L -> stringResource(R.string.home_debts_owed_to_you, MoneyFormatter.compact(owedToYou, currency))
        else -> pluralStringResource(R.plurals.home_debts_open, open.size, open.size)
    }
    val activeGoals = goals.filter { !it.archived }
    val goalLine = if (activeGoals.isEmpty()) stringResource(R.string.home_goals_empty) else {
        val saved = activeGoals.sumOf { com.ledgerly.app.domain.stats.Goals.saved(it, contributions) }
        val target = activeGoals.sumOf { it.targetMinor }.coerceAtLeast(1L)
        pluralStringResource(R.plurals.home_goals_progress, activeGoals.size, activeGoals.size, (saved * 100 / target).coerceIn(0L, 100L))
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        PlanTile(R.drawable.ph_hand_coins_duotone, stringResource(R.string.common_debts), debtLine, showPro = !isPro && debts.isEmpty(), onClick = onDebts, modifier = Modifier.weight(1f))
        PlanTile(R.drawable.ph_piggy_bank_duotone, stringResource(R.string.common_goals), goalLine, showPro = !isPro && goals.isEmpty(), onClick = onGoals, modifier = Modifier.weight(1f))
    }
}

@Composable
private fun PlanTile(
    @androidx.annotation.DrawableRes icon: Int,
    title: String,
    line: String,
    showPro: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = LedgerTheme.colors
    val openLabel = stringResource(R.string.home_open_x, title)
    Column(
        modifier
            .ledgerCard()
            .clickable(role = androidx.compose.ui.semantics.Role.Button, onClickLabel = openLabel, onClick = onClick)
            .padding(14.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(ImageVector.vectorResource(icon), null, tint = c.secondary, modifier = Modifier.size(20.dp))
            Spacer(Modifier.weight(1f))
            if (showPro) com.ledgerly.app.ui.screens.pro.ProBadge()
            else Icon(ImageVector.vectorResource(R.drawable.ph_caret_right_regular), null, tint = c.meta, modifier = Modifier.size(12.dp))
        }
        Spacer(Modifier.height(10.dp))
        Text(title, style = MaterialTheme.typography.titleSmall, color = c.ink)
        Text(line, style = MaterialTheme.typography.bodySmall, color = c.meta, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** Italic serif month switcher on the left, settings gear on the right (spec C8 Home). */
@Composable
private fun HomeTopBar(
    selected: YearMonth,
    onLabelClick: () -> Unit,
    onSettings: () -> Unit,
) {
    val c = LedgerTheme.colors
    val chooseMonthLabel = stringResource(R.string.home_choose_month)
    Row(
        modifier = Modifier.fillMaxWidth().padding(start = 4.dp, top = 8.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            modifier = Modifier
                .weight(1f)
                .clip(RoundedCornerShape(12.dp))
                .clickable(onClickLabel = chooseMonthLabel, onClick = onLabelClick)
                .padding(vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            val label = if (selected.year == YearMonth.now().year) selected.format(DateTimeFormatter.ofPattern("MMMM"))
            else selected.format(DateTimeFormatter.ofPattern("MMMM yyyy"))
            Text(label, style = LedgerType.monthTitle, color = c.ink, maxLines = 1)
            Icon(ImageVector.vectorResource(R.drawable.ph_caret_down_regular), null, tint = c.meta, modifier = Modifier.size(14.dp))
        }
        CircleIconButton(ImageVector.vectorResource(R.drawable.ph_gear_six_regular), stringResource(R.string.home_settings), onSettings)
    }
}

/**
 * Home hero (spec C7): spent this month, pace vs last month, and three stats. The all-time
 * balance moves to the "Net worth" row below, so the header month and hero always agree.
 */
@Composable
private fun BalanceCard(
    selectedMonth: YearMonth,
    period: Period,
    txs: List<TransactionWithCategory>,
    budgets: List<BudgetEntity>,
    currency: CurrencyInfo,
) {
    val c = LedgerTheme.colors
    val now = YearMonth.now()
    val isCurrent = selectedMonth == now
    val daysInMonth = selectedMonth.lengthOfMonth()
    val elapsed = if (isCurrent) java.time.LocalDate.now().dayOfMonth else daysInMonth
    val thisSeries = remember(txs, selectedMonth, elapsed) { Statistics.cumulativeDaily(txs, TxType.EXPENSE, selectedMonth, elapsed) }
    val lastMonth = selectedMonth.minusMonths(1)
    val lastSeries = remember(txs, lastMonth) { Statistics.cumulativeDaily(txs, TxType.EXPENSE, lastMonth) }

    val spent = thisSeries.lastOrNull() ?: 0L
    val earned = Statistics.income(txs, period)
    val lastAtSameDay = lastSeries.getOrNull((elapsed - 1).coerceAtMost(lastSeries.lastIndex)) ?: 0L
    val deltaPct = if (lastAtSameDay > 0) ((spent - lastAtSameDay) * 100 / lastAtSameDay) else null
    val lastLabel = lastMonth.format(DateTimeFormatter.ofPattern("MMM"))
    val deltaLabel = deltaPct?.let { stringResource(R.string.home_delta_vs_month, kotlin.math.abs(it), lastLabel) }

    val overall = budgets.firstOrNull { it.categoryId == null }?.amountMinor?.takeIf { it > 0 }
    val dailyAvg = if (elapsed > 0) spent / elapsed else 0L
    val earnedLabel = stringResource(R.string.common_earned)
    val dailyAvgLabel = stringResource(R.string.home_daily_avg)
    val leftToSpendLabel = stringResource(R.string.common_left_to_spend)
    val onPaceLabel = stringResource(R.string.home_on_pace_for)
    val netLabel = stringResource(R.string.home_net)
    val stats = buildList {
        add(HeroStat(earnedLabel, MoneyFormatter.format(earned, currency)))
        add(HeroStat(dailyAvgLabel, MoneyFormatter.format(dailyAvg, currency)))
        when {
            overall != null -> add(HeroStat(leftToSpendLabel, MoneyFormatter.format(overall - spent, currency)))
            isCurrent -> add(HeroStat(onPaceLabel, MoneyFormatter.compact(dailyAvg * daysInMonth, currency)))
            else -> add(HeroStat(netLabel, MoneyFormatter.format(earned - spent, currency)))
        }
    }

    HeroCard(
        eyebrow = if (isCurrent) stringResource(R.string.home_spent_this_month) else stringResource(R.string.home_spent_in_month, selectedMonth.format(DateTimeFormatter.ofPattern("MMMM"))),
        amountMinor = spent,
        currency = currency,
        thisMonth = thisSeries,
        lastMonth = lastSeries,
        daysInMonth = daysInMonth,
        deltaLabel = deltaLabel,
        deltaDown = (deltaPct ?: 0) <= 0,
        stats = stats,
    )

}

@Composable
private fun RecentActivityCard(
    txs: List<TransactionWithCategory>,
    currency: CurrencyInfo,
    darkTheme: Boolean,
    onAdd: () -> Unit,
    onEdit: (TransactionWithCategory) -> Unit,
    onSeeAll: () -> Unit,
) {
    if (txs.isEmpty()) {
        EmptyState(
            icon = Icons.AutoMirrored.Filled.ReceiptLong,
            title = stringResource(R.string.home_empty_title),
            message = stringResource(R.string.home_empty_message),
            actionLabel = stringResource(R.string.common_add_transaction),
            onAction = onAdd,
        )
        return
    }
    Column {
        com.ledgerly.app.ui.components.SectionHeader(title = stringResource(R.string.home_recent), actionLabel = stringResource(R.string.home_see_all), onAction = onSeeAll, inset = false, modifier = Modifier.padding(horizontal = 4.dp))
        com.ledgerly.app.ui.components.ListGroup {
            txs.take(5).forEachIndexed { index, tx ->
                TransactionRow(
                    tx = tx,
                    currency = currency,
                    onClick = { onEdit(tx) },
                    bordered = false,
                    showDate = true,
                    showDivider = index > 0,
                )
            }
        }
    }
}

/**
 * Budget status (spec C8 Home): with an overall budget, what's left and a safe daily amount;
 * otherwise a one-line nudge that can be dismissed for the session.
 */
@Composable
private fun BudgetStatusCard(
    selectedMonth: YearMonth,
    budgets: List<BudgetEntity>,
    txs: List<TransactionWithCategory>,
    currency: CurrencyInfo,
    onOpen: () -> Unit,
) {
    val c = LedgerTheme.colors
    var dismissed by rememberSaveable { mutableStateOf(false) }
    val overall = budgets.firstOrNull { it.categoryId == null }?.amountMinor?.takeIf { it > 0 }
    if (overall == null) {
        if (dismissed) return
        val dismissLabel = stringResource(R.string.home_dismiss)
        Row(
            Modifier
                .fillMaxWidth()
                .padding(top = 4.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(c.primaryContainer)
                .clickable(onClick = onOpen)
                .padding(start = 14.dp, top = 4.dp, bottom = 4.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Icon(ImageVector.vectorResource(R.drawable.ph_piggy_bank_regular), null, tint = c.onPrimaryContainer, modifier = Modifier.size(20.dp))
            Text(stringResource(R.string.home_set_monthly_budget), style = MaterialTheme.typography.titleSmall, color = c.onPrimaryContainer, modifier = Modifier.weight(1f))
            Box(
                Modifier.size(44.dp).clip(CircleShape).clickable(onClickLabel = dismissLabel) { dismissed = true },
                contentAlignment = Alignment.Center,
            ) {
                Icon(ImageVector.vectorResource(R.drawable.ph_x_regular), dismissLabel, tint = c.onPrimaryContainer, modifier = Modifier.size(16.dp))
            }
        }
        return
    }
    val period = Period(selectedMonth.atDay(1), selectedMonth.atEndOfMonth())
    val spent = Statistics.expense(txs, period)
    val left = overall - spent
    val isCurrent = selectedMonth == YearMonth.now()
    val daysLeft = if (isCurrent) selectedMonth.lengthOfMonth() - java.time.LocalDate.now().dayOfMonth + 1 else 0
    val fraction = (spent.toFloat() / overall).coerceAtLeast(0f)
    val barColor = when {
        fraction > 1f -> c.expense
        fraction >= 0.8f -> c.warning
        else -> c.pine
    }
    Column(
        Modifier
            .fillMaxWidth()
            .padding(top = 4.dp)
            .ledgerCard()
            .clickable(onClick = onOpen)
            .padding(16.dp),
    ) {
        Row(verticalAlignment = Alignment.Bottom) {
            Column(Modifier.weight(1f)) {
                Text(if (left >= 0) stringResource(R.string.common_left_to_spend) else stringResource(R.string.home_over_budget_by), style = MaterialTheme.typography.labelMedium, color = c.meta)
                MoneyText(kotlin.math.abs(left), currency, MaterialTheme.typography.titleLarge, color = if (left >= 0) c.ink else c.expense, mutedColor = c.meta)
            }
            if (isCurrent && left > 0 && daysLeft > 0) {
                Column(horizontalAlignment = Alignment.End) {
                    Text(stringResource(R.string.home_safe_per_day), style = MaterialTheme.typography.labelMedium, color = c.meta)
                    Text(MoneyFormatter.format(left / daysLeft, currency), style = MaterialTheme.typography.titleSmall, color = c.ink)
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        BudgetBar(fraction, barColor)
        Spacer(Modifier.height(8.dp))
        Text(
            if (isCurrent) pluralStringResource(R.plurals.home_budget_spent_of_days_left, daysLeft, MoneyFormatter.format(spent, currency), MoneyFormatter.format(overall, currency), daysLeft)
            else stringResource(R.string.home_budget_spent_of, MoneyFormatter.format(spent, currency), MoneyFormatter.format(overall, currency)),
            style = MaterialTheme.typography.bodySmall,
            color = c.meta,
        )
    }
}

/**
 * Net worth line plus a horizontal strip of account cards (spec C8 Home). Net worth is the sum
 * of account balances: opening balances + income − expenses ± adjustments; transfers cancel out.
 */
@Composable
private fun AccountsStrip(
    accounts: List<com.ledgerly.app.data.db.AccountEntity>,
    balances: Map<Long, Long>,
    netWorth: Long,
    currency: CurrencyInfo,
    onOpen: () -> Unit,
) {
    val c = LedgerTheme.colors
    val openAccountsLabel = stringResource(R.string.home_open_accounts)
    Column(Modifier.padding(top = 16.dp)) {
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable(onClickLabel = openAccountsLabel, onClick = onOpen).padding(horizontal = 4.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(stringResource(R.string.common_net_worth), style = MaterialTheme.typography.bodyMedium, color = c.secondary, modifier = Modifier.weight(1f))
            MoneyText(netWorth, currency, MaterialTheme.typography.titleMedium, color = if (netWorth < 0) c.expense else c.ink, mutedColor = c.secondary)
            Icon(ImageVector.vectorResource(R.drawable.ph_caret_right_regular), null, tint = c.meta, modifier = Modifier.padding(start = 4.dp).size(14.dp))
        }
        if (accounts.size > 1) {
            androidx.compose.foundation.lazy.LazyRow(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(vertical = 8.dp, horizontal = 2.dp),
            ) {
                items(accounts.size) { i ->
                    val a = accounts[i]
                    Column(
                        Modifier.width(148.dp).ledgerCard().clickable(onClick = onOpen).padding(14.dp),
                    ) {
                        CategoryTile(ImageVector.vectorResource(com.ledgerly.app.ui.screens.accounts.accountIcon(a.type)), categoryColor(a.colorArgb), size = 32.dp, iconSize = 17.dp)
                        Spacer(Modifier.height(10.dp))
                        Text(a.name, style = MaterialTheme.typography.bodySmall, color = c.meta, maxLines = 1)
                        MoneyText(balances[a.id] ?: 0L, if (a.currencyCode.equals(currency.code, true)) currency else com.ledgerly.app.domain.money.Currencies.resolve(a.currencyCode), com.ledgerly.app.ui.theme.LedgerType.rowAmount, color = c.ink, mutedColor = c.meta)
                    }
                }
            }
        }
    }
}

/** 8dp budget bar; when over, the fill is rescaled and a gap marks 100% (spec C7 progress bar). */
@Composable
fun BudgetBar(fraction: Float, color: Color, modifier: Modifier = Modifier) {
    val c = LedgerTheme.colors
    val animated by animateFloatAsState(fraction.coerceIn(0f, 1.25f), label = "budgetBar")
    Canvas(modifier.fillMaxWidth().height(8.dp)) {
        val r = CornerRadius(size.height / 2)
        drawRoundRect(if (c.isDark) Color.White.copy(alpha = 0.08f) else c.ink.copy(alpha = 0.07f), cornerRadius = r)
        val scale = if (animated > 1f) 1f / animated else 1f
        drawRoundRect(color, size = Size(size.width * animated * scale, size.height), cornerRadius = r)
        if (animated > 1f) {
            drawRect(c.card, topLeft = Offset(size.width * scale - 1.dp.toPx(), 0f), size = Size(2.dp.toPx(), size.height))
        }
    }
}

/** "Where it went": category tiles with their share of the month's spending; tap opens Activity filtered. */
@Composable
private fun WhereItWentCard(top: List<CatStat>, total: Long, currency: CurrencyInfo, onOpenCategory: (Long) -> Unit) {
    val c = LedgerTheme.colors
    Column(Modifier.padding(top = 12.dp)) {
        SectionHeader(stringResource(R.string.home_where_it_went), inset = false, modifier = Modifier.padding(horizontal = 4.dp))
        ListGroup {
            top.forEachIndexed { i, stat ->
                val color = categoryColor(stat.category.colorArgb)
                val share = if (total > 0) stat.amountMinor.toFloat() / total else 0f
                if (i > 0) LedgerRule(startInset = 68.dp)
                val showLabel = stringResource(R.string.home_show_category_transactions, stat.category.name)
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clickable(onClickLabel = showLabel) { onOpenCategory(stat.category.id) }
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    CategoryTile(IconCatalog.vectorFor(stat.category.icon, stat.category.name), color)
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(stat.category.name, style = MaterialTheme.typography.titleSmall, color = c.ink, modifier = Modifier.weight(1f))
                            MoneyText(stat.amountMinor, currency, LedgerType.rowAmount, color = c.ink, mutedColor = c.meta)
                        }
                        Spacer(Modifier.height(6.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            BudgetBar(share, color, Modifier.weight(1f))
                            Spacer(Modifier.width(10.dp))
                            Text("${(share * 100).toInt()}%", style = MaterialTheme.typography.labelMedium, color = c.meta)
                        }
                    }
                }
            }
        }
    }
}
