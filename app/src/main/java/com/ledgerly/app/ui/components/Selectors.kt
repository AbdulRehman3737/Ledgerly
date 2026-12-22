package com.ledgerly.app.ui.components
import androidx.compose.ui.res.stringResource
import com.ledgerly.app.R
import androidx.compose.ui.res.vectorResource

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ledgerly.app.data.db.CategoryEntity
import com.ledgerly.app.domain.icons.IconCatalog
import com.ledgerly.app.domain.icons.IconDef
import com.ledgerly.app.domain.model.TxType
import com.ledgerly.app.ui.theme.ExpenseRed
import com.ledgerly.app.ui.theme.ExpenseRedDark
import com.ledgerly.app.ui.theme.IncomeGreen
import com.ledgerly.app.ui.theme.IncomeGreenDark

@Composable
fun TypeSegmented(
    selected: TxType,
    onChange: (TxType) -> Unit,
    modifier: Modifier = Modifier,
    darkTheme: Boolean = false,
) {
    SegmentedControl(
        options = listOf(stringResource(R.string.common_expense), stringResource(R.string.common_income)),
        selectedIndex = if (selected == TxType.EXPENSE) 0 else 1,
        onSelect = { onChange(if (it == 0) TxType.EXPENSE else TxType.INCOME) },
        modifier = modifier,
    )
}

/**
 * Segmented control (spec C7): fill track with a 3dp inset; the thumb slides with a spring.
 * Light thumb = card + soft shadow, dark thumb = fillHigh.
 */
@Composable
fun SegmentedControl(
    options: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = com.ledgerly.app.ui.theme.LedgerTheme.colors
    val haptics = androidx.compose.ui.platform.LocalHapticFeedback.current
    androidx.compose.foundation.layout.BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .clip(CircleShape)
            .background(c.fill)
            .padding(3.dp),
    ) {
        val segment = maxWidth / options.size
        val offset by androidx.compose.animation.core.animateDpAsState(
            segment * selectedIndex,
            androidx.compose.animation.core.spring(dampingRatio = 0.85f, stiffness = 500f),
            label = "thumb",
        )
        Box(
            Modifier
                .padding(start = offset)
                .width(segment)
                .height(36.dp)
                .then(
                    if (c.isDark) Modifier.clip(CircleShape).background(c.fillHigh)
                    else Modifier.softShadow(CircleShape, c.ink.copy(alpha = 0.12f), blur = 3.dp, offsetY = 1.dp, fill = c.card).clip(CircleShape).background(c.card),
                ),
        )
        Row(Modifier.fillMaxWidth()) {
            options.forEachIndexed { i, label ->
                val active = i == selectedIndex
                val fg by animateColorAsState(if (active) c.ink else c.secondary, label = "segFg")
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(36.dp)
                        .clip(CircleShape)
                        .clickable(role = androidx.compose.ui.semantics.Role.Tab) {
                            if (!active) haptics.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.TextHandleMove)
                            onSelect(i)
                        }
                        .semantics { selected = active },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(label, color = fg, style = MaterialTheme.typography.labelMedium.copy(fontSize = 13.sp))
                }
            }
        }
    }
}

@Composable
fun CategoryGrid(
    categories: List<CategoryEntity>,
    selectedId: Long,
    onSelect: (CategoryEntity) -> Unit,
    modifier: Modifier = Modifier,
) {
    LazyVerticalGrid(
        columns = GridCells.Fixed(4),
        modifier = modifier,
        contentPadding = PaddingValues(vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        items(categories, key = { it.id }) { cat ->
            CategoryChoice(cat, selected = cat.id == selectedId, onClick = { onSelect(cat) })
        }
    }
}

/** A category in a picker grid: tile plus label, ink ring when selected. */
@Composable
fun CategoryChoice(
    cat: CategoryEntity,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = com.ledgerly.app.ui.theme.LedgerTheme.colors
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        CategoryTile(
            icon = IconCatalog.vectorFor(cat.icon, cat.name),
            color = categoryColor(cat.colorArgb),
            size = 48.dp,
            iconSize = 24.dp,
            selected = selected,
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = cat.name,
            style = MaterialTheme.typography.labelMedium,
            color = if (selected) c.ink else c.secondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
fun IconCircle(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    color: Color,
    modifier: Modifier = Modifier,
    size: Dp = 40.dp,
    iconSize: Dp = 21.dp,
    selected: Boolean = false,
) {
    CategoryTile(icon = icon, color = color, modifier = modifier, size = size, iconSize = iconSize, selected = selected)
}

@Composable
fun IconChoiceGrid(
    icons: List<IconDef>,
    selectedKeys: List<String>,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        icons.chunked(6).forEach { row ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
            ) {
                row.forEach { icon ->
                    val selected = icon.key in selectedKeys
                    IconCircle(
                        icon = androidx.compose.ui.graphics.vector.ImageVector.vectorResource(icon.res),
                        color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        size = 46.dp,
                        iconSize = 22.dp,
                        selected = selected,
                        modifier = Modifier.clickable { onSelect(icon.key) },
                    )
                }
            }
        }
    }
}

@Composable
fun ColorChoiceRow(
    colors: List<Long>,
    selected: Long?,
    onSelect: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(modifier = modifier, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        colors.forEach { argb ->
            val c = categoryColor(argb)
            val active = selected == argb
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .background(c)
                    .border(if (active) 3.dp else 1.dp, if (active) MaterialTheme.colorScheme.onSurface else Color.Transparent, CircleShape)
                    .clickable { onSelect(argb) },
                contentAlignment = Alignment.Center,
            ) {
                if (active) {
                    Icon(
                        Icons.Filled.Check,
                        contentDescription = null,
                        tint = if (c.luminance() > 0.5f) Color.Black else Color.White,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }
    }
}

@Composable
fun FunctionText(
    text: String,
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.onSurfaceVariant,
) {
    Text(text, modifier = modifier, color = color, style = MaterialTheme.typography.labelMedium, textAlign = TextAlign.Center, maxLines = 2)
}