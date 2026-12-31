package com.markflow.app.domain.engine

import com.markflow.app.domain.handwriting.HandwritingStyleMode
import com.markflow.app.domain.handwriting.InferenceBackend
import com.markflow.app.domain.model.BrushPreset
import com.markflow.app.domain.model.CanvasBackground
import com.markflow.app.domain.model.CanvasElement
import com.markflow.app.domain.model.EraserMode
import com.markflow.app.domain.model.LaserLingerPreset
import com.markflow.app.domain.model.LaserStroke
import com.markflow.app.domain.model.ShapeElement
import com.markflow.app.domain.model.ShapeKind
import com.markflow.app.domain.model.SpotlightState
import com.markflow.app.domain.model.StrokeElement
import com.markflow.app.domain.model.StrokePoint
import com.markflow.app.domain.model.TimedPoint
import com.markflow.app.domain.model.ToolType
import com.markflow.app.domain.model.Vec2
import com.markflow.app.domain.model.ViewportTransform
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.util.concurrent.atomic.AtomicLong

data class AnnotationUiState(
    val activeTool: ToolType = ToolType.PEN,
    val activeShapeKind: ShapeKind = ShapeKind.ARROW,
    val eraserMode: EraserMode = EraserMode.STROKE,
    val selectedColorArgb: Long = 0xFFC81E2B,
    val penWidthDp: Float = 4.5f,
    val highlighterWidthDp: Float = 20f,
    val laserWidthDp: Float = 5.5f,
    val eraserRadiusDp: Float = 20f,
    val laserLingerPreset: LaserLingerPreset = LaserLingerPreset.STANDARD,
    val laserNeonGlow: Boolean = true,
    val shapeSnapEnabled: Boolean = true,
    val handwritingBeautify: Boolean = true,
    val handwritingStyleMode: HandwritingStyleMode = HandwritingStyleMode.SMOOTH,
    val kaiBlendAlpha: Float = 0.35f,
    val collectHandwritingSamples: Boolean = true,
    val inferenceBackend: InferenceBackend = InferenceBackend.CPU_XNNPACK,
    val holdToSnapShape: Boolean = true,
    val viewport: ViewportTransform = ViewportTransform(),
    val background: CanvasBackground = CanvasBackground.MANGA_GRID,
    val activePresetId: Int = 1,
    val presets: List<BrushPreset> = defaultBrushPresets(),
    val elements: List<CanvasElement> = emptyList(),
    val activeStroke: StrokeElement? = null,
    val activeShape: ShapeElement? = null,
    val laserStrokes: List<LaserStroke> = emptyList(),
    val activeLaserStroke: LaserStroke? = null,
    val eraserCursor: Vec2? = null,
    val spotlight: SpotlightState = SpotlightState(),
    val canUndo: Boolean = false,
    val canRedo: Boolean = false
) {
    val activeWidthDp: Float
        get() = when (activeTool) {
            ToolType.PEN, ToolType.SHAPE -> penWidthDp
            ToolType.HIGHLIGHTER -> highlighterWidthDp
            ToolType.LASER -> laserWidthDp
            ToolType.ERASER -> eraserRadiusDp
            ToolType.SPOTLIGHT -> penWidthDp
        }

    val hasActiveLaserTrails: Boolean
        get() = laserStrokes.isNotEmpty() || activeLaserStroke != null
}

fun defaultBrushPresets(): List<BrushPreset> = listOf(
    BrushPreset(
        id = 1,
        name = "重点红笔",
        tool = ToolType.PEN,
        colorArgb = 0xFFC81E2B,
        widthDp = 4.5f
    ),
    BrushPreset(
        id = 2,
        name = "荧光标注",
        tool = ToolType.HIGHLIGHTER,
        colorArgb = 0xFFFACC15,
        widthDp = 22f
    ),
    BrushPreset(
        id = 3,
        name = "激光教鞭",
        tool = ToolType.LASER,
        colorArgb = 0xFFC81E2B,
        widthDp = 6f
    ),
    BrushPreset(
        id = 4,
        name = "钴蓝箭头",
        tool = ToolType.SHAPE,
        colorArgb = 0xFF1D4ED8,
        widthDp = 4.5f,
        shapeKind = ShapeKind.ARROW
    )
)

class AnnotationController {

    private val idGenerator = AtomicLong(1L)
    private val history = AnnotationHistory()
    private val liveStrokeSession = StrokeSmoother.LiveSession()
    private val _state = MutableStateFlow(AnnotationUiState())
    val state: StateFlow<AnnotationUiState> = _state.asStateFlow()

    var onPenStrokeCommitted: ((elementId: Long, points: List<StrokePoint>, densityScale: Float, timestampMs: Long) -> Unit)? = null

    private var lastSampleTimeMs: Long = 0L
    private var activeWorldDensity: Float = 2.5f
    private var eraserSessionRecordedSnapshot: Boolean = false
    private var eraserRollbackSnapshot: List<CanvasElement>? = null

    private fun nextId(): Long = idGenerator.getAndIncrement()

    fun selectTool(tool: ToolType) {
        _state.update { current ->
            val spotlight = if (tool == ToolType.SPOTLIGHT) {
                current.spotlight.copy(enabled = true)
            } else {
                current.spotlight
            }
            current.copy(
                activeTool = tool,
                activePresetId = -1,
                spotlight = spotlight,
                eraserCursor = null
            )
        }
    }

    fun selectShapeKind(kind: ShapeKind) {
        _state.update {
            it.copy(
                activeTool = ToolType.SHAPE,
                activeShapeKind = kind,
                activePresetId = -1
            )
        }
    }

    fun selectEraserMode(mode: EraserMode) {
        _state.update { it.copy(eraserMode = mode, activeTool = ToolType.ERASER) }
    }

    fun selectColor(colorArgb: Long) {
        _state.update { it.copy(selectedColorArgb = colorArgb, activePresetId = -1) }
    }

    fun setActiveWidthDp(widthDp: Float) {
        _state.update { current ->
            when (current.activeTool) {
                ToolType.PEN, ToolType.SHAPE -> current.copy(penWidthDp = widthDp.coerceIn(1.5f, 24f), activePresetId = -1)
                ToolType.HIGHLIGHTER -> current.copy(highlighterWidthDp = widthDp.coerceIn(10f, 44f), activePresetId = -1)
                ToolType.LASER -> current.copy(laserWidthDp = widthDp.coerceIn(2.5f, 22f), activePresetId = -1)
                ToolType.ERASER -> current.copy(eraserRadiusDp = widthDp.coerceIn(8f, 48f), activePresetId = -1)
                ToolType.SPOTLIGHT -> current.copy(
                    spotlight = current.spotlight.copy(radiusPx = (widthDp * 16f).coerceIn(100f, 540f))
                )
            }
        }
    }

    fun selectLaserPreset(preset: LaserLingerPreset) {
        _state.update { it.copy(laserLingerPreset = preset) }
    }

    fun toggleLaserGlow() {
        _state.update { it.copy(laserNeonGlow = !it.laserNeonGlow) }
    }

    fun toggleShapeSnap() {
        _state.update { it.copy(shapeSnapEnabled = !it.shapeSnapEnabled) }
    }

    fun setHandwritingBeautify(enabled: Boolean) {
        val nextMode = if (enabled) {
            if (_state.value.handwritingStyleMode == HandwritingStyleMode.AI_HYBRID) {
                HandwritingStyleMode.AI_HYBRID
            } else {
                HandwritingStyleMode.SMOOTH
            }
        } else {
            HandwritingStyleMode.RAW
        }
        _state.update {
            it.copy(
                handwritingBeautify = enabled,
                handwritingStyleMode = nextMode
            )
        }
    }

    fun setHandwritingStyleMode(mode: HandwritingStyleMode) {
        _state.update {
            it.copy(
                handwritingStyleMode = mode,
                handwritingBeautify = mode != HandwritingStyleMode.RAW
            )
        }
    }

    fun setKaiBlendAlpha(alpha: Float) {
        _state.update { it.copy(kaiBlendAlpha = alpha.coerceIn(0f, 1f)) }
    }

    fun setCollectHandwritingSamples(enabled: Boolean) {
        _state.update { it.copy(collectHandwritingSamples = enabled) }
    }

    fun setInferenceBackend(backend: InferenceBackend) {
        _state.update { it.copy(inferenceBackend = backend) }
    }

    fun applyAiStrokeReplacements(replacements: Map<Long, List<StrokePoint>>) {
        if (replacements.isEmpty()) return
        _state.update { current ->
            val anyHit = current.elements.any { el ->
                el is StrokeElement && replacements.containsKey(el.id) && (replacements[el.id]?.size ?: 0) >= 2
            }
            if (!anyHit) return@update current
            history.recordBeforeMutation(current.elements)
            val updated = current.elements.map { el ->
                if (el is StrokeElement) {
                    val refined = replacements[el.id]
                    if (refined != null && refined.size >= 2) {
                        el.copy(points = refined)
                    } else {
                        el
                    }
                } else {
                    el
                }
            }
            current.copy(
                elements = updated,
                canUndo = history.canUndo,
                canRedo = history.canRedo
            )
        }
    }

    fun setHoldToSnapShape(enabled: Boolean) {
        _state.update { it.copy(holdToSnapShape = enabled) }
    }

    fun transformViewport(centroid: Vec2, panDelta: Vec2, zoomFactor: Float) {
        _state.update { current ->
            current.copy(
                viewport = ViewportMath.applyPinchZoomAndPan(
                    current = current.viewport,
                    centroid = centroid,
                    panDelta = panDelta,
                    zoomFactor = zoomFactor
                )
            )
        }
    }

    fun resetViewport() {
        _state.update { it.copy(viewport = ViewportTransform()) }
    }

    fun trySnapActivePenToShape(): Boolean {
        val current = _state.value
        if (current.activeTool != ToolType.PEN || !current.holdToSnapShape) return false
        val active = current.activeStroke ?: return false
        val recognized = ShapeGeometry.tryRecognizeShape(active.points) ?: return false
        val snappedShape = ShapeElement(
            id = active.id,
            kind = recognized.kind,
            start = recognized.start,
            end = recognized.end,
            colorArgb = active.colorArgb,
            widthPx = active.widthPx
        )
        _state.update {
            it.copy(
                activeStroke = null,
                activeShape = snappedShape
            )
        }
        return true
    }

    fun selectBackground(background: CanvasBackground) {
        _state.update { current ->
            val adjustedColor = if (
                background == CanvasBackground.CHALKBOARD &&
                current.selectedColorArgb == 0xFF131826
            ) {
                0xFFFFFFFF
            } else if (
                background != CanvasBackground.CHALKBOARD &&
                current.selectedColorArgb == 0xFFFFFFFF
            ) {
                0xFF131826
            } else {
                current.selectedColorArgb
            }
            current.copy(background = background, selectedColorArgb = adjustedColor)
        }
    }

    fun applyPreset(presetId: Int) {
        _state.update { current ->
            val preset = current.presets.find { it.id == presetId } ?: return@update current
            when (preset.tool) {
                ToolType.PEN -> current.copy(
                    activeTool = ToolType.PEN,
                    selectedColorArgb = preset.colorArgb,
                    penWidthDp = preset.widthDp,
                    activePresetId = preset.id
                )
                ToolType.HIGHLIGHTER -> current.copy(
                    activeTool = ToolType.HIGHLIGHTER,
                    selectedColorArgb = preset.colorArgb,
                    highlighterWidthDp = preset.widthDp,
                    activePresetId = preset.id
                )
                ToolType.LASER -> current.copy(
                    activeTool = ToolType.LASER,
                    selectedColorArgb = preset.colorArgb,
                    laserWidthDp = preset.widthDp,
                    activePresetId = preset.id
                )
                ToolType.SHAPE -> current.copy(
                    activeTool = ToolType.SHAPE,
                    activeShapeKind = preset.shapeKind,
                    selectedColorArgb = preset.colorArgb,
                    penWidthDp = preset.widthDp,
                    activePresetId = preset.id
                )
                else -> current.copy(activeTool = preset.tool, activePresetId = preset.id)
            }
        }
    }

    fun toggleSpotlightEnabled(defaultCenter: Vec2? = null) {
        _state.update { current ->
            val nextEnabled = !current.spotlight.enabled
            current.copy(
                spotlight = current.spotlight.copy(
                    enabled = nextEnabled,
                    center = current.spotlight.center ?: defaultCenter
                ),
                activeTool = if (!nextEnabled && current.activeTool == ToolType.SPOTLIGHT) {
                    ToolType.PEN
                } else {
                    current.activeTool
                }
            )
        }
    }

    fun toggleSpotlightShape() {
        _state.update { current ->
            current.copy(
                spotlight = current.spotlight.copy(isRect = !current.spotlight.isRect)
            )
        }
    }

    fun moveSpotlightCenter(center: Vec2) {
        _state.update { current ->
            current.copy(
                spotlight = current.spotlight.copy(center = center)
            )
        }
    }

    fun scaleSpotlightRadius(scaleFactor: Float) {
        _state.update { current ->
            val nextRadius = (current.spotlight.radiusPx * scaleFactor).coerceIn(90f, 680f)
            current.copy(
                spotlight = current.spotlight.copy(radiusPx = nextRadius)
            )
        }
    }

    fun onPointerDown(
        pos: Vec2,
        density: Float,
        nowNanos: Long,
        touchTimeMs: Long = nowNanos / 1_000_000L,
        pressure: Float? = null
    ) {
        val current = _state.value
        lastSampleTimeMs = touchTimeMs
        activeWorldDensity = density.coerceAtLeast(0.4f)
        when (current.activeTool) {
            ToolType.PEN, ToolType.HIGHLIGHTER -> {
                val isHighlighter = current.activeTool == ToolType.HIGHLIGHTER
                val widthPx = current.activeWidthDp * density
                val initialPoints = liveStrokeSession.appendSample(
                    current = emptyList(),
                    rawPos = pos,
                    timestampMs = touchTimeMs,
                    densityScale = activeWorldDensity,
                    adaptiveWidth = !isHighlighter,
                    stabilizePosition = !isHighlighter && current.handwritingBeautify,
                    pressure = if (!isHighlighter) pressure else null
                )
                val stroke = StrokeElement(
                    id = nextId(),
                    points = initialPoints,
                    colorArgb = current.selectedColorArgb,
                    widthPx = widthPx,
                    isHighlighter = isHighlighter
                )
                _state.update { it.copy(activeStroke = stroke) }
            }
            ToolType.LASER -> {
                val widthPx = current.laserWidthDp * density
                val laser = LaserStroke(
                    id = nextId(),
                    points = listOf(TimedPoint(pos, nowNanos)),
                    colorArgb = current.selectedColorArgb,
                    widthPx = widthPx,
                    lingerMs = current.laserLingerPreset.lingerMs,
                    fadeMs = current.laserLingerPreset.fadeMs
                )
                _state.update { it.copy(activeLaserStroke = laser) }
            }
            ToolType.SHAPE -> {
                val widthPx = current.penWidthDp * density
                val shape = ShapeElement(
                    id = nextId(),
                    kind = current.activeShapeKind,
                    start = pos,
                    end = pos,
                    colorArgb = current.selectedColorArgb,
                    widthPx = widthPx
                )
                _state.update { it.copy(activeShape = shape) }
            }
            ToolType.ERASER -> {
                eraserSessionRecordedSnapshot = false
                applyEraserAt(pos, density)
            }
            ToolType.SPOTLIGHT -> {
                _state.update {
                    it.copy(spotlight = it.spotlight.copy(enabled = true, center = pos))
                }
            }
        }
    }

    fun onPointerMove(
        pos: Vec2,
        density: Float,
        nowNanos: Long,
        touchTimeMs: Long = nowNanos / 1_000_000L,
        pressure: Float? = null
    ) {
        val current = _state.value
        activeWorldDensity = density.coerceAtLeast(0.4f)

        when (current.activeTool) {
            ToolType.PEN, ToolType.HIGHLIGHTER -> {
                val active = current.activeStroke ?: return
                val updatedPoints = liveStrokeSession.appendSample(
                    current = active.points,
                    rawPos = pos,
                    timestampMs = touchTimeMs,
                    densityScale = activeWorldDensity,
                    adaptiveWidth = !active.isHighlighter,
                    stabilizePosition = !active.isHighlighter && current.handwritingBeautify,
                    pressure = if (!active.isHighlighter) pressure else null
                )
                if (updatedPoints !== active.points) {
                    lastSampleTimeMs = touchTimeMs
                    _state.update { it.copy(activeStroke = active.copy(points = updatedPoints)) }
                }
            }
            ToolType.LASER -> {
                val active = current.activeLaserStroke
                if (active == null) {
                    val widthPx = current.laserWidthDp * density
                    val restarted = LaserStroke(
                        id = nextId(),
                        points = listOf(TimedPoint(pos, nowNanos)),
                        colorArgb = current.selectedColorArgb,
                        widthPx = widthPx,
                        lingerMs = current.laserLingerPreset.lingerMs,
                        fadeMs = current.laserLingerPreset.fadeMs
                    )
                    _state.update { it.copy(activeLaserStroke = restarted) }
                    return
                }
                val updatedPoints = LaserTrailEngine.appendTimedPoint(
                    points = active.points,
                    pos = pos,
                    timestampNanos = nowNanos
                )
                if (updatedPoints !== active.points) {
                    _state.update { it.copy(activeLaserStroke = active.copy(points = updatedPoints)) }
                }
            }
            ToolType.SHAPE -> {
                val active = current.activeShape ?: return
                val snappedEnd = ShapeGeometry.snapEndpoint(
                    kind = active.kind,
                    start = active.start,
                    rawEnd = pos,
                    snapEnabled = current.shapeSnapEnabled
                )
                _state.update { it.copy(activeShape = active.copy(end = snappedEnd)) }
            }
            ToolType.ERASER -> {
                applyEraserAt(pos, density)
            }
            ToolType.SPOTLIGHT -> {
                _state.update {
                    it.copy(spotlight = it.spotlight.copy(center = pos))
                }
            }
        }
    }

    fun onPointerUp(
        pos: Vec2,
        density: Float,
        nowNanos: Long,
        touchTimeMs: Long = nowNanos / 1_000_000L,
        pressure: Float? = null
    ) {
        val current = _state.value
        activeWorldDensity = density.coerceAtLeast(0.4f)
        when (current.activeTool) {
            ToolType.PEN, ToolType.HIGHLIGHTER -> {
                val snappedShape = current.activeShape
                if (snappedShape != null && current.activeTool == ToolType.PEN) {
                    liveStrokeSession.clear()
                    history.recordBeforeMutation(current.elements)
                    _state.update {
                        it.copy(
                            elements = it.elements + snappedShape,
                            activeShape = null,
                            activeStroke = null,
                            canUndo = history.canUndo,
                            canRedo = history.canRedo
                        )
                    }
                    return
                }
                val active = current.activeStroke ?: return
                val tailUpdated = liveStrokeSession.appendSample(
                    current = active.points,
                    rawPos = pos,
                    timestampMs = touchTimeMs,
                    densityScale = activeWorldDensity,
                    adaptiveWidth = !active.isHighlighter,
                    stabilizePosition = !active.isHighlighter && current.handwritingBeautify,
                    pressure = if (!active.isHighlighter) pressure else null
                )
                liveStrokeSession.clear()
                val rawPoints = if (tailUpdated.size == 1) {
                    tailUpdated + StrokePoint(Vec2(pos.x + 0.5f, pos.y + 0.5f), 1f)
                } else {
                    tailUpdated
                }
                val finalPoints = if (!active.isHighlighter && current.handwritingBeautify) {
                    HandwritingOptimizer.optimize(rawPoints, densityScale = activeWorldDensity)
                } else {
                    rawPoints
                }
                val committed = active.copy(points = finalPoints)
                history.recordBeforeMutation(current.elements)
                _state.update {
                    it.copy(
                        elements = it.elements + committed,
                        activeStroke = null,
                        canUndo = history.canUndo,
                        canRedo = history.canRedo
                    )
                }
                if (!committed.isHighlighter) {
                    onPenStrokeCommitted?.invoke(committed.id, committed.points, activeWorldDensity, touchTimeMs)
                }
            }
            ToolType.LASER -> {
                val active = current.activeLaserStroke ?: return
                val finalPoints = if (active.points.size == 1) {
                    active.points + TimedPoint(Vec2(pos.x + 0.5f, pos.y + 0.5f), nowNanos)
                } else {
                    active.points
                }
                val finished = active.copy(points = finalPoints)
                _state.update {
                    it.copy(
                        laserStrokes = it.laserStrokes + finished,
                        activeLaserStroke = null
                    )
                }
            }
            ToolType.SHAPE -> {
                val active = current.activeShape ?: return
                val dist = EraserEngine.distance(active.start, active.end)
                if (dist >= 6f) {
                    history.recordBeforeMutation(current.elements)
                    _state.update {
                        it.copy(
                            elements = it.elements + active,
                            activeShape = null,
                            canUndo = history.canUndo,
                            canRedo = history.canRedo
                        )
                    }
                } else {
                    _state.update { it.copy(activeShape = null) }
                }
            }
            ToolType.ERASER -> {
                applyEraserAt(pos, density)
                eraserSessionRecordedSnapshot = false
                eraserRollbackSnapshot = null
                _state.update { it.copy(eraserCursor = null) }
            }
            ToolType.SPOTLIGHT -> Unit
        }
    }

    fun onPointerCancel() {
        liveStrokeSession.clear()
        val rollback = eraserRollbackSnapshot
        val hadEraserHistory = eraserSessionRecordedSnapshot
        eraserSessionRecordedSnapshot = false
        eraserRollbackSnapshot = null
        _state.update { current ->
            if (hadEraserHistory && rollback != null) {
                history.discardLastUndo()
                current.copy(
                    elements = rollback,
                    activeStroke = null,
                    activeShape = null,
                    activeLaserStroke = null,
                    eraserCursor = null,
                    canUndo = history.canUndo,
                    canRedo = history.canRedo
                )
            } else {
                current.copy(
                    activeStroke = null,
                    activeShape = null,
                    activeLaserStroke = null,
                    eraserCursor = null
                )
            }
        }
    }

    fun tickLaserTrails(nowNanos: Long) {
        _state.update { current ->
            if (current.laserStrokes.isEmpty() && current.activeLaserStroke == null) {
                return@update current
            }
            val prunedList = LaserTrailEngine.pruneExpired(current.laserStrokes, nowNanos)
            val prunedActive = current.activeLaserStroke?.let { active ->
                LaserTrailEngine.pruneExpired(listOf(active), nowNanos).firstOrNull()
            }
            if (prunedList === current.laserStrokes && prunedActive === current.activeLaserStroke) {
                current
            } else {
                current.copy(
                    laserStrokes = prunedList,
                    activeLaserStroke = prunedActive
                )
            }
        }
    }

    fun undo() {
        _state.update { current ->
            val previous = history.undo(current.elements) ?: return@update current
            current.copy(
                elements = previous,
                canUndo = history.canUndo,
                canRedo = history.canRedo
            )
        }
    }

    fun redo() {
        _state.update { current ->
            val next = history.redo(current.elements) ?: return@update current
            current.copy(
                elements = next,
                canUndo = history.canUndo,
                canRedo = history.canRedo
            )
        }
    }

    fun clearAll() {
        _state.update { current ->
            if (current.elements.isEmpty() && current.laserStrokes.isEmpty()) {
                return@update current
            }
            if (current.elements.isNotEmpty()) {
                history.recordBeforeMutation(current.elements)
            }
            current.copy(
                elements = emptyList(),
                activeStroke = null,
                activeShape = null,
                laserStrokes = emptyList(),
                activeLaserStroke = null,
                canUndo = history.canUndo,
                canRedo = history.canRedo
            )
        }
    }

    private fun applyEraserAt(pos: Vec2, density: Float) {
        val radiusPx = _state.value.eraserRadiusDp * density
        _state.update { current ->
            val nextElements = when (current.eraserMode) {
                EraserMode.STROKE -> EraserEngine.eraseWholeElements(
                    elements = current.elements,
                    eraserCenter = pos,
                    eraserRadiusPx = radiusPx
                )
                EraserMode.PARTIAL -> EraserEngine.erasePartially(
                    elements = current.elements,
                    eraserCenter = pos,
                    eraserRadiusPx = radiusPx,
                    nextIdProvider = ::nextId
                )
            }
            val changed = nextElements != current.elements
            if (changed && !eraserSessionRecordedSnapshot) {
                eraserRollbackSnapshot = current.elements
                history.recordBeforeMutation(current.elements)
                eraserSessionRecordedSnapshot = true
            }
            current.copy(
                elements = nextElements,
                eraserCursor = pos,
                canUndo = history.canUndo,
                canRedo = history.canRedo
            )
        }
    }
}
