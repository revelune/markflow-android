package com.markflow.app.domain.engine

import com.markflow.app.domain.model.CanvasElement

class AnnotationHistory(private val maxDepth: Int = 60) {

    private val undoStack = ArrayDeque<List<CanvasElement>>()
    private val redoStack = ArrayDeque<List<CanvasElement>>()

    val canUndo: Boolean get() = undoStack.isNotEmpty()
    val canRedo: Boolean get() = redoStack.isNotEmpty()

    fun recordBeforeMutation(snapshot: List<CanvasElement>) {
        if (undoStack.lastOrNull() == snapshot) return
        if (undoStack.size >= maxDepth) {
            undoStack.removeFirst()
        }
        undoStack.addLast(snapshot)
        redoStack.clear()
    }

    fun undo(current: List<CanvasElement>): List<CanvasElement>? {
        if (undoStack.isEmpty()) return null
        val previous = undoStack.removeLast()
        if (redoStack.size >= maxDepth) {
            redoStack.removeFirst()
        }
        redoStack.addLast(current)
        return previous
    }

    fun redo(current: List<CanvasElement>): List<CanvasElement>? {
        if (redoStack.isEmpty()) return null
        val next = redoStack.removeLast()
        if (undoStack.size >= maxDepth) {
            undoStack.removeFirst()
        }
        undoStack.addLast(current)
        return next
    }

    fun clearHistory() {
        undoStack.clear()
        redoStack.clear()
    }

    fun discardLastUndo(): List<CanvasElement>? {
        return if (undoStack.isNotEmpty()) undoStack.removeLast() else null
    }
}
