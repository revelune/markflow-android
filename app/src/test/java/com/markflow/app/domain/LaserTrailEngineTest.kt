package com.markflow.app.domain

import com.markflow.app.domain.engine.AnnotationController
import com.markflow.app.domain.engine.LaserTrailEngine
import com.markflow.app.domain.model.LaserStroke
import com.markflow.app.domain.model.TimedPoint
import com.markflow.app.domain.model.ToolType
import com.markflow.app.domain.model.Vec2
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LaserTrailEngineTest {

    @Test
    fun evaluatesHoldFadeAndExpirationPhasesAccurately() {
        val linger = 1_000_000_000L
        val fade = 500_000_000L

        val hold = LaserTrailEngine.evaluatePoint(500_000_000L, linger, fade)
        assertTrue(hold.isAlive)
        assertEquals(1f, hold.alpha, 0.001f)
        assertEquals(1f, hold.widthScale, 0.001f)

        val midFade = LaserTrailEngine.evaluatePoint(1_250_000_000L, linger, fade)
        assertTrue(midFade.isAlive)
        assertTrue(midFade.alpha in 0.1f..0.9f)
        assertTrue(midFade.widthScale in 0.25f..0.95f)

        val expired = LaserTrailEngine.evaluatePoint(1_500_000_000L, linger, fade)
        assertFalse(expired.isAlive)
        assertEquals(0f, expired.alpha, 0.001f)
    }

    @Test
    fun prunesExpiredPointsAndRemovesEmptyStrokes() {
        val stroke = LaserStroke(
            id = 1L,
            points = listOf(
                TimedPoint(Vec2(0f, 0f), 1_000_000_000L),
                TimedPoint(Vec2(20f, 0f), 2_200_000_000L)
            ),
            colorArgb = 0xFFFF3B5C,
            widthPx = 8f,
            lingerMs = 1000L,
            fadeMs = 500L
        )

        val partiallyAlive = LaserTrailEngine.pruneExpired(listOf(stroke), 2_600_000_000L)
        assertEquals(1, partiallyAlive.size)
        assertEquals(1, partiallyAlive.first().points.size)
        assertEquals(20f, partiallyAlive.first().points.first().pos.x, 0.01f)

        val completelyDead = LaserTrailEngine.pruneExpired(listOf(stroke), 4_000_000_000L)
        assertTrue(completelyDead.isEmpty())
    }

    @Test
    fun controllerResumesLaserStrokeIfStationaryHoldExpired() {
        val controller = AnnotationController()
        controller.selectTool(ToolType.LASER)
        controller.onPointerDown(Vec2(10f, 10f), density = 2f, nowNanos = 1_000_000_000L)
        controller.tickLaserTrails(10_000_000_000L)

        controller.onPointerMove(Vec2(60f, 40f), density = 2f, nowNanos = 10_020_000_000L)
        assertEquals(1, controller.state.value.activeLaserStroke?.points?.size)
        controller.onPointerUp(Vec2(60f, 40f), density = 2f, nowNanos = 10_040_000_000L)
        assertEquals(1, controller.state.value.laserStrokes.size)
    }
}
