package com.ledgerly.app.ui.components

import androidx.compose.ui.res.stringResource
import com.ledgerly.app.R
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.ledgerly.app.domain.stats.Fx
import com.ledgerly.app.ui.theme.LedgerTheme

/**
 * Exchange rates (spec D7): one field per foreign currency used by an account. Rates are typed
 * by hand — Ledgerly never fetches anything online — and stamped with when they were last changed.
 */
@Composable
fun RatesSheet(
    baseCode: String,
    foreignCodes: List<String>,
    rates: Map<String, Long>,
    onSave: (String, Long) -> Unit,
    onDismiss: () -> Unit,
) {
    val c = LedgerTheme.colors
    LedgerSheet(onDismiss = onDismiss) {
        Column(Modifier.fillMaxWidth().navigationBarsPadding().imePadding().padding(horizontal = 18.dp).padding(bottom = 16.dp)) {
            Text(stringResource(R.string.rates_title), style = MaterialTheme.typography.headlineMedium, color = c.ink)
            Text(
                stringResource(R.string.rates_intro, baseCode),
                style = MaterialTheme.typography.bodyMedium, color = c.secondary,
            )
            Spacer(Modifier.height(12.dp))
            if (foreignCodes.isEmpty()) {
                Text(stringResource(R.string.rates_none_needed, baseCode), style = MaterialTheme.typography.bodyMedium, color = c.meta)
            }
            foreignCodes.forEach { code ->
                var text by remember(code) { mutableStateOf(rates[code]?.let(Fx::formatRate) ?: "") }
                Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(R.string.rates_one_unit, code), style = MaterialTheme.typography.titleSmall, color = c.ink, modifier = Modifier.width(96.dp))
                    Box(Modifier.weight(1f).height(48.dp).clip(LedgerShapes.Input).background(c.fill).padding(horizontal = 14.dp), contentAlignment = Alignment.CenterStart) {
                        if (text.isEmpty()) Text(stringResource(R.string.rates_placeholder), style = MaterialTheme.typography.bodyLarge, color = c.secondary)
                        BasicTextField(
                            text,
                            { v -> text = v.filter { it.isDigit() || it == '.' || it == ',' }; Fx.parseRateMicro(text)?.let { onSave(code, it) } },
                            singleLine = true,
                            textStyle = MaterialTheme.typography.bodyLarge.copy(color = c.ink),
                            cursorBrush = SolidColor(c.ink),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    Spacer(Modifier.width(10.dp))
                    Text(baseCode, style = MaterialTheme.typography.titleSmall, color = c.secondary)
                }
                if (rates[code] == null) Text(stringResource(R.string.rates_unset_warning, code), style = MaterialTheme.typography.labelSmall, color = c.warning)
            }
        }
    }
}
