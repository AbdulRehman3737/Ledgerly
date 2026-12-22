package com.ledgerly.app.ui.screens.detail

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.graphics.asImageBitmap
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ledgerly.app.R
import com.ledgerly.app.data.db.TransactionWithCategory
import com.ledgerly.app.domain.icons.IconCatalog
import com.ledgerly.app.domain.model.TxType
import com.ledgerly.app.domain.money.MoneyFormatter
import com.ledgerly.app.domain.money.SignMode
import com.ledgerly.app.ui.LedgerViewModel
import com.ledgerly.app.ui.components.CategoryTile
import com.ledgerly.app.ui.components.CircleIconButton
import com.ledgerly.app.ui.components.ConfirmDialog
import com.ledgerly.app.ui.components.LedgerRule
import com.ledgerly.app.ui.components.ListGroup
import com.ledgerly.app.ui.components.MoneyText
import com.ledgerly.app.ui.components.PrimaryButton
import com.ledgerly.app.ui.components.SecondaryButton
import com.ledgerly.app.ui.components.categoryColor
import com.ledgerly.app.ui.components.sharedBounds
import com.ledgerly.app.ui.theme.LedgerTheme
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

/**
 * Transaction detail (spec C7): the row's tile and amount morph in via shared bounds; a card of
 * fields below; Edit (primary), Duplicate, Delete.
 */
@Composable
fun TransactionDetailScreen(
    vm: LedgerViewModel,
    txId: Long,
    onBack: () -> Unit,
    onEdit: (TransactionWithCategory) -> Unit,
    snack: (message: String, actionLabel: String?, onAction: (() -> Unit)?) -> Unit,
) {
    val c = LedgerTheme.colors
    val txs by vm.transactions.collectAsStateWithLifecycle()
    val tx = txs.firstOrNull { it.transaction.id == txId }
    var confirmDelete by remember { mutableStateOf(false) }
    val baseCurrency = vm.currency()
    val accounts by vm.accounts.collectAsStateWithLifecycle()
    val prefs by vm.formatPrefs.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val duplicatedMsg = stringResource(R.string.detail_duplicated_to_today)
    val txDeletedMsg = stringResource(R.string.common_transaction_deleted)
    val undoLabel = stringResource(R.string.common_undo)

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 12.dp)) {
            CircleIconButton(ImageVector.vectorResource(R.drawable.ph_arrow_left_regular), stringResource(R.string.common_back), onBack)
        }
        if (tx == null) {
            Text(stringResource(R.string.detail_not_found), style = MaterialTheme.typography.bodyLarge, color = c.secondary, modifier = Modifier.padding(24.dp))
            return@Column
        }
        val account = accounts.firstOrNull { it.id == tx.transaction.accountId }
        val currency = account?.currencyCode?.takeIf { !it.equals(baseCurrency.code, ignoreCase = true) }
            ?.let { com.ledgerly.app.domain.money.Currencies.resolve(it, prefs) } ?: baseCurrency
        val isIncome = tx.transaction.type == TxType.INCOME
        val cat = tx.category
        val fallbackTitle = cat?.name ?: stringResource(R.string.detail_transaction)
        Column(
            Modifier.fillMaxWidth().padding(top = 28.dp, bottom = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            CategoryTile(
                icon = IconCatalog.vectorFor(cat?.icon, cat?.name),
                color = cat?.let { categoryColor(it.colorArgb) } ?: c.meta,
                size = 64.dp,
                iconSize = 32.dp,
                modifier = Modifier.sharedBounds("tile-" + tx.transaction.id),
            )
            Spacer(Modifier.height(16.dp))
            MoneyText(
                amountMinor = if (isIncome) tx.transaction.amountMinor else -tx.transaction.amountMinor,
                currency = currency,
                style = MaterialTheme.typography.displayLarge,
                color = if (isIncome) c.income else c.ink,
                mutedColor = c.meta,
                sign = SignMode.ALWAYS,
                display = true,
                modifier = Modifier.sharedBounds("amount-" + tx.transaction.id),
            )
            Spacer(Modifier.height(6.dp))
            Text(
                tx.transaction.note.ifBlank { fallbackTitle },
                style = MaterialTheme.typography.titleMedium,
                color = c.secondary,
            )
        }

        ListGroup(Modifier.padding(horizontal = 16.dp)) {
            Field(stringResource(R.string.detail_type), if (isIncome) stringResource(R.string.common_income) else stringResource(R.string.common_expense))
            LedgerRule(startInset = 16.dp)
            Field(stringResource(R.string.common_category), cat?.name ?: stringResource(R.string.detail_uncategorized))
            if (account != null && accounts.size > 1) {
                LedgerRule(startInset = 16.dp)
                Field(stringResource(R.string.common_account), account.name)
            }
            if (currency.code != baseCurrency.code) {
                LedgerRule(startInset = 16.dp)
                Field(stringResource(R.string.detail_in_currency, baseCurrency.code), MoneyFormatter.format(vm.toBase(tx.transaction.amountMinor, tx.transaction.accountId), baseCurrency))
            }
            LedgerRule(startInset = 16.dp)
            Field(stringResource(R.string.common_date), LocalDate.ofEpochDay(tx.transaction.dateEpochDay).format(DateTimeFormatter.ofLocalizedDate(FormatStyle.FULL)))
            if (tx.transaction.note.isNotBlank()) {
                LedgerRule(startInset = 16.dp)
                Field(stringResource(R.string.detail_note), tx.transaction.note)
            }
            if (tx.transaction.tags.isNotBlank()) {
                LedgerRule(startInset = 16.dp)
                Field(stringResource(R.string.detail_tags), com.ledgerly.app.domain.stats.Tags.list(tx.transaction.tags).joinToString("  ") { "#$it" })
            }
        }

        if (tx.transaction.receipt.isNotBlank()) {
            ReceiptPreview(vm.receiptFile(tx.transaction.receipt))
        }
        Spacer(Modifier.height(24.dp))
        Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            PrimaryButton(stringResource(R.string.detail_edit), { onEdit(tx) })
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                SecondaryButton(stringResource(R.string.detail_duplicate), {
                    vm.addTransaction(tx.transaction.type, tx.transaction.amountMinor, LocalDate.now().toEpochDay(), tx.transaction.note, tx.transaction.categoryId)
                    snack(duplicatedMsg, null, null)
                }, Modifier.weight(1f))
                SecondaryButton(stringResource(R.string.detail_repeat_monthly), {
                    val start = LocalDate.ofEpochDay(tx.transaction.dateEpochDay)
                    val next = com.ledgerly.app.domain.time.Recurrence.next(start.toEpochDay(), start.toEpochDay(), com.ledgerly.app.data.db.Frequency.MONTHLY)
                    vm.upsertRecurring(
                        com.ledgerly.app.data.db.RecurringRuleEntity(
                            accountId = tx.transaction.accountId, categoryId = tx.transaction.categoryId,
                            type = tx.transaction.type, amountMinor = tx.transaction.amountMinor, note = tx.transaction.note,
                            frequency = com.ledgerly.app.data.db.Frequency.MONTHLY, startEpochDay = start.toEpochDay(),
                            nextDueEpochDay = next, endEpochDay = null, createdAt = System.currentTimeMillis(),
                        ),
                    )
                    snack(context.getString(R.string.detail_repeats_from, LocalDate.ofEpochDay(next).format(DateTimeFormatter.ofPattern("d MMM"))), null, null)
                }, Modifier.weight(1f))
            }
            Text(
                stringResource(R.string.detail_delete_transaction),
                style = MaterialTheme.typography.labelLarge,
                color = c.expense,
                modifier = Modifier
                    .align(Alignment.CenterHorizontally)
                    .clip(CircleShape)
                    .clickable(role = Role.Button) { confirmDelete = true }
                    .padding(horizontal = 16.dp, vertical = 12.dp),
            )
            Spacer(Modifier.height(24.dp))
        }

        if (confirmDelete) {
            ConfirmDialog(
                title = stringResource(R.string.detail_delete_title),
                message = stringResource(R.string.detail_delete_message, MoneyFormatter.format(tx.transaction.amountMinor, currency), cat?.name.orEmpty()),
                confirmText = stringResource(R.string.common_delete),
                onConfirm = {
                    val gone = tx.transaction
                    vm.deleteTransaction(gone.id)
                    onBack()
                    snack(txDeletedMsg, undoLabel) { vm.restoreTransaction(gone) }
                },
                onDismiss = { confirmDelete = false },
            )
        }
    }
}

@Composable
private fun Field(label: String, value: String) {
    val c = LedgerTheme.colors
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp), verticalAlignment = Alignment.Top) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = c.meta, modifier = Modifier.width(96.dp))
        Text(value, style = MaterialTheme.typography.bodyLarge, color = c.ink, modifier = Modifier.weight(1f))
    }
}


/** Receipt thumbnail; tap for a full-screen view. Images live in app-private storage only. */
@Composable
private fun ReceiptPreview(file: java.io.File) {
    val c = LedgerTheme.colors
    var full by remember { mutableStateOf(false) }
    val bitmap = remember(file.path) {
        runCatching { android.graphics.BitmapFactory.decodeFile(file.path)?.asImageBitmap() }.getOrNull()
    } ?: return
    val viewReceiptLabel = stringResource(R.string.detail_view_receipt)
    androidx.compose.foundation.Image(
        bitmap = bitmap,
        contentDescription = stringResource(R.string.detail_receipt_photo),
        contentScale = androidx.compose.ui.layout.ContentScale.Crop,
        modifier = Modifier
            .padding(start = 16.dp, end = 16.dp, top = 16.dp)
            .fillMaxWidth()
            .height(180.dp)
            .clip(com.ledgerly.app.ui.components.LedgerShapes.Card)
            .clickable(onClickLabel = viewReceiptLabel) { full = true },
    )
    if (full) {
        androidx.compose.ui.window.Dialog(onDismissRequest = { full = false }, properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false)) {
            androidx.compose.foundation.layout.Box(
                Modifier.fillMaxSize().clickable { full = false }.padding(12.dp),
                contentAlignment = Alignment.Center,
            ) {
                androidx.compose.foundation.Image(bitmap = bitmap, contentDescription = stringResource(R.string.detail_receipt_full_size), modifier = Modifier.fillMaxWidth().clip(com.ledgerly.app.ui.components.LedgerShapes.Card))
            }
        }
    }
}
