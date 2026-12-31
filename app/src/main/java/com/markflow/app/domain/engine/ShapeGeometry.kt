package com.markflow.app.domain.engine

import com.markflow.app.domain.model.ShapeElement
import com.markflow.app.domain.model.ShapeKind
import com.markflow.app.domain.model.StrokePoint
import com.markflow.app.domain.model.Vec2
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

object ShapeGeometry {

    private const val ANGLE_SNAP_THRESHOLD_DEG = 8.0
    private const val ASPECT_SNAP_RATIO = 0.12f

    fun snapEndpoint(
        kind: ShapeKind,
        start: Vec2,
        rawEnd: Vec2,
        snapEnabled: Boolean = true
    ): Vec2 {
        if (!snapEnabled) return rawEnd
        return when (kind) {
            ShapeKind.LINE, ShapeKind.ARROW -> snapLineAngle(start, rawEnd)
            ShapeKind.RECTANGLE, ShapeKind.OVAL -> snapEqualAspect(start, rawEnd)
        }
    }

    private fun snapLineAngle(start: Vec2, rawEnd: Vec2): Vec2 {
        val dx = (rawEnd.x - start.x).toDouble()
        val dy = (rawEnd.y - start.y).toDouble()
        val length = hypot(dx, dy)
        if (length < 16.0) return rawEnd

        val angleDeg = Math.toDegrees(atan2(dy, dx))
        val snappedStep = (angleDeg / 45.0).roundToInt() * 45.0
        if (abs(angleDeg - snappedStep) <= ANGLE_SNAP_THRESHOLD_DEG) {
            val rad = Math.toRadians(snappedStep)
            return Vec2(
                x = start.x + (length * cos(rad)).toFloat(),
                y = start.y + (length * sin(rad)).toFloat()
            )
        }
        return rawEnd
    }

    private fun snapEqualAspect(start: Vec2, rawEnd: Vec2): Vec2 {
        val dx = rawEnd.x - start.x
        val dy = rawEnd.y - start.y
        val w = abs(dx)
        val h = abs(dy)
        val maxSide = max(w, h)
        if (maxSide < 24f) return rawEnd
        if (abs(w - h) / maxSide <= ASPECT_SNAP_RATIO) {
            val signX = if (dx >= 0f) 1f else -1f
            val signY = if (dy >= 0f) 1f else -1f
            return Vec2(start.x + signX * maxSide, start.y + signY * maxSide)
        }
        return rawEnd
    }

    fun arrowHeadPoints(
        start: Vec2,
        end: Vec2,
        strokeWidthPx: Float
    ): Pair<Vec2, Vec2>? {
        val dx = end.x - start.x
        val dy = end.y - start.y
        val len = hypot(dx.toDouble(), dy.toDouble()).toFloat()
        if (len < 6f) return null

        val angle = atan2(dy.toDouble(), dx.toDouble())
        val wingLength = (strokeWidthPx * 3.4f).coerceIn(22f, 52f).coerceAtMost(len * 0.45f)
        val wingAngle = Math.toRadians(28.0)

        val left = Vec2(
            x = end.x - (wingLength * cos(angle - wingAngle)).toFloat(),
            y = end.y - (wingLength * sin(angle - wingAngle)).toFloat()
        )
        val right = Vec2(
            x = end.x - (wingLength * cos(angle + wingAngle)).toFloat(),
            y = end.y - (wingLength * sin(angle + wingAngle)).toFloat()
        )
        return left to right
    }

    fun shapePerimeterSegments(shape: ShapeElement): List<Pair<Vec2, Vec2>> {
        return when (shape.kind) {
            ShapeKind.LINE -> listOf(shape.start to shape.end)
            ShapeKind.ARROW -> {
                val base = mutableListOf(shape.start to shape.end)
                arrowHeadPoints(shape.start, shape.end, shape.widthPx)?.let { (left, right) ->
                    base.add(shape.end to left)
                    base.add(shape.end to right)
                }
                base
            }
            ShapeKind.RECTANGLE -> {
                val p1 = shape.start
                val p2 = Vec2(shape.end.x, shape.start.y)
                val p3 = shape.end
                val p4 = Vec2(shape.start.x, shape.end.y)
                listOf(p1 to p2, p2 to p3, p3 to p4, p4 to p1)
            }
            ShapeKind.OVAL -> {
                val cx = (shape.start.x + shape.end.x) * 0.5f
                val cy = (shape.start.y + shape.end.y) * 0.5f
                val rx = abs(shape.end.x - shape.start.x) * 0.5f
                val ry = abs(shape.end.y - shape.start.y) * 0.5f
                val segments = 24
                val pts = (0..segments).map { i ->
                    val theta = 2.0 * PI * i / segments
                    Vec2(
                        x = cx + (rx * cos(theta)).toFloat(),
                        y = cy + (ry * sin(theta)).toFloat()
                    )
                }
                pts.zipWithNext()
            }
        }
    }

    data class RecognizedShape(
        val kind: ShapeKind,
        val start: Vec2,
        val end: Vec2
    )

    fun tryRecognizeShape(points: List<StrokePoint>): RecognizedShape? {
        if (points.size < 4) return null
        var minX = Float.POSITIVE_INFINITY
        var minY = Float.POSITIVE_INFINITY
        var maxX = Float.NEGATIVE_INFINITY
        var maxY = Float.NEGATIVE_INFINITY
        var pathLen = 0f

        for (i in points.indices) {
            val p = points[i].pos
            minX = min(minX, p.x)
            minY = min(minY, p.y)
            maxX = max(maxX, p.x)
            maxY = max(maxY, p.y)
            if (i > 0) {
                pathLen += EraserEngine.distance(points[i - 1].pos, p)
            }
        }

        if (pathLen < 36f) return null
        val start = points.first().pos
        val end = points.last().pos
        val chord = EraserEngine.distance(start, end)

        // 1. Straight line check
        if (chord >= 36f && pathLen <= chord * 1.14f) {
            var maxDev = 0f
            for (pt in points) {
                maxDev = max(maxDev, EraserEngine.distancePointToSegment(pt.pos, start, end))
            }
            if (maxDev <= max(14f, chord * 0.08f)) {
                val snappedEnd = snapLineAngle(start, end)
                return RecognizedShape(ShapeKind.LINE, start, snappedEnd)
            }
        }

        val boxW = maxX - minX
        val boxH = maxY - minY
        if (boxW < 28f || boxH < 28f) return null
        val diag = hypot(boxW.toDouble(), boxH.toDouble()).toFloat()

        // Closed loop check for oval / rectangle
        if (chord > diag * 0.42f) return null

        val cx = (minX + maxX) * 0.5f
        val cy = (minY + maxY) * 0.5f
        val rx = boxW * 0.5f
        val ry = boxH * 0.5f

        var ovalErrorSum = 0f
        var rectErrorSum = 0f
        val r1 = Vec2(minX, minY)
        val r2 = Vec2(maxX, minY)
        val r3 = Vec2(maxX, maxY)
        val r4 = Vec2(minX, maxY)

        for (pt in points) {
            val p = pt.pos
            val normDist = hypot(((p.x - cx) / rx).toDouble(), ((p.y - cy) / ry).toDouble()).toFloat()
            ovalErrorSum += abs(normDist - 1f) * min(rx, ry)

            val dRect = min(
                min(
                    EraserEngine.distancePointToSegment(p, r1, r2),
                    EraserEngine.distancePointToSegment(p, r2, r3)
                ),
                min(
                    EraserEngine.distancePointToSegment(p, r3, r4),
                    EraserEngine.distancePointToSegment(p, r4, r1)
                )
            )
            rectErrorSum += dRect
        }

        val avgOvalErr = ovalErrorSum / points.size
        val avgRectErr = rectErrorSum / points.size
        val threshold = max(16f, min(boxW, boxH) * 0.16f)

        return when {
            avgOvalErr < avgRectErr && avgOvalErr <= threshold -> {
                val snappedEnd = snapEqualAspect(Vec2(minX, minY), Vec2(maxX, maxY))
                RecognizedShape(ShapeKind.OVAL, Vec2(minX, minY), snappedEnd)
            }
            avgRectErr <= threshold -> {
                val snappedEnd = snapEqualAspect(Vec2(minX, minY), Vec2(maxX, maxY))
                RecognizedShape(ShapeKind.RECTANGLE, Vec2(minX, minY), snappedEnd)
            }
            else -> null
        }
    }
}
