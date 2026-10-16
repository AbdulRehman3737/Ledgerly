package com.ledgerly.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asComposePath
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.graphics.shapes.CornerRounding
import androidx.graphics.shapes.RoundedPolygon
import androidx.graphics.shapes.rectangle
import androidx.graphics.shapes.toPath
import com.ledgerly.app.R
import com.ledgerly.app.domain.colors.CategoryColors
import com.ledgerly.app.ui.theme.LedgerTheme

// ---------------------------------------------------------------------------------------------
// Shapes and depth (spec C5)
// ---------------------------------------------------------------------------------------------

/** Continuous ("squircle") corners: the detail that separates premium UI from stock shapes. */
class SmoothRoundedShape(private val radius: Dp, private val smoothing: Float = 0.6f) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        if (size.width <= 0f || size.height <= 0f) return Outline.Rectangle(size.toRect())
        val r = with(density) { radius.toPx() }.coerceAtMost(minOf(size.width, size.height) / 2f)
        val polygon = RoundedPolygon.rectangle(
            width = size.width,
            height = size.height,
            rounding = CornerRounding(r, smoothing),
            centerX = size.width / 2f,
            centerY = size.height / 2f,
        )
        return Outline.Generic(polygon.toPath().asComposePath())
    }

    override fun equals(other: Any?) = other is SmoothRoundedShape && other.radius == radius && other.smoothing == smoothing
    override fun hashCode() = radius.hashCode() * 31 + smoothing.hashCode()
}

private fun Size.toRect() = androidx.compose.ui.geometry.Rect(0f, 0f, width, height)

object LedgerShapes {
    val Hero = SmoothRoundedShape(26.dp)
    val Card = SmoothRoundedShape(20.dp)
    val Tile = SmoothRoundedShape(13.dp)
    val PickerTile = SmoothRoundedShape(15.dp)
    val Input = SmoothRoundedShape(14.dp)
    val Small = SmoothRoundedShape(10.dp)
}

/**
 * A soft drop shadow with an optional negative spread (which Compose's shadow() cannot do).
 * Drawn with a framework shadow layer; on API < 28 hardware canvases it degrades to no shadow.
 */
fun Modifier.softShadow(
    shape: Shape,
    color: Color,
    blur: Dp,
    offsetY: Dp,
    spread: Dp = 0.dp,
    fill: Color,
): Modifier = drawBehind {
    val spreadPx = spread.toPx()
    val inset = Size((size.width + spreadPx * 2).coerceAtLeast(1f), (size.height + spreadPx * 2).coerceAtLeast(1f))
    val outline = shape.createOutline(inset, layoutDirection, this)
    drawIntoCanvas { canvas ->
        val paint = Paint()
        val fp = paint.asFrameworkPaint()
        fp.isAntiAlias = true
        fp.color = fill.toArgb()
        fp.setShadowLayer(blur.toPx() / 2f, 0f, offsetY.toPx(), color.toArgb())
        canvas.save()
        canvas.translate(-spreadPx, -spreadPx)
        canvas.drawOutline(outline, paint)
        canvas.restore()
    }
}

/**
 * The card surface. Light: two-layer soft shadow. Dark: no shadow, a top highlight ring instead.
 */
@Composable
fun Modifier.ledgerCard(shape: Shape = LedgerShapes.Card, color: Color? = null): Modifier {
    val c = LedgerTheme.colors
    val fill = color ?: c.card
    return if (!c.isDark) {
        this
            .softShadow(shape, c.ink.copy(alpha = 0.05f), blur = 2.dp, offsetY = 1.dp, fill = fill)
            .softShadow(shape, c.ink.copy(alpha = 0.16f), blur = 28.dp, offsetY = 12.dp, spread = (-16).dp, fill = fill)
            .clip(shape)
            .background(fill)
    } else {
        this
            .clip(shape)
            .background(fill)
            .border(
                width = 0.75.dp,
                brush = Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.09f), Color.White.copy(alpha = 0.03f))),
                shape = shape,
            )
    }
}

/** Theme-aware category color (render-time remap of whatever is stored; see CategoryColors). */
@Composable
@ReadOnlyComposable
fun categoryColor(storedArgb: Long): Color = CategoryColors.resolve(storedArgb, LedgerTheme.colors.isDark)

// ---------------------------------------------------------------------------------------------
// Sections (kept API, new look): content sits on a card, headers are quiet sans titles.
// ---------------------------------------------------------------------------------------------

/** A content card. Replaces the old bordered "ledger sheet". */
@Composable
fun LedgerSection(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .ledgerCard()
            .padding(horizontal = 16.dp, vertical = 16.dp),
    ) {
        content()
    }
}

/** Section header: sans title with an optional trailing action; fixed spacing, no stray padding. */
@Composable
fun LedgerHeader(
    title: String,
    modifier: Modifier = Modifier,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
    divider: Boolean = false,
) {
    SectionHeader(title = title, modifier = modifier.padding(bottom = if (divider) 4.dp else 0.dp), actionLabel = actionLabel, onAction = onAction, inset = false)
}

@Composable
fun SectionHeader(
    title: String,
    modifier: Modifier = Modifier,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
    inset: Boolean = true,
) {
    val c = LedgerTheme.colors
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = if (inset) 20.dp else 0.dp)
            .padding(bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(title, style = MaterialTheme.typography.titleMedium, color = c.ink, modifier = Modifier.weight(1f))
        if (actionLabel != null && onAction != null) {
            Row(
                modifier = Modifier
                    .clip(CircleShape)
                    .clickable(role = Role.Button, onClick = onAction)
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(actionLabel, style = MaterialTheme.typography.bodyMedium, color = c.secondary)
                Icon(ImageVector.vectorResource(R.drawable.ph_caret_right_regular), null, tint = c.secondary, modifier = Modifier.size(12.dp))
            }
        }
    }
}

/** A bare hairline rule used to separate rows. */
@Composable
fun LedgerRule(modifier: Modifier = Modifier, startInset: Dp = 0.dp) {
    val c = LedgerTheme.colors
    Box(
        modifier
            .fillMaxWidth()
            .padding(start = startInset)
            .size(height = 0.5.dp, width = 0.dp)
            .background(c.hairline),
    )
}

/** Legacy hero panel API; now renders the pine hero surface with ledger ruling. */
@Composable
fun LedgerHeroPanel(
    background: Color,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .heroSurface()
            .padding(18.dp),
    ) {
        content()
    }
}

/** 36dp circular icon button on a card surface (spec C7). */
@Composable
fun CircleIconButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    badge: Boolean = false,
) {
    val c = LedgerTheme.colors
    Box(
        modifier = modifier
            .size(40.dp)
            .ledgerCard(CircleShape)
            .clickable(role = Role.Button, onClickLabel = contentDescription, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = contentDescription, tint = c.secondary, modifier = Modifier.size(19.dp))
        if (badge) {
            Box(
                Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 9.dp, end = 9.dp)
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(c.champagne),
            )
        }
    }
}
