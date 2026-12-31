package com.markflow.app.domain.engine

import com.markflow.app.domain.model.LaserStroke
import com.markflow.app.domain.model.TimedPoint
import com.markflow.app.domain.model.Vec2
import kotlin.math.hypot

data class LaserPointVisual(
    val alpha: Float,
    val widthScale: Float,
    val isAlive: Boolean
)

object LaserTrailEngine {

    private const val MIN_LASER_STEP_PX = 2.0f

    fun appendTimedPoint(
        points: List<TimedPoint>,
        pos: Vec2,
        timestampNanos: Long
    ): List<TimedPoint> {
        val last = points.lastOrNull() ?: return listOf(TimedPoint(pos, timestampNanos))
        val dist = hypot((pos.x - last.pos.x).toDouble(), (pos.y - last.pos.y).toDouble()).toFloat()
        if (dist < MIN_LASER_STEP_PX) {
            return points
        }
        return points + TimedPoint(pos, timestampNanos)
    }

    fun evaluatePoint(
        ageNanos: Long,
        lingerNanos: Long,
        fadeNanos: Long
    ): LaserPointVisual {
        if (ageNanos <= 0L || ageNanos <= lingerNanos) {
            return LaserPointVisual(alpha = 1f, widthScale = 1f, isAlive = true)
        }
        val safeFade = fadeNanos.coerceAtLeast(1L)
        val elapsedFade = ageNanos - lingerNanos
        if (elapsedFade >= safeFade) {
            return LaserPointVisual(alpha = 0f, widthScale = 0f, isAlive = false)
        }
        val progress = (elapsedFade.toFloat() / safeFade.toFloat()).coerceIn(0f, 1f)
        val remaining = 1f - progress
        val easedAlpha = remaining * remaining * (3f - 2f * remaining)
        val widthScale = 0.22f + 0.78f * remaining
        return LaserPointVisual(
            alpha = easedAlpha,
            widthScale = widthScale,
            isAlive = true
        )
    }

    fun pruneExpired(
        strokes: List<LaserStroke>,
        nowNanos: Long
    ): List<LaserStroke> {
        if (strokes.isEmpty()) return strokes
        return strokes.mapNotNull { stroke ->
            val totalLifeNanos = (stroke.lingerMs + stroke.fadeMs) * 1_000_000L
            val alivePoints = stroke.points.filter { point ->
                (nowNanos - point.timestampNanos) < totalLifeNanos
            }
            if (alivePoints.isEmpty()) {
                null
            } else if (alivePoints.size == stroke.points.size) {
                stroke
            } else {
                stroke.copy(points = alivePoints)
            }
        }
    }
}
