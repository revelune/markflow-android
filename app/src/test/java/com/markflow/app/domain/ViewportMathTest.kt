package com.markflow.app.domain

import com.markflow.app.domain.engine.ViewportMath
import com.markflow.app.domain.model.Vec2
import com.markflow.app.domain.model.ViewportTransform
import org.junit.Assert.assertEquals
import org.junit.Test

class ViewportMathTest {

    @Test
    fun screenAndWorldRoundTripIsAccurate() {
        val viewport = ViewportTransform(zoom = 2.5f, pan = Vec2(-120f, 80f))
        val screen = Vec2(430f, 610f)
        val world = ViewportMath.screenToWorld(screen, viewport)
        val back = ViewportMath.worldToScreen(world, viewport)

        assertEquals(screen.x, back.x, 0.01f)
        assertEquals(screen.y, back.y, 0.01f)
    }

    @Test
    fun pinchZoomKeepsCentroidWorldPointStationary() {
        val initial = ViewportTransform(zoom = 1f, pan = Vec2(0f, 0f))
        val centroid = Vec2(360f, 720f)
        val worldBefore = ViewportMath.screenToWorld(centroid, initial)

        val zoomed = ViewportMath.applyPinchZoomAndPan(
            current = initial,
            centroid = centroid,
            panDelta = Vec2(0f, 0f),
            zoomFactor = 2.5f
        )
        val worldAfter = ViewportMath.screenToWorld(centroid, zoomed)

        assertEquals(2.5f, zoomed.zoom, 0.001f)
        assertEquals(worldBefore.x, worldAfter.x, 0.05f)
        assertEquals(worldBefore.y, worldAfter.y, 0.05f)
    }

    @Test
    fun clampsZoomWithinSupportedRange() {
        val minZoomed = ViewportMath.applyPinchZoomAndPan(
            current = ViewportTransform(zoom = 1f),
            centroid = Vec2(0f, 0f),
            panDelta = Vec2(0f, 0f),
            zoomFactor = 0.1f
        )
        val maxZoomed = ViewportMath.applyPinchZoomAndPan(
            current = ViewportTransform(zoom = 1f),
            centroid = Vec2(0f, 0f),
            panDelta = Vec2(0f, 0f),
            zoomFactor = 10f
        )
        assertEquals(ViewportMath.MIN_ZOOM, minZoomed.zoom, 0.001f)
        assertEquals(ViewportMath.MAX_ZOOM, maxZoomed.zoom, 0.001f)
    }
}
