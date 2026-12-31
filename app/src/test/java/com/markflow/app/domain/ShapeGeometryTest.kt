package com.markflow.app.domain

import com.markflow.app.domain.engine.ShapeGeometry
import com.markflow.app.domain.model.ShapeKind
import com.markflow.app.domain.model.StrokePoint
import com.markflow.app.domain.model.Vec2
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

class ShapeGeometryTest {

    @Test
    fun snapsNearHorizontalArrowToExactZeroDegrees() {
        val snapped = ShapeGeometry.snapEndpoint(
            kind = ShapeKind.ARROW,
            start = Vec2(10f, 50f),
            rawEnd = Vec2(210f, 56f),
            snapEnabled = true
        )
        assertEquals(50f, snapped.y, 0.01f)
        assertTrue(snapped.x > 200f)
    }

    @Test
    fun snapsNearlySquareRectangleToExactSquare() {
        val snapped = ShapeGeometry.snapEndpoint(
            kind = ShapeKind.RECTANGLE,
            start = Vec2(0f, 0f),
            rawEnd = Vec2(100f, 95f),
            snapEnabled = true
        )
        assertEquals(100f, snapped.x, 0.01f)
        assertEquals(100f, snapped.y, 0.01f)
    }

    @Test
    fun computesSymmetricArrowheadWings() {
        val wings = ShapeGeometry.arrowHeadPoints(
            start = Vec2(0f, 0f),
            end = Vec2(100f, 0f),
            strokeWidthPx = 8f
        )
        assertNotNull(wings)
        val (left, right) = wings!!
        assertEquals(left.x, right.x, 0.01f)
        assertEquals(-left.y, right.y, 0.01f)
        assertTrue(left.x < 100f)
    }

    @Test
    fun recognizesRoughCircleAndStraightLineWhileIgnoringZigzagWriting() {
        val circlePts = (0..24).map { i ->
            val angle = 2.0 * PI * i / 24.0
            StrokePoint(Vec2(200f + (60.0 * cos(angle)).toFloat(), 200f + (60.0 * sin(angle)).toFloat()))
        }
        val recognizedCircle = ShapeGeometry.tryRecognizeShape(circlePts)
        assertEquals(ShapeKind.OVAL, recognizedCircle?.kind)

        val linePts = (0..10).map { i ->
            StrokePoint(Vec2(10f + i * 20f, 100f + if (i % 2 == 0) 2f else -2f))
        }
        val recognizedLine = ShapeGeometry.tryRecognizeShape(linePts)
        assertEquals(ShapeKind.LINE, recognizedLine?.kind)

        val zigzagPts = (0..12).map { i ->
            StrokePoint(Vec2(i * 15f, if (i % 2 == 0) 0f else 45f))
        }
        assertNull(ShapeGeometry.tryRecognizeShape(zigzagPts))
    }
}
