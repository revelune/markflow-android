package com.markflow.app.domain.engine

import com.markflow.app.domain.model.CanvasElement
import com.markflow.app.domain.model.ShapeElement
import com.markflow.app.domain.model.StrokeElement
import com.markflow.app.domain.model.StrokePoint
import com.markflow.app.domain.model.Vec2
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

object EraserEngine {

    fun eraseWholeElements(
        elements: List<CanvasElement>,
        eraserCenter: Vec2,
        eraserRadiusPx: Float
    ): List<CanvasElement> {
        return elements.filterNot { element ->
            hitsElement(element, eraserCenter, eraserRadiusPx)
        }
    }

    fun erasePartially(
        elements: List<CanvasElement>,
        eraserCenter: Vec2,
        eraserRadiusPx: Float,
        nextIdProvider: () -> Long
    ): List<CanvasElement> {
        val result = ArrayList<CanvasElement>(elements.size)
        for (element in elements) {
            when (element) {
                is ShapeElement -> {
                    if (!hitsElement(element, eraserCenter, eraserRadiusPx)) {
                        result.add(element)
                    }
                }
                is StrokeElement -> {
                    val split = splitStrokeOutsideCircle(
                        stroke = element,
                        center = eraserCenter,
                        radius = eraserRadiusPx + element.widthPx * 0.35f,
                        nextIdProvider = nextIdProvider
                    )
                    result.addAll(split)
                }
            }
        }
        return result
    }

    fun hitsElement(
        element: CanvasElement,
        center: Vec2,
        eraserRadiusPx: Float
    ): Boolean {
        return when (element) {
            is ShapeElement -> {
                val threshold = eraserRadiusPx + element.widthPx * 0.5f
                ShapeGeometry.shapePerimeterSegments(element).any { (a, b) ->
                    distancePointToSegment(center, a, b) <= threshold
                }
            }
            is StrokeElement -> {
                val threshold = eraserRadiusPx + element.widthPx * 0.5f
                val pts = element.points
                if (pts.isEmpty()) return false
                if (pts.size == 1) {
                    return distance(center, pts.first().pos) <= threshold
                }
                for (i in 0 until pts.lastIndex) {
                    if (distancePointToSegment(center, pts[i].pos, pts[i + 1].pos) <= threshold) {
                        return true
                    }
                }
                false
            }
        }
    }

    private fun splitStrokeOutsideCircle(
        stroke: StrokeElement,
        center: Vec2,
        radius: Float,
        nextIdProvider: () -> Long
    ): List<StrokeElement> {
        val pts = stroke.points
        if (pts.isEmpty()) return emptyList()
        if (pts.size == 1) {
            return if (distance(center, pts[0].pos) <= radius) emptyList() else listOf(stroke)
        }

        val survivingPolylines = mutableListOf<MutableList<StrokePoint>>()
        var activeChain: MutableList<StrokePoint>? = null
        var anyModified = false

        fun pushPoint(pt: StrokePoint) {
            val chain = activeChain
            if (chain == null) {
                activeChain = mutableListOf(pt)
                survivingPolylines.add(activeChain!!)
            } else {
                val last = chain.last()
                if (distance(last.pos, pt.pos) > 0.5f) {
                    chain.add(pt)
                }
            }
        }

        fun closeChain() {
            activeChain = null
        }

        for (i in 0 until pts.lastIndex) {
            val p1 = pts[i]
            val p2 = pts[i + 1]
            val p1Inside = distance(center, p1.pos) <= radius
            val p2Inside = distance(center, p2.pos) <= radius
            val intersections = segmentCircleIntersections(p1.pos, p2.pos, center, radius)

            when {
                p1Inside && p2Inside -> {
                    anyModified = true
                    closeChain()
                }
                !p1Inside && !p2Inside && intersections.size < 2 -> {
                    pushPoint(p1)
                    if (i == pts.lastIndex - 1) {
                        pushPoint(p2)
                    }
                }
                !p1Inside && !p2Inside && intersections.size == 2 -> {
                    anyModified = true
                    pushPoint(p1)
                    pushPoint(interpolatePoint(p1, p2, intersections[0]))
                    closeChain()
                    pushPoint(interpolatePoint(p1, p2, intersections[1]))
                    if (i == pts.lastIndex - 1) {
                        pushPoint(p2)
                    }
                }
                !p1Inside && p2Inside -> {
                    anyModified = true
                    pushPoint(p1)
                    val exitT = intersections.firstOrNull() ?: 0.5f
                    pushPoint(interpolatePoint(p1, p2, exitT))
                    closeChain()
                }
                p1Inside && !p2Inside -> {
                    anyModified = true
                    closeChain()
                    val enterT = intersections.lastOrNull() ?: 0.5f
                    pushPoint(interpolatePoint(p1, p2, enterT))
                    if (i == pts.lastIndex - 1) {
                        pushPoint(p2)
                    }
                }
            }
        }

        if (!anyModified) return listOf(stroke)

        return survivingPolylines
            .filter { it.size >= 2 }
            .mapIndexed { index, subPts ->
                stroke.copy(
                    id = if (index == 0) stroke.id else nextIdProvider(),
                    points = subPts
                )
            }
    }

    private fun interpolatePoint(a: StrokePoint, b: StrokePoint, t: Float): StrokePoint {
        val clampedT = t.coerceIn(0f, 1f)
        return StrokePoint(
            pos = Vec2(
                x = a.pos.x + (b.pos.x - a.pos.x) * clampedT,
                y = a.pos.y + (b.pos.y - a.pos.y) * clampedT
            ),
            widthFactor = a.widthFactor + (b.widthFactor - a.widthFactor) * clampedT
        )
    }

    fun segmentCircleIntersections(
        a: Vec2,
        b: Vec2,
        center: Vec2,
        radius: Float
    ): List<Float> {
        val dx = b.x - a.x
        val dy = b.y - a.y
        val fx = a.x - center.x
        val fy = a.y - center.y

        val qa = dx * dx + dy * dy
        if (qa < 1e-6f) return emptyList()
        val qb = 2f * (fx * dx + fy * dy)
        val qc = fx * fx + fy * fy - radius * radius

        val discriminant = qb * qb - 4f * qa * qc
        if (discriminant < 0f) return emptyList()

        val sqrtD = sqrt(discriminant)
        val inv2a = 1f / (2f * qa)
        val t1 = (-qb - sqrtD) * inv2a
        val t2 = (-qb + sqrtD) * inv2a

        val hits = mutableListOf<Float>()
        if (t1 in 0f..1f) hits.add(t1)
        if (t2 in 0f..1f && absDiff(t1, t2) > 1e-4f) hits.add(t2)
        return hits.sorted()
    }

    fun distancePointToSegment(p: Vec2, a: Vec2, b: Vec2): Float {
        val dx = b.x - a.x
        val dy = b.y - a.y
        val lenSq = dx * dx + dy * dy
        if (lenSq < 1e-6f) return distance(p, a)
        val t = (((p.x - a.x) * dx + (p.y - a.y) * dy) / lenSq).coerceIn(0f, 1f)
        val proj = Vec2(a.x + t * dx, a.y + t * dy)
        return distance(p, proj)
    }

    fun distance(a: Vec2, b: Vec2): Float {
        return hypot((a.x - b.x).toDouble(), (a.y - b.y).toDouble()).toFloat()
    }

    private fun absDiff(a: Float, b: Float): Float = max(a, b) - min(a, b)
}
