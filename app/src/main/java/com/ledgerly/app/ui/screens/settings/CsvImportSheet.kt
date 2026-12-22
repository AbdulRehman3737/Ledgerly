package com.ledgerly.app.ui.screens.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ledgerly.app.R
import com.ledgerly.app.data.export.CsvImport
import com.ledgerly.app.data.repository.CsvImportReport
import com.ledgerly.app.domain.model.TxType
import com.ledgerly.app.domain.money.Money
import com.ledgerly.app.ui.LedgerViewModel
import com.ledgerly.app.ui.components.LedgerRule
import com.ledgerly.app.ui.components.LedgerSheet
import com.ledgerly.app.ui.components.ListGroup
import com.ledgerly.app.ui.components.PrimaryButton
import com.ledgerly.app.ui.components.SegmentedControl
import com.ledgerly.app.ui.theme.LedgerTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Mapping sheet for a CSV / bank-statement import: a preview of the first rows, a picker for
 * each role (date, amount or money in/out, description, category, account), the date format,
 * decimal mark and sign convention, then the import itself and its result. Nothing is written
 * until "Import" is tapped.
 */
@Composable
fun CsvImportSheet(vm: LedgerViewModel, initial: CsvImport.CsvTable, onDismiss: () -> Unit) {
    val c = LedgerTheme.colors
    val scope = rememberCoroutineScope()
    val accounts by vm.accounts.collectAsStateWithLifecycle()
    val activeAccounts = accounts.filter { !it.archived }
    val currency = vm.currency()
    val dayFirst = remember { Locale.getDefault().country != "US" }

    var table by remember { mutableStateOf(initial) }
    var mapping by remember { mutableStateOf(CsvImport.guessMapping(initial, dayFirst).withDecimalDefault()) }
    // Kept apart from the mapping so "Money in and out" stays chosen while both pickers are None.
    var split by remember { mutableStateOf(mapping.usesDebitCredit) }
    val detectedFormat = remember(table, mapping.date) {
        CsvImport.detectDateFormat(table.dataRows.map { it.second.getOrNull(mapping.date).orEmpty() }, dayFirst)
    }
    var targetAccount by remember { mutableStateOf<Long?>(null) }
    val target = activeAccounts.firstOrNull { it.id == targetAccount } ?: activeAccounts.firstOrNull()

    var mapped by remember { mutableStateOf<CsvImport.MappedCsv?>(null) }
    LaunchedEffect(table, mapping) {
        mapped = null
        mapped = withContext(Dispatchers.Default) { if (mapping.isComplete) CsvImport.map(table, mapping) else null }
    }
    var busy by remember { mutableStateOf(false) }
    var report by remember { mutableStateOf<CsvImportReport?>(null) }

    LedgerSheet(onDismiss = { if (!busy) onDismiss() }) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).navigationBarsPadding()
                .padding(horizontal = 20.dp).padding(bottom = 20.dp),
        ) {
            val done = report
            if (done != null) {
                ResultView(done, onDone = onDismiss)
                return@Column
            }
            Text("Import a statement", style = MaterialTheme.typography.headlineMedium, color = c.ink)
            Spacer(Modifier.height(4.dp))
            Text(
                "Tell Ledgerly which column is which. Nothing is added until you tap Import.",
                style = MaterialTheme.typography.bodySmall, color = c.meta,
            )
            Spacer(Modifier.height(16.dp))
            PreviewTable(table, mapping)
            Spacer(Modifier.height(18.dp))

            ListGroup {
                SwitchRow("First row is a header", table.hasHeader) { on ->
                    table = table.copy(hasHeader = on)
                    mapping = CsvImport.guessMapping(table, dayFirst).withDecimalDefault()
                    split = mapping.usesDebitCredit
                }
                LedgerRule(startInset = 16.dp)
                ColumnPicker("Date", table, mapping.date, optional = false) { mapping = mapping.copy(date = it ?: 0) }
            }

            Spacer(Modifier.height(14.dp))
            SegmentedControl(
                options = listOf("One amount column", "Money in and out"),
                selectedIndex = if (split) 1 else 0,
                onSelect = { i ->
                    if ((i == 1) == split) return@SegmentedControl
                    split = i == 1
                    mapping = if (split) mapping.copy(debit = mapping.amount ?: firstFreeColumn(table, mapping), credit = null, amount = null)
                    else mapping.copy(amount = mapping.debit ?: mapping.credit ?: firstFreeColumn(table, mapping), debit = null, credit = null)
                },
            )
            Spacer(Modifier.height(10.dp))
            ListGroup {
                if (split) {
                    ColumnPicker("Money out", table, mapping.debit, optional = true) { mapping = mapping.copy(debit = it) }
                    LedgerRule(startInset = 16.dp)
                    ColumnPicker("Money in", table, mapping.credit, optional = true) { mapping = mapping.copy(credit = it) }
                } else {
                    ColumnPicker("Amount", table, mapping.amount, optional = false) { mapping = mapping.copy(amount = it) }
                }
                LedgerRule(startInset = 16.dp)
                ColumnPicker("Description", table, mapping.note, optional = true) { mapping = mapping.copy(note = it) }
                LedgerRule(startInset = 16.dp)
                ColumnPicker("Category", table, mapping.category, optional = true) { mapping = mapping.copy(category = it) }
                LedgerRule(startInset = 16.dp)
                ColumnPicker("Account", table, mapping.account, optional = true) { mapping = mapping.copy(account = it) }
            }

            Spacer(Modifier.height(14.dp))
            ListGroup {
                ChoiceRow(
                    "Date format",
                    mapping.dateFormat.label + if (mapping.dateFormat == detectedFormat) " · detected" else "",
                    CsvImport.DateFormat.entries.map { it.label + if (it == detectedFormat) " · detected" else "" },
                ) { mapping = mapping.copy(dateFormat = CsvImport.DateFormat.entries[it]) }
                LedgerRule(startInset = 16.dp)
                ChoiceRow(
                    "Into account",
                    target?.name ?: "Main account",
                    activeAccounts.map { it.name },
                ) { targetAccount = activeAccounts[it].id }
            }
            if (mapping.account != null) {
                Text(
                    "Rows with an account name go to that account; new names become new accounts.",
                    style = MaterialTheme.typography.bodySmall, color = c.meta,
                    modifier = Modifier.padding(start = 4.dp, top = 6.dp),
                )
            }

            Spacer(Modifier.height(18.dp))
            Label("Decimal mark")
            SegmentedControl(
                options = listOf("1,234.56", "1.234,56"),
                selectedIndex = if (mapping.decimalComma == true) 1 else 0,
                onSelect = { mapping = mapping.copy(decimalComma = it == 1) },
            )
            if (!split) {
                Spacer(Modifier.height(14.dp))
                Label("Spending shows as")
                SegmentedControl(
                    options = listOf("Negative", "Positive"),
                    selectedIndex = if (mapping.negativeIsExpense) 0 else 1,
                    onSelect = { mapping = mapping.copy(negativeIsExpense = it == 0) },
                )
                Text(
                    "Bank statements usually show spending as negative; card statements often as positive.",
                    style = MaterialTheme.typography.bodySmall, color = c.meta,
                    modifier = Modifier.padding(start = 4.dp, top = 6.dp),
                )
            }

            Spacer(Modifier.height(18.dp))
            val m = mapped
            val ready = m?.rows?.size ?: 0
            val summary = when {
                !mapping.isComplete -> "Choose the date and amount columns to continue."
                m == null -> "Reading rows…"
                ready == 0 -> "No rows can be read with these settings. Check the date format and columns."
                m.skipped == 0 -> "$ready ${if (ready == 1) "row is" else "rows are"} ready."
                else -> "$ready ready · ${m.skipped} will be skipped"
            }
            Text(summary, style = MaterialTheme.typography.bodySmall, color = c.secondary, modifier = Modifier.padding(horizontal = 4.dp))
            m?.warnings?.firstOrNull()?.let {
                Text(it, style = MaterialTheme.typography.bodySmall, color = c.meta, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(start = 4.dp, end = 4.dp, top = 2.dp))
            }
            m?.rows?.firstOrNull()?.let { r ->
                Text(
                    "First: " + LocalDate.ofEpochDay(r.dateEpochDay).format(DateTimeFormatter.ofPattern("d MMM yyyy", Locale.getDefault())) +
                        " · " + (if (r.type == TxType.EXPENSE) "spent " else "received ") + Money.format(r.amountMinor, currency) +
                        (if (r.note.isNotBlank()) " · " + r.note else ""),
                    style = MaterialTheme.typography.bodySmall, color = c.meta, maxLines = 2, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(start = 4.dp, end = 4.dp, top = 2.dp),
                )
            }
            Spacer(Modifier.height(14.dp))
            PrimaryButton(
                text = when {
                    busy -> "Importing…"
                    ready > 0 -> "Import $ready ${if (ready == 1) "transaction" else "transactions"}"
                    else -> "Import"
                },
                enabled = !busy && ready > 0,
                onClick = {
                    val rows = m ?: return@PrimaryButton
                    busy = true
                    scope.launch {
                        report = vm.importCsv(rows, target?.id)
                        busy = false
                    }
                },
            )
        }
    }
}

/** With no decimal mark detected, start from the decimal point. */
private fun CsvImport.Mapping.withDecimalDefault() = if (decimalComma == null) copy(decimalComma = false) else this

private fun firstFreeColumn(table: CsvImport.CsvTable, m: CsvImport.Mapping): Int? =
    (0 until table.columnCount).firstOrNull { it != m.date && it != m.note && it != m.category && it != m.account }

@Composable
private fun ResultView(report: CsvImportReport, onDone: () -> Unit) {
    val c = LedgerTheme.colors
    Text(if (report.imported > 0) "Imported" else "Nothing new", style = MaterialTheme.typography.headlineMedium, color = c.ink)
    Spacer(Modifier.height(6.dp))
    Text(report.message, style = MaterialTheme.typography.bodyMedium, color = c.secondary)
    if (report.addedCategories > 0) {
        Text(
            if (report.addedCategories == 1) "1 new category was added." else "${report.addedCategories} new categories were added.",
            style = MaterialTheme.typography.bodySmall, color = c.meta, modifier = Modifier.padding(top = 4.dp),
        )
    }
    if (report.warnings.isNotEmpty()) {
        Spacer(Modifier.height(14.dp))
        Label("Skipped rows")
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(c.fill).padding(horizontal = 14.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            report.warnings.take(40).forEach { Text(it, style = MaterialTheme.typography.bodySmall, color = c.secondary) }
            if (report.warnings.size > 40) Text("…and ${report.warnings.size - 40} more", style = MaterialTheme.typography.bodySmall, color = c.meta)
        }
    }
    Spacer(Modifier.height(18.dp))
    PrimaryButton("Done", onClick = onDone)
}

@Composable
private fun Label(text: String) {
    Text(
        text, style = MaterialTheme.typography.labelMedium, color = LedgerTheme.colors.secondary,
        modifier = Modifier.padding(start = 4.dp, bottom = 8.dp),
    )
}

/** The first five rows, with the role each mapped column plays written above it. */
@Composable
private fun PreviewTable(table: CsvImport.CsvTable, m: CsvImport.Mapping) {
    val c = LedgerTheme.colors
    val roles = buildMap {
        put(m.date, "Date")
        m.amount?.let { if (!m.usesDebitCredit) put(it, "Amount") }
        m.debit?.let { put(it, "Money out") }
        m.credit?.let { put(it, "Money in") }
        m.note?.let { put(it, "Description") }
        m.category?.let { put(it, "Category") }
        m.account?.let { put(it, "Account") }
    }
    val rows = table.dataRows.take(5).map { it.second }
    Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(c.fill)) {
        Row(Modifier.horizontalScroll(rememberScrollState()).padding(vertical = 10.dp, horizontal = 6.dp)) {
            for (col in 0 until table.columnCount) {
                Column(Modifier.width(132.dp).padding(horizontal = 6.dp)) {
                    Text(
                        roles[col] ?: "—",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (roles[col] != null) c.pine else c.meta,
                        maxLines = 1,
                    )
                    Text(
                        table.columnLabel(col), style = MaterialTheme.typography.labelMedium, color = c.ink,
                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.height(4.dp))
                    rows.forEach { r ->
                        Text(
                            r.getOrNull(col).orEmpty().ifEmpty { " " }, style = MaterialTheme.typography.bodySmall, color = c.secondary,
                            maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(vertical = 2.dp),
                        )
                    }
                }
            }
        }
    }
    val total = table.dataRows.size
    Text(
        "$total ${if (total == 1) "row" else "rows"} in the file" + if (total > 5) " · showing the first 5" else "",
        style = MaterialTheme.typography.bodySmall, color = c.meta, modifier = Modifier.padding(start = 4.dp, top = 6.dp),
    )
}

@Composable
private fun SwitchRow(title: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    val c = LedgerTheme.colors
    Row(
        Modifier.fillMaxWidth().clickable(role = Role.Switch) { onChange(!checked) }.padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(title, style = MaterialTheme.typography.titleSmall, color = c.ink, modifier = Modifier.weight(1f))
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
private fun ColumnPicker(title: String, table: CsvImport.CsvTable, selected: Int?, optional: Boolean, onSelect: (Int?) -> Unit) {
    val first = table.dataRows.firstOrNull()?.second
    val options = buildList {
        if (optional) add("None")
        for (i in 0 until table.columnCount) {
            val sample = first?.getOrNull(i)?.takeIf { it.isNotBlank() }
            add(table.columnLabel(i) + (sample?.let { " — $it" } ?: ""))
        }
    }
    val value = if (selected == null || selected < 0) (if (optional) "None" else "Choose") else table.columnLabel(selected)
    ChoiceRow(title, value, options) { i -> onSelect(if (optional) (if (i == 0) null else i - 1) else i) }
}

@Composable
private fun ChoiceRow(title: String, value: String, options: List<String>, onSelect: (Int) -> Unit) {
    val c = LedgerTheme.colors
    var open by remember { mutableStateOf(false) }
    Box {
        Row(
            Modifier.fillMaxWidth().clickable(role = Role.DropdownList, enabled = options.isNotEmpty()) { open = true }
                .padding(horizontal = 16.dp, vertical = 13.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(title, style = MaterialTheme.typography.titleSmall, color = c.ink, modifier = Modifier.weight(1f))
            Text(
                value, style = MaterialTheme.typography.bodyMedium, color = c.secondary, maxLines = 1, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false).padding(start = 12.dp),
            )
            Spacer(Modifier.width(6.dp))
            Icon(ImageVector.vectorResource(R.drawable.ph_caret_down_regular), null, tint = c.meta, modifier = Modifier.size(14.dp))
        }
        DropdownMenu(
            expanded = open,
            onDismissRequest = { open = false },
            containerColor = if (c.isDark) c.fillHigh else c.card,
            shape = RoundedCornerShape(14.dp),
        ) {
            options.forEachIndexed { i, label ->
                DropdownMenuItem(
                    text = { Text(label, style = MaterialTheme.typography.bodyMedium, color = c.ink, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    onClick = { open = false; onSelect(i) },
                )
            }
        }
    }
}
