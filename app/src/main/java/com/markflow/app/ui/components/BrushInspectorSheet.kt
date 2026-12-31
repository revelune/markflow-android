package com.markflow.app.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.markflow.app.domain.engine.AnnotationUiState
import com.markflow.app.domain.handwriting.HandwritingStyleMode
import com.markflow.app.domain.model.EraserMode
import com.markflow.app.domain.model.LaserLingerPreset
import com.markflow.app.domain.model.ShapeKind
import com.markflow.app.domain.model.ToolType
import com.markflow.app.ui.theme.LocalMarkFlowTokens
import com.markflow.app.ui.theme.MarkFlowColors

@Composable
fun BrushInspectorSheet(
    visible: Boolean,
    state: AnnotationUiState,
    onSelectColor: (Long) -> Unit,
    onWidthChange: (Float) -> Unit,
    onToggleHandwritingBeautify: (Boolean) -> Unit,
    onSelectHandwritingStyleMode: (HandwritingStyleMode) -> Unit = { mode ->
        onToggleHandwritingBeautify(mode != HandwritingStyleMode.RAW)
    },
    onToggleHoldToSnapShape: (Boolean) -> Unit,
    onSelectLaserPreset: (LaserLingerPreset) -> Unit,
    onToggleLaserGlow: () -> Unit,
    onSelectShapeKind: (ShapeKind) -> Unit,
    onToggleShapeSnap: () -> Unit,
    onSelectEraserMode: (EraserMode) -> Unit,
    onToggleSpotlightShape: () -> Unit,
    onDisableSpotlight: () -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = LocalMarkFlowTokens.current

    AnimatedVisibility(
        visible = visible,
        enter = fadeIn() + scaleIn(
            initialScale = 0.94f,
            animationSpec = spring(dampingRatio = 0.78f, stiffness = 480f)
        ) + expandVertically(expandFrom = Alignment.Bottom),
        exit = fadeOut() + scaleOut(targetScale = 0.95f) + shrinkVertically(shrinkTowards = Alignment.Bottom),
        modifier = modifier
    ) {
        ComicPanel(
            modifier = Modifier
                .widthIn(max = 400.dp)
                .fillMaxWidth(),
            shadowOffset = 4.dp,
            borderWidth = 2.dp,
            cornerRadius = 2.dp
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (state.activeTool != ToolType.ERASER && state.activeTool != ToolType.SPOTLIGHT) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(9.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        MarkFlowColors.InkPaletteArgb.forEach { argb ->
                            val selected = state.selectedColorArgb == argb
                            val scale by animateFloatAsState(
                                targetValue = if (selected) 1.12f else 1f,
                                animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy),
                                label = "swatchScale"
                            )
                            val swatchShape = if (tokens.isManga) RoundedCornerShape(2.dp) else CircleShape
                            val swatchColor = Color(argb)
                            Box(
                                modifier = Modifier
                                    .size(28.dp)
                                    .graphicsLayer {
                                        scaleX = scale
                                        scaleY = scale
                                    }
                                    .clip(swatchShape)
                                    .background(swatchColor)
                                    .border(
                                        width = if (selected) 2.4.dp else 1.5.dp,
                                        color = if (selected) tokens.inkBorder else tokens.inkBorder.copy(alpha = 0.55f),
                                        shape = swatchShape
                                    )
                                    .clickable { onSelectColor(argb) },
                                contentAlignment = Alignment.Center
                            ) {
                                if (selected) {
                                    val checkTint = if (argb == 0xFFFFFFFF || argb == 0xFFFACC15) {
                                        Color(0xFF141414)
                                    } else {
                                        Color.White
                                    }
                                    Icon(
                                        imageVector = Icons.Rounded.Check,
                                        contentDescription = null,
                                        tint = checkTint,
                                        modifier = Modifier.size(15.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                if (state.activeTool != ToolType.SPOTLIGHT) {
                    val range = when (state.activeTool) {
                        ToolType.HIGHLIGHTER -> 10f..44f
                        ToolType.ERASER -> 8f..48f
                        ToolType.LASER -> 2.5f..22f
                        else -> 1.5f..24f
                    }
                    val dotSizeDp = ((state.activeWidthDp - range.start) / (range.endInclusive - range.start))
                        .coerceIn(0f, 1f) * 12f + 6f
                    val previewColor = if (state.activeTool == ToolType.ERASER) {
                        tokens.inkPrimary
                    } else {
                        Color(state.selectedColorArgb)
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier.size(22.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(dotSizeDp.dp)
                                    .clip(CircleShape)
                                    .background(
                                        if (state.activeTool == ToolType.ERASER) Color.Transparent else previewColor
                                    )
                                    .border(
                                        width = 1.5.dp,
                                        color = tokens.inkBorder,
                                        shape = CircleShape
                                    )
                            )
                        }
                        Slider(
                            value = state.activeWidthDp.coerceIn(range.start, range.endInclusive),
                            onValueChange = onWidthChange,
                            valueRange = range,
                            modifier = Modifier.weight(1f),
                            colors = SliderDefaults.colors(
                                thumbColor = tokens.accent,
                                activeTrackColor = tokens.accent,
                                inactiveTrackColor = tokens.hairline.copy(alpha = 0.35f)
                            )
                        )
                        Text(
                            text = "${state.activeWidthDp.toInt()}",
                            color = tokens.inkPrimary,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.ExtraBold,
                            modifier = Modifier.width(26.dp)
                        )
                    }
                }

                when (state.activeTool) {
                    ToolType.PEN -> {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            ComicSegmentedControl(
                                items = HandwritingStyleMode.entries,
                                selectedItem = state.handwritingStyleMode,
                                labelProvider = { it.label },
                                onSelect = onSelectHandwritingStyleMode
                            )
                            ComicSegmentedControl(
                                items = listOf(true, false),
                                selectedItem = state.holdToSnapShape,
                                labelProvider = { if (it) "成形" else "纯写" },
                                onSelect = onToggleHoldToSnapShape
                            )
                        }
                    }

                    ToolType.LASER -> {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            ComicSegmentedControl(
                                items = LaserLingerPreset.entries,
                                selectedItem = state.laserLingerPreset,
                                labelProvider = { it.label },
                                onSelect = onSelectLaserPreset
                            )
                            ComicSegmentedControl(
                                items = listOf(true, false),
                                selectedItem = state.laserNeonGlow,
                                labelProvider = { if (it) "光晕" else "纯色" },
                                onSelect = { enabled ->
                                    if (enabled != state.laserNeonGlow) onToggleLaserGlow()
                                }
                            )
                        }
                    }

                    ToolType.SHAPE -> {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            ShapeKind.entries.forEach { kind ->
                                val selected = state.activeShapeKind == kind
                                val icon = when (kind) {
                                    ShapeKind.LINE -> MarkFlowIcons.ShapeLine
                                    ShapeKind.ARROW -> MarkFlowIcons.ShapeArrow
                                    ShapeKind.RECTANGLE -> MarkFlowIcons.ShapeRect
                                    ShapeKind.OVAL -> MarkFlowIcons.ShapeOval
                                }
                                val bg by animateColorAsState(
                                    targetValue = if (selected) tokens.accent else tokens.panelAltSurface,
                                    label = "shapeChipBg"
                                )
                                val contentColor = if (selected) tokens.onAccent else tokens.inkPrimary
                                val chipShape = RoundedCornerShape(if (tokens.isManga) 2.dp else 12.dp)
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(chipShape)
                                        .background(bg)
                                        .border(
                                            width = if (tokens.isManga) 1.5.dp else 1.dp,
                                            color = tokens.inkBorder,
                                            shape = chipShape
                                        )
                                        .clickable { onSelectShapeKind(kind) }
                                        .padding(vertical = 8.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = icon,
                                        contentDescription = kind.label,
                                        tint = contentColor,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                            ComicSegmentedControl(
                                items = listOf(true, false),
                                selectedItem = state.shapeSnapEnabled,
                                labelProvider = { if (it) "吸附" else "自由" },
                                onSelect = { enabled ->
                                    if (enabled != state.shapeSnapEnabled) onToggleShapeSnap()
                                }
                            )
                        }
                    }

                    ToolType.ERASER -> {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            ComicSegmentedControl(
                                items = EraserMode.entries,
                                selectedItem = state.eraserMode,
                                labelProvider = { it.label },
                                onSelect = onSelectEraserMode
                            )
                        }
                    }

                    ToolType.SPOTLIGHT -> {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            ComicSegmentedControl(
                                items = listOf(false, true),
                                selectedItem = state.spotlight.isRect,
                                labelProvider = { if (it) "方框" else "圆形" },
                                onSelect = { rect ->
                                    if (rect != state.spotlight.isRect) onToggleSpotlightShape()
                                }
                            )
                            ComicPressBox(
                                onClick = onDisableSpotlight,
                                shadowOffset = 2.dp,
                                backgroundColor = tokens.accent,
                                modifier = Modifier.size(34.dp)
                            ) {
                                Icon(
                                    imageVector = MarkFlowIcons.Close,
                                    contentDescription = "关闭聚焦",
                                    tint = tokens.onAccent,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }

                    else -> Unit
                }
            }
        }
    }
}
