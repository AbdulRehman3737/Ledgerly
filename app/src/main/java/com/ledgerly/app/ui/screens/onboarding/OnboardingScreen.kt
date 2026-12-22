package com.ledgerly.app.ui.screens.onboarding

import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.ledgerly.app.R
import com.ledgerly.app.domain.money.Currencies
import com.ledgerly.app.domain.money.FormatPrefs
import com.ledgerly.app.ui.LedgerViewModel
import com.ledgerly.app.ui.components.CurrencyPickerSheet
import com.ledgerly.app.ui.components.MoneyText
import com.ledgerly.app.ui.components.PrimaryButton
import com.ledgerly.app.ui.components.heroSurface
import com.ledgerly.app.ui.components.ledgerCard
import com.ledgerly.app.ui.theme.LedgerTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Onboarding (spec C8, C10): 1) brand welcome on ruled pine with an odometer demo,
 * 2) currency detected from the device with a live preview, 3) start fresh, import from
 * Money Manager, or restore a backup.
 */
@Composable
fun OnboardingScreen(vm: LedgerViewModel, showIntro: Boolean, darkTheme: Boolean) {
    var step by rememberSaveable { mutableIntStateOf(if (showIntro) 0 else 1) }
    var currencyCode by rememberSaveable { mutableStateOf(Currencies.deviceDefault()) }
    Box(Modifier.fillMaxSize().background(LedgerTheme.colors.canvas)) {
        AnimatedContent(
            targetState = step,
            transitionSpec = {
                val dir = if (targetState > initialState) 1 else -1
                (slideInHorizontally { it * dir / 4 } + fadeIn()) togetherWith (slideOutHorizontally { -it * dir / 4 } + fadeOut())
            },
            label = "onboarding",
        ) { s ->
            when (s) {
                0 -> WelcomeStep(onNext = { step = 1 })
                1 -> CurrencyStep(currencyCode, { currencyCode = it }, onBack = if (showIntro) ({ step = 0 }) else null, onNext = { step = 2 })
                else -> StartStep(vm, currencyCode, onBack = { step = 1 })
            }
        }
    }
}

@Composable
private fun WelcomeStep(onNext: () -> Unit) {
    val c = LedgerTheme.colors
    var demo by remember { mutableLongStateOf(0L) }
    LaunchedEffect(Unit) {
        delay(400)
        demo = 21_289 * com.ledgerly.app.domain.money.Money.SCALE
        delay(1400)
        demo = 24_489 * com.ledgerly.app.domain.money.Money.SCALE
    }
    Column(Modifier.fillMaxSize().systemBarsPadding().padding(20.dp)) {
        Column(
            Modifier.fillMaxWidth().weight(1f).heroSurface().padding(28.dp),
            verticalArrangement = Arrangement.Bottom,
        ) {
            Icon(ImageVector.vectorResource(R.drawable.ic_launcher_foreground), null, tint = c.onHero, modifier = Modifier.size(84.dp))
            Spacer(Modifier.weight(1f))
            MoneyText(demo, Currencies.resolve(Currencies.deviceDefault()), MaterialTheme.typography.displayLarge, color = c.onHero, mutedColor = c.heroMuted, display = true)
            Spacer(Modifier.height(18.dp))
            Text(stringResource(R.string.onboarding_tagline), style = MaterialTheme.typography.displayMedium, color = c.onHero)
            Spacer(Modifier.height(10.dp))
            Text(
                stringResource(R.string.onboarding_welcome_body),
                style = MaterialTheme.typography.bodyLarge,
                color = c.heroMuted,
            )
        }
        Spacer(Modifier.height(20.dp))
        PrimaryButton(stringResource(R.string.onboarding_get_started), onNext)
    }
}

@Composable
private fun CurrencyStep(code: String, onCode: (String) -> Unit, onBack: (() -> Unit)?, onNext: () -> Unit) {
    val c = LedgerTheme.colors
    var showPicker by remember { mutableStateOf(false) }
    val info = Currencies.resolve(code)
    Column(Modifier.fillMaxSize().systemBarsPadding().padding(20.dp).verticalScroll(rememberScrollState())) {
        if (onBack != null) {
            com.ledgerly.app.ui.components.CircleIconButton(ImageVector.vectorResource(R.drawable.ph_arrow_left_regular), stringResource(R.string.common_back), onBack)
            Spacer(Modifier.height(20.dp))
        }
        Text(stringResource(R.string.onboarding_currency_title), style = MaterialTheme.typography.displaySmall, color = c.ink)
        Spacer(Modifier.height(8.dp))
        Text(stringResource(R.string.onboarding_currency_body), style = MaterialTheme.typography.bodyLarge, color = c.secondary)
        Spacer(Modifier.height(24.dp))
        Column(Modifier.fillMaxWidth().heroSurface().clickable(role = Role.Button) { showPicker = true }.padding(20.dp)) {
            Text("${info.code} · ${info.name.replaceFirstChar { it.titlecase() }}", style = MaterialTheme.typography.titleSmall, color = c.onHero)
            Spacer(Modifier.height(6.dp))
            MoneyText(1_234_567 * com.ledgerly.app.domain.money.Money.SCALE, info, MaterialTheme.typography.displayLarge, color = c.onHero, mutedColor = c.heroMuted, display = true)
            Spacer(Modifier.height(6.dp))
            Text(stringResource(R.string.onboarding_tap_to_change), style = MaterialTheme.typography.bodySmall, color = c.heroMuted)
        }
        Spacer(Modifier.height(24.dp))
        PrimaryButton(stringResource(R.string.onboarding_continue), onNext)
    }
    if (showPicker) {
        CurrencyPickerSheet(code, FormatPrefs(), onSelect = { onCode(it); showPicker = false }, onDismiss = { showPicker = false })
    }
}

@Composable
private fun StartStep(vm: LedgerViewModel, currencyCode: String, onBack: () -> Unit) {
    val c = LedgerTheme.colors
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val toast: (String) -> Unit = { Toast.makeText(context.applicationContext, it, Toast.LENGTH_LONG).show() }
    val xlsx = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val bytes = runCatching { context.contentResolver.openInputStream(uri)?.use { it.readBytes() } }.getOrNull()
            vm.ensureInitialized(currencyCode).join()
            if (bytes == null) return@launch toast(context.getString(R.string.onboarding_file_unreadable))
            val r = vm.importXlsx(bytes)
            toast(if (r.isSuccess) context.resources.getQuantityString(R.plurals.onboarding_imported, r.addedTransactions, r.addedTransactions) else r.warnings.firstOrNull() ?: context.getString(R.string.common_nothing_imported))
        }
    }
    val json = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val raw = runCatching { context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() } }.getOrNull().orEmpty()
            vm.ensureInitialized(currencyCode).join()
            val r = vm.importJson(raw)
            toast(if (r.isSuccess) context.resources.getQuantityString(R.plurals.onboarding_restored, r.addedTransactions, r.addedTransactions) else r.warnings.firstOrNull() ?: context.getString(R.string.common_nothing_imported))
        }
    }
    Column(Modifier.fillMaxSize().systemBarsPadding().padding(20.dp).verticalScroll(rememberScrollState())) {
        com.ledgerly.app.ui.components.CircleIconButton(ImageVector.vectorResource(R.drawable.ph_arrow_left_regular), stringResource(R.string.common_back), onBack)
        Spacer(Modifier.height(20.dp))
        Text(stringResource(R.string.onboarding_start_title), style = MaterialTheme.typography.displaySmall, color = c.ink)
        Spacer(Modifier.height(24.dp))
        StartOption(R.drawable.ph_sparkle_regular, stringResource(R.string.onboarding_start_fresh), stringResource(R.string.onboarding_start_fresh_sub)) { vm.ensureInitialized(currencyCode) }
        Spacer(Modifier.height(12.dp))
        StartOption(R.drawable.ph_file_xls_regular, stringResource(R.string.onboarding_switching), stringResource(R.string.onboarding_switching_sub)) {
            xlsx.launch(arrayOf("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", "application/octet-stream", "*/*"))
        }
        Spacer(Modifier.height(12.dp))
        StartOption(R.drawable.ph_upload_simple_regular, stringResource(R.string.onboarding_restore), stringResource(R.string.onboarding_restore_sub)) {
            json.launch(arrayOf("application/json", "text/plain", "*/*"))
        }
    }
}

@Composable
private fun StartOption(icon: Int, title: String, subtitle: String, onClick: () -> Unit) {
    val c = LedgerTheme.colors
    Row(
        Modifier.fillMaxWidth().ledgerCard().clickable(role = Role.Button, onClick = onClick).padding(18.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(44.dp).clip(CircleShape).background(c.fill), contentAlignment = Alignment.Center) {
            Icon(ImageVector.vectorResource(icon), null, tint = c.ink, modifier = Modifier.size(22.dp))
        }
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall, color = c.ink)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = c.meta)
        }
        Icon(ImageVector.vectorResource(R.drawable.ph_caret_right_regular), null, tint = c.meta, modifier = Modifier.size(16.dp))
    }
}
