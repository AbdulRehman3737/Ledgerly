package com.ledgerly.app.ui.components

import androidx.compose.ui.res.stringResource
import androidx.compose.ui.platform.LocalContext
import com.ledgerly.app.R
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.ui.res.vectorResource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.ledgerly.app.data.db.TransactionWithCategory
import com.ledgerly.app.domain.icons.IconCatalog
import com.ledgerly.app.domain.model.TxType
import com.ledgerly.app.domain.money.CurrencyInfo
import com.ledgerly.app.domain.money.MoneyFormatter
import com.ledgerly.app.domain.money.SignMode
import com.ledgerly.app.ui.theme.LedgerTheme
import com.ledgerly.app.ui.theme.LedgerType
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Category tile (spec C3): smooth-corner square, vertical tint gradient, hairline ring,
 * duotone icon in the full category color.
 */
@Composable
fun CategoryTile(
    icon: ImageVector,
    color: Color,
    modifier: Modifier = Modifier,
    size: Dp = 40.dp,
    iconSize: Dp = 21.dp,
    selected: Boolean = false,
) {
    val c = LedgerTheme.colors
    val shape = if (size >= 46.dp) LedgerShapes.PickerTile else LedgerShapes.Tile
    val top = if (c.isDark) 0.22f else 0.20f
    val bottom = if (c.isDark) 0.12f else 0.10f
    Box(
        modifier = modifier
            .then(if (size >= 46.dp) Modifier.border(2.dp, if (selected) c.ink else androidx.compose.ui.graphics.Color.Transparent, SmoothRoundedShape(18.dp)).padding(4.dp) else if (selected) Modifier.border(2.dp, c.ink, SmoothRoundedShape(16.dp)).padding(3.dp) else Modifier)
            .size(size)
            .clip(shape)
            .background(Brush.verticalGradient(listOf(color.copy(alpha = top).compositeOn(c.card), color.copy(alpha = bottom).compositeOn(c.card))))
            .border(0.5.dp, color.copy(alpha = 0.22f), shape),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = null, tint = color, modifier = Modifier.size(iconSize))
    }
}

private fun Color.compositeOn(bg: Color): Color = Color(
    red = red * alpha + bg.red * (1 - alpha),
    green = green * alpha + bg.green * (1 - alpha),
    blue = blue * alpha + bg.blue * (1 - alpha),
    alpha = 1f,
)

/** A card holding rows separated by inset hairlines (spec C7 ListGroup). */
@Composable
fun ListGroup(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(modifier.fillMaxWidth().ledgerCard(), content = content)
}

/**
 * Transaction row (spec C7): note-first title, "Category · date" subtitle, typeset amount.
 * Expenses are ink with a true minus; only income is colored.
 *
 * @param bordered when true the row stands alone on its own card surface.
 */
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
fun TransactionRow(
    tx: TransactionWithCategory,
    currency: CurrencyInfo,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    darkTheme: Boolean = LedgerTheme.colors.isDark,
    bordered: Boolean = true,
    showDate: Boolean = false,
    showDivider: Boolean = false,
    onLongClick: (() -> Unit)? = null,
    selected: Boolean = false,
    accountName: String? = null,
) {
    val c = LedgerTheme.colors
    val isIncome = tx.transaction.type == TxType.INCOME
    val context = LocalContext.current
    val categoryName = tx.category?.name ?: stringResource(R.string.txcard_uncategorized)
    val incomeLabel = stringResource(R.string.common_income)
    val expenseLabel = stringResource(R.string.common_expense)
    val note = tx.transaction.note.trim()
    val title = note.ifEmpty { categoryName }
    val subtitle = buildList {
        if (note.isNotEmpty()) add(categoryName) else if (isIncome) add(incomeLabel)
        if (accountName != null) add(accountName)
        if (showDate) add(dayLabel(context, tx.transaction.dateEpochDay))
    }.joinToString(" · ")
    val tint = tx.category?.let { categoryColor(it.colorArgb) } ?: c.meta
    val amountColor = if (isIncome) c.income else c.ink
    val spoken = buildString {
        append(if (isIncome) incomeLabel else expenseLabel).append(", ")
        append(MoneyFormatter.format(kotlin.math.abs(tx.transaction.amountMinor), currency, SignMode.NONE))
        append(", ").append(categoryName)
        if (note.isNotEmpty()) append(", ").append(note)
        append(", ").append(dayLabel(context, tx.transaction.dateEpochDay))
    }

    val base = if (bordered) modifier.fillMaxWidth().ledgerCard() else modifier.fillMaxWidth()
    Column(base) {
        if (showDivider) LedgerRule(startInset = 68.dp)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .then(
                    if (onClick != null || onLongClick != null) Modifier.combinedClickable(
                        onClickLabel = stringResource(R.string.txcard_open_transaction),
                        onLongClickLabel = stringResource(R.string.txcard_select),
                        onClick = { onClick?.invoke() },
                        onLongClick = onLongClick,
                    ) else Modifier,
                )
                .background(if (selected) c.primaryContainer.copy(alpha = if (c.isDark) 0.35f else 0.6f) else Color.Transparent)
                .heightIn(min = 64.dp)
                .padding(horizontal = 14.dp, vertical = 11.dp)
                .clearAndSetSemantics { contentDescription = spoken },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box {
                CategoryTile(
                    icon = IconCatalog.vectorFor(tx.category?.icon, tx.category?.name),
                    color = tint,
                    modifier = Modifier.sharedBounds("tile-" + tx.transaction.id),
                )
                if (selected) {
                    Box(
                        Modifier.align(Alignment.BottomEnd).size(18.dp).clip(androidx.compose.foundation.shape.CircleShape).background(c.action),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(androidx.compose.ui.graphics.vector.ImageVector.vectorResource(com.ledgerly.app.R.drawable.ph_check_regular), null, tint = c.onAction, modifier = Modifier.size(12.dp))
                    }
                }
            }
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                Text(title, style = MaterialTheme.typography.titleSmall, color = c.ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (subtitle.isNotEmpty()) {
                    Text(subtitle, style = MaterialTheme.typography.bodySmall, color = c.meta, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            Spacer(Modifier.width(10.dp))
            MoneyText(
                amountMinor = if (isIncome) kotlin.math.abs(tx.transaction.amountMinor) else -kotlin.math.abs(tx.transaction.amountMinor),
                currency = currency,
                style = LedgerType.rowAmount,
                color = amountColor,
                mutedColor = if (isIncome) c.income.copy(alpha = 0.75f) else c.meta,
                sign = SignMode.ALWAYS,
                modifier = Modifier.sharedBounds("amount-" + tx.transaction.id),
            )
        }
    }
}

/** Localized relative day label: Today, Yesterday, weekday, or a date. */
fun dayLabel(context: android.content.Context, epochDay: Long): String =
    dayLabel(epochDay, today = context.getString(R.string.txcard_today), yesterday = context.getString(R.string.txcard_yesterday))

private fun dayLabel(epochDay: Long, today: String, yesterday: String): String {
    val date = LocalDate.ofEpochDay(epochDay)
    val now = LocalDate.now()
    return when {
        date == now -> today
        date == now.minusDays(1) -> yesterday
        date.year == now.year && date.isAfter(now.minusDays(7)) -> date.format(DateTimeFormatter.ofPattern("EEEE", Locale.getDefault()))
        date.year == now.year -> date.format(DateTimeFormatter.ofPattern("EEE d MMM", Locale.getDefault()))
        else -> date.format(DateTimeFormatter.ofPattern("d MMM yyyy", Locale.getDefault()))
    }
}
