package com.markflow.app.domain.handwriting

import com.markflow.app.domain.model.StrokePoint
import com.markflow.app.domain.model.Vec2
import kotlin.math.max

/**
 * Groups sequential pen strokes into character clusters using both pause timing and
 * zoom/DPI-normalized bounding-box proximity.
 */
object CharSegmenter {

    const val DEFAULT_CHAR_PAUSE_MS = 650L
    const val MAX_SAME_CHAR_GAP_MS = 2_400L

    fun shouldMergeIntoCluster(
        cluster: CharCluster,
        newStroke: CapturedStroke,
        densityScale: Float
    ): Boolean {
        val lastStrokeTime = cluster.strokes.lastOrNull()?.createdAtMs ?: cluster.createdAtMs
        val gapMs = (newStroke.createdAtMs - lastStrokeTime).coerceAtLeast(0L)
        if (gapMs > MAX_SAME_CHAR_GAP_MS) return false

        val unitPx = densityScale.coerceAtLeast(0.4f)
        val clusterSpan = max(cluster.bounds.width, cluster.bounds.height)
        val newSpan = max(newStroke.bounds.width, newStroke.bounds.height)
        val margin = max(14f * unitPx, max(clusterSpan, newSpan) * 0.42f)

        val expandedCluster = cluster.bounds.expandedBy(margin)
        if (expandedCluster.intersects(newStroke.bounds)) {
            return true
        }
        return gapMs <= DEFAULT_CHAR_PAUSE_MS &&
            cluster.bounds.expandedBy(margin * 1.35f).intersects(newStroke.bounds)
    }

    fun clusterStrokes(
        strokes: List<CapturedStroke>,
        densityScale: Float,
        nextClusterId: () -> Long
    ): List<CharCluster> {
        if (strokes.isEmpty()) return emptyList()
        val clusters = ArrayList<CharCluster>()
        for (stroke in strokes) {
            val prev = clusters.lastOrNull()
            if (prev != null && shouldMergeIntoCluster(prev, stroke, densityScale)) {
                clusters[clusters.lastIndex] = prev.copy(
                    strokes = prev.strokes + stroke,
                    bounds = prev.bounds.union(stroke.bounds)
                )
            } else {
                clusters.add(
                    CharCluster(
                        id = nextClusterId(),
                        strokes = listOf(stroke),
                        bounds = stroke.bounds,
                        createdAtMs = stroke.createdAtMs
                    )
                )
            }
        }
        return clusters
    }

    /**
     * Computes an aspect-ratio-preserving square transform mapping [bounds] into [0, 1]^2.
     */
    data class SquareTransform(
        val centerX: Float,
        val centerY: Float,
        val span: Float
    ) {
        fun toUnit(p: Vec2): Vec2 = Vec2(
            x = (p.x - centerX) / span + 0.5f,
            y = (p.y - centerY) / span + 0.5f
        )

        fun toWorld(unit: Vec2): Vec2 = Vec2(
            x = (unit.x - 0.5f) * span + centerX,
            y = (unit.y - 0.5f) * span + centerY
        )

        fun toCentered(p: Vec2): Vec2 = Vec2(
            x = (p.x - centerX) / (span * 0.5f),
            y = (p.y - centerY) / (span * 0.5f)
        )

        fun fromCentered(norm: Vec2): Vec2 = Vec2(
            x = norm.x * (span * 0.5f) + centerX,
            y = norm.y * (span * 0.5f) + centerY
        )
    }

    fun squareTransform(bounds: StrokeBounds): SquareTransform {
        val span = max(bounds.width, bounds.height).coerceAtLeast(1f)
        return SquareTransform(
            centerX = bounds.centerX,
            centerY = bounds.centerY,
            span = span
        )
    }

    fun createCapturedStroke(
        elementId: Long,
        points: List<StrokePoint>,
        timestampMs: Long
    ): CapturedStroke {
        return CapturedStroke(
            elementId = elementId,
            points = points,
            bounds = StrokeBounds.ofPoints(points),
            createdAtMs = timestampMs
        )
    }
}
