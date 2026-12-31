package com.markflow.app.domain.handwriting

import com.markflow.app.domain.engine.HandwritingOptimizer
import com.markflow.app.domain.model.StrokePoint
import com.markflow.app.domain.model.Vec2
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.sin
import kotlin.random.Random

object StrokeFeatureEncoder {

    const val OCHWPRO_SEQ_LEN = 200
    const val OCHWPRO_FEAT_DIM = 5

    const val REFINER_SEQ_LEN = 32
    const val REFINER_IN_DIM = 8
    const val REFINER_OUT_DIM = 3

    /**
     * Exact match to ximeiorg/ochwpro preprocessing (dataset.py & libochwpro/preprocessing.rs):
     * independent X/Y normalization to [0, 1], dx/dy normalized by rangeX/rangeY,
     * pen_down = 1.0 during stroke and 0.0 on the final point of each stroke.
     */
    fun encodeForOchwpro(
        strokes: List<List<Vec2>>,
        seqLen: Int = OCHWPRO_SEQ_LEN
    ): OchwproInputTensor {
        val nonEmpty = strokes.filter { it.isNotEmpty() }
        val features = FloatArray(seqLen * OCHWPRO_FEAT_DIM)
        val mask = BooleanArray(seqLen)
        if (nonEmpty.isEmpty()) {
            mask[0] = true
            return OchwproInputTensor(features, mask, seqLen)
        }

        val totalPts = nonEmpty.sumOf { it.size }
        val fitted = if (totalPts > seqLen) {
            downsampleStrokesToFit(nonEmpty, seqLen)
        } else {
            nonEmpty
        }

        val xs = ArrayList<Float>(seqLen)
        val ys = ArrayList<Float>(seqLen)
        val penDown = ArrayList<Float>(seqLen)
        for (stroke in fitted) {
            for (p in stroke) {
                if (xs.size >= seqLen) break
                xs.add(p.x)
                ys.add(p.y)
                penDown.add(1f)
            }
            if (penDown.isNotEmpty()) {
                penDown[penDown.lastIndex] = 0f
            }
            if (xs.size >= seqLen) break
        }

        if (xs.isEmpty()) {
            mask[0] = true
            return OchwproInputTensor(features, mask, seqLen)
        }

        var minX = Float.POSITIVE_INFINITY
        var maxX = Float.NEGATIVE_INFINITY
        var minY = Float.POSITIVE_INFINITY
        var maxY = Float.NEGATIVE_INFINITY
        for (i in xs.indices) {
            if (xs[i] < minX) minX = xs[i]
            if (xs[i] > maxX) maxX = xs[i]
            if (ys[i] < minY) minY = ys[i]
            if (ys[i] > maxY) maxY = ys[i]
        }

        val rangeX = max(maxX - minX, 1f)
        val rangeY = max(maxY - minY, 1f)

        var prevX = xs[0]
        var prevY = ys[0]
        for (i in xs.indices) {
            val base = i * OCHWPRO_FEAT_DIM
            features[base] = (xs[i] - minX) / rangeX
            features[base + 1] = (ys[i] - minY) / rangeY
            features[base + 2] = (xs[i] - prevX) / rangeX
            features[base + 3] = (ys[i] - prevY) / rangeY
            features[base + 4] = penDown[i]
            mask[i] = true
            prevX = xs[i]
            prevY = ys[i]
        }
        return OchwproInputTensor(features, mask, seqLen)
    }

    /**
     * Encodes a single stroke into fixed [L=32, C=8] features with aspect-preserving
     * normalization into [-1, 1] so the refiner predicts smooth residual offsets.
     */
    fun encodeSingleStroke(
        points: List<StrokePoint>,
        seqLen: Int = REFINER_SEQ_LEN
    ): NormalizedStrokeEncoding {
        val resampled = resampleFixedCount(points, seqLen)
        val bounds = StrokeBounds.ofPoints(resampled)
        val halfSpan = (max(bounds.width, bounds.height) * 0.5f).coerceAtLeast(1f)
        val cx = bounds.centerX
        val cy = bounds.centerY

        val features = FloatArray(seqLen * REFINER_IN_DIM)
        val baseCoords = FloatArray(seqLen * 2)
        val baseWidths = FloatArray(seqLen)
        val cornerMask = BooleanArray(seqLen)
        cornerMask[0] = true
        cornerMask[seqLen - 1] = true

        val detectedCorners = HandwritingOptimizer.detectCorners(resampled, scale = max(0.35f, halfSpan / 60f))

        for (i in 0 until seqLen) {
            val pt = resampled[i]
            val nx = (pt.pos.x - cx) / halfSpan
            val ny = (pt.pos.y - cy) / halfSpan
            baseCoords[i * 2] = nx
            baseCoords[i * 2 + 1] = ny
            baseWidths[i] = pt.widthFactor

            val prev = resampled[(i - 1).coerceAtLeast(0)].pos
            val next = resampled[(i + 1).coerceAtMost(seqLen - 1)].pos
            val dx = (pt.pos.x - prev.x) / halfSpan
            val dy = (pt.pos.y - prev.y) / halfSpan

            val v1x = pt.pos.x - prev.x
            val v1y = pt.pos.y - prev.y
            val v2x = next.x - pt.pos.x
            val v2y = next.y - pt.pos.y
            val a1 = atan2(v1y.toDouble(), v1x.toDouble())
            val a2 = atan2(v2y.toDouble(), v2x.toDouble())
            val turn = if (i == 0 || i == seqLen - 1) 0.0 else (a2 - a1)

            val off = i * REFINER_IN_DIM
            features[off] = nx
            features[off + 1] = ny
            features[off + 2] = dx * 4f
            features[off + 3] = dy * 4f
            features[off + 4] = sin(turn).toFloat()
            features[off + 5] = cos(turn).toFloat()
            features[off + 6] = i.toFloat() / (seqLen - 1).coerceAtLeast(1).toFloat()
            features[off + 7] = (pt.widthFactor - 1f) * 2f

            if (i < detectedCorners.size && detectedCorners[i]) {
                cornerMask[i] = true
            }
        }

        return NormalizedStrokeEncoding(
            features = features,
            baseCoords = baseCoords,
            baseWidths = baseWidths,
            cornerMask = cornerMask,
            centerX = cx,
            centerY = cy,
            scale = halfSpan,
            resampledPoints = resampled
        )
    }

    /**
     * Generates a self-supervised training pair by perturbing a neat user stroke with
     * realistic finger tremor, slant, and low-frequency bow while leaving target = neat stroke.
     */
    fun buildSelfNeatPair(
        neatPoints: List<StrokePoint>,
        rng: Random
    ): TrainingPair? {
        if (neatPoints.size < 2) return null
        val cleanEnc = encodeSingleStroke(neatPoints, REFINER_SEQ_LEN)
        val n = REFINER_SEQ_LEN

        val tremorAmp = rng.nextFloat() * 0.055f + 0.02f
        val tremorFreq = rng.nextFloat() * 4.5f + 2.5f
        val phase = rng.nextFloat() * (2f * PI.toFloat())
        val slantRad = ((rng.nextFloat() - 0.5f) * 14f * PI / 180.0)
        val cosS = cos(slantRad).toFloat()
        val sinS = sin(slantRad).toFloat()
        val scaleJitterX = 1f + (rng.nextFloat() - 0.5f) * 0.14f
        val scaleJitterY = 1f + (rng.nextFloat() - 0.5f) * 0.14f

        val noisyPts = ArrayList<StrokePoint>(n)
        for (i in 0 until n) {
            val t = i.toFloat() / (n - 1).toFloat()
            val envelope = sin(t * PI).toFloat() // keep endpoints close to real stroke anchor
            val cx = cleanEnc.baseCoords[i * 2]
            val cy = cleanEnc.baseCoords[i * 2 + 1]
            val wobble = sin(t * tremorFreq * 2f * PI.toFloat() + phase) * tremorAmp * envelope
            val microX = (rng.nextFloat() - 0.5f) * 0.024f * envelope
            val microY = (rng.nextFloat() - 0.5f) * 0.024f * envelope
            val sx = cx * scaleJitterX
            val sy = cy * scaleJitterY
            val rx = sx * cosS - sy * sinS + wobble * 0.45f + microX
            val ry = sx * sinS + sy * cosS + wobble + microY
            val noisyW = (cleanEnc.baseWidths[i] + (rng.nextFloat() - 0.5f) * 0.16f).coerceIn(0.55f, 1.15f)
            noisyPts.add(
                StrokePoint(
                    pos = Vec2(cleanEnc.centerX + rx * cleanEnc.scale, cleanEnc.centerY + ry * cleanEnc.scale),
                    widthFactor = noisyW
                )
            )
        }

        val noisyEnc = encodeSingleStroke(noisyPts, n)
        val targetDeltas = FloatArray(n * REFINER_OUT_DIM)
        for (i in 0 until n) {
            val worldCleanX = cleanEnc.centerX + cleanEnc.baseCoords[i * 2] * cleanEnc.scale
            val worldCleanY = cleanEnc.centerY + cleanEnc.baseCoords[i * 2 + 1] * cleanEnc.scale
            val targetNx = (worldCleanX - noisyEnc.centerX) / noisyEnc.scale
            val targetNy = (worldCleanY - noisyEnc.centerY) / noisyEnc.scale
            targetDeltas[i * 3] = (targetNx - noisyEnc.baseCoords[i * 2]).coerceIn(-0.24f, 0.24f)
            targetDeltas[i * 3 + 1] = (targetNy - noisyEnc.baseCoords[i * 2 + 1]).coerceIn(-0.24f, 0.24f)
            targetDeltas[i * 3 + 2] = (cleanEnc.baseWidths[i] - noisyEnc.baseWidths[i]).coerceIn(-0.24f, 0.24f)
        }

        return TrainingPair(
            features = noisyEnc.features,
            baseCoords = noisyEnc.baseCoords,
            targetDeltas = targetDeltas,
            cornerMask = cleanEnc.cornerMask,
            source = TrainingSampleSource.SELF_NEAT
        )
    }

    /**
     * Builds a supervised training pair aligning a user stroke toward a target aligned stroke
     * (e.g. a Make Me a Hanzi median mapped into the user's character bounding box).
     */
    fun buildTargetPair(
        userPoints: List<StrokePoint>,
        targetPoints: List<Vec2>,
        source: TrainingSampleSource = TrainingSampleSource.KAI_TEMPLATE
    ): TrainingPair? {
        if (userPoints.size < 2 || targetPoints.size < 2) return null
        val userEnc = encodeSingleStroke(userPoints, REFINER_SEQ_LEN)
        val targetResampled = resampleFixedVecs(targetPoints, REFINER_SEQ_LEN)
        val deltas = FloatArray(REFINER_SEQ_LEN * REFINER_OUT_DIM)
        for (i in 0 until REFINER_SEQ_LEN) {
            val tNx = (targetResampled[i].x - userEnc.centerX) / userEnc.scale
            val tNy = (targetResampled[i].y - userEnc.centerY) / userEnc.scale
            deltas[i * 3] = (tNx - userEnc.baseCoords[i * 2]).coerceIn(-0.24f, 0.24f)
            deltas[i * 3 + 1] = (tNy - userEnc.baseCoords[i * 2 + 1]).coerceIn(-0.24f, 0.24f)
            deltas[i * 3 + 2] = 0f
        }
        return TrainingPair(
            features = userEnc.features,
            baseCoords = userEnc.baseCoords,
            targetDeltas = deltas,
            cornerMask = userEnc.cornerMask,
            source = source
        )
    }

    fun resampleFixedCount(points: List<StrokePoint>, count: Int): List<StrokePoint> {
        if (points.isEmpty()) return List(count) { StrokePoint(Vec2(0f, 0f), 1f) }
        if (points.size == 1 || count <= 1) return List(count) { points.first() }

        val cumLen = FloatArray(points.size)
        for (i in 1 until points.size) {
            cumLen[i] = cumLen[i - 1] + dist(points[i - 1].pos, points[i].pos)
        }
        val total = cumLen.last()
        if (total < 1e-4f) return List(count) { points.first() }

        val out = ArrayList<StrokePoint>(count)
        var segIdx = 0
        for (i in 0 until count) {
            val target = total * (i.toFloat() / (count - 1).toFloat())
            while (segIdx < points.lastIndex - 1 && cumLen[segIdx + 1] < target) {
                segIdx++
            }
            val segStart = cumLen[segIdx]
            val segEnd = cumLen[segIdx + 1]
            val t = if (segEnd - segStart > 1e-4f) {
                ((target - segStart) / (segEnd - segStart)).coerceIn(0f, 1f)
            } else {
                0f
            }
            val a = points[segIdx]
            val b = points[segIdx + 1]
            out.add(
                StrokePoint(
                    pos = Vec2(
                        x = a.pos.x + (b.pos.x - a.pos.x) * t,
                        y = a.pos.y + (b.pos.y - a.pos.y) * t
                    ),
                    widthFactor = a.widthFactor + (b.widthFactor - a.widthFactor) * t
                )
            )
        }
        return out
    }

    fun resampleFixedVecs(points: List<Vec2>, count: Int): List<Vec2> {
        return resampleFixedCount(points.map { StrokePoint(it, 1f) }, count).map { it.pos }
    }

    private fun downsampleStrokesToFit(
        strokes: List<List<Vec2>>,
        budget: Int
    ): List<List<Vec2>> {
        val total = strokes.sumOf { it.size }.coerceAtLeast(1)
        val result = ArrayList<List<Vec2>>(strokes.size)
        var used = 0
        for (idx in strokes.indices) {
            val stroke = strokes[idx]
            val remainingStrokes = strokes.size - idx
            val minKeep = if (stroke.size >= 2) 2 else 1
            val share = ((stroke.size.toFloat() / total) * budget).toInt()
                .coerceAtLeast(minKeep)
                .coerceAtMost((budget - used - (remainingStrokes - 1) * 1).coerceAtLeast(1))
            val keep = share.coerceAtMost(stroke.size)
            if (keep >= stroke.size) {
                result.add(stroke)
                used += stroke.size
            } else if (keep == 1) {
                result.add(listOf(stroke.first()))
                used += 1
            } else {
                val sampled = ArrayList<Vec2>(keep)
                for (i in 0 until keep) {
                    val srcIdx = ((i.toFloat() / (keep - 1)) * stroke.lastIndex).toInt()
                        .coerceIn(0, stroke.lastIndex)
                    sampled.add(stroke[srcIdx])
                }
                result.add(sampled)
                used += sampled.size
            }
        }
        return result
    }

    private fun dist(a: Vec2, b: Vec2): Float {
        return hypot((a.x - b.x).toDouble(), (a.y - b.y).toDouble()).toFloat()
    }
}
