package com.trialfetch.app.ui.theme

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.sp
import com.trialfetch.app.R
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * "Ledger berani": kartu dan tombol punya tepi tegas + bayangan offset solid.
 * Saat ditekan, konten bergeser ke posisi bayangan dan bayangannya hilang.
 */
private val CardShape = RoundedCornerShape(8.dp)
private val PillShape = RoundedCornerShape(24.dp)

/** Bayangan blok solid (tanpa blur), seperti stempel di buku catatan. */
fun Modifier.hardShadow(
    color: Color,
    offset: Dp = 3.dp,
    shape: Shape = CardShape
): Modifier = this.drawBehind {
    val o = offset.toPx()
    val radius = if (shape is RoundedCornerShape) {
        shape.topStart.toPx(size, this)
    } else {
        8.dp.toPx()
    }
    drawRoundRect(
        color = color,
        topLeft = Offset(o, o),
        size = Size(size.width, size.height),
        cornerRadius = CornerRadius(radius)
    )
}

@Composable
fun PolkaDotBackground(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    val dots = LocalExtraColors.current.bgDot
    Box(
        modifier
            .background(MaterialTheme.colorScheme.background)
            .drawBehind {
                val step = 16.dp.toPx()
                val radius = 1.dp.toPx()
                var y = step / 2
                while (y < size.height) {
                    var x = step / 2
                    while (x < size.width) {
                        drawCircle(color = dots, radius = radius, center = Offset(x, y))
                        x += step
                    }
                    y += step
                }
            }
    ) { content() }
}

/** Wordmark merek: "Trial" pink, "Fetch" ungu. Hanya untuk beranda/splash. */
@Composable
fun BrandWordmark(modifier: Modifier = Modifier) {
    val extra = LocalExtraColors.current
    val baloo = FontFamily(Font(R.font.baloo2_bold))
    Row(modifier, verticalAlignment = Alignment.Bottom) {
        Text(
            "Trial",
            style = MaterialTheme.typography.titleLarge.copy(
                fontFamily = baloo, fontWeight = FontWeight.Bold, fontSize = 28.sp
            ),
            color = extra.pink
        )
        Text(
            "Fetch",
            style = MaterialTheme.typography.titleLarge.copy(
                fontFamily = baloo, fontWeight = FontWeight.Bold, fontSize = 28.sp
            ),
            color = extra.purple
        )
    }
}

@Composable
fun BrutalTitle(
    text: String,
    modifier: Modifier = Modifier,
    style: TextStyle = MaterialTheme.typography.titleLarge,
    color: Color = MaterialTheme.colorScheme.onBackground,
    maxLines: Int = Int.MAX_VALUE,
    overflow: TextOverflow = TextOverflow.Clip
) {
    Text(
        text = text,
        modifier = modifier,
        style = style,
        color = color,
        maxLines = maxLines,
        overflow = overflow
    )
}

@Composable
fun BrutalCard(
    modifier: Modifier = Modifier,
    background: Color = LocalExtraColors.current.cardLight,
    shape: Shape = CardShape,
    borderColor: Color = LocalExtraColors.current.ink,
    borderWidth: Dp = 1.5.dp,
    shadowOffset: Dp = 3.dp,
    contentPadding: PaddingValues = PaddingValues(Space.md),
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val extra = LocalExtraColors.current
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val shift = if (pressed && onClick != null) shadowOffset else 0.dp
    val base = modifier
        .offset(x = shift, y = shift)
        .then(
            if (shadowOffset > 0.dp && !(pressed && onClick != null)) {
                Modifier.hardShadow(extra.shadow, shadowOffset, shape)
            } else Modifier
        )
        .background(background, shape)
        .border(borderWidth, borderColor, shape)
    Surface(
        modifier = if (onClick != null) {
            base.clickable(
                onClick = onClick,
                interactionSource = interaction,
                indication = null
            )
        } else base,
        color = Color.Transparent,
        shape = shape
    ) {
        Column(modifier = Modifier.padding(contentPadding), content = content)
    }
}

@Composable
fun BrutalButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    background: Color = LocalExtraColors.current.yellow,
    contentColor: Color = MaterialTheme.colorScheme.onSurface,
    enabled: Boolean = true
) {
    val extra = LocalExtraColors.current
    val cta = background == extra.yellow
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val shift = if (pressed && enabled) 3.dp else 0.dp
    val buttonModifier = modifier
        .heightIn(min = Space.touch)
        .offset(x = shift, y = shift)
        .then(if (cta && enabled && !pressed) Modifier.hardShadow(extra.shadow, 3.dp, CardShape) else Modifier)

    if (cta) {
        Button(
            onClick = onClick,
            modifier = buttonModifier,
            enabled = enabled,
            shape = CardShape,
            interactionSource = interaction,
            border = androidx.compose.foundation.BorderStroke(2.dp, extra.ink),
            colors = ButtonDefaults.buttonColors(
                containerColor = extra.red,
                contentColor = Color.White
            )
        ) {
            Text(text, style = MaterialTheme.typography.labelLarge)
        }
    } else {
        OutlinedButton(
            onClick = onClick,
            modifier = buttonModifier,
            enabled = enabled,
            shape = CardShape,
            interactionSource = interaction,
            border = androidx.compose.foundation.BorderStroke(1.5.dp, extra.ink),
            colors = ButtonDefaults.outlinedButtonColors(contentColor = contentColor)
        ) {
            Text(text, style = MaterialTheme.typography.labelLarge)
        }
    }
}

@Composable
fun BrutalChoiceRow(
    options: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    accent: Color = LocalExtraColors.current.yellow
) {
    androidx.compose.foundation.layout.Row(modifier) {
        options.forEachIndexed { index, option ->
            val selected = index == selectedIndex
            val choiceModifier = Modifier
                .heightIn(min = Space.touch)
                .weight(1f, fill = false)
            if (selected) {
                Button(
                    onClick = { onSelect(index) },
                    modifier = choiceModifier,
                    shape = PillShape,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = LocalExtraColors.current.pink,
                        contentColor = LocalExtraColors.current.ink
                    )
                ) { Text(option, style = MaterialTheme.typography.labelMedium) }
            } else {
                OutlinedButton(
                    onClick = { onSelect(index) },
                    modifier = choiceModifier,
                    shape = PillShape
                ) { Text(option, style = MaterialTheme.typography.labelMedium) }
            }
        }
    }
}

@Composable
fun BrutalDashedBox(
    modifier: Modifier = Modifier,
    text: String = "",
    borderColor: Color = MaterialTheme.colorScheme.outlineVariant
) {
    Box(
        modifier = modifier
            .background(MaterialTheme.colorScheme.surfaceVariant, CardShape)
            .border(1.5.dp, borderColor, CardShape)
            .padding(Space.lg),
        contentAlignment = Alignment.Center
    ) {
        if (text.isNotEmpty()) {
            Text(
                text = text,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
fun BrutalAvatar(
    text: String,
    modifier: Modifier = Modifier,
    size: Dp = 44.dp,
    background: Color = MaterialTheme.colorScheme.surfaceVariant
) {
    Box(
        modifier = modifier
            .size(size)
            .background(background, CardShape)
            .border(1.5.dp, LocalExtraColors.current.ink, CardShape),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text.take(1).uppercase(),
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}
