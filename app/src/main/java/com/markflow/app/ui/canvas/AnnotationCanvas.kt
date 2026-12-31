package com.markflow.app.ui.canvas

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.toSize
import com.markflow.app.domain.engine.AnnotationController
import com.markflow.app.domain.engine.AnnotationUiState
import com.markflow.app.domain.engine.InkPathGeometry
import com.markflow.app.domain.engine.LaserTrailEngine
import com.markflow.app.domain.engine.ShapeGeometry
import com.markflow.app.domain.engine.ViewportMath
import com.markflow.app.domain.model.CanvasBackground
import com.markflow.app.domain.model.CanvasElement
import com.markflow.app.domain.model.LaserStroke
import com.markflow.app.domain.model.ShapeElement
import com.markflow.app.domain.model.ShapeKind
import com.markflow.app.domain.model.StrokeElement
import com.markflow.app.domain.model.StrokePoint
import com.markflow.app.domain.model.ToolType
import com.markflow.app.domain.model.Vec2
import com.markflow.app.domain.model.ViewportTransform
import com.markflow.app.ui.theme.MarkFlowColors
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.IdentityHashMap
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun AnnotationCanvas(
    state: AnnotationUiState,
    controller: AnnotationController,
    backdropBitmap: ImageBitmap?,
    transparentBackground: Boolean,
    interactive: Boolean,
    onCanvasSizeChanged: (Size) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val density = LocalDensity.current.density
    val haptics = LocalHapticFeedback.current
    val gestureScope = rememberCoroutineScope()
    var frameClockNanos by remember { mutableLongStateOf(System.nanoTime()) }

    LaunchedEffect(state.hasActiveLaserTrails) {
        if (!state.hasActiveLaserTrails) return@LaunchedEffect
        while (isActive) {
            withFrameNanos {
                val now = System.nanoTime()
                frameClockNanos = now
                controller.tickLaserTrails(now)
            }
        }
    }

    val gestureModifier = if (interactive) {
        Modifier.pointerInput(state.activeTool, density) {
            awaitEachGesture {
                if (state.activeTool == ToolType.SPOTLIGHT) {
                    val firstDown = awaitFirstDown(requireUnconsumed = false)
                    firstDown.consume()
                    val currentCenter = state.spotlight.center ?: Vec2(
                        size.width * 0.5f,
                        size.height * 0.45f
                    )
                    controller.moveSpotlightCenter(currentCenter)
                    do {
                        val event = awaitPointerEvent()
                        val zoom = event.calculateZoom()
                        val pan = event.calculatePan()
                        val pressedCount = event.changes.count { it.pressed }
                        if (pressedCount >= 2 && abs(zoom - 1f) > 0.005f) {
                            controller.scaleSpotlightRadius(zoom)
                            val centroid = event.calculateCentroid(useCurrent = true)
                            if (centroid != Offset.Unspecified) {
                                controller.moveSpotlightCenter(Vec2(centroid.x, centroid.y))
                            }
                        } else if (pan != Offset.Zero) {
                            val latest = controller.state.value.spotlight.center ?: currentCenter
                            controller.moveSpotlightCenter(
                                Vec2(
                                    x = (latest.x + pan.x).coerceIn(0f, size.width.toFloat()),
                                    y = (latest.y + pan.y).coerceIn(0f, size.height.toFloat())
                                )
                            )
                        }
                        event.changes.forEach { it.consume() }
                    } while (event.changes.any { it.pressed })
                } else {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val primaryId = down.id
                    val downTimeMs = System.currentTimeMillis()
                    val pointerDownPositions = HashMap<PointerId, Offset>(4).apply {
                        put(primaryId, down.position)
                    }
                    var maxPointers = 1
                    var isMultiTouchMode = false
                    var maxFingerTravelPx = 0f
                    var lastMovePos = down.position
                    var holdSnapFired = false
                    var holdSnapJob: Job? = null
                    var completed = false

                    fun currentViewport(): ViewportTransform = controller.state.value.viewport
                    fun toWorld(screen: Offset): Vec2 =
                        ViewportMath.screenToWorld(Vec2(screen.x, screen.y), currentViewport())
                    fun worldDensity(): Float = density / currentViewport().zoom

                    fun scheduleHoldSnapIfEligible() {
                        holdSnapJob?.cancel()
                        val cur = controller.state.value
                        if (cur.activeTool != ToolType.PEN || !cur.holdToSnapShape || isMultiTouchMode) return
                        holdSnapJob = gestureScope.launch {
                            delay(450L)
                            if (!isMultiTouchMode && controller.trySnapActivePenToShape()) {
                                holdSnapFired = true
                                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            }
                        }
                    }

                    try {
                        down.consume()
                        controller.onPointerDown(
                            pos = toWorld(down.position),
                            density = worldDensity(),
                            nowNanos = System.nanoTime(),
                            touchTimeMs = down.uptimeMillis,
                            pressure = stylusPressureOrNull(down)
                        )
                        scheduleHoldSnapIfEligible()

                        while (true) {
                            val event = awaitPointerEvent()
                            for (c in event.changes) {
                                if (c.pressed && !pointerDownPositions.containsKey(c.id)) {
                                    pointerDownPositions[c.id] = c.position
                                }
                                pointerDownPositions[c.id]?.let { origin ->
                                    val travel = hypot(
                                        (c.position.x - origin.x).toDouble(),
                                        (c.position.y - origin.y).toDouble()
                                    ).toFloat()
                                    maxFingerTravelPx = max(maxFingerTravelPx, travel)
                                }
                            }

                            val pressedChanges = event.changes.filter { it.pressed }
                            val pressedCount = pressedChanges.size
                            maxPointers = max(maxPointers, pressedCount)

                            if (pressedCount >= 2) {
                                if (!isMultiTouchMode) {
                                    isMultiTouchMode = true
                                    holdSnapJob?.cancel()
                                    controller.onPointerCancel()
                                }
                                val shared = pressedChanges.filter { it.previousPressed }
                                if (shared.size >= 2) {
                                    var prevCx = 0f
                                    var prevCy = 0f
                                    var currCx = 0f
                                    var currCy = 0f
                                    for (c in shared) {
                                        prevCx += c.previousPosition.x
                                        prevCy += c.previousPosition.y
                                        currCx += c.position.x
                                        currCy += c.position.y
                                    }
                                    val inv = 1f / shared.size
                                    prevCx *= inv
                                    prevCy *= inv
                                    currCx *= inv
                                    currCy *= inv

                                    var prevDistSum = 0f
                                    var currDistSum = 0f
                                    for (c in shared) {
                                        prevDistSum += hypot(
                                            (c.previousPosition.x - prevCx).toDouble(),
                                            (c.previousPosition.y - prevCy).toDouble()
                                        ).toFloat()
                                        currDistSum += hypot(
                                            (c.position.x - currCx).toDouble(),
                                            (c.position.y - currCy).toDouble()
                                        ).toFloat()
                                    }
                                    val zoomFactor = if (prevDistSum > 14f) {
                                        (currDistSum / prevDistSum).coerceIn(0.6f, 1.6f)
                                    } else {
                                        1f
                                    }
                                    val panX = currCx - prevCx
                                    val panY = currCy - prevCy
                                    if (abs(panX) > 0.1f || abs(panY) > 0.1f || abs(zoomFactor - 1f) > 0.002f) {
                                        controller.transformViewport(
                                            centroid = Vec2(currCx, currCy),
                                            panDelta = Vec2(panX, panY),
                                            zoomFactor = zoomFactor
                                        )
                                    }
                                }
                                event.changes.forEach { it.consume() }
                                continue
                            }

                            if (isMultiTouchMode) {
                                event.changes.forEach { it.consume() }
                                if (pressedCount == 0) {
                                    val elapsedMs = System.currentTimeMillis() - downTimeMs
                                    if (elapsedMs < 320L && maxFingerTravelPx < 18f * density) {
                                        when (maxPointers) {
                                            2 -> {
                                                controller.undo()
                                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            }
                                            3 -> {
                                                controller.redo()
                                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            }
                                        }
                                    }
                                    completed = true
                                    break
                                }
                                continue
                            }

                            val change = event.changes.firstOrNull { it.id == primaryId }
                                ?: event.changes.firstOrNull()
                                ?: break

                            if (!change.pressed) {
                                holdSnapJob?.cancel()
                                change.consume()
                                if (!holdSnapFired) {
                                    val stylusPressure = stylusPressureOrNull(change)
                                    for (hist in change.historical) {
                                        controller.onPointerMove(
                                            pos = toWorld(hist.position),
                                            density = worldDensity(),
                                            nowNanos = System.nanoTime(),
                                            touchTimeMs = hist.uptimeMillis,
                                            pressure = stylusPressure
                                        )
                                    }
                                }
                                controller.onPointerUp(
                                    pos = toWorld(change.position),
                                    density = worldDensity(),
                                    nowNanos = System.nanoTime(),
                                    touchTimeMs = change.uptimeMillis,
                                    pressure = stylusPressureOrNull(change)
                                )
                                completed = true
                                break
                            }

                            change.consume()
                            val stepDist = hypot(
                                (change.position.x - lastMovePos.x).toDouble(),
                                (change.position.y - lastMovePos.y).toDouble()
                            ).toFloat()
                            if (stepDist > max(5f, 3.5f * density) && !holdSnapFired) {
                                lastMovePos = change.position
                                scheduleHoldSnapIfEligible()
                            }
                            if (!holdSnapFired) {
                                val stylusPressure = stylusPressureOrNull(change)
                                for (hist in change.historical) {
                                    controller.onPointerMove(
                                        pos = toWorld(hist.position),
                                        density = worldDensity(),
                                        nowNanos = System.nanoTime(),
                                        touchTimeMs = hist.uptimeMillis,
                                        pressure = stylusPressure
                                    )
                                }
                                controller.onPointerMove(
                                    pos = toWorld(change.position),
                                    density = worldDensity(),
                                    nowNanos = System.nanoTime(),
                                    touchTimeMs = change.uptimeMillis,
                                    pressure = stylusPressure
                                )
                            }
                        }
                    } finally {
                        holdSnapJob?.cancel()
                        if (!completed) {
                            controller.onPointerCancel()
                        }
                    }
                }
            }
        }
    } else {
        Modifier
    }

    val reusableLayerPaint = remember { Paint() }
    val reusableLaserPath = remember { Path() }
    val reusableSlicePath = remember { Path() }
    val reusablePathMeasure = remember { androidx.compose.ui.graphics.PathMeasure() }
    val reusableActiveStrokePath = remember { Path() }
    val strokePathCache = remember { IdentityHashMap<StrokeElement, Path>() }

    Box(
        modifier = modifier
            .fillMaxSize()
            .onSizeChanged { onCanvasSizeChanged(it.toSize()) }
            .then(gestureModifier)
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val viewport = state.viewport
            if (!transparentBackground) {
                drawRect(color = studioBackgroundColor(state.background))
                if (state.background == CanvasBackground.MANGA_GRID) {
                    drawMangaSpeedLines()
                }
            }

            withTransform({
                translate(left = viewport.pan.x, top = viewport.pan.y)
                scale(scaleX = viewport.zoom, scaleY = viewport.zoom, pivot = Offset.Zero)
            }) {
                if (!transparentBackground) {
                    drawStudioPatternAndBackdrop(
                        background = state.background,
                        backdropBitmap = backdropBitmap,
                        viewport = viewport
                    )
                }

                if (strokePathCache.size > 256) {
                    val liveRefs = IdentityHashMap<StrokeElement, Boolean>(state.elements.size)
                    for (el in state.elements) {
                        if (el is StrokeElement) liveRefs[el] = true
                    }
                    strokePathCache.keys.removeAll { !liveRefs.containsKey(it) }
                }

                for (element in state.elements) {
                    if (element is StrokeElement) {
                        val cached = strokePathCache[element] ?: buildStrokePath(element, Path()).also {
                            strokePathCache[element] = it
                        }
                        drawStrokeElement(element, cachedPath = cached)
                    } else {
                        drawCanvasElement(element)
                    }
                }

                state.activeStroke?.let {
                    drawStrokeElement(it, reusablePath = reusableActiveStrokePath)
                }
                state.activeShape?.let { drawShapeElement(it) }

                val frameTick = frameClockNanos
                val nowNanos = max(frameTick, System.nanoTime())
                for (laser in state.laserStrokes) {
                    drawLaserStroke(
                        laser = laser,
                        nowNanos = nowNanos,
                        neonGlow = state.laserNeonGlow,
                        isActivePointer = false,
                        layerPaint = reusableLayerPaint,
                        fullPath = reusableLaserPath,
                        slicePath = reusableSlicePath,
                        pathMeasure = reusablePathMeasure
                    )
                }
                state.activeLaserStroke?.let {
                    drawLaserStroke(
                        laser = it,
                        nowNanos = nowNanos,
                        neonGlow = state.laserNeonGlow,
                        isActivePointer = true,
                        layerPaint = reusableLayerPaint,
                        fullPath = reusableLaserPath,
                        slicePath = reusableSlicePath,
                        pathMeasure = reusablePathMeasure
                    )
                }
            }

            state.eraserCursor?.let { worldCursor ->
                val screenCursor = ViewportMath.worldToScreen(worldCursor, viewport)
                val radiusPx = state.eraserRadiusDp * density
                drawCircle(
                    color = Color.White.copy(alpha = 0.72f),
                    radius = radiusPx,
                    center = Offset(screenCursor.x, screenCursor.y),
                    style = Stroke(width = 2.5.dp.toPx())
                )
                drawCircle(
                    color = MarkFlowColors.InkPrimary.copy(alpha = 0.68f),
                    radius = radiusPx,
                    center = Offset(screenCursor.x, screenCursor.y),
                    style = Stroke(width = 1.2.dp.toPx())
                )
            }
        }

        if (state.spotlight.enabled) {
            SpotlightOverlay(
                spotlight = state.spotlight,
                modifier = Modifier.fillMaxSize()
            )
        }
    }
}

fun studioBackgroundColor(background: CanvasBackground): Color = when (background) {
    CanvasBackground.MANGA_GRID -> MarkFlowColors.CanvasMangaPaper
    CanvasBackground.PURE_WHITE,
    CanvasBackground.DOT_GRID,
    CanvasBackground.SQUARE_GRID -> MarkFlowColors.CanvasPureWhite
    CanvasBackground.WARM_IVORY -> MarkFlowColors.CanvasWarmIvory
    CanvasBackground.CHALKBOARD -> MarkFlowColors.CanvasChalkboard
    CanvasBackground.IMAGE_BACKDROP -> Color(0xFF0E131D)
}

fun DrawScope.drawStudioBackground(
    background: CanvasBackground,
    backdropBitmap: ImageBitmap?
) {
    drawRect(color = studioBackgroundColor(background))
    if (background == CanvasBackground.MANGA_GRID) {
        drawMangaSpeedLines()
    }
    drawStudioPatternAndBackdrop(background, backdropBitmap, ViewportTransform())
}

private fun DrawScope.drawMangaSpeedLines() {
    val origin = Offset(size.width * 0.90f, size.height * 0.03f)
    val rayCount = 22
    val maxR = size.minDimension * 0.38f
    val minR = size.minDimension * 0.06f
    for (i in 0 until rayCount) {
        val deg = 115.0 + (i.toDouble() / (rayCount - 1)) * 125.0
        val rad = Math.toRadians(deg)
        drawLine(
            color = MarkFlowColors.CanvasMangaSpeedLine.copy(alpha = 0.55f),
            start = Offset(
                origin.x + (minR * kotlin.math.cos(rad)).toFloat(),
                origin.y + (minR * kotlin.math.sin(rad)).toFloat()
            ),
            end = Offset(
                origin.x + (maxR * kotlin.math.cos(rad)).toFloat(),
                origin.y + (maxR * kotlin.math.sin(rad)).toFloat()
            ),
            strokeWidth = 0.9.dp.toPx()
        )
    }
}

fun DrawScope.drawStudioPatternAndBackdrop(
    background: CanvasBackground,
    backdropBitmap: ImageBitmap?,
    viewport: ViewportTransform
) {
    val worldLeft = -viewport.pan.x / viewport.zoom
    val worldTop = -viewport.pan.y / viewport.zoom
    val worldRight = worldLeft + size.width / viewport.zoom
    val worldBottom = worldTop + size.height / viewport.zoom

    when (background) {
        CanvasBackground.MANGA_GRID -> {
            val step = 22.dp.toPx()
            val lineW = (0.85.dp.toPx() / viewport.zoom).coerceAtLeast(0.5f)
            val startX = floor(worldLeft / step) * step
            var x = startX
            while (x <= worldRight) {
                drawLine(
                    color = MarkFlowColors.CanvasMangaGrid,
                    start = Offset(x, worldTop),
                    end = Offset(x, worldBottom),
                    strokeWidth = lineW
                )
                x += step
            }
            val startY = floor(worldTop / step) * step
            var y = startY
            while (y <= worldBottom) {
                drawLine(
                    color = MarkFlowColors.CanvasMangaGrid,
                    start = Offset(worldLeft, y),
                    end = Offset(worldRight, y),
                    strokeWidth = lineW
                )
                y += step
            }
        }
        CanvasBackground.DOT_GRID -> {
            val step = 24.dp.toPx()
            val dotRadius = (1.3.dp.toPx() / viewport.zoom).coerceAtLeast(0.8f)
            val startX = floor(worldLeft / step) * step
            val startY = floor(worldTop / step) * step
            var y = startY
            while (y <= worldBottom) {
                var x = startX
                while (x <= worldRight) {
                    drawCircle(
                        color = MarkFlowColors.CanvasGridDotLight,
                        radius = dotRadius,
                        center = Offset(x, y)
                    )
                    x += step
                }
                y += step
            }
        }
        CanvasBackground.SQUARE_GRID -> {
            val step = 28.dp.toPx()
            val lineW = (0.8.dp.toPx() / viewport.zoom).coerceAtLeast(0.5f)
            val startX = floor(worldLeft / step) * step
            var x = startX
            while (x <= worldRight) {
                drawLine(
                    color = MarkFlowColors.CanvasGridLineLight,
                    start = Offset(x, worldTop),
                    end = Offset(x, worldBottom),
                    strokeWidth = lineW
                )
                x += step
            }
            val startY = floor(worldTop / step) * step
            var y = startY
            while (y <= worldBottom) {
                drawLine(
                    color = MarkFlowColors.CanvasGridLineLight,
                    start = Offset(worldLeft, y),
                    end = Offset(worldRight, y),
                    strokeWidth = lineW
                )
                y += step
            }
        }
        CanvasBackground.IMAGE_BACKDROP -> {
            backdropBitmap?.let { bmp ->
                val scale = min(
                    size.width / bmp.width.toFloat(),
                    size.height / bmp.height.toFloat()
                )
                val dstW = (bmp.width * scale).roundToInt().coerceAtLeast(1)
                val dstH = (bmp.height * scale).roundToInt().coerceAtLeast(1)
                val offsetX = ((size.width - dstW) * 0.5f).roundToInt()
                val offsetY = ((size.height - dstH) * 0.5f).roundToInt()
                drawImage(
                    image = bmp,
                    srcOffset = IntOffset.Zero,
                    srcSize = IntSize(bmp.width, bmp.height),
                    dstOffset = IntOffset(offsetX, offsetY),
                    dstSize = IntSize(dstW, dstH)
                )
            }
        }
        else -> Unit
    }
}

private fun stylusPressureOrNull(change: PointerInputChange): Float? {
    if (change.type != PointerType.Stylus) return null
    val p = change.pressure
    return if (p > 0f && p <= 1.2f) p.coerceIn(0f, 1f) else null
}

fun DrawScope.drawCanvasElement(element: CanvasElement) {
    when (element) {
        is StrokeElement -> drawStrokeElement(element)
        is ShapeElement -> drawShapeElement(element)
    }
}

fun DrawScope.drawStrokeElement(
    stroke: StrokeElement,
    cachedPath: Path? = null,
    reusablePath: Path? = null
) {
    val pts = stroke.points
    if (pts.isEmpty()) return

    val baseColor = Color(stroke.colorArgb)
    if (stroke.isHighlighter) {
        val path = cachedPath ?: buildStrokePath(stroke, reusablePath ?: Path())
        val pathBounds = path.getBounds()
        val pad = stroke.widthPx
        val bounds = Rect(
            left = pathBounds.left - pad,
            top = pathBounds.top - pad,
            right = pathBounds.right + pad,
            bottom = pathBounds.bottom + pad
        )
        drawIntoCanvas { canvas ->
            val paint = Paint().apply {
                color = baseColor.copy(alpha = 0.36f)
                isAntiAlias = true
            }
            canvas.saveLayer(bounds, paint)
            drawPath(
                path = path,
                color = baseColor,
                style = Stroke(
                    width = stroke.widthPx,
                    cap = StrokeCap.Round,
                    join = StrokeJoin.Round
                )
            )
            canvas.restore()
        }
        return
    }

    if (pts.size == 1) {
        drawCircle(
            color = baseColor,
            radius = max(0.3f, stroke.widthPx * 0.5f * pts[0].widthFactor),
            center = Offset(pts[0].pos.x, pts[0].pos.y)
        )
        return
    }

    val inkPath = cachedPath ?: buildStrokePath(stroke, reusablePath ?: Path())
    drawPath(
        path = inkPath,
        color = baseColor,
        style = Fill
    )
}

private fun buildStrokePath(
    stroke: StrokeElement,
    outPath: Path
): Path {
    outPath.reset()
    val pts = stroke.points
    if (pts.isEmpty()) return outPath

    if (stroke.isHighlighter) {
        return buildCornerAwarePolylinePath(pts, stroke.widthPx, outPath)
    }
    return buildVariableWidthInkPath(stroke, outPath)
}

private fun buildCornerAwarePolylinePath(
    points: List<StrokePoint>,
    widthPx: Float,
    outPath: Path
): Path {
    val spine = InkPathGeometry.buildSubdividedSpine(points, widthPx)
    if (spine.isEmpty()) return outPath
    outPath.moveTo(spine[0].pos.x, spine[0].pos.y)
    if (spine.size == 1) {
        outPath.lineTo(spine[0].pos.x + 0.5f, spine[0].pos.y + 0.5f)
        return outPath
    }
    for (i in 1 until spine.size) {
        outPath.lineTo(spine[i].pos.x, spine[i].pos.y)
    }
    return outPath
}

private fun buildVariableWidthInkPath(
    stroke: StrokeElement,
    outPath: Path
): Path {
    outPath.fillType = PathFillType.NonZero
    val spine = InkPathGeometry.buildSubdividedSpine(stroke.points, stroke.widthPx)
    if (spine.isEmpty()) return outPath

    val halfBase = stroke.widthPx * 0.5f
    fun radiusAt(idx: Int): Float = (halfBase * spine[idx].widthFactor).coerceAtLeast(0.15f)

    for (i in spine.indices) {
        val p = spine[i].pos
        val r = radiusAt(i)
        outPath.addOval(
            oval = Rect(p.x - r, p.y - r, p.x + r, p.y + r),
            direction = Path.Direction.Clockwise
        )
    }

    for (i in 0 until spine.lastIndex) {
        val p0 = spine[i].pos
        val p1 = spine[i + 1].pos
        val r0 = radiusAt(i)
        val r1 = radiusAt(i + 1)
        val quad = InkPathGeometry.computeBitangentQuad(p0, r0, p1, r1) ?: continue
        outPath.moveTo(quad.l0.x, quad.l0.y)
        outPath.lineTo(quad.l1.x, quad.l1.y)
        outPath.lineTo(quad.r1.x, quad.r1.y)
        outPath.lineTo(quad.r0.x, quad.r0.y)
        outPath.close()
    }
    return outPath
}

fun DrawScope.drawShapeElement(shape: ShapeElement) {
    val color = Color(shape.colorArgb)
    val strokeStyle = Stroke(
        width = shape.widthPx,
        cap = StrokeCap.Round,
        join = StrokeJoin.Round
    )
    val start = Offset(shape.start.x, shape.start.y)
    val end = Offset(shape.end.x, shape.end.y)

    when (shape.kind) {
        ShapeKind.LINE -> {
            drawLine(
                color = color,
                start = start,
                end = end,
                strokeWidth = shape.widthPx,
                cap = StrokeCap.Round
            )
        }
        ShapeKind.ARROW -> {
            drawLine(
                color = color,
                start = start,
                end = end,
                strokeWidth = shape.widthPx,
                cap = StrokeCap.Round
            )
            ShapeGeometry.arrowHeadPoints(shape.start, shape.end, shape.widthPx)?.let { (left, right) ->
                drawLine(
                    color = color,
                    start = end,
                    end = Offset(left.x, left.y),
                    strokeWidth = shape.widthPx,
                    cap = StrokeCap.Round
                )
                drawLine(
                    color = color,
                    start = end,
                    end = Offset(right.x, right.y),
                    strokeWidth = shape.widthPx,
                    cap = StrokeCap.Round
                )
            }
        }
        ShapeKind.RECTANGLE -> {
            val left = min(shape.start.x, shape.end.x)
            val top = min(shape.start.y, shape.end.y)
            val width = max(1f, abs(shape.end.x - shape.start.x))
            val height = max(1f, abs(shape.end.y - shape.start.y))
            drawRect(
                color = color,
                topLeft = Offset(left, top),
                size = Size(width, height),
                style = strokeStyle
            )
        }
        ShapeKind.OVAL -> {
            val left = min(shape.start.x, shape.end.x)
            val top = min(shape.start.y, shape.end.y)
            val width = max(1f, abs(shape.end.x - shape.start.x))
            val height = max(1f, abs(shape.end.y - shape.start.y))
            drawOval(
                color = color,
                topLeft = Offset(left, top),
                size = Size(width, height),
                style = strokeStyle
            )
        }
    }
}

private data class LaserSliceBand(
    val startDistance: Float,
    val incrementalAlpha: Float,
    val widthScale: Float
)

private fun DrawScope.drawLaserStroke(
    laser: LaserStroke,
    nowNanos: Long,
    neonGlow: Boolean,
    isActivePointer: Boolean,
    layerPaint: Paint,
    fullPath: Path,
    slicePath: Path,
    pathMeasure: androidx.compose.ui.graphics.PathMeasure
) {
    val pts = laser.points
    if (pts.isEmpty()) return

    val lingerNanos = laser.lingerMs * 1_000_000L
    val fadeNanos = laser.fadeMs * 1_000_000L
    val baseColor = Color(laser.colorArgb)
    val coreColor = lerp(baseColor, Color.White, 0.42f)

    val alivePts = ArrayList<com.markflow.app.domain.model.TimedPoint>(pts.size)
    val pointAlphas = ArrayList<Float>(pts.size)
    val pointScales = ArrayList<Float>(pts.size)

    for (pt in pts) {
        val visual = LaserTrailEngine.evaluatePoint(
            ageNanos = nowNanos - pt.timestampNanos,
            lingerNanos = lingerNanos,
            fadeNanos = fadeNanos
        )
        if (visual.isAlive && visual.alpha > 0.01f) {
            alivePts.add(pt)
            pointAlphas.add(visual.alpha)
            pointScales.add(visual.widthScale)
        }
    }

    if (alivePts.isEmpty()) return

    if (alivePts.size == 1) {
        val alpha = pointAlphas[0]
        val scale = pointScales[0]
        val center = Offset(alivePts[0].pos.x, alivePts[0].pos.y)
        if (neonGlow) {
            drawCircle(
                color = baseColor.copy(alpha = 0.24f * alpha),
                radius = laser.widthPx * 1.4f * scale,
                center = center
            )
        }
        drawCircle(
            color = coreColor.copy(alpha = alpha),
            radius = laser.widthPx * 0.52f * scale,
            center = center
        )
        return
    }

    fullPath.reset()
    fullPath.moveTo(alivePts[0].pos.x, alivePts[0].pos.y)
    if (alivePts.size == 2) {
        fullPath.lineTo(alivePts[1].pos.x, alivePts[1].pos.y)
    } else {
        for (i in 1 until alivePts.lastIndex) {
            val curr = alivePts[i].pos
            val next = alivePts[i + 1].pos
            fullPath.quadraticTo(
                curr.x,
                curr.y,
                (curr.x + next.x) * 0.5f,
                (curr.y + next.y) * 0.5f
            )
        }
        val last = alivePts.last().pos
        fullPath.lineTo(last.x, last.y)
    }

    pathMeasure.setPath(fullPath, false)
    val totalLength = pathMeasure.length
    if (totalLength < 1f) {
        val alpha = pointAlphas.last()
        val center = Offset(alivePts.last().pos.x, alivePts.last().pos.y)
        drawCircle(
            color = coreColor.copy(alpha = alpha),
            radius = laser.widthPx * 0.52f * pointScales.last(),
            center = center
        )
        return
    }

    val tailAlpha = pointAlphas.first()
    val headAlpha = pointAlphas.last()
    val headScale = pointScales.last()

    if (headAlpha - tailAlpha <= 0.03f) {
        val uniformScale = headScale
        if (neonGlow) {
            drawPath(
                path = fullPath,
                color = baseColor.copy(alpha = 0.22f * headAlpha),
                style = Stroke(
                    width = laser.widthPx * 2.4f * uniformScale,
                    cap = StrokeCap.Round,
                    join = StrokeJoin.Round
                )
            )
            drawPath(
                path = fullPath,
                color = baseColor.copy(alpha = 0.48f * headAlpha),
                style = Stroke(
                    width = laser.widthPx * 1.45f * uniformScale,
                    cap = StrokeCap.Round,
                    join = StrokeJoin.Round
                )
            )
        }
        drawPath(
            path = fullPath,
            color = (if (neonGlow) coreColor else baseColor).copy(alpha = headAlpha),
            style = Stroke(
                width = laser.widthPx * (if (neonGlow) 0.78f else 1f) * uniformScale,
                cap = StrokeCap.Round,
                join = StrokeJoin.Round
            )
        )
    } else {
        val cumChords = FloatArray(alivePts.size)
        var chordTotal = 0f
        for (i in 1 until alivePts.size) {
            val prev = alivePts[i - 1].pos
            val curr = alivePts[i].pos
            chordTotal += kotlin.math.hypot(
                (curr.x - prev.x).toDouble(),
                (curr.y - prev.y).toDouble()
            ).toFloat()
            cumChords[i] = chordTotal
        }
        if (chordTotal < 1f) return

        fun distanceAtAlpha(targetAlpha: Float): Float {
            if (targetAlpha <= pointAlphas.first()) return 0f
            if (targetAlpha >= pointAlphas.last()) return totalLength
            for (i in 0 until alivePts.lastIndex) {
                val a0 = pointAlphas[i]
                val a1 = pointAlphas[i + 1]
                if (targetAlpha <= a1) {
                    val span = (a1 - a0).coerceAtLeast(1e-4f)
                    val t = ((targetAlpha - a0) / span).coerceIn(0f, 1f)
                    val chordDist = cumChords[i] + (cumChords[i + 1] - cumChords[i]) * t
                    return (chordDist / chordTotal) * totalLength
                }
            }
            return totalLength
        }

        val bandCount = 12
        val bands = ArrayList<LaserSliceBand>(bandCount)
        var prevCumulativeAlpha = 0f
        for (b in 0 until bandCount) {
            val frac = (b + 1).toFloat() / bandCount.toFloat()
            val targetAlpha = (headAlpha * frac).coerceIn(0f, 1f)
            val prevLevelAlpha = headAlpha * (b.toFloat() / bandCount.toFloat())
            val startDist = if (b == 0) 0f else distanceAtAlpha(prevLevelAlpha)
            if (startDist >= totalLength - 0.5f) continue

            val incAlpha = ((targetAlpha - prevCumulativeAlpha) / (1f - prevCumulativeAlpha).coerceAtLeast(1e-4f))
                .coerceIn(0f, 1f)
            if (incAlpha <= 0.005f) continue

            prevCumulativeAlpha = 1f - (1f - prevCumulativeAlpha) * (1f - incAlpha)
            val widthScale = (0.30f + 0.70f * frac) * headScale
            bands.add(
                LaserSliceBand(
                    startDistance = startDist.coerceIn(0f, totalLength - 0.5f),
                    incrementalAlpha = incAlpha,
                    widthScale = widthScale
                )
            )
        }

        if (bands.isNotEmpty()) {
            val pathBounds = fullPath.getBounds()
            val pad = laser.widthPx * 3f
            val bounds = androidx.compose.ui.geometry.Rect(
                left = (pathBounds.left - pad).coerceAtLeast(0f),
                top = (pathBounds.top - pad).coerceAtLeast(0f),
                right = (pathBounds.right + pad).coerceAtMost(size.width),
                bottom = (pathBounds.bottom + pad).coerceAtMost(size.height)
            )
            if (!bounds.isEmpty) {
                fun drawCumulativeLayer(color: Color, layerAlpha: Float, widthMultiplier: Float) {
                    drawIntoCanvas { canvas ->
                        layerPaint.alpha = layerAlpha
                        canvas.saveLayer(bounds, layerPaint)
                        for (band in bands) {
                            slicePath.reset()
                            val ok = pathMeasure.getSegment(
                                startDistance = band.startDistance,
                                stopDistance = totalLength,
                                destination = slicePath,
                                startWithMoveTo = true
                            )
                            if (ok) {
                                drawPath(
                                    path = slicePath,
                                    color = color.copy(alpha = band.incrementalAlpha),
                                    style = Stroke(
                                        width = laser.widthPx * band.widthScale * widthMultiplier,
                                        cap = StrokeCap.Round,
                                        join = StrokeJoin.Round
                                    )
                                )
                            }
                        }
                        canvas.restore()
                    }
                }

                if (neonGlow) {
                    drawCumulativeLayer(baseColor, layerAlpha = 0.22f, widthMultiplier = 2.4f)
                    drawCumulativeLayer(baseColor, layerAlpha = 0.48f, widthMultiplier = 1.45f)
                }
                drawCumulativeLayer(
                    color = if (neonGlow) coreColor else baseColor,
                    layerAlpha = 1f,
                    widthMultiplier = if (neonGlow) 0.78f else 1f
                )
            }
        }
    }

    if (isActivePointer && headAlpha > 0.45f) {
        val center = Offset(alivePts.last().pos.x, alivePts.last().pos.y)
        if (neonGlow) {
            drawCircle(
                color = baseColor.copy(alpha = 0.34f * headAlpha),
                radius = laser.widthPx * 1.45f * headScale,
                center = center
            )
        }
        drawCircle(
            color = Color.White.copy(alpha = 0.92f * headAlpha),
            radius = laser.widthPx * 0.42f * headScale,
            center = center
        )
    }
}
