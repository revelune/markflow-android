package com.markflow.app.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.markflow.app.ui.theme.LocalMarkFlowTokens
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun MangaPaperBackdrop(
    showSpeedLines: Boolean = true,
    modifier: Modifier = Modifier
) {
    val tokens = LocalMarkFlowTokens.current
    Canvas(modifier = modifier.fillMaxSize()) {
        drawRect(color = tokens.paperBg)

        if (tokens.isManga) {
            val step = 22.dp.toPx()
            val strokeW = 0.85.dp.toPx()
            var x = step
            while (x < size.width) {
                drawLine(
                    color = tokens.paperGrid,
                    start = Offset(x, 0f),
                    end = Offset(x, size.height),
                    strokeWidth = strokeW
                )
                x += step
            }
            var y = step
            while (y < size.height) {
                drawLine(
                    color = tokens.paperGrid,
                    start = Offset(0f, y),
                    end = Offset(size.width, y),
                    strokeWidth = strokeW
                )
                y += step
            }

            if (showSpeedLines) {
                val origin = Offset(size.width * 0.90f, size.height * 0.03f)
                val rayCount = 26
                val maxR = size.minDimension * 0.42f
                val minR = size.minDimension * 0.06f
                for (i in 0 until rayCount) {
                    val deg = 115.0 + (i.toDouble() / (rayCount - 1)) * 125.0
                    val rad = Math.toRadians(deg)
                    val inner = Offset(
                        x = origin.x + (minR * cos(rad)).toFloat(),
                        y = origin.y + (minR * sin(rad)).toFloat()
                    )
                    val outer = Offset(
                        x = origin.x + (maxR * cos(rad)).toFloat(),
                        y = origin.y + (maxR * sin(rad)).toFloat()
                    )
                    drawLine(
                        color = tokens.speedLineColor.copy(alpha = if (i % 3 == 0) 0.72f else 0.44f),
                        start = inner,
                        end = outer,
                        strokeWidth = if (i % 4 == 0) 1.3.dp.toPx() else 0.8.dp.toPx()
                    )
                }
            }
        }
    }
}

@Composable
fun ComicPanel(
    modifier: Modifier = Modifier,
    shadowOffset: Dp = 4.dp,
    borderWidth: Dp = 2.dp,
    cornerRadius: Dp = 2.dp,
    backgroundColor: Color? = null,
    borderColor: Color? = null,
    content: @Composable BoxScope.() -> Unit
) {
    val tokens = LocalMarkFlowTokens.current
    val fill = backgroundColor ?: tokens.panelSurface
    val border = borderColor ?: tokens.inkBorder
    val radius = if (tokens.isManga) cornerRadius else 18.dp
    val shape = RoundedCornerShape(radius)

    Box(modifier = modifier, propagateMinConstraints = true) {
        if (tokens.isManga && shadowOffset > 0.dp) {
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .offset(x = shadowOffset, y = shadowOffset)
                    .background(tokens.inkShadow, shape)
            )
        }
        Box(
            modifier = Modifier
                .clip(shape)
                .background(fill, shape)
                .border(
                    width = if (tokens.isManga) borderWidth else 1.dp,
                    color = border,
                    shape = shape
                ),
            content = content
        )
    }
}

@Composable
fun ComicPressBox(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    shadowOffset: Dp = 3.dp,
    borderWidth: Dp = 2.dp,
    cornerRadius: Dp = 2.dp,
    backgroundColor: Color? = null,
    borderColor: Color? = null,
    contentAlignment: Alignment = Alignment.Center,
    content: @Composable BoxScope.() -> Unit
) {
    val tokens = LocalMarkFlowTokens.current
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val effectiveShadow = if (tokens.isManga) shadowOffset else 0.dp

    val pressOffset by animateDpAsState(
        targetValue = if (pressed && tokens.isManga && enabled) effectiveShadow else 0.dp,
        animationSpec = spring(stiffness = Spring.StiffnessHigh),
        label = "comicPress"
    )

    val fill = backgroundColor ?: tokens.panelSurface
    val border = borderColor ?: tokens.inkBorder
    val shape = RoundedCornerShape(if (tokens.isManga) cornerRadius else 999.dp)

    Box(modifier = modifier, propagateMinConstraints = true) {
        if (tokens.isManga && effectiveShadow > 0.dp) {
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .offset(x = effectiveShadow, y = effectiveShadow)
                    .background(tokens.inkShadow, shape)
            )
        }
        Box(
            modifier = Modifier
                .offset(x = pressOffset, y = pressOffset)
                .clip(shape)
                .background(fill, shape)
                .border(
                    width = if (tokens.isManga) borderWidth else 1.dp,
                    color = border,
                    shape = shape
                )
                .clickable(
                    interactionSource = interactionSource,
                    indication = null,
                    enabled = enabled,
                    onClick = onClick
                ),
            contentAlignment = contentAlignment,
            content = content
        )
    }
}

@Composable
fun ComicSectionHeader(
    title: String,
    subtitle: String,
    modifier: Modifier = Modifier
) {
    val tokens = LocalMarkFlowTokens.current
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        if (tokens.isManga) {
            Canvas(modifier = Modifier.size(width = 8.dp, height = 18.dp)) {
                val skew = 3.dp.toPx()
                val slash = Path().apply {
                    moveTo(skew, 0f)
                    lineTo(size.width, 0f)
                    lineTo(size.width - skew, size.height)
                    lineTo(0f, size.height)
                    close()
                }
                drawPath(path = slash, color = tokens.accent)
            }
        }
        Text(
            text = title,
            color = tokens.inkPrimary,
            fontSize = 16.sp,
            fontWeight = FontWeight.ExtraBold
        )
        Text(
            text = subtitle,
            color = tokens.inkSecondary,
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium
        )
        Spacer(modifier = Modifier.width(4.dp))
        Box(
            modifier = Modifier
                .weight(1f)
                .height(1.5.dp)
                .background(tokens.hairline.copy(alpha = 0.72f))
        )
    }
}

@Composable
fun <T> ComicSegmentedControl(
    items: List<T>,
    selectedItem: T,
    labelProvider: (T) -> String,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = LocalMarkFlowTokens.current
    val shape = RoundedCornerShape(if (tokens.isManga) 2.dp else 12.dp)

    Row(
        modifier = modifier
            .clip(shape)
            .background(tokens.panelSurface)
            .border(
                width = if (tokens.isManga) 1.8.dp else 1.dp,
                color = tokens.inkBorder,
                shape = shape
            )
            .height(34.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        items.forEachIndexed { index, item ->
            val selected = item == selectedItem
            val bg by animateColorAsState(
                targetValue = if (selected) tokens.accent else Color.Transparent,
                label = "segBg"
            )
            val textColor by animateColorAsState(
                targetValue = if (selected) tokens.onAccent else tokens.inkPrimary,
                label = "segText"
            )
            if (index > 0) {
                Box(
                    modifier = Modifier
                        .width(if (tokens.isManga) 1.5.dp else 1.dp)
                        .fillMaxHeight()
                        .background(tokens.inkBorder.copy(alpha = if (tokens.isManga) 1f else 0.35f))
                )
            }
            Box(
                modifier = Modifier
                    .fillMaxHeight()
                    .background(bg)
                    .clickable { onSelect(item) }
                    .padding(horizontal = 12.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = labelProvider(item),
                    color = textColor,
                    fontSize = 12.sp,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                )
            }
        }
    }
}
