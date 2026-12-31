package com.markflow.app.ui.home

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.markflow.app.data.ExportHelper
import com.markflow.app.domain.engine.OverlaySessionBus
import com.markflow.app.domain.handwriting.HandwritingStyleMode
import com.markflow.app.domain.model.AppearanceConfig
import com.markflow.app.domain.model.ToolType
import com.markflow.app.ui.canvas.AnnotationCanvas
import com.markflow.app.ui.components.BrushInspectorSheet
import com.markflow.app.ui.components.CanvasBackgroundPicker
import com.markflow.app.ui.components.ComicPressBox
import com.markflow.app.ui.components.FloatingDockToolbar
import com.markflow.app.ui.components.MarkFlowIcons
import com.markflow.app.ui.settings.AppearanceScreen
import com.markflow.app.ui.theme.LocalMarkFlowTokens
import com.markflow.app.ui.theme.MarkFlowColors
import kotlinx.coroutines.launch

@Composable
fun StudioScreen(
    viewModel: StudioViewModel,
    appearance: AppearanceConfig,
    onUpdateAppearance: (AppearanceConfig) -> Unit,
    onPickBackdropImage: () -> Unit,
    onRequestLaunchOverlay: () -> Unit,
    onStopOverlay: () -> Unit,
    showOverlayPermissionDialog: Boolean,
    onDismissOverlayPermissionDialog: () -> Unit,
    onConfirmOverlayPermissionSettings: () -> Unit
) {
    val tokens = LocalMarkFlowTokens.current
    val context = LocalContext.current
    val density = LocalDensity.current.density
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    val state by viewModel.controller.state.collectAsState()
    val backdropBitmap by viewModel.backdropBitmap.collectAsState()
    val isExporting by viewModel.isExporting.collectAsState()
    val aiStatus by viewModel.aiStatus.collectAsState()
    val overlayRunning by OverlaySessionBus.isRunning.collectAsState()

    var inspectorExpanded by remember { mutableStateOf(false) }
    var showBackgroundSheet by remember { mutableStateOf(false) }
    var showAppearanceScreen by remember { mutableStateOf(false) }
    var focusRecordingMode by remember { mutableStateOf(false) }
    var canvasSize by remember { mutableStateOf(Size(1080f, 1920f)) }

    LaunchedEffect(Unit) {
        viewModel.initAi(context)
    }

    LaunchedEffect(
        appearance.handwritingBeautify,
        appearance.holdToSnapShape,
        appearance.handwritingStyleMode,
        appearance.kaiBlendAlpha,
        appearance.collectHandwritingSamples,
        appearance.inferenceBackend
    ) {
        viewModel.controller.setHandwritingStyleMode(appearance.handwritingStyleMode)
        viewModel.controller.setKaiBlendAlpha(appearance.kaiBlendAlpha)
        viewModel.controller.setCollectHandwritingSamples(appearance.collectHandwritingSamples)
        viewModel.controller.setInferenceBackend(appearance.inferenceBackend)
        viewModel.controller.setHoldToSnapShape(appearance.holdToSnapShape)
    }

    BackHandler(enabled = showAppearanceScreen) {
        showAppearanceScreen = false
    }

    Box(modifier = Modifier.fillMaxSize()) {
        AnnotationCanvas(
            state = state,
            controller = viewModel.controller,
            backdropBitmap = backdropBitmap,
            transparentBackground = false,
            interactive = !showAppearanceScreen,
            onCanvasSizeChanged = { canvasSize = it },
            modifier = Modifier.fillMaxSize()
        )

        AnimatedVisibility(
            visible = !focusRecordingMode && !showAppearanceScreen,
            enter = fadeIn() + slideInVertically { -it / 2 },
            exit = fadeOut() + slideOutVertically { -it / 2 },
            modifier = Modifier
                .align(Alignment.TopCenter)
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(horizontal = 14.dp, vertical = 10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                ComicPressBox(
                    onClick = { showAppearanceScreen = true },
                    shadowOffset = 3.dp,
                    modifier = Modifier.requiredSize(36.dp)
                ) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = MarkFlowIcons.BrandMark,
                            contentDescription = "MarkFlow",
                            tint = tokens.inkPrimary,
                            modifier = Modifier.size(19.dp)
                        )
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(4.dp)
                                .size(6.dp)
                                .clip(if (tokens.isManga) RoundedCornerShape(1.dp) else CircleShape)
                                .background(if (overlayRunning) MarkFlowColors.EmeraldMint else tokens.accent)
                                .border(0.8.dp, tokens.inkBorder, if (tokens.isManga) RoundedCornerShape(1.dp) else CircleShape)
                        )
                    }
                }

                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (!state.viewport.isDefault) {
                        ComicPressBox(
                            onClick = { viewModel.controller.resetViewport() },
                            shadowOffset = 3.dp,
                            backgroundColor = tokens.panelAltSurface
                        ) {
                            Text(
                                text = String.format(java.util.Locale.US, "%.1fx", state.viewport.zoom),
                                color = tokens.inkPrimary,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Black,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 7.dp)
                            )
                        }
                    }

                    TopIconActionButton(
                        icon = MarkFlowIcons.Layers,
                        contentDescription = "底纹与底图",
                        onClick = { showBackgroundSheet = true }
                    )

                    TopIconActionButton(
                        icon = MarkFlowIcons.Download,
                        contentDescription = "导出图片",
                        busy = isExporting,
                        onClick = {
                            viewModel.exportSnapshot(context, canvasSize, density) { result ->
                                scope.launch {
                                    val msg = if (result.galleryUri != null) {
                                        "已保存至相册 Pictures/MarkFlow"
                                    } else if (result.shareUri != null) {
                                        "已生成批注图片，可点击分享"
                                    } else {
                                        "导出失败，请重试"
                                    }
                                    val actionLabel = if (result.shareUri != null) "分享" else null
                                    val res = snackbarHostState.showSnackbar(
                                        message = msg,
                                        actionLabel = actionLabel,
                                        duration = SnackbarDuration.Short
                                    )
                                    if (res == SnackbarResult.ActionPerformed && result.shareUri != null) {
                                        ExportHelper.launchShareIntent(context, result.shareUri)
                                    }
                                }
                            }
                        }
                    )

                    TopIconActionButton(
                        icon = MarkFlowIcons.OverlayPip,
                        contentDescription = if (overlayRunning) "关闭悬浮窗" else "开启悬浮窗",
                        highlighted = true,
                        onClick = {
                            if (overlayRunning) {
                                onStopOverlay()
                            } else {
                                onRequestLaunchOverlay()
                            }
                        }
                    )

                    TopIconActionButton(
                        icon = MarkFlowIcons.Palette,
                        contentDescription = "外观调整",
                        onClick = { showAppearanceScreen = true }
                    )

                    TopIconActionButton(
                        icon = MarkFlowIcons.VisibilityOff,
                        contentDescription = "隐藏工具栏",
                        onClick = {
                            inspectorExpanded = false
                            focusRecordingMode = true
                        }
                    )
                }
            }
        }

        AnimatedVisibility(
            visible = focusRecordingMode && !showAppearanceScreen,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.TopEnd)
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(14.dp)
        ) {
            ComicPressBox(
                onClick = { focusRecordingMode = false },
                shadowOffset = 2.dp,
                modifier = Modifier.requiredSize(36.dp)
            ) {
                Icon(
                    imageVector = MarkFlowIcons.Visibility,
                    contentDescription = "显示工具栏",
                    tint = tokens.inkPrimary,
                    modifier = Modifier.size(18.dp)
                )
            }
        }

        AnimatedVisibility(
            visible = !focusRecordingMode && !showAppearanceScreen,
            enter = fadeIn() + slideInVertically { it / 2 },
            exit = fadeOut() + slideOutVertically { it / 2 },
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(horizontal = 12.dp, vertical = 12.dp)
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                BrushInspectorSheet(
                    visible = inspectorExpanded,
                    state = state,
                    onSelectColor = { viewModel.controller.selectColor(it) },
                    onWidthChange = { viewModel.controller.setActiveWidthDp(it) },
                    onToggleHandwritingBeautify = { enabled ->
                        val nextMode = if (enabled) HandwritingStyleMode.SMOOTH else HandwritingStyleMode.RAW
                        viewModel.controller.setHandwritingStyleMode(nextMode)
                        onUpdateAppearance(appearance.copy(handwritingBeautify = enabled, handwritingStyleMode = nextMode))
                    },
                    onSelectHandwritingStyleMode = { mode ->
                        viewModel.controller.setHandwritingStyleMode(mode)
                        onUpdateAppearance(
                            appearance.copy(
                                handwritingBeautify = mode != HandwritingStyleMode.RAW,
                                handwritingStyleMode = mode
                            )
                        )
                    },
                    onToggleHoldToSnapShape = { enabled ->
                        viewModel.controller.setHoldToSnapShape(enabled)
                        onUpdateAppearance(appearance.copy(holdToSnapShape = enabled))
                    },
                    onSelectLaserPreset = { viewModel.controller.selectLaserPreset(it) },
                    onToggleLaserGlow = { viewModel.controller.toggleLaserGlow() },
                    onSelectShapeKind = { viewModel.controller.selectShapeKind(it) },
                    onToggleShapeSnap = { viewModel.controller.toggleShapeSnap() },
                    onSelectEraserMode = { viewModel.controller.selectEraserMode(it) },
                    onToggleSpotlightShape = { viewModel.controller.toggleSpotlightShape() },
                    onDisableSpotlight = {
                        viewModel.controller.toggleSpotlightEnabled()
                        inspectorExpanded = false
                    }
                )

                FloatingDockToolbar(
                    state = state,
                    inspectorExpanded = inspectorExpanded,
                    onToggleInspector = { inspectorExpanded = !inspectorExpanded },
                    onSelectTool = { tool ->
                        viewModel.controller.selectTool(tool)
                        if (tool == ToolType.LASER ||
                            tool == ToolType.SHAPE ||
                            tool == ToolType.ERASER ||
                            tool == ToolType.SPOTLIGHT
                        ) {
                            inspectorExpanded = true
                        }
                    },
                    onApplyPreset = { viewModel.controller.applyPreset(it) },
                    onUndo = { viewModel.controller.undo() },
                    onRedo = { viewModel.controller.redo() },
                    onClearAll = {
                        viewModel.controller.clearAll()
                        scope.launch {
                            val res = snackbarHostState.showSnackbar(
                                message = "已清空画布",
                                actionLabel = "撤销",
                                duration = SnackbarDuration.Short
                            )
                            if (res == SnackbarResult.ActionPerformed) {
                                viewModel.controller.undo()
                            }
                        }
                    }
                )
            }
        }

        AnimatedVisibility(
            visible = showAppearanceScreen,
            enter = fadeIn() + slideInHorizontally { it / 4 },
            exit = fadeOut() + slideOutHorizontally { it / 4 },
            modifier = Modifier.fillMaxSize()
        ) {
            AppearanceScreen(
                appearance = appearance,
                annotationState = state,
                aiStatus = aiStatus,
                onUpdateAppearance = onUpdateAppearance,
                onSelectLaserPreset = { viewModel.controller.selectLaserPreset(it) },
                onToggleLaserGlow = { viewModel.controller.toggleLaserGlow() },
                onToggleShapeSnap = { viewModel.controller.toggleShapeSnap() },
                onSelectEraserMode = { viewModel.controller.selectEraserMode(it) },
                onSelectBackground = { viewModel.controller.selectBackground(it) },
                onStartTraining = { viewModel.startTraining(appearance.kaiBlendAlpha) },
                onStopTraining = { viewModel.stopTraining() },
                onRollbackModel = { viewModel.rollbackModel() },
                onMarkLastGood = { viewModel.markLastClusterGood() },
                onSwitchInferenceBackend = { backend ->
                    viewModel.switchInferenceBackend(backend)
                    onUpdateAppearance(appearance.copy(inferenceBackend = backend))
                },
                onExportSamples = {
                    val intent = viewModel.exportHandwritingSamplesIntent()
                    if (intent != null) {
                        context.startActivity(android.content.Intent.createChooser(intent, "导出手写轨迹 JSONL"))
                    } else {
                        scope.launch {
                            snackbarHostState.showSnackbar("暂无可导出的本地样本", duration = SnackbarDuration.Short)
                        }
                    }
                },
                onClearSamples = { viewModel.clearHandwritingSamples() },
                onBack = { showAppearanceScreen = false }
            )
        }

        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(top = 60.dp)
        )
    }

    if (showBackgroundSheet) {
        CanvasBackgroundPicker(
            currentBackground = state.background,
            hasImportedImage = backdropBitmap != null,
            onSelectBackground = { viewModel.controller.selectBackground(it) },
            onPickImage = onPickBackdropImage,
            onDismiss = { showBackgroundSheet = false }
        )
    }

    if (showOverlayPermissionDialog) {
        AlertDialog(
            onDismissRequest = onDismissOverlayPermissionDialog,
            containerColor = tokens.panelSurface,
            titleContentColor = tokens.inkPrimary,
            textContentColor = tokens.inkSecondary,
            shape = RoundedCornerShape(if (tokens.isManga) 4.dp else 24.dp),
            title = {
                Text(
                    text = "开启全局悬浮批注权限",
                    fontWeight = FontWeight.Black,
                    fontSize = 18.sp
                )
            },
            text = {
                Text(
                    text = "为了能在浏览器、PPT、电子书或录屏时直接在任意页面上方画线与使用激光轨迹，请授予 MarkFlow「显示在其他应用上层」权限。",
                    fontSize = 14.sp,
                    lineHeight = 20.sp
                )
            },
            confirmButton = {
                ComicPressBox(
                    onClick = onConfirmOverlayPermissionSettings,
                    shadowOffset = 2.dp,
                    backgroundColor = tokens.accent
                ) {
                    Text(
                        text = "前往授权",
                        color = tokens.onAccent,
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = onDismissOverlayPermissionDialog) {
                    Text("稍后再说", color = tokens.inkSecondary)
                }
            }
        )
    }
}

@Composable
private fun TopIconActionButton(
    icon: ImageVector,
    contentDescription: String,
    highlighted: Boolean = false,
    busy: Boolean = false,
    onClick: () -> Unit
) {
    val tokens = LocalMarkFlowTokens.current
    val bgColor = if (highlighted) tokens.accent else tokens.panelSurface
    val contentColor = if (highlighted) tokens.onAccent else tokens.inkPrimary

    ComicPressBox(
        onClick = onClick,
        enabled = !busy,
        shadowOffset = 3.dp,
        backgroundColor = bgColor,
        modifier = Modifier.requiredSize(36.dp)
    ) {
        if (busy) {
            CircularProgressIndicator(
                color = contentColor,
                strokeWidth = 2.dp,
                modifier = Modifier.size(15.dp)
            )
        } else {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = contentColor,
                modifier = Modifier.size(17.dp)
            )
        }
    }
}
