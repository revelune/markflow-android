package com.markflow.app.domain.engine

import com.markflow.app.domain.model.StrokePoint
import com.markflow.app.domain.model.Vec2
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.sqrt

object StrokeSmoother {

    private const val MIN_POINT_DISTANCE_PX = 2.5f
    private const val MIN_WIDTH_FACTOR = 0.78f
    private const val MAX_WIDTH_FACTOR = 1.12f

    /**
     * Stateful real-time stabilizer combining a 2D One-Euro filter (adaptive low-pass
     * suppressing capacitive finger tremor while minimizing fast-stroke phase lag) and
     * zoom/DPI-normalized nib dynamics.
     */
    class LiveSession {
        private var initialized = false
        private var prevRawPos = Vec2(0f, 0f)
        private var prevFilteredPos = Vec2(0f, 0f)
        private var prevVelocityDp = Vec2(0f, 0f)
        private var lastTimestampMs = 0L
        private var smoothedSpeedDpPerMs = 0f

        fun reset(initialPos: Vec2, timestampMs: Long) {
            initialized = true
            prevRawPos = initialPos
            prevFilteredPos = initialPos
            prevVelocityDp = Vec2(0f, 0f)
            lastTimestampMs = timestampMs
            smoothedSpeedDpPerMs = 0f
        }

        fun clear() {
            initialized = false
        }

        fun appendSample(
            current: List<StrokePoint>,
            rawPos: Vec2,
            timestampMs: Long,
            densityScale: Float,
            adaptiveWidth: Boolean,
            stabilizePosition: Boolean,
            pressure: Float? = null
        ): List<StrokePoint> {
            val unitPx = densityScale.coerceAtLeast(0.4f)
            if (!initialized || current.isEmpty()) {
                reset(rawPos, timestampMs)
                val initialWidth = if (adaptiveWidth && pressure != null) {
                    computePressureWidthFactor(pressure, 1f)
                } else {
                    1f
                }
                return listOf(StrokePoint(rawPos, initialWidth))
            }

            val dtMs = (timestampMs - lastTimestampMs).coerceIn(3L, 120L)
            val dtSec = dtMs / 1000f

            // Estimate speed in dp/s so One-Euro parameters stay invariant across DPI and canvas zoom.
            val rawDxDp = ((rawPos.x - prevRawPos.x) / unitPx) / dtSec
            val rawDyDp = ((rawPos.y - prevRawPos.y) / unitPx) / dtSec

            val dAlpha = lowPassAlpha(dtSec, DERIVATIVE_CUTOFF_HZ)
            val filtDxDp = lerp(prevVelocityDp.x, rawDxDp, dAlpha)
            val filtDyDp = lerp(prevVelocityDp.y, rawDyDp, dAlpha)
            val speedDpPerSec = hypot(filtDxDp.toDouble(), filtDyDp.toDouble()).toFloat()

            val nextPos = if (stabilizePosition) {
                val cutoff = ONE_EURO_MIN_CUTOFF_HZ + ONE_EURO_BETA * speedDpPerSec
                val pAlpha = lowPassAlpha(dtSec, cutoff)
                Vec2(
                    x = lerp(prevFilteredPos.x, rawPos.x, pAlpha),
                    y = lerp(prevFilteredPos.y, rawPos.y, pAlpha)
                )
            } else {
                rawPos
            }

            prevRawPos = rawPos
            prevFilteredPos = nextPos
            prevVelocityDp = Vec2(filtDxDp, filtDyDp)
            lastTimestampMs = timestampMs

            val last = current.last()
            val stepWorld = hypot(
                (nextPos.x - last.pos.x).toDouble(),
                (nextPos.y - last.pos.y).toDouble()
            ).toFloat()
            val minStepWorld = (if (stabilizePosition) 1.55f else 1.75f) * unitPx
            if (stepWorld < minStepWorld) {
                return current
            }

            val instantSpeedDpPerMs = (speedDpPerSec / 1000f).coerceAtLeast(0f)
            smoothedSpeedDpPerMs = smoothedSpeedDpPerMs * 0.72f + instantSpeedDpPerMs * 0.28f

            val factor = if (!adaptiveWidth) {
                1f
            } else {
                val normalizedSpeed = (smoothedSpeedDpPerMs / 1.45f).coerceIn(0f, 1f)
                // Smoothstep curve keeps mid-speed writing balanced and fast flicks sleek.
                val easedSpeed = normalizedSpeed * normalizedSpeed * (3f - 2f * normalizedSpeed)
                val speedFactor = MAX_WIDTH_FACTOR - easedSpeed * (MAX_WIDTH_FACTOR - MIN_WIDTH_FACTOR)
                val target = if (pressure != null) {
                    val pFactor = computePressureWidthFactor(pressure, speedFactor)
                    pFactor
                } else {
                    speedFactor
                }
                (last.widthFactor * 0.60f + target * 0.40f)
                    .coerceIn(MIN_WIDTH_FACTOR, MAX_WIDTH_FACTOR)
            }

            return current + StrokePoint(nextPos, factor)
        }

        private fun computePressureWidthFactor(pressure: Float, speedFallback: Float): Float {
            val p = pressure.coerceIn(0.05f, 1f)
            val pressureComponent = 0.72f + sqrt(p) * 0.42f
            return (pressureComponent * 0.65f + speedFallback * 0.35f)
                .coerceIn(MIN_WIDTH_FACTOR, MAX_WIDTH_FACTOR)
        }

        private fun lowPassAlpha(dtSec: Float, cutoffHz: Float): Float {
            val tau = 1f / (2f * PI.toFloat() * cutoffHz.coerceAtLeast(0.1f))
            return (1f / (1f + tau / dtSec)).coerceIn(0.02f, 1f)
        }

        private fun lerp(a: Float, b: Float, t: Float): Float = a + (b - a) * t

        companion object {
            private const val ONE_EURO_MIN_CUTOFF_HZ = 1.85f
            private const val ONE_EURO_BETA = 0.038f
            private const val DERIVATIVE_CUTOFF_HZ = 1.2f
        }
    }

    fun appendSample(
        current: List<StrokePoint>,
        pos: Vec2,
        deltaTimeMs: Long,
        adaptiveWidth: Boolean,
        densityScale: Float = 1f
    ): List<StrokePoint> {
        val last = current.lastOrNull() ?: return listOf(StrokePoint(pos, 1f))
        val safeScale = densityScale.coerceAtLeast(0.4f)
        val dist = hypot((pos.x - last.pos.x).toDouble(), (pos.y - last.pos.y).toDouble()).toFloat()
        if (dist < MIN_POINT_DISTANCE_PX * safeScale) {
            return current
        }

        val factor = if (!adaptiveWidth) {
            1f
        } else {
            val safeDt = deltaTimeMs.coerceAtLeast(1L).toFloat()
            val velocity = (dist / safeScale) / safeDt
            val normalizedSpeed = (velocity / 2.2f).coerceIn(0f, 1f)
            val targetFactor = MAX_WIDTH_FACTOR - normalizedSpeed * (MAX_WIDTH_FACTOR - MIN_WIDTH_FACTOR)
            (last.widthFactor * 0.65f + targetFactor * 0.35f)
                .coerceIn(MIN_WIDTH_FACTOR, MAX_WIDTH_FACTOR)
        }

        return current + StrokePoint(pos, factor)
    }

    fun averageWidthFactor(points: List<StrokePoint>): Float {
        if (points.isEmpty()) return 1f
        var sum = 0f
        for (p in points) {
            sum += p.widthFactor
        }
        return sum / points.size
    }
}
