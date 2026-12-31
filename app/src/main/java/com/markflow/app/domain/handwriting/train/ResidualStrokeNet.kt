package com.markflow.app.domain.handwriting.train

import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.sqrt
import kotlin.math.tanh
import kotlin.random.Random

/**
 * Compact pure-Kotlin residual 1D stroke refiner network (~19.9K params, ~80 KB FP32).
 * Architecture:
 *   Input [L=32, C=8]
 *     -> Linear(8 -> 48)
 *     -> 2 x ResBlock(DepthwiseConv1d(k=5, pad=2) -> GELU -> Linear(48 -> 96) -> GELU -> Linear(96 -> 48) + skip)
 *     -> Zero-initialized Linear(48 -> 3) -> MAX_DELTA * tanh(...)
 * Zero-initialized head ensures epoch 0 equals the identity (original stroke).
 */
class ResidualStrokeNet(
    seed: Long = 42L
) {
    val params = FloatArray(TOTAL_PARAMS)

    init {
        initWeights(Random(seed))
    }

    private fun initWeights(rng: Random) {
        fun xavier(offset: Int, fanIn: Int, fanOut: Int, gain: Float = 1f) {
            val limit = gain * sqrt(6f / (fanIn + fanOut).toFloat())
            val count = fanIn * fanOut
            for (i in 0 until count) {
                params[offset + i] = (rng.nextFloat() * 2f - 1f) * limit
            }
        }
        xavier(IN_W, IN_DIM, HIDDEN, gain = 1.0f)
        for (b in 0 until NUM_BLOCKS) {
            val bo = blockOffset(b)
            val dwLimit = sqrt(1f / (KERNEL * 2f))
            for (i in 0 until HIDDEN * KERNEL) {
                params[bo + DW_W + i] = (rng.nextFloat() * 2f - 1f) * dwLimit
            }
            xavier(bo + M1_W, HIDDEN, MLP_MID, gain = 1.0f)
            xavier(bo + M2_W, MLP_MID, HIDDEN, gain = 0.5f)
        }
        // Head weights and biases remain strictly 0f for identity initialization.
    }

    fun copyFrom(other: ResidualStrokeNet) {
        other.params.copyInto(params)
    }

    fun cloneNet(): ResidualStrokeNet {
        val copy = ResidualStrokeNet(seed = 0L)
        params.copyInto(copy.params)
        return copy
    }

    /**
     * Reusable forward activation cache for backpropagation with zero per-step heap churn.
     */
    class Activations {
        val h0 = FloatArray(SEQ_LEN * HIDDEN)
        val blockIn = Array(NUM_BLOCKS) { FloatArray(SEQ_LEN * HIDDEN) }
        val dwPre = Array(NUM_BLOCKS) { FloatArray(SEQ_LEN * HIDDEN) }
        val dwAct = Array(NUM_BLOCKS) { FloatArray(SEQ_LEN * HIDDEN) }
        val m1Pre = Array(NUM_BLOCKS) { FloatArray(SEQ_LEN * MLP_MID) }
        val m1Act = Array(NUM_BLOCKS) { FloatArray(SEQ_LEN * MLP_MID) }
        val hFinal = FloatArray(SEQ_LEN * HIDDEN)
        val rawOut = FloatArray(SEQ_LEN * OUT_DIM)
        val tanhOut = FloatArray(SEQ_LEN * OUT_DIM)
        val output = FloatArray(SEQ_LEN * OUT_DIM)
    }

    class ScratchGrads {
        val grads = FloatArray(TOTAL_PARAMS)
        val dOut = FloatArray(SEQ_LEN * OUT_DIM)
        val dRaw = FloatArray(SEQ_LEN * OUT_DIM)
        val dH = FloatArray(SEQ_LEN * HIDDEN)
        val dBlockOut = FloatArray(SEQ_LEN * HIDDEN)
        val dM1Act = FloatArray(SEQ_LEN * MLP_MID)
        val dM1Pre = FloatArray(SEQ_LEN * MLP_MID)
        val dDwAct = FloatArray(SEQ_LEN * HIDDEN)
        val dDwPre = FloatArray(SEQ_LEN * HIDDEN)

        fun zeroGrads() {
            grads.fill(0f)
        }
    }

    fun forward(features: FloatArray, cache: Activations): FloatArray {
        // 1. Input projection: [L, IN_DIM] -> [L, HIDDEN]
        linearForward(features, IN_W, IN_B, IN_DIM, HIDDEN, cache.h0)

        var current = cache.h0
        for (b in 0 until NUM_BLOCKS) {
            val bo = blockOffset(b)
            val bIn = cache.blockIn[b]
            current.copyInto(bIn)

            // Depthwise Conv1D (k=5, pad=2) + GELU
            val dwPre = cache.dwPre[b]
            val dwAct = cache.dwAct[b]
            val wOff = bo + DW_W
            val bOff = bo + DW_B
            for (t in 0 until SEQ_LEN) {
                val baseOut = t * HIDDEN
                for (c in 0 until HIDDEN) {
                    var sum = params[bOff + c]
                    val kBase = wOff + c * KERNEL
                    for (k in 0 until KERNEL) {
                        val srcT = t + k - HALF_K
                        if (srcT in 0 until SEQ_LEN) {
                            sum += bIn[srcT * HIDDEN + c] * params[kBase + k]
                        }
                    }
                    dwPre[baseOut + c] = sum
                    dwAct[baseOut + c] = gelu(sum)
                }
            }

            // MLP1: HIDDEN -> MLP_MID + GELU
            linearForward(dwAct, bo + M1_W, bo + M1_B, HIDDEN, MLP_MID, cache.m1Pre[b])
            val m1Pre = cache.m1Pre[b]
            val m1Act = cache.m1Act[b]
            for (i in m1Pre.indices) {
                m1Act[i] = gelu(m1Pre[i])
            }

            // MLP2: MLP_MID -> HIDDEN + skip residual
            val targetOut = if (b == NUM_BLOCKS - 1) cache.hFinal else cache.blockIn[b + 1]
            linearForward(m1Act, bo + M2_W, bo + M2_B, MLP_MID, HIDDEN, targetOut)
            for (i in targetOut.indices) {
                targetOut[i] += bIn[i]
            }
            current = targetOut
        }

        // Head: HIDDEN -> OUT_DIM + MAX_DELTA * tanh
        linearForward(cache.hFinal, HEAD_W, HEAD_B, HIDDEN, OUT_DIM, cache.rawOut)
        for (i in cache.rawOut.indices) {
            val th = tanh(cache.rawOut[i].toDouble()).toFloat()
            cache.tanhOut[i] = th
            cache.output[i] = MAX_DELTA * th
        }
        return cache.output
    }

    /**
     * Accumulates gradients from dOutput ([L * OUT_DIM]) into [scratch.grads].
     * Caller zeroes [scratch.grads] once per batch and sets [scratch.dOut].
     */
    fun backwardAccumulate(
        features: FloatArray,
        cache: Activations,
        scratch: ScratchGrads
    ) {
        val grads = scratch.grads

        // Backprop through MAX_DELTA * tanh
        for (i in scratch.dRaw.indices) {
            val th = cache.tanhOut[i]
            scratch.dRaw[i] = scratch.dOut[i] * MAX_DELTA * (1f - th * th)
        }

        // Backprop Head Linear
        scratch.dH.fill(0f)
        linearBackwardAccumulate(
            x = cache.hFinal,
            dY = scratch.dRaw,
            wOff = HEAD_W,
            bOff = HEAD_B,
            inDim = HIDDEN,
            outDim = OUT_DIM,
            grads = grads,
            dXOut = scratch.dH
        )

        // Backprop ResBlocks in reverse order
        for (b in NUM_BLOCKS - 1 downTo 0) {
            val bo = blockOffset(b)
            scratch.dH.copyInto(scratch.dBlockOut)

            // Backprop MLP2: adds into dM1Act
            scratch.dM1Act.fill(0f)
            linearBackwardAccumulate(
                x = cache.m1Act[b],
                dY = scratch.dBlockOut,
                wOff = bo + M2_W,
                bOff = bo + M2_B,
                inDim = MLP_MID,
                outDim = HIDDEN,
                grads = grads,
                dXOut = scratch.dM1Act
            )

            // Backprop GELU1
            val m1Pre = cache.m1Pre[b]
            for (i in scratch.dM1Pre.indices) {
                scratch.dM1Pre[i] = scratch.dM1Act[i] * geluGrad(m1Pre[i])
            }

            // Backprop MLP1
            scratch.dDwAct.fill(0f)
            linearBackwardAccumulate(
                x = cache.dwAct[b],
                dY = scratch.dM1Pre,
                wOff = bo + M1_W,
                bOff = bo + M1_B,
                inDim = HIDDEN,
                outDim = MLP_MID,
                grads = grads,
                dXOut = scratch.dDwAct
            )

            // Backprop Depthwise GELU
            val dwPre = cache.dwPre[b]
            for (i in scratch.dDwPre.indices) {
                scratch.dDwPre[i] = scratch.dDwAct[i] * geluGrad(dwPre[i])
            }

            // Backprop Depthwise Conv1D (skip path already holds dH!)
            val bIn = cache.blockIn[b]
            val dwWOff = bo + DW_W
            val dwBOff = bo + DW_B
            for (t in 0 until SEQ_LEN) {
                val baseY = t * HIDDEN
                for (c in 0 until HIDDEN) {
                    val dy = scratch.dDwPre[baseY + c]
                    grads[dwBOff + c] += dy
                    val kBase = dwWOff + c * KERNEL
                    for (k in 0 until KERNEL) {
                        val srcT = t + k - HALF_K
                        if (srcT in 0 until SEQ_LEN) {
                            val srcIdx = srcT * HIDDEN + c
                            grads[kBase + k] += bIn[srcIdx] * dy
                            scratch.dH[srcIdx] += params[kBase + k] * dy
                        }
                    }
                }
            }
        }

        // Backprop InputProj (no dX needed for input features)
        linearBackwardNoDX(
            x = features,
            dY = scratch.dH,
            wOff = IN_W,
            bOff = IN_B,
            inDim = IN_DIM,
            outDim = HIDDEN,
            grads = grads
        )
    }

    private fun linearForward(
        x: FloatArray,
        wOff: Int,
        bOff: Int,
        inDim: Int,
        outDim: Int,
        out: FloatArray
    ) {
        for (t in 0 until SEQ_LEN) {
            val xBase = t * inDim
            val yBase = t * outDim
            for (o in 0 until outDim) {
                var sum = params[bOff + o]
                val wRow = wOff + o * inDim
                for (i in 0 until inDim) {
                    sum += x[xBase + i] * params[wRow + i]
                }
                out[yBase + o] = sum
            }
        }
    }

    private fun linearBackwardAccumulate(
        x: FloatArray,
        dY: FloatArray,
        wOff: Int,
        bOff: Int,
        inDim: Int,
        outDim: Int,
        grads: FloatArray,
        dXOut: FloatArray
    ) {
        for (t in 0 until SEQ_LEN) {
            val xBase = t * inDim
            val yBase = t * outDim
            for (o in 0 until outDim) {
                val dy = dY[yBase + o]
                grads[bOff + o] += dy
                val wRow = wOff + o * inDim
                for (i in 0 until inDim) {
                    grads[wRow + i] += dy * x[xBase + i]
                    dXOut[xBase + i] += dy * params[wRow + i]
                }
            }
        }
    }

    private fun linearBackwardNoDX(
        x: FloatArray,
        dY: FloatArray,
        wOff: Int,
        bOff: Int,
        inDim: Int,
        outDim: Int,
        grads: FloatArray
    ) {
        for (t in 0 until SEQ_LEN) {
            val xBase = t * inDim
            val yBase = t * outDim
            for (o in 0 until outDim) {
                val dy = dY[yBase + o]
                grads[bOff + o] += dy
                val wRow = wOff + o * inDim
                for (i in 0 until inDim) {
                    grads[wRow + i] += dy * x[xBase + i]
                }
            }
        }
    }

    fun toBytes(): ByteArray {
        val buf = ByteBuffer.allocate(12 + params.size * 4).order(ByteOrder.LITTLE_ENDIAN)
        buf.put('M'.code.toByte())
        buf.put('F'.code.toByte())
        buf.put('W'.code.toByte())
        buf.put('T'.code.toByte())
        buf.putInt(FORMAT_VERSION)
        buf.putInt(params.size)
        for (v in params) {
            buf.putFloat(v)
        }
        return buf.array()
    }

    companion object {
        const val SEQ_LEN = 32
        const val IN_DIM = 8
        const val HIDDEN = 48
        const val MLP_MID = 96
        const val KERNEL = 5
        const val HALF_K = KERNEL / 2
        const val NUM_BLOCKS = 2
        const val OUT_DIM = 3
        const val MAX_DELTA = 0.24f

        private const val FORMAT_VERSION = 1
        private const val GELU_C = 0.79788456f // sqrt(2/pi)
        private const val GELU_K = 0.044715f

        // InputProj layout
        private const val IN_W = 0
        private const val IN_B = IN_W + HIDDEN * IN_DIM
        private const val BLOCKS_START = IN_B + HIDDEN

        // Per-block layout
        private const val DW_W = 0
        private const val DW_B = DW_W + HIDDEN * KERNEL
        private const val M1_W = DW_B + HIDDEN
        private const val M1_B = M1_W + MLP_MID * HIDDEN
        private const val M2_W = M1_B + MLP_MID
        private const val M2_B = M2_W + HIDDEN * MLP_MID
        private const val BLOCK_SIZE = M2_B + HIDDEN

        // Head layout
        private const val HEAD_W = BLOCKS_START + NUM_BLOCKS * BLOCK_SIZE
        private const val HEAD_B = HEAD_W + OUT_DIM * HIDDEN
        const val TOTAL_PARAMS = HEAD_B + OUT_DIM

        private fun blockOffset(blockIdx: Int): Int = BLOCKS_START + blockIdx * BLOCK_SIZE

        private fun gelu(z: Float): Float {
            val z3 = z * z * z
            val u = GELU_C * (z + GELU_K * z3)
            val th = tanh(u.toDouble()).toFloat()
            return 0.5f * z * (1f + th)
        }

        private fun geluGrad(z: Float): Float {
            val z2 = z * z
            val u = GELU_C * (z + GELU_K * z * z2)
            val th = tanh(u.toDouble()).toFloat()
            val duDz = GELU_C * (1f + 3f * GELU_K * z2)
            return 0.5f * (1f + th) + 0.5f * z * (1f - th * th) * duDz
        }

        fun fromBytes(bytes: ByteArray): ResidualStrokeNet? {
            if (bytes.size < 12) return null
            val buf = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
            if (buf.get() != 'M'.code.toByte() ||
                buf.get() != 'F'.code.toByte() ||
                buf.get() != 'W'.code.toByte() ||
                buf.get() != 'T'.code.toByte()
            ) return null
            val version = buf.int
            val count = buf.int
            if (version != FORMAT_VERSION || count != TOTAL_PARAMS || bytes.size != 12 + count * 4) {
                return null
            }
            val net = ResidualStrokeNet(seed = 0L)
            for (i in 0 until count) {
                net.params[i] = buf.float
            }
            return net
        }
    }
}
