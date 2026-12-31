package com.markflow.app.domain.engine

import com.markflow.app.domain.model.Vec2
import com.markflow.app.domain.model.ViewportTransform

object ViewportMath {

    const val MIN_ZOOM = 0.5f
    const val MAX_ZOOM = 5.0f

    fun screenToWorld(screenPos: Vec2, viewport: ViewportTransform): Vec2 {
        val safeZoom = viewport.zoom.coerceIn(MIN_ZOOM, MAX_ZOOM)
        return Vec2(
            x = (screenPos.x - viewport.pan.x) / safeZoom,
            y = (screenPos.y - viewport.pan.y) / safeZoom
        )
    }

    fun worldToScreen(worldPos: Vec2, viewport: ViewportTransform): Vec2 {
        return Vec2(
            x = worldPos.x * viewport.zoom + viewport.pan.x,
            y = worldPos.y * viewport.zoom + viewport.pan.y
        )
    }

    fun applyPinchZoomAndPan(
        current: ViewportTransform,
        centroid: Vec2,
        panDelta: Vec2,
        zoomFactor: Float
    ): ViewportTransform {
        val nextZoom = (current.zoom * zoomFactor).coerceIn(MIN_ZOOM, MAX_ZOOM)
        val effectiveFactor = nextZoom / current.zoom
        val nextPanX = centroid.x - (centroid.x - panDelta.x - current.pan.x) * effectiveFactor
        val nextPanY = centroid.y - (centroid.y - panDelta.y - current.pan.y) * effectiveFactor
        return ViewportTransform(
            zoom = nextZoom,
            pan = Vec2(nextPanX, nextPanY)
        )
    }
}
