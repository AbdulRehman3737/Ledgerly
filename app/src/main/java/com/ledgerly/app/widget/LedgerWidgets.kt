package com.ledgerly.app.widget

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.updateAll
import androidx.glance.background
import androidx.glance.color.ColorProvider
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import com.ledgerly.app.LedgerlyApp
import com.ledgerly.app.MainActivity
import com.ledgerly.app.R
import com.ledgerly.app.data.billing.ProCache
import com.ledgerly.app.data.work.Notifier
import com.ledgerly.app.domain.model.TxType
import com.ledgerly.app.domain.money.Currencies
import com.ledgerly.app.domain.money.MoneyFormatter
import com.ledgerly.app.domain.money.SignMode
import com.ledgerly.app.domain.stats.Statistics
import com.ledgerly.app.ui.theme.DarkCard
import com.ledgerly.app.ui.theme.DarkHeroBottom
import com.ledgerly.app.ui.theme.DarkHeroMuted
import com.ledgerly.app.ui.theme.DarkInk
import com.ledgerly.app.ui.theme.DarkMeta
import com.ledgerly.app.ui.theme.DarkOnHero
import com.ledgerly.app.ui.theme.LightCard
import com.ledgerly.app.ui.theme.LightHeroBottom
import com.ledgerly.app.ui.theme.LightHeroMuted
import com.ledgerly.app.ui.theme.LightInk
import com.ledgerly.app.ui.theme.LightMeta
import com.ledgerly.app.ui.theme.LightOnHero
import kotlinx.coroutines.flow.first
import java.time.LocalDate
import java.time.YearMonth

/** Snapshot of what the widgets show, read once per update. */
private data class WidgetData(
    val spent: String,
    val monthLabel: String,
    val series: List<Long>,
    val recent: List<Pair<String, String>>,
)

private suspend fun load(context: Context): WidgetData {
    val repo = (context.applicationContext as LedgerlyApp).container.repository
    val ledger = repo.ledger.first()
    val month = YearMonth.now()
    if (ledger == null) return WidgetData("—", month.month.name.lowercase().replaceFirstChar { it.uppercase() }, emptyList(), emptyList())
    val currency = Currencies.resolve(ledger.currencyCode, repo.formatPrefs.first())
    val txs = repo.transactions.first()
    val series = Statistics.cumulativeDaily(txs, TxType.EXPENSE, month, LocalDate.now().dayOfMonth)
    val recent = txs.take(3).map { t ->
        val title = t.transaction.note.ifBlank { t.category?.name ?: context.getString(R.string.widget_transaction_fallback) }
        val income = t.transaction.type == TxType.INCOME
        title to MoneyFormatter.formatDirectional(t.transaction.amountMinor, currency, income)
    }
    return WidgetData(
        spent = MoneyFormatter.format(series.lastOrNull() ?: 0L, currency, SignMode.NONE),
        monthLabel = context.getString(R.string.widget_spent_in_month, month.month.name.lowercase().replaceFirstChar { it.uppercase() }),
        series = series,
        recent = recent,
    )
}

/** Cumulative-spend sparkline drawn into a bitmap (Glance can't draw paths itself). */
private fun sparkline(series: List<Long>, days: Int, color: Int): Bitmap {
    val w = 600
    val h = 120
    val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    if (series.size < 2) return bmp
    val max = (series.maxOrNull() ?: 1L).coerceAtLeast(1L).toFloat()
    val path = Path()
    series.forEachIndexed { i, v ->
        val x = w * i / (days - 1).coerceAtLeast(1).toFloat()
        val y = h - 8 - (h - 16) * (v / max)
        if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
    }
    Canvas(bmp).drawPath(path, Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 6f
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
        this.color = color
    })
    return bmp
}

private fun addIntent(context: Context) = Intent(context, MainActivity::class.java).apply {
    action = Notifier.ACTION_ADD
    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
}

private val heroBg = ColorProvider(day = LightHeroBottom, night = DarkHeroBottom)
private val heroText = ColorProvider(day = LightOnHero, night = DarkOnHero)
private val heroMuted = ColorProvider(day = LightHeroMuted, night = DarkHeroMuted)
private val cardBg = ColorProvider(day = LightCard, night = DarkCard)
private val ink = ColorProvider(day = LightInk, night = DarkInk)
private val meta = ColorProvider(day = LightMeta, night = DarkMeta)

@Composable
private fun AddButton(context: Context) {
    Box(
        GlanceModifier.size(40.dp).cornerRadius(20.dp).background(heroText)
            .clickable(actionStartActivity(addIntent(context))),
        contentAlignment = Alignment.Center,
    ) {
        Image(ImageProvider(R.drawable.ph_plus_regular), contentDescription = context.getString(R.string.common_add_transaction), modifier = GlanceModifier.size(20.dp))
    }
}

/**
 * Shown instead of the widget's data when Ledgerly Pro isn't unlocked: a small, quiet prompt.
 * Tapping opens the app on the Pro page. No data is read or shown.
 */
@Composable
private fun ProPrompt(context: Context) {
    Column(
        GlanceModifier.fillMaxSize().cornerRadius(24.dp).background(heroBg).padding(horizontal = 16.dp, vertical = 12.dp)
            .clickable(actionStartActivity(proIntent(context))),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(context.getString(R.string.common_ledgerly_pro), style = TextStyle(color = heroText, fontSize = 16.sp, fontWeight = FontWeight.Medium), maxLines = 1)
        Text(context.getString(R.string.widget_pro_prompt), style = TextStyle(color = heroMuted, fontSize = 12.sp), maxLines = 2)
    }
}

private fun proIntent(context: Context) = Intent(context, MainActivity::class.java).apply {
    action = MainActivity.ACTION_OPEN_PRO
    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
}

/** 2×1: "Spent in October" + amount + add. */
class SpendWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        if (!ProCache.isPro(context)) {
            return provideContent { ProPrompt(context) }
        }
        val data = load(context)
        provideContent {
            Row(
                GlanceModifier.fillMaxSize().cornerRadius(24.dp).background(heroBg).padding(horizontal = 16.dp, vertical = 12.dp)
                    .clickable(actionStartActivity(Intent(context, MainActivity::class.java))),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(GlanceModifier.defaultWeight()) {
                    Text(data.monthLabel, style = TextStyle(color = heroMuted, fontSize = 12.sp))
                    Text(data.spent, style = TextStyle(color = heroText, fontSize = 24.sp, fontWeight = FontWeight.Medium), maxLines = 1)
                }
                AddButton(context)
            }
        }
    }
}

/** 4×2: amount, pace sparkline and the last three entries. */
class OverviewWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        if (!ProCache.isPro(context)) {
            return provideContent { ProPrompt(context) }
        }
        val data = load(context)
        val days = YearMonth.now().lengthOfMonth()
        val dark = (context.resources.configuration.uiMode and android.content.res.Configuration.UI_MODE_NIGHT_MASK) == android.content.res.Configuration.UI_MODE_NIGHT_YES
        val spark = sparkline(data.series, days, (if (dark) DarkOnHero else LightOnHero).value.toLong().let { android.graphics.Color.argb((LightOnHero.alpha * 255).toInt(), ((if (dark) DarkOnHero else LightOnHero).red * 255).toInt(), ((if (dark) DarkOnHero else LightOnHero).green * 255).toInt(), ((if (dark) DarkOnHero else LightOnHero).blue * 255).toInt()) })
        provideContent {
            Column(GlanceModifier.fillMaxSize().cornerRadius(24.dp).background(cardBg)) {
                Row(
                    GlanceModifier.fillMaxWidth().cornerRadius(24.dp).background(heroBg).padding(14.dp)
                        .clickable(actionStartActivity(Intent(context, MainActivity::class.java))),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(GlanceModifier.defaultWeight()) {
                        Text(data.monthLabel, style = TextStyle(color = heroMuted, fontSize = 12.sp))
                        Text(data.spent, style = TextStyle(color = heroText, fontSize = 22.sp, fontWeight = FontWeight.Medium), maxLines = 1)
                        Spacer(GlanceModifier.height(4.dp))
                        Image(ImageProvider(spark), contentDescription = context.getString(R.string.widget_sparkline_description), modifier = GlanceModifier.fillMaxWidth().height(28.dp))
                    }
                    Spacer(GlanceModifier.width(10.dp))
                    AddButton(context)
                }
                Column(GlanceModifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 8.dp)) {
                    if (data.recent.isEmpty()) Text(context.getString(R.string.widget_nothing_logged), style = TextStyle(color = meta, fontSize = 13.sp))
                    data.recent.forEach { (title, amount) ->
                        Row(GlanceModifier.fillMaxWidth().padding(vertical = 3.dp)) {
                            Text(title, style = TextStyle(color = ink, fontSize = 13.sp), maxLines = 1, modifier = GlanceModifier.defaultWeight())
                            Text(amount, style = TextStyle(color = ink, fontSize = 13.sp, fontWeight = FontWeight.Medium), maxLines = 1)
                        }
                    }
                }
            }
        }
    }
}

class SpendWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = SpendWidget()
}

class OverviewWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = OverviewWidget()
}

object LedgerWidgets {
    /** Refreshes both widgets after data changes; harmless when none are placed. */
    suspend fun refresh(context: Context) {
        runCatching {
            SpendWidget().updateAll(context)
            OverviewWidget().updateAll(context)
        }
    }
}
