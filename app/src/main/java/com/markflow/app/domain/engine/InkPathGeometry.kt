package com.markflow.app.domain.engine

import com.markflow.app.domain.model.StrokePoint
import com.markflow.app.domain.model.Vec2
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

data class BitangentQuad(
    val l0: Vec2,
    val l1: Vec2,
    val r1: Vec2,
    val r0: Vec2
)

object InkPathGeometry {

    private const val RENDER_CORNER_COS_THRESHOLD = 0.743 // ~42 deg
    private const val GENTLE_CURVE_COS_THRESHOLD = 0.998 // ~3.6 deg

    /**
     * Identifies sharp corner vertices along [points] so Catmull-Rom splines break crisply
     * at structural corners (e.g. '横折', '7', 'L') rather than rounding them off.
     */
    fun detectRenderCorners(
        points: List<StrokePoint>,
        strokeWidthPx: Float = 8f
    ): BooleanArray {
        val corners = BooleanArray(points.size)
        if (points.isEmpty()) return corners
        corners[0] = true
        corners[points.lastIndex] = true
        if (points.size < 3) return corners

        val minSpan = max(1.5f, strokeWidthPx * 0.25f)
        for (i in 1 until points.lastIndex) {
            val prevPos = findSpanNeighbor(points, i, step = -1, minSpan = minSpan) ?: continue
            val nextPos = findSpanNeighbor(points, i, step = 1, minSpan = minSpan) ?: continue
            val curr = points[i].pos

            val v1x = (curr.x - prevPos.x).toDouble()
            val v1y = (curr.y - prevPos.y).toDouble()
            val v2x = (nextPos.x - curr.x).toDouble()
            val v2y = (nextPos.y - curr.y).toDouble()
            val l1 = hypot(v1x, v1y)
            val l2 = hypot(v2x, v2y)
            if (l1 < 1e-3 || l2 < 1e-3) continue

            val adjPrev = points[i - 1].pos
            val adjNext = points[i + 1].pos
            val adjCos = cosineAngle(adjPrev, curr, adjNext) ?: continue
            val spanCos = ((v1x * v2x + v1y * v2y) / (l1 * l2)).coerceIn(-1.0, 1.0)

            // Break only when both local adjacent vertices and span chord agree on a sharp turn.
            if (adjCos <= RENDER_CORNER_COS_THRESHOLD && spanCos <= RENDER_CORNER_COS_THRESHOLD) {
                corners[i] = true
            }
        }
        return corners
    }

    /**
     * Subdivides smooth spans between corners using Centripetal Catmull-Rom (alpha = 0.5)
     * so curves never self-loop or overshoot while straight runs stay compact and corners exact.
     */
    fun buildSubdividedSpine(
        points: List<StrokePoint>,
        strokeWidthPx: Float = 8f
    ): List<StrokePoint> {
        if (points.size <= 2) return points

        val corners = detectRenderCorners(points, strokeWidthPx)
        val out = ArrayList<StrokePoint>(points.size * 3)
        val maxSubdiv = if (points.size > 350) 2 else 6
        val targetSegPx = max(1.8f, strokeWidthPx * 0.35f)

        var segStart = 0
        for (idx in 1 until points.size) {
            if (corners[idx] || idx == points.lastIndex) {
                val sub = points.subList(segStart, idx + 1)
                appendSubdividedChain(sub, out, targetSegPx, maxSubdiv, includeFirst = out.isEmpty())
                segStart = idx
            }
        }
        return if (out.size >= 2) out else points
    }

    /**
     * Computes the exact clockwise external bitangent quadrilateral connecting circles
     * (p0, r0) and (p1, r1) in screen coordinates (+x right, +y down), or null when one
     * disk strictly encloses the other.
     */
    fun computeBitangentQuad(
        p0: Vec2,
        r0: Float,
        p1: Vec2,
        r1: Float
    ): BitangentQuad? {
        val dx = p1.x - p0.x
        val dy = p1.y - p0.y
        val dist = hypot(dx.toDouble(), dy.toDouble()).toFloat()
        if (dist <= abs(r0 - r1) + 1e-3f) {
            return null
        }

        val invD = 1f / dist
        val ux = dx * invD
        val uy = dy * invD

        // Left normal (-90 deg in +x right, +y down): (uy, -ux); Right normal (+90 deg): (-uy, ux).
        val sinAlpha = ((r0 - r1) * invD).coerceIn(-0.9999f, 0.9999f)
        val cosAlpha = sqrt(max(0f, 1f - sinAlpha * sinAlpha))

        val nLx = sinAlpha * ux + cosAlpha * uy
        val nLy = sinAlpha * uy - cosAlpha * ux
        val nRx = sinAlpha * ux - cosAlpha * uy
        val nRy = sinAlpha * uy + cosAlpha * ux

        val l0 = Vec2(p0.x + r0 * nLx, p0.y + r0 * nLy)
        val l1 = Vec2(p1.x + r1 * nLx, p1.y + r1 * nLy)
        val r1Pt = Vec2(p1.x + r1 * nRx, p1.y + r1 * nRy)
        val r0Pt = Vec2(p0.x + r0 * nRx, p0.y + r0 * nRy)

        return BitangentQuad(l0 = l0, l1 = l1, r1 = r1Pt, r0 = r0Pt)
    }

    private fun appendSubdividedChain(
        sub: List<StrokePoint>,
        out: MutableList<StrokePoint>,
        targetSegPx: Float,
        maxSubdiv: Int,
        includeFirst: Boolean
    ) {
        if (sub.isEmpty()) return
        if (includeFirst) {
            out.add(sub.first())
        }
        if (sub.size == 1) return
        if (sub.size == 2) {
            out.add(sub[1])
            return
        }

        for (i in 0 until sub.lastIndex) {
            val p1 = sub[i]
            val p2 = sub[i + 1]
            val p0 = if (i > 0) sub[i - 1] else reflectStart(p1, p2)
            val p3 = if (i + 1 < sub.lastIndex) sub[i + 2] else reflectEnd(p1, p2)

            val spanDist = dist(p1.pos, p2.pos)
            if (spanDist < 1e-3f) continue

            val cos1 = cosineAngle(p0.pos, p1.pos, p2.pos) ?: 1.0
            val cos2 = cosineAngle(p1.pos, p2.pos, p3.pos) ?: 1.0
            val maxBendRad = max(acos(cos1), acos(cos2))

            val isStraightSpan = cos1 >= GENTLE_CURVE_COS_THRESHOLD &&
                cos2 >= GENTLE_CURVE_COS_THRESHOLD &&
                abs(p1.widthFactor - p2.widthFactor) < 0.06f

            val steps = if (isStraightSpan) {
                1
            } else {
                val distSteps = (spanDist / targetSegPx).toInt()
                val bendSteps = ((maxBendRad / (PI / 18.0)) * 1.5).toInt()
                max(distSteps, bendSteps).coerceIn(2, maxSubdiv)
            }

            if (steps <= 1) {
                out.add(p2)
            } else {
                for (s in 1 until steps) {
                    val u = s.toFloat() / steps.toFloat()
                    out.add(evalCentripetalCatmullRom(p0, p1, p2, p3, u))
                }
                out.add(p2)
            }
        }
    }

    private fun evalCentripetalCatmullRom(
        p0: StrokePoint,
        p1: StrokePoint,
        p2: StrokePoint,
        p3: StrokePoint,
        u: Float
    ): StrokePoint {
        val dt01 = sqrt(dist(p0.pos, p1.pos)).coerceAtLeast(1e-3f)
        val dt12 = sqrt(dist(p1.pos, p2.pos)).coerceAtLeast(1e-3f)
        val dt23 = sqrt(dist(p2.pos, p3.pos)).coerceAtLeast(1e-3f)

        val t0 = 0f
        val t1 = t0 + dt01
        val t2 = t1 + dt12
        val t3 = t2 + dt23
        val t = t1 + u * (t2 - t1)

        val a1 = lerpVec(p0.pos, p1.pos, (t - t0) / (t1 - t0))
        val a2 = lerpVec(p1.pos, p2.pos, (t - t1) / (t2 - t1))
        val a3 = lerpVec(p2.pos, p3.pos, (t - t2) / (t3 - t2))

        val b1 = lerpVec(a1, a2, (t - t0) / (t2 - t0))
        val b2 = lerpVec(a2, a3, (t - t1) / (t3 - t1))

        val pos = lerpVec(b1, b2, (t - t1) / (t2 - t1))
        val smoothU = u * u * (3f - 2f * u)
        val widthFactor = p1.widthFactor + (p2.widthFactor - p1.widthFactor) * smoothU
        return StrokePoint(pos = pos, widthFactor = widthFactor)
    }

    private fun lerpVec(a: Vec2, b: Vec2, t: Float): Vec2 {
        return Vec2(
            x = a.x + (b.x - a.x) * t,
            y = a.y + (b.y - a.y) * t
        )
    }

    private fun reflectStart(p1: StrokePoint, p2: StrokePoint): StrokePoint {
        return StrokePoint(
            pos = Vec2(2f * p1.pos.x - p2.pos.x, 2f * p1.pos.y - p2.pos.y),
            widthFactor = p1.widthFactor
        )
    }

    private fun reflectEnd(p1: StrokePoint, p2: StrokePoint): StrokePoint {
        return StrokePoint(
            pos = Vec2(2f * p2.pos.x - p1.pos.x, 2f * p2.pos.y - p1.pos.y),
            widthFactor = p2.widthFactor
        )
    }

    private fun findSpanNeighbor(
        points: List<StrokePoint>,
        startIndex: Int,
        step: Int,
        minSpan: Float
    ): Vec2? {
        val origin = points[startIndex].pos
        var idx = startIndex + step
        var fallback: Vec2? = null
        while (idx in points.indices) {
            val candidate = points[idx].pos
            if (dist(origin, candidate) >= minSpan) return candidate
            fallback = candidate
            idx += step
        }
        return fallback
    }

    private fun cosineAngle(a: Vec2, b: Vec2, c: Vec2): Double? {
        val v1x = (b.x - a.x).toDouble()
        val v1y = (b.y - a.y).toDouble()
        val v2x = (c.x - b.x).toDouble()
        val v2y = (c.y - b.y).toDouble()
        val l1 = hypot(v1x, v1y)
        val l2 = hypot(v2x, v2y)
        if (l1 < 1e-4 || l2 < 1e-4) return null
        return ((v1x * v2x + v1y * v2y) / (l1 * l2)).coerceIn(-1.0, 1.0)
    }

    private fun dist(a: Vec2, b: Vec2): Float {
        return hypot((a.x - b.x).toDouble(), (a.y - b.y).toDouble()).toFloat()
    }
}
