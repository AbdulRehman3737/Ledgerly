package com.ledgerly.app.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.sp
import com.ledgerly.app.domain.money.CurrencyInfo
import com.ledgerly.app.domain.money.MoneyFormatter
import com.ledgerly.app.domain.money.SignMode
import com.ledgerly.app.ui.theme.Geist

/**
 * Typeset money (spec C4). The currency symbol is smaller and muted; in [display] mode it is
 * top-aligned to the digits, decimals are reduced, and changing values roll digit-by-digit
 * like an odometer. In row mode it is a single baseline-aligned text.
 */
@Composable
fun MoneyText(
    amountMinor: Long,
    currency: CurrencyInfo,
    style: TextStyle,
    color: Color,
    modifier: Modifier = Modifier,
    mutedColor: Color = color.copy(alpha = 0.7f),
    sign: SignMode = SignMode.NEGATIVE,
    display: Boolean = false,
    symbolScale: Float = if (display) 0.3f else 0.86f,
) {
    val parts = MoneyFormatter.parts(amountMinor, currency, sign)
    val spoken = MoneyFormatter.format(amountMinor, currency, sign).replace(MoneyFormatter.MINUS, '-')
    val symbolStyle = SpanStyle(
        fontFamily = Geist,
        fontWeight = FontWeight.Medium,
        fontSize = (style.fontSize.value * symbolScale).sp,
        color = mutedColor,
    )
    if (!display) {
        val text = buildAnnotatedString {
            append(parts.sign)
            if (!parts.symbolAfter) {
                withStyle(symbolStyle) { append(parts.symbol) }
                if (parts.spaced) append(" ")
            }
            append(parts.number)
            if (parts.symbolAfter) {
                if (parts.spaced) append(" ")
                withStyle(symbolStyle) { append(parts.symbol) }
            }
        }
        Text(text, style = style, color = color, maxLines = 1, modifier = modifier.clearAndSetSemantics { contentDescription = spoken })
        return
    }

    val density = LocalDensity.current
    val symbolTopPad = with(density) { (style.fontSize.value * 0.2f).sp.toDp() }
    val smallStyle = TextStyle(fontFamily = Geist, fontWeight = FontWeight.Medium, fontSize = symbolStyle.fontSize, color = mutedColor)

    // Direction of change drives the roll direction.
    val previous = remember { longArrayOf(amountMinor) }
    val rollingUp = amountMinor >= previous[0]
    SideEffect { previous[0] = amountMinor }

    Row(modifier.clearAndSetSemantics { contentDescription = spoken }, verticalAlignment = Alignment.Top) {
        // The sign sits with the small symbol so it never floats beside the large digits.
        if (parts.sign.isNotEmpty() && parts.symbolAfter) {
            Text(parts.sign, style = smallStyle.copy(color = color), modifier = Modifier.padding(top = symbolTopPad))
        }
        if (!parts.symbolAfter) {
            Text(buildAnnotatedString { withStyle(SpanStyle(color = color)) { append(parts.sign) }; append(parts.symbol) }, style = smallStyle, modifier = Modifier.padding(top = symbolTopPad, end = with(density) { (style.fontSize.value * 0.08f).sp.toDp() }))
        }
        OdometerDigits(parts.integer, style, color, rollingUp)
        if (parts.fraction.isNotEmpty()) {
            Text(parts.fraction, style = style.copy(fontSize = (style.fontSize.value * 0.55f).sp), color = mutedColor, modifier = Modifier.padding(top = symbolTopPad))
        }
        if (parts.symbolAfter) {
            Text(parts.symbol, style = smallStyle, modifier = Modifier.padding(top = symbolTopPad, start = with(density) { (style.fontSize.value * 0.08f).sp.toDp() }))
        }
    }
}

/** Each digit rolls to its new value, staggered right-to-left by 25ms. */
@Composable
private fun OdometerDigits(text: String, style: TextStyle, color: Color, rollingUp: Boolean) {
    Row {
        val n = text.length
        text.forEachIndexed { index, ch ->
            val fromRight = n - 1 - index
            // Key by position from the right so units stay in the same slot when length changes.
            androidx.compose.runtime.key(fromRight) {
                AnimatedContent(
                    targetState = ch,
                    transitionSpec = {
                        val delay = fromRight * 25
                        val dir = if (rollingUp) 1 else -1
                        (slideInVertically(spring(dampingRatio = 0.8f, stiffness = Spring.StiffnessMediumLow)) { h -> dir * h } +
                            fadeIn(tween(160, delayMillis = delay)))
                            .togetherWith(slideOutVertically(tween(180, delayMillis = delay)) { h -> -dir * h } + fadeOut(tween(120, delayMillis = delay)))
                    },
                    label = "odometer",
                ) { c ->
                    Text(c.toString(), style = style, color = if (c.isDigit()) color else color.copy(alpha = 0.85f))
                }
            }
        }
    }
}
