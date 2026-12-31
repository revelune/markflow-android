package com.markflow.app.ui.settings

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.markflow.app.domain.engine.AnnotationUiState
import com.markflow.app.domain.handwriting.HandwritingAiStatus
import com.markflow.app.domain.handwriting.HandwritingStyleMode
import com.markflow.app.domain.handwriting.InferenceBackend
import com.markflow.app.domain.model.AppearanceConfig
import com.markflow.app.domain.model.CanvasBackground
import com.markflow.app.domain.model.EraserMode
import com.markflow.app.domain.model.LaserLingerPreset
import com.markflow.app.domain.model.MangaAccent
import com.markflow.app.domain.model.PaperThemeMode
import com.markflow.app.domain.model.UiPersonality
import com.markflow.app.ui.components.ComicPanel
import com.markflow.app.ui.components.ComicPressBox
import com.markflow.app.ui.components.ComicSectionHeader
import com.markflow.app.ui.components.ComicSegmentedControl
import com.markflow.app.ui.components.MangaPaperBackdrop
import com.markflow.app.ui.components.MarkFlowIcons
import com.markflow.app.ui.theme.LocalMarkFlowTokens

@Composable
fun AppearanceScreen(
    appearance: AppearanceConfig,
    annotationState: AnnotationUiState,
    aiStatus: HandwritingAiStatus = HandwritingAiStatus(),
    onUpdateAppearance: (AppearanceConfig) -> Unit,
    onSelectLaserPreset: (LaserLingerPreset) -> Unit,
    onToggleLaserGlow: () -> Unit,
    onToggleShapeSnap: () -> Unit,
    onSelectEraserMode: (EraserMode) -> Unit,
    onSelectBackground: (CanvasBackground) -> Unit,
    onStartTraining: () -> Unit = {},
    onStopTraining: () -> Unit = {},
    onRollbackModel: () -> Unit = {},
    onMarkLastGood: () -> Unit = {},
    onSwitchInferenceBackend: (InferenceBackend) -> Unit = {},
    onExportSamples: () -> Unit = {},
    onClearSamples: () -> Unit = {},
    onBack: () -> Unit
) {
    val tokens = LocalMarkFlowTokens.current

    Box(modifier = Modifier.fillMaxSize()) {
        MangaPaperBackdrop(showSpeedLines = true)

        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                ComicPressBox(
                    onClick = onBack,
                    shadowOffset = 3.dp,
                    modifier = Modifier.size(44.dp)
                ) {
                    Icon(
                        imageVector = MarkFlowIcons.ArrowBack,
                        contentDescription = "返回",
                        tint = tokens.inkPrimary,
                        modifier = Modifier.size(20.dp)
                    )
                }
                Text(
                    text = "调整",
                    color = tokens.inkPrimary,
                    fontSize = 24.sp,
                    fontWeight = FontWeight.Black
                )
            }

            ComicSectionHeader(
                title = "外观与显示",
                subtitle = "外観"
            )

            ComicPanel(
                modifier = Modifier.fillMaxWidth(),
                shadowOffset = 4.dp
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Text(
                        text = "PERSONALITY 個性",
                        color = tokens.inkSecondary,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.6.sp
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        PersonalityPreviewCard(
                            personality = UiPersonality.MANGA,
                            selected = appearance.personality == UiPersonality.MANGA,
                            accent = tokens.accent,
                            onClick = {
                                onUpdateAppearance(appearance.copy(personality = UiPersonality.MANGA))
                            },
                            modifier = Modifier.weight(1f)
                        )
                        PersonalityPreviewCard(
                            personality = UiPersonality.CLASSIC,
                            selected = appearance.personality == UiPersonality.CLASSIC,
                            accent = tokens.accent,
                            onClick = {
                                onUpdateAppearance(appearance.copy(personality = UiPersonality.CLASSIC))
                            },
                            modifier = Modifier.weight(1f)
                        )
                    }

                    Text(
                        text = "ACCENT 色",
                        color = tokens.inkSecondary,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.6.sp
                    )

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        MangaAccent.entries.forEach { accentOption ->
                            val selected = appearance.accent == accentOption
                            val swatchShape = RoundedCornerShape(if (tokens.isManga) 2.dp else 10.dp)
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(swatchShape)
                                    .background(Color(accentOption.colorArgb))
                                    .border(
                                        width = if (selected) 2.6.dp else 1.8.dp,
                                        color = if (selected) tokens.inkPrimary else tokens.inkBorder,
                                        shape = swatchShape
                                    )
                                    .clickable {
                                        onUpdateAppearance(appearance.copy(accent = accentOption))
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                if (accentOption.isMono) {
                                    Canvas(modifier = Modifier.fillMaxSize()) {
                                        val whiteHalf = Path().apply {
                                            moveTo(size.width, 0f)
                                            lineTo(size.width, size.height)
                                            lineTo(0f, size.height)
                                            close()
                                        }
                                        drawPath(path = whiteHalf, color = Color.White)
                                    }
                                }
                                if (selected) {
                                    Box(
                                        modifier = Modifier
                                            .size(20.dp)
                                            .background(
                                                if (accentOption.isMono) tokens.accent else Color.Transparent,
                                                CircleShape
                                            ),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Check,
                                            contentDescription = accentOption.label,
                                            tint = if (accentOption.isMono) tokens.onAccent else Color.White,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            ComicPanel(
                modifier = Modifier.fillMaxWidth(),
                shadowOffset = 4.dp
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    SettingRow(title = "纸张") {
                        ComicSegmentedControl(
                            items = PaperThemeMode.entries,
                            selectedItem = appearance.paperTheme,
                            labelProvider = { it.label },
                            onSelect = { onUpdateAppearance(appearance.copy(paperTheme = it)) }
                        )
                    }
                    RowDivider()
                    SettingRow(title = "激光滞留") {
                        ComicSegmentedControl(
                            items = LaserLingerPreset.entries,
                            selectedItem = annotationState.laserLingerPreset,
                            labelProvider = { it.label },
                            onSelect = onSelectLaserPreset
                        )
                    }
                    RowDivider()
                    SettingRow(title = "霓虹外发光") {
                        ComicSegmentedControl(
                            items = listOf(true, false),
                            selectedItem = annotationState.laserNeonGlow,
                            labelProvider = { if (it) "开启" else "关闭" },
                            onSelect = { enabled ->
                                if (enabled != annotationState.laserNeonGlow) onToggleLaserGlow()
                            }
                        )
                    }
                }
            }

            ComicSectionHeader(
                title = "画室与悬浮",
                subtitle = "ツール"
            )

            ComicPanel(
                modifier = Modifier.fillMaxWidth(),
                shadowOffset = 4.dp
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    SettingRow(title = "画布底纹") {
                        val quickBgs = listOf(
                            CanvasBackground.MANGA_GRID,
                            CanvasBackground.PURE_WHITE,
                            CanvasBackground.CHALKBOARD
                        )
                        val activeBg = if (annotationState.background in quickBgs) {
                            annotationState.background
                        } else {
                            CanvasBackground.MANGA_GRID
                        }
                        ComicSegmentedControl(
                            items = quickBgs,
                            selectedItem = activeBg,
                            labelProvider = {
                                when (it) {
                                    CanvasBackground.MANGA_GRID -> "漫稿"
                                    CanvasBackground.PURE_WHITE -> "纯白"
                                    CanvasBackground.CHALKBOARD -> "黑板"
                                    else -> it.label
                                }
                            },
                            onSelect = onSelectBackground
                        )
                    }
                    RowDivider()
                    SettingRow(title = "角度吸附") {
                        ComicSegmentedControl(
                            items = listOf(true, false),
                            selectedItem = annotationState.shapeSnapEnabled,
                            labelProvider = { if (it) "开启" else "关闭" },
                            onSelect = { enabled ->
                                if (enabled != annotationState.shapeSnapEnabled) onToggleShapeSnap()
                            }
                        )
                    }
                    RowDivider()
                    SettingRow(title = "橡皮擦模式") {
                        ComicSegmentedControl(
                            items = EraserMode.entries,
                            selectedItem = annotationState.eraserMode,
                            labelProvider = { it.label },
                            onSelect = onSelectEraserMode
                        )
                    }
                    RowDivider()
                    SettingRow(
                        title = "字迹风格模式",
                        subtitle = "原笔保留原始轨迹；美字平滑出锋；AI 启用个人训练模型与楷书融合"
                    ) {
                        ComicSegmentedControl(
                            items = HandwritingStyleMode.entries,
                            selectedItem = appearance.handwritingStyleMode,
                            labelProvider = { it.label },
                            onSelect = { mode ->
                                onUpdateAppearance(
                                    appearance.copy(
                                        handwritingStyleMode = mode,
                                        handwritingBeautify = mode != HandwritingStyleMode.RAW
                                    )
                                )
                            }
                        )
                    }
                    RowDivider()
                    SettingRow(
                        title = "停顿识别图形",
                        subtitle = "画笔停顿半秒自动规整直线、矩形或圆"
                    ) {
                        ComicSegmentedControl(
                            items = listOf(true, false),
                            selectedItem = appearance.holdToSnapShape,
                            labelProvider = { if (it) "开启" else "关闭" },
                            onSelect = { enabled ->
                                onUpdateAppearance(appearance.copy(holdToSnapShape = enabled))
                            }
                        )
                    }
                    RowDivider()
                    SettingRow(
                        title = "穿透保留笔记",
                        subtitle = "切换下层操作时保持屏幕上划线可见"
                    ) {
                        ComicSegmentedControl(
                            items = listOf(true, false),
                            selectedItem = appearance.keepVisibleWhenPassThrough,
                            labelProvider = { if (it) "保留" else "隐藏" },
                            onSelect = { keep ->
                                onUpdateAppearance(appearance.copy(keepVisibleWhenPassThrough = keep))
                            }
                        )
                    }
                }
            }

            ComicSectionHeader(
                title = "AI 手写与训练",
                subtitle = "モデル"
            )

            ComicPanel(
                modifier = Modifier.fillMaxWidth(),
                shadowOffset = 4.dp
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    SettingRow(
                        title = "本地轨迹采集",
                        subtitle = "仅存手机沙盒，零联网上传（普通 ${aiStatus.sampleCount} · 佳作 ${aiStatus.goodSampleCount}）"
                    ) {
                        ComicSegmentedControl(
                            items = listOf(true, false),
                            selectedItem = appearance.collectHandwritingSamples,
                            labelProvider = { if (it) "开启" else "关闭" },
                            onSelect = { enabled ->
                                onUpdateAppearance(appearance.copy(collectHandwritingSamples = enabled))
                            }
                        )
                    }
                    RowDivider()
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "像我 ↔ 像楷书",
                                color = tokens.inkPrimary,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "${(appearance.kaiBlendAlpha * 100).toInt()}%",
                                color = tokens.accent,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.ExtraBold
                            )
                        }
                        Slider(
                            value = appearance.kaiBlendAlpha,
                            onValueChange = { alpha ->
                                onUpdateAppearance(appearance.copy(kaiBlendAlpha = alpha.coerceIn(0f, 1f)))
                            },
                            valueRange = 0f..1f,
                            colors = SliderDefaults.colors(
                                thumbColor = tokens.accent,
                                activeTrackColor = tokens.accent,
                                inactiveTrackColor = tokens.hairline.copy(alpha = 0.35f)
                            )
                        )
                    }
                    RowDivider()
                    SettingRow(
                        title = "识字推理后端",
                        subtitle = buildString {
                            append(if (aiStatus.isModelLoaded) "模型就绪" else "未检测到模型")
                            append(" · 实际:${aiStatus.activeBackendLabel}")
                            append(" · 骨架:${aiStatus.skeletonCount}字")
                            aiStatus.lastRecognizedChar?.let { ch ->
                                append(" · 最近:$ch(${(aiStatus.lastRecognizedConfidence * 100).toInt()}%)")
                            }
                        }
                    ) {
                        ComicSegmentedControl(
                            items = InferenceBackend.entries,
                            selectedItem = appearance.inferenceBackend,
                            labelProvider = { it.label },
                            onSelect = onSwitchInferenceBackend
                        )
                    }
                    RowDivider()
                    val trainProgress = aiStatus.trainProgress
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            ComicPressBox(
                                onClick = {
                                    if (trainProgress?.isRunning == true) onStopTraining() else onStartTraining()
                                },
                                shadowOffset = 2.dp,
                                backgroundColor = if (trainProgress?.isRunning == true) tokens.panelAltSurface else tokens.accent,
                                modifier = Modifier.weight(1f)
                            ) {
                                Text(
                                    text = if (trainProgress?.isRunning == true) {
                                        "停止 (${trainProgress.epoch}/${trainProgress.totalEpochs})"
                                    } else {
                                        "开始训练 (v${aiStatus.modelVersion})"
                                    },
                                    color = if (trainProgress?.isRunning == true) tokens.inkPrimary else tokens.onAccent,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Black,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                                )
                            }
                            ComicPressBox(
                                onClick = onMarkLastGood,
                                shadowOffset = 2.dp,
                                backgroundColor = tokens.panelAltSurface
                            ) {
                                Text(
                                    text = "标佳作",
                                    color = tokens.inkPrimary,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                                )
                            }
                        }

                        if (trainProgress?.isRunning == true) {
                            LinearProgressIndicator(
                                progress = {
                                    (trainProgress.epoch.toFloat() / trainProgress.totalEpochs.coerceAtLeast(1)).coerceIn(0f, 1f)
                                },
                                color = tokens.accent,
                                trackColor = tokens.hairline.copy(alpha = 0.25f),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(6.dp)
                            )
                        }

                        val lossPts = aiStatus.lastTrainMetrics?.lossHistory.orEmpty()
                        if (lossPts.size >= 2) {
                            MiniLossChart(
                                losses = lossPts,
                                lineColor = tokens.accent,
                                borderColor = tokens.inkBorder
                            )
                        }

                        aiStatus.statusMessage?.let { msg ->
                            Text(
                                text = msg,
                                color = tokens.inkSecondary,
                                fontSize = 11.sp
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            ComicPressBox(
                                onClick = onRollbackModel,
                                enabled = aiStatus.canRollback,
                                shadowOffset = 2.dp,
                                backgroundColor = tokens.panelAltSurface,
                                modifier = Modifier.weight(1f)
                            ) {
                                Text(
                                    text = "回滚",
                                    color = if (aiStatus.canRollback) tokens.inkPrimary else tokens.inkSecondary,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(vertical = 7.dp)
                                )
                            }
                            ComicPressBox(
                                onClick = onExportSamples,
                                shadowOffset = 2.dp,
                                backgroundColor = tokens.panelAltSurface,
                                modifier = Modifier.weight(1f)
                            ) {
                                Text(
                                    text = "导出样本",
                                    color = tokens.inkPrimary,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(vertical = 7.dp)
                                )
                            }
                            ComicPressBox(
                                onClick = onClearSamples,
                                shadowOffset = 2.dp,
                                backgroundColor = tokens.panelAltSurface,
                                modifier = Modifier.weight(1f)
                            ) {
                                Text(
                                    text = "清空",
                                    color = tokens.inkPrimary,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(vertical = 7.dp)
                                )
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(20.dp))
        }
    }
}

@Composable
private fun PersonalityPreviewCard(
    personality: UiPersonality,
    selected: Boolean,
    accent: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = LocalMarkFlowTokens.current
    val isMangaCard = personality == UiPersonality.MANGA
    val cardShape = RoundedCornerShape(if (tokens.isManga) 2.dp else 14.dp)
    val borderColor = if (selected) accent else tokens.hairline

    Column(
        modifier = modifier
            .clip(cardShape)
            .background(if (isMangaCard) Color(0xFFF6F2E8) else Color(0xFFEDF2FA))
            .border(
                width = if (selected) 2.5.dp else 1.5.dp,
                color = borderColor,
                shape = cardShape
            )
            .clickable(onClick = onClick)
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(62.dp)
        ) {
            if (isMangaCard) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(44.dp)
                        .align(Alignment.Center)
                        .offset(x = 3.dp, y = 3.dp)
                        .background(Color(0xFF141414))
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(44.dp)
                        .align(Alignment.Center)
                        .background(Color(0xFFFAF8F2))
                        .border(1.8.dp, Color(0xFF141414))
                        .padding(horizontal = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(20.dp)
                            .background(accent)
                            .border(1.5.dp, Color(0xFF141414))
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Box(
                            modifier = Modifier
                                .width(64.dp)
                                .height(5.dp)
                                .background(Color(0xFF141414))
                        )
                        Box(
                            modifier = Modifier
                                .width(44.dp)
                                .height(4.dp)
                                .background(Color(0xFF9E988E))
                        )
                    }
                }
                Text(
                    text = "ドン",
                    color = accent,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Black,
                    modifier = Modifier.align(Alignment.TopEnd)
                )
            } else {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(44.dp)
                        .align(Alignment.Center)
                        .clip(RoundedCornerShape(14.dp))
                        .background(Color.White)
                        .border(1.dp, Color(0xFFDCE3EE), RoundedCornerShape(14.dp))
                        .padding(horizontal = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(20.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(Color(0xFF4F46E5))
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Box(
                            modifier = Modifier
                                .width(64.dp)
                                .height(5.dp)
                                .clip(RoundedCornerShape(3.dp))
                                .background(Color(0xFF334155))
                        )
                        Box(
                            modifier = Modifier
                                .width(44.dp)
                                .height(4.dp)
                                .clip(RoundedCornerShape(2.dp))
                                .background(Color(0xFF94A3B8))
                        )
                    }
                }
            }

            if (selected) {
                Box(
                    modifier = Modifier
                        .size(20.dp)
                        .align(Alignment.TopStart)
                        .background(accent, RoundedCornerShape(if (isMangaCard) 2.dp else 10.dp))
                        .border(1.dp, Color(0xFF141414), RoundedCornerShape(if (isMangaCard) 2.dp else 10.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Check,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(13.dp)
                    )
                }
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = personality.title,
                color = Color(0xFF141414),
                fontSize = 12.sp,
                fontWeight = FontWeight.ExtraBold
            )
            Text(
                text = personality.subtitle,
                color = Color(0xFF6F695E),
                fontSize = 11.sp
            )
        }
    }
}

@Composable
private fun SettingRow(
    title: String,
    subtitle: String? = null,
    control: @Composable () -> Unit
) {
    val tokens = LocalMarkFlowTokens.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(end = 10.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = title,
                color = tokens.inkPrimary,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold
            )
            if (subtitle != null) {
                Text(
                    text = subtitle,
                    color = tokens.inkSecondary,
                    fontSize = 11.sp
                )
            }
        }
        control()
    }
}

@Composable
private fun RowDivider() {
    val tokens = LocalMarkFlowTokens.current
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(if (tokens.isManga) 1.5.dp else 1.dp)
            .background(tokens.inkBorder.copy(alpha = if (tokens.isManga) 0.9f else 0.25f))
    )
}

@Composable
private fun MiniLossChart(
    losses: List<Float>,
    lineColor: Color,
    borderColor: Color
) {
    val maxLoss = (losses.maxOrNull() ?: 1f).coerceAtLeast(1e-5f)
    val minLoss = (losses.minOrNull() ?: 0f).coerceAtMost(maxLoss - 1e-5f)
    val span = (maxLoss - minLoss).coerceAtLeast(1e-5f)

    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .height(48.dp)
            .border(1.5.dp, borderColor.copy(alpha = 0.7f))
            .padding(6.dp)
    ) {
        val path = Path()
        for (i in losses.indices) {
            val x = if (losses.size == 1) 0f else (i.toFloat() / (losses.size - 1)) * size.width
            val y = size.height - ((losses[i] - minLoss) / span) * size.height
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        drawPath(
            path = path,
            color = lineColor,
            style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round)
        )
        val lastY = size.height - ((losses.last() - minLoss) / span) * size.height
        drawCircle(
            color = lineColor,
            radius = 3.dp.toPx(),
            center = Offset(size.width, lastY)
        )
    }
}
