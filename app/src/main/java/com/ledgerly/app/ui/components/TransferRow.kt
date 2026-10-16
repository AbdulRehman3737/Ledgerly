package com.ledgerly.app.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ledgerly.app.R
import com.ledgerly.app.data.db.TransferEntity
import com.ledgerly.app.data.db.TransferKind
import com.ledgerly.app.domain.money.CurrencyInfo
import com.ledgerly.app.domain.money.MoneyFormatter
import com.ledgerly.app.domain.money.SignMode
import com.ledgerly.app.ui.theme.LedgerTheme
import com.ledgerly.app.ui.theme.LedgerType
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

private fun title(t: TransferEntity) = t.note.ifBlank { if (t.kind == TransferKind.ADJUSTMENT) "Balance adjustment" else "Transfer" }

private fun route(t: TransferEntity, from: String?, to: String?) = when {
    t.kind == TransferKind.ADJUSTMENT && t.toAccountId != null -> "Adjustment · ${to ?: "Account"}"
    t.kind == TransferKind.ADJUSTMENT -> "Adjustment · ${from ?: "Account"}"
    else -> "${from ?: "Account"} → ${to ?: "Account"}"
}

/** Signed only for adjustments; a plain transfer is money moving, so it carries no sign. */
private fun signed(t: TransferEntity) = when {
    t.kind != TransferKind.ADJUSTMENT -> t.amountMinor
    t.toAccountId != null -> t.amountMinor
    else -> -t.amountMinor
}

/** A transfer or adjustment row (spec C7): ⇄ tile, "Bank → Cash", neutral meta-colored amount. */
@Composable
fun TransferRow(
    transfer: TransferEntity,
    fromName: String?,
    toName: String?,
    currency: CurrencyInfo,
    showDivider: Boolean,
    showDate: Boolean,
    onClick: () -> Unit,
) {
    val c = LedgerTheme.colors
    val sub = route(transfer, fromName, toName) + if (showDate) " · " + dayLabel(transfer.dateEpochDay) else ""
    Column(Modifier.fillMaxWidth()) {
        if (showDivider) LedgerRule(startInset = 68.dp)
        Row(
            Modifier
                .fillMaxWidth()
                .clickable(onClickLabel = "Open transfer", onClick = onClick)
                .heightIn(min = 64.dp)
                .padding(horizontal = 14.dp, vertical = 11.dp)
                .clearAndSetSemantics { contentDescription = "${title(transfer)}, ${MoneyFormatter.format(transfer.amountMinor, currency)}, $sub" },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            CategoryTile(
                ImageVector.vectorResource(if (transfer.kind == TransferKind.ADJUSTMENT) R.drawable.ph_calculator_duotone else R.drawable.ph_arrows_left_right_regular),
                c.secondary,
            )
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                Text(title(transfer), style = MaterialTheme.typography.titleSmall, color = c.ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(sub, style = MaterialTheme.typography.bodySmall, color = c.meta, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Spacer(Modifier.width(10.dp))
            MoneyText(
                signed(transfer), currency, LedgerType.rowAmount, color = c.secondary, mutedColor = c.meta,
                sign = if (transfer.kind == TransferKind.ADJUSTMENT) SignMode.ALWAYS else SignMode.NONE,
            )
        }
    }
}

@Composable
fun TransferSheet(
    transfer: TransferEntity,
    fromName: String?,
    toName: String?,
    currency: CurrencyInfo,
    onDelete: () -> Unit,
    onDismiss: () -> Unit,
) {
    val c = LedgerTheme.colors
    LedgerSheet(onDismiss = onDismiss) {
        Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 20.dp).padding(bottom = 16.dp)) {
            Text(title(transfer), style = MaterialTheme.typography.headlineMedium, color = c.ink)
            Spacer(Modifier.height(8.dp))
            MoneyText(
                signed(transfer), currency, MaterialTheme.typography.displayLarge, color = c.ink, mutedColor = c.meta, display = true,
                sign = if (transfer.kind == TransferKind.ADJUSTMENT) SignMode.ALWAYS else SignMode.NONE,
            )
            Spacer(Modifier.height(8.dp))
            Text(route(transfer, fromName, toName), style = MaterialTheme.typography.bodyLarge, color = c.secondary)
            Text(LocalDate.ofEpochDay(transfer.dateEpochDay).format(DateTimeFormatter.ofLocalizedDate(FormatStyle.FULL)), style = MaterialTheme.typography.bodyMedium, color = c.meta)
            Spacer(Modifier.height(10.dp))
            Text(
                "Transfers and adjustments move money between accounts. They never count as income or spending.",
                style = MaterialTheme.typography.bodySmall, color = c.meta,
            )
            Spacer(Modifier.height(16.dp))
            Text(
                "Delete",
                style = MaterialTheme.typography.labelLarge,
                color = c.expense,
                modifier = Modifier.align(Alignment.CenterHorizontally).clip(CircleShape).clickable(role = Role.Button, onClick = onDelete).padding(horizontal = 16.dp, vertical = 12.dp),
            )
        }
    }
}
