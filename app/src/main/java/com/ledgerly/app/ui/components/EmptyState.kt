package com.ledgerly.app.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.ledgerly.app.ui.theme.LedgerTheme

/**
 * Empty state (spec C7): a line illustration in the "ledger ruling" style — a ruled page with
 * the screen's icon on it and one champagne accent stroke — a serif title, one line of body,
 * and a single CTA.
 */
@Composable
fun EmptyState(
    icon: ImageVector,
    title: String,
    message: String,
    modifier: Modifier = Modifier,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
) {
    val c = LedgerTheme.colors
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 28.dp, vertical = 32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Box(Modifier.size(width = 132.dp, height = 112.dp), contentAlignment = Alignment.Center) {
            Canvas(Modifier.size(width = 132.dp, height = 112.dp)) {
                val stroke = 1.5.dp.toPx()
                val pageW = size.width * 0.62f
                val pageH = size.height * 0.86f
                val left = (size.width - pageW) / 2f
                val top = (size.height - pageH) / 2f
                // back page, slightly rotated feel via offset
                drawRoundRect(
                    color = c.secondary.copy(alpha = 0.35f),
                    topLeft = Offset(left + 10.dp.toPx(), top - 4.dp.toPx()),
                    size = Size(pageW, pageH),
                    cornerRadius = CornerRadius(10.dp.toPx()),
                    style = Stroke(stroke),
                )
                drawRoundRect(color = c.card, topLeft = Offset(left, top), size = Size(pageW, pageH), cornerRadius = CornerRadius(10.dp.toPx()))
                drawRoundRect(
                    color = c.secondary,
                    topLeft = Offset(left, top),
                    size = Size(pageW, pageH),
                    cornerRadius = CornerRadius(10.dp.toPx()),
                    style = Stroke(stroke),
                )
                // ledger rules
                val ruleStart = left + 12.dp.toPx()
                val ruleEnd = left + pageW - 12.dp.toPx()
                for (i in 0 until 4) {
                    val y = top + pageH * (0.58f + i * 0.1f)
                    drawLine(c.secondary.copy(alpha = 0.45f), Offset(ruleStart, y), Offset(ruleEnd, y), strokeWidth = 1.dp.toPx(), cap = StrokeCap.Round)
                }
                // champagne accent stroke
                val y = top + pageH * 0.58f
                drawLine(c.champagne, Offset(ruleStart, y), Offset(ruleStart + (ruleEnd - ruleStart) * 0.45f, y), strokeWidth = 2.5.dp.toPx(), cap = StrokeCap.Round)
            }
            Icon(icon, contentDescription = null, tint = c.secondary, modifier = Modifier.padding(bottom = 30.dp).size(30.dp))
        }
        Spacer(Modifier.height(18.dp))
        Text(title, style = MaterialTheme.typography.headlineMedium, color = c.ink, textAlign = TextAlign.Center)
        Spacer(Modifier.height(6.dp))
        Text(
            message,
            style = MaterialTheme.typography.bodyMedium,
            color = c.secondary,
            textAlign = TextAlign.Center,
            modifier = Modifier.widthIn(max = 320.dp),
        )
        if (actionLabel != null && onAction != null) {
            Spacer(Modifier.height(22.dp))
            PrimaryButton(actionLabel, onAction, modifier = Modifier.widthIn(max = 280.dp))
        }
    }
}

@Composable
fun SecondaryAction(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    SecondaryButton(label, onClick, modifier)
}
