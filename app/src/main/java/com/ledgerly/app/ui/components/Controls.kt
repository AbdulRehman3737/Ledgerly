package com.ledgerly.app.ui.components

import androidx.compose.ui.res.stringResource
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.ledgerly.app.R
import com.ledgerly.app.domain.money.AmountExpression
import com.ledgerly.app.ui.theme.LedgerTheme
import com.ledgerly.app.ui.theme.LedgerType

// ---------------------------------------------------------------------------------------------
// Buttons (spec C7): one primary per screen, ink in light / cream in dark, sentence case.
// ---------------------------------------------------------------------------------------------

@Composable
fun PrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    onLongClick: (() -> Unit)? = null,
) {
    val c = LedgerTheme.colors
    PressScale(onClick = onClick, onLongClick = onLongClick, enabled = enabled, modifier = modifier) { scaleMod ->
        Box(
            scaleMod
                .fillMaxWidth()
                .height(52.dp)
                .clip(CircleShape)
                .background(if (enabled) c.action else c.fillHigh),
            contentAlignment = Alignment.Center,
        ) {
            Text(text, style = MaterialTheme.typography.labelLarge, color = if (enabled) c.onAction else c.meta)
        }
    }
}

@Composable
fun SecondaryButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val c = LedgerTheme.colors
    PressScale(onClick = onClick, modifier = modifier) { scaleMod ->
        Box(
            scaleMod
                .height(48.dp)
                .clip(CircleShape)
                .border(0.75.dp, c.outlineSoft, CircleShape)
                .padding(horizontal = 20.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(text, style = MaterialTheme.typography.labelLarge, color = c.ink)
        }
    }
}

/** Scale 0.97 on press (spec C6). */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun PressScale(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    onLongClick: (() -> Unit)? = null,
    pressedScale: Float = 0.97f,
    content: @Composable (Modifier) -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) pressedScale else 1f, label = "press")
    content(
        modifier
            .scale(scale)
            .combinedClickable(
                interactionSource = interaction,
                indication = null,
                enabled = enabled,
                role = Role.Button,
                onClick = onClick,
                onLongClick = onLongClick,
            ),
    )
}

/** Meta chip (Add sheet: account, date, note): outline ring, 16dp icon, 12.5sp label. */
@Composable
fun MetaChip(icon: ImageVector, label: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val c = LedgerTheme.colors
    Row(
        modifier
            .clip(CircleShape)
            .border(0.75.dp, c.outlineSoft, CircleShape)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 11.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Icon(icon, contentDescription = null, tint = c.secondary, modifier = Modifier.size(16.dp))
        Text(label, style = MaterialTheme.typography.bodySmall, color = c.secondary, maxLines = 1)
    }
}

/** Text tabs for filters: the selected one is an action-color pill. */
@Composable
fun FilterTabs(options: List<String>, selectedIndex: Int, onSelect: (Int) -> Unit, modifier: Modifier = Modifier) {
    val c = LedgerTheme.colors
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        options.forEachIndexed { i, label ->
            val active = i == selectedIndex
            Text(
                label,
                style = MaterialTheme.typography.labelLarge.copy(fontSize = MaterialTheme.typography.bodyMedium.fontSize),
                color = if (active) c.onAction else c.secondary,
                modifier = Modifier
                    .clip(CircleShape)
                    .background(if (active) c.action else Color.Transparent)
                    .clickable(role = Role.Tab) { onSelect(i) }
                    .padding(horizontal = 13.dp, vertical = 7.dp),
            )
        }
    }
}

/** "October 2026 ▾" pill with optional ‹ › steppers (spec C7 PeriodSelector). */
@Composable
fun PeriodPill(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    onPrevious: (() -> Unit)? = null,
    onNext: (() -> Unit)? = null,
) {
    val c = LedgerTheme.colors
    Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        if (onPrevious != null) CircleIconButton(ImageVector.vectorResource(R.drawable.ph_caret_left_regular), stringResource(R.string.controls_previous_period), onPrevious)
        Row(
            Modifier
                .clip(CircleShape)
                .background(c.fill)
                .clickable(role = Role.Button, onClick = onClick)
                .padding(horizontal = 14.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(label, style = MaterialTheme.typography.titleSmall, color = c.ink)
            Icon(ImageVector.vectorResource(R.drawable.ph_caret_down_regular), null, tint = c.meta, modifier = Modifier.size(12.dp))
        }
        if (onNext != null) CircleIconButton(ImageVector.vectorResource(R.drawable.ph_caret_right_regular), stringResource(R.string.controls_next_period), onNext)
    }
}

// ---------------------------------------------------------------------------------------------
// Keypad (spec C7): operator row + borderless 3×4 digit grid, haptic on every key.
// ---------------------------------------------------------------------------------------------

@Composable
fun Keypad(
    expression: AmountExpression,
    decimals: Int,
    decimalSeparator: Char,
    onChange: (AmountExpression) -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = LedgerTheme.colors
    val haptics = LocalHapticFeedback.current
    fun press(key: Char) {
        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        onChange(expression.input(key, decimals))
    }
    Column(modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf(AmountExpression.PLUS to "+", AmountExpression.MINUS to "−", AmountExpression.TIMES to "×", AmountExpression.DIVIDE to "÷")
                .forEach { (op, label) ->
                    Box(
                        Modifier
                            .weight(1f)
                            .height(34.dp)
                            .clip(LedgerShapes.Small)
                            .background(c.fill)
                            .clickable(role = Role.Button, onClickLabel = label) { press(op) },
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(label, style = MaterialTheme.typography.titleLarge, color = c.secondary)
                    }
                }
        }
        Spacer(Modifier.height(4.dp))
        val rows = listOf(listOf('1', '2', '3'), listOf('4', '5', '6'), listOf('7', '8', '9'), listOf('.', '0', '<'))
        rows.forEach { row ->
            Row(Modifier.fillMaxWidth()) {
                row.forEach { key ->
                    Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                        when (key) {
                            '.' -> if (decimals > 0) KeypadKey(text = decimalSeparator.toString(), color = c.secondary, onClick = { press('.') }, label = stringResource(R.string.controls_decimal_point))
                            '<' -> KeypadKey(
                                icon = ImageVector.vectorResource(R.drawable.ph_backspace_regular),
                                color = c.secondary,
                                label = stringResource(R.string.common_delete),
                                onClick = {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onChange(expression.backspace())
                                },
                                onLongClick = {
                                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                    onChange(expression.clear())
                                },
                            )
                            else -> KeypadKey(text = key.toString(), color = c.ink, onClick = { press(key) }, label = key.toString())
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun KeypadKey(
    color: Color,
    label: String,
    onClick: () -> Unit,
    text: String? = null,
    icon: ImageVector? = null,
    onLongClick: (() -> Unit)? = null,
    size: Dp = 50.dp,
) {
    val c = LedgerTheme.colors
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val ripple by animateFloatAsState(if (pressed) 1f else 0f, tween(if (pressed) 60 else 220), label = "keyRipple")
    Box(
        Modifier
            .width(88.dp)
            .height(size)
            .combinedClickable(
                interactionSource = interaction,
                indication = null,
                role = Role.Button,
                onClickLabel = label,
                onClick = onClick,
                onLongClick = onLongClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier
                .size(size)
                .scale(0.7f + 0.3f * ripple)
                .clip(CircleShape)
                .background(c.fillHigh.copy(alpha = ripple)),
        )
        if (text != null) Text(text, style = LedgerType.keypadDigit, color = color, textAlign = TextAlign.Center)
        if (icon != null) Icon(icon, contentDescription = label, tint = color, modifier = Modifier.size(24.dp))
    }
}

// ---------------------------------------------------------------------------------------------
// Loading skeleton (spec C12: shimmer in the fill color, no spinners)
// ---------------------------------------------------------------------------------------------

@Composable
fun Skeleton(modifier: Modifier = Modifier) {
    val c = LedgerTheme.colors
    val t = rememberInfiniteTransition(label = "skeleton")
    val a by t.animateFloat(0.55f, 1f, infiniteRepeatable(tween(900), RepeatMode.Reverse), label = "skeletonAlpha")
    Box(modifier.clip(LedgerShapes.Small).background(c.fill.copy(alpha = a)))
}
