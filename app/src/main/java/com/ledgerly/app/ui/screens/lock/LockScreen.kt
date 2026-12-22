package com.ledgerly.app.ui.screens.lock

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.ledgerly.app.R
import com.ledgerly.app.ui.components.PrimaryButton
import com.ledgerly.app.ui.components.heroSurface
import com.ledgerly.app.ui.theme.LedgerTheme

/** Shown while app lock is on and the user hasn't authenticated; nothing of the ledger is visible. */
@Composable
fun LockScreen(onUnlock: () -> Unit) {
    val c = LedgerTheme.colors
    Column(Modifier.fillMaxSize().background(c.canvas).systemBarsPadding().padding(20.dp)) {
        Column(
            Modifier.weight(1f).heroSurface().padding(28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Icon(ImageVector.vectorResource(R.drawable.ic_launcher_foreground), null, tint = c.onHero, modifier = Modifier.size(120.dp))
            Spacer(Modifier.height(12.dp))
            Text(stringResource(R.string.lock_title), style = MaterialTheme.typography.displaySmall, color = c.onHero, textAlign = TextAlign.Center)
            Spacer(Modifier.height(6.dp))
            Text(stringResource(R.string.lock_body), style = MaterialTheme.typography.bodyLarge, color = c.heroMuted, textAlign = TextAlign.Center)
        }
        Spacer(Modifier.height(20.dp))
        PrimaryButton(stringResource(R.string.lock_unlock), onUnlock)
    }
}
