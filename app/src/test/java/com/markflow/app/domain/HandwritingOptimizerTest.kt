package com.markflow.app.domain

import com.markflow.app.domain.engine.EraserEngine
import com.markflow.app.domain.engine.HandwritingOptimizer
import com.markflow.app.domain.model.StrokePoint
import com.markflow.app.domain.model.Vec2
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

class HandwritingOptimizerTest {

    @Test
    fun reducesJitterWhileKeepingEndpointsAnchored() {
        val raw = (0..18).map { i ->
            val x = i * 10f
            val jitterY = if (i == 0 || i == 18) 0f else if (i % 2 == 0) 6f else -6f
            StrokePoint(Vec2(x, 50f + jitterY), 1f)
        }

        val optimized = HandwritingOptimizer.optimize(raw)
        assertEquals(0f, optimized.first().pos.x, 0.5f)
        assertEquals(50f, optimized.first().pos.y, 0.5f)
        assertEquals(180f, optimized.last().pos.x, 0.5f)
        assertEquals(50f, optimized.last().pos.y, 0.5f)

        val maxDeviationAfter = optimized.maxOf { abs(it.pos.y - 50f) }
        assertTrue("Expected smoothed deviation < 4f, got $maxDeviationAfter", maxDeviationAfter < 4f)
    }

    @Test
    fun preservesSharpCornerInHorizontalVerticalStroke() {
        val raw = listOf(
            StrokePoint(Vec2(0f, 0f)),
            StrokePoint(Vec2(25f, 0f)),
            StrokePoint(Vec2(50f, 0f)),
            StrokePoint(Vec2(75f, 0f)),
            StrokePoint(Vec2(100f, 0f)),
            StrokePoint(Vec2(100f, 25f)),
            StrokePoint(Vec2(100f, 50f)),
            StrokePoint(Vec2(100f, 75f)),
            StrokePoint(Vec2(100f, 100f))
        )

        val optimized = HandwritingOptimizer.optimize(raw)
        val minDistToCorner = optimized.minOf {
            EraserEngine.distance(it.pos, Vec2(100f, 0f))
        }
        assertTrue("Sharp corner should remain near (100, 0), got dist=$minDistToCorner", minDistToCorner < 3f)
    }

    @Test
    fun appliesEntryAndExitCalligraphicTaper() {
        val raw = (0..20).map { i -> StrokePoint(Vec2(i * 10f, 20f), 1f) }
        val optimized = HandwritingOptimizer.optimize(raw)

        val midFactor = optimized[optimized.size / 2].widthFactor
        assertTrue(optimized.first().widthFactor < midFactor)
        assertTrue(optimized.last().widthFactor < midFactor)
        assertTrue(optimized.last().widthFactor in 0.55f..0.75f)
    }

    @Test
    fun trimsAbnormalEndpointHook() {
        val raw = listOf(
            StrokePoint(Vec2(16f, 26f)),
            StrokePoint(Vec2(10f, 20f)),
            StrokePoint(Vec2(30f, 20f)),
            StrokePoint(Vec2(50f, 20f)),
            StrokePoint(Vec2(70f, 20f)),
            StrokePoint(Vec2(90f, 20f))
        )
        val trimmed = HandwritingOptimizer.removeEndpointHooks(raw)
        assertEquals(10f, trimmed.first().pos.x, 0.01f)
    }

    @Test
    fun preservesCircularArcWithoutInwardShrinkage() {
        val radius = 45f
        val cx = 100f
        val cy = 100f
        val steps = 32
        val raw = (0..steps).map { i ->
            val theta = (2.0 * Math.PI * i) / steps
            val wobble = if (i == 0 || i == steps) 0f else if (i % 2 == 0) 1.5f else -1.5f
            val r = radius + wobble
            StrokePoint(Vec2(cx + (r * cos(theta)).toFloat(), cy + (r * sin(theta)).toFloat()), 1f)
        }

        val optimized = HandwritingOptimizer.optimize(raw, densityScale = 2.5f)
        val radii = optimized.map {
            hypot((it.pos.x - cx).toDouble(), (it.pos.y - cy).toDouble()).toFloat()
        }
        val avgRadius = radii.average().toFloat()
        assertTrue("Expected circular radius preserved near $radius, got $avgRadius", avgRadius in 42.5f..47.5f)
    }

    @Test
    fun preservesSharpCornerOnSmallZoomedInStroke() {
        val raw = listOf(
            StrokePoint(Vec2(0f, 0f)),
            StrokePoint(Vec2(6f, 0f)),
            StrokePoint(Vec2(12f, 0f)),
            StrokePoint(Vec2(18f, 0f)),
            StrokePoint(Vec2(18f, 6f)),
            StrokePoint(Vec2(18f, 12f)),
            StrokePoint(Vec2(18f, 18f))
        )

        val optimized = HandwritingOptimizer.optimize(raw, densityScale = 0.8f)
        val minDistToCorner = optimized.minOf {
            EraserEngine.distance(it.pos, Vec2(18f, 0f))
        }
        assertTrue("Small zoomed-in corner should stay near (18, 0), got dist=$minDistToCorner", minDistToCorner < 1.2f)
    }
}
