package com.markflow.app.domain.handwriting

import com.markflow.app.domain.model.StrokePoint
import com.markflow.app.domain.model.Vec2
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

data class MorphResult(
    val strokes: List<List<StrokePoint>>,
    val alignedTargetsWorld: List<List<Vec2>>
)

/**
 * Aligns recognized user character clusters against Make Me a Hanzi median skeletons using
 * Sakoe-Chiba constrained DTW and blends smoothly by [kaiBlendAlpha] (0 = user, 1 = standard Kai).
 * Automatically returns null (safe fallback) when confidence is low, stroke counts mismatch,
 * or alignment error indicates cursive/wrong-order writing.
 */
object SkeletonMorphBeautifier {

    const val MIN_CONFIDENCE_FOR_MORPH = 0.55f
    private const val ALIGN_POINTS = 28
    private const val MAX_MEAN_DTW_DIST = 0.34f
    private const val DTW_BAND_RATIO = 0.30f

    fun alignAndBlend(
        userStrokes: List<List<StrokePoint>>,
        confidence: Float,
        templateMedians: List<List<Vec2>>?,
        kaiBlendAlpha: Float,
        characterBounds: StrokeBounds
    ): MorphResult? {
        if (templateMedians.isNullOrEmpty() || userStrokes.isEmpty()) return null
        if (confidence < MIN_CONFIDENCE_FOR_MORPH) return null
        if (userStrokes.size != templateMedians.size) return null

        val tplAll = templateMedians.flatten()
        if (tplAll.isEmpty()) return null
        val tplBounds = StrokeBounds.ofVecs(tplAll)
        val userXf = CharSegmenter.squareTransform(characterBounds)
        val tplXf = CharSegmenter.squareTransform(tplBounds)

        val alpha = kaiBlendAlpha.coerceIn(0f, 1f)
        val blendedStrokes = ArrayList<List<StrokePoint>>(userStrokes.size)
        val alignedTargetsWorld = ArrayList<List<Vec2>>(userStrokes.size)

        for (s in userStrokes.indices) {
            val rawStroke = userStrokes[s]
            val tplStroke = templateMedians[s]
            if (rawStroke.size < 2 || tplStroke.size < 2) return null

            val userResampled = StrokeFeatureEncoder.resampleFixedCount(rawStroke, ALIGN_POINTS)
            val userUnit = userResampled.map { userXf.toUnit(it.pos) }
            val tplUnitRaw = StrokeFeatureEncoder.resampleFixedVecs(tplStroke, ALIGN_POINTS).map { tplXf.toUnit(it) }

            // Handle accidental reversed stroke direction cleanly by checking forward vs reverse DTW cost.
            val fwd = alignWithDtw(userUnit, tplUnitRaw)
            val revTpl = tplUnitRaw.asReversed()
            val rev = alignWithDtw(userUnit, revTpl)

            val best = if (fwd.meanDist <= rev.meanDist) fwd else rev
            if (best.meanDist > MAX_MEAN_DTW_DIST) {
                return null
            }

            val alignedWorld = ArrayList<Vec2>(ALIGN_POINTS)
            val morphed = ArrayList<StrokePoint>(ALIGN_POINTS)
            for (i in 0 until ALIGN_POINTS) {
                val uPt = userResampled[i]
                val tUnit = best.alignedTemplate[i]
                val tWorld = userXf.toWorld(tUnit)
                alignedWorld.add(tWorld)
                morphed.add(
                    StrokePoint(
                        pos = Vec2(
                            x = uPt.pos.x + (tWorld.x - uPt.pos.x) * alpha,
                            y = uPt.pos.y + (tWorld.y - uPt.pos.y) * alpha
                        ),
                        widthFactor = uPt.widthFactor
                    )
                )
            }
            blendedStrokes.add(morphed)
            alignedTargetsWorld.add(alignedWorld)
        }

        return MorphResult(
            strokes = blendedStrokes,
            alignedTargetsWorld = alignedTargetsWorld
        )
    }

    private data class DtwAlignment(
        val alignedTemplate: List<Vec2>,
        val meanDist: Float
    )

    private fun alignWithDtw(
        user: List<Vec2>,
        template: List<Vec2>
    ): DtwAlignment {
        val n = user.size
        val m = template.size
        val band = max(4, (max(n, m) * DTW_BAND_RATIO).toInt())
        val inf = 1e9f
        val dp = Array(n + 1) { FloatArray(m + 1) { inf } }
        val prevI = Array(n + 1) { IntArray(m + 1) { -1 } }
        val prevJ = Array(n + 1) { IntArray(m + 1) { -1 } }
        dp[0][0] = 0f

        for (i in 1..n) {
            val jStart = max(1, i - band)
            val jEnd = min(m, i + band)
            for (j in jStart..jEnd) {
                val cost = dist(user[i - 1], template[j - 1])
                var bestPrev = dp[i - 1][j - 1]
                var bi = i - 1
                var bj = j - 1
                if (dp[i - 1][j] < bestPrev) {
                    bestPrev = dp[i - 1][j]
                    bi = i - 1
                    bj = j
                }
                if (dp[i][j - 1] < bestPrev) {
                    bestPrev = dp[i][j - 1]
                    bi = i
                    bj = j - 1
                }
                dp[i][j] = cost + bestPrev
                prevI[i][j] = bi
                prevJ[i][j] = bj
            }
        }

        // Backtrack to collect warped template points mapped to each user index i.
        val sumX = FloatArray(n)
        val sumY = FloatArray(n)
        val cnt = IntArray(n)

        var ci = n
        var cj = m
        var pathLen = 0
        while (ci > 0 && cj > 0) {
            val ui = ci - 1
            val ti = cj - 1
            sumX[ui] += template[ti].x
            sumY[ui] += template[ti].y
            cnt[ui] += 1
            pathLen += 1

            val pi = prevI[ci][cj]
            val pj = prevJ[ci][cj]
            if (pi < 0 || pj < 0) break
            ci = pi
            cj = pj
        }

        val aligned = ArrayList<Vec2>(n)
        var lastValid = template.first()
        for (i in 0 until n) {
            val pt = if (cnt[i] > 0) {
                Vec2(sumX[i] / cnt[i], sumY[i] / cnt[i]).also { lastValid = it }
            } else {
                lastValid
            }
            aligned.add(pt)
        }
        val totalCost = dp[n][m]
        val meanDist = if (pathLen > 0 && totalCost < inf * 0.5f) {
            totalCost / pathLen.toFloat()
        } else {
            Float.MAX_VALUE
        }
        return DtwAlignment(alignedTemplate = aligned, meanDist = meanDist)
    }

    private fun dist(a: Vec2, b: Vec2): Float {
        return hypot((a.x - b.x).toDouble(), (a.y - b.y).toDouble()).toFloat()
    }
}
