package com.markflow.app.domain.handwriting

import com.markflow.app.domain.model.StrokePoint
import com.markflow.app.domain.model.Vec2
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CharSegmenterTest {

    @Test
    fun clustersNearbyStrokesAndSplitsAfterLongPauseOrDistance() {
        var nextId = 1L
        val s1 = CharSegmenter.createCapturedStroke(
            elementId = 1L,
            points = listOf(StrokePoint(Vec2(10f, 10f)), StrokePoint(Vec2(50f, 10f))),
            timestampMs = 100L
        )
        val s2 = CharSegmenter.createCapturedStroke(
            elementId = 2L,
            points = listOf(StrokePoint(Vec2(30f, 5f)), StrokePoint(Vec2(30f, 55f))),
            timestampMs = 420L
        )
        val s3 = CharSegmenter.createCapturedStroke(
            elementId = 3L,
            points = listOf(StrokePoint(Vec2(220f, 10f)), StrokePoint(Vec2(260f, 10f))),
            timestampMs = 1_500L
        )
        val s4 = CharSegmenter.createCapturedStroke(
            elementId = 4L,
            points = listOf(StrokePoint(Vec2(230f, 12f)), StrokePoint(Vec2(250f, 50f))),
            timestampMs = 5_000L // beyond MAX_SAME_CHAR_GAP_MS
        )

        val clusters = CharSegmenter.clusterStrokes(listOf(s1, s2, s3, s4), densityScale = 2f) { nextId++ }
        assertEquals(3, clusters.size)
        assertEquals(2, clusters[0].strokes.size)
        assertEquals(1, clusters[1].strokes.size)
        assertEquals(1, clusters[2].strokes.size)
    }

    @Test
    fun squareTransformRoundTripsCoordinatesAccurately() {
        val bounds = StrokeBounds(minX = 20f, minY = 50f, maxX = 120f, maxY = 110f)
        val xf = CharSegmenter.squareTransform(bounds)
        val samples = listOf(Vec2(20f, 50f), Vec2(70f, 80f), Vec2(120f, 110f))
        for (p in samples) {
            val unit = xf.toUnit(p)
            assertTrue(unit.x in 0f..1f && unit.y in 0f..1f)
            val back = xf.toWorld(unit)
            assertEquals(p.x, back.x, 1e-4f)
            assertEquals(p.y, back.y, 1e-4f)

            val centered = xf.toCentered(p)
            val backC = xf.fromCentered(centered)
            assertEquals(p.x, backC.x, 1e-4f)
            assertEquals(p.y, backC.y, 1e-4f)
        }
    }
}
