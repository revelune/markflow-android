package com.markflow.app.ui.splash

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.markflow.app.ui.components.MangaPaperBackdrop
import com.markflow.app.ui.theme.LocalMarkFlowTokens
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun SplashOverlay(
    onFinished: () -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = LocalMarkFlowTokens.current
    val scope = rememberCoroutineScope()
    var skipped by remember { mutableStateOf(false) }

    val badgeScale = remember { Animatable(0.76f) }
    val badgeAlpha = remember { Animatable(0f) }
    val strokeProgress = remember { Animatable(0f) }
    val stampScale = remember { Animatable(0f) }
    val titleAlpha = remember { Animatable(0f) }
    val titleOffsetY = remember { Animatable(24f) }
    val subtitleAlpha = remember { Animatable(0f) }
    val exitAlpha = remember { Animatable(1f) }
    val exitScale = remember { Animatable(1f) }

    suspend fun playExitAndFinish() {
        val alphaJob = scope.launch {
            exitAlpha.animateTo(0f, tween(durationMillis = 240, easing = FastOutSlowInEasing))
        }
        val scaleJob = scope.launch {
            exitScale.animateTo(1.04f, tween(durationMillis = 240, easing = FastOutSlowInEasing))
        }
        alphaJob.join()
        scaleJob.join()
        onFinished()
    }

    LaunchedEffect(Unit) {
        launch { badgeAlpha.animateTo(1f, tween(durationMillis = 220)) }
        launch {
            badgeScale.animateTo(
                targetValue = 1f,
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioMediumBouncy,
                    stiffness = Spring.StiffnessMedium
                )
            )
        }
        delay(100)
        strokeProgress.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = 520, easing = FastOutSlowInEasing)
        )
        if (!skipped) {
            launch {
                stampScale.animateTo(
                    targetValue = 1f,
                    animationSpec = spring(
                        dampingRatio = Spring.DampingRatioMediumBouncy,
                        stiffness = Spring.StiffnessMediumLow
                    )
                )
            }
            launch { titleAlpha.animateTo(1f, tween(durationMillis = 260)) }
            launch {
                titleOffsetY.animateTo(
                    targetValue = 0f,
                    animationSpec = spring(dampingRatio = 0.72f, stiffness = 380f)
                )
            }
            delay(90)
            subtitleAlpha.animateTo(1f, tween(durationMillis = 260))
            delay(380)
            if (!skipped) {
                skipped = true
                playExitAndFinish()
            }
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .graphicsLayer {
                alpha = exitAlpha.value
                scaleX = exitScale.value
                scaleY = exitScale.value
            }
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null
            ) {
                if (!skipped) {
                    skipped = true
                    scope.launch { playExitAndFinish() }
                }
            },
        contentAlignment = Alignment.Center
    ) {
        MangaPaperBackdrop(showSpeedLines = true)

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = Modifier.padding(horizontal = 32.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(134.dp)
                    .graphicsLayer {
                        scaleX = badgeScale.value
                        scaleY = badgeScale.value
                        alpha = badgeAlpha.value
                    },
                contentAlignment = Alignment.Center
            ) {
                val cardShape = RoundedCornerShape(if (tokens.isManga) 3.dp else 28.dp)
                if (tokens.isManga) {
                    Box(
                        modifier = Modifier
                            .size(112.dp)
                            .offset(x = 6.dp, y = 6.dp)
                            .background(tokens.inkShadow, cardShape)
                    )
                }

                Box(
                    modifier = Modifier
                        .size(112.dp)
                        .background(tokens.panelSurface, cardShape)
                        .border(
                            width = if (tokens.isManga) 2.5.dp else 1.5.dp,
                            color = tokens.inkBorder,
                            shape = cardShape
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    val pathMeasure = remember { PathMeasure() }
                    val segmentPath = remember { Path() }

                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val logoPath = buildSplashMarkPath(size)
                        pathMeasure.setPath(logoPath, false)
                        val length = pathMeasure.length
                        val currentDist = (length * strokeProgress.value).coerceIn(0f, length)
                        segmentPath.reset()
                        if (currentDist > 0f) {
                            pathMeasure.getSegment(0f, currentDist, segmentPath, true)
                            drawPath(
                                path = segmentPath,
                                color = tokens.inkPrimary,
                                style = Stroke(
                                    width = 6.dp.toPx(),
                                    cap = StrokeCap.Round,
                                    join = StrokeJoin.Round
                                )
                            )
                            drawPath(
                                path = segmentPath,
                                color = tokens.accent.copy(alpha = 0.86f),
                                style = Stroke(
                                    width = 2.6.dp.toPx(),
                                    cap = StrokeCap.Round,
                                    join = StrokeJoin.Round
                                )
                            )
                            val tip = pathMeasure.getPosition(currentDist)
                            drawCircle(
                                color = tokens.accent,
                                radius = 4.6.dp.toPx(),
                                center = tip
                            )
                        }
                    }

                    if (tokens.isManga) {
                        Text(
                            text = "ドン",
                            color = tokens.accent,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.ExtraBold,
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(top = 7.dp, end = 8.dp)
                                .graphicsLayer {
                                    scaleX = stampScale.value
                                    scaleY = stampScale.value
                                }
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(22.dp))

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.graphicsLayer {
                    alpha = titleAlpha.value
                    translationY = titleOffsetY.value
                }
            ) {
                if (tokens.isManga) {
                    Canvas(modifier = Modifier.size(width = 10.dp, height = 24.dp)) {
                        val skew = 4.dp.toPx()
                        val slash = Path().apply {
                            moveTo(skew, 0f)
                            lineTo(size.width, 0f)
                            lineTo(size.width - skew, size.height)
                            lineTo(0f, size.height)
                            close()
                        }
                        drawPath(path = slash, color = tokens.accent)
                    }
                }
                Text(
                    text = "MarkFlow",
                    color = tokens.inkPrimary,
                    fontSize = 32.sp,
                    fontWeight = FontWeight.Black,
                    letterSpacing = (-0.6).sp
                )
            }

            Spacer(modifier = Modifier.height(8.dp))

            Text(
                text = "专注学习 · 流畅讲解 · 重点留痕",
                color = tokens.inkSecondary,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 0.8.sp,
                modifier = Modifier.alpha(subtitleAlpha.value)
            )
        }

        val skipShape = RoundedCornerShape(if (tokens.isManga) 2.dp else 999.dp)
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 36.dp)
                .alpha(badgeAlpha.value * 0.86f)
                .background(tokens.panelSurface, skipShape)
                .border(
                    width = if (tokens.isManga) 1.5.dp else 1.dp,
                    color = tokens.inkBorder,
                    shape = skipShape
                )
                .padding(horizontal = 14.dp, vertical = 6.dp)
        ) {
            Text(
                text = "轻触跳过",
                color = tokens.inkPrimary,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}

private fun buildSplashMarkPath(size: Size): Path {
    val w = size.width
    val h = size.height
    return Path().apply {
        moveTo(w * 0.22f, h * 0.68f)
        lineTo(w * 0.35f, h * 0.34f)
        lineTo(w * 0.50f, h * 0.54f)
        lineTo(w * 0.66f, h * 0.30f)
        lineTo(w * 0.79f, h * 0.46f)
    }
}
