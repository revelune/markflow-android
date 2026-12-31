package com.markflow.app.domain.handwriting

import com.markflow.app.domain.engine.AnnotationController
import com.markflow.app.domain.handwriting.infer.StrokeRefinerRuntime
import com.markflow.app.domain.handwriting.train.AdamWTrainer
import com.markflow.app.domain.handwriting.train.TrainConfig
import com.markflow.app.domain.model.StrokeElement
import com.markflow.app.domain.model.StrokePoint
import com.markflow.app.domain.model.ToolType
import com.markflow.app.domain.model.Vec2
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class AdamWTrainerTest {

    @Test
    fun trainingReducesValidationLossAndRuntimeHotSwapsCleanly() = runTest {
        val rng = Random(2026L)
        val baseHorizontal = (0..10).map { StrokePoint(Vec2(it * 14f, 40f), 1f) }
        val baseVertical = (0..10).map { StrokePoint(Vec2(50f, it * 14f), 1f) }
        val pairs = (0 until 40).mapNotNull { i ->
            StrokeFeatureEncoder.buildSelfNeatPair(if (i % 2 == 0) baseHorizontal else baseVertical, rng)
        }

        val trainer = AdamWTrainer(seed = 2026L)
        val progressEvents = mutableListOf<TrainProgress>()
        val outcome = trainer.train(
            baseNet = null,
            pairs = pairs,
            config = TrainConfig(epochs = 22, batchSize = 8, learningRate = 5e-3f),
            nextModelVersion = 1,
            onProgress = { progressEvents.add(it) }
        )

        assertEquals(22, progressEvents.size)
        val initialLoss = outcome.metrics.lossHistory.first()
        val bestLoss = outcome.metrics.bestValLoss
        assertTrue("Expected valLoss drop > 40% (initial=$initialLoss, best=$bestLoss)", bestLoss < initialLoss * 0.6f)

        val runtime = StrokeRefinerRuntime()
        assertTrue(runtime.loadFromBytes(outcome.trainedNet.toBytes()))
        val refined = runtime.refine(baseHorizontal, strength = 1f)
        assertEquals(StrokeFeatureEncoder.REFINER_SEQ_LEN, refined.size)
    }

    @Test
    fun controllerAiReplacementIsUndoable() {
        val controller = AnnotationController()
        controller.selectTool(ToolType.PEN)
        controller.onPointerDown(Vec2(0f, 0f), density = 2f, nowNanos = 1_000_000L)
        controller.onPointerMove(Vec2(80f, 0f), density = 2f, nowNanos = 20_000_000L)
        controller.onPointerUp(Vec2(80f, 0f), density = 2f, nowNanos = 40_000_000L)

        val origStroke = controller.state.value.elements.first() as StrokeElement
        val replacedPts = listOf(StrokePoint(Vec2(0f, 10f), 1f), StrokePoint(Vec2(80f, 10f), 1f))
        controller.applyAiStrokeReplacements(mapOf(origStroke.id to replacedPts))

        val afterReplace = controller.state.value.elements.first() as StrokeElement
        assertEquals(10f, afterReplace.points.first().pos.y, 0.01f)

        controller.undo()
        val afterUndo = controller.state.value.elements.first() as StrokeElement
        assertEquals(origStroke.points.first().pos.y, afterUndo.points.first().pos.y, 0.01f)
    }
}
