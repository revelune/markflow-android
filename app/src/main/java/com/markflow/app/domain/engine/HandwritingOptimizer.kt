package com.markflow.app.domain.engine

import com.markflow.app.domain.model.StrokePoint
import com.markflow.app.domain.model.Vec2
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

object HandwritingOptimizer {

    private const val CORNER_INNER_ANGLE_RAD = (48.0 * PI / 180.0)
    private const val CORNER_OUTER_ANGLE_RAD = (38.0 * PI / 180.0)
    private const val BASE_INNER_PROBE_PX = 14.0f
    private const val BASE_OUTER_PROBE_PX = 28.0f
    private const val BASE_RESAMPLE_STEP_PX = 4.0f
    private const val BASE_NMS_WINDOW_PX = 12.0f

    fun optimize(points: List<StrokePoint>, densityScale: Float = 2.5f): List<StrokePoint> {
        if (points.size < 4) return points
        val scale = (densityScale / 2.5f).coerceIn(0.28f, 2.6f)

        val dehooked = removeEndpointHooks(points, scale)
        if (dehooked.size < 4) return dehooked

        val totalLen = computePathLength(dehooked)
        if (totalLen < 10f * scale) return dehooked

        val corners = detectCorners(dehooked, scale)
        val stepPx = (BASE_RESAMPLE_STEP_PX * scale).coerceAtLeast(1.4f)
        val (resampled, resampledCorners) = resamplePreservingCorners(dehooked, corners, stepPx)
        if (resampled.size < 4) return resampled

        val beautified = beautifySubStrokes(resampled, resampledCorners, scale)
        return applyCalligraphicProfile(beautified, resampledCorners, scale)
    }

    internal fun removeEndpointHooks(
        points: List<StrokePoint>,
        scale: Float = 1f
    ): List<StrokePoint> {
        if (points.size <= 4) return points
        val totalLen = computePathLength(points)
        val maxHookDist = min(12f * scale, totalLen * 0.14f)
        var startIdx = 0
        var endIdx = points.lastIndex

        if (endIdx - startIdx >= 3) {
            val d01 = dist(points[0].pos, points[1].pos)
            if (d01 < maxHookDist && turnCos(points[0].pos, points[1].pos, points[2].pos) < -0.22f) {
                startIdx = 1
            }
        }
        if (endIdx - startIdx >= 3) {
            val dLast = dist(points[endIdx - 1].pos, points[endIdx].pos)
            if (dLast < maxHookDist && turnCos(points[endIdx - 2].pos, points[endIdx - 1].pos, points[endIdx].pos) < -0.22f) {
                endIdx -= 1
            }
        }
        return points.subList(startIdx, endIdx + 1).toList()
    }

    internal fun detectCorners(
        points: List<StrokePoint>,
        scale: Float = 1f
    ): BooleanArray {
        val corners = BooleanArray(points.size)
        if (points.isEmpty()) return corners
        corners[0] = true
        corners[points.lastIndex] = true
        if (points.size < 5) return corners

        val totalLen = computePathLength(points)
        val outerProbeDist = if (totalLen < 60f * scale) {
            max(8f * scale, totalLen * 0.36f)
        } else {
            min(BASE_OUTER_PROBE_PX * scale, totalLen * 0.38f)
        }
        val innerProbeDist = min(BASE_INNER_PROBE_PX * scale, outerProbeDist * 0.55f)
            .coerceAtLeast(5f * scale)
        val minAvailOuter = outerProbeDist * 0.65f

        val angles = DoubleArray(points.size)
        for (i in 1 until points.lastIndex) {
            val curr = points[i].pos

            val innerPrev = probeArcLength(points, i, step = -1, targetDist = innerProbeDist, minFallbackDist = innerProbeDist * 0.7f)
                ?: continue
            val innerNext = probeArcLength(points, i, step = 1, targetDist = innerProbeDist, minFallbackDist = innerProbeDist * 0.7f)
                ?: continue
            val innerResult = signedTurnAngle(innerPrev, curr, innerNext) ?: continue
            if (innerResult.angleRad < CORNER_INNER_ANGLE_RAD) continue

            val outerPrev = probeArcLength(points, i, step = -1, targetDist = outerProbeDist, minFallbackDist = minAvailOuter)
                ?: continue
            val outerNext = probeArcLength(points, i, step = 1, targetDist = outerProbeDist, minFallbackDist = minAvailOuter)
                ?: continue
            val outerResult = signedTurnAngle(outerPrev, curr, outerNext) ?: continue
            if (outerResult.angleRad < CORNER_OUTER_ANGLE_RAD) continue

            // Both scales must turn in the same direction to reject alternating hand tremor zigzags.
            if (innerResult.crossSign * outerResult.crossSign < -1e-4f) continue

            val prominence = EraserEngine.distancePointToSegment(curr, outerPrev, outerNext)
            if (prominence < 2.2f * scale) continue

            angles[i] = innerResult.angleRad * 0.6 + outerResult.angleRad * 0.4
        }

        val nmsWindow = BASE_NMS_WINDOW_PX * scale
        for (i in 1 until points.lastIndex) {
            if (angles[i] <= 0.0) continue
            var isLocalPeak = true
            var j = i - 1
            while (j >= 1 && dist(points[i].pos, points[j].pos) < nmsWindow) {
                if (angles[j] > angles[i]) {
                    isLocalPeak = false
                    break
                }
                j--
            }
            if (isLocalPeak) {
                var k = i + 1
                while (k < points.lastIndex && dist(points[i].pos, points[k].pos) < nmsWindow) {
                    if (angles[k] > angles[i]) {
                        isLocalPeak = false
                        break
                    }
                    k++
                }
            }
            if (isLocalPeak) {
                corners[i] = true
            }
        }
        return corners
    }

    private data class TurnMeasurement(
        val angleRad: Double,
        val crossSign: Float
    )

    private fun signedTurnAngle(prev: Vec2, curr: Vec2, next: Vec2): TurnMeasurement? {
        val v1x = (curr.x - prev.x).toDouble()
        val v1y = (curr.y - prev.y).toDouble()
        val v2x = (next.x - curr.x).toDouble()
        val v2y = (next.y - curr.y).toDouble()
        val l1 = hypot(v1x, v1y)
        val l2 = hypot(v2x, v2y)
        if (l1 < 1e-3 || l2 < 1e-3) return null
        val cosTheta = ((v1x * v2x + v1y * v2y) / (l1 * l2)).coerceIn(-1.0, 1.0)
        val cross = ((v1x * v2y - v1y * v2x) / (l1 * l2)).toFloat()
        return TurnMeasurement(acos(cosTheta), cross)
    }

    private fun probeArcLength(
        points: List<StrokePoint>,
        startIndex: Int,
        step: Int,
        targetDist: Float,
        minFallbackDist: Float
    ): Vec2? {
        var accumulated = 0f
        var idx = startIndex
        var prev = points[startIndex].pos
        while ((idx + step) in points.indices) {
            idx += step
            val curr = points[idx].pos
            val seg = dist(prev, curr)
            if (seg > 1e-4f) {
                if (accumulated + seg >= targetDist) {
                    val t = ((targetDist - accumulated) / seg).coerceIn(0f, 1f)
                    return Vec2(
                        x = prev.x + (curr.x - prev.x) * t,
                        y = prev.y + (curr.y - prev.y) * t
                    )
                }
                accumulated += seg
            }
            prev = curr
        }
        return if (accumulated >= minFallbackDist) prev else null
    }

    private fun resamplePreservingCorners(
        points: List<StrokePoint>,
        corners: BooleanArray,
        stepPx: Float
    ): Pair<List<StrokePoint>, BooleanArray> {
        val result = ArrayList<StrokePoint>(points.size * 2)
        val cornerIndices = ArrayList<Int>()
        var segStart = 0
        for (i in 1 until points.size) {
            if (corners[i] || i == points.lastIndex) {
                val sub = points.subList(segStart, i + 1)
                val resampledSub = resampleChain(sub, stepPx)
                if (result.isEmpty()) {
                    result.addAll(resampledSub)
                    cornerIndices.add(0)
                } else {
                    result.addAll(resampledSub.drop(1))
                }
                if (corners[i] && result.isNotEmpty()) {
                    cornerIndices.add(result.lastIndex)
                }
                segStart = i
            }
        }
        val locked = BooleanArray(result.size)
        for (idx in cornerIndices) {
            if (idx in locked.indices) locked[idx] = true
        }
        if (locked.isNotEmpty()) {
            locked[0] = true
            locked[locked.lastIndex] = true
        }
        return result to locked
    }

    private fun resampleChain(chain: List<StrokePoint>, stepPx: Float): List<StrokePoint> {
        if (chain.size <= 2) return chain
        val total = computePathLength(chain)
        if (total < stepPx * 1.5f) return chain

        val count = (total / stepPx).toInt().coerceIn(2, 220)
        val actualStep = total / count
        val out = ArrayList<StrokePoint>(count + 1)
        out.add(chain.first())

        var accumulated = 0f
        var nextTarget = actualStep
        var idx = 0
        var prev = chain[0]

        while (idx < chain.lastIndex && out.size < count) {
            val next = chain[idx + 1]
            val segLen = dist(prev.pos, next.pos)
            if (segLen < 1e-3f) {
                idx++
                prev = chain[idx]
                continue
            }
            if (accumulated + segLen >= nextTarget) {
                val t = ((nextTarget - accumulated) / segLen).coerceIn(0f, 1f)
                val interpolated = StrokePoint(
                    pos = Vec2(
                        x = prev.pos.x + (next.pos.x - prev.pos.x) * t,
                        y = prev.pos.y + (next.pos.y - prev.pos.y) * t
                    ),
                    widthFactor = prev.widthFactor + (next.widthFactor - prev.widthFactor) * t
                )
                out.add(interpolated)
                prev = interpolated
                accumulated = nextTarget
                nextTarget += actualStep
            } else {
                accumulated += segLen
                idx++
                prev = next
            }
        }

        if (dist(out.last().pos, chain.last().pos) > 0.5f) {
            out.add(chain.last())
        }
        return out
    }

    private fun beautifySubStrokes(
        points: List<StrokePoint>,
        corners: BooleanArray,
        scale: Float
    ): List<StrokePoint> {
        val result = ArrayList<StrokePoint>(points.size)
        var segStart = 0
        for (i in 1 until points.size) {
            if (corners[i] || i == points.lastIndex) {
                val sub = points.subList(segStart, i + 1)
                val beautifiedSub = beautifySingleSubChain(sub, scale)
                if (result.isEmpty()) {
                    result.addAll(beautifiedSub)
                } else {
                    result.addAll(beautifiedSub.drop(1))
                }
                segStart = i
            }
        }
        return if (result.size >= 2) result else points
    }

    private fun beautifySingleSubChain(
        sub: List<StrokePoint>,
        scale: Float
    ): List<StrokePoint> {
        if (sub.size <= 2) return sub

        // 1. Multi-scale Taubin (lambda | mu) smoothing damps both high-frequency sensor noise
        //    (stride=1) and real mid-frequency finger tremor (stride=2) without shrinking curves/loops.
        var current = taubinSmooth(sub, passes = 4, lambda = 0.50f, mu = -0.52f, stride = 1)
        if (current.size >= 7) {
            current = taubinSmooth(current, passes = 5, lambda = 0.50f, mu = -0.52f, stride = 2)
        }
        current = gaussianPositionPass(current)
        current = gaussianPositionPass(current)

        // 2. Harmonize near-straight strokes while keeping deliberate bows organic.
        val start = current.first().pos
        val end = current.last().pos
        val chord = dist(start, end)
        val arcLen = computePathLength(current)
        if (chord < 20f * scale || chord < arcLen * 0.91f) {
            return current
        }

        val dx = end.x - start.x
        val dy = end.y - start.y
        val lenSq = dx * dx + dy * dy
        if (lenSq < 1e-4f) return current
        val invChord = 1f / chord

        var maxDev = 0f
        var signedSum = 0f
        var absSum = 0f
        for (i in 1 until current.lastIndex) {
            val p = current[i].pos
            val signedDist = ((p.x - start.x) * dy - (p.y - start.y) * dx) * invChord
            val absD = abs(signedDist)
            maxDev = max(maxDev, absD)
            signedSum += signedDist
            absSum += absD
        }

        if (maxDev > min(10f * scale, chord * 0.058f)) {
            return current
        }

        // Oscillating deviations (low consistency) indicate tremor around a line -> stronger straighten.
        val consistency = abs(signedSum) / absSum.coerceAtLeast(1e-3f)
        val blend = if (consistency < 0.52f) 0.72f else 0.45f

        return current.mapIndexed { idx, pt ->
            if (idx == 0 || idx == current.lastIndex) {
                pt
            } else {
                val t = (((pt.pos.x - start.x) * dx + (pt.pos.y - start.y) * dy) / lenSq).coerceIn(0f, 1f)
                val projX = start.x + t * dx
                val projY = start.y + t * dy
                pt.copy(
                    pos = Vec2(
                        x = pt.pos.x + (projX - pt.pos.x) * blend,
                        y = pt.pos.y + (projY - pt.pos.y) * blend
                    )
                )
            }
        }
    }

    private fun taubinSmooth(
        chain: List<StrokePoint>,
        passes: Int,
        lambda: Float,
        mu: Float,
        stride: Int = 1
    ): List<StrokePoint> {
        var current = chain
        repeat(passes) {
            current = laplacianStep(current, lambda, stride)
            current = laplacianStep(current, mu, stride)
        }
        return current
    }

    private fun laplacianStep(
        chain: List<StrokePoint>,
        weight: Float,
        stride: Int = 1
    ): List<StrokePoint> {
        val next = ArrayList<StrokePoint>(chain.size)
        next.add(chain.first())
        for (i in 1 until chain.lastIndex) {
            val effStride = min(stride, min(i, chain.lastIndex - i))
            val a = chain[i - effStride].pos
            val b = chain[i].pos
            val c = chain[i + effStride].pos
            val midX = (a.x + c.x) * 0.5f
            val midY = (a.y + c.y) * 0.5f
            next.add(
                chain[i].copy(
                    pos = Vec2(
                        x = b.x + weight * (midX - b.x),
                        y = b.y + weight * (midY - b.y)
                    )
                )
            )
        }
        next.add(chain.last())
        return next
    }

    private fun gaussianPositionPass(chain: List<StrokePoint>): List<StrokePoint> {
        if (chain.size <= 2) return chain
        val next = ArrayList<StrokePoint>(chain.size)
        next.add(chain.first())
        for (i in 1 until chain.lastIndex) {
            val a = chain[i - 1].pos
            val b = chain[i].pos
            val c = chain[i + 1].pos
            next.add(
                chain[i].copy(
                    pos = Vec2(
                        x = a.x * 0.22f + b.x * 0.56f + c.x * 0.22f,
                        y = a.y * 0.22f + b.y * 0.56f + c.y * 0.22f
                    )
                )
            )
        }
        next.add(chain.last())
        return next
    }

    private fun applyCalligraphicProfile(
        points: List<StrokePoint>,
        corners: BooleanArray,
        scale: Float
    ): List<StrokePoint> {
        if (points.size < 4) return points

        // 1. 5-tap Gaussian smoothing on velocity width factors to avoid stepped blobs.
        var widths = FloatArray(points.size) { points[it].widthFactor }
        repeat(2) {
            val smoothed = FloatArray(points.size)
            for (i in points.indices) {
                val wM2 = widths[(i - 2).coerceAtLeast(0)]
                val wM1 = widths[(i - 1).coerceAtLeast(0)]
                val w0 = widths[i]
                val wP1 = widths[(i + 1).coerceAtMost(points.lastIndex)]
                val wP2 = widths[(i + 2).coerceAtMost(points.lastIndex)]
                smoothed[i] = wM2 * 0.10f + wM1 * 0.22f + w0 * 0.36f + wP1 * 0.22f + wP2 * 0.10f
            }
            widths = smoothed
        }

        // 2. Subtle fountain-pen deceleration accent at sharp interior turns.
        for (i in 1 until points.lastIndex) {
            if (i < corners.size && corners[i]) {
                widths[i] = (widths[i] + 0.06f).coerceAtMost(1.16f)
                if (i - 1 >= 1) widths[i - 1] = (widths[i - 1] + 0.03f).coerceAtMost(1.16f)
                if (i + 1 < points.lastIndex) widths[i + 1] = (widths[i + 1] + 0.03f).coerceAtMost(1.16f)
            }
        }

        // 3. Smooth Hermite entry/exit taper, keeping short dots plump.
        val total = computePathLength(points).coerceAtLeast(1f)
        val isShortDot = total < 16f * scale
        val entryMin = if (isShortDot) 0.86f else 0.76f
        val exitMin = if (isShortDot) 0.82f else 0.57f
        val entryLen = min(15f * scale, total * 0.14f).coerceAtLeast(1f)
        val exitLen = min(24f * scale, total * 0.22f).coerceAtLeast(1f)

        var traveled = 0f
        return points.mapIndexed { idx, pt ->
            if (idx > 0) {
                traveled += dist(points[idx - 1].pos, pt.pos)
            }
            val entryScale = if (traveled < entryLen) {
                val t = (traveled / entryLen).coerceIn(0f, 1f)
                val s = t * t * (3f - 2f * t)
                entryMin + (1f - entryMin) * s
            } else {
                1f
            }
            val remaining = (total - traveled).coerceAtLeast(0f)
            val exitScale = if (remaining < exitLen) {
                val t = (remaining / exitLen).coerceIn(0f, 1f)
                val s = t * t * (3f - 2f * t)
                exitMin + (1f - exitMin) * s
            } else {
                1f
            }
            val combined = (widths[idx] * min(entryScale, exitScale)).coerceIn(0.54f, 1.16f)
            pt.copy(widthFactor = combined)
        }
    }

    private fun computePathLength(points: List<StrokePoint>): Float {
        var total = 0f
        for (i in 0 until points.lastIndex) {
            total += dist(points[i].pos, points[i + 1].pos)
        }
        return total
    }

    private fun turnCos(a: Vec2, b: Vec2, c: Vec2): Double {
        val v1x = (b.x - a.x).toDouble()
        val v1y = (b.y - a.y).toDouble()
        val v2x = (c.x - b.x).toDouble()
        val v2y = (c.y - b.y).toDouble()
        val l1 = hypot(v1x, v1y)
        val l2 = hypot(v2x, v2y)
        if (l1 < 1e-4 || l2 < 1e-4) return 1.0
        return ((v1x * v2x + v1y * v2y) / (l1 * l2)).coerceIn(-1.0, 1.0)
    }

    private fun dist(a: Vec2, b: Vec2): Float {
        return hypot((a.x - b.x).toDouble(), (a.y - b.y).toDouble()).toFloat()
    }
}
