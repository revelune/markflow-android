package com.markflow.app.domain.handwriting

import com.markflow.app.domain.handwriting.train.AdamWTrainer
import com.markflow.app.domain.handwriting.train.ResidualStrokeNet
import com.markflow.app.domain.handwriting.train.TrainConfig
import com.markflow.app.domain.model.StrokePoint
import com.markflow.app.domain.model.Vec2
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.max
import kotlin.random.Random

class ResidualStrokeNetTest {

    @Test
    fun zeroInitializedHeadProducesExactIdentityOutputAndCheckpointRoundTrips() {
        val net = ResidualStrokeNet(seed = 123L)
        val pair = StrokeFeatureEncoder.buildSelfNeatPair(
            (0..8).map { StrokePoint(Vec2(it * 15f, 30f), 1f) },
            Random(5L)
        )!!
        val out = net.forward(pair.features, ResidualStrokeNet.Activations())
        assertTrue(out.all { abs(it) < 1e-7f })

        val bytes = net.toBytes()
        val restored = ResidualStrokeNet.fromBytes(bytes)
        assertNotNull(restored)
        assertEquals(net.params.size, restored!!.params.size)
        for (i in net.params.indices) {
            assertEquals(net.params[i], restored.params[i], 0f)
        }
    }

    @Test
    fun analyticalBackwardMatchesFiniteDifferenceAcrossAllLayers() {
        val net = ResidualStrokeNet(seed = 17L)
        val rng = Random(99L)
        // Perturb head non-zero so gradients flow strongly through every ResBlock and InputProj.
        for (i in net.params.size - 150 until net.params.size) {
            net.params[i] = (rng.nextFloat() - 0.5f) * 0.25f
        }

        val pair = StrokeFeatureEncoder.buildSelfNeatPair(
            (0..10).map { StrokePoint(Vec2(it * 10f, if (it < 5) 0f else (it - 5) * 12f), 1f) },
            rng
        )!!
        val config = TrainConfig(smoothnessWeight = 0.08f, cornerWeight = 0.6f)
        val cache = ResidualStrokeNet.Activations()
        val scratch = ResidualStrokeNet.ScratchGrads()
        val dummyGrad = FloatArray(ResidualStrokeNet.SEQ_LEN * ResidualStrokeNet.OUT_DIM)

        scratch.zeroGrads()
        val pred = net.forward(pair.features, cache)
        AdamWTrainer.computeLossAndGrad(pred, pair, config, scratch.dOut)
        net.backwardAccumulate(pair.features, cache, scratch)

        // Spot-check parameters spread across InputProj, Block 0, Block 1, and Head.
        val sampleIndices = listOf(0, 7, 150, 440, 620, 1200, 5600, 10200, 15000, net.params.size - 10, net.params.size - 1)
        val eps = 2e-3f
        for (idx in sampleIndices) {
            val orig = net.params[idx]
            net.params[idx] = orig + eps
            val lp = AdamWTrainer.computeLossAndGrad(net.forward(pair.features, cache), pair, config, dummyGrad)
            net.params[idx] = orig - eps
            val lm = AdamWTrainer.computeLossAndGrad(net.forward(pair.features, cache), pair, config, dummyGrad)
            net.params[idx] = orig

            val numGrad = (lp - lm) / (2f * eps)
            val anaGrad = scratch.grads[idx]
            val denom = max(1e-3f, max(abs(numGrad), abs(anaGrad)))
            val relErr = abs(numGrad - anaGrad) / denom
            assertTrue(
                "Grad mismatch at param[$idx]: num=$numGrad ana=$anaGrad relErr=$relErr",
                relErr < 0.03f
            )
        }
    }
}
