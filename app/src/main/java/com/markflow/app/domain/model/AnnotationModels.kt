package com.markflow.app.domain.model

data class Vec2(
    val x: Float,
    val y: Float
)

data class ViewportTransform(
    val zoom: Float = 1f,
    val pan: Vec2 = Vec2(0f, 0f)
) {
    val isDefault: Boolean
        get() = kotlin.math.abs(zoom - 1f) < 0.01f &&
            kotlin.math.abs(pan.x) < 1f &&
            kotlin.math.abs(pan.y) < 1f
}

enum class ToolType {
    PEN,
    HIGHLIGHTER,
    LASER,
    SHAPE,
    ERASER,
    SPOTLIGHT
}

enum class ShapeKind(val label: String) {
    LINE("直线"),
    ARROW("箭头"),
    RECTANGLE("矩形"),
    OVAL("椭圆")
}

enum class EraserMode(val label: String) {
    STROKE("整笔擦"),
    PARTIAL("局部擦")
}

enum class CanvasBackground(val label: String) {
    MANGA_GRID("漫稿方格"),
    PURE_WHITE("纯净白"),
    WARM_IVORY("护眼米"),
    CHALKBOARD("教学黑板"),
    DOT_GRID("点阵纸"),
    SQUARE_GRID("方格纸"),
    IMAGE_BACKDROP("底图批注")
}

enum class LaserLingerPreset(
    val label: String,
    val lingerMs: Long,
    val fadeMs: Long
) {
    SHORT("0.8s", 800L, 450L),
    STANDARD("1.8s", 1800L, 650L),
    LONG("3.5s", 3500L, 850L)
}

data class StrokePoint(
    val pos: Vec2,
    val widthFactor: Float = 1f
)

data class TimedPoint(
    val pos: Vec2,
    val timestampNanos: Long
)

sealed interface CanvasElement {
    val id: Long
}

data class StrokeElement(
    override val id: Long,
    val points: List<StrokePoint>,
    val colorArgb: Long,
    val widthPx: Float,
    val isHighlighter: Boolean
) : CanvasElement

data class ShapeElement(
    override val id: Long,
    val kind: ShapeKind,
    val start: Vec2,
    val end: Vec2,
    val colorArgb: Long,
    val widthPx: Float
) : CanvasElement

data class LaserStroke(
    val id: Long,
    val points: List<TimedPoint>,
    val colorArgb: Long,
    val widthPx: Float,
    val lingerMs: Long,
    val fadeMs: Long
)

data class SpotlightState(
    val enabled: Boolean = false,
    val center: Vec2? = null,
    val radiusPx: Float = 240f,
    val isRect: Boolean = false,
    val dimAlpha: Float = 0.68f
)

data class BrushPreset(
    val id: Int,
    val name: String,
    val tool: ToolType,
    val colorArgb: Long,
    val widthDp: Float,
    val shapeKind: ShapeKind = ShapeKind.ARROW
)
