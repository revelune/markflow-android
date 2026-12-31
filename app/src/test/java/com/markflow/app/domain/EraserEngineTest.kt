package com.markflow.app.domain

import com.markflow.app.domain.engine.EraserEngine
import com.markflow.app.domain.model.ShapeElement
import com.markflow.app.domain.model.ShapeKind
import com.markflow.app.domain.model.StrokeElement
import com.markflow.app.domain.model.StrokePoint
import com.markflow.app.domain.model.Vec2
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class EraserEngineTest {

    @Test
    fun wholeStrokeEraserRemovesHitElementsAndPreservesOthers() {
        val nearStroke = StrokeElement(
            id = 1L,
            points = listOf(StrokePoint(Vec2(0f, 0f)), StrokePoint(Vec2(100f, 0f))),
            colorArgb = 0xFFFF3B5C,
            widthPx = 6f,
            isHighlighter = false
        )
        val farShape = ShapeElement(
            id = 2L,
            kind = ShapeKind.RECTANGLE,
            start = Vec2(300f, 300f),
            end = Vec2(420f, 400f),
            colorArgb = 0xFF4F46E5,
            widthPx = 6f
        )

        val remaining = EraserEngine.eraseWholeElements(
            elements = listOf(nearStroke, farShape),
            eraserCenter = Vec2(50f, 10f),
            eraserRadiusPx = 18f
        )

        assertEquals(1, remaining.size)
        assertEquals(2L, remaining.first().id)
    }

    @Test
    fun partialEraserSplitsSingleLongSegmentAcrossMiddleIntoTwoStrokes() {
        var nextId = 100L
        val longLine = StrokeElement(
            id = 1L,
            points = listOf(StrokePoint(Vec2(0f, 0f)), StrokePoint(Vec2(200f, 0f))),
            colorArgb = 0xFF131826,
            widthPx = 4f,
            isHighlighter = false
        )

        val result = EraserEngine.erasePartially(
            elements = listOf(longLine),
            eraserCenter = Vec2(100f, 0f),
            eraserRadiusPx = 20f,
            nextIdProvider = { nextId++ }
        )

        assertEquals(2, result.size)
        val left = result[0] as StrokeElement
        val right = result[1] as StrokeElement
        assertEquals(0f, left.points.first().pos.x, 0.01f)
        assertTrue(left.points.last().pos.x < 85f)
        assertTrue(right.points.first().pos.x > 115f)
        assertEquals(200f, right.points.last().pos.x, 0.01f)
    }
}
