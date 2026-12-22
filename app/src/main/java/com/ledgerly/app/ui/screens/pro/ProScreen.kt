package com.ledgerly.app.ui.screens.pro

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.widget.Toast
import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ledgerly.app.R
import com.ledgerly.app.ui.LedgerViewModel
import com.ledgerly.app.ui.components.CircleIconButton
import com.ledgerly.app.ui.components.LedgerRule
import com.ledgerly.app.ui.components.LedgerSheet
import com.ledgerly.app.ui.components.ListGroup
import com.ledgerly.app.ui.components.PrimaryButton
import com.ledgerly.app.ui.components.heroSurface
import com.ledgerly.app.ui.theme.LedgerTheme
import kotlinx.coroutines.launch

/** Everything Ledgerly Pro adds. The free app keeps every core feature without limits. */
enum class ProFeature(@DrawableRes val icon: Int, val title: String, val line: String) {
    WIDGETS(R.drawable.ph_device_mobile_duotone, "Home-screen widgets", "This month's spending and quick add, right on your home screen."),
    CURRENCIES(R.drawable.ph_globe_regular, "Multiple currencies", "Accounts in other currencies, converted at your own rates."),
    RECEIPTS(R.drawable.ph_receipt_duotone, "Receipt photos", "Attach a photo to any entry. Stored only on this phone."),
    DEBTS_GOALS(R.drawable.ph_hand_coins_duotone, "Debts and goals", "Who owes whom, partial payments, and savings targets that keep you on track."),
    INSIGHTS(R.drawable.ph_chart_line_up_duotone, "Deeper insights and recaps", "Every \"For you\" card, plus a shareable monthly recap image."),
    AUTO_BACKUP(R.drawable.ph_cloud_duotone, "Daily auto-backup", "A fresh copy in a folder you choose every day, optionally encrypted."),
}

fun Context.findActivity(): Activity? {
    var c: Context? = this
    while (c is ContextWrapper) {
        if (c is Activity) return c
        c = c.baseContext
    }
    return null
}

/** Small champagne "Pro" tag shown beside locked features. */
@Composable
fun ProBadge(modifier: Modifier = Modifier) {
    val c = LedgerTheme.colors
    Text(
        "Pro",
        style = MaterialTheme.typography.labelSmall,
        color = c.ink,
        modifier = modifier
            .clip(CircleShape)
            .border(0.75.dp, c.champagne, CircleShape)
            .padding(horizontal = 8.dp, vertical = 2.dp),
    )
}

/** Full-screen Pro page, reached from Settings. */
@Composable
fun ProScreen(vm: LedgerViewModel, onBack: () -> Unit) {
    val c = LedgerTheme.colors
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            CircleIconButton(ImageVector.vectorResource(R.drawable.ph_arrow_left_regular), "Back", onBack)
            Spacer(Modifier.width(14.dp))
            Text("Ledgerly Pro", style = MaterialTheme.typography.displaySmall, color = c.ink)
        }
        ProContent(vm, highlight = null, modifier = Modifier.padding(horizontal = 16.dp).padding(bottom = 32.dp))
    }
}

/** The same content as a sheet, opened by any gate. Closes itself once Pro unlocks. */
@Composable
fun ProSheet(vm: LedgerViewModel, feature: ProFeature?, onDismiss: () -> Unit) {
    val isPro by vm.isPro.collectAsStateWithLifecycle()
    LaunchedEffect(isPro) { if (isPro) onDismiss() }
    LedgerSheet(onDismiss = onDismiss) {
        Column(Modifier.fillMaxWidth().navigationBarsPadding().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = 16.dp)) {
            ProContent(vm, highlight = feature)
        }
    }
}

/**
 * Remembers which gate was hit and shows the Pro sheet for it.
 * Usage: `val gate = rememberProGate(vm)`, then `gate.require(ProFeature.X) { doIt() }`.
 */
class ProGate internal constructor(private val isPro: () -> Boolean, private val show: (ProFeature) -> Unit) {
    /** Runs [action] when Pro is unlocked; otherwise opens the Pro sheet for [feature]. */
    fun require(feature: ProFeature, action: () -> Unit) {
        if (isPro()) action() else show(feature)
    }
    fun show(feature: ProFeature) = show.invoke(feature)
}

@Composable
fun rememberProGate(vm: LedgerViewModel): ProGate {
    val isPro by vm.isPro.collectAsStateWithLifecycle()
    var open by remember { mutableStateOf<ProFeature?>(null) }
    open?.let { f -> ProSheet(vm, f, onDismiss = { open = null }) }
    val latest = androidx.compose.runtime.rememberUpdatedState(isPro)
    return remember { ProGate(isPro = { latest.value }, show = { open = it }) }
}

@Composable
fun ProContent(vm: LedgerViewModel, highlight: ProFeature?, modifier: Modifier = Modifier) {
    val c = LedgerTheme.colors
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val isPro by vm.isPro.collectAsStateWithLifecycle()
    val pending by vm.proPending.collectAsStateWithLifecycle()
    val price by vm.proPrice.collectAsStateWithLifecycle()
    val debug by vm.proDebugOverride.collectAsStateWithLifecycle()
    var busy by remember { mutableStateOf(false) }
    val toast: (String) -> Unit = { Toast.makeText(context.applicationContext, it, Toast.LENGTH_LONG).show() }

    LaunchedEffect(Unit) { vm.refreshPro() }

    Column(modifier.fillMaxWidth()) {
        Column(Modifier.fillMaxWidth().heroSurface().padding(20.dp)) {
            Icon(ImageVector.vectorResource(R.drawable.ph_sparkle_duotone), null, tint = c.champagne, modifier = Modifier.size(26.dp))
            Spacer(Modifier.height(10.dp))
            Text(
                when {
                    isPro -> "Pro is unlocked. Thank you."
                    highlight != null -> highlight.title + " is part of Ledgerly Pro"
                    else -> "One purchase. Yours for good."
                },
                style = MaterialTheme.typography.headlineMedium,
                color = c.onHero,
            )
            Spacer(Modifier.height(6.dp))
            Text(
                "No subscription, no account, no ads, no tracking. Everything you have today stays free.",
                style = MaterialTheme.typography.bodyMedium,
                color = c.heroMuted,
            )
        }

        Spacer(Modifier.height(16.dp))
        ListGroup {
            ProFeature.entries.forEachIndexed { i, f ->
                if (i > 0) LedgerRule(startInset = 56.dp)
                FeatureRow(f, highlighted = f == highlight, unlocked = isPro)
            }
        }

        Spacer(Modifier.height(20.dp))
        if (isPro) {
            Text(
                "Every Pro feature is on. Restoring on a new phone happens automatically with the same Google account.",
                style = MaterialTheme.typography.bodyMedium,
                color = c.secondary,
                modifier = Modifier.padding(horizontal = 4.dp),
            )
        } else {
            if (pending) {
                Text(
                    "Your purchase is pending. Pro unlocks as soon as Google Play confirms the payment.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = c.warning,
                    modifier = Modifier.padding(horizontal = 4.dp).padding(bottom = 12.dp),
                )
            }
            PrimaryButton(
                text = price?.let { "Unlock Pro for $it" } ?: "Unlock Pro",
                enabled = !busy && !pending,
                onClick = {
                    val activity = context.findActivity() ?: return@PrimaryButton
                    busy = true
                    scope.launch {
                        vm.buyPro(activity)?.let(toast)
                        busy = false
                    }
                },
            )
            Text(
                "One-time purchase through Google Play" + (price?.let { " · $it" } ?: ""),
                style = MaterialTheme.typography.bodySmall,
                color = c.meta,
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            )
        }
        Spacer(Modifier.height(8.dp))
        Text(
            "Restore purchase",
            style = MaterialTheme.typography.labelLarge,
            color = c.secondary,
            modifier = Modifier
                .align(Alignment.CenterHorizontally)
                .clip(CircleShape)
                .clickable(role = Role.Button, enabled = !busy) {
                    busy = true
                    scope.launch {
                        toast(vm.restorePro())
                        busy = false
                    }
                }
                .padding(horizontal = 14.dp, vertical = 10.dp),
        )

        if (vm.proDebugAvailable) {
            Spacer(Modifier.height(12.dp))
            Row(
                Modifier.fillMaxWidth().clip(CircleShape).background(c.fill)
                    .clickable(role = Role.Switch) { vm.setProDebugOverride(!debug) }
                    .padding(horizontal = 16.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Debug build: pretend Pro is unlocked", style = MaterialTheme.typography.bodySmall, color = c.secondary, modifier = Modifier.weight(1f))
                Switch(
                    checked = debug,
                    onCheckedChange = { vm.setProDebugOverride(it) },
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = c.onAction, checkedTrackColor = c.action,
                        uncheckedThumbColor = c.secondary, uncheckedTrackColor = c.fill, uncheckedBorderColor = c.outlineSoft,
                    ),
                )
            }
        }
    }
}

@Composable
private fun FeatureRow(f: ProFeature, highlighted: Boolean, unlocked: Boolean) {
    val c = LedgerTheme.colors
    Row(
        Modifier.fillMaxWidth()
            .then(if (highlighted) Modifier.background(c.primaryContainer.copy(alpha = 0.35f)) else Modifier)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(ImageVector.vectorResource(f.icon), null, tint = if (highlighted) c.pine else c.secondary, modifier = Modifier.size(22.dp))
        Spacer(Modifier.width(18.dp))
        Column(Modifier.weight(1f)) {
            Text(f.title, style = MaterialTheme.typography.titleSmall, color = c.ink)
            Text(f.line, style = MaterialTheme.typography.bodySmall, color = c.meta)
        }
        if (unlocked) {
            Spacer(Modifier.width(8.dp))
            Box(Modifier.size(22.dp), contentAlignment = Alignment.Center) {
                Icon(ImageVector.vectorResource(R.drawable.ph_check_regular), "Included", tint = c.income, modifier = Modifier.size(18.dp))
            }
        }
    }
}

/** Compact inline prompt used in place of a locked card. */
@Composable
fun ProTeaser(title: String, line: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val c = LedgerTheme.colors
    Row(
        modifier.fillMaxWidth().clip(com.ledgerly.app.ui.components.LedgerShapes.Card)
            .border(0.75.dp, c.outlineSoft, com.ledgerly.app.ui.components.LedgerShapes.Card)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Icon(ImageVector.vectorResource(R.drawable.ph_sparkle_duotone), null, tint = c.champagne, modifier = Modifier.size(22.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall, color = c.ink)
            Text(line, style = MaterialTheme.typography.bodySmall, color = c.meta)
        }
        ProBadge()
    }
}
