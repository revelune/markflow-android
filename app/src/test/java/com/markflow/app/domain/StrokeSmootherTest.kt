package com.markflow.app.domain

import com.markflow.app.domain.engine.StrokeSmoother
import com.markflow.app.domain.model.Vec2
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class StrokeSmootherTest {

    @Test
    fun filtersSubThresholdJitterSamples() {
        var pts = StrokeSmoother.appendSample(emptyList(), Vec2(10f, 10f), 16L, adaptiveWidth = true)
        pts = StrokeSmoother.appendSample(pts, Vec2(11f, 10.5f), 16L, adaptiveWidth = true)
        assertEquals(1, pts.size)

        pts = StrokeSmoother.appendSample(pts, Vec2(20f, 10f), 16L, adaptiveWidth = true)
        assertEquals(2, pts.size)
    }

    @Test
    fun adaptiveWidthRemainsWithinBoundsForFastAndSlowStrokes() {
        var slow = StrokeSmoother.appendSample(emptyList(), Vec2(0f, 0f), 10L, adaptiveWidth = true)
        slow = StrokeSmoother.appendSample(slow, Vec2(5f, 0f), 80L, adaptiveWidth = true)

        var fast = StrokeSmoother.appendSample(emptyList(), Vec2(0f, 0f), 10L, adaptiveWidth = true)
        fast = StrokeSmoother.appendSample(fast, Vec2(120f, 0f), 8L, adaptiveWidth = true)

        assertTrue(slow.last().widthFactor > fast.last().widthFactor)
        assertTrue(fast.last().widthFactor in 0.78f..1.12f)
        assertTrue(slow.last().widthFactor in 0.78f..1.12f)
    }

    @Test
    fun highlighterKeepsUniformWidthFactor() {
        var pts = StrokeSmoother.appendSample(emptyList(), Vec2(0f, 0f), 10L, adaptiveWidth = false)
        pts = StrokeSmoother.appendSample(pts, Vec2(100f, 0f), 4L, adaptiveWidth = false)
        assertEquals(1f, pts.last().widthFactor, 0.0001f)
    }

    @Test
    fun oneEuroSessionDampsTremorConsistentlyAcrossZoomScales() {
        fun simulateStroke(scale: Float): Float {
            val session = StrokeSmoother.LiveSession()
            var pts = emptyList<com.markflow.app.domain.model.StrokePoint>()
            for (i in 0..30) {
                val x = i * 2.5f * scale
                val tremor = if (i == 0 || i == 30) 0f else if (i % 2 == 0) 2.5f * scale else -2.5f * scale
                pts = session.appendSample(
                    current = pts,
                    rawPos = Vec2(x, 20f * scale + tremor),
                    timestampMs = i * 8L,
                    densityScale = scale,
                    adaptiveWidth = true,
                    stabilizePosition = true
                )
            }
            val center = 20f * scale
            return pts.maxOf { kotlin.math.abs(it.pos.y - center) / scale }
        }

        val devAt1x = simulateStroke(scale = 3.0f)
        val devAt3xZoom = simulateStroke(scale = 1.0f)

        assertTrue("Expected tremor damping < 1.8dp, got $devAt1x", devAt1x < 1.8f)
        assertEquals(devAt1x, devAt3xZoom, 0.2f)
    }
}
