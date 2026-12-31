package com.markflow.app.ui.components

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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.markflow.app.domain.model.CanvasBackground
import com.markflow.app.ui.theme.LocalMarkFlowTokens
import com.markflow.app.ui.theme.MarkFlowColors

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CanvasBackgroundPicker(
    currentBackground: CanvasBackground,
    hasImportedImage: Boolean,
    onSelectBackground: (CanvasBackground) -> Unit,
    onPickImage: () -> Unit,
    onDismiss: () -> Unit
) {
    val tokens = LocalMarkFlowTokens.current
    val sheetShape = RoundedCornerShape(
        topStart = if (tokens.isManga) 4.dp else 28.dp,
        topEnd = if (tokens.isManga) 4.dp else 28.dp
    )

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = tokens.paperBg,
        contentColor = tokens.inkPrimary,
        shape = sheetShape
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            ComicSectionHeader(
                title = "纸张与课件底板",
                subtitle = "用紙設定"
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                val options = listOf(
                    CanvasBackground.MANGA_GRID to MarkFlowColors.CanvasMangaPaper,
                    CanvasBackground.PURE_WHITE to MarkFlowColors.CanvasPureWhite,
                    CanvasBackground.WARM_IVORY to MarkFlowColors.CanvasWarmIvory,
                    CanvasBackground.CHALKBOARD to MarkFlowColors.CanvasChalkboard,
                    CanvasBackground.DOT_GRID to MarkFlowColors.CanvasPureWhite,
                    CanvasBackground.SQUARE_GRID to MarkFlowColors.CanvasPureWhite
                )
                options.forEach { (bg, previewColor) ->
                    val selected = currentBackground == bg
                    val cardShape = RoundedCornerShape(if (tokens.isManga) 2.dp else 16.dp)
                    val swatchShape = if (tokens.isManga) RoundedCornerShape(2.dp) else CircleShape
                    Column(
                        modifier = Modifier
                            .width(82.dp)
                            .clip(cardShape)
                            .background(tokens.panelSurface)
                            .border(
                                width = if (selected) 2.2.dp else 1.5.dp,
                                color = if (selected) tokens.accent else tokens.inkBorder,
                                shape = cardShape
                            )
                            .clickable {
                                onSelectBackground(bg)
                                onDismiss()
                            }
                            .padding(vertical = 12.dp, horizontal = 6.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(swatchShape)
                                .background(previewColor)
                                .border(1.5.dp, tokens.inkBorder, swatchShape),
                            contentAlignment = Alignment.Center
                        ) {
                            if (selected) {
                                Icon(
                                    imageVector = Icons.Rounded.Check,
                                    contentDescription = null,
                                    tint = if (bg == CanvasBackground.CHALKBOARD) Color.White else tokens.accent,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                        Text(
                            text = bg.label,
                            fontSize = 11.sp,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            color = tokens.inkPrimary
                        )
                    }
                }
            }

            ComicPressBox(
                onClick = {
                    onDismiss()
                    onPickImage()
                },
                shadowOffset = 4.dp,
                backgroundColor = tokens.accent,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = MarkFlowIcons.ImageBackdrop,
                        contentDescription = null,
                        tint = tokens.onAccent,
                        modifier = Modifier.size(19.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = if (hasImportedImage) "更换相册图片 / 课件截图" else "导入相册图片 / 课件截图作底板",
                        color = tokens.onAccent,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}
