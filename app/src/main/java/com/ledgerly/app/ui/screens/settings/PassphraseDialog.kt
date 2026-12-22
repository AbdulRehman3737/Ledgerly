package com.ledgerly.app.ui.screens.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.ledgerly.app.R
import com.ledgerly.app.ui.components.LedgerShapes
import com.ledgerly.app.ui.theme.LedgerTheme

enum class PassphraseMode { EXPORT, AUTO_BACKUP, UNLOCK }

const val MIN_PASSPHRASE = 8

/**
 * Asks for a backup passphrase.
 * EXPORT: optional, typed twice; empty keeps the plain JSON backup.
 * AUTO_BACKUP: required, typed twice.
 * UNLOCK: typed once to open an encrypted backup; [error] shows a wrong-passphrase message.
 */
@Composable
fun PassphraseDialog(
    mode: PassphraseMode,
    onConfirm: (CharArray?) -> Unit,
    onDismiss: () -> Unit,
    error: String? = null,
    busy: Boolean = false,
) {
    val c = LedgerTheme.colors
    var first by remember { mutableStateOf("") }
    var second by remember { mutableStateOf("") }
    val confirmTwice = mode != PassphraseMode.UNLOCK
    val problem = when {
        mode == PassphraseMode.UNLOCK -> if (first.isEmpty()) "" else null
        mode == PassphraseMode.EXPORT && first.isEmpty() && second.isEmpty() -> null
        first.length < MIN_PASSPHRASE -> if (first.isEmpty()) "" else pluralStringResource(R.plurals.passphrase_min_length, MIN_PASSPHRASE, MIN_PASSPHRASE)
        first != second -> if (second.isEmpty()) "" else stringResource(R.string.passphrase_mismatch)
        else -> null
    }
    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        containerColor = c.card,
        title = {
            Text(
                when (mode) {
                    PassphraseMode.EXPORT -> stringResource(R.string.passphrase_export_title)
                    PassphraseMode.AUTO_BACKUP -> stringResource(R.string.passphrase_auto_title)
                    PassphraseMode.UNLOCK -> stringResource(R.string.passphrase_unlock_title)
                },
                style = MaterialTheme.typography.headlineMedium,
                color = c.ink,
            )
        },
        text = {
            Column {
                Text(
                    when (mode) {
                        PassphraseMode.EXPORT -> stringResource(R.string.passphrase_export_body)
                        PassphraseMode.AUTO_BACKUP -> stringResource(R.string.passphrase_auto_body)
                        PassphraseMode.UNLOCK -> stringResource(R.string.passphrase_unlock_body)
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = c.secondary,
                )
                Spacer(Modifier.height(12.dp))
                SecretField(first, { first = it }, stringResource(R.string.passphrase_hint))
                if (confirmTwice) {
                    Spacer(Modifier.height(8.dp))
                    SecretField(second, { second = it }, stringResource(R.string.passphrase_repeat_hint))
                }
                val message = error ?: problem?.takeIf { it.isNotEmpty() }
                if (message != null) {
                    Text(message, style = MaterialTheme.typography.bodySmall, color = c.expense, modifier = Modifier.padding(top = 8.dp))
                }
                if (busy) {
                    Text(stringResource(R.string.passphrase_working), style = MaterialTheme.typography.bodySmall, color = c.meta, modifier = Modifier.padding(top = 8.dp))
                }
            }
        },
        confirmButton = {
            val ready = problem == null && !busy
            TextButton(onClick = { onConfirm(first.takeIf { it.isNotEmpty() }?.toCharArray()) }, enabled = ready) {
                Text(
                    when {
                        mode == PassphraseMode.UNLOCK -> stringResource(R.string.passphrase_open)
                        mode == PassphraseMode.EXPORT && first.isEmpty() -> stringResource(R.string.passphrase_save_without)
                        mode == PassphraseMode.EXPORT -> stringResource(R.string.passphrase_encrypt_save)
                        else -> stringResource(R.string.passphrase_turn_on)
                    },
                    color = if (ready) c.ink else c.meta,
                )
            }
        },
        dismissButton = { TextButton(onClick = onDismiss, enabled = !busy) { Text(stringResource(R.string.common_cancel), color = c.secondary) } },
    )
}

@Composable
private fun SecretField(value: String, onChange: (String) -> Unit, placeholder: String) {
    val c = LedgerTheme.colors
    Box(Modifier.fillMaxWidth().height(48.dp).clip(LedgerShapes.Input).background(c.fill).padding(horizontal = 14.dp), contentAlignment = Alignment.CenterStart) {
        if (value.isEmpty()) Text(placeholder, style = MaterialTheme.typography.bodyLarge, color = c.meta)
        BasicTextField(
            value, onChange, singleLine = true,
            textStyle = MaterialTheme.typography.bodyLarge.copy(color = c.ink),
            cursorBrush = SolidColor(c.ink),
            visualTransformation = PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, autoCorrectEnabled = false),
            modifier = Modifier.fillMaxWidth(),
        )
    }
}
