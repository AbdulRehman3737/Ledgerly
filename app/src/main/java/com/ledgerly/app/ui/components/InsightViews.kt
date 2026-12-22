package com.ledgerly.app.ui.components

import androidx.compose.ui.res.stringResource
import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import com.ledgerly.app.R
import com.ledgerly.app.domain.money.CurrencyInfo
import com.ledgerly.app.domain.money.MoneyFormatter
import com.ledgerly.app.domain.stats.CatStat
import com.ledgerly.app.domain.stats.Insight
import com.ledgerly.app.ui.theme.LedgerTheme
import kotlinx.coroutines.launch
import java.io.File
import java.time.YearMonth
import java.time.format.DateTimeFormatter

/** One plain-language insight on a card (spec Phase 4). */
@Composable
fun InsightCard(insight: Insight, modifier: Modifier = Modifier) {
    val c = LedgerTheme.colors
    val (icon, tint) = when (insight.kind) {
        Insight.Kind.UP -> R.drawable.ph_arrow_up_right_regular to c.warning
        Insight.Kind.DOWN -> R.drawable.ph_arrow_down_right_regular to c.income
        Insight.Kind.UNUSUAL -> R.drawable.ph_warning_regular to c.warning
        Insight.Kind.HABIT -> R.drawable.ph_repeat_regular to c.pine
        Insight.Kind.STREAK -> R.drawable.ph_sparkle_regular to c.champagne
    }
    Row(modifier.fillMaxWidth().ledgerCard().padding(16.dp), verticalAlignment = Alignment.Top) {
        Box(Modifier.size(36.dp).clip(LedgerShapes.Small).background(tint.copy(alpha = 0.14f)), contentAlignment = Alignment.Center) {
            Icon(ImageVector.vectorResource(icon), null, tint = tint, modifier = Modifier.size(18.dp))
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(insight.title, style = MaterialTheme.typography.titleSmall, color = c.ink)
            Spacer(Modifier.height(2.dp))
            Text(insight.body, style = MaterialTheme.typography.bodySmall, color = c.secondary)
        }
    }
}

/**
 * Monthly recap: a shareable card on ruled pine. Contains only totals and category names —
 * never notes — so sharing it never leaks where you were.
 */
@Composable
fun RecapSheet(
    month: YearMonth,
    spent: Long,
    earned: Long,
    top: List<CatStat>,
    quietDays: Int,
    currency: CurrencyInfo,
    onDismiss: () -> Unit,
) {
    val c = LedgerTheme.colors
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val layer = rememberGraphicsLayer()
    LedgerSheet(onDismiss = onDismiss) {
        Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 18.dp).padding(bottom = 14.dp)) {
            Text(stringResource(R.string.insight_recap_title, month.format(DateTimeFormatter.ofPattern("MMMM"))), style = MaterialTheme.typography.headlineMedium, color = c.ink)
            Spacer(Modifier.height(12.dp))
            Box(
                Modifier.drawWithContent {
                    layer.record { this@drawWithContent.drawContent() }
                    drawLayer(layer)
                },
            ) {
                Column(Modifier.fillMaxWidth().heroSurface().padding(22.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(stringResource(R.string.insight_recap_brand, month.format(DateTimeFormatter.ofPattern("MMMM yyyy"))), style = MaterialTheme.typography.labelMedium, color = c.heroMuted)
                    Text(stringResource(R.string.common_spent), style = MaterialTheme.typography.bodySmall, color = c.heroMuted)
                    MoneyText(spent, currency, MaterialTheme.typography.displayLarge, color = c.onHero, mutedColor = c.heroMuted, display = true)
                    Row {
                        Column(Modifier.weight(1f)) {
                            Text(stringResource(R.string.common_earned), style = MaterialTheme.typography.labelSmall, color = c.heroMuted)
                            Text(MoneyFormatter.format(earned, currency), style = MaterialTheme.typography.titleSmall, color = c.onHero)
                        }
                        Column(Modifier.weight(1f)) {
                            Text(stringResource(R.string.insight_no_spend_days), style = MaterialTheme.typography.labelSmall, color = c.heroMuted)
                            Text(quietDays.toString(), style = MaterialTheme.typography.titleSmall, color = c.onHero)
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                    top.take(3).forEachIndexed { i, s ->
                        Row {
                            Text("${i + 1}. ${s.category.name}", style = MaterialTheme.typography.bodyMedium, color = c.onHero, modifier = Modifier.weight(1f))
                            Text(MoneyFormatter.format(s.amountMinor, currency), style = MaterialTheme.typography.bodyMedium, color = c.heroMuted)
                        }
                    }
                }
            }
            Spacer(Modifier.height(14.dp))
            val shareChooserTitle = stringResource(R.string.insight_share_recap)
            PrimaryButton(stringResource(R.string.insight_share_image), {
                scope.launch {
                    val bmp = layer.toImageBitmap().asAndroidBitmap()
                    val dir = File(context.cacheDir, "shared").apply { mkdirs() }
                    val file = File(dir, "ledgerly-recap-$month.png")
                    file.outputStream().use { bmp.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
                    val uri = FileProvider.getUriForFile(context, context.packageName + ".files", file)
                    val send = Intent(Intent.ACTION_SEND).apply {
                        type = "image/png"
                        putExtra(Intent.EXTRA_STREAM, uri)
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    }
                    context.startActivity(Intent.createChooser(send, shareChooserTitle))
                }
            })
            Text(stringResource(R.string.insight_recap_privacy_note), style = MaterialTheme.typography.bodySmall, color = c.meta, modifier = Modifier.padding(top = 8.dp))
        }
    }
}
