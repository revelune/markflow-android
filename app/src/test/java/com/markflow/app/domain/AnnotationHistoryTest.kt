package com.markflow.app.domain

import com.markflow.app.domain.engine.AnnotationController
import com.markflow.app.domain.engine.AnnotationHistory
import com.markflow.app.domain.model.StrokeElement
import com.markflow.app.domain.model.StrokePoint
import com.markflow.app.domain.model.ToolType
import com.markflow.app.domain.model.Vec2
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AnnotationHistoryTest {

    @Test
    fun undoAndRedoRespectHistoryLimitsAndClearRedoOnNewEdit() {
        val history = AnnotationHistory(maxDepth = 3)
        val s1 = listOf(StrokeElement(1L, listOf(StrokePoint(Vec2(0f, 0f))), 0xFF000000, 4f, false))
        val s2 = s1 + StrokeElement(2L, listOf(StrokePoint(Vec2(10f, 0f))), 0xFF000000, 4f, false)

        history.recordBeforeMutation(emptyList())
        history.recordBeforeMutation(s1)

        val backTo1 = history.undo(s2)
        assertEquals(s1, backTo1)
        assertTrue(history.canRedo)

        history.recordBeforeMutation(s1)
        assertFalse(history.canRedo)
    }

    @Test
    fun controllerClearAllIsUndoable() {
        val controller = AnnotationController()
        controller.selectTool(ToolType.PEN)
        controller.onPointerDown(Vec2(10f, 10f), density = 2f, nowNanos = 1_000_000L)
        controller.onPointerMove(Vec2(80f, 30f), density = 2f, nowNanos = 20_000_000L)
        controller.onPointerUp(Vec2(80f, 30f), density = 2f, nowNanos = 30_000_000L)

        assertEquals(1, controller.state.value.elements.size)

        controller.clearAll()
        assertTrue(controller.state.value.elements.isEmpty())
        assertTrue(controller.state.value.canUndo)

        controller.undo()
        assertEquals(1, controller.state.value.elements.size)
    }
}
