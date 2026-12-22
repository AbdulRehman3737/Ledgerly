package com.ledgerly.app.ui.screens.history

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberSwipeToDismissBoxState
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ledgerly.app.R
import com.ledgerly.app.data.db.CategoryEntity
import com.ledgerly.app.data.db.TransactionWithCategory
import com.ledgerly.app.domain.model.TxType
import com.ledgerly.app.domain.money.CurrencyInfo
import com.ledgerly.app.domain.money.MoneyFormatter
import com.ledgerly.app.domain.money.SignMode
import com.ledgerly.app.ui.LedgerViewModel
import com.ledgerly.app.ui.components.CategoryChoice
import com.ledgerly.app.ui.components.CircleIconButton
import com.ledgerly.app.ui.components.EmptyState
import com.ledgerly.app.ui.components.FilterTabs
import com.ledgerly.app.ui.components.LedgerSheet
import com.ledgerly.app.ui.components.ListGroup
import com.ledgerly.app.ui.components.MonthPickerSheet
import com.ledgerly.app.ui.components.PeriodPill
import com.ledgerly.app.ui.components.PrimaryButton
import com.ledgerly.app.ui.components.SearchField
import com.ledgerly.app.ui.components.SecondaryButton
import com.ledgerly.app.ui.components.TransactionRow
import com.ledgerly.app.ui.components.dayLabel
import com.ledgerly.app.ui.theme.LedgerTheme
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter

enum class SortMode(@androidx.annotation.StringRes val label: Int) {
    NEWEST(R.string.history_sort_newest),
    OLDEST(R.string.history_sort_oldest),
    AMOUNT_DESC(R.string.history_sort_largest),
    AMOUNT_ASC(R.string.history_sort_smallest),
}

private data class DayGroup(
    val dateEpochDay: Long,
    val items: List<TransactionWithCategory>,
    val transfers: List<com.ledgerly.app.data.db.TransferEntity> = emptyList(),
)

/**
 * Activity (spec C8): serif title with search, filter and calendar buttons; a period pill with
 * month totals; type tabs; days as sticky headers over grouped cards. Long-press starts
 * multi-select (delete, change category). Calendar mode shows daily spend per date.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun HistoryScreen(
    vm: LedgerViewModel,
    darkTheme: Boolean,
    onAdd: () -> Unit,
    onEdit: (TransactionWithCategory) -> Unit,
    snack: (message: String, actionLabel: String?, onAction: (() -> Unit)?) -> Unit,
    onOpen: ((TransactionWithCategory) -> Unit)? = null,
    initialCategoryId: Long? = null,
) {
    val c = LedgerTheme.colors
    val haptics = LocalHapticFeedback.current
    val allTxs by vm.statsTransactions.collectAsStateWithLifecycle()
    // Writes must always use the stored rows, never the base-currency view used for display.
    val rawTxs by vm.transactions.collectAsStateWithLifecycle()
    val rawById = remember(rawTxs) { rawTxs.associate { it.transaction.id to it.transaction } }
    val categoriesAll by vm.categoriesAll.collectAsStateWithLifecycle()
    val allTransfers by vm.transfers.collectAsStateWithLifecycle()
    val accounts by vm.accounts.collectAsStateWithLifecycle()
    val accountNames = accounts.associate { it.id to it.name }
    val multiAccount = accounts.count { !it.archived } > 1
    var openTransfer by remember { mutableStateOf<com.ledgerly.app.data.db.TransferEntity?>(null) }
    val currency = vm.currency()

    var query by rememberSaveable { mutableStateOf("") }
    var searching by rememberSaveable { mutableStateOf(false) }
    var typeIndex by rememberSaveable { mutableStateOf(0) }
    var sortMode by rememberSaveable { mutableStateOf(SortMode.NEWEST) }
    var monthKey by rememberSaveable { mutableStateOf(YearMonth.now().toString()) }
    var allTime by rememberSaveable { mutableStateOf(false) }
    var categoryIds by rememberSaveable { mutableStateOf(initialCategoryId?.let { listOf(it) } ?: emptyList<Long>()) }
    var calendar by rememberSaveable { mutableStateOf(false) }
    var selectedDay by rememberSaveable { mutableStateOf<Long?>(null) }
    var selection by remember { mutableStateOf(setOf<Long>()) }
    var showMonthSheet by remember { mutableStateOf(false) }
    var showFilterSheet by remember { mutableStateOf(false) }
    var showRecategorize by remember { mutableStateOf(false) }

    val month = YearMonth.parse(monthKey)
    val firstMonth = remember(allTxs) { allTxs.minOfOrNull { it.transaction.dateEpochDay }?.let { YearMonth.from(LocalDate.ofEpochDay(it)) } }
    val type = when (typeIndex) { 1 -> TxType.EXPENSE; 2 -> TxType.INCOME; else -> null }
    val transfersOnly = typeIndex == 3

    val inPeriod = remember(allTxs, monthKey, allTime) {
        if (allTime) allTxs else allTxs.filter { YearMonth.from(LocalDate.ofEpochDay(it.transaction.dateEpochDay)) == month }
    }
    val filtered = remember(inPeriod, type, categoryIds, query, sortMode, selectedDay) {
        val q = query.trim()
        inPeriod.asSequence()
            .filter { type == null || it.transaction.type == type }
            .filter { categoryIds.isEmpty() || it.transaction.categoryId in categoryIds }
            .filter { selectedDay == null || it.transaction.dateEpochDay == selectedDay }
            .filter {
                q.isEmpty() || it.transaction.note.contains(q, ignoreCase = true) ||
                    it.category?.name?.contains(q, ignoreCase = true) == true ||
                    MoneyFormatter.format(it.transaction.amountMinor, currency, SignMode.NONE).contains(q)
            }
            .toList()
            .let { list ->
                when (sortMode) {
                    SortMode.NEWEST -> list.sortedWith(compareByDescending<TransactionWithCategory> { it.transaction.dateEpochDay }.thenByDescending { it.transaction.createdAt })
                    SortMode.OLDEST -> list.sortedWith(compareBy<TransactionWithCategory> { it.transaction.dateEpochDay }.thenBy { it.transaction.createdAt })
                    SortMode.AMOUNT_DESC -> list.sortedByDescending { it.transaction.amountMinor }
                    SortMode.AMOUNT_ASC -> list.sortedBy { it.transaction.amountMinor }
                }
            }
    }
    val byDay = sortMode == SortMode.NEWEST || sortMode == SortMode.OLDEST
    // Transfers and adjustments appear under "All" and "Transfers" (never as income or spending).
    val shownTransfers = remember(allTransfers, monthKey, allTime, typeIndex, query, categoryIds, selectedDay, accountNames) {
        if ((typeIndex != 0 && typeIndex != 3) || categoryIds.isNotEmpty()) emptyList()
        else allTransfers.filter { t ->
            (allTime || YearMonth.from(LocalDate.ofEpochDay(t.dateEpochDay)) == month) &&
                (selectedDay == null || t.dateEpochDay == selectedDay) &&
                (query.isBlank() || t.note.contains(query.trim(), ignoreCase = true) ||
                    accountNames[t.fromAccountId]?.contains(query.trim(), ignoreCase = true) == true ||
                    accountNames[t.toAccountId]?.contains(query.trim(), ignoreCase = true) == true)
        }
    }
    val groups = remember(filtered, byDay, shownTransfers, transfersOnly) {
        val txs = if (transfersOnly) emptyList() else filtered
        if (!byDay) listOf(DayGroup(-1, txs, shownTransfers))
        else {
            val days = (txs.map { it.transaction.dateEpochDay } + shownTransfers.map { it.dateEpochDay }).distinct()
                .let { if (sortMode == SortMode.OLDEST) it.sorted() else it.sortedDescending() }
            val txByDay = txs.groupBy { it.transaction.dateEpochDay }
            val trByDay = shownTransfers.groupBy { it.dateEpochDay }
            days.map { d -> DayGroup(d, txByDay[d].orEmpty(), trByDay[d].orEmpty()) }
        }
    }
    val moneyIn = inPeriod.filter { it.transaction.type == TxType.INCOME }.sumOf { it.transaction.amountMinor }
    val moneyOut = inPeriod.filter { it.transaction.type == TxType.EXPENSE }.sumOf { it.transaction.amountMinor }
    val filterCount = categoryIds.size + (if (sortMode != SortMode.NEWEST) 1 else 0)

    val context = LocalContext.current
    val txDeletedMsg = stringResource(R.string.common_transaction_deleted)
    val undoLabel = stringResource(R.string.common_undo)

    fun delete(tx: TransactionWithCategory) {
        vm.deleteTransaction(tx.transaction.id)
        val raw = rawById[tx.transaction.id] ?: tx.transaction
        snack(txDeletedMsg, undoLabel) { vm.restoreTransaction(raw) }
    }

    Column(Modifier.fillMaxSize()) {
        // Header (or selection bar)
        AnimatedContent(selection.isNotEmpty(), transitionSpec = { fadeIn() togetherWith fadeOut() }, label = "header") { selecting ->
            if (selecting) {
                Row(
                    Modifier.fillMaxWidth().padding(start = 20.dp, end = 16.dp, top = 12.dp, bottom = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    CircleIconButton(ImageVector.vectorResource(R.drawable.ph_x_regular), stringResource(R.string.history_cancel_selection), { selection = emptySet() })
                    Spacer(Modifier.width(12.dp))
                    Text(pluralStringResource(R.plurals.history_selected_count, selection.size, selection.size), style = MaterialTheme.typography.titleMedium, color = c.ink, modifier = Modifier.weight(1f))
                    CircleIconButton(ImageVector.vectorResource(R.drawable.ph_tag_regular), stringResource(R.string.history_change_category), { showRecategorize = true })
                    Spacer(Modifier.width(8.dp))
                    CircleIconButton(ImageVector.vectorResource(R.drawable.ph_trash_regular), stringResource(R.string.history_delete_selected), {
                        val gone = selection.mapNotNull { rawById[it] }
                        gone.forEach { vm.deleteTransaction(it.id) }
                        selection = emptySet()
                        snack(context.resources.getQuantityString(R.plurals.history_deleted_count, gone.size, gone.size), undoLabel) { gone.forEach { vm.restoreTransaction(it) } }
                    })
                }
            } else {
                Row(
                    Modifier.fillMaxWidth().padding(start = 20.dp, end = 16.dp, top = 12.dp, bottom = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(stringResource(R.string.history_title), style = MaterialTheme.typography.displaySmall, color = c.ink, modifier = Modifier.weight(1f))
                    CircleIconButton(ImageVector.vectorResource(R.drawable.ph_magnifying_glass_regular), stringResource(R.string.history_search), { searching = !searching; if (!searching) query = "" })
                    Spacer(Modifier.width(8.dp))
                    CircleIconButton(ImageVector.vectorResource(R.drawable.ph_sliders_horizontal_regular), stringResource(R.string.history_filter_and_sort), { showFilterSheet = true }, badge = filterCount > 0)
                    Spacer(Modifier.width(8.dp))
                    CircleIconButton(
                        ImageVector.vectorResource(if (calendar) R.drawable.ph_list_bullets_regular else R.drawable.ph_calendar_blank_regular),
                        if (calendar) stringResource(R.string.history_show_list) else stringResource(R.string.history_show_calendar),
                        { calendar = !calendar; selectedDay = null; if (calendar) allTime = false },
                    )
                }
            }
        }

        AnimatedVisibility(searching) {
            SearchField(query, { query = it }, stringResource(R.string.history_search_placeholder), Modifier.padding(horizontal = 16.dp).padding(bottom = 8.dp))
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp),
        ) {
            item(key = "period") {
                Row(Modifier.fillMaxWidth().padding(bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    PeriodPill(
                        label = if (allTime) stringResource(R.string.common_all_time) else month.format(DateTimeFormatter.ofPattern(if (month.year == YearMonth.now().year) "MMMM" else "MMMM yyyy")),
                        onClick = { showMonthSheet = true },
                        onPrevious = if (allTime) null else ({ monthKey = month.minusMonths(1).toString(); selectedDay = null }),
                        onNext = if (allTime || month >= YearMonth.now()) null else ({ monthKey = month.plusMonths(1).toString(); selectedDay = null }),
                    )
                }
                Row(Modifier.fillMaxWidth().padding(start = 4.dp, bottom = 12.dp), horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                    Column {
                        Text(stringResource(R.string.common_money_in), style = MaterialTheme.typography.labelMedium, color = c.secondary)
                        Text(MoneyFormatter.format(moneyIn, currency), style = MaterialTheme.typography.titleLarge, color = c.income)
                    }
                    Column {
                        Text(stringResource(R.string.common_money_out), style = MaterialTheme.typography.labelMedium, color = c.secondary)
                        Text(MoneyFormatter.format(moneyOut, currency), style = MaterialTheme.typography.titleLarge, color = c.ink)
                    }
                }
                val tabAll = stringResource(R.string.common_all)
                val tabExpenses = stringResource(R.string.common_expenses)
                val tabIncome = stringResource(R.string.common_income)
                val tabTransfers = stringResource(R.string.history_tab_transfers)
                FilterTabs(if (allTransfers.isNotEmpty()) listOf(tabAll, tabExpenses, tabIncome, tabTransfers) else listOf(tabAll, tabExpenses, tabIncome), typeIndex, { typeIndex = it }, Modifier.padding(bottom = 6.dp))
            }

            if (calendar && !allTime) {
                item(key = "calendar") {
                    CalendarMonth(
                        month = month,
                        txs = inPeriod,
                        currency = currency,
                        selectedDay = selectedDay,
                        onSelectDay = { selectedDay = if (selectedDay == it) null else it },
                    )
                }
            }

            if (groups.all { it.items.isEmpty() && it.transfers.isEmpty() }) {
                item(key = "empty") {
                    EmptyState(
                        icon = ImageVector.vectorResource(if (allTxs.isEmpty()) R.drawable.ph_receipt_regular else R.drawable.ph_magnifying_glass_regular),
                        title = if (allTxs.isEmpty()) stringResource(R.string.history_empty_title) else stringResource(R.string.history_no_match_title),
                        message = if (allTxs.isEmpty()) stringResource(R.string.history_empty_message)
                        else stringResource(R.string.history_no_match_message),
                        actionLabel = if (allTxs.isEmpty()) stringResource(R.string.common_add_transaction) else null,
                        onAction = if (allTxs.isEmpty()) onAdd else null,
                    )
                }
            }

            var lastMonth: YearMonth? = null
            groups.forEach { group ->
                if (group.items.isEmpty() && group.transfers.isEmpty()) return@forEach
                if (allTime && byDay) {
                    val gm = YearMonth.from(LocalDate.ofEpochDay(group.dateEpochDay))
                    if (gm != lastMonth) {
                        lastMonth = gm
                        item(key = "m_$gm") { MonthDivider(gm, allTxs, currency) }
                    }
                }
                if (byDay) {
                    stickyHeader(key = "h_${group.dateEpochDay}") {
                        val net = group.items.sumOf { if (it.transaction.type == TxType.INCOME) it.transaction.amountMinor else -it.transaction.amountMinor }
                        Row(
                            Modifier.fillMaxWidth().background(c.canvas).padding(start = 4.dp, end = 4.dp, top = 14.dp, bottom = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(dayLabel(androidx.compose.ui.platform.LocalContext.current, group.dateEpochDay), style = MaterialTheme.typography.labelMedium, color = c.secondary, modifier = Modifier.weight(1f))
                            Text(MoneyFormatter.format(net, currency, SignMode.ALWAYS), style = MaterialTheme.typography.labelMedium, color = c.secondary)
                        }
                    }
                }
                item(key = "g_${group.dateEpochDay}_${group.items.firstOrNull()?.transaction?.id}_${group.transfers.firstOrNull()?.id}") {
                    ListGroup(Modifier.padding(top = if (byDay) 0.dp else 12.dp)) {
                        group.items.forEachIndexed { index, tx ->
                            val selectMode = selection.isNotEmpty()
                            SwipeRow(enabled = !selectMode, onDelete = { delete(tx) }) {
                                TransactionRow(
                                    tx = tx,
                                    currency = currency,
                                    bordered = false,
                                    showDivider = index > 0,
                                    showDate = !byDay,
                                    selected = tx.transaction.id in selection,
                                    onClick = {
                                        if (selectMode) {
                                            selection = selection.toggle(tx.transaction.id)
                                        } else {
                                            (onOpen ?: onEdit)(tx)
                                        }
                                    },
                                    onLongClick = {
                                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                        selection = selection.toggle(tx.transaction.id)
                                    },
                                    accountName = if (multiAccount) accountNames[tx.transaction.accountId] else null,
                                )
                            }
                        }
                        group.transfers.forEachIndexed { index, t ->
                            com.ledgerly.app.ui.components.TransferRow(
                                transfer = t,
                                fromName = accountNames[t.fromAccountId],
                                toName = accountNames[t.toAccountId],
                                currency = currency,
                                showDivider = index > 0 || group.items.isNotEmpty(),
                                showDate = !byDay,
                                onClick = { openTransfer = t },
                            )
                        }
                    }
                }
            }
        }
    }

    openTransfer?.let { t ->
        val transferDeletedMsg = stringResource(
            if (t.kind == com.ledgerly.app.data.db.TransferKind.ADJUSTMENT) R.string.history_adjustment_deleted else R.string.history_transfer_deleted,
        )
        com.ledgerly.app.ui.components.TransferSheet(
            transfer = t,
            fromName = accountNames[t.fromAccountId],
            toName = accountNames[t.toAccountId],
            currency = currency,
            onDelete = {
                vm.deleteTransfer(t)
                openTransfer = null
                snack(transferDeletedMsg, undoLabel) { vm.restoreTransfer(t) }
            },
            onDismiss = { openTransfer = null },
        )
    }

    if (showMonthSheet) {
        MonthPickerSheet(
            firstMonth = firstMonth,
            selected = if (allTime) null else month,
            allowAllTime = true,
            onSelect = { m ->
                if (m == null) allTime = true else { allTime = false; monthKey = m.toString() }
                selectedDay = null
                showMonthSheet = false
            },
            onDismiss = { showMonthSheet = false },
        )
    }
    if (showFilterSheet) {
        FilterSheet(
            categories = categoriesAll.filter { type == null || it.type == type },
            selectedIds = categoryIds,
            sortMode = sortMode,
            onApply = { ids, sort -> categoryIds = ids; sortMode = sort; showFilterSheet = false },
            onDismiss = { showFilterSheet = false },
        )
    }
    if (showRecategorize) {
        val chosen = allTxs.filter { it.transaction.id in selection }
        val types = chosen.map { it.transaction.type }.distinct()
        if (types.size != 1) {
            showRecategorize = false
            snack(stringResource(R.string.history_recategorize_mixed), null, null)
        } else {
            RecategorizeSheet(
                categories = categoriesAll.filter { it.type == types.first() && !it.archived },
                onSelect = { cat ->
                    val rawChosen = chosen.mapNotNull { rawById[it.transaction.id] }
                    rawChosen.forEach { vm.updateTransaction(it.copy(categoryId = cat.id)) }
                    snack(context.resources.getQuantityString(R.plurals.history_moved_to_category, rawChosen.size, rawChosen.size, cat.name), undoLabel) { rawChosen.forEach { vm.updateTransaction(it) } }
                    selection = emptySet()
                    showRecategorize = false
                },
                onDismiss = { showRecategorize = false },
            )
        }
    }
}

private fun Set<Long>.toggle(id: Long) = if (id in this) this - id else this + id

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SwipeRow(enabled: Boolean, onDelete: () -> Unit, content: @Composable () -> Unit) {
    if (!enabled) {
        content()
        return
    }
    val c = LedgerTheme.colors
    val haptics = LocalHapticFeedback.current
    val state = rememberSwipeToDismissBoxState(
        confirmValueChange = { value ->
            if (value == SwipeToDismissBoxValue.EndToStart) {
                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                onDelete()
            }
            false
        },
    )
    SwipeToDismissBox(
        state = state,
        enableDismissFromStartToEnd = false,
        backgroundContent = {
            Box(
                Modifier.fillMaxSize().background(c.expenseContainer).padding(horizontal = 22.dp),
                contentAlignment = Alignment.CenterEnd,
            ) {
                Icon(ImageVector.vectorResource(R.drawable.ph_trash_regular), stringResource(R.string.common_delete), tint = c.expense, modifier = Modifier.size(22.dp))
            }
        },
    ) {
        Box(Modifier.background(c.card)) { content() }
    }
}

@Composable
private fun MonthDivider(month: YearMonth, all: List<TransactionWithCategory>, currency: CurrencyInfo) {
    val c = LedgerTheme.colors
    val inMonth = all.filter { YearMonth.from(LocalDate.ofEpochDay(it.transaction.dateEpochDay)) == month }
    val income = inMonth.filter { it.transaction.type == TxType.INCOME }.sumOf { it.transaction.amountMinor }
    val expense = inMonth.filter { it.transaction.type == TxType.EXPENSE }.sumOf { it.transaction.amountMinor }
    Column(Modifier.fillMaxWidth().padding(start = 4.dp, top = 22.dp, bottom = 2.dp)) {
        Text(month.format(DateTimeFormatter.ofPattern("MMMM yyyy")), style = MaterialTheme.typography.headlineMedium, color = c.ink)
        Text(
            stringResource(R.string.history_month_in_out, MoneyFormatter.format(income, currency), MoneyFormatter.format(expense, currency)),
            style = MaterialTheme.typography.bodySmall,
            color = c.secondary,
        )
    }
}

/** Month grid with each day's spend; intensity tint scales with the amount. */
@Composable
private fun CalendarMonth(
    month: YearMonth,
    txs: List<TransactionWithCategory>,
    currency: CurrencyInfo,
    selectedDay: Long?,
    onSelectDay: (Long) -> Unit,
) {
    val c = LedgerTheme.colors
    val spend = txs.filter { it.transaction.type == TxType.EXPENSE }
        .groupBy { it.transaction.dateEpochDay }
        .mapValues { (_, l) -> l.sumOf { it.transaction.amountMinor } }
    val max = (spend.values.maxOrNull() ?: 1L).coerceAtLeast(1L)
    val first = month.atDay(1)
    val lead = (first.dayOfWeek.value + 6) % 7 // Monday-first
    val cells = lead + month.lengthOfMonth()
    val today = LocalDate.now().toEpochDay()
    Column(Modifier.fillMaxWidth().padding(top = 8.dp)) {
        Row(Modifier.fillMaxWidth()) {
            stringArrayResource(R.array.history_weekday_initials).forEach {
                Text(it, style = MaterialTheme.typography.labelSmall, color = c.secondary, textAlign = TextAlign.Center, modifier = Modifier.weight(1f))
            }
        }
        Spacer(Modifier.height(6.dp))
        (0 until (cells + 6) / 7).forEach { week ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                (0 until 7).forEach { col ->
                    val i = week * 7 + col - lead
                    Box(Modifier.weight(1f).aspectRatio(0.82f).padding(vertical = 2.dp)) {
                        if (i in 0 until month.lengthOfMonth()) {
                            val day = first.plusDays(i.toLong()).toEpochDay()
                            val amount = spend[day] ?: 0L
                            val intensity = amount.toFloat() / max
                            val active = day == selectedDay
                            Column(
                                Modifier
                                    .fillMaxSize()
                                    .clip(com.ledgerly.app.ui.components.LedgerShapes.Small)
                                    .background(
                                        when {
                                            active -> c.action
                                            amount > 0 -> c.pine.copy(alpha = 0.08f + 0.32f * intensity)
                                            else -> Color.Transparent
                                        },
                                    )
                                    .clickable(enabled = day <= today, role = Role.Button) { onSelectDay(day) }
                                    .padding(4.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                Text(
                                    (i + 1).toString(),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = when {
                                        active -> c.onAction
                                        day > today -> c.meta.copy(alpha = 0.5f)
                                        else -> c.ink
                                    },
                                )
                                if (amount > 0) {
                                    Text(
                                        MoneyFormatter.compact(amount, currency, withSymbol = false),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (active) c.onAction else c.secondary,
                                        maxLines = 1,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun FilterSheet(
    categories: List<CategoryEntity>,
    selectedIds: List<Long>,
    sortMode: SortMode,
    onApply: (List<Long>, SortMode) -> Unit,
    onDismiss: () -> Unit,
) {
    val c = LedgerTheme.colors
    var ids by remember { mutableStateOf(selectedIds.toSet()) }
    var sort by remember { mutableStateOf(sortMode) }
    LedgerSheet(onDismiss = onDismiss) {
        Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 20.dp).padding(bottom = 16.dp)) {
            Text(stringResource(R.string.history_filter_and_sort), style = MaterialTheme.typography.headlineMedium, color = c.ink)
            Spacer(Modifier.height(16.dp))
            Text(stringResource(R.string.history_sort), style = MaterialTheme.typography.titleMedium, color = c.ink)
            Spacer(Modifier.height(8.dp))
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                SortMode.entries.forEach { s ->
                    Text(
                        stringResource(s.label),
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (s == sort) c.onAction else c.ink,
                        modifier = Modifier.clip(CircleShape).background(if (s == sort) c.action else c.fill)
                            .clickable(role = Role.RadioButton) { sort = s }.padding(horizontal = 14.dp, vertical = 8.dp),
                    )
                }
            }
            Spacer(Modifier.height(18.dp))
            Text(stringResource(R.string.common_categories), style = MaterialTheme.typography.titleMedium, color = c.ink)
            Spacer(Modifier.height(8.dp))
            androidx.compose.foundation.lazy.grid.LazyVerticalGrid(
                columns = androidx.compose.foundation.lazy.grid.GridCells.Fixed(4),
                modifier = Modifier.height(300.dp),
            ) {
                items(categories.size) { i ->
                    val cat = categories[i]
                    CategoryChoice(cat, selected = cat.id in ids, onClick = { ids = if (cat.id in ids) ids - cat.id else ids + cat.id })
                }
            }
            Spacer(Modifier.height(14.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                SecondaryButton(stringResource(R.string.history_clear), { ids = emptySet(); sort = SortMode.NEWEST })
                PrimaryButton(stringResource(R.string.history_show_results), { onApply(ids.toList(), sort) }, Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun RecategorizeSheet(categories: List<CategoryEntity>, onSelect: (CategoryEntity) -> Unit, onDismiss: () -> Unit) {
    val c = LedgerTheme.colors
    LedgerSheet(onDismiss = onDismiss) {
        Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 20.dp).padding(bottom = 16.dp)) {
            Text(stringResource(R.string.history_move_to_category), style = MaterialTheme.typography.headlineMedium, color = c.ink)
            Spacer(Modifier.height(12.dp))
            androidx.compose.foundation.lazy.grid.LazyVerticalGrid(
                columns = androidx.compose.foundation.lazy.grid.GridCells.Fixed(4),
                modifier = Modifier.height(360.dp),
            ) {
                items(categories.size) { i ->
                    val cat = categories[i]
                    CategoryChoice(cat, selected = false, onClick = { onSelect(cat) })
                }
            }
        }
    }
}
