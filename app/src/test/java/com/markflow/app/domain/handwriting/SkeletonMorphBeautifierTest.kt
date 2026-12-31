package com.markflow.app.domain.handwriting

import com.markflow.app.domain.model.StrokePoint
import com.markflow.app.domain.model.Vec2
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class SkeletonMorphBeautifierTest {

    @Test
    fun blendsBetweenUserAndTemplateAndHandlesReversedStrokeOrder() {
        val userStroke = listOf(
            StrokePoint(Vec2(10f, 55f), 1f),
            StrokePoint(Vec2(50f, 45f), 1f),
            StrokePoint(Vec2(90f, 55f), 1f)
        )
        val templateReversed = listOf(Vec2(1000f, 500f), Vec2(500f, 500f), Vec2(0f, 500f))
        val bounds = StrokeBounds(10f, 45f, 90f, 55f)

        val morphZero = SkeletonMorphBeautifier.alignAndBlend(
            userStrokes = listOf(userStroke),
            confidence = 0.9f,
            templateMedians = listOf(templateReversed),
            kaiBlendAlpha = 0f,
            characterBounds = bounds
        )
        assertNotNull(morphZero)
        assertEquals(10f, morphZero!!.strokes[0].first().pos.x, 0.5f)

        val morphFull = SkeletonMorphBeautifier.alignAndBlend(
            userStrokes = listOf(userStroke),
            confidence = 0.9f,
            templateMedians = listOf(templateReversed),
            kaiBlendAlpha = 1f,
            characterBounds = bounds
        )
        assertNotNull(morphFull)
        // Template is strictly horizontal at y=50 (center of bounds)
        val maxYDev = morphFull!!.strokes[0].maxOf { abs(it.pos.y - 50f) }
        assertTrue("Expected horizontal alignment < 1f, got $maxYDev", maxYDev < 1f)
    }

    @Test
    fun safelyFallsBackWhenConfidenceLowOrStrokeCountMismatch() {
        val userStroke = listOf(StrokePoint(Vec2(0f, 0f)), StrokePoint(Vec2(100f, 0f)))
        val tplOne = listOf(listOf(Vec2(0f, 500f), Vec2(1000f, 500f)))
        val tplTwo = listOf(
            listOf(Vec2(0f, 300f), Vec2(1000f, 300f)),
            listOf(Vec2(0f, 700f), Vec2(1000f, 700f))
        )
        val bounds = StrokeBounds(0f, 0f, 100f, 100f)

        assertNull(
            SkeletonMorphBeautifier.alignAndBlend(
                userStrokes = listOf(userStroke),
                confidence = 0.3f,
                templateMedians = tplOne,
                kaiBlendAlpha = 0.8f,
                characterBounds = bounds
            )
        )
        assertNull(
            SkeletonMorphBeautifier.alignAndBlend(
                userStrokes = listOf(userStroke),
                confidence = 0.95f,
                templateMedians = tplTwo,
                kaiBlendAlpha = 0.8f,
                characterBounds = bounds
            )
        )
    }
}
