package com.ledgerly.app.ui.components

import androidx.compose.ui.res.stringResource
import com.ledgerly.app.R
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.ledgerly.app.domain.money.CurrencyInfo
import com.ledgerly.app.domain.money.MoneyFormatter
import com.ledgerly.app.domain.stats.Statistics
import com.ledgerly.app.ui.theme.LedgerTheme
import kotlin.math.atan2
import kotlin.math.hypot

data class DonutSlice(val color: Color, val value: Float, val label: String = "")

/**
 * Donut (spec C7): 14dp stroke, butt caps, 2° gaps, sweep-in animation. Tapping a segment
 * selects it and the center shows that slice instead of the total.
 */
@Composable
fun DonutChart(
    slices: List<DonutSlice>,
    modifier: Modifier = Modifier,
    size: Dp = 132.dp,
    stroke: Dp = 14.dp,
    centerLabel: String = "",
    centerValue: String = "",
    selected: Int? = null,
    onSelect: ((Int?) -> Unit)? = null,
) {
    val c = LedgerTheme.colors
    val total = slices.sumOf { it.value.toDouble() }.toFloat()
    val sweep = remember { Animatable(0f) }
    LaunchedEffect(Unit) { sweep.animateTo(1f, tween(700, easing = FastOutSlowInEasing)) }
    val summary = slices.filter { it.value > 0 }.joinToString(", ") { s -> "${s.label} ${((s.value / total.coerceAtLeast(1f)) * 100).toInt()}%" }
    Box(modifier.size(size).semantics { contentDescription = "$centerLabel $centerValue. $summary" }, contentAlignment = Alignment.Center) {
        Canvas(
            Modifier
                .size(size)
                .pointerInput(slices) {
                    detectTapGestures { o ->
                        if (onSelect == null || total <= 0f) return@detectTapGestures
                        val cx = this.size.width / 2f
                        val cy = this.size.height / 2f
                        val r = hypot(o.x - cx, o.y - cy)
                        val outer = this.size.width / 2f
                        if (r < outer - stroke.toPx() * 2.2f || r > outer + 4f) { onSelect(null); return@detectTapGestures }
                        var angle = Math.toDegrees(atan2((o.y - cy).toDouble(), (o.x - cx).toDouble())).toFloat() + 90f
                        if (angle < 0) angle += 360f
                        var acc = 0f
                        slices.forEachIndexed { i, s ->
                            val span = s.value / total * 360f
                            if (angle >= acc && angle < acc + span) {
                                onSelect(if (selected == i) null else i)
                                return@detectTapGestures
                            }
                            acc += span
                        }
                    }
                },
        ) {
            val sw = stroke.toPx()
            val inset = sw / 2 + 3.dp.toPx()
            val arc = Size(this.size.width - inset * 2, this.size.height - inset * 2)
            val track = if (c.isDark) Color.White.copy(alpha = 0.06f) else c.ink.copy(alpha = 0.06f)
            drawArc(track, 0f, 360f, false, Offset(inset, inset), arc, style = Stroke(sw))
            if (total <= 0f) return@Canvas
            val gap = if (slices.count { it.value > 0 } > 1) 2f else 0f
            var start = -90f
            slices.forEachIndexed { i, s ->
                val span = s.value / total * 360f * sweep.value
                if (span > gap) {
                    val emphasized = selected == null || selected == i
                    drawArc(
                        color = s.color.copy(alpha = if (emphasized) 1f else 0.25f),
                        startAngle = start + gap / 2,
                        sweepAngle = span - gap,
                        useCenter = false,
                        topLeft = Offset(inset, inset),
                        size = arc,
                        style = Stroke(if (selected == i) sw * 1.25f else sw, cap = StrokeCap.Butt),
                    )
                }
                start += span
            }
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            if (centerLabel.isNotEmpty()) Text(centerLabel, style = MaterialTheme.typography.labelMedium, color = c.meta, textAlign = TextAlign.Center)
            if (centerValue.isNotEmpty()) Text(centerValue, style = MaterialTheme.typography.titleMedium, color = c.ink, textAlign = TextAlign.Center)
        }
    }
}

/**
 * Income vs expenses bars (spec C7): top-only rounded corners (no notch), three dashed gridlines
 * with compact labels, adaptive buckets, tap a bucket for a tooltip.
 */
@Composable
fun IncomeExpenseBars(
    buckets: List<Statistics.Bucket>,
    currency: CurrencyInfo,
    modifier: Modifier = Modifier,
    height: Dp = 180.dp,
) {
    val c = LedgerTheme.colors
    val haptics = LocalHapticFeedback.current
    var selected by remember(buckets) { mutableStateOf<Int?>(null) }
    val grow by animateFloatAsState(1f, tween(600), label = "bars")
    val max = buckets.maxOfOrNull { maxOf(it.income, it.expense) }?.coerceAtLeast(1L) ?: 1L
    val gridStep = niceStep(max / 3 + 1)
    val niceMax = gridStep * 3
    val twoSeries = buckets.any { it.income > 0 } && buckets.any { it.expense > 0 }
    val incomeColor = c.pine
    val expenseColor = com.ledgerly.app.domain.colors.CategoryColors.TONES.first { it.name == "Clay" }.let { Color((if (c.isDark) it.dark else it.light).toInt()) }
    val labelEvery = when {
        buckets.size > 20 -> 5
        buckets.size > 8 -> 2
        else -> 1
    }
    Column(modifier.fillMaxWidth()) {
        BoxWithConstraints(Modifier.fillMaxWidth().height(height)) {
            val axisW = 44.dp
            Canvas(
                Modifier
                    .fillMaxSize()
                    .pointerInput(buckets) {
                        detectTapGestures { o ->
                            val axis = axisW.toPx()
                            if (o.x < axis || buckets.isEmpty()) return@detectTapGestures
                            val slot = (this.size.width - axis) / buckets.size
                            val i = ((o.x - axis) / slot).toInt().coerceIn(0, buckets.lastIndex)
                            selected = if (selected == i) null else i
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        }
                    },
            ) {
                val axis = axisW.toPx()
                val plotH = size.height - 6.dp.toPx()
                for (g in 1..3) {
                    val y = plotH - plotH * g / 3f
                    drawLine(
                        c.meta.copy(alpha = 0.25f), Offset(axis, y), Offset(size.width, y),
                        strokeWidth = 1.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(3.dp.toPx(), 4.dp.toPx())),
                    )
                }
                drawLine(c.meta.copy(alpha = 0.35f), Offset(axis, plotH), Offset(size.width, plotH), strokeWidth = 1.dp.toPx())
                if (buckets.isEmpty()) return@Canvas
                val slot = (size.width - axis) / buckets.size
                val barW = (slot * if (twoSeries) 0.34f else 0.62f).coerceIn(2.dp.toPx(), if (twoSeries) 14.dp.toPx() else 22.dp.toPx())
                val gap = (barW * 0.25f).coerceAtMost(3.dp.toPx())
                val r = (barW / 2).coerceAtMost(4.dp.toPx())
                buckets.forEachIndexed { i, b ->
                    val cx = axis + slot * i + slot / 2
                    val dim = selected != null && selected != i
                    fun bar(value: Long, left: Float, color: Color) {
                        if (value <= 0) return
                        val h = (plotH * (value.toFloat() / niceMax)) * grow
                        val rect = Rect(left, plotH - h, left + barW, plotH)
                        val path = Path().apply {
                            addRoundRect(RoundRect(rect, topLeft = CornerRadius(r), topRight = CornerRadius(r), bottomLeft = CornerRadius.Zero, bottomRight = CornerRadius.Zero))
                        }
                        drawPath(path, color.copy(alpha = if (dim) 0.3f else 1f))
                    }
                    if (twoSeries) {
                        bar(b.income, cx - barW - gap / 2, incomeColor)
                        bar(b.expense, cx + gap / 2, expenseColor)
                    } else {
                        bar(b.income, cx - barW / 2, incomeColor)
                        bar(b.expense, cx - barW / 2, expenseColor)
                    }
                }
            }
            // Y labels
            Column(Modifier.height(height).padding(bottom = 6.dp)) {
                for (g in 3 downTo 1) {
                    Box(Modifier.weight(1f), contentAlignment = Alignment.TopStart) {
                        Text(
                            MoneyFormatter.compact(gridStep * g, currency, withSymbol = false),
                            style = MaterialTheme.typography.labelSmall,
                            color = c.meta,
                            modifier = Modifier.offset(y = (-7).dp),
                        )
                    }
                }
            }
            selected?.let { i ->
                val b = buckets[i]
                val slotDp = (maxWidth - axisW) / buckets.size
                val x = axisW + slotDp * i + slotDp / 2
                Column(
                    Modifier
                        .offset(x = (x - 70.dp).coerceIn(0.dp, maxWidth - 140.dp), y = 0.dp)
                        .clip(SmoothRoundedShape(12.dp))
                        .background(c.ink)
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                ) {
                    Text(b.label, style = MaterialTheme.typography.labelMedium, color = c.card)
                    Text(stringResource(R.string.charts_tooltip_in, MoneyFormatter.format(b.income, currency)), style = MaterialTheme.typography.labelSmall, color = c.card)
                    Text(stringResource(R.string.charts_tooltip_out, MoneyFormatter.format(b.expense, currency)), style = MaterialTheme.typography.labelSmall, color = c.card)
                }
            }
        }
        // X labels
        Row(Modifier.fillMaxWidth().padding(start = 44.dp, top = 4.dp)) {
            buckets.forEachIndexed { i, b ->
                Text(
                    if (i % labelEvery == 0) b.label else "",
                    style = MaterialTheme.typography.labelSmall,
                    color = c.meta,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier.weight(1f),
                )
            }
        }
        Spacer(Modifier.height(10.dp))
        Row {
            LegendDot(incomeColor, stringResource(R.string.common_income))
            Spacer(Modifier.size(16.dp))
            LegendDot(expenseColor, stringResource(R.string.common_expenses))
        }
    }
}

@Composable
fun LegendDot(color: Color, label: String) {
    val c = LedgerTheme.colors
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(8.dp).clip(CircleShape).background(color))
        Spacer(Modifier.size(6.dp))
        Text(label, style = MaterialTheme.typography.labelMedium, color = c.secondary)
    }
}

/** A clean gridline step (1, 2, 2.5, 5 × 10^n) at least [value]. */
fun niceStep(value: Long): Long {
    if (value <= 0) return 1
    var magnitude = 1L
    while (magnitude * 10 <= value) magnitude *= 10
    for (m in listOf(10L, 20L, 25L, 50L, 100L)) {
        val candidate = magnitude * m / 10
        if (candidate >= value) return candidate
    }
    return magnitude * 10
}

/** Rounds an axis maximum up to 1/2/2.5/5 × 10^n so gridline labels are clean. */
fun niceCeiling(value: Long): Long {
    if (value <= 0) return 1
    var magnitude = 1L
    while (magnitude * 10 <= value) magnitude *= 10
    for (step in listOf(1L, 2L, 3L, 5L, 10L)) {
        val candidate = magnitude * step
        if (candidate >= value) return candidate
    }
    return magnitude * 10
}

/** Simple animated fraction bar (kept for list rows). */
@Composable
fun FractionBar(fraction: Float, color: Color, modifier: Modifier = Modifier, height: Dp = 8.dp) {
    val c = LedgerTheme.colors
    val animated by animateFloatAsState(fraction.coerceIn(0f, 1f), tween(600), label = "fraction")
    Canvas(modifier.fillMaxWidth().height(height)) {
        val r = CornerRadius(size.height / 2)
        drawRoundRect(if (c.isDark) Color.White.copy(alpha = 0.08f) else c.ink.copy(alpha = 0.07f), cornerRadius = r)
        drawRoundRect(color, size = Size(size.width * animated, size.height), cornerRadius = r)
    }
}
