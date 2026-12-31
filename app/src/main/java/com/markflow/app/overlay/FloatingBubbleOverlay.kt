package com.markflow.app.overlay

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import com.markflow.app.ui.components.ComicPanel
import com.markflow.app.ui.components.MarkFlowIcons
import com.markflow.app.ui.theme.LocalMarkFlowTokens
import com.markflow.app.ui.theme.MarkFlowColors

@Composable
fun FloatingBubbleOverlay(
    isAnnotating: Boolean,
    isDimmed: Boolean,
    menuExpanded: Boolean,
    keepVisibleWhenPassThrough: Boolean,
    onToggleAnnotate: () -> Unit,
    onToggleMenu: () -> Unit,
    onToggleKeepVisible: () -> Unit,
    onClearCanvas: () -> Unit,
    onOpenStudio: () -> Unit,
    onStopService: () -> Unit
) {
    val tokens = LocalMarkFlowTokens.current
    val capsuleAlpha by animateFloatAsState(
        targetValue = if (isDimmed && !isAnnotating && !menuExpanded) 0.58f else 1f,
        label = "bubbleAlpha"
    )
    val primaryBg by animateColorAsState(
        targetValue = if (isAnnotating) tokens.accent else tokens.inkPrimary,
        label = "bubbleAccent"
    )
    val primaryContentColor = if (isAnnotating) tokens.onAccent else tokens.panelSurface

    Box(modifier = Modifier.alpha(capsuleAlpha).padding(end = 4.dp, bottom = 4.dp)) {
        ComicPanel(
            shadowOffset = 3.dp,
            borderWidth = 2.dp,
            cornerRadius = 2.dp
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 5.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                val primaryShape = RoundedCornerShape(if (tokens.isManga) 2.dp else 999.dp)
                Box(
                    modifier = Modifier
                        .size(31.dp)
                        .clip(primaryShape)
                        .background(primaryBg)
                        .then(
                            if (tokens.isManga) {
                                Modifier.border(1.5.dp, tokens.inkBorder, primaryShape)
                            } else {
                                Modifier
                            }
                        )
                        .clickable(onClick = onToggleAnnotate),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (isAnnotating) MarkFlowIcons.TouchApp else MarkFlowIcons.Pen,
                        contentDescription = if (isAnnotating) "切至穿透浏览" else "开始屏幕划线",
                        tint = primaryContentColor,
                        modifier = Modifier.size(16.dp)
                    )
                }

                AnimatedVisibility(
                    visible = menuExpanded,
                    enter = fadeIn() + expandHorizontally(),
                    exit = fadeOut() + shrinkHorizontally()
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        BubbleMiniButton(
                            icon = MarkFlowIcons.Pin,
                            contentDescription = "穿透时保留笔记",
                            highlighted = keepVisibleWhenPassThrough,
                            onClick = onToggleKeepVisible
                        )
                        BubbleMiniButton(
                            icon = MarkFlowIcons.ClearSweep,
                            contentDescription = "清空屏幕标注",
                            onClick = onClearCanvas
                        )
                        BubbleMiniButton(
                            icon = MarkFlowIcons.Home,
                            contentDescription = "打开白板主页",
                            onClick = onOpenStudio
                        )
                        BubbleMiniButton(
                            icon = MarkFlowIcons.Close,
                            contentDescription = "关闭悬浮批注",
                            tint = MarkFlowColors.MangaCrimson,
                            onClick = onStopService
                        )
                    }
                }

                val moreShape = if (tokens.isManga) RoundedCornerShape(2.dp) else CircleShape
                Box(
                    modifier = Modifier
                        .size(29.dp)
                        .clip(moreShape)
                        .background(if (menuExpanded) tokens.panelAltSurface else Color.Transparent)
                        .border(
                            width = if (tokens.isManga) 1.5.dp else 1.dp,
                            color = tokens.inkBorder,
                            shape = moreShape
                        )
                        .clickable(onClick = onToggleMenu),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = MarkFlowIcons.MoreHoriz,
                        contentDescription = "展开菜单",
                        tint = tokens.inkPrimary,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun BubbleMiniButton(
    icon: ImageVector,
    contentDescription: String,
    highlighted: Boolean = false,
    tint: Color? = null,
    onClick: () -> Unit
) {
    val tokens = LocalMarkFlowTokens.current
    val shape = if (tokens.isManga) RoundedCornerShape(2.dp) else CircleShape
    val bg = if (highlighted) tokens.accent else tokens.panelAltSurface
    val iconTint = tint ?: if (highlighted) tokens.onAccent else tokens.inkPrimary

    Box(
        modifier = Modifier
            .size(29.dp)
            .clip(shape)
            .background(bg)
            .border(
                width = if (tokens.isManga) 1.5.dp else 1.dp,
                color = tokens.inkBorder,
                shape = shape
            )
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = iconTint,
            modifier = Modifier.size(15.dp)
        )
    }
}
