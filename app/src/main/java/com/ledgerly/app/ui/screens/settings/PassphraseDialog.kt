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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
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
        first.length < MIN_PASSPHRASE -> if (first.isEmpty()) "" else "Use at least $MIN_PASSPHRASE characters"
        first != second -> if (second.isEmpty()) "" else "The two passphrases don't match"
        else -> null
    }
    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        containerColor = c.card,
        title = {
            Text(
                when (mode) {
                    PassphraseMode.EXPORT -> "Protect this backup?"
                    PassphraseMode.AUTO_BACKUP -> "Encrypt daily backups"
                    PassphraseMode.UNLOCK -> "This backup is encrypted"
                },
                style = MaterialTheme.typography.headlineMedium,
                color = c.ink,
            )
        },
        text = {
            Column {
                Text(
                    when (mode) {
                        PassphraseMode.EXPORT -> "Add a passphrase to encrypt the file (AES-256). Leave it empty to save plain JSON that anyone with the file can read."
                        PassphraseMode.AUTO_BACKUP -> "New daily backups will be encrypted with this passphrase. Ledgerly never stores it and can't recover it: without it, those backups can't be restored."
                        PassphraseMode.UNLOCK -> "Enter the passphrase you chose when you made it."
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = c.secondary,
                )
                Spacer(Modifier.height(12.dp))
                SecretField(first, { first = it }, if (confirmTwice) "Passphrase" else "Passphrase")
                if (confirmTwice) {
                    Spacer(Modifier.height(8.dp))
                    SecretField(second, { second = it }, "Repeat passphrase")
                }
                val message = error ?: problem?.takeIf { it.isNotEmpty() }
                if (message != null) {
                    Text(message, style = MaterialTheme.typography.bodySmall, color = c.expense, modifier = Modifier.padding(top = 8.dp))
                }
                if (busy) {
                    Text("Working…", style = MaterialTheme.typography.bodySmall, color = c.meta, modifier = Modifier.padding(top = 8.dp))
                }
            }
        },
        confirmButton = {
            val ready = problem == null && !busy
            TextButton(onClick = { onConfirm(first.takeIf { it.isNotEmpty() }?.toCharArray()) }, enabled = ready) {
                Text(
                    when {
                        mode == PassphraseMode.UNLOCK -> "Open"
                        mode == PassphraseMode.EXPORT && first.isEmpty() -> "Save without"
                        mode == PassphraseMode.EXPORT -> "Encrypt and save"
                        else -> "Turn on"
                    },
                    color = if (ready) c.ink else c.meta,
                )
            }
        },
        dismissButton = { TextButton(onClick = onDismiss, enabled = !busy) { Text("Cancel", color = c.secondary) } },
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
