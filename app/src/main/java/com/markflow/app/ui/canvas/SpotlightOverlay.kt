package com.markflow.app.ui.canvas

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import com.markflow.app.domain.model.SpotlightState

@Composable
fun SpotlightOverlay(
    spotlight: SpotlightState,
    modifier: Modifier = Modifier
) {
    val animatedRadius by animateFloatAsState(
        targetValue = spotlight.radiusPx,
        animationSpec = spring(dampingRatio = 0.78f, stiffness = 420f),
        label = "spotlightRadius"
    )
    val animatedDim by animateFloatAsState(
        targetValue = if (spotlight.enabled) spotlight.dimAlpha else 0f,
        label = "spotlightDim"
    )

    Canvas(
        modifier = modifier.graphicsLayer {
            compositingStrategy = CompositingStrategy.Offscreen
        }
    ) {
        drawRect(color = Color(0xFF0A0E17).copy(alpha = animatedDim))

        val center = spotlight.center?.let { Offset(it.x, it.y) }
            ?: Offset(size.width * 0.5f, size.height * 0.45f)

        if (spotlight.isRect) {
            val halfW = animatedRadius * 1.45f
            val halfH = animatedRadius * 0.72f
            val topLeft = Offset(center.x - halfW, center.y - halfH)
            val rectSize = Size(halfW * 2f, halfH * 2f)
            val corner = CornerRadius(22.dp.toPx(), 22.dp.toPx())

            drawRoundRect(
                color = Color.Black,
                topLeft = topLeft,
                size = rectSize,
                cornerRadius = corner,
                blendMode = BlendMode.Clear
            )
            drawRoundRect(
                color = Color.White.copy(alpha = 0.52f),
                topLeft = topLeft,
                size = rectSize,
                cornerRadius = corner,
                style = Stroke(width = 1.6.dp.toPx())
            )
        } else {
            drawCircle(
                color = Color.Black.copy(alpha = 0.35f),
                radius = animatedRadius * 1.12f,
                center = center,
                blendMode = BlendMode.Clear
            )
            drawCircle(
                color = Color.Black,
                radius = animatedRadius,
                center = center,
                blendMode = BlendMode.Clear
            )
            drawCircle(
                color = Color.White.copy(alpha = 0.55f),
                radius = animatedRadius,
                center = center,
                style = Stroke(width = 1.6.dp.toPx())
            )
        }
    }
}
