package com.ledgerly.app.ui.components

import androidx.compose.ui.res.stringResource
import com.ledgerly.app.R
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.ledgerly.app.ui.theme.LedgerTheme
import java.time.YearMonth
import java.time.format.DateTimeFormatter

/**
 * Month picker reaching back to the first transaction (fixes the old 12-month limit).
 * Grouped by year, newest first; optional "All time" row.
 */
@Composable
fun MonthPickerSheet(
    firstMonth: YearMonth?,
    selected: YearMonth?,
    onSelect: (YearMonth?) -> Unit,
    onDismiss: () -> Unit,
    allowAllTime: Boolean = false,
) {
    val c = LedgerTheme.colors
    val now = YearMonth.now()
    val start = minOf(firstMonth ?: now.minusMonths(11), now)
    val years = (now.year downTo start.year).toList()
    LedgerSheet(onDismiss = onDismiss) {
        Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 20.dp).padding(bottom = 16.dp)) {
            Text(stringResource(R.string.period_choose_month), style = MaterialTheme.typography.headlineMedium, color = c.ink)
            Spacer(Modifier.height(12.dp))
            if (allowAllTime) {
                Text(
                    stringResource(R.string.common_all_time),
                    style = MaterialTheme.typography.titleSmall,
                    color = if (selected == null) c.onAction else c.ink,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(CircleShape)
                        .background(if (selected == null) c.action else c.fill)
                        .clickable(role = Role.RadioButton) { onSelect(null) }
                        .padding(vertical = 12.dp),
                    textAlign = TextAlign.Center,
                )
            }
            LazyColumn(Modifier.heightIn(max = 460.dp)) {
                items(years) { year ->
                    Text(year.toString(), style = MaterialTheme.typography.labelMedium, color = c.secondary, modifier = Modifier.padding(top = 16.dp, bottom = 8.dp))
                    val months = (12 downTo 1).map { YearMonth.of(year, it) }.filter { !it.isAfter(now) && !it.isBefore(start) }.reversed()
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(4),
                        modifier = Modifier.heightIn(max = 200.dp),
                        userScrollEnabled = false,
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        items(months) { m ->
                            val active = m == selected
                            Box(
                                Modifier
                                    .height(44.dp)
                                    .clip(LedgerShapes.Small)
                                    .background(if (active) c.action else if (m == now) c.primaryContainer else Color.Transparent)
                                    .clickable(role = Role.RadioButton) { onSelect(m) },
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    m.format(DateTimeFormatter.ofPattern("MMM")),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = if (active) c.onAction else c.ink,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
