package com.markflow.app.domain.handwriting.train

import com.markflow.app.domain.handwriting.TrainMetrics
import com.markflow.app.domain.handwriting.TrainProgress
import com.markflow.app.domain.handwriting.TrainingPair
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sqrt
import kotlin.random.Random

data class TrainConfig(
    val epochs: Int = 32,
    val batchSize: Int = 16,
    val learningRate: Float = 6e-3f,
    val minLearningRate: Float = 5e-4f,
    val weightDecay: Float = 1e-4f,
    val smoothnessWeight: Float = 0.08f,
    val cornerWeight: Float = 0.6f,
    val widthLossWeight: Float = 0.25f,
    val valSplitRatio: Float = 0.15f,
    val gradClipNorm: Float = 1.0f
)

data class TrainOutcome(
    val trainedNet: ResidualStrokeNet,
    val metrics: TrainMetrics
)

interface StrokeTrainerBackend {
    val backendName: String

    suspend fun train(
        baseNet: ResidualStrokeNet?,
        pairs: List<TrainingPair>,
        config: TrainConfig,
        nextModelVersion: Int,
        onProgress: (TrainProgress) -> Unit
    ): TrainOutcome
}

/**
 * Pure-Kotlin AdamW trainer with cosine LR decay, gradient clipping, second-difference
 * smoothness regularization, and sharp-corner anchoring.
 */
class AdamWTrainer(
    private val seed: Long = 2026L
) : StrokeTrainerBackend {

    override val backendName: String = "Kotlin CPU (AdamW)"

    override suspend fun train(
        baseNet: ResidualStrokeNet?,
        pairs: List<TrainingPair>,
        config: TrainConfig,
        nextModelVersion: Int,
        onProgress: (TrainProgress) -> Unit
    ): TrainOutcome {
        require(pairs.isNotEmpty()) { "Training pairs must not be empty" }

        val startMs = System.currentTimeMillis()
        val net = baseNet?.cloneNet() ?: ResidualStrokeNet(seed = seed)
        val bestNet = net.cloneNet()

        val rng = Random(seed)
        val shuffledIndices = pairs.indices.shuffled(rng)
        val valCount = if (pairs.size >= 8) {
            (pairs.size * config.valSplitRatio).toInt().coerceAtLeast(2).coerceAtMost(pairs.size / 3)
        } else {
            0
        }
        val valPairs = shuffledIndices.take(valCount).map { pairs[it] }
        val trainPairs = if (valCount > 0) shuffledIndices.drop(valCount).map { pairs[it] } else pairs

        val paramCount = ResidualStrokeNet.TOTAL_PARAMS
        val m = FloatArray(paramCount)
        val v = FloatArray(paramCount)
        val beta1 = 0.9f
        val beta2 = 0.999f
        val eps = 1e-8f

        val activations = ResidualStrokeNet.Activations()
        val scratch = ResidualStrokeNet.ScratchGrads()

        var step = 0
        var bestValLoss = Float.POSITIVE_INFINITY
        var lastTrainLoss = 0f
        val lossHistory = ArrayList<Float>(config.epochs)

        for (epoch in 1..config.epochs) {
            currentCoroutineContext().ensureActive()

            val progress = (epoch - 1).toFloat() / (config.epochs - 1).coerceAtLeast(1).toFloat()
            val lr = config.minLearningRate +
                0.5f * (config.learningRate - config.minLearningRate) * (1f + cos(PI * progress).toFloat())

            val order = trainPairs.indices.shuffled(rng)
            var epochLossSum = 0f
            var batchStart = 0

            while (batchStart < order.size) {
                currentCoroutineContext().ensureActive()
                val batchEnd = (batchStart + config.batchSize).coerceAtMost(order.size)
                val bSize = batchEnd - batchStart
                scratch.zeroGrads()

                var batchLoss = 0f
                for (bi in batchStart until batchEnd) {
                    val sample = trainPairs[order[bi]]
                    val pred = net.forward(sample.features, activations)
                    batchLoss += computeLossAndGrad(
                        pred = pred,
                        pair = sample,
                        config = config,
                        dOut = scratch.dOut
                    )
                    net.backwardAccumulate(sample.features, activations, scratch)
                }

                val invBatch = 1f / bSize.toFloat()
                epochLossSum += batchLoss

                var gradNormSq = 0.0
                for (i in 0 until paramCount) {
                    val g = scratch.grads[i] * invBatch
                    scratch.grads[i] = g
                    gradNormSq += (g * g).toDouble()
                }
                val gradNorm = sqrt(gradNormSq).toFloat()
                val clipScale = if (gradNorm > config.gradClipNorm) {
                    config.gradClipNorm / gradNorm
                } else {
                    1f
                }

                step += 1
                val bc1 = 1f - beta1.pow(step)
                val bc2 = 1f - beta2.pow(step)

                for (i in 0 until paramCount) {
                    val g = scratch.grads[i] * clipScale
                    val mi = beta1 * m[i] + (1f - beta1) * g
                    val vi = beta2 * v[i] + (1f - beta2) * g * g
                    m[i] = mi
                    v[i] = vi
                    val mHat = mi / bc1
                    val vHat = vi / bc2
                    val decayed = net.params[i] * (1f - lr * config.weightDecay)
                    net.params[i] = decayed - lr * (mHat / (sqrt(vHat) + eps))
                }

                batchStart = batchEnd
            }

            lastTrainLoss = epochLossSum / trainPairs.size.toFloat()
            val valLoss = if (valPairs.isNotEmpty()) {
                evaluateLoss(net, valPairs, config, activations)
            } else {
                lastTrainLoss
            }

            if (valLoss <= bestValLoss) {
                bestValLoss = valLoss
                bestNet.copyFrom(net)
            }
            lossHistory.add(valLoss)

            onProgress(
                TrainProgress(
                    epoch = epoch,
                    totalEpochs = config.epochs,
                    trainLoss = lastTrainLoss,
                    valLoss = valLoss,
                    elapsedMs = (System.currentTimeMillis() - startMs).coerceAtLeast(1L),
                    isRunning = epoch < config.epochs
                )
            )
        }

        val elapsed = (System.currentTimeMillis() - startMs).coerceAtLeast(1L)
        return TrainOutcome(
            trainedNet = bestNet,
            metrics = TrainMetrics(
                epochsRun = config.epochs,
                finalTrainLoss = lastTrainLoss,
                bestValLoss = bestValLoss,
                sampleCount = pairs.size,
                elapsedMs = elapsed,
                modelVersion = nextModelVersion,
                lossHistory = lossHistory
            )
        )
    }

    private fun evaluateLoss(
        net: ResidualStrokeNet,
        pairs: List<TrainingPair>,
        config: TrainConfig,
        activations: ResidualStrokeNet.Activations
    ): Float {
        val dummyGrad = FloatArray(ResidualStrokeNet.SEQ_LEN * ResidualStrokeNet.OUT_DIM)
        var sum = 0f
        for (pair in pairs) {
            val pred = net.forward(pair.features, activations)
            sum += computeLossAndGrad(pred, pair, config, dummyGrad)
        }
        return sum / pairs.size.toFloat().coerceAtLeast(1f)
    }

    companion object {
        /**
         * Computes composite loss and writes exact dLoss/dPred into [dOut].
         * Exposed internally so numerical gradient verification tests can validate every term.
         */
        internal fun computeLossAndGrad(
            pred: FloatArray,
            pair: TrainingPair,
            config: TrainConfig,
            dOut: FloatArray
        ): Float {
            dOut.fill(0f)
            val seqLen = ResidualStrokeNet.SEQ_LEN
            val invLen = 1f / seqLen.toFloat()
            var loss = 0f

            // 1. Position MSE + corner anchor bonus + width MSE
            for (i in 0 until seqLen) {
                val base = i * 3
                val cornerMult = if (i < pair.cornerMask.size && pair.cornerMask[i]) {
                    1f + config.cornerWeight
                } else {
                    1f
                }

                val ex = pred[base] - pair.targetDeltas[base]
                val ey = pred[base + 1] - pair.targetDeltas[base + 1]
                val ew = pred[base + 2] - pair.targetDeltas[base + 2]

                loss += (cornerMult * (ex * ex + ey * ey) + config.widthLossWeight * ew * ew) * invLen
                dOut[base] += 2f * cornerMult * ex * invLen
                dOut[base + 1] += 2f * cornerMult * ey * invLen
                dOut[base + 2] += 2f * config.widthLossWeight * ew * invLen
            }

            // 2. Second-difference smoothness regularization on predicted curve (base + delta)
            if (config.smoothnessWeight > 0f && seqLen >= 3) {
                val invSmooth = 1f / (seqLen - 2).toFloat()
                val coeff = config.smoothnessWeight * invSmooth
                for (i in 1 until seqLen - 1) {
                    val m1 = (i - 1) * 2
                    val c0 = i * 2
                    val p1 = (i + 1) * 2

                    val oM1 = (i - 1) * 3
                    val o0 = i * 3
                    val oP1 = (i + 1) * 3

                    val xM1 = pair.baseCoords[m1] + pred[oM1]
                    val x0 = pair.baseCoords[c0] + pred[o0]
                    val xP1 = pair.baseCoords[p1] + pred[oP1]
                    val d2x = xM1 - 2f * x0 + xP1

                    val yM1 = pair.baseCoords[m1 + 1] + pred[oM1 + 1]
                    val y0 = pair.baseCoords[c0 + 1] + pred[o0 + 1]
                    val yP1 = pair.baseCoords[p1 + 1] + pred[oP1 + 1]
                    val d2y = yM1 - 2f * y0 + yP1

                    loss += coeff * (d2x * d2x + d2y * d2y)
                    val gx = 2f * coeff * d2x
                    val gy = 2f * coeff * d2y

                    dOut[oM1] += gx
                    dOut[o0] -= 2f * gx
                    dOut[oP1] += gx

                    dOut[oM1 + 1] += gy
                    dOut[o0 + 1] -= 2f * gy
                    dOut[oP1 + 1] += gy
                }
            }

            return loss
        }
    }
}
