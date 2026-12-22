package com.ledgerly.app.ui.components

import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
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
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.ledgerly.app.R
import com.ledgerly.app.domain.money.Currencies
import com.ledgerly.app.domain.money.CurrencyInfo
import com.ledgerly.app.domain.money.DecimalsMode
import com.ledgerly.app.domain.money.FormatPrefs
import com.ledgerly.app.domain.money.MoneyFormatter
import com.ledgerly.app.domain.money.NumberStyle
import com.ledgerly.app.domain.money.SymbolDisplay
import com.ledgerly.app.domain.money.SymbolPosition
import com.ledgerly.app.ui.theme.LedgerTheme
import java.util.Locale

/** Sample amount used for live previews: −1,234,567.89 */
private const val PREVIEW_MINOR = -1_234_567_890L // −1,234,567.89 at Money.SCALE = 1000

/** Live preview line, e.g. "−Rs 1,356,174 · Rs 13.6 L". */
fun formatPreview(currency: CurrencyInfo): String =
    MoneyFormatter.format(PREVIEW_MINOR, currency) + "  ·  " + MoneyFormatter.compact(-PREVIEW_MINOR, currency)

/**
 * Searchable currency picker (spec D5): Suggested (device + current), Popular, All A–Z.
 * Each row shows a code bubble, the localized name and a live preview.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CurrencyPickerSheet(
    selectedCode: String,
    prefs: FormatPrefs,
    onSelect: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val c = LedgerTheme.colors
    var query by rememberSaveable { mutableStateOf("") }
    val locale = Locale.getDefault()
    val device = remember { Currencies.deviceDefault(locale) }
    val all = remember { Currencies.allCodes.map { it to Currencies.displayName(it, locale) } }
    val q = query.trim().lowercase()
    fun matches(code: String, name: String) = q.isEmpty() || code.lowercase().contains(q) || name.lowercase().contains(q)

    val suggested = listOf(device, selectedCode).distinct().filter { code -> matches(code, Currencies.displayName(code, locale)) }
    val popular = Currencies.POPULAR.filter { it !in suggested && matches(it, Currencies.displayName(it, locale)) }
    val rest = all.filter { (code, name) -> code !in suggested && code !in popular && matches(code, name) }.map { it.first }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = if (c.isDark) c.fill else c.card,
        shape = RoundedCornerShape(topStart = 30.dp, topEnd = 30.dp),
    ) {
        Column(Modifier.fillMaxHeight(0.92f).imePadding()) {
            Text(stringResource(R.string.common_currency), style = MaterialTheme.typography.headlineMedium, color = c.ink, modifier = Modifier.padding(horizontal = 20.dp))
            Spacer(Modifier.height(12.dp))
            SearchField(query, { query = it }, stringResource(R.string.currency_search_placeholder), Modifier.padding(horizontal = 20.dp))
            Spacer(Modifier.height(8.dp))
            val suggestedTitle = stringResource(R.string.currency_section_suggested)
            val popularTitle = stringResource(R.string.currency_section_popular)
            val allTitle = stringResource(R.string.currency_section_all)
            LazyColumn(Modifier.fillMaxWidth()) {
                fun section(title: String, codes: List<String>) {
                    if (codes.isEmpty()) return
                    item(key = "h_$title") {
                        Text(title, style = MaterialTheme.typography.labelMedium, color = c.secondary, modifier = Modifier.padding(start = 20.dp, top = 16.dp, bottom = 6.dp))
                    }
                    items(codes, key = { "${title}_$it" }) { code ->
                        CurrencyRow(code, Currencies.resolve(code, prefs, locale), selected = code == selectedCode) { onSelect(code) }
                    }
                }
                section(suggestedTitle, suggested)
                section(popularTitle, popular)
                section(allTitle, rest)
                item { Spacer(Modifier.navigationBarsPadding().height(24.dp)) }
            }
        }
    }
}

@Composable
private fun CurrencyRow(code: String, info: CurrencyInfo, selected: Boolean, onClick: () -> Unit) {
    val c = LedgerTheme.colors
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(role = Role.RadioButton, onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.size(width = 52.dp, height = 36.dp).clip(LedgerShapes.Small).background(if (selected) c.action else c.fill),
            contentAlignment = Alignment.Center,
        ) {
            Text(code, style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold), color = if (selected) c.onAction else c.ink)
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(info.name.replaceFirstChar { it.titlecase() }, style = MaterialTheme.typography.titleSmall, color = c.ink, maxLines = 1)
            Text(MoneyFormatter.format(1_234 * com.ledgerly.app.domain.money.Money.SCALE, info), style = MaterialTheme.typography.bodySmall, color = c.meta, maxLines = 1)
        }
        if (selected) Icon(ImageVector.vectorResource(R.drawable.ph_check_regular), stringResource(R.string.currency_selected), tint = c.ink, modifier = Modifier.size(20.dp))
    }
}

@Composable
fun SearchField(value: String, onChange: (String) -> Unit, placeholder: String, modifier: Modifier = Modifier) {
    val c = LedgerTheme.colors
    Row(
        modifier
            .fillMaxWidth()
            .height(46.dp)
            .clip(LedgerShapes.Input)
            .background(c.fill)
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(ImageVector.vectorResource(R.drawable.ph_magnifying_glass_regular), null, tint = c.secondary, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(10.dp))
        Box(Modifier.weight(1f)) {
            if (value.isEmpty()) Text(placeholder, style = MaterialTheme.typography.bodyLarge, color = c.secondary)
            BasicTextField(
                value = value,
                onValueChange = onChange,
                singleLine = true,
                textStyle = MaterialTheme.typography.bodyLarge.copy(color = c.ink),
                cursorBrush = SolidColor(c.ink),
                modifier = Modifier.fillMaxWidth(),
            )
        }
        if (value.isNotEmpty()) {
            Icon(
                ImageVector.vectorResource(R.drawable.ph_x_regular), stringResource(R.string.currency_clear_search), tint = c.secondary,
                modifier = Modifier.size(18.dp).clip(CircleShape).clickable { onChange("") },
            )
        }
    }
}

/**
 * Settings → Currency & format (spec D2, D5, D6): live preview, currency row, number format,
 * symbol, position and decimals. Changing the currency explains that nothing is converted.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CurrencyFormatSheet(
    currencyCode: String,
    prefs: FormatPrefs,
    hasData: Boolean,
    onCurrencyChange: (String) -> Unit,
    onPrefsChange: (FormatPrefs) -> Unit,
    onDismiss: () -> Unit,
) {
    val c = LedgerTheme.colors
    var showPicker by remember { mutableStateOf(false) }
    var pendingCode by remember { mutableStateOf<String?>(null) }
    val info = Currencies.resolve(currencyCode, prefs)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = if (c.isDark) c.fill else c.card,
        shape = RoundedCornerShape(topStart = 30.dp, topEnd = 30.dp),
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .heightIn(max = 720.dp)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .navigationBarsPadding()
                .padding(bottom = 24.dp),
        ) {
            Text(stringResource(R.string.currency_format_title), style = MaterialTheme.typography.headlineMedium, color = c.ink)
            Spacer(Modifier.height(16.dp))
            // Live preview, typeset like the app's hero numbers.
            Column(Modifier.fillMaxWidth().heroSurface().padding(18.dp)) {
                Text(stringResource(R.string.currency_preview), style = MaterialTheme.typography.labelMedium, color = c.heroMuted)
                MoneyText(PREVIEW_MINOR, info, MaterialTheme.typography.displaySmall, color = c.onHero, mutedColor = c.heroMuted, display = true)
                Text(stringResource(R.string.currency_preview_in_charts, MoneyFormatter.compact(-PREVIEW_MINOR, info)), style = MaterialTheme.typography.bodySmall, color = c.heroMuted)
            }
            Spacer(Modifier.height(18.dp))
            Row(
                Modifier.fillMaxWidth().ledgerCard().clickable(role = Role.Button) { showPicker = true }.padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.common_currency), style = MaterialTheme.typography.bodySmall, color = c.meta)
                    Text("${info.code} · ${info.name.replaceFirstChar { it.titlecase() }}", style = MaterialTheme.typography.titleSmall, color = c.ink)
                }
                Icon(ImageVector.vectorResource(R.drawable.ph_caret_right_regular), null, tint = c.meta, modifier = Modifier.size(16.dp))
            }

            val deviceLabel = stringResource(R.string.currency_number_format_device)
            val automaticLabel = stringResource(R.string.currency_option_automatic)
            OptionGroup(stringResource(R.string.currency_number_format), NumberStyle.entries.map { if (it == NumberStyle.AUTO) deviceLabel else it.sample }, NumberStyle.entries.indexOf(prefs.numberStyle)) {
                onPrefsChange(prefs.copy(numberStyle = NumberStyle.entries[it]))
            }
            OptionGroup(stringResource(R.string.currency_show_as), listOf(stringResource(R.string.currency_show_as_symbol, Currencies.resolve(currencyCode, prefs.copy(symbolDisplay = SymbolDisplay.SYMBOL)).symbol), stringResource(R.string.currency_show_as_code, info.code), stringResource(R.string.currency_show_as_custom)), prefs.symbolDisplay.ordinal) {
                onPrefsChange(prefs.copy(symbolDisplay = SymbolDisplay.entries[it]))
            }
            if (prefs.symbolDisplay == SymbolDisplay.CUSTOM) {
                Spacer(Modifier.height(8.dp))
                SearchFieldPlain(prefs.customSymbol, { onPrefsChange(prefs.copy(customSymbol = it.take(6))) }, stringResource(R.string.currency_custom_symbol_placeholder))
            }
            OptionGroup(stringResource(R.string.currency_symbol_position), listOf(automaticLabel, stringResource(R.string.currency_position_before), stringResource(R.string.currency_position_after)), prefs.symbolPosition.ordinal) {
                onPrefsChange(prefs.copy(symbolPosition = SymbolPosition.entries[it]))
            }
            OptionGroup(stringResource(R.string.currency_decimals), listOf(automaticLabel, stringResource(R.string.currency_decimals_always), stringResource(R.string.currency_decimals_never)), prefs.decimals.ordinal) {
                onPrefsChange(prefs.copy(decimals = DecimalsMode.entries[it]))
            }
            Spacer(Modifier.height(10.dp))
            Text(
                stringResource(R.string.currency_formatting_note),
                style = MaterialTheme.typography.bodySmall,
                color = c.meta,
            )
        }
    }

    if (showPicker) {
        CurrencyPickerSheet(
            selectedCode = currencyCode,
            prefs = prefs,
            onSelect = { code ->
                showPicker = false
                if (code != currencyCode) {
                    if (hasData) pendingCode = code else onCurrencyChange(code)
                }
            },
            onDismiss = { showPicker = false },
        )
    }
    pendingCode?.let { code ->
        val from = MoneyFormatter.format(1_000 * com.ledgerly.app.domain.money.Money.SCALE, info)
        val to = MoneyFormatter.format(1_000 * com.ledgerly.app.domain.money.Money.SCALE, Currencies.resolve(code, prefs))
        AlertDialog(
            onDismissRequest = { pendingCode = null },
            containerColor = c.card,
            title = { Text(stringResource(R.string.currency_change_title, code), style = MaterialTheme.typography.headlineMedium, color = c.ink) },
            text = { Text(stringResource(R.string.currency_change_body, from, to), style = MaterialTheme.typography.bodyMedium, color = c.secondary) },
            confirmButton = {
                TextButton(onClick = { onCurrencyChange(code); pendingCode = null }) { Text(stringResource(R.string.currency_change_confirm), color = c.ink) }
            },
            dismissButton = { TextButton(onClick = { pendingCode = null }) { Text(stringResource(R.string.common_cancel), color = c.secondary) } },
        )
    }
}

@Composable
private fun OptionGroup(title: String, options: List<String>, selected: Int, onSelect: (Int) -> Unit) {
    val c = LedgerTheme.colors
    Spacer(Modifier.height(18.dp))
    Text(title, style = MaterialTheme.typography.titleMedium, color = c.ink)
    Spacer(Modifier.height(8.dp))
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        options.forEachIndexed { i, label ->
            val active = i == selected
            Text(
                label,
                style = MaterialTheme.typography.bodyMedium,
                color = if (active) c.onAction else c.ink,
                modifier = Modifier
                    .clip(CircleShape)
                    .background(if (active) c.action else c.fill)
                    .clickable(role = Role.RadioButton) { onSelect(i) }
                    .padding(horizontal = 14.dp, vertical = 8.dp),
            )
        }
    }
}

@Composable
private fun SearchFieldPlain(value: String, onChange: (String) -> Unit, placeholder: String) {
    val c = LedgerTheme.colors
    Box(
        Modifier.fillMaxWidth().height(46.dp).clip(LedgerShapes.Input).background(c.fill).padding(horizontal = 14.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        if (value.isEmpty()) Text(placeholder, style = MaterialTheme.typography.bodyLarge, color = c.secondary)
        BasicTextField(
            value = value,
            onValueChange = onChange,
            singleLine = true,
            textStyle = MaterialTheme.typography.bodyLarge.copy(color = c.ink),
            cursorBrush = SolidColor(c.ink),
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

