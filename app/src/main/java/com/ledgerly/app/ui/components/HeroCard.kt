package com.ledgerly.app.ui.components

import androidx.compose.ui.res.stringResource
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.ledgerly.app.R
import com.ledgerly.app.domain.money.CurrencyInfo
import com.ledgerly.app.domain.money.MoneyFormatter
import com.ledgerly.app.ui.theme.LedgerTheme

/** Pine gradient + ledger ruling + top-left highlight + colored shadow (spec C7 hero). */
@Composable
fun Modifier.heroSurface(): Modifier {
    val c = LedgerTheme.colors
    val shape = LedgerShapes.Hero
    return this
        .softShadow(
            shape,
            color = if (c.isDark) Color.Black.copy(alpha = 0.7f) else c.heroBottom.copy(alpha = 0.55f),
            blur = 40.dp, offsetY = 18.dp, spread = (-18).dp, fill = c.heroBottom,
        )
        .clip(shape)
        .background(Brush.linearGradient(listOf(c.heroTop, c.heroBottom), start = Offset.Zero, end = Offset.Infinite))
        .drawBehind {
            // Top-left radial highlight
            drawRect(
                Brush.radialGradient(
                    listOf(Color.White.copy(alpha = 0.12f), Color.Transparent),
                    center = Offset(0f, 0f),
                    radius = size.width * 0.9f,
                ),
            )
            // Ledger ruling: 1dp rules every 19dp at white 3.5%
            val step = 19.dp.toPx()
            var y = step
            while (y < size.height) {
                drawLine(Color.White.copy(alpha = 0.035f), Offset(0f, y), Offset(size.width, y), strokeWidth = 1.dp.toPx())
                y += step
            }
        }
        .border(0.5.dp, Color.White.copy(alpha = 0.10f), shape)
}

data class HeroStat(val label: String, val value: String)

/**
 * Home hero: "Spent this month", odometer amount, pace chart vs last month, three stats.
 *
 * @param thisMonth cumulative spend per day so far (index 0 = day 1), minor units
 * @param lastMonth cumulative spend per day for the previous month, minor units
 */
@Composable
fun HeroCard(
    eyebrow: String,
    amountMinor: Long,
    currency: CurrencyInfo,
    thisMonth: List<Long>,
    lastMonth: List<Long>,
    daysInMonth: Int,
    deltaLabel: String?,
    deltaDown: Boolean,
    stats: List<HeroStat>,
    modifier: Modifier = Modifier,
) {
    val c = LedgerTheme.colors
    Column(
        modifier = modifier
            .fillMaxWidth()
            .heroSurface()
            .padding(start = 18.dp, end = 18.dp, top = 18.dp, bottom = 14.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(eyebrow, style = MaterialTheme.typography.labelMedium, color = c.heroMuted, modifier = Modifier.weight(1f))
            if (deltaLabel != null) {
                Row(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.10f))
                        .padding(horizontal = 9.dp, vertical = 3.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Icon(
                        ImageVector.vectorResource(if (deltaDown) R.drawable.ph_arrow_down_right_regular else R.drawable.ph_arrow_up_right_regular),
                        contentDescription = null,
                        tint = c.onHero,
                        modifier = Modifier.width(12.dp).height(12.dp),
                    )
                    Text(deltaLabel, style = MaterialTheme.typography.labelMedium, color = c.onHero)
                }
            }
        }
        Spacer(Modifier.height(2.dp))
        MoneyText(
            amountMinor = amountMinor,
            currency = currency,
            style = MaterialTheme.typography.displayLarge,
            color = c.onHero,
            mutedColor = c.heroMuted,
            display = true,
        )
        Spacer(Modifier.height(8.dp))
        PaceChart(
            thisMonth = thisMonth,
            lastMonth = lastMonth,
            daysInMonth = daysInMonth,
            currency = currency,
            lineColor = c.onHero,
            todayColor = c.champagne,
            modifier = Modifier.fillMaxWidth().height(74.dp),
        )
        Spacer(Modifier.height(12.dp))
        Box(Modifier.fillMaxWidth().height(0.5.dp).background(Color.White.copy(alpha = if (c.isDark) 0.10f else 0.14f)))
        Spacer(Modifier.height(12.dp))
        Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
            stats.forEachIndexed { i, stat ->
                if (i > 0) {
                    Box(Modifier.width(0.5.dp).fillMaxHeight().background(Color.White.copy(alpha = if (c.isDark) 0.10f else 0.14f)))
                }
                Column(Modifier.weight(1f).padding(start = if (i > 0) 12.dp else 0.dp)) {
                    Text(stat.label, style = MaterialTheme.typography.labelSmall, color = c.heroMuted)
                    Spacer(Modifier.height(2.dp))
                    Text(stat.value, style = MaterialTheme.typography.titleSmall, color = c.onHero, maxLines = 1)
                }
            }
        }
    }
}

/** Process-wide flag so the draw-on animation plays once per process, not on every tab switch. */
private object HeroAnimationGate { var played = false }

/**
 * Cumulative pace line: this month (solid, stops today) vs last month (dashed), champagne today
 * dot with halo, draw-on animation, long-press scrubbing with haptic ticks.
 */
@Composable
fun PaceChart(
    thisMonth: List<Long>,
    lastMonth: List<Long>,
    daysInMonth: Int,
    currency: CurrencyInfo,
    lineColor: Color,
    todayColor: Color,
    modifier: Modifier = Modifier,
) {
    val progress = remember { Animatable(if (HeroAnimationGate.played) 1f else 0f) }
    val dot = remember { Animatable(if (HeroAnimationGate.played) 1f else 0f) }
    LaunchedEffect(Unit) {
        if (!HeroAnimationGate.played) {
            HeroAnimationGate.played = true
            progress.animateTo(1f, tween(700, easing = FastOutSlowInEasing))
            dot.animateTo(1f, spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium))
        }
    }
    var scrubIndex by remember { mutableStateOf<Int?>(null) }
    val haptics = LocalHapticFeedback.current
    val maxValue = maxOf(thisMonth.maxOrNull() ?: 0L, lastMonth.maxOrNull() ?: 0L, 1L).toFloat()
    val total = thisMonth.lastOrNull() ?: 0L
    val summary = stringResource(R.string.hero_pace_summary, MoneyFormatter.format(total, currency), thisMonth.size, daysInMonth)

    Box(modifier.semantics { contentDescription = summary }) {
        Canvas(
            Modifier
                .fillMaxWidth()
                .fillMaxHeight()
                .pointerInput(thisMonth, daysInMonth) {
                    detectDragGesturesAfterLongPress(
                        onDragStart = { o ->
                            scrubIndex = indexFor(o.x, size.width.toFloat(), daysInMonth, thisMonth.size)
                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        },
                        onDragEnd = { scrubIndex = null },
                        onDragCancel = { scrubIndex = null },
                        onDrag = { change, _ ->
                            val i = indexFor(change.position.x, size.width.toFloat(), daysInMonth, thisMonth.size)
                            if (i != scrubIndex) {
                                scrubIndex = i
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            }
                        },
                    )
                },
        ) {
            val w = size.width
            val h = size.height
            val pad = 4.dp.toPx()
            fun x(i: Int) = if (daysInMonth <= 1) 0f else w * i / (daysInMonth - 1).toFloat()
            fun y(v: Long) = h - pad - (h - pad * 2) * (v / maxValue)

            if (lastMonth.size >= 2) {
                val pts = lastMonth.take(daysInMonth).mapIndexed { i, v -> Offset(x(i), y(v)) }
                drawPath(
                    ChartMath.smoothPath(pts),
                    lineColor.copy(alpha = 0.32f),
                    style = Stroke(1.2.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(3.dp.toPx(), 4.dp.toPx()))),
                )
            }
            if (thisMonth.isNotEmpty()) {
                val pts = thisMonth.mapIndexed { i, v -> Offset(x(i), y(v)) }
                val line = ChartMath.smoothPath(pts)
                val p = progress.value
                val endX = pts.last().x * p
                clipRect(right = endX + 1f) {
                    val area = Path().apply {
                        addPath(line)
                        lineTo(pts.last().x, h)
                        lineTo(0f, h)
                        close()
                    }
                    drawPath(area, Brush.verticalGradient(listOf(lineColor.copy(alpha = 0.28f), lineColor.copy(alpha = 0f))))
                }
                val measure = PathMeasure().apply { setPath(line, false) }
                val partial = Path()
                measure.getSegment(0f, measure.length * p, partial, true)
                drawPath(partial, lineColor, style = Stroke(2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))

                val today = pts.last()
                drawLine(
                    todayColor.copy(alpha = 0.5f), today, Offset(today.x, h),
                    strokeWidth = 1.dp.toPx(),
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(2.dp.toPx(), 3.dp.toPx())),
                )
                val s = dot.value
                drawCircle(todayColor.copy(alpha = 0.22f), radius = 8.dp.toPx() * s, center = today)
                drawCircle(todayColor, radius = 3.5.dp.toPx() * s, center = today)

                scrubIndex?.let { i ->
                    val pt = pts[i.coerceIn(0, pts.lastIndex)]
                    drawLine(lineColor.copy(alpha = 0.6f), Offset(pt.x, 0f), Offset(pt.x, h), strokeWidth = 1.dp.toPx())
                    drawCircle(lineColor, radius = 3.5.dp.toPx(), center = pt)
                }
            }
        }
        scrubIndex?.let { i ->
            val idx = i.coerceIn(0, (thisMonth.size - 1).coerceAtLeast(0))
            val value = thisMonth.getOrNull(idx) ?: 0L
            Text(
                stringResource(R.string.hero_pace_scrub_day, idx + 1, MoneyFormatter.format(value, currency)),
                style = MaterialTheme.typography.labelMedium,
                color = LedgerTheme.colors.heroBottom,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .clip(CircleShape)
                    .background(lineColor)
                    .padding(horizontal = 8.dp, vertical = 3.dp),
            )
        }
    }
}

private fun indexFor(x: Float, width: Float, daysInMonth: Int, available: Int): Int {
    if (available <= 0) return 0
    val i = ((x / width.coerceAtLeast(1f)) * (daysInMonth - 1)).toInt()
    return i.coerceIn(0, available - 1)
}
