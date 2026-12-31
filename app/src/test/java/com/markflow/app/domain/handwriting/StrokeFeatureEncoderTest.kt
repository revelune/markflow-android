package com.markflow.app.domain.handwriting

import com.markflow.app.domain.model.StrokePoint
import com.markflow.app.domain.model.Vec2
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class StrokeFeatureEncoderTest {

    @Test
    fun encodeForOchwproMatchesExactFiveFeatureConventionAndMask() {
        val strokes = listOf(
            listOf(Vec2(10f, 20f), Vec2(110f, 20f)),
            listOf(Vec2(10f, 120f), Vec2(60f, 220f))
        )
        val encoded = StrokeFeatureEncoder.encodeForOchwpro(strokes, seqLen = 10)
        assertEquals(10 * 5, encoded.features.size)
        assertEquals(10, encoded.mask.size)

        // Valid points = 4, padded = 6
        for (i in 0 until 4) assertTrue(encoded.mask[i])
        for (i in 4 until 10) assertFalse(encoded.mask[i])

        // rangeX = 100, rangeY = 200
        assertEquals(0f, encoded.features[0], 1e-5f)
        assertEquals(0f, encoded.features[1], 1e-5f)
        assertEquals(0f, encoded.features[2], 1e-5f)
        assertEquals(0f, encoded.features[3], 1e-5f)
        assertEquals(1f, encoded.features[4], 1e-5f) // stroke 0 start: pen_down = 1

        // point 1 = (110, 20) -> stroke 0 end: pen_down = 0, dx = 1.0
        assertEquals(1f, encoded.features[5 + 0], 1e-5f)
        assertEquals(1f, encoded.features[5 + 2], 1e-5f)
        assertEquals(0f, encoded.features[5 + 4], 1e-5f)

        // point 2 = (10, 120) -> stroke 1 start: pen_down = 1, dy = 0.5
        assertEquals(0f, encoded.features[10 + 0], 1e-5f)
        assertEquals(0.5f, encoded.features[10 + 1], 1e-5f)
        assertEquals(-1f, encoded.features[10 + 2], 1e-5f)
        assertEquals(0.5f, encoded.features[10 + 3], 1e-5f)
        assertEquals(1f, encoded.features[10 + 4], 1e-5f)

        // point 3 = (60, 220) -> stroke 1 end: pen_down = 0
        assertEquals(0.5f, encoded.features[15 + 0], 1e-5f)
        assertEquals(1f, encoded.features[15 + 1], 1e-5f)
        assertEquals(0f, encoded.features[15 + 4], 1e-5f)
    }

    @Test
    fun selfNeatPairProducesBoundedDeltasAndPreservesCornerFlags() {
        val raw = listOf(
            StrokePoint(Vec2(0f, 0f), 1f),
            StrokePoint(Vec2(40f, 0f), 1f),
            StrokePoint(Vec2(80f, 0f), 1f),
            StrokePoint(Vec2(80f, 40f), 1f),
            StrokePoint(Vec2(80f, 80f), 1f)
        )
        val pair = StrokeFeatureEncoder.buildSelfNeatPair(raw, Random(7L))
        assertNotNull(pair)
        pair!!
        assertEquals(StrokeFeatureEncoder.REFINER_SEQ_LEN * StrokeFeatureEncoder.REFINER_IN_DIM, pair.features.size)
        assertEquals(StrokeFeatureEncoder.REFINER_SEQ_LEN * StrokeFeatureEncoder.REFINER_OUT_DIM, pair.targetDeltas.size)
        assertTrue(pair.cornerMask.first())
        assertTrue(pair.cornerMask.last())
        assertTrue(pair.targetDeltas.all { it in -0.24f..0.24f })
    }
}
