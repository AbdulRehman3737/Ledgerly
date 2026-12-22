package com.ledgerly.app.ui.components

import androidx.compose.ui.res.stringResource
import androidx.annotation.DrawableRes
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ledgerly.app.R
import com.ledgerly.app.ui.theme.LedgerTheme

data class TabItem(
    val route: String,
    val label: String,
    @DrawableRes val icon: Int,
    @DrawableRes val iconActive: Int,
)

/**
 * Floating capsule tab bar with a center + (spec C7). Sits 16dp above the gesture area with
 * 14dp side insets; translucent card fill, soft shadow, hairline ring.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun FloatingTabBar(
    tabs: List<TabItem>,
    currentRoute: String?,
    onSelect: (TabItem) -> Unit,
    onAdd: () -> Unit,
    modifier: Modifier = Modifier,
    onAddLongPress: (() -> Unit)? = null,
) {
    val c = LedgerTheme.colors
    val haptics = LocalHapticFeedback.current
    val shape = RoundedCornerShape(31.dp)
    Box(
        modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(start = 14.dp, end = 14.dp, bottom = 16.dp, top = 6.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(62.dp)
                .softShadow(shape, Color.Black.copy(alpha = if (c.isDark) 0.5f else 0.22f), blur = 30.dp, offsetY = 10.dp, spread = (-10).dp, fill = c.card)
                .clip(shape)
                .background(c.card.copy(alpha = 0.96f))
                .border(0.5.dp, c.hairline, shape)
                .padding(horizontal = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceAround,
        ) {
            val half = tabs.size / 2
            tabs.forEachIndexed { index, tab ->
                if (index == half) AddButton(onAdd = {
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    onAdd()
                }, onLongPress = onAddLongPress)
                TabButton(tab, selected = currentRoute == tab.route, onClick = { onSelect(tab) })
            }
        }
    }
}

@Composable
private fun TabButton(tab: TabItem, selected: Boolean, onClick: () -> Unit) {
    val c = LedgerTheme.colors
    val color by animateColorAsState(if (selected) c.ink else c.meta, label = "tabColor")
    Column(
        modifier = Modifier
            .width(60.dp)
            .clip(RoundedCornerShape(16.dp))
            .combinedClickableTab(onClick)
            .semantics { this.selected = selected }
            .padding(vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(
            ImageVector.vectorResource(if (selected) tab.iconActive else tab.icon),
            contentDescription = null,
            tint = color,
            modifier = Modifier.size(22.dp),
        )
        Text(
            tab.label,
            color = color,
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
            maxLines = 1,
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun Modifier.combinedClickableTab(onClick: () -> Unit): Modifier =
    this.combinedClickable(role = Role.Tab, onClick = onClick)

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun AddButton(onAdd: () -> Unit, onLongPress: (() -> Unit)?) {
    val c = LedgerTheme.colors
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 0.92f else 1f, label = "addScale")
    Box(
        modifier = Modifier
            .size(46.dp)
            .scale(scale)
            .softShadow(CircleShape, Color.Black.copy(alpha = 0.45f), blur = 16.dp, offsetY = 6.dp, spread = (-6).dp, fill = c.action)
            .clip(CircleShape)
            .background(c.action)
            .combinedClickable(
                interactionSource = interaction,
                indication = null,
                role = Role.Button,
                onClickLabel = stringResource(R.string.common_add_transaction),
                onClick = onAdd,
                onLongClick = onLongPress,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Icon(ImageVector.vectorResource(R.drawable.ph_plus_regular), contentDescription = stringResource(R.string.common_add_transaction), tint = c.onAction, modifier = Modifier.size(22.dp))
    }
}
