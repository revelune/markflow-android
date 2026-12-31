package com.markflow.app.domain

import com.markflow.app.domain.engine.InkPathGeometry
import com.markflow.app.domain.model.StrokePoint
import com.markflow.app.domain.model.Vec2
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class InkPathGeometryTest {

    @Test
    fun subdividedSpineKeepsExactSharpCornersAndSmoothsCurves() {
        val cornerStroke = listOf(
            StrokePoint(Vec2(0f, 0f), 1f),
            StrokePoint(Vec2(50f, 0f), 1f),
            StrokePoint(Vec2(100f, 0f), 1f),
            StrokePoint(Vec2(100f, 50f), 1f),
            StrokePoint(Vec2(100f, 100f), 1f)
        )
        val cornerSpine = InkPathGeometry.buildSubdividedSpine(cornerStroke, strokeWidthPx = 8f)
        assertTrue(cornerSpine.any { abs(it.pos.x - 100f) < 0.01f && abs(it.pos.y - 0f) < 0.01f })

        val curveStroke = listOf(
            StrokePoint(Vec2(0f, 0f), 1f),
            StrokePoint(Vec2(25f, 35f), 1f),
            StrokePoint(Vec2(60f, 20f), 1f),
            StrokePoint(Vec2(95f, 0f), 1f)
        )
        val curveSpine = InkPathGeometry.buildSubdividedSpine(curveStroke, strokeWidthPx = 8f)
        assertTrue("Expected smooth subdivision of curved stroke", curveSpine.size > curveStroke.size)
        assertEquals(0f, curveSpine.first().pos.x, 0.01f)
        assertEquals(95f, curveSpine.last().pos.x, 0.01f)
    }

    @Test
    fun bitangentQuadComputesExactClockwiseHullAndSkipsContainedCircle() {
        val p0 = Vec2(0f, 0f)
        val r0 = 10f
        val p1 = Vec2(40f, 0f)
        val r1 = 5f

        val quad = InkPathGeometry.computeBitangentQuad(p0, r0, p1, r1)
        assertNotNull(quad)
        quad!!

        // Tangent edge vector must be perpendicular to radius vector at p0.
        val edgeDx = quad.l1.x - quad.l0.x
        val edgeDy = quad.l1.y - quad.l0.y
        val radDx = quad.l0.x - p0.x
        val radDy = quad.l0.y - p0.y
        val dot = edgeDx * radDx + edgeDy * radDy
        assertEquals(0f, dot, 0.01f)

        // Clockwise winding check in screen coords (+x right, +y down): positive signed area.
        val signedArea2 = (quad.l1.x - quad.l0.x) * (quad.r1.y - quad.l0.y) -
            (quad.l1.y - quad.l0.y) * (quad.r1.x - quad.l0.x)
        assertTrue("Expected clockwise positive signed area, got $signedArea2", signedArea2 > 0f)

        // Contained disk must return null.
        val contained = InkPathGeometry.computeBitangentQuad(Vec2(0f, 0f), 10f, Vec2(3f, 0f), 5f)
        assertNull(contained)
    }
}
