package com.markflow.app.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.dp
import com.markflow.app.domain.engine.AnnotationUiState
import com.markflow.app.domain.model.BrushPreset
import com.markflow.app.domain.model.ToolType
import com.markflow.app.ui.theme.LocalMarkFlowTokens

@Composable
fun FloatingDockToolbar(
    state: AnnotationUiState,
    inspectorExpanded: Boolean,
    onToggleInspector: () -> Unit,
    onSelectTool: (ToolType) -> Unit,
    onApplyPreset: (Int) -> Unit,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    onClearAll: () -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = LocalMarkFlowTokens.current
    val haptics = LocalHapticFeedback.current

    Column(
        modifier = modifier.widthIn(max = 460.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        val presetStripShape = RoundedCornerShape(if (tokens.isManga) 2.dp else 999.dp)
        Row(
            modifier = Modifier
                .clip(presetStripShape)
                .background(tokens.panelSurface)
                .border(
                    width = if (tokens.isManga) 1.8.dp else 1.dp,
                    color = tokens.inkBorder,
                    shape = presetStripShape
                )
                .padding(horizontal = 6.dp, vertical = 5.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            state.presets.forEach { preset ->
                PresetIconChip(
                    preset = preset,
                    selected = state.activePresetId == preset.id,
                    onClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onApplyPreset(preset.id)
                    }
                )
            }
        }

        ComicPanel(
            shadowOffset = 4.dp,
            borderWidth = 2.dp,
            cornerRadius = 2.dp
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 7.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    ToolIconButton(
                        icon = MarkFlowIcons.Pen,
                        contentDescription = "画笔",
                        selected = state.activeTool == ToolType.PEN,
                        accentDotColor = Color(state.selectedColorArgb),
                        onClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            if (state.activeTool == ToolType.PEN) onToggleInspector() else onSelectTool(ToolType.PEN)
                        }
                    )
                    ToolIconButton(
                        icon = MarkFlowIcons.Highlighter,
                        contentDescription = "荧光笔",
                        selected = state.activeTool == ToolType.HIGHLIGHTER,
                        accentDotColor = Color(state.selectedColorArgb),
                        onClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            if (state.activeTool == ToolType.HIGHLIGHTER) onToggleInspector() else onSelectTool(ToolType.HIGHLIGHTER)
                        }
                    )
                    ToolIconButton(
                        icon = MarkFlowIcons.LaserTrail,
                        contentDescription = "延迟轨迹",
                        selected = state.activeTool == ToolType.LASER,
                        accentDotColor = tokens.accent,
                        onClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            if (state.activeTool == ToolType.LASER) onToggleInspector() else onSelectTool(ToolType.LASER)
                        }
                    )
                    ToolIconButton(
                        icon = MarkFlowIcons.Shapes,
                        contentDescription = "图形",
                        selected = state.activeTool == ToolType.SHAPE,
                        accentDotColor = tokens.accent,
                        onClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            if (state.activeTool == ToolType.SHAPE) onToggleInspector() else onSelectTool(ToolType.SHAPE)
                        }
                    )
                    ToolIconButton(
                        icon = MarkFlowIcons.Eraser,
                        contentDescription = "橡皮擦",
                        selected = state.activeTool == ToolType.ERASER,
                        accentDotColor = tokens.accent,
                        onClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            if (state.activeTool == ToolType.ERASER) onToggleInspector() else onSelectTool(ToolType.ERASER)
                        }
                    )
                    ToolIconButton(
                        icon = MarkFlowIcons.Spotlight,
                        contentDescription = "聚光灯",
                        selected = state.activeTool == ToolType.SPOTLIGHT || state.spotlight.enabled,
                        accentDotColor = tokens.accent,
                        onClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            if (state.activeTool == ToolType.SPOTLIGHT) {
                                onToggleInspector()
                            } else {
                                onSelectTool(ToolType.SPOTLIGHT)
                            }
                        }
                    )
                }

                Spacer(modifier = Modifier.width(5.dp))

                Box(
                    modifier = Modifier
                        .size(width = if (tokens.isManga) 1.5.dp else 1.dp, height = 24.dp)
                        .background(tokens.inkBorder.copy(alpha = if (tokens.isManga) 0.85f else 0.3f))
                )

                Spacer(modifier = Modifier.width(5.dp))

                Row(
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    ActionIconButton(
                        icon = MarkFlowIcons.Tune,
                        contentDescription = "参数",
                        enabled = true,
                        active = inspectorExpanded,
                        onClick = onToggleInspector
                    )
                    ActionIconButton(
                        icon = MarkFlowIcons.Undo,
                        contentDescription = "撤销",
                        enabled = state.canUndo,
                        onClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onUndo()
                        }
                    )
                    ActionIconButton(
                        icon = MarkFlowIcons.Redo,
                        contentDescription = "重做",
                        enabled = state.canRedo,
                        onClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onRedo()
                        }
                    )
                    ActionIconButton(
                        icon = MarkFlowIcons.ClearSweep,
                        contentDescription = "清屏",
                        enabled = state.elements.isNotEmpty() || state.hasActiveLaserTrails,
                        onClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            onClearAll()
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun PresetIconChip(
    preset: BrushPreset,
    selected: Boolean,
    onClick: () -> Unit
) {
    val tokens = LocalMarkFlowTokens.current
    val shape = RoundedCornerShape(if (tokens.isManga) 2.dp else 999.dp)
    val bg by animateColorAsState(
        targetValue = if (selected) tokens.accent else tokens.panelAltSurface,
        label = "presetBg"
    )
    val icon = when (preset.tool) {
        ToolType.PEN -> MarkFlowIcons.Pen
        ToolType.HIGHLIGHTER -> MarkFlowIcons.Highlighter
        ToolType.LASER -> MarkFlowIcons.LaserTrail
        ToolType.SHAPE -> MarkFlowIcons.ShapeArrow
        else -> MarkFlowIcons.Pen
    }
    Row(
        modifier = Modifier
            .clip(shape)
            .background(bg)
            .then(
                if (tokens.isManga) {
                    Modifier.border(
                        width = if (selected) 1.5.dp else 1.dp,
                        color = tokens.inkBorder,
                        shape = shape
                    )
                } else {
                    Modifier
                }
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .clip(if (tokens.isManga) RoundedCornerShape(1.dp) else CircleShape)
                .background(Color(preset.colorArgb))
                .border(1.dp, tokens.inkBorder, if (tokens.isManga) RoundedCornerShape(1.dp) else CircleShape)
        )
        Icon(
            imageVector = icon,
            contentDescription = preset.name,
            tint = if (selected) tokens.onAccent else tokens.inkPrimary,
            modifier = Modifier.size(14.dp)
        )
    }
}

@Composable
private fun ToolIconButton(
    icon: ImageVector,
    contentDescription: String,
    selected: Boolean,
    accentDotColor: Color,
    onClick: () -> Unit
) {
    val tokens = LocalMarkFlowTokens.current
    val scale by animateFloatAsState(
        targetValue = if (selected) 1.04f else 1f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy),
        label = "toolScale"
    )
    val bgColor by animateColorAsState(
        targetValue = if (selected) tokens.accent else Color.Transparent,
        label = "toolBg"
    )
    val shape = RoundedCornerShape(if (tokens.isManga) 2.dp else 12.dp)
    val contentTint = if (selected) tokens.onAccent else tokens.inkPrimary

    Box(
        modifier = Modifier
            .size(34.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(shape)
            .background(bgColor)
            .then(
                if (selected && tokens.isManga) {
                    Modifier.border(1.5.dp, tokens.inkBorder, shape)
                } else {
                    Modifier
                }
            )
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = contentTint,
            modifier = Modifier.size(18.dp)
        )
        if (selected) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(3.dp)
                    .size(5.dp)
                    .clip(if (tokens.isManga) RoundedCornerShape(1.dp) else CircleShape)
                    .background(accentDotColor)
                    .border(0.8.dp, tokens.inkBorder, if (tokens.isManga) RoundedCornerShape(1.dp) else CircleShape)
            )
        }
    }
}

@Composable
private fun ActionIconButton(
    icon: ImageVector,
    contentDescription: String,
    enabled: Boolean,
    active: Boolean = false,
    onClick: () -> Unit
) {
    val tokens = LocalMarkFlowTokens.current
    val shape = RoundedCornerShape(if (tokens.isManga) 2.dp else 999.dp)
    val tint = when {
        active -> tokens.onAccent
        enabled -> tokens.inkPrimary
        else -> tokens.inkSecondary.copy(alpha = 0.35f)
    }
    Box(
        modifier = Modifier
            .size(32.dp)
            .clip(shape)
            .background(if (active) tokens.accent else Color.Transparent)
            .then(
                if (active && tokens.isManga) {
                    Modifier.border(1.5.dp, tokens.inkBorder, shape)
                } else {
                    Modifier
                }
            )
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = tint,
            modifier = Modifier.size(17.dp)
        )
    }
}
