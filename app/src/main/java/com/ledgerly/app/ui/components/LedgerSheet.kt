package com.ledgerly.app.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.background
import com.ledgerly.app.ui.theme.LedgerTheme

/**
 * The one sheet used across the app (spec C7): 30dp top radius, theme surface (fill in dark so it
 * lifts off the canvas), themed scrim and drag handle. Back dismisses it (ModalBottomSheet's
 * own BackHandler), so no screen loses its place.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LedgerSheet(
    onDismiss: () -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    val c = LedgerTheme.colors
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = if (c.isDark) c.fill else c.card,
        contentColor = c.ink,
        scrimColor = Color.Black.copy(alpha = if (c.isDark) 0.6f else 0.4f),
        shape = RoundedCornerShape(topStart = 30.dp, topEnd = 30.dp),
        tonalElevation = 0.dp,
        dragHandle = {
            Box(
                Modifier
                    .padding(top = 10.dp, bottom = 8.dp)
                    .width(38.dp)
                    .size(width = 38.dp, height = 5.dp)
                    .clip(RoundedCornerShape(3.dp))
                    .background(if (c.isDark) c.fillHigh else c.fill),
            )
        },
        content = content,
    )
}
