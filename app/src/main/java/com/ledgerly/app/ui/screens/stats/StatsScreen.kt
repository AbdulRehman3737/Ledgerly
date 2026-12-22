package com.ledgerly.app.ui.screens.stats

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ledgerly.app.R
import com.ledgerly.app.data.db.TransactionWithCategory
import com.ledgerly.app.domain.icons.IconCatalog
import com.ledgerly.app.domain.model.TxType
import com.ledgerly.app.domain.money.CurrencyInfo
import com.ledgerly.app.domain.money.MoneyFormatter
import com.ledgerly.app.domain.stats.CatStat
import com.ledgerly.app.domain.stats.Statistics
import com.ledgerly.app.domain.time.Period
import com.ledgerly.app.domain.time.PeriodType
import com.ledgerly.app.domain.time.Periods
import com.ledgerly.app.ui.LedgerViewModel
import com.ledgerly.app.ui.components.CategoryTile
import com.ledgerly.app.ui.components.DatePickerDialog
import com.ledgerly.app.ui.components.DonutChart
import com.ledgerly.app.ui.components.DonutSlice
import com.ledgerly.app.ui.components.EmptyState
import com.ledgerly.app.ui.components.FractionBar
import com.ledgerly.app.ui.components.IncomeExpenseBars
import com.ledgerly.app.ui.components.LedgerRule
import com.ledgerly.app.ui.components.LedgerSheet
import com.ledgerly.app.ui.components.ListGroup
import com.ledgerly.app.ui.components.MoneyText
import com.ledgerly.app.ui.components.PaceChart
import com.ledgerly.app.ui.components.PeriodPill
import com.ledgerly.app.ui.components.SectionHeader
import com.ledgerly.app.ui.components.categoryColor
import com.ledgerly.app.ui.components.ledgerCard
import com.ledgerly.app.ui.theme.LedgerTheme
import com.ledgerly.app.ui.theme.LedgerType
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter

/**
 * Insights (spec C8): period pill; Spent / Earned / Saved tiles; spending pace vs last month;
 * adaptive income-vs-expense bars; category donut + ranked list (tap → that category's activity);
 * income by category.
 */
@Composable
fun StatsScreen(
    vm: LedgerViewModel,
    darkTheme: Boolean,
    onOpenCategory: (Long) -> Unit = {},
) {
    val c = LedgerTheme.colors
    val txs by vm.statsTransactions.collectAsStateWithLifecycle()
    val currency = vm.currency()

    var periodType by rememberSaveable { mutableStateOf(PeriodType.THIS_MONTH) }
    var customStart by rememberSaveable { mutableStateOf<Long?>(null) }
    var customEnd by rememberSaveable { mutableStateOf<Long?>(null) }
    var showPeriodSheet by remember { mutableStateOf(false) }
    var selectedSlice by remember { mutableStateOf<Int?>(null) }
    var showRecap by remember { mutableStateOf(false) }
    val isPro by vm.isPro.collectAsStateWithLifecycle()
    val gate = com.ledgerly.app.ui.screens.pro.rememberProGate(vm)

    val period = Periods.of(periodType, customStart = customStart?.let(LocalDate::ofEpochDay), customEnd = customEnd?.let(LocalDate::ofEpochDay))
    val spent = Statistics.expense(txs, period)
    val earned = Statistics.income(txs, period)
    val savedPct = if (earned > 0) ((earned - spent) * 100 / earned) else null
    val expenseCats = remember(txs, period) { Statistics.categoryBreakdown(txs, TxType.EXPENSE, period) }
    val incomeCats = remember(txs, period) { Statistics.categoryBreakdown(txs, TxType.INCOME, period) }
    val buckets = remember(txs, period) { Statistics.buckets(txs, period) }
    val periodLabel = when (periodType) {
        PeriodType.CUSTOM -> period.start.format(DateTimeFormatter.ofPattern("d MMM")) + " – " + period.endInclusive.format(DateTimeFormatter.ofPattern("d MMM yyyy"))
        else -> periodType.displayName
    }

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp)) {
        item {
            Row(Modifier.fillMaxWidth().padding(start = 4.dp, top = 12.dp, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.stats_title), style = MaterialTheme.typography.displaySmall, color = c.ink, modifier = Modifier.weight(1f))
                PeriodPill(periodLabel, onClick = { showPeriodSheet = true })
            }
        }
        if (txs.isEmpty()) {
            item {
                EmptyState(
                    icon = ImageVector.vectorResource(R.drawable.ph_chart_donut_regular),
                    title = stringResource(R.string.stats_empty_title),
                    message = stringResource(R.string.stats_empty_message),
                )
            }
            return@LazyColumn
        }
        item {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                SummaryTile(stringResource(R.string.common_spent), MoneyFormatter.compact(spent, currency), Modifier.weight(1f))
                SummaryTile(stringResource(R.string.common_earned), MoneyFormatter.compact(earned, currency), Modifier.weight(1f), valueColor = c.income)
                SummaryTile(stringResource(R.string.stats_saved), savedPct?.let { "$it%" } ?: "—", Modifier.weight(1f), valueColor = if ((savedPct ?: 0) < 0) c.expense else c.ink)
            }
        }

        val insights = com.ledgerly.app.domain.stats.InsightsEngine.generate(txs) { MoneyFormatter.format(it, currency) }
        if (periodType == PeriodType.THIS_MONTH && insights.isNotEmpty()) {
            item {
                Column(Modifier.padding(top = 28.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    SectionHeader(stringResource(R.string.stats_for_you), inset = false, modifier = Modifier.padding(horizontal = 4.dp))
                    // Free shows the top card (the same one Home shows); Pro shows them all.
                    insights.take(if (isPro) 4 else 1).forEach { com.ledgerly.app.ui.components.InsightCard(it) }
                    val more = insights.take(4).size - 1
                    if (!isPro && more > 0) {
                        com.ledgerly.app.ui.screens.pro.ProTeaser(
                            title = pluralStringResource(R.plurals.stats_more_insights, more, more),
                            line = stringResource(R.string.stats_pro_teaser_line),
                            onClick = { gate.show(com.ledgerly.app.ui.screens.pro.ProFeature.INSIGHTS) },
                        )
                    }
                }
            }
        }
        item {
            Text(
                stringResource(if (isPro) R.string.stats_share_recap else R.string.stats_share_recap_pro, YearMonth.from(period.start).format(DateTimeFormatter.ofPattern("MMMM"))),
                style = MaterialTheme.typography.labelLarge,
                color = c.secondary,
                modifier = Modifier.padding(top = 14.dp).clip(CircleShape).clickable { gate.require(com.ledgerly.app.ui.screens.pro.ProFeature.INSIGHTS) { showRecap = true } }.padding(horizontal = 8.dp, vertical = 8.dp),
            )
        }

        // Spending pace (single-month periods)
        val month = YearMonth.from(period.start)
        if (period.start == month.atDay(1) && period.endInclusive == month.atEndOfMonth()) {
            item {
                val isCurrent = month == YearMonth.now()
                val through = if (isCurrent) LocalDate.now().dayOfMonth else month.lengthOfMonth()
                Column(Modifier.padding(top = 28.dp)) {
                    SectionHeader(stringResource(R.string.stats_spending_pace), inset = false, modifier = Modifier.padding(horizontal = 4.dp))
                    Column(Modifier.fillMaxWidth().ledgerCard().padding(16.dp)) {
                        Text(stringResource(R.string.stats_cumulative_vs, month.minusMonths(1).format(DateTimeFormatter.ofPattern("MMMM"))), style = MaterialTheme.typography.bodySmall, color = c.meta)
                        Spacer(Modifier.height(12.dp))
                        PaceChart(
                            thisMonth = Statistics.cumulativeDaily(txs, TxType.EXPENSE, month, through),
                            lastMonth = Statistics.cumulativeDaily(txs, TxType.EXPENSE, month.minusMonths(1)),
                            daysInMonth = month.lengthOfMonth(),
                            currency = currency,
                            lineColor = c.pine,
                            todayColor = c.champagne,
                            modifier = Modifier.fillMaxWidth().height(120.dp),
                        )
                    }
                }
            }
        }

        item {
            Column(Modifier.padding(top = 28.dp)) {
                SectionHeader(stringResource(R.string.stats_income_and_expenses), inset = false, modifier = Modifier.padding(horizontal = 4.dp))
                Column(Modifier.fillMaxWidth().ledgerCard().padding(16.dp)) {
                    IncomeExpenseBars(buckets, currency)
                }
            }
        }

        if (expenseCats.isNotEmpty()) {
            item {
                Column(Modifier.padding(top = 28.dp)) {
                    SectionHeader(stringResource(R.string.stats_spending_by_category), inset = false, modifier = Modifier.padding(horizontal = 4.dp))
                    CategoryBreakdown(expenseCats, spent, currency, selectedSlice, { selectedSlice = it }, onOpenCategory)
                }
            }
        }
        if (incomeCats.isNotEmpty()) {
            item {
                Column(Modifier.padding(top = 28.dp)) {
                    SectionHeader(stringResource(R.string.stats_income_by_category), inset = false, modifier = Modifier.padding(horizontal = 4.dp))
                    CategoryList(incomeCats, earned, currency, onOpenCategory)
                }
            }
        }
    }

    if (showRecap) {
        val m = YearMonth.from(period.start)
        val mp = com.ledgerly.app.domain.time.Period(m.atDay(1), m.atEndOfMonth())
        val monthTx = txs.filter { mp.contains(it.transaction.dateEpochDay) }
        val lastDay = if (m == YearMonth.now()) LocalDate.now().dayOfMonth else m.lengthOfMonth()
        val spendDays = monthTx.filter { it.transaction.type == TxType.EXPENSE }.map { it.transaction.dateEpochDay }.toSet().size
        com.ledgerly.app.ui.components.RecapSheet(
            month = m,
            spent = Statistics.expense(txs, mp),
            earned = Statistics.income(txs, mp),
            top = Statistics.topCategories(txs, TxType.EXPENSE, 3, mp),
            quietDays = (lastDay - spendDays).coerceAtLeast(0),
            currency = currency,
            onDismiss = { showRecap = false },
        )
    }

    if (showPeriodSheet) {
        PeriodTypeSheet(
            selected = periodType,
            onSelect = { periodType = it; selectedSlice = null; showPeriodSheet = false },
            onCustom = { start, end -> customStart = start.toEpochDay(); customEnd = end.toEpochDay(); periodType = PeriodType.CUSTOM; showPeriodSheet = false },
            onDismiss = { showPeriodSheet = false },
        )
    }
}

@Composable
private fun SummaryTile(label: String, value: String, modifier: Modifier, valueColor: androidx.compose.ui.graphics.Color = LedgerTheme.colors.ink) {
    val c = LedgerTheme.colors
    Column(modifier.ledgerCard().padding(horizontal = 14.dp, vertical = 12.dp)) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = c.meta)
        Spacer(Modifier.height(2.dp))
        Text(value, style = MaterialTheme.typography.titleLarge, color = valueColor, maxLines = 1)
    }
}

@Composable
private fun CategoryBreakdown(
    stats: List<CatStat>,
    total: Long,
    currency: CurrencyInfo,
    selected: Int?,
    onSelect: (Int?) -> Unit,
    onOpenCategory: (Long) -> Unit,
) {
    val c = LedgerTheme.colors
    val top = stats.take(6)
    val rest = stats.drop(6).sumOf { it.amountMinor }
    val otherLabel = stringResource(R.string.stats_other)
    val slices = top.map { DonutSlice(categoryColor(it.category.colorArgb), it.amountMinor.toFloat(), it.category.name) } +
        if (rest > 0) listOf(DonutSlice(c.meta, rest.toFloat(), otherLabel)) else emptyList()
    Column(Modifier.fillMaxWidth().ledgerCard().padding(vertical = 16.dp)) {
        val sel = selected?.let { top.getOrNull(it) }
        DonutChart(
            slices = slices,
            size = 168.dp,
            stroke = 16.dp,
            centerLabel = sel?.category?.name ?: stringResource(R.string.stats_total),
            centerValue = MoneyFormatter.compact(sel?.amountMinor ?: total, currency),
            selected = selected,
            onSelect = onSelect,
            modifier = Modifier.align(Alignment.CenterHorizontally),
        )
        Spacer(Modifier.height(12.dp))
        stats.take(8).forEachIndexed { i, stat ->
            if (i > 0) LedgerRule(startInset = 68.dp)
            CategoryLine(stat, total, currency, highlighted = selected == null || selected == i) { onOpenCategory(stat.category.id) }
        }
    }
}

@Composable
private fun CategoryList(stats: List<CatStat>, total: Long, currency: CurrencyInfo, onOpenCategory: (Long) -> Unit) {
    ListGroup {
        stats.take(8).forEachIndexed { i, stat ->
            if (i > 0) LedgerRule(startInset = 68.dp)
            CategoryLine(stat, total, currency, highlighted = true) { onOpenCategory(stat.category.id) }
        }
    }
}

@Composable
private fun CategoryLine(stat: CatStat, total: Long, currency: CurrencyInfo, highlighted: Boolean, onClick: () -> Unit) {
    val c = LedgerTheme.colors
    val color = categoryColor(stat.category.colorArgb)
    val share = if (total > 0) stat.amountMinor.toFloat() / total else 0f
    val showLabel = stringResource(R.string.stats_show_category_transactions, stat.category.name)
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(onClickLabel = showLabel, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CategoryTile(IconCatalog.vectorFor(stat.category.icon, stat.category.name), if (highlighted) color else color.copy(alpha = 0.4f))
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(stat.category.name, style = MaterialTheme.typography.titleSmall, color = c.ink, modifier = Modifier.weight(1f))
                MoneyText(stat.amountMinor, currency, LedgerType.rowAmount, color = c.ink, mutedColor = c.meta)
            }
            Spacer(Modifier.height(6.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                FractionBar(share, color, Modifier.weight(1f), height = 6.dp)
                Spacer(Modifier.width(10.dp))
                Text("${(share * 100).toInt()}%", style = MaterialTheme.typography.labelMedium, color = c.meta)
            }
        }
    }
}

@Composable
private fun PeriodTypeSheet(
    selected: PeriodType,
    onSelect: (PeriodType) -> Unit,
    onCustom: (LocalDate, LocalDate) -> Unit,
    onDismiss: () -> Unit,
) {
    val c = LedgerTheme.colors
    var pickStart by remember { mutableStateOf(false) }
    var start by remember { mutableStateOf<LocalDate?>(null) }
    var pickEnd by remember { mutableStateOf(false) }
    LedgerSheet(onDismiss = onDismiss) {
        Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 20.dp).padding(bottom = 16.dp)) {
            Text(stringResource(R.string.stats_period), style = MaterialTheme.typography.headlineMedium, color = c.ink)
            Spacer(Modifier.height(12.dp))
            PeriodType.entries.forEach { t ->
                val active = t == selected
                Text(
                    if (t == PeriodType.CUSTOM) stringResource(R.string.stats_custom_range) else t.displayName,
                    style = MaterialTheme.typography.bodyLarge,
                    color = if (active) c.onAction else c.ink,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 3.dp)
                        .clip(CircleShape)
                        .background(if (active) c.action else c.fill)
                        .clickable(role = Role.RadioButton) { if (t == PeriodType.CUSTOM) pickStart = true else onSelect(t) }
                        .padding(horizontal = 18.dp, vertical = 12.dp),
                )
            }
        }
    }
    if (pickStart) {
        DatePickerDialog(onDateSelected = { start = it; pickEnd = true }, onDismiss = { pickStart = false }, initialDate = LocalDate.now().minusDays(29))
    }
    if (pickEnd && start != null) {
        DatePickerDialog(onDateSelected = { end -> onCustom(start!!, end) }, onDismiss = { pickEnd = false }, initialDate = LocalDate.now())
    }
}

